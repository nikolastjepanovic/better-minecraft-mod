package betterminecraft;

import com.mojang.brigadier.arguments.ArgumentType;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
//? if <1.19.4 {
/*import net.minecraft.world.damagesource.DamageSource;
*///?}
//? if >=1.16 {
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.storage.LevelResource;
//?} else {
/*import net.minecraft.world.level.dimension.DimensionType;
*///?}
//? if <1.19 {
/*import net.minecraft.network.chat.TextComponent;
*///?}
//? if >=1.19.3 {
import net.minecraft.core.registries.BuiltInRegistries;
//?} else {
/*import net.minecraft.core.Registry;
*///?}
//? if >=1.20.5 {
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
//?} else {
/*import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
*///?}
//? if >=1.21.11 {
import net.minecraft.resources.Identifier;
//?} elif >=1.21.2 {
/*import net.minecraft.resources.ResourceLocation;
*///?} elif >=1.20.5 {
/*import net.minecraft.world.item.component.CustomModelData;
*///?}
//? if >=26.3 {
import net.minecraft.util.Prediction;
//?}
//? if >=26.4 {
import net.minecraft.commands.arguments.StringArgument;
//?} else {
/*import com.mojang.brigadier.arguments.StringArgumentType;
*///?}

/**
 * The only class, next to the mixins and {@code clicked} in the menus, that differs between Minecraft versions.
 * The {@code //?} comments are switched by Stonecutter, see CONTRIBUTING.md.
 */
public final class Compat {
    private Compat() {
    }

    // --- text

    /** Upright text; Minecraft would otherwise show item names and lore in italics. */
    public static Component text(String text, ChatFormatting... style) {
        //? if >=1.19 {
        return Component.literal(text).withStyle(s -> s.withItalic(false)).withStyle(style);
        //?} elif >=1.16 {
        /*return new TextComponent(text).withStyle(s -> s.withItalic(false)).withStyle(style);
        *///?} else {
        /*Component component = new TextComponent(text).withStyle(style);
        component.getStyle().setItalic(false);
        return component;
        *///?}
    }

    /** Several pieces in a row, each keeping its own style. */
    public static Component join(Component... parts) {
        //? if >=1.19 {
        MutableComponent result = Component.empty();
        //?} elif >=1.16 {
        /*MutableComponent result = new TextComponent("");
        *///?} else {
        /*Component result = new TextComponent("");
        *///?}
        for (Component part : parts) {
            result.append(part);
        }
        return result;
    }

    public static void reply(CommandSourceStack source, Component message) {
        //? if >=1.20 {
        source.sendSuccess(() -> message, false);
        //?} else {
        /*source.sendSuccess(message, false);
        *///?}
    }

    /** A command argument that takes the rest of the line. The game refuses Brigadier's own type since 26.4. */
    public static ArgumentType<String> restOfLine() {
        //? if >=26.4 {
        return StringArgument.greedyString();
        //?} else {
        /*return StringArgumentType.greedyString();
        *///?}
    }

    // --- items

    public static Iterable<Item> items() {
        //? if >=1.19.3 {
        return BuiltInRegistries.ITEM;
        //?} else {
        /*return Registry.ITEM;
        *///?}
    }

    public static String id(Item item) {
        //? if >=1.19.3 {
        return BuiltInRegistries.ITEM.getKey(item).toString();
        //?} else {
        /*return Registry.ITEM.getKey(item).toString();
        *///?}
    }

    /** Gives a menu icon its tooltip. A null name keeps the item's own, translated name. */
    public static ItemStack icon(ItemStack stack, Component name, List<Component> lore) {
        //? if >=1.20.5 {
        if (name != null) {
            stack.set(DataComponents.CUSTOM_NAME, name);
        }
        stack.set(DataComponents.LORE, new ItemLore(lore));
        //?} else {
        /*if (name != null) {
            stack.setHoverName(name);
        }
        ListTag lines = new ListTag();
        for (Component line : lore) {
            String json = Component.Serializer.toJson(line);
            //? if >=1.15 {
            lines.add(StringTag.valueOf(json));
            //?} else {
            /^lines.add(new StringTag(json));
            ^///?}
        }
        stack.getOrCreateTagElement("display").put("Lore", lines);
        *///?}
        return stack;
    }

