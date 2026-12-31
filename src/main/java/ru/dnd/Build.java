package ru.dnd;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Общие кирпичики для построек. */
class Build {
    static void set(ServerLevel level, BlockPos pos, Block block) {
        BlockState state = block.defaultBlockState();
        if (state.hasProperty(LeavesBlock.PERSISTENT)) state = state.setValue(LeavesBlock.PERSISTENT, true);
        level.setBlock(pos, state, 2);
    }

    static void box(ServerLevel level, BlockPos o, int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) set(level, o.offset(x, y, z), block);
    }

    /** Ровная площадка с фундаментом и расчищенным воздухом. */
    static void ground(ServerLevel level, BlockPos o, int r, Block floor, int clear) {
        for (int x = -r; x <= r; x += 8) for (int z = -r; z <= r; z += 8) level.getChunkAt(o.offset(x, 0, z));
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                box(level, o, x, -2, z, x, -1, z, Blocks.STONE);
                set(level, o.offset(x, 0, z), floor);
                for (int y = 1; y <= clear; y++) {
                    BlockPos at = o.offset(x, y, z);
                    if (!level.getBlockState(at).isAir()) set(level, at, Blocks.AIR);
                }
            }
        }
    }

    static void tower(ServerLevel level, BlockPos c, int half, int height, Block wall, Block roof) {
        for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
            boolean edge = Math.abs(x) == half || Math.abs(z) == half;
            for (int y = 1; y <= height; y++) if (edge) set(level, c.offset(x, y, z), y % 5 == 3 && (x == 0 || z == 0) ? Blocks.GLASS : wall);
        }
        for (int i = 0; i <= half + 1; i++) {
            int s = half + 1 - i;
            box(level, c, -s, height + 1 + i, -s, s, height + 1 + i, s, roof);
        }
        set(level, c.offset(0, height + half + 3, 0), Blocks.GLOWSTONE);
    }

    static boolean tooClose(BlockPos o, int r) {
        for (State.City c : DndMod.instance.state.cities.values()) {
            int need = r + c.r + 2;
            if (Math.abs(c.x - o.getX()) < need && Math.abs(c.z - o.getZ()) < need && Math.abs(c.y - o.getY()) < 24) return true;
        }
        return false;
    }

    static DndNpc person(ServerLevel level, BlockPos pos, String race, int look, String name, String role, int roam) {
        DndNpc npc = DndMod.NPC.create(level);
        if (npc == null) return null;
        Config.Race r = DndMod.instance.config.races.get(race);
        npc.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        boolean female = look < 3;
        npc.setup(race, look, name, female ? "Ты взрослая женщина." : "Ты взрослый мужчина.", r.height);
        npc.role = role;
        npc.restrictTo(pos, roam);
        level.addFreshEntity(npc);
        return npc;
    }
}
