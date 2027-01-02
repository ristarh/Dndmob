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
            mc.options.renderDistance().set(32);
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

    private static void playerCommand(int wait, String command) {
        steps.add(new Step(wait, () -> server(s -> s.getCommands().performPrefixedCommand(
                s.getPlayerList().getPlayers().get(0).createCommandSourceStack().withPermission(4), command))));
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
        // катакомбы: вход (0, -61, 0), центр в (0, -61, -102)
        camera(20, 0.5, -20, 20, 180, 35);
        command(100, 0, 0, "dnd catacombs");
        steps.add(new Step(100, () -> {
            if (Catacombs.busy()) index--;
        }));
        command(40, 0, 0, "effect give @a minecraft:night_vision infinite 0 true");
        command(5, 0, 0, "kill @e[type=minecraft:slime]");
        camera(5, 0.5, -55, -91.5, 180, 12);          // центральное святилище с боссом
        shot(mc, 300, "1_boss");
        command(5, 0, 0, "kill @e[tag=dnd_crypt_boss]");
        camera(5, 2.5, -57.5, -107.5, 150, 18);       // саркофаг богини
        shot(mc, 300, "2_sarcophagus");
        command(5, 0, 0, "execute positioned 0.5 -60 -103 run dnd goddess sun");
        camera(5, 0.5, -57.5, -99, 180, 8);
        shot(mc, 100, "3_goddess");
        // приём клинка на открытой площадке
        camera(20, 300.5, -57, 306.5, 180, 22);
        command(5, 300, 300, "time set 13000");
        command(10, 300, 300, "item replace entity @a weapon.mainhand with dndmod:blade_flame");
        shot(mc, 100, "4_blades");
        // королевства: Атлантида, команды, король, война, рейд
        camera(10, 600.5, -36, 545.5, 0, 22);
        command(100, 600, 565, "kingdom atlantis");
        shot(mc, 300, "5_atlantis");
        camera(10, 600.5, -57, 608.5, 180, 8);
        shot(mc, 100, "6_queen");
        steps.add(new Step(5, () -> server(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().get(0);
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().invulnerable = true;
            p.teleportTo(s.overworld(), 600.5, -59, 606.5, 180, 0);
        })));
        for (String c : new String[]{"kingdom list", "kingdom info atlantis", "kingdom trade atlantis", "kingdom relations",
                "kingdom haggle atlantis", "kingdom war valheim asphodel", "kingdom pay atlantis 5", "kingdom buyland atlantis"}) {
            steps.add(new Step(20, () -> server(s -> s.getCommands().performPrefixedCommand(
                    s.getPlayerList().getPlayers().get(0).createCommandSourceStack().withPermission(4), c))));
        }
        steps.add(new Step(40, () -> {
            mc.options.hideGui = false;
            mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen(""));
        }));
        steps.add(new Step(40, () -> Screenshot.grab(mc.gameDirectory, "7_chat.png", mc.getMainRenderTarget(), message -> {})));
        steps.add(new Step(10, () -> mc.setScreen(null)));
        // война: 200 против 150 у стен Атлантиды (центр 600, 600)
        steps.add(new Step(10, () -> server(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().get(0);
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().invulnerable = true;
            p.teleportTo(s.overworld(), 600.5, -60, 695.5, 180, 0);
            Rpg.give(p, 20000);
        })));
        playerCommand(40, "war attack atlantis 200");
        camera(60, 625.5, -38, 700.5, 130, 32);
        shot(mc, 100, "8_armies");
        playerCommand(5, "war charge");
        camera(100, 622.5, -48, 682.5, 110, 30);
        shot(mc, 60, "9_battle");
        steps.add(new Step(5, () -> server(s -> System.out.println("[dndmod-shots] тик сервера в бою, мс: "
                + s.getAverageTickTimeNanos() / 1000000.0))));
        int[] waited = {0};
        steps.add(new Step(100, () -> {
            if (War.busy() && waited[0]++ < 150) index--;
        }));
        camera(20, 598.5, -50, 630.5, 180, -8);
        shot(mc, 200, "10_flag");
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
