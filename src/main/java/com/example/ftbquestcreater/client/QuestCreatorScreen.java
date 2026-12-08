package com.example.ftbquestcreater.client;

import com.example.ftbquestcreater.network.GenerateQuestsPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

public class QuestCreatorScreen extends Screen {

    private static final int ROW_H = 24;

    // палитра проекта: глубокий индиго-фон + электрик/маджента/кислотный акцент
    private static final int BG_TOP = 0xFF0B0E1A;
    private static final int BG_BOTTOM = 0xFF141B30;
    private static final int PANEL = 0xF2171D31;
    private static final int PANEL_EDGE = 0xFF2C3A5E;
    private static final int INSET = 0xFF101527;
    private static final int ACCENT = 0xFF3B82F6;
    private static final int ACCENT_SOFT = 0xFF7FB4FF;
    private static final int MAGENTA = 0xFFD946EF;
    private static final int LIME = 0xFFA3E635;
    private static final int TEXT = 0xFFE8ECF8;
    private static final int TEXT_DIM = 0xFF93A0BD;
    private static final int DANGER = 0xFFFF6B6B;

    private record ModRow(String modId, String name, ItemStack icon, int count) {}

    private boolean withDeps = false;
    private final List<ModRow> rows = new ArrayList<>();
    private final Set<String> selected = new LinkedHashSet<>();
    private EditBox titleBox;
    private Button createButton;
    private int scroll = 0;
    private boolean busy = false;
    private String status = "";
    private int statusColor = TEXT_DIM;

    private int leftX, leftW, rightX, rightW, top, bottom, listY, listH;

    public QuestCreatorScreen() { super(Component.literal("FTB Quest Creator")); }

