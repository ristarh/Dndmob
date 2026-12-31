package ru.dnd;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.ArrayList;
import java.util.List;

/** Лавки, заказ у кузнеца и служба у короля. */
class Shops {
    private record Ware(String title, String item, int count, int price) {}
    private record Recipe(String id, String title, String sword, String ore, String oreTitle, int ores, int fee) {}

    private static final int GUARD_PRICE = 40;

    private static final Recipe[] RECIPES = {
            new Recipe("steel", "Стальной клинок", "dndmod:steel_sword", "minecraft:iron_ingot", "железных слитков", 8, 10),
            new Recipe("cleaver", "Орочий тесак", "dndmod:orc_cleaver", "minecraft:raw_iron", "кусков сырого железа", 16, 14),
            new Recipe("mithril", "Мифриловый меч", "dndmod:mithril_sword", "minecraft:diamond", "алмазов", 5, 30),
            new Recipe("dragon", "Клинок дракона", "dndmod:dragon_blade", "minecraft:gold_ingot", "золотых слитков", 20, 80),
            new Recipe("obsidian", "Обсидиановый двуручник", "dndmod:obsidian_sword", "minecraft:obsidian", "блоков обсидиана", 12, 60)};

    private static List<Ware> catalog(String role) {
        List<Ware> list = new ArrayList<>();
        switch (role) {
            case "smith" -> {
                list.add(new Ware("Железный меч", "minecraft:iron_sword", 1, 25));
                list.add(new Ware("Стальной клинок", "dndmod:steel_sword", 1, 55));
                list.add(new Ware("Железная кирка", "minecraft:iron_pickaxe", 1, 20));
                list.add(new Ware("Железная кираса", "minecraft:iron_chestplate", 1, 45));
            }
            case "weaponsmith" -> {
                list.add(new Ware("Лук", "minecraft:bow", 1, 18));
                list.add(new Ware("Арбалет", "minecraft:crossbow", 1, 30));
                list.add(new Ware("Стрелы", "minecraft:arrow", 32, 8));
                list.add(new Ware("Щит", "minecraft:shield", 1, 14));
                list.add(new Ware("Железный шлем", "minecraft:iron_helmet", 1, 24));
                list.add(new Ware("Железные поножи", "minecraft:iron_leggings", 1, 34));
                list.add(new Ware("Железные сапоги", "minecraft:iron_boots", 1, 20));
                list.add(new Ware("Мифриловый меч", "dndmod:mithril_sword", 1, 140));
            }
            case "alchemist" -> {
                for (Rpg.Potion p : Rpg.Potion.values()) list.add(new Ware(p.title, "dndmod:" + p.id, 1, p.price));
            }
            case "magic" -> {
                list.add(new Ware("Свиток контракта", "dndmod:contract_scroll", 1, 25));
                list.add(new Ware("Круг призыва", "dndmod:summon_circle", 1, 60));
                for (Spell s : Spell.values()) {
                    int price = s == Spell.METEOR ? 200 : s.ordinal() >= 6 ? 90 : 60;
                    list.add(new Ware("Книга «" + s.title + "»", "dndmod:" + Magic.bookId(s), 1, price));
                }
            }
            case "innkeeper" -> {
                list.add(new Ware("Хлеб", "minecraft:bread", 8, 4));
                list.add(new Ware("Жаркое", "minecraft:cooked_beef", 8, 8));
                list.add(new Ware("Пирог", "minecraft:pumpkin_pie", 4, 6));
                list.add(new Ware("Золотое яблоко", "minecraft:golden_apple", 1, 30));
            }
            default -> { }
        }
        return list;
    }

    static boolean shop(String role) { return !catalog(role).isEmpty(); }

    private static State state() { return DndMod.instance.state; }

    private static void say(ServerPlayer p, String text, ChatFormatting color) {
        p.sendSystemMessage(Component.literal(text).withStyle(color));
    }

