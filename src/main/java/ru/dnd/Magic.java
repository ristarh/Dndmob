package ru.dnd;

import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Магические посохи и новое оружие. */
class Magic {
    static void register(RegisterEvent event) {
        for (Spell spell : Spell.values()) {
            event.register(Registries.ITEM, DndMod.id(spell.item), () -> new Staff(spell));
        }
        for (Spell spell : Spell.values()) {
            event.register(Registries.ITEM, DndMod.id(bookId(spell)), () -> new Book(spell));
        }
        sword(event, "steel_sword", 4, -2.4f);
        sword(event, "mithril_sword", 6, -2.0f);
        sword(event, "obsidian_sword", 9, -2.8f);
        sword(event, "orc_cleaver", 5, -3.0f);
        sword(event, "dragon_blade", 6, -2.4f);
    }

    private static void sword(RegisterEvent event, String name, int damage, float speed) {
        event.register(Registries.ITEM, DndMod.id(name), () -> new SwordItem(Tiers.DIAMOND,
                new Item.Properties().attributes(SwordItem.createAttributes(Tiers.DIAMOND, damage, speed))));
    }

    static String bookId(Spell spell) { return "book_" + spell.name().toLowerCase(java.util.Locale.ROOT); }

    static ItemStack book(Spell spell) {
        return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(DndMod.id(bookId(spell))));
    }

    static ItemStack staff(Spell spell) {
        return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(DndMod.id(spell.item)));
    }

    /** Книга заклинания: прочитал - выучил и получил посох. */
    static class Book extends Item {
        private final Spell spell;

        Book(Spell spell) {
            super(new Item.Properties().stacksTo(1));
            this.spell = spell;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (player instanceof ServerPlayer sp) {
                if (!DndMod.instance.state.learned.add(sp.getStringUUID() + "|" + spell.name())) {
                    sp.displayClientMessage(Component.literal("Это заклинание вы уже знаете."), true);
                    return InteractionResultHolder.fail(stack);
                }
                DndMod.instance.state.save(sp.server);
                if (!sp.isCreative()) stack.shrink(1);
                sp.getInventory().placeItemBackInInventory(staff(spell));
                sp.sendSystemMessage(Component.literal("Вы прочитали книгу и изучили «" + spell.title + "»!")
                        .withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
    }

    static class Staff extends Item {
        private final Spell spell;

        Staff(Spell spell) {
            super(new Item.Properties().stacksTo(1));
            this.spell = spell;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (level.isClientSide() || !(player instanceof ServerPlayer sp)) return InteractionResultHolder.success(stack);
            if (!sp.isCreative() && !DndMod.instance.state.learned.contains(sp.getStringUUID() + "|" + spell.name())) {
                sp.displayClientMessage(Component.literal("Вы не знаете это заклинание. Учитесь в академии."), true);
                return InteractionResultHolder.fail(stack);
            }
            int cost = switch (spell) {
                case ATOM, METEOR -> 45;
                case REWIND, AEGIS, LIGHTNING, BLOOD -> 30;
                case FIRE, WIND, SHADOW -> 15;
                default -> 22;
            };
            if (!Mana.spend(sp, cost, spell.title)) return InteractionResultHolder.fail(stack);
            // магический круг под ногами
            for (int i = 0; i < 40; i++) {
                double a = i * Math.PI / 20;
                for (double r : new double[]{1.1, 1.7}) {
                    ((ServerLevel) level).sendParticles(spell.particle, sp.getX() + Math.cos(a) * r, sp.getY() + 0.15,
                            sp.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
                }
            }
            cast((ServerLevel) level, sp);
            sp.getCooldowns().addCooldown(this, 80);
            sp.swing(hand, true);
            return InteractionResultHolder.success(stack);
        }

        private void cast(ServerLevel level, ServerPlayer p) {
            Vec3 look = p.getViewVector(1);
            Vec3 eye = p.getEyePosition();
            Vec3 aim = p.pick(32, 0, false).getLocation();
            for (int i = 1; i <= 24; i++) {
                level.sendParticles(spell.particle, eye.x + look.x * i * 0.4, eye.y - 0.2 + look.y * i * 0.4,
                        eye.z + look.z * i * 0.4, 2, 0.05, 0.05, 0.05, 0.01);
            }
            var near = level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(9),
                    e -> e != p && e.position().subtract(p.position()).normalize().dot(look) > 0.6);
            switch (spell) {
                case DEVOUR -> near.forEach(e -> {
                    e.hurt(p.damageSources().indirectMagic(p, p), 6);
                    Vec3 pull = p.position().subtract(e.position()).normalize().scale(0.8);
                    e.push(pull.x, 0.2, pull.z);
                    p.heal(3);
                });
                case REWIND -> {
                    var data = p.getPersistentData();
                    if (data.contains("dndRewindX")) {
                        p.teleportTo(data.getDouble("dndRewindX"), data.getDouble("dndRewindY"), data.getDouble("dndRewindZ"));
                        p.setHealth(Math.max(p.getHealth(), data.getFloat("dndRewindHp")));
                        data.remove("dndRewindX");
                        p.displayClientMessage(Component.literal("Время отмотано назад..."), true);
                    } else {
                        data.putDouble("dndRewindX", p.getX());
                        data.putDouble("dndRewindY", p.getY());
                        data.putDouble("dndRewindZ", p.getZ());
                        data.putFloat("dndRewindHp", p.getHealth());
                        p.displayClientMessage(Component.literal("Миг запомнен. Примени ещё раз, чтобы вернуться."), true);
                    }
                }
                case ATOM -> {
                    level.sendParticles(spell.particle, aim.x, aim.y + 1, aim.z, 600, 3, 2, 3, 0.1);
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER, aim.x, aim.y + 1, aim.z, 3, 1, 1, 1, 0);
                    level.getEntitiesOfClass(LivingEntity.class, net.minecraft.world.phys.AABB.ofSize(aim, 10, 8, 10), e -> e != p)
                            .forEach(e -> e.hurt(p.damageSources().indirectMagic(p, p), 14));
                }
                case AEGIS -> {
                    p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 2));
                    p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 400, 2));
                    level.sendParticles(spell.particle, p.getX(), p.getY() + 1, p.getZ(), 80, 0.8, 1, 0.8, 0.2);
                }
                case STONE -> near.stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(p))).ifPresent(e -> {
                    e.hurt(p.damageSources().indirectMagic(p, p), 12);
                    e.push(look.x * 1.6, 0.4, look.z * 1.6);
                });
                case FIRE -> {
                    SmallFireball ball = new SmallFireball(level, p, look);
                    ball.setPos(eye.x + look.x, eye.y - 0.2, eye.z + look.z);
                    level.addFreshEntity(ball);
                }
                case ICE -> near.forEach(e -> {
                    e.hurt(p.damageSources().indirectMagic(p, p), 5);
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 3));
                });
                case LIGHTNING -> {
                    LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                    if (bolt != null) {
                        bolt.moveTo(aim.x, aim.y, aim.z);
                        level.addFreshEntity(bolt);
                    }
                }
                case HEAL -> {
                    p.heal(8);
                    level.sendParticles(spell.particle, p.getX(), p.getY() + 1, p.getZ(), 15, 0.6, 0.6, 0.6, 0);
                }
                case WIND -> near.forEach(e -> {
                    e.push(look.x * 2, 0.7, look.z * 2);
                    e.hurtMarked = true;
                });
                case SHADOW -> {
                    p.push(look.x * 2, 0.4, look.z * 2);
                    p.hurtMarked = true;
                    p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 80));
                }
                case EARTH -> near.forEach(e -> {
                    level.sendParticles(spell.particle, e.getX(), e.getY() + 0.5, e.getZ(), 30, 0.3, 0.8, 0.3, 0);
                    e.hurt(p.damageSources().indirectMagic(p, p), 8);
                    e.push(0, 0.6, 0);
                    e.hurtMarked = true;
                });
                case LIGHT -> near.forEach(e -> {
                    e.hurt(p.damageSources().indirectMagic(p, p), e.isInvertedHealAndHarm() ? 16 : 6);
                    e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100));
                });
                case BLOOD -> near.forEach(e -> {
                    if (e.hurt(p.damageSources().indirectMagic(p, p), 6)) p.heal(3);
                });
                case POISON -> near.forEach(e -> e.addEffect(new MobEffectInstance(MobEffects.WITHER, 120, 1)));
                case METEOR -> {
                    level.sendParticles(spell.particle, aim.x, aim.y + 4, aim.z, 60, 0.5, 3, 0.5, 0);
                    level.explode(p, aim.x, aim.y + 0.5, aim.z, 3.0f, Level.ExplosionInteraction.NONE);
                }
            }
        }
    }
}
