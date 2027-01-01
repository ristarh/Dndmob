package ru.dnd;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import static ru.dnd.Build.box;
import static ru.dnd.Build.set;

/** Большой дворец вокруг тронного зала и летающий стеклянный кит над столицей. */
class Palace {
    /** Полый этаж с окнами-арками, колоннами по стенам и карнизом-крышей. */
    private static void tier(ServerLevel level, BlockPos c, int rx, int rz, int from, int to, Block wall, Block roof) {
        for (int x = -rx; x <= rx; x++) for (int z = -rz; z <= rz; z++) {
            boolean edgeX = Math.abs(x) == rx, edgeZ = Math.abs(z) == rz;
            set(level, c.offset(x, from, z), Blocks.SMOOTH_QUARTZ);
            if (edgeX || edgeZ) {
                int t = edgeX ? z : x, k = Math.floorMod(t, 4);
                for (int y = from + 1; y <= to; y++) {
                    boolean window = k != 0 && y >= from + 2 && y <= to - 2 && !(edgeX && edgeZ);
                    set(level, c.offset(x, y, z), window ? Blocks.LIGHT_BLUE_STAINED_GLASS : k == 0 ? Blocks.QUARTZ_PILLAR : wall);
                }
            }
        }
        for (int x = -rx - 1; x <= rx + 1; x++) for (int z = -rz - 1; z <= rz + 1; z++) {
            if (Math.abs(x) >= rx || Math.abs(z) >= rz) set(level, c.offset(x, to + 1, z), roof);
        }
        box(level, c, -rx + 1, to + 1, -rz + 1, rx - 1, to + 1, rz - 1, Blocks.SMOOTH_QUARTZ);
    }

    private static void spire(ServerLevel level, BlockPos c, int r, int height, Block wall, Block roof) {
        for (int from = 0; from < height; from += 10) {
            tier(level, c, r, r, from, Math.min(from + 8, height), wall, roof);
        }
        int top = height + 2;
        for (int i = 0; i <= r + 1; i++) {
            int s = r + 1 - i;
            box(level, c, -s, top + i * 2, -s, s, top + i * 2 + 1, s, roof);
        }
        box(level, c, 0, top + r * 2 + 4, 0, 0, top + r * 2 + 8, 0, Blocks.GOLD_BLOCK);
        set(level, c.offset(0, top + r * 2 + 9, 0), Blocks.SEA_LANTERN);
    }

    /** c - центр пола тронного зала (он остаётся на месте). */
    static void build(ServerLevel level, BlockPos c, Block wall, Block roof) {
        // ярусы над тронным залом
        tier(level, c, 13, 10, 14, 22, wall, roof);
        tier(level, c, 9, 7, 23, 31, wall, roof);
        tier(level, c, 5, 4, 32, 39, wall, roof);
        // боковые крылья
        for (int side : new int[]{-1, 1}) {
            BlockPos wing = c.offset(side * 24, 0, -8);
            tier(level, wing, 8, 17, 0, 10, wall, roof);
            tier(level, wing, 6, 14, 11, 19, wall, roof);
            box(level, wing, -side * 8, 1, -1, -side * 8, 5, 1, Blocks.AIR);
            box(level, wing, -1, 1, 17, 1, 5, 17, Blocks.AIR);
            box(level, c, side * 16, 1, -1, side * 16, 5, 1, Blocks.AIR);
            spire(level, c.offset(side * 27, 0, -30), 5, 38, wall, roof);
            spire(level, c.offset(side * 27, 0, 10), 4, 30, wall, roof);
            // колоннада перед крыльями
            for (int x = 18; x <= 30; x += 4) box(level, c, side * x, 1, 13, side * x, 9, 13, Blocks.QUARTZ_PILLAR);
            box(level, c, Math.min(side * 18, side * 30), 10, 12, Math.max(side * 18, side * 30), 10, 13, Blocks.SMOOTH_QUARTZ);
            for (int x = 20; x <= 28; x += 8) Royal.place(level, c.offset(side * x, 8, 10), Royal.banner, Direction.SOUTH);
        }
        // главная белая башня за троном
        spire(level, c.offset(0, 0, -27), 8, 70, Blocks.QUARTZ_BRICKS, roof);
    }

    /** Огромный стеклянный кит, парящий над городом. Голова смотрит на +x. */
    static void whale(ServerLevel level, BlockPos center) {
        for (int x = -30; x <= 18; x++) {
            double t = x >= 0 ? x / 19.0 : -x / 31.0;
            double radius = x >= 0 ? 8.5 * Math.sqrt(1 - t * t) : 8.5 * (1 - t * 0.85);
            int lift = x < -8 ? (x + 8) * (x + 8) / 40 : 0;           // хвост загнут вверх
            int r = (int) Math.ceil(radius);
            for (int y = -r; y <= r; y++) for (int z = -r - 2; z <= r + 2; z++) {
                double d = Math.hypot(y * 1.25, z) / Math.max(radius, 1);
                if (d <= 1 && d > 0.72) {
                    set(level, center.offset(x, y + lift, z), y < 0 ? Blocks.WHITE_STAINED_GLASS : Blocks.LIGHT_BLUE_STAINED_GLASS);
                }
            }
            if (x % 6 == 0 && radius > 3) set(level, center.offset(x, lift, 0), Blocks.SEA_LANTERN);
        }
        for (int i = 0; i <= 10; i++) {                                // хвостовой и боковые плавники
            box(level, center, -31 - i / 2, 13, i, -29 - i / 3, 13, i, Blocks.BLUE_STAINED_GLASS);
            box(level, center, -31 - i / 2, 13, -i, -29 - i / 3, 13, -i, Blocks.BLUE_STAINED_GLASS);
            box(level, center, -i / 2, -4 - i / 3, 7 + i, 4 - i / 2, -4 - i / 3, 7 + i, Blocks.BLUE_STAINED_GLASS);
            box(level, center, -i / 2, -4 - i / 3, -7 - i, 4 - i / 2, -4 - i / 3, -7 - i, Blocks.BLUE_STAINED_GLASS);
        }
        for (int z : new int[]{-6, 6}) set(level, center.offset(13, 0, z), Blocks.SEA_LANTERN);
    }
}
