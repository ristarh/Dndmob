package ru.dnd;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/** Модель монстра из assets/dndmod/beasts.json (его пишет tools/beasts.py). */
public class BeastModel extends EntityModel<Beast> {
    private record Piece(ModelPart part, String anim, float x, float y, float z, float rx, float ry, float rz) {}

    private final ModelPart root;
    private final List<Piece> pieces = new ArrayList<>();
    private boolean shadow;

    public BeastModel(ModelPart root, JsonObject spec) {
        super(net.minecraft.client.renderer.RenderType::entityTranslucent);
        this.root = root;
        for (JsonElement element : spec.getAsJsonArray("parts")) {
            JsonObject p = element.getAsJsonObject();
            JsonArray pivot = p.getAsJsonArray("pivot"), rot = p.getAsJsonArray("rot");
            pieces.add(new Piece(root.getChild(p.get("name").getAsString()), p.get("anim").getAsString(),
                    pivot.get(0).getAsFloat(), pivot.get(1).getAsFloat(), pivot.get(2).getAsFloat(),
                    rot.get(0).getAsFloat(), rot.get(1).getAsFloat(), rot.get(2).getAsFloat()));
        }
    }

    static LayerDefinition createLayer(JsonObject spec) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        for (JsonElement element : spec.getAsJsonArray("parts")) {
            JsonObject p = element.getAsJsonObject();
            CubeListBuilder cubes = CubeListBuilder.create();
            for (JsonElement box : p.getAsJsonArray("boxes")) {
                JsonArray a = box.getAsJsonArray();
                cubes.texOffs(a.get(0).getAsInt(), a.get(1).getAsInt()).addBox(
                        a.get(2).getAsFloat(), a.get(3).getAsFloat(), a.get(4).getAsFloat(),
                        a.get(5).getAsFloat(), a.get(6).getAsFloat(), a.get(7).getAsFloat());
            }
            JsonArray pivot = p.getAsJsonArray("pivot");
            root.addOrReplaceChild(p.get("name").getAsString(), cubes,
                    PartPose.offset(pivot.get(0).getAsFloat(), pivot.get(1).getAsFloat(), pivot.get(2).getAsFloat()));
        }
        return LayerDefinition.create(mesh, spec.get("w").getAsInt(), spec.get("h").getAsInt());
    }

    @Override
    public void setupAnim(Beast beast, float swing, float amount, float age, float yaw, float pitch) {
        shadow = beast.shadow();
        float attack = Mth.sin(attackTime * Mth.PI);
        for (Piece p : pieces) {
            ModelPart m = p.part;
            m.x = p.x; m.y = p.y; m.z = p.z;
            m.xRot = p.rx; m.yRot = p.ry; m.zRot = p.rz;
            float step = Mth.cos(swing * 0.7f) * amount;
            switch (p.anim) {
                case "leg_a" -> m.xRot += step * 0.9f;
                case "leg_b" -> m.xRot -= step * 0.9f;
                case "arm_a" -> m.xRot += -step * 0.7f - attack * 2.0f;
                case "arm_b" -> m.xRot += step * 0.7f - attack * 2.0f;
                case "claw_r" -> m.yRot += -attack * 0.5f + Mth.sin(age * 0.07f) * 0.08f;
                case "claw_l" -> m.yRot += attack * 0.5f - Mth.sin(age * 0.07f) * 0.08f;
                case "head" -> { m.yRot += yaw * Mth.DEG_TO_RAD * 0.5f; m.xRot += pitch * Mth.DEG_TO_RAD * 0.5f + attack * 0.4f; }
                case "neck" -> m.xRot += Mth.sin(age * 0.05f) * 0.03f;
                case "tail" -> m.yRot += Mth.sin(age * 0.09f) * 0.25f;
                case "stinger" -> m.xRot += Mth.sin(age * 0.08f) * 0.06f + attack * 0.6f;
                case "wing_r" -> m.zRot += Mth.sin(age * 0.18f) * 0.32f;
                case "wing_l" -> m.zRot -= Mth.sin(age * 0.18f) * 0.32f;
                case "float" -> m.y += Mth.sin(age * 0.12f) * 1.5f;
                case "orbit" -> { m.yRot += age * 0.14f; m.y += Mth.sin(age * 0.12f) * 1.5f; }
                case "bounce" -> m.y -= Math.abs(Mth.sin(age * 0.12f)) * 2f;
                default -> {
                    if (p.anim.startsWith("wave")) m.x += Mth.sin(age * 0.12f + p.anim.charAt(4)) * 2.5f;
                }
            }
        }
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
        root.render(pose, buffer, light, overlay, shadow ? 0xB04A2A7A : color);
    }
}
