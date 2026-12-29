package betterminecraft.power;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What belongs to one network, how large networks may become, and the file of the machines. */
class PowerRangeTest {
    private static final UUID ALEX = new UUID(0, 1);

    private static Device at(Machine machine, int x, int y, int z) {
        return new Device(machine, new BlockPos(x, y, z), ALEX);
    }

    private static Map<BlockPos, Device> map(Device... devices) {
        Map<BlockPos, Device> map = new HashMap<>();
        for (Device device : devices) {
            map.put(device.pos, device);
        }
        return map;
    }

    private static List<Integer> sizes(Device... devices) {
        return PowerGrid.networks(map(devices)).stream().map(List::size).sorted().collect(Collectors.toList());
    }

    @Test
    void conduitsConnectOnSixSidesOnly() {
        assertEquals(List.of(7), sizes(at(Machine.CONDUIT, 0, 0, 0), at(Machine.LAMP, 1, 0, 0), at(Machine.LAMP, -1, 0, 0), at(Machine.LAMP, 0, 1, 0),
            at(Machine.LAMP, 0, -1, 0), at(Machine.LAMP, 0, 0, 1), at(Machine.LAMP, 0, 0, -1)));
        assertEquals(List.of(1, 1, 1), sizes(at(Machine.CONDUIT, 0, 0, 0), at(Machine.LAMP, 1, 1, 0), at(Machine.LAMP, 1, 0, 2)));
        // A loop with a branch, cut once and twice
        Device[] loop = new Device[13];
        for (int i = 0; i < 12; i++) {
            int[][] ring = {{0, 0}, {1, 0}, {2, 0}, {3, 0}, {3, 1}, {3, 2}, {3, 3}, {2, 3}, {1, 3}, {0, 3}, {0, 2}, {0, 1}};
            loop[i] = at(Machine.CONDUIT, ring[i][0], 0, ring[i][1]);
        }
        loop[12] = at(Machine.LAMP, 4, 0, 2);
        assertEquals(List.of(13), sizes(loop));
        assertEquals(List.of(12), sizes(Arrays.copyOfRange(loop, 1, 13)));
        loop[6] = loop[1];
        assertEquals(List.of(12), sizes(loop));
        loop[2] = loop[1];
        assertEquals(List.of(4, 7), sizes(loop));
    }

