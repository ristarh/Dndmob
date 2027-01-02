package ru.dnd;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.*;

import static ru.dnd.Build.set;

/** Война: армии под знамёнами, конница, приказы, пленные, флаги, оккупация, диверсии и революции. */
class War {
    private static final int FOLLOW = 0, CHARGE = 1, HOLD = 2;
    private static final int INFANTRY_COST = 5, CAVALRY_COST = 15;       // серебро

    private static class Soldier {
        DndNpc npc;
        Horse horse;
        int row, column;
        boolean rolled;
        double holdX, holdZ;
        boolean archer;
    }

    private static class Battle {
        UUID player;
        Kingdoms.K enemy;
        boolean revolt;
        final List<Soldier> mine = new ArrayList<>(), foes = new ArrayList<>();
        final List<DndNpc> captives = new ArrayList<>();
        int order = FOLLOW, age, captured, over, mineTotal, foeTotal;
        double x, z, dirX, dirZ;
        ServerBossEvent bar;
        DndNpc king;
        final List<Siege> engines = new ArrayList<>();
    }

    private static final Map<UUID, Battle> battles = new HashMap<>();
    private static final Set<String> inside = new HashSet<>();
    private static final Random random = new Random();

    static boolean busy() { return !battles.isEmpty(); }

    private static Kingdoms.Realm realm() { return Kingdoms.realm(); }

    private static String key(ServerPlayer p, Kingdoms.K k) { return p.getStringUUID() + "|" + k.id; }

    private static String me(ServerPlayer p) { return "me:" + p.getStringUUID(); }

    /** Игрок сам владеет этим королевством? */
    static boolean owns(ServerPlayer p, Kingdoms.K k) { return me(p).equals(realm().occupied.get(k.id)); }

    // ---------- цвета и знамёна ----------
    private static int color(String side) {
        return switch (side) {
            case "valheim" -> 0x2E4FB8;
            case "silvania" -> 0x2F8F3A;
            case "kharzum" -> 0xC2721E;
            case "asphodel" -> 0xB01E1E;
            case "tengu" -> 0x7B2FA8;
            case "atlantis" -> 0x17A6B5;
            default -> 0xE8C84A;
        };
    }

    private static ItemStack banner(String side) {
        return new ItemStack(switch (side) {
            case "valheim" -> Items.BLUE_BANNER;
            case "silvania" -> Items.GREEN_BANNER;
            case "kharzum" -> Items.ORANGE_BANNER;
            case "asphodel" -> Items.RED_BANNER;
            case "tengu" -> Items.PURPLE_BANNER;
            case "atlantis" -> Items.CYAN_BANNER;
            default -> Items.YELLOW_BANNER;
        });
    }

    private static Block wool(String side) {
        return switch (side) {
            case "valheim" -> Blocks.BLUE_WOOL;
            case "silvania" -> Blocks.GREEN_WOOL;
            case "kharzum" -> Blocks.ORANGE_WOOL;
            case "asphodel" -> Blocks.RED_WOOL;
            case "tengu" -> Blocks.PURPLE_WOOL;
            case "atlantis" -> Blocks.CYAN_WOOL;
            default -> Blocks.YELLOW_WOOL;
        };
    }

    /** Большой флаг в центре столицы. */
    static void flag(ServerLevel level, Kingdoms.K k, String owner) {
        State.City c = DndMod.instance.state.cities.get(k.race);
        if (c == null) return;
        String side = owner.startsWith("me:") ? "me" : owner;
        BlockPos base = new BlockPos(c.x - 6, c.y + 1, c.z - 6);
        level.getChunk(base.getX() >> 4, base.getZ() >> 4);
        level.getChunk((base.getX() + 9) >> 4, base.getZ() >> 4);
        for (int y = 0; y < 20; y++) set(level, base.above(y), Blocks.STRIPPED_DARK_OAK_LOG);
        set(level, base.above(20), Blocks.GOLD_BLOCK);
        for (int x = 1; x <= 9; x++) for (int y = 13; y <= 19; y++) {
            boolean stripe = side.equals("me") ? x == 4 || y == 16 : y == 16;
            set(level, base.offset(x, y, 0), stripe ? Blocks.WHITE_WOOL : wool(side));
        }
    }

    // ---------- армия ----------
    private static int ground(ServerLevel level, double x, double z) {
        level.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
    }

    private static Integer street;                 // высота улиц на время городского боя

    private static int spot(ServerLevel level, double x, double z) {
        if (street != null) {
            for (int y = street; y < street + 5; y++) {
                BlockPos at = BlockPos.containing(x, y, z);
                if (level.getBlockState(at).getCollisionShape(level, at).isEmpty()
                        && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()) return y;
            }
        }
        return ground(level, x, z);
    }

