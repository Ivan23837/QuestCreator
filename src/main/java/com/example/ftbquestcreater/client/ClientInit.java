package com.example.ftbquestcreater.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public class ClientInit {

    public static final KeyMapping OPEN_KEY = new KeyMapping(
            "key.ftbquestcreator.open", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_UNKNOWN, "key.categories.ftbquestcreator");

    public static void init(IEventBus modBus) {
        modBus.addListener(ClientInit::onRegisterKeys);
        NeoForge.EVENT_BUS.addListener(ClientInit::onClientTick);
    }

    private static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN_KEY);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (OPEN_KEY.consumeClick()) {
            if (mc.screen == null && mc.player != null) mc.setScreen(new QuestCreatorScreen());
        }
    }
}