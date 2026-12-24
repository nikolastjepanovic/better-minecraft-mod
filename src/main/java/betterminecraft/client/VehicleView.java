package betterminecraft.client;

import betterminecraft.vehicle.ElectricVehicle;
import betterminecraft.vehicle.Helicopter;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.levelgen.Heightmap;

/** The instruments of an {@link ElectricVehicle}. */
public final class VehicleView {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFB8C4CC;
    private static final int GREEN = 0xFF5CFF7A;
    private static final int RED = 0xFFFF5548;
    private static final int LOW_PERCENT = 10;
    /** Seconds the controls are shown. */
    private static final int HELP = 12;

    private static ElectricVehicle last;
    private static long started;
    private static VehicleSound sound;

    private VehicleView() {
    }

    public static void tick(Minecraft client) {
        ElectricVehicle vehicle = client.player.getVehicle() instanceof ElectricVehicle electric ? electric : null;
        if (vehicle != last) {
            last = vehicle;
            started = System.nanoTime();
            if (vehicle != null) {
                client.player.setYRot(((VehicleEntity) vehicle).getYRot());
                client.player.setXRot(0);
            }
        }
        if (vehicle != null && (sound == null || sound.isStopped() || sound.vehicle != vehicle)) {
            sound = new VehicleSound((VehicleEntity) vehicle);
            client.getSoundManager().play(sound);
        }
    }

    public static void drawDisplay(GuiGraphicsExtractor graphics, Font font) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (!(player.getVehicle() instanceof ElectricVehicle vehicle)) {
            return;
        }
        VehicleEntity entity = (VehicleEntity) vehicle;
        int left = graphics.guiWidth() - 96;
        int bottom = graphics.guiHeight() - 8;
        int percent = (int) Math.ceil(vehicle.energy() * 100.0 / vehicle.kind().capacity);
        int color = percent < LOW_PERCENT ? RED : GREEN;
        boolean flies = vehicle instanceof Helicopter;
        int height = flies ? 52 : 40;
        graphics.fill(left - 4, bottom - height, left + 92, bottom + 4, 0x80101418);
        int y = bottom - height + 5;
        graphics.outline(left, y, 24, 10, WHITE);
        graphics.fill(left + 24, y + 3, left + 26, y + 7, WHITE);
        graphics.fill(left + 2, y + 2, left + 2 + Math.max(1, percent / 5), y + 8, color);
        graphics.text(font, percent + "%", left + 31, y + 1, color);
        long seconds = vehicle.energy() / vehicle.kind().use;
        graphics.text(font, String.format(Locale.ROOT, "%d:%02d left", seconds / 60, seconds % 60), left, y + 15, GRAY);
        double speed = Math.sqrt(entity.distanceToSqr(entity.xo, entity.yo, entity.zo)) * 20;
        graphics.text(font, Math.round(speed) + " m/s", left, y + 27, WHITE);
        if (flies) {
            int ground = entity.level().getHeight(Heightmap.Types.MOTION_BLOCKING, entity.blockPosition());
            graphics.text(font, "Height " + Math.max(0, Math.round(entity.getY() - ground)) + " m", left, y + 38, WHITE);
        }
        Options options = client.options;
        if (System.nanoTime() - started < HELP * 1_000_000_000L) {
            String text = flies ? name(options.keyJump) + " up   " + name(options.keyShift) + " down and out   " + name(options.keyUp) + " " + name(options.keyLeft)
                + " " + name(options.keyDown) + " " + name(options.keyRight) + " fly   " + name(options.keySprint) + " faster"
                : name(options.keyUp) + " " + name(options.keyLeft) + " " + name(options.keyDown) + " " + name(options.keyRight) + " drive   " + name(options.keyShift) + " out";
            int x = graphics.guiWidth() / 2;
            graphics.fill(x - font.width(text) / 2 - 4, 6, x + font.width(text) / 2 + 4, 20, 0x80101418);
            graphics.centeredText(font, text, x, 9, WHITE);
        }
        if (percent == 0) {
            graphics.centeredText(font, "The battery is empty. Carry a portable battery, or use a Battery Station", graphics.guiWidth() / 2, 26, RED);
        }
    }

    private static String name(KeyMapping key) {
        return key.getTranslatedKeyMessage().getString();
    }
}