    private static Soldier soldier(ServerLevel level, String side, String race, double x, double z, boolean cavalry, int number) {
        int y = spot(level, x, z);
        boolean officer = number % 25 == 0;
        DndNpc npc = Build.person(level, BlockPos.containing(x, y, z), race, 3 + number % 2, "", "war:" + side, 0);
        if (npc == null) return null;
        npc.setCustomName(Component.literal(officer ? "Знаменосец" : side.equals("me") ? "Боец" : "Вражеский боец"));
        npc.setCustomNameVisible(false);
        npc.drill();
        npc.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(70);
        npc.setHealth(70);
        ItemStack chest = new ItemStack(Items.LEATHER_CHESTPLATE), legs = new ItemStack(Items.LEATHER_LEGGINGS);
        chest.set(DataComponents.DYED_COLOR, new DyedItemColor(color(side), false));
        legs.set(DataComponents.DYED_COLOR, new DyedItemColor(color(side), false));
        npc.setItemSlot(EquipmentSlot.CHEST, chest);
        npc.setItemSlot(EquipmentSlot.LEGS, legs);
        npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(cavalry ? Items.IRON_AXE : Items.IRON_SWORD));
        npc.setItemSlot(EquipmentSlot.HEAD, officer ? banner(side) : new ItemStack(Items.IRON_HELMET));
        for (EquipmentSlot slot : EquipmentSlot.values()) npc.setDropChance(slot, 0);
        Soldier s = new Soldier();
        s.npc = npc;
        // задние ряды - лучники
        s.archer = !cavalry && !officer && number % 4 == 1;
        if (s.archer) npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        if (cavalry) {
            Horse horse = EntityType.HORSE.create(level);
            if (horse != null) {
                horse.moveTo(x, y, z, npc.getYRot(), 0);
                horse.setTamed(true);
                horse.addTag("dndwar");
                level.addFreshEntity(horse);
                npc.startRiding(horse, true);
                s.horse = horse;
            }
        }
        return s;
    }

    /** Строй: 20 в ряд, конница по краям первых рядов. */
    private static void army(ServerLevel level, List<Soldier> into, String side, String race, int count,
                             double x, double z, double dirX, double dirZ) {
        int cavalry = street == null ? count / 4 : 0;
        for (int i = 0; i < count; i++) {
            int row = i / 20, column = i % 20;
            boolean rider = i < cavalry * 4 && (column < 2 || column >= 18 || row == 0 && i % 2 == 0);
            double sx = x - dirX * row * 2 - dirZ * (column - 9.5) * 1.8;
            double sz = z - dirZ * row * 2 + dirX * (column - 9.5) * 1.8;
            Soldier s = soldier(level, side, race, sx, sz, rider, i);
            if (s == null) continue;
            s.row = row;
            s.column = column;
            s.holdX = sx;
            s.holdZ = sz;
            float yaw = (float) Math.toDegrees(Math.atan2(-dirX, dirZ));
            s.npc.setYRot(yaw);
            s.npc.yHeadRot = yaw;
            s.npc.yBodyRot = yaw;
            into.add(s);
        }
    }

    private static String race(Kingdoms.K k) { return k == Kingdoms.K.ATLANTIS ? "elf" : k.race; }

    private static void start(ServerPlayer p, Kingdoms.K k, int mine, int foes, boolean revolt, double dirX, double dirZ) {
        ServerLevel level = p.serverLevel();
        Battle b = new Battle();
        b.player = p.getUUID();
        b.enemy = k;
        b.revolt = revolt;
        b.x = p.getX();
        b.z = p.getZ();
        b.dirX = dirX;
        b.dirZ = dirZ;
        army(level, b.mine, "me", "human", mine, p.getX() - dirX * 3, p.getZ() - dirZ * 3, dirX, dirZ);
        army(level, b.foes, k.id, race(k), foes, p.getX() + dirX * 40, p.getZ() + dirZ * 40, -dirX, -dirZ);
        b.mineTotal = Math.max(1, b.mine.size());
        b.foeTotal = Math.max(1, b.foes.size());
        b.bar = new ServerBossEvent(Component.literal("Битва за " + k.title), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        b.bar.addPlayer(p);
        battles.put(p.getUUID(), b);
        if (street == null) {
            // у защитников свои катапульты
            engine(level, b, Siege.CATAPULT, k.id, 52, -10);
            engine(level, b, Siege.CATAPULT, k.id, 52, 10);
        }
        level.playSound(null, p.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.PLAYERS, 8f, 1f);
        Kingdoms.say(p, (revolt ? "РЕВОЛЮЦИЯ! " : "К БОЮ! ") + b.mine.size() + " против " + b.foes.size() + ". Командуй:", ChatFormatting.GOLD);
        orders(p);
    }

    private static void orders(ServerPlayer p) {
        Kingdoms.button(p, "[В АТАКУ!]", "/war charge");
        Kingdoms.button(p, "[За мной]", "/war follow");
        Kingdoms.button(p, "[Держать строй]", "/war hold");
        Kingdoms.button(p, "[Отступаем]", "/war retreat");
        Kingdoms.button(p, "[Катапульта: 30 зол.]", "/war siege catapult");
        Kingdoms.button(p, "[Таран: 20 зол.]", "/war siege ram");
        Kingdoms.button(p, "[Осадная башня: 40 зол.]", "/war siege tower");
    }

    private static int attack(ServerPlayer p, Kingdoms.K k, int count) {
        State.City c = DndMod.instance.state.cities.get(k.race);
        if (c == null) {
            Kingdoms.say(p, "Столица ещё не построена.", ChatFormatting.YELLOW);
            return 0;
        }
        if (battles.containsKey(p.getUUID()) || p.isSpectator() || p.serverLevel() != p.server.overworld()) return 0;
        if (owns(p, k)) {
            Kingdoms.say(p, k.title + " уже твоя.", ChatFormatting.YELLOW);
            return 0;
        }
        double dx = c.x - p.getX(), dz = c.z - p.getZ(), away = Math.hypot(dx, dz);
        if (away < c.r + 15 || away > c.r + 180) {
            Kingdoms.say(p, "Собирай войско за стенами: от " + (c.r + 15) + " до " + (c.r + 180) + " блоков от центра столицы (сейчас "
                    + (int) away + ").", ChatFormatting.YELLOW);
            return 0;
        }
        int cavalry = count / 4;
        int cost = (count - cavalry) * INFANTRY_COST + cavalry * CAVALRY_COST;
        if (!Rpg.take(p, cost)) return 0;
        String plot = realm().sabotage.getOrDefault(key(p, k), "");
        int foes = count * 3 / 4;
        if (plot.contains("supplies")) foes = foes * 3 / 4;
        if (plot.contains("revolt")) foes = foes * 7 / 10;
        int traitors = plot.contains("bribe") ? foes / 5 : 0;
        realm().sabotage.remove(key(p, k));
        Kingdoms.say(p, "Наём обошёлся в " + Kingdoms.money(cost), ChatFormatting.GOLD);
        start(p, k, count + traitors, foes - traitors, false, dx / away, dz / away);
        return 1;
    }

    private static int order(ServerPlayer p, int order) {
        Battle b = battles.get(p.getUUID());
        if (b == null || b.over > 0) return 0;
        b.order = order;
        if (order == HOLD) {
            for (Soldier s : b.mine) {
                s.holdX = s.npc.getX();
                s.holdZ = s.npc.getZ();
            }
        }
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.PLAYERS, 4f, order == CHARGE ? 1.2f : 0.8f);
        return 1;
    }

    // ---------- восстание изнутри ----------
    private static int agitate(ServerPlayer p, Kingdoms.K k) {
        if (owns(p, k)) return 0;
        State.City c = DndMod.instance.state.cities.get(k.race);
        if (c == null || Math.hypot(c.x - p.getX(), c.z - p.getZ()) > c.r) {
            Kingdoms.say(p, "Народ мутят в самой столице: приди в неё.", ChatFormatting.YELLOW);
            return 0;
        }
        int now = realm().discontent.getOrDefault(key(p, k), 0);
        if (now < 100) {
            if (!Rpg.take(p, 200)) return 0;
            now = Math.min(100, now + 25 + random.nextInt(15));
            realm().discontent.put(key(p, k), now);
            if (random.nextInt(5) == 0) {
                World.addReputation(p, k.race, -15);
                Kingdoms.say(p, "Тебя заметил королевский шпион. Репутация -15.", ChatFormatting.RED);
            }
        }
        Kingdoms.say(p, "Недовольство в " + k.title + ": " + now + "/100", ChatFormatting.LIGHT_PURPLE);
        if (now >= 100) Kingdoms.button(p, "[ПОДНЯТЬ ВОССТАНИЕ!]", "/war uprising " + k.id);
        else Kingdoms.button(p, "[Ещё листовок и речей: 20 зол.]", "/war agitate " + k.id);
        return 1;
    }

    private static int uprising(ServerPlayer p, Kingdoms.K k) {
        State.City c = DndMod.instance.state.cities.get(k.race);
        if (c == null || owns(p, k) || battles.containsKey(p.getUUID()) || p.isSpectator()
                || realm().discontent.getOrDefault(key(p, k), 0) < 100) return 0;
        double dx = c.x - p.getX(), dz = c.z - p.getZ(), d = Math.hypot(dx, dz);
        if (d > c.r) {
            Kingdoms.say(p, "Восстание начинается в столице.", ChatFormatting.YELLOW);
            return 0;
        }
        if (d < 1) { dx = 0; dz = -1; d = 1; }
        realm().discontent.remove(key(p, k));
        ServerLevel level = p.serverLevel();
        // мирный правитель уходит с площади: теперь он на поле боя
        level.getEntitiesOfClass(DndNpc.class, p.getBoundingBox().inflate(120), n -> n.role.equals("king:" + k.id)).forEach(DndNpc::discard);
        realm().kings.add(k.id);
        street = c.y + 1;
        start(p, k, 60, 35, false, dx / d, dz / d);
        Battle b = battles.get(p.getUUID());
        double kx = p.getX() + dx / d * 30, kz = p.getZ() + dz / d * 30;
        Soldier king = soldier(level, k.id, race(k), kx, kz, false, 3);
        if (king != null) {
            king.archer = false;
            king.holdX = kx;
            king.holdZ = kz;
            king.npc.setCustomName(Component.literal(k.king).withStyle(ChatFormatting.GOLD));
            king.npc.setCustomNameVisible(true);
            king.npc.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
            king.npc.getAttribute(Attributes.MAX_HEALTH).setBaseValue(250);
            king.npc.getAttribute(Attributes.SCALE).setBaseValue(1.4);
            king.npc.setHealth(250);
            king.rolled = true;
            b.foes.add(king);
            b.king = king.npc;
        }
        street = null;
        b.order = CHARGE;
        Kingdoms.say(p, "ВОССТАНИЕ! Свергни: " + k.king, ChatFormatting.RED);
        return 1;
    }

    // ---------- бой ----------
    private static boolean fighting(Soldier s) { return s.npc.isAlive() && s.npc.mood() == DndNpc.CALM; }

    private static void think(Battle b, ServerPlayer p, Soldier s, List<Soldier> enemies, boolean ours) {
        DndNpc npc = s.npc;
        int order = ours ? b.order : b.order == CHARGE || b.age > 600 || b.revolt ? CHARGE : HOLD;
        double reach = order == CHARGE ? 96 : order == HOLD ? 6 : 10;
        if (!ours && order == HOLD) reach = 24;
        if (s.archer) reach = Math.max(reach, 32);
        DndNpc foe = null;
        double best = reach * reach;
        for (Soldier e : enemies) {
            if (!fighting(e)) continue;
            double d = npc.distanceToSqr(e.npc);
            if (d < best) { best = d; foe = e.npc; }
        }
        if (foe != null && s.archer && npc.distanceToSqr(foe) > 16) {
            // стреляет с места, в рукопашную не лезет
            npc.setTarget(null);
            npc.getNavigation().stop();
            npc.getLookControl().setLookAt(foe, 60, 60);
            if (b.age % 40 < 10 && npc.hasLineOfSight(foe)) shoot(npc, foe.position().add(0, 1, 0), npc.getEyePosition());
            return;
        }
        if (foe != null) {
            npc.setTarget(foe);
            return;
        }
        if (!ours && p != null && !p.isCreative() && !p.isSpectator() && npc.distanceToSqr(p) < 100) {
            npc.setTarget(p);
            return;
        }
        npc.setTarget(null);
        double x = s.holdX, z = s.holdZ;
        if (ours && order != HOLD && p != null) {
            double yaw = Math.toRadians(p.getYRot());
            double fx = -Math.sin(yaw), fz = Math.cos(yaw);
            x = p.getX() - fx * (3 + s.row * 2) - fz * (s.column - 9.5) * 1.8;
            z = p.getZ() - fz * (3 + s.row * 2) + fx * (s.column - 9.5) * 1.8;
        }
        if (npc.distanceToSqr(x, npc.getY(), z) > 6 && npc.getNavigation().isDone()) {
            npc.getNavigation().moveTo(x, ground(p.serverLevel(), x, z), z, order == CHARGE ? 1.3 : 1.1);
        }
    }

    private static void shoot(DndNpc archer, net.minecraft.world.phys.Vec3 target, net.minecraft.world.phys.Vec3 from) {
        Arrow arrow = new Arrow(archer.level(), archer, new ItemStack(Items.ARROW), null);
        arrow.setPos(from.x, from.y, from.z);
        double dx = target.x - from.x, dz = target.z - from.z;
        arrow.shoot(dx, target.y - from.y + Math.hypot(dx, dz) * 0.14, dz, 1.6f, 5f);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        archer.level().addFreshEntity(arrow);
        archer.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    // ---------- осадные орудия ----------
    private static Siege engine(ServerLevel level, Battle b, int kind, String side, double forward, double across) {
        double x = b.x + b.dirX * forward - b.dirZ * across, z = b.z + b.dirZ * forward + b.dirX * across;
        double dir = side.equals("me") ? 1 : -1;
        Siege e = Siege.spawn(level, kind, side, x, spot(level, x, z), z, (float) Math.toDegrees(Math.atan2(-b.dirX * dir, b.dirZ * dir)));
        if (e != null) b.engines.add(e);
        return e;
    }

    private static int siege(ServerPlayer p, String kind) {
        Battle b = battles.get(p.getUUID());
        if (b == null || b.over > 0) return 0;
        int type = kind.equals("ram") ? Siege.RAM : kind.equals("tower") ? Siege.TOWER : Siege.CATAPULT;
        int cost = type == Siege.CATAPULT ? 300 : type == Siege.RAM ? 200 : 400;
        long same = b.engines.stream().filter(e -> e.side.equals("me") && e.kind() == type).count();
        if (same >= 4 || !Rpg.take(p, cost)) return 0;
        double across = type == Siege.CATAPULT ? (same % 2 == 0 ? -1 : 1) * (8 + same * 4) : type == Siege.RAM ? same * 6 : -20 - same * 7;
        engine(p.serverLevel(), b, type, "me", type == Siege.CATAPULT ? -12 : 4, across);
        return 1;
    }

    private static DndNpc target(List<Soldier> enemies) {
        List<Soldier> alive = enemies.stream().filter(War::fighting).toList();
        return alive.isEmpty() ? null : alive.get(random.nextInt(alive.size())).npc;
    }

    private static void engines(Battle b) {
        for (Siege e : b.engines) {
            if (!e.isAlive()) continue;
            boolean ours = e.side.equals("me");
            DndNpc foe = target(ours ? b.foes : b.mine);
            if (foe == null) continue;
            if (e.kind() == Siege.CATAPULT && (b.age + e.getId() * 17) % 120 == 0 && e.distanceToSqr(foe) > 100) {
                e.throwAt(foe.position());
            } else if (e.kind() == Siege.RAM || e.kind() == Siege.TOWER) {
                if (b.order == CHARGE) e.roll(b.x + b.dirX * 70, b.z + b.dirZ * 70);
                // стрелки на верхней площадке башни
                if (e.kind() == Siege.TOWER && b.age % 25 == 0 && e.distanceToSqr(foe) < 40 * 40) {
                    for (Soldier s : b.mine) {
                        if (!s.archer || !fighting(s)) continue;
                        shoot(s.npc, foe.position().add(0, 1, 0), e.position().add(0, 11, 0));
                        break;
                    }
                }
            }
        }
    }

    /** Раненый может бросить оружие и сдаться. */
    private static void check(Battle b, Soldier s, boolean ours) {
        DndNpc npc = s.npc;
        if (!npc.isAlive()) {
            if (s.horse != null) { s.horse.discard(); s.horse = null; }
            return;
        }
        boolean gaveUp = npc.mood() != DndNpc.CALM;
        if (!gaveUp && !s.rolled && npc.getHealth() < npc.getMaxHealth() * 0.3f) {
            s.rolled = true;
            gaveUp = random.nextInt(3) == 0;
        }
        if (gaveUp && !b.captives.contains(npc)) {
            npc.stopRiding();
            if (s.horse != null) { s.horse.discard(); s.horse = null; }
            npc.surrender();
            npc.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            b.captives.add(npc);
            if (!ours) b.captured++;
        }
    }

    private static void run(Battle b, ServerPlayer p) {
        if (b.over > 0) {
            if (++b.over > 400) {
                clear(b);
                battles.remove(b.player);
            }
            return;
        }
        b.age++;
        engines(b);
        // каждый боец думает раз в 10 тиков, по очереди
        for (List<Soldier> side : List.of(b.mine, b.foes)) {
            boolean ours = side == b.mine;
            for (int i = b.age % 10; i < side.size(); i += 10) {
                Soldier s = side.get(i);
                // раненый не уходит из списка, пока не сдался или не погиб
                check(b, s, ours);
                if (fighting(s) && !b.captives.contains(s.npc)) think(b, p, s, ours ? b.foes : b.mine, ours);
            }
        }
        if (b.age % 20 != 0) return;
        long mine = b.mine.stream().filter(War::fighting).count(), foes = b.foes.stream().filter(War::fighting).count();
        b.bar.setName(Component.literal("Битва за " + b.enemy.title + ": наши " + mine + " — враги " + foes + ", пленных " + b.captured));
        b.bar.setProgress((float) Math.min(1, foes / (double) b.foeTotal));
        if (b.king != null && (!b.king.isAlive() || b.king.mood() != DndNpc.CALM)) finish(b, p, true);
        else if (foes <= b.foeTotal / 20) finish(b, p, true);
        else if (mine <= b.mineTotal / 20 || b.age > 12000) finish(b, p, false);
    }

    private static void finish(Battle b, ServerPlayer p, boolean victory) {
        if (b.over > 0) return;
        b.over = 1;
        b.bar.removeAllPlayers();
        Kingdoms.K k = b.enemy;
        for (List<Soldier> side : List.of(b.mine, b.foes)) {
            for (Soldier s : side) {
                if (fighting(s)) {
                    s.npc.setTarget(null);
                    s.npc.getNavigation().stop();
                }
            }
        }
        ServerLevel level = p.serverLevel();
        if (victory && b.king != null) {
            realm().kings.remove(k.id);
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Да здравствует король!").withStyle(ChatFormatting.GOLD)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(k.title + " теперь твоя")));
        }
        if (victory) {
            realm().occupied.put(k.id, me(p));
            realm().unrest.put(k.id, b.revolt ? 30 : 10);
            flag(level, k, me(p));
            if (!b.revolt) {
                World.addReputation(p, k.race, -40);
                for (Kingdoms.K other : Kingdoms.K.values()) {
                    if (other != k) World.addReputation(p, other.race, Kingdoms.relation(other, k) < 0 ? 15 : -10);
                }
            }
            if (b.captured > 0) realm().captives.merge(key(p, k), b.captured, Integer::sum);
            level.playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 2f, 1f);
            Kingdoms.say(p, "ПОБЕДА! " + k.title + " под твоим флагом. Пленных: " + b.captured, ChatFormatting.GOLD);
            if (b.captured > 0) prisoners(p, k);
            Kingdoms.button(p, "[Управлять землёй]", "/war rule " + k.id);
        } else {
            if (b.king != null) realm().kings.remove(k.id);
            if (b.revolt) {
                realm().occupied.remove(k.id);
                flag(level, k, k.id);
            }
            Kingdoms.say(p, "ПОРАЖЕНИЕ. " + k.title + " устояла.", ChatFormatting.DARK_RED);
        }
        DndMod.instance.state.save(p.server);
    }

    private static void clear(Battle b) {
        b.bar.removeAllPlayers();
        b.engines.forEach(e -> e.discard());
        for (List<Soldier> side : List.of(b.mine, b.foes)) {
            for (Soldier s : side) {
                if (s.horse != null) s.horse.discard();
                if (s.npc.isAlive()) s.npc.discard();
            }
        }
    }

    // ---------- пленные, власть, диверсии ----------
    private static void prisoners(ServerPlayer p, Kingdoms.K k) {
        int n = realm().captives.getOrDefault(key(p, k), 0);
        if (n == 0) return;
        Kingdoms.say(p, "Пленные " + k.title + ": " + n, ChatFormatting.YELLOW);
        Kingdoms.button(p, "[Взять выкуп: " + Kingdoms.money(n * 20) + "]", "/war ransom " + k.id);
        Kingdoms.button(p, "[Отпустить с миром]", "/war release " + k.id);
    }

    private static int captives(ServerPlayer p, Kingdoms.K k, boolean ransom) {
        Integer n = realm().captives.remove(key(p, k));
        if (n == null) return 0;
        if (ransom) {
            Rpg.give(p, n * 20);
            World.addReputation(p, k.race, -5);
            Kingdoms.say(p, "Выкуп получен.", ChatFormatting.GOLD);
        } else {
            World.addReputation(p, k.race, Math.min(40, n / 2 + 5));
            realm().unrest.merge(k.id, -20, Integer::sum);
            Kingdoms.say(p, "Пленные отпущены. Народ это оценил.", ChatFormatting.GREEN);
        }
        return 1;
    }

    private static int rule(ServerPlayer p, Kingdoms.K k) {
        if (!owns(p, k)) {
            Kingdoms.say(p, k.title + " тебе не принадлежит.", ChatFormatting.YELLOW);
            return 0;
        }
        String[] taxes = {"низкий", "обычный", "грабительский"};
        Kingdoms.say(p, "— Власть над " + k.title + " — бунт " + realm().unrest.getOrDefault(k.id, 0) + "/100, налог "
                + taxes[realm().taxLevel.getOrDefault(k.id, 1)] + ", гарнизон стоит 10 зол. в день", ChatFormatting.GOLD);
        for (int i = 0; i < 3; i++) Kingdoms.button(p, "[Налог " + taxes[i] + ": " + (new int[]{10, 20, 40})[i] + " зол. в день]", "/war tax " + k.id + " " + i);
        Kingdoms.button(p, "[Устроить праздник, 30 зол.: бунт -40]", "/war feast " + k.id);
        prisoners(p, k);
        return 1;
    }

    private static int sabotage(ServerPlayer p, Kingdoms.K k, String kind) {
        int cost = switch (kind) { case "supplies" -> 300; case "bribe" -> 600; case "revolt" -> 500; default -> 0; };
        if (cost == 0 || owns(p, k)) return 0;
        if (realm().sabotage.getOrDefault(key(p, k), "").contains(kind)) {
            Kingdoms.say(p, "Это уже сделано.", ChatFormatting.YELLOW);
            return 0;
        }
        if (!Rpg.take(p, cost)) return 0;
        if (random.nextInt(10) < 3) {
            World.addReputation(p, k.race, -20);
            Kingdoms.say(p, "Диверсанта поймали! Деньги пропали, репутация -20.", ChatFormatting.RED);
            return 0;
        }
        if (kind.equals("revolt") && realm().occupied.containsKey(k.id)) {
            realm().unrest.merge(k.id, 50, Integer::sum);
            Kingdoms.say(p, "Агитаторы мутят народ против захватчиков.", ChatFormatting.GREEN);
            return 1;
        }
        realm().sabotage.merge(key(p, k), kind + " ", String::concat);
        Kingdoms.say(p, switch (kind) {
            case "supplies" -> "Склады сожжены: защитников будет на четверть меньше.";
            case "bribe" -> "Офицеры подкуплены: пятая часть гарнизона перейдёт к тебе.";
            default -> "В городе волнения: защитников придёт меньше.";
        }, ChatFormatting.GREEN);
        return 1;
    }

    private static void sabotageMenu(ServerPlayer p, Kingdoms.K k) {
        Kingdoms.say(p, "Тайные дела против " + k.title + " (30% риск):", ChatFormatting.DARK_PURPLE);
        Kingdoms.button(p, "[Поджечь склады: 30 зол.]", "/war sabotage " + k.id + " supplies");
        Kingdoms.button(p, "[Подкупить офицеров: 60 зол.]", "/war sabotage " + k.id + " bribe");
        Kingdoms.button(p, "[Поднять народ: 50 зол.]", "/war sabotage " + k.id + " revolt");
    }

    /** Исход войны двух королевств: победитель поднимает свой флаг. */
    static void conquer(MinecraftServer server, Kingdoms.K a, Kingdoms.K b) {
        Kingdoms.K winner = random.nextBoolean() ? a : b, loser = winner == a ? b : a;
        if (!DndMod.instance.state.cities.containsKey(loser.race)) return;
        String now = realm().occupied.get(loser.id);
        if (now != null && now.startsWith("me:")) return;          // землю игрока без него не отнимают
        realm().occupied.put(loser.id, winner.id);
        realm().unrest.put(loser.id, 10);
        flag(server.overworld(), loser, winner.id);
        news(server, "Вести: " + winner.title + " захватила " + loser.title + "!");
    }

    private static void news(MinecraftServer server, String text) {
        server.getPlayerList().getPlayers().forEach(p -> Kingdoms.say(p, text, ChatFormatting.AQUA));
    }

    static void newDay(MinecraftServer server) {
        Kingdoms.Realm r = realm();
        for (Kingdoms.K k : Kingdoms.K.values()) {
            String owner = r.occupied.get(k.id);
            if (owner == null) continue;
            ServerPlayer p = null;
            int unrest = r.unrest.getOrDefault(k.id, 0);
            if (owner.startsWith("me:")) {
                p = server.getPlayerList().getPlayer(UUID.fromString(owner.substring(3)));
                if (p == null) continue;
                int level = r.taxLevel.getOrDefault(k.id, 1);
                int income = (new int[]{100, 200, 400})[level];
                unrest += (new int[]{-5, 8, 20})[level];
                Rpg.give(p, income);
                Kingdoms.say(p, k.title + ": налоги принесли " + Kingdoms.money(income), ChatFormatting.GOLD);
                if (Rpg.money(p) >= 100 && Rpg.take(p, 100)) {
                    Kingdoms.say(p, k.title + ": гарнизону выплачено 10 зол.", ChatFormatting.GRAY);
                } else {
                    unrest += 30;
                }
                if (unrest >= 70 && unrest < 100) Kingdoms.say(p, k.title + " на грани бунта! /war rule " + k.id, ChatFormatting.RED);
            } else {
                unrest += 10;
            }
            r.unrest.put(k.id, Math.max(0, unrest));
            if (unrest >= 100) revolution(server, k, p);
        }
    }

    private static void revolution(MinecraftServer server, Kingdoms.K k, ServerPlayer owner) {
        State.City c = DndMod.instance.state.cities.get(k.race);
        realm().unrest.put(k.id, 0);
        if (owner != null && c != null && !battles.containsKey(owner.getUUID()) && !owner.isSpectator()
                && owner.serverLevel() == server.overworld()
                && Math.hypot(c.x - owner.getX(), c.z - owner.getZ()) < c.r + 180) {
            double dx = c.x - owner.getX(), dz = c.z - owner.getZ(), d = Math.max(1, Math.hypot(dx, dz));
            start(owner, k, 40, 60, true, dx / d, dz / d);
            return;
        }
        realm().occupied.remove(k.id);
        flag(server.overworld(), k, k.id);
        news(server, "РЕВОЛЮЦИЯ! Народ " + k.title + " сверг захватчиков.");
    }

    private static void tick(MinecraftServer server) {
        for (Battle b : new ArrayList<>(battles.values())) {
            ServerPlayer p = server.getPlayerList().getPlayer(b.player);
            if (p == null || p.serverLevel() != server.overworld()) {
                clear(b);
                battles.remove(b.player);
                continue;
            }
            run(b, p);
        }
        if (server.getTickCount() % 40 != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            for (Kingdoms.K k : Kingdoms.K.values()) {
                State.City c = DndMod.instance.state.cities.get(k.race);
                String owner = realm().occupied.get(k.id);
                if (c == null || owner == null) continue;
                String id = p.getStringUUID() + "|" + k.id;
                if (Math.max(Math.abs(p.getX() - c.x), Math.abs(p.getZ() - c.z)) > c.r) {
                    inside.remove(id);
                } else if (inside.add(id)) {
                    Kingdoms.K master = Kingdoms.of(owner);
                    String who = owner.equals(me(p)) ? "твой флаг" : master != null ? "флаг " + master.title : "флаг другого игрока";
                    flag(p.serverLevel(), k, owner);
                    p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(k.title).withStyle(ChatFormatting.GOLD)));
                    p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Над столицей " + who)));
                }
            }
        }
    }

    // ---------- команды ----------
    private interface Act { int run(ServerPlayer p, Kingdoms.K k); }

    private static RequiredArgumentBuilder<CommandSourceStack, String> name(Act act) {
        return Commands.argument("name", StringArgumentType.word()).suggests((c, b) -> {
            for (Kingdoms.K k : Kingdoms.K.values()) b.suggest(k.id);
            return b.buildFuture();
        }).executes(c -> {
            Kingdoms.K k = Kingdoms.of(StringArgumentType.getString(c, "name"));
            return k == null ? 0 : act.run(c.getSource().getPlayerOrException(), k);
        });
    }

    private static void commands(RegisterCommandsEvent event) {
        var attack = Commands.literal("attack").then(name((p, k) -> attack(p, k, 200))
                .then(Commands.argument("count", IntegerArgumentType.integer(20, 200)).executes(c -> {
                    Kingdoms.K k = Kingdoms.of(StringArgumentType.getString(c, "name"));
                    return k == null ? 0 : attack(c.getSource().getPlayerOrException(), k, IntegerArgumentType.getInteger(c, "count"));
                })));
        var tax = Commands.literal("tax").then(Commands.argument("name", StringArgumentType.word())
                .then(Commands.argument("level", IntegerArgumentType.integer(0, 2)).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Kingdoms.K k = Kingdoms.of(StringArgumentType.getString(c, "name"));
                    if (k == null || !owns(p, k)) return 0;
                    realm().taxLevel.put(k.id, IntegerArgumentType.getInteger(c, "level"));
                    return rule(p, k);
                })));
        event.getDispatcher().register(Commands.literal("war")
                .then(Commands.literal("agitate").then(name(War::agitate)))
                .then(Commands.literal("uprising").then(name(War::uprising)))
                .then(Commands.literal("siege").then(Commands.argument("kind", StringArgumentType.word())
                        .executes(c -> siege(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "kind"))))));
        var sabotage = Commands.literal("sabotage").then(name((p, k) -> { sabotageMenu(p, k); return 1; })
                .then(Commands.argument("kind", StringArgumentType.word()).executes(c -> {
                    Kingdoms.K k = Kingdoms.of(StringArgumentType.getString(c, "name"));
                    return k == null ? 0 : sabotage(c.getSource().getPlayerOrException(), k, StringArgumentType.getString(c, "kind"));
                })));
        event.getDispatcher().register(Commands.literal("war")
                .then(attack).then(tax).then(sabotage)
                .then(Commands.literal("charge").executes(c -> order(c.getSource().getPlayerOrException(), CHARGE)))
                .then(Commands.literal("follow").executes(c -> order(c.getSource().getPlayerOrException(), FOLLOW)))
                .then(Commands.literal("hold").executes(c -> order(c.getSource().getPlayerOrException(), HOLD)))
                .then(Commands.literal("retreat").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Battle b = battles.get(p.getUUID());
                    if (b == null) return 0;
                    finish(b, p, false);
                    return 1;
                }))
                .then(Commands.literal("rule").then(name(War::rule)))
                .then(Commands.literal("ransom").then(name((p, k) -> captives(p, k, true))))
                .then(Commands.literal("release").then(name((p, k) -> captives(p, k, false))))
                .then(Commands.literal("feast").then(name((p, k) -> {
                    if (!owns(p, k) || !Rpg.take(p, 300)) return 0;
                    realm().unrest.put(k.id, Math.max(0, realm().unrest.getOrDefault(k.id, 0) - 40));
                    return rule(p, k);
                })))
                // проверить революцию сразу (только с читами)
                .then(Commands.literal("riot").requires(s -> s.hasPermission(2)).then(name((p, k) -> {
                    if (!owns(p, k)) return 0;
                    revolution(p.server, k, p);
                    return 1;
                }))));
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> commands(event));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        // стрелы не бьют своих
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent event) -> {
            if (event.getEntity() instanceof DndNpc victim && event.getSource().getEntity() instanceof DndNpc attacker
                    && victim.role.startsWith("war:") && victim.role.equals(attacker.role)) event.setCanceled(true);
        });
        // после перезахода недобитые армии не остаются в мире
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (event.loadedFromDisk() && (event.getEntity() instanceof DndNpc npc && npc.role.startsWith("war:")
                    || event.getEntity() instanceof Horse horse && horse.getTags().contains("dndwar"))) {
                event.setCanceled(true);
            }
        });
    }

    static void reset() {
        battles.clear();
        inside.clear();
    }
}
