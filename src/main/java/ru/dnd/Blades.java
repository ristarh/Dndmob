package ru.dnd;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;

/** Клинки-рассекатели: у каждого свой стиль из четырёх ката. */
class Blades {
    private enum Shape { ARC, DASH, SPIN, RISE, WAVE, FLURRY }

    private record Kata(String name, Shape shape, int cost, float damage) {}

    enum Style {
        MOON("blade_moon", "Стиль лунной тени", 0.65f, 0.45f, 1f, ParticleTypes.END_ROD,
                new Kata("Первая ката: Серп новолуния", Shape.ARC, 15, 9), new Kata("Вторая ката: Лунная дорожка", Shape.WAVE, 25, 10),
                new Kata("Третья ката: Хоровод теней", Shape.SPIN, 35, 11), new Kata("Четвёртая ката: Полное затмение", Shape.FLURRY, 55, 6)),
        THUNDER("blade_thunder", "Стиль грозового шага", 1f, 0.9f, 0.2f, ParticleTypes.ELECTRIC_SPARK,
                new Kata("Первая ката: Миг молнии", Shape.DASH, 20, 11), new Kata("Вторая ката: Раскат", Shape.ARC, 15, 9),
                new Kata("Третья ката: Громовое кольцо", Shape.SPIN, 35, 11), new Kata("Четвёртая ката: Шесть разрядов", Shape.FLURRY, 55, 6)),
        FLAME("blade_flame", "Стиль алого пламени", 1f, 0.35f, 0.1f, ParticleTypes.FLAME,
                new Kata("Первая ката: Искра", Shape.ARC, 15, 9), new Kata("Вторая ката: Восходящее пламя", Shape.RISE, 22, 10),
                new Kata("Третья ката: Огненное колесо", Shape.SPIN, 35, 12), new Kata("Четвёртая ката: Крыло феникса", Shape.WAVE, 50, 15)),
        WATER("blade_water", "Стиль тихого течения", 0.25f, 0.6f, 1f, ParticleTypes.SPLASH,
                new Kata("Первая ката: Гладь", Shape.ARC, 12, 8), new Kata("Вторая ката: Стремнина", Shape.DASH, 20, 9),
                new Kata("Третья ката: Водоворот", Shape.SPIN, 30, 9), new Kata("Четвёртая ката: Девятый вал", Shape.WAVE, 45, 13));

        final String item, title;
        final ParticleOptions color, spark;
        final Kata[] kata;

        Style(String item, String title, float r, float g, float b, ParticleOptions spark, Kata... kata) {
            this.item = item;
            this.title = title;
            this.color = new DustParticleOptions(new Vector3f(r, g, b), 1.6f);
            this.spark = spark;
            this.kata = kata;
        }
    }

    static void register(RegisterEvent event) {
        for (Style style : Style.values()) {
            event.register(Registries.ITEM, DndMod.id(style.item), () -> new Katana(style));
        }
    }

    static class Katana extends SwordItem {
        private final Style style;

        Katana(Style style) {
            super(Tiers.DIAMOND, new Item.Properties().attributes(SwordItem.createAttributes(Tiers.DIAMOND, 5, -2.2f)));
            this.style = style;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.success(stack);
            String key = "dndKata_" + style.item;
            int index = p.getPersistentData().getInt(key) % style.kata.length;
            if (p.isShiftKeyDown()) {
                index = (index + 1) % style.kata.length;
                p.getPersistentData().putInt(key, index);
                p.displayClientMessage(Component.literal("§e" + style.title + " — " + style.kata[index].name()), true);
                return InteractionResultHolder.success(stack);
            }
            Kata kata = style.kata[index];
            if (!Mana.spend(p, kata.cost(), kata.name())) return InteractionResultHolder.fail(stack);
            perform(p, style, kata, hand);
            p.getCooldowns().addCooldown(this, 20 + kata.cost() / 2);
            return InteractionResultHolder.success(stack);
        }
    }

