package ru.dnd;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;

import java.util.List;

/** Пять богинь из саркофагов: ходят за героем и помогают своей силой. */
enum Goddess {
    AQUA("aqua", "Аквелина, богиня вод", "Воды, очистите его раны!", Spell.ICE, ParticleTypes.SPLASH, 0),
    FORTUNE("fortune", "Тиарель, богиня удачи", "Сегодня тебе повезёт, герой!", Spell.LIGHT, ParticleTypes.WAX_ON, 1),
    WAR("war", "Вальгейра, богиня войны", "В бой! Я разделю твою ярость.", Spell.FIRE, ParticleTypes.FLAME, 2),
    MOON("moon", "Луниэль, богиня луны", "Замрите в лунном свете.", Spell.ICE, ParticleTypes.SNOWFLAKE, 0),
    SUN("sun", "Солария, богиня света", "Свет испепелит тьму!", Spell.LIGHT, ParticleTypes.END_ROD, 1);

    final String id, title, cry;
    final Spell spell;
    final ParticleOptions particle;
    final int look;

    Goddess(String id, String title, String cry, Spell spell, ParticleOptions particle, int look) {
        this.id = id; this.title = title; this.cry = cry; this.spell = spell; this.particle = particle; this.look = look;
    }

    static Goddess of(String id) {
        for (Goddess g : values()) if (g.id.equals(id)) return g;
        return null;
    }

    void summon(ServerPlayer p, BlockPos at) {
        DndNpc npc = Build.person(p.serverLevel(), at, "angel", look, title,
                "goddess:" + id, 8);
        if (npc == null) return;
        npc.persona = "Ты " + title + ", спала в древнем саркофаге. Герой тебя разбудил, и теперь ты идёшь с ним. Говоришь как богиня из аниме: тепло и немного гордо.";
        npc.owner = p.getStringUUID();
        npc.clearRestriction();
        npc.setInvulnerable(true);
        p.serverLevel().sendParticles(particle, at.getX() + 0.5, at.getY() + 1.5, at.getZ() + 0.5, 200, 0.6, 1.2, 0.6, 0.05);
        p.sendSystemMessage(Component.literal(title + " пробудилась и пойдёт за тобой!").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    /** Вызывается у богини каждый тик. */
    static void act(DndNpc npc) {
        Goddess g = of(npc.role.substring("goddess:".length()));
        if (g == null) return;
        ServerLevel level = (ServerLevel) npc.level();
        if (npc.tickCount % 4 == 0) {                       // нимб
            double y = npc.getY() + npc.getBbHeight() + 0.35;
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + npc.tickCount * 0.1;
                level.sendParticles(g.particle == ParticleTypes.SPLASH ? ParticleTypes.NAUTILUS : g.particle,
                        npc.getX() + Math.cos(a) * 0.45, y, npc.getZ() + Math.sin(a) * 0.45, 1, 0, 0, 0, 0);
            }
        }
        if (npc.tickCount % 60 != 0 || !(level.getPlayerByUUID(java.util.UUID.fromString(npc.owner)) instanceof ServerPlayer p)) return;
        if (npc.distanceToSqr(p) > 400) return;
        List<LivingEntity> foes = level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(10),
                e -> e.isAlive() && (e instanceof Enemy || e instanceof Beast b && b.owner.isEmpty() || e == npc.getTarget()));
        if (foes.isEmpty() && p.getHealth() >= p.getMaxHealth()) return;
        npc.cast(g.spell);
        if (npc.tickCount % 240 == 0) p.displayClientMessage(Component.literal(g.title + ": " + g.cry), true);
        for (LivingEntity e : foes) {
            level.sendParticles(g.particle, e.getX(), e.getY() + 1, e.getZ(), 25, 0.4, 0.8, 0.4, 0.05);
            switch (g) {
                case AQUA -> { e.hurt(npc.damageSources().indirectMagic(npc, npc), 5); e.knockback(1.2, npc.getX() - e.getX(), npc.getZ() - e.getZ()); }
                case FORTUNE -> { if (level.random.nextInt(3) == 0) e.hurt(npc.damageSources().indirectMagic(npc, npc), 18); }
                case WAR -> e.hurt(npc.damageSources().indirectMagic(npc, npc), 11);
                case MOON -> { e.hurt(npc.damageSources().indirectMagic(npc, npc), 5); e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 4)); }
                case SUN -> { e.hurt(npc.damageSources().indirectMagic(npc, npc), 8); e.igniteForSeconds(4); }
            }
        }
        switch (g) {
            case AQUA -> p.heal(8);
            case FORTUNE -> { p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 1)); p.addEffect(new MobEffectInstance(MobEffects.LUCK, 200, 1)); p.heal(2); }
            case WAR -> p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 120, 1));
            case MOON -> { p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 120, 1)); p.heal(2); }
            case SUN -> p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
        }
    }
}
