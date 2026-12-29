package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.blueprint.Blueprint;
import betterminecraft.blueprint.Designs;
import betterminecraft.blueprint.Library;
import betterminecraft.blueprint.Picture;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.economy.Price;
import betterminecraft.power.Builder;
import betterminecraft.power.Device;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.PowerItems;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The window of a Builder Station: the blueprint, its place, its material, and the button that starts the drones. */
public final class BuilderMenu extends WorkMenu {
    /** The icon that carries the picture of the building for the client. */
    public static final int PICTURE = 45;
    public static final String PICTURE_MARK = "picture:";

    private static final int PAGE = 45;
    private static final int BACK = 45;
    // On the first page
    private static final int CHOOSE = 36;
    private static final int MATERIAL = 37;
    private static final int PLACE = 38;
    private static final int CLEAR = 40;
    private static final int DRONES = 41;
    private static final int GO = 44;
    private static final int PROGRESS = 53;
    // On the page for the place
    private static final int NORTH = 36;
    private static final int SOUTH = 37;
    private static final int WEST = 38;
    private static final int EAST = 39;
    private static final int UP = 40;
    private static final int DOWN = 41;
    private static final int TURN = 42;
    private static final int MIRROR = 43;
    private static final int HERE = 44;
    // On the lists
    private static final int FOLDER = 47;
    private static final int BUY = 47;
    private static final int BEFORE = 46;
    private static final int NEXT = 53;
    private static final int FAR = 10;

    private enum Page { MAIN, LIST, MATERIAL, PLACE }

    private Page page;
    private int number;
    private List<String> files = new ArrayList<>();
    /** Drawn once for each building and direction. */
    private Blueprint drawn;
    private String picture = "";

    BuilderMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, PowerGrid grid, Device device) {
        super(id, inventory, player, server, economy, grid, device, "Put the material into the chests beside it");
        page = builder().plan() == null ? Page.LIST : Page.MAIN;
        redraw();
    }

    private Builder builder() {
        return Builder.of(level(), device);
    }

    @Override
    protected boolean hasName() {
        return page == Page.MAIN;
    }

    @Override
    protected int firstFilled() {
        return (page == Page.MAIN || page == Page.PLACE) && !picture.isEmpty() ? 36 : 0;
    }

    // --- clicks

    @Override
    protected void press(int slot, boolean left, boolean shift) {
        if (page == Page.MAIN) {
            pressMain(slot, left);
        } else if (slot == BACK) {
            page = Page.MAIN;
        } else if (page == Page.PLACE) {
            pressPlace(slot, shift);
        } else if (slot == BEFORE || slot == NEXT) {
            number += slot == NEXT ? 1 : -1;
        } else if (page == Page.LIST) {
            pressList(slot);
        } else if (slot == BUY) {
            buy();
        }
    }

    private void go(Page next) {
        page = next;
        number = 0;
    }

    private void pressMain(int slot, boolean left) {
        Builder builder = builder();
        Builder.Settings now = builder.settings();
        if (slot == CHOOSE) {
            if (now.running()) {
                fail("Stop the drones first");
            } else {
                go(Page.LIST);
            }
        } else if (builder.plan() == null) {
            return;
        } else if (slot == MATERIAL) {
            go(Page.MATERIAL);
        } else if (slot == PLACE) {
            if (now.running()) {
                fail("Stop the drones first");
            } else {
                go(Page.PLACE);
            }
        } else if (slot == CLEAR) {
            builder.change(grid, now.with(!now.clearing(), now.drones()));
        } else if (slot == DRONES) {
            builder.change(grid, now.with(now.clearing(), Math.floorMod(now.drones() - 1 + (left ? 1 : -1), Builder.MOST_DRONES) + 1));
        } else if (slot == GO) {
            builder.change(grid, now.running(!now.running()));
            succeed(now.running() ? Compat.text("Stopped", ChatFormatting.YELLOW) : Compat.text("The drones are on their way", ChatFormatting.GREEN));
        }
    }

    private void pressPlace(int slot, boolean shift) {
        Builder builder = builder();
        Builder.Settings now = builder.settings();
        int step = shift ? FAR : 1;
        if (builder.plan() == null || now.running()) {
            fail("Stop the drones first");
            return;
        }
        Builder.Settings next = switch (slot) {
            case NORTH -> now.at(now.x(), now.y(), now.z() - step);
            case SOUTH -> now.at(now.x(), now.y(), now.z() + step);
            case WEST -> now.at(now.x() - step, now.y(), now.z());
            case EAST -> now.at(now.x() + step, now.y(), now.z());
            case UP -> now.at(now.x(), now.y() + step, now.z());
            case DOWN -> now.at(now.x(), now.y() - step, now.z());
            case TURN -> now.turned(now.turns() + 1 & 3, now.mirrored());
            case MIRROR -> now.turned(now.turns(), !now.mirrored());
            case HERE -> builder.place(player.getDirection(), player.blockPosition(), 3);
            default -> null;
        };
        if (next != null) {
            builder.change(grid, next);
        }
    }

    private void pressList(int slot) {
        if (slot == FOLDER) {
            openFolder();
            return;
        }
        String name = null;
        if (slot >= 0 && slot < Designs.values().length && number == 0) {
            name = Library.BUILT_IN + Designs.values()[slot].id;
        } else if (slot >= 9 && slot < PAGE && number * 36 + slot - 9 < files.size()) {
            name = files.get(number * 36 + slot - 9);
        }
        if (name == null) {
            return;
        }
        Builder builder = builder();
        builder.choose(grid, name, player.getDirection());
        if (builder.plan() == null) {
            fail(builder.status());
        } else {
            go(Page.MAIN);
            succeed(Compat.text("The blue frame shows where it will stand", ChatFormatting.GREEN));
        }
    }

    /** Only in singleplayer, where the server runs on the computer of the player. */
    private void openFolder() {
        if (server.isDedicatedServer()) {
            fail("The folder is on the server: blueprints");
            return;
        }
        try {
            java.nio.file.Files.createDirectories(Library.folder());
            betterminecraft.client.BlueprintPicture.open(Library.folder());
            succeed(Compat.text("Put .nbt, .schem or .litematic files into this folder", ChatFormatting.GREEN));
        } catch (java.io.IOException | RuntimeException e) {
            fail("Open this folder yourself: " + Library.folder().getFileName());
        }
    }

    /** What is missing and in the shop, with its price. */
    private Map<Item, Integer> missing() {
        Map<Item, Integer> stock = builder().stock();
        Map<Item, Integer> missing = new LinkedHashMap<>();
        builder().needed().forEach((item, count) -> {
            int left = count - stock.getOrDefault(item, 0);
            if (left > 0) {
                missing.put(item, left);
            }
        });
        return missing;
    }

    private void buy() {
        long cents = 0;
        int slotsNeeded = 0;
        int blocks = 0;
        Map<Item, Integer> missing = missing();
        missing.keySet().removeIf(item -> Goods.price(item) == null);
        for (Map.Entry<Item, Integer> entry : missing.entrySet()) {
            cents += Goods.price(entry.getKey()).buyCents * entry.getValue();
            slotsNeeded += (entry.getValue() - 1) / new ItemStack(entry.getKey()).getMaxStackSize() + 1;
            blocks += entry.getValue();
        }
        if (missing.isEmpty()) {
            fail("There is nothing to buy");
        } else if (builder().freeSlots() < slotsNeeded) {
            fail("The chests need " + (slotsNeeded - builder().freeSlots()) + " more free slots for that");
        } else if (!economy.pay(player.getUUID(), cents, blocks, "Bought # blocks for " + Library.title(builder().settings().name()), "bricks")) {
            fail("You need " + Money.format(cents) + " for this");
        } else {
            missing.forEach((item, count) -> {
                int most = new ItemStack(item).getMaxStackSize();
                for (int left = count; left > 0; left -= most) {
                    builder().deliver(new ItemStack(item, Math.min(most, left)));
                }
            });
            succeed(Compat.text("Bought for " + Money.format(cents), ChatFormatting.GREEN));
        }
    }

    // --- drawing

    @Override
    protected void draw() {
        Blueprint plan = builder().plan();
        if (plan != null) {
            builder().show();
        }
        if (plan != drawn) {
            drawn = plan;
            picture = plan == null ? "" : Picture.draw(plan);
        }
        switch (page) {
            case LIST -> drawList();
            case MATERIAL -> drawMaterial();
            case PLACE -> drawPlace();
            default -> drawMain();
        }
        if (page != Page.MAIN) {
            ItemStack back = button(Items.OAK_DOOR, Compat.text("Back", ChatFormatting.AQUA));
            if (page == Page.PLACE) {
                Compat.setMark(back, PICTURE_MARK + picture);
            }
            slots.setItem(BACK, back);
        }
        drawCommon();
    }

    private void drawMain() {
        Builder builder = builder();
        Builder.Settings now = builder.settings();
        Blueprint plan = builder.plan();
        ItemStack info;
        if (plan == null) {
            info = info();
        } else {
            int blocks = plan.count();
            info = info(Compat.text(Library.title(now.name()), ChatFormatting.GREEN),
                gray(String.format(Locale.ROOT, "%d x %d blocks, %d high", plan.width, plan.length, plan.height)),
                gray(String.format(Locale.ROOT, "%,d blocks, %s", blocks, PowerItems.format((long) blocks * Machine.BUILD_USE))));
        }
        Compat.setMark(info, PICTURE_MARK + picture);
        slots.setItem(PICTURE, info);
        slots.setItem(CHOOSE, button(Items.PAPER, Compat.text("Choose a blueprint", ChatFormatting.AQUA),
            gray(plan == null ? "Nothing chosen yet" : "Now: " + Library.title(now.name()))));
        slots.setItem(PROGRESS, button(Items.SPYGLASS, Compat.text(builder.status(), ChatFormatting.YELLOW),
            builder.report().stream().map(Screens::gray).toArray(Component[]::new)));
        if (plan == null) {
            return;
        }
        int kinds = missing().size();
        slots.setItem(MATERIAL, button(Items.CHEST, Compat.text("Material", ChatFormatting.AQUA),
            kinds == 0 ? Compat.text("Everything is there", ChatFormatting.GREEN) : Compat.text(kinds + " kinds of blocks are missing", ChatFormatting.RED),
            gray("Click for the list")));
        slots.setItem(PLACE, button(Items.COMPASS, Compat.text("Place", ChatFormatting.AQUA), gray("Move, turn or mirror it"),
            gray("Now at " + now.x() + ", " + now.y() + ", " + now.z())));
        slots.setItem(CLEAR, button(now.clearing() ? Items.IRON_SHOVEL : Items.OAK_SAPLING,
            Compat.text(now.clearing() ? "Clears the place first" : "Leaves what is there", ChatFormatting.GREEN),
            gray(now.clearing() ? "Everything inside the blue frame goes into the chests," : "Builds only where nothing is in the way"),
            gray(now.clearing() ? "but chests and machines stay" : "Hills and trees stay"), gray("Click to change")));
        slots.setItem(DRONES, Compat.icon(new ItemStack(PowerItems.createDrone(0).getItem(), now.drones()),
            Compat.text(now.drones() == 1 ? "1 drone" : now.drones() + " drones", ChatFormatting.GREEN), List.of(
                gray(4 * now.drones() + " blocks and " + PowerItems.format(4L * now.drones() * Machine.BUILD_USE) + " per second"),
                gray("Click: one more"), gray("Right-click: one less"))));
        slots.setItem(GO, button(Goods.item(now.running() ? "redstone_block" : "emerald_block"),
            now.running() ? Compat.text("Stop", ChatFormatting.RED) : Compat.text("Build it", ChatFormatting.GREEN),
            gray(now.running() ? "They can go on later" : kinds == 0 ? "The drones start at once" : "They build what they can, and wait for the rest")));
    }

    private void drawPlace() {
        String step = "Click: 1 block, shift-click: " + FAR + " blocks";
        String[] names = {"North", "South", "West", "East", "Up", "Down"};
        for (int i = 0; i < names.length; i++) {
            slots.setItem(NORTH + i, button(Items.ARROW, Compat.text(names[i], ChatFormatting.AQUA), gray(step)));
        }
        slots.setItem(TURN, button(Items.CLOCK, Compat.text("Turn", ChatFormatting.AQUA), gray("A quarter to the right")));
        slots.setItem(MIRROR, button(Goods.item("glass_pane"), Compat.text("Mirror", ChatFormatting.AQUA), gray("Left becomes right")));
        slots.setItem(HERE, button(Items.LODESTONE, Compat.text("In front of me", ChatFormatting.AQUA), gray("3 blocks ahead of where you stand now")));
    }

    private void drawList() {
        files = Library.files();
        number = Math.max(0, Math.min(number, (files.size() - 1) / 36));
        for (int i = 0; i < Designs.values().length && number == 0; i++) {
            Designs design = Designs.values()[i];
            Blueprint plan = design.build();
            slots.setItem(i, button(Goods.item(design.icon), Compat.text(design.title, ChatFormatting.GREEN), gray(design.description),
                gray(String.format(Locale.ROOT, "%d x %d blocks, %d high", plan.width, plan.length, plan.height)),
                gray(String.format(Locale.ROOT, "%,d blocks", plan.count()))));
        }
        for (int i = 0; i < 36 && number * 36 + i < files.size(); i++) {
            String file = files.get(number * 36 + i);
            slots.setItem(9 + i, button(Items.PAPER, Compat.text(Library.title(file), ChatFormatting.WHITE), gray(file), gray("Click to choose")));
        }
        if (number > 0) {
            slots.setItem(BEFORE, button(Items.ARROW, Compat.text("Previous page", ChatFormatting.AQUA)));
        }
        if (files.size() > (number + 1) * 36) {
            slots.setItem(NEXT, button(Items.ARROW, Compat.text("Next page", ChatFormatting.AQUA)));
        }
        slots.setItem(FOLDER, button(Items.BOOK, Compat.text("Add your own", ChatFormatting.AQUA),
            gray("1. Copy a building of your world with the Surveyor,"), gray("which the shop sells on the electricity page"),
            gray("2. Or click here to open the folder for files from"), gray("the internet: .nbt, .schem and .litematic")));
    }

    private void drawMaterial() {
        Map<Item, Integer> stock = builder().stock();
        List<Map.Entry<Item, Integer>> needed = new ArrayList<>(builder().needed().entrySet());
        needed.removeIf(entry -> entry.getValue() <= 0);
        // What is missing comes first, the most of it at the top
        needed.sort(java.util.Comparator.comparingInt(entry -> -Math.max(0, entry.getValue() - stock.getOrDefault(entry.getKey(), 0))));
        number = Math.max(0, Math.min(number, (needed.size() - 1) / PAGE));
        for (int i = 0; i < PAGE && number * PAGE + i < needed.size(); i++) {
            Item item = needed.get(number * PAGE + i).getKey();
            int wanted = needed.get(number * PAGE + i).getValue();
            int there = stock.getOrDefault(item, 0);
            int most = new ItemStack(item).getMaxStackSize();
            Price price = Goods.price(item);
            List<Component> lore = new ArrayList<>();
            lore.add(Compat.text(String.format(Locale.ROOT, "%,d of %,d in the chests", Math.min(there, wanted), wanted), there >= wanted ? ChatFormatting.GREEN : ChatFormatting.RED));
            if (there < wanted) {
                lore.add(gray(price == null ? "The shop does not sell it" : "The rest costs " + Money.format(price.buyCents * (wanted - there))));
            }
            if (item == Items.WATER_BUCKET) {
                lore.add(gray("One is enough, and it is not used up"));
            }
            slots.setItem(i, Compat.icon(new ItemStack(item, Math.clamp(there >= wanted ? wanted : wanted - there, 1, most)), null, lore));
        }
        if (number > 0) {
            slots.setItem(BEFORE, button(Items.ARROW, Compat.text("Previous page", ChatFormatting.AQUA)));
        }
        if (needed.size() > (number + 1) * PAGE) {
            slots.setItem(NEXT, button(Items.ARROW, Compat.text("Next page", ChatFormatting.AQUA)));
        }
        long cents = 0;
        int kinds = 0;
        for (Map.Entry<Item, Integer> entry : missing().entrySet()) {
            Price price = Goods.price(entry.getKey());
            cents += price == null ? 0 : price.buyCents * entry.getValue();
            kinds += price == null ? 1 : 0;
        }
        slots.setItem(BUY, cents == 0 ? button(Items.EMERALD, Compat.text("Nothing to buy", ChatFormatting.GREEN))
            : button(Items.EMERALD, Compat.text("Buy what is missing: " + Money.format(cents), ChatFormatting.GREEN), gray("It comes right into the chests"),
                gray(kinds == 0 ? "The shop has all of it" : kinds + " kinds are not in the shop")));
    }
}
