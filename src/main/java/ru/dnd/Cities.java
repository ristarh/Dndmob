package ru.dnd;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Random;

/** Столица 169x169: стены, замок, площадь, рынок, лавки, кузница, десятки домов. Поселение 65x65. */
class Cities {
    static BlockPos plaza(State.City c) { return new BlockPos(c.x, c.y + 1, c.z); }

    static BlockPos jail(State.City c) { return new BlockPos(c.x + c.jailX, c.y + 1, c.z - c.jailZ); }

    static int radius(boolean capital) { return capital ? 84 : 32; }

    static int jailDistance(boolean capital) { return capital ? 34 : 18; }

    static int jailX(boolean capital) { return capital ? -58 : -18; }

    private record Theme(Block wall, Block floor, Block roof, Block pillar, Block lamp) {}

    private static Theme theme(String id) {
        return switch (id) {
            case "human" -> new Theme(Blocks.QUARTZ_BRICKS, Blocks.COBBLESTONE, Blocks.DARK_PRISMARINE, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SEA_LANTERN);
            case "elf" -> new Theme(Blocks.BIRCH_PLANKS, Blocks.MOSS_BLOCK, Blocks.FLOWERING_AZALEA_LEAVES, Blocks.BIRCH_LOG, Blocks.PEARLESCENT_FROGLIGHT);
            case "highelf" -> new Theme(Blocks.QUARTZ_BRICKS, Blocks.SMOOTH_QUARTZ, Blocks.PRISMARINE_BRICKS, Blocks.QUARTZ_PILLAR, Blocks.SEA_LANTERN);
            case "snowelf" -> new Theme(Blocks.PACKED_ICE, Blocks.SNOW_BLOCK, Blocks.BLUE_ICE, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SEA_LANTERN);
            case "darkelf" -> new Theme(Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.AMETHYST_BLOCK, Blocks.POLISHED_DEEPSLATE, Blocks.CRYING_OBSIDIAN);
            case "dwarf" -> new Theme(Blocks.STONE_BRICKS, Blocks.SMOOTH_STONE, Blocks.CUT_COPPER, Blocks.CHISELED_STONE_BRICKS, Blocks.SHROOMLIGHT);
            case "neko" -> new Theme(Blocks.SPRUCE_PLANKS, Blocks.SANDSTONE, Blocks.ORANGE_WOOL, Blocks.STRIPPED_SPRUCE_LOG, Blocks.OCHRE_FROGLIGHT);
            case "kitsune" -> new Theme(Blocks.STRIPPED_CHERRY_LOG, Blocks.CHERRY_PLANKS, Blocks.RED_NETHER_BRICKS, Blocks.MANGROVE_PLANKS, Blocks.OCHRE_FROGLIGHT);
            case "wolf" -> new Theme(Blocks.DARK_OAK_PLANKS, Blocks.COARSE_DIRT, Blocks.GRAY_WOOL, Blocks.DARK_OAK_LOG, Blocks.SHROOMLIGHT);
            case "bunny" -> new Theme(Blocks.CHERRY_PLANKS, Blocks.MOSS_BLOCK, Blocks.PINK_WOOL, Blocks.CHERRY_LOG, Blocks.VERDANT_FROGLIGHT);
            case "orc" -> new Theme(Blocks.SPRUCE_LOG, Blocks.COARSE_DIRT, Blocks.BROWN_WOOL, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.SHROOMLIGHT);
            case "goblin" -> new Theme(Blocks.MOSSY_COBBLESTONE, Blocks.PACKED_MUD, Blocks.OXIDIZED_COPPER, Blocks.OAK_LOG, Blocks.SHROOMLIGHT);
            case "demon" -> new Theme(Blocks.NETHER_BRICKS, Blocks.POLISHED_BLACKSTONE, Blocks.RED_NETHER_BRICKS, Blocks.OBSIDIAN, Blocks.GLOWSTONE);
            case "vampire" -> new Theme(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.DARK_OAK_PLANKS, Blocks.RED_WOOL, Blocks.POLISHED_BASALT, Blocks.OCHRE_FROGLIGHT);
            case "dragon" -> new Theme(Blocks.RED_TERRACOTTA, Blocks.BLACKSTONE, Blocks.GILDED_BLACKSTONE, Blocks.BASALT, Blocks.GLOWSTONE);
            case "angel" -> new Theme(Blocks.QUARTZ_BLOCK, Blocks.WHITE_CONCRETE, Blocks.GOLD_BLOCK, Blocks.QUARTZ_PILLAR, Blocks.SEA_LANTERN);
            case "fairy" -> new Theme(Blocks.MUSHROOM_STEM, Blocks.MOSS_BLOCK, Blocks.PINK_STAINED_GLASS, Blocks.STRIPPED_CHERRY_LOG, Blocks.VERDANT_FROGLIGHT);
            default -> new Theme(Blocks.BRICKS, Blocks.COBBLESTONE, Blocks.DARK_OAK_PLANKS, Blocks.OAK_LOG, Blocks.SEA_LANTERN);
        };
    }