    static void buttons(ServerPlayer p, DndNpc npc) {
        if (shop(npc.role)) Academy.button(p, "[Товары]", "/dnd shop");
        if (npc.role.equals("smith")) {
            Academy.button(p, "[Заказать меч из своей руды]", "/dnd forge");
            Academy.button(p, "[Отдать руду / забрать меч]", "/dnd collect");
        }
        if (npc.look() == 7 && npc.owner.isEmpty()) {
            Academy.button(p, "[Нанять королевского стража: " + GUARD_PRICE + " серебра]", "/dnd royalguard");
            Academy.button(p, "[Поступить на службу за жалованье]", "/dnd serve");
        }
    }

    static String context(DndNpc npc) {
        return switch (npc.role) {
            case "smith" -> "Ты кузнец. Куёшь мечи на заказ из руды, которую приносит клиент, и продаёшь готовое.\n";
            case "weaponsmith" -> "Ты хозяин оружейной лавки.\n";
            case "alchemist" -> "Ты алхимик, варишь и продаёшь зелья.\n";
            case "magic" -> "Ты хозяин магической лавки: книги заклинаний, свитки контрактов, круги призыва.\n";
            case "innkeeper" -> "Ты трактирщик, знаешь все слухи о боссах и подземельях.\n";
            default -> "";
        };
    }

    private static DndNpc seller(ServerPlayer p, String role) {
        DndNpc npc = DndMod.instance.talkingTo(p);
        if (npc == null || role != null && !npc.role.equals(role)) return null;
        return npc;
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
    }

    private static int shop(ServerPlayer p) {
        DndNpc npc = seller(p, null);
        if (npc == null || !shop(npc.role)) {
            say(p, "Поговорите с торговцем: кузнецом, оружейником, алхимиком, магом-лавочником или трактирщиком.", ChatFormatting.YELLOW);
            return 0;
        }
        List<Ware> wares = catalog(npc.role);
        for (int i = 0; i < wares.size(); i++) {
            Ware w = wares.get(i);
            Academy.button(p, "[" + w.title + (w.count > 1 ? " x" + w.count : "") + ": " + w.price + " серебра]", "/dnd shop " + i);
        }
        return 1;
    }

    private static int buy(ServerPlayer p, int index) {
        DndNpc npc = seller(p, null);
        if (npc == null) return 0;
        List<Ware> wares = catalog(npc.role);
        if (index < 0 || index >= wares.size()) return 0;
        Ware w = wares.get(index);
        if (!Rpg.take(p, w.price)) return 0;
        p.getInventory().placeItemBackInInventory(new ItemStack(item(w.item), w.count));
        say(p, "Куплено: " + w.title, ChatFormatting.GREEN);
        return 1;
    }

    private static int forge(ServerPlayer p, String id) {
        if (seller(p, "smith") == null) {
            say(p, "Заказ принимает только кузнец.", ChatFormatting.YELLOW);
            return 0;
        }
        for (Recipe r : RECIPES) {
            if (!r.id.equals(id)) {
                if (id.isEmpty()) {
                    Academy.button(p, "[" + r.title + ": " + r.ores + " " + r.oreTitle + " + " + r.fee + " серебра]", "/dnd forge " + r.id);
                }
                continue;
            }
            State.Order old = state().orders.get(p.getStringUUID());
            if (old != null && old.ready > 0) {
                say(p, "Сначала заберите прошлый заказ.", ChatFormatting.YELLOW);
                return 0;
            }
            State.Order order = new State.Order();
            order.sword = r.id;
            state().orders.put(p.getStringUUID(), order);
            state().save(p.server);
            say(p, "Кузнец: Принеси мне " + r.ores + " " + r.oreTitle + " и " + r.fee + " серебра. Выкую: " + r.title + ".", ChatFormatting.GOLD);
        }
        return 1;
    }

