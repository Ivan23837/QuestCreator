package com.example.ftbquestcreater.network;

import com.example.ftbquestcreater.QuestGenerator;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public class ServerPayloadHandler {

    public static void handleGenerate(GenerateQuestsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (!player.hasPermissions(2)) {
                PacketDistributor.sendToPlayer(player,
                        new QuestGenerationResultPayload(false, "Недостаточно прав (нужен OP уровня 2)."));
                return;
            }
            try {
                int count = QuestGenerator.generate(player.getServer(), payload.chapterTitle(),
                        payload.modIds(), payload.withDependencies());
                PacketDistributor.sendToPlayer(player, new QuestGenerationResultPayload(true,
                        "Квесты созданы: " + count + " шт. Глава: " + payload.chapterTitle()));
            } catch (Exception e) {
                PacketDistributor.sendToPlayer(player,
                        new QuestGenerationResultPayload(false, "Ошибка: " + e.getMessage()));
            }
        });
    }
}