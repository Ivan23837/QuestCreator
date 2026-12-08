package com.example.ftbquestcreater;

import dev.ftb.mods.ftblibrary.util.NetworkHelper;
import dev.ftb.mods.ftbquests.net.SyncQuestsMessage;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbquests.quest.translation.TranslationKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

public class QuestGenerator {

    private static final double SPACING = 2.0D;
    private static final double GRID_GAP = 4.0D; // зазор между блоком одиночек и пирамидой

    /** @return количество созданных квестов */
    public static int generate(MinecraftServer server, String chapterTitle,
                               List<String> modIds, boolean withDependencies) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (file == null) throw new IllegalStateException("FTB Quests: серверный файл квестов не загружен.");

        try {
            Path folder = file.getFolder();
            Files.createDirectories(folder.resolve("chapters"));
            Files.createDirectories(folder.resolve("lang"));
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось создать папки квестов: " + e.getMessage(), e);
        }

        LinkedHashSet<Item> itemSet = new LinkedHashSet<>();
        for (String modId : modIds) itemSet.addAll(ModScanner.getItemsForMod(modId));
        List<Item> items = new ArrayList<>(itemSet);
        if (items.isEmpty()) throw new IllegalArgumentException("Выбранные моды не содержат предметов.");

        Map<Item, Set<Item>> graph = withDependencies
                ? RecipeAnalyzer.buildDependencyGraph(server.overworld(), items)
                : Collections.emptyMap();

        // Раскладка и порядок создания
        List<Item> allOrdered;
        Map<Item, double[]> pos = new HashMap<>();

        if (!withDependencies) {
            // Режим "все предметы": простая сетка 8 в ряд
            allOrdered = items;
            int i = 0;
            for (Item it : items) {
                pos.put(it, new double[]{(i % 8) * SPACING, (i / 8) * SPACING});
                i++;
            }
        } else {
            // Кто на кого влияет: dependents = те, от которых что-то крафтится
            Set<Item> dependents = new HashSet<>();
            for (Item it : items)
                for (Item dep : graph.getOrDefault(it, Collections.emptySet()))
                    dependents.add(dep);

            // Одиночки: ни зависимостей, ни последователей -> отдельный блок слева
            List<Item> isolated = new ArrayList<>();
            List<Item> connected = new ArrayList<>();
            for (Item it : items) {
                if (graph.getOrDefault(it, Collections.emptySet()).isEmpty() && !dependents.contains(it))
                    isolated.add(it);
                else connected.add(it);
            }

            // Блок одиночек слева: сетка 8 в ряд
            int gi = 0;
            for (Item it : isolated) {
                pos.put(it, new double[]{(gi % 8) * SPACING, (gi / 8) * SPACING});
                gi++;
            }

            // Пирамида справа от блока одиночек
            double pyramidOffsetX = isolated.isEmpty() ? 0.0D : (8 * SPACING + GRID_GAP);
            List<Item> orderedConnected = topologicalSort(connected, graph);

            Map<Item, Integer> depth = new HashMap<>();
            for (Item item : orderedConnected) {
                int d = 0;
                for (Item dep : graph.getOrDefault(item, Collections.emptySet()))
                    d = Math.max(d, depth.getOrDefault(dep, 0) + 1);
                depth.put(item, d);
            }
            Map<Integer, Integer> columnPerDepth = new HashMap<>();
            for (Item item : orderedConnected) {
                int d = depth.get(item);
                int col = columnPerDepth.merge(d, 1, Integer::sum) - 1;
                pos.put(item, new double[]{pyramidOffsetX + col * SPACING, d * SPACING});
            }

            allOrdered = new ArrayList<>(isolated);
            allOrdered.addAll(orderedConnected);
        }

        String title = (chapterTitle == null || chapterTitle.isBlank()) ? "Generated Quests" : chapterTitle.trim();
        String filename = sanitizeFilename(title);

        // Глава: только имя из GUI (во все локали). Иконку НЕ задаём.
        Chapter chapter = new Chapter(file.newID(), file, file.getDefaultChapterGroup(), filename);
        chapter.onCreated();
        writeChapterTitle(file, chapter, title, server);

        Map<Item, Quest> itemToQuest = new HashMap<>();
        for (Item item : allOrdered) {
            Quest quest = new Quest(file.newID(), chapter);
            // Иконку и название квеста НЕ задаём — FTB возьмёт их из задач.
            quest.onCreated();

            double[] c = pos.get(item);
            quest.setX(c[0]);
            quest.setY(c[1]);

            ItemTask task = new ItemTask(file.newID(), quest);
            task.setStackAndCount(new ItemStack(item), 1);
            task.onCreated();
            itemToQuest.put(item, quest);
        }

        if (withDependencies) {
            for (Item item : allOrdered) {
                Quest quest = itemToQuest.get(item);
                for (Item dep : graph.getOrDefault(item, Collections.emptySet())) {
                    Quest depQuest = itemToQuest.get(dep);
                    if (depQuest != null) quest.addDependency(depQuest);
                }
            }
        }

        // Перезагрузка файла квестов (аналог reload) + пересборка ID-карты
        file.markDirty();
        file.saveNow();
        file.load();
        file.refreshGui();

        // Синхронизация с онлайн-игроками
        NetworkHelper.sendToAll(server, new SyncQuestsMessage(file));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            file.getTranslationManager().sendTranslationsToPlayer(player);
        }
        return allOrdered.size();
    }

    /** Пишем название главы во все известные локали, чтобы не было красной подсветки в редакторе. */
    private static void writeChapterTitle(ServerQuestFile file, Chapter chapter, String title, MinecraftServer server) {
        Set<String> locales = new LinkedHashSet<>();
        locales.add("en_us");
        locales.add(file.getFallbackLocale());
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            locales.add(p.clientInformation().language());
        }
        Path langDir = file.getFolder().resolve("lang");
        if (Files.isDirectory(langDir)) {
            try (Stream<Path> s = Files.list(langDir)) {
                s.forEach(p -> {
                    String n = p.getFileName().toString();
                    if (n.endsWith(".snbt")) locales.add(n.substring(0, n.length() - 5));
                });
            } catch (IOException ignored) {
            }
        }
        for (String locale : locales) {
            file.getTranslationManager().addTranslation(chapter, locale, TranslationKey.TITLE, title);
        }
    }

    private static String sanitizeFilename(String name) {
        String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_")
                .replaceAll("_+", "_").replaceAll("^_|_$", "");
        return s.isEmpty() ? "generated_chapter" : s;
    }

    private static List<Item> topologicalSort(List<Item> nodes, Map<Item, Set<Item>> graph) {
        List<Item> result = new ArrayList<>();
        Set<Item> visited = new HashSet<>();
        Set<Item> visiting = new LinkedHashSet<>();
        for (Item node : nodes) if (!visited.contains(node)) dfs(node, graph, visited, visiting, result);
        return result;
    }

    private static void dfs(Item node, Map<Item, Set<Item>> graph,
                            Set<Item> visited, Set<Item> visiting, List<Item> result) {
        if (visited.contains(node) || visiting.contains(node)) return;
        visiting.add(node);
        for (Item dep : graph.getOrDefault(node, Collections.emptySet())) dfs(dep, graph, visited, visiting, result);
        visiting.remove(node);
        visited.add(node);
        result.add(node);
    }
}