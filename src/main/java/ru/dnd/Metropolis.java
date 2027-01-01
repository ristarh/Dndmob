package ru.dnd;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static ru.dnd.Build.*;

/**
 * Великая столица: около тысячи домов вокруг замка и внешняя стена.
 * Строится по кусочкам каждый тик, чтобы сервер не завис; прогресс сохраняется в мире.
 */
class Metropolis {
    static final int R = 234;                 // радиус всего города
    private static final int PITCH = 12, LAST = 18, WALL = 227, CORE = 84;
    private static List<int[]> plots;

    /** Кварталы от центра к краям. */
    private static List<int[]> plots() {
        if (plots == null) {
            plots = new ArrayList<>();
            for (int i = -LAST - 1; i <= LAST + 1; i++) for (int j = -LAST - 1; j <= LAST + 1; j++) {
                if (Math.max(Math.abs(i), Math.abs(j)) * PITCH + 5 > CORE) plots.add(new int[]{i, j});
            }
            plots.sort(Comparator.comparingInt((int[] p) -> Math.max(Math.abs(p[0]), Math.abs(p[1])))
                    .thenComparingInt(p -> p[0]).thenComparingInt(p -> p[1]));
        }
        return plots;
    }

    private static int jobs() { return plots().size() + 4 * 38 + 1; }

    static void start(ServerLevel level, BlockPos o) {
        State.Mega mega = new State.Mega();
        mega.x = o.getX(); mega.y = o.getY(); mega.z = o.getZ();
        DndMod.instance.state.mega = mega;
        level.getServer().getPlayerList().broadcastSystemMessage(Component.literal(
                "Великая столица строится (около 1000 домов). Подожди несколько минут и не выходи из мира.")
                .withStyle(ChatFormatting.GOLD), false);
    }

    static boolean busy() {
        State state = DndMod.instance.state;
        return state.mega != null && state.mega.step < jobs();
    }

    static void tick(MinecraftServer server) {
        if (!busy()) return;
        State.Mega mega = DndMod.instance.state.mega;
        ServerLevel level = server.overworld();
        BlockPos o = new BlockPos(mega.x, mega.y, mega.z);
        long until = System.nanoTime() + 35_000_000L;
        do {
            job(level, o, mega.step++);
        } while (busy() && System.nanoTime() < until);
        if (server.getTickCount() % 200 == 0) DndMod.instance.state.save(server);
        if (!busy()) {
            DndMod.instance.state.save(server);
            server.getPlayerList().broadcastSystemMessage(Component.literal("Великая столица построена!")
                    .withStyle(ChatFormatting.GOLD), false);
        } else if (server.getTickCount() % 600 == 0) {
            int percent = mega.step * 100 / jobs();
            server.getPlayerList().broadcastSystemMessage(Component.literal("Столица строится: " + percent + "%"), true);
        }
    }

    private static void job(ServerLevel level, BlockPos o, int step) {
        if (step < plots().size()) plot(level, o, plots().get(step)[0], plots().get(step)[1]);
        else if (step < plots().size() + 4 * 38) wall(level, o, step - plots().size());
        else towers(level, o);
    }

