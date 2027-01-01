package ru.dnd;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import static ru.dnd.Build.box;
import static ru.dnd.Build.set;

/** Красивые дома с дверями и обстановкой и большие здания королевства. */
class Decor {
    /** Набор крыши: ступени и сплошной блок того же цвета. */
    record Roof(Block stairs, Block full, Block carpet, Block bed, Block banner) {}

    static final Roof[] ROOFS = {
            new Roof(Blocks.DARK_PRISMARINE_STAIRS, Blocks.DARK_PRISMARINE, Blocks.CYAN_CARPET, Blocks.CYAN_BED, Blocks.BLUE_WOOL),
            new Roof(Blocks.RED_NETHER_BRICK_STAIRS, Blocks.RED_NETHER_BRICKS, Blocks.RED_CARPET, Blocks.RED_BED, Blocks.RED_WOOL),
            new Roof(Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILES, Blocks.BLUE_CARPET, Blocks.BLUE_BED, Blocks.BLUE_WOOL),
            new Roof(Blocks.WARPED_STAIRS, Blocks.WARPED_PLANKS, Blocks.GREEN_CARPET, Blocks.LIME_BED, Blocks.GREEN_WOOL),
            new Roof(Blocks.BRICK_STAIRS, Blocks.BRICKS, Blocks.ORANGE_CARPET, Blocks.YELLOW_BED, Blocks.YELLOW_WOOL),
            new Roof(Blocks.MANGROVE_STAIRS, Blocks.MANGROVE_PLANKS, Blocks.PINK_CARPET, Blocks.PINK_BED, Blocks.PINK_WOOL)};

    static void put(ServerLevel level, BlockPos pos, BlockState state) { level.setBlock(pos, state, 18); }

    static void stair(ServerLevel level, BlockPos pos, Block stairs, Direction facing) {
        put(level, pos, stairs.defaultBlockState().setValue(StairBlock.FACING, facing));
    }

