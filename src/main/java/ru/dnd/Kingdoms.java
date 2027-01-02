package ru.dnd;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static ru.dnd.Build.box;
import static ru.dnd.Build.set;

/** Шесть жадных королевств: жадность, налоги, торговля, дипломатия, участки и рейды. */
class Kingdoms {

    /** Деньги считаются в серебре: 1 золотая = 10 серебряных. */
    enum K {
        VALHEIM("valheim", "Вальхайм", "human", "Каменный трон", "Король Ольдрик", Items.IRON_INGOT, "железо", 10, 0.4,
                "Ты берёшь налог со всего, даже с воздуха. Любимая фраза: «Плати или уходи»."),
        SILVANIA("silvania", "Сильвания", "elf", "Лунный шпиль", "Королева Лиандра", Items.OAK_LOG, "древесина", 3, 0.4,
                "Ты продаёшь «эликсир молодости» за бешеные деньги и сладко его расхваливаешь."),
        KHARZUM("kharzum", "Кхарзум", "dwarf", "Подгорный зал", "Ярл Брок", Items.DIAMOND, "самоцветы", 200, 0.1,
                "Ты скупаешь за копейки и продаёшь вдесятеро дороже. Торгуешься до последнего: «Двадцать или иди к гоблинам»."),
        ASPHODEL("asphodel", "Асфодель", "demon", "Пламенный престол", "Демон-король Малфас", Items.BLAZE_POWDER, "огненные кристаллы", 20, 0.4,
                "Ты берёшь плату за защиту, даже если не просили: «Ты дышишь моим воздухом — плати»."),
        TENGU("tengu", "Тэнгу", "kitsune", "Небесная пагода", "Мастер-ёкай Хоу", Items.PAPER, "свитки", 10, 0.4,
                "Информация — товар, каждое слово платное. Знания выдаёшь по кусочку."),
        ATLANTIS("atlantis", "Атлантида", "atlantis", "Затонувший дворец", "Царица Нерида", Items.PRISMARINE_CRYSTALS, "жемчуг", 15, 0.4,
                "У тебя монополия на воду и порты: «Хочешь пить — плати».");

        final String id, title, race, capital, king;
        final Item item;
        final String resource, character;
        final int base;
        final double buyRatio;

        K(String id, String title, String race, String capital, String king, Item item, String resource, int base, double buyRatio, String character) {
            this.id = id; this.title = title; this.race = race; this.capital = capital; this.king = king;
            this.item = item; this.resource = resource; this.base = base; this.buyRatio = buyRatio; this.character = character;
        }
    }

    /** config/dndmod_kingdoms.json */
    static class Settings {
        int greed = 30;
        int raidIntervalDays = 7;
        int debtThresholdGold = 100;
        double blackMarketCatchChance = 0.3;
        Map<String, Integer> basePricesSilver = new LinkedHashMap<>();
        Map<String, Integer> relations = new LinkedHashMap<>();
    }

    static class Plot { String owner, kingdom; int x, z, r = 8; }

    /** Сохраняется вместе с миром. */
    static class Realm {
        Map<String, Integer> greed = new HashMap<>();
        Map<String, Integer> debt = new HashMap<>();        // "игрок|королевство" -> серебро
        Map<String, Integer> unpaid = new HashMap<>();
        Map<String, Integer> refused = new HashMap<>();
        Map<String, Long> visit = new HashMap<>();
        Map<String, Long> done = new HashMap<>();           // оплачено сегодня: "что|игрок|королевство" -> день
        Map<String, Long> raidAt = new HashMap<>();         // назначенный рейд
        Map<String, Long> lastRaid = new HashMap<>();
        Map<String, Integer> discount = new HashMap<>();    // выторгованная скидка, %
        Map<String, Integer> rounds = new HashMap<>();
        Set<String> feud = new HashSet<>();
        Set<String> kings = new HashSet<>();
        List<Plot> plots = new ArrayList<>();
        String war, blockade, marriage;                     // "a|b" или id
        long warStart, warEnd, nextWar, day;
        Set<String> warAnswered = new HashSet<>();
        Map<String, String> occupied = new HashMap<>();     // королевство -> "me:игрок" или королевство-захватчик
        Map<String, Integer> unrest = new HashMap<>();
        Map<String, Integer> taxLevel = new HashMap<>();
        Map<String, Integer> captives = new HashMap<>();
        Map<String, String> sabotage = new HashMap<>();
        Map<String, Integer> treasury = new HashMap<>();
        Map<String, Integer> discontent = new HashMap<>();  // "игрок|королевство"
        Set<String> vaults = new HashSet<>();
    }

    private static Settings settings;
    private static final Map<UUID, Demand> demands = new HashMap<>();
    private static final Map<UUID, Raid> raids = new HashMap<>();
    private static final Set<String> inside = new HashSet<>();
    private static final Random random = new Random();

    private record Demand(K kingdom, int amount, DndNpc npc, long deadline) {}
    private record Raid(K kingdom, List<DndNpc> squad) {}

    private static State state() { return DndMod.instance.state; }

    static Realm realm() {
        if (state().realm == null) state().realm = new Realm();
        return state().realm;
    }

