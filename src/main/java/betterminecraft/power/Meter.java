package betterminecraft.power;

import betterminecraft.Compat;
import betterminecraft.economy.Money;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The small screens on the free sides of a Grid Exporter: what it sells in this second, and for how much. */
final class Meter extends Device.Job {
    /** How often it looks for screens that are left from a crash, in seconds. */
    private static final int CLEANING = 10;
    /** Where the lower line stands, and how far in front of the block. */
    private static final double HEIGHT = 9.35 / 16;
    private static final double FRONT = 0.5 + 0.012;
    private static final float TEXT_SIZE = 0.34F;

    private record Screen(Shape plate, Shape text) {
        boolean isGone() {
            return plate.isGone() || text.isGone();
        }

        void remove() {
            plate.remove();
            text.remove();
        }
    }

    private final ServerLevel level;
    private final Device device;
    private final Map<Direction, Screen> screens = new EnumMap<>(Direction.class);
    private String shown = "";
    private int seconds;

    private Meter(ServerLevel level, Device device) {
        this.level = level;
        this.device = device;
    }

    /** Called every second, after the network has run. */
    static void update(ServerLevel level, Device device) {
        if (device.job == null) {
            device.job = new Meter(level, device);
        }
        ((Meter) device.job).update();
    }

    private void update() {
        String next = PowerItems.format(device.spent) + "/s\n" + Money.format(PowerGrid.saleCents(device.spent)) + "/s";
        for (Direction side : Direction.Plane.HORIZONTAL) {
            Screen screen = screens.get(side);
            boolean free = level.getBlockState(device.pos.relative(side)).isAir();
            if (screen != null && (!free || screen.isGone())) {
                screen.remove();
                screens.remove(side);
                screen = null;
            }
            if (free && screen == null) {
                screens.put(side, create(side, next));
            } else if (screen != null && !next.equals(shown)) {
                screen.text.show(text(next));
            }
        }
        shown = next;
        if (seconds++ % CLEANING == 0) {
            List<Shape> kept = new ArrayList<>();
            screens.values().forEach(screen -> kept.addAll(List.of(screen.plate, screen.text)));
            Shape.clear(level, device.pos, new AABB(device.pos).inflate(1), kept);
        }
    }

    private Screen create(Direction side, String text) {
        Vec3 middle = Vec3.atCenterOf(device.pos);
        float degrees = switch (side) {
            case EAST -> 90;
            case NORTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
        Shape plate = Shape.model(level, device.pos, "exporter_screen", middle, 0);
        plate.turn(degrees, 1, 0);
        return new Screen(plate, Shape.text(level, device.pos, text(text),
            new Vec3(middle.x + side.getStepX() * FRONT, device.pos.getY() + HEIGHT, middle.z + side.getStepZ() * FRONT), degrees, TEXT_SIZE));
    }

    private static Component text(String text) {
        return Compat.text(text, ChatFormatting.GREEN);
    }

    @Override
    int wanted() {
        return 0;
    }

    @Override
    void tick() {
    }

    @Override
    void stop() {
        screens.values().forEach(Screen::remove);
        screens.clear();
    }
}
