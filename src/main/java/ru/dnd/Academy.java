package ru.dnd;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import static ru.dnd.Build.*;

/** Академия Астерии: факультеты всех классов, культы, библиотека и зал призыва. */
class Academy {
    private static final int LESSON_PRICE = 25, SPELL_PRICE = 15;

    enum Cult {
        ABYSS("Культ Бездны", Blocks.CRYING_OBSIDIAN, Blocks.PURPLE_WOOL, "darkelf", Spell.SHADOW, Spell.BLOOD),
        LIGHT("Орден Света", Blocks.QUARTZ_BRICKS, Blocks.YELLOW_WOOL, "angel", Spell.LIGHT, Spell.HEAL),
        DRUID("Круг Друидов", Blocks.MOSSY_STONE_BRICKS, Blocks.GREEN_WOOL, "elf", Spell.EARTH, Spell.POISON),
        DRAGON("Культ Дракона", Blocks.RED_NETHER_BRICKS, Blocks.RED_WOOL, "dragon", Spell.FIRE, Spell.METEOR);

        final String title, race;
        final Block wall, banner;
        final Spell first, second;

        Cult(String title, Block wall, Block banner, String race, Spell first, Spell second) {
            this.title = title; this.wall = wall; this.banner = banner; this.race = race;
            this.first = first; this.second = second;
        }
    }

    private static DndMod mod() { return DndMod.instance; }

    private static void say(ServerPlayer p, String text, ChatFormatting color) {
        p.sendSystemMessage(Component.literal(text).withStyle(color));
    }

