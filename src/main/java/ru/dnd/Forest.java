package ru.dnd;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import static ru.dnd.Build.*;

/** Лес Астерии с лесным поселением людей: хижины, костёр и жители. */
class Forest {
    static final int RADIUS = 40;

    private static void tree(ServerLevel level, BlockPos p, int kind) {
        Block log = switch (kind % 4) { case 0 -> Blocks.OAK_LOG; case 1 -> Blocks.BIRCH_LOG; case 2 -> Blocks.SPRUCE_LOG; default -> Blocks.CHERRY_LOG; };
        Block leaf = switch (kind % 4) { case 0 -> Blocks.OAK_LEAVES; case 1 -> Blocks.BIRCH_LEAVES; case 2 -> Blocks.SPRUCE_LEAVES; default -> Blocks.CHERRY_LEAVES; };
        int h = 5 + kind % 3;
        for (int y = h - 2; y <= h + 2; y++) {
            int r = y >= h + 1 ? 1 : 2;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                if (Math.abs(x) + Math.abs(z) < r * 2) set(level, p.offset(x, y, z), leaf);
            }
        }
        for (int y = 1; y <= h; y++) set(level, p.above(y), log);
    }

    static void build(ServerLevel level, BlockPos o) {
        ground(level, o, RADIUS, Blocks.GRASS_BLOCK, 16);
        for (int x = -RADIUS + 2; x <= RADIUS - 2; x++) for (int z = -RADIUS + 2; z <= RADIUS - 2; z++) {
            if (Math.abs(x) <= 1 || Math.abs(z) <= 1) set(level, o.offset(x, 0, z), Blocks.DIRT_PATH);
        }
        // деревья и трава; поляна с хижинами в середине остаётся свободной
        int n = 0;
        for (int x = -36; x <= 36; x += 6) for (int z = -36; z <= 36; z += 6) {
            n++;
            int dx = x + Math.floorMod(n * 7, 3) - 1, dz = z + Math.floorMod(n * 5, 3) - 1;
            if (Math.abs(dx) < 21 && Math.abs(dz) < 21 || Math.abs(dx) < 4 || Math.abs(dz) < 4) continue;
            tree(level, o.offset(dx, 0, dz), n * 3 + n / 7);
            Royal.flower(level, o.offset(dx + 3, 0, dz + 2), 3 + n % 6);
            set(level, o.offset(dx - 2, 1, dz + 3), n % 2 == 0 ? Blocks.SHORT_GRASS : Blocks.FERN);
        }
        int i = 0;
        for (int[] at : new int[][]{{-13, -13}, {13, -13}, {-13, 13}, {13, 13}}) {
            Decor.house(level, o.offset(at[0], 0, at[1]), at[0] > 0 ? -1 : 1, Blocks.STRIPPED_OAK_LOG, Blocks.SPRUCE_LOG, Decor.ROOFS[i++ % 2 == 0 ? 3 : 4]);
        }
        set(level, o.offset(0, 1, 0), Blocks.CAMPFIRE);
        for (int[] at : new int[][]{{-3, 0}, {3, 0}, {0, -3}, {0, 3}}) set(level, o.offset(at[0], 1, at[1]), Blocks.OAK_LOG);
        set(level, o.offset(-5, 1, -6), Blocks.SPRUCE_LOG);
        set(level, o.offset(-5, 2, -6), Blocks.SPRUCE_LOG);
        Royal.place(level, o.offset(-5, 2, -5), Royal.treeEmblem, Direction.SOUTH);

        Config.Race human = DndMod.instance.config.races.get("human");
        String[] jobs = {"Охотник", "Травница", "Лесоруб", "Рыбачка", "Лесник", "Знахарка", "Пасечник", "Ткачиха"};
        for (int k = 0; k < jobs.length; k++) {
            int look = k % 2 == 0 ? 3 + k / 2 % 3 : k / 2 % 3;
            person(level, o.offset((k % 4) * 4 - 6, 1, k < 4 ? -6 : 6), "human", look,
                    jobs[k] + " " + human.names.get((k + 2) % human.names.size()), "", 14);
        }
        State.City place = new State.City();
        place.x = o.getX(); place.y = o.getY(); place.z = o.getZ(); place.r = RADIUS;
        DndMod.instance.state.cities.put("forest", place);
        DndMod.instance.state.save(level.getServer());
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("dnd").then(Commands.literal("forest").requires(s -> s.hasPermission(2)).executes(c -> {
                    BlockPos o = BlockPos.containing(c.getSource().getPosition()).offset(0, -1, RADIUS + 5);
                    if (DndMod.instance.state.cities.containsKey("forest") || tooClose(o, RADIUS)) {
                        c.getSource().sendFailure(Component.literal("Лес уже есть (/dnd tp forest) или здесь слишком близко постройки."));
                        return 0;
                    }
                    build(c.getSource().getLevel(), o);
                    c.getSource().sendSuccess(() -> Component.literal("Лес с поселением построен."), false);
                    return 1;
                }))));
    }
}
