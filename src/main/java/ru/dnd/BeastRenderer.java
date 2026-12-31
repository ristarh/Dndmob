package ru.dnd;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.vertex.PoseStack;

import java.util.HashMap;
import java.util.Map;

public class BeastRenderer extends MobRenderer<Beast, BeastModel> {
    private final Map<String, BeastModel> models = new HashMap<>();

    public BeastRenderer(EntityRendererProvider.Context context) {
        super(context, make(context, "spiderling"), 0.6f);
        DndClient.BEASTS.keySet().forEach(key -> models.put(key, make(context, key)));
    }

    private static BeastModel make(EntityRendererProvider.Context context, String key) {
        return new BeastModel(context.bakeLayer(DndClient.BEAST_LAYERS.get(key)), DndClient.BEASTS.get(key));
    }

    @Override
    public void render(Beast beast, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        model = models.getOrDefault(beast.kindId(), models.get("spiderling"));
        shadowRadius = beast.kind().width * 0.4f;
        super.render(beast, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Beast beast) {
        return DndMod.id("textures/beast/" + beast.kindId() + ".png");
    }
}
