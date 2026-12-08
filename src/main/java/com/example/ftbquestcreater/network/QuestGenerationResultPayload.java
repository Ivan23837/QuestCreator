package com.example.ftbquestcreater.network;

import com.example.ftbquestcreater.FtbquestcreaterMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record QuestGenerationResultPayload(boolean success, String message) implements CustomPacketPayload {

    public static final Type<QuestGenerationResultPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FtbquestcreaterMod.MOD_ID, "generation_result"));

    public static final StreamCodec<RegistryFriendlyByteBuf, QuestGenerationResultPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, QuestGenerationResultPayload::success,
                    ByteBufCodecs.STRING_UTF8, QuestGenerationResultPayload::message,
                    QuestGenerationResultPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}