package ru.dnd;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

/** Модель собирается из assets/dndmod/models.json (его пишет tools/models.py). */
public class NpcModel extends HumanoidModel<DndNpc> {
    public NpcModel(ModelPart root) { super(root); }

    static LayerDefinition createLayer(JsonObject spec) {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0f);
        PartDefinition root = mesh.getRoot();
        JsonObject parts = spec.getAsJsonObject("parts");
        part(root, parts, "head", 0, 0, 0);
        part(root, parts, "body", 0, 0, 0);
        part(root, parts, "right_arm", -5, 2, 0);
        part(root, parts, "left_arm", 5, 2, 0);
        part(root, parts, "right_leg", -2, 12, 0);
        part(root, parts, "left_leg", 2, 12, 0);
        part(root.getChild("right_arm"), parts, "wound_r", 0, 0, 0);
        part(root.getChild("left_arm"), parts, "wound_l", 0, 0, 0);
        part(root.getChild("body"), parts, "wound_b", 0, 0, 0);
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        return LayerDefinition.create(mesh, spec.get("w").getAsInt(), spec.get("h").getAsInt());
    }

    @Override
    public void setupAnim(DndNpc npc, float swing, float amount, float age, float yaw, float pitch) {
        super.setupAnim(npc, swing, amount, age, yaw, pitch);
        rightArm.getChild("wound_r").visible = (npc.wounds() & 1) != 0;
        leftArm.getChild("wound_l").visible = (npc.wounds() & 2) != 0;
        body.getChild("wound_b").visible = (npc.wounds() & 4) != 0;
        if (npc.casting() > 0) {
            rightArm.xRot = -2.3f + (float) Math.sin(age * 0.8f) * 0.25f;
            rightArm.yRot = -0.2f;
            leftArm.xRot = -1.4f;
            leftArm.yRot = 0.4f;
        }
        if (npc.kneeling()) {
            rightLeg.xRot = leftLeg.xRot = 1.5f;
            rightLeg.yRot = leftLeg.yRot = 0;
            if (npc.mood() == DndNpc.BEG) {      // руки сложены в мольбе, голова опущена
                rightArm.xRot = leftArm.xRot = -1.3f;
                rightArm.yRot = -0.5f;
                leftArm.yRot = 0.5f;
                head.xRot = 0.35f;
            } else {                             // руки вверх
                rightArm.xRot = leftArm.xRot = -3.0f;
            }
        }
    }

    private static void part(PartDefinition root, JsonObject parts, String name, float x, float y, float z) {
        CubeListBuilder cubes = CubeListBuilder.create();
        for (JsonElement element : parts.getAsJsonArray(name)) {
            JsonArray a = element.getAsJsonArray();
            cubes.texOffs(a.get(0).getAsInt(), a.get(1).getAsInt()).addBox(
                    a.get(2).getAsFloat(), a.get(3).getAsFloat(), a.get(4).getAsFloat(),
                    a.get(5).getAsFloat(), a.get(6).getAsFloat(), a.get(7).getAsFloat());
        }
        root.addOrReplaceChild(name, cubes, PartPose.offset(x, y, z));
    }
}
