package betterminecraft;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import betterminecraft.economy.Economy;
import betterminecraft.economy.Exchange;
import betterminecraft.economy.Exchange.Company;
import betterminecraft.jobs.Career;
import betterminecraft.jobs.Careers;
import betterminecraft.jobs.MissionBoard;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerGrid;
import betterminecraft.travel.Homes;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Save files of older versions, broken ones, and that nothing changes when they are written again. The samples were written by those versions. */
class SavesTest {
    private static final UUID RICH = new UUID(1, 1);
    private static final UUID LATE = new UUID(1, 2);
    private static final UUID POOR = new UUID(1, 3);

    /** Reads a file, uses what is in it a little, and writes it again. */
    private interface Store {
        void open(Path file) throws IOException;
    }

    private enum Kind {
        ECONOMY("economy-1.13.0.properties", file -> {
            Economy economy = new Economy(file);
            economy.collect(48001);
            for (UUID player : new UUID[] {RICH, LATE, POOR}) {
                economy.nextPayment(player);
                economy.untilPayment(player, 48001);
                economy.history().of(player);
                economy.switchTimer(player);
                economy.switchTimer(player);
            }
            economy.save();
        }),
        STOCKS("stocks-1.13.0.properties", file -> {
            Exchange exchange = new Exchange(file);
            Economy economy = new Economy(file.resolveSibling("money"));
            economy.earn(RICH, 1_000_00, "Test", "paper");
            exchange.tick(441_000, economy);
            for (Company company : Company.values()) {
                assertTrue(!exchange.isOpen(company) || exchange.price(company) > 0, company + " must not be free");
                exchange.buy(economy, RICH, company, 1);
                exchange.sell(economy, RICH, company, 1);
                exchange.change(company, 24);
            }
            exchange.save();
        }),
        HOMES("homes-1.13.0.properties", file -> {
            Homes homes = new Homes(file);
            homes.price(RICH);
            homes.of(RICH).forEach((name, place) -> homes.trip(RICH, name, place));
            homes.back(RICH, 100_00);
            homes.set(RICH, "home", homes.of(RICH).getOrDefault("home", new Homes.Place("minecraft:overworld", 0.5, 64, 0.5)));
            homes.save();
        }),
        CAREERS("careers-1.12.0.properties", file -> {
            Careers careers = new Careers(file);
            careers.level(RICH, Career.MINER);
            careers.earn(RICH, Career.MINER, 0);
            careers.save();
        }),
        MISSIONS("missions-1.12.0.properties", file -> {
            MissionBoard board = new MissionBoard(file);
            board.offers(RICH, 50_000, kind -> true);
            board.offers(new UUID(9, 9), 50_000, kind -> true);
            board.save();
        }),
        ELECTRICITY("electricity-1.4.0.tsv", file -> {
            PowerGrid grid = new PowerGrid(file);
            grid.addBlueprint(RICH, Machine.GENERATOR);
            grid.save();
        });

        final String sample;
        final Store store;

        Kind(String sample, Store store) {
            this.sample = sample;
            this.store = store;
        }
    }

    @TempDir
    Path dir;

    private byte[] sample(String name) throws IOException {
        try (var in = SavesTest.class.getResourceAsStream("/saves/" + name)) {
            assertNotNull(in, name);
            return in.readAllBytes();
        }
    }

    private Path copy(String name) throws IOException {
        return Files.write(dir.resolve(name), sample(name));
    }

    private static Properties properties(byte[] bytes) throws IOException {
        Properties p = new Properties();
        p.load(new StringReader(new String(bytes, StandardCharsets.ISO_8859_1)));
        return p;
    }

    /** @return whether the file was refused. Any other end than being read or being refused is a failure. */
    private boolean isRefused(Kind kind, byte[] content, String what) throws IOException {
        Path file = dir.resolve(kind.sample);
        Files.write(file, content);
        try {
            assertTimeoutPreemptively(Duration.ofSeconds(5), () -> kind.store.open(file), kind + " hangs: " + what);
            return false;
        } catch (AssertionError e) {
            throw e;
        } catch (Throwable e) {
            if (!(e instanceof IOException)) {
                return fail(kind + " crashes: " + what, e);
            }
            assertArrayEquals(content, Files.readAllBytes(file), kind + " writes over a file that it cannot read: " + what);
            return true;
        }
    }

