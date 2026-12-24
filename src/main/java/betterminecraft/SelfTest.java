package betterminecraft;

import betterminecraft.economy.PriceTable;
import betterminecraft.jobs.Job;
import betterminecraft.jobs.JobTable;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerItems;
import betterminecraft.shop.Goods;
import betterminecraft.shop.ShopCommands;
import com.mojang.brigadier.CommandDispatcher;
import java.lang.reflect.Method;
import java.nio.file.Files;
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
import net.minecraft.server.packs.repository.PackRepository;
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
        if (!Files.exists(ModResources.folder().resolve("assets/bmm/textures/item/super_axe.png"))) {
            throw new IllegalStateException("The textures are missing");
        }

        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        ShopCommands.register(dispatcher);
        for (String name : new String[] {"shop", "sell", "balance", "bal", "upgrade", "repair", "teleporter", "loan", "jobs"}) {
            if (dispatcher.getRoot().getChild(name) == null) {
                throw new IllegalStateException("/" + name + " is not registered");
            }
        }

        // The game sends the command list to the client and crashes on arguments it does not know.
        SerializableArgument.castOrThrow(Compat.restOfLine());

        for (Job job : JobTable.all()) {
            job.describe(job.amount);
            for (String target : job.targets()) {
                if (!exists(job, target)) {
                    throw new IllegalStateException("The job " + job.id + " needs something that does not exist");
                }
            }
        }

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

    /** Biomes, structures and chests belong to a world. The play test looks at those. */
    static boolean exists(Job job, String target) {
        switch (job.goal) {
            case KILL:
            case BREED:
            case TAME:
                return Compat.isEntity(target) || target.equals("monster") || target.equals("any");
            case MINE:
                return Compat.isBlock(target);
            case BUILD:
                return Compat.isBlock(target) && Compat.isItem(target);
            case PLANT:
            case USE:
                return Compat.isItem(target);
            case SUPPLY:
                return Goods.item(target) != null && PriceTable.get("minecraft:" + target).buyable;
            case STAT:
            case DISTANCE:
                return target.equals("fly") || Compat.isStatistic(target);
            default:
                return true;
        }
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
