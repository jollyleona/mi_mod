package com.nocodecrafter.mi_mod.entity;

import com.nocodecrafter.mi_mod.MiModMod;
import com.nocodecrafter.mi_mod.progression.ProgressionManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Cod;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

public class DragonCrabEntity extends PathfinderMob {
    private static final EntityDataAccessor<Integer> ATTACK_ANIMATION_TICKS =
            SynchedEntityData.defineId(DragonCrabEntity.class, EntityDataSerializers.INT);
    private int playerTargetMemory;

    public DragonCrabEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.xpReward = 5;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ATTACK_ANIMATION_TICKS, 0);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 50.0)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.10)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.30)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.25, true));
        this.goalSelector.addGoal(2, new RandomSwimmingGoal(this, 1.15, 40));
        this.goalSelector.addGoal(3, new RandomStrollGoal(this, 0.65));
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new AmphibiousPathNavigation(this, level);
    }

    @Override
    public void tick() {
        super.tick();
        int animationTicks = this.entityData.get(ATTACK_ANIMATION_TICKS);
        if (animationTicks > 0) this.entityData.set(ATTACK_ANIMATION_TICKS, animationTicks - 1);

        var speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(this.isInWaterOrBubble() ? 0.30 : 0.07);

        if (this.level().isClientSide || !(this.level() instanceof ServerLevel serverLevel) || !this.isAlive()) return;

        if (this.getTarget() instanceof Player currentPlayer) {
            boolean stillValid = currentPlayer.isAlive() && !currentPlayer.isCreative() && !currentPlayer.isSpectator();
            boolean seen = stillValid && (isPlayerLookingDirectlyAt(currentPlayer) || currentPlayer.distanceToSqr(this) <= 64.0);
            if (seen) playerTargetMemory = 100;
            else if (playerTargetMemory > 0) playerTargetMemory--;
            if (!stillValid || (playerTargetMemory <= 0 && currentPlayer.distanceToSqr(this) > 144.0)) {
                this.setTarget(null);
                playerTargetMemory = 0;
            }
        }

        if (this.getTarget() == null) {
            Player detected = null;
            for (Player player : serverLevel.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(32.0))) {
                if (!player.isAlive() || player.isCreative() || player.isSpectator()) continue;
                if (player.distanceToSqr(this) <= 36.0 || isPlayerLookingDirectlyAt(player)) {
                    detected = player;
                    break;
                }
            }
            if (detected != null) {
                this.setTarget(detected);
                playerTargetMemory = 100;
            } else {
                Cod cod = serverLevel.getEntitiesOfClass(Cod.class, this.getBoundingBox().inflate(12.0),
                                candidate -> candidate.isAlive()).stream()
                        .min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
                if (cod != null) this.setTarget(cod);
            }
        } else if (!(this.getTarget() instanceof Player)
                && this.getTarget().distanceToSqr(this) > 324.0) {
            this.setTarget(null);
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        this.entityData.set(ATTACK_ANIMATION_TICKS, 10);
        return super.doHurtTarget(target);
    }

    public int getAttackAnimationTicks() {
        return this.entityData.get(ATTACK_ANIMATION_TICKS);
    }

    private boolean isPlayerLookingDirectlyAt(Player player) {
        if (!player.hasLineOfSight(this) || player.distanceToSqr(this) > 1024.0) return false;
        Vec3 targetPoint = this.position().add(0.0, this.getBbHeight() * 0.5, 0.0);
        Vec3 direction = targetPoint.subtract(player.getEyePosition()).normalize();
        return player.getViewVector(1.0F).dot(direction) >= 0.997;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return super.hurt(source, amount * 0.25F);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                new ItemStack(Items.COD, 2)));
        if (this.random.nextFloat() < 0.30F) {
            level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                    new ItemStack(MiModMod.CRAB_SHELL)));
        }
    }

    public static boolean canSpawn(EntityType<DragonCrabEntity> type, ServerLevelAccessor level,
                                   MobSpawnType reason, BlockPos pos, RandomSource random) {
        return level.getBiome(pos).is(BiomeTags.IS_OCEAN)
                && ProgressionManager.currentDay(level.getLevel().getServer()) >= 10;
    }
}
