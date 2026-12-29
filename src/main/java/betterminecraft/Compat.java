package betterminecraft;

import com.mojang.brigadier.arguments.ArgumentType;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Prediction;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

/**
 * Everything that is likely to change with the next Minecraft version, next to the mixins and {@code clicked} in the menus.
 */
public final class Compat {
    private Compat() {
    }

    // --- text

    /** Upright text; Minecraft would otherwise show item names and lore in italics. */
    public static Component text(String text, ChatFormatting... style) {
        return Component.literal(text).withStyle(s -> s.withItalic(false)).withStyle(style);
    }

    /** Several pieces in a row, each keeping its own style. */
    public static Component join(Component... parts) {
        MutableComponent result = Component.empty();
        for (Component part : parts) {
            result.append(part);
        }
        return result;
    }

    public static void reply(CommandSourceStack source, Component message) {
        source.sendSuccess(() -> message, false);
    }

    /** A command argument that takes the rest of the line. The game refuses Brigadier's own type since 26.4. */
    public static ArgumentType<String> restOfLine() {
        return StringArgument.greedyString();
    }

    // --- items

    public static Iterable<Item> items() {
        return BuiltInRegistries.ITEM;
    }

    public static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    /** Gives a menu icon its tooltip. A null name keeps the item's own, translated name. */
    public static ItemStack icon(ItemStack stack, Component name, List<Component> lore) {
        if (name != null) {
            stack.set(DataComponents.CUSTOM_NAME, name);
        }
        stack.set(DataComponents.LORE, new ItemLore(lore));
        return stack;
    }

