package betterminecraft.economy;

/** One line of prices.tsv. */
public final class Price {
    /** Item id without the "minecraft:" namespace. */
    public final String item;
    /** What the shop charges for one, in cents. */
    public final long buyCents;
    /** Items with the same market share one pool of demand, e.g. ingots, blocks and tools of iron. */
    public final String market;
    public final String category;
    /** False for goods whose contents this price does not know, such as potions, which have prices of their own. */
    public final boolean buyable;
    /** True if this good can become a daily demand. */
    public final boolean demandable;

    public Price(String item, long buyCents, String market, String category, boolean buyable, boolean demandable) {
        this.item = item;
        this.buyCents = buyCents;
        this.market = market;
        this.category = category;
        this.buyable = buyable;
        this.demandable = demandable;
    }
}
