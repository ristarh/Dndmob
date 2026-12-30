package ru.dnd;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Random;

/** Столица: стена, 4 дома, темница, тронный зал. Поселение: 2 дома и темница. */
class Cities {
    static BlockPos plaza(State.City c) { return new BlockPos(c.x, c.y + 1, c.z); }

    static BlockPos jail(State.City c) { return new BlockPos(c.x, c.y + 1, c.z - c.jailZ); }

    static int radius(boolean capital) { return capital ? 17 : 12; }

    static int jailDistance(boolean capital) { return capital ? 13 : 8; }

    private record Theme(Block wall, Block floor, Block roof, Block pillar, Block lamp) {}

    private static Theme theme(String id) {
        return switch (id) {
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
        boolean under = race.place.equals("under");
        int r = radius(capital);
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                boolean edge = Math.abs(x) == r || Math.abs(z) == r;
                set(level, o.offset(x, -1, z), Blocks.STONE);
                set(level, o.offset(x, 0, z), t.floor);
                for (int y = 1; y <= 11; y++) set(level, o.offset(x, y, z), edge && under ? t.wall : Blocks.AIR);
                if (under) set(level, o.offset(x, 12, z), Blocks.DEEPSLATE);
                // в небесном городе вход закрыт, чтобы никто не упал
                boolean gate = z == r && Math.abs(x) <= 2 && !race.place.equals("sky");
                if (edge && !gate) for (int y = 1; y <= 3; y++) set(level, o.offset(x, y, z), t.wall);
            }
        }
        for (int x : new int[]{-r + 4, r - 4}) for (int z : new int[]{-r + 4, r - 4}) set(level, o.offset(x, 0, z), t.lamp);