    static void door(ServerLevel level, BlockPos pos, Block door, Direction facing, boolean rightHinge) {
        BlockState state = door.defaultBlockState().setValue(DoorBlock.FACING, facing)
                .setValue(DoorBlock.HINGE, rightHinge ? net.minecraft.world.level.block.state.properties.DoorHingeSide.RIGHT
                        : net.minecraft.world.level.block.state.properties.DoorHingeSide.LEFT);
        put(level, pos, state);
        put(level, pos.above(), state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private static void bed(ServerLevel level, BlockPos foot, Block bed, Direction facing) {
        BlockState state = bed.defaultBlockState().setValue(BedBlock.FACING, facing);
        put(level, foot, state);
        put(level, foot.relative(facing), state.setValue(BedBlock.PART, BedPart.HEAD));
    }

    private static void hanging(ServerLevel level, BlockPos pos) {
        put(level, pos, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    /** Соединяет стёкла, заборы и решётки с соседями. */
    static void join(ServerLevel level, BlockPos o, int rx, int top, int rz) {
        for (int x = -rx; x <= rx; x++) for (int y = 1; y <= top; y++) for (int z = -rz; z <= rz; z++) {
            BlockPos at = o.offset(x, y, z);
            BlockState state = level.getBlockState(at);
            Block b = state.getBlock();
            if (b instanceof IronBarsBlock || b instanceof FenceBlock) {
                put(level, at, Block.updateFromNeighbourShapes(state, level, at));
            }
        }
    }

    private static void table(ServerLevel level, BlockPos pos) {
        set(level, pos, Blocks.SPRUCE_FENCE);
        set(level, pos.above(), Blocks.SPRUCE_PRESSURE_PLATE);
    }

    private static void chandelier(ServerLevel level, BlockPos ceiling, int drop) {
        for (int i = 1; i <= drop; i++) set(level, ceiling.below(i), Blocks.CHAIN);
        BlockPos c = ceiling.below(drop + 1);
        set(level, c, Blocks.SPRUCE_FENCE);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            set(level, c.relative(d), Blocks.SPRUCE_FENCE);
            hanging(level, c.relative(d).below());
        }
    }

    /** Двускатная крыша из ступеней, конёк вдоль z. Фронтоны заполняются стеной. */
    static void gable(ServerLevel level, BlockPos o, int rx, int rz, int base, Roof roof, Block wall) {
        for (int i = 0; i <= rx; i++) {
            int s = rx + 1 - i, y = base + i;
            for (int z = -rz - 1; z <= rz + 1; z++) {
                stair(level, o.offset(-s, y, z), roof.stairs, Direction.EAST);
                stair(level, o.offset(s, y, z), roof.stairs, Direction.WEST);
            }
            for (int x = -s + 1; x <= s - 1; x++) {
                set(level, o.offset(x, y, -rz), wall);
                set(level, o.offset(x, y, rz), wall);
            }
        }
        for (int z = -rz - 1; z <= rz + 1; z++) set(level, o.offset(0, base + rx + 1, z), roof.full);
    }

    /** Двухэтажный дом 7x7: дверь, кухня с очагом, стол, спальня наверху. door: -1 запад, +1 восток. */
    static void house(ServerLevel level, BlockPos o, int door, Block wall, Block beam, Roof roof) {
        Direction out = door > 0 ? Direction.EAST : Direction.WEST, in = out.getOpposite();
        box(level, o, -3, 1, -3, 3, 13, 3, Blocks.AIR);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            boolean corner = Math.abs(x) == 3 && Math.abs(z) == 3, edge = Math.abs(x) == 3 || Math.abs(z) == 3;
            set(level, o.offset(x, 0, z), Blocks.SPRUCE_PLANKS);
            if (!edge) { set(level, o.offset(x, 4, z), Blocks.SPRUCE_PLANKS); continue; }
            for (int y = 1; y <= 7; y++) {
                Block b = corner ? beam : y == 4 ? beam : y == 1 ? Blocks.STONE_BRICKS : wall;
                if (!corner && (y == 2 || y == 6) && (Math.abs(x) == 1 || Math.abs(z) == 1)) b = Blocks.GLASS_PANE;
                set(level, o.offset(x, y, z), b);
            }
        }
        // дверь, крыльцо и фонарь
        door(level, o.offset(door * 3, 1, 0), Blocks.DARK_OAK_DOOR, in, false);
        set(level, o.offset(door * 3, 2, -1), wall);
        set(level, o.offset(door * 3, 2, 1), wall);
        set(level, o.offset(door * 3, 3, 0), beam);
        set(level, o.offset(door * 4, 3, 0), roof.full);
        hanging(level, o.offset(door * 4, 2, 0));
        for (int z : new int[]{-2, 2}) set(level, o.offset(door * 4, 1, z), z < 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES);
        int back = -door;
        // очаг с дымоходом и кухня
        set(level, o.offset(back * 2, 1, 0), Blocks.CAMPFIRE);
        set(level, o.offset(back * 2, 2, -1), Blocks.BRICK_SLAB);
        set(level, o.offset(back * 2, 1, -1), Blocks.BRICKS);
        set(level, o.offset(back * 2, 1, 1), Blocks.BRICKS);
        set(level, o.offset(back * 2, 1, -2), Blocks.SMOKER);
        set(level, o.offset(back, 1, -2), Blocks.BARREL);
        set(level, o.offset(0, 1, -2), Blocks.CAULDRON);
        // стол со стульями на ковре
        for (int x = -1; x <= 1; x++) for (int z = 0; z <= 2; z++) set(level, o.offset(x, 1, z), roof.carpet);
        table(level, o.offset(0, 1, 1));
        stair(level, o.offset(-1, 1, 1), Blocks.SPRUCE_STAIRS, Direction.WEST);
        stair(level, o.offset(1, 1, 1), Blocks.SPRUCE_STAIRS, Direction.EAST);
        set(level, o.offset(back * 2, 1, 2), Blocks.BOOKSHELF);
        set(level, o.offset(back * 2, 2, 2), Blocks.POTTED_POPPY);
        hanging(level, o.offset(0, 3, 0));
        // лестница и спальня
        for (int y = 1; y <= 4; y++) {
            put(level, o.offset(door * 2, y, -2), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, in));
        }
        bed(level, o.offset(back * 2, 5, -1), roof.bed, Direction.NORTH);
        bed(level, o.offset(back * 2, 5, 1), roof.bed, Direction.SOUTH);
        set(level, o.offset(back * 2, 5, 0), Blocks.CHISELED_BOOKSHELF);
        set(level, o.offset(back * 2, 6, 0), Blocks.LANTERN);
        set(level, o.offset(door * 2, 5, 2), Blocks.CHEST);
        set(level, o.offset(0, 5, 2), Blocks.CRAFTING_TABLE);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 0; z++) set(level, o.offset(x, 5, z), roof.carpet);
        box(level, o, -3, 8, -3, 3, 8, 3, Blocks.SPRUCE_PLANKS);
        hanging(level, o.offset(0, 7, 0));
        gable(level, o, 3, 3, 8, roof, wall);
        furnish(level, o, door, roof);
        join(level, o, 4, 8, 4);
    }

