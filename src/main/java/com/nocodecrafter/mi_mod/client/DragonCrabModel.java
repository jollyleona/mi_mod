package com.nocodecrafter.mi_mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.nocodecrafter.mi_mod.MiModMod;
import com.nocodecrafter.mi_mod.entity.DragonCrabEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;

public class DragonCrabModel extends HierarchicalModel<DragonCrabEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(MiModMod.id("dragon_crab"), "main");
    private final ModelPart root;
    private final ModelPart leftLegFront;
    private final ModelPart rightLegFront;
    private final ModelPart leftLegBack;
    private final ModelPart rightLegBack;
    private final ModelPart leftClaw;
    private final ModelPart rightClaw;
    private final ModelPart tail;

    public DragonCrabModel(ModelPart root) {
        this.root = root;
        this.leftLegFront = root.getChild("left_leg_front");
        this.rightLegFront = root.getChild("right_leg_front");
        this.leftLegBack = root.getChild("left_leg_back");
        this.rightLegBack = root.getChild("right_leg_back");
        this.leftClaw = root.getChild("left_claw");
        this.rightClaw = root.getChild("right_claw");
        this.tail = root.getChild("tail");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-6.0F, -3.0F, -5.0F, 12.0F, 6.0F, 10.0F), PartPose.offset(0.0F, 17.0F, 0.0F));
        root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 18)
                .addBox(-4.0F, -2.0F, -5.0F, 8.0F, 4.0F, 5.0F), PartPose.offset(0.0F, 17.0F, -5.0F));
        root.addOrReplaceChild("dorsal_fin", CubeListBuilder.create().texOffs(36, 0)
                .addBox(-1.0F, -5.0F, -2.0F, 2.0F, 5.0F, 5.0F), PartPose.offset(0.0F, 14.0F, 1.0F));
        root.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(36, 18)
                .addBox(-1.5F, -1.0F, 0.0F, 3.0F, 3.0F, 8.0F), PartPose.offset(0.0F, 17.0F, 5.0F));
        root.addOrReplaceChild("left_leg_front", CubeListBuilder.create().texOffs(0, 30)
                .addBox(-1.0F, -1.0F, -1.0F, 2.0F, 9.0F, 2.0F), PartPose.offset(5.0F, 18.0F, -3.0F));
        root.addOrReplaceChild("right_leg_front", CubeListBuilder.create().texOffs(8, 30)
                .addBox(-1.0F, -1.0F, -1.0F, 2.0F, 9.0F, 2.0F), PartPose.offset(-5.0F, 18.0F, -3.0F));
        root.addOrReplaceChild("left_leg_back", CubeListBuilder.create().texOffs(16, 30)
                .addBox(-1.0F, -1.0F, -1.0F, 2.0F, 9.0F, 2.0F), PartPose.offset(5.0F, 18.0F, 3.0F));
        root.addOrReplaceChild("right_leg_back", CubeListBuilder.create().texOffs(24, 30)
                .addBox(-1.0F, -1.0F, -1.0F, 2.0F, 9.0F, 2.0F), PartPose.offset(-5.0F, 18.0F, 3.0F));
        root.addOrReplaceChild("left_claw", CubeListBuilder.create().texOffs(36, 30)
                .addBox(0.0F, -1.0F, -2.0F, 4.0F, 4.0F, 5.0F), PartPose.offset(5.0F, 19.0F, -5.0F));
        root.addOrReplaceChild("right_claw", CubeListBuilder.create().texOffs(36, 30)
                .addBox(-4.0F, -1.0F, -2.0F, 4.0F, 4.0F, 5.0F), PartPose.offset(-5.0F, 19.0F, -5.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(DragonCrabEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        float swing = Mth.cos(limbSwing * 0.6662F) * 0.45F * limbSwingAmount;
        leftLegFront.zRot = swing;
        rightLegBack.zRot = swing;
        rightLegFront.zRot = -swing;
        leftLegBack.zRot = -swing;
        leftClaw.yRot = Mth.sin(ageInTicks * 0.12F) * 0.08F;
        rightClaw.yRot = -leftClaw.yRot;
        tail.yRot = Mth.sin(ageInTicks * 0.10F) * 0.18F;
    }
}
