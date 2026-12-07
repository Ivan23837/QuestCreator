package com.example.questcreator.data;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.*;

public class RecipeAnalyzer {
    public static class AnalysisResult {
        public List<Item> roots = new ArrayList<>();
        public Map<Item, List<Item>> children = new HashMap<>();
        public Map<Item, List<Item>> parents = new HashMap<>(); // НОВОЕ: Все родители для каждого предмета
        public Set<Item> allItems = new HashSet<>();
        public Map<String, List<String>> missingMods = new HashMap<>();
        public Map<EntityType<?>, Set<Item>> entityDrops = new HashMap<>();
    }

    public static AnalysisResult analyze(Set<String> selectedMods) {
        AnalysisResult res = new AnalysisResult();
        var mc = Minecraft.getInstance();
        var level = mc.level;
        if (level == null) return res;

        RecipeManager recipeManager = null;
        if (mc.getSingleplayerServer() != null) {
            recipeManager = mc.getSingleplayerServer().getRecipeManager();
        } else if (mc.getConnection() != null) {
            recipeManager = mc.getConnection().getRecipeManager();
        }
        if (recipeManager == null) return res;

        Map<Item, Set<Item>> ingredientToResults = new HashMap<>();
        Map<Item, Set<Item>> resultToIngredients = new HashMap<>();

        // 1. СБОР ВСЕХ ПРЕДМЕТОВ
        for (Map.Entry<ResourceKey<Item>, Item> entry : BuiltInRegistries.ITEM.entrySet()) {
            String modId = entry.getKey().location().getNamespace();
            if (!modId.equals("minecraft") && selectedMods.contains(modId)) {
                res.allItems.add(entry.getValue());
            }
        }

        // 2. АНАЛИЗ РЕЦЕПТОВ
        for (RecipeHolder<?> holder : recipeManager.getRecipes()) {
            Recipe<?> recipe = holder.value();
            ItemStack resultStack = recipe.getResultItem(level.registryAccess());
            if (resultStack.isEmpty()) continue;

            Item result = resultStack.getItem();
            if (!res.allItems.contains(result)) continue;

            List<Ingredient> ingredients = new ArrayList<>(recipe.getIngredients());
            
            if (recipe instanceof SmithingTransformRecipe smithing) {
                try {
                    // Получаем приватные поля через рефлексию
                    java.lang.reflect.Field templateField = SmithingTransformRecipe.class.getDeclaredField("template");
                    java.lang.reflect.Field baseField = SmithingTransformRecipe.class.getDeclaredField("base");
                    java.lang.reflect.Field additionField = SmithingTransformRecipe.class.getDeclaredField("addition");
                    
                    templateField.setAccessible(true);
                    baseField.setAccessible(true);
                    additionField.setAccessible(true);
                    
                    Ingredient template = (Ingredient) templateField.get(smithing);
                    Ingredient base = (Ingredient) baseField.get(smithing);
                    Ingredient addition = (Ingredient) additionField.get(smithing);
                    
                    if (template != null && !template.isEmpty()) ingredients.add(template);
                    if (base != null && !base.isEmpty()) ingredients.add(base);
                    if (addition != null && !addition.isEmpty()) ingredients.add(addition);
                    
                } catch (Exception e) {
                    // Если рефлексия не сработала (например, из-за модульной системы), просто пропускаем
                    System.err.println("Failed to access smithing fields via reflection: " + e.getMessage());
                }
            }

            for (Ingredient ing : ingredients) {
                if (ing.isEmpty()) continue;

                for (ItemStack stack : ing.getItems()) {
                    Item ingredient = stack.getItem();
                    ResourceLocation ingKey = BuiltInRegistries.ITEM.getKey(ingredient);
                    String ingMod = ingKey.getNamespace();

                    if (!ingMod.equals("minecraft") && !selectedMods.contains(ingMod)) {
                        res.missingMods.computeIfAbsent(ingMod, k -> new ArrayList<>()).add(ingKey.toString());
                    }

                    if (res.allItems.contains(ingredient)) {
                        ingredientToResults.computeIfAbsent(ingredient, k -> new HashSet<>()).add(result);
                    }
                    resultToIngredients.computeIfAbsent(result, k -> new HashSet<>()).add(ingredient);
                }
            }
        }

        // 3. АНАЛИЗ ДРОПА
        if (level.getServer() != null) {
            ServerLevel serverLevel = level.getServer().overworld();
            for (EntityType<?> entityType : BuiltInRegistries.ENTITY_TYPE) {
                ResourceLocation entityId = BuiltInRegistries.ENTITY_TYPE.getKey(entityType);
                if (entityId == null || !selectedMods.contains(entityId.getNamespace())) continue;

                try {
                    ResourceKey<LootTable> lootTableKey = entityType.getDefaultLootTable();
                    if (lootTableKey == null) continue;
                    LootTable lootTable = serverLevel.getServer().reloadableRegistries().getLootTable(lootTableKey);
                    if (lootTable == LootTable.EMPTY) continue;

                    LootParams params = new LootParams.Builder(serverLevel)
                            .withParameter(LootContextParams.THIS_ENTITY, entityType.create(serverLevel))
                            .withParameter(LootContextParams.ORIGIN, serverLevel.getSharedSpawnPos().getCenter())
                            .create(LootContextParamSets.ENTITY);

                    List<ItemStack> drops = lootTable.getRandomItems(params, RandomSource.create());
                    Set<Item> modDrops = new HashSet<>();
                    for (ItemStack drop : drops) {
                        if (res.allItems.contains(drop.getItem())) modDrops.add(drop.getItem());
                    }
                    if (!modDrops.isEmpty()) res.entityDrops.put(entityType, modDrops);
                } catch (Exception ignored) {}
            }
        }

        // 4. ПОИСК КОРНЕЙ
        for (Item item : res.allItems) {
            Set<Item> ings = resultToIngredients.get(item);
            boolean isCrafted = ings != null && !ings.isEmpty();
            boolean isDropped = res.entityDrops.values().stream().anyMatch(set -> set.contains(item));

            if (!isCrafted && !isDropped) {
                res.roots.add(item);
            } else if (isCrafted) {
                boolean allOutside = true;
                for (Item ing : ings) {
                    if (res.allItems.contains(ing)) {
                        allOutside = false;
                        break;
                    }
                }
                if (allOutside && !isDropped) res.roots.add(item);
            }
        }

        // 5. СБОР СВЯЗЕЙ
        for (Map.Entry<Item, Set<Item>> e : ingredientToResults.entrySet()) {
            res.children.put(e.getKey(), new ArrayList<>(e.getValue()));
        }
        for (Map.Entry<Item, Set<Item>> e : resultToIngredients.entrySet()) {
            res.parents.put(e.getKey(), new ArrayList<>(e.getValue()));
        }

        return res;
    }
}