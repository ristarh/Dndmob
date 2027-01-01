package ru.dnd;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.*;

import static ru.dnd.Build.box;
import static ru.dnd.Build.set;

/**
 * Древние катакомбы размером с город: лабиринт 21х21 клетку, ловушки, саркофаги
 * и пять святилищ с боссами и спящими богинями. Строятся по клетке за раз.
 */
class Catacombs {
    private static final int N = 21, CELL = 9, HALF = N * CELL / 2, HEIGHT = 7;
    /** левый верхний угол святилища в клетках; последнее - центральное, самое сложное */
    private static final int[][] SANCTUMS = {{1, 1}, {17, 1}, {1, 17}, {17, 17}, {9, 9}};
    private static final BeastKind[] BOSSES = {BeastKind.SPIDER, BeastKind.GOLEM, BeastKind.FENRIR,
            BeastKind.FROST_DRAGON, BeastKind.BONE_DRAGON};
    private static boolean[][] open;   // [клетка][0 - проход на восток, 1 - на юг]
    private static long openSeed;

    static boolean busy() {
        State.Mega m = DndMod.instance.state.crypt;
        return m != null && m.step < N * N + SANCTUMS.length;
    }

    static void tick(MinecraftServer server) {
        if (!busy()) return;
        State.Mega m = DndMod.instance.state.crypt;
        ServerLevel level = server.overworld();
        BlockPos o = new BlockPos(m.x, m.y, m.z);
        maze(o.asLong());
        long until = System.nanoTime() + 25_000_000L;
        do {
            if (m.step < N * N) cell(level, o, m.step % N, m.step / N);
            else sanctum(level, o, m.step - N * N);
            m.step++;
        } while (busy() && System.nanoTime() < until);
        if (!busy()) {
            entrance(level, o);
            DndMod.instance.state.save(server);
            server.getPlayerList().broadcastSystemMessage(Component.literal(
                    "Под землёй пробудились Древние катакомбы... (/dnd tp catacombs)").withStyle(ChatFormatting.DARK_PURPLE), false);
        }
    }

    private static void maze(long seed) {
        if (open != null && openSeed == seed) return;
        openSeed = seed;
        open = new boolean[N * N][2];
        Random random = new Random(seed);
        boolean[] seen = new boolean[N * N];
        Deque<Integer> stack = new ArrayDeque<>(List.of(0));
        seen[0] = true;
        while (!stack.isEmpty()) {
            int at = stack.peek(), x = at % N, z = at / N;
            List<Integer> next = new ArrayList<>();
            if (x + 1 < N && !seen[at + 1]) next.add(at + 1);
            if (x > 0 && !seen[at - 1]) next.add(at - 1);
            if (z + 1 < N && !seen[at + N]) next.add(at + N);
            if (z > 0 && !seen[at - N]) next.add(at - N);
            if (next.isEmpty()) { stack.pop(); continue; }
            int to = next.get(random.nextInt(next.size()));
            if (Math.abs(to - at) == 1) open[Math.min(at, to)][0] = true;
            else open[Math.min(at, to)][1] = true;
            seen[to] = true;
            stack.push(to);
        }
        for (int i = 0; i < N * N; i++) for (int d = 0; d < 2; d++) if (random.nextInt(10) == 0) open[i][d] = true;
    }

    private static int sanctumAt(int x, int z) {
        for (int i = 0; i < SANCTUMS.length; i++) {
            if (x >= SANCTUMS[i][0] && x < SANCTUMS[i][0] + 3 && z >= SANCTUMS[i][1] && z < SANCTUMS[i][1] + 3) return i;
        }
        return -1;
    }

    private static Block brick(int x, int y, int z) {
        int h = Math.floorMod(x * 7349 + y * 911 + z * 3571, 13);
        return h < 2 ? Blocks.CRACKED_DEEPSLATE_BRICKS : h == 2 ? Blocks.MOSSY_STONE_BRICKS : h == 3 ? Blocks.CRACKED_STONE_BRICKS
                : h == 4 ? Blocks.DEEPSLATE_TILES : Blocks.DEEPSLATE_BRICKS;
    }