    private static void plot(ServerLevel level, BlockPos o, int i, int j) {
        int cx = i * PITCH, cz = j * PITCH;
        for (int x = cx - 6; x < cx + 6; x++) for (int z = cz - 6; z < cz + 6; z++) {
            int ax = Math.abs(x), az = Math.abs(z);
            if (Math.max(ax, az) <= CORE) continue;           // там замок и старый город
            box(level, o, x, -3, z, x, -1, z, Blocks.STONE);
            Block floor = ax <= 3 || az <= 3 ? Blocks.POLISHED_ANDESITE
                    : x - cx == -6 || z - cz == -6 ? Blocks.STONE_BRICKS
                    : (x * 7 + z * 13 & 7) == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE;
            set(level, o.offset(x, 0, z), floor);
            for (int y = 1; y <= 28; y++) {
                BlockPos at = o.offset(x, y, z);
                if (!level.getBlockState(at).isAir()) set(level, at, Blocks.AIR);
            }
        }
        int reach = Math.max(Math.abs(cx), Math.abs(cz));
        if (reach <= CORE + 5 || Math.abs(i) > LAST || Math.abs(j) > LAST) return;
        if (Math.max(Math.abs(i), Math.abs(j)) == 12) {       // кольцевой канал
            canal(level, o, cx, cz, i, j);
            return;
        }
        if (j != 0 && i != 0 && spoke(cx, cz) < 7) {          // белая стена между кварталами
            for (int x = cx - 6; x < cx + 6; x++) for (int z = cz - 6; z < cz + 6; z++) {
                if (spoke(x, z) > 1.2) continue;
                for (int y = 1; y <= 9; y++) set(level, o.offset(x, y, z), Blocks.QUARTZ_BLOCK);
                if ((x + z & 1) == 0) set(level, o.offset(x, 10, z), Blocks.QUARTZ_BRICKS);
            }
            return;
        }
        if (i == 0 || j == 0) {                               // проспект: фонари и клумбы
            for (int side : new int[]{-5, 5}) {
                BlockPos at = i == 0 ? o.offset(side, 0, cz) : o.offset(cx, 0, side);
                set(level, at.above(), Blocks.STONE_BRICK_WALL);
                set(level, at.above(2), Blocks.SPRUCE_FENCE);
                set(level, at.above(3), Blocks.SPRUCE_FENCE);
                set(level, at.above(4), Blocks.SEA_LANTERN);
                for (int d : new int[]{-3, 3}) Royal.flower(level, i == 0 ? at.offset(0, 0, d) : at.offset(d, 0, 0), i + j + d);
            }
            return;
        }
        int h = Math.floorMod(i * 31 + j * 17, 23);
        if (h == 0) park(level, o.offset(cx, 0, cz), i + j);
        else if (h == 1) mageTower(level, o.offset(cx, 0, cz), i * j);
        else house(level, o.offset(cx, 0, cz), i, j);
    }

    private static void house(ServerLevel level, BlockPos c, int i, int j) {
        int hash = Math.floorMod(i * 73 + j * 151, 997);
        // шесть кварталов по кругу, изредка среди них чужой стиль
        int[] sectors = {6, 7, 1, 2, 6, 5};       // два квартала китайские
        int style = sectors[(int) ((Math.atan2(j, i) + Math.PI) / (Math.PI * 2) * 6) % 6];
        if (hash % 7 == 0) style = hash / 7 % Homes.STYLES;
        Homes.build(level, c, i < 0 ? 1 : -1, style, c.asLong());
        if (hash % 11 != 0) return;
        Config.Race human = DndMod.instance.config.races.get("human");
        int look = hash / 11 % 6;
        String[] jobs = {"Горожанка", "Швея", "Пекарша", "Горожанин", "Оружейник", "Писарь"};
        person(level, c.offset(i < 0 ? 5 : -5, 1, 0), "human", look,
                jobs[look] + " " + human.names.get(hash % human.names.size()), "", 10);
    }

    /** Расстояние до ближайшего из четырёх диагональных лучей (под 60 и 120 градусов). */
    private static double spoke(int x, int z) {
        return Math.abs(Math.abs(z) * 0.5 - Math.abs(x) * 0.866);
    }

    private static void canal(ServerLevel level, BlockPos o, int cx, int cz, int i, int j) {
        for (int x = cx - 6; x < cx + 6; x++) for (int z = cz - 6; z < cz + 6; z++) {
            int reach = Math.max(Math.abs(x), Math.abs(z)), ax = Math.min(Math.abs(x), Math.abs(z));
            if (reach >= 141 && reach <= 148) {
                set(level, o.offset(x, -2, z), Blocks.PRISMARINE_BRICKS);
                set(level, o.offset(x, -1, z), Blocks.WATER);
                set(level, o.offset(x, 0, z), Blocks.WATER);
                if (ax <= 4) set(level, o.offset(x, 1, z), Blocks.STONE_BRICK_SLAB);   // мост
            } else if ((reach == 139 || reach == 150) && ax % 6 == 5) {
                for (int y = 1; y <= 5; y++) set(level, o.offset(x, y, z), Blocks.SPRUCE_LEAVES);
            }
        }
    }

