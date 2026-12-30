package betterminecraft.power;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Electricity is neither made nor lost. Only with machines that do not look at the world around them. */
class PowerFlowTest {
    private static final UUID ALEX = new UUID(0, 1);
    private static final Machine[] KINDS = {Machine.GENERATOR, Machine.GENERATOR, Machine.BIOREACTOR, Machine.LAMP, Machine.LAMP, Machine.SHIELD,
        Machine.SMALL_BATTERY, Machine.MEDIUM_BATTERY, Machine.VAULT, Machine.TELEPORTER, Machine.ELEVATOR, Machine.LINK, Machine.SELLER, Machine.CONDUIT,
        Machine.HUB, Machine.RELAY};

    @TempDir
    Path folder;
    private PowerGrid grid;
    private int x;

    @BeforeEach
    void open() throws Exception {
        grid = new PowerGrid(folder.resolve("electricity.tsv"));
    }

    private Device device(Machine machine, long energy, long fuel) {
        Device device = new Device(machine, new BlockPos(x++, 0, 0), ALEX);
        device.energy = energy;
        device.fuel = fuel;
        device.progress = -1000; // an exporter would need the bank
        return device;
    }

    private void second(List<Device> network, List<Device> links) {
        network.forEach(device -> device.active = false);
        grid.run(null, null, network, links);
    }

    private static long total(List<Device> devices) {
        return devices.stream().mapToLong(device -> device.energy + device.fuel).sum();
    }

    /** What lamps and shields used up in the last second. */
    private static long used(List<Device> devices) {
        return devices.stream().filter(device -> device.machine == Machine.LAMP || device.machine == Machine.SHIELD).mapToLong(device -> device.spent).sum();
    }

    /** Whoever charges something at a battery gets it from all that are connected, first from that one. */
    @Test
    void connectedBatteriesChargeTogether() {
        Device small = device(Machine.LARGE_BATTERY, 7000, 0);
        Device large = device(Machine.MEGA_VAULT, 700_000, 0);
        assertEquals(20_000, PowerGrid.draw(List.of(small, large), 20_000));
        assertEquals(0, small.energy);
        assertEquals(687_000, large.energy);
        assertEquals(687_000, PowerGrid.draw(List.of(small, large), 1_000_000), "no more than there is");
        assertEquals(0, PowerGrid.draw(List.of(small, large), 5));
        assertEquals(-1_500_000, PowerGrid.draw(List.of(small, large), -1_500_000));
        assertEquals(1_000_000, small.energy, "full");
        assertEquals(500_000, large.energy, "and the rest goes on");
        Random random = new Random(3);
        for (int i = 0; i < 20_000; i++) {
            List<Device> all = new ArrayList<>();
            for (Machine kind : new Machine[] {Machine.SMALL_BATTERY, Machine.HUGE_BATTERY, Machine.VAULT}) {
                all.add(device(kind, random.nextInt(4) == 0 ? kind.capacity : (long) (random.nextDouble() * kind.capacity), 0));
            }
            long before = total(all);
            long wanted = random.nextInt(60_000_000) - 30_000_000;
            long room = all.stream().mapToLong(each -> each.machine.capacity - each.energy).sum();
            long moved = PowerGrid.draw(all, wanted);
            assertEquals(before - moved, total(all));
            assertEquals(wanted > 0 ? Math.min(wanted, before) : -Math.min(-wanted, room), moved);
            assertTrue(all.stream().allMatch(each -> each.energy >= 0 && each.energy <= each.machine.capacity));
        }
    }

    @Test
    void nothingIsMadeOrLostInAnyMix() {
        for (int seed = 0; seed < 3000; seed++) {
            Random random = new Random(seed);
            List<List<Device>> networks = new ArrayList<>();
            List<Device> all = new ArrayList<>();
            for (int n = 0; n < 1 + random.nextInt(3); n++) {
                List<Device> network = new ArrayList<>();
                for (int i = 0; i < 1 + random.nextInt(12); i++) {
                    Machine machine = KINDS[random.nextInt(KINDS.length)];
                    long most = machine == Machine.SELLER ? 0 : machine.capacity;
                    Device device = device(machine, random.nextInt(3) == 0 ? most : random.nextInt(3) == 0 ? 0 : (long) (random.nextDouble() * most),
                        machine.burnsFuel() ? 3000 + random.nextInt(7000) : 0);
                    device.enabled = random.nextInt(8) > 0;
                    device.choice = machine == Machine.SELLER && random.nextBoolean() ? "all" : "";
                    network.add(device);
                }
                networks.add(network);
                all.addAll(network);
            }
            List<Device> links = all.stream().filter(device -> device.machine == Machine.LINK && device.enabled).toList();
            for (Device link : links) {
                link.choice = Device.key(all.get(random.nextInt(all.size())).pos);
            }
            for (int second = 0; second < 100; second++) {
                long before = total(all);
                for (List<Device> network : networks) {
                    second(network, links);
                }
                assertEquals(before, total(all) + used(all), "seed " + seed + ", second " + second + ": "
                    + networks.stream().map(network -> network.stream().map(d -> d.machine.id + (d.enabled ? "" : " (off)")).toList()).toList());
                for (Device device : all) {
                    assertTrue(device.energy >= 0 && device.fuel >= 0 && (device.machine == Machine.SELLER || device.energy <= device.machine.capacity),
                        device.machine + " holds " + device.energy);
                }
            }
        }
    }