    /** Оружие на стенах, ремесленный угол, свечи, цветы и дымоход. Набор зависит от места дома. */
    private static void furnish(ServerLevel level, BlockPos o, int door, Roof roof) {
        int h = Math.floorMod(o.getX() * 31 + o.getZ() * 17, 1009), back = -door;
        Block[] w = Royal.weapons;
        // стены: первый этаж
        Royal.place(level, o.offset(0, 2, 2), w[h % 5], Direction.NORTH);
        Royal.place(level, o.offset(-1, 3, 2), w[(h + 1) % 5], Direction.NORTH);
        Royal.place(level, o.offset(1, 3, 2), w[(h + 2) % 5], Direction.NORTH);
        Royal.place(level, o.offset(0, 3, -2), h % 3 == 0 ? Royal.emblem : w[(h + 3) % 5], Direction.SOUTH);
        // спальня
        Royal.place(level, o.offset(0, 6, -2), w[(h + 4) % 5], Direction.SOUTH);
        Royal.place(level, o.offset(0, 6, 2), w[(h + 2) % 5], Direction.NORTH);
        Royal.place(level, o.offset(-1, 7, 2), Royal.banner, Direction.NORTH);
        Royal.place(level, o.offset(1, 7, 2), h % 2 == 0 ? Royal.dragonEmblem : Royal.treeEmblem, Direction.NORTH);
        // ремесло хозяина
        Block[] craft = {Blocks.ANVIL, Blocks.BREWING_STAND, Blocks.LOOM, Blocks.LECTERN, Blocks.GRINDSTONE,
                Blocks.CARTOGRAPHY_TABLE, Blocks.FLETCHING_TABLE, Blocks.STONECUTTER};
        set(level, o.offset(door * 2, 1, 2), craft[h % craft.length]);
        set(level, o.offset(door * 2, 5, 1), Blocks.BARREL);
        set(level, o.offset(door * 2, 6, 1), Blocks.CANDLE);
        set(level, o.offset(door * 2, 5, -1), Blocks.BOOKSHELF);
        set(level, o.offset(door * 2, 6, -1), h % 2 == 0 ? Blocks.POTTED_BLUE_ORCHID : Blocks.POTTED_ALLIUM);
        set(level, o.offset(0, 6, 1), Blocks.AIR);
        set(level, o.offset(back, 2, -2), Blocks.FLOWER_POT);
        set(level, o.offset(0, 2, -2), Blocks.AIR);
        set(level, o.offset(-1, 5, 2), roof.carpet);
        set(level, o.offset(1, 5, 2), Blocks.COMPOSTER);
        // дымоход над очагом
        for (int y = 9; y <= 12; y++) set(level, o.offset(back * 2, y, 0), Blocks.BRICKS);
        set(level, o.offset(back * 2, 13, 0), Blocks.CAMPFIRE);
    }

    /** Коробка большого здания с окнами-витражами, двойной дверью и крышей. Фасад смотрит на door (по x). */
    private static void shell(ServerLevel level, BlockPos o, int rx, int rz, int h, int door, Block wall, Block beam,
                              Block floor, Block glass, Roof roof) {
        box(level, o, -rx, 1, -rz, rx, h + rx + 2, rz, Blocks.AIR);
        for (int x = -rx; x <= rx; x++) for (int z = -rz; z <= rz; z++) {
            boolean edge = Math.abs(x) == rx || Math.abs(z) == rz;
            set(level, o.offset(x, 0, z), floor);
            if (!edge) continue;
            boolean pillar = Math.abs(x) == rx && z % 4 == 0 || Math.abs(z) == rz && x % 4 == 0
                    || Math.abs(x) == rx && Math.abs(z) == rz;
            boolean window = Math.abs(x) == rx ? Math.floorMod(z, 4) == 2 : Math.floorMod(x, 4) == 2;
            for (int y = 1; y <= h; y++) {
                set(level, o.offset(x, y, z), pillar ? beam : window && y >= 3 && y <= h - 2 ? glass : wall);
            }
        }
        Direction in = door > 0 ? Direction.WEST : Direction.EAST;
        box(level, o, door * rx, 1, -1, door * rx, 3, 0, Blocks.AIR);
        door(level, o.offset(door * rx, 1, -1), Blocks.DARK_OAK_DOOR, in, door > 0);
        door(level, o.offset(door * rx, 1, 0), Blocks.DARK_OAK_DOOR, in, door < 0);
        set(level, o.offset(door * rx, 3, -1), beam);
        set(level, o.offset(door * rx, 3, 0), beam);
        for (int z : new int[]{-2, 1}) hanging(level, o.offset(door * (rx + 1), 3, z));
        for (int z : new int[]{-2, 1}) set(level, o.offset(door * (rx + 1), 4, z), beam);
        gable(level, o, rx, rz, h + 1, roof, wall);
    }

