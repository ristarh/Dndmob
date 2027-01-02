package ru.dnd;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

public class NpcRenderer extends HumanoidMobRenderer<DndNpc, NpcModel> {
    private final Map<String, NpcModel> models = new HashMap<>();

    public NpcRenderer(EntityRendererProvider.Context context) {
        super(context, new NpcModel(context.bakeLayer(DndClient.LAYERS.get("human_0"))), 0.5f);
        // доспехи видны только на тех, кто их носит: на солдатах
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<DndNpc>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<DndNpc>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager()));
        DndClient.LAYERS.forEach((key, layer) -> models.put(key, new NpcModel(context.bakeLayer(layer))));
    }

    @Override
    public void render(DndNpc npc, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        model = models.getOrDefault(npc.race() + "_" + npc.look(), models.get("human_0"));
        pose.pushPose();
        if (npc.kneeling()) pose.translate(0, -0.6 * npc.getScale(), 0);
        super.render(npc, yaw, partialTick, pose, buffers, light);
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(DndNpc npc) {
        return DndMod.id("textures/entity/" + npc.race() + "_" + npc.look() + (npc.hollow() ? "_e" : "") + ".png");
    }
}
