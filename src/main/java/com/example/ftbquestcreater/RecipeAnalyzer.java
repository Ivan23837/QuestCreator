package com.example.ftbquestcreater;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class RecipeAnalyzer {

    public static Map<Item, Set<Item>> buildDependencyGraph(Level level, List<Item> modItems, boolean includeExternal) {
        Set<Item> modItemSet = new HashSet<>(modItems);
        Map<Item, Set<Item>> graph = new LinkedHashMap<>();
        RecipeManager recipeManager = level.getRecipeManager();

        for (Item item : modItems) {
            graph.put(item, new LinkedHashSet<>());
        }

        for (RecipeHolder<?> holder : recipeManager.getRecipes()) {
            if (holder.value().getType() == RecipeType.CRAFTING) {
                CraftingRecipe recipe = (CraftingRecipe) holder.value();
                ItemStack result = recipe.getResultItem(level.registryAccess());

                if (result.isEmpty()) continue;
                Item resultItem = result.getItem();

                if (modItemSet.contains(resultItem)) {
                    for (Ingredient ingredient : recipe.getIngredients()) {
                        for (ItemStack stack : ingredient.getItems()) {
                            Item ingItem = stack.getItem();
                            if (ingItem == resultItem) continue;

                            if (includeExternal) {
                                graph.computeIfAbsent(ingItem, k -> new LinkedHashSet<>());
                                graph.get(resultItem).add(ingItem);
                            } else if (modItemSet.contains(ingItem)) {
                                graph.get(resultItem).add(ingItem);
                            }
                        }
                    }
                }
            }
        }
        return graph;
    }

    /**
     * Для заданных предметов собирает всех родителей из крафтов (ингредиенты рецептов,
     * дающих этот предмет), независимо от мода. Используется для галочки
     * «включать внешние зависимости» в режимах мобов/всё.
     */
    public static Map<Item, Set<Item>> buildIngredientMap(Level level, Collection<Item> targets) {
        Set<Item> targetSet = new HashSet<>(targets);
        Map<Item, Set<Item>> map = new LinkedHashMap<>();
        for (Item t : targetSet) map.put(t, new LinkedHashSet<>());

        for (RecipeHolder<?> holder : level.getRecipeManager().getRecipes()) {
            if (holder.value().getType() != RecipeType.CRAFTING) continue;
            CraftingRecipe recipe = (CraftingRecipe) holder.value();
            ItemStack result = recipe.getResultItem(level.registryAccess());
            if (result.isEmpty()) continue;
            Item resultItem = result.getItem();
            if (!targetSet.contains(resultItem)) continue;

            for (Ingredient ingredient : recipe.getIngredients()) {
                for (ItemStack stack : ingredient.getItems()) {
                    Item ingItem = stack.getItem();
                    if (ingItem != resultItem) {
                        map.get(resultItem).add(ingItem);
                    }
                }
            }
        }
        return map;
    }

    public static boolean haveSameRecipeShape(Item a, Item b) {
        return false;
    }
}