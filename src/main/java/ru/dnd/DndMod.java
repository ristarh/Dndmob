package ru.dnd;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

import java.util.*;

@Mod("dndmod")
public class DndMod {
    static DndMod instance;
    static EntityType<DndNpc> NPC;
    private static final long SENTENCE_TICKS = 20 * 180;
    private static final int FINE = 20;

    Config config;
    State state = new State();
    private final Map<UUID, Talk> talks = new HashMap<>();

    DndNpc talkingTo(ServerPlayer player) {
        Talk talk = talks.get(player.getUUID());
        return talk == null || !talk.npc.isAlive() ? null : talk.npc;
    }

    void endTalk(ServerPlayer player) { talks.remove(player.getUUID()); }

    boolean blood() { return config.blood; }

    private boolean atWar(ServerPlayer player, String raceId) {
        Config.Race race = config.races.get(raceId);
        return race != null && race.hostile && !state.truce.contains(player.getStringUUID() + "|" + raceId);
    }

    private void makePeace(ServerPlayer player, String raceId) {
        state.truce.add(player.getStringUUID() + "|" + raceId);
        for (DndNpc npc : player.serverLevel().getEntitiesOfClass(DndNpc.class, player.getBoundingBox().inflate(48),
                n -> n.race().equals(raceId) && n.getTarget() == player)) {
            npc.setTarget(null);
            npc.getNavigation().stop();
        }
        state.save(player.server);
        info(player, "Заключено перемирие: " + config.races.get(raceId).title + " больше не нападают.");
    }

    // ---------- квесты ----------
    private static final String[][] QUESTS = {
            {"kill", "zombie", "5", "8", "Перебить зомби у стен"},
            {"kill", "skeleton", "4", "9", "Уничтожить скелетов на дороге"},
            {"kill", "spider", "4", "7", "Очистить логово пауков"},
            {"bring", "iron_ingot", "6", "10", "Принести железные слитки"},
            {"bring", "wheat", "12", "6", "Принести пшеницу"},
            {"bring", "oak_log", "16", "5", "Принести дубовые брёвна"}};

    private int quest(ServerPlayer player) {
        State.Quest q = state.quests.get(player.getStringUUID());
        if (q != null) {
            info(player, "Задание: " + q.text + " (" + (q.kill ? q.progress + "/" : "нужно ") + q.count + "), награда " + q.reward + " серебра");
            return 1;
        }
        Talk talk = talks.get(player.getUUID());
        if (talk == null) {
            info(player, "Сначала поговорите с кем-нибудь.");
            return 0;
        }
        String[] d = QUESTS[player.getRandom().nextInt(QUESTS.length)];
        q = new State.Quest();
        q.race = talk.npc.race();
        q.kill = d[0].equals("kill");
        q.target = d[1];
        q.count = Integer.parseInt(d[2]);
        q.reward = Integer.parseInt(d[3]);
        q.text = d[4];
        state.quests.put(player.getStringUUID(), q);
        state.save(player.server);
        info(player, "Новое задание: " + q.text + " (" + q.count + "). Награда " + q.reward + " серебра. Сдать: /dnd done");
        return 1;
    }

