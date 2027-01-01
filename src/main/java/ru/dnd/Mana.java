package ru.dnd;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

/** Мана: тратится на посохи и приёмы клинков, понемногу восстанавливается. */
class Mana {
    private static final Map<UUID, Float> mana = new HashMap<>();

    private record Later(int tick, Runnable action) {}

    private static final List<Later> queue = new ArrayList<>();
    private static int now;

    static int max(ServerPlayer p) { return 100 + Familiars.rank(p) * 25; }

    private static float get(ServerPlayer p) { return mana.computeIfAbsent(p.getUUID(), id -> (float) max(p)); }

    private static String bar(ServerPlayer p) {
        int max = max(p), value = (int) get(p), full = value * 20 / max;
        return "§bМана " + "|".repeat(full) + "§8" + "|".repeat(20 - full) + "§b " + value + "/" + max;
    }

    /** Списать ману. Если её не хватает, показывает подсказку и возвращает false. */
    static boolean spend(ServerPlayer p, int cost, String what) {
        if (!p.isCreative()) {
            if (get(p) < cost) {
                p.displayClientMessage(Component.literal("§cНе хватает маны (нужно " + cost + "). " + bar(p)), true);
                return false;
            }
            mana.put(p.getUUID(), get(p) - cost);
        }
        p.displayClientMessage(Component.literal("§d" + what + "  " + bar(p)), true);
        return true;
    }

    /** Отложенное действие - из них складывается анимация приёма. */
    static void later(int ticks, Runnable action) { queue.add(new Later(now + ticks, action)); }

    static void tick(MinecraftServer server) {
        now++;
        List<Runnable> due = new ArrayList<>();
        queue.removeIf(l -> {
            if (l.tick > now) return false;
            due.add(l.action);
            return true;
        });
        due.forEach(Runnable::run);
        if (now % 20 != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (get(p) >= max(p)) continue;
            mana.put(p.getUUID(), Math.min(max(p), get(p) + 3));
            var held = p.getMainHandItem().getItem();
            if (held instanceof Magic.Staff || held instanceof Blades.Katana) {
                p.displayClientMessage(Component.literal(bar(p)), true);
            }
        }
    }

    static void reset() {
        mana.clear();
        queue.clear();
    }
}
