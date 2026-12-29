package betterminecraft;

import betterminecraft.inventory.ExtraSlots;
import betterminecraft.jobs.Career;
import betterminecraft.jobs.JobCheats;
import betterminecraft.jobs.Mission;
import betterminecraft.jobs.MobJobs;
import betterminecraft.jobs.Wages;
import betterminecraft.power.EnergyWeapon;
import betterminecraft.power.Machine;
import betterminecraft.power.MobCheats;
import betterminecraft.power.PowerBlock;
import betterminecraft.power.PowerItems;
import betterminecraft.power.SuitPiece;
import betterminecraft.vehicle.ElectricVehicle;
import betterminecraft.vehicle.Helicopter;
import betterminecraft.vehicle.Vehicles;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Careers, missions, villagers and mobs. Goes on after a failure, and names all of them at the end. */
final class MobPlay extends MorePlay {
    private static final int SIZE = 36;
    private static final int HITS = 60;
    /** Monsters with more health than this do not vanish in a shield. */
    private static final int VANISHES = 60;
    /** Ticks in which a shield has pushed them out. */
    private static final int PUSHED = 40;

    private final List<String> failures = new ArrayList<>();
    /** Only this scene is played, for example "delivery" in the part "village-delivery". */
    private String only = "";
    private final StringBuilder notes = new StringBuilder();

    private interface Scene {
        void play() throws Exception;
    }

    @Override
    void play(String part) throws Exception {
        boolean all = part.equals("all");
        if (part.startsWith("mobs-") || part.startsWith("village-") || part.startsWith("missions2-") || part.startsWith("mobs2-") || part.startsWith("raids-")) {
            only = part.substring(part.indexOf('-') + 1);
            part = part.substring(0, part.indexOf('-'));
        }
        if (all || part.equals("mobs")) {
            prepare();
            scene("work", this::work);
            scene("hunting", this::hunting);
            scene("table", this::table);
            scene("body", this::attacked);
            scene("blocks", this::blocks);
            scene("alive", this::alive);
        }
        if (all || part.equals("village")) {
            prepare();
            scene("offers", this::offers);
            scene("trading", this::trading);
            scene("levels", this::levels);
            scene("heist", this::heist);
            scene("changed", this::changed);
            scene("peaceful", this::peaceful);
            scene("delivery", this::delivery);
            scene("treasure", this::treasure);
            scene("defense", this::defense);
            scene("beasts", this::beasts);
            scene("rejoined", this::rejoined);
            scene("raid", this::raid);
        }
        if (all || part.equals("missions2")) {
            prepare();
            scene("ceiling", this::ceiling);
            scene("modes", this::modes);
            scene("digging", this::digging);
            scene("magnet", this::magnet);
            scene("riders", this::riders);
            scene("elsewhere", this::elsewhere);
            scene("leaving", this::leaving);
            scene("island", this::island);
            scene("omen", this::omen);
        }
        if (all || part.equals("mobs2")) {
            prepare();
            scene("endermen", this::endermen);
            scene("cats", this::cats);
            scene("shaft", this::shaft);
            scene("drones", this::drones);
            scene("site", this::site);
            scene("farms", this::farms);
            scene("hopper", this::hopper);
        }
        if (all || part.equals("raids")) {
            prepare();
            scene("appear", this::appear);
            scene("villagers", this::villagers);
        }
        if (part.equals("mobs2") || part.equals("raids") || part.equals("mobs") || part.equals("village") || part.equals("missions2") || all) {
            Files.write(Paths.get("mobs-" + part + ".md"), notes.toString().getBytes(StandardCharsets.UTF_8));
            check(failures.isEmpty(), failures.size() + " failures: " + String.join(" | ", failures));
        }
    }

    private void scene(String name, Scene scene) throws Exception {
        if (!only.isEmpty() && !only.equals(name)) {
            return;
        }
        long start = System.nanoTime();
        try {
            scene.play();
        } catch (Throwable e) {
            e.printStackTrace(System.out);
            failures.add(name + ": " + e);
        }
        System.out.println("PLAYTEST scene " + name + " took " + (System.nanoTime() - start) / 1_000_000_000 + " s, failures so far: " + failures.size());
        try { // whatever happened, the next one starts alone
            onServer(() -> {
                player().stopRiding();
                if (MobJobs.current(player()) != null) {
                    MobJobs.giveUp(player());
                }
                server().setDifficulty(Difficulty.NORMAL, true);
                sweep();
                return null;
            });
            close();
            clear();
        } catch (Throwable e) {
            failures.add("after " + name + ": " + e);
        }
    }

    private void expect(boolean condition, String message) {
        if (!condition) {
            System.out.println("PLAYTEST failure: " + message);
            failures.add(message);
        }
    }

    private void note(String line) {
        System.out.println("NOTE " + line);
        notes.append(line).append('\n');
    }

    private net.minecraft.server.MinecraftServer server() {
        return client.getSingleplayerServer();
    }

    private ServerLevel level() {
        return (ServerLevel) Compat.level(player());
    }

    private Vec3 at(double x, double y, double z) {
        return new Vec3(lab.getX() + x, lab.getY() + y, lab.getZ() + z);
    }

    /** A large empty platform at night on which nothing appears by itself. */
    private void prepare() throws Exception {
        onServer(() -> {
            GameRules rules = level().getGameRules();
            rules.set(GameRules.SPAWN_MOBS, false, server());
            rules.set(GameRules.SPAWN_PATROLS, false, server());
            rules.set(GameRules.SPAWN_WANDERING_TRADERS, false, server());
            rules.set(GameRules.SPAWN_PHANTOMS, false, server());
            rules.set(GameRules.ADVANCE_TIME, false, server());
            rules.set(GameRules.ADVANCE_WEATHER, false, server());
            return null;
        });
        console("time set midnight");
        console("weather clear");
        platform(60, -SIZE, SIZE, -SIZE, SIZE, Blocks.STONE);
        waitFor("the platform", 30, () -> onServer(() -> level().isPositionEntityTicking(lab.offset(SIZE, 0, SIZE)) && level().isPositionEntityTicking(lab.offset(-SIZE, 0, -SIZE))));
        safe(true);
    }

    /** Nothing but the player stays on the platform. */
    private void sweep() {
        for (Entity entity : level().getEntitiesOfClass(Entity.class, new AABB(lab).inflate(120))) {
            if (entity != player() && !(entity instanceof net.minecraft.world.entity.player.Player)) {
                entity.discard();
            }
        }
    }

    private static List<EntityType<?>> types() {
        List<EntityType<?>> types = new ArrayList<>();
        BuiltInRegistries.ENTITY_TYPE.forEach(types::add);
        return types;
    }

