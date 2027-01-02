package ru.dnd;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static ru.dnd.Build.box;
import static ru.dnd.Build.set;

/** Эльфийская столица: Мировое древо, кольца великанов, обставленные дома на ветвях и подвесные мосты. */
class WorldTree {
    /** Где стоят деревья с домами: угол в градусах, радиус кольца, высота площадки. */
    static final int[][] TREES = {
            {0, 38, 14}, {45, 38, 20}, {90, 38, 14}, {135, 38, 20}, {180, 38, 14}, {225, 38, 20}, {270, 38, 14}, {315, 38, 20},
            {22, 66, 16}, {60, 66, 24}, {112, 66, 16}, {158, 66, 24}, {202, 66, 16}, {292, 66, 24}, {338, 66, 16}};

    static BlockPos platform(BlockPos o, int i) {
        double a = Math.toRadians(TREES[i][0]);
        return o.offset((int) Math.round(Math.cos(a) * TREES[i][1]), TREES[i][2], (int) Math.round(Math.sin(a) * TREES[i][1]));
    }

    static void build(ServerLevel level, BlockPos o) {
        Random random = new Random(o.asLong());
        heart(level, o, random);
        List<BlockPos> inner = new ArrayList<>(), outer = new ArrayList<>();
        for (int i = 0; i < TREES.length; i++) {
            BlockPos p = platform(o, i);
            (TREES[i][1] < 50 ? inner : outer).add(p);
            tree(level, new BlockPos(p.getX(), o.getY(), p.getZ()), p.getY() - o.getY(), i, random);
        }
        for (int i = 0; i < inner.size(); i++) bridge(level, inner.get(i), inner.get((i + 1) % inner.size()));
        for (int i = 0; i + 1 < outer.size(); i++) {
            if (outer.get(i).distSqr(outer.get(i + 1)) < 55 * 55) bridge(level, outer.get(i), outer.get(i + 1));
        }
        residents(level, o);
    }

