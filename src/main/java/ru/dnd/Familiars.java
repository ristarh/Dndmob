package ru.dnd;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.*;

/** Круги призыва, акты на фамильяров, духи и боссы. */
class Familiars {
    static EntityType<Beast> BEAST;
    static Block circle;
    static Item scroll;
    private static final String[] RANKS = {"F", "E", "D", "C", "B", "A", "S"};

    /** Призванное на время существо. */
    private record Temp(Mob mob, long until) {}

    private static final List<Temp> temps = new ArrayList<>();
    private static final Map<UUID, Mob> active = new HashMap<>();     // игрок -> вызванный фамильяр
    private static final Map<UUID, Mob> offers = new HashMap<>();     // игрок -> призванный демон, ждёт ответа

    static String rankName(int rank) { return RANKS[Math.max(0, Math.min(6, rank))]; }

    private static State state() { return DndMod.instance.state; }

    /** Ранг героя растёт от заданий, побеждённых боссов, заклинаний и уроков. */
    static int rank(ServerPlayer p) {
        String id = p.getStringUUID();
        long spells = state().learned.stream().filter(s -> s.startsWith(id + "|")).count();
        int points = state().guild.getOrDefault(id, 0) + 2 * state().bossKills.getOrDefault(id, 0)
                + (int) spells / 2 + state().lessons.getOrDefault(id, 0) / 2;
        return p.isCreative() ? 6 : Math.min(6, points / 3);
    }

