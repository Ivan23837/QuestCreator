package com.example.questcreator.data;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

public class QuestGenerator {

    public static void generate(String chapterName, Set<String> selectedMods, int mode,
                                boolean dependencies, boolean noRepeat, RecipeAnalyzer.AnalysisResult analysis) {
        List<QuestEntry> quests = new ArrayList<>();
        Map<Item, QuestEntry> itemToQuest = new HashMap<>();

        // 1. Мобы (Режимы 2 и 3)
        if (mode >= 2) {
            for (ResourceLocation entityId : BuiltInRegistries.ENTITY_TYPE.keySet()) {
                if (entityId.getNamespace().equals("minecraft")) continue;
                if (!selectedMods.contains(entityId.getNamespace())) continue;
                addKillQuest(entityId.toString(), quests);
            }
        }

        // 2. Предметы (Режимы 1 и 3)
        if (mode != 2) {
            if (mode == 3) {
                Set<Item> processed = new HashSet<>();
                
                // Сначала идем от корней
                for (Item root : analysis.roots) {
                    buildTree(root, null, quests, dependencies, noRepeat, analysis, itemToQuest, new HashSet<>(), 0, processed);
                }
                
                // Затем обрабатываем "сирот" (циклы или предметы без корней)
                for (Item item : analysis.allItems) {
                    if (!processed.contains(item)) {
                        buildTree(item, null, quests, dependencies, noRepeat, analysis, itemToQuest, new HashSet<>(), 0, processed);
                    }
                }
            } else {
                // Режим 1: Плоский список
                for (Item item : analysis.allItems) {
                    addFlatItemQuest(item, quests);
                }
            }
        }

        writeSnbt(chapterName, quests);
    }

    private static void buildTree(Item item, QuestEntry parent, List<QuestEntry> quests,
                                  boolean dependencies, boolean noRepeat, RecipeAnalyzer.AnalysisResult analysis,
                                  Map<Item, QuestEntry> itemToQuest, Set<Item> path, int depth, Set<Item> processed) {
        // Защита от бесконечных циклов (A -> B -> A)
        if (path.contains(item)) return;

        QuestEntry current;
        // Если "Без повторений" включено и квест уже есть — берем его
        if (noRepeat && itemToQuest.containsKey(item)) {
            current = itemToQuest.get(item);
        } else {
            current = new QuestEntry();
            current.type = "item";
            current.target = BuiltInRegistries.ITEM.getKey(item).toString();
            current.item = item;
            current.x = quests.size() * 2.0;
            current.y = depth * -3.0; // Отрицательный Y, чтобы дерево росло вниз
            
            quests.add(current);
            if (noRepeat) itemToQuest.put(item, current);
        }

        processed.add(item);

        // Добавляем зависимость от родителя, если её еще нет и галочка включена
        if (dependencies && parent != null && !current.dependencies.contains(parent.id)) {
            current.dependencies.add(parent.id);
        }

        // Рекурсивно идем к детям
        path.add(item);
        for (Item child : analysis.children.getOrDefault(item, Collections.emptyList())) {
            buildTree(child, current, quests, dependencies, noRepeat, analysis, itemToQuest, path, depth + 1, processed);
        }
        path.remove(item);
    }

    private static void addFlatItemQuest(Item item, List<QuestEntry> quests) {
        QuestEntry q = new QuestEntry();
        q.type = "item";
        q.target = BuiltInRegistries.ITEM.getKey(item).toString();
        q.item = item;
        q.x = quests.size() * 2.0;
        q.y = 0;
        quests.add(q);
    }

    private static void addKillQuest(String entityId, List<QuestEntry> quests) {
        QuestEntry q = new QuestEntry();
        q.type = "kill";
        q.target = entityId;
        q.x = quests.size() * 2.0;
        q.y = 5.0; 
        quests.add(q);
    }

    private static void writeSnbt(String chapterName, List<QuestEntry> quests) {
        String safeName = chapterName.replaceAll("[^a-zA-Z0-9_.-]", "_");
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  default_hide_dependency_lines: false\n");
        sb.append("  default_quest_shape: \"square\"\n");
        sb.append("  filename: \"").append(safeName).append("\"\n");
        sb.append("  icon: { id: \"minecraft:book\" }\n");
        sb.append("  id: \"").append(shortId()).append("\"\n");
        sb.append("  quests: [\n");

        for (int i = 0; i < quests.size(); i++) {
            QuestEntry q = quests.get(i);
            sb.append("    {\n");
            if (!q.dependencies.isEmpty()) {
                sb.append("      dependencies: [");
                sb.append(String.join(", ", q.dependencies.stream().map(id -> "\"" + id + "\"").toList()));
                sb.append("]\n");
            }
            sb.append("      id: \"").append(q.id).append("\"\n");
            sb.append("      rewards: [{ id: \"").append(shortId()).append("\" type: \"xp\" xp: 100 }]\n");
            if ("item".equals(q.type)) {
                sb.append("      tasks: [{ id: \"").append(shortId())
                  .append("\" item: { count: 1, id: \"").append(q.target)
                  .append("\" } type: \"item\" }]\n");
            } else if ("kill".equals(q.type)) {
                sb.append("      tasks: [{ id: \"").append(shortId())
                  .append("\" entity: \"").append(q.target)
                  .append("\" type: \"kill\" }]\n");
            }
            sb.append("      x: ").append(q.x).append("d y: ").append(q.y).append("d\n");
            sb.append("    }").append(i < quests.size() - 1 ? ",\n" : "\n");
        }
        sb.append("  ]\n}");

        Path path = Paths.get("config", "ftbquests", "quests", "chapters", safeName + ".snbt");
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, sb.toString());
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    static class QuestEntry {
        String id = shortId();
        String type;
        String target;
        List<String> dependencies = new ArrayList<>();
        double x, y;
        Item item;
    }

    private static String shortId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }
}