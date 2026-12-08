package com.example.ftbquestcreater.client;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Открывает книгу FTB Quests, tolerantly к разным версиям API. */
public class BookOpener {

    public static void open() {
        try {
            Object file = ClientQuestFile.INSTANCE;
            if (file != null) {
                for (Method m : file.getClass().getMethods()) {
                    if (m.getName().equals("openQuestGui") || m.getName().equals("openQuestScreen")) {
                        Class<?>[] p = m.getParameterTypes();
                        if (p.length == 0) { m.invoke(file); return; }
                        if (p.length == 1 && !p[0].isPrimitive()) { m.invoke(file, (Object) null); return; }
                    }
                }
            }
            for (Method m : QuestScreen.class.getMethods()) {
                if (!Modifier.isStatic(m.getModifiers())) continue;
                if (m.getName().equals("openQuestScreen") || m.getName().equals("openQuestGui") || m.getName().equals("open")) {
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 0) { m.invoke(null); return; }
                    if (p.length == 1 && !p[0].isPrimitive()) { m.invoke(null, (Object) null); return; }
                }
            }
        } catch (Exception ignored) {
        }
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.displayClientMessage(
                    net.minecraft.network.chat.Component.literal("Квесты созданы. Откройте книгу квестов вручную."), false);
        }
    }
}