    private static void park(ServerLevel level, BlockPos c, int kind) {
        box(level, c, -4, 0, -4, 4, 0, 4, Blocks.GRASS_BLOCK);
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
            if (Math.max(Math.abs(x), Math.abs(z)) == 3 && (x + z & 1) == 0) Royal.flower(level, c.offset(x, 0, z), x * 3 + z);
        }
        Block log = kind % 2 == 0 ? Blocks.CHERRY_LOG : Blocks.OAK_LOG;
        Block leaf = kind % 2 == 0 ? Blocks.CHERRY_LEAVES : Blocks.OAK_LEAVES;
        for (int y = 4; y <= 7; y++) {
            int r = y == 7 ? 1 : 3;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                if (Math.abs(x) + Math.abs(z) <= r + 1) set(level, c.offset(x, y, z), leaf);
            }
        }
        box(level, c, 0, 1, 0, 0, 5, 0, log);
    }

    private static void mageTower(ServerLevel level, BlockPos c, int kind) {
        Decor.Roof roof = Decor.ROOFS[Math.floorMod(kind, Decor.ROOFS.length)];
        tower(level, c, 3, 15, Blocks.STONE_BRICKS, roof.full());
        Decor.door(level, c.offset(0, 1, 3), Blocks.DARK_OAK_DOOR, Direction.NORTH, false);
        box(level, c, -2, 1, -2, 2, 3, -2, Blocks.BOOKSHELF);
        set(level, c.offset(0, 1, 0), Blocks.ENCHANTING_TABLE);
        set(level, c.offset(2, 1, 1), Blocks.BREWING_STAND);
        Royal.place(level, c.offset(-2, 2, 0), Royal.weapons[3], Direction.EAST);
        Royal.place(level, c.offset(2, 2, 0), Royal.weapons[2], Direction.WEST);
        Royal.place(level, c.offset(0, 6, 4), Royal.banner, Direction.SOUTH);
    }

    /** Внешняя стена: 4 стороны по 38 отрезков, ворота на проспектах. */
    private static void wall(ServerLevel level, BlockPos o, int n) {
        int side = n / 38, from = -WALL + (n % 38) * 12;
        for (int t = from; t < from + 12 && t <= WALL; t++) {
            for (int depth = WALL - 2; depth <= WALL; depth++) {
                int x = side == 0 ? t : side == 1 ? t : side == 2 ? -depth : depth;
                int z = side == 0 ? -depth : side == 1 ? depth : t;
                for (int y = Math.abs(t) <= 4 ? 8 : 1; y <= 12; y++) {
                    set(level, o.offset(x, y, z), y == 11 ? Blocks.DARK_PRISMARINE : Blocks.QUARTZ_BRICKS);
                }
                if (depth != WALL - 1 && Math.floorMod(t, 3) == 0) set(level, o.offset(x, 13, z), Blocks.QUARTZ_BRICKS);
            }
        }
    }

    private static void towers(ServerLevel level, BlockPos o) {
        Palace.whale(level, o.offset(55, 85, -40));
        for (int t = -WALL; t <= WALL; t += 38) {
            // WALL = 227, шаг 38: башни по всему периметру
            for (int[] at : new int[][]{{t, -WALL + 1}, {t, WALL - 1}, {-WALL + 1, t}, {WALL - 1, t}}) {
                if (Math.abs(t) > 8) tower(level, o.offset(at[0], 0, at[1]), 4, 20, Blocks.QUARTZ_BRICKS, Blocks.DARK_PRISMARINE);
            }
        }
        for (int s : new int[]{-1, 1}) for (int g : new int[]{-9, 9}) {
            tower(level, o.offset(g, 0, s * (WALL - 1)), 4, 22, Blocks.QUARTZ_BRICKS, Blocks.DARK_PRISMARINE);
            tower(level, o.offset(s * (WALL - 1), 0, g), 4, 22, Blocks.QUARTZ_BRICKS, Blocks.DARK_PRISMARINE);
        }
        for (int s : new int[]{-1, 1}) {
            Royal.place(level, o.offset(0, 10, s * (WALL + 1)), Royal.emblem, s > 0 ? Direction.SOUTH : Direction.NORTH);
            Royal.place(level, o.offset(s * (WALL + 1), 10, 0), Royal.emblem, s > 0 ? Direction.EAST : Direction.WEST);
        }
    }
}
