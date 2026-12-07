package com.example.questcreator.data;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

public class QuestGenerator {

    public static void generate(String chapterName, Set<String> selectedMods, int mode,
                                boolean dependencies, RecipeAnalyzer.AnalysisResult analysis) {
        List<QuestEntry> quests = new ArrayList<>();
        boolean doPyramid = (mode == 3);

        // ---------- Предметы (режимы 1, 3) ----------
        if (mode != 2) {
            if (doPyramid) {
                for (Item root : analysis.roots) {
                    addItemQuest(root, null, quests, true, analysis, new HashSet<>(), 0);
                }
                Set<Item> covered = new HashSet<>();
                for (QuestEntry q : quests) if (q.item != null) covered.add(q.item);
                for (Item item : analysis.allItems) {
                    if (!covered.contains(item)) {
                        addItemQuest(item, null, quests, true, analysis, new HashSet<>(), 0);
                    }
                }
            } else {
                for (Item item : analysis.allItems) {
                    addItemQuest(item, null, quests, false, analysis, new HashSet<>(), 0);
                }
            }
        }

        // ---------- Мобы (режимы 2, 3) ----------
        if (mode >= 2) {
            for (ResourceLocation entityId : BuiltInRegistries.ENTITY_TYPE.keySet()) {
                if (entityId.getNamespace().equals("minecraft")) continue;
                if (!selectedMods.contains(entityId.getNamespace())) continue;
                addKillQuest(entityId.toString(), quests);
            }
        }

        // ---------- Запись SNBT ----------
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

    private static void addItemQuest(Item item, QuestEntry parent, List<QuestEntry> quests,
                                     boolean withDeps, RecipeAnalyzer.AnalysisResult analysis,
                                     Set<Item> visited, int depth) {
        if (!visited.add(item)) return;

        QuestEntry q = new QuestEntry();
        q.type = "item";
        q.target = BuiltInRegistries.ITEM.getKey(item).toString();
        q.item = item;
        
        if (withDeps && parent != null) {
            q.dependencies.add(parent.id);
        }
        
        // Координаты для красивого дерева:
        // X = порядковый номер * 2.0 (чтобы не накладывались друг на друга)
        // Y = глубина * -2.0 (чтобы дерево росло вниз)
        q.x = quests.size() * 2.0;
        q.y = depth * -2.0;
        
        quests.add(q);

        for (Item child : analysis.children.getOrDefault(item, Collections.emptyList())) {
            addItemQuest(child, q, quests, withDeps, analysis, visited, depth + 1);
        }
    }

    private static void addKillQuest(String entityId, List<QuestEntry> quests) {
        QuestEntry q = new QuestEntry();
        q.type = "kill";
        q.target = entityId;
        q.x = quests.size() * 2.0;
        q.y = 5.0; // Мобы будут располагаться отдельным рядом ниже/выше
        quests.add(q);
    }
}