    static void cathedral(ServerLevel level, BlockPos o, int door) {
        shell(level, o, 8, 11, 11, door, Blocks.CALCITE, Blocks.QUARTZ_PILLAR, Blocks.POLISHED_DIORITE,
                Blocks.LIGHT_BLUE_STAINED_GLASS_PANE, ROOFS[2]);
        Direction face = door > 0 ? Direction.EAST : Direction.WEST;
        for (int x = -7; x <= 7; x++) for (int z = -1; z <= 0; z++) set(level, o.offset(x, 1, z), Blocks.RED_CARPET);
        for (int x = -2; x <= 4; x += 2) for (int z = -8; z <= 7; z++) {
            if (z >= -3 && z <= 2) continue;
            stair(level, o.offset(door * x, 1, z), Blocks.DARK_OAK_STAIRS, face);
        }
        box(level, o, -door * 7, 1, -4, -door * 6, 1, 3, Blocks.SMOOTH_QUARTZ);
        for (int y = 2; y <= 6; y++) set(level, o.offset(-door * 7, y, -1), Blocks.GOLD_BLOCK);
        box(level, o, -door * 7, 5, -2, -door * 7, 5, 0, Blocks.GOLD_BLOCK);
        for (int z : new int[]{-3, 2}) { set(level, o.offset(-door * 6, 2, z), Blocks.LANTERN); }
        for (int z : new int[]{-6, 0, 6}) chandelier(level, o.offset(0, 12, z), 3);
        for (int x : new int[]{-4, 4}) for (int z : new int[]{-7, 6}) box(level, o, x, 1, z, x, 11, z, Blocks.QUARTZ_PILLAR);
        join(level, o, 9, 13, 12);
    }

    static void library(ServerLevel level, BlockPos o, int door) {
        shell(level, o, 8, 11, 9, door, Blocks.STRIPPED_BIRCH_WOOD, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_PLANKS,
                Blocks.GLASS_PANE, ROOFS[3]);
        for (int z : new int[]{-8, -5, 5, 8}) {
            box(level, o, -5, 1, z, -2, 4, z, Blocks.BOOKSHELF);
            box(level, o, 2, 1, z, 5, 4, z, Blocks.BOOKSHELF);
        }
        box(level, o, -door * 7, 1, -8, -door * 7, 5, 8, Blocks.BOOKSHELF);
        for (int x = -5; x <= 5; x++) for (int z = -2; z <= 1; z++) set(level, o.offset(x, 1, z), Blocks.RED_CARPET);
        for (int x : new int[]{-3, 3}) {
            table(level, o.offset(x, 1, -1));
            table(level, o.offset(x, 1, 0));
            stair(level, o.offset(x - 1, 1, -1), Blocks.DARK_OAK_STAIRS, Direction.WEST);
            stair(level, o.offset(x + 1, 1, 0), Blocks.DARK_OAK_STAIRS, Direction.EAST);
            set(level, o.offset(x, 1, 2), Blocks.LECTERN);
        }
        set(level, o.offset(-door * 5, 1, -1), Blocks.ENCHANTING_TABLE);
        for (int z : new int[]{-6, 0, 6}) chandelier(level, o.offset(0, 10, z), 2);
        join(level, o, 9, 11, 12);
    }

