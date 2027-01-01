package ru.dnd;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Только для проверки на сборочном сервере: создаёт мир, строит сцены и делает скриншоты. */
@EventBusSubscriber(modid = "dndmod", value = Dist.CLIENT)
public class Shots {
    private record Step(int delay, Runnable action) {}

    private static final List<Step> steps = new ArrayList<>();
    private static int timer, index;
    private static boolean started;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("dndmod.shots")) return;
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null) return;
            started = true;
            mc.options.pauseOnLostFocus = false;
            mc.options.renderDistance().set(12);
            mc.options.simulationDistance().set(8);
            DndMod.instance.config.autoBuild = false;
            plan(mc);
            mc.createWorldOpenFlows().createFreshLevel("shots",
                    new LevelSettings("shots", GameType.CREATIVE, false, Difficulty.EASY, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(1234L, false, false),
                    registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                    mc.screen);
            return;
        }
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null || index >= steps.size()) return;
        if (++timer < steps.get(index).delay) return;
        timer = 0;
        Step step = steps.get(index++);
        System.out.println("[dndmod-shots] шаг " + index + "/" + steps.size());
        step.action.run();
    }

    private static void server(Consumer<MinecraftServer> action) {
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> {
            try {
                action.accept(server);
            } catch (Throwable e) {
                System.out.println("[dndmod-shots] ОШИБКА: " + e);
                e.printStackTrace();
            }
        });
    }

    private static void command(int wait, double x, double z, String command) {
        steps.add(new Step(wait, () -> server(s -> s.getCommands().performPrefixedCommand(
                s.createCommandSourceStack().withPosition(new Vec3(x, -60, z)).withPermission(4), command))));
    }

    private static void camera(int wait, double x, double y, double z, float yaw, float pitch) {
        steps.add(new Step(wait, () -> server(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().get(0);
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(s.overworld(), x, y, z, yaw, pitch);
        })));
    }

    private static void shot(Minecraft mc, int wait, String name) {
        steps.add(new Step(wait, () -> {
            mc.options.hideGui = true;
            Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), message -> {});
        }));
    }

    private static void freeze(Mob mob, float yaw) {
        if (mob == null) return;
        mob.setNoAi(true);
        mob.setYRot(yaw);
        mob.yBodyRot = yaw;
        mob.yHeadRot = yaw;
    }

    private static void beast(ServerLevel level, BeastKind kind, double x, double y, double z, float yaw) {
        freeze(Familiars.spawnBeast(level, kind, x, y, z, yaw, 1, 1), yaw);
    }

    private static void npc(ServerLevel level, double x, double y, double z, float yaw, String race, int look, String name) {
        DndNpc npc = Build.person(level, BlockPos.containing(x, y, z), race, look, name, "", 2);
        if (npc == null) return;
        npc.moveTo(x, y, z, yaw, 0);
        freeze(npc, yaw);
    }

    private static void plan(Minecraft mc) {
        for (String rule : new String[]{"gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
                "gamerule doMobSpawning false", "time set 4000", "weather clear", "gamerule sendCommandFeedback false"}) {
            command(5, 0, 0, rule);
        }
        // столица людей: origin = (0, -61, 89)
        camera(20, 0, -5, 205, 180, 34);
        command(100, 0, 0, "dnd city human");
        command(100, 0, 0, "kill @e[type=minecraft:slime]");
        shot(mc, 600, "1_city");
        camera(5, 3.5, -55, 122, 176, 4);
        shot(mc, 200, "2_street");
        camera(5, 0.5, -57, 61, 180, 8);      // тронный зал
        shot(mc, 200, "3_throne");
        camera(5, 0.5, -58.5, 44, 180, 6);    // трон вблизи
        command(10, 0, 0, "execute positioned 0.5 -59 39 run tp @e[type=dndmod:npc,distance=..7] ~8 ~ ~4");
        shot(mc, 100, "4_throne_close");
        camera(5, 0.5, -53, 89, 180, -2);     // фасад замка с гербами
        shot(mc, 200, "5_castle");
        camera(5, 400, -36, 112, 180, 30);    // лес
        command(100, 400, 0, "dnd forest");
        shot(mc, 400, "6_forest");
        steps.add(new Step(5, () -> {
            net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(), true, mc.level.registryAccess());
            var tab = net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.get(DndMod.id("tab"));
            System.out.println("[dndmod-shots] предметов во вкладке: " + (tab == null ? -1 : tab.getDisplayItems().size()));
        }));
        steps.add(new Step(60, () -> {
            System.out.println("[dndmod-shots] ГОТОВО");
            mc.stop();
        }));
    }
}