    /** Ствол от земли: корни, кольца коры и толщина, убывающая кверху. */
    private static void trunk(ServerLevel level, BlockPos base, int height, int radius, Block bark) {
        for (int y = 1; y <= height; y++) {
            double r = radius * (1 - 0.35 * y / height) + (y < 5 ? (5 - y) * 0.5 : 0);
            int n = (int) Math.ceil(r);
            for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) {
                if (x * x + z * z <= r * r) set(level, base.offset(x, y, z), (x * 3 + z * 5 + y / 4) % 7 == 0 ? Blocks.STRIPPED_OAK_WOOD : bark);
            }
        }
        for (int i = 0; i < 6; i++) {                                   // корни
            double a = i * Math.PI / 3 + 0.4;
            for (int d = radius; d < radius * 2 + 2; d++) {
                int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
                set(level, base.offset(x, Math.max(1, (radius * 2 + 2 - d) / 2), z), bark);
                set(level, base.offset(x, 1, z), bark);
            }
        }
    }

    private static void crown(ServerLevel level, BlockPos c, int r, int h, Random random) {
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = -h; y <= h; y++) {
            double d = (x * x + z * z) / (double) (r * r) + y * y / (double) (h * h);
            if (d > 1 || d < 0.45 && random.nextInt(5) != 0) continue;  // внутри крона редкая
            if (d > 0.85 && random.nextInt(3) == 0) continue;
            BlockPos at = c.offset(x, y, z);
            if (!level.getBlockState(at).isAir()) continue;
            int pick = random.nextInt(100);
            set(level, at, pick < 12 ? Blocks.CHERRY_LEAVES : pick < 22 ? Blocks.FLOWERING_AZALEA_LEAVES
                    : pick == 99 ? Blocks.PEARLESCENT_FROGLIGHT : Blocks.AZALEA_LEAVES);
        }
    }

    private static void lantern(ServerLevel level, BlockPos top, int chain) {
        for (int i = 0; i < chain; i++) set(level, top.below(i), Blocks.CHAIN);
        level.setBlock(top.below(chain), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 2);
    }

    /** Великое древо в центре: тронный зал внутри ствола и крона над всем городом. */
    private static void heart(ServerLevel level, BlockPos o, Random random) {
        trunk(level, o, 56, 11, Blocks.OAK_WOOD);
        // зал в стволе с тремя арками
        for (int y = 1; y <= 10; y++) for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) {
            if (x * x + z * z <= (y > 8 ? 36 : 56)) set(level, o.offset(x, y, z), Blocks.AIR);
        }
        for (int y = 1; y <= 5; y++) for (int d = 5; d <= 15; d++) for (int w = -2; w <= 2; w++) {
            set(level, o.offset(w, y, d), Blocks.AIR);
            set(level, o.offset(d, y, w), Blocks.AIR);
            set(level, o.offset(-d, y, w), Blocks.AIR);
        }
        for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
            if (x * x + z * z <= 56) set(level, o.offset(x, 0, z), Math.abs(x) <= 1 ? Blocks.LIME_WOOL : Blocks.BIRCH_PLANKS);
        }
        box(level, o, -3, 1, -7, 3, 1, -5, Blocks.MOSS_BLOCK);
        Royal.place(level, o.offset(0, 2, -6), Royal.throne, Direction.SOUTH);
        for (int x : new int[]{-2, 2}) Royal.place(level, o.offset(x, 4, -6), Royal.banner, Direction.SOUTH);
        for (int x : new int[]{-5, 5}) for (int z : new int[]{-3, 3}) {
            set(level, o.offset(x, 1, z), Blocks.FLOWERING_AZALEA);
            lantern(level, o.offset(x, 10, z), 3);
        }
        set(level, o.offset(0, 10, 0), Blocks.PEARLESCENT_FROGLIGHT);
        // крона и толстые ветви
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            for (int d = 5; d < 30; d++) {
                BlockPos at = o.offset((int) Math.round(Math.cos(a) * d), 44 + d / 3, (int) Math.round(Math.sin(a) * d));
                box(level, at, 0, 0, 0, 1, 1, 1, Blocks.OAK_WOOD);
                if (d % 7 == 0) lantern(level, at.below(), 3 + d % 5);
            }
        }
        crown(level, o.offset(0, 60, 0), 36, 17, random);
    }

    /** Дерево с круглой площадкой, перилами, лестницей и обставленным домом. */
    private static void tree(ServerLevel level, BlockPos base, int deck, int index, Random random) {
        int height = deck + 16;
        trunk(level, base, height, 3, index % 3 == 0 ? Blocks.DARK_OAK_WOOD : Blocks.OAK_WOOD);
        BlockPos c = base.above(deck);
        for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) {
            double d = Math.hypot(x, z);
            if (d > 10) continue;
            set(level, c.offset(x, 0, z), d > 9 ? Blocks.STRIPPED_OAK_LOG : Blocks.SPRUCE_PLANKS);
            if (d > 9) set(level, c.offset(x, 1, z), Blocks.OAK_FENCE);
            for (int y = 1; y <= 12; y++) if (d <= 9) set(level, c.offset(x, y, z), Blocks.AIR);
        }
        for (int i = 0; i < 4; i++) {                                    // подпорки
            Direction side = Direction.from2DDataValue(i);
            for (int d = 4; d <= 8; d++) set(level, c.relative(side, d).below(9 - d), Blocks.OAK_WOOD);
        }
        // дом стоит чуть в стороне, ствол уходит за его спиной вверх
        int door = index % 2 == 0 ? 1 : -1;
        int[] styles = {0, 4, 5, 1, 9};
        BlockPos home = c.offset(door * 1, 0, 0);
        Homes.build(level, home, door, styles[index % styles.length], base.asLong() + index);
        for (int y = deck + 10; y <= height; y++) box(level, base, -1, y, -1, 1, y, 1, Blocks.OAK_WOOD);
        crown(level, base.above(height + 3), 11, 6, random);
        // лестница на стволе: стоит на южной стороне, в площадке оставлен люк
        for (int y = 1; y <= deck + 1; y++) {
            set(level, base.offset(0, y, 7), Blocks.OAK_WOOD);
            level.setBlock(base.offset(0, y, 8), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH), 2);
        }
        for (int a = 0; a < 4; a++) {
            Direction side = Direction.from2DDataValue(a);
            BlockPos post = c.relative(side, 8).relative(side.getClockWise(), 4);
            set(level, post.above(), Blocks.OAK_FENCE);
            set(level, post.above(2), Blocks.OAK_FENCE);
            set(level, post.above(3), Blocks.LANTERN);
        }
    }

    /** Подвесной мост между площадками, с проходами в перилах. */
    private static void bridge(ServerLevel level, BlockPos a, BlockPos b) {
        double dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ(), length = Math.hypot(dx, dz);
        if (length < 20) return;
        for (double s = 8; s <= length - 8; s += 0.5) {
            double t = s / length, sag = Math.sin(Math.PI * (s - 8) / (length - 16)) * 2;
            int y = (int) Math.round(a.getY() + (b.getY() - a.getY()) * (s - 8) / (length - 16) - sag);
            y = Math.max(Math.min(a.getY(), b.getY()) - 2, Math.min(Math.max(a.getY(), b.getY()), y));
            for (int w = -2; w <= 2; w++) {
                BlockPos at = new BlockPos((int) Math.round(a.getX() + dx * t - dz / length * w), y,
                        (int) Math.round(a.getZ() + dz * t + dx / length * w));
                if (Math.abs(w) <= 1) {
                    set(level, at, Blocks.SPRUCE_PLANKS);
                    for (int h = 1; h <= 3; h++) set(level, at.above(h), Blocks.AIR);
                } else if (s > 11 && s < length - 11) {
                    set(level, at.above(), Blocks.OAK_FENCE);
                }
            }
        }
    }

    private static void residents(ServerLevel level, BlockPos o) {
        Config.Race race = DndMod.instance.config.races.get("elf");
        for (int i = 0; i < TREES.length; i++) {
            BlockPos p = platform(o, i);
            int look = i % 6;
            Build.person(level, p.offset(0, 1, -7), "elf", look,
                    race.names.get(i % race.names.size()), "", 4);
        }
    }

    /** /dnd worldtree: поставить новую столицу эльфов там, где стоишь. */
    static int command(ServerLevel level, BlockPos here) {
        BlockPos o = here.offset(0, -1, Cities.radius(true) + 5);
        State.City old = DndMod.instance.state.cities.remove("elf");
        if (Build.tooClose(o, Cities.radius(true))) {
            if (old != null) DndMod.instance.state.cities.put("elf", old);
            return 0;
        }
        Config.Race race = DndMod.instance.config.races.get("elf");
        Cities.build(level, o, "elf", race, true);
        Cities.populate(level, o, "elf", race, true);
        State.City c = new State.City();
        c.x = o.getX(); c.y = o.getY(); c.z = o.getZ();
        c.jailZ = Cities.jailDistance(true);
        c.jailX = Cities.jailX(true);
        c.r = Cities.radius(true);
        DndMod.instance.state.cities.put("elf", c);
        DndMod.instance.state.save(level.getServer());
        return 1;
    }
}
