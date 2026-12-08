package com.example.ftbquestcreater.network;

import com.example.ftbquestcreater.client.BookOpener;
import com.example.ftbquestcreater.client.QuestCreatorScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public class ClientPayloadHandler {

    public static void handleResult(QuestGenerationResultPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.literal(payload.message())
                        .withStyle(payload.success() ? ChatFormatting.GREEN : ChatFormatting.RED), false);
            }
            if (payload.success()) {
                mc.setScreen(null);
                BookOpener.open();
            } else if (mc.screen instanceof QuestCreatorScreen screen) {
                screen.onError(payload.message());
            }
        });
    }

    public static void handleOpen(OpenScreenPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> Minecraft.getInstance().setScreen(new QuestCreatorScreen()));
    }
}