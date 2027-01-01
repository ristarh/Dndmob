package ru.dnd;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.*;

import static ru.dnd.Build.set;

/**
 * Разные дома великой столицы: шесть стилей по настроению фэнтези-аниме, у каждого дома
 * свои размер, этажность, крыша, пристройки и обстановка.
 * Всё считается от двери: +x смотрит на улицу.
 */
class Homes {
    static final int STYLES = 10;
    private static final int JAPAN = 0, FACHWERK = 1, GOTHIC = 2, IMPERIAL = 3, FRONTIER = 4, ARCANE = 5, CHINESE = 6, ANTIQUE = 7, COPPER = 8, NORTH = 9;
    private static final int GABLE_Z = 0, GABLE_X = 1, HIP = 2, FLAT = 3;

    private record Roofing(Block stairs, Block full, Block slab) {}
    private record Palette(Block[] walls, Block beam, Block base, Block floor, Block glass, Block door, Roofing[] roofs) {}

    private static final Roofing DARK = new Roofing(Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_SLAB);
    private static final Roofing TEAL = new Roofing(Blocks.DARK_PRISMARINE_STAIRS, Blocks.DARK_PRISMARINE, Blocks.DARK_PRISMARINE_SLAB);
    private static final Roofing RED = new Roofing(Blocks.RED_NETHER_BRICK_STAIRS, Blocks.RED_NETHER_BRICKS, Blocks.RED_NETHER_BRICK_SLAB);
    private static final Roofing BRICK = new Roofing(Blocks.BRICK_STAIRS, Blocks.BRICKS, Blocks.BRICK_SLAB);
    private static final Roofing MANGROVE = new Roofing(Blocks.MANGROVE_STAIRS, Blocks.MANGROVE_PLANKS, Blocks.MANGROVE_SLAB);
    private static final Roofing BLACK = new Roofing(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICK_SLAB);
    private static final Roofing SPRUCE = new Roofing(Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB);
    private static final Roofing OAK = new Roofing(Blocks.OAK_STAIRS, Blocks.OAK_PLANKS, Blocks.OAK_SLAB);
    private static final Roofing CHERRY = new Roofing(Blocks.CHERRY_STAIRS, Blocks.CHERRY_PLANKS, Blocks.CHERRY_SLAB);
    private static final Roofing PURPUR = new Roofing(Blocks.PURPUR_STAIRS, Blocks.PURPUR_BLOCK, Blocks.PURPUR_SLAB);

