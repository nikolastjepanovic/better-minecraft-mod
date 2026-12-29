package betterminecraft.client;

import betterminecraft.Compat;
import betterminecraft.blueprint.Picture;
import betterminecraft.shop.BuilderMenu;
import com.mojang.blaze3d.Blaze3D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.Base64TextureProvider2d;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

/** Shows the picture of a blueprint over the upper rows of the window. The server puts it into one of the icons. */
public final class BlueprintPicture {
    private static final int LEFT = 7;
    private static final int TOP = 17;
    private static final int FINE = 2;
    private static final Identifier TEXTURE = Compat.modId("blueprint_picture");

    private static ItemStack last = ItemStack.EMPTY;
    private static String shown = "";

    private BlueprintPicture() {
    }

    /** Shows a folder in the file manager. */
    public static void open(java.nio.file.Path folder) {
        Blaze3D.openPath(folder);
    }

    public static void draw(GuiGraphicsExtractor graphics, AbstractContainerMenu menu, int left, int top) {
        ItemStack stack = menu instanceof ChestMenu && menu.slots.size() > BuilderMenu.PICTURE ? menu.slots.get(BuilderMenu.PICTURE).getItem() : ItemStack.EMPTY;
        String mark = stack == last ? null : stack.isEmpty() ? "" : Compat.mark(stack);
        last = stack;
        if (mark != null) {
            String picture = mark.startsWith(BuilderMenu.PICTURE_MARK) ? mark.substring(BuilderMenu.PICTURE_MARK.length()) : "";
            if (!picture.equals(shown) && !picture.isEmpty()) {
                Minecraft.getInstance().getTextureManager().registerProvider(TEXTURE, new Base64TextureProvider2d(picture));
            }
            shown = picture;
        }
        if (shown.isEmpty()) {
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(left + LEFT, top + TOP);
        graphics.pose().scale(1F / FINE, 1F / FINE);
        graphics.blit(GuiPipeline.TEXTURED, TEXTURE, 0, 0, 0, 0, Picture.WIDTH, Picture.HEIGHT, Picture.WIDTH, Picture.HEIGHT);
        graphics.pose().popMatrix();
    }
}