    private static String name(EntityType<?> type) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
    }

    @SuppressWarnings("unchecked")
    private <T extends Entity> T make(String id) {
        return (T) Compat.create(level(), id);
    }

    @SuppressWarnings("unchecked")
    private <T extends Entity> T put(String id, double x, double y, double z) {
        return (T) put(make(id), x, y, z);
    }

    private <T extends Entity> T put(T entity, double x, double y, double z) {
        Vec3 at = at(x, y, z);
        entity.snapTo(at.x, at.y, at.z, 0, 0);
        if (entity instanceof Mob mob) {
            mob.setPersistenceRequired();
        }
        level().addFreshEntity(entity);
        return entity;
    }

    private long money() throws java.io.IOException {
        return BetterMinecraftMod.economy(server()).balance(player().getUUID());
    }

    /** What the player gets for this at once. On the server. */
    private long paid(Callable<?> work) throws Exception {
        long before = money();
        work.call();
        return money() - before;
    }

    private static long percent(long cents) {
        return cents * Career.percent(Career.HIGHEST_LEVEL) / 100;
    }

    // --- careers

    private void work() throws Exception {
        BlockPos at = lab.above(3);
        put(0, new ItemStack(Items.NETHERITE_PICKAXE));
        select(0);
        become(Career.MINER, 50);
        onServer(() -> {
            for (Map.Entry<String, Long> entry : Wages.MINING.entrySet()) {
                set(at, Compat.block(entry.getKey()).defaultBlockState());
                long first = paid(() -> player().gameMode.destroyBlock(at));
                expect(first == percent(entry.getValue()), "mining " + entry.getKey() + " pays " + first);
            }
            // Not the work of the player
            expect(paid(() -> {
                for (int i = 0; i < 4; i++) {
                    set(at, Blocks.DIAMOND_ORE.defaultBlockState());
                    if (i == 0) {
                        level().destroyBlock(at, true, player());
                    } else if (i == 1) {
                        level().destroyBlock(at, true);
                    } else if (i == 2) {
                        level().explode(null, at.getX() + 0.5, at.getY() + 1.5, at.getZ() + 0.5, 4, net.minecraft.world.level.Level.ExplosionInteraction.TNT);
                    } else {
                        level().setBlock(at, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
                return null;
            }) == 0, "explosions and machines do not pay a miner");
            return null;
        });
        put(0, onServer(() -> new betterminecraft.tools.SuperTool(betterminecraft.tools.SuperTool.Kind.PICKAXE, 5).create(player())));
        onServer(() -> {
            for (String id : new String[] {"stone", "diamond_ore"}) {
                for (int x = -2; x <= 2; x++) {
                    for (int y = -1; y <= 3; y++) {
                        set(at.offset(x, y, 0), Compat.block(id).defaultBlockState());
                    }
                }
                player().snapTo(at.getX() + 0.5, at.getY() - 1, at.getZ() - 2.5, 0, 0);
                long got = paid(() -> player().gameMode.destroyBlock(at));
                int left = 0;
                for (int x = -2; x <= 2; x++) {
                    for (int y = -1; y <= 3; y++) {
                        left += level().getBlockState(at.offset(x, y, 0)).isAir() ? 0 : 1;
                    }
                }
                int blocks = id.equals("stone") ? 1 : 25;
                expect(left == 0 && Math.abs(got - blocks * percent(Wages.MINING.get(id))) <= 25, "a 5x5 pickaxe leaves " + left + " of 25 " + id + " and pays " + got);
            }
            return null;
        });
        put(0, new ItemStack(Items.NETHERITE_PICKAXE));
        List<String> unpaid = onServer(() -> {
            List<String> found = new ArrayList<>();
            for (Block block : BuiltInRegistries.BLOCK) {
                String id = Compat.id(block).replace("minecraft:", "");
                boolean stone = id.endsWith("_ore") || id.equals("ancient_debris") || block.defaultBlockState().is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)
                    || block.defaultBlockState().is(net.minecraft.tags.BlockTags.BASE_STONE_NETHER) || id.equals("cinnabar") || id.equals("sulfur");
                boolean wood = (id.endsWith("_log") || id.endsWith("_stem")) && !id.startsWith("stripped_") && block.defaultBlockState().is(net.minecraft.tags.BlockTags.LOGS);
                if (stone && !Wages.MINING.containsKey(id) || wood && !Wages.HARVEST.containsKey(id)) {
                    found.add(id);
                }
            }
            return found;
        });
        expect(unpaid.isEmpty(), "every ore, stone and wood pays, but not " + unpaid);

        become(Career.FARMER, 50);
        onServer(() -> {
            level().getGameRules().set(GameRules.BLOCK_DROPS, true, server());
            for (Map.Entry<String, Long> entry : Wages.HARVEST.entrySet()) {
                Block block = Compat.block(entry.getKey());
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    if (Compat.hasAge(state) && !entry.getKey().matches("sugar_cane|cactus") || state == block.defaultBlockState()) {
                        level().setBlock(at, state, 2 | 16);
                        boolean ripe = !Compat.hasAge(state) || entry.getKey().matches("sugar_cane|cactus") || Compat.isRipe(state);
                        long got = paid(() -> player().gameMode.destroyBlock(at));
                        expect(got == (ripe ? percent(entry.getValue()) : 0), "harvesting " + state + " pays " + got);
                    }
                }
            }
            return null;
        });
        onServer(() -> {
            StringBuilder bred = new StringBuilder();
            StringBuilder tamed = new StringBuilder();
            for (EntityType<?> type : types()) {
                Entity one = type.create(level(), EntitySpawnReason.COMMAND);
                if (one instanceof Animal mother) {
                    Animal father = (Animal) type.create(level(), EntitySpawnReason.COMMAND);
                    for (Animal parent : new Animal[] {mother, father}) {
                        put(parent, 0, 0, 0);
                        parent.finalizeSpawn(level(), level().getCurrentDifficultyAt(parent.blockPosition()), EntitySpawnReason.COMMAND, null);
                        parent.setAge(0);
                    }
                    mother.setInLove(player());
                    father.setInLove(player());
                    long got = paid(() -> {
                        mother.spawnChildFromBreeding(level(), father);
                        return null;
                    });
                    bred.append(' ').append(name(type)).append('=').append(got);
                    expect(got == percent(15_00) || got == 0, "breeding " + name(type) + " pays " + got);
                    long pet = paid(() -> {
                        if (father instanceof TamableAnimal animal) {
                            animal.tame(player());
                        } else if (father instanceof AbstractHorse horse) {
                            horse.tameWithName(player());
                        }
                        return null;
                    });
                    if (father instanceof TamableAnimal || father instanceof AbstractHorse) {
                        tamed.append(' ').append(name(type)).append('=').append(pet);
                        expect(pet == percent(60_00), "taming " + name(type) + " pays " + pet);
                    }
                }
                sweep();
            }
            note("bred, in cents at level 50:" + bred);
            note("tamed, in cents at level 50:" + tamed);
            return null;
        });

        become(Career.FISHER, 50);
        pause(1200);
        long poor = balance();
        onServer(() -> {
            player().awardStat(net.minecraft.stats.Stats.FISH_CAUGHT, 3);
            return null;
        });
        pause(1200);
        expect(balance() - poor == 3 * percent(20_00), "three fish pay " + (balance() - poor));

        // Two halves of a slab are one block to break
        become(Career.BUILDER, 1);
        long before = balance();
        for (int i = 0; i < 6; i++) {
            BlockPos floor = lab.offset(0, -1, 3);
            placeOn(floor, new ItemStack(Items.OAK_SLAB));
            onServer(() -> {
                level().setBlock(floor.above(), Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE,
                    net.minecraft.world.level.block.state.properties.SlabType.DOUBLE), 2);
                player().awardStat(net.minecraft.stats.Stats.ITEM_USED.get(Items.OAK_SLAB));
                return player().gameMode.destroyBlock(floor.above());
            });
        }
        pause(2500);
        note("six times the same double slab pays a builder " + (balance() - before) + " cents");
        onServer(() -> {
            StringBuilder other = new StringBuilder();
            for (net.minecraft.world.item.Item item : Compat.items()) {
                String id = Compat.id(item);
                if (id.startsWith("minecraft:") && item instanceof net.minecraft.world.item.BlockItem && !MobJobs.isBuilding(id.substring(10))) {
                    other.append(' ').append(id.substring(10));
                }
            }
            note("no building blocks:" + other);
            return null;
        });
    }

    private void hunting() throws Exception {
        become(Career.HUNTER, 50);
        onServer(() -> {
            level().getGameRules().set(GameRules.MOB_DROPS, false, server());
            StringBuilder pays = new StringBuilder();
            int i = 0;
            for (EntityType<?> type : types()) {
                if (type.create(level(), EntitySpawnReason.COMMAND) instanceof Mob mob) {
                    long expected = MobJobs.hunting(mob);
                    double x = i++ % 2 == 0 ? -30 : 30; // never a farm
                    put(mob, x, 0, 0);
                    mob.setPermanentlyInvulnerable(false);
                    long got = paid(() -> mob.hurtServer(level(), player().damageSources().playerAttack(player()), 1_000_000));
                    expect(got == percent(expected), "killing " + name(type) + " pays " + got + " and not " + percent(expected));
                    pays.append(' ').append(name(type)).append('=').append(expected);
                    boolean dangerous = mob instanceof net.minecraft.world.entity.monster.Enemy;
                    expect(expected > 0 == dangerous, name(type) + (dangerous ? " is a monster and pays nothing" : " is no monster and pays " + expected));
                    sweep();
                }
            }
            note("hunting, in cents at level 1:" + pays);
            return null;
        });
        // Different ways to kill
        onServer(() -> {
            player().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            String[] ways = {"arrow", "wolf", "fall after a hit", "lava after a hit", "TNT", "turret", "fence", "fall alone", "golem"};
            boolean[] pays = {true, true, true, true, true, false, false, false, false};
            for (int i = 0; i < ways.length; i++) {
                Mob husk = put("husk", i % 2 == 0 ? -30 : 30, 0, 0);
                husk.setNoAi(true);
                int way = i;
                var sources = level().damageSources();
                long got = paid(() -> {
                    if (way == 2 || way == 3) {
                        husk.hurtServer(level(), sources.playerAttack(player()), 1);
                        husk.setInvulnerableTime(0);
                        husk.damageCooldownTime = 0;
                    }
                    husk.setHealth(1);
                    switch (way) {
                        case 0 -> husk.hurtServer(level(), sources.arrow(new Arrow(level(), player(), Compat.electricArrows(1), new ItemStack(Items.BOW)), player()), 50);
                        case 1 -> {
                            TamableAnimal wolf = put("wolf", 0, 0, 0);
                            wolf.setTame(true, false);
                            wolf.setOwner(player());
                            husk.hurtServer(level(), sources.mobAttack(wolf), 50);
                        }
                        case 2, 7 -> husk.hurtServer(level(), sources.fall(), 50);
                        case 3 -> husk.hurtServer(level(), sources.lava(), 50);
                        case 4 -> husk.hurtServer(level(), sources.explosion(new net.minecraft.world.entity.item.PrimedTnt(level(), 0, 0, 0, player()), player()), 50);
                        case 5 -> MobCheats.turret(level(), husk.blockPosition().offset(3, 0, 0), husk);
                        case 6 -> MobCheats.fence(level(), husk.blockPosition());
                        default -> husk.hurtServer(level(), sources.mobAttack(put("iron_golem", 0, 0, 0)), 50);
                    }
                    return null;
                });
                expect(!husk.isAlive(), ways[i] + " kills");
                expect(got > 0 == pays[i], "a kill by " + ways[i] + " pays " + got);
                sweep();
            }
            level().getGameRules().set(GameRules.MOB_DROPS, true, server());
            return null;
        });
    }

    // --- every mob and every device

    private void dress(boolean suit) {
        SuitPiece.Kind[] kinds = SuitPiece.Kind.values();
        for (int i = 0; i < 4; i++) {
            Compat.inventory(player()).setItem(39 - i, suit ? PowerItems.create(kinds[i], 0)
                : new ItemStack(new net.minecraft.world.item.Item[] {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS}[i]));
        }
    }

    private void undress() {
        for (int i = 36; i < 40; i++) {
            Compat.inventory(player()).setItem(i, ItemStack.EMPTY);
        }
    }

    /** Health this takes, after which the creature is as before. */
    private String loss(LivingEntity victim, Callable<?> attack) throws Exception {
        victim.setHealth(victim.getMaxHealth());
        victim.setInvulnerableTime(0);
        victim.damageCooldownTime = 0;
        float before = victim.getHealth();
        attack.call();
        boolean dead = victim.isDeadOrDying();
        float loss = before - victim.getHealth();
        return dead ? "dies" : loss == 0 ? "0" : String.format(Locale.ROOT, "-%.1f", loss).replace(".0", "");
    }

    /** What a hit of this creature costs the player. */
    private float hit(Mob mob, boolean suit) throws ReflectiveOperationException {
        dress(suit);
        var update = LivingEntity.class.getDeclaredMethod("detectEquipmentUpdates"); // the armor counts from the next tick on
        update.setAccessible(true);
        update.invoke(player());
        player().getAbilities().invulnerable = false;
        float loss = 0;
        try {
            for (int i = 0; i < HITS; i++) { // some hit harder now and then
                player().setInvulnerableTime(0);
                player().damageCooldownTime = 0;
                player().setHealth(1000);
                mob.doHurtTarget(level(), player());
                loss += 1000 - player().getHealth();
            }
        } catch (IllegalArgumentException e) {
            return -1; // no attack of this kind
        } finally {
            player().getAbilities().invulnerable = true;
            player().removeAllEffects();
            player().setDeltaMovement(Vec3.ZERO);
            player().setHealth(1000);
        }
        return loss / HITS;
    }

    private record Case(String name, Callable<LivingEntity> maker) {
    }

    private void table() throws Exception {
        List<Case> cases = new ArrayList<>();
        for (EntityType<?> type : types()) {
            boolean mob = onServer(() -> type.create(level(), EntitySpawnReason.COMMAND) instanceof LivingEntity one && !(one instanceof net.minecraft.world.entity.player.Player));
            if (mob) {
                cases.add(new Case(name(type), () -> (LivingEntity) type.create(level(), EntitySpawnReason.COMMAND)));
            }
        }
        cases.add(new Case("husk, named", () -> named("husk")));
        cases.add(new Case("husk, baby", () -> baby("husk")));
        cases.add(new Case("wither, named", () -> named("wither")));
        cases.add(new Case("cow, baby", () -> baby("cow")));
        cases.add(new Case("villager, baby", () -> baby("villager")));
        cases.add(new Case("wolf, tame", () -> {
            TamableAnimal wolf = make("wolf");
            wolf.setTame(true, true);
            wolf.setOwner(player());
            return wolf;
        }));
        for (String angry : new String[] {"enderman", "zombified_piglin", "wolf", "piglin"}) {
            cases.add(new Case(angry + ", angry at the player", () -> {
                Mob one = make(angry);
                if (one instanceof net.minecraft.world.entity.NeutralMob neutral) {
                    neutral.setTimeToRemainAngry(1000);
                    neutral.setPersistentAngerTarget(net.minecraft.world.entity.EntityReference.of(player()));
                }
                one.setTarget(player());
                return one;
            }));
        }
        cases.add(new Case("slime, large", () -> {
            net.minecraft.world.entity.monster.cubemob.AbstractCubeMob slime = make("slime");
            slime.setSize(4, true);
            return slime;
        }));
        cases.add(new Case("zombie_villager, being cured", () -> {
            Mob one = make("zombie_villager");
            var method = one.getClass().getDeclaredMethod("startConverting", java.util.UUID.class, int.class);
            method.setAccessible(true);
            method.invoke(one, player().getUUID(), 4000);
            return one;
        }));

        note("| Mob | Class | Turret | Shield, 10 blocks | Shield, 22 blocks | Radar | Fence | Raygun | Stunner | Repulsor | Electric arrow | Hits the player: netherite / suit | Goes for the drone's body | Body notices its hit | Electric boat / oak boat |");
        note("| " + "--- | ".repeat(15).trim());
        Map<String, String[]> rows = new TreeMap<>();
        Map<String, Integer> order = new HashMap<>();
        onServer(() -> {
            player().getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000); // survives everything
            for (Case one : cases) {
                order.put(one.name, order.size());
                try {
                    rows.put(one.name, row(one));
                } catch (Throwable e) {
                    e.printStackTrace(System.out);
                    failures.add("table, " + one.name + ": " + e);
                }
                sweep();
            }
            undress();
            player().getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
            player().setHealth(20);
            player().getAbilities().flying = false;
            player().onUpdateAbilities();
            return null;
        });
        try {
            bodies(cases, rows);
        } finally {
            rows.entrySet().stream().sorted(java.util.Comparator.comparingInt(row -> order.get(row.getKey())))
                .forEach(row -> note("| " + row.getKey() + " | " + String.join(" | ", java.util.Arrays.copyOfRange(row.getValue(), 1, 15)) + " |"));
        }
    }

    /** Who goes for the body of a player who is a drone. */
    private void bodies(List<Case> cases, Map<String, String[]> rows) throws Exception {
        put(0, PowerItems.createDrone(40_000));
        select(0);
        face(0.5, 0, 0.5, 180);
        safe(false);
        waitFor("the ground", 10, () -> onServer(() -> player().onGround()));
        pause(1200);
        aim(0);
        use();
        pause(1500);
        if (!isDrone()) {
            screenshot("no-drone");
            note("no drone: " + onServer(() -> {
                var source = player().getLastDamageSource();
                StringBuilder there = new StringBuilder(source == null ? "no damage" : source + " by " + source.getEntity() + " with " + source.getDirectEntity());
                level().getEntitiesOfClass(Entity.class, player().getBoundingBox().inflate(100)).forEach(entity -> there.append(", ").append(entity));
                return there.toString();
            }));
        }
        waitFor("the drone", 10, this::isDrone);
        onServer(() -> {
            LivingEntity body = MobCheats.body(player());
            for (Case one : cases) {
                String[] row = rows.get(one.name);
                LivingEntity entity = one.maker.call();
                if (row == null || !(entity instanceof Mob mob)) {
                    continue;
                }
                mob.setTarget(null);
                Vec3 at = body.position();
                put(mob, at.x - lab.getX() + 6, 0, at.z - lab.getZ());
                MobCheats.lure(player());
                row[12] = mob.getTarget() == body ? "yes" : "no";
                boolean expected = isHostile(mob) && !one.name.matches("warden|breeze"); // the first has to hear somebody, the other only attacks players and golems
                expect(expected == (mob.getTarget() == body), one.name + (expected ? " leaves the body of the drone alone" : " attacks the body of the drone"));
                row[13] = MobCheats.hitsBody(player(), mob) ? "yes" : "-";
                mob.discard();
            }
            return null;
        });
        check(isDrone(), "none of this ended the flight");
        pause(500);
        press(client.options.keyUse);
        waitFor("the way back", 20, () -> !isDrone());
        safe(true);
    }

    /** Monsters with a mind of their own walk to the body of a player who is a drone, and hit it. */
    private void attacked() throws Exception {
        healthy(1000);
        for (String id : new String[] {"husk", "hoglin", "zoglin", "piglin_brute"}) {
            clear();
            face(0.5, 0, 0.5, 180);
            safe(false);
            put(0, PowerItems.createDrone(40_000));
            select(0);
            waitFor("the ground", 10, () -> onServer(() -> player().onGround()));
            pause(1200);
            aim(0);
            use();
            waitFor("the drone", 10, this::isDrone);
            long start = System.nanoTime();
            onServer(() -> {
                Mob mob = put(id, 7, 0, 7);
                if (mob instanceof net.minecraft.world.entity.monster.hoglin.Hoglin hoglin) {
                    hoglin.setImmuneToZombification(true);
                } else if (mob instanceof net.minecraft.world.entity.monster.piglin.AbstractPiglin piglin) {
                    piglin.setImmuneToZombification(true);
                }
                return null;
            });
            while (isDrone() && System.nanoTime() - start < 15_000_000_000L) {
                pause(200);
            }
            boolean hit = !isDrone();
            note(id + (hit ? " hits the body of the drone after " + (System.nanoTime() - start) / 1_000_000_000 + " s" : " does not hit the body of the drone in 15 s"));
            expect(hit, id + " hits the body of the drone");
            if (!hit) {
                press(client.options.keyUse);
                waitFor("the way back", 20, () -> !isDrone());
            }
            onServer(() -> {
                sweep();
                return null;
            });
        }
        safe(true);
        healthy(20);
    }

    /** Dangerous by itself, and without a name. */
    private static boolean isHostile(Mob mob) {
        String id = Compat.id(mob).replace("minecraft:", "");
        return mob instanceof net.minecraft.world.entity.monster.Enemy && !mob.hasCustomName() && !id.matches("enderman|zombified_piglin|piglin");
    }

    private LivingEntity named(String id) {
        Mob mob = make(id);
        mob.setCustomName(Compat.text("Bob"));
        return mob;
    }

    private LivingEntity baby(String id) {
        Mob mob = make(id);
        mob.setBaby(true);
        return mob;
    }

    private String[] row(Case one) throws Exception {
        String[] row = new String[15];
        java.util.Arrays.fill(row, "-");
        LivingEntity entity = one.maker.call();
        Mob mob = entity instanceof Mob m ? m : null;
        row[1] = mob == null ? "thing" : isHostile(mob) ? "hostile" : mob instanceof net.minecraft.world.entity.monster.Enemy ? "spared" : "peaceful";
        boolean hostile = mob != null && isHostile(mob);
        if (mob != null) {
            mob.setNoAi(true);
        }
        double height = Math.max(0, entity.getBbHeight() / 2);
        double far = -8 - (entity.getBbWidth() > 8 ? entity.getBbWidth() / 2 : 0);
        put(entity, 0, 0, far);
        // The player looks at its middle
        Vec3 eyes = at(0, 0, 0);
        player().getAbilities().flying = true;
        player().snapTo(eyes.x, eyes.y, eyes.z, 0, 0);
        Vec3 middle = entity.getBoundingBox().getCenter();
        player().lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, middle);
        BlockPos turret = lab.offset(entity.getBbWidth() > 8 ? 0 : 6, 0, -8);
        if (mob != null) {
            boolean[] shot = new boolean[1];
            String loss = loss(entity, () -> shot[0] = MobCheats.turret(level(), turret, mob));
            row[2] = shot[0] ? loss : "spared";
            expect(shot[0] == hostile, one.name + (hostile ? " is not shot by a turret" : " is shot by a turret"));
            entity = again(one, entity);
        }
        LivingEntity target = entity;
        List<String> signals = MobCheats.radar(level(), lab.offset(0, 0, 4));
        row[5] = signals.isEmpty() ? "no" : "yes";
        expect(!signals.isEmpty() == hostile, one.name + (hostile ? " is not on the radar" : " is on the radar: " + signals));
        row[6] = loss(target, () -> {
            MobCheats.fence(level(), target.blockPosition());
            return null;
        });
        entity = again(one, entity);
        LivingEntity second = entity;
        ItemStack raygun = PowerItems.create(EnergyWeapon.Kind.RAYGUN, 20_000);
        player().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, raygun);
        row[7] = loss(second, () -> raygun.use(level(), player(), net.minecraft.world.InteractionHand.MAIN_HAND));
        expect(PowerItems.energy(player().getMainHandItem()) == 19_800, one.name + ": a shot takes energy");
        entity = again(one, entity);
        LivingEntity third = entity;
        ItemStack stunner = PowerItems.create(EnergyWeapon.Kind.STUNNER, 5_000);
        player().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stunner);
        String loss = loss(third, () -> stunner.use(level(), player(), net.minecraft.world.InteractionHand.MAIN_HAND));
        row[8] = loss + ", " + effects(third);
        entity = again(one, entity);
        LivingEntity fourth = entity;
        player().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        dress(true);
        fourth.setDeltaMovement(Vec3.ZERO);
        loss = loss(fourth, () -> {
            MobCheats.repulsor(player());
            return null;
        });
        row[9] = loss + (fourth.getDeltaMovement().horizontalDistance() > 0.05 ? ", pushed" : "");
        entity = again(one, entity);
        LivingEntity fifth = entity;
        AbstractArrow arrow = new Arrow(level(), player(), Compat.electricArrows(1), new ItemStack(Items.BOW));
        arrow.setPos(middle);
        arrow.setDeltaMovement(0, 0, -2);
        var onHit = AbstractArrow.class.getDeclaredMethod("onHitEntity", EntityHitResult.class);
        onHit.setAccessible(true);
        loss = loss(fifth, () -> onHit.invoke(arrow, new EntityHitResult(fifth)));
        row[10] = loss + ", " + effects(fifth);
        entity = again(one, entity);
        if (entity instanceof Mob attacker) {
            float netherite = hit(attacker, false);
            float suit = hit(attacker, true);
            row[11] = netherite < 0 ? "-" : String.format(Locale.ROOT, "%.2f / %.2f", netherite, suit);
            expect(netherite <= 0 || suit < netherite * 0.45, one.name + " hits the suit for " + suit + " and netherite for " + netherite);
        }
        if (mob != null) {
            for (int i = 0; i < 2; i++) {
                entity.discard();
                entity = one.maker.call();
                ((Mob) entity).setNoAi(true);
                put(entity, i == 0 ? -10 : -22, 0, 0);
                row[3 + i] = MobCheats.shield(level(), lab, (Mob) entity);
                boolean stays = row[3 + i].equals("passes");
                // A shulker never moves, and a giant looks in from above
                boolean rooted = i == 1 && one.name.matches("giant|shulker");
                expect(rooted || stays != hostile, one.name + " and the shield, " + (i == 0 ? "inside" : "at the edge") + ": " + row[3 + i]);
            }
            entity.discard();
            row[14] = boards(one, "electric") + " / " + boards(one, "oak");
        }
        return row;
    }

    /** A fresh one at the same place. */
    private LivingEntity again(Case one, LivingEntity before) throws Exception {
        before.discard();
        for (Entity left : level().getEntitiesOfClass(Entity.class, before.getBoundingBox().inflate(12))) {
            if (left != player()) {
                left.discard();
            }
        }
        LivingEntity next = one.maker.call();
        if (next instanceof Mob mob) {
            mob.setNoAi(true);
        }
        return put(next, 0, 0, -8 - (next.getBbWidth() > 8 ? next.getBbWidth() / 2 : 0));
    }

    private static String effects(LivingEntity entity) {
        boolean slow = entity.hasEffect(MobEffects.SLOWNESS);
        boolean weak = entity.hasEffect(MobEffects.WEAKNESS);
        return slow && weak ? "stunned" : slow ? "slow only" : weak ? "weak only" : "immune";
    }

    private String boards(Case one, String kind) throws Exception {
        AbstractBoat boat = kind.equals("oak") ? make("oak_boat") : Vehicles.boat().create(level(), EntitySpawnReason.COMMAND);
        put(boat, 0, 0, 20);
        LivingEntity entity = one.maker.call();
        put(entity, 0, 0.1, 20);
        boat.tick();
        boolean rides = entity.getVehicle() == boat;
        entity.stopRiding();
        entity.discard();
        boat.discard();
        return rides ? "gets in" : "no";
    }

    // --- blocks

    private void blocks() throws Exception {
        List<Block> all = new ArrayList<>();
        onServer(() -> {
            TreeSet<String> spawning = new TreeSet<>();
            all.addAll(kinds());
            for (Block block : BuiltInRegistries.BLOCK) {
                String id = Compat.id(block);
                if (!id.startsWith("bmm:")) {
                    continue;
                }
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    expect(!PoiTypes.hasPoi(state), "villagers take " + state + " for a workstation or bed");
                    expect(!state.is(net.minecraft.tags.BlockTags.ENDERMAN_HOLDABLE), "endermen take " + state);
                    expect(!state.is(net.minecraft.tags.BlockTags.BEDS), state + " is a bed");
                    if (failures.size() > 50) {
                        break;
                    }
                }
                expect(!(block instanceof net.minecraft.world.level.block.DoorBlock), "zombies break " + id);
                BlockPos at = lab.offset(0, 5, 0);
                level().setBlock(at, block.defaultBlockState(), 2 | 16);
                if (level().getBlockState(at).isValidSpawn(level(), at, EntityTypes.ZOMBIE)) {
                    spawning.add(id.substring(4).replaceAll("^(oak|spruce|birch|jungle|acacia|dark_oak|mangrove|cherry|pale_oak|poplar|bamboo|crimson|warped)_", "*_"));
                }
                level().setBlock(at, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            note("monsters can appear on: " + spawning);
            return null;
        });
        // A wither breaks one of each
        note("broken by a wither: " + all.size() + " kinds of blocks");
        List<BlockPos> places = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            places.add(lab.offset(-34 + i % 14 * 5, 0, -34 + i / 14 * 5));
        }
        for (boolean blast : new boolean[] {false, true}) {
            onServer(() -> {
                for (int i = 0; i < places.size(); i++) {
                    Block block = all.get(i);
                    if (block instanceof PowerBlock power) {
                        set(places.get(i), block.defaultBlockState());
                        block.setPlacedBy(level(), places.get(i), block.defaultBlockState(), player(), PowerItems.create(power.machine, 0));
                    } else {
                        level().setBlock(places.get(i), block.defaultBlockState(), 3);
                    }
                }
                return null;
            });
            pause(1500);
            onServer(() -> {
                Entity wither = make("wither");
                for (int i = 0; i < places.size(); i++) {
                    BlockPos at = places.get(i);
                    BlockState state = level().getBlockState(at);
                    expect(state.getBlock() == all.get(i), Compat.id(all.get(i)) + " still stands");
                    if (blast) { // a creeper beside it
                        level().explode(wither, at.getX() + 0.5, at.getY() + 0.2, at.getZ() - 0.7, 3, net.minecraft.world.level.Level.ExplosionInteraction.MOB);
                    } else {
                        expect(net.minecraft.world.entity.boss.wither.WitherBoss.canDestroy(state), "a wither cannot break " + state);
                        level().destroyBlock(at, true, wither);
                    }
                }
                return null;
            });
            pause(3000);
            onServer(() -> {
                TreeMap<String, Integer> left = new TreeMap<>();
                for (int i = 0; i < places.size(); i++) {
                    int count = 0;
                    for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, new AABB(places.get(i)).inflate(2, 6, 2))) {
                        count += item.getItem().getItem() == all.get(i).asItem() ? item.getItem().getCount() : 0;
                    }
                    boolean stands = level().getBlockState(places.get(i)).getBlock() == all.get(i);
                    expect(blast ? count + (stands ? 1 : 0) <= 1 : count == 1, Compat.id(all.get(i)) + " broken by a " + (blast ? "blast" : "wither") + " leaves " + count + " of it");
                    left.merge(stands ? "stands" : count + " left", 1, Integer::sum);
                    if (blast && !stands && count == 0) {
                        left.put("gone: " + Compat.id(all.get(i)).substring(4), 1);
                    }
                    level().setBlock(places.get(i), Blocks.AIR.defaultBlockState(), 2 | 16);
                }
                note((blast ? "after a blast: " : "broken by a wither: ") + left);
                sweep();
                for (int x = -SIZE; x <= SIZE; x++) {
                    for (int z = -SIZE; z <= SIZE; z++) {
                        for (int y = -1; y < 3; y++) {
                            set(lab.offset(x, y, z), y < 0 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                        }
                    }
                }
                return null;
            });
            pause(1200);
        }
    }

    // --- with a mind of their own

    private void alive() throws Exception {
        face(0.5, 4, 0.5, 0);
        safe(false);
        onServer(() -> {
            player().addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 100_000, 4));
            player().getAbilities().mayfly = true;
            player().getAbilities().flying = true;
            player().onUpdateAbilities();
            return null;
        });
        // How far do they get while they are stunned, and otherwise
        Map<String, String> moved = new TreeMap<>();
        Map<String, Double> stunned = new HashMap<>();
        for (int round = 0; round < 2; round++) {
            boolean stun = round == 1;
            Map<String, Mob> mobs = new HashMap<>();
            Map<String, Vec3> from = new HashMap<>();
            onServer(() -> {
                int i = 0;
                for (EntityType<?> type : types()) {
                    String id = name(type);
                    if (type.create(level(), EntitySpawnReason.COMMAND) instanceof Mob mob && (mob instanceof net.minecraft.world.entity.monster.Enemy)
                            && !id.matches("ender_dragon|wither|warden|giant|shulker|evoker|illusioner")) {
                        double angle = i++ * 2 * Math.PI / 38;
                        put(mob, Math.cos(angle) * 24, 0, Math.sin(angle) * 24);
                        mob.finalizeSpawn(level(), level().getCurrentDifficultyAt(mob.blockPosition()), EntitySpawnReason.COMMAND, null);
                        mobs.put(id, mob);
                    }
                }
                return null;
            });
            pause(700);
            onServer(() -> {
                mobs.forEach((id, mob) -> {
                    mob.setTarget(player());
                    if (stun) {
                        Compat.stun(mob);
                    }
                    from.put(id, mob.position());
                });
                return null;
            });
            for (int i = 0; i < 40; i++) {
                pause(100);
                onServer(() -> {
                    mobs.values().stream().filter(mob -> mob.isAlive() && mob.getTarget() == null).forEach(mob -> mob.setTarget(player()));
                    return null;
                });
            }
            onServer(() -> {
                mobs.forEach((id, mob) -> {
                    double way = mob.position().subtract(from.get(id)).horizontalDistance();
                    moved.merge(id, String.format(Locale.ROOT, "%.1f%s", way, mob.isAlive() ? "" : " (gone)"), (a, b) -> a + " / " + b);
                    if (stun) {
                        stunned.put(id, way);
                    }
                });
                sweep();
                return null;
            });
        }
        note("blocks in four seconds, free / stunned: " + moved);
        List<String> escaped = new ArrayList<>();
        stunned.forEach((id, way) -> {
            if (way > 2) {
                escaped.add(id + String.format(Locale.ROOT, " %.1f", way));
            }
        });
        note("moves more than two blocks although stunned: " + escaped);

        // A real shield, and everybody wants to get in
        place(Machine.LARGE_BATTERY, 1, 0, 0, 1_000_000);
        BlockPos shield = place(Machine.SHIELD, 0, 0, 0, 0);
        waitFor("the shield", 10, () -> device(shield).isActive());
        Map<String, Mob> crowd = new TreeMap<>();
        Map<String, Double> closest = new TreeMap<>();
        onServer(() -> {
            int i = 0;
            for (EntityType<?> type : types()) {
                String id = name(type);
                if (type.create(level(), EntitySpawnReason.COMMAND) instanceof Mob mob && isHostile(mob) && !id.matches("ender_dragon|wither|warden|giant|shulker")) {
                    double angle = i++ * 2 * Math.PI / 38;
                    put(mob, Math.cos(angle) * 30, 0, Math.sin(angle) * 30);
                    crowd.put(id, mob);
                }
            }
            // Riders
            Mob chicken = put("chicken", 30, 0, 30);
            Mob rider = put(baby("husk") instanceof Mob one ? one : null, 30, 0, 30);
            rider.startRiding(chicken);
            crowd.put("husk on a chicken", rider);
            Mob camel = put("camel_husk", -30, 0, -30);
            Mob husk = put("husk", -30, 0, -30);
            husk.startRiding(camel);
            crowd.put("husk on a camel", husk);
            return null;
        });
        for (int i = 0; i < 150; i++) {
            pause(100);
            onServer(() -> {
                crowd.forEach((id, mob) -> {
                    if (mob.isAlive()) {
                        if (mob.getTarget() == null) {
                            mob.setTarget(player());
                        }
                        closest.merge(id, mob.getEyePosition().distanceTo(Compat.center(shield)), Math::min);
                    }
                });
                return null;
            });
        }
        StringBuilder result = new StringBuilder();
        onServer(() -> {
            crowd.forEach((id, mob) -> result.append(String.format(Locale.ROOT, " %s %.0f%s,", id, closest.get(id), mob.isAlive() ? "" : " gone")));
            return null;
        });
        note("closest to a shield in 15 seconds:" + result);
        closest.forEach((id, way) -> expect(way > 17, id + " gets through the shield, up to " + way));
        onServer(() -> {
            sweep();
            Mob wither = put("wither", 0, 3, 32);
            wither.setTarget(player());
            crowd.clear();
            crowd.put("wither", wither);
            Mob warden = put("warden", 0, 0, -32);
            crowd.put("warden", warden);
            return null;
        });
        closest.clear();
        for (int i = 0; i < 80; i++) {
            pause(100);
            onServer(() -> {
                crowd.forEach((id, mob) -> closest.merge(id, mob.getEyePosition().distanceTo(Compat.center(shield)), Math::min));
                return null;
            });
        }
        note("closest to a shield in 8 seconds: " + closest);
        closest.forEach((id, way) -> expect(way > 17, id + " gets through the shield, up to " + way));
        onServer(() -> {
            sweep();
            player().removeAllEffects();
            grid().toggle(device(shield));
            for (int x = -SIZE; x <= SIZE; x++) { // what the wither has broken
                for (int z = -SIZE; z <= SIZE; z++) {
                    set(lab.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                }
            }
            return null;
        });
        safe(true);

        // Cows behind an electric fence, and villagers on their way through furniture
        place(Machine.HUB, 0, 1, 0, 0);
        List<Mob> cows = new ArrayList<>();
        for (int i = -3; i <= 3; i++) {
            place(Machine.FENCE, 8 + i, 0, 5, 0);
            place(Machine.FENCE, 8 + i, 0, 11, 0);
            if (Math.abs(i) < 3) {
                place(Machine.FENCE, 5, 0, 8 + i, 0);
                place(Machine.FENCE, 11, 0, 8 + i, 0);
            }
        }
        onServer(() -> {
            for (String id : new String[] {"cow", "cow", "sheep", "chicken", "pig"}) {
                cows.add(put(id, 8.5, 0, 8.5));
            }
            return null;
        });
        // Lanes of glass, with something in the way
        String[] ways = {"nothing villager", "red_curtain villager", "oak_coffee_table villager", "red_sofa villager", "conduit villager", "oak_desk villager",
            "bathtub villager", "electric_fence villager", "electric_fence husk", "electric_fence cow", "electric_fence spider", "electric_fence creeper",
            "electric_fence wolf", "electric_fence chicken", "oak_fence villager", "oak_fence spider", "electric_fence_post villager"};
        List<Mob> walkers = new ArrayList<>();
        for (int i = 0; i < ways.length; i++) {
            int x = -32 + i * 4;
            String what = ways[i].split(" ")[0];
            String who = ways[i].split(" ")[1];
            onServer(() -> {
                boolean narrow = what.endsWith("_post"); // one block wide, with a fence that has no neighbors
                Block block = what.equals("nothing") ? Blocks.AIR : narrow ? BuiltInRegistries.BLOCK.getValue(Compat.modId("electric_fence")) : what.equals("oak_fence") ? Blocks.OAK_FENCE : BuiltInRegistries.BLOCK.getValue(Compat.modId(what));
                expect(what.equals("nothing") || block != Blocks.AIR, "there is a block " + what);
                for (int z = -34; z <= -20; z++) {
                    for (int y = 0; y < 3; y++) {
                        set(lab.offset(x - 2, y, z), Blocks.GLASS.defaultBlockState());
                        set(lab.offset(x + 2, y, z), Blocks.GLASS.defaultBlockState());
                    }
                }
                BlockState state = block.defaultBlockState();
                if (narrow) {
                    for (int z = -34; z <= -20; z++) {
                        for (int y = 0; y < 3; y++) {
                            set(lab.offset(x - 1, y, z), Blocks.GLASS.defaultBlockState());
                            set(lab.offset(x + 1, y, z), Blocks.GLASS.defaultBlockState());
                        }
                    }
                }
                for (var side : List.of(net.minecraft.world.level.block.state.properties.BlockStateProperties.EAST, net.minecraft.world.level.block.state.properties.BlockStateProperties.WEST)) {
                    state = state.hasProperty(side) && !narrow ? state.setValue(side, true) : state;
                }
                boolean open = state.getCollisionShape(level(), lab).isEmpty();
                for (int side = narrow ? 0 : -1; side <= (narrow ? 0 : 1); side++) {
                    set(lab.offset(x + side, 0, -28), state);
                    if (open) {
                        set(lab.offset(x + side, 1, -28), state);
                    }
                }
                Mob walker = put(who, x + 0.5, 0, -32.5);
                walker.setSilent(true);
                walkers.add(walker);
                return null;
            });
        }
        Map<String, Double> arrived = new TreeMap<>();
        for (int i = 0; i < 60; i++) {
            pause(200);
            int step = i;
            onServer(() -> {
                for (int w = 0; w < walkers.size(); w++) {
                    Mob walker = walkers.get(w);
                    walker.setTarget(null);
                    if (walker.getNavigation().isDone()) {
                        walker.getNavigation().moveTo(lab.getX() - 32 + w * 4 + 0.5, lab.getY(), lab.getZ() - 21.5, 1);
                    }
                    if (ways[w].contains("_post") && arrived.get(ways[w]) == null) {
                        System.out.println("PLAYTEST post " + walker.position().subtract(at(0, 0, 0)) + " " + level().getBlockState(lab.offset(32, 0, -28)));
                    }
                    if (walker.getZ() > lab.getZ() - 26) {
                        arrived.putIfAbsent(ways[w], step / 5.0);
                    }
                }
                return null;
            });
            if (i == 20) {
                view("lanes", -12, 9, -38, -8, 0, -26);
            }
        }
        note("got past, after seconds: " + arrived);
        expect(arrived.containsKey("nothing villager") && arrived.containsKey("red_curtain villager"), "villagers walk through curtains");
        pause(20_000);
        note("animals behind an electric fence after half a minute: " + onServer(() -> {
            StringBuilder left = new StringBuilder();
            cows.forEach(cow -> left.append(' ').append(Compat.id(cow).substring(10)).append(cow.isAlive() ? " " + cow.getHealth() + " of " + cow.getMaxHealth() : " dead").append(','));
            return left.toString();
        }));

        // A shot from the saddle does not hit the horse
        LivingEntity hit = onServer(() -> {
            sweep();
            AbstractHorse horse = put("horse", 20, 0, 20);
            horse.setNoAi(true);
            horse.setTamed(true);
            player().startRiding(horse, true, false);
            horse.positionRider(player());
            Mob husk = put("husk", 20, 0, 22.2);
            husk.setNoAi(true);
            husk.setBaby(true);
            player().lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, husk.position().add(0, 0.2, 0));
            LivingEntity target = MobCheats.aim(player());
            note("from the saddle, the raygun aims at " + (target == null ? "nothing" : Compat.id(target)));
            return target;
        });
        expect(hit == null || !(hit instanceof AbstractHorse), "a raygun hits the horse one rides");
    }

    // --- missions and villagers

    private Mission begin(Mission.Kind kind, int level, String subject, double x, double z) throws Exception {
        return onServer(() -> MobJobs.begin(player(), kind, level, subject, "Test", lab.getX() + (int) x, lab.getZ() + (int) z));
    }

    private void offers() throws Exception {
        for (int round = 0; round < 5; round++) { // now and then the new one has the same name
            open("jobs");
            onServer(() -> { // at once, because the window is drawn again every second
                var menu = player().containerMenu;
                String before = menu.getSlot(29).getItem().getHoverName().getString();
                var data = (net.minecraft.world.level.storage.ServerLevelData) server().overworld().getLevelData();
                data.setGameTime(data.getGameTime() + 24_000);
                menu.clicked(29, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player());
                Mission mission = MobJobs.current(player());
                String after = menu.getSlot(29).getItem().getHoverName().getString();
                note("a click on yesterday's \"" + before + "\" begins " + (mission == null ? "nothing" : mission.title()) + ", now there is \"" + after + "\"");
                expect(mission == null, "a click on \"" + before + "\" of yesterday begins \"" + (mission == null ? "" : mission.title()) + "\"");
                if (mission != null) {
                    MobJobs.giveUp(player());
                }
                return null;
            });
            close();
        }
    }

    private void trading() throws Exception {
        console("time set noon");
        Villager villager = onServer(() -> {
            Villager one = put("villager", 2.5, 0, 0.5);
            one.setNoAi(true);
            one.setVillagerData(one.getVillagerData().withProfession(level().registryAccess(), VillagerProfession.ARMORER).withLevel(5));
            for (int level = 1; level < 5; level++) {
                var method = Villager.class.getDeclaredMethod("updateTrades", ServerLevel.class);
                method.setAccessible(true);
                one.setVillagerData(one.getVillagerData().withLevel(level + 1));
                method.invoke(one, level());
            }
            ExtraSlots.of(player()).buy();
            return one;
        });
        face(0.5, 0, 0.5, 270);
        // The money loop, with the offers of the game itself
        onServer(() -> {
            for (MerchantOffer offer : villager.getOffers()) {
                note("armorer: " + offer.getCostA().getCount() + " " + Compat.id(offer.getCostA().getItem()) + " for " + offer.getResult().getCount() + " "
                    + Compat.id(offer.getResult().getItem()) + ", worth " + betterminecraft.shop.Goods.worth(offer.getResult()) + " cents, " + offer.getMaxUses() + " times");
            }
            MerchantOffer offer = new MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 2), new ItemStack(Items.BREAD, 3), 12, 1, 0.05F);
            villager.getOffers().clear();
            villager.getOffers().add(offer);
            return null;
        });
        for (int i = 0; i < 36; i++) {
            put(i, new ItemStack(Items.DIRT, 64));
        }
        put(5, new ItemStack(Items.EMERALD, 64));
        put(6, ItemStack.EMPTY);
        onClient(() -> {
            Entity shown = client.level.getEntity(villager.getId());
            client.gameMode.interact(client.player, shown, new EntityHitResult(shown), net.minecraft.world.InteractionHand.MAIN_HAND);
            return null;
        });
        waitFor("the trade window", 10, () -> client.player.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu);
        pause(300);
        screenshot("trade-with-extra-slots");
        onClient(() -> { // what a click on the trade does
            client.player.connection.send(new net.minecraft.network.protocol.game.ServerboundSelectTradePacket(0));
            return null;
        });
        settle();
        pause(500);
        click(2, 0, "QUICK_MOVE");
        pause(500);
        close();
        int bread = countAll(Items.BREAD);
        int emeralds = countAll(Items.EMERALD);
        expect(bread == 36 && emeralds == 64 - 24, "twelve trades with a shift-click give 36 bread for 24 emeralds, not " + bread + " for " + (64 - emeralds));
        // A zombie villager is cured
        clear();
        Entity cured = onServer(() -> {
            sweep();
            Mob ill = put("zombie_villager", 2.5, 0, 0.5);
            var method = ill.getClass().getDeclaredMethod("startConverting", java.util.UUID.class, int.class);
            method.setAccessible(true);
            method.invoke(ill, player().getUUID(), 20);
            return ill;
        });
        waitFor("the cure", 10, () -> onServer(cured::isRemoved));
        expect(onServer(() -> {
            List<Villager> found = level().getEntitiesOfClass(Villager.class, new AABB(lab).inflate(10));
            return found.size() == 1 && found.get(0).getPlayerReputation(player()) > 0;
        }), "a cured villager is grateful");

        // Growing up: the breed pause of adults and animals stay as they are
        Growth.set(100);
        int[] ages = onServer(() -> {
            sweep();
            Villager parent = put("villager", 4, 0, 4);
            parent.setAge(6000);
            Villager child = put(make("villager"), 6, 0, 6);
            child.setAge(-24000);
            Mob trader = put("wandering_trader", 8, 0, 8);
            net.minecraft.world.entity.AgeableMob calf = put(make("cow"), 10, 0, 10);
            calf.setAge(-24000);
            for (int i = 0; i < 40; i++) {
                parent.aiStep();
                child.aiStep();
                calf.aiStep();
            }
            return new int[] {parent.getAge(), child.getAge(), calf.getAge()};
        });
        Growth.set(1);
        note("40 ticks at growth 100: parent " + ages[0] + ", child " + ages[1] + ", calf " + ages[2]);
        expect(ages[0] == 5960 && ages[1] == -20000 && ages[2] == -23960, "only baby villagers grow faster");
    }

    private void levels() throws Exception {
        become(Career.HUNTER, 1);
        onServer(() -> {
            careers().leave(player().getUUID(), Career.HUNTER);
            careers().join(player().getUUID(), Career.HUNTER);
            int before = careers().level(player().getUUID(), Career.HUNTER);
            Mob warden = put("warden", 10, 0, 10);
            long pay = percentAt(before, 2_500_00);
            long got = paid(() -> warden.hurtServer(level(), player().damageSources().playerAttack(player()), 100_000));
            int after = careers().level(player().getUUID(), Career.HUNTER);
            long bonus = 0;
            for (int level = before + 1; level <= after; level++) {
                bonus += 50_00 * level;
            }
            note("a warden takes a hunter from level " + before + " to " + after + " and pays " + got + " cents");
            expect(got == pay + bonus, "every level pays its bonus: " + got + " and not " + (pay + bonus));
            return null;
        });
    }

    private static long percentAt(int level, long cents) {
        return cents * Career.percent(level) / 100;
    }

    private void heist() throws Exception {
        face(-25.5, 0, -25.5, 0);
        pause(500);
        clear();
        onServer(() -> {
            while (ExtraSlots.of(player()).columns() < 1) {
                ExtraSlots.of(player()).buy();
            }
            ExtraSlots.of(player()).clearContent();
            return null;
        });
        Mission heist = begin(Mission.Kind.HEIST, 1, "clock", 0, 0);
        waitForStep(heist, 1);
        onServer(() -> {
            JobCheats.enemies(player(), heist).forEach(enemy -> enemy.hurtServer(level(), level().damageSources().generic(), 10_000));
            return null;
        });
        BlockPos barrel = barrel(heist);
        view("heist-camp", JobCheats.x(heist) - lab.getX() + 6, 2, JobCheats.z(heist) - lab.getZ() + 6, JobCheats.x(heist) - lab.getX(), 1, JobCheats.z(heist) - lab.getZ());
        for (int i = 0; i < 36; i++) {
            put(i, new ItemStack(Items.DIRT, 64));
        }
        onServer(() -> {
            ((Container) level().getBlockEntity(barrel)).setItem(3, new ItemStack(Items.DIAMOND, 5)); // the player's own
            player().snapTo(barrel.getX() + 1.5, barrel.getY(), barrel.getZ() + 0.5, 90, 20);
            return player().openMenu((net.minecraft.world.MenuProvider) level().getBlockEntity(barrel));
        });
        waitFor("the barrel", 10, () -> client.player.containerMenu.containerId != 0);
        pause(300);
        click(13, 0, "QUICK_MOVE");
        close();
        expect(onServer(() -> !ExtraSlots.of(player()).getItem(0).isEmpty()), "the goods are in the extra slots");
        pause(1500);
        expect(JobCheats.step(heist) == 2, "goods in the extra slots count");
        onServer(() -> {
            JobCheats.enemies(player(), heist).forEach(enemy -> enemy.hurtServer(level(), level().damageSources().generic(), 10_000));
            return null;
        });
        face(-25.5, 0, -25.5, 0);
        pause(1500);
        boolean done = !hasMission();
        expect(done, "the heist ends with goods in the extra slots");
        if (!done) {
            onServer(() -> {
                MobJobs.giveUp(player());
                return null;
            });
        }
        expect(onServer(() -> ExtraSlots.of(player()).getItem(0).isEmpty() || ExtraSlots.of(player()).getItem(0).getItem() != Items.CLOCK), "the goods are given back");
        expect(onServer(() -> {
            int diamonds = level().getBlockEntity(barrel) instanceof Container box ? box.countItem(Items.DIAMOND) : 0;
            for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, new AABB(barrel).inflate(20))) {
                diamonds += item.getItem().getItem() == Items.DIAMOND ? item.getItem().getCount() : 0;
            }
            return diamonds;
        }) == 5, "what the player put into the barrel is not lost");
        onServer(() -> {
            level().setBlock(barrel, Blocks.AIR.defaultBlockState(), 3);
            sweep();
            ExtraSlots.of(player()).clearContent();
            return null;
        });
        clear();

        // Something of the player stands where the camp comes, and the barrel is blown up
        onServer(() -> {
            for (int x = -16; x <= 16; x++) {
                for (int z = -16; z <= 16; z++) {
                    if ((x + z) % 5 == 0) {
                        set(lab.offset(x, 0, z), Blocks.DIAMOND_BLOCK.defaultBlockState());
                    }
                }
            }
            return null;
        });
        int own = diamondBlocks();
        Mission second = begin(Mission.Kind.HEIST, 1, "clock", 0, 0);
        waitForStep(second, 1);
        expect(diamondBlocks() == own, "the camp replaces nothing");
        BlockPos box = barrel(second);
        onServer(() -> {
            level().destroyBlock(box, true);
            return null;
        });
        pause(800);
        expect(onServer(() -> level().getEntitiesOfClass(ItemEntity.class, new AABB(box).inflate(6)).stream().anyMatch(item -> item.getItem().getItem() == Items.CLOCK)),
            "a broken barrel drops the goods");
        onServer(() -> {
            MobJobs.giveUp(player());
            return null;
        });
        pause(1500);
        expect(diamondBlocks() == own, "taking the camp away leaves what was there");
        expect(onServer(() -> level().getEntitiesOfClass(Mob.class, new AABB(lab).inflate(60)).isEmpty()), "the bandits leave after giving up");
        onServer(() -> {
            for (int x = -16; x <= 16; x++) {
                for (int z = -16; z <= 16; z++) {
                    set(lab.offset(x, 0, z), Blocks.AIR.defaultBlockState());
                }
            }
            return null;
        });
    }

    private int diamondBlocks() throws Exception {
        return onServer(() -> {
            int count = 0;
            for (int x = -16; x <= 16; x++) {
                for (int z = -16; z <= 16; z++) {
                    count += level().getBlockState(lab.offset(x, 0, z)).getBlock() == Blocks.DIAMOND_BLOCK ? 1 : 0;
                }
            }
            return count;
        });
    }

    private BlockPos barrel(Mission heist) {
        String[] f = JobCheats.blocks(heist).stream().filter(block -> block.endsWith("barrel")).findFirst().get().split(",");
        return new BlockPos(Integer.parseInt(f[0]), Integer.parseInt(f[1]), Integer.parseInt(f[2]));
    }

    /** The outlaw becomes somebody else, or goes to another dimension. */
    private void changed() throws Exception {
        face(15.5, 0, 15.5, 0);
        pause(500);
        for (String[] pair : new String[][] {{"husk", "zombie"}, {"skeleton", "stray"}}) {
            Mission bounty = begin(Mission.Kind.BOUNTY, 1, pair[0], 0, 0);
            waitForStep(bounty, 1);
            Mob other = onServer(() -> {
                Mob boss = (Mob) JobCheats.boss(player(), bounty);
                @SuppressWarnings("unchecked")
                EntityType<Mob> into = (EntityType<Mob>) BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(pair[1]));
                return boss.convertTo(into, ConversionParams.single(boss, true, true), one -> { });
            });
            check(other != null, pair[0] + " turns into " + pair[1]);
            pause(800);
            onServer(() -> {
                MobJobs.waited(bounty, 58);
                return null;
            });
            pause(3000);
            expect(hasMission(), "an outlaw who turns from a " + pair[0] + " into a " + pair[1] + " is not beaten by that");
            onServer(() -> {
                other.hurtServer(level(), player().damageSources().playerAttack(player()), 100_000);
                return null;
            });
            pause(1200);
            expect(!hasMission(), "the " + pair[1] + " was the outlaw");
            onServer(() -> {
                if (MobJobs.current(player()) != null) {
                    MobJobs.giveUp(player());
                }
                sweep();
                return null;
            });
        }
        // Lava and the void count
        for (String way : new String[] {"lava", "void", "golem"}) {
            Mission bounty = begin(Mission.Kind.BOUNTY, 1, "vindicator", 0, 0);
            waitForStep(bounty, 1);
            onServer(() -> {
                LivingEntity boss = (LivingEntity) JobCheats.boss(player(), bounty);
                var sources = level().damageSources();
                boss.hurtServer(level(), way.equals("lava") ? sources.lava() : way.equals("void") ? sources.fellOutOfWorld() : sources.mobAttack(boss), 100_000);
                return null;
            });
            pause(1200);
            expect(!hasMission(), "an outlaw killed by " + way + " is beaten");
        }
        // Through a portal
        Mission bounty = begin(Mission.Kind.BOUNTY, 1, "vindicator", 0, 0);
        waitForStep(bounty, 1);
        int x = JobCheats.x(bounty);
        onServer(() -> {
            nether().getChunk(1000 >> 4, 1000 >> 4);
            nether().setChunkForced(1000 >> 4, 1000 >> 4, true);
            Entity boss = JobCheats.boss(player(), bounty);
            boss.teleportTo(nether(), 1000, 130, 1000, java.util.Collections.emptySet(), 0, 0, true);
            return null;
        });
        pause(1500);
        expect(Math.abs(JobCheats.x(bounty) - x) < 60 || JobCheats.x(bounty) != 1000, "the arrow does not point at a place in the Nether: " + JobCheats.x(bounty));
        onServer(() -> {
            nether().setChunkForced(1000 >> 4, 1000 >> 4, false);
            return null;
        });
    }

    private void peaceful() throws Exception {
        face(15.5, 0, 15.5, 0);
        pause(500);
        for (Mission.Kind kind : new Mission.Kind[] {Mission.Kind.BOUNTY, Mission.Kind.DEFENSE}) {
            long before = balance();
            int done = finished();
            Mission mission = begin(kind, 1, "vindicator", 0, 0);
            waitForStep(mission, 1);
            onServer(() -> {
                server().setDifficulty(Difficulty.PEACEFUL, true);
                return null;
            });
            pause(1500);
            for (int i = 0; i < 12 && hasMission(); i++) {
                onServer(() -> {
                    MobJobs.waited(mission, 58);
                    return null;
                });
                pause(1500);
            }
            expect(finished() == done && balance() == before, kind + " is not won by turning the game to Peaceful");
            onServer(() -> {
                server().setDifficulty(Difficulty.NORMAL, true);
                if (MobJobs.current(player()) != null) {
                    MobJobs.giveUp(player());
                }
                return null;
            });
        }
    }

    private void delivery() throws Exception {
        face(0.5, 0, 25.5, 180);
        clear();
        put(9, PowerItems.createPortable(10_000));
        Helicopter helicopter = onServer(() -> {
            Helicopter one = new Helicopter[] {Vehicles.helicopter().create(level(), EntitySpawnReason.COMMAND)}[0];
            one.setEnergy(100_000);
            return put(one, 2.5, 0, 25.5);
        });
        safe(false);
        onServer(() -> {
            player().getAbilities().flying = false; // or it is the player who flies
            player().onUpdateAbilities();
            return null;
        });
        pause(1000);
        ride(helicopter);
        pause(2500);
        hold(client.options.keyJump, 2500);
        pause(800);
        double height = onServer(() -> player().getY() - lab.getY());
        check(height > 5, "the helicopter is in the air: " + height);
        Mission parcel = begin(Mission.Kind.DELIVERY, 1, "", 0, -10);
        pause(3000);
        expect(JobCheats.step(parcel) == 0, "no ambush for somebody who flies over it in a helicopter");
        screenshot("delivery-by-helicopter");
        onServer(() -> {
            player().stopRiding();
            helicopter.discard();
            return null;
        });
        face(0.5, 0, 25.5, 180);
        waitForStep(parcel, 1);
        safe(true);
        expect(onServer(() -> !JobCheats.enemies(player(), parcel).isEmpty()), "the ambush waits for the landing");

        // Nobody looks at a drone
        onServer(() -> {
            MobJobs.giveUp(player());
            return null;
        });
        pause(800);
        put(0, PowerItems.createDrone(40_000));
        select(0);
        safe(false);
        waitFor("the ground", 10, () -> onServer(() -> player().onGround()));
        pause(1200);
        aim(0);
        use();
        waitFor("the drone", 10, this::isDrone);
        Mission bounty = begin(Mission.Kind.BOUNTY, 1, "vindicator", 0, -5);
        waitForStep(bounty, 1);
        boolean seen = false;
        for (int i = 0; i < 20; i++) {
            pause(150);
            seen |= onServer(() -> JobCheats.enemies(player(), bounty).stream().anyMatch(enemy -> ((Mob) enemy).getTarget() == player()));
        }
        expect(!seen, "bandits do not go for a drone");
        if (isDrone()) {
            press(client.options.keyUse);
            waitFor("the way back", 20, () -> !isDrone());
        }
        safe(true);
    }

    private void treasure() throws Exception {
        face(12.5, 0, 0.5, 90);
        pause(500);
        for (String way : new String[] {"explosion", "machine"}) {
            int done = finished();
            Mission treasure = begin(Mission.Kind.TREASURE, 1, "", 0, 0);
            for (int step = 0; step < JobCheats.steps(treasure) - 1; step++) { // the clues lead away, so the last one is brought here
                onServer(() -> {
                    treasureHere(treasure);
                    player().snapTo(lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5, 0, 0);
                    return null;
                });
                pause(1100);
            }
            face(12.5, 0, 0.5, 90);
            for (int i = 0; i < 15 && onServer(() -> JobCheats.step(treasure) < JobCheats.steps(treasure)); i++) { // a slow game may still move the clue
                onServer(() -> {
                    treasureHere(treasure);
                    return null;
                });
                pause(1000);
            }
            waitForStep(treasure, JobCheats.steps(treasure));
            BlockPos chest = JobCheats.chest(treasure);
            expect(onServer(() -> level().getBlockState(chest).is(Blocks.CHEST)), "the chest is there");
            onServer(() -> {
                if (way.equals("machine")) {
                    level().setBlock(chest, Blocks.AIR.defaultBlockState(), 3);
                } else {
                    level().explode(null, chest.getX() + 0.5, chest.getY() + 0.5, chest.getZ() + 0.5, 4, net.minecraft.world.level.Level.ExplosionInteraction.TNT);
                }
                return null;
            });
            pause(1500);
            expect(!hasMission() && finished() == done + 1, "a treasure dug up by an " + way + " is found");
            pause(700);
            expect(onServer(() -> level().getEntitiesOfClass(Mob.class, new AABB(lab).inflate(60)).isEmpty()), "the guards leave with the treasure");
            onServer(() -> {
                sweep();
                for (int x = -16; x <= 16; x++) {
                    for (int z = -16; z <= 16; z++) {
                        for (int y = -4; y < 3; y++) {
                            set(lab.offset(x, y, z), y == -1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                        }
                    }
                }
                return null;
            });
        }
    }

    /** Not once it is buried: without land nearby all other clues are at the same place, and it goes faster. */
    private void treasureHere(Mission treasure) throws ReflectiveOperationException {
        if (JobCheats.step(treasure) == JobCheats.steps(treasure)) {
            return;
        }
        for (String[] pair : new String[][] {{"x", "" + lab.getX()}, {"z", "" + lab.getZ()}}) {
            java.lang.reflect.Field field = Mission.class.getDeclaredField(pair[0]);
            field.setAccessible(true);
            field.setInt(treasure, Integer.parseInt(pair[1]));
        }
    }

    private void defense() throws Exception {
        face(0.5, 0, 0.5, 0);
        pause(500);
        int done = finished();
        List<Mob> villagers = onServer(() -> {
            List<Mob> found = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                found.add(put("villager", i * 2, 0, 3));
            }
            return found;
        });
        Mission defense = begin(Mission.Kind.DEFENSE, 1, "", 0, 0);
        for (int wave = 1; wave <= JobCheats.steps(defense); wave++) {
            waitForStep(defense, wave);
            pause(600);
            int number = wave;
            onServer(() -> {
                List<LivingEntity> enemies = JobCheats.enemies(player(), defense);
                expect(enemies.size() >= 2 + number, "wave " + number + " has " + enemies.size());
                for (LivingEntity enemy : enemies) {
                    if (enemy.isAlive()) {
                        expect(!MobCheats.turret(level(), enemy.blockPosition().offset(3, 0, 0), (Mob) enemy), "a turret leaves bandits with a name alone");
                        // a golem, the turret or a fall: it does not matter who does it
                        enemy.setInvulnerableTime(0);
                        enemy.damageCooldownTime = 0;
                        enemy.hurtServer(level(), number == 1 ? level().damageSources().mobAttack(make("iron_golem")) : number == 2 ? level().damageSources().lightningBolt()
                            : level().damageSources().fall(), 100_000);
                    }
                }
                villagers.forEach(villager -> villager.hurtServer(level(), level().damageSources().generic(), 1000));
                return null;
            });
        }
        waitFor("the end of the fight", 10, () -> !hasMission());
        expect(finished() == done + 1, "the village is safe although all villagers died");

        // Dead or not, a bounty goes on
        Mission bounty = begin(Mission.Kind.BOUNTY, 1, "vindicator", 10, 10);
        waitForStep(bounty, 1);
        onServer(() -> {
            player().awardStat(net.minecraft.stats.Stats.DEATHS);
            return null;
        });
        pause(1200);
        expect(hasMission(), "a death does not end a bounty");
        // Full pockets
        for (int i = 0; i < 36; i++) {
            put(i, new ItemStack(Items.DIRT, 64));
        }
        onServer(() -> {
            while (ExtraSlots.of(player()).insert(new ItemStack(Items.DIRT, 64))) {
                continue;
            }
            return null;
        });
        face(0.5, 0, 0.5, 0);
        beat(bounty);
        pause(700);
        expect(onServer(() -> level().getEntitiesOfClass(ItemEntity.class, player().getBoundingBox().inflate(6)).stream()
            .filter(item -> item.getItem().getItem() == Items.GOLDEN_APPLE).mapToInt(item -> item.getItem().getCount()).sum()) == 2, "a reward without room lies on the ground");
        onServer(() -> {
            ExtraSlots.of(player()).clearContent();
            return null;
        });
    }

    /** Every outlaw and beast fights back. */
    private void beasts() throws Exception {
        Map<String, Integer> kinds = new TreeMap<>();
        for (String[] list : MobJobs.outlaws()) {
            for (String pair : list) {
                kinds.put("BOUNTY " + pair.split(":")[0], 3);
            }
        }
        for (String[] list : MobJobs.beasts()) {
            for (String pair : list) {
                kinds.put("BEAST " + pair.split(":")[0], 3);
            }
        }
        healthy(1000); // the strongest ones need one hit for somebody without armor
        for (String kind : kinds.keySet()) {
            face(6.5, 0, 0.5, 90);
            safe(false);
            Mission mission = begin(Mission.Kind.valueOf(kind.split(" ")[0]), 3, kind.split(" ")[1], 0, 0);
            waitForStep(mission, 1);
            onServer(() -> { // only the boss itself counts here
                Entity boss = JobCheats.boss(player(), mission);
                JobCheats.enemies(player(), mission).stream().filter(enemy -> enemy != boss).forEach(Entity::discard);
                return null;
            });
            boolean hurt = false;
            for (int i = 0; i < 100 && !hurt; i++) {
                pause(100);
                hurt = onServer(() -> {
                    Entity boss = JobCheats.boss(player(), mission);
                    boolean hit = player().getLastHurtByMob() == boss && boss != null && player().getHealth() < 1000;
                    if (hit) {
                        note(kind + " of level 3 takes " + (1000 - player().getHealth()) + " from somebody without armor");
                    }
                    player().setHealth(1000);
                    player().clearFire();
                    return hit;
                });
            }
            expect(hurt, kind + " attacks the player");
            safe(true);
            onServer(() -> {
                player().setLastHurtByMob(null);
                player().removeAllEffects();
                MobJobs.giveUp(player());
                return null;
            });
            pause(700);
            expect(onServer(() -> level().getEntitiesOfClass(Mob.class, new AABB(lab).inflate(60)).isEmpty()), kind + " leaves after giving up");
            onServer(() -> {
                sweep();
                return null;
            });
        }
        healthy(20);
    }

    private void rejoined() throws Exception {
        healthy(1000); // they do not wait until the player has loaded the world
        for (int round = 1; round <= 3; round++) {
            face(8.5, 0, 0.5, 90);
            pause(500);
            int done = finished();
            Mission before = begin(Mission.Kind.BOUNTY, 2, "vindicator", 0, 0);
            waitForStep(before, 1);
            int gang = MobJobs.enemies(before);
            String there = whereabouts(before);
            rejoin();
            waitFor("the platform", 30, () -> onServer(() -> level().isPositionEntityTicking(lab)));
            Mission after = onServer(() -> MobJobs.current(player()));
            expect(after != null && MobJobs.enemies(after) == gang, "round " + round + ": the gang is still wanted after leaving the game");
            for (int i = 0; i < 20 && onServer(() -> JobCheats.enemies(player(), after).size()) < gang; i++) {
                pause(500);
            }
            expect(onServer(() -> JobCheats.enemies(player(), after).size()) == gang,
                "round " + round + ": the gang is still there after leaving the game. Before: " + there + ". Now: " + whereabouts(after));
            expect(BetterMinecraftMod.MISSIONS.isShown(player().getUUID()), "and the bar as well");
            beat(after);
            pause(800);
            expect(!hasMission() && finished() == done + 1, "round " + round + ": the bounty can be finished after a rejoin");
            if (hasMission()) {
                onServer(() -> {
                    MobJobs.giveUp(player());
                    return null;
                });
            }
        }
        healthy(20);
    }

    private void healthy(int most) throws Exception {
        onServer(() -> {
            player().getAttribute(Attributes.MAX_HEALTH).setBaseValue(most);
            player().setHealth(most);
            return null;
        });
    }

    private String whereabouts(Mission mission) throws Exception {
        return onServer(() -> {
            StringBuilder text = new StringBuilder(MobJobs.enemies(mission) + " wanted:");
            JobCheats.enemies(player(), mission).forEach(enemy -> text.append(' ').append(Compat.id(enemy)).append(enemy.position().subtract(at(0, 0, 0))));
            return text.toString();
        });
    }

    // --- a raid of the game itself, in a real village

    /** Takes the player into a village with villagers. The lab is its middle from then on. */
    private void village() throws Exception {
        BlockPos village = onServer(() -> level().findNearestMapStructure(net.minecraft.tags.StructureTags.VILLAGE, position(), 100, false));
        check(village != null, "there is a village somewhere");
        boolean found = false;
        for (int i = 0; i < 5 && !found; i++) { // some are abandoned
            int far = i * 1500;
            BlockPos next = i == 0 ? village : onServer(() -> level().findNearestMapStructure(net.minecraft.tags.StructureTags.VILLAGE, village.offset(far, 0, far), 100, false));
            if (next == null) {
                continue;
            }
            goTo(next.getX() + 8, next.getZ() + 8);
            for (int j = 0; j < 20 && !found; j++) {
                pause(500);
                found = onServer(() -> !level().getEntitiesOfClass(Villager.class, player().getBoundingBox().inflate(60)).isEmpty());
            }
        }
        check(found, "there are villagers in one of five villages");
        waitFor("a village", 60, () -> onServer(() -> level().isVillage(position())));
        lab = onServer(() -> position());
    }

    /**
     * A wave may begin inside. The shield makes most of them vanish in the same tick, so nobody ever sees them. Ravagers are too strong
     * for that and are pushed out, which takes about a second, unless there is a roof over them (scene "appear").
     */
    private boolean isInside(LivingEntity raider, BlockPos shield) {
        double distance = raider.getEyePosition().distanceTo(Compat.center(shield));
        if (!raider.isAlive() || distance >= 18) {
            return false;
        }
        note("a " + Compat.id(raider) + " of " + raider.tickCount + " ticks is " + Math.round(distance) + " blocks from the shield");
        return raider.getMaxHealth() <= VANISHES || raider.tickCount > PUSHED && !raider.horizontalCollision;
    }

    private void raid() throws Exception {
        village();
        BlockPos roof = onServer(() -> {
            BlockPos at = lab.above(12);
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    set(at.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                }
            }
            return at;
        });
        place(Machine.LARGE_BATTERY, 0, 12, 0, 1_000_000);
        BlockPos shield = place(Machine.SHIELD, 1, 12, 0, 0);
        place(Machine.TURRET, 0, 13, 0, 0);
        BlockPos radar = place(Machine.RADAR, 0, 12, 1, 0);
        waitFor("the shield", 10, () -> device(shield).isActive());
        console("difficulty normal");
        var raid = onServer(() -> {
            player().addEffect(new MobEffectInstance(MobEffects.RAID_OMEN, 600, 0));
            return level().getRaids().createOrExtendRaid(player(), position());
        });
        check(raid != null, "a raid begins");
        long start = System.nanoTime();
        int[] inside = new int[1];
        int[] waves = new int[1];
        int[] most = new int[1];
        Watch watch = new Watch();
        while (System.nanoTime() - start < 110_000_000_000L && !onServer(() -> raid.isVictory() || raid.isLoss() || raid.isStopped())) {
            pause(500);
            onServer(() -> {
                var raiders = raid.getAllRaiders();
                most[0] = Math.max(most[0], raiders.size());
                waves[0] = Math.max(waves[0], raid.getGroupsSpawned());
                watch(watch, radar, raiders);
                for (var raider : raiders) {
                    inside[0] += isInside(raider, shield) ? 1 : 0;
                }
                if (raid.getGroupsSpawned() > 0 && System.nanoTime() - start > 40_000_000_000L) { // the shield held them long enough: they vanish, as they would inside of it
                    new ArrayList<>(raiders).forEach(Entity::discard);
                }
                return null;
            });
        }
        note("raid: " + waves[0] + " waves, at most " + most[0] + " raiders at once, inside the shield " + inside[0] + " times, " + watch + ", "
            + onServer(() -> raid.isVictory() ? "won" : raid.isLoss() ? "lost" : raid.isStopped() ? "stopped" : "still going on") + ", villagers left "
            + onServer(() -> level().getEntitiesOfClass(Villager.class, player().getBoundingBox().inflate(60)).size()));
        expect(inside[0] == 0, "no raider gets into the shield");
        expectRadar(watch);
        expect(onServer(raid::isVictory), "a raid ends when all raiders have vanished");
        view("raid-village", -10, 16, -10, 0, 6, 0);
        expect(roof != null, "roof");
    }

    // --- missions, wages and machines in unusual places

    private ServerLevel world(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> key) {
        return server().getLevel(key);
    }

    /** Puts the player on a small floor high up in this dimension. */
    private void visit(ServerLevel level, double x, double y, double z) throws Exception {
        onServer(() -> {
            BlockPos at = BlockPos.containing(x, y, z);
            for (BlockPos pos : BlockPos.betweenClosed(at.offset(-3, -1, -3), at.offset(3, 3, 3))) {
                level.setBlock(pos, (pos.getY() < at.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2 | 16);
            }
            return player().teleportTo(level, x, y, z, java.util.Collections.emptySet(), 0, 10, true);
        });
        waitFor("the player to arrive", 40, () -> client.level != null && client.player != null && client.gui.screen() == null
            && client.level.dimension() == level.dimension() && client.player.distanceToSqr(x, y, z) < 4);
        pause(1000);
    }

    /** What the /jobs window says at the bottom, without the balance. */
    private String answer() throws Exception {
        return onServer(() -> {
            var lore = player().containerMenu.getSlot(49).getItem().get(net.minecraft.core.component.DataComponents.LORE);
            return lore == null ? "" : lore.lines().stream().map(net.minecraft.network.chat.Component::getString).collect(java.util.stream.Collectors.joining(" "));
        });
    }

    /** Clicks on all three missions of the day. None of them may begin. */
    private void refused(String where, String because) throws Exception {
        long money = balance();
        open("jobs");
        for (int slot : new int[] {29, 31, 33}) {
            String title = onClient(() -> client.player.containerMenu.getSlot(slot).getItem().getHoverName().getString());
            click(slot, 0, "PICKUP");
            String said = answer();
            note(where + ", a click on \"" + title + "\": " + said);
            expect(!hasMission(), where + " \"" + title + "\" begins");
            expect(said.contains(because), where + " the window says \"" + said + "\"");
            onServer(() -> {
                if (MobJobs.current(player()) != null) {
                    MobJobs.giveUp(player());
                }
                return null;
            });
        }
        close();
        expect(balance() == money, where + " a refused mission costs nothing");
    }

    private void elsewhere() throws Exception {
        safe(true);
        ServerLevel home = onServer(this::level);
        refusedOnPeaceful();
        // A mission that has begun waits while its player is in the Nether
        Mission bounty = begin(Mission.Kind.BOUNTY, 1, "vindicator", 0, 0);
        waitForStep(bounty, 1);
        int gang = MobJobs.enemies(bounty);
        visit(nether(), 500.5, 100, 500.5);
        pause(1500);
        expect(hasMission(), "a bounty goes on while its player is in the Nether");
        String bar = onServer(() -> BetterMinecraftMod.MISSIONS.status(player(), bounty));
        expect(bar.endsWith("back to the Overworld"), "the bar in the Nether says " + bar);
        onServer(() -> {
            MobJobs.giveUp(player());
            return null;
        });
        refused("in the Nether", "Missions begin in the Overworld");
        visit(world(net.minecraft.world.level.Level.END), 300.5, 80, 300.5);
        refused("in the End", "Missions begin in the Overworld");
        visit(home, lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
        pause(2500);
        expect(gang > 0 && onServer(() -> level().getEntitiesOfClass(Mob.class, new AABB(lab).inflate(60)).isEmpty()), "a gang that was given up in the Nether leaves the Overworld");
    }

    private void refusedOnPeaceful() throws Exception {
        onServer(() -> {
            server().setDifficulty(Difficulty.PEACEFUL, true);
            return null;
        });
        refused("on Peaceful", "There are no bandits on Peaceful");
        onServer(() -> {
            server().setDifficulty(Difficulty.NORMAL, true);
            return null;
        });
    }

    /** On a very small island: either there is land to go to, or the mission does not begin. */
    private void island() throws Exception {
        safe(true);
        BlockPos platform = lab;
        TreeMap<Double, BlockPos> oceans = new TreeMap<>();
        for (int i = 0; i < 24; i++) {
            int number = i;
            onServer(() -> {
                double angle = number * 2.4;
                BlockPos from = platform.offset((int) (Math.cos(angle) * number * 1500), 0, (int) (Math.sin(angle) * number * 1500));
                var found = level().findClosestBiome3d(biome -> biome.unwrapKey().map(key -> key.identifier().getPath().startsWith("deep_") && key.identifier().getPath().endsWith("ocean")).orElse(false),
                    from, 3200, 64, 64);
                if (found != null) {
                    int land = 0;
                    for (int j = 0; j < 72; j++) {
                        double way = 200 + j % 3 * 75;
                        land += Compat.isLand(level(), found.getFirst().getX() + (int) (Math.cos(j * 0.0873) * way), found.getFirst().getZ() + (int) (Math.sin(j * 0.0873) * way)) ? 1 : 0;
                    }
                    oceans.putIfAbsent(land / 72.0, found.getFirst());
                }
                return null;
            });
        }
        note("oceans, land around them: " + oceans.keySet());
        check(oceans.size() > 1, "there are different oceans");
        islandAt(oceans.firstEntry().getValue(), oceans.firstKey());
        islandAt(oceans.higherEntry(oceans.firstKey()).getValue(), oceans.higherKey(oceans.firstKey()));
        visit(onServer(this::level), platform.getX() + 0.5, platform.getY(), platform.getZ() + 0.5);
    }

    private void islandAt(BlockPos spot, double land) throws Exception {
        note("island at " + spot.toShortString() + ", land around it: " + Math.round(land * 100) + "%");
        visit(onServer(this::level), spot.getX() + 0.5, 64, spot.getZ() + 0.5);
        Map<String, Integer> answers = new TreeMap<>();
        onServer(() -> {
            int looked = 0;
            for (Mission.Kind kind : Mission.Kind.values()) {
                for (int level = 1; level <= Mission.LEVELS; level++) {
                    for (int i = 0; i < 4; i++) {
                        long start = System.nanoTime();
                        String problem = MobJobs.tryToBegin(player(), kind, level);
                        long millis = (System.nanoTime() - start) / 1_000_000;
                        expect(millis < 1000, kind + " on an island takes " + millis + " ms to begin");
                        answers.merge(kind + " " + level + ": " + (problem == null ? "begins" : problem), 1, Integer::sum);
                        Mission mission = MobJobs.current(player());
                        expect((mission == null) == (problem != null), kind + " begins or says why not");
                        if (mission == null) {
                            continue;
                        }
                        int x = JobCheats.x(mission);
                        int z = JobCheats.z(mission);
                        if (kind != Mission.Kind.DEFENSE && looked < 12) { // the ground there is made for this
                            looked++;
                            level().getChunk(x >> 4, z >> 4);
                            BlockPos ground = new BlockPos(x, Compat.ground(level(), x, z) - 1, z);
                            expect(level().getFluidState(ground).isEmpty(), kind + " leads to " + level().getBlockState(ground) + " at " + ground.toShortString());
                        }
                        MobJobs.giveUp(player());
                    }
                }
            }
            return null;
        });
        answers.forEach((answer, times) -> note("island with " + Math.round(land * 100) + "% land, " + answer + ", " + times + " times"));
        if (land == 0) {
            expect(answers.keySet().stream().anyMatch(answer -> answer.startsWith("BOUNTY") && answer.endsWith("There is no land near here. Try it somewhere else")), "a bounty finds no land in a lonely ocean");
        }
    }

    /** The village needs its player, but gives them 30 seconds. */
    private void leaving() throws Exception {
        ServerLevel home = onServer(this::level);
        safe(true);
        face(0.5, 0, 0.5, 0);
        pause(500);
        long money = balance();
        int done = finished();
        Mission defense = begin(Mission.Kind.DEFENSE, 1, "", 0, 0);
        waitForStep(defense, 1);
        int gang = MobJobs.enemies(defense);
        visit(home, lab.getX() + 150.5, lab.getY(), lab.getZ() + 0.5);
        pause(18_000);
        expect(hasMission(), "20 seconds away do not end a defense");
        visit(home, lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
        pause(1500);
        expect(hasMission() && MobJobs.away(defense) == 0 && MobJobs.enemies(defense) == gang, "after coming back the defense goes on with " + MobJobs.enemies(defense) + " of " + gang);
        visit(nether(), 500.5, 100, 500.5);
        pause(2500);
        note("village defense: after 3 seconds in the Nether " + MobJobs.away(defense) / 2.0 + " seconds of being away are counted");
        visit(home, lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
        expect(hasMission(), "a short trip to the Nether does not end a defense");
        long start = System.nanoTime();
        visit(home, lab.getX() + 150.5, lab.getY(), lab.getZ() + 0.5);
        while (hasMission() && System.nanoTime() - start < 45_000_000_000L) {
            pause(200);
        }
        double seconds = (System.nanoTime() - start) / 1e9;
        note("village defense fails after " + Math.round(seconds) + " seconds away");
        expect(!hasMission() && seconds > 28 && seconds < 36, "a defense fails 30 seconds after its player left, not after " + seconds);
        expect(finished() == done && balance() == money, "a village left alone pays nothing");
        expect(!BetterMinecraftMod.MISSIONS.isShown(player().getUUID()), "the bar is gone");
        visit(home, lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
        pause(2000);
        expect(onServer(() -> level().getEntitiesOfClass(Mob.class, new AABB(lab).inflate(60)).isEmpty()), "the bandits of a village left alone are gone");
    }

    /** Silk touch, pistons and other game modes. */
    private void modes() throws Exception {
        BlockPos at = lab.offset(3, 0, 3);
        face(1.5, 0, 1.5, 0);
        become(Career.MINER, 50);
        long wage = percent(Wages.MINING.get("diamond_ore"));
        ItemStack silk = onServer(() -> {
            ItemStack stack = new ItemStack(Items.NETHERITE_PICKAXE);
            stack.enchant(level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH), 1);
            set(at, Blocks.DIAMOND_ORE.defaultBlockState());
            player().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
            return stack;
        });
        expect(onServer(() -> paid(() -> player().gameMode.destroyBlock(at))) == wage, "ore taken with silk touch pays once");
        expect(onServer(() -> level().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(3)).stream().anyMatch(item -> item.getItem().is(Items.DIAMOND_ORE))), "silk touch leaves the ore");
        for (int i = 0; i < 3; i++) {
            placeOn(at.below(), new ItemStack(Items.DIAMOND_ORE));
            long again = onServer(() -> {
                check(level().getBlockState(at).is(Blocks.DIAMOND_ORE), "the ore is placed");
                player().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, silk.copy());
                return paid(() -> player().gameMode.destroyBlock(at));
            });
            expect(again == 0, "the same ore placed and taken again pays " + again);
        }
        // A piston moves it
        for (boolean placed : new boolean[] {true, false}) {
            if (placed) {
                placeOn(at.below(), new ItemStack(Items.DIAMOND_ORE));
            }
            onServer(() -> {
                level().setBlock(at, Blocks.DIAMOND_ORE.defaultBlockState(), 3);
                level().setBlock(at.west(), Blocks.PISTON.defaultBlockState().setValue(net.minecraft.world.level.block.piston.PistonBaseBlock.FACING, Direction.EAST), 3);
                level().setBlock(at.west().above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
                return null;
            });
            waitFor("the piston", 5, () -> onServer(() -> level().getBlockState(at.east()).is(Blocks.DIAMOND_ORE)));
            long got = onServer(() -> {
                player().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, silk.copy());
                long pay = paid(() -> player().gameMode.destroyBlock(at.east()));
                for (int x = -1; x <= 1; x++) {
                    level().setBlock(at.offset(x, 0, 0), Blocks.AIR.defaultBlockState(), 2 | 16);
                    level().setBlock(at.offset(x, 1, 0), Blocks.AIR.defaultBlockState(), 2 | 16);
                }
                return pay;
            });
            expect(got == (placed ? 0 : wage), (placed ? "ore placed by the player" : "ore of the world") + " and moved by a piston pays " + got);
        }
        // Creative and spectator
        for (net.minecraft.world.level.GameType mode : new net.minecraft.world.level.GameType[] {net.minecraft.world.level.GameType.CREATIVE, net.minecraft.world.level.GameType.SPECTATOR}) {
            become(Career.MINER, 50);
            long[] got = new long[3];
            got[0] = onServer(() -> {
                player().setGameMode(mode);
                set(at, Blocks.DIAMOND_ORE.defaultBlockState());
                player().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, silk.copy());
                return paid(() -> player().gameMode.destroyBlock(at));
            });
            boolean left = onServer(() -> level().getBlockState(at).is(Blocks.DIAMOND_ORE));
            become(Career.HUNTER, 50);
            got[1] = onServer(() -> {
                Mob husk = put("husk", -20, 0, 0);
                return paid(() -> {
                    player().attack(husk);
                    if (mode == net.minecraft.world.level.GameType.CREATIVE) {
                        husk.damageCooldownTime = 0;
                        husk.setInvulnerableTime(0);
                        husk.hurtServer(level(), player().damageSources().playerAttack(player()), 1000);
                    }
                    return null;
                });
            });
            become(Career.EXPLORER, 50);
            long before = balance();
            boolean spectator = mode == net.minecraft.world.level.GameType.SPECTATOR;
            onServer(() -> {
                Compat.teleport(player(), level(), lab.getX() + (spectator ? 9000 : 6000), 150, lab.getZ());
                return null;
            });
            pause(4000);
            got[2] = balance() - before;
            onServer(() -> {
                Compat.teleport(player(), level(), lab.getX() + 1.5, lab.getY(), lab.getZ() + 1.5);
                return null;
            });
            pause(1500);
            note(mode.getName() + ", in cents at level 50: diamond ore " + got[0] + ", a husk " + got[1] + ", a new place " + got[2]);
            expect(!spectator || left && got[0] == 0 && got[1] == 0, "a spectator breaks and beats nothing");
            onServer(() -> {
                set(at, Blocks.AIR.defaultBlockState());
                sweep();
                return player().setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            });
        }
        safe(true);
    }

    /** What machines dig is not the work of the player. */
    private void digging() throws Exception {
        become(Career.MINER, 1);
        long work = onServer(() -> careers().work(player().getUUID(), Career.MINER));
        long money = balance();
        BlockPos pos = lab.offset(20, 0, 20);
        onServer(() -> {
            for (BlockPos ore : BlockPos.betweenClosed(pos.offset(-1, -4, -1), pos.offset(1, -1, 1))) {
                set(ore, Blocks.DIAMOND_ORE.defaultBlockState());
            }
            return null;
        });
        place(Machine.VAULT, 19, 0, 20, 3_000_000);
        place(Machine.DRILL, 20, 0, 20, 0);
        BlockPos miner = place(Machine.MINER, 18, 0, 20, 0);
        onServer(() -> {
            set(pos.above(), Blocks.BARREL.defaultBlockState());
            return null;
        });
        openMachine(miner);
        click(9, 0, "PICKUP");
        close();
        face(22.2, 0, 22.2, 135);
        clickBlock(pos);
        waitFor("the window of the drill", 10, () -> client.player.containerMenu.containerId != 0);
        click(10, 0, "PICKUP"); // 3 x 3
        click(22, 0, "PICKUP"); // 40 per second
        pause(300);
        click(40, 0, "PICKUP");
        close();
        waitFor("the diamonds of the drill", 20, () -> onServer(() -> {
            int diamonds = 0;
            for (int i = 0; i < 27; i++) {
                ItemStack stack = chest(pos.above()).getItem(i);
                diamonds += stack.is(Items.DIAMOND) || stack.is(Items.DIAMOND_ORE) ? stack.getCount() : 0;
            }
            return diamonds >= 30;
        }));
        waitFor("the coal of the miner", 25, () -> device(miner).out.values().stream().mapToInt(Integer::intValue).sum() >= 1);
        pause(1000);
        expect(balance() == money && onServer(() -> careers().work(player().getUUID(), Career.MINER)) == work, "drill and miner do not pay a miner, but they got " + (balance() - money));
        // Neither does taking it out
        openMachine(miner);
        pause(300);
        close();
        onServer(() -> {
            chest(pos.above()).clearContent();
            for (BlockPos one : BlockPos.betweenClosed(pos.offset(-2, 0, 0), pos.offset(0, 1, 0))) {
                set(one, Blocks.AIR.defaultBlockState());
            }
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    set(pos.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                }
            }
            return null;
        });
        pause(1500);
        dropped();
    }

    /** A magnet takes everything monsters and animals leave, and nothing that lives. */
    private void magnet() throws Exception {
        face(-10.5, 0, -10.5, 0);
        BlockPos pos = place(Machine.MAGNET, -24, 0, -24, 0);
        place(Machine.LARGE_BATTERY, -25, 0, -24, 1_000_000);
        List<BlockPos> chests = List.of(pos.above(), pos.north(), pos.south());
        Map<Item, Integer> lying = new HashMap<>();
        List<Entity> alive = new ArrayList<>();
        int[] kinds = new int[1];
        onServer(() -> {
            level().getGameRules().set(GameRules.MOB_DROPS, true, server());
            chests.forEach(chest -> set(chest, Blocks.BARREL.defaultBlockState()));
            for (EntityType<?> type : types()) {
                if (type != EntityTypes.ENDER_DRAGON && type.create(level(), EntitySpawnReason.COMMAND) instanceof Mob mob) {
                    put(mob, -20, 0, -20);
                    mob.setPermanentlyInvulnerable(false);
                    mob.hurtServer(level(), player().damageSources().playerAttack(player()), 1_000_000);
                    kinds[0]++;
                }
            }
            level().getEntitiesOfClass(Mob.class, new AABB(lab).inflate(60)).forEach(Entity::discard);
            net.minecraft.world.entity.animal.sheep.Sheep sheep = put("sheep", -20, 0, -20);
            sheep.shear(level(), net.minecraft.sounds.SoundSource.PLAYERS, new ItemStack(Items.SHEARS));
            sheep.setNoAi(true);
            alive.add(sheep);
            Mob hen = put("chicken", -21, 0, -20);
            hen.spawnAtLocation(level(), new ItemStack(Items.EGG));
            hen.setNoAi(true);
            alive.add(hen);
            Mob allay = put("allay", -22, 1, -20);
            allay.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD));
            allay.setNoAi(true);
            alive.add(allay);
            alive.add(put("armor_stand", -23, 0, -20));
            for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(8))) {
                lying.merge(item.getItem().getItem(), item.getItem().getCount(), Integer::sum);
            }
            return null;
        });
        check(lying.getOrDefault(Items.EGG, 0) == 1 && lying.keySet().stream().anyMatch(item -> Compat.id(item).endsWith("wool")), "egg and wool lie there: " + lying);
        waitFor("the magnet", 10, () -> onServer(() -> level().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(8)).isEmpty()));
        onServer(() -> {
            Map<Item, Integer> stored = new HashMap<>();
            for (BlockPos one : chests) {
                net.minecraft.world.Container chest = chest(one);
                for (int i = 0; i < chest.getContainerSize(); i++) {
                    if (!chest.getItem(i).isEmpty()) {
                        stored.merge(chest.getItem(i).getItem(), chest.getItem(i).getCount(), Integer::sum);
                    }
                }
            }
            note("magnet: " + kinds[0] + " kinds of mobs left " + lying.values().stream().mapToInt(Integer::intValue).sum() + " items of " + lying.size() + " kinds, stored "
                + stored.values().stream().mapToInt(Integer::intValue).sum());
            expect(stored.equals(lying), "the magnet stores what was lying there. Lying: " + lying + ", stored: " + stored);
            expect(alive.stream().noneMatch(Entity::isRemoved) && ((Mob) alive.get(2)).getMainHandItem().is(Items.EMERALD), "it leaves animals, armor stands and the hand of an allay alone");
            chests.forEach(one -> {
                chest(one).clearContent();
                set(one, Blocks.AIR.defaultBlockState());
            });
            set(pos, Blocks.AIR.defaultBlockState());
            set(pos.west(), Blocks.AIR.defaultBlockState());
            return null;
        });
        pause(1200);
        dropped();
    }

    /** Elevators and seats are for players. Mobs on them are only in the way. */
    private void riders() throws Exception {
        BlockPos low = place(Machine.ELEVATOR, 22, 0, -20, 500);
        BlockPos high = place(Machine.ELEVATOR, 22, 9, -20, 500);
        List<Mob> riders = new ArrayList<>();
        for (String id : new String[] {"rabbit", "slime", "villager", "spider", "husk", "goat"}) {
            onServer(() -> {
                sweep();
                Mob mob = put(id, 22.5, 1, -19.5);
                if (mob instanceof net.minecraft.world.entity.monster.cubemob.AbstractCubeMob slime) {
                    slime.setSize(1, true);
                }
                riders.add(mob);
                return null;
            });
            for (int i = 0; i < 4; i++) {
                onServer(() -> {
                    riders.getLast().getJumpControl().jump();
                    return null;
                });
                pause(300);
            }
            double up = onServer(() -> riders.getLast().getY() - low.getY());
            expect(up < 4, "a " + id + " takes the elevator and is " + up + " blocks up");
        }
        // The player goes up although somebody stands above, and with an animal on a lead below
        Mob[] two = new Mob[2];
        onServer(() -> {
            sweep();
            two[0] = put("cow", 22.5, 10, -19.5);
            two[0].setNoAi(true);
            two[1] = put("sheep", 23.5, 0, -19.5);
            two[1].setLeashedTo(player(), true);
            return null;
        });
        safe(false);
        face(22.5, 1, -19.5, 0);
        pause(1500);
        onServer(() -> {
            two[1].setLeashedTo(player(), true);
            return null;
        });
        jump();
        waitFor("the ride up", 5, () -> onServer(() -> Compat.feet(player()) - high.getY() >= 0.9));
        pause(2500);
        note("elevator: on top beside a cow the player is " + onServer(() -> Compat.feet(player()) - high.getY() - 1) + " above the floor with " + onServer(() -> player().getHealth())
            + " health. The sheep on the lead is " + onServer(() -> two[1].getY() - low.getY() - 1) + " above the lower floor, " + (onServer(() -> two[1].isLeashed()) ? "still on the lead" : "no longer on the lead"));
        expect(onServer(() -> player().getHealth()) == 20, "an elevator with a cow on the next floor hurts nobody");
        expect(onServer(() -> two[1].isLeashed() || !level().getEntitiesOfClass(ItemEntity.class, player().getBoundingBox().inflate(20)).isEmpty()), "the lead is not lost");
        // On the back of a pig
        Mob pig = onServer(() -> {
            sweep();
            return put("pig", 22.5, 1, -19.5);
        });
        face(22.5, 1, -19.5, 0);
        pause(600);
        onServer(() -> player().startRiding(pig, true, true));
        pause(600);
        expect(onServer(() -> player().getVehicle() == pig && player().getY() - low.getY() < 4), "getting on a pig is no jump, but the player is " + onServer(() -> player().getY() - low.getY()) + " blocks up");
        jump();
        pause(1000);
        expect(onServer(() -> pig.getY() - low.getY() < 4 && player().getY() - low.getY() < 4 && player().getVehicle() == pig), "a rider stays on the pig and on this floor");
        onServer(() -> {
            player().stopRiding();
            sweep();
            set(low, Blocks.AIR.defaultBlockState());
            set(high, Blocks.AIR.defaultBlockState());
            return null;
        });

        BlockPos sofa = furnish("red_sofa", 10, 0, -20, Direction.SOUTH);
        onServer(() -> {
            for (String id : new String[] {"villager", "husk", "cat", "wolf", "chicken", "zombie_villager"}) {
                put(id, 10.5, 0.6, -19.5);
            }
            return null;
        });
        pause(2500);
        expect(onServer(() -> level().getEntitiesOfClass(Mob.class, new AABB(sofa).inflate(20)).stream().noneMatch(Entity::isPassenger)), "no mob sits down on a sofa");
        Mob husk = onServer(() -> {
            sweep();
            Mob one = put("husk", 10.5, 0.6, -19.5);
            one.setNoAi(true);
            return one;
        });
        face(10.5, 0, -17.5, 180, 25);
        pause(500);
        clickBlock(sofa);
        pause(700);
        note("sofa with a husk on it: the player " + (onServer(() -> player().getVehicle() != null) ? "sits down" : "does not sit down"));
        onServer(husk::isRemoved);
        onServer(() -> {
            husk.discard();
            return null;
        });
        if (onServer(() -> player().getVehicle() == null)) {
            clickBlock(sofa);
        }
        waitFor("the player to sit", 5, () -> onServer(() -> player().getVehicle() != null));
        onServer(() -> {
            Mob one = put("husk", 10.5, 0, -18.2);
            one.setTarget(player());
            return null;
        });
        waitFor("the husk to hit", 15, () -> onServer(() -> player().getHealth() < 20));
        expect(onServer(() -> player().getVehicle() != null), "a hit does not throw the player off the sofa");
        safe(true);
        onServer(() -> {
            player().stopRiding();
            sweep();
            set(sofa, Blocks.AIR.defaultBlockState());
            return null;
        });
    }

    private void jump() throws Exception {
        onClient(() -> {
            client.player.jumpFromGround();
            return null;
        });
    }

    /** Where the ceiling is low, a player crawls or crouches, and so must the body of a drone pilot. */
    private void ceiling() throws Exception {
        for (Block roof : new Block[] {Blocks.STONE, Blocks.STONE_SLAB}) {
            clear();
            safe(false);
            onServer(() -> {
                for (int x = -1; x <= 1; x++) {
                    for (int z = -1; z <= 1; z++) {
                        BlockState state = roof.defaultBlockState();
                        set(lab.offset(x, 1, z), roof == Blocks.STONE ? state : state.setValue(BlockStateProperties.SLAB_TYPE,
                            net.minecraft.world.level.block.state.properties.SlabType.TOP));
                    }
                }
                return null;
            });
            String name = roof == Blocks.STONE ? "one block" : "one and a half blocks";
            put(0, PowerItems.createDrone(40_000));
            select(0);
            face(0.5, 0, 0.5, 180);
            waitFor("the player to duck under " + name, 10, () -> onServer(() -> player().onGround() && player().getBbHeight() < 1.6));
            pause(1200);
            aim(0);
            use();
            pause(2500);
            expect(isDrone(), "the drone flies from a place " + name + " high");
            if (isDrone()) {
                onClient(() -> { // back to the body
                    client.player.setYRot(0);
                    client.player.setXRot(20);
                    return null;
                });
                pause(400);
                screenshot("drone-ceiling");
                onServer(() -> {
                    LivingEntity body = MobCheats.body(player());
                    expect(!body.isInWall() && level().noCollision(body), "the body has room under " + name + ": " + body.getPose() + " " + body.getBoundingBox());
                    return null;
                });
                press(client.options.keyUse);
                waitFor("the way back", 20, () -> !isDrone());
                pause(1000);
            }
            expect(onServer(() -> player().getHealth()) == 20, "the player is not hurt under " + name + ", health " + onServer(() -> player().getHealth()));
            onServer(() -> {
                for (int x = -1; x <= 1; x++) {
                    for (int z = -1; z <= 1; z++) {
                        set(lab.offset(x, 1, z), Blocks.AIR.defaultBlockState());
                    }
                }
                return null;
            });
        }
        safe(true);
    }

    /** What a radar should have shown, and what it did show. */
    private static final class Watch {
        double closest = Double.MAX_VALUE;
        double closestCounted = Double.MAX_VALUE;
        long energy = Long.MAX_VALUE;
        int off;
        /** Looks in a row with and without a monster that counts. The radar looks once a second. */
        int with;
        int without;
        int raiderWith;
        int missed;
        int wrong;
        boolean raiderInRange;
        boolean raiderShown;

        @Override
        public String toString() {
            return "radar with at least " + energy + " E, off in " + off + " looks, closest raider " + (closest == Double.MAX_VALUE ? "none" : Math.round(closest) + " blocks away") + ", closest that counts "
                + (closestCounted == Double.MAX_VALUE ? "none" : Math.round(closestCounted) + " blocks away") + ", raider in range for over 2 s " + raiderInRange + ", shown " + raiderShown + ", silent although it should warn "
                + missed + " times, warns of nothing " + wrong + " times";
        }
    }

    /** Twice a second, on the server: the rule of the radar written down once more, monsters within 48 blocks that are not in a cave far below. */
    private void watch(Watch watch, BlockPos radar, java.util.Collection<? extends Mob> raiders) {
        Vec3 center = Compat.center(radar);
        var device = device(radar);
        List<Mob> counted = level().getEntitiesOfClass(Mob.class, new AABB(radar).inflate(60), mob -> MobCheats.isMonster(mob)
            && mob.position().distanceTo(center) <= 48 && (Math.abs(mob.getEyePosition().y - center.y) < 5 || level().canSeeSky(BlockPos.containing(mob.getEyePosition()))));
        for (Mob raider : raiders) {
            watch.closest = raider.isAlive() ? Math.min(watch.closest, raider.position().distanceTo(center)) : watch.closest;
            watch.closestCounted = counted.contains(raider) ? Math.min(watch.closestCounted, raider.position().distanceTo(center)) : watch.closestCounted;
        }
        List<Mob> near = counted.stream().filter(raiders::contains).toList();
        watch.energy = Math.min(watch.energy, device.energy);
        watch.off += device.isActive() ? 0 : 1;
        watch.with = counted.isEmpty() ? 0 : watch.with + 1;
        watch.without = counted.isEmpty() ? watch.without + 1 : 0;
        watch.raiderWith = near.isEmpty() ? 0 : watch.raiderWith + 1;
        watch.missed += watch.with > 4 && device.signals.isEmpty() ? 1 : 0;
        watch.wrong += watch.without > 4 && !device.signals.isEmpty() ? 1 : 0;
        if (watch.raiderWith > 4) {
            watch.raiderInRange = true;
            watch.raiderShown |= near.stream().anyMatch(raider -> device.signals.stream().anyMatch(line -> line.startsWith(raider.getName().getString() + ", ")));
        }
    }

    private void expectRadar(Watch watch) {
        expect(watch.off == 0, "the radar runs during the raid: " + watch);
        expect(watch.missed == 0 && watch.raiderInRange == watch.raiderShown, "the radar warns of raiders within its range: " + watch);
        expect(watch.wrong == 0, "the radar warns only of what is within its range: " + watch);
    }

    /** Remembers the first wound of a mob, where it was and what it came from. */
    private void wound(Map<Mob, String> hurt, Mob mob) {
        if (mob.getHealth() < mob.getMaxHealth()) {
            hurt.putIfAbsent(mob, Compat.id(mob) + " " + mob.getHealth() + " at " + mob.position().subtract(at(20.5, 0, 20.5)) + " by "
                + (mob.getLastDamageSource() == null ? "?" : mob.getLastDamageSource().type().msgId()));
        }
    }

    /** From the captain to the raid, with the machines of the mod in the village. */
    private void omen() throws Exception {
        BlockPos platform = lab;
        village();
        place(Machine.LARGE_BATTERY, 0, 12, 0, 1_000_000);
        BlockPos turret = place(Machine.TURRET, 0, 13, 0, 0);
        safe(true);
        onServer(() -> { // a captain on the roof, in front of the turret
            for (int x = 2; x <= 5; x++) {
                set(lab.offset(x, 11, 0), Blocks.STONE.defaultBlockState());
            }
            return null;
        });
        net.minecraft.world.entity.monster.illager.Pillager captain = onServer(() -> {
            net.minecraft.world.entity.monster.illager.Pillager one = put("pillager", 4.5, 12, 0.5);
            one.setPatrolLeader(true);
            one.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.raid.Raid.getOminousBannerInstance(level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BANNER_PATTERN)));
            one.setNoAi(true);
            return one;
        });
        waitFor("the turret to kill the captain", 40, () -> onServer(() -> !captain.isAlive()));
        pause(300);
        note("a captain killed by the turret leaves " + onServer(() -> level().getEntitiesOfClass(ItemEntity.class, new AABB(turret).inflate(12)).stream().map(item -> item.getItem().toString()).toList()));
        expect(onServer(() -> !player().hasEffect(MobEffects.BAD_OMEN) && !player().hasEffect(MobEffects.RAID_OMEN)), "the turret does not bring bad omen over the player");
        BlockPos shield = place(Machine.SHIELD, 1, 12, 0, 0);
        BlockPos radar = place(Machine.RADAR, 0, 12, 1, 0);
        waitFor("the shield", 10, () -> device(shield).isActive());
        onServer(() -> {
            sweep0();
            return new ItemStack(Items.OMINOUS_BOTTLE).finishUsingItem(level(), player());
        });
        waitFor("the omen of a raid", 10, () -> onServer(() -> player().hasEffect(MobEffects.RAID_OMEN)));
        waitFor("the raid", 60, () -> onServer(() -> level().getRaidAt(player().blockPosition()) != null && level().getRaidAt(player().blockPosition()).getGroupsSpawned() > 0));
        var raid = onServer(() -> level().getRaidAt(player().blockPosition()));
        int inside = 0;
        int most = 0;
        int villagers = onServer(() -> level().getEntitiesOfClass(Villager.class, player().getBoundingBox().inflate(16)).size());
        Watch watch = new Watch();
        for (int i = 0; i < 60; i++) {
            pause(500);
            inside += onServer(() -> (int) raid.getAllRaiders().stream().filter(one -> isInside(one, shield)).count());
            most = Math.max(most, onServer(() -> raid.getAllRaiders().size()));
            onServer(() -> {
                watch(watch, radar, raid.getAllRaiders());
                return null;
            });
        }
        note("bad omen: a raid of " + most + " came, inside the shield " + inside + " times in 30 seconds, " + watch + ", villagers near the shield before and after "
            + villagers + " and " + onServer(() -> level().getEntitiesOfClass(Villager.class, player().getBoundingBox().inflate(16)).size()));
        expect(inside == 0, "nobody gets into the shield in a raid that began with bad omen");
        expectRadar(watch);
        onServer(() -> {
            raid.stop();
            new ArrayList<>(raid.getAllRaiders()).forEach(Entity::discard);
            return null;
        });
        lab = platform;
        visit(onServer(this::level), platform.getX() + 0.5, platform.getY(), platform.getZ() + 0.5);
    }

    /** Things that lie around, but not the villagers. */
    private void sweep0() {
        level().getEntitiesOfClass(ItemEntity.class, player().getBoundingBox().inflate(40)).forEach(Entity::discard);
    }

    // --- what mobs do near machines and furniture when nobody helps

    /** Every tick of a mob that began at this distance from the shield. */
    private static final class Path {
        Mob mob;
        double from;
        /** The last tick in which it was seen this close, or -1. */
        int lastDeep = -1;
        int lastInside = -1;
        /** Ticks this close in which nothing was in its way. */
        final TreeSet<Integer> free = new TreeSet<>();
        String stuck = "";
        boolean gone;
        double at;
    }

    /** The blocks around a mob that it cannot walk through. On the server. */
    private TreeSet<String> beside(Mob mob) {
        TreeSet<String> blocks = new TreeSet<>();
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(mob.getBoundingBox().inflate(0.3).getMinPosition()), BlockPos.containing(mob.getBoundingBox().inflate(0.3).getMaxPosition()))) {
            if (pos.getY() >= mob.getBlockY() && !level().getBlockState(pos).getCollisionShape(level(), pos).isEmpty()) {
                blocks.add(Compat.id(level().getBlockState(pos).getBlock()).replace("minecraft:", ""));
            }
        }
        return blocks;
    }

    private void look(List<Path> paths, BlockPos shield) throws Exception {
        onServer(() -> {
            for (Path path : paths) {
                path.gone |= path.mob.isRemoved();
                if (!path.gone) {
                    path.at = path.mob.getEyePosition().distanceTo(Compat.center(shield));
                    path.lastDeep = path.at < 18 ? path.mob.tickCount : path.lastDeep;
                    if (path.at < 18 && !path.mob.horizontalCollision) {
                        path.free.add(path.mob.tickCount);
                    } else if (path.at < 18) {
                        path.stuck = Compat.id(path.mob).substring(10) + " at " + path.mob.blockPosition().subtract(shield) + " in tick " + path.mob.tickCount + " beside " + beside(path.mob) + (path.mob.verticalCollision && !path.mob.onGround() ? " and under something" : "");
                    }
                    path.lastInside = path.at < 24 ? path.mob.tickCount : path.lastInside;
                }
            }
            return null;
        });
    }

    /** Raiders that appear inside a shield: one by one, and as real waves of a raid. */
    private void appear() throws Exception {
        place(Machine.LARGE_BATTERY, 0, 0, 0, 1_000_000);
        BlockPos shield = place(Machine.SHIELD, 0, 1, 0, 0);
        face(30.5, 0, 30.5, 135);
        waitFor("the shield", 10, () -> device(shield).isActive());
        List<Path> paths = new ArrayList<>();
        onServer(() -> {
            String[] kinds = {"pillager", "vindicator", "evoker", "witch", "illusioner", "vex", "ravager"};
            double[] far = {2, 8, 14, 17, 19, 22};
            for (int i = 0; i < kinds.length * far.length; i++) {
                double angle = 2 * Math.PI * i / (kinds.length * far.length);
                Path path = new Path();
                path.from = far[i % far.length];
                path.mob = put(kinds[i / far.length], 0.5 + path.from * Math.cos(angle), 0, 0.5 + path.from * Math.sin(angle));
                paths.add(path);
            }
            return null;
        });
        for (long end = System.nanoTime() + 8_000_000_000L; System.nanoTime() < end; pause(10)) {
            look(paths, shield);
        }
        StringBuilder text = new StringBuilder();
        for (Path path : paths) {
            text.append(' ').append(Compat.id(path.mob).substring(10)).append('@').append(Math.round(path.from)).append('=').append(path.lastDeep).append('/').append(path.lastInside)
                .append(path.gone ? " gone" : " at " + Math.round(path.at)).append(',');
            expect(path.lastDeep <= (path.mob.getMaxHealth() <= VANISHES ? 0 : PUSHED), // 0 is before its first tick, when the test has just put it there
                "a " + Compat.id(path.mob) + " that appears " + path.from + " blocks from the shield is there for " + path.lastDeep + " ticks");
            expect(path.gone || path.at >= 18, "a " + Compat.id(path.mob) + " that appears " + path.from + " blocks from the shield stays, " + path.at + " blocks away");
        }
        note("appeared near a shield, last tick within 18 / within 24 blocks:" + text);
        // The push lifts a ravager over a wall, but not through a roof
        for (boolean roof : new boolean[] {false, true}) {
            onServer(() -> {
                sweep();
                wall(Blocks.STONE, roof);
                return null;
            });
            Path walled = new Path();
            walled.mob = onServer(() -> put("ravager", 8.5, 0, 0.5));
            for (long end = System.nanoTime() + 5_000_000_000L; System.nanoTime() < end; pause(10)) {
                look(List.of(walled), shield);
            }
            int behind = walled.lastDeep;
            onServer(() -> {
                wall(Blocks.AIR, true);
                return null;
            });
            for (long end = System.nanoTime() + 4_000_000_000L; System.nanoTime() < end; pause(10)) {
                look(List.of(walled), shield);
            }
            note("a ravager behind a wall 4 blocks high" + (roof ? " and under a roof" : "") + " is in the shield for " + behind + " ticks, and " + (walled.lastDeep - behind)
                + " more after that is gone. Then it is " + Math.round(walled.at) + " blocks away");
            expect(roof ? behind > 80 && walled.lastDeep - behind <= PUSHED : behind <= 2 * PUSHED, "only a roof keeps a ravager in the shield, roof " + roof + ": " + behind);
            expect(walled.at >= 18, "a ravager leaves the shield when nothing is in its way");
        }
        onServer(() -> {
            sweep();
            set(shield, Blocks.AIR.defaultBlockState());
            set(shield.below(), Blocks.AIR.defaultBlockState());
            return null;
        });

        BlockPos platform = lab;
        village();
        console("difficulty normal");
        for (boolean on : new boolean[] {false, true}) {
            if (on) {
                place(Machine.LARGE_BATTERY, 0, 12, 0, 1_000_000);
                place(Machine.SHIELD, 1, 12, 0, 0);
                waitFor("the shield in the village", 10, () -> device(lab.offset(1, 12, 0)).isActive());
            }
            waves(lab.offset(1, 12, 0), on);
        }
        ravagers(lab.offset(1, 12, 0));
        lab = platform;
        visit(onServer(this::level), platform.getX() + 0.5, platform.getY(), platform.getZ() + 0.5);
    }

    /** Ravagers on every kind of ground in the village, where the game would let them appear. Who does not get out of the shield, and why? */
    private void ravagers(BlockPos shield) throws Exception {
        List<Path> paths = new ArrayList<>();
        for (int round = 0; round < 4; round++) {
            List<Path> now = new ArrayList<>();
            int turn = round;
            onServer(() -> {
                for (int i = 0; i < 20; i++) {
                    double angle = 2 * Math.PI * (i + turn / 4.0) / 20;
                    double far = 3 + (i * 7 + turn * 3) % 11;
                    int x = shield.getX() + (int) Math.round(far * Math.cos(angle));
                    int z = shield.getZ() + (int) Math.round(far * Math.sin(angle));
                    Mob one = make("ravager");
                    one.snapTo(x + 0.5, level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5, 0, 0);
                    level().addFreshEntity(one);
                    Path path = new Path();
                    path.mob = one;
                    now.add(path);
                }
                return null;
            });
            for (long end = System.nanoTime() + 6_000_000_000L; System.nanoTime() < end; pause(10)) {
                look(now, shield);
            }
            onServer(() -> {
                now.forEach(path -> path.mob.discard());
                return null;
            });
            paths.addAll(now);
        }
        List<Path> left = paths.stream().filter(path -> path.at < 18).toList();
        note(paths.size() + " ravagers that appear in the village: " + left.size() + " are still in the shield after 6 seconds, " + left.stream().map(path -> path.stuck + ", free ticks " + path.free.size()).toList()
            + ". The others left it within " + paths.stream().filter(path -> path.at >= 18).mapToInt(path -> path.lastDeep).max().orElse(-1) + " ticks");
        expect(left.stream().allMatch(path -> !path.stuck.isEmpty()), "a ravager stays in the shield although nothing is in its way");
    }

    /** Around a ravager 8 blocks from the middle. */
    private void wall(Block block, boolean roof) {
        for (BlockPos pos : BlockPos.betweenClosed(lab.offset(5, 0, -3), lab.offset(11, 4, 3))) {
            if (pos.getY() == lab.getY() + 4 ? roof : pos.getX() == lab.getX() + 5 || pos.getX() == lab.getX() + 11 || Math.abs(pos.getZ() - lab.getZ()) == 3) {
                set(pos.immutable(), block.defaultBlockState());
            }
        }
    }

    private static java.lang.reflect.Field raidField(String name) throws ReflectiveOperationException {
        java.lang.reflect.Field field = net.minecraft.world.entity.raid.Raid.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    /** All waves of a real raid begin a few blocks from the shield. */
    private void waves(BlockPos shield, boolean on) throws Exception {
        var raid = onServer(() -> {
            player().addEffect(new MobEffectInstance(MobEffects.RAID_OMEN, 600, 0));
            return level().getRaids().createOrExtendRaid(player(), position());
        });
        check(raid != null, "a raid begins");
        if (!on) { // where the game itself lets waves begin, by the seconds that are left
            StringBuilder text = new StringBuilder();
            onServer(() -> {
                java.lang.reflect.Method find = net.minecraft.world.entity.raid.Raid.class.getDeclaredMethod("findRandomSpawnPos", ServerLevel.class, int.class);
                find.setAccessible(true);
                java.lang.reflect.Field cooldown = raidField("raidCooldownTicks");
                int before = cooldown.getInt(raid);
                for (int seconds = 15; seconds >= 0; seconds--) {
                    cooldown.setInt(raid, seconds * 20);
                    int found = 0;
                    double least = 1000;
                    for (int i = 0; i < 40; i++) {
                        BlockPos at = (BlockPos) find.invoke(raid, level(), 8);
                        if (at != null) {
                            found++;
                            least = Math.min(least, Math.hypot(at.getX() - raid.getCenter().getX(), at.getZ() - raid.getCenter().getZ()));
                        }
                    }
                    text.append(' ').append(seconds).append(" s: ").append(found).append(" of 40, nearest ").append(Math.round(least)).append(';');
                }
                cooldown.setInt(raid, before);
                return null;
            });
            note("where a wave may begin, blocks from the middle of the raid:" + text);
        }
        BlockPos near = onServer(() -> { // the ground may lie far below the shield, so not always the same place
            BlockPos best = null;
            for (int x = -12; x <= 12; x++) {
                for (int z = -12; z <= 12; z++) {
                    BlockPos one = new BlockPos(shield.getX() + x, Compat.ground(level(), shield.getX() + x, shield.getZ() + z), shield.getZ() + z);
                    if (Math.hypot(x, z) >= 7 && (best == null || one.distSqr(shield) < best.distSqr(shield))) {
                        best = one;
                    }
                }
            }
            return best;
        });
        double begin = Math.sqrt(near.distSqr(shield));
        Map<java.util.UUID, Path> all = new HashMap<>();
        List<Path> paths = new ArrayList<>();
        int[] wave = new int[1];
        long[] since = {System.nanoTime()};
        long end = System.nanoTime() + (on ? 60 : 12) * 1_000_000_000L;
        while (System.nanoTime() < end && !onServer(() -> raid.isOver() || raid.isStopped())) {
            onServer(() -> {
                raidField("waveSpawnPos").set(raid, java.util.Optional.of(near));
                if (raidField("raidCooldownTicks").getInt(raid) > 5) {
                    raidField("raidCooldownTicks").setInt(raid, 5);
                }
                if (raid.getGroupsSpawned() != wave[0]) {
                    wave[0] = raid.getGroupsSpawned();
                    since[0] = System.nanoTime();
                }
                for (var raider : raid.getAllRaiders()) {
                    all.computeIfAbsent(raider.getUUID(), id -> {
                        Path path = new Path();
                        path.mob = raider;
                        path.from = raider.getEyePosition().distanceTo(Compat.center(shield));
                        paths.add(path);
                        return path;
                    });
                }
                if (on && wave[0] > 0 && System.nanoTime() - since[0] > 6_000_000_000L) { // the ravagers stand outside now
                    new ArrayList<>(raid.getAllRaiders()).forEach(Entity::discard);
                }
                return null;
            });
            look(paths, shield);
            pause(5);
        }
        TreeMap<String, String> worst = new TreeMap<>();
        for (Path path : paths) {
            worst.merge(Compat.id(path.mob).substring(10), path.lastDeep < 0 ? "never seen" : String.format(Locale.ROOT, "%04d", path.lastDeep), (a, b) -> a.startsWith("n") ? b : b.startsWith("n") || a.compareTo(b) > 0 ? a : b);
        }
        int weak = paths.stream().filter(path -> path.mob.getMaxHealth() <= VANISHES).mapToInt(path -> path.lastDeep).max().orElse(-1);
        int strong = paths.stream().mapToInt(path -> path.free.size()).max().orElse(-1);
        note((on ? "with" : "without") + " a shield, " + wave[0] + " waves of " + paths.size() + " raiders that should begin " + Math.round(begin) + " blocks away began " + Math.round(paths.stream().mapToDouble(path -> path.from).min().orElse(-1))
            + " blocks from it, last tick within 18 blocks: " + worst
            + (on ? ", in the way of ravagers: " + paths.stream().map(path -> path.stuck).filter(text -> !text.isEmpty()).toList() : ""));
        check(!paths.isEmpty(), "a wave came");
        if (on) {
            expect(weak < 0 && strong <= PUSHED, "raiders of a wave that begins inside the shield are seen for " + weak + " ticks, ravagers with nothing in their way for " + strong);
            expect(strong > 3 || begin > 13, "ravagers of a wave that begins inside the shield are seen on their way out, " + strong);
        } else {
            expect(weak > 20, "without a shield a wave stays where it begins, but it was there for " + weak + " ticks");
        }
        onServer(() -> {
            raid.stop();
            new ArrayList<>(raid.getAllRaiders()).forEach(Entity::discard);
            level().getEntitiesOfClass(net.minecraft.world.entity.raid.Raider.class, new AABB(lab).inflate(100)).forEach(Entity::discard);
            player().removeEffect(MobEffects.RAID_OMEN);
            return null;
        });
        pause(1500);
    }

    /** What becomes of the villagers: without a raid, in a raid with machines, and in a raid without them. */
    private void villagers() throws Exception {
        BlockPos platform = lab;
        village();
        safe(true);
        console("difficulty normal");
        console("tick rate 60");
        try {
            for (String round : new String[] {"no raid", "raid without machines", "raid with shield, turret and radar", "raid without machines", "raid with shield, turret and radar"}) {
                BlockPos shield = lab.offset(1, 12, 0);
                if (round.contains("with shield")) {
                    place(Machine.LARGE_BATTERY, 0, 12, 0, 1_000_000);
                    place(Machine.SHIELD, 1, 12, 0, 0);
                    place(Machine.TURRET, 0, 13, 0, 0);
                    place(Machine.RADAR, 0, 12, 1, 0);
                    waitFor("the shield", 10, () -> device(shield).isActive());
                } else {
                    onServer(() -> {
                        for (BlockPos pos : new BlockPos[] {lab.offset(0, 13, 0), shield, lab.offset(0, 12, 1), lab.offset(0, 12, 0)}) {
                            set(pos, Blocks.AIR.defaultBlockState());
                        }
                        return null;
                    });
                }
                Map<java.util.UUID, Villager> all = new HashMap<>();
                onServer(() -> {
                    level().getEntitiesOfClass(Villager.class, new AABB(lab).inflate(120)).forEach(Entity::discard);
                    level().getEntitiesOfClass(net.minecraft.world.entity.animal.golem.IronGolem.class, new AABB(lab).inflate(120)).forEach(Entity::discard);
                    for (int i = 0; i < 16; i++) { // the same places in every round, half of them outside of the shield
                        double angle = Math.PI / 4 * i;
                        int far = i < 8 ? 8 : 32;
                        int x = lab.getX() + (int) (far * Math.cos(angle));
                        int z = lab.getZ() + (int) (far * Math.sin(angle));
                        Villager one = make("villager");
                        one.snapTo(x + 0.5, Compat.ground(level(), x, z), z + 0.5, 0, 0);
                        level().addFreshEntity(one);
                        all.put(one.getUUID(), one);
                    }
                    return null;
                });
                List<String> lost = new ArrayList<>();
                var raid = round.equals("no raid") ? null : onServer(() -> {
                    player().addEffect(new MobEffectInstance(MobEffects.RAID_OMEN, 600, 0));
                    return level().getRaids().createOrExtendRaid(player(), position());
                });
                pause(200);
                int start = near(all, 16);
                StringBuilder course = new StringBuilder();
                int alive = all.size();
                int[] raiders = new int[1];
                for (int i = 0; i < 200; i++) { // two minutes of the game
                    pause(200);
                    onServer(() -> {
                        raiders[0] = Math.max(raiders[0], raid == null ? 0 : raid.getAllRaiders().size());
                        all.values().removeIf(one -> {
                            if (one.isAlive() && !one.isRemoved()) {
                                return false;
                            }
                            var source = one.getLastDamageSource();
                            lost.add((source == null ? "removed: " + one.getRemovalReason() : source.type().msgId() + " by "
                                + (source.getEntity() == null ? "nobody" : Compat.id(source.getEntity()))) + ", " + Math.round(one.position().distanceTo(Compat.center(shield))) + " blocks away");
                            return true;
                        });
                        return null;
                    });
                    if (i % 30 == 29) {
                        course.append(' ').append(near(all, 16)).append('/').append(all.size());
                    }
                }
                onServer(() -> {
                    StringBuilder where = new StringBuilder();
                    for (Villager one : all.values()) {
                        where.append(' ').append(Math.round(Math.hypot(one.getX() - shield.getX(), one.getZ() - shield.getZ()))).append(level().canSeeSky(one.blockPosition()) ? " outside" : " under a roof")
                            .append(' ').append(one.getBrain().getActiveNonCoreActivity().map(activity -> activity.getName()).orElse("idle")).append(';');
                    }
                    note(round + ", at the end, blocks from the middle:" + where);
                    return null;
                });
                note(round + ": " + alive + " villagers, " + start + " of them within 16 blocks. Every 18 seconds, near/alive:" + course + ". At most " + raiders[0] + " raiders. Lost: " + lost);
                expect(lost.stream().noneMatch(line -> line.startsWith("lightning") || line.startsWith("removed")), round + ": villagers are lost by a machine: " + lost);
                if (raid != null) {
                    onServer(() -> {
                        raid.stop();
                        new ArrayList<>(raid.getAllRaiders()).forEach(Entity::discard);
                        level().getEntitiesOfClass(net.minecraft.world.entity.raid.Raider.class, new AABB(lab).inflate(120)).forEach(Entity::discard);
                        player().removeEffect(MobEffects.RAID_OMEN);
                        return null;
                    });
                    pause(500);
                }
            }
        } finally {
            console("tick rate 20");
        }
        lab = platform;
        visit(onServer(this::level), platform.getX() + 0.5, platform.getY(), platform.getZ() + 0.5);
    }

    /** How many of these are close to the middle of the village. */
    private int near(Map<java.util.UUID, Villager> all, double blocks) throws Exception {
        return onServer(() -> (int) all.values().stream().filter(one -> Math.hypot(one.getX() - lab.getX(), one.getZ() - lab.getZ()) < blocks).count());
    }

    /** One of each kind of block, but not every color and wood. */
    private static List<Block> kinds() {
        List<Block> all = new ArrayList<>();
        int flags = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            String id = Compat.id(block);
            boolean copy = id.matches("bmm:(spruce|birch|jungle|acacia|dark_oak|mangrove|cherry|pale_oak|poplar|bamboo|crimson|warped)_.*")
                || id.matches(".*(orange|magenta|light_blue|yellow|lime|pink|gray|light_gray|cyan|purple|blue|brown|green|red|black)_.*");
            if (id.startsWith("bmm:") && !copy && (!(block instanceof betterminecraft.flag.Flag) || flags++ < 3) && block.asItem() != Items.AIR) {
                all.add(block);
            }
        }
        return all;
    }

    private void endermen() throws Exception {
        List<Block> all = kinds();
        List<BlockPos> places = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            places.add(lab.offset(-20 + i % 10 * 4, 0, -12 + i / 10 * 4));
        }
        face(30.5, 0, 30.5, 135, 89);
        List<net.minecraft.world.entity.monster.Enderman> men = new ArrayList<>();
        onServer(() -> {
            level().getGameRules().set(GameRules.MOB_GRIEFING, true, server());
            for (int i = 0; i < places.size(); i++) {
                BlockPos at = places.get(i);
                if (all.get(i) instanceof PowerBlock power) {
                    set(at, power.defaultBlockState());
                    power.setPlacedBy(level(), at, power.defaultBlockState(), player(), PowerItems.create(power.machine, 0));
                } else {
                    level().setBlock(at, all.get(i).defaultBlockState(), 3);
                }
                set(at.offset(2, 0, 2), Blocks.PUMPKIN.defaultBlockState());
                if (i % 3 == 0) {
                    men.add(put("enderman", at.getX() - lab.getX() + 1.5, 0, at.getZ() - lab.getZ() + 1.5));
                }
            }
            return null;
        });
        console("tick rate 60");
        pause(40_000);
        console("tick rate 20");
        onServer(() -> {
            int pumpkins = 0;
            for (int i = 0; i < places.size(); i++) {
                BlockState state = level().getBlockState(places.get(i));
                expect(state.getBlock() == all.get(i), "endermen took " + Compat.id(all.get(i)) + ", now there is " + state);
                pumpkins += level().getBlockState(places.get(i).offset(2, 0, 2)).is(Blocks.PUMPKIN) ? 1 : 0;
            }
            TreeMap<String, Integer> carried = new TreeMap<>();
            men.forEach(man -> carried.merge(man.getCarriedBlock() == null ? "nothing" : Compat.id(man.getCarriedBlock().getBlock()), 1, Integer::sum));
            note(men.size() + " endermen among " + all.size() + " kinds of blocks of the mod and as many pumpkins for two minutes: " + pumpkins + " pumpkins are where they were, carried " + carried);
            expect(pumpkins < places.size() && carried.keySet().stream().noneMatch(id -> id.startsWith("bmm:")), "endermen take pumpkins, but nothing of the mod: " + carried);
            sweep();
            clean(24);
            return null;
        });
        pause(1200);

        // Only a command can give them such a block
        onServer(() -> {
            level().getGameRules().set(GameRules.MOB_DROPS, true, server());
            TreeMap<String, Integer> drops = new TreeMap<>();
            TreeMap<String, Integer> put = new TreeMap<>();
            for (Block block : all) {
                net.minecraft.world.entity.monster.Enderman man = put("enderman", 0.5, 0, 0.5);
                man.setCarriedBlock(block.defaultBlockState());
                man.hurtServer(level(), level().damageSources().playerAttack(player()), 10_000);
                int count = 0;
                for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, new AABB(lab).inflate(4))) {
                    count += item.getItem().getItem() == block.asItem() ? item.getItem().getCount() : 0;
                    item.discard();
                }
                man.discard();
                drops.merge(count + " left", 1, Integer::sum);
                expect(count <= 1, "an enderman with " + Compat.id(block) + " leaves " + count);

                net.minecraft.world.entity.monster.Enderman other = put("enderman", 0.5, 0, 0.5);
                other.setCarriedBlock(block.defaultBlockState());
                var type = Class.forName("net.minecraft.world.entity.monster.Enderman$EndermanLeaveBlockGoal").getDeclaredConstructor(net.minecraft.world.entity.monster.Enderman.class);
                type.setAccessible(true);
                var goal = (net.minecraft.world.entity.ai.goal.Goal) type.newInstance(other);
                for (int i = 0; i < 2000 && other.getCarriedBlock() != null; i++) {
                    goal.tick();
                }
                put.merge(other.getCarriedBlock() == null ? "put down" : "kept", 1, Integer::sum);
                other.discard();
                for (BlockPos pos : BlockPos.betweenClosed(lab.offset(-3, 0, -3), lab.offset(3, 4, 3))) {
                    if (!level().getBlockState(pos).isAir()) {
                        player().gameMode.destroyBlock(pos.immutable());
                    }
                }
            }
            note("endermen with a block of the mod that a command gave them: killed " + drops + ", others " + put);
            sweep();
            clean(6);
            return null;
        });
        pause(1200);

        // Into the shield and in front of the turret
        place(Machine.LARGE_BATTERY, 0, 0, 0, 1_000_000);
        BlockPos shield = place(Machine.SHIELD, 0, 1, 0, 0);
        BlockPos turret = place(Machine.TURRET, 1, 0, 0, 0);
        BlockPos radar = place(Machine.RADAR, 0, 0, 1, 0);
        waitFor("the shield", 10, () -> device(shield).isActive() && device(turret).isActive());
        Mob husk = onServer(() -> put("husk", 0.5, 0, 34.5));
        net.minecraft.world.entity.monster.Enderman calm = onServer(() -> put("enderman", 30.5, 0, 0.5));
        pause(1200);
        boolean came = onServer(() -> calm.teleport(at(6.5, 0, 0.5).x, at(6.5, 0, 0.5).y, at(6.5, 0, 0.5).z));
        double before = onServer(() -> calm.position().distanceTo(at(0.5, 0, 0.5)));
        pause(4000);
        onServer(() -> {
            note("a calm enderman teleports into the shield: " + came + ", " + Math.round(before) + " blocks from it, four seconds later " + Math.round(calm.position().distanceTo(at(0.5, 0, 0.5)))
                + " with " + calm.getHealth() + " health, radar " + device(radar).signals);
            expect(came && calm.isAlive() && calm.getHealth() == calm.getMaxHealth(), "shield and turret leave a calm enderman alone");
            calm.discard();
            husk.discard();
            return null;
        });
        face(3.5, 0, 3.5, 0, 60);
        safe(false);
        net.minecraft.world.entity.monster.Enderman angry = onServer(() -> {
            player().removeAllEffects();
            net.minecraft.world.entity.monster.Enderman one = put("enderman", 30.5, 0, 0.5);
            one.setTarget(player());
            one.startPersistentAngerTimer();
            return one;
        });
        long start = System.nanoTime();
        while (System.nanoTime() - start < 25_000_000_000L && onServer(() -> player().getHealth() == 20)) {
            pause(100);
        }
        note("an angry enderman hits a player beside the shield after " + (System.nanoTime() - start) / 1_000_000 + " ms: health of the player " + onServer(() -> player().getHealth())
            + ", of the enderman " + onServer(() -> angry.getHealth()));
        safe(true);
        onServer(() -> {
            sweep();
            clean(6);
            return null;
        });
        pause(1200);
        dropped();
    }

    /** Only the bare floor is left, this far around the middle. */
    private void clean(int far) {
        for (int x = -far; x <= far; x++) {
            for (int z = -far; z <= far; z++) {
                for (int y = -1; y < 9; y++) {
                    set(lab.offset(x, y, z), y < 0 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    private void cats() throws Exception {
        List<Block> furniture = new ArrayList<>();
        for (Block block : kinds()) {
            if (block instanceof betterminecraft.furniture.Wardrobe || Compat.id(block).matches(".*(stove|table|desk|sofa|chair|bathtub|generator|furnace|storage|battery)")) {
                furniture.add(block);
            }
        }
        List<BlockPos> chests = new ArrayList<>();
        List<net.minecraft.world.entity.animal.feline.Cat> cats = new ArrayList<>();
        face(0.5, 0, 0.5, 0, 60);
        onServer(() -> {
            for (int i = 0; i < furniture.size(); i++) {
                set(lab.offset(-7 + i % 8 * 2, 0, -5 + i / 8 * 3), furniture.get(i).defaultBlockState());
            }
            chests.add(lab.offset(-6, 0, 6));
            chests.add(lab.offset(0, 0, 6));
            set(chests.get(0), Blocks.CHEST.defaultBlockState());
            set(chests.get(1), Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT, true));
            for (int i = 0; i < 10; i++) {
                net.minecraft.world.entity.animal.feline.Cat cat = put("cat", -5 + i, 0, 3.5);
                cat.tame(player());
                cat.setOrderedToSit(false);
                cats.add(cat);
            }
            return null;
        });
        console("tick rate 60");
        TreeMap<String, Integer> seats = new TreeMap<>();
        try {
            for (int i = 0; i < 300; i++) {
                pause(200);
                onServer(() -> {
                    for (var cat : cats) {
                        if (cat.isInSittingPose() && !cat.isOrderedToSit()) {
                            seats.merge(Compat.id(cat.getBlockStateOn().getBlock()), 1, Integer::sum);
                        }
                    }
                    set(chests.get(1), Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT, true));
                    return null;
                });
            }
        } finally {
            console("tick rate 20");
        }
        note("ten cats among " + furniture.size() + " kinds of furniture and machines, a chest and a furnace for three minutes sat on: " + seats);
        expect(seats.keySet().stream().noneMatch(id -> id.startsWith("bmm:")), "cats sit down on furniture: " + seats);
        expect(seats.containsKey("minecraft:chest") || seats.containsKey("minecraft:furnace"), "the cats did sit down on a chest or a furnace: " + seats);

        // A cat keeps a chest shut, but not a wardrobe, and machines still reach what is in it
        onServer(() -> {
            sweep();
            clean(9);
            return null;
        });
        pause(1200);
        Block wardrobe = furniture.stream().filter(block -> Compat.id(block).endsWith("wardrobe")).findFirst().get();
        BlockPos shut = lab.offset(-2, 0, 3);
        BlockPos open = lab.offset(2, 0, 3);
        place(Machine.LARGE_BATTERY, -2, 0, 5, 1_000_000);
        BlockPos storage = place(Machine.STORAGE, -2, 0, 4, 0);
        onServer(() -> {
            set(shut, Blocks.CHEST.defaultBlockState());
            set(open, wardrobe.defaultBlockState());
            chest(shut).setItem(0, new ItemStack(Items.DIAMOND, 7));
            for (BlockPos pos : new BlockPos[] {shut, open}) {
                net.minecraft.world.entity.animal.feline.Cat cat = put("cat", pos.getX() - lab.getX() + 0.5, 1, pos.getZ() - lab.getZ() + 0.5);
                cat.setNoAi(true);
                cat.setInSittingPose(true);
            }
            return null;
        });
        face(0.5, 0, 0.5, 0, 30);
        pause(500);
        clickBlock(shut);
        pause(700);
        boolean chest = onClient(() -> client.player.containerMenu.containerId != 0);
        close();
        clickBlock(open);
        pause(700);
        boolean furnitureOpens = onClient(() -> client.player.containerMenu.containerId != 0);
        close();
        note("a cat sits on it: the chest opens " + chest + ", the wardrobe opens " + furnitureOpens);
        expect(!chest && furnitureOpens, "a cat keeps a chest shut, but not a wardrobe");
        expect(onServer(() -> betterminecraft.power.Storage.contents(level(), device(storage)).values().stream().mapToInt(Integer::intValue).sum()) == 7, "the storage still sees what is in the chest under the cat");
        onServer(() -> {
            ItemStack more = new ItemStack(Items.DIAMOND, 3);
            betterminecraft.power.Storage.put(level(), device(storage), more);
            expect(more.isEmpty() && chest(shut).countItem(Items.DIAMOND) == 10, "the storage still puts things into the chest under the cat");
            chest(shut).clearContent();
            sweep();
            clean(9);
            return null;
        });
        pause(1200);
        dropped();
    }

    /** Villagers and animals stand around a drill while the ground goes away under them. */
    private void shaft() throws Exception {
        int deep = 8;
        BlockPos pos = lab.offset(20, 0, 20);
        List<Mob> mobs = new ArrayList<>();
        Map<Mob, String> hurt = new HashMap<>();
        onServer(() -> {
            for (BlockPos one : BlockPos.betweenClosed(pos.offset(-3, -deep - 1, -3), pos.offset(3, -1, 3))) {
                set(one, one.getY() == pos.getY() - deep - 1 ? Blocks.BEDROCK.defaultBlockState() : Blocks.STONE.defaultBlockState());
            }
            for (BlockPos one : BlockPos.betweenClosed(pos.offset(-2, 0, -2), pos.offset(2, 2, 2))) { // nobody walks away
                if (Math.max(Math.abs(one.getX() - pos.getX()), Math.abs(one.getZ() - pos.getZ())) == 2) {
                    set(one, Blocks.GLASS.defaultBlockState());
                }
            }
            return null;
        });
        place(Machine.VAULT, 20, 2, 20, 3_000_000);
        place(Machine.CONDUIT, 21, 2, 20, 0);
        place(Machine.CONDUIT, 21, 1, 20, 0);
        BlockPos drill = place(Machine.DRILL, 20, 0, 20, 0);
        place(Machine.CONDUIT, 21, 0, 20, 0);
        onServer(() -> {
            set(pos.above(), Blocks.BARREL.defaultBlockState());
            return null;
        });
        for (int speed : new int[] {19, 22}) { // 5 and 40 blocks per second
            onServer(() -> {
                for (BlockPos one : BlockPos.betweenClosed(pos.offset(-1, -deep, -1), pos.offset(1, -1, 1))) {
                    set(one, Blocks.STONE.defaultBlockState());
                }
                mobs.clear();
                hurt.clear();
                double[][] at = {{19.5, 19.5}, {19.5, 21.5}, {20.5, 21.5}, {20.5, 19.5}};
                String[] ids = {"villager", "villager", "cow", "villager"};
                for (int i = 0; i < ids.length; i++) {
                    Mob mob = put(ids[i], at[i][0], 0, at[i][1]);
                    if (i == 1) {
                        ((Villager) mob).setBaby(true);
                    }
                    mobs.add(mob);
                }
                return null;
            });
            face(23.5, 0, 23.5, 135);
            clickBlock(drill);
            waitFor("the window of the drill", 10, () -> client.player.containerMenu.containerId != 0);
            click(10, 0, "PICKUP"); // 3 x 3
            click(speed, 0, "PICKUP");
            pause(300);
            click(40, 0, "PICKUP");
            close();
            long start = System.nanoTime();
            waitFor("the drill to reach bedrock", 40, () -> {
                onServer(() -> {
                    mobs.forEach(mob -> wound(hurt, mob));
                    return null;
                });
                return onServer(() -> {
                    for (BlockPos one : BlockPos.betweenClosed(pos.offset(-1, -deep, -1), pos.offset(1, -1, 1))) {
                        if (!level().getBlockState(one).isAir()) {
                            return false;
                        }
                    }
                    return true;
                });
            });
            long took = (System.nanoTime() - start) / 1_000_000;
            pause(1500);
            if (onServer(() -> {
                    mobs.forEach(mob -> wound(hurt, mob));
                    return mobs.stream().filter(Mob::isAlive).count();
                }) != mobs.size()) {
                expect(false, "somebody died in the shaft: " + hurt.values());
            }
            note("shaft of " + deep + " blocks in " + took + " ms with a villager on three sides and a cow: now at heights "
                + onServer(() -> mobs.stream().map(mob -> Long.toString(Math.round(mob.getY() - pos.getY()))).toList()) + ", hurt: " + hurt.values());
            expect(onServer(() -> mobs.stream().allMatch(mob -> mob.getY() < pos.getY() - deep + 1)), "everybody around the drill goes down with the ground");
            expect(hurt.values().stream().allMatch(line -> line.endsWith("by fall")), "the beam of a drill hurts who stands in its shaft: " + hurt.values());
            clickBlock(drill);
            waitFor("the window of the drill again", 10, () -> client.player.containerMenu.containerId != 0);
            click(40, 0, "PICKUP");
            close();
            onServer(() -> {
                mobs.forEach(Entity::discard);
                return null;
            });
            pause(800);
        }
        onServer(() -> {
            chest(pos.above()).clearContent();
            for (BlockPos one : BlockPos.betweenClosed(pos.offset(-3, -deep - 1, -3), pos.offset(3, 3, 3))) {
                set(one, one.getY() == pos.getY() - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }
            return null;
        });
        pause(1500);
        dropped();
    }

    /** A Builder Station with a cottage in front of it, which is under way when this returns. */
    private betterminecraft.power.Builder cottage(Scene before) throws Exception {
        floor(-14, -32, 20, 12, Blocks.GRASS_BLOCK);
        face(3.5, 0, 6.5, 180);
        place(Machine.VAULT, 0, 0, 3, 3_000_000);
        BlockPos station = place(Machine.BUILDER, 1, 0, 3, 0);
        onServer(() -> {
            for (int x = 2; x <= 7; x++) {
                set(lab.offset(x, 0, 3), Blocks.BARREL.defaultBlockState());
            }
            for (int x = -SIZE; x <= SIZE; x++) { // the drones take the grass away where the floor of the house comes
                for (int z = -SIZE; z <= SIZE; z++) {
                    set(lab.offset(x, -2, z), Blocks.STONE.defaultBlockState());
                }
            }
            return null;
        });
        clickBlock(station);
        waitFor("the window", 10, () -> client.player.containerMenu.containerId != 0);
        pause(300);
        click(0, 0, "PICKUP");
        pause(600);
        var builder = onServer(() -> betterminecraft.power.Builder.of(level(), device(station)));
        check(builder.plan() != null, "the cottage is chosen");
        click(37, 0, "PICKUP");
        pause(300);
        earn(2_000_000_00);
        click(47, 0, "PICKUP");
        click(45, 0, "PICKUP");
        for (int i = 0; i < 4; i++) {
            click(41, 0, "PICKUP");
        }
        before.play();
        click(44, 0, "PICKUP");
        close();
        return builder;
    }

    /** Those who stand where blocks are missing. On the server. */
    private List<Entity> inTheWay(betterminecraft.power.Builder builder) {
        List<Entity> found = new ArrayList<>();
        var plan = builder.plan();
        AABB box = builder.box();
        for (int x = 0; x < plan.width; x++) {
            for (int y = 0; y < plan.height; y++) {
                for (int z = 0; z < plan.length; z++) {
                    BlockPos pos = BlockPos.containing(box.minX + x, box.minY + y, box.minZ + z);
                    BlockState wanted = plan.get(x, y, z) == null ? null : betterminecraft.blueprint.Materials.clean(plan.get(x, y, z));
                    if (wanted != null && !wanted.isAir() && !betterminecraft.blueprint.Materials.matches(level().getBlockState(pos), wanted)) {
                        found.addAll(level().getEntitiesOfClass(LivingEntity.class, new AABB(pos)));
                    }
                }
            }
        }
        return found;
    }

    /** Whom the test took away, because they stood in the way for too long. */
    private final java.util.Set<Entity> taken = new java.util.HashSet<>();

    /** Some never leave. The drones wait for them, say so, and finish as soon as they are gone. */
    private void finish(betterminecraft.power.Builder builder, long start, int seconds) throws Exception {
        if (System.nanoTime() - start < seconds * 1_000_000_000L || onServer(builder::isDone)) {
            return;
        }
        onServer(() -> {
            List<Entity> there = inTheWay(builder);
            note("after " + seconds + " s: " + builder.status() + ", " + builder.report() + ", in the way: " + there.stream().map(Compat::id).toList());
            expect(!there.isEmpty(), "nobody is in the way, but the house is not finished: " + builder.status());
            taken.addAll(there);
            there.forEach(Entity::discard);
            return null;
        });
        waitFor("the drones to finish without them", 25, () -> {
            onServer(() -> {
                List<Entity> more = inTheWay(builder);
                taken.addAll(more);
                more.forEach(Entity::discard);
                return null;
            });
            return onServer(builder::isDone);
        });
    }

    private void pullDown(betterminecraft.power.Builder builder) throws Exception {
        onServer(() -> {
            AABB box = builder.box();
            for (BlockPos pos : BlockPos.betweenClosed((int) box.minX, (int) box.minY, (int) box.minZ, (int) box.maxX, (int) box.maxY, (int) box.maxZ)) {
                level().setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            for (int x = 2; x <= 7; x++) {
                chest(lab.offset(x, 0, 3)).clearContent();
            }
            sweep();
            clean(SIZE);
            for (int x = -SIZE; x <= SIZE; x++) {
                for (int z = -SIZE; z <= SIZE; z++) {
                    set(lab.offset(x, -2, z), Blocks.AIR.defaultBlockState());
                }
            }
            return null;
        });
        pause(1500);
        dropped();
    }

    /** Monsters beside the drones of a Builder Station. Its work is no work of the player. */
    private void drones() throws Exception {
        become(Career.BUILDER, 1);
        become(Career.MINER, 1);
        List<Mob> mobs = new ArrayList<>();
        long[] work = new long[2];
        long[] money = new long[1];
        var builder = cottage(() -> {
            pause(1500);
            work[0] = onServer(() -> careers().work(player().getUUID(), Career.BUILDER));
            work[1] = onServer(() -> careers().work(player().getUUID(), Career.MINER));
            money[0] = balance();
        });
        onServer(() -> {
            AABB box = builder.box();
            for (EntityType<?> type : types()) {
                String id = name(type);
                if (id.matches("ender_dragon|wither|warden|villager|wandering_trader|iron_golem|snow_golem|zombie_villager") || !(type.create(level(), EntitySpawnReason.COMMAND) instanceof Mob mob)
                        || !(mob instanceof net.minecraft.world.entity.monster.Enemy) && !id.matches("wolf|fox|bee|llama|polar_bear")) {
                    continue;
                }
                int i = mobs.size();
                mob.snapTo(box.minX - 2 + i % 12, box.maxY + 0.5 - i / 12, box.maxZ + 1.5, 0, 0);
                mob.setPersistenceRequired();
                level().addFreshEntity(mob);
                mobs.add(mob);
            }
            return null;
        });
        TreeSet<String> targets = new TreeSet<>();
        int[] shapes = {100};
        long start = System.nanoTime();
        while (System.nanoTime() - start < 100_000_000_000L && !onServer(builder::isDone)) {
            pause(200);
            finish(builder, start, 45);
            onServer(() -> {
                int count = level().getEntitiesOfClass(net.minecraft.world.entity.Display.ItemDisplay.class, builder.box().inflate(16)).size();
                shapes[0] = builder.isDone() ? shapes[0] : Math.min(shapes[0], count);
                for (Mob mob : mobs) {
                    if (mob.isAlive() && mob.getTarget() != null) {
                        targets.add(Compat.id(mob).substring(10) + " -> " + Compat.id(mob.getTarget()).substring(10));
                    }
                }
                return null;
            });
        }
        expect(onServer(builder::isDone), "the drones finish the house among " + mobs.size() + " monsters");
        screenshot("builder-among-monsters");
        onServer(() -> {
            note(mobs.size() + " kinds of monsters beside six builder drones, " + (System.nanoTime() - start) / 1_000_000_000 + " s: targets " + targets + ", at least " + shapes[0]
                + " things shown, " + builder.report() + ", alive " + mobs.stream().filter(Mob::isAlive).count());
            return null;
        });
        expect(targets.stream().noneMatch(line -> line.endsWith("display")), "somebody attacks the drones: " + targets);
        pause(1500);
        expect(onServer(() -> careers().work(player().getUUID(), Career.BUILDER)) == work[0] && onServer(() -> careers().work(player().getUUID(), Career.MINER)) == work[1] && balance() == money[0],
            "a Builder Station does not pay the player, but they got " + (balance() - money[0]));
        pullDown(builder);
    }

    /** Who stands where a house is built. */
    private void site() throws Exception {
        List<Mob> mobs = new ArrayList<>();
        List<String> lost = new ArrayList<>();
        var builder = cottage(() -> { });
        onServer(() -> {
            AABB box = builder.box();
            for (int i = 0; i < 24; i++) {
                Mob mob = make(i % 3 == 0 ? "cow" : i % 3 == 1 ? "villager" : "sheep");
                mob.snapTo(box.minX + 0.5 + i % 6 * (box.maxX - box.minX - 1) / 5, lab.getY(), box.minZ + 0.5 + i / 6 * (box.maxZ - box.minZ - 1) / 3, 0, 0);
                mob.setPersistenceRequired();
                level().addFreshEntity(mob);
                mobs.add(mob);
            }
            return null;
        });
        BlockPos wall = onServer(() -> {
            AABB box = builder.box();
            for (BlockPos pos : BlockPos.betweenClosed((int) box.minX, lab.getY(), (int) box.minZ, (int) box.maxX - 1, lab.getY(), (int) box.maxZ - 1)) {
                BlockState wanted = builder.plan().get(pos.getX() - (int) box.minX, pos.getY() - (int) box.minY, pos.getZ() - (int) box.minZ);
                if (wanted != null && wanted.isCollisionShapeFullBlock(level(), pos)) {
                    return pos.immutable();
                }
            }
            throw new AssertionError("no wall");
        });
        Mob still = onServer(() -> {
            Mob one = put("horse", wall.getX() - lab.getX() + 0.5, 0, wall.getZ() - lab.getZ() + 0.5);
            one.setNoAi(true);
            return one;
        });
        TreeSet<String> said = new TreeSet<>();
        int[] stuck = new int[1];
        TreeSet<String> hurt = new TreeSet<>();
        long start = System.nanoTime();
        while (System.nanoTime() - start < 100_000_000_000L && !onServer(builder::isDone)) {
            pause(150);
            finish(builder, start, 50);
            onServer(() -> {
                said.add(builder.status().replaceAll("[0-9-]+", "n"));
                if (still.isAlive() && !still.isRemoved() && System.nanoTime() - start > 35_000_000_000L) {
                    expect(level().getBlockState(wall).isAir() && still.getHealth() == still.getMaxHealth(), "no wall where a horse stands: " + level().getBlockState(wall) + ", health " + still.getHealth());
                    still.discard();
                }
                stuck[0] = Math.max(stuck[0], (int) mobs.stream().filter(mob -> mob.isAlive() && mob.isInWall()).count());
                mobs.forEach(mob -> {
                    if (mob.getLastDamageSource() != null) {
                        hurt.add(Compat.id(mob).substring(10) + " " + mobs.indexOf(mob) + " " + mob.getLastDamageSource().type().msgId());
                    }
                });
                return null;
            });
        }
        pause(5000);
        onServer(() -> {
            mobs.forEach(mob -> {
                if (!mob.isAlive() && !(taken.contains(mob) && mob.getHealth() > 0)) {
                    lost.add(Compat.id(mob).substring(10) + " by " + (mob.getLastDamageSource() == null ? "?" : mob.getLastDamageSource().type().msgId()));
                }
            });
            note("24 villagers, cows and sheep where a house is built: at most " + stuck[0] + " stuck in a wall at once, hurt " + hurt + ", dead " + lost + ", taken away by the test " + mobs.stream().filter(taken::contains).count() + ", done " + builder.isDone() + " after "
                + (System.nanoTime() - start) / 1_000_000_000 + " s, " + builder.report() + ", it said " + said);
            return null;
        });
        expect(said.contains("Somebody stands in the way") && !said.contains("Waiting for material"), "the station says why it waits: " + said);
        expect(onServer(builder::isDone), "the house is finished when nobody stands there any more");
        expect(lost.isEmpty() && hurt.stream().noneMatch(line -> line.endsWith("inWall")), "drones wall in who stands there: hurt " + hurt + ", dead " + lost);
        onServer(() -> {
            compare(builder);
            return null;
        });
        pullDown(builder);
    }

    /** What an Auto Farm harvests is not the work of the farmer, and a farm for monsters pays less until nobody was killed there for ten minutes. */
    private void farms() throws Exception {
        become(Career.FARMER, 1);
        pause(1200);
        long work = onServer(() -> careers().work(player().getUUID(), Career.FARMER));
        long money = balance();
        BlockPos farm = place(Machine.FARM, 0, 0, -10, 0);
        place(Machine.LARGE_BATTERY, 0, 1, -10, 1_000_000);
        face(5.5, 0, -4.5, 135);
        onServer(() -> {
            BlockState wet = Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7);
            Block[] crops = {Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS};
            for (int i = 0; i < 24; i++) {
                BlockPos at = farm.offset(-3 + i % 6, 0, 1 + i / 6);
                set(at.below(), wet);
                var crop = (net.minecraft.world.level.block.CropBlock) crops[i % 4];
                set(at, crop.getStateForAge(crop.getMaxAge()));
            }
            return null;
        });
        waitFor("the harvest of 24 plants", 30, () -> device(farm).out.getOrDefault("wheat", 0) >= 6 && device(farm).out.getOrDefault("beetroot", 0) >= 6);
        openMachine(farm);
        pause(300);
        close();
        pause(1000);
        note("an Auto Farm harvested " + device(farm).out + " and paid the farmer " + (balance() - money));
        expect(balance() == money && onServer(() -> careers().work(player().getUUID(), Career.FARMER)) == work, "an Auto Farm does not pay a farmer");
        onServer(() -> {
            clean(16);
            return null;
        });
        pause(1200);
        dropped();

        become(Career.HUNTER, 1);
        long full = 8_00;
        List<Long> pays = onServer(() -> {
            List<Long> list = new ArrayList<>();
            for (int i = 0; i < 45; i++) {
                list.add(kill("zombie", 0));
            }
            return list;
        });
        note("45 zombies at one place: " + pays);
        int less = 0;
        for (long pay : pays) {
            less += pay < full ? 1 : 0;
        }
        expect(less == 5, "after 40 at one place the pay falls, " + pays);
        sprint(6000);
        long soon = onServer(() -> kill("zombie", 0));
        sprint(11_900);
        long almost = onServer(() -> kill("zombie", 0));
        sprint(12_100);
        long fresh = onServer(() -> kill("zombie", 0));
        note("the same place after 5 minutes " + soon + ", then after 9:55 " + almost + ", then after 10:05 " + fresh);
        expect(soon < full && almost < full && fresh >= full, "a farm is fresh after ten minutes without a kill, but not before");
        List<Long> two = onServer(() -> {
            List<Long> list = new ArrayList<>();
            for (int i = 0; i < 120; i++) {
                list.add(kill("zombie", i % 2 * 26));
            }
            return list;
        });
        note("120 zombies by turns at two places 26 blocks apart: " + two.stream().filter(pay -> pay >= full).count() + " paid in full");
        onServer(() -> {
            sweep();
            return null;
        });

        // Slimes and what comes out of them
        long before = onServer(this::money);
        onServer(() -> {
            net.minecraft.world.entity.monster.cubemob.Slime slime = put("slime", -26.5, 0, -26.5);
            slime.setSize(4, true);
            return null;
        });
        int killed = 0;
        for (int i = 0; i < 6; i++) {
            killed += onServer(() -> {
                var list = level().getEntitiesOfClass(net.minecraft.world.entity.monster.cubemob.Slime.class, new AABB(lab).inflate(40)).stream().filter(LivingEntity::isAlive).toList();
                list.forEach(one -> one.hurtServer(level(), level().damageSources().playerAttack(player()), 1000));
                return list.size();
            });
            pause(1500);
        }
        note("a large slime and its " + (killed - 1) + " parts pay " + (onServer(this::money) - before) + " cents");
    }

    /** What the player gets for one of these, killed at once. On the server. */
    private long kill(String id, double x) throws Exception {
        Mob mob = put(id, x, 0, 0.5);
        long pay = paid(() -> mob.hurtServer(level(), level().damageSources().playerAttack(player()), 1000));
        mob.discard();
        return pay;
    }

    /** Lets this much time of the game pass, as fast as the computer can. */
    private void sprint(int ticks) throws Exception {
        long now = onServer(() -> Compat.now(server()));
        console("tick sprint " + ticks);
        waitFor(ticks + " ticks", 120, () -> onServer(() -> Compat.now(server())) >= now + ticks);
        pause(300);
    }

    /** Stolen goods that a hopper takes out of the barrel, and a camp that nobody is near. */
    private void hopper() throws Exception {
        face(-25.5, 0, -25.5, 0);
        pause(500);
        clear();
        Mission heist = begin(Mission.Kind.HEIST, 1, "clock", 0, 0);
        waitForStep(heist, 1);
        BlockPos barrel = barrel(heist);
        onServer(() -> {
            JobCheats.enemies(player(), heist).forEach(enemy -> enemy.hurtServer(level(), level().damageSources().generic(), 10_000));
            return null;
        });

        // Far away for a while
        BlockPos platform = lab;
        goTo(lab.getX() + 1500, lab.getZ() + 1500);
        waitFor("the camp to be unloaded", 60, () -> onServer(() -> !level().isPositionEntityTicking(barrel)));
        pause(4000);
        visit(onServer(this::level), platform.getX() - 24.5, platform.getY(), platform.getZ() - 24.5);
        waitFor("the camp to be loaded", 30, () -> onServer(() -> level().isPositionEntityTicking(barrel)));
        expect(hasMission() && JobCheats.step(heist) == 1 && onServer(() -> chest(barrel).countItem(Items.CLOCK)) == 1, "the goods are still in the barrel after the camp was unloaded");

        onServer(() -> {
            set(barrel.below(2), Blocks.CHEST.defaultBlockState());
            set(barrel.below(), Blocks.HOPPER.defaultBlockState());
            return null;
        });
        waitFor("the hopper", 10, () -> onServer(() -> chest(barrel.below(2)).countItem(Items.CLOCK) == 1));
        pause(1500);
        expect(hasMission() && JobCheats.step(heist) == 1, "goods in a chest under the barrel are not yet stolen");
        onServer(() -> {
            JobCheats.enemies(player(), heist).forEach(enemy -> enemy.hurtServer(level(), level().damageSources().generic(), 10_000));
            return null;
        });
        face(12.5, 0, 12.5, 0);
        move(barrel.below(2), true);
        pause(1500);
        expect(JobCheats.step(heist) == 2, "goods from a chest count");
        onServer(() -> {
            JobCheats.enemies(player(), heist).forEach(enemy -> enemy.hurtServer(level(), level().damageSources().generic(), 10_000));
            return null;
        });
        int done = finished();
        BlockPos home = lab.offset(-26, 0, -28);
        onServer(() -> {
            set(home, Blocks.HOPPER.defaultBlockState());
            return null;
        });
        move(home, false);
        face(-25.5, 0, -25.5, 0);
        pause(2500);
        expect(hasMission() && finished() == done, "goods in a hopper are not brought back");
        move(home, true);
        pause(1500);
        expect(!hasMission() && finished() == done + 1, "the heist ends when they are taken out of the hopper");
        expect(onServer(() -> Compat.inventory(player()).countItem(Items.CLOCK) + chest(home).countItem(Items.CLOCK) + chest(barrel.below(2)).countItem(Items.CLOCK)) == 0, "the goods are given back once and for all");
        note("heist with a hopper under the barrel: done once, nothing of the goods is left");
        onServer(() -> {
            for (BlockPos pos : new BlockPos[] {home, barrel, barrel.below(), barrel.below(2)}) {
                set(pos, pos.getY() == lab.getY() - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }
            sweep();
            return null;
        });
        clear();

        // A parcel is nothing that could lie in a hopper
        String empty = onServer(this::belongings);
        Mission parcel = begin(Mission.Kind.DELIVERY, 1, "", 0, 0);
        pause(1500);
        String now = onServer(this::belongings);
        note("what the player has before a delivery: " + empty + ", with the parcel: " + now + ", things on the ground: "
            + onServer(() -> level().getEntitiesOfClass(ItemEntity.class, new AABB(lab).inflate(60)).size()));
        expect(hasMission() && now.equals(empty), "the parcel is no item");
        expect(parcel != null, "parcel");
    }

    private String belongings() {
        TreeMap<String, Integer> all = new TreeMap<>();
        for (Container container : new Container[] {Compat.inventory(player()), ExtraSlots.of(player())}) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                if (!container.getItem(i).isEmpty()) {
                    all.merge(Compat.id(container.getItem(i).getItem()), container.getItem(i).getCount(), Integer::sum);
                }
            }
        }
        return all.toString();
    }

    /** Moves the stolen goods between the player and a chest. */
    private void move(BlockPos pos, boolean toPlayer) throws Exception {
        onServer(() -> {
            Container from = toPlayer ? chest(pos) : Compat.inventory(player());
            Container to = toPlayer ? Compat.inventory(player()) : chest(pos);
            for (int i = 0; i < from.getContainerSize(); i++) {
                if (from.getItem(i).is(Items.CLOCK)) {
                    to.setItem(4, from.getItem(i).copy());
                    from.setItem(i, ItemStack.EMPTY);
                    return null;
                }
            }
            throw new AssertionError("no goods in " + (toPlayer ? "the chest" : "the pockets"));
        });
    }
}
