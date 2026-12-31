package ru.dnd;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Один класс на всех монстров: дикий (босс), фамильяр игрока или призванная тень. */
public class Beast extends PathfinderMob {
    private static final EntityDataAccessor<String> KIND = SynchedEntityData.defineId(Beast.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> SHADOW = SynchedEntityData.defineId(Beast.class, EntityDataSerializers.BOOLEAN);

    String owner = "";      // пусто = дикий
    private int special = 60;
    private ServerBossEvent bar;

    public Beast(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 4)
                .add(Attributes.FOLLOW_RANGE, 20)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(KIND, "spiderling");
        builder.define(SHADOW, false);
    }

    BeastKind kind() {
        BeastKind kind = BeastKind.of(entityData.get(KIND));
        return kind == null ? BeastKind.SPIDERLING : kind;
    }

    public String kindId() { return entityData.get(KIND); }

    public boolean shadow() { return entityData.get(SHADOW); }

    boolean wild() { return owner.isEmpty() && !shadow(); }

    void setShadow() { entityData.set(SHADOW, true); }

    /** Задаёт вид и силу. power: 1.0 = обычный. */
    void setup(BeastKind kind, double power, float sizeFactor) {
        entityData.set(KIND, kind.id);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(kind.health * power);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(kind.damage * power);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(kind.speed);
        getAttribute(Attributes.SCALE).setBaseValue(kind.scale * sizeFactor);
        setHealth(getMaxHealth());
        setCustomName(Component.literal(kind.title + " [" + Familiars.rankName(kind.rank) + "]"));
        setCustomNameVisible(true);
        refreshDimensions();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIND.equals(key)) refreshDimensions();
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        BeastKind kind = kind();
        // базовый размер делится на масштаб: игра сама умножит обратно
        return EntityDimensions.scalable(kind.width / kind.scale, kind.height / kind.scale);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.6));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10f));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, e -> wild()));
    }

    private boolean friend(Entity other) {
        if (owner.isEmpty()) return false;
        return other.getStringUUID().equals(owner)
                || other instanceof Beast b && b.owner.equals(owner)
                || other instanceof DndNpc n && n.owner.equals(owner);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !friend(target) && super.canAttack(target);
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
        if (level().isClientSide()) {
            if (shadow() && tickCount % 3 == 0) {
                level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, getRandomX(1), getRandomY(), getRandomZ(1), 0, 0.02, 0);
            }
            return;
        }
        if (!isAlive() || isNoAi()) return;
        if (!owner.isEmpty() && tickCount % 10 == 0) follow();
        LivingEntity target = getTarget();
        if (friend(this) || target != null && friend(target)) setTarget(null);
        if (special > 0) special--;
        else if (getTarget() != null && distanceToSqr(getTarget()) < 196 && hasLineOfSight(getTarget())) {
            ability(getTarget());
            special = 90;
        }
        if (bar != null) bar.setProgress(getHealth() / getMaxHealth());
    }

    /** Фамильяр и тень идут за хозяином и бьют тех, с кем тот дерётся. */
    private void follow() {
        Player player = level().getPlayerByUUID(UUID.fromString(owner));
        if (player == null) return;
        LivingEntity foe = player.getLastHurtByMob() != null ? player.getLastHurtByMob() : player.getLastHurtMob();
        if (foe == null || !foe.isAlive() || friend(foe) || foe instanceof Player || distanceToSqr(foe) > 400) {
            foe = level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(10),
                    m -> m.isAlive() && (m instanceof Enemy || m instanceof Beast b && b.wild())).stream().findFirst().orElse(null);
        }
        if (foe != null) {
            setTarget(foe);
            return;
        }
        setTarget(null);
        if (distanceToSqr(player) > 576) teleportTo(player.getX() + 2, player.getY(), player.getZ() + 2);
        else if (distanceToSqr(player) > 25) getNavigation().moveTo(player, 1.2);
    }

    /** Особый приём раз в несколько секунд. */
    private void ability(LivingEntity target) {
        ServerLevel level = (ServerLevel) level();
        float power = (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.6f;
        swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        switch (kind()) {
            case DRAGON -> breath(level, target, ParticleTypes.FLAME, power, null, 100);
            case PHOENIX, SPIRIT_FIRE -> breath(level, target, ParticleTypes.FLAME, power, null, 60);
            case FROST_DRAGON -> breath(level, target, ParticleTypes.SNOWFLAKE, power, new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 3), 0);
            case BONE_DRAGON -> breath(level, target, ParticleTypes.SOUL, power, new MobEffectInstance(MobEffects.WITHER, 100, 1), 0);
            case SERPENT, SPIRIT_WATER -> breath(level, target, ParticleTypes.SPLASH, power, new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), 0);
            case SPIDER, SPIDERLING -> breath(level, target, ParticleTypes.ITEM_SNOWBALL, power * 0.5f, new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 4), 0);
            case SCORPION -> breath(level, target, ParticleTypes.ITEM_SLIME, power, new MobEffectInstance(MobEffects.POISON, 120, 1), 0);
            case BAT -> { breath(level, target, ParticleTypes.SCULK_SOUL, power, new MobEffectInstance(MobEffects.DARKNESS, 80), 0); heal(power); }
            case SPIRIT_WIND -> { breath(level, target, ParticleTypes.CLOUD, power, null, 0); target.push(0, 0.9, 0); target.hurtMarked = true; }
            default -> {   // удар по земле
                level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.3, getZ(), 6, 1.5, 0.1, 1.5, 0);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3), e -> e != this && !friend(e))) {
                    e.hurt(damageSources().mobAttack(this), power);
                    e.knockback(1.2, getX() - e.getX(), getZ() - e.getZ());
                    e.hurtMarked = true;
                }
            }
        }
    }

    private void breath(ServerLevel level, LivingEntity target, ParticleOptions particle, float damage,
                        MobEffectInstance effect, int fire) {
        Vec3 from = getEyePosition();
        Vec3 step = target.getEyePosition().subtract(from).scale(1.0 / 16);
        for (int i = 1; i <= 16; i++) {
            Vec3 at = from.add(step.scale(i));
            level.sendParticles(particle, at.x, at.y, at.z, 6, i * 0.03, i * 0.03, i * 0.03, 0.01);
        }
        target.hurt(damageSources().indirectMagic(this, this), damage);
        if (effect != null) target.addEffect(new MobEffectInstance(effect));
        if (fire > 0) target.setRemainingFireTicks(fire);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (!wild() || !kind().boss) return;
        if (bar == null) bar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        bar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        if (bar != null) bar.removePlayer(player);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (bar != null) bar.removeAllPlayers();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("DndKind", kindId());
        tag.putBoolean("DndShadow", shadow());
        tag.putString("DndOwner", owner);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("DndKind")) entityData.set(KIND, tag.getString("DndKind"));
        entityData.set(SHADOW, tag.getBoolean("DndShadow"));
        owner = tag.getString("DndOwner");
    }
}
