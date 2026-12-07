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
    private String warningMessage = "";

    public QuestCreatorScreen() {
        super(Component.literal("Quest Creator"));
    }

    @Override
    protected void init() {
        int leftWidth = this.width / 3;
        int rightX = leftWidth + 20;
        int listWidth = this.width - rightX - 20;

        // Список модов
        modList = new ModListWidget(this.minecraft, listWidth, this.height - 60, 45, 20);
        modList.setPosition(rightX, 45);
        addRenderableWidget(modList);

        // Поле поиска
        searchField = new EditBox(this.font, rightX, 20, listWidth, 18,
                Component.literal("Поиск"));
        searchField.setMaxLength(50);
        searchField.setResponder(text -> modList.setFilter(text));
        addRenderableWidget(searchField);

        // Кнопки слева
        int buttonY = 50;
        addRenderableWidget(Button.builder(Component.literal("Собрать данные"), b -> scanData())
                .pos(10, buttonY).width(leftWidth - 20).build());
        buttonY += 30;

        addRenderableWidget(Button.builder(Component.literal("Режим: " + modeName()), b -> {
            mode = mode % 4 + 1;
            b.setMessage(Component.literal("Режим: " + modeName()));
        }).pos(10, buttonY).width(leftWidth - 20).build());
        buttonY += 30;

        dependencyCheckbox = Checkbox.builder(Component.literal("Создавать зависимости"), this.font)
                .pos(10, buttonY).selected(false).build();
        addRenderableWidget(dependencyCheckbox);
        buttonY += 30;

        chapterNameField = new EditBox(this.font, 10, buttonY, leftWidth - 20, 20,
                Component.literal("Название главы"));
        chapterNameField.setValue("New Chapter");
        addRenderableWidget(chapterNameField);
        buttonY += 30;

        addRenderableWidget(Button.builder(Component.literal("Создать квесты"), b -> createQuests())
                .pos(10, buttonY).width(leftWidth - 20).build());
    }

    private String modeName() {
        return switch (mode) {
            case 1 -> "1: Только предметы";
            case 2 -> "2: Только мобы";
            case 3 -> "3: Предметы + мобы";
            case 4 -> "4: Пирамида зависимостей";
            default -> "?";
        };
    }

    private void scanData() {
        warningMessage = "Данные собраны (демо)";
    }

    private void createQuests() {
        Set<String> selected = modList.getSelectedMods();
        if (selected.isEmpty()) {
            warningMessage = "Не выбрано ни одного мода!";
            return;
        }

        lastAnalysis = RecipeAnalyzer.analyze(selected);
        if (!lastAnalysis.missingMods.isEmpty()) {
            StringBuilder warn = new StringBuilder("Внимание! Совместные крафты с невыбранными модами:");
            for (var e : lastAnalysis.missingMods.entrySet()) {
                warn.append("\n").append(e.getKey()).append(": ")
                        .append(String.join(", ", e.getValue()));
            }
            warningMessage = warn.toString();
        }

        QuestGenerator.generate(chapterNameField.getValue(), selected, mode,
                dependencyCheckbox.selected(), lastAnalysis);
        warningMessage = "Квесты сгенерированы в config/ftbquests/quests/chapters/";
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.render(gg, mouseX, mouseY, partialTick);
        // Подпись к полю поиска
        gg.drawString(this.font, "Поиск модов:", this.width / 3 + 20, 8, 0xFFFFFF, false);
        if (!warningMessage.isEmpty()) {
            int y = this.height - 30;
            for (String line : warningMessage.split("\n")) {
                gg.drawString(this.font, line, 10, y, 0xFF5555, true);
                y += 10;
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}