package betterminecraft;

import betterminecraft.economy.PriceTable;
import betterminecraft.furniture.Furniture;
import betterminecraft.jobs.JobCheck;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerItems;
import betterminecraft.shop.Goods;
import betterminecraft.shop.ShopCommands;
import betterminecraft.vehicle.ElectricVehicle;
import betterminecraft.vehicle.Vehicles;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.triggers.BredAnimalsTrigger;
import net.minecraft.advancements.triggers.LootTableTrigger;
import net.minecraft.advancements.triggers.TameAnimalTrigger;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RepairItemRecipe;

/**
 * Checks the released jar inside a real Minecraft version, without opening a window. Players never run this:
 * tools/test_versions.py starts it through a separate test mod.
 */
public final class SelfTest implements PreLaunchEntrypoint {
    @Override
    public void onPreLaunch() {
        try {
            run();
            System.out.println("SELFTEST OK");
            Runtime.getRuntime().halt(0);
        } catch (Throwable e) {
            e.printStackTrace(System.out);
            System.out.println("SELFTEST FAILED");
            Runtime.getRuntime().halt(1);
        }
    }

    /** Every kind in every wood has its files, and only refers to blocks and items that exist. */
    private static void requireFurniture() throws Exception {
        try (PackResources pack = ModResources.openFurniture()) {
            Pattern reference = Pattern.compile("\"((?:minecraft|bmm):(?:block/)?[a-z_]+)\"");
            for (String wood : Furniture.WOODS) {
                for (Furniture.Kind kind : Furniture.Kind.values()) {
                    String id = Furniture.id(wood, kind);
                    if (!Compat.id(Furniture.block(wood, kind).asItem()).equals("bmm:" + id)) {
                        throw new IllegalStateException(id + " is not registered");
                    }
                    for (String file : new String[] {"assets/blockstates/", "assets/items/", "data/recipe/", "data/loot_table/blocks/"}) {
                        PackType type = file.startsWith("assets/") ? PackType.CLIENT_RESOURCES : PackType.SERVER_DATA;
                        IoSupplier<InputStream> found = pack.getResource(type, Compat.modId(file.substring(file.indexOf('/') + 1) + id + ".json"));
                        if (found == null) {
                            throw new IllegalStateException(file + id + " is missing");
                        }
                        String text;
                        try (InputStream in = found.get()) {
                            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                        }
                        JsonParser.parseString(text);
                        if (file.equals("data/recipe/")) {
                            Matcher item = reference.matcher(text);
                            while (item.find()) {
                                String name = item.group(1);
                                if (!name.contains(":crafting") && !BuiltInRegistries.ITEM.containsKey(Identifier.parse(name))) {
                                    throw new IllegalStateException("The recipe of " + id + " needs " + name + ", which does not exist");
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Sofas, kitchens, flags and paintings: everything is registered, and has its files and pictures. */
    private static void requireHome() throws Exception {
        try (PackResources pack = ModResources.openFurniture()) {
            for (String id : Furniture.home().keySet()) {
                if (!BuiltInRegistries.ITEM.containsKey(Compat.modId(id))) {
                    throw new IllegalStateException(id + " is not registered");
                }
                requireJson(pack, PackType.CLIENT_RESOURCES, "blockstates/" + id + ".json");
                requireJson(pack, PackType.CLIENT_RESOURCES, "items/" + id + ".json");
                requireJson(pack, PackType.SERVER_DATA, "loot_table/blocks/" + id + ".json");
            }
            for (betterminecraft.furniture.Art art : betterminecraft.furniture.Art.values()) {
                requireJson(pack, PackType.SERVER_DATA, "painting_variant/" + art.id + ".json");
                requireJson(pack, PackType.CLIENT_RESOURCES, "items/painting_" + art.id + ".json");
                requireTexture("painting/" + art.id);
                requireTexture("item/painting/" + art.id);
            }
            for (betterminecraft.flag.Countries.Country country : betterminecraft.flag.Countries.all()) {
                requireTexture("flag/" + country.code());
                requireTexture("item/flag/" + country.code());
            }
        }
    }

    private static void requireJson(PackResources pack, PackType type, String path) throws Exception {
        IoSupplier<InputStream> found = pack.getResource(type, Compat.modId(path));
        if (found == null) {
            throw new IllegalStateException(path + " is missing");
        }
        try (InputStream in = found.get()) {
            JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static void requireTexture(String name) {
        if (!Files.exists(ModResources.folder().resolve("assets/bmm/textures/" + name + ".png"))) {
            throw new IllegalStateException("The picture " + name + " is missing");
        }
    }

    private static void run() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        // Loading a class applies the mixins to it, and fails if they do not fit.
        requireMixin(Commands.class);
        requireMixin(MinecraftServer.class);
        requireMixin(ServerPlayerGameMode.class);
        requireMixin(AnvilMenu.class);
        requireMixin(ServerPlayer.class);
        requireMixin(LootTableTrigger.class);
        requireMixin(BredAnimalsTrigger.class);
        requireMixin(TameAnimalTrigger.class);
        for (Machine machine : Machine.values()) {
            if (!Compat.id(PowerItems.item(machine)).equals("bmm:" + machine.id)) {
                throw new IllegalStateException(machine + " is not registered");
            }
            for (String material : machine.materials.keySet()) {
                if (Goods.item(material) == null) {
                    throw new IllegalStateException(machine + " needs " + material + ", which does not exist");
                }
            }
        }
        requireMixin(GrindstoneMenu.class);
        requireMixin(RepairItemRecipe.class);
        requireMixin(PackRepository.class);
        ModResources.open().close();
        for (Class<?> changed : new Class<?>[] {AbstractContainerMenu.class, InventoryMenu.class, Inventory.class, Player.class, EntityTypes.class}) {
            requireMixin(changed);
        }
        for (ElectricVehicle.Kind kind : ElectricVehicle.Kind.values()) {
            if (!Compat.id(Vehicles.item(kind)).equals("bmm:" + kind.id)) {
                throw new IllegalStateException(kind + " is not registered");
            }
        }
        requireFurniture();
        requireHome();
        requireMixin(net.minecraft.world.entity.decoration.painting.Painting.class);
        if (!Files.exists(ModResources.folder().resolve("assets/bmm/textures/item/super_axe.png"))) {
            throw new IllegalStateException("The textures are missing");
        }

        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        ShopCommands.register(dispatcher);
        for (String name : new String[] {"shop", "sell", "balance", "bal", "upgrade", "repair", "teleporter", "loan", "jobs", "growth",
                "home", "homes", "sethome", "delhome", "back", "stocks"}) {
            if (dispatcher.getRoot().getChild(name) == null) {
                throw new IllegalStateException("/" + name + " is not registered");
            }
        }

        // The game sends the command list to the client and crashes on arguments it does not know.
        SerializableArgument.castOrThrow(Compat.restOfLine());

        JobCheck.requireNames();

        int priced = 0;
        StringBuilder untraded = new StringBuilder();
        for (Item item : Compat.items()) {
            String id = Compat.id(item);
            if (PriceTable.get(id) != null) {
                priced++;
            } else if (!id.startsWith("bmm:")) {
                untraded.append(' ').append(id.replace("minecraft:", ""));
            }
        }
        System.out.println("SELFTEST PRICED " + priced);
        System.out.println("SELFTEST UNTRADED" + untraded);
    }

    private static void requireMixin(Class<?> target) {
        for (Method method : target.getDeclaredMethods()) {
            if (method.getName().contains("betterMinecraftMod$")) {
                return;
            }
        }
        throw new IllegalStateException("Mixin was not applied to " + target);
    }
}
