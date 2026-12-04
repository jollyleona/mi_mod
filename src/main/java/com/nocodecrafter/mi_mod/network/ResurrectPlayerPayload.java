package com.nocodecrafter.mi_mod.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client request to revive one UUID selected in the resurrection screen. */
public record ResurrectPlayerPayload(String playerUuid) implements CustomPacketPayload {
    public static final Type<ResurrectPlayerPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("mi_mod", "resurrect_player"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ResurrectPlayerPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, ResurrectPlayerPayload::playerUuid,
                    ResurrectPlayerPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
