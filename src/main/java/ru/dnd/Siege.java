package ru.dnd;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Осадные орудия: катапульта, таран, осадная башня и летящий камень. */
public class Siege extends Entity {
    static EntityType<Siege> TYPE;
    static final int CATAPULT = 0, RAM = 1, TOWER = 2, BOULDER = 3;

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Siege.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SWING = SynchedEntityData.defineId(Siege.class, EntityDataSerializers.INT);

    String side = "";
    private Vec3 from, to;
    private int flight;
    int broken;

    public Siege(EntityType<? extends Siege> type, Level level) {
        super(type, level);
        noCulling = true;
    }

    public int kind() { return entityData.get(KIND); }

    /** Сколько тиков ещё машет рычаг катапульты. */
    public int swing() { return entityData.get(SWING); }

    static Siege spawn(ServerLevel level, int kind, String side, double x, double y, double z, float yaw) {
        Siege engine = TYPE.create(level);
        if (engine == null) return null;
        engine.entityData.set(KIND, kind);
        engine.side = side;
        engine.moveTo(x, y, z, yaw, 0);
        level.addFreshEntity(engine);
        return engine;
    }

    void throwAt(Vec3 target) {
        entityData.set(SWING, 20);
        Siege rock = spawn((ServerLevel) level(), BOULDER, side, getX(), getY() + 3, getZ(), getYRot());
        if (rock == null) return;
        rock.from = rock.position();
        rock.to = target;
        level().playSound(null, blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.HOSTILE, 3f, 0.5f);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, CATAPULT);
        builder.define(SWING, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) return;
        if (swing() > 0) entityData.set(SWING, swing() - 1);
        if (kind() != BOULDER) return;
        if (from == null) { discard(); return; }
        double t = ++flight / 40.0;
        Vec3 at = from.lerp(to, Math.min(1, t)).add(0, Math.sin(Math.PI * Math.min(1, t)) * 14, 0);
        setPos(at.x, at.y, at.z);
        ServerLevel server = (ServerLevel) level();
        server.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, 2, 0.2, 0.2, 0.2, 0);
        if (t < 1) return;
        server.sendParticles(ParticleTypes.EXPLOSION, to.x, to.y + 1, to.z, 6, 1.5, 0.5, 1.5, 0);
        server.playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 3f, 0.9f);
        // камень бьёт только чужих и не рушит блоки
        for (DndNpc npc : server.getEntitiesOfClass(DndNpc.class, new AABB(to, to).inflate(3.5))) {
            if (npc.role.startsWith("war:") && !npc.role.equals("war:" + side)) npc.hurt(damageSources().explosion(this, null), 30);
        }
        discard();
    }

    /** Таран и башня катятся вперёд; таран проламывает то, что мешает. */
    void roll(double x, double z) {
        double dx = x - getX(), dz = z - getZ(), d = Math.hypot(dx, dz);
        if (d < 2) return;
        double nx = getX() + dx / d * 0.08, nz = getZ() + dz / d * 0.08;
        setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
        BlockPos ahead = BlockPos.containing(nx + dx / d * 2.5, getY() + 0.5, nz + dz / d * 2.5);
        if (!level().getBlockState(ahead).getCollisionShape(level(), ahead).isEmpty()) {
            if (kind() == RAM && tickCount % 30 == 0 && broken < 60) {
                for (int side = -2; side <= 2; side++) for (int y = 0; y < 3; y++) {
                    BlockPos hit = ahead.offset((int) Math.round(-dz / d * side), y, (int) Math.round(dx / d * side));
                    if (level().getBlockState(hit).isAir() || level().getBlockEntity(hit) != null) continue;
                    level().destroyBlock(hit, false);
                    broken++;
                }
                level().playSound(null, ahead, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.HOSTILE, 3f, 0.6f);
            }
            return;
        }
        setPos(nx, getY(), nz);
    }

    // после перезахода осадные орудия не остаются
    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
