package com.nocodecrafter.mi_mod.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Opens the client-side selector of all registered mob entity types. */
public record MobSelectorPayload() implements CustomPacketPayload {
    public static final Type<MobSelectorPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("mi_mod", "mob_selector"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MobSelectorPayload> STREAM_CODEC =
            StreamCodec.unit(new MobSelectorPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