    private static final Palette[] PALETTES = {
            new Palette(new Block[]{Blocks.WHITE_CONCRETE, Blocks.BAMBOO_PLANKS, Blocks.BIRCH_PLANKS}, Blocks.DARK_OAK_LOG,
                    Blocks.POLISHED_ANDESITE, Blocks.BAMBOO_MOSAIC, Blocks.WHITE_STAINED_GLASS_PANE, Blocks.BAMBOO_DOOR, new Roofing[]{DARK, TEAL}),
            new Palette(new Block[]{Blocks.CALCITE, Blocks.SMOOTH_SANDSTONE, Blocks.WHITE_TERRACOTTA, Blocks.YELLOW_TERRACOTTA}, Blocks.STRIPPED_SPRUCE_LOG,
                    Blocks.STONE_BRICKS, Blocks.OAK_PLANKS, Blocks.GLASS_PANE, Blocks.SPRUCE_DOOR, new Roofing[]{BRICK, RED, MANGROVE}),
            new Palette(new Block[]{Blocks.DEEPSLATE_BRICKS, Blocks.POLISHED_DEEPSLATE, Blocks.TUFF_BRICKS}, Blocks.POLISHED_BASALT,
                    Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.DARK_OAK_PLANKS, Blocks.PURPLE_STAINED_GLASS_PANE, Blocks.DARK_OAK_DOOR, new Roofing[]{BLACK, DARK}),
            new Palette(new Block[]{Blocks.STONE_BRICKS, Blocks.SMOOTH_STONE, Blocks.SANDSTONE, Blocks.QUARTZ_BRICKS}, Blocks.QUARTZ_PILLAR,
                    Blocks.POLISHED_GRANITE, Blocks.SPRUCE_PLANKS, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE, Blocks.OAK_DOOR, new Roofing[]{BRICK, TEAL}),
            new Palette(new Block[]{Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_OAK_WOOD}, Blocks.OAK_LOG,
                    Blocks.COBBLESTONE, Blocks.SPRUCE_PLANKS, Blocks.GLASS_PANE, Blocks.OAK_DOOR, new Roofing[]{SPRUCE, OAK}),
            new Palette(new Block[]{Blocks.MUD_BRICKS, Blocks.PINK_TERRACOTTA, Blocks.CALCITE, Blocks.END_STONE_BRICKS}, Blocks.STRIPPED_MANGROVE_LOG,
                    Blocks.TUFF_BRICKS, Blocks.CHERRY_PLANKS, Blocks.MAGENTA_STAINED_GLASS_PANE, Blocks.CHERRY_DOOR, new Roofing[]{PURPUR, CHERRY, TEAL}),
            new Palette(new Block[]{Blocks.WHITE_CONCRETE, Blocks.RED_TERRACOTTA, Blocks.CALCITE}, Blocks.STRIPPED_MANGROVE_LOG,
                    Blocks.STONE_BRICKS, Blocks.DARK_OAK_PLANKS, Blocks.ORANGE_STAINED_GLASS_PANE, Blocks.MANGROVE_DOOR,
                    new Roofing[]{new Roofing(Blocks.WARPED_STAIRS, Blocks.WARPED_PLANKS, Blocks.WARPED_SLAB), DARK,
                            new Roofing(Blocks.BAMBOO_MOSAIC_STAIRS, Blocks.BAMBOO_MOSAIC, Blocks.BAMBOO_MOSAIC_SLAB)}),
            new Palette(new Block[]{Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_QUARTZ, Blocks.END_STONE_BRICKS}, Blocks.QUARTZ_PILLAR,
                    Blocks.CUT_SANDSTONE, Blocks.SMOOTH_STONE, Blocks.GLASS_PANE, Blocks.BIRCH_DOOR,
                    new Roofing[]{new Roofing(Blocks.ACACIA_STAIRS, Blocks.ACACIA_PLANKS, Blocks.ACACIA_SLAB), BRICK}),
            new Palette(new Block[]{Blocks.BRICKS, Blocks.EXPOSED_COPPER, Blocks.WEATHERED_COPPER, Blocks.DEEPSLATE_BRICKS}, Blocks.OXIDIZED_CUT_COPPER,
                    Blocks.MOSSY_STONE_BRICKS, Blocks.SPRUCE_PLANKS, Blocks.GRAY_STAINED_GLASS_PANE, Blocks.SPRUCE_DOOR,
                    new Roofing[]{DARK}),
            new Palette(new Block[]{Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_SPRUCE_WOOD, Blocks.PACKED_ICE}, Blocks.SPRUCE_LOG,
                    Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE, Blocks.SPRUCE_DOOR,
                    new Roofing[]{new Roofing(Blocks.QUARTZ_STAIRS, Blocks.SNOW_BLOCK, Blocks.QUARTZ_SLAB)})};

    private static final Block[] CARPETS = {Blocks.RED_CARPET, Blocks.BLUE_CARPET, Blocks.GREEN_CARPET, Blocks.PURPLE_CARPET,
            Blocks.ORANGE_CARPET, Blocks.CYAN_CARPET, Blocks.PINK_CARPET, Blocks.WHITE_CARPET};
    private static final Block[] BEDS = {Blocks.RED_BED, Blocks.BLUE_BED, Blocks.GREEN_BED, Blocks.PURPLE_BED, Blocks.YELLOW_BED, Blocks.CYAN_BED};
    private static final Block[] POTS = {Blocks.POTTED_BAMBOO, Blocks.POTTED_POPPY, Blocks.POTTED_BLUE_ORCHID, Blocks.POTTED_ALLIUM,
            Blocks.POTTED_CHERRY_SAPLING, Blocks.POTTED_FERN, Blocks.POTTED_CORNFLOWER, Blocks.POTTED_AZALEA};

