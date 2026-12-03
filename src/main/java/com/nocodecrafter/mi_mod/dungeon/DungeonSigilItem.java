package com.nocodecrafter.mi_mod.dungeon;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** Consumed to summon a public dungeon gate at the targeted location. */
public final class DungeonSigilItem extends Item {
    public DungeonSigilItem(Properties properties) { super(properties); }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide) return InteractionResult.SUCCESS;
        BlockPos base = context.getClickedPos().relative(context.getClickedFace());
        boolean created = DungeonManager.createSummonedGate(context.getPlayer(), context.getLevel(), base);
        if (!created) return InteractionResult.FAIL;
        if (!context.getPlayer().getAbilities().instabuild) context.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }
}