    @Test
    void hubsReachExactlyAsFarAsTheySay() {
        for (int[] side : new int[][] {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
            Device hub = at(Machine.HUB, 5, 5, 5);
            assertEquals(List.of(2), sizes(hub, at(Machine.LAMP, 5 + 16 * side[0], 5 + 16 * side[1], 5 + 16 * side[2])));
            assertEquals(List.of(1, 1), sizes(hub, at(Machine.LAMP, 5 + 17 * side[0], 5 + 17 * side[1], 5 + 17 * side[2])));
            assertEquals(List.of(2), sizes(hub, at(Machine.HUB, 5 + 64 * side[0], 5 + 64 * side[1], 5 + 64 * side[2])));
            assertEquals(List.of(1, 1), sizes(hub, at(Machine.HUB, 5 + 65 * side[0], 5 + 65 * side[1], 5 + 65 * side[2])));
        }
        // A chain of hubs, and a lamp in the range of two of them
        assertEquals(List.of(5), sizes(at(Machine.SOLAR, 0, 0, 16), at(Machine.HUB, 0, 0, 0), at(Machine.HUB, 64, 0, 0), at(Machine.HUB, 128, 0, 0), at(Machine.LAMP, 128, 16, 0)));
        assertEquals(List.of(3), sizes(at(Machine.HUB, 0, 0, 0), at(Machine.HUB, 30, 0, 0), at(Machine.LAMP, 15, 0, 0)));
    }

    @Test
    void linksReachSixteenBlocks() {
        for (int distance : new int[] {16, 17}) {
            Device link = at(Machine.LINK, 0, 0, 0);
            Device lamp = at(Machine.LAMP, distance, 0, 0);
            link.energy = 100;
            link.choice = Device.key(lamp.pos);
            assertEquals(distance == 16 ? 1 : 0, PowerGrid.receive(List.of(link), lamp, 1, true));
        }
    }

    /** One second of a large network, without the world around it. Printed, because a busy computer is slow. */
    @Test
    void largeNetworks(@TempDir Path folder) throws Exception {
        for (int[] size : new int[][] {{100, 0, 0}, {1000, 0, 0}, {5000, 0, 0}, {5000, 500, 0}, {5000, 500, 100}}) {
            Map<BlockPos, Device> all = new HashMap<>();
            for (int i = 0; i < size[0]; i++) { // rows beside each other, so full of loops
                Device conduit = at(Machine.CONDUIT, i % 100, 64, i / 100);
                all.put(conduit.pos, conduit);
            }
            for (int i = 0; i < size[1]; i++) {
                Device machine = at(i % 5 == 0 ? Machine.SMALL_BATTERY : i % 5 == 1 ? Machine.LINK : Machine.LAMP, i % 100, 65, i / 100 * 2);
                machine.choice = machine.machine == Machine.LINK ? Device.key(machine.pos.east()) : "";
                all.put(machine.pos, machine);
            }
            for (int i = 0; i < size[2]; i++) {
                Device hub = at(Machine.HUB, i % 10 * 60, 70, i / 10 * 60);
                all.put(hub.pos, hub);
            }
            PowerGrid grid = new PowerGrid(folder.resolve("large.tsv"));
            List<Device> links = all.values().stream().filter(device -> device.machine == Machine.LINK).toList();
            long[] best = {Long.MAX_VALUE, Long.MAX_VALUE};
            for (int turn = 0; turn < 40; turn++) {
                long start = System.nanoTime();
                List<List<Device>> networks = PowerGrid.join(PowerGrid.networks(all));
                for (List<Device> network : networks) {
                    grid.run(null, null, network, links);
                }
                long middle = System.nanoTime();
                PowerGrid.powered(Collections.singletonMap("minecraft:overworld", all));
                best[0] = Math.min(best[0], middle - start);
                best[1] = Math.min(best[1], System.nanoTime() - middle);
                assertEquals(all.size(), networks.stream().mapToInt(List::size).sum());
            }
            System.out.printf("%d conduits, %d machines, %d hubs: %.2f ms per second, %.2f ms after a change%n", size[0], size[1], size[2], best[0] / 1e6, best[1] / 1e6);
            assertTrue(best[0] < 50_000_000 && best[1] < 200_000_000, "more than a tick");
        }
    }

    private static final String OWNER = "6b2f0a52-2a43-4f0e-9d0b-6f3f3c0a1b11";

    private static String line(String machine, int x, String name) {
        return "device\tminecraft:overworld\t" + machine + "\t" + x + "\t64\t0\t" + OWNER + "\t0\t0\t\t\t\ton\t" + name + "\t0";
    }

    @Test
    void anyNameCanBeSaved(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("electricity.tsv");
        String smile = new String(Character.toChars(0x1F600));
        Map<String, String> names = new HashMap<>();
        names.put("", "");
        names.put("  Electric Lamp ", "");
        names.put("a\tb\nc\r\u0000d", "abcd");
        names.put("\u00a7cRed", "cRed");
        names.put("x".repeat(80), "x".repeat(30));
        names.put(smile.repeat(20), smile.repeat(15));
        names.put("x" + smile.repeat(20), "x" + smile.repeat(14));
        names.put("Č\ud83d", "Č");
        for (Map.Entry<String, String> name : names.entrySet()) {
            Files.write(file, List.of(line("lamp", 1, "")), StandardCharsets.UTF_8);
            PowerGrid grid = new PowerGrid(file);
            Device lamp = only(grid);
            grid.rename(lamp, name.getKey());
            assertEquals(name.getValue(), lamp.name);
            grid.save();
            assertEquals(name.getValue(), only(new PowerGrid(file)).name);
        }
    }

    @SuppressWarnings("unchecked")
    private static Device only(PowerGrid grid) throws Exception {
        java.lang.reflect.Field field = PowerGrid.class.getDeclaredField("devices");
        field.setAccessible(true);
        return ((Map<String, Map<BlockPos, Device>>) field.get(grid)).get("minecraft:overworld").values().iterator().next();
    }

    @Test
    void doubledAndUnknownMachinesDoNoHarm(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("electricity.tsv");
        Files.write(file, List.of("# Better Minecraft Mod electricity", line("lamp", 1, "First"), line("generator", 1, "Second"),
            line("machine_of_tomorrow", 2, ""), "something else", "", "blueprint\t" + OWNER + "\tmachine_of_tomorrow"), StandardCharsets.UTF_8);
        PowerGrid grid = new PowerGrid(file);
        assertEquals("Second", only(grid).name, "one place has one machine");
        grid.addBlueprint(UUID.fromString(OWNER), Machine.GENERATOR);
        grid.save();
        assertEquals(1, Files.readAllLines(file).stream().filter(line -> line.startsWith("device")).count());
    }
}
