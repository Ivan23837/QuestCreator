package com.example.ftbquestcreater;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class RecipeAnalyzer {

    public static Map<Item, Set<Item>> buildDependencyGraph(Level level, List<Item> modItems) {
        Set<Item> modItemSet = new HashSet<>(modItems);
        Map<Item, Set<Item>> graph = new LinkedHashMap<>();
        RecipeManager recipeManager = level.getRecipeManager();

        // Инициализируем граф для всех предметов мода
        for (Item item : modItems) {
            graph.put(item, new LinkedHashSet<>());
        }

        // Перебираем ВСЕ рецепты в игре (это быстрее и безопаснее, чем создавать CraftingInput)
        for (RecipeHolder<?> holder : recipeManager.getRecipes()) {
            if (holder.value().getType() == RecipeType.CRAFTING) {
                CraftingRecipe recipe = (CraftingRecipe) holder.value();
                ItemStack result = recipe.getResultItem(level.registryAccess());

                if (result.isEmpty()) continue;
                Item resultItem = result.getItem();

                // Если результат крафта принадлежит нашему моду
                if (modItemSet.contains(resultItem)) {
                    for (Ingredient ingredient : recipe.getIngredients()) {
                        for (ItemStack stack : ingredient.getItems()) {
                            Item ingItem = stack.getItem();
                            // Если ингредиент тоже из этого мода и это не сам предмет
                            if (modItemSet.contains(ingItem) && ingItem != resultItem) {
                                graph.get(resultItem).add(ingItem);
                            }
                        }
                    }
                }
            }
        }
        return graph;
    }

    public static boolean haveSameRecipeShape(Item a, Item b) {
        return false;
    }
}