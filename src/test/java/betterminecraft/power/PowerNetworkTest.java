package betterminecraft.power;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/** Relays connect everything one player owns, and nothing else. */
class PowerNetworkTest {
    private static final UUID ALEX = new UUID(0, 1);
    private static final UUID STEVE = new UUID(0, 2);
    private int x;

    private Device device(Machine machine, UUID owner) {
        return new Device(machine, new BlockPos(x += 100, 0, 0), owner);
    }

    private static List<Integer> sizes(List<List<Device>> networks) {
        return networks.stream().map(List::size).sorted().collect(Collectors.toList());
    }

    @Test
    void relaysOfOnePlayerJoinTheirNetworks() {
        List<Device> nether = Arrays.asList(device(Machine.RELAY, ALEX), device(Machine.GEOTHERMAL, ALEX));
        List<Device> home = Arrays.asList(device(Machine.LARGE_BATTERY, ALEX), device(Machine.RELAY, ALEX), device(Machine.LAMP, ALEX));
        List<Device> other = Arrays.asList(device(Machine.RELAY, STEVE), device(Machine.LAMP, STEVE));
        List<Device> alone = Collections.singletonList(device(Machine.SOLAR, ALEX));
        assertEquals(Arrays.asList(1, 2, 5), sizes(PowerGrid.join(Arrays.asList(nether, other, home, alone))));

        nether.get(0).enabled = false;
        assertEquals(Arrays.asList(1, 2, 2, 3), sizes(PowerGrid.join(Arrays.asList(nether, other, home, alone))));
    }

    @Test
    void sharedNetworksChainTogether() {
        List<Device> a = Collections.singletonList(device(Machine.RELAY, ALEX));
        List<Device> b = Collections.singletonList(device(Machine.RELAY, STEVE));
        List<Device> both = Arrays.asList(device(Machine.RELAY, ALEX), device(Machine.RELAY, STEVE), device(Machine.RELAY, ALEX));
        List<Device> late = Collections.singletonList(device(Machine.RELAY, ALEX));
        assertEquals(Collections.singletonList(6), sizes(PowerGrid.join(Arrays.asList(a, b, both, late))));
    }

    @Test
    void radarNamesDirections() {
        assertEquals("north", Guard.direction(0, -5));
        assertEquals("north-east", Guard.direction(5, -5));
        assertEquals("south", Guard.direction(0, 5));
        assertEquals("west", Guard.direction(-5, 0));
        assertEquals("north", Guard.direction(-0.1, -5));
    }
}