    private static void perform(ServerPlayer p, Style style, Kata kata, InteractionHand hand) {
        ServerLevel level = p.serverLevel();
        p.swing(hand, true);
        sound(level, p, 0.9f);
        switch (kata.shape()) {
            case ARC -> {
                // полумесяц разворачивается слева направо
                for (int step = 0; step < 5; step++) {
                    int s = step;
                    Mana.later(step, () -> arc(level, p, style, -75 + s * 30, -45 + s * 30, 3.2));
                }
                Mana.later(2, () -> strike(level, p, style, p.position(), 4.5, 0.3, kata.damage(), new HashSet<>()));
            }
            case DASH -> {
                Vec3 flat = forward(p);
                Set<LivingEntity> hit = new HashSet<>();
                for (int step = 0; step < 8; step++) {
                    Mana.later(step, () -> {
                        Vec3 delta = flat.scale(1.1);
                        if (level.noCollision(p, p.getBoundingBox().move(delta))) {
                            p.teleportTo(p.getX() + delta.x, p.getY(), p.getZ() + delta.z);
                        }
                        level.sendParticles(style.color, p.getX(), p.getY() + 1, p.getZ(), 14, 0.25, 0.4, 0.25, 0);
                        level.sendParticles(style.spark, p.getX(), p.getY() + 1, p.getZ(), 8, 0.3, 0.5, 0.3, 0.05);
                        strike(level, p, style, p.position(), 2, -1, kata.damage(), hit);
                    });
                }
            }
            case SPIN -> {
                Set<LivingEntity> hit = new HashSet<>();
                for (int step = 0; step < 12; step++) {
                    int s = step;
                    Mana.later(step, () -> {
                        double radius = 1.5 + s * 0.3;
                        arc(level, p, style, s * 60, s * 60 + 150, radius);
                        strike(level, p, style, p.position(), radius + 0.5, -1, kata.damage(), hit);
                        if (s % 4 == 0) sound(level, p, 1.2f);
                    });
                }
            }
            case RISE -> {
                Vec3 look = forward(p);
                Vec3 base = p.position().add(look.scale(1.8));
                for (int step = 0; step < 8; step++) {
                    int s = step;
                    Mana.later(step, () -> {
                        Vec3 at = base.add(look.scale(s * 0.25));
                        level.sendParticles(style.color, at.x, at.y + s * 0.45, at.z, 20, 0.35, 0.2, 0.35, 0);
                        level.sendParticles(style.spark, at.x, at.y + s * 0.45, at.z, 10, 0.4, 0.2, 0.4, 0.02);
                    });
                }
                Mana.later(3, () -> strike(level, p, style, base, 2.5, -1, kata.damage(), new HashSet<>()).forEach(e -> {
                    e.push(0, 0.9, 0);
                    e.hurtMarked = true;
                }));
            }
            case WAVE -> {
                Vec3 look = p.getViewVector(1);
                Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
                Vec3 start = p.getEyePosition().add(0, -0.4, 0);
                Set<LivingEntity> hit = new HashSet<>();
                for (int step = 0; step < 16; step++) {
                    int s = step;
                    Mana.later(step, () -> {
                        Vec3 center = start.add(look.scale(1.5 + s));
                        for (int i = -8; i <= 8; i++) {                 // летящий полумесяц
                            double w = i / 8.0;
                            Vec3 at = center.add(side.scale(w * 2.2)).add(look.scale(-w * w * 1.6));
                            level.sendParticles(style.color, at.x, at.y, at.z, 2, 0.05, 0.08, 0.05, 0);
                        }
                        level.sendParticles(style.spark, center.x, center.y, center.z, 6, 0.6, 0.2, 0.6, 0.02);
                        strike(level, p, style, center.add(0, -1, 0), 2.3, -1, kata.damage(), hit);
                    });
                }
            }
            case FLURRY -> {
                for (int step = 0; step < 6; step++) {
                    int s = step;
                    Mana.later(step * 4, () -> {
                        p.swing(hand, true);
                        sound(level, p, 0.8f + s * 0.12f);
                        int from = s % 2 == 0 ? -80 : 80;
                        for (int i = 0; i < 4; i++) arc(level, p, style, from + (s % 2 == 0 ? i * 40 : -i * 40), from + (s % 2 == 0 ? i * 40 + 40 : -i * 40 + 40), 2.5 + s * 0.3);
                        strike(level, p, style, p.position(), 5, 0.2, kata.damage(), new HashSet<>());
                    });
                }
            }
        }
    }

    private static void sound(ServerLevel level, ServerPlayer p, float pitch) {
        level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1f, pitch);
    }

    private static Vec3 forward(ServerPlayer p) {
        double yaw = Math.toRadians(p.getYRot());
        return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    /** Кусок дуги вокруг героя, углы в градусах от направления взгляда. */
    private static void arc(ServerLevel level, ServerPlayer p, Style style, double from, double to, double radius) {
        for (double a = from; a <= to; a += 7) {
            double yaw = Math.toRadians(p.getYRot() + a);
            double x = p.getX() - Math.sin(yaw) * radius, z = p.getZ() + Math.cos(yaw) * radius;
            level.sendParticles(style.color, x, p.getY() + 1.1, z, 2, 0.05, 0.1, 0.05, 0);
        }
        double mid = Math.toRadians(p.getYRot() + (from + to) / 2);
        level.sendParticles(style.spark, p.getX() - Math.sin(mid) * radius, p.getY() + 1.1, p.getZ() + Math.cos(mid) * radius, 4, 0.2, 0.2, 0.2, 0.02);
    }

    /** Ранит врагов рядом с точкой. Мирных жителей и своих спутников не задевает. */
    private static Set<LivingEntity> strike(ServerLevel level, ServerPlayer p, Style style, Vec3 center, double radius,
                                            double cone, float damage, Set<LivingEntity> already) {
        Set<LivingEntity> hurt = new HashSet<>();
        Vec3 look = forward(p);
        var box = new net.minecraft.world.phys.AABB(center, center).inflate(radius, 2.5, radius);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            if (e == p || already.contains(e) || Familiars.ownerOf(e).equals(p.getStringUUID())) continue;
            if (e instanceof DndNpc npc && (npc.mood() == DndNpc.CALM && npc.getTarget() != p || !npc.owner.isEmpty())) continue;
            Vec3 to = e.position().subtract(p.position()).multiply(1, 0, 1).normalize();
            if (cone > -1 && to.dot(look) < cone) continue;
            already.add(e);
            hurt.add(e);
            e.invulnerableTime = 0;
            e.hurt(p.damageSources().playerAttack(p), damage);
            switch (style) {
                case FLAME -> e.igniteForSeconds(4);
                case THUNDER -> e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 4));
                case MOON -> e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1));
                case WATER -> p.heal(1);
            }
        }
        return hurt;
    }
}
