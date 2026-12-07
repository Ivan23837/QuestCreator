package com.example.questcreator.command;

import com.example.questcreator.client.QuestCreatorScreen;
import com.mojang.brigadier.Command;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

public class QuestCreatorCommand {
    @SubscribeEvent
    public static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("questcreator")
                        .executes(ctx -> {
                            Minecraft.getInstance().setScreen(new QuestCreatorScreen());
                            return Command.SINGLE_SUCCESS;
                        })
        );
    }
}