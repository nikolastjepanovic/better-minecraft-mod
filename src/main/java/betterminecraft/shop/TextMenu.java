package betterminecraft.shop;

import betterminecraft.Compat;
import java.util.Collections;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Uses the text field of an anvil to ask for a text. Costs nothing and takes no items. */
final class TextMenu extends AnvilMenu {
    private static final int RESULT = 2;

    private final ServerPlayer player;
    private final MinecraftServer server;
    private final String hint;
    private final Consumer<String> then;
    private String text;

    TextMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, String text, String hint, Consumer<String> then) {
        super(id, inventory, ContainerLevelAccess.NULL);
        this.player = player;
        this.server = server;
        this.text = text;
        this.hint = hint;
        this.then = then;
        getSlot(0).set(Compat.icon(new ItemStack(Items.NAME_TAG), Compat.text(text), Collections.emptyList()));
        createResult();
    }

    /** Called for every letter the player types. */
    @Override
    public boolean setItemName(String name) {
        text = name;
        createResult();
        return true;
    }

    @Override
    public void createResult() {
        if (text != null) { // null while the constructor of the anvil runs
            getSlot(RESULT).set(Compat.icon(new ItemStack(Items.NAME_TAG),
                Compat.text(text.trim().isEmpty() ? " " : text, ChatFormatting.GREEN),
                Collections.singletonList(Screens.gray(hint))));
            broadcastChanges();
        }
    }

    @Override
    public void clicked(int slot, int button, ContainerInput type, Player who) {
        click(slot);
    }

    private void click(int slot) {
        if (slot == RESULT) {
            String typed = text.trim();
            Compat.openAfterClick(server, () -> then.accept(typed));
        }
        Compat.resync(this, player);
    }

    @Override
    public boolean stillValid(Player who) {
        return true;
    }

    /** The name tags are only pictures, so they must not end up in the inventory. */
    @Override
    public void removed(Player who) {
        text = null;
        for (int i = 0; i <= RESULT; i++) {
            getSlot(i).set(ItemStack.EMPTY);
        }
        super.removed(who);
    }
}
