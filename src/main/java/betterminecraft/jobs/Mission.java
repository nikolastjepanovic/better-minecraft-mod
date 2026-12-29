package betterminecraft.jobs;

import betterminecraft.SaveFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** One mission of one player, offered or under way. Contains no Minecraft classes. */
public final class Mission {
    public enum Kind {
        BOUNTY("Bounty", "Find the outlaw and end the hunt. The gang will not just watch"),
        BEAST("Beast hunt", "Something far too big is out there. Kill it"),
        DELIVERY("Dangerous delivery", "Carry a parcel that others want. Expect an ambush. If you die, it is lost"),
        TREASURE("Treasure map", "Follow the clues, beat the guards and dig up the chest"),
        DEFENSE("Defend the village", "Bandits are coming. Hold out until their leader falls. Do not die or leave"),
        HEIST("Heist", "Take the stolen goods out of the bandits' camp and bring them back here");

        public final String title;
        public final String text;

        Kind(String title, String text) {
            this.title = title;
            this.text = text;
        }
    }

    public static final int LEVELS = 3;

    public final Kind kind;
    /** 1 to {@link #LEVELS}. */
    public final int level;
    /** Who or what it is about. */
    public final String name;
    /** The entity of the boss, or the item in the camp. Empty if there is neither. */
    final String subject;
    /** Cents. */
    public final long pay;
    /** The item that comes on top, and how many of it. */
    public final String item;
    public final int count;

    // --- once it is under way

    /** How far it is. What the number means depends on the kind. */
    int step;
    /** Where to go now. */
    int x;
    int z;
    /** Where the player came from. */
    int startX;
    int startZ;
    /** Where the chest is, or how high the camp lies. */
    int y;
    /** Everybody who has to be beaten, and the boss among them or null. */
    final Set<UUID> enemies = new LinkedHashSet<>();
    UUID boss;
    /** The customer who waits for a parcel, or null. */
    UUID customer;
    /** Blocks that were put up for the camp, as "x,y,z,id". They are taken away again. */
    final List<String> blocks = new ArrayList<>();

    /** As of the last look, not saved. */
    double lastDistance = -1;
    boolean closer = true;
    int waited;
    int missing;
    int away;
    boolean opened;
    float progress;

    Mission(Kind kind, int level, String name, String subject, long pay, String item, int count) {
        this.kind = kind;
        this.level = level;
        this.name = name;
        this.subject = subject;
        this.pay = pay;
        this.item = item;
        this.count = count;
    }

    public String levelName() {
        return new String[] {"Easy", "Hard", "Deadly"}[level - 1];
    }

    public String title() {
        switch (kind) {
            case BOUNTY:
                return "Wanted: " + name;
            case BEAST:
                return "Beast: " + name;
            case DELIVERY:
                return "Parcel: " + name;
            case TREASURE:
                return "Treasure of " + name;
            case DEFENSE:
                return "Village under attack";
            default:
                return "Stolen: " + name;
        }
    }

    /** Ambushes on the way, places on the map, or waves. */
    int steps() {
        return level + (kind == Kind.DELIVERY ? 0 : kind == Kind.TREASURE ? 1 : 2);
    }

    String write() {
        StringBuilder text = new StringBuilder();
        for (Object part : new Object[] {kind, level, name, subject, pay, item, count, step, x, z, startX, startZ, y, join(enemies),
            boss == null ? "" : boss, customer == null ? "" : customer, String.join(" ", blocks)}) {
            text.append(text.length() == 0 ? "" : "~").append(part);
        }
        return text.toString();
    }

    static Mission read(String text) {
        String[] f = text.split("~", -1);
        Mission mission = new Mission(Kind.valueOf(f[0]), Integer.parseInt(f[1]), f[2], f[3], Long.parseLong(f[4]), f[5], Integer.parseInt(f[6]));
        SaveFile.require(mission.level >= 1 && mission.level <= LEVELS, text);
        mission.step = Integer.parseInt(f[7]);
        mission.x = Integer.parseInt(f[8]);
        mission.z = Integer.parseInt(f[9]);
        mission.startX = Integer.parseInt(f[10]);
        mission.startZ = Integer.parseInt(f[11]);
        mission.y = Integer.parseInt(f[12]);
        mission.enemies.addAll(ids(f[13]));
        mission.boss = f[14].isEmpty() ? null : UUID.fromString(f[14]);
        mission.customer = f[15].isEmpty() ? null : UUID.fromString(f[15]);
        if (!f[16].isEmpty()) {
            mission.blocks.addAll(Arrays.asList(f[16].split(" ")));
        }
        return mission;
    }

    static String join(Set<UUID> ids) {
        StringBuilder text = new StringBuilder();
        for (UUID id : ids) {
            text.append(text.length() == 0 ? "" : " ").append(id);
        }
        return text.toString();
    }

    static Set<UUID> ids(String text) {
        Set<UUID> ids = new LinkedHashSet<>();
        for (String id : text.split(" ")) {
            if (!id.isEmpty()) {
                ids.add(UUID.fromString(id));
            }
        }
        return ids;
    }
}
