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
        sword(event, "orc_cleaver", 5, -3.0f);
        sword(event, "dragon_blade", 6, -2.4f);
    }

    private static void sword(RegisterEvent event, String name, int damage, float speed) {
        event.register(Registries.ITEM, DndMod.id(name), () -> new SwordItem(Tiers.DIAMOND,
                new Item.Properties().attributes(SwordItem.createAttributes(Tiers.DIAMOND, damage, speed))));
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
            }
        }
    }
}