    private final ServerLevel level;
    private final BlockPos c;
    private final Random random;
    private final int door, rx, rz, floors, style, top;
    private final Palette palette;
    private final Block wall, carpet;
    private final Roofing roof;
    private final Direction front;

    private Homes(ServerLevel level, BlockPos c, int door, int style, long seed) {
        this.level = level;
        this.c = c;
        this.door = door;
        this.style = style;
        this.random = new Random(seed * 0x5DEECE66DL + 11);
        this.palette = PALETTES[style];
        this.front = door > 0 ? Direction.EAST : Direction.WEST;
        this.rx = 2 + random.nextInt(3);
        this.rz = 2 + random.nextInt(3);
        this.floors = switch (style) {
            case JAPAN, FRONTIER, ANTIQUE -> 1 + random.nextInt(2);
            case GOTHIC -> 2 + random.nextInt(2);
            default -> 1 + random.nextInt(3);
        };
        this.top = floors * 4;
        this.wall = pick(palette.walls);
        this.roof = pick(palette.roofs);
        this.carpet = pick(CARPETS);
    }

    static void build(ServerLevel level, BlockPos c, int door, int style, long seed) {
        Homes h = new Homes(level, c, door, style, seed);
        h.shell();
        h.entrance();
        h.roof();
        h.extras();
        for (int f = 0; f < h.floors; f++) h.furnish(f);
        h.ladder();
        Decor.join(level, c, 5, h.top + 8, 5);
    }

    private <T> T pick(T[] values) { return values[random.nextInt(values.length)]; }

    private BlockPos at(int x, int y, int z) { return c.offset(x * door, y, z); }

    private void put(int x, int y, int z, Block block) { set(level, at(x, y, z), block); }

    private void state(int x, int y, int z, BlockState state) { Decor.put(level, at(x, y, z), state); }

