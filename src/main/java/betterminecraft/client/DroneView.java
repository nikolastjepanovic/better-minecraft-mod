package betterminecraft.client;

import betterminecraft.Compat;
import betterminecraft.power.Drone;
import betterminecraft.power.PowerItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** What a player sees and does as a {@link Drone}, and what drones and the bodies of their players look like. */
public final class DroneView {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFB8C4CC;
    private static final int GREEN = 0xFF5CFF7A;
    private static final int RED = 0xFFFF5548;
    private static final int LOW_PERCENT = 10;
    /** Seconds the controls are shown. */
    private static final int HELP = 12;

    /** The size of the model in blocks, and how far apart its rotors are from the middle. */
    private static final float SIZE = 0.75F;
    private static final float ROTOR = 6 / 16F;
    private static final float ROTOR_HEIGHT = 2 / 16F;
    private static ItemStack body;
    private static ItemStack rotor;

    private static boolean wasFlying;
    private static boolean pressed;
    private static long started;
    private static DroneSound sound;

    private DroneView() {
    }

    // --- keys

    /** Before the game looks at the keys. A drone has no hands, and the only click it knows is the one that ends the flight. */
    public static void keys(Minecraft client) {
        LocalPlayer player = client.player;
        boolean flying = Drone.isFlying(player);
        if (flying != wasFlying) {
            wasFlying = flying;
            pressed = true;
            started = System.nanoTime();
        }
        Options options = client.options;
        if (!flying) {
            pressed &= options.keyUse.isDown();
            return;
        }
        if (sound == null || sound.isStopped()) {
            sound = new DroneSound(player);
            client.getSoundManager().play(sound);
        }
        boolean stop = false;
        while (options.keyUse.consumeClick()) {
            stop = true;
        }
        for (KeyMapping key : new KeyMapping[] {options.keyAttack, options.keyPickItem, options.keyDrop, options.keySwapOffhand, options.keyInventory}) {
            while (key.consumeClick()) {
                continue;
            }
        }
        for (KeyMapping key : options.keyHotbarSlots) {
            while (key.consumeClick()) {
                continue;
            }
        }
        if (stop) {
            player.connection.send(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 0, player.getYRot(), player.getXRot()));
        }
    }

    /** While flying, and after landing until the button is released. Otherwise a long press would start the drone again. */
    public static boolean blocksClicks(Minecraft client) {
        return pressed || Drone.isFlying(client.player);
    }

    public static boolean isFlying() {
        return Drone.isFlying(Minecraft.getInstance().player);
    }

    // --- display

    public static void drawDisplay(GuiGraphicsExtractor graphics, Font font) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int left = width / 12;
        int top = height / 10;
        int right = width - left;
        int bottom = height - top;
        corner(graphics, left, top, 1, 1);
        corner(graphics, right, top, -1, 1);
        corner(graphics, left, bottom, 1, -1);
        corner(graphics, right, bottom, -1, -1);
        int x = width / 2;
        int y = height / 2;
        graphics.fill(x - 8, y, x - 3, y + 1, WHITE);
        graphics.fill(x + 4, y, x + 9, y + 1, WHITE);
        graphics.fill(x, y - 8, x + 1, y - 3, WHITE);
        graphics.fill(x, y + 4, x + 1, y + 9, WHITE);

        long energy = 0;
        BlockPos home = null;
        Inventory inventory = Compat.inventory(player);
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof Drone && home == null) {
                energy = PowerItems.energy(stack);
                home = PowerItems.home(stack);
            }
        }
        int percent = (int) (energy * 100 / Drone.CAPACITY);
        int color = percent < LOW_PERCENT ? RED : GREEN;
        left += 8;
        top += 8;
        right -= 8;
        bottom -= 16;
        graphics.outline(left, top, 24, 10, WHITE);
        graphics.fill(left + 24, top + 3, left + 26, top + 7, WHITE);
        graphics.fill(left + 2, top + 2, left + 2 + Math.max(1, percent / 5), top + 8, color);
        graphics.text(font, percent + "%", left + 31, top + 1, color);
        long seconds = energy / Drone.USE;
        graphics.text(font, String.format(Locale.ROOT, "%d:%02d left", seconds / 60, seconds % 60), left, top + 15, GRAY);

        Vec3 at = player.position();
        if (home != null) {
            double away = Math.hypot(at.x - home.getX() - 0.5, at.z - home.getZ() - 0.5);
            rightText(graphics, font, "Distance " + Math.round(away) + " m", right, top + 1, WHITE);
            rightText(graphics, font, String.format(Locale.ROOT, "Height %+d m", Math.round(at.y - home.getY())), right, top + 13, GRAY);
        }
        Vec3 speed = new Vec3(at.x - player.xo, at.y - player.yo, at.z - player.zo);
        graphics.text(font, Math.round(speed.length() * 20) + " m/s", left, bottom, WHITE);
        rightText(graphics, font, Math.round(Math.floor(at.x)) + " " + Math.round(Math.floor(at.y)) + " " + Math.round(Math.floor(at.z)), right, bottom, WHITE);
        Options options = client.options;
        if (System.nanoTime() - started < HELP * 1_000_000_000L) {
            graphics.centeredText(font, name(options.keyUp) + " " + name(options.keyLeft) + " " + name(options.keyDown) + " " + name(options.keyRight)
                + " fly   " + name(options.keyJump) + " up   " + name(options.keyShift) + " down   " + name(options.keySprint) + " faster", x, bottom - 12, GRAY);
        }
        graphics.centeredText(font, name(options.keyUse) + ": back to your body", x, bottom, WHITE);
    }

    private static String name(KeyMapping key) {
        return key.getTranslatedKeyMessage().getString();
    }

    private static void rightText(GuiGraphicsExtractor graphics, Font font, String text, int right, int y, int color) {
        graphics.text(font, text, right - font.width(text), y, color);
    }

    private static void corner(GuiGraphicsExtractor graphics, int x, int y, int across, int down) {
        graphics.fill(Math.min(x, x + 18 * across), Math.min(y, y + down), Math.max(x, x + 18 * across), Math.max(y, y + down), WHITE);
        graphics.fill(Math.min(x, x + across), Math.min(y, y + 18 * down), Math.max(x, x + across), Math.max(y, y + 18 * down), WHITE);
    }

    // --- models

    private static LivingEntity entity(AvatarRenderState state) {
        Minecraft client = Minecraft.getInstance();
        return client.level != null && client.level.getEntity(state.id) instanceof LivingEntity entity ? entity : null;
    }

    private static ItemStack model(String name) {
        ItemStack stack = new ItemStack(PowerItems.droneController());
        stack.set(DataComponents.ITEM_MODEL, Compat.modId(name));
        return stack;
    }

    /** Draws a drone in place of its player. Returns whether this is one. */
    public static boolean draw(AvatarRenderState state, PoseStack pose, SubmitNodeCollector nodes) {
        if (!(entity(state) instanceof Player player) || !Drone.isFlying(player)) {
            return false;
        }
        if (body == null) {
            body = model("drone_body");
            rotor = model("drone_rotor");
        }
        float yaw = state.bodyRot + state.yRot;
        Vec3 speed = player.getDeltaMovement();
        double angle = Math.toRadians(yaw);
        double ahead = -speed.x * Math.sin(angle) + speed.z * Math.cos(angle);
        double aside = speed.x * Math.cos(angle) + speed.z * Math.sin(angle);
        pose.pushPose();
        pose.translate(0, 0.35F, 0);
        pose.rotateDegrees(Axis.YP, 180 - yaw);
        pose.rotateDegrees(Axis.XP, (float) Math.clamp(-30 * ahead, -25, 25));
        pose.rotateDegrees(Axis.ZP, (float) Math.clamp(30 * aside, -25, 25));
        pose.scale(SIZE, SIZE, SIZE);
        submit(body, pose, nodes, state);
        for (int i = 0; i < 4; i++) {
            pose.pushPose();
            pose.translate(i % 2 == 0 ? ROTOR : -ROTOR, ROTOR_HEIGHT, i < 2 ? ROTOR : -ROTOR);
            pose.rotateDegrees(Axis.YP, state.ageInTicks * (i == 0 || i == 3 ? 67 : -67) % 360 + 45 * i);
            submit(rotor, pose, nodes, state);
            pose.popPose();
        }
        pose.popPose();
        return true;
    }

    private static void submit(ItemStack stack, PoseStack pose, SubmitNodeCollector nodes, AvatarRenderState state) {
        Minecraft client = Minecraft.getInstance();
        ItemStackRenderState item = new ItemStackRenderState();
        client.getItemModelResolver().updateForTopItem(item, stack, ItemDisplayContext.NONE, client.level, null, 0);
        item.submit(pose, nodes, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
    }

    /** Somebody with the controller holds it in both hands. */
    public static boolean holdsController(AvatarRenderState state) {
        LivingEntity entity = entity(state);
        return entity != null && entity.getMainHandItem().getItem() == PowerItems.droneController();
    }

    public static void hold(ModelPart right, ModelPart left) {
        right.xRot = -0.95F;
        right.yRot = -0.35F;
        right.zRot = 0;
        left.xRot = -0.95F;
        left.yRot = 0.35F;
        left.zRot = 0;
    }
}
