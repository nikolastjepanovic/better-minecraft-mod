package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.flag.Countries;
import betterminecraft.flag.Flag;
import betterminecraft.furniture.Art;
import betterminecraft.furniture.Furniture;
import betterminecraft.furniture.Home;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The furniture store: rooms at the top, and pieces, colors, woods, paintings and flags below. */
final class HomeMenu extends ButtonMenu {
    private static final int FIRST = 18;
    private static final int PAGE = 27;
    private static final int BACK = 45;
    private static final int PREVIOUS = 48;
    private static final int STATUS = 49;
    private static final int NEXT = 50;
    private static final int MANY = 16;

    enum Tab {
        LIVING("Living Room", "red_sofa"), KITCHEN("Kitchen", "stove"), BATHROOM("Bathroom", "bathtub"), TABLES("Tables & Wardrobes", "oak_desk"),
        PAINTINGS("Paintings", null), FLAGS("Flags", "croatia_flag");

        final String title;
        private final String icon;

        Tab(String title, String icon) {
            this.title = title;
            this.icon = icon;
        }

        ItemStack icon() {
            return new ItemStack(icon == null ? Items.PAINTING : this == TABLES ? Furniture.block("oak", Furniture.Kind.DESK).asItem() : Furniture.home().get(icon).asItem());
        }
    }

    /** @param inside what a click shows, or null if the thing itself is for sale */
    private record Offer(ItemStack stack, Component name, List<Component> lore, long cents, Supplier<List<Offer>> inside) {
    }

    private Tab tab;
    private List<Offer> offers;
    /** What is shown below a tab, or null. */
    private String within;
    private int page;

    HomeMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, Tab tab) {
        super(id, inventory, player, server, economy, gray("Click a piece to choose its color or wood"));
        show(tab);
        redraw();
    }

    private void show(Tab chosen) {
        tab = chosen;
        offers = offers(chosen);
        within = null;
        page = 0;
    }

    // --- what there is

    private List<Offer> offers(Tab chosen) {
        List<Offer> all = new ArrayList<>();
        switch (chosen) {
            case PAINTINGS -> {
                for (Art art : Art.values()) {
                    all.add(new Offer(art.create(server), Compat.text(art.title, ChatFormatting.YELLOW), List.of(gray(art.width + " x " + art.height + " blocks")), art.cents, null));
                }
            }
            case FLAGS -> {
                for (Countries.Continent continent : Countries.Continent.values()) {
                    all.add(new Offer(new ItemStack(Flag.of(continent == Countries.Continent.EUROPE ? continent.countries.get(7) : continent.countries.get(0))),
                        Compat.text(continent.title, ChatFormatting.AQUA), List.of(gray(continent.countries.size() + " countries")), 0, () -> flags(continent)));
                }
            }
            case TABLES -> {
                for (Furniture.Kind kind : Furniture.Kind.values()) {
                    if (kind != Furniture.Kind.KITCHEN_COUNTER) {
                        all.add(table(kind));
                    }
                }
            }
            default -> {
                if (chosen == Tab.KITCHEN) {
                    all.add(table(Furniture.Kind.KITCHEN_COUNTER));
                }
                for (Home.Piece piece : Home.Piece.values()) {
                    if (piece.room.ordinal() == chosen.ordinal()) {
                        all.add(piece(piece));
                    }
                }
            }
        }
        return all;
    }

    private static Offer piece(Home.Piece piece) {
        List<Component> lore = Screens.wrap(piece.hint);
        List<Offer> variants = piece.blocks().stream().map(block -> new Offer(new ItemStack(block), null, lore, piece.cents, null)).toList();
        if (variants.size() == 1) {
            return variants.get(0);
        }
        // Red and spruce look good
        return new Offer(variants.get(piece.variants == Home.COLORS ? 5 : 1).stack, Compat.text(piece.title, ChatFormatting.AQUA), more(lore, variants.size(),
            piece.variants == Home.COLORS ? "colors" : "woods"), piece.cents, () -> variants);
    }

    private static List<Component> more(List<Component> lore, int count, String what) {
        List<Component> all = new ArrayList<>(lore);
        all.add(gray("Click to choose from " + count + " " + what));
        return all;
    }

    private static Offer table(Furniture.Kind kind) {
        List<Offer> woods = Furniture.WOODS.stream().map(wood -> new Offer(new ItemStack(Furniture.block(wood, kind)), null, List.<Component>of(), kind.cents, null)).toList();
        return new Offer(woods.get(1).stack, Compat.text(kind.title, ChatFormatting.AQUA), more(List.of(), woods.size(), "woods"), kind.cents, () -> woods);
    }

    private static List<Offer> flags(Countries.Continent continent) {
        List<Component> lore = List.of(gray("Waves in the wind, and more in a storm"), gray("Right-click the pole to make it higher"));
        return continent.countries.stream().map(country -> new Offer(new ItemStack(Flag.of(country)), Compat.text(country.name(), ChatFormatting.WHITE), lore, Flag.CENTS, null)).toList();
    }

    // --- clicks

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        if (slot < Tab.values().length && slot >= 0) {
            show(Tab.values()[slot]);
        } else if (slot == BACK && within != null) {
            show(tab);
        } else if (slot == BACK) {
            open(() -> Screens.openShop(player, server, ShopMenu.Group.HOME));
        } else if (slot == PREVIOUS && page > 0) {
            page--;
        } else if (slot == NEXT && (page + 1) * PAGE < offers.size()) {
            page++;
        } else {
            int index = page * PAGE + slot - first();
            if (slot >= first() && slot < FIRST + PAGE && index < offers.size()) {
                Offer offer = offers.get(index);
                if (offer.inside != null) {
                    within = offer.name.getString();
                    offers = offer.inside.get();
                    page = 0;
                } else {
                    buy(offer, shift);
                }
            }
        }
    }

    /** Everything on this page, in every color and wood, for the search of the shop. */
    List<Catalog.Find> finds() {
        List<Catalog.Find> finds = new ArrayList<>();
        for (Offer shown : offers) {
            for (Offer offer : shown.inside == null ? List.of(shown) : shown.inside.get()) {
                finds.add(new Catalog.Find(title(offer), tab.title, icon(offer), false, (left, shift) -> {
                    buy(offer, shift);
                    return status;
                }));
            }
        }
        return finds;
    }

    private void buy(Offer offer, boolean many) {
        int count = many && offer.stack.getMaxStackSize() > 1 ? MANY : 1;
        if (Compat.inventory(player).getFreeSlot() < 0) {
            fail("Not enough room in your inventory");
        } else if (!economy.pay(player.getUUID(), offer.cents * count, count, "Bought # x " + title(offer), icon())) {
            fail("You need " + Money.format(offer.cents * count) + " for this");
        } else {
            Compat.give(player, offer.stack.copyWithCount(count));
            succeed(Compat.text("Bought " + count + " x " + title(offer) + " for " + Money.format(offer.cents * count), ChatFormatting.GREEN));
        }
    }

    /** For the history of the money, which only knows things of the game. */
    private String icon() {
        return switch (tab) {
            case PAINTINGS -> "painting";
            case FLAGS -> "white_banner";
            default -> "oak_planks";
        };
    }

    private static String title(Offer offer) {
        return offer.name == null ? offer.stack.getHoverName().getString() : offer.name.getString();
    }

    // --- drawing

    /** A few things stand in the middle. */
    private int first() {
        return offers.size() <= 9 ? FIRST + 9 + (9 - offers.size()) / 2 : FIRST;
    }

    private static ItemStack icon(Offer offer) {
        List<Component> lore = new ArrayList<>(offer.lore);
        if (offer.cents > 0) {
            lore.add(Compat.text("Price: " + Money.format(offer.cents), ChatFormatting.GOLD));
        }
        if (offer.inside == null && offer.stack.getMaxStackSize() > 1) {
            lore.add(Compat.text("Shift-click: buy " + MANY, ChatFormatting.DARK_GRAY));
        }
        return Compat.icon(offer.stack.copy(), offer.name, lore);
    }

    @Override
    protected void draw() {
        for (Tab each : Tab.values()) {
            ItemStack icon = Compat.icon(each.icon(), Compat.text(each.title, each == tab ? ChatFormatting.GREEN : ChatFormatting.AQUA), List.of());
            slots.setItem(each.ordinal(), each == tab ? Compat.glowing(icon) : icon);
        }
        for (int i = 0; i < PAGE && page * PAGE + i < offers.size(); i++) {
            slots.setItem(first() + i, icon(offers.get(page * PAGE + i)));
        }
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text(within == null ? "Back to the shop" : "Back to " + tab.title, ChatFormatting.AQUA)));
        if (page > 0) {
            slots.setItem(PREVIOUS, button(Items.ARROW, Compat.text("Previous page", ChatFormatting.AQUA)));
        }
        if ((page + 1) * PAGE < offers.size()) {
            slots.setItem(NEXT, button(Items.ARROW, Compat.text("Next page", ChatFormatting.AQUA)));
        }
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
    }
}
