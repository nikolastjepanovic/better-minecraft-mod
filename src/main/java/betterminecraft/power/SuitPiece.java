package betterminecraft.power;

import betterminecraft.Compat;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.DispenseBehaviorIds;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.equipment.Equippable;

/** A part of the power suit. Alone as strong as netherite, and never breaks. What the whole suit can do is in {@link Suit}. */
public final class SuitPiece extends Item {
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

    SuitPiece(Kind kind, Properties properties) {
        super(properties.stacksTo(1).dispensed(DispenseBehaviorIds.EQUIPMENT).component(DataComponents.EQUIPPABLE, equippable(kind)).attributes(attributes(kind)));
        this.kind = kind;
    }

    private static Equippable equippable(Kind kind) {
        JsonObject json = new JsonObject();
        json.addProperty("slot", kind.slot.getName());
        json.addProperty("asset_id", "bmm:" + TEXTURE);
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
}
