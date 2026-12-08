package com.example.ftbquestcreater;

import dev.ftb.mods.ftblibrary.util.NetworkHelper;
import dev.ftb.mods.ftbquests.net.SyncQuestsMessage;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.QuestObjectBase;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class QuestGenerator {

    /** @return количество созданных квестов */
    public static int generate(MinecraftServer server, String chapterTitle,
                               List<String> modIds, boolean withDependencies) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (file == null) throw new IllegalStateException("FTB Quests: серверный файл квестов не загружен.");

        LinkedHashSet<Item> itemSet = new LinkedHashSet<>();
        for (String modId : modIds) itemSet.addAll(ModScanner.getItemsForMod(modId));
        List<Item> items = new ArrayList<>(itemSet);
        if (items.isEmpty()) throw new IllegalArgumentException("Выбранные моды не содержат предметов.");

        Map<Item, Set<Item>> graph = withDependencies
                ? RecipeAnalyzer.buildDependencyGraph(server.overworld(), items)
                : Collections.emptyMap();
        List<Item> ordered = withDependencies ? topologicalSort(items, graph) : items;

        Map<Item, Integer> depth = new HashMap<>();
        if (withDependencies) {
            for (Item item : ordered) {
                int d = 0;
                for (Item dep : graph.getOrDefault(item, Collections.emptySet()))
                    d = Math.max(d, depth.getOrDefault(dep, 0) + 1);
                depth.put(item, d);
            }
        }
        Map<Integer, Integer> columnPerDepth = new HashMap<>();

        HolderLookup.Provider registries = server.registryAccess();
        String title = (chapterTitle == null || chapterTitle.isBlank()) ? "Generated Quests" : chapterTitle.trim();
        String filename = sanitizeFilename(title);

        Chapter chapter = new Chapter(file.newID(), file, file.getDefaultChapterGroup(), filename);
        applyIcon(chapter, new ItemStack(items.get(0)), registries, filename);
        chapter.setRawTitle(title);
        chapter.onCreated();

        Map<Item, Quest> itemToQuest = new HashMap<>();
        int index = 0;
        for (Item item : ordered) {
            Quest quest = new Quest(file.newID(), chapter);
            applyIcon(quest, new ItemStack(item), registries, null);
            quest.setRawTitle(new ItemStack(item).getHoverName().getString());
            quest.onCreated();

            if (withDependencies) {
                int d = depth.get(item);
                int col = columnPerDepth.merge(d, 1, Integer::sum) - 1;
                quest.setX(col * 2.0D);
                quest.setY(d * 2.0D);
            } else {
                quest.setX((index % 8) * 2.0D);
                quest.setY((index / 8) * 2.0D);
            }
            index++;

            ItemTask task = new ItemTask(file.newID(), quest);
            task.setStackAndCount(new ItemStack(item), 1);
            task.onCreated();
            itemToQuest.put(item, quest);
        }

        if (withDependencies) {
            for (Item item : ordered) {
                Quest quest = itemToQuest.get(item);
                for (Item dep : graph.getOrDefault(item, Collections.emptySet())) {
                    Quest depQuest = itemToQuest.get(dep);
                    if (depQuest != null) quest.addDependency(depQuest);
                }
            }
        }

        // Перезагрузка файла квестов (аналог /ftbquests reload) + пересборка ID-карты
        try {
            Path folder = file.getFolder();
            Files.createDirectories(folder.resolve("chapters"));
            Files.createDirectories(folder.resolve("lang"));
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось создать папки квестов: " + e.getMessage(), e);
        }
        file.markDirty();
        file.saveNow();
        file.load();
        file.refreshGui();

        NetworkHelper.sendToAll(server, new SyncQuestsMessage(file));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            file.getTranslationManager().sendTranslationsToPlayer(player);
        }
        return ordered.size();
    }

    private static String sanitizeFilename(String name) {
        String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_")
                .replaceAll("_+", "_").replaceAll("^_|_$", "");
        return s.isEmpty() ? "generated_chapter" : s;
    }

    private static void applyIcon(QuestObjectBase object, ItemStack stack,
                                  HolderLookup.Provider registries, String filename) {
        CompoundTag tag = new CompoundTag();
        tag.put("icon", stack.save(registries));
        if (filename != null) tag.putString("filename", filename);
        object.readData(tag, registries);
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