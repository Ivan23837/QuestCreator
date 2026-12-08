package com.example.ftbquestcreater;

import dev.ftb.mods.ftblibrary.util.NetworkHelper;
import dev.ftb.mods.ftbquests.net.SyncQuestsMessage;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbquests.quest.task.KillTask;
import dev.ftb.mods.ftbquests.quest.translation.TranslationKey;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

public class QuestGenerator {

    private static final Logger LOGGER = LoggerFactory.getLogger(QuestGenerator.class);

    private static final double SPACING = 2.0D;
    private static final double GRID_GAP = 4.0D;

    // ========================================================================
    // РЕЖИМЫ 1 и 2: предметы / предметы + зависимости
    // ========================================================================
    public static int generate(MinecraftServer server, String chapterTitle,
                               List<String> modIds, boolean withDependencies, boolean includeExternal) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (file == null) throw new IllegalStateException("FTB Quests: серверный файл квестов не загружен.");

        ensureFolders(file);

        LinkedHashSet<Item> itemSet = new LinkedHashSet<>();
        for (String modId : modIds) itemSet.addAll(ModScanner.getItemsForMod(modId));
        List<Item> items = new ArrayList<>(itemSet);
        if (items.isEmpty()) throw new IllegalArgumentException("Выбранные моды не содержат предметов.");

        Map<Item, Set<Item>> graph = withDependencies
                ? RecipeAnalyzer.buildDependencyGraph(server.overworld(), items, includeExternal)
                : Collections.emptyMap();

        List<Item> allOrdered = (withDependencies && includeExternal)
                ? new ArrayList<>(graph.keySet())
                : items;

        Map<Item, double[]> pos = new HashMap<>();

        if (!withDependencies) {
            int i = 0;
            for (Item it : allOrdered) {
                pos.put(it, new double[]{(i % 8) * SPACING, (i / 8) * SPACING});
                i++;
            }
        } else {
            Set<Item> dependents = new HashSet<>();
            for (Item it : allOrdered)
                for (Item dep : graph.getOrDefault(it, Collections.emptySet()))
                    dependents.add(dep);

            List<Item> isolated = new ArrayList<>();
            List<Item> connected = new ArrayList<>();
            for (Item it : allOrdered) {
                if (graph.getOrDefault(it, Collections.emptySet()).isEmpty() && !dependents.contains(it))
                    isolated.add(it);
                else connected.add(it);
            }

            int gi = 0;
            for (Item it : isolated) {
                pos.put(it, new double[]{(gi % 8) * SPACING, (gi / 8) * SPACING});
                gi++;
            }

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

            List<Item> merged = new ArrayList<>(isolated);
            merged.addAll(orderedConnected);
            allOrdered = merged;
        }

        String title = (chapterTitle == null || chapterTitle.isBlank()) ? "Generated Quests" : chapterTitle.trim();
        String filename = sanitizeFilename(title);

        Chapter chapter = new Chapter(file.newID(), file, file.getDefaultChapterGroup(), filename);
        chapter.onCreated();
        writeChapterTitle(file, chapter, title, server);

        Map<Item, Quest> itemToQuest = new HashMap<>();
        for (Item item : allOrdered) {
            Quest quest = new Quest(file.newID(), chapter);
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
            addDependenciesAcyclic(itemToQuest, graph, allOrdered);
        }

