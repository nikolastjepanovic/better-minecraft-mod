package betterminecraft.shop;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.Growth;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.power.Device;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.Teleporter;
import betterminecraft.tools.Enchants;
import betterminecraft.travel.Homes;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.math.BigDecimal;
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
                Screens.openShop(player, source.getServer(), (String) null);
                return 1;
            }))
            .then(argument("item", Compat.restOfLine())
                .executes(c -> run(c, (source, player, economy) -> {
                    Screens.openShop(player, source.getServer(), c.getArgument("item", String.class));
                    return 1;
                }))));
        dispatcher.register(literal("search").then(argument("item", Compat.restOfLine())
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
        dispatcher.register(literal("loan")
            .executes(c -> run(c, (source, player, economy) -> {
                Screens.openLoan(player, source.getServer());
                return 1;
            }))
            .then(literal("borrow").then(argument("amount", Compat.restOfLine())
                .executes(c -> run(c, (source, player, economy) -> loan(source, player, economy, true, c.getArgument("amount", String.class))))))
            .then(literal("repay").then(argument("amount", Compat.restOfLine())
                .executes(c -> run(c, (source, player, economy) -> loan(source, player, economy, false, c.getArgument("amount", String.class)))))));
        dispatcher.register(literal("jobs").executes(c -> run(c, (source, player, economy) -> {
            Screens.openJobs(player, source.getServer());
            return 1;
        })));
        dispatcher.register(literal("history").executes(c -> run(c, (source, player, economy) -> {
            Screens.openHistory(player, source.getServer());
            return 1;
        })));
        dispatcher.register(literal("stocks").executes(c -> run(c, (source, player, economy) -> {
            Screens.openStocks(player, source.getServer());
            return 1;
        })));
        dispatcher.register(literal("homes").executes(c -> run(c, (source, player, economy) -> {
            Screens.openHomes(player, source.getServer());
            return 1;
        })));
        dispatcher.register(literal("home")
            .executes(c -> run(c, (source, player, economy) -> goHome(source, player, economy, "")))
            .then(argument("name", Compat.restOfLine())
                .executes(c -> run(c, (source, player, economy) -> goHome(source, player, economy, c.getArgument("name", String.class))))));
        dispatcher.register(literal("sethome")
            .executes(c -> run(c, (source, player, economy) -> setHome(source, player, economy, Homes.FIRST)))
            .then(argument("name", Compat.restOfLine())
                .executes(c -> run(c, (source, player, economy) -> setHome(source, player, economy, c.getArgument("name", String.class))))));
        dispatcher.register(literal("delhome").then(argument("name", Compat.restOfLine())
            .executes(c -> run(c, (source, player, economy) -> {
                String name = c.getArgument("name", String.class).trim().toLowerCase(java.util.Locale.ROOT);
                return answer(source, homes(source).remove(player.getUUID(), name) ? null : "You have no home called " + name, "Removed " + name);
            }))));
        dispatcher.register(literal("back").executes(c -> run(c, (source, player, economy) ->
            answer(source, BetterMinecraftMod.TRAVEL.back(player, economy, homes(source)), null))));
        dispatcher.register(literal("growth")
            .executes(c -> run(c, (source, player, economy) -> {
                Compat.reply(source, growth());
                return Growth.speed();
            }))
            .then(argument("times", Compat.restOfLine())
                .executes(c -> run(c, (source, player, economy) -> growth(source, c.getArgument("times", String.class))))));
        dispatcher.register(literal("upgrade").executes(c -> run(c, ShopCommands::upgrade)));
        dispatcher.register(literal("repair").executes(c -> run(c, ShopCommands::repair)));
        dispatcher.register(literal("teleporter").then(argument("x z", Compat.restOfLine())
            .executes(c -> run(c, (source, player, economy) -> teleport(source, player, c.getArgument("x z", String.class))))));
        dispatcher.register(literal("board").executes(c -> run(c, (source, player, economy) -> {
            boolean shown = economy.toggleBoard(player.getUUID());
            Compat.reply(source, Compat.text(shown ? "The board is at the right of your screen" : "The board is hidden. /board shows it again", ChatFormatting.GREEN));
            return shown ? 1 : 0;
        })));
        for (String name : new String[] {"balance", "bal"}) {
            dispatcher.register(literal(name).executes(c -> run(c, (source, player, economy) -> {
                Compat.reply(source, Screens.balance(economy, player));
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
            BetterMinecraftMod.LOGGER.error("Could not load a save file", e);
            source.sendFailure(Compat.text("A save file of this world cannot be read. See the log for details."));
            return 0;
        }
    }

    private static int loan(CommandSourceStack source, ServerPlayer player, Economy economy, boolean borrow, String text) {
        String[] words = text.trim().split(" +");
        String number = words[0].replaceAll("[$,]", "");
        int installments = Economy.USUAL_INSTALLMENTS;
        int every = Economy.USUAL_INTERVAL;
        if (borrow && words.length == 3) {
            every = words[2].equals("daily") ? 1 : words[2].equals("weekly") ? 7 : words[2].matches("[137]") ? Integer.parseInt(words[2]) : 0;
            if (every == 0) {
                source.sendFailure(Compat.text("You can pay every 1, 3 or 7 days, for example /loan borrow 5000 10 7"));
                return 0;
            }
        }
        if (borrow && words.length >= 2) {
            installments = words[1].matches("\\d{1,2}") ? Integer.parseInt(words[1]) : 0;
            if (!Economy.INSTALLMENTS.contains(installments)) {
                source.sendFailure(Compat.text("You can repay in 3, 5, 7 or 10 installments, for example /loan borrow 5000 10"));
                return 0;
            }
        }
        boolean all = number.equalsIgnoreCase("all");
        if (words.length > (borrow ? 3 : 1) || !all && !number.matches("\\d{1,9}(\\.\\d{1,2})?")) {
            source.sendFailure(Compat.text("Type an amount, for example /loan " + (borrow ? "borrow" : "repay") + " 5000, or all"));
            return 0;
        }
        long cents = all ? Long.MAX_VALUE : new BigDecimal(number).movePointRight(2).longValue();
        if (cents == 0) {
            source.sendFailure(Compat.text("Type an amount above $0.00"));
            return 0;
        }
        LoanMenu.Result result = borrow ? LoanMenu.borrow(economy, player.getUUID(), cents, installments, every, Compat.now(source.getServer()))
            : LoanMenu.repay(economy, player.getUUID(), cents, Compat.now(source.getServer()));
        if (!result.done) {
            source.sendFailure(Compat.text(result.message));
            return 0;
        }
        Compat.reply(source, Compat.text(result.message, ChatFormatting.GREEN));
        return 1;
    }

    private static Homes homes(CommandSourceStack source) throws IOException {
        Homes homes = BetterMinecraftMod.homes(source.getServer());
        if (homes == null) {
            throw new IOException("The homes of this world cannot be read");
        }
        return homes;
    }

    /** @param problem null if it worked */
    private static int answer(CommandSourceStack source, String problem, String done) {
        if (problem != null) {
            source.sendFailure(Compat.text(problem));
            return 0;
        }
        if (done != null) {
            Compat.reply(source, Compat.text(done, ChatFormatting.GREEN));
        }
        return 1;
    }

    private static int goHome(CommandSourceStack source, ServerPlayer player, Economy economy, String text) throws IOException {
        java.util.Set<String> names = homes(source).of(player.getUUID()).keySet();
        String name = text.trim().toLowerCase(java.util.Locale.ROOT);
        if (name.isEmpty()) {
            name = names.isEmpty() ? Homes.FIRST : names.iterator().next();
        }
        return answer(source, BetterMinecraftMod.TRAVEL.home(player, economy, homes(source), name), null);
    }

    private static int setHome(CommandSourceStack source, ServerPlayer player, Economy economy, String text) throws IOException {
        String name = text.trim().toLowerCase(java.util.Locale.ROOT);
        if (!Homes.isName(name)) {
            return answer(source, "A name has up to 16 letters, numbers, - or _, for example /sethome mine", null);
        }
        Homes homes = homes(source);
        boolean first = homes.bought(player.getUUID()) == 0;
        String problem = HomesMenu.add(economy, homes, player, name, first);
        return answer(source, problem, "Home set: " + name + (first ? ", for " + Money.format(Homes.price(0)) : "") + ". Go there with /home "
            + (name.equals(Homes.FIRST) ? "" : name));
    }

    private static Component growth() {
        int speed = Growth.speed();
        return Compat.text("Baby villagers grow up " + (speed == Growth.NORMAL ? "as fast as usual" : speed + " times as fast")
            + ". Change it with /growth and a number from " + Growth.NORMAL + " to " + Growth.FASTEST, ChatFormatting.GREEN);
    }

    private static int growth(CommandSourceStack source, String times) throws IOException {
        int speed = times.trim().matches("\\d{1,3}") ? Integer.parseInt(times.trim()) : 0;
        if (speed < Growth.NORMAL || speed > Growth.FASTEST) {
            source.sendFailure(Compat.text("Type a number from " + Growth.NORMAL + " to " + Growth.FASTEST + ", for example /growth 10"));
            return 0;
        }
        Growth.set(speed);
        Compat.reply(source, growth());
        return speed;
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
        long kept = quote.accept(player.getUUID());
        Compat.reply(source, Screens.afterBank(Compat.join(Compat.text("Sold " + count + " x ", ChatFormatting.GREEN), sold.getHoverName(),
            Compat.text(" for " + Money.format(paid), ChatFormatting.GREEN)), kept));
        return count;
    }
}