    /** Клетка 9х9: своя стена на востоке и юге, внутри коридор и, может быть, ловушка. */
    private static void cell(ServerLevel level, BlockPos o, int cx, int cz) {
        BlockPos p = o.offset(cx * CELL - HALF, 0, cz * CELL - HALF);
        int sanctum = sanctumAt(cx, cz);
        for (int x = 0; x < CELL; x++) for (int z = 0; z < CELL; z++) {
            boolean east = x >= 7, south = z >= 7;
            boolean wall = east || south;
            if (east && !south && z >= 1 && z <= 5 && open[cz * N + cx][0]) wall = false;
            if (south && !east && x >= 1 && x <= 5 && open[cz * N + cx][1]) wall = false;
            if (x == 0 && cx == 0 || z == 0 && cz == 0) wall = true;
            if (x >= 7 && cx == N - 1 || z >= 7 && cz == N - 1) wall = true;
            if (sanctum >= 0) {
                boolean right = cx == SANCTUMS[sanctum][0] + 2, bottom = cz == SANCTUMS[sanctum][1] + 2;
                if (!(east && right) && !(south && bottom)) wall = false;
            }
            for (int y = -3; y <= 0; y++) set(level, p.offset(x, y, z), brick(x + cx, y, z + cz));
            for (int y = 1; y <= HEIGHT; y++) set(level, p.offset(x, y, z), wall ? brick(x + cx, y, z + cz) : Blocks.AIR);
            set(level, p.offset(x, HEIGHT + 1, z), brick(x, HEIGHT, z));
        }
        if (sanctum >= 0) return;
        int h = Math.floorMod((int) (openSeed ^ (cx * 73856093L) ^ (cz * 19349663L)), 100);
        // дальше от входа и ближе к центру - сложнее и богаче
        int tier = Math.max(Math.abs(cx - N / 2), Math.abs(cz - N / 2)) < 4 ? 2 : cz < 12 ? 1 : 0;
        if (h % 5 == 0) set(level, p.offset(3, HEIGHT, 3), Blocks.SOUL_LANTERN);
        set(level, p.offset(1, HEIGHT, 1), Blocks.COBWEB);
        if (h % 3 == 0) { box(level, p, 1, 1, 1, 1, HEIGHT, 1, Blocks.POLISHED_BASALT); set(level, p.offset(2, 4, 1), Blocks.SOUL_LANTERN); }
        if (cx == N / 2 && cz == N - 1) return;          // вход без ловушек
        if (h < 7) {                                       // яма с лавой и узким мостиком
            box(level, p, 1, -2, 1, 5, 0, 5, Blocks.AIR);
            box(level, p, 1, -2, 1, 5, -2, 5, Blocks.LAVA);
            box(level, p, 3, 0, 1, 3, 0, 5, Blocks.CRACKED_DEEPSLATE_BRICKS);
            box(level, p, 1, 0, 3, 5, 0, 3, Blocks.CRACKED_DEEPSLATE_BRICKS);
        } else if (h < 14) {                               // стрелы из пола-плиты
            for (int x : new int[]{0, 6}) {
                if (x == 0 && cx > 0 && open[cz * N + cx - 1][0]) continue;
                BlockPos at = p.offset(x, 1, 3);
                level.setBlock(at, Blocks.DISPENSER.defaultBlockState()
                        .setValue(DispenserBlock.FACING, x == 0 ? Direction.EAST : Direction.WEST), 2);
                if (level.getBlockEntity(at) instanceof DispenserBlockEntity d) d.setItem(0, new ItemStack(Items.ARROW, 64));
                set(level, at.offset(x == 0 ? 1 : -1, 0, 0), Blocks.STONE_PRESSURE_PLATE);
            }
        } else if (h < 19) {                               // мина под плитой
            set(level, p.offset(3, -1, 3), Blocks.TNT);
            set(level, p.offset(3, 1, 3), Blocks.STONE_PRESSURE_PLATE);
        } else if (h < 26) {                               // паутина и пауки
            for (int x = 1; x <= 5; x += 2) for (int z = 1; z <= 5; z += 2) set(level, p.offset(x, 1, z), Blocks.COBWEB);
            spawner(level, p.offset(3, 1, 3), EntityType.CAVE_SPIDER);
        } else if (h < 34) {                               // стража мертвецов
            spawner(level, p.offset(3, 1, 3), h % 2 == 0 ? EntityType.SKELETON : EntityType.ZOMBIE);
        } else if (h < 38) {                               // горячий пол
            box(level, p, 1, 0, 1, 5, 0, 5, Blocks.MAGMA_BLOCK);
        } else if (h < 50) {                               // саркофаг
            box(level, p, 2, 0, 2, 4, 0, 4, Blocks.GILDED_BLACKSTONE);
            Royal.place(level, p.offset(3, 1, 3), Royal.sarcophagi[tier], Direction.SOUTH);
            set(level, p.offset(2, 1, 2), Blocks.CANDLE);
            set(level, p.offset(4, 1, 2), Blocks.SKELETON_SKULL);
        }
    }

    private static void spawner(ServerLevel level, BlockPos pos, EntityType<?> type) {
        set(level, pos, Blocks.SPAWNER);
        if (level.getBlockEntity(pos) instanceof SpawnerBlockEntity s) s.setEntityId(type, level.getRandom());
    }

