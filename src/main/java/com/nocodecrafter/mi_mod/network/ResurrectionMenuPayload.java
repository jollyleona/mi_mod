package com.nocodecrafter.mi_mod.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server-to-client list of online eliminated players for the resurrection selector. */
public record ResurrectionMenuPayload(String playersJson) implements CustomPacketPayload {
    public static final Type<ResurrectionMenuPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("mi_mod", "resurrection_menu"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ResurrectionMenuPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, ResurrectionMenuPayload::playersJson,
                    ResurrectionMenuPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
