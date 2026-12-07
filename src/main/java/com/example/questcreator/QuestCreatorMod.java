package com.example.questcreator;

import com.example.questcreator.client.ClientEvents;
import com.example.questcreator.command.QuestCreatorCommand;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

@Mod(QuestCreatorMod.MODID)
public class QuestCreatorMod {
    public static final String MODID = "questcreator";

    public QuestCreatorMod(IEventBus modEventBus) {
        modEventBus.addListener(ClientEvents::registerKeyMappings);
        modEventBus.addListener(ClientEvents::onClientSetup);
        NeoForge.EVENT_BUS.register(QuestCreatorCommand.class);
        NeoForge.EVENT_BUS.addListener(ClientEvents::onClientTick);
    }
}