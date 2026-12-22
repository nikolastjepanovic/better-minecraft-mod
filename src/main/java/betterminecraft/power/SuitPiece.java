package betterminecraft.power;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
//? if >=1.21.2 {
import betterminecraft.Compat;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.equipment.Equippable;
//?} else {
/*import betterminecraft.Compat;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;
*///?}

/** A part of the power suit. As strong as netherite, and never breaks. What the whole suit can do is in {@link Suit}. */
//? if >=1.21.2 {
public final class SuitPiece extends Item {
//?} else {
/*public final class SuitPiece extends ArmorItem {
*///?}
    /** The parts, from head to foot. */
    public enum Kind {
        HELMET("suit_helmet", 60_000_00, EquipmentSlot.HEAD, 3),
        CHESTPLATE("suit_chestplate", 120_000_00, EquipmentSlot.CHEST, 8),
        LEGGINGS("suit_leggings", 70_000_00, EquipmentSlot.LEGS, 6),
        BOOTS("suit_boots", 50_000_00, EquipmentSlot.FEET, 3);

        public final String id;
        public final long cents;
        final EquipmentSlot slot;
        final int armor;

        Kind(String id, long cents, EquipmentSlot slot, int armor) {
            this.id = id;
            this.cents = cents;
            this.slot = slot;
            this.armor = armor;
        }
    }

    /** What the battery in the chestplate holds. */
    public static final int CAPACITY = 100_000;
    private static final String TEXTURE = "power_suit";
    private static final float TOUGHNESS = 3;
    private static final float WEIGHT = 0.1F;

    final Kind kind;

    //? if >=1.21.2 {
    SuitPiece(Kind kind, Properties properties) {
        super(properties.stacksTo(1).component(DataComponents.EQUIPPABLE, equippable(kind)).attributes(attributes(kind)));
        this.kind = kind;
    }

    /** Read from text, because the texture has another type in 1.21.2 than in 1.21.4. */
    private static Equippable equippable(Kind kind) {
        JsonObject json = new JsonObject();
        json.addProperty("slot", kind.slot.getName());
        json.addProperty("asset_id", "bmm:" + TEXTURE);
        json.addProperty("model", "bmm:" + TEXTURE); // 1.21.2 and 1.21.3
        json.addProperty("damage_on_hurt", false);
        return Equippable.CODEC.parse(JsonOps.INSTANCE, json).result().get();
    }

    private static ItemAttributeModifiers attributes(Kind kind) {
        EquipmentSlotGroup slot = EquipmentSlotGroup.bySlot(kind.slot);
        return ItemAttributeModifiers.builder()
            .add(Attributes.ARMOR, modifier(kind, kind.armor), slot)
            .add(Attributes.ARMOR_TOUGHNESS, modifier(kind, TOUGHNESS), slot)
            .add(Attributes.KNOCKBACK_RESISTANCE, modifier(kind, WEIGHT), slot)
            .build();
    }

    private static AttributeModifier modifier(Kind kind, double amount) {
        return new AttributeModifier(Compat.modId(kind.id), amount, AttributeModifier.Operation.ADD_VALUE);
    }
    //?}

    //? if >=1.20.5 <1.21.2 {
    /*private static final ArmorMaterial MATERIAL = new ArmorMaterial(defense(), 0, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.EMPTY,
        java.util.Collections.singletonList(new ArmorMaterial.Layer(Compat.modId(TEXTURE))), TOUGHNESS, WEIGHT);

    SuitPiece(Kind kind, Properties properties) {
        super(net.minecraft.core.Holder.direct(MATERIAL), type(kind), properties.stacksTo(1));
        this.kind = kind;
    }

    private static java.util.Map<ArmorItem.Type, Integer> defense() {
        java.util.Map<ArmorItem.Type, Integer> defense = new java.util.EnumMap<>(ArmorItem.Type.class);
        for (Kind kind : Kind.values()) {
            defense.put(type(kind), kind.armor);
        }
        return defense;
    }
    *///?}

    //? if >=1.19.4 <1.20.5 {
    /*SuitPiece(Kind kind, Properties properties) {
        super(new Material(kind), type(kind), properties);
        this.kind = kind;
    }
    *///?}

    //? if <1.19.4 {
    /*SuitPiece(Kind kind, Properties properties) {
        super(new Material(kind), kind.slot, properties);
        this.kind = kind;
    }
    *///?}

    //? if >=1.19.4 <1.21.2 {
    /*private static ArmorItem.Type type(Kind kind) {
        for (ArmorItem.Type type : ArmorItem.Type.values()) {
            if (type.getSlot() == kind.slot) {
                return type;
            }
        }
        throw new IllegalArgumentException(kind.id);
    }
    *///?}

    //? if <1.20.5 {
    /*private static final class Material implements ArmorMaterial {
        private final Kind kind;

        Material(Kind kind) {
            this.kind = kind;
        }

        /^* No durability means that it does not wear out. ^/
        @Override
        //? if >=1.19.4 {
        /^public int getDurabilityForType(ArmorItem.Type type) {
        ^///?} else {
        /^public int getDurabilityForSlot(EquipmentSlot slot) {
        ^///?}
            return 0;
        }

        @Override
        //? if >=1.19.4 {
        /^public int getDefenseForType(ArmorItem.Type type) {
        ^///?} else {
        /^public int getDefenseForSlot(EquipmentSlot slot) {
        ^///?}
            return kind.armor;
        }

        @Override
        public int getEnchantmentValue() {
            return 0;
        }

        @Override
        public SoundEvent getEquipSound() {
            return SoundEvents.ARMOR_EQUIP_IRON;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.EMPTY;
        }

        @Override
        public String getName() {
            return TEXTURE;
        }

        @Override
        public float getToughness() {
            return TOUGHNESS;
        }

        //? if >=1.16 {
        /^@Override
        public float getKnockbackResistance() {
            return WEIGHT;
        }
        ^///?}
    }
    *///?}
}
