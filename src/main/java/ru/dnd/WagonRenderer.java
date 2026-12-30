package ru.dnd;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class WagonRenderer extends EntityRenderer<Wagon> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(DndMod.id("wagon"), "main");
    private final ModelPart root;

    public WagonRenderer(EntityRendererProvider.Context context) {
        super(context);
        root = context.bakeLayer(LAYER);
    }

    static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition r = mesh.getRoot();
        r.addOrReplaceChild("cart", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-12, 12, -10, 24, 3, 30)      // дно
                .texOffs(0, 0).addBox(-12, 5, -10, 2, 7, 30).addBox(10, 5, -10, 2, 7, 30)
                .texOffs(0, 0).addBox(-10, 5, 18, 20, 7, 2)
                .texOffs(0, 40).addBox(-12, -12, -4, 2, 17, 22).addBox(10, -12, -4, 2, 17, 22)   // тент
                .texOffs(0, 40).addBox(-10, -15, -4, 20, 3, 22)
                .texOffs(0, 0).addBox(-6, 13, -28, 1, 1, 18).addBox(5, 13, -28, 1, 1, 18)        // оглобли
                .texOffs(64, 0).addBox(-8, 6, 8, 7, 6, 7).addBox(1, 7, 10, 8, 5, 6), PartPose.ZERO);
        CubeListBuilder wheel = CubeListBuilder.create()
                .texOffs(0, 90).addBox(-1, -7, -3, 2, 14, 6).addBox(-1, -3, -7, 2, 6, 14);
        r.addOrReplaceChild("wheel0", wheel, PartPose.offset(-13.5f, 17, -4));
        r.addOrReplaceChild("wheel1", wheel, PartPose.offset(13.5f, 17, -4));
        r.addOrReplaceChild("wheel2", wheel, PartPose.offset(-13.5f, 17, 13));
        r.addOrReplaceChild("wheel3", wheel, PartPose.offset(13.5f, 17, 13));
        r.addOrReplaceChild("horse", CubeListBuilder.create()
                .texOffs(64, 40).addBox(-4, 5, -34, 8, 9, 17)
                .texOffs(64, 40).addBox(-2.5f, -3, -37, 5, 11, 6).addBox(-3, -6, -43, 6, 6, 10)
                .texOffs(64, 20).addBox(-3, -9, -35, 2, 3, 2).addBox(1, -9, -35, 2, 3, 2)
                .addBox(-1, -5, -31, 2, 12, 3).addBox(-1.5f, 6, -17, 3, 11, 2), PartPose.ZERO);
        CubeListBuilder leg = CubeListBuilder.create().texOffs(64, 66).addBox(-1.5f, 0, -1.5f, 3, 10, 3);
        r.addOrReplaceChild("leg0", leg, PartPose.offset(-2.5f, 14, -32));
        r.addOrReplaceChild("leg1", leg, PartPose.offset(2.5f, 14, -32));
        r.addOrReplaceChild("leg2", leg, PartPose.offset(-2.5f, 14, -19));
        r.addOrReplaceChild("leg3", leg, PartPose.offset(2.5f, 14, -19));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void render(Wagon wagon, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        boolean moving = Math.abs(wagon.getX() - wagon.xo) + Math.abs(wagon.getZ() - wagon.zo) > 0.01;
        float time = moving ? wagon.tickCount + partialTick : 0;
        for (int i = 0; i < 4; i++) {
            root.getChild("wheel" + i).xRot = time * 0.25f;
            root.getChild("leg" + i).xRot = moving ? Mth.sin(time * 0.5f + (i == 0 || i == 3 ? 0 : Mth.PI)) * 0.6f : 0;
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        pose.scale(-1, -1, 1);
        pose.translate(0, -1.5, 0);
        VertexConsumer vertices = buffers.getBuffer(RenderType.entityCutout(getTextureLocation(wagon)));
        root.render(pose, vertices, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(wagon, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Wagon wagon) {
        return DndMod.id("textures/entity_extra/wagon.png");
    }
}
