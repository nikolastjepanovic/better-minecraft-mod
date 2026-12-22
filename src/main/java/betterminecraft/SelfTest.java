package betterminecraft;

import com.mojang.brigadier.CommandDispatcher;
import betterminecraft.economy.PriceTable;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerItems;
import betterminecraft.shop.Goods;
import betterminecraft.shop.ShopCommands;
import java.lang.reflect.Method;
import java.nio.file.Files;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RepairItemRecipe;
//? if <1.20.5 {
/*import net.minecraft.world.item.ItemStack;
*///?}
//? if >=1.16 {
import net.minecraft.server.packs.repository.PackRepository;
//?} else {
/*import net.minecraft.server.packs.resources.SimpleReloadableResourceManager;
*///?}
//? if >=1.17 {
import net.minecraft.SharedConstants;
//?}
//? if >=26.4 {
import net.minecraft.commands.arguments.SerializableArgument;
//?}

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

    private static void run() throws Exception {
        //? if >=1.17 {
        SharedConstants.tryDetectVersion();
        //?}
        Bootstrap.bootStrap();

        // Loading a class applies the mixins to it, and fails if they do not fit.
        requireMixin(Commands.class);
        requireMixin(MinecraftServer.class);
        requireMixin(ServerPlayerGameMode.class);
        requireMixin(AnvilMenu.class);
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
        try {
            requireMixin(RepairItemRecipe.class);
        } catch (NoClassDefFoundError e) {
            System.out.println("SELFTEST no repair recipe in this version"); // see OPTIONAL in test_versions.py
        }
        //? if <1.20.5 {
        /*requireMixin(ItemStack.class);
        *///?}
        //? if >=1.16 {
        requireMixin(PackRepository.class);
        //?} else {
        /*requireMixin(SimpleReloadableResourceManager.class);
        *///?}
        ModResources.open().close();
        if (!Files.exists(ModResources.folder().resolve("assets/bmm/textures/item/super_axe.png"))) {
            throw new IllegalStateException("The textures are missing");
        }

        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        ShopCommands.register(dispatcher);
        for (String name : new String[] {"shop", "sell", "balance", "bal", "upgrade", "repair", "teleporter"}) {
            if (dispatcher.getRoot().getChild(name) == null) {
                throw new IllegalStateException("/" + name + " is not registered");
            }
        }

        //? if >=26.4 {
        // The game sends the command list to the client and crashes on arguments it does not know.
        SerializableArgument.castOrThrow(Compat.restOfLine());
        //?}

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
