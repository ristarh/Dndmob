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
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.*;

import static ru.dnd.Build.set;

/** Академия, свадьбы, экономика и дипломатия. */
class World {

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
        Integer royal = Kingdoms.relation(a, b);
        if (royal != null) return royal;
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
        double kingdom = Kingdoms.priceFactor(p, race);
        double friend = kingdom >= 0 ? kingdom : 1 - reputation(p, race) * 0.003;
        return Math.max(1, (int) Math.round(base * demand * friend));
    }

    static String context(ServerPlayer p, DndNpc npc) {
        StringBuilder s = new StringBuilder("Репутация игрока у твоего народа: ").append(reputation(p, npc.race()))
                .append(" (от -100 до 100).\n");
        if (!npc.spouse.isEmpty()) s.append("Ты состоишь в браке, супруг: ").append(npc.spouse).append(".\n");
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
}