    // --- broken files

    @Test
    void filesThatEndTooEarlyAreRefusedAndLeftAlone() throws IOException {
        List<String> read = new ArrayList<>();
        for (Kind kind : Kind.values()) {
            byte[] whole = sample(kind.sample);
            for (int length = 0; length < whole.length; length += 1 + whole.length / 60) {
                boolean isWholeLine = length > 0 && whole[length - 1] == '\n';
                if (!isRefused(kind, Arrays.copyOf(whole, length), length + " of " + whole.length + " bytes") && !isWholeLine) {
                    read.add(kind + " with " + length + " of " + whole.length);
                }
            }
        }
        assertTrue(read.isEmpty(), read.size() + " cut files were read as if they were whole, and written over: " + read);
    }

    /** What a computer without power can leave behind instead of the content. */
    @Test
    void emptyFilesAreRefusedAndLeftAlone() throws IOException {
        List<String> read = new ArrayList<>();
        for (Kind kind : Kind.values()) {
            for (byte[] content : new byte[][] {{}, new byte[1000], {'\n'}, "\r\n\r\n".getBytes()}) {
                if (!isRefused(kind, content, "empty")) {
                    read.add(kind + " with " + content.length + " bytes");
                }
            }
        }
        assertTrue(read.isEmpty(), "read as a new world: " + read);
    }

    @Test
    void wrongNumbersNeverCrashOrHang() throws IOException {
        Pattern value = Pattern.compile("(?<=[=@\\t| ~;])-?[0-9][0-9.E]*(?=[@\\t| ~;\\r\\n])");
        for (Kind kind : Kind.values()) {
            String whole = new String(sample(kind.sample), StandardCharsets.ISO_8859_1);
            Matcher matcher = value.matcher(whole);
            int count = 0;
            while (matcher.find()) {
                if (count++ > 12 && count % 9 != 0 || count > 60) {
                    continue; // the prices of the past are all alike
                }
                for (String wrong : new String[] {"", "x", "0", "-1", "-9223372036854775808", "9223372036854775807", "NaN", "1e300", "\\u12"}) {
                    isRefused(kind, (whole.substring(0, matcher.start()) + wrong + whole.substring(matcher.end())).getBytes(StandardCharsets.ISO_8859_1),
                        "\"" + matcher.group() + "\" at " + matcher.start() + " is \"" + wrong + "\"");
                }
            }
            assertTrue(count > 2, kind.name());
        }
    }

    @Test
    void linesThatNobodyKnowsAreNoProblem() throws IOException {
        for (Kind kind : Kind.values()) {
            byte[] whole = sample(kind.sample);
            isRefused(kind, (new String(whole, StandardCharsets.ISO_8859_1) + "something.new=1@2\nsomething\nelse\t\t\t\n").getBytes(StandardCharsets.ISO_8859_1), "unknown");
        }
        Path economy = copy("economy-1.13.0.properties");
        Files.writeString(economy, Files.readString(economy) + "from.the.future=1@2\n");
        assertEquals(135_152_58, new Economy(economy).balance(RICH));
    }

    // --- written again

