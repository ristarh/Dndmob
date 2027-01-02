package ru.dnd;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Орудия собраны из обычных блоков: брус, доски, камень. */
public class SiegeRenderer extends EntityRenderer<Siege> {
    public SiegeRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    private static void part(PoseStack pose, MultiBufferSource buffers, int light, Block block,
                             float x, float y, float z, float w, float h, float d) {
        pose.pushPose();
        pose.translate(x - w / 2, y, z - d / 2);
        pose.scale(w, h, d);
        net.minecraft.client.Minecraft.getInstance().getBlockRenderer()
                .renderSingleBlock(block.defaultBlockState(), pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    private static void wheels(PoseStack pose, MultiBufferSource buffers, int light, float x, float z) {
        for (float sx : new float[]{-x, x}) for (float sz : new float[]{-z, z}) {
            part(pose, buffers, light, Blocks.STRIPPED_DARK_OAK_LOG, sx, 0, sz, 0.35f, 1f, 1f);
        }
    }

    @Override
    public void render(Siege engine, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        switch (engine.kind()) {
            case Siege.CATAPULT -> {
                wheels(pose, buffers, light, 1.4f, 1.5f);
                part(pose, buffers, light, Blocks.DARK_OAK_PLANKS, 0, 0.5f, 0, 2.6f, 0.4f, 4f);
                for (float x : new float[]{-1f, 1f}) part(pose, buffers, light, Blocks.DARK_OAK_LOG, x, 0.9f, 0, 0.35f, 2f, 0.35f);
                part(pose, buffers, light, Blocks.IRON_BLOCK, 0, 2.6f, 0, 2.4f, 0.25f, 0.25f);
                pose.pushPose();
                pose.translate(0, 2.7, 0);
                float swing = engine.swing() / 20f;
                pose.mulPose(Axis.XP.rotationDegrees(-35 + swing * 90));
                part(pose, buffers, light, Blocks.SPRUCE_LOG, 0, -0.15f, -0.8f, 0.3f, 0.3f, 4.4f);
                part(pose, buffers, light, Blocks.COBBLESTONE, 0, -0.9f, 1.3f, 1f, 1f, 1f);
                if (engine.swing() == 0) part(pose, buffers, light, Blocks.MAGMA_BLOCK, 0, 0.1f, -2.7f, 0.7f, 0.7f, 0.7f);
                pose.popPose();
            }
            case Siege.RAM -> {
                wheels(pose, buffers, light, 1.4f, 2f);
                for (float x : new float[]{-1.2f, 1.2f}) for (float z : new float[]{-2.2f, 2.2f}) {
                    part(pose, buffers, light, Blocks.SPRUCE_LOG, x, 0.5f, z, 0.3f, 2.4f, 0.3f);
                }
                part(pose, buffers, light, Blocks.SPRUCE_PLANKS, 0, 2.9f, 0, 3f, 0.3f, 5.4f);
                part(pose, buffers, light, Blocks.SPRUCE_PLANKS, 0, 3.2f, 0, 2f, 0.3f, 5f);
                part(pose, buffers, light, Blocks.DARK_OAK_LOG, 0, 1.3f, 0.4f, 0.8f, 0.8f, 5.6f);
                part(pose, buffers, light, Blocks.IRON_BLOCK, 0, 1.2f, 3.4f, 1.1f, 1.1f, 0.9f);
            }
            case Siege.TOWER -> {
                wheels(pose, buffers, light, 2f, 2f);
                for (int floor = 0; floor < 4; floor++) {
                    float y = 0.6f + floor * 2.4f, half = 1.8f - floor * 0.15f;
                    for (float x : new float[]{-half, half}) for (float z : new float[]{-half, half}) {
                        part(pose, buffers, light, Blocks.SPRUCE_LOG, x, y, z, 0.4f, 2.4f, 0.4f);
                    }
                    part(pose, buffers, light, Blocks.OAK_PLANKS, 0, y + 2.2f, 0, half * 2 + 0.4f, 0.25f, half * 2 + 0.4f);
                    part(pose, buffers, light, Blocks.STRIPPED_OAK_LOG, 0, y, half, half * 2, 1.6f, 0.2f);
                }
                for (float x : new float[]{-1.4f, 0, 1.4f}) part(pose, buffers, light, Blocks.SPRUCE_PLANKS, x, 10.2f, 1.4f, 0.6f, 1f, 0.3f);
                part(pose, buffers, light, Blocks.RED_WOOL, 0, 10.2f, -1.2f, 0.15f, 2f, 1.4f);
            }
            default -> part(pose, buffers, light, Blocks.MAGMA_BLOCK, 0, -0.5f, 0, 1.1f, 1.1f, 1.1f);
        }
        pose.popPose();
        super.render(engine, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Siege engine) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
