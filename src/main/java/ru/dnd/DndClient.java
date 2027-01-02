package ru.dnd;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.minecraft.client.model.geom.ModelLayerLocation;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

@Mod(value = "dndmod", dist = Dist.CLIENT)
public class DndClient {
    static final Map<String, ModelLayerLocation> LAYERS = new HashMap<>();

    static final Map<String, ModelLayerLocation> BEAST_LAYERS = new HashMap<>();
    static final Map<String, JsonObject> BEASTS = new HashMap<>();

    public DndClient(IEventBus modBus) {
        modBus.addListener(DndClient::layers);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(DndMod.NPC, NpcRenderer::new);
            event.registerEntityRenderer(Wagon.TYPE, WagonRenderer::new);
            event.registerEntityRenderer(Siege.TYPE, SiegeRenderer::new);
            event.registerEntityRenderer(Familiars.BEAST, BeastRenderer::new);
        });
    }

    private static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        try (Reader reader = new InputStreamReader(
                DndClient.class.getResourceAsStream("/assets/dndmod/beasts.json"), StandardCharsets.UTF_8)) {
            JsonObject beasts = JsonParser.parseReader(reader).getAsJsonObject();
            for (String key : beasts.keySet()) {
                ModelLayerLocation layer = new ModelLayerLocation(DndMod.id("beast_" + key), "main");
                JsonObject spec = beasts.getAsJsonObject(key);
                event.registerLayerDefinition(layer, () -> BeastModel.createLayer(spec));
                BEAST_LAYERS.put(key, layer);
                BEASTS.put(key, spec);
            }
        } catch (IOException e) {
            throw new RuntimeException("Не прочитал beasts.json", e);
        }
        event.registerLayerDefinition(WagonRenderer.LAYER, WagonRenderer::createLayer);
        try (Reader reader = new InputStreamReader(
                DndClient.class.getResourceAsStream("/assets/dndmod/models.json"), StandardCharsets.UTF_8)) {
            JsonObject models = JsonParser.parseReader(reader).getAsJsonObject();
            for (String key : models.keySet()) {
                ModelLayerLocation layer = new ModelLayerLocation(DndMod.id(key), "main");
                JsonObject spec = models.getAsJsonObject(key);
                event.registerLayerDefinition(layer, () -> NpcModel.createLayer(spec));
                LAYERS.put(key, layer);
            }
        } catch (IOException e) {
            throw new RuntimeException("Не прочитал models.json", e);
        }
    }
}
