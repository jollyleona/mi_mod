package com.nocodecrafter.mi_mod.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server-to-client data used to open the stage editor with authoritative settings. */
public record StageEditorPayload(int selectedIndex, String levelsJson, String blockedSpawnsJson) implements CustomPacketPayload {
    public static final Type<StageEditorPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("mi_mod", "stage_editor"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StageEditorPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, StageEditorPayload::selectedIndex,
                    ByteBufCodecs.STRING_UTF8, StageEditorPayload::levelsJson,
                    ByteBufCodecs.STRING_UTF8, StageEditorPayload::blockedSpawnsJson,
                    StageEditorPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
