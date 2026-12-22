package betterminecraft.shop;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.power.Device;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.Teleporter;
import betterminecraft.tools.Enchants;
import java.io.IOException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** None of these need cheats to be enabled. */
public final class ShopCommands {
    private interface Action {
        int run(CommandSourceStack source, ServerPlayer player, Economy economy) throws IOException;
    }

    private ShopCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("shop")
            .executes(c -> run(c, (source, player, economy) -> {
                Screens.openShop(player, source.getServer(), null);
                return 1;
            }))
            .then(argument("item", Compat.restOfLine())
                .executes(c -> run(c, (source, player, economy) -> {
                    Screens.openShop(player, source.getServer(), c.getArgument("item", String.class));
                    return 1;
                }))));
        dispatcher.register(literal("sell")
            .executes(c -> run(c, (source, player, economy) -> {
                Screens.openSell(player, source.getServer());
                return 1;
            }))
            .then(literal("hand").executes(c -> run(c, ShopCommands::sellHand))));
        dispatcher.register(literal("upgrade").executes(c -> run(c, ShopCommands::upgrade)));
        dispatcher.register(literal("repair").executes(c -> run(c, ShopCommands::repair)));
        dispatcher.register(literal("teleporter").then(argument("x z", Compat.restOfLine())
            .executes(c -> run(c, (source, player, economy) -> teleport(source, player, c.getArgument("x z", String.class))))));
        for (String name : new String[] {"balance", "bal"}) {
            dispatcher.register(literal(name).executes(c -> run(c, (source, player, economy) -> {
                Compat.reply(source, Compat.text("Balance: " + Money.format(economy.balance(player.getUUID())), ChatFormatting.GOLD));
                return 1;
            })));
        }
    }

    private static int run(CommandContext<CommandSourceStack> context, Action action) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        try {
            return action.run(source, player, BetterMinecraftMod.economy(source.getServer()));
        } catch (IOException e) {
            BetterMinecraftMod.LOGGER.error("Could not load the economy", e);
            source.sendFailure(Compat.text("The economy save of this world cannot be read. See the log for details."));
            return 0;
        }
    }

    private static int teleport(CommandSourceStack source, ServerPlayer player, String target) {
        if (!target.trim().matches("-?\\d{1,8}[ ,]+-?\\d{1,8}")) {
            source.sendFailure(Compat.text("Type two whole numbers, for example /teleporter 1000 -250"));
            return 0;
        }
        String[] parts = target.trim().split("[ ,]+");
        int x = Integer.parseInt(parts[0]);
        int z = Integer.parseInt(parts[1]);
        PowerGrid grid = BetterMinecraftMod.power(source.getServer());
        Device device = grid == null ? null : Teleporter.near(grid, player);
        String problem = device == null ? "Stand next to a teleporter" : Teleporter.send(grid, device, player, x, z);
        if (problem != null) {
            source.sendFailure(Compat.text(problem));
            return 0;
        }
        Compat.reply(source, Compat.text("Right-click the remote to return", ChatFormatting.GREEN));
        return 1;
    }

    private static int upgrade(CommandSourceStack source, ServerPlayer player, Economy economy) throws IOException {
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty() || stack.getCount() != 1 || Enchants.possible(player, stack).isEmpty()) {
            source.sendFailure(Compat.text("Hold the tool, weapon or armor you want to upgrade"));
            return 0;
        }
        Screens.openUpgrade(player, source.getServer(), stack);
        return 1;
    }

    private static int repair(CommandSourceStack source, ServerPlayer player, Economy economy) {
        ItemStack stack = player.getMainHandItem();
        long before = economy.balance(player.getUUID());
        Component problem = UpgradeMenu.repair(economy, player, stack);
        if (problem != null) {
            source.sendFailure(problem);
            return 0;
        }
        Compat.reply(source, Compat.text("Repaired for " + Money.format(before - economy.balance(player.getUUID())), ChatFormatting.GREEN));
        return 1;
    }

    private static int sellHand(CommandSourceStack source, ServerPlayer player, Economy economy) {
        ItemStack stack = player.getMainHandItem();
        if (!Goods.canSell(stack)) {
            source.sendFailure(Compat.text(stack.isEmpty() ? "You are not holding anything"
                : "The shop does not buy this item, or it still has something inside"));
            return 0;
        }
        int count = stack.getCount();
        Economy.Quote quote = economy.quote(Compat.now(source.getServer()));
        long paid = quote.add(Goods.price(stack.getItem()), count, Goods.condition(stack));
        ItemStack sold = stack.copy();
        stack.setCount(0);
        quote.accept(player.getUUID());
        Compat.reply(source, Compat.join(Compat.text("Sold " + count + " x ", ChatFormatting.GREEN), sold.getHoverName(),
            Compat.text(" for " + Money.format(paid), ChatFormatting.GREEN)));
        return count;
    }
}
