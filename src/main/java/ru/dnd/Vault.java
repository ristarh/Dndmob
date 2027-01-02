package ru.dnd;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.Random;

import static ru.dnd.Build.box;
import static ru.dnd.Build.set;

/** Казна королевства: подземное хранилище с золотом, стражей и счётом. */
class Vault {
    private static final Random random = new Random();

    /** Пол хранилища. */
    static BlockPos floor(State.City c) { return new BlockPos(c.x, Math.max(-62, c.y - 10), c.z + 22); }

    static int gold(Kingdoms.K k) { return Kingdoms.realm().treasury.getOrDefault(k.id, 5000); }

    static void add(Kingdoms.K k, int silver) { Kingdoms.realm().treasury.put(k.id, Math.max(0, gold(k) + silver)); }

    static void build(ServerLevel level, Kingdoms.K k, State.City c) {
        BlockPos o = floor(c);
        level.getChunk(o.getX() >> 4, o.getZ() >> 4);
        box(level, o, -7, -1, -7, 7, 6, 7, Blocks.DEEPSLATE_BRICKS);
        box(level, o, -6, 1, -6, 6, 5, 6, Blocks.AIR);
        box(level, o, -6, 0, -6, 6, 0, 6, Blocks.POLISHED_DEEPSLATE);
        box(level, o, -1, 0, -6, 1, 0, 6, Blocks.RED_WOOL);
        // груды золота и камней
        Random pile = new Random(o.asLong());
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 2; z++) {
            if (Math.abs(x) < 3) continue;
            int h = pile.nextInt(3) + (Math.abs(x) > 4 ? 1 : 0);
            for (int y = 1; y <= h; y++) {
                int roll = pile.nextInt(12);
                set(level, o.offset(x, y, z), roll == 0 ? Blocks.EMERALD_BLOCK : roll == 1 ? Blocks.DIAMOND_BLOCK
                        : roll < 5 ? Blocks.RAW_GOLD_BLOCK : Blocks.GOLD_BLOCK);
            }
        }
        for (int x = -2; x <= 2; x++) set(level, o.offset(x, 1, -6), x % 2 == 0 ? Blocks.CHEST : Blocks.GOLD_BLOCK);
        Royal.place(level, o.offset(0, 3, -6), Royal.emblem, Direction.SOUTH);
        for (int x : new int[]{-5, 5}) for (int z : new int[]{-5, 0, 5}) set(level, o.offset(x, 5, z), Blocks.SHROOMLIGHT);
        for (int x : new int[]{-6, 6}) Royal.place(level, o.offset(x, 3, 4), Royal.weapons[0], x < 0 ? Direction.EAST : Direction.WEST);
        int depth = c.y - o.getY();
        if (depth < 8) box(level, o, -1, 1, 7, 1, 3, 7, Blocks.AIR);     // мелкий грунт: казна с дверью на поверхности
        // спуск по лестнице с поверхности
        for (int y = 1; y <= depth && depth >= 8; y++) {
            set(level, o.offset(0, y, 8), Blocks.DEEPSLATE_BRICKS);
            level.setBlock(o.offset(0, y, 7), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH), 2);
        }
        set(level, o.offset(0, Math.max(7, depth + 1), 8), Blocks.GOLD_BLOCK);
        set(level, o.offset(0, Math.max(8, depth + 2), 8), Blocks.LANTERN);
        String race = k == Kingdoms.K.ATLANTIS ? "elf" : k.race;
        for (int x : new int[]{-2, 2}) Build.person(level, o.offset(x, 1, 3), race, 6, "Хранитель казны", "", 3);
    }

    static int show(ServerPlayer p, Kingdoms.K k) {
        State.City city = DndMod.instance.state.cities.get(k.race);
        if (city != null && Kingdoms.realm().vaults.add(k.id)) build(p.server.overworld(), k, city);
        Kingdoms.say(p, "Казна " + k.title + ": " + Kingdoms.money(gold(k)) + ". Спуск в хранилище — у золотого блока, 30 шагов южнее центра.", ChatFormatting.GOLD);
        if (War.owns(p, k)) {
            Kingdoms.button(p, "[Забрать 50 зол.]", "/kingdom take " + k.id + " 50");
            Kingdoms.button(p, "[Забрать всё]", "/kingdom take " + k.id + " 100000");
            Kingdoms.button(p, "[Внести 50 зол.]", "/kingdom donate " + k.id + " 50");
        } else {
            Kingdoms.button(p, "[Ограбить (нужно быть в хранилище)]", "/kingdom rob " + k.id);
        }
        return 1;
    }

    static int take(ServerPlayer p, Kingdoms.K k, int gold) {
        if (!War.owns(p, k)) return 0;
        int amount = Math.min(gold(k), gold * 10);
        if (amount <= 0) return 0;
        add(k, -amount);
        Rpg.give(p, amount);
        Kingdoms.say(p, "Из казны получено " + Kingdoms.money(amount), ChatFormatting.GOLD);
        return 1;
    }

    static int donate(ServerPlayer p, Kingdoms.K k, int gold) {
        if (!Rpg.take(p, gold * 10)) return 0;
        add(k, gold * 10);
        if (War.owns(p, k)) Kingdoms.realm().unrest.merge(k.id, -gold / 5, Integer::sum);
        return show(p, k);
    }

    static int rob(ServerPlayer p, Kingdoms.K k) {
        State.City c = DndMod.instance.state.cities.get(k.race);
        if (c == null || War.owns(p, k) || p.blockPosition().distSqr(floor(c)) > 100) {
            Kingdoms.say(p, "Сначала проберись в хранилище.", ChatFormatting.YELLOW);
            return 0;
        }
        String once = "rob|" + p.getStringUUID() + "|" + k.id;
        long day = p.server.overworld().getGameTime() / 24000;
        if (Kingdoms.realm().done.getOrDefault(once, -1L) == day) {
            Kingdoms.say(p, "Сегодня ты тут уже был, стража начеку.", ChatFormatting.YELLOW);
            return 0;
        }
        Kingdoms.realm().done.put(once, day);
        int loot = gold(k) / 5;
        add(k, -loot);
        Rpg.give(p, loot);
        Kingdoms.say(p, "Ты набил карманы: " + Kingdoms.money(loot), ChatFormatting.GOLD);
        if (random.nextBoolean()) {
            World.addReputation(p, k.race, -35);
            Kingdoms.say(p, "Хранители тебя узнали! Репутация -35.", ChatFormatting.RED);
        }
        return 1;
    }

    static void register() {
        // ломать золото казны - тоже кража
        NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent event) -> {
            if (!(event.getPlayer() instanceof ServerPlayer p) || p.isCreative() || DndMod.instance.state.realm == null) return;
            Block block = event.getState().getBlock();
            if (block != Blocks.GOLD_BLOCK && block != Blocks.RAW_GOLD_BLOCK && block != Blocks.DIAMOND_BLOCK && block != Blocks.EMERALD_BLOCK) return;
            for (Kingdoms.K k : Kingdoms.K.values()) {
                State.City c = DndMod.instance.state.cities.get(k.race);
                if (c == null || War.owns(p, k) || event.getPos().distSqr(floor(c)) > 120) continue;
                add(k, -200);
                World.addReputation(p, k.race, -10);
                Kingdoms.say(p, "Это казна " + k.title + "! Репутация -10.", ChatFormatting.RED);
            }
        });
    }
}
