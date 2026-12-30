package ru.dnd;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.*;

/** Академия, свадьбы, экономика и дипломатия. */
class World {
    private static final int LESSON_PRICE = 15;
    private static final String[] ACADEMY_RACES = {"highelf", "snowelf", "human", "elf", "darkelf", "dwarf", "angel", "fairy", "vampire"};

    private static class Wedding {
        DndNpc bride, groom;
        ServerLevel level;
        BlockPos altar;
        List<DndNpc> guests;
        int seconds;
    }

    private static Wedding wedding;

    private static DndMod mod() { return DndMod.instance; }

    private interface PlayerAction { int run(ServerPlayer player); }

    private static int as(CommandContext<CommandSourceStack> ctx, PlayerAction action) throws CommandSyntaxException {
        return action.run(ctx.getSource().getPlayerOrException());
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("dnd")
                        .then(Commands.literal("academy").requires(s -> s.hasPermission(2)).executes(c -> academy(c.getSource())))
                        .then(Commands.literal("learn").executes(c -> as(c, World::learn)))
                        .then(Commands.literal("wedding").executes(c -> as(c, World::wedding)))
                        .then(Commands.literal("sell").executes(c -> as(c, World::sell)))
                        .then(Commands.literal("gift").executes(c -> as(c, World::gift)))
                        .then(Commands.literal("relations").executes(c -> as(c, World::relations)))));
    }

    private static void say(ServerPlayer p, String text, ChatFormatting color) {
        p.sendSystemMessage(Component.literal(text).withStyle(color));
    }

    // ---------- дипломатия и экономика ----------
    private static String pair(String a, String b) {
        return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
    }

    static int relation(String a, String b) {
        if (a.equals(b)) return 100;
        Integer known = mod().state.relations.get(pair(a, b));
        if (known != null) return known;
        // стартовые отношения
        return switch (pair(a, b)) {
            case "darkelf|elf" -> -70;
            case "angel|demon" -> -90;
            case "vampire|wolf" -> -60;
            case "dwarf|human" -> 50;
            case "elf|highelf", "elf|fairy" -> 60;
            case "elf|orc" -> -50;
            default -> 0;
        };
    }

    static int reputation(ServerPlayer p, String race) {
        return mod().state.reputation.getOrDefault(p.getStringUUID() + "|" + race, 0);
    }

    static void addReputation(ServerPlayer p, String race, int delta) {
        int value = Math.max(-100, Math.min(100, reputation(p, race) + delta));
        mod().state.reputation.put(p.getStringUUID() + "|" + race, value);
    }

    /** Цена растёт от спроса и падает от хорошей репутации. */
    static int price(ServerPlayer p, String race, String item, int base) {
        double demand = 1 + 0.1 * Math.min(10, mod().state.demand.getOrDefault(race + "|" + item, 0));
        double friend = 1 - reputation(p, race) * 0.003;
        return Math.max(1, (int) Math.round(base * demand * friend));
    }

    static String context(ServerPlayer p, DndNpc npc) {
        StringBuilder s = new StringBuilder("Репутация игрока у твоего народа: ").append(reputation(p, npc.race()))
                .append(" (от -100 до 100).\n");
        if (!npc.spouse.isEmpty()) s.append("Ты состоишь в браке, супруг: ").append(npc.spouse).append(".\n");
        if (npc.role.startsWith("teacher:")) {
            s.append("Ты преподаватель магии в академии, учишь заклинанию «")
                    .append(Spell.valueOf(npc.role.substring(8)).title).append("». Не торгуешь.\n");
        } else if (npc.role.equals("student")) {
            s.append("Ты ученик академии магии, говоришь про учёбу, экзамены и однокурсников.\n");
        }
        return s.toString();
    }

    private static int sell(ServerPlayer p) {
        DndNpc npc = mod().talkingTo(p);
        if (npc == null) {
            say(p, "Сначала поговорите с покупателем.", ChatFormatting.YELLOW);
            return 0;
        }
        ItemStack hand = p.getMainHandItem();
        int lot, pay;
        if (hand.is(Items.DIAMOND)) { lot = 1; pay = 6; }
        else if (hand.is(Items.GOLD_INGOT)) { lot = 2; pay = 2; }
        else if (hand.is(Items.IRON_INGOT)) { lot = 3; pay = 1; }
        else if (hand.is(Items.LEATHER)) { lot = 4; pay = 1; }
        else if (hand.is(Items.WHEAT) || hand.is(Items.OAK_LOG)) { lot = 12; pay = 1; }
        else {
            say(p, "Покупают: алмазы, золото, железо, кожу, пшеницу, дубовые брёвна.", ChatFormatting.YELLOW);
            return 0;
        }
        if (hand.getCount() < lot) {
            say(p, "Нужно хотя бы " + lot + " шт.", ChatFormatting.YELLOW);
            return 0;
        }
        hand.shrink(lot);
        Rpg.give(p, pay);
        say(p, "Продано. Получено серебра: " + pay, ChatFormatting.GREEN);
        return 1;
    }

    private static int gift(ServerPlayer p) {
        DndNpc npc = mod().talkingTo(p);
        if (npc == null || Rpg.money(p) < 5) {
            say(p, "Нужен разговор и 5 серебра.", ChatFormatting.YELLOW);
            return 0;
        }
        Rpg.take(p, 5);
        addReputation(p, npc.race(), 5);
        say(p, "Дар принят. Репутация: " + reputation(p, npc.race()), ChatFormatting.GREEN);
        return 1;
    }

    private static int relations(ServerPlayer p) {
        var races = mod().config.races;
        say(p, "Ваша репутация:", ChatFormatting.GOLD);
        races.forEach((id, r) -> {
            if (reputation(p, id) != 0) say(p, "  " + r.title + ": " + reputation(p, id), ChatFormatting.WHITE);
        });
        say(p, "Союзы и вражда народов:", ChatFormatting.GOLD);
        List<String> ids = new ArrayList<>(races.keySet());
        for (int i = 0; i < ids.size(); i++) {
            for (int j = i + 1; j < ids.size(); j++) {
                int v = relation(ids.get(i), ids.get(j));
                if (Math.abs(v) >= 40) {
                    say(p, "  " + races.get(ids.get(i)).title + " и " + races.get(ids.get(j)).title + ": "
                            + (v > 0 ? "союз" : "вражда"), v > 0 ? ChatFormatting.GREEN : ChatFormatting.RED);
                }
            }
        }
        return 1;
    }

    /** Раз в игровой день: спрос спадает, отношения народов меняются. */
    private static void newDay(MinecraftServer server) {
        State state = mod().state;
        long day = server.overworld().getGameTime() / 24000;
        if (day <= state.day) return;
        state.day = day;
        state.demand.replaceAll((k, v) -> Math.max(0, v - 2));
        List<String> ids = new ArrayList<>(mod().config.races.keySet());
        Collections.shuffle(ids);
        String a = ids.get(0), b = ids.get(1);
        int delta = new Random().nextBoolean() ? 30 : -30;
        state.relations.put(pair(a, b), Math.max(-100, Math.min(100, relation(a, b) + delta)));
        String news = "Вести: " + mod().config.races.get(a).title + " и " + mod().config.races.get(b).title
                + (delta > 0 ? " заключили торговый договор." : " поссорились на переговорах.");
        server.getPlayerList().getPlayers().forEach(p -> say(p, news, ChatFormatting.AQUA));
        state.save(server);
    }

    // ---------- академия ----------
    private static void set(ServerLevel level, BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), 3);
    }

    private static DndNpc person(ServerLevel level, BlockPos pos, String race, int look, String name, String role) {
        DndNpc npc = DndMod.NPC.create(level);
        if (npc == null) return null;
        Config.Race r = mod().config.races.get(race);
        npc.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        npc.setup(race, look, name, look < 3 ? "Ты взрослая женщина." : "Ты взрослый мужчина.", r.height);
        npc.role = role;
        npc.restrictTo(pos, role.equals("student") ? 8 : 2);
        level.addFreshEntity(npc);
        return npc;
    }

    private static int academy(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        if (level.dimension() != Level.OVERWORLD || mod().state.cities.containsKey("academy")) {
            tell(source, "Академия уже есть (/dnd tp academy) или это не обычный мир.", ChatFormatting.YELLOW);
            return 0;
        }
        BlockPos o = BlockPos.containing(source.getPosition()).offset(0, -1, 26);
        for (State.City c : mod().state.cities.values()) {
            if (Math.abs(c.x - o.getX()) < 45 && Math.abs(c.z - o.getZ()) < 45 && Math.abs(c.y - o.getY()) < 16) {
                tell(source, "Слишком близко к городу.", ChatFormatting.YELLOW);
                return 0;
            }
        }
        for (int x = -24; x <= 24; x += 8) for (int z = -24; z <= 24; z += 8) level.getChunkAt(o.offset(x, 0, z));
        for (int x = -18; x <= 18; x++) {
            for (int z = -18; z <= 18; z++) {
                boolean edge = Math.abs(x) == 18 || Math.abs(z) == 18;
                set(level, o.offset(x, -1, z), Blocks.STONE);
                set(level, o.offset(x, 0, z), (x + z) % 2 == 0 ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_DIORITE);
                for (int y = 1; y <= 16; y++) set(level, o.offset(x, y, z), Blocks.AIR);
                if (edge && !(z == -18 && Math.abs(x) <= 2)) {
                    for (int y = 1; y <= 7; y++) {
                        boolean window = y >= 3 && y <= 5 && (x + z) % 4 == 0;
                        set(level, o.offset(x, y, z), window ? Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.STONE_BRICKS);
                    }
                }
            }
        }
        // башни по углам
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            for (int y = 1; y <= 12; y++) for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
                set(level, o.offset(sx * (18 - x), y, sz * (18 - z)), Blocks.DEEPSLATE_BRICKS);
            }
            set(level, o.offset(sx * 17, 13, sz * 17), Blocks.SEA_LANTERN);
            set(level, o.offset(sx * 17, 14, sz * 17), Blocks.AMETHYST_BLOCK);
        }
        // кристалл в центре и библиотека у северной стены
        for (int y = 1; y <= 3; y++) set(level, o.offset(0, y, 0), Blocks.QUARTZ_PILLAR);
        set(level, o.offset(0, 4, 0), Blocks.AMETHYST_BLOCK);
        set(level, o.offset(0, 5, 0), Blocks.SEA_LANTERN);
        for (int x = -14; x <= 14; x++) for (int y = 1; y <= 4; y++) set(level, o.offset(x, y, 17), Blocks.BOOKSHELF);

        var races = mod().config.races;
        Spell[] spells = Spell.values();
        for (int i = 0; i < spells.length; i++) {
            String race = ACADEMY_RACES[i];
            BlockPos at = o.offset(i < 3 ? -12 : 12, 1, -8 + (i % 3) * 9);
            set(level, at.offset(i < 3 ? 4 : -4, 0, 0), Blocks.TARGET);
            person(level, at, race, i % 2 == 0 ? 5 : 2, "Магистр " + races.get(race).names.get(i % 2), "teacher:" + spells[i].name());
        }
        for (int i = 0; i < 12; i++) {
            String race = ACADEMY_RACES[i % ACADEMY_RACES.length];
            person(level, o.offset(-6 + (i % 4) * 4, 1, -10 + (i / 4) * 4), race, new int[]{1, 4, 0, 5}[i % 4],
                    "Ученик " + races.get(race).names.get(i % 6), "student");
        }
        State.City c = new State.City();
        c.x = o.getX(); c.y = o.getY(); c.z = o.getZ(); c.jailZ = 10;
        mod().state.cities.put("academy", c);
        mod().state.save(source.getServer());
        tell(source, "Академия Астерии построена.", ChatFormatting.GREEN);
        return 1;
    }

    private static int learn(ServerPlayer p) {
        DndNpc npc = mod().talkingTo(p);
        if (npc == null || !npc.role.startsWith("teacher:")) {
            say(p, "Поговорите с учителем в академии.", ChatFormatting.YELLOW);
            return 0;
        }
        Spell spell = Spell.valueOf(npc.role.substring(8));
        String key = p.getStringUUID() + "|" + spell.name();
        if (mod().state.learned.contains(key)) {
            say(p, "Вы уже знаете заклинание «" + spell.title + "».", ChatFormatting.YELLOW);
            return 0;
        }
        if (!Rpg.take(p, LESSON_PRICE)) return 0;
        npc.cast(spell);
        mod().state.learned.add(key);
        Item staff = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("dndmod", spell.item));
        p.getInventory().placeItemBackInInventory(new ItemStack(staff));
        mod().state.save(p.server);
        say(p, "Вы изучили «" + spell.title + "» и получили посох. Правый клик, чтобы колдовать.", ChatFormatting.LIGHT_PURPLE);
        return 1;
    }

    // ---------- свадьбы ----------
    private static int wedding(ServerPlayer p) {
        if (wedding != null) {
            say(p, "Свадьба уже идёт.", ChatFormatting.YELLOW);
            return 0;
        }
        List<DndNpc> near = p.serverLevel().getEntitiesOfClass(DndNpc.class, p.getBoundingBox().inflate(40),
                n -> n.isAlive() && n.mood() == DndNpc.CALM && n.role.isEmpty());
        for (DndNpc bride : near) {
            if (bride.look() > 2 || !bride.spouse.isEmpty()) continue;
            for (DndNpc groom : near) {
                if (groom.look() < 3 || groom.look() > 5 || !groom.spouse.isEmpty()
                        || relation(bride.race(), groom.race()) < 40) continue;
                Wedding w = new Wedding();
                w.bride = bride;
                w.groom = groom;
                w.level = p.serverLevel();
                w.altar = p.blockPosition().relative(p.getDirection(), 4);
                for (int side : new int[]{-2, 2}) {
                    for (int y = 0; y < 3; y++) set(w.level, w.altar.offset(side, y, 0), Blocks.BIRCH_LOG);
                }
                for (int x = -2; x <= 2; x++) set(w.level, w.altar.offset(x, 3, 0), Blocks.FLOWERING_AZALEA);
                w.guests = near.stream().filter(n -> n != bride && n != groom && !n.isGuard()).limit(12).toList();
                wedding = w;
                say(p, "Объявлена свадьба: " + bride.getName().getString() + " и " + groom.getName().getString()
                        + "! Гости собираются.", ChatFormatting.LIGHT_PURPLE);
                return 1;
            }
        }
        say(p, "Рядом нет свободной пары.", ChatFormatting.YELLOW);
        return 0;
    }

    private static void walk(DndNpc npc, double x, double y, double z) {
        npc.clearRestriction();
        npc.getNavigation().moveTo(x, y, z, 0.9);
    }

    static void tick(MinecraftServer server) {
        newDay(server);
        // учителя показывают магию
        if (server.getTickCount() % 100 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                for (DndNpc t : p.serverLevel().getEntitiesOfClass(DndNpc.class, p.getBoundingBox().inflate(32),
                        n -> n.role.startsWith("teacher:") && n.mood() == DndNpc.CALM)) {
                    t.cast(Spell.valueOf(t.role.substring(8)));
                }
            }
        }
        Wedding w = wedding;
        if (w == null) return;
        if (!w.bride.isAlive() || !w.groom.isAlive()) {
            wedding = null;
            return;
        }
        w.seconds++;
        BlockPos a = w.altar;
        walk(w.bride, a.getX() - 0.4, a.getY(), a.getZ() + 0.5);
        walk(w.groom, a.getX() + 1.4, a.getY(), a.getZ() + 0.5);
        for (int i = 0; i < w.guests.size(); i++) {
            walk(w.guests.get(i), a.getX() + (i % 6) - 2.5, a.getY(), a.getZ() - 3 - (i / 6) * 2);
        }
        if (w.seconds < 30) return;
        w.bride.spouse = w.groom.getName().getString();
        w.groom.spouse = w.bride.getName().getString();
        w.level.sendParticles(ParticleTypes.HEART, a.getX() + 0.5, a.getY() + 2, a.getZ() + 0.5, 40, 1.5, 0.8, 1, 0);
        String couple = w.bride.getName().getString() + " и " + w.groom.getName().getString();
        List<ServerPlayer> watchers = w.level.players().stream().filter(p -> p.blockPosition().closerThan(a, 40)).toList();
        watchers.forEach(p -> say(p, couple + " теперь муж и жена! Гости ликуют.", ChatFormatting.LIGHT_PURPLE));
        Ai.ask(mod().config, "Ты пишешь свадебную сцену в аниме-фэнтези. Только по-русски, 4 короткие реплики: "
                + "клятва невесты, клятва жениха и два гостя.", List.of(new Ai.Msg("user", "Свадьба: " + couple)))
                .whenComplete((text, error) -> server.execute(() -> {
                    if (error == null) watchers.forEach(p -> say(p, text, ChatFormatting.WHITE));
                }));
        wedding = null;
    }

    private static void tell(CommandSourceStack source, String text, ChatFormatting color) {
        source.sendSuccess(() -> Component.literal(text).withStyle(color), false);
    }
}