    static void barracks(ServerLevel level, BlockPos o, int door) {
        shell(level, o, 7, 11, 6, door, Blocks.STONE_BRICKS, Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.IRON_BARS, ROOFS[1]);
        for (int z = -9; z <= 9; z += 3) {
            if (Math.abs(z) < 3) continue;
            bed(level, o.offset(-5, 1, z), Blocks.RED_BED, Direction.WEST);
            bed(level, o.offset(5, 1, z), Blocks.RED_BED, Direction.EAST);
            set(level, o.offset(-6, 1, z + 1), Blocks.BARREL);
            set(level, o.offset(6, 1, z + 1), Blocks.CHEST);
        }
        for (int x = -3; x <= 3; x++) table(level, o.offset(x, 1, 0));
        set(level, o.offset(-door * 5, 1, 0), Blocks.ANVIL);
        set(level, o.offset(-door * 5, 1, -2), Blocks.GRINDSTONE);
        set(level, o.offset(0, 1, -10), Blocks.TARGET);
        set(level, o.offset(0, 1, 10), Blocks.TARGET);
        for (int z : new int[]{-6, 0, 6}) chandelier(level, o.offset(0, 7, z), 1);
        join(level, o, 8, 8, 12);
    }

    static void manor(ServerLevel level, BlockPos o, int door, int color) {
        Roof roof = ROOFS[Math.floorMod(color, ROOFS.length)];
        shell(level, o, 6, 8, 7, door, Blocks.CALCITE, Blocks.STRIPPED_SPRUCE_LOG, Blocks.OAK_PLANKS, Blocks.GLASS_PANE, roof);
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) set(level, o.offset(x, 1, z), roof.carpet);
        for (int z = -2; z <= 2; z++) {
            table(level, o.offset(0, 1, z));
            stair(level, o.offset(-1, 1, z), Blocks.OAK_STAIRS, Direction.WEST);
            stair(level, o.offset(1, 1, z), Blocks.OAK_STAIRS, Direction.EAST);
        }
        set(level, o.offset(0, 2, 0), Blocks.CAKE);
        for (int z : new int[]{-7, 7}) {
            box(level, o, -4, 1, z, -2, 3, z, Blocks.BOOKSHELF);
            bed(level, o.offset(3, 1, z), roof.bed, Direction.EAST);
        }
        box(level, o, -door * 5, 1, -1, -door * 5, 1, 1, Blocks.BRICKS);
        set(level, o.offset(-door * 5, 1, 0), Blocks.CAMPFIRE);
        for (int y = 3; y <= 6; y++) for (int z : new int[]{-3, 3}) set(level, o.offset(-door * 5, y, z), roof.banner);
        for (int z : new int[]{-4, 4}) chandelier(level, o.offset(0, 8, z), 1);
        join(level, o, 7, 9, 9);
    }

    static void stables(ServerLevel level, BlockPos o, int door) {
        box(level, o, -8, 1, -10, 8, 9, 10, Blocks.AIR);
        for (int x = -7; x <= 7; x++) for (int z = -9; z <= 9; z++) set(level, o.offset(x, 0, z), Blocks.COARSE_DIRT);
        for (int x : new int[]{-7, 0, 7}) for (int z = -9; z <= 9; z += 6) box(level, o, x, 1, z, x, 4, z, Blocks.SPRUCE_LOG);
        for (int z = -9; z <= 9; z += 6) for (int x = 1; x <= 6; x++) {
            set(level, o.offset(-door * x, 1, z), Blocks.SPRUCE_FENCE);
        }
        box(level, o, -door * 7, 1, -9, -door * 7, 2, 9, Blocks.SPRUCE_PLANKS);
        for (int z = -6; z <= 6; z += 6) {
            box(level, o, -door * 6, 1, z - 2, -door * 6, 1, z - 1, Blocks.HAY_BLOCK);
            set(level, o.offset(-door * 6, 1, z + 2), Blocks.WATER_CAULDRON);
            Horse horse = EntityType.HORSE.create(level);
            if (horse == null) continue;
            horse.moveTo(o.getX() - door * 3 + 0.5, o.getY() + 1, o.getZ() + z + 0.5, door > 0 ? -90 : 90, 0);
            horse.setTamed(true);
            horse.setPersistenceRequired();
            horse.restrictTo(o.offset(-door * 3, 1, z), 2);
            level.addFreshEntity(horse);
        }
        gable(level, o, 7, 9, 5, ROOFS[4], Blocks.SPRUCE_PLANKS);
        join(level, o, 8, 4, 10);
    }

    static void farm(ServerLevel level, BlockPos o) {
        box(level, o, -8, 1, -8, 8, 3, 8, Blocks.AIR);
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
            boolean edge = Math.abs(x) == 8 || Math.abs(z) == 8;
            if (edge) {
                set(level, o.offset(x, 0, z), Blocks.OAK_LOG);
                if (Math.abs(x) > 1) set(level, o.offset(x, 1, z), Blocks.OAK_FENCE);
            } else if (x % 4 == 0) {
                set(level, o.offset(x, 0, z), Blocks.WATER);
            } else {
                put(level, o.offset(x, 0, z), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
                CropBlock crop = (CropBlock) (x < -4 ? Blocks.WHEAT : x < 0 ? Blocks.CARROTS : x < 4 ? Blocks.POTATOES : Blocks.WHEAT);
                put(level, o.offset(x, 1, z), crop.getStateForAge(crop.getMaxAge()));
            }
        }
        for (int[] at : new int[][]{{-8, -8}, {8, -8}, {-8, 8}, {8, 8}}) set(level, o.offset(at[0], 2, at[1]), Blocks.LANTERN);
        join(level, o, 8, 1, 8);
    }

    static void windmill(ServerLevel level, BlockPos o) {
        for (int y = 1; y <= 14; y++) {
            int r = y < 6 ? 4 : 3;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                boolean edge = Math.abs(x) == r || Math.abs(z) == r, corner = Math.abs(x) == r && Math.abs(z) == r;
                set(level, o.offset(x, y, z), corner || !edge ? Blocks.AIR : y < 6 ? Blocks.STONE_BRICKS : Blocks.STRIPPED_SPRUCE_WOOD);
            }
        }
        gable(level, o, 3, 3, 15, ROOFS[1], Blocks.STRIPPED_SPRUCE_WOOD);
        door(level, o.offset(0, 1, 4), Blocks.SPRUCE_DOOR, Direction.NORTH, false);
        for (int i = -6; i <= 6; i++) {
            set(level, o.offset(i, 11 + i, 5), Blocks.SPRUCE_PLANKS);
            set(level, o.offset(i, 11 - i, 5), Blocks.SPRUCE_PLANKS);
            if (Math.abs(i) > 1) {
                set(level, o.offset(i, 11 + i - (i > 0 ? 1 : -1), 5), Blocks.WHITE_WOOL);
                set(level, o.offset(i, 11 - i + (i > 0 ? 1 : -1), 5), Blocks.WHITE_WOOL);
            }
        }
        set(level, o.offset(0, 11, 4), Blocks.SPRUCE_LOG);
        box(level, o, -2, 1, -2, -1, 2, -2, Blocks.HAY_BLOCK);
        set(level, o.offset(2, 1, -2), Blocks.BARREL);
        hanging(level, o.offset(0, 5, 0));
    }

    /** Убранство замка: ковёр, люстры, пиршественный стол, библиотека, знамёна, двери. c - центр пола. */
    static void throneHall(ServerLevel level, BlockPos c) {
        for (int z = -7; z <= 12; z++) for (int x = -2; x <= 2; x++) set(level, c.offset(x, 1, z), Blocks.RED_CARPET);
        for (int x : new int[]{-12, 12}) for (int z = -5; z <= 7; z++) {
            table(level, c.offset(x, 1, z));
            stair(level, c.offset(x - 1, 1, z), Blocks.DARK_OAK_STAIRS, Direction.WEST);
            stair(level, c.offset(x + 1, 1, z), Blocks.DARK_OAK_STAIRS, Direction.EAST);
            if (z % 4 == 0) set(level, c.offset(x, 2, z), Blocks.LANTERN);
        }
        for (int x : new int[]{-15, 15}) for (int z = -10; z <= 10; z++) {
            if (z % 5 == 0) for (int y = 4; y <= 10; y++) set(level, c.offset(x, y, z), y % 6 == 4 ? Blocks.YELLOW_WOOL : Blocks.RED_WOOL);
            else box(level, c, x, 1, z, x, 2, z, Blocks.BOOKSHELF);
        }
        for (int x : new int[]{-5, 5}) for (int z : new int[]{-5, 3, 9}) chandelier(level, c.offset(x, 13, z), 4);
        for (int x = -2; x <= 2; x++) box(level, c, x, 3, 13, x, 5, 13, Blocks.STRIPPED_DARK_OAK_LOG);
        for (int x = -2; x <= 2; x++) door(level, c.offset(x, 1, 13), Blocks.DARK_OAK_DOOR, Direction.NORTH, x % 2 == 0);
        for (int z = -8; z <= 8; z += 4) {
            Royal.place(level, c.offset(-15, 3, z + 1), Royal.weapons[Math.floorMod(z, 5)], Direction.EAST);
            Royal.place(level, c.offset(15, 3, z + 1), Royal.weapons[Math.floorMod(z + 2, 5)], Direction.WEST);
        }
        join(level, c, 15, 12, 13);
    }
}