    private void lantern(int x, int y, int z) {
        Block lamp = style == GOTHIC || style == ARCANE && random.nextBoolean() ? Blocks.SOUL_LANTERN : Blocks.LANTERN;
        state(x, y, z, lamp.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    // ---------- коробка ----------
    private void shell() {
        int windows = random.nextInt(3);
        for (int x = -rx; x <= rx; x++) for (int z = -rz; z <= rz; z++) {
            boolean edgeX = Math.abs(x) == rx, edgeZ = Math.abs(z) == rz;
            put(x, 0, z, palette.floor);
            for (int y = 1; y <= top; y++) {
                int in = (y - 1) % 4;                          // 0..2 стены, 3 перекрытие
                if (!edgeX && !edgeZ) {
                    put(x, y, z, in == 3 ? palette.floor : Blocks.AIR);
                    continue;
                }
                Block b = wall;
                if (y == 1) b = palette.base;
                if (in == 3 || edgeX && edgeZ) b = palette.beam;
                else {
                    int t = edgeX ? z : x, r = edgeX ? rz : rx;
                    boolean post = (style == JAPAN || style == FACHWERK) && r >= 3 && t == 0;
                    boolean spot = windows == 0 ? Math.abs(t) == 1 : windows == 1 ? Math.abs(t) < r - 1 : (t & 1) == 0 && Math.abs(t) < r;
                    boolean ladderSide = x == -rx && z == -(rz - 1);
                    boolean height = in == 1 || style == GOTHIC && in == 2 || style == JAPAN && in == 0 && y > 1 && edgeX;
                    if (spot && height && !post && !ladderSide) b = palette.glass;
                    else if (post && y > 1) b = palette.beam;
                }
                put(x, y, z, b);
            }
        }
    }

    private void entrance() {
        state(rx, 1, 0, palette.door.defaultBlockState().setValue(DoorBlock.FACING, front.getOpposite()));
        state(rx, 2, 0, palette.door.defaultBlockState().setValue(DoorBlock.FACING, front.getOpposite())
                .setValue(DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        put(rx, 3, 0, palette.beam);
        for (int z = -1; z <= 1; z++) put(rx + 1, 3, z, roof.slab);
        lantern(rx + 1, 2, random.nextBoolean() ? 1 : -1);
        for (int z : new int[]{-2, 2}) {
            if (Math.abs(z) > rz) continue;
            int kind = random.nextInt(5);
            if (kind == 0) put(rx + 1, 1, z, Blocks.FLOWERING_AZALEA_LEAVES);
            if (kind == 1) put(rx + 1, 1, z, Blocks.BARREL);
            if (kind == 2) put(rx + 1, 1, z, pick(POTS));
            if (kind == 3) { put(rx + 1, 1, z, Blocks.SPRUCE_FENCE); put(rx + 1, 2, z, Blocks.LANTERN); }
        }
    }

    private void box(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) put(x, y, z, block);
    }

    /** Свой стиль у каждого народа. */
    static int styleOf(String race) {
        return switch (race) {
            case "kitsune", "dragon" -> CHINESE;
            case "angel", "highelf" -> ANTIQUE;
            case "dwarf", "goblin" -> COPPER;
            case "snowelf" -> NORTH;
            case "vampire", "demon", "darkelf" -> GOTHIC;
            case "elf", "fairy" -> ARCANE;
            case "neko", "bunny" -> JAPAN;
            case "orc", "wolf" -> FRONTIER;
            default -> FACHWERK;
        };
    }

    // ---------- крыши ----------
    private void stair(int x, int y, int z, Direction facing) {
        state(x, y, z, roof.stairs.defaultBlockState().setValue(StairBlock.FACING, facing));
    }

    private void roof() {
        int kind = switch (style) {
            case JAPAN -> random.nextBoolean() ? HIP : GABLE_Z;
            case IMPERIAL -> random.nextInt(3) == 0 ? HIP : FLAT;
            case GOTHIC, NORTH -> random.nextBoolean() ? GABLE_X : GABLE_Z;
            case CHINESE -> HIP;
            case ANTIQUE -> random.nextInt(3) == 0 ? HIP : GABLE_X;
            case COPPER -> FLAT;
            default -> random.nextInt(3);
        };
        int base = top + 1;
        Direction back = front.getOpposite();
        if (kind == FLAT) {
            for (int x = -rx; x <= rx; x++) for (int z = -rz; z <= rz; z++) {
                boolean edge = Math.abs(x) == rx || Math.abs(z) == rz;
                if (edge) put(x, base, z, (x + z & 1) == 0 ? wall : Blocks.STONE_BRICK_WALL);
            }
            for (int x : new int[]{-rx, rx}) for (int z : new int[]{-rz, rz}) { put(x, base, z, palette.beam); put(x, base + 1, z, Blocks.LANTERN); }
            // терраса на крыше
            put(0, base, 0, Blocks.OAK_FENCE);
            put(0, base + 1, 0, Blocks.SPRUCE_PRESSURE_PLATE);
            put(-1, base, 0, pick(POTS));
        } else if (kind == HIP) {
            for (int i = 0; Math.min(rx, rz) + 1 - i >= 0; i++) {
                int sx = rx + 1 - i, sz = rz + 1 - i, y = base + i;
                for (int x = -sx; x <= sx; x++) for (int z = -sz; z <= sz; z++) {
                    if (Math.abs(x) != sx && Math.abs(z) != sz) continue;
                    if (sx == 0 || sz == 0) put(x, y, z, roof.full);
                    else if (Math.abs(z) == sz) stair(x, y, z, z < 0 ? Direction.SOUTH : Direction.NORTH);
                    else stair(x, y, z, x < 0 ? front : back);
                }
                if ((style == JAPAN || style == CHINESE) && i == 0) {                // загнутые углы
                    for (int x : new int[]{-sx, sx}) for (int z : new int[]{-sz, sz}) { put(x, y, z, roof.full); put(x, y + 1, z, roof.slab); }
                }
            }
        } else {
            boolean alongZ = kind == GABLE_Z;
            int half = alongZ ? rx : rz, len = alongZ ? rz : rx;
            for (int i = 0; i <= half; i++) {
                int s = half + 1 - i, y = base + i;
                for (int t = -len - 1; t <= len + 1; t++) {
                    if (t > 5 || t < -5) continue;
                    if (alongZ) { stair(-s, y, t, front); stair(s, y, t, back); }
                    else { stair(t, y, -s, Direction.SOUTH); stair(t, y, s, Direction.NORTH); }
                }
                for (int a = -s + 1; a <= s - 1; a++) for (int end : new int[]{-len, len}) {
                    Block b = a == 0 && i < half - 1 ? palette.glass : wall;
                    if (alongZ) put(a, y, end, b); else put(end, y, a, b);
                }
            }
            for (int t = -len - 1; t <= len + 1; t++) {
                if (alongZ) put(0, base + half + 1, t, roof.full); else put(t, base + half + 1, 0, roof.full);
            }
            if (style == GOTHIC) {                              // шпили
                for (int end : new int[]{-len, len}) for (int y = 2; y <= 4; y++) {
                    if (alongZ) put(0, base + half + y, end, Blocks.IRON_BARS); else put(end, base + half + y, 0, Blocks.IRON_BARS);
                }
            }
        }
    }

    // ---------- пристройки ----------
    private void extras() {
        int chimney = random.nextInt(3);
        if (chimney == 0 && style != JAPAN) {
            for (int y = top + 1; y <= top + Math.min(rx, rz) + 3; y++) put(-(rx - 1), y, rz - 1, Blocks.BRICKS);
            put(-(rx - 1), top + Math.min(rx, rz) + 4, rz - 1, Blocks.FLOWER_POT);
        }
        switch (style) {
            case JAPAN -> {
                if (floors == 2) {                              // навес-карниз между этажами
                    BlockState eave = roof.slab.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
                    for (int x = -rx - 1; x <= rx + 1; x++) for (int z = -rz - 1; z <= rz + 1; z++) {
                        if (Math.abs(x) == rx + 1 || Math.abs(z) == rz + 1) state(x, 4, z, eave);
                    }
                }
                for (int z : new int[]{-rz, rz}) { put(rx + 1, 3, z, Blocks.SHROOMLIGHT); put(rx + 1, 4, z, roof.slab); }
            }
            case FACHWERK -> {
                if (floors >= 2) for (int z = -rz + 1; z <= rz - 1; z++) {   // балкон
                    put(rx + 1, 4, z, Blocks.SPRUCE_PLANKS);
                    put(rx + 1, 5, z, Math.abs(z) == rz - 1 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.SPRUCE_FENCE);
                }
                for (int x = -1; x <= 1; x += 2) { put(x, 1, rz + 1, Blocks.OAK_LEAVES); }
            }
            case GOTHIC -> {
                for (int x : new int[]{-rx, rx}) for (int z : new int[]{-rz, rz}) {
                    put(x, top + 1, z, Blocks.POLISHED_BLACKSTONE_BRICK_WALL);
                    put(x, top + 2, z, Blocks.SOUL_LANTERN);
                }
            }
            case IMPERIAL -> {
                Royal.place(level, at(rx + 1, Math.min(top, 7), random.nextBoolean() ? -1 : 1),
                        random.nextBoolean() ? Royal.banner : Royal.emblem, front);
                for (int z : new int[]{-rz, rz}) for (int y = 1; y <= top; y++) put(rx + 1, y, z, Blocks.QUARTZ_PILLAR);
            }
            case FRONTIER -> {
                for (int z = -rz + 1; z <= rz - 1; z++) {       // поленница
                    state(-rx - 1, 1, z, Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
                }
                put(-rx - 1, 1, rz, Blocks.HAY_BLOCK);
                put(-rx - 1, 2, rz, Blocks.PUMPKIN);
                if (random.nextBoolean()) put(-rx, 1, -rz - 1, Blocks.TARGET);
            }
            case CHINESE -> {
                BlockState eave = roof.slab.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
                for (int y = 4; y < top; y += 4) {             // крыша на каждом ярусе
                    for (int x = -rx - 1; x <= rx + 1; x++) for (int z = -rz - 1; z <= rz + 1; z++) {
                        boolean ex = Math.abs(x) == rx + 1, ez = Math.abs(z) == rz + 1;
                        if (ex && ez) put(x, y + 1, z, roof.slab);
                        if (ex || ez) state(x, y, z, eave);
                    }
                }
                for (int z : new int[]{-rz, rz}) {             // красные фонари
                    put(rx + 1, 3, z, roof.full);
                    put(rx + 1, 2, z, Blocks.SHROOMLIGHT);
                    put(rx + 1, 1, z, Blocks.RED_STAINED_GLASS);
                }
            }
            case ANTIQUE -> {                                  // колоннада и кипарисы
                for (int z = -rz; z <= rz; z += 2) if (z != 0) for (int y = 1; y < 4; y++) put(rx + 1, y, z, Blocks.QUARTZ_PILLAR);
                for (int z = -rz; z <= rz; z++) put(rx + 1, 4, z, Blocks.SMOOTH_QUARTZ_SLAB);
                for (int y = 1; y <= 5; y++) put(-rx - 1, y, random.nextBoolean() ? rz : -rz, Blocks.SPRUCE_LEAVES);
            }
            case COPPER -> {                                   // трубы, баки и зелень
                int pipe = random.nextBoolean() ? rz : -rz;
                for (int y = 1; y <= top + 2; y++) put(-rx - 1, y, pipe, y % 4 == 0 ? Blocks.CUT_COPPER : Blocks.LIGHTNING_ROD);
                box(-1, top + 2, -1, 1, top + 4, 1, Blocks.OXIDIZED_COPPER);
                for (int y = 2; y <= top; y++) for (int z = -rz; z <= rz; z++) {
                    if (random.nextInt(5) == 0) put(-rx - 1, y, z, Blocks.OAK_LEAVES);
                }
                for (int x = -rx; x <= rx; x++) if (random.nextBoolean()) put(x, top + 2, -rz, Blocks.FLOWERING_AZALEA_LEAVES);
                for (int z = -rz + 1; z < rz; z++) put(rx + 1, Math.min(top, 5), z, Blocks.CHAIN);
            }
            case NORTH -> {
                for (int z = -rz; z <= rz; z++) if (random.nextBoolean()) put(-rx - 1, 1, z, Blocks.SNOW_BLOCK);
            }
            default -> {                                        // башенка с кристаллом
                int height = top + Math.max(rx, rz) + 3;
                for (int y = 1; y <= height; y++) put(-rx, y, -rz, palette.beam);
                put(-rx, height + 1, -rz, Blocks.AMETHYST_BLOCK);
                put(-rx, height + 2, -rz, Blocks.AMETHYST_CLUSTER);
                put(-rx - 1, height, -rz, Blocks.END_ROD);
                put(-rx, height, -rz - 1, Blocks.END_ROD);
            }
        }
    }

    // ---------- обстановка ----------
    private void ladder() {
        for (int y = 1; y <= 4 * (floors - 1); y++) {
            state(-(rx - 1), y, -(rz - 1), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, front));
        }
    }

    private void furnish(int f) {
        int y = f * 4, ix = rx - 1, iz = rz - 1;
        boolean bedroom = f > 0 || floors == 1;
        List<int[]> cells = new ArrayList<>();
        for (int x = -ix; x <= ix; x++) for (int z = -iz; z <= iz; z++) {
            if (Math.abs(x) != ix && Math.abs(z) != iz) continue;
            if (x == -ix && z == -iz) continue;                 // лестница
            if (f == 0 && x == ix && z == 0) continue;          // вход
            if (bedroom && z == iz && x <= -ix + 1) continue;   // кровать
            cells.add(new int[]{x, z});
        }
        Collections.shuffle(cells, random);
        if (bedroom) {
            BlockState bed = pick(BEDS).defaultBlockState().setValue(BedBlock.FACING, front);
            state(-ix, y + 1, iz, bed);
            state(-ix + 1, y + 1, iz, bed.setValue(BedBlock.PART, BedPart.HEAD));
        }
        Block[] kitchen = {Blocks.SMOKER, Blocks.CAULDRON, Blocks.BARREL, Blocks.CRAFTING_TABLE, Blocks.FURNACE, Blocks.COMPOSTER};
        Block[] craft = {Blocks.ANVIL, Blocks.LOOM, Blocks.GRINDSTONE, Blocks.CARTOGRAPHY_TABLE, Blocks.FLETCHING_TABLE,
                Blocks.STONECUTTER, Blocks.SMITHING_TABLE, Blocks.LECTERN};
        Block[] study = {Blocks.BOOKSHELF, Blocks.CHISELED_BOOKSHELF, Blocks.CHEST, Blocks.LECTERN, Blocks.NOTE_BLOCK, Blocks.JUKEBOX};
        Block[] magic = {Blocks.ENCHANTING_TABLE, Blocks.BREWING_STAND, Blocks.AMETHYST_BLOCK, Blocks.BOOKSHELF, Blocks.CAULDRON, Blocks.RESPAWN_ANCHOR};
        Block[] room = f == 0 ? (random.nextBoolean() ? kitchen : craft) : style == ARCANE || random.nextInt(4) == 0 ? magic : study;
        int amount = Math.min(cells.size(), 2 + random.nextInt(Math.max(1, cells.size() - 2)));
        for (int i = 0; i < amount; i++) {
            int x = cells.get(i)[0], z = cells.get(i)[1];
            Block b = i == 0 ? Blocks.BOOKSHELF : pick(room);
            put(x, y + 1, z, b);
            if (i == 0) put(x, y + 2, z, pick(POTS));
            else if ((b == Blocks.BARREL || b == Blocks.CHEST) && random.nextBoolean()) put(x, y + 2, z, Blocks.CANDLE);
        }
        // ковёр и стол посередине
        for (int x = -ix + 1; x <= ix - 1; x++) for (int z = -iz + 1; z <= iz - 1; z++) put(x, y + 1, z, carpet);
        if (rx >= 3 && rz >= 3) {
            put(0, y + 1, 0, style == JAPAN ? Blocks.BAMBOO_BLOCK : Blocks.SPRUCE_FENCE);
            if (style != JAPAN) put(0, y + 2, 0, Blocks.SPRUCE_PRESSURE_PLATE);
            state(0, y + 1, -1, roof.stairs.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
            state(0, y + 1, 1, roof.stairs.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
        }
        lantern(0, y + 3, 0);
        // стены: оружие, знамёна, гербы
        List<int[]> slots = new ArrayList<>();
        for (int t = -iz; t <= iz; t++) { slots.add(new int[]{-ix, t, 0}); slots.add(new int[]{ix, t, 1}); }
        for (int t = -ix + 1; t <= ix - 1; t++) { slots.add(new int[]{t, -iz, 2}); slots.add(new int[]{t, iz, 3}); }
        Collections.shuffle(slots, random);
        int hung = 0, want = 2 + random.nextInt(3);
        for (int[] s : slots) {
            if (hung >= want) break;
            int x = s[0], z = s[1], side = s[2];
            if (x == -ix && z == -iz || f == 0 && side == 1 && z == 0) continue;
            int wx = side == 0 ? -rx : side == 1 ? rx : x, wz = side == 2 ? -rz : side == 3 ? rz : z;
            int h = y + (random.nextBoolean() ? 2 : 3);
            if (level.getBlockState(at(wx, h, wz)).getBlock() == palette.glass || !level.getBlockState(at(x, h, z)).isAir()) continue;
            Direction face = side == 0 ? front : side == 1 ? front.getOpposite() : side == 2 ? Direction.SOUTH : Direction.NORTH;
            Block decor = switch (random.nextInt(8)) {
                case 5 -> h == y + 3 ? Royal.banner : Royal.emblem;
                case 6 -> Royal.dragonEmblem;
                case 7 -> Royal.treeEmblem;
                default -> pick(Royal.weapons);
            };
            Royal.place(level, at(x, h, z), decor, face);
            hung++;
        }
    }
}
