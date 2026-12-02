package com.nocodecrafter.mi_mod.mixin;

import com.nocodecrafter.mi_mod.dungeon.DungeonManager;
import com.nocodecrafter.mi_mod.dungeon.DungeonProtectionManager;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public abstract class BlockItemPlacementMixin {
    @Inject(method = "place", at = @At("RETURN"))
    private void mi_mod$recordPlayerPlacedBlock(BlockPlaceContext context,
                                                CallbackInfoReturnable<InteractionResult> cir) {
        if (cir.getReturnValue() == null || !cir.getReturnValue().consumesAction()) return;
        if (!(context.getLevel() instanceof ServerLevel level)
                || !level.dimension().equals(DungeonManager.DUNGEONS)
                || !(context.getPlayer() instanceof ServerPlayer player)) return;

        BlockPosCheck.record(level, context.getClickedPos(), player);
    }

    private static final class BlockPosCheck {
        private static void record(ServerLevel level, net.minecraft.core.BlockPos pos, ServerPlayer player) {
            DungeonProtectionManager.markPlayerPlaced(level, pos, player);
        }
    }
}
