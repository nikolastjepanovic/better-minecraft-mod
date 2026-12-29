package betterminecraft.strategies;

import betterminecraft.economy.Economy;
import betterminecraft.economy.Exchange.Company;
import betterminecraft.jobs.Career;
import betterminecraft.simulation.Activity;
import betterminecraft.simulation.SimWorld;
import betterminecraft.simulation.Strategy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Somebody who buys shares and keeps them. Looks at them once a day. */
final class Investor implements Strategy {
    private static final int[] MARKS = {10, 100};

    private final Company[] companies;
    /** In dollars. The $100 of a new player are a part of it. */
    private final long start;
    private long daily;
    private int rebalance;
    private boolean reinvests;
    private boolean buysBack;
    private boolean paysAgain;
    /** Sells below this part of the first price. */
    private double leaves;
    /** The part of what a day of mining brings that goes into shares, or -1 for somebody who only waits. */
    private double invested = -1;

    private SimWorld world;
    private boolean started;
    private int turn;
    /** Money that is not meant for shares, in cents. */
    private long reserved;
    private final Set<Company> gone = EnumSet.noneOf(Company.class);
    private final Set<Company> had = EnumSet.noneOf(Company.class);
    /** Money from outside, in cents. */
    private long put;
    private final double[] worth = new double[MARKS.length + 1];
    private final double[] paid = new double[MARKS.length + 1];

    Investor(long dollars, Company... companies) {
        this.start = dollars;
        this.companies = companies;
    }

    /** Puts dividends back in. */
    Investor dividends() {
        reinvests = true;
        return this;
    }

    /** Makes all parts equal again after so many days. */
    Investor rebalance(int days) {
        rebalance = days;
        return this;
    }

    /** Sells a part of everything else for the new company after a bankruptcy. */
    Investor buysBack() {
        buysBack = true;
        return this;
    }

    /** Brings the same money again after a bankruptcy. */
    Investor paysAgain() {
        paysAgain = true;
        return this;
    }

    /** Brings more money every day, in dollars. */
    Investor adds(long dollars) {
        daily = dollars;
        return this;
    }

    Investor leaves(double below) {
        leaves = below;
        return this;
    }

    Investor mines(double part) {
        invested = part;
        return this;
    }

    // --- days

    @Override
    public void play(SimWorld now) {
        if (!started) {
            world = now;
            started = true;
            put = Economy.STARTING_BALANCE;
            bring(start * 100 - Economy.STARTING_BALANCE);
            if (invested >= 0) {
                world.careers(Career.MINER, Career.HUNTER);
            }
            spread();
        } else {
            manage();
        }
        long before = world.balance();
        if (invested >= 0) {
            world.play(Activity.MINE_DEEP, SimWorld.DAY);
            world.sellAll();
            reserved += (long) (Math.max(0, world.balance() - before) * (1 - invested));
        } else {
            world.rest((Economy.DAY - world.now % Economy.DAY) / 1200.0);
        }
    }

    @Override
    public void step(SimWorld now) {
        for (int i = 0; i < MARKS.length; i++) {
            if (now.now == MARKS[i] * Economy.DAY) {
                worth[i] = now.worth() / 100.0;
                paid[i] = put / 100.0;
            }
        }
    }

    /** Call it when the time is over. */
    void finish() {
        worth[MARKS.length] = world.worth() / 100.0;
        paid[MARKS.length] = put / 100.0;
    }

    /** What the window of the exchange calls the profit of all shares, in dollars. */
    double shown() {
        long sum = 0;
        for (Company company : companies) {
            sum += world.stocks.value(world.player, company) - world.stocks.paid(world.player, company);
        }
        return sum / 100.0;
    }

    double worth(int mark) {
        return worth[mark];
    }

    double paid(int mark) {
        return paid[mark];
    }

    private void bring(long cents) {
        if (cents > 0) {
            world.grant(cents);
            put += cents;
        }
    }

    private void manage() {
        for (Company company : companies) {
            if (world.stocks.shares(world.player, company) > 0) {
                had.add(company);
            } else if (had.remove(company)) {
                gone.add(company);
            }
        }
        bring(daily * 100);
        for (Company company : new ArrayList<>(gone)) {
            if (world.stocks.isOpen(company) && (paysAgain || buysBack)) {
                gone.remove(company);
                if (paysAgain) {
                    bring(start * 100);
                    buy(company, start * 100);
                } else {
                    long part = value() / companies.length;
                    for (Company other : companies) {
                        sell(other, world.stocks.shares(world.player, other) / companies.length);
                    }
                    buy(company, part);
                }
            }
        }
        if (leaves > 0) {
            for (Company company : companies) {
                if (world.stocks.isOpen(company) && world.stocks.price(company) < leaves * company.start) {
                    sell(company, world.stocks.shares(world.player, company));
                    had.remove(company);
                }
            }
        }
        if (rebalance > 0 && world.day() % rebalance == 0) {
            balance();
        } else if (reinvests || daily > 0 || invested > 0) {
            next();
        }
    }

    // --- shares

    private long cash() {
        return Math.max(0, world.balance() - reserved);
    }

    private long value() {
        long sum = cash();
        for (Company company : companies) {
            sum += world.stocks.value(world.player, company);
        }
        return sum;
    }

    private boolean isWanted(Company company) {
        return world.stocks.isOpen(company) && !gone.contains(company) && world.stocks.price(company) >= leaves * company.start;
    }

    private void buy(Company company, long cents) {
        int count = world.stocks.affordable(world.player, company, Math.min(cents, cash()));
        if (count > 0) {
            world.stocks.buy(world.economy, world.player, company, count);
            had.add(company);
        }
    }

    private void sell(Company company, int count) {
        if (count > 0) {
            world.stocks.sell(world.economy, world.player, company, count);
        }
    }

    /** Equal parts for all, and what is left over for those that can still be bought. Little money buys single shares first. */
    private void spread() {
        List<Company> cheapest = new ArrayList<>(List.of(companies));
        cheapest.sort(Comparator.comparingLong(world.stocks::price));
        for (Company company : cheapest) {
            if (isWanted(company) && world.stocks.shares(world.player, company) == 0) {
                buy(company, world.stocks.cost(company, 1));
            }
        }
        for (int round = 0; round < 5; round++) {
            List<Company> open = new ArrayList<>();
            for (Company company : companies) {
                if (isWanted(company) && world.stocks.affordable(world.player, company, cash()) > 0) {
                    open.add(company);
                }
            }
            long part = open.isEmpty() ? 0 : cash() / open.size();
            boolean isSmall = open.stream().allMatch(company -> world.stocks.affordable(world.player, company, part) == 0);
            for (Company company : open) {
                buy(company, isSmall ? cash() : part);
            }
        }
    }

    /** All money goes into one company, and next time into another one. */
    private void next() {
        for (int i = 0; i < companies.length; i++) {
            Company company = companies[turn++ % companies.length];
            if (isWanted(company) && world.stocks.affordable(world.player, company, cash()) > 0) {
                buy(company, cash());
                return;
            }
        }
    }

    private void balance() {
        List<Company> wanted = new ArrayList<>();
        for (Company company : companies) {
            if (isWanted(company)) {
                wanted.add(company);
            }
        }
        if (wanted.isEmpty()) {
            return;
        }
        long part = value() / wanted.size();
        for (Company company : wanted) {
            long price = world.stocks.price(company);
            sell(company, (int) Math.max(0, world.stocks.shares(world.player, company) - part / price));
        }
        for (Company company : wanted) {
            buy(company, part - world.stocks.shares(world.player, company) * world.stocks.price(company));
        }
        spread();
    }
}