    @Test
    void nothingChangesWhenAFileIsWrittenAgain() throws IOException {
        for (Kind kind : new Kind[] {Kind.HOMES, Kind.CAREERS, Kind.MISSIONS}) {
            Properties before = properties(sample(kind.sample));
            Path file = copy(kind.sample);
            kind.store.open(file);
            Properties after = properties(Files.readAllBytes(file));
            after.keySet().removeIf(key -> key.toString().contains(new UUID(9, 9).toString()));
            assertEquals(before, after, kind.name());
        }
        Path file = copy("economy-1.13.0.properties");
        Properties before = properties(Files.readAllBytes(file));
        Economy economy = new Economy(file);
        economy.switchTimer(RICH);
        economy.switchTimer(RICH);
        economy.save();
        Properties saved = properties(Files.readAllBytes(file));
        Economy again = new Economy(file);
        again.switchTimer(RICH);
        again.switchTimer(RICH);
        again.save();
        assertEquals(saved, properties(Files.readAllBytes(file)));
        // Since 1.14.0, loans know what was borrowed and when, and they raise the limit more than before
        for (Properties each : List.of(before, saved)) {
            each.keySet().removeIf(key -> key.toString().startsWith("limit.") || key.equals("whole-loans-raise-limits"));
            each.replaceAll((key, value) -> key.toString().startsWith("loan.") ? value.toString().split("@", 11).length < 11 ? value
                : value.toString().replaceAll("@[^@]*@[^@]*$", "") : value);
        }
        assertEquals(before, saved);

        file = copy("stocks-1.13.0.properties");
        before = properties(Files.readAllBytes(file));
        Exchange exchange = new Exchange(file);
        economy.earn(LATE, 1_000_000_00, "Test", "paper");
        assertTrue(exchange.buy(economy, LATE, Company.BANK, 1)); // something has to change before it saves
        exchange.sell(economy, LATE, Company.BANK, 1);
        exchange.save();
        // Since 1.17.0, shares split a company into more parts, and older shares are paid back
        Properties after = properties(Files.readAllBytes(file));
        before.replaceAll((key, value) -> key.toString().startsWith("stock.") ? value + "@1" : value);
        assertTrue(before.keySet().removeIf(key -> key.toString().startsWith("shares.")));
        assertTrue(after.keySet().removeIf(key -> key.toString().startsWith("refund.")));
        assertEquals(before, after);
        String text = Files.readString(file);
        new Exchange(file).save();
        assertEquals(text, Files.readString(file));
    }

    /** Whatever stops the game while it writes, the file that was there is whole. */
    @Test
    void aFileIsReplacedInOneStep() throws IOException {
        for (Kind kind : Kind.values()) {
            Path file = copy(kind.sample);
            Files.write(file.resolveSibling(kind.sample + ".tmp"), new byte[] {'h', 'a', 'l'}); // left behind by a crash
            kind.store.open(file);
            kind.store.open(file);
            assertTrue(Files.notExists(file.resolveSibling(kind.sample + ".tmp")), kind.name());
        }
    }

    /** Somebody who leaves every career and has no mission is nobody to write down. */
    @Test
    void aFileWithNobodyInItCanBeRead() throws IOException {
        Path file = dir.resolve("careers.properties");
        Careers careers = new Careers(file);
        careers.join(RICH, Career.MINER);
        careers.leave(RICH, Career.MINER);
        careers.save();
        new Careers(file);
        Files.writeString(file, "#Better Minecraft Mod missions. Money is in cents.\n#Tue Dec 22 11:05:44 CET 2026\n");
        new MissionBoard(file);
        new Careers(file);
        new Homes(file);
        for (Store store : new Store[] {Economy::new, Exchange::new}) { // these always have content
            assertThrows(IOException.class, () -> store.open(file));
        }
    }

    // --- old versions

