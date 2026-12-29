package betterminecraft.power;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/** Settings that a damaged save file has made impossible do not stop the world: this one machine begins anew. */
class DamagedSettingsTest {
    private static Device device(Machine machine, String choice) {
        Device device = new Device(machine, new BlockPos(1, 2, 3), new UUID(1, 2));
        device.choice = choice;
        return device;
    }

    @Test
    void builderStation() {
        Builder.Settings fresh = Builder.Settings.of(device(Machine.BUILDER, ""));
        for (String choice : List.of("run;clear;x;0;plain;1;2;3;design:cottage", "run;clear;2;0;plain;1;;3;design:cottage", ";;;;;;;;", "run;clear;2;0;plain;1;2;3",
                "run;clear;999;0;plain;1;2;3;design:cottage", "run;clear;-1;0;plain;1;2;3;design:cottage", "run;clear;99999999999;0;plain;1;2;3;design:cottage",
                "run;clear;2;0;plain;2147483647;2;3;design:cottage", "run;clear;2;0;plain;1;2;-2147483648;design:cottage", "nonsense")) {
            assertEquals(fresh, Builder.Settings.of(device(Machine.BUILDER, choice)), choice);
        }
        for (String choice : List.of("run;clear;8;3;mirror;-29000000;-60;29000000;a house;with a sign.nbt", "stop;keep;1;0;plain;0;0;0;")) {
            assertEquals(choice, Builder.Settings.of(device(Machine.BUILDER, choice)).toString());
        }
    }

    @Test
    void laserDrill() {
        Drill.Settings fresh = Drill.Settings.of(device(Machine.DRILL, ""));
        for (String choice : List.of("x,10,all,run", "5,,all,run", "5,10,all", "2000000000,10,all,run", "-5,10,all,run", "4,10,all,run", "5,-40,all,run", "5,1000000,all,run", ",,,", "nonsense")) {
            assertEquals(fresh, Drill.Settings.of(device(Machine.DRILL, choice)), choice);
        }
        for (int size : Drill.SIZES) {
            for (int speed : Drill.SPEEDS) {
                String choice = size + "," + speed + ",ores,run";
                assertEquals(choice, Drill.Settings.of(device(Machine.DRILL, choice)).toString());
            }
        }
    }
}