    private static int collect(ServerPlayer p) {
        if (seller(p, "smith") == null) {
            say(p, "Заказ выдаёт только кузнец.", ChatFormatting.YELLOW);
            return 0;
        }
        State.Order order = state().orders.get(p.getStringUUID());
        Recipe r = null;
        if (order != null) for (Recipe x : RECIPES) if (x.id.equals(order.sword)) r = x;
        if (r == null) {
            say(p, "У вас нет заказа. Сначала /dnd forge.", ChatFormatting.YELLOW);
            return 0;
        }
        long now = p.server.overworld().getGameTime();
        if (order.ready == 0) {
            Item ore = item(r.ore);
            int have = p.getInventory().countItem(ore);
            if (have < r.ores) {
                say(p, "Кузнец: Мало. Нужно " + r.ores + " " + r.oreTitle + ", у тебя " + have + ".", ChatFormatting.GOLD);
                return 0;
            }
            if (!Rpg.take(p, r.fee)) return 0;
            p.getInventory().clearOrCountMatchingItems(s -> s.is(ore), r.ores, p.inventoryMenu.getCraftSlots());
            order.ready = now + 20 * 30;
            say(p, "Кузнец: Беру. Горн разожжён, приходи через 30 секунд.", ChatFormatting.GOLD);
        } else if (now < order.ready) {
            say(p, "Кузнец: Ещё куётся, подожди " + (order.ready - now) / 20 + " с.", ChatFormatting.GOLD);
        } else {
            p.getInventory().placeItemBackInInventory(new ItemStack(item(r.sword)));
            state().orders.remove(p.getStringUUID());
            say(p, "Кузнец: Держи. " + r.title + " готов!", ChatFormatting.GOLD);
        }
        state().save(p.server);
        return 1;
    }

    private static int royalGuard(ServerPlayer p) {
        DndNpc king = DndMod.instance.talkingTo(p);
        if (king == null || king.look() != 7) {
            say(p, "Стражу нанимают у правителя.", ChatFormatting.YELLOW);
            return 0;
        }
        long guards = p.serverLevel().getEntitiesOfClass(DndNpc.class, p.getBoundingBox().inflate(64),
                n -> n.owner.equals(p.getStringUUID()) && n.isGuard()).size();
        if (guards >= 4) {
            say(p, "Больше четырёх стражников вам не дадут.", ChatFormatting.YELLOW);
            return 0;
        }
        if (!Rpg.take(p, GUARD_PRICE)) return 0;
        Config.Race race = DndMod.instance.config.races.get(king.race());
        DndNpc guard = Build.person(p.serverLevel(), p.blockPosition(), king.race(), 6,
                "Ваш страж " + race.names.get((int) guards % race.names.size()), "", 8);
        if (guard != null) {
            guard.owner = p.getStringUUID();
            guard.clearRestriction();
        }
        say(p, "Королевский страж теперь охраняет вас. Отпустить: /dnd dismiss", ChatFormatting.GREEN);
        return 1;
    }

    private static int serve(ServerPlayer p) {
        DndNpc king = DndMod.instance.talkingTo(p);
        if (king == null || king.look() != 7) {
            say(p, "На службу принимает только правитель.", ChatFormatting.YELLOW);
            return 0;
        }
        if (state().service.containsKey(p.getStringUUID())) {
            say(p, "Вы уже на службе. Жалованье приходит каждый игровой день.", ChatFormatting.YELLOW);
            return 0;
        }
        state().service.put(p.getStringUUID(), p.server.overworld().getGameTime() / 24000);
        state().save(p.server);
        Rpg.give(p, 10);
        say(p, "Вы приняты на королевскую службу! Задаток 10 серебра, дальше жалованье каждый день (растёт с рангом).", ChatFormatting.GOLD);
        return 1;
    }

    /** Жалованье тем, кто служит королю. */
    static void tick(MinecraftServer server) {
        long day = server.overworld().getGameTime() / 24000;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Long paid = state().service.get(p.getStringUUID());
            if (paid == null || day <= paid) continue;
            int salary = 8 + Familiars.rank(p) * 6;
            state().service.put(p.getStringUUID(), day);
            Rpg.give(p, salary);
            say(p, "Королевское жалованье: " + salary + " серебра.", ChatFormatting.GOLD);
            state().save(server);
        }
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("dnd")
                        .then(Commands.literal("shop")
                                .executes(c -> shop(c.getSource().getPlayerOrException()))
                                .then(Commands.argument("n", IntegerArgumentType.integer(0))
                                        .executes(c -> buy(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "n")))))
                        .then(Commands.literal("forge")
                                .executes(c -> forge(c.getSource().getPlayerOrException(), ""))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .executes(c -> forge(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "id")))))
                        .then(Commands.literal("collect").executes(c -> collect(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("royalguard").executes(c -> royalGuard(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("serve").executes(c -> serve(c.getSource().getPlayerOrException())))));
    }
}
