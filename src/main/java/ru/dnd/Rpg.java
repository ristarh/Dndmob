package ru.dnd;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;

/** Валюта Астерии, зелья, классы героев и отряды. */
class Rpg {
    static Item silver, gold;
    private static final int HIRE_PRICE = 30;

    enum Potion {
        HEALTH("potion_health", "Зелье лечения", 8), STRENGTH("potion_strength", "Зелье силы", 14),
        SPEED("potion_speed", "Зелье скорости", 10), STONE("potion_stone", "Зелье каменной кожи", 16),
        NIGHT("potion_night", "Зелье кошачьего глаза", 6), ANTIDOTE("potion_antidote", "Противоядие", 5);

        final String id, title;
        final int price;

        Potion(String id, String title, int price) { this.id = id; this.title = title; this.price = price; }
    }

    enum Hero {
        WARRIOR("Воин", 8, 2, 0, 4), MAGE("Маг", 0, 0, 0.01, 0), ARCHER("Лучник", 0, 0, 0.015, 0),
        ROGUE("Разбойник", 0, 1, 0.025, 0), HEALER("Целитель", 4, 0, 0, 2), PALADIN("Паладин", 10, 1, -0.005, 6), SUMMONER("Призыватель", 2, 0, 0.005, 2);

        final String title;
        final double health, damage, speed, armor;

        Hero(String title, double health, double damage, double speed, double armor) {
            this.title = title; this.health = health; this.damage = damage; this.speed = speed; this.armor = armor;
        }
    }

    static void registerItems(RegisterEvent event) {
        event.register(Registries.ITEM, DndMod.id("silver_coin"), () -> silver = new Item(new Item.Properties()));
        event.register(Registries.ITEM, DndMod.id("gold_coin"), () -> gold = new Item(new Item.Properties()));
        for (Potion potion : Potion.values()) {
            event.register(Registries.ITEM, DndMod.id(potion.id), () -> new Flask(potion));
        }
    }

    static class Flask extends Item {
        private final Potion potion;

