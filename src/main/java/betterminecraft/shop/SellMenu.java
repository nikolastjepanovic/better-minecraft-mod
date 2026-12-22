package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import java.io.IOException;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//? if >=26.1 {
import net.minecraft.world.inventory.ContainerInput;
//?} else {
/*import net.minecraft.world.inventory.ClickType;
*///?}

/** The /sell window: works like a chest, and nothing is sold until the button is clicked. */
final class SellMenu extends ChestMenu {
    /** Slots below this hold the player's items, the row above it holds buttons. */
    private static final int ITEM_SLOTS = 45;
    private static final int SHOP = 45;
    private static final int FILL = 47;
    private static final int CONFIRM = 49;
    private static final int HOTBAR_SIZE = 9;
    private static final int INVENTORY_SLOTS = 36;

    private final SimpleContainer slots;
    private final ServerPlayer player;
    private final MinecraftServer server;
    private final Economy economy;
    private Component status = gray("Closing this window returns your items");

    SellMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy) {
        this(id, inventory, player, server, economy, new SimpleContainer(Screens.SIZE));
        slots.setItem(SHOP, button(Items.OAK_DOOR, Compat.text("Open the shop", ChatFormatting.AQUA)));
        slots.setItem(FILL, button(Items.HOPPER, Compat.text("Add everything", ChatFormatting.AQUA),
            gray("Moves all plain items from your inventory here."),
            gray("Skips your hotbar and anything enchanted, named or damaged.")));
        draw();
        Screens.fillEmpty(slots, ITEM_SLOTS, Screens.SIZE);
    }

    private SellMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, SimpleContainer slots) {
        super(MenuType.GENERIC_9x6, id, inventory, slots, 6);
        this.slots = slots;
        this.player = player;
        this.server = server;
        this.economy = economy;
    }

    //? if >=26.1 {
    @Override
    public void clicked(int slot, int button, ContainerInput type, Player who) {
        if (isButton(slot)) {
            press(slot, type == ContainerInput.PICKUP);
        } else {
            super.clicked(slot, button, type, who);
            draw();
        }
    }
    //?} elif >=1.17 {
    /*@Override
    public void clicked(int slot, int button, ClickType type, Player who) {
        if (isButton(slot)) {
            press(slot, type == ClickType.PICKUP);
        } else {
            super.clicked(slot, button, type, who);
            draw();
        }
    }
    *///?} else {
    /*@Override
    public ItemStack clicked(int slot, int button, ClickType type, Player who) {
        if (isButton(slot)) {
            press(slot, type == ClickType.PICKUP);
            return ItemStack.EMPTY;
        }
        ItemStack result = super.clicked(slot, button, type, who);
        draw();
        return result;
    }
    *///?}

    private static boolean isButton(int slot) {
        return slot >= ITEM_SLOTS && slot < Screens.SIZE;
    }

    private void press(int slot, boolean pressed) {
        if (pressed && slot == SHOP) {
            try {
                Screens.openShop(player, server, null);
            } catch (IOException e) {
                BetterMinecraftMod.LOGGER.error("Could not open the shop", e);
            }
            return;
        }
        if (pressed && slot == FILL) {
            fill();
        } else if (pressed && slot == CONFIRM) {
            confirm();
        }
        draw();
        Compat.resync(this, player);
    }

    /** Shift-clicking something the shop does not buy leaves it where it is. */
    @Override
    public ItemStack quickMoveStack(Player who, int slot) {
        if (slot >= Screens.SIZE && !Goods.canSell(getItems().get(slot))) {
            // The client has already moved it on its own, and before 1.17 the game does not notice the difference.
            Compat.resync(this, player);
            return ItemStack.EMPTY;
        }
        return super.quickMoveStack(who, slot);
    }

    private void fill() {
        Inventory inventory = Compat.inventory(player);
        int target = 0;
        for (int i = HOTBAR_SIZE; i < INVENTORY_SLOTS; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!Goods.isPlain(stack)) {
                continue;
            }
            while (target < ITEM_SLOTS && !slots.getItem(target).isEmpty()) {
                target++;
            }
            if (target == ITEM_SLOTS) {
                break;
            }
            slots.setItem(target, stack.copy());
            inventory.setItem(i, ItemStack.EMPTY);
        }
    }

    private Economy.Quote quote() {
        Economy.Quote quote = economy.quote(Compat.now(server));
        for (int i = 0; i < ITEM_SLOTS; i++) {
            ItemStack stack = slots.getItem(i);
            if (Goods.canSell(stack)) {
                quote.add(Goods.price(stack.getItem()), stack.getCount(), Goods.condition(stack));
            }
        }
        return quote;
    }

    private void confirm() {
        Economy.Quote quote = quote();
        long total = quote.total();
        int count = 0;
        for (int i = 0; i < ITEM_SLOTS; i++) {
            ItemStack stack = slots.getItem(i);
            if (Goods.canSell(stack)) {
                count += stack.getCount();
                slots.setItem(i, ItemStack.EMPTY);
            }
        }
        if (count == 0) {
            status = Compat.text("Put some items in first", ChatFormatting.RED);
            Compat.playSound(player, SoundEvents.VILLAGER_NO, 1);
            return;
        }
        quote.accept(player.getUUID());
        status = Compat.text("Sold " + count + " items for " + Money.format(total), ChatFormatting.GREEN);
        Compat.playSound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2F);
    }

    private void draw() {
        int rejected = 0;
        for (int i = 0; i < ITEM_SLOTS; i++) {
            ItemStack stack = slots.getItem(i);
            if (!stack.isEmpty() && !Goods.canSell(stack)) {
                rejected++;
            }
        }
        Component note = rejected == 0 ? status
            : Compat.text(rejected + " stacks cannot be sold (not traded, or not empty)", ChatFormatting.RED);
        slots.setItem(CONFIRM, button(Items.EMERALD,
            Compat.text("Sell for " + Money.format(quote().total()), ChatFormatting.GREEN),
            Compat.text("Balance: " + Money.format(economy.balance(player.getUUID())), ChatFormatting.GOLD), note));
    }

    @Override
    public void removed(Player who) {
        super.removed(who);
        for (int i = 0; i < ITEM_SLOTS; i++) {
            ItemStack stack = slots.getItem(i);
            slots.setItem(i, ItemStack.EMPTY);
            if (!stack.isEmpty()) {
                Compat.give(player, stack);
            }
        }
    }
}
