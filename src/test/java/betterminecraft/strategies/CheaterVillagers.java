package betterminecraft.strategies;

import betterminecraft.jobs.Career;
import betterminecraft.simulation.Activity;
import betterminecraft.simulation.SimWorld;
import betterminecraft.simulation.Strategy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/** Buys emeralds in the shop, takes them to villagers and sells what they give. */
final class CheaterVillagers implements Strategy {
    /** Reputation after curing a zombie villager five times or trading long enough: 5 x 20 for good, and 25 for daily trade. */
    static final int CURED = 125;
    /** Assumptions: a villager is a trade menu of 10 seconds, a piece of armor or a tool takes a second to carry and sell. */
    private static final double MENU = 10 / 60.0;
    private static final double PIECE = 1 / 60.0;
    /** Two restocks a day. */
    static final double RESTOCK = SimWorld.DAY / 2;

    /** One line in the menu of one villager, with the price formula of the game. */
    static final class Offer {
        final CheaterData.Trade trade;
        final int base;
        final int reputation;
        /** Cents for one of what is wanted, for what is wanted as well, and for what one use gives. */
        private final double wanted;
        private final double also;
        final double given;
        double least;
        int demand;
        int used;

        /** @param share the part of its price that the shop pays for gear, or 0 for what it really pays */
        Offer(CheaterData.Trade trade, int reputation, Random random, double share) {
            wanted = CheaterData.buy(trade.wants());
            also = trade.also() == null ? 0 : CheaterData.buy(trade.also()) * trade.alsoCount();
            given = (share > 0 && isGear(trade.gives()) ? CheaterData.buy(trade.gives()) * share : CheaterData.sell(trade.gives())) * trade.given();
            this.trade = trade;
            this.reputation = reputation;
            base = Math.min(64, trade.count() + (trade.enchanted() ? 5 + random.nextInt(15) : 0));
        }

        int cost() {
            int more = (int) Math.max(0, Math.floor((float) (base * Math.max(0, demand)) * (float) trade.multiplier()));
            return Math.max(1, Math.min(64, base + more - (int) Math.floor(reputation * trade.multiplier())));
        }

        /** Cents for one use. */
        double profit() {
            return given - also - wanted * cost();
        }

        void restock() {
            demand += used - (trade.uses() - used);
            used = 0;
        }
    }

    /** Armor, tools and weapons. */
    static boolean isGear(String item) {
        return item.matches(".*_(helmet|chestplate|leggings|boots|sword|axe|pickaxe|shovel|hoe|spear)|bow|crossbow|shield|fishing_rod|shears");
    }

    /** Average cents for each restock, for somebody who only buys when one use pays at least the best threshold. */
    static double[] bestPerRestock(CheaterData.Trade trade, int reputation, double share) {
        double best = 0;
        double limit = Double.POSITIVE_INFINITY;
        double full = new Offer(trade, reputation, new Random(1), share).given;
        for (int part = 0; part < 20; part++) {
            double least = full * part / 20 + 1;
            double sum = 0;
            Random random = new Random(1);
            for (int i = 0; i < 20; i++) {
                Offer offer = new Offer(trade, reputation, random, share);
                for (int restock = 0; restock < 200; restock++) {
                    if (offer.profit() >= least) {
                        sum += offer.profit() * trade.uses();
                        offer.used = trade.uses();
                    }
                    offer.restock();
                }
            }
            if (sum / 4000 > best) {
                best = sum / 4000;
                limit = least;
            }
        }
        return new double[] {best, limit};
    }

    private static final Map<String, double[]> LIMITS = new ConcurrentHashMap<>();

    private final CheaterData data;
    private final int reputation;
    private final int villagers;
    private final double setup;
    private final double minutes;
    private final List<Offer> offers = new ArrayList<>();
    private boolean ready;

    /** @param setup dollars and minutes for each villager until it is there, cured, and at the highest level */
    CheaterVillagers(CheaterData data, int villagers, int reputation, double setup, double minutes) {
        this.data = data;
        this.villagers = villagers;
        this.reputation = reputation;
        this.setup = setup;
        this.minutes = minutes;
    }

    @Override
    public void play(SimWorld world) {
        if (!ready) {
            world.careers(Career.MINER, Career.HUNTER);
            world.play(Activity.MINE_DEEP, SimWorld.DAY);
            world.sellAll();
            long cost = Math.round(villagers * setup * 100);
            if (world.balance() > cost + 10_000_00 && world.spend(cost, "Villagers")) {
                world.busy(villagers * minutes);
                world.rest(3 * SimWorld.DAY); // until they are masters
                hire(world.random);
                ready = true;
            }
            return;
        }
        long before = world.now;
        double carried = 0;
        for (Offer offer : offers) {
            double least = offer.least;
            CheaterData.Trade trade = offer.trade;
            int cost = offer.cost() * trade.uses();
            if (offer.profit() >= least && world.buy(trade.wants(), cost)) {
                world.take(trade.wants(), cost);
                world.give(trade.gives(), trade.given() * trade.uses());
                carried += trade.given() * trade.uses();
                offer.used = trade.uses();
            }
            offer.restock();
        }
        world.busy(villagers * MENU + carried * PIECE);
        world.sellAll();
        world.rest(Math.max(0.1, RESTOCK - (world.now - before) / 1200.0));
    }

    private void hire(Random random) {
        String[] smiths = {"armorer", "toolsmith", "weaponsmith"};
        for (int i = 0; i < villagers; i++) {
            String smith = smiths[i % 3];
            for (int level = 1; level <= 5; level++) {
                List<CheaterData.Trade> all = new ArrayList<>();
                for (CheaterData.Trade trade : data.trades) {
                    if (trade.villager().equals(smith) && trade.level() == level) {
                        all.add(trade);
                    }
                }
                Collections.shuffle(all, random);
                for (CheaterData.Trade trade : all.subList(0, Math.min(all.size(), data.amounts.get(smith + "/level_" + level)))) {
                    if (trade.wants().equals("emerald") && CheaterData.sell(trade.gives()) > 0) {
                        Offer offer = new Offer(trade, reputation, random, 0);
                        offer.least = LIMITS.computeIfAbsent(trade + " " + reputation, t -> bestPerRestock(trade, reputation, 0))[1];
                        offers.add(offer);
                    }
                }
            }
        }
    }
}
