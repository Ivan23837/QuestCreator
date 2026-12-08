package com.example.ftbquestcreater;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;

import java.util.List;

public class ModScanner {

    /** Только сканирование реестра предметов по namespace мода. */
    public static List<Item> getItemsForMod(String modId) {
        return BuiltInRegistries.ITEM.stream()
                .filter(item -> BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(modId))
                .toList();
    }
}