    /** Убираем ванильный блюр/фон полностью — фон рисуем сами, непрозрачный. */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // no-op: иначе blur применяется поверх уже нарисованных панелей
    }

    @Override
    protected void init() {
        leftX = 20; leftW = width / 2 - 30;
        rightX = width / 2 + 10; rightW = width - 20 - rightX;
        top = 44; bottom = height - 56;
        listY = top + 26; listH = bottom - listY - 10;

        titleBox = new EditBox(font, leftX + 12, top + 120, leftW - 24, 18, Component.literal("Название главы"));
        titleBox.setMaxLength(64);
        titleBox.setValue("My Quests");
        titleBox.setTextColor(TEXT);
        addRenderableWidget(titleBox);

        createButton = Button.builder(Component.literal("Создать квесты"), b -> onCreate())
                .bounds(width / 2 - 90, height - 40, 180, 20).build();
        createButton.active = false;
        addRenderableWidget(createButton);

        buildRows();
    }

    private void buildRows() {
        rows.clear();
        Map<String, Integer> counts = new HashMap<>();
        Map<String, ItemStack> icons = new HashMap<>();
        for (ResourceLocation rl : BuiltInRegistries.ITEM.keySet()) {
            String ns = rl.getNamespace();
            counts.merge(ns, 1, Integer::sum);
            icons.putIfAbsent(ns, new ItemStack(BuiltInRegistries.ITEM.get(rl)));
        }
        for (var info : ModList.get().getMods()) {
            String id = info.getModId();
            if (id.equals("minecraft") || id.equals("neoforge")) continue;
            Integer count = counts.get(id);
            if (count == null || count == 0) continue;
            rows.add(new ModRow(id, info.getDisplayName(), icons.get(id), count));
        }
        rows.sort(Comparator.comparing(r -> r.name().toLowerCase(Locale.ROOT)));
    }

    private int maxScroll() { return Math.max(0, rows.size() * ROW_H - listH); }

    private int selectedItemCount() {
        int n = 0;
        for (ModRow r : rows) if (selected.contains(r.modId())) n += r.count();
        return n;
    }

    // ------------------------------------------------------------------ render

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        drawBackdrop(g);
        drawHeader(g);
        drawPanel(g, leftX, top, leftW, bottom - top);
        drawPanel(g, rightX, top, rightW, bottom - top);
        drawLeftColumn(g, mouseX, mouseY);
        drawModList(g, mouseX, mouseY);
        drawFooter(g, mouseX, mouseY);
        super.render(g, mouseX, mouseY, partialTick); // только виджеты, фон уже наш
    }

    private void drawBackdrop(GuiGraphics g) {
        g.fillGradient(0, 0, width, height, BG_TOP, BG_BOTTOM);
        // сетка
        for (int x = 0; x < width; x += 28) g.fill(x, 0, x + 1, height, 0x07FFFFFF);
        for (int y = 0; y < height; y += 28) g.fill(0, y, width, y + 1, 0x07FFFFFF);
        // цветные засветки по углам
        g.fillGradient(0, 0, width / 2, height / 2, 0x2A3B82F6, 0x00000000);
        g.fillGradient(width / 2, height / 2, width, height, 0x22D946EF, 0x00000000);
        // виньетка
        g.fillGradient(0, 0, width, 26, 0x66000000, 0x00000000);
        g.fillGradient(0, height - 26, width, height, 0x00000000, 0x66000000);
        // верхняя акцентная линия
        g.fillGradient(0, 0, width / 2, 2, ACCENT, MAGENTA);
        g.fillGradient(width / 2, 0, width, 2, MAGENTA, LIME);
    }

    private void drawHeader(GuiGraphics g) {
        g.fill(leftX, 12, leftX + 16, 28, ACCENT);
        g.fill(leftX + 3, 15, leftX + 7, 19, 0xFF0B0E1A);
        g.fill(leftX + 9, 15, leftX + 13, 19, 0xFF0B0E1A);
        g.fill(leftX + 3, 21, leftX + 13, 25, 0xFF0B0E1A);
        g.drawString(font, "FTB QUEST CREATOR", leftX + 24, 13, TEXT);
        g.drawString(font, "генерация глав по предметам модов", leftX + 24, 23, TEXT_DIM);
        String tag = "v1.0";
        g.drawString(font, tag, width - 20 - font.width(tag), 18, TEXT_DIM);
    }

    private void drawPanel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x, y, x + w, y + 1, PANEL_EDGE);
        g.fill(x, y + h - 1, x + w, y + h, PANEL_EDGE);
        g.fill(x, y, x + 1, y + h, PANEL_EDGE);
        g.fill(x + w - 1, y, x + w, y + h, PANEL_EDGE);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + 3, 0x333B82F6, 0x00000000);
    }

    private void drawLeftColumn(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, "РЕЖИМ ГЕНЕРАЦИИ", leftX + 12, top + 10, ACCENT_SOFT);
        drawModeCard(g, mouseX, mouseY, leftX + 10, top + 26, leftW - 20, 26, false,
                "Все предметы", "без зависимостей");
        drawModeCard(g, mouseX, mouseY, leftX + 10, top + 58, leftW - 20, 26, true,
                "Все предметы + зависимости", "цепочки крафтов");
        g.drawString(font, withDeps ? "Квесты свяжутся по рецептам крафта" : "Каждый предмет — отдельный квест",
                leftX + 12, top + 92, TEXT_DIM);
        g.drawString(font, "НАЗВАНИЕ ГЛАВЫ", leftX + 12, top + 108, ACCENT_SOFT);
        g.fill(leftX + 10, top + 118, leftX + leftW - 10, top + 140, INSET);
    }

    private void drawModeCard(GuiGraphics g, int mouseX, int mouseY, int x, int y, int w, int h,
                              boolean depsMode, String label, String sub) {
        boolean active = withDeps == depsMode;
        boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        if (active) {
            g.fillGradient(x, y, x + w, y + h, 0xFF2B4E8F, 0xFF20305C);
            g.fill(x, y, x + 2, y + h, ACCENT);
            g.fill(x, y, x + w, y + 1, ACCENT_SOFT);
        } else {
            g.fill(x, y, x + w, y + h, hover ? 0xFF232B45 : INSET);
            g.fill(x, y, x + w, y + 1, PANEL_EDGE);
        }
        // радиоточка
        int cx = x + 10, cy = y + h / 2;
        g.fill(cx - 4, cy - 4, cx + 4, cy + 4, active ? ACCENT : 0xFF3A4668);
        g.fill(cx - 2, cy - 2, cx + 2, cy + 2, active ? 0xFF0B0E1A : 0xFF101527);
        String text = font.plainSubstrByWidth(label, w - 30);
        g.drawString(font, text, x + 22, y + 5, active ? TEXT : TEXT_DIM);
        g.drawString(font, sub, x + 22, y + 15, active ? ACCENT_SOFT : 0xFF6B7694);
    }

    private void drawModList(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, "МОДЫ", rightX + 12, top + 10, ACCENT_SOFT);
        String badge = "выбрано: " + selected.size();
        int bw = font.width(badge) + 10;
        g.fill(rightX + rightW - 12 - bw, top + 7, rightX + rightW - 12, top + 18, 0xFF20305C);
        g.drawString(font, badge, rightX + rightW - 12 - bw + 5, top + 10, ACCENT_SOFT);

        g.enableScissor(rightX + 1, listY, rightX + rightW - 1, listY + listH);
        for (int i = 0; i < rows.size(); i++) {
            int y = listY + i * ROW_H - scroll;
            if (y + ROW_H < listY || y > listY + listH) continue;
            ModRow row = rows.get(i);
            boolean sel = selected.contains(row.modId());
            boolean hover = mouseX >= rightX && mouseX <= rightX + rightW && mouseY >= y && mouseY < y + ROW_H;
            if (hover) g.fill(rightX + 4, y, rightX + rightW - 8, y + ROW_H - 2, 0x1AFFFFFF);
            if (sel) g.fill(rightX + 4, y, rightX + 6, y + ROW_H - 2, ACCENT);
            g.fill(rightX + 8, y + ROW_H - 2, rightX + rightW - 10, y + ROW_H - 1, 0x14FFFFFF);

            int cbX = rightX + 12, cbY = y + 6;
            g.fill(cbX, cbY, cbX + 12, cbY + 12, sel ? ACCENT : 0xFF3A4668);
            g.fill(cbX + 1, cbY + 1, cbX + 11, cbY + 11, sel ? 0xFF1D3468 : INSET);
            if (sel) {
                g.fill(cbX + 3, cbY + 6, cbX + 5, cbY + 9, LIME);
                g.fill(cbX + 5, cbY + 7, cbX + 9, cbY + 4, LIME);
            }
            g.renderItem(row.icon(), cbX + 18, y + 4);
            String name = font.plainSubstrByWidth(row.name(), rightW - 110);
            g.drawString(font, name, cbX + 40, y + 5, sel ? TEXT : TEXT_DIM);
            g.drawString(font, row.modId(), cbX + 40, y + 15, 0xFF6B7694);
            String cnt = row.count() + " предм.";
            g.drawString(font, cnt, rightX + rightW - 14 - font.width(cnt), y + 9, sel ? ACCENT_SOFT : 0xFF6B7694);
        }
        g.disableScissor();

        if (maxScroll() > 0) {
            int trackX = rightX + rightW - 6;
            g.fill(trackX, listY, trackX + 3, listY + listH, 0xFF101527);
            int barH = Math.max(20, listH * listH / (rows.size() * ROW_H));
            int barY = listY + (int) ((listH - barH) * (scroll / (float) maxScroll()));
            boolean hoverBar = mouseX >= trackX - 2 && mouseX <= trackX + 5 && mouseY >= listY && mouseY <= listY + listH;
            g.fill(trackX, barY, trackX + 3, barY + barH, hoverBar ? ACCENT_SOFT : ACCENT);
        }
        if (rows.isEmpty()) {
            g.drawCenteredString(font, "Моды с предметами не найдены", rightX + rightW / 2, listY + listH / 2, TEXT_DIM);
        }
    }

    private void drawFooter(GuiGraphics g, int mouseX, int mouseY) {
        if (!status.isEmpty()) {
            int tw = font.width(status) + 16;
            int x = width / 2 - tw / 2;
            g.fill(x, height - 54, x + tw, height - 44, 0xF2101527);
            g.fill(x, height - 54, x + 2, height - 44, statusColor);
            g.drawString(font, status, x + 8, height - 52, statusColor);
        }
        g.drawString(font, "ЛКМ — выбрать мод · колесо — прокрутка", leftX, height - 30, 0xFF6B7694);
        String preview = "≈ " + selectedItemCount() + " квестов";
        g.drawString(font, preview, width - 20 - font.width(preview), height - 30,
                selected.isEmpty() ? 0xFF6B7694 : LIME);
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (inRect(mouseX, mouseY, leftX + 10, top + 26, leftW - 20, 26)) { withDeps = false; return true; }
            if (inRect(mouseX, mouseY, leftX + 10, top + 58, leftW - 20, 26)) { withDeps = true; return true; }
            if (mouseX >= rightX && mouseX <= rightX + rightW && mouseY >= listY && mouseY <= listY + listH) {
                int i = (int) ((mouseY - listY + scroll) / ROW_H);
                if (i >= 0 && i < rows.size()) {
                    String id = rows.get(i).modId();
                    if (!selected.remove(id)) selected.add(id);
                    createButton.active = !selected.isEmpty() && !busy;
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= rightX && mouseX <= rightX + rightW) {
            scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) (scrollY * 12)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private void onCreate() {
        if (selected.isEmpty() || busy) return;
        String title = titleBox.getValue().trim();
        if (title.isEmpty()) title = "Generated Quests";
        busy = true;
        createButton.active = false;
        status = "Генерация...";
        statusColor = TEXT_DIM;
        PacketDistributor.sendToServer(new GenerateQuestsPayload(title, withDeps, new ArrayList<>(selected)));
    }

    public void onError(String message) {
        busy = false;
        status = message;
        statusColor = DANGER;
        createButton.active = !selected.isEmpty();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}