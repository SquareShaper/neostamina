package net.squareshaper.neostamina.registry;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.squareshaper.neostamina.Neostamina;

import java.util.function.Function;

public class ItemRegistry {
    public static final Item ENERGY_POWDER = registerItem("energy_powder", Item::new);

    public static void init() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS).register(entries -> {
            entries.addAfter(Items.SUGAR, ENERGY_POWDER);
        });
    }

    private static Item registerItem(String name, Function<Item.Settings, Item> function) {
        return Registry.register(Registries.ITEM, Neostamina.id(name), function.apply(new Item.Settings()));
    }
}
