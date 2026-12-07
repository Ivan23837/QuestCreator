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

        // 1. Мобы
        if (mode >= 2) {
            for (ResourceLocation entityId : BuiltInRegistries.ENTITY_TYPE.keySet()) {
                if (entityId.getNamespace().equals("minecraft")) continue;
                if (!selectedMods.contains(entityId.getNamespace())) continue;
                QuestEntry q = new QuestEntry();
                q.type = "kill";
                q.target = entityId.toString();
                quests.add(q);
            }
        }

        // 2. Предметы
        if (mode != 2) {
            if (mode == 3) {
                // Создаем квест для каждого уникального предмета
                for (Item item : analysis.allItems) {
                    QuestEntry q = new QuestEntry();
                    q.type = "item";
                    q.target = BuiltInRegistries.ITEM.getKey(item).toString();
                    q.item = item;
                    quests.add(q);
                    itemToQuest.put(item, q);
                }

                // Жестко прописываем ВСЕ зависимости
                if (dependencies) {
                    for (Item item : analysis.allItems) {
                        QuestEntry q = itemToQuest.get(item);
                        List<Item> parents = analysis.parents.get(item);
                        if (parents != null) {
                            for (Item parent : parents) {
                                QuestEntry p = itemToQuest.get(parent);
                                if (p != null) {
                                    q.dependencies.add(p.id);
                                }
                            }
                        }
                    }
                }
                
                layoutWeb(quests, analysis);
            } else {
                // Режим 1: Плоский список
                int i = 0;
                for (Item item : analysis.allItems) {
                    QuestEntry q = new QuestEntry();
                    q.type = "item";
                    q.target = BuiltInRegistries.ITEM.getKey(item).toString();
                    q.item = item;
                    q.x = (i % 10) * 3.0;
                    q.y = (i / 10) * -3.0;
                    quests.add(q);
                    i++;
                }
            }
        }

        writeSnbt(chapterName, quests);
    }

    // --- ПАУТИННАЯ РАСКЛАДКА ---
    private static void layoutWeb(List<QuestEntry> quests, RecipeAnalyzer.AnalysisResult analysis) {
        Map<Item, QuestEntry> itemToQuest = new HashMap<>();
        for (QuestEntry q : quests) if (q.item != null) itemToQuest.put(q.item, q);

        // Группируем в независимые "паутины" (компоненты связности)
        List<Set<Item>> components = new ArrayList<>();
        Set<Item> visited = new HashSet<>();
        for (Item item : analysis.allItems) {
            if (visited.contains(item)) continue;
            Set<Item> comp = new HashSet<>();
            Queue<Item> q = new LinkedList<>();
            q.add(item); visited.add(item); comp.add(item);
            while (!q.isEmpty()) {
                Item curr = q.poll();
                for (Item child : analysis.children.getOrDefault(curr, List.of())) {
                    if (visited.add(child)) { q.add(child); comp.add(child); }
                }
                for (Item parent : analysis.parents.getOrDefault(curr, List.of())) {
                    if (visited.add(parent)) { q.add(parent); comp.add(parent); }
                }
            }
            components.add(comp);
        }

        double globalOffsetX = 0;
        int[][] dirs = { {1, 0}, {1, 1}, {1, -1}, {0, 1}, {0, -1}, {-1, 0}, {-1, 1}, {-1, -1} };
        int[] opposite = {5, 7, 6, 4, 3, 0, 2, 1};
        double spacing = 4.0; // Увеличено, чтобы не было наложений

        for (Set<Item> comp : components) {
            // Находим корни компоненты (предметы без родителей внутри этой компоненты)
            List<Item> roots = new ArrayList<>();
            for (Item item : comp) {
                List<Item> parents = analysis.parents.get(item);
                boolean hasParentInComp = false;
                if (parents != null) {
                    for (Item p : parents) if (comp.contains(p)) hasParentInComp = true;
                }
                if (!hasParentInComp) roots.add(item);
            }
            if (roots.isEmpty()) roots.add(comp.iterator().next());
            roots.sort(Comparator.comparing(i -> BuiltInRegistries.ITEM.getKey(i).toString()));

            // Локальная сетка занятости для этой паутины
            Set<String> occupied = new HashSet<>();
            Map<Item, int[]> positions = new HashMap<>();

            for (Item root : roots) {
                if (positions.containsKey(root)) continue;
                positions.put(root, new int[]{0, 0});
                occupied.add("0,0");

                Queue<Object[]> queue = new LinkedList<>();
                queue.add(new Object[]{root, 0, 0, -1}); // item, x, y, prevDir

                while (!queue.isEmpty()) {
                    Object[] data = queue.poll();
                    Item curr = (Item) data[0];
                    int cx = (int) data[1];
                    int cy = (int) data[2];
                    int prevDir = (int) data[3];

                    List<Item> children = new ArrayList<>(analysis.children.getOrDefault(curr, List.of()));
                    children.sort(Comparator.comparing(i -> BuiltInRegistries.ITEM.getKey(i).toString()));

                    int dirStart = 0;
                    for (Item child : children) {
                        if (!itemToQuest.containsKey(child) || positions.containsKey(child)) continue;

                        boolean placed = false;
                        for (int i = 0; i < 8; i++) {
                            int d = (dirStart + i) % 8;
                            // Запрет идти назад
                            if (prevDir != -1 && d == opposite[prevDir]) continue;

                            int nx = cx + dirs[d][0];
                            int ny = cy + dirs[d][1];
                            int attempt = 1;
                            while (occupied.contains(nx + "," + ny) && attempt < 15) {
                                nx = cx + dirs[d][0] * (attempt + 1);
                                ny = cy + dirs[d][1] * (attempt + 1);
                                attempt++;
                            }

                            if (!occupied.contains(nx + "," + ny)) {
                                positions.put(child, new int[]{nx, ny});
                                occupied.add(nx + "," + ny);
                                queue.add(new Object[]{child, nx, ny, d});
                                dirStart = (d + 1) % 8;
                                placed = true;
                                break;
                            }
                        }
                        if (!placed) {
                            // Если совсем нет места, ставим далеко вправо
                            int nx = cx + 10; int ny = cy;
                            while (occupied.contains(nx + "," + ny)) nx++;
                            positions.put(child, new int[]{nx, ny});
                            occupied.add(nx + "," + ny);
                            queue.add(new Object[]{child, nx, ny, -1});
                        }
                    }
                }
            }

            // Применяем координаты и сдвигаем компоненту вправо
            double minX = Double.MAX_VALUE;
            double maxX = -Double.MAX_VALUE;
            for (Item item : comp) {
                int[] pos = positions.get(item);
                if (pos != null) {
                    minX = Math.min(minX, pos[0]);
                    maxX = Math.max(maxX, pos[0]);
                }
            }
            if (minX == Double.MAX_VALUE) { minX = 0; maxX = 0; }

            for (Item item : comp) {
                QuestEntry q = itemToQuest.get(item);
                if (q != null) {
                    int[] pos = positions.get(item);
                    if (pos != null) {
                        q.x = (pos[0] - minX + globalOffsetX) * spacing;
                        q.y = pos[1] * spacing;
                    } else {
                        q.x = globalOffsetX * spacing;
                        q.y = 0;
                    }
                }
            }
            globalOffsetX += (maxX - minX) + 5; // Отступ между разными паутинами
        }

        // Мобы в самом низу
        double killY = -20.0;
        int killCount = 0;
        for (QuestEntry q : quests) {
            if (q.item == null) {
                q.x = killCount * 3.0;
                q.y = killY;
                killCount++;
            }
        }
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