    @Test
    void theOrderOfTheMachinesDoesNotMatter() {
        for (int seed = 0; seed < 500; seed++) {
            long[] sums = new long[2];
            for (int turn = 0; turn < 2; turn++) {
                Random random = new Random(seed);
                List<Device> network = new ArrayList<>();
                for (int i = 0; i < 10; i++) {
                    Machine machine = KINDS[random.nextInt(KINDS.length)];
                    network.add(device(machine, (long) (random.nextDouble() * machine.capacity / 100), machine.burnsFuel() ? 5000 : 0));
                }
                Collections.shuffle(network, new Random(turn));
                for (int second = 0; second < 50; second++) {
                    second(network, Collections.emptyList());
                }
                sums[turn] = total(network);
            }
            assertEquals(sums[0], sums[1], "seed " + seed);
        }
    }

    @Test
    void tooLittleExactlyEnoughAndTooMuch() {
        List<Device> network = new ArrayList<>(List.of(device(Machine.GENERATOR, 0, 1000)));
        for (int i = 0; i < 15; i++) {
            network.add(device(Machine.LAMP, 0, 0));
        }
        second(network, Collections.emptyList());
        assertEquals(15, used(network));
        assertEquals(985, network.get(0).fuel);
        network.add(device(Machine.LAMP, 0, 0));
        second(network, Collections.emptyList());
        assertEquals(15, used(network), "fifteen of sixteen lamps shine");
        network.removeIf(device -> device.machine == Machine.LAMP && device.spent == 0);
        network.remove(1);
        second(network, Collections.emptyList());
        assertEquals(14, used(network));
        assertEquals(956, network.get(0).fuel, "a generator makes only what is needed");
    }

    @Test
    void coalInAGeneratorIsBurnedToTheLastPiece() {
        Device generator = device(Machine.GENERATOR, 0, 0);
        generator.in.put("coal", 2);
        generator.in.put("charcoal", 1);
        generator.in.put("coal_block", 1);
        assertEquals(1725, generator.allFuel());
        Device battery = device(Machine.SMALL_BATTERY, 0, 0);
        for (int i = 0; i < 115; i++) {
            assertEquals(1725, generator.allFuel() + battery.energy);
            second(new ArrayList<>(List.of(generator, battery)), Collections.emptyList());
            assertEquals(15, generator.made);
        }
        assertEquals(1725, battery.energy);
        assertEquals(0, generator.allFuel());
        assertEquals(0, generator.in.size());
    }

    @Test
    void aGeneratorHoldsEighteenStacks() {
        Device generator = device(Machine.GENERATOR, 0, 0);
        assertEquals(18 * 64, Plants.room(generator, "coal"));
        generator.in.put("charcoal", 1);
        assertEquals(17 * 64, Plants.room(generator, "coal"), "another kind needs a stack of its own");
        generator.in.put("coal", 17 * 64 - 3);
        assertEquals(3, Plants.room(generator, "coal"));
        assertEquals(63, Plants.room(generator, "charcoal"));
        assertEquals(0, Plants.room(generator, "coal_block"));
    }

    @Test
    void everyKindGetsItsShareOfWhatIsSold() {
        Device.Network network = new Device.Network();
        assertEquals(0, network.soldBy(Machine.SOLAR), "nothing is there yet");
        network.produced = 1000;
        for (Object[] kind : new Object[][] {{Machine.SOLAR, 600L, 0L}, {Machine.WATER, 390L, 0L}, {Machine.GENERATOR, 10L, 0L}, {Machine.SELLER, 0L, 500L}}) {
            Device.Group group = new Device.Group();
            group.made = (Long) kind[1];
            group.used = (Long) kind[2];
            network.groups.put((Machine) kind[0], group);
        }
        assertEquals(300, network.soldBy(Machine.SOLAR));
        assertEquals(195, network.soldBy(Machine.WATER));
        assertEquals(5, network.soldBy(Machine.GENERATOR));
        network.groups.get(Machine.SELLER).used = 1500; // a third of it out of batteries
        assertEquals(600, network.soldBy(Machine.SOLAR));
        network.produced = 0;
        assertEquals(0, network.soldBy(Machine.SOLAR));
    }

    @Test
    void fuelIsNotBurnedForAMachineThatNeedsMore() {
        List<Device> network = List.of(device(Machine.GENERATOR, 0, 1000), device(Machine.SHIELD, 0, 0));
        second(new ArrayList<>(network), Collections.emptyList());
        assertEquals(1000, network.get(0).fuel, "15 E per second are not enough for a shield");
        // Together with a battery it works now and then
        Device battery = device(Machine.SMALL_BATTERY, 0, 0);
        List<Device> stored = new ArrayList<>(network);
        stored.add(battery);
        int worked = 0;
        for (int i = 0; i < 50; i++) {
            second(stored, Collections.emptyList());
            worked += network.get(1).active ? 1 : 0;
        }
        assertEquals(15, worked);
        assertEquals(250, network.get(0).fuel);
    }

    @Test
    void batteriesKeepTheExactSum() {
        Random random = new Random(5);
        Machine[] sizes = {Machine.SMALL_BATTERY, Machine.MEDIUM_BATTERY, Machine.LARGE_BATTERY, Machine.HUGE_BATTERY, Machine.VAULT, Machine.MEGA_VAULT};
        for (int i = 0; i < 20_000; i++) {
            List<Device> batteries = new ArrayList<>();
            for (int n = 0; n < 1 + random.nextInt(60); n++) {
                batteries.add(device(sizes[random.nextInt(4)], 0, 0));
            }
            long capacity = batteries.stream().mapToLong(device -> device.machine.capacity).sum();
            long energy = i % 5 == 0 ? capacity : i % 5 == 1 ? random.nextInt(50) : (long) (random.nextDouble() * capacity);
            PowerGrid.store(batteries, energy, capacity);
            assertEquals(energy, batteries.stream().mapToLong(device -> device.energy).sum());
            for (Device device : batteries) {
                assertTrue(device.energy >= 0 && device.energy <= device.machine.capacity, device.machine + " holds " + device.energy);
            }
        }
    }
}
