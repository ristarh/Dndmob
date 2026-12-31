package ru.dnd;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.ArrayList;
import java.util.List;

/** Сам заселяет новый мир: столицы кольцом вокруг спавна, рядом деревни и гильдии. */
class AutoWorld {
    private record Job(String command, int x, int z, int offset) {}

    private static List<Job> plan(BlockPos spawn) {
        List<Job> jobs = new ArrayList<>();
        jobs.add(new Job("dnd academy", spawn.getX() + 90, spawn.getZ(), 26));
        List<String> races = new ArrayList<>(DndMod.instance.config.races.keySet());
        for (int i = 0; i < races.size(); i++) {
            double angle = Math.PI * 2 * i / races.size();
            // люди ближе всех к спавну, остальные дальше
            int radius = i == 0 ? 200 : 700;
            int x = spawn.getX() + (int) (Math.cos(angle) * radius);
            int z = spawn.getZ() + (int) (Math.sin(angle) * radius);
            String race = races.get(i);
            jobs.add(new Job("dnd city " + race, x, z, 22));
            jobs.add(new Job("dnd village " + race, x + 80, z, 17));
            jobs.add(new Job("dnd guild " + race, x, z + 80, 22));
        }
        // крепости и подземелья
        String[] forts = {"human", "orc", "goblin", "demon", "dragon", "wolf"};
        for (int i = 0; i < forts.length; i++) {
            double angle = Math.PI * 2 * (i + 0.5) / forts.length;
            jobs.add(new Job("dnd fortress " + forts[i], spawn.getX() + (int) (Math.cos(angle) * 450),
                    spawn.getZ() + (int) (Math.sin(angle) * 450), 28));
        }
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * 2 * (i + 0.25) / 8;
            jobs.add(new Job("dnd dungeon", spawn.getX() + (int) (Math.cos(angle) * 330),
                    spawn.getZ() + (int) (Math.sin(angle) * 330), 0));
        }
        return jobs;
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("dnd")
                        .then(Commands.literal("dungeon").requires(s -> s.hasPermission(2)).executes(c -> {
                            var source = c.getSource();
                            BlockPos at = BlockPos.containing(source.getPosition()).offset(0, -1, 0);
                            // если вызвал игрок, вход появляется в стороне от него
                            if (source.getEntity() != null) at = at.offset(0, 0, 10);
                            Dungeon.build(source.getLevel(), at);
                            remember("dungeon", at);
                            source.sendSuccess(() -> Component.literal("Где-то рядом открылось подземелье..."), false);
                            return 1;
                        }))
                        .then(Commands.literal("fortress").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("race", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(c -> {
                                    var source = c.getSource();
                                    String id = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "race");
                                    Config.Race race = DndMod.instance.config.races.get(id);
                                    if (race == null) return 0;
                                    BlockPos o = BlockPos.containing(source.getPosition()).offset(0, -1, 28);
                                    for (int x = -24; x <= 24; x += 8) for (int z = -24; z <= 24; z += 8) source.getLevel().getChunkAt(o.offset(x, 0, z));
                                    Cities.fortress(source.getLevel(), o, id, race);
                                    remember("fort_" + id, o);
                                    source.sendSuccess(() -> Component.literal("Крепость построена."), false);
                                    return 1;
                                })))
                        .then(Commands.literal("map").executes(c -> {
                    DndMod.instance.state.cities.forEach((key, city) -> c.getSource().sendSuccess(
                            () -> Component.literal(key + ": x " + city.x + ", z " + city.z), false));
                    return 1;
                        }))));
    }

    private static void remember(String kind, BlockPos pos) {
        State state = DndMod.instance.state;
        int n = 1;
        while (state.cities.containsKey(kind + "_" + n)) n++;
        State.City c = new State.City();
        c.x = pos.getX();
        c.y = pos.getY();
        c.z = pos.getZ();
        c.jailZ = 10;
        state.cities.put(kind + "_" + n, c);
    }

    /** Строит по одному месту раз в 5 секунд, чтобы сервер не завис. */
    static void tick(MinecraftServer server) {
        State state = DndMod.instance.state;
        if (!DndMod.instance.config.autoBuild || server.getTickCount() % 100 != 0
                || server.getPlayerList().getPlayers().isEmpty()) return;
        ServerLevel level = server.overworld();
        List<Job> jobs = plan(level.getSharedSpawnPos());
        if (state.autoStep >= jobs.size()) return;
        Job job = jobs.get(state.autoStep);
        level.getChunk(job.x >> 4, job.z >> 4);
        int ground = Math.max(level.getSeaLevel(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, job.x, job.z));
        Vec3 from = new Vec3(job.x + 0.5, ground, job.z - job.offset + 0.5);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack()
                .withLevel(level).withPosition(from).withPermission(4).withSuppressedOutput(), job.command);
        state.autoStep++;
        state.save(server);
        if (state.autoStep == jobs.size()) {
            server.getPlayerList().broadcastSystemMessage(Component.literal(
                    "Королевство Астерия заселено! Список мест: /dnd map").withStyle(ChatFormatting.GOLD), false);
        }
    }
}