    /**
     * Names of everything that makes this stack different from a freshly crafted one, without namespaces.
     * These are NBT keys before 1.20.5 and data components since.
     */
    public static Set<String> extraData(ItemStack stack) {
        Set<String> keys = new HashSet<>();
        //? if >=1.20.5 {
        // Used only to look at every type: nothing is forgotten, and the patch itself is immutable.
        stack.getComponentsPatch().forget(type -> {
            keys.add(String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type)).replace("minecraft:", ""));
            return false;
        });
        //?} else {
        /*if (stack.getTag() != null) {
            keys.addAll(stack.getTag().getAllKeys());
        }
        *///?}
        return keys;
    }

    private static final String MARK = "better_minecraft_mod";

    /** The text stored by {@link #markSuperTool}, or an empty string. */
    public static String mark(ItemStack stack) {
        //? if >=1.21.5 {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getStringOr(MARK, "");
        //?} elif >=1.20.5 {
        /*CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getString(MARK);
        *///?} else {
        /*return stack.getTag() == null ? "" : stack.getTag().getString(MARK);
        *///?}
    }

    public static void markSuperTool(ItemStack stack, String mark, String texture, int modelNumber, int durability) {
        //? if >=1.20.5 {
        CompoundTag tag = new CompoundTag();
        tag.putString(MARK, mark);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.MAX_DAMAGE, durability);
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false); // its purple would hide the colors
        //?} else {
        /*stack.getOrCreateTag().putString(MARK, mark);
        stack.getOrCreateTag().putInt("CustomModelData", modelNumber);
        *///?}
        //? if >=1.21.11 {
        stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("bmm", texture));
        //?} elif >=1.21.2 {
        /*stack.set(DataComponents.ITEM_MODEL, ResourceLocation.fromNamespaceAndPath("bmm", texture));
        *///?} elif >=1.20.5 {
        /*stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(modelNumber));
        *///?}
    }

    /** Worlds from older versions contain tools that were marked in the way of that version. */
    public static boolean isMarkOutdated(ItemStack stack, int durability) {
        //? if >=1.21.2 {
        return stack.getMaxDamage() != durability || !"bmm".equals(stack.get(DataComponents.ITEM_MODEL).getNamespace());
        //?} elif >=1.20.5 {
        /*return stack.getMaxDamage() != durability;
        *///?} else {
        /*return false;
        *///?}
    }

    /** Stores a short text in an item that has no other data of ours. */
    public static void setMark(ItemStack stack, String mark) {
        //? if >=1.20.5 {
        CompoundTag tag = new CompoundTag();
        tag.putString(MARK, mark);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        //?} else {
        /*stack.getOrCreateTag().putString(MARK, mark);
        *///?}
    }

    // --- registration

    public static Block.Properties blockProperties(String name, boolean thin, boolean lamp) {
        //? if >=26.3 {
        Block.Properties properties = Block.Properties.of().pushReaction(net.minecraft.world.level.material.PushReaction.IMMOVEABLE);
        //?} elif >=1.20 {
        /*Block.Properties properties = Block.Properties.of().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK);
        *///?} else {
        /*Block.Properties properties = Block.Properties.of(net.minecraft.world.level.material.Material.STONE);
        *///?}
        properties.strength(2, 6);
        //? if >=1.15 {
        if (thin) {
            properties.noOcclusion();
        }
        //?}
        //? if >=1.16 {
        if (lamp) {
            properties.lightLevel(state -> state.getValue(betterminecraft.power.PowerBlock.LIT) ? 15 : 0);
        }
        //?}
        //? if >=1.21.2 {
        properties.setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BLOCK, modId(name)));
        //?}
        return properties;
    }

    public static Item.Properties itemProperties(String name, boolean block) {
        Item.Properties properties = new Item.Properties();
        //? if >=1.21.2 {
        properties.setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM, modId(name)));
        if (block) {
            properties.useBlockDescriptionPrefix();
        }
        //?}
        return properties;
    }

    //? if >=1.21.11 {
    public static Identifier modId(String name) {
        return Identifier.fromNamespaceAndPath("bmm", name);
    }
    //?} elif >=1.21 {
    /*public static net.minecraft.resources.ResourceLocation modId(String name) {
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("bmm", name);
    }
    *///?} else {
    /*public static net.minecraft.resources.ResourceLocation modId(String name) {
        return new net.minecraft.resources.ResourceLocation("bmm", name);
    }
    *///?}

    public static void register(String name, Block block) {
        //? if >=1.19.3 {
        net.minecraft.core.Registry.register(BuiltInRegistries.BLOCK, modId(name), block);
        //?} else {
        /*Registry.register(Registry.BLOCK, modId(name), block);
        *///?}
    }

    public static void register(String name, Item item) {
        //? if >=1.19.3 {
        net.minecraft.core.Registry.register(BuiltInRegistries.ITEM, modId(name), item);
        //?} else {
        /*Registry.register(Registry.ITEM, modId(name), item);
        *///?}
    }

    // --- blocks

    public static String id(Block block) {
        //? if >=1.19.3 {
        return BuiltInRegistries.BLOCK.getKey(block).toString();
        //?} else {
        /*return Registry.BLOCK.getKey(block).toString();
        *///?}
    }

    public static boolean hasBlockEntity(BlockState state) {
        //? if >=1.17 {
        return state.hasBlockEntity();
        //?} else {
        /*return state.getBlock().isEntityBlock();
        *///?}
    }

    // --- players

    public static Level level(ServerPlayer player) {
        //? if >=1.20 {
        return player.level();
        //?} else {
        /*return player.level;
        *///?}
    }

    public static boolean isSneaking(Player player) {
        //? if >=1.15 {
        return player.isShiftKeyDown();
        //?} else {
        /*return player.isSneaking();
        *///?}
    }

    public static Inventory inventory(Player player) {
        //? if >=1.17 {
        return player.getInventory();
        //?} else {
        /*return player.inventory;
        *///?}
    }

    /** Puts a stack into the inventory and drops whatever does not fit. */
    public static void give(Player player, ItemStack stack) {
        //? if >=26.3 {
        inventory(player).placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
        //?} elif >=1.17 {
        /*inventory(player).placeItemBackInInventory(stack);
        *///?} else {
        /*inventory(player).placeItemBackInInventory(player.level, stack);
        *///?}
    }

    /** Undoes whatever the client assumed a click on a menu icon would do. */
    public static void resync(AbstractContainerMenu menu, Player player) {
        //? if >=1.17 {
        menu.sendAllDataToRemote();
        //?} else {
        /*((ServerPlayer) player).refreshContainer(menu);
        *///?}
    }

    /** Opens another window in response to a click. */
    public static void openAfterClick(MinecraftServer server, Runnable open) {
        // After handling a click, the game still changes the window that is open by then. That must not be the new one.
        //? if >=1.21.2 {
        server.schedule(new net.minecraft.server.TickTask(server.getTickCount(), open));
        //?} else {
        /*server.tell(new net.minecraft.server.TickTask(server.getTickCount(), open));
        *///?}
    }

    public static void playSound(ServerPlayer player, SoundEvent sound, float pitch) {
        //? if >=1.20 {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 0.4F, pitch);
        //?} elif >=1.15 {
        /*player.level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 0.4F, pitch);
        *///?} else {
        /*player.level.playSound(null, player.x, player.y, player.z, sound, SoundSource.PLAYERS, 0.4F, pitch);
        *///?}
    }

    public static void tell(ServerPlayer player, Component message) {
        //? if >=26.1 {
        player.sendSystemMessage(message);
        //?} else {
        /*player.displayClientMessage(message, false);
        *///?}
    }

    public static void cooldown(Player player, ItemStack stack, int ticks) {
        //? if >=1.21.2 {
        player.getCooldowns().addCooldown(stack, ticks);
        //?} else {
        /*player.getCooldowns().addCooldown(stack.getItem(), ticks);
        *///?}
    }

    /** What a block drops when it is broken by hand. */
    public static List<ItemStack> drops(BlockState state, ServerLevel level, BlockPos pos) {
        //? if >=26.1 {
        return Block.getDrops(state, level, pos, null, null, ItemStack.EMPTY);
        //?} else {
        /*return Block.getDrops(state, level, pos, null);
        *///?}
    }

    // --- fighting

    public static String id(Entity entity) {
        //? if >=1.19.3 {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
        //?} else {
        /*return Registry.ENTITY_TYPE.getKey(entity.getType()).toString();
        *///?}
    }

    /** @param by the player who did it, or null for a machine */
    public static void shock(ServerLevel level, LivingEntity target, Player by, float damage) {
        //? if >=1.21.2 {
        target.hurtServer(level, by == null ? level.damageSources().lightningBolt() : level.damageSources().playerAttack(by), damage);
        //?} elif >=1.19.4 {
        /*target.hurt(by == null ? level.damageSources().lightningBolt() : level.damageSources().playerAttack(by), damage);
        *///?} else {
        /*target.hurt(by == null ? DamageSource.LIGHTNING_BOLT : DamageSource.playerAttack(by), damage);
        *///?}
    }

    /** Too slow to move and too weak to hit, for five seconds. */
    private static List<MobEffectInstance> stunEffects() {
        //? if >=1.21.5 {
        return Arrays.asList(new MobEffectInstance(MobEffects.SLOWNESS, 100, 9), new MobEffectInstance(MobEffects.WEAKNESS, 100, 9));
        //?} else {
        /*return Arrays.asList(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 9), new MobEffectInstance(MobEffects.WEAKNESS, 100, 9));
        *///?}
    }

    public static void stun(LivingEntity target) {
        for (MobEffectInstance effect : stunEffects()) {
            target.addEffect(effect);
        }
    }

    /** Arrows of the game itself with an effect of our own, so every bow and dispenser can shoot them. */
    public static ItemStack electricArrows(int count) {
        ItemStack stack = new ItemStack(Items.TIPPED_ARROW, count);
        //? if >=1.21.2 {
        stack.set(DataComponents.POTION_CONTENTS, new net.minecraft.world.item.alchemy.PotionContents(
            java.util.Optional.empty(), java.util.Optional.of(0x53FC18), stunEffects(), java.util.Optional.empty()));
        //?} elif >=1.20.5 {
        /*stack.set(DataComponents.POTION_CONTENTS, new net.minecraft.world.item.alchemy.PotionContents(
            java.util.Optional.empty(), java.util.Optional.of(0x53FC18), stunEffects()));
        *///?} else {
        /*net.minecraft.world.item.alchemy.PotionUtils.setCustomEffects(stack, stunEffects());
        stack.getOrCreateTag().putInt("CustomPotionColor", 0x53FC18);
        *///?}
        //? if >=1.21.5 {
        stack.set(DataComponents.POTION_DURATION_SCALE, 1F); // arrows last an eighth as long otherwise
        //?}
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
        //? if >=1.21.5 {
        target.addEffect(quietly(new MobEffectInstance(MobEffects.SPEED, 30, 1)));
        target.addEffect(quietly(new MobEffectInstance(MobEffects.JUMP_BOOST, 30, 1)));
        //?} else {
        /*target.addEffect(quietly(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 1)));
        target.addEffect(quietly(new MobEffectInstance(MobEffects.JUMP, 30, 1)));
        *///?}
    }

    /** Brings somebody down safely. */
    public static void glide(LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 400, 0));
    }

    public static net.minecraft.world.entity.player.Abilities abilities(Player player) {
        //? if >=1.17 {
        return player.getAbilities();
        //?} else {
        /*return player.abilities;
        *///?}
    }

    /** Takes an entity out of the world without drops. */
    public static void vanish(Entity entity) {
        //? if >=1.17 {
        entity.discard();
        //?} else {
        /*entity.remove();
        *///?}
    }

    public static void explode(ServerLevel level, Vec3 at, float power) {
        //? if >=1.19.3 {
        level.explode(null, at.x, at.y, at.z, power, true, Level.ExplosionInteraction.BLOCK);
        //?} else {
        /*level.explode(null, at.x, at.y, at.z, power, true, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        *///?}
    }

    /** Lightning that can be seen and heard, but does no harm. */
    public static void lightning(ServerLevel level, Vec3 at) {
        //? if >=26.1 {
        net.minecraft.world.entity.LightningBolt bolt = new net.minecraft.world.entity.LightningBolt(lightningType(), level);
        //?} elif >=1.16 {
        /*net.minecraft.world.entity.LightningBolt bolt = new net.minecraft.world.entity.LightningBolt(net.minecraft.world.entity.EntityType.LIGHTNING_BOLT, level);
        *///?}
        //? if >=1.16 {
        bolt.setPos(at.x, at.y, at.z);
        bolt.setVisualOnly(true);
        level.addFreshEntity(bolt);
        //?} else {
        /*level.addGlobalEntity(new net.minecraft.world.entity.global.LightningBolt(level, at.x, at.y, at.z, true));
        *///?}
    }

    //? if >=26.1 {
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
    //?}

    /** A line of sparks. */
    public static void sparks(ServerLevel level, Vec3 from, Vec3 to) {
        int count = (int) Math.ceil(from.distanceTo(to) * 3);
        for (int i = 1; i <= count; i++) {
            Vec3 at = from.add(to.subtract(from).scale(i / (double) count));
            //? if >=1.17 {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            //?} else {
            /*level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            *///?}
        }
    }

    /** Height of the player's feet. */
    public static double feet(Player player) {
        //? if >=1.15 {
        return player.getY();
        //?} else {
        /*return player.y;
        *///?}
    }

    public static void teleport(ServerPlayer player, ServerLevel level, double x, double y, double z) {
        //? if >=1.21.2 {
        player.teleportTo(level, x, y, z, java.util.Collections.emptySet(), player.getYRot(), player.getXRot(), true);
        //?} elif >=1.17 {
        /*player.teleportTo(level, x, y, z, player.getYRot(), player.getXRot());
        *///?} else {
        /*player.teleportTo(level, x, y, z, player.yRot, player.xRot);
        *///?}
    }

    // --- world

    /** The name of a dimension, such as "minecraft:the_nether". */
    public static String dimension(Level level) {
        //? if >=1.21.11 {
        return level.dimension().identifier().toString();
        //?} elif >=1.16 {
        /*return level.dimension().location().toString();
        *///?} else {
        /*return String.valueOf(DimensionType.getName(level.getDimension().getType()));
        *///?}
    }

    public static boolean isDay(Level level) {
        //? if >=1.21.5 {
        return level.isBrightOutside();
        //?} else {
        /*return level.isDay();
        *///?}
    }

    public static Vec3 center(BlockPos pos) {
        return new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    /** Ticks since the world was created. Unlike the time of day, commands and sleeping do not change it. */
    public static long now(MinecraftServer server) {
        //? if >=1.16 {
        return server.overworld().getGameTime();
        //?} else {
        /*return server.getLevel(DimensionType.OVERWORLD).getGameTime();
        *///?}
    }

    public static Path worldFolder(MinecraftServer server) {
        //? if >=1.16 {
        return server.getWorldPath(LevelResource.ROOT);
        //?} else {
        /*return server.getLevel(DimensionType.OVERWORLD).getLevelStorage().getFolder().toPath();
        *///?}
    }
}
