package com.example.questcreator.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ModListWidget extends ObjectSelectionList<ModListWidget.ModEntry> {
    private final Set<String> selectedMods = new HashSet<>();
    private String filter = "";

    public ModListWidget(Minecraft mc, int width, int height, int y, int itemHeight) {
        super(mc, width, height, y, itemHeight);
        rebuild();
    }

    public Set<String> getSelectedMods() {
        return selectedMods;
    }

    public void setFilter(String text) {
        String newFilter = (text == null) ? "" : text.toLowerCase().trim();
        if (newFilter.equals(this.filter)) return;
        this.filter = newFilter;
        rebuild();
    }

    private void rebuild() {
        clearEntries();
        List<IModInfo> mods = new ArrayList<>();
        
        for (IModInfo mod : ModList.get().getMods()) {
            String id = mod.getModId();
            // Пропускаем стандартные моды
            if (id.equals("minecraft") || id.equals("neoforge")) continue;
            
            // Проверка на дубликаты (Jar-in-Jar)
            if (mods.stream().anyMatch(m -> m.getModId().equals(id))) continue;
            
            // Фильтрация по поиску
            if (!filter.isEmpty()) {
                String name = mod.getDisplayName() == null ? "" : mod.getDisplayName().toLowerCase();
                if (!id.toLowerCase().contains(filter) && !name.contains(filter)) continue;
            }
            mods.add(mod);
        }
        
        // Сортировка по отображаемому имени (A -> Z)
        mods.sort(Comparator.comparing((IModInfo m) -> m.getDisplayName().toLowerCase()));
        
        for (IModInfo mod : mods) {
            addEntry(new ModEntry(mod));
        }
        setScrollAmount(0);
    }

    public class ModEntry extends ObjectSelectionList.Entry<ModEntry> {
        private final String modId;
        private final String displayName;
        private final ResourceLocation logo;
        private boolean selected;

        public ModEntry(IModInfo mod) {
            this.modId = mod.getModId();
            // getDisplayName() в NeoForge 1.21.1 возвращает String, поэтому .getString() не нужен
            this.displayName = mod.getDisplayName() == null ? mod.getModId() : mod.getDisplayName();
            this.logo = ModLogoCache.getLogo(modId);
            this.selected = selectedMods.contains(modId);
        }

        @Override
        public void render(GuiGraphics gg, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean hovering, float partialTick) {
            Minecraft mc = Minecraft.getInstance();
            int x = left + 2;
            int y = top + 2;

            // 1. Чекбокс
            gg.drawString(mc.font, selected ? "[x]" : "[ ]", x, y + 3, 0xFFFFFF, false);

            // 2. Логотип (16x16) или серый плейсхолдер
            if (logo != null) {
                gg.blit(logo, x + 16, y, 0, 0, 16, 16, 16, 16);
            } else {
                gg.fill(x + 16, y, x + 32, y + 16, 0xFF444444);
            }

            // 3. Название мода и его ID
            gg.drawString(mc.font, displayName, x + 36, y + 2, 0xFFFFFF, false);
            gg.drawString(mc.font, modId, x + 36, y + 11, 0xAAAAAA, false);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            // Переключение состояния галочки
            selected = !selected;
            if (selected) {
                selectedMods.add(modId);
            } else {
                selectedMods.remove(modId);
            }
            return true;
        }

        @Override
        public Component getNarration() {
            return Component.literal(displayName);
        }
    }
}