    // ---------- регистрация ----------
    static class CircleBlock extends Block {
        CircleBlock(BlockBehaviour.Properties properties) { super(properties); }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return Block.box(0, 0, 0, 16, 1, 16);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer p) menu(p);
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
    }

    static class Scroll extends Item {
        Scroll() { super(new Item.Properties().stacksTo(16)); }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (player instanceof ServerPlayer p && brand(p) && !p.isCreative()) stack.shrink(1);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
    }

    static void registerContent(RegisterEvent event) {
        event.register(Registries.ENTITY_TYPE, DndMod.id("beast"), () -> {
            BEAST = EntityType.Builder.<Beast>of(Beast::new, MobCategory.MISC).sized(1.4f, 1.4f).fireImmune()
                    .clientTrackingRange(10).build("beast");
            return BEAST;
        });
        event.register(Registries.BLOCK, DndMod.id("summon_circle"), () -> circle = new CircleBlock(
                BlockBehaviour.Properties.of().strength(0.5f).noCollission().noOcclusion().lightLevel(s -> 10)));
        event.register(Registries.ITEM, DndMod.id("summon_circle"), () -> new BlockItem(circle, new Item.Properties()));
        event.register(Registries.ITEM, DndMod.id("contract_scroll"), () -> scroll = new Scroll());
    }

    // ---------- сообщения ----------
    private static void say(ServerPlayer p, String text, ChatFormatting color) {
        p.sendSystemMessage(Component.literal(text).withStyle(color));
    }

    private static void button(ServerPlayer p, String label, String command) {
        p.sendSystemMessage(Component.literal(label).withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))));
    }

    private static void menu(ServerPlayer p) {
        say(p, "Круг призыва оживает. Ваш ранг: " + rankName(rank(p)), ChatFormatting.LIGHT_PURPLE);
        button(p, "[Тень дракона на " + shadowSeconds(rank(p)) + " секунд]", "/dnd summon shadow");
        button(p, "[Призвать демонессу (акт с ранга B)]", "/dnd summon demoness");
        button(p, "[Призвать демона (акт с ранга B)]", "/dnd summon demon");
        button(p, "[Призвать духа огня]", "/dnd summon spirit_fire");
        button(p, "[Призвать духа воды]", "/dnd summon spirit_water");
        button(p, "[Призвать духа ветра]", "/dnd summon spirit_wind");
        button(p, "[Призвать духа земли]", "/dnd summon spirit_earth");
    }

    private static boolean nearCircle(ServerPlayer p) {
        for (BlockPos pos : BlockPos.betweenClosed(p.blockPosition().offset(-4, -2, -4), p.blockPosition().offset(4, 2, 4))) {
            if (p.serverLevel().getBlockState(pos).is(circle)) return true;
        }
        return false;
    }

    private static void ring(ServerLevel level, double x, double y, double z, double r) {
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 24;
            level.sendParticles(ParticleTypes.WITCH, x + Math.cos(a) * r, y + 0.2, z + Math.sin(a) * r, 2, 0, 0.4, 0, 0.01);
            level.sendParticles(ParticleTypes.ENCHANT, x + Math.cos(a) * r * 0.6, y + 0.6, z + Math.sin(a) * r * 0.6, 2, 0, 0.3, 0, 0.1);
        }
    }

    private static int shadowSeconds(int rank) { return 20 + rank * 10; }

    // ---------- призыв ----------
    static Beast spawnBeast(ServerLevel level, BeastKind kind, double x, double y, double z, float yaw,
                            double power, float size) {
        Beast beast = BEAST.create(level);
        if (beast == null) return null;
        beast.moveTo(x, y, z, yaw, 0);
        beast.yBodyRot = yaw;
        beast.yHeadRot = yaw;
        beast.setup(kind, power, size);
        level.addFreshEntity(beast);
        return beast;
    }

    private static DndNpc spawnDemon(ServerPlayer p, boolean female, double x, double y, double z) {
        DndNpc npc = DndMod.NPC.create(p.serverLevel());
        if (npc == null) return null;
        npc.moveTo(x, y, z, p.getYRot() + 180, 0);
        npc.setup("demon", female ? 2 : 5, female ? "Демонесса Лилит" : "Демон Азраэль",
                (female ? "Ты взрослая женщина, высшая демонесса, насмешливая и гордая." : "Ты взрослый мужчина, высший демон, холодный и властный.")
                        + " Тебя призвали из круга. Ты заключаешь сделки и акты.", 1.1);
        npc.role = "summoned";
        p.serverLevel().addFreshEntity(npc);
        return npc;
    }

    private static int summon(ServerPlayer p, String what) {
        if (!p.isCreative() && !nearCircle(p)) {
            say(p, "Нужно стоять у круга призыва.", ChatFormatting.YELLOW);
            return 0;
        }
        long now = p.serverLevel().getGameTime();
        Long ready = state().summonReady.get(p.getStringUUID());
        if (!p.isCreative() && ready != null && now < ready) {
            say(p, "Круг ещё не набрал силу: " + (ready - now) / 20 + " с.", ChatFormatting.YELLOW);
            return 0;
        }
        ServerLevel level = p.serverLevel();
        int rank = rank(p);
        var look = p.getViewVector(1).multiply(1, 0, 1).normalize();
        double x = p.getX() + look.x * 4, y = p.getY(), z = p.getZ() + look.z * 4;

        if (what.equals("shadow")) {
            Beast shade = BEAST.create(level);
            if (shade == null) return 0;
            shade.moveTo(x, y, z, p.getYRot(), 0);
            shade.setup(BeastKind.DRAGON, 0.15 + rank * 0.14, 0.45f + rank * 0.09f);
            shade.setShadow();
            shade.owner = p.getStringUUID();
            shade.setCustomName(Component.literal("Тень дракона"));
            shade.setInvulnerable(true);
            shade.addTag("dnd_temp");
            level.addFreshEntity(shade);
            temps.add(new Temp(shade, now + shadowSeconds(rank) * 20L));
            say(p, "Тень дракона служит вам " + shadowSeconds(rank) + " секунд!", ChatFormatting.LIGHT_PURPLE);
        } else if (what.equals("demon") || what.equals("demoness")) {
            DndNpc demon = spawnDemon(p, what.equals("demoness"), x, y, z);
            if (demon == null) return 0;
            demon.addTag("dnd_temp");
            temps.add(new Temp(demon, now + 20 * 60));
            offers.put(p.getUUID(), demon);
            say(p, demon.getName().getString() + ": Звал? Говори, смертный. Акт или один удар?", ChatFormatting.RED);
            button(p, "[Заключить акт (фамильяр)]", "/dnd pact");
            button(p, "[Один удар по врагу]", "/dnd strike");
        } else {
            BeastKind kind = BeastKind.of(what);
            if (kind == null || !what.startsWith("spirit_")) return 0;
            Beast spirit = spawnBeast(level, kind, x, y, z, p.getYRot() + 180, 1, 1);
            if (spirit == null) return 0;
            spirit.setNoAi(true);
            spirit.setInvulnerable(true);
            spirit.addTag("dnd_temp");
            temps.add(new Temp(spirit, now + 20 * 60));
            offers.put(p.getUUID(), spirit);
            say(p, kind.title + " ждёт вашего слова.", ChatFormatting.AQUA);
            button(p, "[Заключить акт с духом]", "/dnd pact");
            button(p, "[Один удар по врагу]", "/dnd strike");
        }
        ring(level, x, y, z, 2);
        state().summonReady.put(p.getStringUUID(), now + 20 * 180);
        state().save(p.server);
        return 1;
    }

    private static int pact(ServerPlayer p) {
        Mob mob = offers.get(p.getUUID());
        if (mob == null || !mob.isAlive()) {
            say(p, "Сейчас никто не предлагает акт.", ChatFormatting.YELLOW);
            return 0;
        }
        String kind = mob instanceof Beast b ? b.kindId() : ((DndNpc) mob).look() < 3 ? "demoness" : "demon";
        int need = mob instanceof Beast b ? b.kind().rank : 4;
        if (rank(p) < need) {
            say(p, mob.getName().getString() + ": Слаб ещё. Вернись с рангом " + rankName(need) + ".", ChatFormatting.RED);
            return 0;
        }
        if (!add(p, kind)) return 0;
        offers.remove(p.getUUID());
        ring((ServerLevel) mob.level(), mob.getX(), mob.getY(), mob.getZ(), 1.5);
        mob.discard();
        return 1;
    }

    private static int strike(ServerPlayer p) {
        Mob mob = offers.get(p.getUUID());
        if (mob == null || !mob.isAlive()) {
            say(p, "Призванных рядом нет.", ChatFormatting.YELLOW);
            return 0;
        }
        LivingEntity target = p.getLastHurtMob() != null && p.getLastHurtMob().isAlive() && p.distanceToSqr(p.getLastHurtMob()) < 1024
                ? p.getLastHurtMob()
                : p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24),
                        m -> m.isAlive() && (m instanceof Enemy || m instanceof Beast b && b.wild()))
                .stream().min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
        if (target == null) {
            say(p, "Нет врага рядом. Подведите противника или ударьте его.", ChatFormatting.YELLOW);
            return 0;
        }
        ServerLevel level = p.serverLevel();
        var from = mob.position().add(0, 1.5, 0);
        var step = target.position().add(0, 1, 0).subtract(from).scale(1.0 / 20);
        for (int i = 1; i <= 20; i++) {
            var at = from.add(step.scale(i));
            level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 8, 0.2, 0.2, 0.2, 0.02);
        }
        level.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY() + 1, target.getZ(), 5, 0.6, 0.6, 0.6, 0);
        target.hurt(p.damageSources().indirectMagic(mob, p), 25 + rank(p) * 12);
        offers.remove(p.getUUID());
        mob.discard();
        say(p, "Удар нанесён!", ChatFormatting.LIGHT_PURPLE);
        return 1;
    }

    // ---------- фамильяры ----------
    private static List<State.Fam> list(ServerPlayer p) {
        return state().familiars.computeIfAbsent(p.getStringUUID(), k -> new ArrayList<>());
    }

    private static String title(String kind) {
        if (kind.equals("demon")) return "Демон Азраэль";
        if (kind.equals("demoness")) return "Демонесса Лилит";
        BeastKind k = BeastKind.of(kind);
        return k == null ? kind : k.title;
    }

    private static boolean add(ServerPlayer p, String kind) {
        int max = 2 + rank(p) / 2;
        if (list(p).stream().anyMatch(f -> f.kind.equals(kind))) {
            say(p, "Такой фамильяр у вас уже есть.", ChatFormatting.YELLOW);
            return false;
        }
        if (list(p).size() >= max) {
            say(p, "Мест для фамильяров нет (максимум " + max + " на вашем ранге).", ChatFormatting.YELLOW);
            return false;
        }
        State.Fam fam = new State.Fam();
        fam.kind = kind;
        list(p).add(fam);
        state().save(p.server);
        say(p, "Акт заключён! " + title(kind) + " теперь ваш фамильяр. Вызов: /dnd familiar", ChatFormatting.GOLD);
        return true;
    }

    /** Клеймо: берёт в фамильяры дикого монстра рядом. */
    static boolean brand(ServerPlayer p) {
        Beast target = p.serverLevel().getEntitiesOfClass(Beast.class, p.getBoundingBox().inflate(9),
                b -> b.isAlive() && b.wild()).stream().min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
        if (target == null) {
            say(p, "Рядом нет дикого монстра для клейма.", ChatFormatting.YELLOW);
            return false;
        }
        boolean dying = target.getHealth() <= target.getMaxHealth() * 0.15f;
        if (target.kind().rank > rank(p) && !dying) {
            say(p, "Ранг монстра " + rankName(target.kind().rank) + " выше вашего (" + rankName(rank(p))
                    + "). Клеймо сработает, только если он при смерти (меньше 15% здоровья).", ChatFormatting.RED);
            return false;
        }
        if (!add(p, target.kindId())) return false;
        ring(p.serverLevel(), target.getX(), target.getY(), target.getZ(), target.getBbWidth());
        target.discard();
        return true;
    }

    private static void stats(Mob mob, State.Fam fam) {
        double power = 0.5 + 0.08 * fam.level;
        if (mob instanceof Beast b) {
            b.getAttribute(Attributes.MAX_HEALTH).setBaseValue(b.kind().health * power);
            b.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(b.kind().damage * (0.6 + 0.07 * fam.level));
            b.setCustomName(Component.literal(title(fam.kind) + " (ур. " + fam.level + ")"));
        } else {
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60 + 8 * fam.level);
            mob.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(7 + fam.level);
            mob.setCustomName(Component.literal(title(fam.kind) + " (ур. " + fam.level + ")"));
        }
        mob.setHealth(mob.getMaxHealth());
    }

    private static int recall(ServerPlayer p) {
        Mob mob = active.remove(p.getUUID());
        if (mob != null) mob.discard();
        return 1;
    }

    private static int call(ServerPlayer p, int number) {
        List<State.Fam> fams = list(p);
        if (number < 1 || number > fams.size()) return 0;
        State.Fam fam = fams.get(number - 1);
        recall(p);
        Mob mob;
        double x = p.getX() + 2, y = p.getY(), z = p.getZ() + 2;
        if (fam.kind.startsWith("demon")) {
            DndNpc demon = spawnDemon(p, fam.kind.equals("demoness"), x, y, z);
            if (demon == null) return 0;
            demon.owner = p.getStringUUID();
            demon.role = "";
            demon.persona += " Ты фамильяр игрока, связан с ним актом.";
            mob = demon;
        } else {
            BeastKind kind = BeastKind.of(fam.kind);
            if (kind == null) return 0;
            Beast beast = spawnBeast(p.serverLevel(), kind, x, y, z, p.getYRot(), 1, kind.boss ? 0.65f : 1);
            if (beast == null) return 0;
            beast.owner = p.getStringUUID();
            mob = beast;
        }
        stats(mob, fam);
        mob.addTag("dnd_familiar");
        active.put(p.getUUID(), mob);
        ring(p.serverLevel(), x, y, z, 1.5);
        return 1;
    }

    private static int show(ServerPlayer p) {
        List<State.Fam> fams = list(p);
        say(p, "Ваш ранг: " + rankName(rank(p)) + ". Фамильяры: " + fams.size(), ChatFormatting.GOLD);
        if (fams.isEmpty()) say(p, "Пока нет. Клеймите монстра свитком или заключите акт у круга призыва.", ChatFormatting.YELLOW);
        for (int i = 0; i < fams.size(); i++) {
            State.Fam f = fams.get(i);
            button(p, "[Вызвать: " + title(f.kind) + ", ур. " + f.level + ", опыт " + f.xp + "/" + f.level * 10 + "]",
                    "/dnd familiar call " + (i + 1));
        }
        if (!fams.isEmpty()) button(p, "[Отозвать]", "/dnd familiar return");
        return 1;
    }

    private static void experience(ServerPlayer p, LivingEntity victim) {
        Mob mob = active.get(p.getUUID());
        if (mob == null || !mob.isAlive() || mob.distanceToSqr(victim) > 1024) return;
        String kind = mob instanceof Beast b ? b.kindId() : ((DndNpc) mob).look() < 3 ? "demoness" : "demon";
        for (State.Fam f : list(p)) {
            if (!f.kind.equals(kind) || f.level >= 20) continue;
            f.xp += Math.max(1, (int) victim.getMaxHealth() / 8);
            boolean up = false;
            while (f.xp >= f.level * 10 && f.level < 20) {
                f.xp -= f.level * 10;
                f.level++;
                up = true;
            }
            if (up) {
                stats(mob, f);
                say(p, title(kind) + " получил уровень " + f.level + "!", ChatFormatting.GOLD);
            }
        }
    }

    static void tick(MinecraftServer server) {
        temps.removeIf(t -> {
            if (!t.mob.isAlive()) return true;
            if (t.mob.level().getGameTime() < t.until) return false;
            ring((ServerLevel) t.mob.level(), t.mob.getX(), t.mob.getY(), t.mob.getZ(), 1);
            t.mob.discard();
            return true;
        });
        active.values().removeIf(m -> !m.isAlive());
    }

    static void reset() {
        temps.clear();
        active.clear();
        offers.clear();
    }

    // ---------- боссы ----------
    static Beast wild(ServerLevel level, BeastKind kind, BlockPos pos, int roam) {
        Beast beast = spawnBeast(level, kind, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 180, 1, 1);
        if (beast != null) beast.restrictTo(pos, roam);
        return beast;
    }

    /** Логово босса: круглая арена с колоннами, огнями и сундуком. */
    static void lair(ServerLevel level, BlockPos o, BeastKind kind) {
        Block floor = switch (kind) {
            case DRAGON -> Blocks.BLACKSTONE;
            case FROST_DRAGON -> Blocks.PACKED_ICE;
            case BONE_DRAGON -> Blocks.SOUL_SOIL;
            case SPIDER -> Blocks.DEEPSLATE_TILES;
            case SCORPION -> Blocks.SANDSTONE;
            case SERPENT -> Blocks.PRISMARINE;
            case TREANT, FENRIR -> Blocks.MOSS_BLOCK;
            case PHOENIX -> Blocks.SMOOTH_RED_SANDSTONE;
            default -> Blocks.MOSSY_STONE_BRICKS;
        };
        int r = 17;
        for (int x = -r; x <= r; x += 8) for (int z = -r; z <= r; z += 8) level.getChunkAt(o.offset(x, 0, z));
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > r) continue;
                level.setBlock(o.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(o.offset(x, 0, z), (d > r - 2 ? Blocks.POLISHED_BLACKSTONE_BRICKS : floor).defaultBlockState(), 2);
                for (int y = 1; y <= 14; y++) level.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
        }
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI / 5;
            BlockPos at = o.offset((int) Math.round(Math.cos(a) * (r - 1)), 0, (int) Math.round(Math.sin(a) * (r - 1)));
            int h = 4 + (i * 3) % 5;
            for (int y = 1; y <= h; y++) level.setBlock(at.above(y), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 2);
            level.setBlock(at.above(h + 1), Blocks.SHROOMLIGHT.defaultBlockState(), 2);
        }
        if (kind == BeastKind.SPIDER) {
            var random = level.getRandom();
            for (int i = 0; i < 70; i++) {
                level.setBlock(o.offset(random.nextInt(27) - 13, 1 + random.nextInt(4), random.nextInt(27) - 13), Blocks.COBWEB.defaultBlockState(), 2);
            }
            for (int i = 0; i < 4; i++) wild(level, BeastKind.SPIDERLING, o.offset(-6 + i * 4, 1, -6), 10);
        }
        if (kind == BeastKind.FENRIR) for (int i = 0; i < 4; i++) wild(level, BeastKind.WOLFCUB, o.offset(-6 + i * 4, 1, -6), 10);
        BlockPos chestAt = o.offset(0, 1, 13);
        level.setBlock(chestAt, Blocks.CHEST.defaultBlockState(), 2);
        if (level.getBlockEntity(chestAt) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
            chest.setItem(11, new ItemStack(Rpg.gold, 4 + kind.rank * 3));
            chest.setItem(13, Magic.book(Spell.values()[level.getRandom().nextInt(Spell.values().length)]));
            chest.setItem(15, new ItemStack(scroll, 2));
        }
        wild(level, kind, o.above(), 14);
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            // временные и фамильяры не переживают перезапуск сервера
            Entity e = event.getEntity();
            if (!event.getLevel().isClientSide() && event.loadedFromDisk()
                    && (e.getTags().contains("dnd_temp") || e.getTags().contains("dnd_familiar"))) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent event) -> {
            Entity source = event.getSource().getEntity();
            if (source == null) return;
            String victimOwner = ownerOf(event.getEntity());
            String sourceOwner = ownerOf(source);
            // свои своих не ранят
            if (!victimOwner.isEmpty() && (victimOwner.equals(source.getStringUUID()) || victimOwner.equals(sourceOwner))
                    || !sourceOwner.isEmpty() && sourceOwner.equals(event.getEntity().getStringUUID())) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> {
            LivingEntity dead = event.getEntity();
            if (dead.level().isClientSide()) return;
            Entity source = event.getSource().getEntity();
            ServerPlayer player = null;
            if (source instanceof ServerPlayer p) player = p;
            else if (source != null && !ownerOf(source).isEmpty()) {
                player = dead.getServer().getPlayerList().getPlayer(UUID.fromString(ownerOf(source)));
            }
            if (player != null) experience(player, dead);
            if (dead instanceof Beast beast && beast.wild()) {
                dead.spawnAtLocation(new ItemStack(Rpg.silver, 3 + beast.kind().rank * 4));
                if (beast.kind().boss) {
                    dead.spawnAtLocation(new ItemStack(Rpg.gold, 5 + beast.kind().rank * 4));
                    dead.spawnAtLocation(Magic.book(Spell.values()[dead.getRandom().nextInt(Spell.values().length)]));
                    if (player != null) {
                        state().bossKills.merge(player.getStringUUID(), 1, Integer::sum);
                        say(player, "Босс повержен: " + beast.kind().title + "! Ваш ранг: " + rankName(rank(player)), ChatFormatting.GOLD);
                    }
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("dnd")
                        .then(Commands.literal("summon")
                                .executes(c -> { menu(c.getSource().getPlayerOrException()); return 1; })
                                .then(Commands.argument("what", StringArgumentType.word())
                                        .executes(c -> summon(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "what")))))
                        .then(Commands.literal("pact").executes(c -> pact(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("strike").executes(c -> strike(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("brand").executes(c -> brand(c.getSource().getPlayerOrException()) ? 1 : 0))
                        .then(Commands.literal("familiar")
                                .executes(c -> show(c.getSource().getPlayerOrException()))
                                .then(Commands.literal("return").executes(c -> recall(c.getSource().getPlayerOrException())))
                                .then(Commands.literal("call").then(Commands.argument("n", IntegerArgumentType.integer(1))
                                        .executes(c -> call(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "n"))))))
                        .then(Commands.literal("boss").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("kind", StringArgumentType.word())
                                        .suggests((c, b) -> { for (BeastKind k : BeastKind.values()) b.suggest(k.id); return b.buildFuture(); })
                                        .executes(c -> {
                                            BeastKind kind = BeastKind.of(StringArgumentType.getString(c, "kind"));
                                            if (kind == null) return 0;
                                            var at = BlockPos.containing(c.getSource().getPosition());
                                            wild(c.getSource().getLevel(), kind, at.offset(0, 0, 8), 16);
                                            return 1;
                                        })))
                        .then(Commands.literal("lair").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("kind", StringArgumentType.word())
                                        .suggests((c, b) -> { for (BeastKind k : BeastKind.values()) if (k.boss) b.suggest(k.id); return b.buildFuture(); })
                                        .executes(c -> {
                                            BeastKind kind = BeastKind.of(StringArgumentType.getString(c, "kind"));
                                            if (kind == null) return 0;
                                            BlockPos o = BlockPos.containing(c.getSource().getPosition()).offset(0, -1, 20);
                                            lair(c.getSource().getLevel(), o, kind);
                                            State.City place = new State.City();
                                            place.x = o.getX(); place.y = o.getY(); place.z = o.getZ(); place.r = 17;
                                            state().cities.put("lair_" + kind.id, place);
                                            state().save(c.getSource().getServer());
                                            return 1;
                                        })))));
    }

    static String ownerOf(Entity e) {
        return e instanceof Beast b ? b.owner : e instanceof DndNpc n ? n.owner : "";
    }
}