    private static Settings settings() {
        if (settings != null) return settings;
        Path file = FMLPaths.CONFIGDIR.get().resolve("dndmod_kingdoms.json");
        try {
            if (Files.exists(file)) settings = new Gson().fromJson(Files.readString(file), Settings.class);
        } catch (IOException | RuntimeException e) {
            System.err.println("[dndmod] не прочитал dndmod_kingdoms.json: " + e);
        }
        if (settings == null) {
            settings = new Settings();
            for (K k : K.values()) settings.basePricesSilver.put(k.id, k.base);
            int[][] m = {{0, 0, 20, -40, -10, 0}, {0, 0, -10, -30, 15, -5}, {20, -10, 0, -20, -5, 10},
                    {-40, -30, -20, 0, -15, -25}, {-10, 15, -5, -15, 0, -10}, {0, -5, 10, -25, -10, 0}};
            for (int i = 0; i < 6; i++) for (int j = i + 1; j < 6; j++) settings.relations.put(pair(K.values()[i], K.values()[j]), m[i][j]);
            try {
                Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(settings));
            } catch (IOException e) {
                System.err.println("[dndmod] не записал dndmod_kingdoms.json: " + e);
            }
        }
        return settings;
    }

    // ---------- мелкие помощники ----------
    static K of(String id) {
        for (K k : K.values()) if (k.id.equals(id) || k.race.equals(id)) return k;
        return null;
    }

    private static K byRace(String race) {
        for (K k : K.values()) if (k.race.equals(race)) return k;
        return null;
    }

    static K of(DndNpc npc) {
        if (npc.role.startsWith("king:")) return of(npc.role.substring(5));
        if (npc.role.equals("atlantis")) return K.ATLANTIS;
        return byRace(npc.race());
    }

    private static String pair(K a, K b) { return a.ordinal() < b.ordinal() ? a.id + "|" + b.id : b.id + "|" + a.id; }

    static int relation(K a, K b) { return settings().relations.getOrDefault(pair(a, b), 0); }

    /** Отношения народов для остального мода; null - если это не два королевства. */
    static Integer relation(String raceA, String raceB) {
        K a = byRace(raceA), b = byRace(raceB);
        return a == null || b == null ? null : relation(a, b);
    }

    private static String key(ServerPlayer p, K k) { return p.getStringUUID() + "|" + k.id; }

    private static long day(ServerPlayer p) { return p.server.overworld().getGameTime() / 24000; }

    private static int greed(K k) { return realm().greed.getOrDefault(k.id, settings().greed); }

    private static void addGreed(K k, int delta) { realm().greed.put(k.id, Math.max(0, Math.min(100, greed(k) + delta))); }

    private static int tier(K k) { int g = greed(k); return g <= 25 ? 0 : g <= 50 ? 1 : g <= 75 ? 2 : 3; }

    private static int rep(ServerPlayer p, K k) { return World.reputation(p, k.race); }

    private static void rep(ServerPlayer p, K k, int delta) { World.addReputation(p, k.race, delta); }

    private static String rank(int rep) {
        return rep <= -51 ? "Враг народа" : rep < 0 ? "Нежелательный" : rep < 25 ? "Чужак" : rep < 50 ? "Друг"
                : rep < 75 ? "Доверенный" : "Свой";
    }

    private static double repFactor(int rep) {
        return rep <= -51 ? 3 : rep < 0 ? 1.5 : rep < 25 ? 1 : rep < 50 ? 0.9 : rep < 75 ? 0.75 : 0.6;
    }

    /** tax = base * (1 + greed/100) * (1 + штраф за репутацию); доверенным скидка, своим бесплатно. */
    private static int tax(ServerPlayer p, K k, double base) {
        int rep = rep(p, k);
        if (rep >= 75 || War.owns(p, k)) return 0;
        double value = base * (1 + greed(k) / 100.0) * (1 + Math.max(0, -rep) / 100.0);
        return (int) Math.round(rep >= 50 ? value / 2 : value);
    }

    /** Наценка на товары жителей: жадность и репутация. */
    static double priceFactor(ServerPlayer p, String race) {
        K k = byRace(race);
        if (k == null) return -1;
        double[] markup = {1, 1.1, 1.3, 1.6};
        return War.owns(p, k) ? 0.6 : markup[tier(k)] * repFactor(rep(p, k));
    }

    static void say(ServerPlayer p, String text, ChatFormatting color) {
        p.sendSystemMessage(Component.literal(text).withStyle(color));
    }

    static void button(ServerPlayer p, String label, String command) {
        p.sendSystemMessage(Component.literal(label).withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))));
    }

    static String money(int silver) {
        return (silver >= 10 ? silver / 10 + " зол. " : "") + (silver % 10 != 0 || silver < 10 ? silver % 10 + " сер." : "");
    }

    /** Взять налог; если денег нет, записать в долг. */
    private static void charge(ServerPlayer p, K k, int amount, String what) {
        if (amount <= 0) return;
        if (Rpg.money(p) >= amount && Rpg.take(p, amount)) {
            Vault.add(k, amount);
            say(p, k.title + ": " + what + " — " + money(amount), ChatFormatting.GOLD);
            return;
        }
        realm().debt.merge(key(p, k), amount, Integer::sum);
        int times = realm().unpaid.merge(key(p, k), 1, Integer::sum);
        rep(p, k, -5);
        say(p, k.title + ": " + what + " не оплачен. Долг " + money(realm().debt.get(key(p, k))), ChatFormatting.RED);
        if (times >= 3) {
            realm().unpaid.put(key(p, k), 0);
            realm().raidAt.put(key(p, k), day(p));
        }
    }

    private static boolean doneToday(ServerPlayer p, K k, String what) {
        return realm().done.getOrDefault(what + "|" + key(p, k), -1L) == day(p);
    }

    private static void markDone(ServerPlayer p, K k, String what) { realm().done.put(what + "|" + key(p, k), day(p)); }

    // ---------- связь с торговлей и разговорами мода ----------
    private static boolean tradeBlocked(ServerPlayer p, K k) {
        if (rep(p, k) <= -51) {
            say(p, k.title + ": с врагом народа не торгуют.", ChatFormatting.RED);
        } else if (realm().unpaid.getOrDefault(key(p, k), 0) >= 2) {
            say(p, k.title + ": сначала долг! /kingdom pay " + k.id + " <золото>", ChatFormatting.RED);
        } else if (tier(k) == 3 && !doneToday(p, k, "bribe")) {
            say(p, k.title + ": торговля закрыта... но всё можно решить.", ChatFormatting.RED);
            button(p, "[Дать взятку: " + money(bribe(k) * 2) + "]", "/kingdom bribe " + k.id);
        } else {
            return false;
        }
        return true;
    }

    private static int bribe(K k) { return (int) Math.round(50 * (1 + greed(k) / 100.0)); }

    static boolean mayBuy(ServerPlayer p, DndNpc npc) {
        K k = of(npc);
        return k == null || !tradeBlocked(p, k);
    }

    /** После сделки с жителем королевства. */
    static void sale(ServerPlayer p, DndNpc npc, int price) {
        K k = of(npc);
        if (k == null) return;
        double[] rate = {0, 0.05, 0.15, 0.25};
        if (rate[tier(k)] > 0) charge(p, k, tax(p, k, Math.max(1, price * rate[tier(k)])), "налог с продажи");
        addGreed(k, 5);
    }

    /** false - король пока не станет разговаривать. */
    static boolean audience(ServerPlayer p, DndNpc npc) {
        if (!npc.role.startsWith("king:")) return true;
        K k = of(npc);
        if (k == null) return true;
        if (rep(p, k) < 0) {
            say(p, npc.getName().getString() + ": Тебя во дворец не пускали!", ChatFormatting.RED);
            return false;
        }
        if (rep(p, k) < 75 && !doneToday(p, k, "audience")) {
            say(p, npc.getName().getString() + ": Аудиенция стоит денег.", ChatFormatting.YELLOW);
            button(p, "[Взятка за аудиенцию: " + money(bribe(k)) + "]", "/kingdom audience " + k.id);
            return false;
        }
        button(p, "[Купить " + k.resource + "]", "/kingdom trade " + k.id);
        button(p, "[Торговаться]", "/kingdom haggle " + k.id);
        button(p, "[Уйти]", "/dnd bye");
        return true;
    }

    // ---------- торговля ----------
    private static int price(ServerPlayer p, K k, boolean selling) {
        int base = settings().basePricesSilver.getOrDefault(k.id, k.base);
        if (selling) return Math.max(1, (int) Math.floor(base * k.buyRatio));
        double value = base * (1 + greed(k) / 50.0) * repFactor(rep(p, k));
        if (k.id.equals(realm().blockade)) value *= 1.5;
        if (realm().marriage != null && List.of(realm().marriage.split("\\|")).contains(k.id)) value *= 1.25;
        value *= 1 - realm().discount.getOrDefault(key(p, k), 0) / 100.0;
        return Math.max(1, (int) Math.ceil(value));
    }

    /** Торговать можно только в столице или рядом с жителем этого королевства. */
    private static boolean here(ServerPlayer p, K k) {
        State.City c = state().cities.get(k.race);
        if (c != null && Math.max(Math.abs(p.getX() - c.x), Math.abs(p.getZ() - c.z)) <= c.r + 16) return true;
        DndNpc npc = DndMod.instance.talkingTo(p);
        if (npc != null && of(npc) == k && npc.distanceToSqr(p) < 100) return true;
        say(p, "Нужно быть в столице (" + k.capital + ") или говорить с жителем королевства.", ChatFormatting.YELLOW);
        return false;
    }

    private static int trade(ServerPlayer p, K k) {
        if (!here(p, k) || tradeBlocked(p, k)) return 0;
        say(p, "— " + k.title + ": " + k.resource + " (монополия) —", ChatFormatting.GOLD);
        button(p, "[Купить 1: " + money(price(p, k, false)) + "]", "/kingdom buy " + k.id + " 1");
        button(p, "[Купить 16: " + money(price(p, k, false) * 16) + "]", "/kingdom buy " + k.id + " 16");
        button(p, "[Продать 1: получишь " + money(price(p, k, true)) + "]", "/kingdom sell " + k.id + " 1");
        button(p, "[Продать 16]", "/kingdom sell " + k.id + " 16");
        button(p, "[Чёрный рынок: " + money(price(p, k, false) * 6 / 10 + 1) + " за 1, риск!]", "/kingdom black " + k.id);
        button(p, "[Торговаться]", "/kingdom haggle " + k.id);
        if (k == K.SILVANIA) button(p, "[Эликсир молодости: 500 зол.]", "/kingdom elixir");
        if (k == K.TENGU) button(p, "[Свиток с заклинанием: " + money(scroll()) + "]", "/kingdom scroll");
        return 1;
    }

    private static int scroll() { return (int) Math.round(300 * (1 + greed(K.TENGU) / 50.0)); }

    private static int buy(ServerPlayer p, K k, int count) {
        if (!here(p, k) || tradeBlocked(p, k)) return 0;
        int cost = price(p, k, false) * count;
        if (!Rpg.take(p, cost)) return 0;
        p.getInventory().placeItemBackInInventory(new ItemStack(k.item, count));
        Vault.add(k, cost);
        say(p, "Куплено: " + k.resource + " x" + count + " за " + money(cost), ChatFormatting.GREEN);
        realm().discount.remove(key(p, k));
        double[] rate = {0, 0.05, 0.15, 0.25};
        if (rate[tier(k)] > 0) charge(p, k, tax(p, k, Math.max(1, cost * rate[tier(k)])), "налог с продажи");
        addGreed(k, 5);
        return 1;
    }

    private static int sell(ServerPlayer p, K k, int count) {
        if (!here(p, k) || tradeBlocked(p, k)) return 0;
        if (p.getInventory().countItem(k.item) < count) {
            say(p, "У тебя нет столько: " + k.resource, ChatFormatting.YELLOW);
            return 0;
        }
        p.getInventory().clearOrCountMatchingItems(s -> s.is(k.item), count, p.inventoryMenu.getCraftSlots());
        int pay = price(p, k, true) * count;
        Rpg.give(p, pay);
        say(p, "Продано за " + money(pay), ChatFormatting.GREEN);
        addGreed(k, 5);
        return 1;
    }

    private static int black(ServerPlayer p, K k) {
        int cost = price(p, k, false) * 6 / 10 + 1;
        if (!Rpg.take(p, cost)) return 0;
        if (random.nextDouble() < settings().blackMarketCatchChance) {
            say(p, "Стража накрыла сделку! Товар изъят, штраф впятеро.", ChatFormatting.RED);
            rep(p, k, -30);
            charge(p, k, cost * 5, "штраф за чёрный рынок");
            return 0;
        }
        p.getInventory().placeItemBackInInventory(new ItemStack(k.item));
        say(p, "Тихая сделка: " + k.resource + " x1 за " + money(cost), ChatFormatting.DARK_GREEN);
        return 1;
    }

    private static int haggle(ServerPlayer p, K k) {
        String once = "haggle|" + key(p, k);
        if (realm().done.getOrDefault(once, -1L) != day(p)) {
            realm().done.put(once, day(p));
            realm().rounds.put(key(p, k), 0);
        }
        int round = realm().rounds.getOrDefault(key(p, k), 0);
        if (round >= 3) {
            say(p, k.king + ": Хватит на сегодня!", ChatFormatting.YELLOW);
            return 0;
        }
        realm().rounds.put(key(p, k), round + 1);
        int luck = 20 + Familiars.rank(p) * 5;
        double chance = (luck * 2 - greed(k) * 0.5) / 100.0;
        if (random.nextDouble() < chance) {
            int d = realm().discount.merge(key(p, k), 10, Integer::sum);
            say(p, "Раунд " + (round + 1) + "/3: уступили! Скидка на следующую покупку " + d + "%.", ChatFormatting.GREEN);
        } else {
            say(p, "Раунд " + (round + 1) + "/3: " + k.king + " не уступает.", ChatFormatting.RED);
        }
        return 1;
    }

    private static int elixir(ServerPlayer p) {
        if (!here(p, K.SILVANIA) || !Rpg.take(p, 5000)) return 0;
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 1200, 1));
        say(p, "Королева Лиандра: Чувствуешь? Бессмертие! (...почти ничего)", ChatFormatting.LIGHT_PURPLE);
        addGreed(K.SILVANIA, 5);
        return 1;
    }

    private static int scrollBuy(ServerPlayer p) {
        if (!here(p, K.TENGU) || tradeBlocked(p, K.TENGU) || !Rpg.take(p, scroll())) return 0;
        p.getInventory().placeItemBackInInventory(Magic.book(Spell.values()[random.nextInt(Spell.values().length)]));
        say(p, "Мастер Хоу: Одно знание — одна плата.", ChatFormatting.LIGHT_PURPLE);
        addGreed(K.TENGU, 5);
        return 1;
    }

    // ---------- долги и участки ----------
    private static int pay(ServerPlayer p, K k, int gold) {
        Demand d = demands.get(p.getUUID());
        if (d != null && d.kingdom == k && gold * 10 >= d.amount) {
            if (!Rpg.take(p, d.amount)) return 0;
            realm().debt.remove(key(p, k));
            realm().unpaid.remove(key(p, k));
            demands.remove(p.getUUID());
            realm().refused.remove(key(p, k));
            d.npc.discard();
            say(p, "Сборщик забрал деньги и ушёл.", ChatFormatting.GREEN);
            return 1;
        }
        int debt = realm().debt.getOrDefault(key(p, k), 0);
        int amount = Math.min(debt, gold * 10);
        if (amount <= 0) {
            say(p, "Долга перед " + k.title + " нет.", ChatFormatting.GREEN);
            return 0;
        }
        if (!Rpg.take(p, amount)) return 0;
        if (debt == amount) {
            realm().debt.remove(key(p, k));
            realm().unpaid.remove(key(p, k));
        } else {
            realm().debt.put(key(p, k), debt - amount);
        }
        say(p, "Оплачено " + money(amount) + ", остаток долга " + money(debt - amount), ChatFormatting.GREEN);
        return 1;
    }

    private static int buyLand(ServerPlayer p, K k) {
        State.City c = state().cities.get(k.race);
        if (c == null || Math.max(Math.abs(p.getX() - c.x), Math.abs(p.getZ() - c.z)) > c.r + 150) {
            say(p, "Участок продают только на землях королевства (не дальше 150 блоков от столицы).", ChatFormatting.YELLOW);
            return 0;
        }
        if (rep(p, k) < 0) {
            say(p, "Нежелательным землю не продают.", ChatFormatting.RED);
            return 0;
        }
        for (Plot plot : realm().plots) {
            if (Math.abs(plot.x - p.getX()) <= plot.r * 2 && Math.abs(plot.z - p.getZ()) <= plot.r * 2) {
                say(p, "Тут уже есть участок.", ChatFormatting.YELLOW);
                return 0;
            }
        }
        int cost = (int) Math.round(500 * (1 + greed(k) / 30.0) * 2);
        if (!Rpg.take(p, cost)) return 0;
        Plot plot = new Plot();
        plot.owner = p.getStringUUID();
        plot.kingdom = k.id;
        plot.x = p.getBlockX();
        plot.z = p.getBlockZ();
        realm().plots.add(plot);
        addGreed(k, 20);
        say(p, "Участок 17x17 куплен за " + money(cost) + ". Земельный налог — раз в неделю.", ChatFormatting.GREEN);
        return 1;
    }

    // ---------- рейды и сборщики ----------
    private static DndNpc spawn(ServerPlayer p, K k, String role, String name, int dx, int dz) {
        ServerLevel level = p.serverLevel();
        int x = p.getBlockX() + dx, z = p.getBlockZ() + dz;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (Math.abs(y - p.getBlockY()) > 4) {                 // в помещении или под землёй
            x = p.getBlockX();
            z = p.getBlockZ();
            y = p.getBlockY();
        }
        String race = k == K.ATLANTIS ? "elf" : k.race;
        DndNpc npc = Build.person(level, new BlockPos(x, y, z), race, 3 + random.nextInt(3), name, role, 32);
        if (npc != null) npc.clearRestriction();
        return npc;
    }

    private static void raid(ServerPlayer p, K k) {
        if (raids.containsKey(p.getUUID()) || p.isSpectator() || War.owns(p, k)) return;
        for (Plot plot : realm().plots) {                      // на своём участке защищают союзники хозяина земли
            K owner = of(plot.kingdom);
            if (plot.owner.equals(p.getStringUUID()) && owner != null && owner != k && relation(owner, k) > 0
                    && Math.abs(plot.x - p.getX()) <= plot.r && Math.abs(plot.z - p.getZ()) <= plot.r) {
                say(p, "Стража " + owner.title + " отогнала рейд от твоего участка.", ChatFormatting.GREEN);
                return;
            }
        }
        List<DndNpc> squad = new ArrayList<>();
        int count = 3 + random.nextInt(6);
        for (int i = 0; i < count; i++) {
            double a = Math.PI * 2 * i / count;
            DndNpc npc = spawn(p, k, "raider:" + k.id, "Налётчик " + k.title, (int) (Math.cos(a) * 9), (int) (Math.sin(a) * 9));
            if (npc == null) continue;
            npc.setTarget(p);
            squad.add(npc);
        }
        if (squad.isEmpty()) return;
        raids.put(p.getUUID(), new Raid(k, squad));
        realm().lastRaid.put(key(p, k), day(p));
        say(p, "РЕЙД! " + k.title + " прислала " + squad.size() + " бойцов!", ChatFormatting.DARK_RED);
    }

    private static void collector(ServerPlayer p, K k, int amount) {
        if (demands.containsKey(p.getUUID()) || p.isSpectator() || amount <= 0 || War.owns(p, k)) return;
        DndNpc npc = spawn(p, k, "collector:" + k.id, "Сборщик долгов " + k.title, 3, 3);
        if (npc == null) return;
        demands.put(p.getUUID(), new Demand(k, amount, npc, p.server.overworld().getGameTime() + 6000));
        say(p, "Сборщик долгов " + k.title + " требует " + money(amount) + ". На ответ 5 минут.", ChatFormatting.RED);
        button(p, "[Заплатить]", "/kingdom pay " + k.id + " " + (amount + 9) / 10);
        button(p, "[Отказать]", "/kingdom refuse");
    }

    private static int refuse(ServerPlayer p) {
        Demand d = demands.remove(p.getUUID());
        if (d == null) return 0;
        d.npc.discard();
        rep(p, d.kingdom, -10);
        if (realm().refused.merge(key(p, d.kingdom), 1, Integer::sum) >= 2) {
            realm().raidAt.put(key(p, d.kingdom), day(p) + 2);
            say(p, d.kingdom.title + ": Через два дня жди гостей.", ChatFormatting.DARK_RED);
        } else {
            say(p, d.kingdom.title + " это запомнит. Репутация -10.", ChatFormatting.RED);
        }
        return 1;
    }

    // ---------- войны ----------
    private static void startWar(MinecraftServer server, K a, K b) {
        Realm r = realm();
        long day = server.overworld().getGameTime() / 24000;
        r.war = a.id + "|" + b.id;
        r.warStart = day;
        r.warEnd = day + 7;
        r.warAnswered.clear();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            say(p, "ВОЙНА! " + a.title + " против " + b.title + ". Выбери сторону:", ChatFormatting.DARK_RED);
            button(p, "[За " + a.title + "]", "/kingdom side " + a.id);
            button(p, "[За " + b.title + "]", "/kingdom side " + b.id);
            button(p, "[Нейтралитет: по 30 зол. обеим]", "/kingdom side neutral");
        }
    }

    private static int side(ServerPlayer p, String choice) {
        Realm r = realm();
        if (r.war == null || r.warAnswered.contains(p.getStringUUID())) return 0;
        String[] ids = r.war.split("\\|");
        K a = of(ids[0]), b = of(ids[1]);
        if (choice.equals("neutral")) {
            if (!Rpg.take(p, 600)) return 0;
        } else {
            K chosen = of(choice), other = chosen == a ? b : a;
            if (chosen != a && chosen != b) return 0;
            rep(p, chosen, 20);
            rep(p, other, -30);
            for (K k : K.values()) if (k != chosen && k != other && relation(k, chosen) < -15) rep(p, k, -10);
        }
        r.warAnswered.add(p.getStringUUID());
        say(p, "Твой выбор услышан.", ChatFormatting.GOLD);
        return 1;
    }

    // ---------- время ----------
    private static void newDay(MinecraftServer server, long day) {
        Realm r = realm();
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        for (K k : K.values()) {
            for (ServerPlayer p : players) {
                if (r.visit.getOrDefault(key(p, k), day) < day) addGreed(k, 3);
                if (Rpg.money(p) > 10000) addGreed(k, 10);
                else if (Rpg.money(p) < 100) addGreed(k, -15);
                if (r.feud.contains(key(p, k))) addGreed(k, 100);
            }
        }
        r.discount.clear();
        for (ServerPlayer p : players) {
            if (p.isCreative() || p.isSpectator()) continue;
            K greediest = null;
            for (K k : K.values()) {
                // поборы только от тех королевств, где игрок уже бывал
                if (!state().cities.containsKey(k.race) || !r.visit.containsKey(key(p, k))) continue;
                int debt = r.debt.getOrDefault(key(p, k), 0);
                if (debt > settings().debtThresholdGold * 10) collector(p, k, debt * 12 / 10);
                if (tier(k) == 3 && (greediest == null || greed(k) > greed(greediest))) greediest = k;
                boolean angry = rep(p, k) < -30 || r.feud.contains(key(p, k));
                if (angry && day - r.lastRaid.getOrDefault(key(p, k), -100L) >= settings().raidIntervalDays) raid(p, k);
                if (day % 30 == 0) {
                    say(p, k.title + " ждёт «добровольный» подарок: 20 зол. до конца дня.", ChatFormatting.GOLD);
                    button(p, "[Подарить]", "/kingdom gift " + k.id);
                }
                if (day % 30 == 1 && r.done.getOrDefault("gift|" + key(p, k), -1L) < day - 1 && r.done.containsKey("asked|" + key(p, k))) {
                    rep(p, k, -20);
                }
                if (day % 30 == 0) markDone(p, k, "asked");
            }
            if (greediest != null) collector(p, greediest, greed(greediest) * 50);
            // плата за защиту Асфодели, даже если не просил
            if (day % 3 == 0 && r.visit.containsKey(key(p, K.ASPHODEL))) {
                charge(p, K.ASPHODEL, tax(p, K.ASPHODEL, 30), "плата за защиту"); // три неоплаты - рейд
            }
        }
        if (day % 7 == 0) {
            for (Iterator<Plot> it = r.plots.iterator(); it.hasNext(); ) {
                Plot plot = it.next();
                ServerPlayer p = server.getPlayerList().getPlayer(UUID.fromString(plot.owner));
                K k = of(plot.kingdom);
                if (p == null || k == null) continue;
                charge(p, k, tax(p, k, 100), "земельный налог");
                if (rep(p, k) < -20 || r.debt.getOrDefault(key(p, k), 0) > settings().debtThresholdGold * 10) {
                    it.remove();
                    say(p, k.title + " отобрала твой участок!", ChatFormatting.DARK_RED);
                }
            }
            // блокада и династический брак
            r.blockade = random.nextInt(3) == 0 ? K.values()[random.nextInt(6)].id : null;
            r.marriage = random.nextInt(4) == 0 ? pair(K.values()[random.nextInt(3)], K.values()[3 + random.nextInt(3)]) : null;
            if (r.blockade != null) news(server, "Вести: " + of(r.blockade).title + " под торговой блокадой, цены растут.");
            if (r.marriage != null) news(server, "Вести: династический брак " + r.marriage.replace("|", " и ") + " — теперь они монополия.");
        }
        if (r.war != null) {
            if (day >= r.warStart + 3) {
                String[] ids = r.war.split("\\|");
                for (ServerPlayer p : players) {
                    if (r.warAnswered.add(p.getStringUUID())) {
                        rep(p, of(ids[0]), -10);
                        rep(p, of(ids[1]), -10);
                    }
                }
            }
            if (day >= r.warEnd) {
                String[] sides = r.war.split("\\|");
                r.war = null;
                news(server, "Вести: война окончена.");
                War.conquer(server, of(sides[0]), of(sides[1]));
            }
        }
        if (r.nextWar == 0) r.nextWar = day + 21 + random.nextInt(15);
        if (r.war == null && day >= r.nextWar && !players.isEmpty()) {
            List<String> enemies = settings().relations.entrySet().stream().filter(e -> e.getValue() < 0).map(Map.Entry::getKey).toList();
            if (!enemies.isEmpty()) {
                String[] ids = enemies.get(random.nextInt(enemies.size())).split("\\|");
                startWar(server, of(ids[0]), of(ids[1]));
            }
            r.nextWar = day + 21 + random.nextInt(15);
        }
        War.newDay(server);
        state().save(server);
    }

    private static void news(MinecraftServer server, String text) {
        server.getPlayerList().getPlayers().forEach(p -> say(p, text, ChatFormatting.AQUA));
    }

    /** Раз в две секунды: визиты в столицы, короли, рейды и сборщики. */
    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 40 != 0) return;
        Realm r = realm();
        ServerLevel level = server.overworld();
        long day = level.getGameTime() / 24000;
        if (r.day != day) {
            r.day = day;
            newDay(server, day);
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isSpectator() || p.serverLevel() != level) continue;
            for (K k : K.values()) {
                State.City c = state().cities.get(k.race);
                if (c == null) continue;
                double away = Math.max(Math.abs(p.getX() - c.x), Math.abs(p.getZ() - c.z));
                if (away < 50 && !r.kings.contains(k.id) && !War.owns(p, k)) king(level, k, c);
                if (away < 50 && r.vaults.add(k.id)) Vault.build(level, k, c);
                if (away > c.r) {
                    inside.remove(key(p, k));
                    continue;
                }
                r.visit.put(key(p, k), day);
                if (!inside.add(key(p, k)) || p.isCreative()) continue;
                if (rep(p, k) <= -51) {
                    say(p, k.title + ": врагам вход в столицу запрещён!", ChatFormatting.DARK_RED);
                    int x = c.x + c.r + 6;
                    level.getChunk(x >> 4, c.z >> 4);
                    p.teleportTo(x + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, c.z), c.z + 0.5);
                } else if (greed(k) > 50 && !doneToday(p, k, "entry")) {
                    markDone(p, k, "entry");
                    charge(p, k, tax(p, k, 30), "«подарок» за вход в город");
                }
            }
            Demand d = demands.get(p.getUUID());
            if (d != null && (!d.npc.isAlive() || level.getGameTime() > d.deadline)) {
                if (d.npc.isAlive()) refuse(p);
                else demands.remove(p.getUUID());
            }
            Long at = null;
            for (K k : K.values()) {
                at = r.raidAt.get(key(p, k));
                if (at != null && day >= at && !raids.containsKey(p.getUUID())) {
                    r.raidAt.remove(key(p, k));
                    raid(p, k);
                }
            }
            Raid raid = raids.get(p.getUUID());
            if (raid != null && raid.squad.stream().noneMatch(n -> n.isAlive() && n.mood() == DndNpc.CALM)) {
                raids.remove(p.getUUID());
                for (K k : K.values()) if (k != raid.kingdom && relation(k, raid.kingdom) < 0) rep(p, k, 15);
                say(p, "Рейд отбит! Враги " + raid.kingdom.title + " тебя зауважали.", ChatFormatting.GREEN);
            } else if (raid != null) {
                raid.squad.forEach(n -> { if (n.isAlive() && n.mood() == DndNpc.CALM) n.setTarget(p); });
            }
        }
    }

    private static void king(ServerLevel level, K k, State.City c) {
        BlockPos at = new BlockPos(c.x + 4, c.y + 1, c.z + 4);
        level.getChunk(at.getX() >> 4, at.getZ() >> 4);
        String race = k == K.ATLANTIS ? "elf" : k.race;
        int look = k == K.SILVANIA || k == K.ATLANTIS ? 0 : 4;
        DndNpc npc = Build.person(level, at, race, look, k.king, "king:" + k.id, 5);
        if (npc == null) return;
        npc.persona = "Ты " + k.king + ", правишь королевством " + k.title + " (столица " + k.capital + "). Ты очень жадный. " + k.character;
        realm().kings.add(k.id);
    }

    private static void death(LivingDeathEvent event) {
        // убитый правитель вернётся, когда игрок снова придёт в столицу
        if (event.getEntity() instanceof DndNpc king && king.role.startsWith("king:")) realm().kings.remove(king.role.substring(5));
        if (event.getEntity() instanceof DndNpc npc && npc.role.startsWith("collector:")
                && event.getSource().getEntity() instanceof ServerPlayer p) {
            K k = of(npc.role.substring("collector:".length()));
            if (k == null) return;
            demands.remove(p.getUUID());
            rep(p, k, -50);
            realm().feud.add(key(p, k));
            addGreed(k, 100);
            say(p, k.title + " объявляет тебе кровную месть!", ChatFormatting.DARK_RED);
        }
        if (event.getEntity() instanceof ServerPlayer p) {
            Raid raid = raids.remove(p.getUUID());
            if (raid == null) return;
            raid.squad.forEach(n -> n.discard());
            int loss = Rpg.money(p) * (20 + random.nextInt(21)) / 100;
            if (loss > 0) Rpg.take(p, loss);
            List<Integer> full = new ArrayList<>();
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                if (!p.getInventory().getItem(i).isEmpty()) full.add(i);
            }
            if (!full.isEmpty()) p.getInventory().getItem(full.get(random.nextInt(full.size()))).shrink(1);
            say(p, "Тебя ограбили: " + money(loss) + " и вещь.", ChatFormatting.DARK_RED);
        }
    }

    // ---------- Атлантида ----------
    private static void atlantis(ServerLevel level, BlockPos o) {
        Build.ground(level, o, 30, Blocks.PRISMARINE_BRICKS, 20);
        for (int x = -28; x <= 28; x++) for (int z = -28; z <= 28; z++) {
            double d = Math.hypot(x, z);
            if (d >= 20 && d <= 26 && Math.abs(x) > 2) {
                set(level, o.offset(x, 0, z), Blocks.WATER);
                set(level, o.offset(x, -1, z), Blocks.SEA_LANTERN);
            }
            if (d > 13.5 && d <= 14.5 && !(z > 0 && Math.abs(x) <= 2)) {
                for (int y = 1; y <= 7; y++) set(level, o.offset(x, y, z), Math.floorMod(x + z, 4) == 0 ? Blocks.SEA_LANTERN : Blocks.DARK_PRISMARINE);
            }
        }
        for (int y = 0; y <= 14; y++) {                        // стеклянный купол
            double radius = Math.sqrt(14.5 * 14.5 - y * y);
            for (int x = -15; x <= 15; x++) for (int z = -15; z <= 15; z++) {
                double d = Math.hypot(x, z);
                if (d <= radius && d > radius - 1.6) set(level, o.offset(x, 8 + y, z), Blocks.LIGHT_BLUE_STAINED_GLASS);
            }
        }
        box(level, o, -3, 0, -11, 3, 0, 12, Blocks.SMOOTH_QUARTZ);
        box(level, o, -2, 1, -11, 2, 1, -8, Blocks.QUARTZ_BLOCK);
        Royal.place(level, o.offset(0, 2, -10), Royal.throne, Direction.SOUTH);
        for (int x : new int[]{-7, 7}) for (int z : new int[]{-7, 0, 7}) {
            box(level, o, x, 1, z, x, 6, z, Blocks.PRISMARINE);
            set(level, o.offset(x, 7, z), Blocks.SEA_LANTERN);
        }
        State.City c = new State.City();
        c.x = o.getX(); c.y = o.getY(); c.z = o.getZ(); c.r = 30;
        state().cities.put("atlantis", c);
        String[] names = {"Марис", "Коралия", "Тритон"};
        for (int i = 0; i < 3; i++) Build.person(level, o.offset(-5 + i * 5, 1, 5), "elf", i == 1 ? 1 : 3, names[i], "atlantis", 8);
        state().save(level.getServer());
    }

    // ---------- команды ----------
    private interface Act { int run(ServerPlayer p, K k, CommandSourceStack source); }

    private static RequiredArgumentBuilder<CommandSourceStack, String> name() {
        return Commands.argument("name", StringArgumentType.word()).suggests((c, b) -> {
            for (K k : K.values()) b.suggest(k.id);
            return b.buildFuture();
        });
    }

    private static int run(com.mojang.brigadier.context.CommandContext<CommandSourceStack> c, Act act)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        K k = of(StringArgumentType.getString(c, "name"));
        if (k == null) {
            c.getSource().sendFailure(Component.literal("Нет такого королевства. /kingdom list"));
            return 0;
        }
        return act.run(c.getSource().getPlayerOrException(), k, c.getSource());
    }

    private static int list(ServerPlayer p) {
        say(p, "— Королевства —", ChatFormatting.GOLD);
        for (K k : K.values()) {
            if (k == K.ATLANTIS && !state().cities.containsKey(k.race)) continue;
            say(p, k.id + " — " + k.title + ": " + rank(rep(p, k)) + " (" + rep(p, k) + "), жадность " + greed(k)
                    + (state().cities.containsKey(k.race) ? "" : ", столица ещё не построена"), ChatFormatting.WHITE);
        }
        return 1;
    }

    private static int info(ServerPlayer p, K k) {
        int[] markup = {0, 10, 30, 60}, rate = {0, 5, 15, 25};
        say(p, "— " + k.title + ", " + k.capital + " —", ChatFormatting.GOLD);
        say(p, "Правитель: " + k.king + ". Ресурс: " + k.resource, ChatFormatting.WHITE);
        say(p, "Жадность " + greed(k) + ": цены +" + markup[tier(k)] + "%, налог с продаж " + rate[tier(k)] + "%", ChatFormatting.WHITE);
        say(p, "Купить: " + money(price(p, k, false)) + ", продать: " + money(price(p, k, true)), ChatFormatting.WHITE);
        say(p, "Репутация " + rep(p, k) + " (" + rank(rep(p, k)) + "), долг " + money(realm().debt.getOrDefault(key(p, k), 0)), ChatFormatting.WHITE);
        button(p, "[Торговля]", "/kingdom trade " + k.id);
        button(p, "[Купить участок]", "/kingdom buyland " + k.id);
        button(p, "[Казна]", "/kingdom treasury " + k.id);
        button(p, "[Мутить народ против короля]", "/war agitate " + k.id);
        return 1;
    }

    private static int relations(ServerPlayer p) {
        say(p, "— Отношения (+ союз, - вражда) —", ChatFormatting.GOLD);
        K[] all = K.values();
        for (int i = 0; i < all.length; i++) {
            StringBuilder line = new StringBuilder(all[i].title + ":");
            for (int j = 0; j < all.length; j++) {
                if (i != j) line.append(' ').append(all[j].title, 0, 4).append(' ').append(relation(all[i], all[j]));
            }
            say(p, line.toString(), ChatFormatting.WHITE);
        }
        if (realm().war != null) say(p, "Идёт война: " + realm().war.replace("|", " против "), ChatFormatting.RED);
        return 1;
    }

    private static void commands(RegisterCommandsEvent event) {
        var root = Commands.literal("kingdom")
                .then(Commands.literal("treasury").then(name().executes(c -> run(c, (p, k, s) -> Vault.show(p, k)))))
                .then(Commands.literal("rob").then(name().executes(c -> run(c, (p, k, s) -> Vault.rob(p, k)))))
                .then(Commands.literal("take").then(name().then(Commands.argument("gold", IntegerArgumentType.integer(1))
                        .executes(c -> run(c, (p, k, s) -> Vault.take(p, k, IntegerArgumentType.getInteger(c, "gold")))))))
                .then(Commands.literal("donate").then(name().then(Commands.argument("gold", IntegerArgumentType.integer(1, 100000))
                        .executes(c -> run(c, (p, k, s) -> Vault.donate(p, k, IntegerArgumentType.getInteger(c, "gold")))))))
                .then(Commands.literal("list").executes(c -> list(c.getSource().getPlayerOrException())))
                .then(Commands.literal("relations").executes(c -> relations(c.getSource().getPlayerOrException())))
                .then(Commands.literal("refuse").executes(c -> refuse(c.getSource().getPlayerOrException())))
                .then(Commands.literal("elixir").executes(c -> elixir(c.getSource().getPlayerOrException())))
                .then(Commands.literal("scroll").executes(c -> scrollBuy(c.getSource().getPlayerOrException())))
                .then(Commands.literal("side").then(Commands.argument("side", StringArgumentType.word())
                        .executes(c -> side(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "side")))))
                .then(Commands.literal("info").then(name().executes(c -> run(c, (p, k, s) -> info(p, k)))))
                .then(Commands.literal("trade").then(name().executes(c -> run(c, (p, k, s) -> trade(p, k)))))
                .then(Commands.literal("haggle").then(name().executes(c -> run(c, (p, k, s) -> haggle(p, k)))))
                .then(Commands.literal("black").then(name().executes(c -> run(c, (p, k, s) -> black(p, k)))))
                .then(Commands.literal("buyland").then(name().executes(c -> run(c, (p, k, s) -> buyLand(p, k)))))
                .then(Commands.literal("bribe").then(name().executes(c -> run(c, (p, k, s) -> {
                    if (!Rpg.take(p, bribe(k) * 2)) return 0;
                    markDone(p, k, "bribe");
                    rep(p, k, 3);
                    say(p, "Взятка принята. Торговля открыта.", ChatFormatting.GREEN);
                    return 1;
                }))))
                .then(Commands.literal("audience").then(name().executes(c -> run(c, (p, k, s) -> {
                    if (!Rpg.take(p, bribe(k))) return 0;
                    markDone(p, k, "audience");
                    say(p, "Тебя примут. Подойди к правителю ещё раз.", ChatFormatting.GREEN);
                    return 1;
                }))))
                .then(Commands.literal("gift").then(name().executes(c -> run(c, (p, k, s) -> {
                    if (doneToday(p, k, "gift") || !Rpg.take(p, 200)) return 0;
                    markDone(p, k, "gift");
                    rep(p, k, 2);
                    say(p, k.title + " благосклонно принимает дар.", ChatFormatting.GREEN);
                    return 1;
                }))))
                .then(Commands.literal("buy").then(name().then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                        .executes(c -> run(c, (p, k, s) -> buy(p, k, IntegerArgumentType.getInteger(c, "count")))))))
                .then(Commands.literal("sell").then(name().then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                        .executes(c -> run(c, (p, k, s) -> sell(p, k, IntegerArgumentType.getInteger(c, "count")))))))
                .then(Commands.literal("pay").then(name().then(Commands.argument("amount", IntegerArgumentType.integer(1))
                        .executes(c -> run(c, (p, k, s) -> pay(p, k, IntegerArgumentType.getInteger(c, "amount")))))))
                .then(Commands.literal("greed").requires(s -> s.hasPermission(2)).then(name()
                        .then(Commands.argument("n", IntegerArgumentType.integer(0, 100)).executes(c -> run(c, (p, k, s) -> {
                            realm().greed.put(k.id, IntegerArgumentType.getInteger(c, "n"));
                            say(p, k.title + ": жадность " + greed(k), ChatFormatting.GOLD);
                            return 1;
                        })))))
                .then(Commands.literal("war").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("a", StringArgumentType.word()).then(Commands.argument("b", StringArgumentType.word()).executes(c -> {
                            K a = of(StringArgumentType.getString(c, "a")), b = of(StringArgumentType.getString(c, "b"));
                            if (a == null || b == null || a == b) return 0;
                            startWar(c.getSource().getServer(), a, b);
                            return 1;
                        }))))
                .then(Commands.literal("rep").requires(s -> s.hasPermission(2)).then(Commands.argument("player", EntityArgument.player())
                        .then(name().then(Commands.argument("n", IntegerArgumentType.integer(-100, 100)).executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            K k = of(StringArgumentType.getString(c, "name"));
                            if (k == null) return 0;
                            rep(p, k, IntegerArgumentType.getInteger(c, "n") - rep(p, k));
                            c.getSource().sendSuccess(() -> Component.literal(k.title + ": репутация " + rep(p, k)), false);
                            return 1;
                        })))))
                .then(Commands.literal("atlantis").requires(s -> s.hasPermission(2)).executes(c -> {
                    BlockPos o = BlockPos.containing(c.getSource().getPosition()).offset(0, -1, 35);
                    if (state().cities.containsKey("atlantis") || Build.tooClose(o, 30)) {
                        c.getSource().sendFailure(Component.literal("Атлантида уже есть (/dnd tp atlantis) или тут тесно."));
                        return 0;
                    }
                    atlantis(c.getSource().getServer().overworld(), o);
                    c.getSource().sendSuccess(() -> Component.literal("Затонувший дворец поднялся."), false);
                    return 1;
                }));
        event.getDispatcher().register(root);
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> commands(event));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> death(event));
    }

    static void reset() {
        demands.clear();
        raids.clear();
        inside.clear();
        settings = null;
    }
}
