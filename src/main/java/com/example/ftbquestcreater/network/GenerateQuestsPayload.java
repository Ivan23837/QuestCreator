package com.example.ftbquestcreater.network;

import com.example.ftbquestcreater.FtbquestcreaterMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public record GenerateQuestsPayload(String chapterTitle, boolean withDependencies, List<String> modIds)
        implements CustomPacketPayload {

    public static final Type<GenerateQuestsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FtbquestcreaterMod.MOD_ID, "generate_quests"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GenerateQuestsPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, GenerateQuestsPayload::chapterTitle,
                    ByteBufCodecs.BOOL, GenerateQuestsPayload::withDependencies,
                    ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), GenerateQuestsPayload::modIds,
                    GenerateQuestsPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}