package com.example.questcreator.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

public class ClientEvents {
    public static final KeyMapping OPEN_GUI = new KeyMapping(
            "key.questcreator.open",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_J,
            "category.questcreator"
    );

    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_GUI);
    }

    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ModLogoCache.init(Minecraft.getInstance()));
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        while (OPEN_GUI.consumeClick()) {
            Minecraft.getInstance().setScreen(new QuestCreatorScreen());
        }
    }
}