    /** Shows nothing at all beside the mouse, not even an empty box. */
    public static ItemStack withoutTooltip(ItemStack stack) {
        stack.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(TooltipDisplay.DEFAULT.splitLines(), true, TooltipDisplay.DEFAULT.hiddenComponents()));
        return stack;
    }

    /** The lines under the name of an item. */
    public static List<Component> lore(ItemStack stack) {
        return stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines();
    }

    /** An item that looks like one of our models. Only for display. */
    public static ItemStack model(Item any, String name) {
        ItemStack stack = new ItemStack(any);
        stack.set(DataComponents.ITEM_MODEL, modId(name));
        return stack;
    }

    /**
     * Names of everything that makes this stack different from a freshly crafted one, without namespaces.
     */
    public static Set<String> extraData(ItemStack stack) {
        Set<String> keys = new HashSet<>();
        // Used only to look at every type: nothing is forgotten, and the patch itself is immutable.
        stack.getComponentsPatch().forget(type -> {
            keys.add(String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type)).replace("minecraft:", ""));
            return false;
        });
        return keys;
    }

    private static final String MARK = "better_minecraft_mod";

    /** The text stored by {@link #markSuperTool}, or an empty string. */
    public static String mark(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getStringOr(MARK, "");
    }

    /** The same thing with the shine of enchantments, to show that it is chosen. */
    public static ItemStack glowing(ItemStack stack) {
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return stack;
    }

    public static void markSuperTool(ItemStack stack, String mark, String texture, int durability) {
        CompoundTag tag = new CompoundTag();
        tag.putString(MARK, mark);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.MAX_DAMAGE, durability);
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false); // its purple would hide the colors
        stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("bmm", texture));
    }

    /** Worlds from older versions contain tools that were marked in the way of that version. */
    public static boolean isMarkOutdated(ItemStack stack, int durability) {
        return stack.getMaxDamage() != durability || !"bmm".equals(stack.get(DataComponents.ITEM_MODEL).getNamespace());
    }

    /** Stores a short text in an item that has no other data of ours. */
    public static void setMark(ItemStack stack, String mark) {
        CompoundTag tag = new CompoundTag();
        tag.putString(MARK, mark);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    // --- registration

    public static Block.Properties blockProperties(String name, boolean thin, boolean lamp) {
        Block.Properties properties = Block.Properties.of().pushReaction(net.minecraft.world.level.material.PushReaction.IMMOVEABLE);
        properties.strength(2, 6);
        if (thin) {
            properties.noOcclusion();
        }
        if (lamp) {
            properties.lightLevel(state -> state.getValue(betterminecraft.power.PowerBlock.LIT) ? 15 : 0);
        }
        properties.setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BLOCK, modId(name)));
        return properties;
    }

    public static Block.Properties furnitureProperties(String name) {
        Block.Properties properties = Block.Properties.of().strength(2, 3).noOcclusion().sound(net.minecraft.world.level.block.sounds.BlockSoundSets.WOOD);
        properties.setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BLOCK, modId(name)));
        return properties;
    }

    public static <T extends net.minecraft.world.level.block.entity.BlockEntity> net.minecraft.world.level.block.entity.BlockEntityType<T> registerBlockEntity(
            String name, net.minecraft.world.level.block.entity.BlockEntityType.BlockEntitySupplier<T> maker, Block... blocks) {
        return net.minecraft.core.Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, modId(name),
            new net.minecraft.world.level.block.entity.BlockEntityType<>(maker, Set.of(blocks)));
    }

    public static Item.Properties itemProperties(String name, boolean block) {
        Item.Properties properties = new Item.Properties();
        properties.setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM, modId(name)));
        if (block) {
            properties.useBlockDescriptionPrefix();
        }
        return properties;
    }

    public static Identifier modId(String name) {
        return Identifier.fromNamespaceAndPath("bmm", name);
    }

    public static void register(String name, Block block) {
        net.minecraft.core.Registry.register(BuiltInRegistries.BLOCK, modId(name), block);
    }

    public static void register(String name, Item item) {
        net.minecraft.core.Registry.register(BuiltInRegistries.ITEM, modId(name), item);
    }

    // --- blocks

    public static String id(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).toString();
    }

    public static boolean hasBlockEntity(BlockState state) {
        return state.hasBlockEntity();
    }

    // --- players

    public static Level level(ServerPlayer player) {
        return player.level();
    }

    public static boolean isSneaking(Player player) {
        return player.isShiftKeyDown();
    }

    public static Inventory inventory(Player player) {
        return player.getInventory();
    }

    /** Puts a stack into the inventory and drops whatever does not fit. */
    public static void give(Player player, ItemStack stack) {
        inventory(player).placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
    }

    /** Undoes whatever the client assumed a click on a menu icon would do. */
    public static void resync(AbstractContainerMenu menu, Player player) {
        menu.sendAllDataToRemote();
    }

    /** Opens another window in response to a click. */
    public static void openAfterClick(MinecraftServer server, Runnable open) {
        // After handling a click, the game still changes the window that is open by then. That must not be the new one.
        server.schedule(new net.minecraft.server.TickTask(server.getTickCount(), open));
    }

    public static void playSound(ServerPlayer player, SoundEvent sound, float pitch) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 0.4F, pitch);
    }

    public static void dropExperience(ServerLevel level, Vec3 pos, int points) {
        net.minecraft.world.entity.ExperienceOrb.award(level, pos, points);
    }

    public static void tell(ServerPlayer player, Component message) {
        player.sendSystemMessage(message);
    }

    /** A line above the hotbar that goes away by itself. */
    public static void hint(ServerPlayer player, Component message) {
        player.sendOverlayMessage(message);
    }

    public static boolean isRightHanded(Player player) {
        return player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
    }

    public static void cooldown(Player player, ItemStack stack, int ticks) {
        player.getCooldowns().addCooldown(stack, ticks);
    }

    /** What a block drops when it is broken by hand. */
    public static List<ItemStack> drops(BlockState state, ServerLevel level, BlockPos pos) {
        return Block.getDrops(state, level, pos, null, null, ItemStack.EMPTY);
    }

    // --- fighting

    public static String id(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    /** @param by the player who did it, or null for a machine */
    public static void shock(ServerLevel level, LivingEntity target, Player by, float damage) {
        target.hurtServer(level, by == null ? level.damageSources().lightningBolt() : level.damageSources().playerAttack(by), damage);
    }

    /** Too slow to move and too weak to hit, for five seconds. */
    private static List<MobEffectInstance> stunEffects() {
        return Arrays.asList(new MobEffectInstance(MobEffects.SLOWNESS, 100, 9), new MobEffectInstance(MobEffects.WEAKNESS, 100, 9));
    }

    public static void stun(LivingEntity target) {
        for (MobEffectInstance effect : stunEffects()) {
            target.addEffect(effect);
        }
    }

    /** Arrows of the game itself with an effect of our own, so every bow and dispenser can shoot them. */
    public static ItemStack electricArrows(int count) {
        ItemStack stack = new ItemStack(Items.TIPPED_ARROW, count);
        stack.set(DataComponents.POTION_CONTENTS, new net.minecraft.world.item.alchemy.PotionContents(
            java.util.Optional.empty(), java.util.Optional.of(0x53FC18), stunEffects(), java.util.Optional.empty()));
        stack.set(DataComponents.POTION_DURATION_SCALE, 1F); // arrows last an eighth as long otherwise
        return icon(stack, text("Electric Arrow", ChatFormatting.GREEN), java.util.Collections.singletonList(
            text("Stuns what it hits for five seconds", ChatFormatting.GRAY)));
    }

    private static MobEffectInstance quietly(MobEffectInstance effect) {
        return new MobEffectInstance(effect.getEffect(), effect.getDuration(), effect.getAmplifier(), false, false);
    }

    /** Lets a monster shine through walls until the radar sees it again. */
    public static void glow(LivingEntity target) {
        target.addEffect(quietly(new MobEffectInstance(MobEffects.GLOWING, 40, 0)));
    }

    /** Running and jumping in the power suit, for a little more than a second. */
    public static void boost(LivingEntity target) {
        target.addEffect(quietly(new MobEffectInstance(MobEffects.SPEED, 30, 1)));
        target.addEffect(quietly(new MobEffectInstance(MobEffects.JUMP_BOOST, 30, 1)));
    }

    /** Digging faster, until a little after the next look. */
    public static void haste(LivingEntity target, int more) {
        target.addEffect(new MobEffectInstance(MobEffects.HASTE, 30, more, true, false, false));
    }

    public static void luck(LivingEntity target, int more) {
        target.addEffect(new MobEffectInstance(MobEffects.LUCK, 30, more, true, false, false));
    }

    /** @param blocks how much further than usual the player can build */
    public static void reach(Player player, int blocks) {
        modify(player, net.minecraft.world.entity.ai.attributes.Attributes.BLOCK_INTERACTION_RANGE, "builder", blocks,
            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
    }

    /** @param share how much faster than usual the player runs */
    public static void run(Player player, double share) {
        modify(player, net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, "explorer", share,
            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    private static void modify(Player player, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> what, String name,
            double amount, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation how) {
        net.minecraft.world.entity.ai.attributes.AttributeInstance attribute = player.getAttribute(what);
        net.minecraft.world.entity.ai.attributes.AttributeModifier now = attribute.getModifier(modId(name));
        if (amount == 0 && now != null) {
            attribute.removeModifier(modId(name));
        } else if (amount != 0 && (now == null || now.amount() != amount)) {
            attribute.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(modId(name), amount, how));
        }
    }

    /** Drops what a monster leaves behind once more. */
    public static void dropAgain(LivingEntity victim, ServerLevel level, net.minecraft.world.damagesource.DamageSource source) {
        victim.getLootTable().ifPresent(table -> victim.dropFromLootTable(level, source, true, table));
    }

    /** For ten seconds nothing hurts, not even lava. */
    public static void protect(LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 4));
        target.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200, 0));
    }

    /** Brings somebody down safely. */
    public static void glide(LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 400, 0));
    }

    public static net.minecraft.world.entity.player.Abilities abilities(Player player) {
        return player.getAbilities();
    }

    /** Makes a creature that is not in the world yet, with nothing the game would add by chance, or null if it does not exist. */
    public static net.minecraft.world.entity.Mob mob(ServerLevel level, String id) {
        if (!isEntity(id)) {
            return null;
        }
        Entity entity = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(id)).create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        return entity instanceof net.minecraft.world.entity.Mob ? (net.minecraft.world.entity.Mob) entity : null;
    }

    /** Makes an entity that is not in the world yet. */
    public static Entity create(ServerLevel level, String id) {
        return BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(id)).create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
    }

    /** Sets one of the attributes of a creature, such as its health. Nothing happens if it does not have that one. */
    public static void attribute(LivingEntity entity, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> what, double value) {
        net.minecraft.world.entity.ai.attributes.AttributeInstance attribute = entity.getAttribute(what);
        if (attribute != null) {
            attribute.setBaseValue(value);
        }
    }

    /** Somebody who is loaded now, in any dimension, or null. */
    public static Entity find(MinecraftServer server, java.util.UUID id) {
        return server.overworld().getEntityInAnyDimension(id);
    }

    /** Gives a creature something that it never drops. */
    public static void equip(net.minecraft.world.entity.Mob mob, net.minecraft.world.entity.EquipmentSlot slot, String item) {
        mob.setItemSlot(slot, new ItemStack(item(item)));
        mob.setDropChance(slot, 0);
    }

    /** A chest that fills itself when it is opened. */
    public static void treasure(ServerLevel level, BlockPos pos, String table) {
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
        if (level.getBlockEntity(pos) instanceof net.minecraft.world.RandomizableContainer) {
            ((net.minecraft.world.RandomizableContainer) level.getBlockEntity(pos)).setLootTable(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.LOOT_TABLE, Identifier.withDefaultNamespace("chests/" + table)), level.getRandom().nextLong());
        }
    }

    /** The first free place above the ground, not counting leaves. */
    public static int ground(ServerLevel level, int x, int z) {
        return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    /** Whether this place is most likely land. Works where nobody has been yet. */
    public static boolean isLand(ServerLevel level, int x, int z) {
        String biome = level.getUncachedBiome(x >> 2, 16, z >> 2).unwrapKey().map(key -> key.identifier().getPath()).orElse("");
        if (biome.contains("ocean") || biome.contains("river") || biome.contains("beach") || biome.contains("shore") || biome.contains("swamp")) {
            return false;
        }
        // Bays and lakes belong to the biome beside them, so the height of the ground counts too
        net.minecraft.world.level.chunk.ChunkGenerator generator = level.getChunkSource().getGenerator();
        for (int[] side : new int[][] {{0, 0}, {10, 0}, {-10, 0}, {0, 10}, {0, -10}}) {
            if (generator.getFirstFreeHeight(x + side[0], z + side[1], net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG,
                    level, level.getChunkSource().randomState()) <= generator.getSeaLevel()) {
                return false;
            }
        }
        return true;
    }

    /** Whether this is ground that nobody has built. */
    public static boolean isWild(BlockState state) {
        return state.is(net.minecraft.tags.BlockTags.DIRT) || state.is(net.minecraft.tags.BlockTags.SAND)
            || state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) || state.is(net.minecraft.tags.BlockTags.TERRACOTTA)
            || id(state.getBlock()).matches("minecraft:(grass_block|podzol|mycelium|gravel|snow_block|sandstone|moss_block)");
    }

    /** The nearest village, or null if there is none close by. */
    public static BlockPos village(ServerLevel level, BlockPos from) {
        return level.findNearestMapStructure(net.minecraft.tags.StructureTags.VILLAGE, from, 2, false);
    }

    /** Fire and smoke that can be seen from far away. */
    public static void flames(ServerLevel level, double x, double y, double z) {
        level.sendParticles(ParticleTypes.FLAME, true, true, x, y, z, 12, 0.25, 0.1, 0.25, 0.02);
        level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, true, x, y, z, 1, 0.1, 0.1, 0.1, 0.01);
    }

    public static void puff(ServerLevel level, Entity entity) {
        level.sendParticles(ParticleTypes.POOF, entity.getX(), entity.getY() + 1, entity.getZ(), 15, 0.3, 0.6, 0.3, 0.02);
    }

    /** Takes an entity out of the world without drops. */
    public static void vanish(Entity entity) {
        entity.discard();
    }

    public static void explode(ServerLevel level, Vec3 at, float power) {
        level.explode(null, at.x, at.y, at.z, power, true, Level.ExplosionInteraction.BLOCK);
    }

    /** Lightning that can be seen and heard, but does no harm. */
    public static void lightning(ServerLevel level, Vec3 at) {
        net.minecraft.world.entity.LightningBolt bolt = new net.minecraft.world.entity.LightningBolt(lightningType(), level);
        bolt.setPos(at.x, at.y, at.z);
        bolt.setVisualOnly(true);
        level.addFreshEntity(bolt);
    }

    /** By name, because the list of entity types moved to another class in 26.2. */
    @SuppressWarnings("unchecked")
    private static net.minecraft.world.entity.EntityType<net.minecraft.world.entity.LightningBolt> lightningType() {
        for (net.minecraft.world.entity.EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (BuiltInRegistries.ENTITY_TYPE.getKey(type).toString().equals("minecraft:lightning_bolt")) {
                return (net.minecraft.world.entity.EntityType<net.minecraft.world.entity.LightningBolt>) type;
            }
        }
        throw new IllegalStateException("There is no lightning");
    }

    /** A line of sparks. */
    public static void sparks(ServerLevel level, Vec3 from, Vec3 to) {
        int count = (int) Math.ceil(from.distanceTo(to) * 3);
        for (int i = 1; i <= count; i++) {
            Vec3 at = from.add(to.subtract(from).scale(i / (double) count));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
    }

    /** A line of sparks that bursts at its end. */
    public static void beam(ServerLevel level, Vec3 from, Vec3 to) {
        sparks(level, from, to);
        level.sendParticles(ParticleTypes.END_ROD, true, true, to.x, to.y, to.z, 12, 0, 0, 0, 0.12);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, true, to.x, to.y, to.z, 16, 0.2, 0.2, 0.2, 0.3);
    }

    /** Throws somebody back, unless they are too heavy. */
    public static void push(LivingEntity target, Vec3 direction, double strength) {
        double left = strength * (1 - target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE));
        target.setDeltaMovement(target.getDeltaMovement().add(direction.x * left, 0.2 * left, direction.z * left));
    }

    /** Height of the player's feet. */
    public static double feet(Player player) {
        return player.getY();
    }

    public static void teleport(ServerPlayer player, ServerLevel level, double x, double y, double z) {
        player.teleportTo(level, x, y, z, java.util.Collections.emptySet(), player.getYRot(), player.getXRot(), true);
    }

    // --- statistics

    /** One of the general statistics, such as "jump". Distances are in centimeters. */
    public static long statistic(ServerPlayer player, String name) {
        return player.getStats().getValue(Stats.CUSTOM, BuiltInRegistries.CUSTOM_STAT.getValue(Identifier.withDefaultNamespace(name)));
    }

    public static long mined(ServerPlayer player, String block) {
        return player.getStats().getValue(Stats.BLOCK_MINED, BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(block)));
    }

    /** How often an item was used, which includes blocks that were placed. */
    public static long used(ServerPlayer player, String item) {
        return player.getStats().getValue(Stats.ITEM_USED, BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(item)));
    }

    /** Null if the game does not have the item. */
    public static Item item(String name) {
        return isItem(name) ? BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(name)) : null;
    }

    public static boolean isItem(String name) {
        Identifier id = Identifier.tryParse("minecraft:" + name); // null for text that cannot be an id
        return id != null && BuiltInRegistries.ITEM.containsKey(id);
    }

    public static Block block(String name) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(name));
    }

    public static boolean isBlock(String name) {
        return BuiltInRegistries.BLOCK.containsKey(Identifier.withDefaultNamespace(name));
    }

    public static boolean isEntity(String name) {
        return BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.withDefaultNamespace(name));
    }

    // --- places

    public static String biome(ServerPlayer player) {
        return level(player).getBiome(player.blockPosition()).unwrapKey().map(key -> key.identifier().toString()).orElse("");
    }

    /** The structure around the player, such as "village_plains@12,-40" with its place, or null. */
    public static String structure(ServerPlayer player) {
        net.minecraft.world.level.levelgen.structure.StructureStart start = ((ServerLevel) level(player)).structureManager()
            .getStructureWithPieceAt(player.blockPosition(), structure -> true);
        if (start == null) {
            return null;
        }
        net.minecraft.core.BlockPos corner = start.getChunkPos().getWorldPosition();
        String found = level(player).registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getKey(start.getStructure()).getPath();
        return found + "@" + corner.getX() + "," + corner.getZ();
    }

    public static boolean isInsideBorder(ServerLevel level, int x, int z) {
        return level.getWorldBorder().isWithinBounds(new BlockPos(x, 64, z));
    }

    /** Zombie horses, camel husks and sulfur cubes appear like monsters, but they are animals. */
    public static boolean isMonster(Entity entity) {
        return entity instanceof net.minecraft.world.entity.monster.Enemy;
    }

    /** With wings, the power suit, a drone or a helicopter. */
    public static boolean isFlying(ServerPlayer player) {
        return abilities(player).flying || player.isFallFlying()
            || player.getVehicle() instanceof betterminecraft.vehicle.Helicopter helicopter && !helicopter.canLeave();
    }

    public static boolean hasAge(BlockState state) {
        return state.getProperties().stream().anyMatch(property -> property.getName().equals("age"));
    }

    /** Whether a plant is fully grown. Plants without an age, such as saplings, never are. */
    public static boolean isRipe(BlockState state) {
        for (net.minecraft.world.level.block.state.properties.Property<?> property : state.getProperties()) {
            if (property.getName().equals("age") && property instanceof net.minecraft.world.level.block.state.properties.IntegerProperty) {
                net.minecraft.world.level.block.state.properties.IntegerProperty age = (net.minecraft.world.level.block.state.properties.IntegerProperty) property;
                return state.getValue(age).equals(java.util.Collections.max(age.getPossibleValues()));
            }
        }
        return false;
    }

    // --- world

    /** The name of a dimension, such as "minecraft:the_nether". */
    public static String dimension(Level level) {
        return level.dimension().identifier().toString();
    }

    public static boolean isDay(Level level) {
        return level.isBrightOutside();
    }

    public static Vec3 center(BlockPos pos) {
        return new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    /** Ticks since the world was created. Unlike the time of day, commands and sleeping do not change it. */
    public static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    public static Path worldFolder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT);
    }
}