        Flask(Potion potion) {
            super(new Item.Properties().stacksTo(16));
            this.potion = potion;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide()) {
                switch (potion) {
                    case HEALTH -> player.heal(12);
                    case STRENGTH -> player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 1200, 1));
                    case SPEED -> player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1800, 1));
                    case STONE -> player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 1200, 1));
                    case NIGHT -> player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 3600));
                    case ANTIDOTE -> player.removeEffect(MobEffects.POISON);
                }
                player.getCooldowns().addCooldown(this, 40);
                if (!player.isCreative()) stack.shrink(1);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
    }

    // ---------- деньги: 1 золотая = 10 серебряных ----------
    static int money(ServerPlayer p) {
        return p.getInventory().countItem(silver) + 10 * p.getInventory().countItem(gold);
    }

    static void give(ServerPlayer p, int amount) {
        // стопками: иначе лишнее падает на землю одной кучей в тысячи монет и ломает сохранение
        for (int left = amount / 10; left > 0; ) {
            ItemStack stack = new ItemStack(gold, left);
            stack.setCount(Math.min(left, stack.getMaxStackSize()));
            left -= stack.getCount();
            p.getInventory().placeItemBackInInventory(stack);
        }
        if (amount % 10 > 0) p.getInventory().placeItemBackInInventory(new ItemStack(silver, amount % 10));
    }

    static boolean take(ServerPlayer p, int amount) {
        int total = money(p);
        if (total < amount) {
            say(p, "Не хватает денег: нужно " + amount + " серебра, у вас " + total + ".", ChatFormatting.YELLOW);
            return false;
        }
        p.getInventory().clearOrCountMatchingItems(s -> s.is(silver), p.getInventory().countItem(silver), p.inventoryMenu.getCraftSlots());
        p.getInventory().clearOrCountMatchingItems(s -> s.is(gold), p.getInventory().countItem(gold), p.inventoryMenu.getCraftSlots());
        give(p, total - amount);
        return true;
    }

    private static void say(ServerPlayer p, String text, ChatFormatting color) {
        p.sendSystemMessage(Component.literal(text).withStyle(color));
    }

    private static void button(ServerPlayer p, String label, String command) {
        p.sendSystemMessage(Component.literal(label).withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))));
    }

    // ---------- классы ----------
    private static void modify(ServerPlayer p, Holder<Attribute> attribute, double value) {
        AttributeInstance instance = p.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(DndMod.id("class"));
        if (value != 0) {
            instance.addPermanentModifier(new AttributeModifier(DndMod.id("class"), value, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static Hero heroOf(ServerPlayer p) {
        String name = DndMod.instance.state.classes.get(p.getStringUUID());
        return name == null ? null : Hero.valueOf(name);
    }

    static void apply(ServerPlayer p) {
        Hero hero = heroOf(p);
        if (hero == null) return;
        int lessons = DndMod.instance.state.lessons.getOrDefault(p.getStringUUID(), 0);
        modify(p, Attributes.MAX_HEALTH, hero.health + lessons * 2);
        modify(p, Attributes.ATTACK_DAMAGE, hero.damage + lessons * 0.4);
        modify(p, Attributes.MOVEMENT_SPEED, hero.speed);
        modify(p, Attributes.ARMOR, hero.armor);
    }

    static int choose(ServerPlayer p, String id) {
        Hero hero;
        try {
            hero = Hero.valueOf(id.toUpperCase());
        } catch (IllegalArgumentException e) {
            say(p, "Классы: warrior, mage, archer, rogue, healer, paladin, summoner", ChatFormatting.YELLOW);
            return 0;
        }
        if (heroOf(p) != null && !p.isCreative()) {
            say(p, "Класс выбирается один раз.", ChatFormatting.YELLOW);
            return 0;
        }
        DndMod.instance.state.classes.put(p.getStringUUID(), hero.name());
        apply(p);
        List<ItemStack> kit = switch (hero) {
            case WARRIOR -> List.of(new ItemStack(Items.IRON_SWORD), new ItemStack(Items.SHIELD));
            case MAGE -> List.of(item("fire_staff"));
            case ARCHER -> List.of(new ItemStack(Items.BOW), new ItemStack(Items.ARROW, 64));
            case ROGUE -> List.of(new ItemStack(Items.IRON_SWORD), item("potion_speed"));
            case HEALER -> List.of(item("life_staff"), item("potion_health"), item("potion_antidote"));
            case PALADIN -> List.of(new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_CHESTPLATE));
            case SUMMONER -> List.of(item("contract_scroll"), item("contract_scroll"), item("summon_circle"));
        };
        kit.forEach(p.getInventory()::placeItemBackInInventory);
        if (hero == Hero.MAGE) DndMod.instance.state.learned.add(p.getStringUUID() + "|FIRE");
        if (hero == Hero.HEALER) DndMod.instance.state.learned.add(p.getStringUUID() + "|HEAL");
        give(p, 20);
        DndMod.instance.state.save(p.server);
        say(p, "Ваш класс: " + hero.title + ". Умение: /dnd skill", ChatFormatting.GOLD);
        return 1;
    }

    private static ItemStack item(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(DndMod.id(id)));
    }

    private static int skill(ServerPlayer p) {
        Hero hero = heroOf(p);
        if (hero == null) {
            say(p, "Сначала выберите класс: /dnd class", ChatFormatting.YELLOW);
            return 0;
        }
        if (p.getCooldowns().isOnCooldown(silver)) {
            say(p, "Умение ещё перезаряжается.", ChatFormatting.YELLOW);
            return 0;
        }
        var level = p.serverLevel();
        var enemies = level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(6), m -> m instanceof Enemy || m instanceof Beast b && b.wild());
        switch (hero) {
            case WARRIOR -> enemies.forEach(m -> { m.hurt(p.damageSources().playerAttack(p), 8); m.knockback(1.2, p.getX() - m.getX(), p.getZ() - m.getZ()); });
            case MAGE -> enemies.forEach(m -> { m.hurt(p.damageSources().indirectMagic(p, p), 10); m.setRemainingFireTicks(80); });
            case ARCHER -> p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 2));
            case ROGUE -> p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 160));
            case HEALER -> level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(8),
                    e -> e == p || e instanceof DndNpc n && n.owner.equals(p.getStringUUID())).forEach(e -> e.heal(14));
            case PALADIN -> p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 2));
            case SUMMONER -> level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(24),
                    m -> Familiars.ownerOf(m).equals(p.getStringUUID())).forEach(m -> {
                        m.heal(30);
                        m.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 300, 1));
                    });
        }
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANT, p.getX(), p.getY() + 1, p.getZ(), 80, 1.5, 0.8, 1.5, 0.1);
        p.getCooldowns().addCooldown(silver, 600);
        return 1;
    }

    // ---------- отряд ----------
    private static List<DndNpc> party(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(DndNpc.class, p.getBoundingBox().inflate(64),
                n -> n.owner.equals(p.getStringUUID()) && !n.getTags().contains("dnd_familiar"));
    }

    private static int hire(ServerPlayer p) {
        DndNpc npc = DndMod.instance.talkingTo(p);
        if (npc == null || !npc.role.equals("adventurer") || !npc.owner.isEmpty()) {
            say(p, "Поговорите со свободным авантюристом в гильдии.", ChatFormatting.YELLOW);
            return 0;
        }
        if (party(p).size() >= 3) {
            say(p, "В отряде уже три спутника.", ChatFormatting.YELLOW);
            return 0;
        }
        if (!take(p, HIRE_PRICE)) return 0;
        npc.owner = p.getStringUUID();
        npc.clearRestriction();
        DndMod.instance.endTalk(p);
        say(p, npc.getName().getString() + " теперь в вашем отряде!", ChatFormatting.GREEN);
        return 1;
    }

    private static int dismiss(ServerPlayer p) {
        party(p).forEach(n -> { n.owner = ""; n.setTarget(null); n.restrictTo(n.blockPosition(), 8); });
        say(p, "Отряд распущен.", ChatFormatting.YELLOW);
        return 1;
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer p) apply(p);
        });
        // монстры роняют монеты
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> {
            var dead = event.getEntity();
            if (dead.level().isClientSide() || !(dead instanceof Enemy)) return;
            boolean boss = dead.getTags().contains("dnd_boss");
            if (boss) dead.spawnAtLocation(new ItemStack(gold, 15));
            else if (event.getSource().getEntity() instanceof ServerPlayer) {
                dead.spawnAtLocation(new ItemStack(silver, 1 + dead.getRandom().nextInt(3)));
            }
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("dnd")
                        .then(Commands.literal("class")
                                .executes(c -> {
                                    ServerPlayer p = c.getSource().getPlayerOrException();
                                    for (Hero h : Hero.values()) button(p, "[" + h.title + "]", "/dnd class " + h.name().toLowerCase());
                                    return 1;
                                })
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .executes(c -> choose(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "name")))))
                        .then(Commands.literal("skill").executes(c -> skill(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("hire").executes(c -> hire(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("dismiss").executes(c -> dismiss(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("money").executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            say(p, "Кошелёк: " + money(p) + " серебра.", ChatFormatting.GOLD);
                            return 1;
                        }))
                        .then(Commands.literal("exchange").executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            int emeralds = p.getInventory().countItem(Items.EMERALD);
                            p.getInventory().clearOrCountMatchingItems(s -> s.is(Items.EMERALD), emeralds, p.inventoryMenu.getCraftSlots());
                            give(p, emeralds);
                            say(p, "Обменяно изумрудов: " + emeralds, ChatFormatting.GOLD);
                            return 1;
                        }))
                        .then(Commands.literal("potions")
                                .executes(c -> {
                                    ServerPlayer p = c.getSource().getPlayerOrException();
                                    for (Potion potion : Potion.values()) {
                                        button(p, "[" + potion.title + ": " + potion.price + " серебра]", "/dnd potions " + potion.id);
                                    }
                                    return 1;
                                })
                                .then(Commands.argument("id", StringArgumentType.word()).executes(c -> {
                                    ServerPlayer p = c.getSource().getPlayerOrException();
                                    String id = StringArgumentType.getString(c, "id");
                                    DndNpc seller = DndMod.instance.talkingTo(p);
                                    if (seller == null || seller.isGuard()) {
                                        say(p, "Зелья покупают в разговоре с жителем.", ChatFormatting.YELLOW);
                                        return 0;
                                    }
                                    for (Potion potion : Potion.values()) {
                                        if (potion.id.equals(id) && take(p, potion.price)) {
                                            p.getInventory().placeItemBackInInventory(item(potion.id));
                                            return 1;
                                        }
                                    }
                                    return 0;
                                })))));
    }
}
