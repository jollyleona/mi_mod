package com.nocodecrafter.mi_mod.client;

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
    private final ModelPart dorsalFin;
    private final ModelPart body;
    private final ModelPart shell;

    public DragonCrabModel(ModelPart root) {
        this.root = root;
        this.leftLegFront = root.getChild("left_leg_front");
        this.rightLegFront = root.getChild("right_leg_front");
        this.leftLegBack = root.getChild("left_leg_back");
        this.rightLegBack = root.getChild("right_leg_back");
        this.leftClaw = root.getChild("left_claw");
        this.rightClaw = root.getChild("right_claw");
        this.tail = root.getChild("tail");
        this.dorsalFin = root.getChild("dorsal_fin");
        this.body = root.getChild("body");
        this.shell = root.getChild("shell");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-7.0F, -4.0F, -9.0F, 14.0F, 8.0F, 18.0F), PartPose.offset(0.0F, 17.0F, 0.0F));
        root.addOrReplaceChild("shell", CubeListBuilder.create().texOffs(0, 40)
                .addBox(-7.5F, -2.0F, -9.5F, 15.0F, 3.0F, 19.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
        root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 28)
                .addBox(-4.0F, -2.5F, -7.0F, 8.0F, 5.0F, 7.0F), PartPose.offset(0.0F, 17.0F, -9.0F));
        root.addOrReplaceChild("dorsal_fin", CubeListBuilder.create().texOffs(70, 12)
                .addBox(-1.0F, -5.0F, -2.0F, 2.0F, 5.0F, 5.0F), PartPose.offset(0.0F, 14.0F, 1.0F));
        root.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(70, 0)
                .addBox(-2.0F, -1.5F, 0.0F, 4.0F, 3.0F, 12.0F), PartPose.offset(0.0F, 17.0F, 9.0F));
        root.addOrReplaceChild("left_leg_front", CubeListBuilder.create().texOffs(70, 23)
                .addBox(-1.0F, -1.0F, -1.0F, 2.0F, 9.0F, 2.0F), PartPose.offset(6.0F, 18.0F, -5.5F));
        root.addOrReplaceChild("right_leg_front", CubeListBuilder.create().texOffs(80, 23)
                .addBox(-1.0F, -1.0F, -1.0F, 2.0F, 9.0F, 2.0F), PartPose.offset(-6.0F, 18.0F, -5.5F));
        root.addOrReplaceChild("left_leg_back", CubeListBuilder.create().texOffs(90, 23)
                .addBox(-1.0F, -1.0F, -1.0F, 2.0F, 9.0F, 2.0F), PartPose.offset(6.0F, 18.0F, 7.0F));
        root.addOrReplaceChild("right_leg_back", CubeListBuilder.create().texOffs(100, 23)
                .addBox(-1.0F, -1.0F, -1.0F, 2.0F, 9.0F, 2.0F), PartPose.offset(-6.0F, 18.0F, 7.0F));
        root.addOrReplaceChild("left_claw", CubeListBuilder.create().texOffs(70, 39)
                .addBox(0.0F, -1.0F, -2.0F, 4.0F, 4.0F, 5.0F), PartPose.offset(6.0F, 19.0F, -9.0F));
        root.addOrReplaceChild("right_claw", CubeListBuilder.create().texOffs(92, 39)
                .addBox(-4.0F, -1.0F, -2.0F, 4.0F, 4.0F, 5.0F), PartPose.offset(-6.0F, 19.0F, -9.0F));
        return LayerDefinition.create(mesh, 128, 64);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(DragonCrabEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        boolean swimming = entity.isInWaterOrBubble();
        float walk = Mth.cos(limbSwing * 0.8F) * 0.65F * limbSwingAmount;
        float swim = Mth.sin(ageInTicks * 0.45F) * (swimming ? 0.55F : 0.035F);

        // Alternating gait on land, with a wider paddling stroke in water.
        leftLegFront.zRot = swimming ? swim : walk;
        rightLegBack.zRot = swimming ? -swim : walk;
        rightLegFront.zRot = swimming ? -swim : -walk;
        leftLegBack.zRot = swimming ? swim : -walk;

        // Tail and dorsal fin propel the creature underwater.
        tail.yRot = Mth.sin(ageInTicks * (swimming ? 0.55F : 0.12F)) * (swimming ? 0.42F : 0.12F);
        dorsalFin.zRot = swimming ? Mth.sin(ageInTicks * 0.5F) * 0.12F : 0.0F;
        body.xRot = swimming ? Mth.sin(ageInTicks * 0.35F) * 0.045F : 0.0F;

        // Claws idle gently and snap forward during the synced attack animation.
        float idleClaw = Mth.sin(ageInTicks * 0.12F) * 0.06F;
        float attack = entity.getAttackAnimationTicks() > 0
                ? Mth.sin((entity.getAttackAnimationTicks() / 10.0F) * Mth.PI) : 0.0F;
        leftClaw.yRot = idleClaw - attack * 0.85F;
        rightClaw.yRot = -idleClaw + attack * 0.85F;
        leftClaw.xRot = -attack * 0.35F;
        rightClaw.xRot = -attack * 0.35F;
    }
}