    /** Зал 25х25: колонны, помост с саркофагом богини и босс перед ним. */
    private static void sanctum(ServerLevel level, BlockPos o, int i) {
        BlockPos c = o.offset(SANCTUMS[i][0] * CELL - HALF + 12, 0, SANCTUMS[i][1] * CELL - HALF + 12);
        box(level, c, -12, 1, -12, 12, HEIGHT + 5, 12, Blocks.AIR);
        for (int x = -13; x <= 13; x++) for (int z = -13; z <= 13; z++) {
            boolean edge = Math.abs(x) == 13 || Math.abs(z) == 13;
            if (edge) for (int y = HEIGHT + 1; y <= HEIGHT + 5; y++) set(level, c.offset(x, y, z), brick(x, y, z));
            set(level, c.offset(x, HEIGHT + 6, z), brick(x, 0, z));
            if (!edge) set(level, c.offset(x, 0, z), (x + z & 3) == 0 ? Blocks.GILDED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE_BRICKS);
        }
        for (int x : new int[]{-8, 8}) for (int z = -8; z <= 8; z += 8) {
            box(level, c, x, 1, z, x, HEIGHT + 5, z, Blocks.QUARTZ_PILLAR);
            set(level, c.offset(x - Integer.signum(x), 5, z), Blocks.SEA_LANTERN);
        }
        for (int x : new int[]{-4, 0, 4}) set(level, c.offset(x, HEIGHT + 5, 0), Blocks.SEA_LANTERN);
        box(level, c, -4, 1, -11, 4, 1, -6, Blocks.SMOOTH_QUARTZ);
        box(level, c, -2, 2, -10, 2, 2, -8, Blocks.GOLD_BLOCK);
        Royal.place(level, c.offset(0, 3, -9), Royal.sarcophagi[3 + i], Direction.SOUTH);
        for (int x : new int[]{-3, 3}) { set(level, c.offset(x, 2, -9), Blocks.SOUL_CAMPFIRE); set(level, c.offset(x, 2, -7), Blocks.CANDLE); }
        Beast boss = Familiars.spawnBeast(level, BOSSES[i], c.getX() + 0.5, c.getY() + 1, c.getZ() + 2.5, 0, i == 4 ? 2 : 1.2, 1);
        if (boss != null) {
            boss.restrictTo(c.above(), 10);
            boss.setPersistenceRequired();
            boss.addTag("dnd_crypt_boss");
        }
    }

    /** Шахта с лестницей у южной стены (а в плоском мире просто вход). */
    private static void entrance(ServerLevel level, BlockPos o) {
        State.Mega m = DndMod.instance.state.crypt;
        int x = (N / 2) * CELL - HALF + 3, z = HALF - 3;
        int top = Math.max(1, m.top - o.getY());
        for (int y = 1; y <= top + 1; y++) {
            box(level, o, x - 2, y, z + 1, x + 2, y, z + 5, y <= 3 || y > HEIGHT + 1 ? Blocks.DEEPSLATE_BRICKS : Blocks.AIR);
            box(level, o, x - 1, y, z + 2, x + 1, y, z + 4, Blocks.AIR);
            level.setBlock(o.offset(x, y, z + 4), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH), 2);
        }
        box(level, o, x - 1, 1, z - 1, x + 1, 3, z + 2, Blocks.AIR);
        for (int side : new int[]{-2, 2}) {
            box(level, o, x + side, top + 1, z + 5, x + side, top + 5, z + 5, Blocks.POLISHED_BASALT);
            set(level, o.offset(x + side, top + 6, z + 5), Blocks.SOUL_LANTERN);
        }
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("dnd")
                        .then(Commands.literal("catacombs").requires(s -> s.hasPermission(2)).executes(c -> {
                            State state = DndMod.instance.state;
                            if (state.crypt != null) {
                                c.getSource().sendFailure(Component.literal("Катакомбы уже есть: /dnd tp catacombs"));
                                return 0;
                            }
                            ServerLevel level = c.getSource().getServer().overworld();
                            BlockPos here = BlockPos.containing(c.getSource().getPosition());
                            State.Mega m = new State.Mega();
                            m.x = here.getX();
                            m.z = here.getZ() - HALF - 8;
                            m.top = here.getY() - 1;
                            m.y = Math.max(level.getMinBuildHeight() + 4, m.top - 36);
                            state.crypt = m;
                            State.City place = new State.City();
                            place.x = here.getX(); place.y = m.top; place.z = here.getZ(); place.r = 4;
                            state.cities.put("catacombs", place);
                            state.save(level.getServer());
                            c.getSource().sendSuccess(() -> Component.literal("Земля дрожит: катакомбы строятся, подожди минуту."), false);
                            return 1;
                        }))
                        .then(Commands.literal("goddess").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
                                    var player = c.getSource().getPlayerOrException();
                                    Goddess g = Goddess.of(StringArgumentType.getString(c, "name"));
                                    if (g == null) return 0;
                                    g.summon(player, player.blockPosition().relative(player.getDirection(), 3));
                                    return 1;
                                })))));
    }
}
