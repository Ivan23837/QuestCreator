package com.example.questcreator.data;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.*;

public class RecipeAnalyzer {
    public static class AnalysisResult {
        public List<Item> roots = new ArrayList<>();
        public Map<Item, List<Item>> children = new HashMap<>();
        public Set<Item> allItems = new HashSet<>();
        public Map<String, List<String>> missingMods = new HashMap<>();
    }

    public static AnalysisResult analyze(Set<String> selectedMods) {
        AnalysisResult res = new AnalysisResult();
        var recipeManager = Minecraft.getInstance().getConnection().getRecipeManager();
        Map<Item, Set<Item>> ingredientToResults = new HashMap<>();
        Map<Item, Set<Item>> resultToIngredients = new HashMap<>();

        for (RecipeHolder<?> holder : recipeManager.getRecipes()) {
            Recipe<?> recipe = holder.value();
            ItemStack resultStack = recipe.getResultItem(
                    Minecraft.getInstance().level.registryAccess());
            if (resultStack.isEmpty()) continue;

            Item result = resultStack.getItem();
            String resultMod = BuiltInRegistries.ITEM.getKey(result).getNamespace();
            if (resultMod.equals("minecraft")) continue;
            if (!selectedMods.contains(resultMod)) continue;

            res.allItems.add(result);

            for (Ingredient ing : recipe.getIngredients()) {
                for (ItemStack stack : ing.getItems()) {
                    Item ingredient = stack.getItem();
                    String ingMod = BuiltInRegistries.ITEM.getKey(ingredient).getNamespace();
                    if (ingMod.equals("minecraft")) continue;
                    if (!selectedMods.contains(ingMod)) {
                        res.missingMods.computeIfAbsent(ingMod, k -> new ArrayList<>())
                                .add(BuiltInRegistries.ITEM.getKey(ingredient).toString());
                    }
                    ingredientToResults.computeIfAbsent(ingredient, k -> new HashSet<>()).add(result);
                    resultToIngredients.computeIfAbsent(result, k -> new HashSet<>()).add(ingredient);
                }
            }
        }

        for (Item item : res.allItems) {
            Set<Item> ings = resultToIngredients.get(item);
            if (ings == null || ings.isEmpty()) {
                res.roots.add(item);
            } else {
                boolean allOutside = true;
                for (Item ing : ings) {
                    String mod = BuiltInRegistries.ITEM.getKey(ing).getNamespace();
                    if (selectedMods.contains(mod)) {
                        allOutside = false;
                        break;
                    }
                }
                if (allOutside) res.roots.add(item);
            }
        }

        for (Map.Entry<Item, Set<Item>> e : ingredientToResults.entrySet()) {
            if (!res.allItems.contains(e.getKey())) continue;
            res.children.put(e.getKey(), new ArrayList<>(e.getValue()));
        }

        return res;
    }
}