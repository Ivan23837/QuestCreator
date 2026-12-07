package com.example.questcreator.client;

import com.example.questcreator.data.QuestGenerator;
import com.example.questcreator.data.RecipeAnalyzer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Set;

public class QuestCreatorScreen extends Screen {
    private ModListWidget modList;
    private EditBox chapterNameField;
    private EditBox searchField;
    private Checkbox dependencyCheckbox;
    
    private int mode = 1;
    private RecipeAnalyzer.AnalysisResult lastAnalysis;
    
    private String statusMessage = "";
    private boolean isError = false;

    public QuestCreatorScreen() {
        super(Component.literal("Quest Creator"));
    }

    @Override
    protected void init() {
        int leftPanelWidth = Math.max(200, this.width / 3);
        int rightPanelX = leftPanelWidth + 10;
        int rightPanelWidth = this.width - rightPanelX - 10;
        
        int panelTop = 30;
        int panelBottom = this.height - 10;
        
        // --- ЛЕВАЯ ПАНЕЛЬ ---
        int currentY = panelTop + 20;
        int buttonWidth = leftPanelWidth - 30;
        int buttonX = 15;

        addRenderableWidget(Button.builder(Component.literal(getModeName()), b -> {
            mode = (mode % 3) + 1;
            b.setMessage(Component.literal(getModeName()));
            updateDependencyCheckboxState();
        }).pos(buttonX, currentY).width(buttonWidth).build());
        
        currentY += 35;

        // Инициализируем чекбокс для первого режима
        dependencyCheckbox = Checkbox.builder(Component.literal("Зависимости (Дерево)"), this.font)
                .pos(buttonX, currentY)
                .selected(false)
                .build();
        addRenderableWidget(dependencyCheckbox);
        
        currentY += 30;

        chapterNameField = new EditBox(this.font, buttonX, currentY, buttonWidth, 20, Component.literal("Название главы"));
        chapterNameField.setValue("Новая глава");
        chapterNameField.setMaxLength(50);
        addRenderableWidget(chapterNameField);
        
        currentY += 30;

        Button createBtn = Button.builder(Component.literal("§lСОЗДАТЬ КВЕСТЫ"), b -> createQuests())
                .pos(buttonX, currentY)
                .width(buttonWidth)
                .build();
        addRenderableWidget(createBtn);

        // --- ПРАВАЯ ПАНЕЛЬ ---
        searchField = new EditBox(this.font, rightPanelX + 10, panelTop + 10, rightPanelWidth - 20, 18, Component.literal("Поиск модов..."));
        searchField.setMaxLength(50);
        searchField.setResponder(text -> modList.setFilter(text));
        addRenderableWidget(searchField);

        modList = new ModListWidget(this.minecraft, rightPanelWidth - 20, panelBottom - panelTop - 40, panelTop + 35, 24);
        modList.setPosition(rightPanelX + 10, panelTop + 35);
        addRenderableWidget(modList);

        // Обновляем состояние чекбокса под текущий режим
        updateDependencyCheckboxState();
    }

    private String getModeName() {
        return switch (mode) {
            case 1 -> "Режим 1: Предметы (Плоский)";
            case 2 -> "Режим 2: Мобы (Плоский)";
            case 3 -> "Режим 3: Дерево (Крафт+Лут)";
            default -> "Неизвестный режим";
        };
    }

    private void updateDependencyCheckboxState() {
        // В режиме дерева (3) зависимости обязательны
        boolean shouldBeSelected = (mode == 3);
        boolean shouldBeActive = (mode != 3);

        // Проверяем, нужно ли обновлять виджет
        if (dependencyCheckbox.selected() != shouldBeSelected || dependencyCheckbox.active != shouldBeActive) {
            int cbX = dependencyCheckbox.getX();
            int cbY = dependencyCheckbox.getY();
            
            removeWidget(dependencyCheckbox);
            
            dependencyCheckbox = Checkbox.builder(Component.literal("Зависимости (Дерево)"), this.font)
                    .pos(cbX, cbY)
                    .selected(shouldBeSelected)
                    .build();
                    
            dependencyCheckbox.active = shouldBeActive;
            addRenderableWidget(dependencyCheckbox);
        }
    }

    private void createQuests() {
        Set<String> selected = modList.getSelectedMods();
        if (selected.isEmpty()) {
            setStatus("Ошибка: Не выбрано ни одного мода!", true);
            return;
        }

        String chapterName = chapterNameField.getValue().trim();
        if (chapterName.isEmpty()) {
            setStatus("Ошибка: Введите название главы!", true);
            return;
        }

        try {
            lastAnalysis = RecipeAnalyzer.analyze(selected);
            
            if (!lastAnalysis.missingMods.isEmpty() && mode == 3) {
                StringBuilder warn = new StringBuilder("Внимание! Есть крафты из невыбранных модов (они станут корнями):\n");
                int count = 0;
                for (var e : lastAnalysis.missingMods.entrySet()) {
                    if (count++ > 3) { warn.append("... и другие.\n"); break; }
                    warn.append("§7- §e").append(e.getKey()).append("\n");
                }
                System.out.println(warn.toString());
            }

            QuestGenerator.generate(chapterName, selected, mode, dependencyCheckbox.selected(), lastAnalysis);

            if (this.minecraft != null && this.minecraft.player != null) {
                this.minecraft.player.connection.sendCommand("ftbquests reload");
                setStatus("Успех! Квесты созданы, FTB Quests перезагружен.", false);
            } else {
                setStatus("Успех! Квесты созданы (перезагрузите мир).", false);
            }
        } catch (Exception e) {
            setStatus("Ошибка генерации: " + e.getMessage(), true);
            e.printStackTrace();
        }
    }

    private void setStatus(String msg, boolean error) {
        this.statusMessage = msg;
        this.isError = error;
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gg, mouseX, mouseY, partialTick);

        int leftPanelWidth = Math.max(200, this.width / 3);
        int rightPanelX = leftPanelWidth + 10;
        int panelTop = 30;
        int panelBottom = this.height - 10;

        // Панели
        gg.fill(5, panelTop, leftPanelWidth, panelBottom, 0xC0000000);
        gg.fill(rightPanelX, panelTop, this.width - 5, panelBottom, 0xC0000000);

        // Заголовки
        gg.drawString(this.font, "§lНастройки", 15, panelTop + 5, 0xFFFFFF, false);
        gg.drawString(this.font, "§lСписок модов", rightPanelX + 10, panelTop + 5, 0xFFFFFF, false);
        gg.drawString(this.font, "Название главы:", 15, chapterNameField.getY() - 10, 0xAAAAAA, false);

        super.render(gg, mouseX, mouseY, partialTick);

        // Статус
        if (!statusMessage.isEmpty()) {
            int color = isError ? 0xFF5555 : 0x55FF55;
            String[] lines = statusMessage.split("\n");
            int y = this.height - 20 - (lines.length * 10);
            for (String line : lines) {
                gg.drawString(this.font, line, 15, y, color, true);
                y += 10;
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}