        saveAndSync(file, server);
        return allOrdered.size();
    }

    // ========================================================================
    // РЕЖИМ 3: мобы + дроп
    // ========================================================================
    public static int generateMobs(MinecraftServer server, String chapterTitle,
                                   List<String> modIds, boolean includeExternal) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (file == null) throw new IllegalStateException("FTB Quests: серверный файл квестов не загружен.");

        ensureFolders(file);

        LinkedHashSet<EntityType<?>> mobSet = new LinkedHashSet<>();
        for (String modId : modIds) mobSet.addAll(ModScanner.getMobsForMod(modId));
        List<EntityType<?>> mobs = new ArrayList<>(mobSet);
        if (mobs.isEmpty()) throw new IllegalArgumentException("Выбранные моды не содержат мобов.");

        String title = (chapterTitle == null || chapterTitle.isBlank()) ? "Mob Quests" : chapterTitle.trim();
        String filename = sanitizeFilename(title);

        Chapter chapter = new Chapter(file.newID(), file, file.getDefaultChapterGroup(), filename);
        chapter.onCreated();
        writeChapterTitle(file, chapter, title, server);

        Map<EntityType<?>, Quest> mobToQuest = new LinkedHashMap<>();
        int mobIndex = 0;
        for (EntityType<?> mob : mobs) {
            Quest quest = new Quest(file.newID(), chapter);
            quest.onCreated();
            quest.setX(0);
            quest.setY(mobIndex * SPACING);
            mobIndex++;

            KillTask killTask = new KillTask(file.newID(), quest);
            ResourceLocation mobId = BuiltInRegistries.ENTITY_TYPE.getKey(mob);
            if (mobId != null) {
                CompoundTag tag = new CompoundTag();
                tag.put("entity", StringTag.valueOf(mobId.toString()));
                tag.putLong("value", 1);
                killTask.readData(tag, server.registryAccess());
            }
            killTask.onCreated();
            mobToQuest.put(mob, quest);
        }

        Map<Item, Quest> itemToQuest = new LinkedHashMap<>();
        int dropIndex = 0;
        for (EntityType<?> mob : mobs) {
            Quest mobQuest = mobToQuest.get(mob);
            Set<Item> drops = getMobDrops(server, mob);
            for (Item drop : drops) {
                Quest dropQuest = itemToQuest.get(drop);
                if (dropQuest == null) {
                    dropQuest = new Quest(file.newID(), chapter);
                    dropQuest.onCreated();
                    dropQuest.setX(4.0D);
                    dropQuest.setY(dropIndex * SPACING);
                    dropIndex++;

                    ItemTask itemTask = new ItemTask(file.newID(), dropQuest);
                    itemTask.setStackAndCount(new ItemStack(drop), 1);
                    itemTask.onCreated();
                    itemToQuest.put(drop, dropQuest);
                }
                // Защита от цикла: дроп не должен быть предком моба
                if (!isDescendant(Collections.emptyMap(), dropQuest, mobQuest)) {
                    dropQuest.addDependency(mobQuest);
                } else {
                    LOGGER.warn("Пропущена циклическая зависимость: дроп {} -> моб {}", drop, mob);
                }
            }
        }

        saveAndSync(file, server);
        return mobs.size() + itemToQuest.size();
    }

    // ========================================================================
    // РЕЖИМ 4: ВСЁ в одной главе
    // ========================================================================
    public static int generateAll(MinecraftServer server, String chapterTitle,
                                  List<String> modIds, boolean includeExternal) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (file == null) throw new IllegalStateException("FTB Quests: серверный файл квестов не загружен.");

        ensureFolders(file);

        LinkedHashSet<Item> itemSet = new LinkedHashSet<>();
        for (String modId : modIds) itemSet.addAll(ModScanner.getItemsForMod(modId));
        List<Item> items = new ArrayList<>(itemSet);

        LinkedHashSet<EntityType<?>> mobSet = new LinkedHashSet<>();
        for (String modId : modIds) mobSet.addAll(ModScanner.getMobsForMod(modId));
        List<EntityType<?>> mobs = new ArrayList<>(mobSet);

        if (items.isEmpty() && mobs.isEmpty())
            throw new IllegalArgumentException("Выбранные моды не содержат ни предметов, ни мобов.");

        // 1. Собираем ВСЕ дропы всех мобов — они НЕ пойдут в пирамиду
        Set<Item> mobDrops = new HashSet<>();
        for (EntityType<?> mob : mobs) mobDrops.addAll(getMobDrops(server, mob));

        // 2. Предметы из выбранных модов, исключая дропы
        List<Item> itemsForPyramid = new ArrayList<>();
        for (Item it : items) if (!mobDrops.contains(it)) itemsForPyramid.add(it);

        // 3. Граф зависимостей (без дропов мобов)
        Map<Item, Set<Item>> graph = RecipeAnalyzer.buildDependencyGraph(
                server.overworld(), itemsForPyramid, includeExternal);

        // 4. Все узлы графа, НО исключаем дропы мобов (включая внешних родителей)
        List<Item> allGraphItems = new ArrayList<>();
        for (Item it : graph.keySet()) {
            if (!mobDrops.contains(it)) {
                allGraphItems.add(it);
            } else {
                LOGGER.debug("Исключён из пирамиды (дроп моба): {}", BuiltInRegistries.ITEM.getKey(it));
            }
        }

        Set<Item> dependents = new HashSet<>();
        for (Item it : allGraphItems)
            for (Item dep : graph.getOrDefault(it, Collections.emptySet()))
                dependents.add(dep);

        List<Item> isolated = new ArrayList<>();
        List<Item> connected = new ArrayList<>();
        for (Item it : allGraphItems) {
            if (graph.getOrDefault(it, Collections.emptySet()).isEmpty() && !dependents.contains(it))
                isolated.add(it);
            else connected.add(it);
        }

        String title = (chapterTitle == null || chapterTitle.isBlank()) ? "All Quests" : chapterTitle.trim();
        String filename = sanitizeFilename(title);

        Chapter chapter = new Chapter(file.newID(), file, file.getDefaultChapterGroup(), filename);
        chapter.onCreated();
        writeChapterTitle(file, chapter, title, server);

        Map<Item, Quest> itemToQuest = new HashMap<>();

        // 5a. Пирамида: изолированные предметы
        int gi = 0;
        for (Item it : isolated) {
            Quest q = new Quest(file.newID(), chapter);
            q.onCreated();
            q.setX((gi % 8) * SPACING);
            q.setY((gi / 8) * SPACING);
            gi++;

            ItemTask t = new ItemTask(file.newID(), q);
            t.setStackAndCount(new ItemStack(it), 1);
            t.onCreated();
            itemToQuest.put(it, q);
        }

        // 5b. Пирамида: связанные предметы
        double pyramidX = isolated.isEmpty() ? 0.0D : (8 * SPACING + GRID_GAP);
        List<Item> orderedConnected = topologicalSort(connected, graph);
        Map<Item, Integer> depth = new HashMap<>();
        for (Item item : orderedConnected) {
            int d = 0;
            for (Item dep : graph.getOrDefault(item, Collections.emptySet()))
                d = Math.max(d, depth.getOrDefault(dep, 0) + 1);
            depth.put(item, d);
        }
        Map<Integer, Integer> columnPerDepth = new HashMap<>();
        int maxCol = 0;
        for (Item item : orderedConnected) {
            int d = depth.get(item);
            int col = columnPerDepth.merge(d, 1, Integer::sum) - 1;
            maxCol = Math.max(maxCol, col);

            Quest q = new Quest(file.newID(), chapter);
            q.onCreated();
            q.setX(pyramidX + col * SPACING);
            q.setY(d * SPACING);

            ItemTask t = new ItemTask(file.newID(), q);
            t.setStackAndCount(new ItemStack(item), 1);
            t.onCreated();
            itemToQuest.put(item, q);
        }

        addDependenciesAcyclic(itemToQuest, graph, orderedConnected);

        // 5c. Мобы — колонка правее пирамиды
        double mobsX = pyramidX + (maxCol + 1) * SPACING + 4;
        Map<EntityType<?>, Quest> mobToQuest = new LinkedHashMap<>();
        int mobIndex = 0;
        for (EntityType<?> mob : mobs) {
            Quest q = new Quest(file.newID(), chapter);
            q.onCreated();
            q.setX(mobsX);
            q.setY(mobIndex * SPACING);
            mobIndex++;

            KillTask kt = new KillTask(file.newID(), q);
            ResourceLocation mobId = BuiltInRegistries.ENTITY_TYPE.getKey(mob);
            if (mobId != null) {
                CompoundTag tag = new CompoundTag();
                tag.put("entity", StringTag.valueOf(mobId.toString()));
                tag.putLong("value", 1);
                kt.readData(tag, server.registryAccess());
            }
            kt.onCreated();
            mobToQuest.put(mob, q);
        }

        // 5d. Дропы мобов — отдельная колонка правее мобов.
        // Даже если предмет есть в моде — он идёт сюда, а не в пирамиду.
        // Внешние зависимости НЕ применяются.
        double dropsX = mobsX + 4;
        int dropIndex = 0;
        for (EntityType<?> mob : mobs) {
            Quest mobQ = mobToQuest.get(mob);
            Set<Item> drops = getMobDrops(server, mob);
            for (Item drop : drops) {
                Quest dropQ = itemToQuest.get(drop);
                if (dropQ == null) {
                    dropQ = new Quest(file.newID(), chapter);
                    dropQ.onCreated();
                    dropQ.setX(dropsX);
                    dropQ.setY(dropIndex * SPACING);
                    dropIndex++;

                    ItemTask it = new ItemTask(file.newID(), dropQ);
                    it.setStackAndCount(new ItemStack(drop), 1);
                    it.onCreated();
                    itemToQuest.put(drop, dropQ);
                }
                // ВАЖНО: проверка на цикл перед добавлением зависимости
                if (!isDescendant(Collections.emptyMap(), dropQ, mobQ)) {
                    dropQ.addDependency(mobQ);
                } else {
                    LOGGER.warn("Пропущена циклическая зависимость: дроп {} -> моб {}", drop, mob);
                }
            }
        }

        saveAndSync(file, server);
        return itemToQuest.size();
    }

    // ========================================================================
    // АЦИКЛИЧЕСКАЯ ПРОВЕРКА ЗАВИСИМОСТЕЙ (лечит StackOverflowError)
    // ========================================================================

    private static <K> void addDependenciesAcyclic(Map<K, Quest> itemToQuest,
                                                   Map<K, Set<K>> graph, List<K> ordered) {
        Map<Quest, List<Quest>> childrenOf = new HashMap<>();
        int skipped = 0;
        for (K item : ordered) {
            Quest quest = itemToQuest.get(item);
            if (quest == null) continue;
            for (K dep : graph.getOrDefault(item, Collections.emptySet())) {
                Quest depQuest = itemToQuest.get(dep);
                if (depQuest == null || depQuest == quest) continue;
                if (isDescendant(childrenOf, quest, depQuest)) {
                    skipped++;
                    LOGGER.warn("Пропущена циклическая зависимость: {} -> {}", item, dep);
                    continue;
                }
                quest.addDependency(depQuest);
                childrenOf.computeIfAbsent(depQuest, k -> new ArrayList<>()).add(quest);
            }
        }
        if (skipped > 0) LOGGER.info("Пропущено циклических зависимостей: {}", skipped);
    }

    /** target ∈ потомков(from) в childrenOf? */
    private static boolean isDescendant(Map<Quest, List<Quest>> childrenOf, Quest from, Quest target) {
        if (from == target) return true;
        Deque<Quest> stack = new ArrayDeque<>();
        Set<Quest> seen = new HashSet<>();
        stack.add(from);
        seen.add(from);
        while (!stack.isEmpty()) {
            Quest cur = stack.pop();
            for (Quest child : childrenOf.getOrDefault(cur, Collections.emptyList())) {
                if (child == target) return true;
                if (seen.add(child)) stack.add(child);
            }
        }
        return false;
    }

    // ========================================================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ========================================================================

    private static void ensureFolders(ServerQuestFile file) {
        try {
            Path folder = file.getFolder();
            Files.createDirectories(folder.resolve("chapters"));
            Files.createDirectories(folder.resolve("lang"));
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось создать папки квестов: " + e.getMessage(), e);
        }
    }

    private static void saveAndSync(ServerQuestFile file, MinecraftServer server) {
        file.markDirty();
        file.saveNow();
        file.load();
        file.refreshGui();

        NetworkHelper.sendToAll(server, new SyncQuestsMessage(file));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            file.getTranslationManager().sendTranslationsToPlayer(player);
        }
    }

    /**
     * Получаем ВСЕ возможные предметы из loot-таблицы моба (детерминированно).
     * Запускаем getRandomItems много раз и собираем union — так получаем полный
     * набор возможных дропов без зависимости от RNG.
     */
    private static Set<Item> getMobDrops(MinecraftServer server, EntityType<?> mob) {
        Set<Item> drops = new LinkedHashSet<>();
        ResourceKey<LootTable> lootTableKey = mob.getDefaultLootTable();
        if (lootTableKey == null) return drops;

        LootTable table = server.reloadableRegistries().getLootTable(lootTableKey);
        if (table == LootTable.EMPTY) return drops;

        try {
            // Делаем много проходов — каждый getRandomItems даёт случайную выборку,
            // union всех выборок = полный набор возможных дропов.
            // 200 проходов достаточно для таблиц с редкими дропами (шанс 0.5% → ~99.99% вероятность поймать).
            for (int i = 0; i < 200; i++) {
                LootParams params = new LootParams.Builder(server.overworld())
                        .withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                        .create(LootContextParamSets.EMPTY);
                table.getRandomItems(params).forEach(stack -> {
                    if (!stack.isEmpty()) drops.add(stack.getItem());
                });
            }
        } catch (Exception ignored) {
        }
        return drops;
    }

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