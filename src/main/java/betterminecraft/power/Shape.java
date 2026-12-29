package betterminecraft.power;

import betterminecraft.Compat;
import betterminecraft.mixin.BlockDisplayAccess;
import betterminecraft.mixin.DisplayAccess;
import betterminecraft.mixin.ItemDisplayAccess;
import betterminecraft.mixin.TextDisplayAccess;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Beams, frames and small drones that machines show. They are display entities of the game, and nothing can touch them. */
final class Shape {
    /** On everything that is shown, together with the place of the machine. */
    private static final String TAG = "bmm_shape";
    /** Four times as far as usual. */
    private static final float VIEW = 4;

    // Machines make them again, so saved ones would stand around twice when the land is loaded the next time

    private static final class ShownBlock extends Display.BlockDisplay {
        ShownBlock(ServerLevel level) {
            super(EntityTypes.BLOCK_DISPLAY, level);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    private static final class ShownModel extends Display.ItemDisplay {
        ShownModel(ServerLevel level) {
            super(EntityTypes.ITEM_DISPLAY, level);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    private static final class ShownText extends Display.TextDisplay {
        ShownText(ServerLevel level) {
            super(EntityTypes.TEXT_DISPLAY, level);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    private final Display entity;

    private Shape(Display entity) {
        this.entity = entity;
    }

    private static String tag(BlockPos machine) {
        return TAG + "_" + machine.getX() + "_" + machine.getY() + "_" + machine.getZ();
    }

    private static Shape add(ServerLevel level, BlockPos machine, Display display, Vec3 at) {
        DisplayAccess access = (DisplayAccess) display;
        access.betterMinecraftMod$brightness(Brightness.FULL_BRIGHT);
        access.betterMinecraftMod$viewRange(VIEW);
        display.addTag(TAG);
        display.addTag(tag(machine));
        display.setPos(at.x, at.y, at.z);
        return new Shape(display);
    }

    static Shape block(ServerLevel level, BlockPos machine, BlockState state, Vec3 at, int moveTicks) {
        Shape shape = add(level, machine, new ShownBlock(level), at);
        ((DisplayAccess) shape.entity).betterMinecraftMod$moveDuration(moveTicks);
        shape.show(state);
        level.addFreshEntity(shape.entity);
        return shape;
    }

    /** @param model one of our item models */
    static Shape model(ServerLevel level, BlockPos machine, String model, Vec3 at, int moveTicks) {
        Shape shape = add(level, machine, new ShownModel(level), at);
        ((ItemDisplayAccess) shape.entity).betterMinecraftMod$show(Compat.model(PowerItems.droneController(), model));
        ((DisplayAccess) shape.entity).betterMinecraftMod$moveDuration(moveTicks);
        level.addFreshEntity(shape.entity);
        return shape;
    }

    /** A text without a background, which stands on this place. @param degrees 0 to be read from the south */
    static Shape text(ServerLevel level, BlockPos machine, Component text, Vec3 at, float degrees, float size) {
        Shape shape = add(level, machine, new ShownText(level), at);
        ((TextDisplayAccess) shape.entity).betterMinecraftMod$background(0);
        shape.show(text);
        shape.turn(degrees, size, 0);
        level.addFreshEntity(shape.entity);
        return shape;
    }

    void show(Component text) {
        ((TextDisplayAccess) entity).betterMinecraftMod$show(text);
    }

    /** The edges of a box, as beams. */
    static List<Shape> frame(ServerLevel level, BlockPos machine, String model, AABB box, float thickness) {
        List<Shape> edges = new ArrayList<>();
        double[] x = {box.minX, box.maxX};
        double[] y = {box.minY, box.maxY};
        double[] z = {box.minZ, box.maxZ};
        for (int a = 0; a < 2; a++) {
            for (int b = 0; b < 2; b++) {
                edges.add(beam(level, machine, model, new Vec3(x[0], y[a], z[b]), new Vec3(x[1], y[a], z[b]), thickness));
                edges.add(beam(level, machine, model, new Vec3(x[a], y[b], z[0]), new Vec3(x[a], y[b], z[1]), thickness));
                if (y[1] > y[0]) {
                    edges.add(beam(level, machine, model, new Vec3(x[a], y[0], z[b]), new Vec3(x[a], y[1], z[b]), thickness));
                }
            }
        }
        return edges;
    }

    static Shape beam(ServerLevel level, BlockPos machine, String model, Vec3 from, Vec3 to, float thickness) {
        Shape shape = model(level, machine, model, from, 0);
        shape.reach(to, thickness, 0);
        return shape;
    }

    void show(BlockState state) {
        ((BlockDisplayAccess) entity).betterMinecraftMod$show(state);
    }

    boolean isGone() {
        return entity.isRemoved();
    }

    void moveTo(Vec3 at) {
        entity.setPos(at.x, at.y, at.z);
    }

    /** Stretches a model into a beam from where it is to another place. @param ticks how long the change takes */
    void reach(Vec3 to, float thickness, int ticks) {
        Vector3f way = to.subtract(entity.position()).toVector3f();
        float length = Math.max(0.01F, way.length());
        Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), way.normalize(new Vector3f()));
        change(new Transformation(way.mul(0.5F, new Vector3f()), turn, new Vector3f(thickness, thickness, length + thickness), new Quaternionf()), ticks);
    }

    /** Makes a model this large, around where it is. */
    void size(float x, float y, float z, int ticks) {
        change(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(x, y, z), new Quaternionf()), ticks);
    }

    /** Makes a block this small, with its middle where it is. */
    void shrink(float size) {
        change(new Transformation(new Vector3f(-size / 2), new Quaternionf(), new Vector3f(size), new Quaternionf()), 0);
    }

    void turn(float degrees, float size) {
        turn(degrees, size, 5);
    }

    void turn(float degrees, float size, int ticks) {
        change(new Transformation(new Vector3f(), new Quaternionf().rotationY((float) Math.toRadians(degrees)), new Vector3f(size), new Quaternionf()), ticks);
    }

    private void change(Transformation transformation, int ticks) {
        DisplayAccess access = (DisplayAccess) entity;
        access.betterMinecraftMod$duration(ticks);
        access.betterMinecraftMod$delay(0);
        access.betterMinecraftMod$transform(transformation);
    }

    void remove() {
        entity.discard();
    }

    /** Takes away what a machine has shown, also before the world was opened the last time. */
    static void clear(ServerLevel level, BlockPos machine, AABB around) {
        clear(level, machine, around, List.of());
    }

    /** @param kept what stays */
    static void clear(ServerLevel level, BlockPos machine, AABB around, Collection<Shape> kept) {
        for (Display display : level.getEntitiesOfClass(Display.class, around)) {
            if (display.entityTags().contains(tag(machine)) && kept.stream().noneMatch(shape -> shape.entity == display)) {
                display.discard();
            }
        }
    }
}
