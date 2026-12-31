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
        camera(5, -64.5, -59, 61, 90, 4);     // собор
        shot(mc, 200, "4_cathedral");
        camera(5, 64.5, -59, 61, -90, 4);     // библиотека
        shot(mc, 200, "5_library");
        // дом в разрезе и внутри
        camera(5, 302, -59.6, 0, 90, 18);
        steps.add(new Step(80, () -> server(s -> Decor.house(s.overworld(), new BlockPos(300, -61, 0), -1,
                Blocks.CALCITE, Blocks.STRIPPED_SPRUCE_LOG, Decor.ROOFS[1]))));
        shot(mc, 200, "6_house_inside");
        camera(5, 286, -55, 12, -130, 12);
        shot(mc, 200, "7_house");
        // 5: боссы
        camera(5, -150, -52, -6, 0, 10);
        steps.add(new Step(100, () -> server(s -> {
            ServerLevel level = s.overworld();
            Build.box(level, new BlockPos(-150, -61, 25), -34, 0, -12, 34, 0, 24, Blocks.POLISHED_BLACKSTONE);
            Build.box(level, new BlockPos(-150, -60, 39), -30, 0, -3, 30, 4, 4, Blocks.POLISHED_BLACKSTONE_BRICKS);
            BeastKind[] front = {BeastKind.BOAR, BeastKind.SCORPION, BeastKind.GOLEM, BeastKind.SPIDER, BeastKind.FENRIR, BeastKind.TREANT, BeastKind.SLIME_KING};
            for (int i = 0; i < front.length; i++) beast(level, front[i], -150 + 23 - i * 7.6, -60, 19, 180);
            BeastKind[] back = {BeastKind.FROST_DRAGON, BeastKind.SERPENT, BeastKind.DRAGON, BeastKind.PHOENIX, BeastKind.BONE_DRAGON};
            for (int i = 0; i < back.length; i++) beast(level, back[i], -150 + 24 - i * 12, -55, 40, 180);
        })));
        shot(mc, 200, "5_bosses");
        steps.add(new Step(60, () -> {
            System.out.println("[dndmod-shots] ГОТОВО");
            mc.stop();
        }));
    }
}
