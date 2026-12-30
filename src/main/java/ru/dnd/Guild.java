package ru.dnd;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.google.gson.JsonParser;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Гильдия авантюристов: здание, картины, люди и ранги. */
class Guild {
    private static final String[] RANKS = {"F", "E", "D", "C", "B", "A", "S"};

    private interface PlayerAction { int run(ServerPlayer player); }

    private static int as(CommandContext<CommandSourceStack> ctx, PlayerAction action) throws CommandSyntaxException {
        return action.run(ctx.getSource().getPlayerOrException());
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("dnd")
                        .then(Commands.literal("guild").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("region", StringArgumentType.word())
                                        .suggests((c, b) -> { DndMod.instance.config.races.keySet().forEach(b::suggest); return b.buildFuture(); })
                                        .executes(c -> { String region = StringArgumentType.getString(c, "region");
                                            return build(c.getSource(), region); })))
                        .then(Commands.literal("join").executes(c -> as(c, Guild::join)))
                        .then(Commands.literal("rank").executes(c -> as(c, Guild::showRank)))));
    }

    private static void say(ServerPlayer p, String text, ChatFormatting color) {
        p.sendSystemMessage(Component.literal(text).withStyle(color));
    }

    static boolean member(ServerPlayer p) {
        return DndMod.instance.state.guild.containsKey(p.getStringUUID());
    }

    /** Ранг растёт за каждые три выполненных задания. */
    static int level(ServerPlayer p) {
        return Math.min(RANKS.length - 1, DndMod.instance.state.guild.getOrDefault(p.getStringUUID(), 0) / 3);
    }

    static int reward(ServerPlayer p, int base) {
        return member(p) ? base + base * level(p) / 3 : base;
    }

    static void questDone(ServerPlayer p) {
        if (!member(p)) return;
        int before = level(p);
        DndMod.instance.state.guild.merge(p.getStringUUID(), 1, Integer::sum);
        if (level(p) > before) say(p, "Новый ранг в гильдии: " + RANKS[level(p)] + "!", ChatFormatting.GOLD);
    }

    static String context(ServerPlayer p, DndNpc npc) {
        String rank = member(p) ? "Игрок состоит в гильдии, ранг " + RANKS[level(p)] + "." : "Игрок ещё не в гильдии.";
        return switch (npc.role) {
            case "guildmaster" -> "Ты мастер гильдии авантюристов, бывалый герой. " + rank + " Не торгуешь.\n";
            case "receptionist" -> "Ты приветливая девушка за стойкой гильдии, выдаёшь задания и записываешь новичков. " + rank + "\n";
            case "adventurer" -> "Ты авантюрист, отдыхаешь в гильдии, делишься байками о походах. " + rank + "\n";
            default -> rank + "\n";
        };
    }

    private static int join(ServerPlayer p) {
        DndNpc npc = DndMod.instance.talkingTo(p);
        if (npc == null || !(npc.role.equals("guildmaster") || npc.role.equals("receptionist"))) {
            say(p, "Поговорите с мастером гильдии или девушкой за стойкой.", ChatFormatting.YELLOW);
            return 0;
        }
        if (member(p)) return showRank(p);
        DndMod.instance.state.guild.put(p.getStringUUID(), 0);
        DndMod.instance.state.save(p.server);
        say(p, "Вы вступили в гильдию авантюристов! Ваш ранг: F.", ChatFormatting.GOLD);
        return 1;
    }

    private static int showRank(ServerPlayer p) {
        if (!member(p)) {
            say(p, "Вы ещё не в гильдии.", ChatFormatting.YELLOW);
            return 0;
        }
        say(p, "Ранг " + RANKS[level(p)] + ", выполнено заданий: "
                + DndMod.instance.state.guild.get(p.getStringUUID()), ChatFormatting.GOLD);
        return 1;
    }

    private static int build(CommandSourceStack source, String region) {
        if (!DndMod.instance.config.races.containsKey(region)) {
            tell(source, "Нет такого региона.", ChatFormatting.YELLOW);
            return 0;
        }
        ServerLevel level = source.getLevel();
        State state = DndMod.instance.state;
        if (level.dimension() != Level.OVERWORLD || state.cities.containsKey("guild_" + region)) {
            tell(source, "Эта гильдия уже есть (/dnd tp guild_" + region + ") или это не обычный мир.", ChatFormatting.YELLOW);
            return 0;
        }
        BlockPos o = BlockPos.containing(source.getPosition()).offset(0, -1, 22);
        for (State.City c : state.cities.values()) {
            if (Math.abs(c.x - o.getX()) < 40 && Math.abs(c.z - o.getZ()) < 40 && Math.abs(c.y - o.getY()) < 24) {
                tell(source, "Слишком близко к другому городу.", ChatFormatting.YELLOW);
                return 0;
            }
        }
        for (int x = -24; x <= 24; x += 8) for (int z = -24; z <= 24; z += 8) level.getChunkAt(o.offset(x, 0, z));
        try {
            placeBlocks(level, o, region);
        } catch (IOException | CommandSyntaxException e) {
            System.err.println("[dndmod] гильдия не построилась: " + e);
            tell(source, "Ошибка постройки, подробности в логе.", ChatFormatting.RED);
            return 0;
        }
        // картины на задней стене
        // большие картины подбираются под регион
        String epic = switch (region) {
            case "darkelf", "goblin" -> "crystals";
            case "angel", "highelf" -> "skycity";
            case "kitsune", "fairy" -> "shrine";
            case "neko", "bunny" -> "ship";
            case "human", "dragon", "orc", "demon", "dwarf" -> "battle";
            default -> "circle";
        };
        String second = epic.equals("circle") ? "ship" : "circle";
        String[] names = {"sakura", epic, "map", second, "forest"};
        int[] xs = {11, 6, 0, -6, -11};
        for (int i = 0; i < names.length; i++) hang(level, o.offset(xs[i], 3, 9), Direction.NORTH, names[i]);
        hang(level, o.offset(-13, 4, 2), Direction.EAST, "emblem");
        hang(level, o.offset(13, 4, 2), Direction.WEST, "emblem");

        person(level, o.offset(0, 1, 7), "human", 7, "Мастер гильдии Гарет", "guildmaster", 2);
        person(level, o.offset(-2, 1, 6), "neko", 2, "Регистратор Мия", "receptionist", 1);
        person(level, o.offset(2, 1, 6), "elf", 0, "Регистратор Сильвия", "receptionist", 1);
        String[] races = {"human", "elf", "dwarf", "wolf", "kitsune", "darkelf", "bunny", "dragon"};
        int[] looks = {3, 1, 3, 4, 2, 5, 1, 3};
        for (int i = 0; i < races.length; i++) {
            Config.Race r = DndMod.instance.config.races.get(races[i]);
            person(level, o.offset(i < 4 ? -6 : 6, 1, -6 + (i % 4) * 3), races[i], looks[i],
                    "Авантюрист " + r.names.get(looks[i] < 3 ? looks[i] * 2 : (looks[i] - 3) * 2 + 1), "adventurer", 4);
        }
        State.City c = new State.City();
        c.x = o.getX(); c.y = o.getY(); c.z = o.getZ(); c.jailZ = 14;
        state.cities.put("guild_" + region, c);
        state.save(source.getServer());
        tell(source, "Гильдия открыта! Перенестись: /dnd tp guild_" + region, ChatFormatting.GOLD);
        return 1;
    }

    private static void placeBlocks(ServerLevel level, BlockPos o, String region) throws IOException, CommandSyntaxException {
        List<BlockPos> placed = new ArrayList<>();
        try (Reader reader = new InputStreamReader(
                Guild.class.getResourceAsStream("/dndmod_guild.json"), StandardCharsets.UTF_8)) {
            JsonObject data = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject style = data.getAsJsonObject("regions").getAsJsonObject(region);
            if (style == null) style = data.getAsJsonObject("regions").getAsJsonObject("human");
            JsonObject swap = style.getAsJsonObject("swap");
            for (JsonElement element : data.getAsJsonObject("shapes").getAsJsonArray(style.get("shape").getAsString())) {
                JsonArray a = element.getAsJsonArray();
                BlockPos pos = o.offset(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
                String text = a.get(3).getAsString();
                int bracket = text.indexOf('[');
                String name = bracket < 0 ? text : text.substring(0, bracket);
                if (swap.has(name)) text = swap.get(name).getAsString() + (bracket < 0 ? "" : text.substring(bracket));
                BlockState state = BlockStateParser.parseForBlock(
                        level.holderLookup(Registries.BLOCK), text, false).blockState();
                level.setBlock(pos, state, 2);
                if (!state.isAir()) placed.add(pos);
            }
        }
        // соединяем стёкла, заборы и лестницы с соседями
        for (BlockPos pos : placed) {
            BlockState state = level.getBlockState(pos);
            BlockState joined = Block.updateFromNeighbourShapes(state, level, pos);
            if (joined != state && !joined.isAir()) level.setBlock(pos, joined, 2);
        }
    }

    private static void hang(ServerLevel level, BlockPos pos, Direction facing, String name) {
        level.registryAccess().registryOrThrow(Registries.PAINTING_VARIANT)
                .getHolder(ResourceKey.create(Registries.PAINTING_VARIANT, DndMod.id(name)))
                .ifPresent(variant -> level.addFreshEntity(new Painting(level, pos, facing, variant)));
    }

    private static void person(ServerLevel level, BlockPos pos, String race, int look, String name, String role, int roam) {
        DndNpc npc = DndMod.NPC.create(level);
        if (npc == null) return;
        npc.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 180, 0);
        npc.setup(race, look, name, look < 3 ? "Ты взрослая женщина." : "Ты взрослый мужчина.",
                DndMod.instance.config.races.get(race).height);
        npc.role = role;
        npc.restrictTo(pos, roam);
        level.addFreshEntity(npc);
    }

    private static void tell(CommandSourceStack source, String text, ChatFormatting color) {
        source.sendSuccess(() -> Component.literal(text).withStyle(color), false);
    }
}
