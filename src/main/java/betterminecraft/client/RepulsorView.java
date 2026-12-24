package betterminecraft.client;

import betterminecraft.Compat;
import betterminecraft.power.PowerItems;
import betterminecraft.power.Repulsor;
import betterminecraft.power.Suit;
import betterminecraft.power.SuitPiece;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

/** What a player sees of the {@link Repulsor}: the arm of the suit, that rises to shoot, the light in its palm, and the beam. */
public final class RepulsorView {
    private static final Identifier SUIT = Compat.modId("textures/entity/equipment/humanoid/power_suit.png");
    private static final Identifier GLOW = Compat.modId("textures/entity/repulsor_glow.png");
    /** Ticks between two shots, a little more than the server demands. */
    private static final int PAUSE = 12;
    private static final int LIGHT = 0xF000F0;
    private static final float ELBOW = 0.65F;
    /** Armor is too wide for the view of the first person. */
    private static final float SLIM = 0.88F;
    // Seconds after a shot
    private static final float RISEN = 0.06F;
    private static final float LOWERING = 0.7F;
    private static final float LOWERED = 1;
    private static final float BEAM = 0.22F;

    private static final Map<ModelLayerLocation, ModelPart> SLEEVES = new HashMap<>();
    private static long pressed;
    private static long shot = System.nanoTime() - 10_000_000_000L;
    private static float before;
    private static float distance;

    private RepulsorView() {
    }

    /** The player clicked with an empty hand, and nothing else happened. */
    public static void press(Minecraft client) {
        Player player = client.player;
        if (!player.getMainHandItem().isEmpty() || player.isSpectator() || !Suit.isComplete(player)) {
            return;
        }
        long now = client.level.getGameTime();
        if (now >= pressed && now - pressed < PAUSE) {
            return;
        }
        pressed = now;
        if (PowerItems.repulsor(player.getItemBySlot(EquipmentSlot.CHEST)) >= Repulsor.USE) {
            before = raised();
            shot = System.nanoTime();
            distance = (float) player.pick(Repulsor.RANGE, 1, false).getLocation().distanceTo(player.getEyePosition(1));
        }
        client.gameMode.useItem(player, InteractionHand.MAIN_HAND); // the game itself does not tell the server about empty hands
    }

    private static float seconds() {
        return (System.nanoTime() - shot) / 1e9F;
    }

    /** From 0, the arm hangs, to 1, it points at the target. */
    public static float raised() {
        float time = seconds();
        float raised = time < RISEN ? before + (1 - before) * time / RISEN : Math.clamp((LOWERED - time) / (LOWERED - LOWERING), 0, 1);
        return raised * raised * (3 - 2 * raised);
    }

    private static float recoil() {
        return (float) Math.exp(-seconds() * 9);
    }

    private static boolean isWearing(Player player) {
        ItemStack stack = player == null ? ItemStack.EMPTY : player.getItemBySlot(EquipmentSlot.CHEST);
        return !stack.isEmpty() && stack.getItem() instanceof SuitPiece;
    }

    /** Moves the arm of the first person towards the middle of the screen. */
    public static void raise(PoseStack pose, HumanoidArm arm) {
        float raised = raised();
        if (raised > 0) {
            float side = arm == HumanoidArm.RIGHT ? 1 : -1;
            pose.translate(-0.22F * side * raised, 0.3F * raised, -0.2F * raised + 0.12F * recoil());
            pose.translate(ELBOW * side, -ELBOW, -ELBOW);
            pose.rotateDegrees(Axis.XP, -25 * raised);
            pose.translate(-ELBOW * side, ELBOW, ELBOW);
        }
    }

    /** Puts the sleeve and glove of the suit over the arm of the first person. */
    public static void draw(PoseStack pose, SubmitNodeCollector nodes, int light, HumanoidArm arm, PlayerModelType model) {
        Minecraft client = Minecraft.getInstance();
        if (!isWearing(client.player)) {
            return;
        }
        boolean right = arm == HumanoidArm.RIGHT;
        ModelPart part = SLEEVES.computeIfAbsent((model == PlayerModelType.SLIM ? ModelLayers.PLAYER_SLIM_ARMOR : ModelLayers.PLAYER_ARMOR).chest(),
            client.getEntityModels()::bakeLayer).getChild(right ? "right_arm" : "left_arm");
        part.zRot = right ? 0.1F : -0.1F; // like the arm inside
        part.xScale = SLIM;
        part.zScale = SLIM;
        nodes.submitModelPart(part, pose, RenderTypes.armorCutoutNoCull(SUIT), light, OverlayTexture.NO_OVERLAY, null);
        if (arm != client.player.getMainArm() || raised() == 0) {
            return;
        }
        pose.pushPose();
        part.translateAndRotate(pose);
        Vector3f palm = pose.last().pose().transformPosition((right ? -1 : 1) / 16F, 11.5F / 16, 0, new Vector3f());
        pose.popPose();
        float time = seconds();
        float glow = 0.35F * raised() + recoil();
        nodes.submitCustomGeometry(new PoseStack(), RenderTypes.eyes(GLOW), (at, out) -> {
            flare(out, palm, 0.35F + 0.35F * recoil(), color(0x7FDFFF, glow));
            flare(out, palm, 0.14F + 0.12F * recoil(), color(0xFFFFFF, glow * 1.5F));
            if (time < BEAM) {
                float fade = 1 - time / BEAM;
                Vector3f target = new Vector3f(0, 0, -Math.max(2, distance));
                beam(out, palm, target, 0.16F * fade, color(0x55CCFF, fade));
                beam(out, palm, target, 0.06F * fade, color(0xFFFFFF, fade));
            }
        });
    }

    private static int color(int rgb, float strength) {
        return Math.round(255 * Math.clamp(strength, 0, 1)) << 24 | rgb;
    }

    private static void flare(VertexConsumer out, Vector3f at, float size, int color) {
        corner(out, at.x - size, at.y - size, at.z, color, 0, 1);
        corner(out, at.x + size, at.y - size, at.z, color, 1, 1);
        corner(out, at.x + size, at.y + size, at.z, color, 1, 0);
        corner(out, at.x - size, at.y + size, at.z, color, 0, 0);
    }

    /** A ribbon that is turned towards the eye. */
    private static void beam(VertexConsumer out, Vector3f from, Vector3f to, float width, int color) {
        Vector3f side = new Vector3f(to).sub(from).cross(from).normalize().mul(width);
        corner(out, to.x - side.x, to.y - side.y, to.z - side.z, color, 0, 0.5F);
        corner(out, to.x + side.x, to.y + side.y, to.z + side.z, color, 1, 0.5F);
        corner(out, from.x + side.x, from.y + side.y, from.z + side.z, color, 1, 0.5F);
        corner(out, from.x - side.x, from.y - side.y, from.z - side.z, color, 0, 0.5F);
    }

    private static void corner(VertexConsumer out, float x, float y, float z, int color, float u, float v) {
        out.addVertex(x, y, z, color, u, v, OverlayTexture.NO_OVERLAY, LIGHT, 0, 0, 1);
    }
}