    static void build(ServerLevel level, BlockPos o, String id, Config.Race race, boolean capital) {
        Theme t = theme(id);
        // великие столицы всегда стоят на земле
        boolean great = capital && Metropolis.great(id);
        boolean under = !great && race.place.equals("under"), sky = !great && race.place.equals("sky");
        int r = radius(capital);
        int ceiling = 26;
        if (capital && id.equals("elf")) {
            Build.ground(level, o, r, t.floor, 80);
            WorldTree.build(level, o);
            shop(level, o.offset(-21, 0, 10), 1, t, "smithy");
            shop(level, o.offset(21, 0, 10), -1, t, "weapons");
            shop(level, o.offset(-21, 0, -10), 1, t, "alchemy");
            shop(level, o.offset(21, 0, -10), -1, t, "magic");
            jailCell(level, o.offset(jailX(true), 0, -jailDistance(true)), 3, t);
            return;
        }
        Build.ground(level, o, r, t.floor, ceiling);

        // мостовые: главный крест и кольцевые улицы
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            int ax = Math.abs(x), az = Math.abs(z);
            boolean main = ax <= 2 || az <= 2;
            boolean ringStreet = capital ? (ax == 28 || az == 28 || ax == 29 || az == 29) : (ax == 16 || az == 16);
            boolean plaza = ax <= 11 && az <= 11;
            if (plaza) set(level, o.offset(x, 0, z), (x + z) % 2 == 0 ? Blocks.SMOOTH_STONE : Blocks.POLISHED_ANDESITE);
            else if (main) set(level, o.offset(x, 0, z), Blocks.STONE_BRICKS);
            else if (ringStreet) set(level, o.offset(x, 0, z), Blocks.COBBLESTONE);
        }
        // стены с зубцами, ворота на четыре стороны
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            int edge = Math.max(Math.abs(x), Math.abs(z));
            if (edge < r - 1) continue;
            boolean gate = (Math.abs(x) <= 3 || Math.abs(z) <= 3) && !sky;
            int top = under ? ceiling : 8;
            for (int y = 1; y <= top; y++) if (!gate || y > 5) set(level, o.offset(x, y, z), t.wall);
            if (!under && edge == r && (x + z) % 2 == 0) set(level, o.offset(x, 9, z), t.wall);
        }
        if (under) {
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                set(level, o.offset(x, ceiling + 1, z), x % 9 == 0 && z % 9 == 0 ? t.lamp : Blocks.DEEPSLATE);
            }
        }
        for (int sx : new int[]{-1, 0, 1}) for (int sz : new int[]{-1, 0, 1}) {
            if (sx == 0 && sz == 0) continue;
            int px = sx * (r - 1), pz = sz * (r - 1);
            if (sx == 0) { Build.tower(level, o.offset(-6, 0, pz), 2, 11, t.wall, t.roof); Build.tower(level, o.offset(6, 0, pz), 2, 11, t.wall, t.roof); }
            else if (sz == 0) { Build.tower(level, o.offset(px, 0, -6), 2, 11, t.wall, t.roof); Build.tower(level, o.offset(px, 0, 6), 2, 11, t.wall, t.roof); }
            else Build.tower(level, o.offset(px, 0, pz), 3, 14, t.wall, t.roof);
        }
        // фонари вдоль улиц
        for (int d = 14; d < r - 3; d += 9) {
            for (int side : new int[]{-3, 3}) {
                lampPost(level, o.offset(side, 0, d), t);
                if (!capital || d < 24 || d > 55) lampPost(level, o.offset(side, 0, -d), t);   // не внутри замка
                lampPost(level, o.offset(d, 0, side), t); lampPost(level, o.offset(-d, 0, side), t);
            }
        }
        // клумбы вдоль главных улиц и на углах площади
        for (int d = 13; d < r - 4; d++) {
            if (d % 9 == 5 || capital && (d == 28 || d == 29)) continue;   // фонари и перекрёстки
            for (int side : new int[]{-4, 4}) {
                Royal.flower(level, o.offset(side, 0, d), d / 3 + side);
                Royal.flower(level, o.offset(d, 0, side), d / 3);
                Royal.flower(level, o.offset(-d, 0, side), d / 3 + 2);
                if (!capital || d < 24 || d > 55) Royal.flower(level, o.offset(side, 0, -d), d / 3 + 1);
            }
        }
        for (int x = 8; x <= 11; x++) for (int z : new int[]{-11, 11}) {
            Royal.flower(level, o.offset(x, 0, z), x);
            Royal.flower(level, o.offset(-x, 0, z), x + 4);
        }
        fountain(level, o.offset(7, 0, 7), t);
        fountain(level, o.offset(-7, 0, -7), t);
        for (int[] at : new int[][]{{-10, 10}, {10, -10}, {-10, -10}, {10, 10}}) lampPost(level, o.offset(at[0], 0, at[1]), t);

        if (capital) {
            castle(level, o, t);
            // лавки вокруг площади
            shop(level, o.offset(-19, 0, 10), 1, t, "smithy");
            shop(level, o.offset(19, 0, 10), -1, t, "weapons");
            shop(level, o.offset(-19, 0, -10), 1, t, "alchemy");
            shop(level, o.offset(19, 0, -10), -1, t, "magic");
            shop(level, o.offset(-10, 0, 20), 1, t, "tavern");
            // рынок
            for (int x = 9; x <= 23; x += 7) for (int z = 19; z <= 25; z += 6) stall(level, o.offset(x, 0, z), t, (x + z) / 6);
        } else {
            Decor.manor(level, o.offset(-14, 0, -22), 1, 2);
            shop(level, o.offset(-9, 0, 9), 1, t, "smithy");
            shop(level, o.offset(9, 0, 9), -1, t, "alchemy");
            stall(level, o.offset(9, 0, -9), t, 1);
        }
        // жилые кварталы
        int[] rows = capital ? new int[]{-50, -39, -20, -10, 10, 20, 39, 50} : new int[]{-25, -9, 9, 25};
        int n = 0;
        for (int x : rows) for (int z : rows) {
            int ax = Math.abs(x), az = Math.abs(z);
            boolean taken = capital ? (ax <= 20 && az <= 20) || (ax <= 32 && z <= -14) || (x > 0 && x <= 24 && z >= 18 && z <= 28)
                    || (x == jailX(true) && z == -jailDistance(true)) || (ax == 39 && az == 39 && x < 0 && z < 0)
                    : ax <= 9 && (az <= 9 || z == -25);
            if (taken || capital && x == -39 && z == -39) continue;
            if (Math.abs(x - jailX(capital)) < 7 && Math.abs(z + jailDistance(capital)) < 7) continue;
            n++;
            if (n % 9 == 4) garden(level, o.offset(x, 0, z), t);
            else home(level, o.offset(x, 0, z), x > 0 ? -1 : 1, id, t, n);
        }
        jailCell(level, o.offset(jailX(capital), 0, -jailDistance(capital)), 3, t);
        if (capital) districts(level, o, id, t);
    }

    /** У каждого королевства дома в своём стиле. */
    private static void home(ServerLevel level, BlockPos o, int door, String id, Theme t, int variant) {
        Homes.build(level, o, door, Homes.styleOf(id), o.asLong() + variant);
    }

    /** Внешнее кольцо столицы: собор, библиотека, казармы, конюшни, усадьбы, поля, мельницы. */
    private static void districts(ServerLevel level, BlockPos o, String id, Theme t) {
        Decor.cathedral(level, o.offset(-70, 0, -28), 1);
        Decor.library(level, o.offset(70, 0, -28), -1);
        Decor.barracks(level, o.offset(-70, 0, 28), 1);
        Decor.stables(level, o.offset(70, 0, 28), -1);
        Decor.manor(level, o.offset(-40, 0, -70), 1, 0);
        Decor.manor(level, o.offset(40, 0, -70), -1, 1);
        Decor.manor(level, o.offset(-18, 0, 70), 1, 3);
        Decor.manor(level, o.offset(18, 0, 70), -1, 5);
        Decor.farm(level, o.offset(-46, 0, 70));
        Decor.farm(level, o.offset(46, 0, 70));
        for (int sx : new int[]{-70, 70}) for (int sz : new int[]{-68, 68}) Decor.windmill(level, o.offset(sx, 0, sz));
        int n = 0;
        for (int z : new int[]{-50, -11, 11, 50}) for (int x : new int[]{-70, 70}) home(level, o.offset(x, 0, z), x > 0 ? -1 : 1, id, t, ++n);
    }

    private static void lampPost(ServerLevel level, BlockPos p, Theme t) {
        for (int y = 1; y <= 3; y++) set(level, p.above(y), Blocks.DARK_OAK_FENCE);
        set(level, p.above(4), t.lamp);
    }

    private static void fountain(ServerLevel level, BlockPos c, Theme t) {
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            boolean rim = Math.max(Math.abs(x), Math.abs(z)) == 3;
            if (rim) set(level, c.offset(x, 1, z), t.wall);
            else { set(level, c.offset(x, 0, z), Blocks.PRISMARINE_BRICKS); set(level, c.offset(x, 1, z), Blocks.WATER); }
        }
        for (int y = 1; y <= 4; y++) set(level, c.above(y), t.pillar);
        set(level, c.above(5), t.lamp);
    }

    private static void stall(ServerLevel level, BlockPos c, Theme t, int color) {
        Block[] cloth = {Blocks.RED_WOOL, Blocks.BLUE_WOOL, Blocks.YELLOW_WOOL, Blocks.GREEN_WOOL, Blocks.PURPLE_WOOL, Blocks.ORANGE_WOOL};
        for (int x : new int[]{-2, 2}) for (int z : new int[]{-1, 1}) for (int y = 1; y <= 3; y++) set(level, c.offset(x, y, z), Blocks.OAK_FENCE);
        for (int x = -2; x <= 2; x++) for (int z = -1; z <= 1; z++) {
            set(level, c.offset(x, 4, z), x % 2 == 0 ? cloth[Math.floorMod(color, cloth.length)] : Blocks.WHITE_WOOL);
        }
        for (int x = -1; x <= 1; x++) set(level, c.offset(x, 1, 1), Blocks.BARREL);
        set(level, c.offset(0, 2, 1), color % 2 == 0 ? Blocks.MELON : Blocks.PUMPKIN);
        set(level, c.offset(1, 2, 1), Blocks.HAY_BLOCK);
    }

    private static void garden(ServerLevel level, BlockPos c, Theme t) {
        Block[] flowers = {Blocks.POPPY, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.DANDELION, Blocks.PINK_TULIP};
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            set(level, c.offset(x, 0, z), Blocks.GRASS_BLOCK);
            if (Math.floorMod(x * 5 + z * 3, 4) == 0 && (Math.abs(x) > 1 || Math.abs(z) > 1)) {
                set(level, c.offset(x, 1, z), flowers[Math.floorMod(x + z * 2, flowers.length)]);
            }
        }
        for (int y = 1; y <= 4; y++) set(level, c.above(y), Blocks.OAK_LOG);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 4; y <= 6; y++) {
            if (Math.abs(x) + Math.abs(z) + (y - 4) < 4 && !(x == 0 && z == 0 && y == 4)) set(level, c.offset(x, y, z), Blocks.OAK_LEAVES);
        }
    }

    /** Открытая лавка с вывеской и обстановкой по ремеслу. */
    private static void shop(ServerLevel level, BlockPos o, int front, Theme t, String kind) {
        Block sign = switch (kind) {
            case "smithy" -> Blocks.BLACK_WOOL;
            case "weapons" -> Blocks.RED_WOOL;
            case "alchemy" -> Blocks.GREEN_WOOL;
            case "magic" -> Blocks.PURPLE_WOOL;
            default -> Blocks.YELLOW_WOOL;
        };
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            set(level, o.offset(x, 0, z), Blocks.STONE_BRICKS);
            boolean back = x == -front * 5, side = Math.abs(z) == 5;
            if (back || side) for (int y = 1; y <= 5; y++) {
                set(level, o.offset(x, y, z), (Math.abs(x) == 5 && side) ? t.pillar : y == 3 && (x + z) % 3 == 0 ? Blocks.GLASS : t.wall);
            }
            set(level, o.offset(x, 6, z), t.roof);
            if (Math.abs(x) <= 3 && Math.abs(z) <= 3) set(level, o.offset(x, 7, z), t.roof);
        }
        for (int z : new int[]{-5, 5}) for (int y = 1; y <= 5; y++) set(level, o.offset(front * 5, y, z), t.pillar);
        // фасад с окнами и двойной дверью
        for (int z = -4; z <= 4; z++) for (int y = 1; y <= 5; y++) {
            set(level, o.offset(front * 5, y, z), y == 5 ? sign : y >= 2 && y <= 3 && Math.abs(z) >= 2 ? Blocks.GLASS : t.wall);
        }
        net.minecraft.core.Direction in = front > 0 ? net.minecraft.core.Direction.WEST : net.minecraft.core.Direction.EAST;
        Decor.door(level, o.offset(front * 5, 1, -1), Blocks.DARK_OAK_DOOR, in, front > 0);
        Decor.door(level, o.offset(front * 5, 1, 0), Blocks.DARK_OAK_DOOR, in, front < 0);
        for (int z = -3; z <= 3; z++) if (z != 0) set(level, o.offset(front * 2, 1, z), Blocks.DARK_OAK_PLANKS);
        set(level, o.offset(0, 5, -3), Blocks.GLOWSTONE);
        set(level, o.offset(0, 5, 3), Blocks.GLOWSTONE);
        BlockPos b = o.offset(-front * 3, 1, 0);
        switch (kind) {
            case "smithy" -> {
                Build.box(level, o, -front * 4, 1, -4, -front * 4, 1, -3, Blocks.MAGMA_BLOCK);
                set(level, b.offset(0, 0, -2), Blocks.BLAST_FURNACE);
                set(level, b, Blocks.SMITHING_TABLE);
                set(level, b.offset(0, 0, 2), Blocks.ANVIL);
                set(level, b.offset(0, 0, 3), Blocks.GRINDSTONE);
                Build.box(level, o, -front * 4, 2, 2, -front * 4, 3, 4, Blocks.IRON_BARS);
                for (int y = 1; y <= 10; y++) set(level, o.offset(-front * 6, y, -3), Blocks.BRICKS);
            }
            case "weapons" -> {
                for (int z = -4; z <= 4; z += 2) { set(level, o.offset(-front * 4, 1, z), Blocks.BARREL); set(level, o.offset(-front * 4, 3, z), Blocks.IRON_BARS); }
                set(level, o.offset(0, 1, -4), Blocks.TARGET);
                set(level, o.offset(0, 1, 4), Blocks.FLETCHING_TABLE);
            }
            case "alchemy" -> {
                for (int z = -3; z <= 3; z += 3) set(level, o.offset(-front * 3, 1, z), Blocks.BREWING_STAND);
                set(level, o.offset(-front * 4, 1, -4), Blocks.CAULDRON);
                set(level, o.offset(-front * 4, 1, 4), Blocks.CAULDRON);
                for (int z = -4; z <= 4; z++) set(level, o.offset(-front * 4, 3, z), z % 2 == 0 ? Blocks.LIME_STAINED_GLASS : Blocks.PINK_STAINED_GLASS);
            }
            case "magic" -> {
                for (int z = -4; z <= 4; z++) for (int y = 1; y <= 3; y++) set(level, o.offset(-front * 4, y, z), Blocks.BOOKSHELF);
                set(level, o.offset(-front * 2, 1, -3), Blocks.ENCHANTING_TABLE);
                set(level, o.offset(front, 1, 3), Familiars.circle);
                set(level, o.offset(-front * 3, 1, 3), Blocks.AMETHYST_BLOCK);
            }
            default -> {
                for (int z : new int[]{-3, 0, 3}) {
                    set(level, o.offset(front * 4, 1, z), Blocks.SPRUCE_FENCE);
                    set(level, o.offset(front * 4, 2, z), Blocks.SPRUCE_PRESSURE_PLATE);
                }
                for (int z = -4; z <= 4; z += 2) set(level, o.offset(-front * 4, 1, z), Blocks.BARREL);
            }
        }
    }

    /** Замок в северной части столицы: стены, башни, тронный зал. */
    private static void castle(ServerLevel level, BlockPos o, Theme t) {
        BlockPos c = o.offset(0, 0, -40);
        for (int x = -16; x <= 16; x++) for (int z = -13; z <= 13; z++) {
            set(level, c.offset(x, 0, z), Math.abs(x) <= 2 ? Blocks.RED_WOOL : Blocks.POLISHED_ANDESITE);
            boolean edge = Math.abs(x) == 16 || Math.abs(z) == 13;
            if (edge) for (int y = 1; y <= 12; y++) {
                boolean door = z == 13 && Math.abs(x) <= 2 && y <= 5;
                if (!door) set(level, c.offset(x, y, z), y >= 4 && y <= 8 && (x + z) % 5 == 0 ? Blocks.GLASS : t.wall);
            }
            set(level, c.offset(x, 13, z), t.roof);
            if (edge && (x + z) % 2 == 0) set(level, c.offset(x, 14, z), t.wall);
        }
        for (int sx : new int[]{-16, 16}) for (int sz : new int[]{-13, 13}) Build.tower(level, c.offset(sx, 0, sz), 3, 19, t.wall, t.roof);
        Build.tower(level, c.offset(0, 13, -6), 4, 9, t.wall, t.roof);
        for (int x : new int[]{-8, 8}) for (int z = -8; z <= 8; z += 8) {
            for (int y = 1; y <= 12; y++) set(level, c.offset(x, y, z), t.pillar);
            set(level, c.offset(x + (x > 0 ? -1 : 1), 5, z), t.lamp);
        }
        for (int i = 0; i < 6; i++) set(level, c.offset(-10 + i * 4, 12, 0), t.lamp);
        // помост и трон
        Build.box(level, c, -5, 1, -12, 5, 1, -8, t.pillar);
        Build.box(level, c, -5, 3, -12, -5, 9, -12, Blocks.RED_WOOL);
        Build.box(level, c, 5, 3, -12, 5, 9, -12, Blocks.RED_WOOL);
        Decor.throneHall(level, c);
        var south = net.minecraft.core.Direction.SOUTH;
        Royal.place(level, c.offset(0, 2, -11), Royal.throne, south);
        Royal.place(level, c.offset(0, 7, -12), Royal.emblem, south);
        for (int x : new int[]{-3, 3}) Royal.place(level, c.offset(x, 7, -12), Royal.banner, south);
        // гербы и знамёна на фасаде
        Royal.place(level, c.offset(0, 9, 14), Royal.emblem, south);
        for (int x : new int[]{-11, -7, 7, 11}) Royal.place(level, c.offset(x, 9, 14), Royal.banner, south);
        Royal.place(level, c.offset(-4, 5, 14), Royal.dragonEmblem, south);
        Royal.place(level, c.offset(4, 5, 14), Royal.treeEmblem, south);
        // цветы у входа в замок
        for (int x = 4; x <= 14; x++) {
            Royal.flower(level, c.offset(x, 0, 15), x);
            Royal.flower(level, c.offset(-x, 0, 15), x + 3);
        }
        Palace.build(level, c, t.wall, t.roof);
    }

    private static void jailCell(ServerLevel level, BlockPos j, int s, Theme t) {
        for (int x = -s; x <= s; x++) {
            for (int z = -s; z <= s; z++) {
                boolean edge = Math.abs(x) == s || Math.abs(z) == s;
                for (int y = 1; y <= 3; y++) if (edge) set(level, j.offset(x, y, z), z == s ? Blocks.IRON_BARS : t.wall);
                set(level, j.offset(x, 4, z), t.wall);
            }
        }
        set(level, j.offset(0, 4, 0), t.lamp);
    }

    private static void set(ServerLevel level, BlockPos pos, Block block) {
        BlockState state = block.defaultBlockState();
        if (block == Blocks.IRON_BARS) state = Block.updateFromNeighbourShapes(state, level, pos);
        if (state.hasProperty(LeavesBlock.PERSISTENT)) state = state.setValue(LeavesBlock.PERSISTENT, true);
        level.setBlock(pos, state, 3);
    }

    /** Крепость: двойная стена, башни, донжон с комендантом и гарнизоном. */
    static void fortress(ServerLevel level, BlockPos o, String id, Config.Race race) {
        Theme t = theme(id);
        for (int x = -22; x <= 22; x++) {
            for (int z = -22; z <= 22; z++) {
                set(level, o.offset(x, -1, z), Blocks.STONE);
                set(level, o.offset(x, 0, z), t.floor);
                for (int y = 1; y <= 18; y++) set(level, o.offset(x, y, z), Blocks.AIR);
                int ring = Math.max(Math.abs(x), Math.abs(z));
                if (ring >= 19 && ring <= 20 && !(z > 0 && Math.abs(x) <= 2)) {
                    for (int y = 1; y <= 7; y++) set(level, o.offset(x, y, z), t.wall);
                    if (ring == 20 && (x + z) % 2 == 0) set(level, o.offset(x, 8, z), t.wall);
                }
            }
        }
        for (int sx : new int[]{-20, 20}) for (int sz : new int[]{-20, 20}) {
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                for (int y = 1; y <= 12; y++) set(level, o.offset(sx + x, y, sz + z), t.pillar);
                set(level, o.offset(sx + x, 13, sz + z), t.roof);
                if (Math.abs(x) < 2 && Math.abs(z) < 2) set(level, o.offset(sx + x, 14, sz + z), t.roof);
            }
            set(level, o.offset(sx, 15, sz), t.lamp);
        }
        // донжон
        for (int x = -7; x <= 7; x++) {
            for (int z = -14; z <= -3; z++) {
                boolean edge = Math.abs(x) == 7 || z == -14 || z == -3;
                for (int y = 1; y <= 10; y++) {
                    boolean door = z == -3 && Math.abs(x) <= 1 && y <= 3;
                    if (edge && !door) set(level, o.offset(x, y, z), y == 5 && (x + z) % 4 == 0 ? Blocks.GLASS : t.wall);
                }
                set(level, o.offset(x, 11, z), t.roof);
                if (edge && (x + z) % 2 == 0) set(level, o.offset(x, 12, z), t.wall);
            }
        }
        set(level, o.offset(-4, 10, -8), t.lamp);
        set(level, o.offset(4, 10, -8), t.lamp);
        set(level, o.offset(0, 1, -13), Blocks.CHEST);
        if (level.getBlockEntity(o.offset(0, 1, -13)) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
            chest.setItem(12, new net.minecraft.world.item.ItemStack(Rpg.gold, 12));
            chest.setItem(14, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
        }
        for (int i = 0; i < 6; i++) {
            spawn(level, o.offset(-10 + i * 4, 1, 8), id, race, 6, "Стражник " + race.names.get(1),
                    "Ты взрослый мужчина, солдат гарнизона крепости.", 10);
        }
        for (int i = 0; i < 4; i++) {
            spawn(level, o.offset(-6 + i * 4, 1, 3), id, race, 3, "Воин " + race.names.get(3),
                    "Ты взрослый мужчина, ветеран гарнизона.", 10);
        }
        spawn(level, o.offset(0, 1, -10), id, race, 7, "Комендант " + race.names.get(5),
                "Ты взрослый мужчина, комендант крепости. Правитель: " + race.ruler + ".", 4);
    }

    static void populate(ServerLevel level, BlockPos o, String id, Config.Race race, boolean capital) {
        String[] jobs = {"торговля", "кузнечное дело", "травы", "трактир", "наука", "охота", "музыка", "шитьё"};
        String[] moods = {"добродушный и болтливый", "подозрительный", "жадный, но честный", "мечтательный",
                "вспыльчивый", "спокойный и мудрый", "застенчивый", "сплетник"};
        String[] secrets = {"копит на дальнее путешествие", "потеряна семейная реликвия в руинах", "нет доверия правителю",
                "давняя дружба с кем-то из другого народа", "ночью замечено чудовище за стенами", "есть крупный долг"};
        Random random = new Random();
        String home = capital ? race.city : race.village;

        int citizens = capital ? 18 : 8;
        for (int i = 0; i < citizens; i++) {
            int look = new int[]{0, 3, 1, 4, 2, 5}[i % 6];
            boolean female = look < 3;
            String persona = (female ? "Ты взрослая женщина. " : "Ты взрослый мужчина. ") + "Живёшь здесь: " + home
                    + ". Занятие: " + jobs[random.nextInt(jobs.length)] + ". Нрав: " + moods[random.nextInt(moods.length)]
                    + ". Личная тайна: " + secrets[random.nextInt(secrets.length)] + "."
                    + (look == 1 || look == 3 ? " На лице шрам, у него есть своя история." : "")
                    + (look == 5 ? " На одном глазу повязка." : "");
            String name = race.names.get((female ? look * 2 : (look - 3) * 2 + 1) % race.names.size());
            // расставляем по улицам и площади
            int step = 4 + i / 4 * (capital ? 8 : 6);
            BlockPos at = switch (i % 4) {
                case 0 -> o.offset(random.nextInt(3) - 1, 1, step);
                case 1 -> o.offset(step, 1, random.nextInt(3) - 1);
                case 2 -> o.offset(-step, 1, random.nextInt(3) - 1);
                default -> o.offset(random.nextInt(9) - 4, 1, random.nextInt(9) - 4);
            };
            spawn(level, at, id, race, look, name, persona, 14);
        }
        int[][] posts = capital
                ? new int[][]{{-3, 80}, {3, 80}, {-3, -80}, {3, -80}, {80, -3}, {80, 3}, {-80, -3}, {-80, 3},
                        {-4, -25}, {4, -25}, {-9, -44}, {9, -44}, {-58, -28}, {12, 12}}
                : new int[][]{{-3, 28}, {3, 28}, {28, 3}, {-28, -3}};
        for (int i = 0; i < posts.length; i++) {
            spawn(level, o.offset(posts[i][0], 1, posts[i][1]), id, race, 6, "Стражник " + race.names.get((i * 2 + 1) % race.names.size()),
                    "Ты взрослый мужчина, стражник: " + home + ". Строгий и верный долгу.", 8);
        }
        // хозяева лавок
        if (capital) {
            keeper(level, o.offset(-19, 1, 10), id, race, 3, "Кузнец ", "smith");
            keeper(level, o.offset(19, 1, 10), id, race, 4, "Оружейник ", "weaponsmith");
            keeper(level, o.offset(-19, 1, -10), id, race, 0, "Алхимик ", "alchemist");
            keeper(level, o.offset(19, 1, -10), id, race, 2, "Чародейка ", "magic");
            keeper(level, o.offset(-10, 1, 20), id, race, 1, "Трактирщица ", "innkeeper");
            spawn(level, o.offset(0, 2, -50), id, race, 7, race.ruler,
                    "Ты правитель своего народа (" + race.ruler + "), сидишь на троне в замке: " + race.city
                            + ". Поселение " + race.village + " тоже под твоей властью. Нанимаешь стражу и принимаешь на службу за жалованье.", 3);
        } else {
            keeper(level, o.offset(-9, 1, 9), id, race, 3, "Кузнец ", "smith");
            keeper(level, o.offset(9, 1, 9), id, race, 0, "Алхимик ", "alchemist");
            spawn(level, o.offset(0, 1, -9), id, race, 5, "Староста " + race.names.get(5),
                    "Ты взрослый мужчина, староста поселения " + race.village + ". Подчиняешься правителю: " + race.ruler
                            + ". Знаешь все местные дела и даёшь поручения.", 4);
        }
    }

    private static void keeper(ServerLevel level, BlockPos pos, String id, Config.Race race, int look, String title, String role) {
        DndNpc npc = Build.person(level, pos, id, look, title + race.names.get(look % race.names.size()), role, 2);
        if (npc != null) npc.persona += " Живёшь и работаешь здесь: " + race.city + ".";
    }

    private static void spawn(ServerLevel level, BlockPos pos, String id, Config.Race race, int look,
                              String name, String persona, int roam) {
        DndNpc npc = DndMod.NPC.create(level);
        if (npc == null) return;
        // если на этом месте ствол или стена, отходим в сторону
        search:
        for (int d = 0; d <= 8; d++) for (int[] way : new int[][]{{1, 0}, {0, 1}, {-1, 0}, {0, -1}}) {
            BlockPos at = pos.offset(way[0] * d, 0, way[1] * d);
            if (level.getBlockState(at).getCollisionShape(level, at).isEmpty()
                    && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()) {
                pos = at;
                break search;
            }
        }
        npc.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        double height = race.height * (0.96 + level.random.nextDouble() * 0.08);
        npc.setup(id, look, name, persona, height);
        npc.restrictTo(pos, roam);
        if (look != 6 && look != 7 && level.random.nextInt(7) == 0) npc.makeHollow();
        level.addFreshEntity(npc);
    }
}
