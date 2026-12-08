package com.example.ftbquestcreater;

import com.example.ftbquestcreater.client.ClientInit;
import com.example.ftbquestcreater.network.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(FtbquestcreaterMod.MOD_ID)
public class FtbquestcreaterMod {
    public static final String MOD_ID = "ftbquestcreater";

    public FtbquestcreaterMod(IEventBus modEventBus) {
        NeoForge.EVENT_BUS.register(QuestCreatorCommand.class);
        modEventBus.addListener(this::onRegisterPayloads);
        if (FMLEnvironment.dist == Dist.CLIENT) ClientInit.init(modEventBus);
    }

    private void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(GenerateQuestsPayload.TYPE, GenerateQuestsPayload.STREAM_CODEC,
                ServerPayloadHandler::handleGenerate);
        registrar.playToClient(QuestGenerationResultPayload.TYPE, QuestGenerationResultPayload.STREAM_CODEC,
                ClientPayloadHandler::handleResult);
        registrar.playToClient(OpenScreenPayload.TYPE, OpenScreenPayload.STREAM_CODEC,
                ClientPayloadHandler::handleOpen);
    }
}