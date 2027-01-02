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

    /** Облик каждой великой столицы. */
    private record Look(String race, String name, int[] styles, Block paveA, Block paveB, Block avenue,
                        Block wall, Block trim, Block roof, Block canal, Block log, Block leaf) {}

    private static final List<Look> LOOKS = List.of(
            new Look("human", "Вальхайм", new int[]{6, 7, 1, 2, 6, 5}, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.POLISHED_ANDESITE,
                    Blocks.QUARTZ_BLOCK, Blocks.QUARTZ_BRICKS, Blocks.DARK_PRISMARINE, Blocks.WATER, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES),
            new Look("elf", "Сильвания", new int[]{5, 4, 0, 5, 1, 9}, Blocks.MOSS_BLOCK, Blocks.GRASS_BLOCK, Blocks.MOSSY_STONE_BRICKS,
                    Blocks.STRIPPED_OAK_WOOD, Blocks.OAK_WOOD, Blocks.AZALEA_LEAVES, Blocks.WATER, Blocks.OAK_LOG, Blocks.AZALEA_LEAVES),
            new Look("dwarf", "Кхарзум", new int[]{8, 8, 9, 2, 8, 3}, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.SMOOTH_STONE,
                    Blocks.DEEPSLATE_BRICKS, Blocks.CHISELED_DEEPSLATE, Blocks.CUT_COPPER, Blocks.LAVA, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES),
            new Look("demon", "Асфодель", new int[]{2, 2, 8, 2, 5, 2}, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE,
                    Blocks.RED_NETHER_BRICKS, Blocks.OBSIDIAN, Blocks.NETHER_BRICKS, Blocks.LAVA, Blocks.CRIMSON_STEM, Blocks.NETHER_WART_BLOCK),
            new Look("kitsune", "Тэнгу", new int[]{6, 0, 6, 0, 6, 5}, Blocks.SMOOTH_STONE, Blocks.GRAVEL, Blocks.POLISHED_ANDESITE,
                    Blocks.RED_TERRACOTTA, Blocks.STRIPPED_MANGROVE_LOG, Blocks.DEEPSLATE_TILES, Blocks.WATER, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES));

    static boolean great(String race) { return LOOKS.stream().anyMatch(l -> l.race.equals(race)); }

    private static Look look(State.Mega mega) {
        return LOOKS.stream().filter(l -> l.race.equals(mega.race)).findFirst().orElse(LOOKS.get(0));
    }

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

    static void start(ServerLevel level, BlockPos o, String race) {
        State.Mega mega = new State.Mega();
        mega.x = o.getX(); mega.y = o.getY(); mega.z = o.getZ();
        mega.race = race;
        State state = DndMod.instance.state;
        if (busy()) state.megaQueue.add(mega);
        else state.mega = mega;
        level.getServer().getPlayerList().broadcastSystemMessage(Component.literal(
                "Великая столица " + look(mega).name + (state.mega == mega ? " строится" : " в очереди на стройку")
                        + " (больше 1000 домов). Подожди и не выходи из мира.").withStyle(ChatFormatting.GOLD), false);
    }

    static boolean busy() {
        State state = DndMod.instance.state;
        return state.mega != null && state.mega.step < jobs() || !state.megaQueue.isEmpty();
    }

    static void tick(MinecraftServer server) {
        if (!busy()) return;
        State state = DndMod.instance.state;
        if (state.mega == null || state.mega.step >= jobs()) state.mega = state.megaQueue.remove(0);
        State.Mega mega = state.mega;
        ServerLevel level = server.overworld();
        BlockPos o = new BlockPos(mega.x, mega.y, mega.z);
        long until = System.nanoTime() + 35_000_000L;
        do {
            job(level, o, mega.step++, mega);
        } while (mega.step < jobs() && System.nanoTime() < until);
        if (server.getTickCount() % 200 == 0) state.save(server);
        if (mega.step >= jobs()) {
            state.save(server);
            System.out.println("[dndmod] столица " + look(mega).name + ": домов " + mega.houses);
            server.getPlayerList().broadcastSystemMessage(Component.literal("Великая столица " + look(mega).name
                    + " построена! Домов: " + mega.houses).withStyle(ChatFormatting.GOLD), false);
        } else if (server.getTickCount() % 600 == 0) {
            server.getPlayerList().broadcastSystemMessage(Component.literal(look(mega).name + " строится: "
                    + mega.step * 100 / jobs() + "%"), true);
        }
    }

    private static void job(ServerLevel level, BlockPos o, int step, State.Mega mega) {
        Look look = look(mega);
        if (step < plots().size()) plot(level, o, plots().get(step)[0], plots().get(step)[1], look, mega);
        else if (step < plots().size() + 4 * 38) wall(level, o, step - plots().size(), look);
        else towers(level, o, look);
    }

    private static void plot(ServerLevel level, BlockPos o, int i, int j, Look look, State.Mega mega) {
        boolean trees = look.race.equals("elf");
        int cx = i * PITCH, cz = j * PITCH;
        for (int x = cx - 6; x < cx + 6; x++) for (int z = cz - 6; z < cz + 6; z++) {
            int ax = Math.abs(x), az = Math.abs(z);
            if (Math.max(ax, az) <= CORE) continue;           // там замок и старый город
            box(level, o, x, -3, z, x, -1, z, Blocks.STONE);
            Block floor = ax <= 3 || az <= 3 ? look.avenue
                    : x - cx == -6 || z - cz == -6 ? Blocks.STONE_BRICKS
                    : (x * 7 + z * 13 & 7) == 0 ? look.paveB : look.paveA;
            set(level, o.offset(x, 0, z), floor);
            for (int y = 1; y <= (trees ? 45 : 28); y++) {
                BlockPos at = o.offset(x, y, z);
                if (!level.getBlockState(at).isAir()) set(level, at, Blocks.AIR);
            }
        }
        int reach = Math.max(Math.abs(cx), Math.abs(cz));
        if (reach <= CORE + 5 || Math.abs(i) > LAST || Math.abs(j) > LAST) return;
        if (Math.max(Math.abs(i), Math.abs(j)) == 12) {       // кольцевой канал
            canal(level, o, cx, cz, look);
            return;
        }
        if (j != 0 && i != 0 && spoke(cx, cz) < 7) {          // белая стена между кварталами
            for (int x = cx - 6; x < cx + 6; x++) for (int z = cz - 6; z < cz + 6; z++) {
                if (spoke(x, z) > 1.2) continue;
                for (int y = 1; y <= 9; y++) set(level, o.offset(x, y, z), look.wall);
                if ((x + z & 1) == 0) set(level, o.offset(x, 10, z), look.trim);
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
        if (h == 0) park(level, o.offset(cx, 0, cz), look);
        else if (h == 1) mageTower(level, o.offset(cx, 0, cz), i * j);
        else {
            house(level, o.offset(cx, 0, cz), i, j, look);
            mega.houses++;
        }
    }

    /** Дерево под домом: ствол, площадка с перилами, лестница и крона над крышей. */
    private static BlockPos treeBase(ServerLevel level, BlockPos c, int hash, int door) {
        int h = 6 + hash % 9;
        box(level, c, -1, 1, -1, 1, h - 1, 1, hash % 3 == 0 ? Blocks.DARK_OAK_WOOD : Blocks.OAK_WOOD);
        for (int s = 2; s <= 4; s++) {
            set(level, c.offset(s, h - 5 + s, 0), Blocks.OAK_WOOD);
            set(level, c.offset(-s, h - 5 + s, 0), Blocks.OAK_WOOD);
        }
        box(level, c, -5, h, -5, 5, h, 5, Blocks.SPRUCE_PLANKS);
        for (int t = -5; t <= 5; t++) {
            for (BlockPos at : new BlockPos[]{c.offset(t, h + 1, -5), c.offset(-5, h + 1, t), c.offset(5, h + 1, t)}) set(level, at, Blocks.OAK_FENCE);
        }
        return c.above(h);
    }

    private static void treeTop(ServerLevel level, BlockPos c, BlockPos deck, int door) {
        // лестница на краю площадки
        for (int y = c.getY() + 1; y <= deck.getY() + 1; y++) {
            BlockPos post = new BlockPos(c.getX(), y, c.getZ() + 4);
            if (y < deck.getY()) set(level, post, Blocks.OAK_LOG);
            level.setBlock(post.south(), Blocks.LADDER.defaultBlockState().setValue(
                    net.minecraft.world.level.block.LadderBlock.FACING, Direction.SOUTH), 2);
        }
        BlockPos back = deck.offset(-door * 5, 0, -5);
        box(level, back, 0, 1, 0, 0, 17, 0, Blocks.OAK_WOOD);
        for (int x = -5; x <= 5; x++) for (int y = -2; y <= 2; y++) for (int z = -5; z <= 5; z++) {
            if (x * x + z * z + y * y * 5 > 27) continue;
            BlockPos at = back.offset(x + door * 3, 18 + y, z + 3);
            if (level.getBlockState(at).isAir()) set(level, at, (x * 7 + y * 3 + z * 5 & 7) == 0 ? Blocks.CHERRY_LEAVES : Blocks.AZALEA_LEAVES);
        }
    }

    private static void house(ServerLevel level, BlockPos c, int i, int j, Look look) {
        int hash = Math.floorMod(i * 73 + j * 151, 997);
        // шесть кварталов по кругу, изредка среди них чужой стиль
        int style = look.styles[(int) ((Math.atan2(j, i) + Math.PI) / (Math.PI * 2) * 6) % 6];
        if (hash % 7 == 0 && look.race.equals("human")) style = hash / 7 % Homes.STYLES;
        int door = i < 0 ? 1 : -1;
        boolean trees = look.race.equals("elf");
        BlockPos floor = trees ? treeBase(level, c, hash, door) : c;
        Homes.build(level, floor, door, style, c.asLong());
        if (trees) treeTop(level, c, floor, door);
        if (hash % 11 != 0) return;
        Config.Race race = DndMod.instance.config.races.get(look.race);
        int kind = hash / 11 % 6;
        person(level, c.offset(door > 0 ? 5 : -5, 1, trees ? -4 : 0), look.race, kind,
                race.names.get(hash % race.names.size()), "", 10);
    }

    /** Расстояние до ближайшего из четырёх диагональных лучей (под 60 и 120 градусов). */
    private static double spoke(int x, int z) {
        return Math.abs(Math.abs(z) * 0.5 - Math.abs(x) * 0.866);
    }

    private static void canal(ServerLevel level, BlockPos o, int cx, int cz, Look look) {
        boolean lava = look.canal == Blocks.LAVA;
        for (int x = cx - 6; x < cx + 6; x++) for (int z = cz - 6; z < cz + 6; z++) {
            int reach = Math.max(Math.abs(x), Math.abs(z)), ax = Math.min(Math.abs(x), Math.abs(z));
            if (reach >= 141 && reach <= 148) {
                set(level, o.offset(x, -2, z), lava ? Blocks.BLACKSTONE : Blocks.PRISMARINE_BRICKS);
                set(level, o.offset(x, -1, z), look.canal);
                set(level, o.offset(x, 0, z), look.canal);
                if (ax <= 4) set(level, o.offset(x, 1, z), Blocks.STONE_BRICK_SLAB);   // мост
            } else if (!lava && (reach == 139 || reach == 150) && ax % 6 == 5) {
                for (int y = 1; y <= 5; y++) set(level, o.offset(x, y, z), Blocks.SPRUCE_LEAVES);
            }
        }
    }

    private static void park(ServerLevel level, BlockPos c, Look look) {
        box(level, c, -4, 0, -4, 4, 0, 4, Blocks.GRASS_BLOCK);
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
            if (Math.max(Math.abs(x), Math.abs(z)) == 3 && (x + z & 1) == 0) Royal.flower(level, c.offset(x, 0, z), x * 3 + z);
        }
        Block log = look.log, leaf = look.leaf;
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
    private static void wall(ServerLevel level, BlockPos o, int n, Look look) {
        int side = n / 38, from = -WALL + (n % 38) * 12;
        for (int t = from; t < from + 12 && t <= WALL; t++) {
            for (int depth = WALL - 2; depth <= WALL; depth++) {
                int x = side == 0 ? t : side == 1 ? t : side == 2 ? -depth : depth;
                int z = side == 0 ? -depth : side == 1 ? depth : t;
                for (int y = Math.abs(t) <= 4 ? 8 : 1; y <= 12; y++) {
                    set(level, o.offset(x, y, z), y == 11 ? look.roof : look.trim);
                }
                if (depth != WALL - 1 && Math.floorMod(t, 3) == 0) set(level, o.offset(x, 13, z), look.trim);
            }
        }
    }

    private static void towers(ServerLevel level, BlockPos o, Look look) {
        if (look.race.equals("human")) Palace.whale(level, o.offset(55, 85, -40));
        for (int t = -WALL; t <= WALL; t += 38) {
            // WALL = 227, шаг 38: башни по всему периметру
            for (int[] at : new int[][]{{t, -WALL + 1}, {t, WALL - 1}, {-WALL + 1, t}, {WALL - 1, t}}) {
                if (Math.abs(t) > 8) tower(level, o.offset(at[0], 0, at[1]), 4, 20, look.trim, look.roof);
            }
        }
        for (int s : new int[]{-1, 1}) for (int g : new int[]{-9, 9}) {
            tower(level, o.offset(g, 0, s * (WALL - 1)), 4, 22, look.trim, look.roof);
            tower(level, o.offset(s * (WALL - 1), 0, g), 4, 22, look.trim, look.roof);
        }
        for (int s : new int[]{-1, 1}) {
            Royal.place(level, o.offset(0, 10, s * (WALL + 1)), Royal.emblem, s > 0 ? Direction.SOUTH : Direction.NORTH);
            Royal.place(level, o.offset(s * (WALL + 1), 10, 0), Royal.emblem, s > 0 ? Direction.EAST : Direction.WEST);
        }
    }
}