        if (capital) {
            for (int x : new int[]{-10, 10}) for (int z : new int[]{-8, 8}) house(level, o.offset(x, 0, z), x > 0 ? -3 : 3, t);
            throne(level, o.offset(-13, 0, 0), t);
        } else {
            house(level, o.offset(-8, 0, 0), 3, t);
            house(level, o.offset(8, 0, 0), -3, t);
        }
        if (capital) {   // замок: угловые башни с зубцами
            for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) tower(level, o.offset(sx * (r - 1), 0, sz * (r - 1)), t);
        }
        jailCell(level, o.offset(0, 0, -jailDistance(capital)), capital ? 3 : 2, t);
        for (int y = 1; y <= 4; y++) set(level, o.offset(0, y, -3), t.pillar);
        set(level, o.offset(0, 5, -3), t.lamp);
    }

    private static void tower(ServerLevel level, BlockPos c, Theme t) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            for (int y = 1; y <= 8; y++) set(level, c.offset(x, y, z), x != 0 && z != 0 ? t.pillar : t.wall);
            set(level, c.offset(x, 9, z), t.floor);
            if ((x + z) % 2 == 0) set(level, c.offset(x, 10, z), x == 0 && z == 0 ? t.lamp : t.wall);
        }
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

    /** Трон правителя на помосте у западной стены. */
    private static void throne(ServerLevel level, BlockPos c, Theme t) {
        for (int x = -2; x <= 2; x++) for (int z = -3; z <= 3; z++) {
            set(level, c.offset(x, 1, z), t.wall);
            set(level, c.offset(x, 7, z), t.roof);
        }
        for (int x : new int[]{-2, 2}) for (int z : new int[]{-3, 3})
            for (int y = 2; y <= 6; y++) set(level, c.offset(x, y, z), t.pillar);
        for (int y = 2; y <= 4; y++) set(level, c.offset(-2, y, 0), Blocks.GOLD_BLOCK);
        set(level, c.offset(-2, 2, -1), t.pillar);
        set(level, c.offset(-2, 2, 1), t.pillar);
        set(level, c.offset(0, 7, 0), t.lamp);
        for (int z = -1; z <= 1; z++) set(level, c.offset(3, 1, z), Blocks.RED_WOOL);
    }

    private static void house(ServerLevel level, BlockPos o, int doorX, Theme t) {
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                boolean corner = Math.abs(x) == 3 && Math.abs(z) == 3;
                boolean edge = Math.abs(x) == 3 || Math.abs(z) == 3;
                for (int y = 1; y <= 4; y++) {
                    if (!edge) continue;
                    Block b = corner ? t.pillar : (y == 2 && (x == 0 || z == 0)) ? Blocks.GLASS : t.wall;
                    if (x == doorX && Math.abs(z) <= 1 && y <= 3) b = Blocks.AIR;
                    set(level, o.offset(x, y, z), b);
                }
                set(level, o.offset(x, 5, z), t.roof);
                if (Math.abs(x) <= 2 && Math.abs(z) <= 2) set(level, o.offset(x, 6, z), t.roof);
            }
        }
        set(level, o.offset(0, 5, 0), t.lamp);
    }

    private static void set(ServerLevel level, BlockPos pos, Block block) {
        BlockState state = block.defaultBlockState();
        if (block == Blocks.IRON_BARS) state = Block.updateFromNeighbourShapes(state, level, pos);
        if (block == Blocks.FLOWERING_AZALEA_LEAVES) state = state.setValue(LeavesBlock.PERSISTENT, true);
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

        // жители: столица - все шесть обликов, поселение - четыре
        int citizens = capital ? 6 : 4;
        int[] looks = capital ? new int[]{0, 3, 1, 4, 2, 5} : new int[]{0, 3, 1 + random.nextInt(2), 4 + random.nextInt(2)};
        for (int i = 0; i < citizens; i++) {
            int look = looks[i];
            boolean female = look < 3;
            String persona = (female ? "Ты взрослая женщина. " : "Ты взрослый мужчина. ") + "Живёшь здесь: " + home
                    + ". Занятие: " + jobs[random.nextInt(jobs.length)] + ". Нрав: " + moods[random.nextInt(moods.length)]
                    + ". Личная тайна: " + secrets[random.nextInt(secrets.length)] + "."
                    + (look == 1 || look == 3 ? " На лице шрам, у него есть своя история." : "")
                    + (look == 5 ? " На одном глазу повязка." : "");
            String name = race.names.get((female ? look * 2 : (look - 3) * 2 + 1) % race.names.size());
            spawn(level, o.offset((i % 3) * 3 - 3, 1, 2 + (i / 3) * 3), id, race, look, name, persona, 14);
        }
        for (int i = 0; i < (capital ? 3 : 1); i++) {
            spawn(level, o.offset(i * 3 - 3, 1, capital ? 11 : 9), id, race, 6, "Стражник " + race.names.get(i * 2 + 1),
                    "Ты взрослый мужчина, стражник: " + home + ". Строгий и верный долгу.", 16);
        }
        if (capital) {
            spawn(level, o.offset(-12, 2, 0), id, race, 7, race.ruler,
                    "Ты правитель своего народа (" + race.ruler + "), сидишь на троне: " + race.city
                            + ". Поселение " + race.village + " тоже под твоей властью. Держишься властно, можешь давать важные поручения.", 2);
        } else {
            spawn(level, o.offset(0, 1, -2), id, race, 5, "Староста " + race.names.get(5),
                    "Ты взрослый мужчина, староста поселения " + race.village + ". Подчиняешься правителю: " + race.ruler
                            + ". Знаешь все местные дела и даёшь поручения.", 4);
        }
    }

    private static void spawn(ServerLevel level, BlockPos pos, String id, Config.Race race, int look,
                              String name, String persona, int roam) {
        DndNpc npc = DndMod.NPC.create(level);
        if (npc == null) return;
        npc.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        double height = race.height * (0.96 + level.random.nextDouble() * 0.08);
        npc.setup(id, look, name, persona, height);
        npc.restrictTo(pos, roam);
        if (look != 6 && look != 7 && level.random.nextInt(7) == 0) npc.makeHollow();
        level.addFreshEntity(npc);
    }
}