    /** What the version that wrote the file said about its players at that moment. */
    @Test
    void moneyAndLoansOfAllVersionsAreTheSame() throws IOException {
        Object[][] expected = {
            // version, balance of the rich one, debt and next payment, debt of the late one, overdue
            {"1.4.0", 121_830_97L, 0L, 0L, 0L, 0L},
            {"1.5.0", 127_230_97L, 5_400_00L, 1_800_00L, 12_039_50L, 8_706_18L},
            {"1.5.1", 128_445_95L, 5_400_00L, 1_800_00L, 12_039_50L, 8_706_18L},
            {"1.9.0", 131_681_47L, 9_855_00L, 1_971_00L, 12_463_00L, 9_013_00L},
            {"1.11.0", 134_502_08L, 9_855_00L, 1_971_00L, 12_463_00L, 9_013_00L},
            {"1.12.0", 135_174_98L, 9_855_00L, 1_971_00L, 12_463_00L, 9_013_00L},
            {"1.13.0", 135_152_58L, 9_855_00L, 1_971_00L, 12_463_00L, 9_013_00L}};
        for (Object[] e : expected) {
            String version = (String) e[0];
            Path file = copy("economy-" + version + ".properties");
            Economy economy = new Economy(file);
            assertEquals(e[1], economy.balance(RICH), version);
            assertEquals(e[2], economy.debt(RICH), version);
            assertEquals(e[3], economy.nextPayment(RICH), version);
            assertEquals(e[4], economy.debt(LATE), version);
            assertEquals(e[4], economy.nextPayment(LATE), version);
            assertEquals(e[5], economy.overdue(LATE), version);
            assertEquals(0, economy.balance(POOR), version);
            assertEquals(version.compareTo("1.5.0") <= 0 && !version.startsWith("1.1"), economy.isTimerShown(POOR), version);
            boolean hasLoans = !version.equals("1.4.0");
            if (hasLoans) {
                assertEquals(Economy.DAY, economy.untilPayment(RICH, 48000), version);
                assertEquals(0, economy.credit(RICH), version);
            }
            boolean paidWages = version.equals("1.9.0") || version.equals("1.11.0");
            assertEquals(paidWages || version.startsWith("1.12") || version.startsWith("1.13") ? 1 : 0, economy.missionsFinished(RICH), version);
            assertEquals(!hasLoans ? 0 : version.startsWith("1.5") ? 0 : 1, economy.canPostpone(LATE) ? 1 : 0, version);
            economy.collect(48000);
            assertEquals((long) e[1] + (paidWages ? 750_50 : 0), economy.balance(RICH), version + ": wages that were held back");

            // And on with the new version: the next installment is taken as it was agreed
            economy.save();
            Economy again = new Economy(file);
            long before = again.balance(RICH);
            again.collect(72000);
            assertEquals((long) e[3], before - again.balance(RICH), version);
            again.collect(72000 + 60 * Economy.DAY);
            assertEquals(0, again.debt(RICH), version + ": repaid in the end");
        }
    }

    @Test
    void oldMachinesAreAllStillThere() throws IOException {
        Path file = copy("electricity-1.4.0.tsv");
        List<String> before = Files.readAllLines(file);
        Kind.ELECTRICITY.store.open(file);
        List<String> after = Files.readAllLines(file);
        for (String line : before) {
            assertTrue(after.contains(line) || after.contains(line + "\t0"), "gone: " + line);
        }
        assertEquals(before.size(), after.size());
        PowerGrid grid = new PowerGrid(file);
        for (Machine machine : Machine.values()) {
            assertEquals(before.contains("blueprint\t" + RICH + "\t" + machine.id), grid.hasBlueprint(RICH, machine), machine.id);
        }
    }

    @Test
    void homesAndSharesOfOlderVersionsAreTheSame() throws IOException {
        Homes homes = new Homes(copy("homes-1.13.0.properties"));
        assertEquals(List.of("mine", "home"), new ArrayList<>(homes.of(RICH).keySet()), "the first one stays the first");
        assertEquals(2, homes.bought(RICH));
        assertEquals("-13, 71, 3 in the nether", homes.of(RICH).get("mine").text());
        assertEquals("minecraft:the_end", homes.death(RICH).dimension);
        assertEquals(100_00, homes.back(RICH, 1_000_00), "a tenth of $123.45 is less than the least");
        assertEquals(1, homes.bought(LATE));

        Exchange exchange = new Exchange(copy("stocks-1.13.0.properties"));
        assertEquals(261_12, exchange.price(Company.REDSTONE));
        // Since 1.17.0, older shares are paid back: here 100 of Redstone Dynamics and 7 of Creeper Chemicals
        assertEquals(0, exchange.shares(RICH, Company.REDSTONE));
        Economy economy = new Economy(dir.resolve("refund"));
        long had = economy.balance(RICH);
        assertTrue(exchange.refund(RICH, economy) != null);
        assertTrue(economy.balance(RICH) - had > 27_754_80, "all that they paid");
    }
}
