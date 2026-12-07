package com.example.questcreator.data;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;

import java.util.*;

public class ModScanner {
    public static Map<String, List<String>> scan() {
        Map<String, List<String>> result = new HashMap<>();

        for (ResourceLocation key : BuiltInRegistries.ITEM.keySet()) {
            if (key.getNamespace().equals("minecraft")) continue;
            result.computeIfAbsent(key.getNamespace(), k -> new ArrayList<>()).add(key.toString());
        }
        for (ResourceLocation key : BuiltInRegistries.ENTITY_TYPE.keySet()) {
            if (key.getNamespace().equals("minecraft")) continue;
            result.computeIfAbsent(key.getNamespace(), k -> new ArrayList<>()).add(key.toString());
        }
        return result;
    }

    public static List<String> getModNames() {
        List<String> names = new ArrayList<>();
        for (IModInfo mod : ModList.get().getMods()) {
            if (mod.getModId().equals("minecraft")) continue;
            names.add(mod.getModId());
        }
        return names;
    }
}