    private int done(ServerPlayer player) {
        State.Quest q = state.quests.get(player.getStringUUID());
        Talk talk = talks.get(player.getUUID());
        if (q == null || talk == null || !talk.npc.race().equals(q.race)) {
            info(player, "Сдать задание можно в разговоре с народом, который его дал.");
            return 0;
        }
        if (q.kill && q.progress < q.count) {
            info(player, "Ещё не выполнено: " + q.progress + "/" + q.count);
            return 0;
        }
        if (!q.kill) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(q.target));
            if (player.getInventory().countItem(item) < q.count) {
                info(player, "Не хватает предметов: нужно " + q.count + ".");
                return 0;
            }
            player.getInventory().clearOrCountMatchingItems(s -> s.is(item), q.count, player.inventoryMenu.getCraftSlots());
        }
        Rpg.give(player, Guild.reward(player, q.reward));
        state.quests.remove(player.getStringUUID());
        World.addReputation(player, q.race, 10);
        state.save(player.server);
        info(player, "Задание выполнено! Получено серебра: " + Guild.reward(player, q.reward));
        Guild.questDone(player);
        return 1;
    }

    private int spare(ServerPlayer player) {
        Talk talk = talks.get(player.getUUID());
        if (talk == null || talk.npc.mood() == DndNpc.CALM) {
            info(player, "Щадить некого: поговорите с тем, кто сдался или молит о пощаде.");
            return 0;
        }
        talk.npc.recover();
        talk.npc.setHealth(talk.npc.getMaxHealth());
        state.wanted.remove(player.getStringUUID());
        makePeace(player, talk.npc.race());
        Rpg.give(player, 3);
        info(player, "Вы пощадили противника. В благодарность вам дали 3 серебряные кроны.");
        return 1;
    }

    private int tribute(ServerPlayer player) {
        Talk talk = talks.get(player.getUUID());
        if (talk == null || !atWar(player, talk.npc.race())) {
            info(player, "Дань сейчас никому не нужна.");
            return 0;
        }
        if (!pay(player, 15)) return 0;
        makePeace(player, talk.npc.race());
        return 1;
    }

    private static class Talk {
        DndNpc npc;
        Config.Race race;
        List<Ai.Msg> history;
        Config.Ware offer;
        int offerPrice;
        boolean waiting;
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("dndmod", path);
    }

    public DndMod(IEventBus modBus) {
        instance = this;
        config = Config.load();
        modBus.addListener((RegisterEvent event) -> {
            event.register(Registries.ENTITY_TYPE, id("npc"), () -> {
                NPC = EntityType.Builder.<DndNpc>of(DndNpc::new, MobCategory.MISC).sized(0.6f, 1.8f).build("npc");
                return NPC;
            });
            Magic.register(event);
            Blades.register(event);
            Rpg.registerItems(event);
            Familiars.registerContent(event);
            Royal.register(event);
            event.register(Registries.ENTITY_TYPE, id("siege"), () -> {
                Siege.TYPE = EntityType.Builder.<Siege>of(Siege::new, MobCategory.MISC).sized(2.5f, 3f)
                        .clientTrackingRange(10).updateInterval(1).build("siege");
                return Siege.TYPE;
            });
            event.register(Registries.ENTITY_TYPE, id("wagon"), () -> {
                Wagon.TYPE = EntityType.Builder.<Wagon>of(Wagon::new, MobCategory.MISC).sized(1.8f, 1.6f)
                        .passengerAttachments(1.15f).updateInterval(1).build("wagon");
                return Wagon.TYPE;
            });
        });
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(NPC, DndNpc.createAttributes().build());
            event.put(Familiars.BEAST, Beast.createAttributes().build());
        });
        World.register();
        Guild.register();
        Wagon.register();
        AutoWorld.register();
        Rpg.register();
        Academy.register();
        Familiars.register();
        Shops.register();
        Forest.register();
        Catacombs.register();
        Kingdoms.register();
        War.register();
        Vault.register();

        // перестроить столицу по-великому в уже созданном мире
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("dnd").then(Commands.literal("capital").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("race", StringArgumentType.word())
                                .suggests((ctx, b) -> { for (String r : new String[]{"human", "elf", "dwarf", "demon", "kitsune"}) b.suggest(r); return b.buildFuture(); })
                                .executes(ctx -> capital(ctx.getSource(), StringArgumentType.getString(ctx, "race")))))));

        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("dnd").then(Commands.literal("worldtree").requires(s -> s.hasPermission(2))
                        .executes(ctx -> capital(ctx.getSource(), "elf")))));

        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> { state = State.load(event.getServer()); talks.clear(); Familiars.reset(); Kingdoms.reset(); War.reset(); Mana.reset(); });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> state.save(event.getServer()));

        NeoForge.EVENT_BUS.addListener((ServerChatEvent event) -> {
            ServerPlayer player = event.getPlayer();
            Talk talk = talks.get(player.getUUID());
            if (talk == null) return;
            if (!talk.npc.isAlive() || talk.npc.level() != player.level() || player.distanceToSqr(talk.npc) > 100) {
                talks.remove(player.getUUID());
                info(player, "Разговор окончен.");
                return;
            }
            if (talk.waiting) {
                info(player, "Подождите, собеседник ещё думает...");
                event.setCanceled(true);
                return;
            }
            String text = event.getRawText();
            player.sendSystemMessage(Component.literal("Вы: " + text).withStyle(ChatFormatting.GRAY));
            send(player, talk, text);
            event.setCanceled(true);
        });

        // Удар по жителю при свидетелях и арест стражей
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent event) -> {
            var entity = event.getEntity();
            var source = event.getSource();
            if (entity instanceof DndNpc victim && source.getEntity() instanceof ServerPlayer player) {
                crime(player, victim, false);
            } else if (entity instanceof ServerPlayer player && source.getEntity() instanceof DndNpc guard && guard.isGuard()) {
                Config.Race race = config.races.get(guard.race());
                String key = player.getStringUUID();
                // смертный приговор: страже позволено бить до конца
                if (race != null && guard.race().equals(state.wanted.get(key)) && !state.prisoners.containsKey(key + "!death")) {
                    arrest(player, guard.race());
                    event.setCanceled(true);
                }
            }
        });

        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> {
            var entity = event.getEntity();
            var source = event.getSource();
            if (source.getEntity() instanceof ServerPlayer hunter) {
                State.Quest q = state.quests.get(hunter.getStringUUID());
                if (q != null && q.kill && q.progress < q.count
                        && BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath().equals(q.target)) {
                    q.progress++;
                    info(hunter, q.text + ": " + q.progress + "/" + q.count);
                }
            }
            if (entity instanceof DndNpc victim && source.getEntity() instanceof ServerPlayer player) {
                crime(player, victim, true);
            } else if (entity instanceof ServerPlayer player) {
                String key = player.getStringUUID();
                state.wanted.remove(key);
                state.prisoners.remove(key + "!death");
                talks.remove(player.getUUID());
            }
        });

        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            Metropolis.tick(event.getServer());
            Catacombs.tick(event.getServer());
            Mana.tick(event.getServer());
            tick(event.getServer());
        });

        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("dnd")
                        .then(Commands.literal("city").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("race", StringArgumentType.word())
                                        .suggests((ctx, b) -> { config.races.keySet().forEach(b::suggest); return b.buildFuture(); })
                                        .executes(ctx -> city(ctx.getSource(), StringArgumentType.getString(ctx, "race"), true))))
                        .then(Commands.literal("village").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("race", StringArgumentType.word())
                                        .suggests((ctx, b) -> { config.races.keySet().forEach(b::suggest); return b.buildFuture(); })
                                        .executes(ctx -> city(ctx.getSource(), StringArgumentType.getString(ctx, "race"), false))))
                        .then(Commands.literal("tp").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("race", StringArgumentType.word())
                                        .suggests((ctx, b) -> { state.cities.keySet().forEach(b::suggest); return b.buildFuture(); })
                                        .executes(ctx -> {
                                            State.City c = state.cities.get(StringArgumentType.getString(ctx, "race"));
                                            if (c == null) return 0;
                                            BlockPos to = Cities.plaza(c);
                                            // к боссу переносим на край арены, а не ему на голову
                                            if (StringArgumentType.getString(ctx, "race").startsWith("lair_")) to = to.offset(0, 0, 11);
                                            teleport(ctx.getSource().getPlayerOrException(), to);
                                            return 1;
                                        })))
                        .then(Commands.literal("quest").executes(ctx -> quest(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("done").executes(ctx -> done(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("spare").executes(ctx -> spare(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("tribute").executes(ctx -> tribute(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("buy").executes(ctx -> buy(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("fine").executes(ctx -> fine(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("bye").executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            talks.remove(p.getUUID());
                            info(p, "Разговор окончен.");
                            return 1;
                        }))));
    }

    private int capital(CommandSourceStack source, String race) {
        if (!Metropolis.great(race)) {
            source.sendFailure(Component.literal("Великие столицы: human, elf, dwarf, demon, kitsune"));
            return 0;
        }
        State.City old = state.cities.get(race);
        if (old != null && old.r >= Metropolis.R) {
            source.sendFailure(Component.literal("Уже великая: /dnd tp " + race));
            return 0;
        }
        state.cities.remove(race);
        int built = city(source, race, true);
        if (built == 0 && old != null) state.cities.put(race, old);
        return built;
    }

    private int city(CommandSourceStack source, String raceId, boolean capital) {
        Config.Race race = config.races.get(raceId);
        ServerLevel level = source.getLevel();
        if (race == null || level.dimension() != Level.OVERWORLD) {
            source.sendFailure(Component.literal("Только в обычном мире. Расы: " + String.join(", ", config.races.keySet())));
            return 0;
        }
        String key = capital ? raceId : raceId + "_village";
        if (state.cities.containsKey(key)) {
            source.sendFailure(Component.literal("Уже построено: /dnd tp " + key));
            return 0;
        }
        BlockPos here = BlockPos.containing(source.getPosition());
        boolean great = capital && Metropolis.great(raceId);
        int radius = great ? Metropolis.R : Cities.radius(capital);
        BlockPos origin = switch (great ? "land" : race.place) {
            case "under" -> new BlockPos(here.getX(), -40, here.getZ());
            case "sky" -> new BlockPos(here.getX(), 180, here.getZ());
            default -> here.offset(0, -1, radius + 5);
        };
        if (Build.tooClose(origin, radius)) {
            source.sendFailure(Component.literal("Слишком близко к другой постройке. Отойди подальше."));
            return 0;
        }
        Cities.build(level, origin, raceId, race, capital);
        Cities.populate(level, origin, raceId, race, capital);
        State.City c = new State.City();
        c.x = origin.getX(); c.y = origin.getY(); c.z = origin.getZ();
        c.jailZ = Cities.jailDistance(capital);
        c.jailX = Cities.jailX(capital);
        c.r = radius;
        state.cities.put(key, c);
        if (great) Metropolis.start(level, origin, raceId);
        state.save(source.getServer());
        source.sendSuccess(() -> Component.literal((capital ? race.city : race.village) + ": построено. Перенестись: /dnd tp " + key), false);
        return 1;
    }

    /** Ближайший к игроку город или поселение расы. */
    private String nearestSettlement(ServerPlayer player, String raceId) {
        String best = null;
        double bestDistance = Double.MAX_VALUE;
        for (String key : List.of(raceId, raceId + "_village")) {
            State.City c = state.cities.get(key);
            if (c == null) continue;
            double d = player.distanceToSqr(c.x, c.y, c.z);
            if (d < bestDistance) { best = key; bestDistance = d; }
        }
        return best;
    }

    /** Преступление засчитывается, только если его кто-то увидел. */
    private void crime(ServerPlayer player, DndNpc victim, boolean murder) {
        Config.Race race = config.races.get(victim.race());
        if (race == null || player.isCreative()) return;
        // налётчики и сборщики долгов - дело королевств, а не городской стражи
        if (victim.role.startsWith("raider:") || victim.role.startsWith("collector:") || victim.role.startsWith("war:")) return;
        String key = player.getStringUUID();
        // с врагом драка не преступление
        if (atWar(player, victim.race()) || !victim.owner.isEmpty()) return;
        Talk current = talks.get(player.getUUID());
        if (current != null && current.npc == victim) talks.remove(player.getUUID());
        // удар рвёт перемирие с враждебным народом
        state.truce.remove(key + "|" + victim.race());
        List<DndNpc> nearby = player.serverLevel().getEntitiesOfClass(DndNpc.class, player.getBoundingBox().inflate(32),
                n -> n.isAlive() && n.race().equals(victim.race()));
        DndNpc witness = nearby.stream().filter(n -> n != victim && n.hasLineOfSight(player)).findFirst().orElse(null);
        // живая жертва тоже свидетель
        if (witness == null && !murder) witness = victim;
        if (witness == null) return;

        boolean isNew = !victim.race().equals(state.wanted.put(key, victim.race()));
        World.addReputation(player, victim.race(), murder ? -25 : -10);
        boolean death = murder && (race.deathForMurder || victim.look() == 7);
        if (death) state.prisoners.put(key + "!death", new State.Prisoner());
        else if (isNew) state.prisoners.remove(key + "!death");
        if (isNew || death) {
            player.sendSystemMessage(Component.literal(witness.getName().getString() + " кричит: СТРАЖА! "
                    + (death ? "Убийца! Смерть чужаку!" : murder ? "Убийство!" : "Нападение!")).withStyle(ChatFormatting.RED));
        }
        talks.remove(player.getUUID());
    }

    private void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) return;
        World.tick(server);
        AutoWorld.tick(server);
        Familiars.tick(server);
        Shops.tick(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String key = player.getStringUUID();
            State.Prisoner prisoner = state.prisoners.get(key);
            if (prisoner != null && server.overworld().getGameTime() >= prisoner.until) release(player);
            if (!player.isCreative() && !player.isSpectator()) {
                Talk talk = talks.get(player.getUUID());
                for (DndNpc npc : player.serverLevel().getEntitiesOfClass(DndNpc.class, player.getBoundingBox().inflate(14),
                        n -> n.look() >= 3 && n.owner.isEmpty() && !n.role.startsWith("war:") && n.mood() == DndNpc.CALM && atWar(player, n.race()))) {
                    // пока с народом идут переговоры, он не нападает
                    if (talk != null && talk.npc.race().equals(npc.race())) {
                        npc.setTarget(null);
                    } else if (npc.hasLineOfSight(player)) {
                        npc.setTarget(player);
                    }
                }
            }
            String raceId = state.wanted.get(key);
            if (raceId == null) continue;
            for (DndNpc guard : player.serverLevel().getEntitiesOfClass(DndNpc.class, player.getBoundingBox().inflate(40),
                    n -> n.isGuard() && n.owner.isEmpty() && n.race().equals(raceId))) {
                guard.clearRestriction();
                guard.setTarget(player);
            }
        }
    }

    private void calmGuards(ServerPlayer player) {
        for (DndNpc guard : player.serverLevel().getEntitiesOfClass(DndNpc.class, player.getBoundingBox().inflate(64), DndNpc::isGuard)) {
            if (guard.getTarget() == player) {
                guard.setTarget(null);
                guard.getNavigation().stop();
            }
        }
    }

    private void arrest(ServerPlayer player, String raceId) {
        String settlement = nearestSettlement(player, raceId);
        if (settlement == null) return;
        State.City c = state.cities.get(settlement);
        calmGuards(player);
        String key = player.getStringUUID();
        state.wanted.remove(key);
        State.Prisoner p = new State.Prisoner();
        p.race = settlement;
        p.until = player.server.overworld().getGameTime() + SENTENCE_TICKS;
        state.prisoners.put(key, p);
        player.setGameMode(GameType.ADVENTURE);
        teleport(player, Cities.jail(c));
        state.save(player.server);
        info(player, "Вас бросили в темницу на 3 минуты. Откупиться: /dnd fine (" + FINE + " серебра)");
    }

    private void release(ServerPlayer player) {
        State.Prisoner p = state.prisoners.remove(player.getStringUUID());
        if (p == null) return;
        player.setGameMode(GameType.SURVIVAL);
        State.City c = state.cities.get(p.race);
        if (c != null) teleport(player, Cities.plaza(c));
        state.save(player.server);
        info(player, "Вас выпустили. Больше не нарушайте.");
    }

    private void teleport(ServerPlayer player, BlockPos pos) {
        player.teleportTo(player.server.overworld(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
    }

    private int fine(ServerPlayer player) {
        if (!state.prisoners.containsKey(player.getStringUUID())) {
            info(player, "Вы не в темнице.");
            return 0;
        }
        if (!pay(player, FINE)) return 0;
        release(player);
        return 1;
    }

    private boolean pay(ServerPlayer player, int price) {
        return Rpg.take(player, price);
    }

    void start(ServerPlayer player, DndNpc npc) {
        Config.Race race = config.races.get(npc.race());
        if (race == null) return;
        if (npc.race().equals(state.wanted.get(player.getStringUUID()))) {
            info(player, "С преступником здесь не разговаривают.");
            return;
        }
        if (npc.role.startsWith("war:") || !Kingdoms.audience(player, npc)) return;
        Talk old = talks.get(player.getUUID());
        if (old != null && old.npc == npc) return;
        Talk talk = new Talk();
        talk.npc = npc;
        talk.race = race;
        talk.history = state.memory.computeIfAbsent(npc.getStringUUID() + player.getStringUUID(), k -> new ArrayList<>());
        talks.put(player.getUUID(), talk);
        if (npc.getTarget() == player) npc.setTarget(null);
        button(player, "[Задание]", "/dnd quest");
        Shops.buttons(player, npc);
        Academy.buttons(player, npc);
        if (npc.role.equals("adventurer") && npc.owner.isEmpty()) button(player, "[Нанять в отряд: 30 серебра]", "/dnd hire");
        if (npc.role.equals("guildmaster") || npc.role.equals("receptionist")) button(player, "[Гильдия]", "/dnd join");
        if (npc.mood() != DndNpc.CALM) button(player, "[Пощадить]", "/dnd spare");
        else if (atWar(player, npc.race())) button(player, "[Заплатить дань: 15 серебра]", "/dnd tribute");
        info(player, "Разговор начат. Пишите в чат (клавиша T). Выход: /dnd bye");
        send(player, talk, "(Игрок подходит к тебе. Отреагируй в своём духе и коротко заведи разговор.)");
    }

    private void send(ServerPlayer player, Talk talk, String text) {
        Config.Race r = talk.race;
        StringBuilder system = new StringBuilder()
                .append("Ты персонаж ролевой игры в стиле аниме-фэнтези и DnD внутри Minecraft. Мир: ").append(config.world)
                .append("\nТы: ").append(talk.npc.getName().getString()).append(". ").append(talk.npc.persona)
                .append(Kingdoms.of(talk.npc) != null && War.owns(player, Kingdoms.of(talk.npc))
                        ? " Твой собеседник — твой король, обращайся к нему почтительно." : "")
                .append(talk.npc.owner.isEmpty() ? "" : " Ты спутник в отряде игрока.")
                .append("\nНарод: ").append(r.title).append(". Дом: ").append(r.city).append(", правит ").append(r.ruler)
                .append(". Поселение народа: ").append(r.village).append(".\nЦенности: ").append(r.values).append("\nМанера речи: ").append(r.speech)
                .append("\nОтношение к другим: ").append(r.relations)
                .append("\nИгрока зовут ").append(player.getGameProfile().getName())
                .append(". Говори только по-русски, в роли, 1-3 предложения. Думай своей головой: имей настроение и мнение, ")
                .append("помни прошлое, можешь отказать или дать квест.\nТовары (плата в изумрудах):\n");
        for (int i = 0; i < r.wares.size(); i++) {
            Config.Ware w = r.wares.get(i);
            system.append(i).append(") ").append(w.title).append(" x").append(w.count)
                    .append(", цена ").append(World.price(player, talk.npc.race(), w.item, w.price))
                    .append(", тайный минимум ").append(World.price(player, talk.npc.race(), w.item, w.minPrice)).append('\n');
        }
        if (talk.npc.isGuard()) system.append("Ты стражник и не торгуешь.\n");
        if (talk.npc.mood() != DndNpc.CALM) {
            system.append("Игрок тебя только что победил. Ты ранен, напуган и просишь пощады. Не торгуйся и не угрожай.\n");
        }
        if (atWar(player, talk.npc.race())) {
            system.append("Твой народ враждебен игроку. Соглашайся на мир только за очень убедительные слова, ")
                    .append("тогда добавь в JSON \"peace\":true.\n");
        }
        system.append(World.context(player, talk.npc));
        system.append(Academy.context(talk.npc));
        system.append(Shops.context(talk.npc));
        system.append(Guild.context(player, talk.npc));
        State.Quest q = state.quests.get(player.getStringUUID());
        if (q != null) system.append("У игрока есть задание: ").append(q.text).append(".\n");
        system.append("Уступай в цене только за хорошие доводы и не называй минимум. ")
                .append("Ответь ТОЛЬКО объектом JSON: {\"say\":\"реплика\",\"offer\":номер товара или -1,\"price\":цена}.");

        List<Ai.Msg> request = new ArrayList<>(talk.history);
        request.add(new Ai.Msg("user", text));
        talk.waiting = true;
        MinecraftServer server = player.server;

        Ai.ask(config, system.toString(), request).whenComplete((answer, error) -> server.execute(() -> {
            talk.waiting = false;
            if (talks.get(player.getUUID()) != talk) return;
            if (error != null) {
                System.err.println("[dndmod] " + error);
                info(player, "Нейросеть не отвечает. Проверь, что Ollama запущена (подробности в логе игры).");
                return;
            }
            talk.history.add(new Ai.Msg("user", text));
            talk.history.add(new Ai.Msg("assistant", answer));
            while (talk.history.size() > 20) talk.history.subList(0, 2).clear();
            show(player, talk, answer);
        }));
    }

    private void show(ServerPlayer player, Talk talk, String answer) {
        String say = answer;
        int offer = -1;
        int price = 0;
        try {
            JsonObject o = JsonParser.parseString(
                    answer.substring(answer.indexOf('{'), answer.lastIndexOf('}') + 1)).getAsJsonObject();
            say = o.get("say").getAsString();
            offer = o.get("offer").getAsInt();
            price = o.get("price").getAsInt();
            if (o.has("peace") && o.get("peace").getAsBoolean() && atWar(player, talk.npc.race())) {
                makePeace(player, talk.npc.race());
            }
        } catch (RuntimeException ignored) {
            // модель ответила не по формату: показываем текст как есть
        }
        player.sendSystemMessage(Component.literal(talk.npc.getName().getString() + ": ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(say).withStyle(ChatFormatting.WHITE)));
        if (!talk.npc.isGuard() && offer >= 0 && offer < talk.race.wares.size()) {
            Config.Ware w = talk.race.wares.get(offer);
            talk.offer = w;
            talk.offerPrice = Math.max(World.price(player, talk.npc.race(), w.item, w.minPrice),
                    Math.min(price, World.price(player, talk.npc.race(), w.item, w.price) * 2));
            player.sendSystemMessage(Component.literal("[Купить: " + w.title + " x" + w.count + " за " + talk.offerPrice + " серебра]")
                    .withStyle(s -> s.withColor(ChatFormatting.GREEN)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/dnd buy"))));
        }
    }

    private int buy(ServerPlayer player) {
        Talk talk = talks.get(player.getUUID());
        if (talk == null || talk.offer == null) {
            info(player, "Сейчас вам ничего не предлагают.");
            return 0;
        }
        if (!Kingdoms.mayBuy(player, talk.npc) || !pay(player, talk.offerPrice)) return 0;
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(talk.offer.item));
        player.getInventory().placeItemBackInInventory(new ItemStack(item, talk.offer.count));
        info(player, "Сделка совершена!");
        Kingdoms.sale(player, talk.npc, talk.offerPrice);
        state.demand.merge(talk.npc.race() + "|" + talk.offer.item, 1, Integer::sum);
        talk.offer = null;
        return 1;
    }

    private static void button(ServerPlayer player, String label, String command) {
        player.sendSystemMessage(Component.literal(label).withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))));
    }

    private static void info(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.YELLOW));
    }
}
