package betterminecraft.vehicle;

import betterminecraft.Compat;
import betterminecraft.power.PowerItems;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Registers the electric vehicles and their items. */
public final class Vehicles {
    private static final Map<ElectricVehicle.Kind, Item> ITEMS = new EnumMap<>(ElectricVehicle.Kind.class);
    private static EntityType<Helicopter> helicopter;
    private static EntityType<ElectricBoat> boat;

    private Vehicles() {
    }

    public static void registerEntities() {
        helicopter = register(ElectricVehicle.Kind.HELICOPTER, EntityType.Builder.of(Helicopter::new, MobCategory.MISC).sized(2.4F, 2.6F));
        // Flat, because half of this lies below the water
        boat = register(ElectricVehicle.Kind.BOAT, EntityType.Builder.of(ElectricBoat::new, MobCategory.MISC).sized(1.6F, 0.4F));
    }

    private static <T extends Entity> EntityType<T> register(ElectricVehicle.Kind kind, EntityType.Builder<T> builder) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Compat.modId(kind.id));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.noLootTable().clientTrackingRange(10).build(key));
    }

    public static void registerItems() {
        for (ElectricVehicle.Kind kind : ElectricVehicle.Kind.values()) {
            Item item = new VehicleItem(kind, Compat.itemProperties(kind.id, false).stacksTo(1));
            Compat.register(kind.id, item);
            ITEMS.put(kind, item);
        }
    }

    public static EntityType<Helicopter> helicopter() {
        return helicopter;
    }

    public static EntityType<ElectricBoat> boat() {
        return boat;
    }

    public static Item item(ElectricVehicle.Kind kind) {
        return ITEMS.get(kind);
    }

    public static ItemStack create(ElectricVehicle.Kind kind, long energy) {
        ItemStack stack = new ItemStack(ITEMS.get(kind));
        PowerItems.charge(stack, energy);
        return stack;
    }
}