    static void button(ServerPlayer p, String label, String command) {
        p.sendSystemMessage(Component.literal(label).withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))));
    }

    static void buttons(ServerPlayer p, DndNpc npc) {
        if (npc.role.startsWith("teacher:")) button(p, "[Учить заклинание: " + SPELL_PRICE + " серебра]", "/dnd learn");
        if (npc.role.startsWith("dept:")) {
            button(p, "[Поступить на факультет]", "/dnd enroll");
            button(p, "[Урок: " + LESSON_PRICE + " серебра]", "/dnd lesson");
        }
        if (npc.role.startsWith("cult:")) button(p, "[Вступить в культ]", "/dnd cult");
    }

    static String context(DndNpc npc) {
        if (npc.role.startsWith("teacher:")) {
            return "Ты преподаватель магии в академии, учишь заклинанию «" + Spell.valueOf(npc.role.substring(8)).title + "». Не торгуешь.\n";
        }
        if (npc.role.startsWith("dept:")) {
            return "Ты декан факультета академии: " + Rpg.Hero.valueOf(npc.role.substring(5)).title + ". Даёшь уроки. Не торгуешь.\n";
        }
        if (npc.role.startsWith("cult:")) {
            return "Ты глава культа при академии: " + Cult.valueOf(npc.role.substring(5)).title + ". Говоришь загадочно, зовёшь вступить. Не торгуешь.\n";
        }
        if (npc.role.equals("student")) return "Ты ученик академии, говоришь про учёбу, экзамены и однокурсников.\n";
        return "";
    }

    private static int learn(ServerPlayer p) {
        DndNpc npc = mod().talkingTo(p);
        if (npc == null || !npc.role.startsWith("teacher:")) {
            say(p, "Поговорите с магистром в академии.", ChatFormatting.YELLOW);
            return 0;
        }
        Spell spell = Spell.valueOf(npc.role.substring(8));
        String key = p.getStringUUID() + "|" + spell.name();
        if (mod().state.learned.contains(key)) {
            say(p, "Вы уже знаете заклинание «" + spell.title + "».", ChatFormatting.YELLOW);
            return 0;
        }
        if (!Rpg.take(p, SPELL_PRICE)) return 0;
        npc.cast(spell);
        mod().state.learned.add(key);
        p.getInventory().placeItemBackInInventory(Magic.staff(spell));
        mod().state.save(p.server);
        say(p, "Вы изучили «" + spell.title + "» и получили посох. Правый клик, чтобы колдовать.", ChatFormatting.LIGHT_PURPLE);
        return 1;
    }

    private static int enroll(ServerPlayer p) {
        DndNpc npc = mod().talkingTo(p);
        if (npc == null || !npc.role.startsWith("dept:")) {
            say(p, "Поговорите с деканом факультета.", ChatFormatting.YELLOW);
            return 0;
        }
        return Rpg.choose(p, npc.role.substring(5));
    }

    /** Один урок в игровой день; на 2 и 4 уроке дают книгу заклинания факультета. */
    private static int lesson(ServerPlayer p) {
        DndNpc npc = mod().talkingTo(p);
        String id = p.getStringUUID();
        if (npc == null || !npc.role.startsWith("dept:") || !npc.role.substring(5).equals(mod().state.classes.get(id))) {
            say(p, "Урок даёт декан только своему факультету. Сначала поступите.", ChatFormatting.YELLOW);
            return 0;
        }
        int done = mod().state.lessons.getOrDefault(id, 0);
        long day = p.serverLevel().getGameTime() / 24000;
        if (done >= 10) {
            say(p, "Вы прошли весь курс.", ChatFormatting.YELLOW);
            return 0;
        }
        if (!p.isCreative() && mod().state.lessonDay.getOrDefault(id, -1L) == day) {
            say(p, "Следующий урок завтра.", ChatFormatting.YELLOW);
            return 0;
        }
        if (!Rpg.take(p, LESSON_PRICE)) return 0;
        mod().state.lessons.put(id, ++done);
        mod().state.lessonDay.put(id, day);
        Rpg.apply(p);
        p.giveExperienceLevels(2);
        say(p, "Урок " + done + " из 10 пройден. Здоровье и сила растут.", ChatFormatting.GREEN);
        if (done % 2 == 0) {
            Spell[] spells = Spell.values();
            Spell gift = spells[(Rpg.Hero.valueOf(npc.role.substring(5)).ordinal() * 2 + done / 2) % spells.length];
            p.getInventory().placeItemBackInInventory(Magic.book(gift));
            say(p, "Декан дарит вам книгу: «" + gift.title + "».", ChatFormatting.LIGHT_PURPLE);
        }
        mod().state.save(p.server);
        return 1;
    }

    private static int cult(ServerPlayer p) {
        DndNpc npc = mod().talkingTo(p);
        if (npc == null || !npc.role.startsWith("cult:")) {
            say(p, "Поговорите с главой культа.", ChatFormatting.YELLOW);
            return 0;
        }
        Cult cult = Cult.valueOf(npc.role.substring(5));
        String id = p.getStringUUID();
        if (mod().state.cults.containsKey(id)) {
            say(p, "Вы уже в культе: " + Cult.valueOf(mod().state.cults.get(id)).title + ". Дважды клятву не дают.", ChatFormatting.RED);
            return 0;
        }
        mod().state.cults.put(id, cult.name());
        npc.cast(cult.first);
        p.getInventory().placeItemBackInInventory(Magic.book(cult.first));
        p.getInventory().placeItemBackInInventory(Magic.book(cult.second));
        mod().state.save(p.server);
        say(p, "Вы приняты: " + cult.title + ". Вот ваши книги.", ChatFormatting.DARK_PURPLE);
        return 1;
    }

    // ---------- постройка ----------
    static final int RADIUS = 40;

    private static void hall(ServerLevel level, BlockPos c, Block wall, Block banner) {
        box(level, c, -5, 0, -5, 5, 0, 5, Blocks.POLISHED_ANDESITE);
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            boolean edge = Math.abs(x) == 5 || Math.abs(z) == 5;
            if (edge && !(z == 5 && Math.abs(x) <= 2)) {
                for (int y = 1; y <= 4; y++) set(level, c.offset(x, y, z), y >= 2 && y <= 3 && (x + z) % 3 == 0 ? Blocks.GLASS : wall);
            }
        }
        for (int i = 0; i <= 5; i++) box(level, c, -5 + i, 5 + i / 2, -5 + i, 5 - i, 5 + i / 2, 5 - i, wall);
        for (int x : new int[]{-3, 3}) {
            box(level, c, x, 1, -4, x, 4, -4, banner);
            set(level, c.offset(x, 1, 3), Blocks.SEA_LANTERN);
        }
    }

    static int build(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        if (level.dimension() != Level.OVERWORLD || mod().state.cities.containsKey("academy")) {
            source.sendSuccess(() -> Component.literal("Академия уже есть (/dnd tp academy) или это не обычный мир."), false);
            return 0;
        }
        BlockPos o = BlockPos.containing(source.getPosition()).offset(0, -1, RADIUS + 5);
        if (tooClose(o, RADIUS)) {
            source.sendSuccess(() -> Component.literal("Слишком близко к другой постройке."), false);
            return 0;
        }
        int r = RADIUS;
        ground(level, o, r, Blocks.SMOOTH_STONE, 20);
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            if (Math.abs(x) <= 3 || Math.abs(z) <= 3) set(level, o.offset(x, 0, z), Blocks.SMOOTH_QUARTZ);
            boolean edge = Math.abs(x) == r || Math.abs(z) == r;
            if (edge && !(Math.abs(x) <= 3)) {
                for (int y = 1; y <= 5; y++) set(level, o.offset(x, y, z), y >= 2 && y <= 4 && (x + z) % 5 == 0 ? Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.STONE_BRICKS);
            }
        }
        for (int sx : new int[]{-r, r}) for (int sz : new int[]{-r, r}) tower(level, o.offset(sx, 0, sz), 3, 14, Blocks.STONE_BRICKS, Blocks.DEEPSLATE_TILES);

        var races = mod().config.races;
        // факультеты всех классов: два ряда по бокам от центральной аллеи
        Rpg.Hero[] heroes = Rpg.Hero.values();
        int[][] halls = {{-30, -16}, {-30, 2}, {-30, 20}, {30, -16}, {30, 2}, {30, 20}, {-14, 20}};
        Block[] banners = {Blocks.RED_WOOL, Blocks.BLUE_WOOL, Blocks.GREEN_WOOL, Blocks.BLACK_WOOL, Blocks.WHITE_WOOL, Blocks.YELLOW_WOOL, Blocks.PURPLE_WOOL};
        String[] deans = {"wolf", "highelf", "elf", "darkelf", "angel", "human", "vampire"};
        for (int i = 0; i < heroes.length; i++) {
            BlockPos c = o.offset(halls[i][0], 0, halls[i][1]);
            hall(level, c, Blocks.STONE_BRICKS, banners[i]);
            person(level, c.offset(0, 1, -2), deans[i], i % 2 == 0 ? 5 : 2, "Декан " + races.get(deans[i]).names.get(i % 2),
                    "dept:" + heroes[i].name(), 2);
            for (int s = 0; s < 3; s++) {
                String race = deans[(i + s + 1) % deans.length];
                person(level, c.offset(-2 + s * 2, 1, 2), race, new int[]{1, 4, 0}[s], "Ученик " + races.get(race).names.get(s + 2), "student", 3);
            }
        }
        // культы: ряд у северной стены
        Cult[] cults = Cult.values();
        for (int i = 0; i < cults.length; i++) {
            BlockPos c = o.offset(-30 + i * 20, 0, -32);
            hall(level, c, cults[i].wall, cults[i].banner);
            set(level, c.offset(0, 1, -3), Blocks.ENCHANTING_TABLE);
            person(level, c.offset(0, 1, -2), cults[i].race, i % 2 == 0 ? 5 : 2,
                    "Глава культа " + races.get(cults[i].race).names.get(i), "cult:" + cults[i].name(), 2);
        }
        // библиотека с магистрами заклинаний
        for (int x = -16; x <= 16; x++) {
            if (Math.abs(x) <= 3) continue;
            box(level, o, x, 1, -20, x, x % 4 == 0 ? 5 : 3, -20, Blocks.BOOKSHELF);
        }
        Spell[] spells = Spell.values();
        for (int i = 0; i < spells.length; i++) {
            String race = deans[i % deans.length];
            int x = i < 6 ? -18 + i * 3 : 4 + (i - 6) * 3;
            person(level, o.offset(x, 1, -17), race, i % 2 == 0 ? 2 : 5, "Магистр " + races.get(race).names.get((i + 3) % 6),
                    "teacher:" + spells[i].name(), 1);
        }
        BlockPos chestAt = o.offset(4, 1, -19);
        set(level, chestAt, Blocks.CHEST);
        if (level.getBlockEntity(chestAt) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
            for (int i = 0; i < 3; i++) chest.setItem(11 + i * 2, Magic.book(spells[level.getRandom().nextInt(spells.length)]));
        }
        // зал призыва в центре
        for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d <= 7.2) set(level, o.offset(x, 0, z), d > 6 ? Blocks.CRYING_OBSIDIAN : d > 3 && d < 4 ? Blocks.AMETHYST_BLOCK : Blocks.POLISHED_BLACKSTONE);
        }
        for (int[] at : new int[][]{{-6, -6}, {6, -6}, {-6, 6}, {6, 6}}) {
            box(level, o, at[0], 1, at[1], at[0], 5, at[1], Blocks.QUARTZ_PILLAR);
            set(level, o.offset(at[0], 6, at[1]), Blocks.SEA_LANTERN);
        }
        set(level, o.offset(0, 1, -3), Familiars.circle);
        State.City c = new State.City();
        c.x = o.getX(); c.y = o.getY(); c.z = o.getZ(); c.jailZ = 10; c.r = r;
        mod().state.cities.put("academy", c);
        mod().state.save(source.getServer());
        source.sendSuccess(() -> Component.literal("Академия Астерии построена."), false);
        return 1;
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("dnd")
                        .then(Commands.literal("academy").requires(s -> s.hasPermission(2)).executes(c -> build(c.getSource())))
                        .then(Commands.literal("learn").executes(c -> learn(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("enroll").executes(c -> enroll(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("lesson").executes(c -> lesson(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("cult").executes(c -> cult(c.getSource().getPlayerOrException())))));
    }
}
