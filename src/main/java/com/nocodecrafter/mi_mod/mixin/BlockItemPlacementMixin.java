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

        var clickedPos = context.getClickedPos();
        var placedPos = level.getBlockState(clickedPos).canBeReplaced()
                ? clickedPos.immutable()
                : clickedPos.relative(context.getClickedFace()).immutable();
        if (!level.getBlockState(placedPos).isAir())
            DungeonProtectionManager.markPlayerPlaced(level, placedPos, player);
    }
}
