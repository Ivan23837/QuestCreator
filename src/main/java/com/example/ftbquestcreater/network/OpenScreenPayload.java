package com.example.ftbquestcreater.network;

import com.example.ftbquestcreater.FtbquestcreaterMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record OpenScreenPayload() implements CustomPacketPayload {

    public static final OpenScreenPayload INSTANCE = new OpenScreenPayload();

    public static final Type<OpenScreenPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FtbquestcreaterMod.MOD_ID, "open_screen"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenScreenPayload> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}