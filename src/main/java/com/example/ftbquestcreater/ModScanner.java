package com.example.ftbquestcreater;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;

import java.util.List;

public class ModScanner {

    public static List<Item> getItemsForMod(String modId) {
        return BuiltInRegistries.ITEM.stream()
                .filter(item -> BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(modId))
                .toList();
    }

    /** Только живые мобы (исключая MISC — это лодки, рамки и т.п.). */
    public static List<EntityType<?>> getMobsForMod(String modId) {
        return BuiltInRegistries.ENTITY_TYPE.stream()
                .filter(type -> BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace().equals(modId))
                .filter(type -> type.getCategory() != MobCategory.MISC)
                .toList();
    }
}