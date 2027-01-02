package ru.dnd;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class DndNpc extends PathfinderMob {
    private static final EntityDataAccessor<String> RACE = SynchedEntityData.defineId(DndNpc.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(DndNpc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MOOD = SynchedEntityData.defineId(DndNpc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> WOUNDS = SynchedEntityData.defineId(DndNpc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> HOLLOW = SynchedEntityData.defineId(DndNpc.class, EntityDataSerializers.BOOLEAN);
    static final int CALM = 0, BEG = 1, FLEE = 2, SURRENDER = 3;
    String persona = "";
    private static final EntityDataAccessor<Integer> CASTING = SynchedEntityData.defineId(DndNpc.class, EntityDataSerializers.INT);
    String role = "";     // "", "student" или "teacher:заклинание"
    String spouse = "";
    String owner = "";    // игрок, в чьём отряде состоит
    private int spellCooldown;
    private int moodTicks;
    private boolean broken;   // уже ломался и был пощажён или пришёл в себя

    public DndNpc(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 30)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 4)
                .add(Attributes.FOLLOW_RANGE, 40);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RACE, "human");
        builder.define(LOOK, 0);
        builder.define(MOOD, CALM);
        builder.define(WOUNDS, 0);
        builder.define(HOLLOW, false);
        builder.define(CASTING, 0);
    }

    public String race() { return entityData.get(RACE); }

    /** 0-2 женщины, 3-5 мужчины, 6 стражник, 7 правитель. */
    public int look() { return entityData.get(LOOK); }

    public boolean isGuard() { return look() == 6; }

    public int casting() { return entityData.get(CASTING); }

    /** Анимация колдовства: рука с посохом поднята, вокруг круг из частиц. */
    void cast(Spell spell) {
        entityData.set(CASTING, 30);
        if (level() instanceof ServerLevel server) {
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12;
                server.sendParticles(spell.particle, getX() + Math.cos(a) * 1.2, getY() + 0.1, getZ() + Math.sin(a) * 1.2, 2, 0, 0.2, 0, 0.01);
            }
            Vec3 look = getViewVector(1);
            for (int i = 1; i <= 16; i++) {
                server.sendParticles(spell.particle, getX() + look.x * i * 0.4, getEyeY() + look.y * i * 0.4,
                        getZ() + look.z * i * 0.4, 3, 0.05, 0.05, 0.05, 0);
            }
        }
    }

    /** Спутник идёт за хозяином и бьёт тех, с кем тот дерётся. */
    private void follow() {
        if (tickCount % 10 != 0) return;
        Player player = level().getPlayerByUUID(java.util.UUID.fromString(owner));
        if (player == null) return;
        LivingEntity foe = player.getLastHurtByMob() != null ? player.getLastHurtByMob() : player.getLastHurtMob();
        boolean friend = foe instanceof Player || foe != null && Familiars.ownerOf(foe).equals(owner);
        if (foe != null && foe.isAlive() && !friend && distanceToSqr(foe) < 256) {
            setTarget(foe);
            return;
        }
        setTarget(null);
        if (distanceToSqr(player) > 576) {
            teleportTo(player.getX(), player.getY(), player.getZ());
        } else if (distanceToSqr(player) > 16) {
            getNavigation().moveTo(player, 1.2);
        }
    }

    private long greeted;

    /** Обычная жизнь: здороваются, болтают, колдуют для себя, ночью идут домой. */
    private void live() {
        if (tickCount % 40 != 0 || mood() != CALM || getTarget() != null || !owner.isEmpty() || role.startsWith("war:")) return;
        long now = level().getGameTime();
        Player player = level().getNearestPlayer(this, 5);
        if (player instanceof ServerPlayer sp && !sp.isSpectator() && now - greeted > 1200 && hasLineOfSight(sp)) {
            greeted = now;
            getLookControl().setLookAt(sp, 30, 30);
            String[] words = isGuard() ? new String[]{"Проходи, не задерживайся.", "Без глупостей в городе.", "Доброй службы, путник."}
                    : look() == 7 ? new String[]{"Подойди ближе, странник.", "Королевство помнит своих героев."}
                    : look() == 5 ? new String[]{"Чувствую в тебе ману...", "Осторожнее, я тренирую заклинание."}
                    : new String[]{"Добрый день!", "Слышал? В подземельях опять шумят.", "Заглядывай в гильдию, там платят.",
                            "Говорят, на севере видели дракона.", "Свежий хлеб, бери пока горячий!"};
            sp.displayClientMessage(Component.literal(getName().getString() + ": " + words[random.nextInt(words.length)])
                    .withStyle(ChatFormatting.YELLOW), true);
            swing(InteractionHand.MAIN_HAND);
            return;
        }
        if (look() == 5 && random.nextInt(8) == 0) {
            cast(Spell.byRace(race()));       // тренируется, никого не задевая
            return;
        }
        ServerLevel server = (ServerLevel) level();
        boolean night = server.getDayTime() % 24000 > 13000;
        if (night && !isGuard() && hasRestriction()) {
            BlockPos home = getRestrictCenter();
            if (blockPosition().distSqr(home) > 4) getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0.6);
        } else if (random.nextInt(6) == 0) {
            var others = server.getEntitiesOfClass(DndNpc.class, getBoundingBox().inflate(3), n -> n != this && n.mood() == CALM);
            if (others.isEmpty()) return;
            DndNpc other = others.get(0);
            getLookControl().setLookAt(other, 30, 30);
            other.getLookControl().setLookAt(this, 30, 30);
            server.sendParticles(ParticleTypes.NOTE, getX(), getY() + getBbHeight() + 0.4, getZ(), 1, 0.1, 0, 0.1, 0);
        }
    }

    /** У каждого народа своя изюминка. */
    private ParticleOptions aura() {
        return switch (race()) {
            case "fairy" -> ParticleTypes.END_ROD;
            case "angel" -> ParticleTypes.WAX_OFF;
            case "demon" -> ParticleTypes.SMOKE;
            case "dragon" -> ParticleTypes.SMALL_FLAME;
            case "snowelf" -> ParticleTypes.SNOWFLAKE;
            case "darkelf" -> ParticleTypes.WITCH;
            case "kitsune" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "elf" -> ParticleTypes.HAPPY_VILLAGER;
            case "highelf" -> ParticleTypes.ENCHANT;
            case "vampire" -> ParticleTypes.CRIMSON_SPORE;
            default -> null;
        };
    }

    public int mood() { return entityData.get(MOOD); }

    public int wounds() { return entityData.get(WOUNDS); }

    public boolean hollow() { return entityData.get(HOLLOW); }

    public boolean kneeling() { return mood() == BEG || mood() == SURRENDER; }

    void makeHollow() {
        entityData.set(HOLLOW, true);
        persona += " У тебя опустошённый взгляд: ты пережил что-то страшное, говоришь тихо, безжизненно и отрывисто.";
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hit = super.hurt(source, amount);
        if (!hit || !(level() instanceof ServerLevel server)) return hit;
        if (DndMod.instance.blood()) {
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
                    getX(), getY() + getBbHeight() * 0.6, getZ(), 18, 0.25, 0.3, 0.25, 0.05);
            entityData.set(WOUNDS, wounds() | (1 << random.nextInt(3)));
        }
        if (isAlive() && !broken && mood() == CALM && getHealth() <= getMaxHealth() * 0.3f
                && source.getEntity() instanceof Player player) {
            breakDown(player);
        }
        return hit;
    }

    /** На последних силах: мольба, бегство или сдача. */
    private void breakDown(Player player) {
        broken = true;
        // часть стражников бьётся до конца
        if (isGuard() && random.nextInt(3) == 0) return;
        int choice = look() == 7 ? SURRENDER : 1 + random.nextInt(3);
        entityData.set(MOOD, choice);
        moodTicks = 1200;
        setTarget(null);
        getNavigation().stop();
        goalSelector.removeAllGoals(goal -> true);
        clearRestriction();
        String cry = choice == BEG ? "падает на колени: Пощади! Не убивай, умоляю!"
                : choice == SURRENDER ? "бросает оружие: Я сдаюсь! Твоя взяла."
                : "кричит и убегает: Нет-нет-нет! Отстань!";
        player.sendSystemMessage(Component.literal(getName().getString() + " " + cry).withStyle(ChatFormatting.RED));
    }

    /** Солдат: не гуляет и не глазеет, только плавает и дерётся. */
    void drill() {
        goalSelector.removeAllGoals(goal -> true);
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, true));
        clearRestriction();
    }

    /** Сдаётся в плен на поле боя. */
    void surrender() {
        broken = true;
        entityData.set(MOOD, SURRENDER);
        moodTicks = 100000;
        setTarget(null);
        getNavigation().stop();
        goalSelector.removeAllGoals(goal -> true);
        clearRestriction();
    }

    /** Возвращает NPC в обычное состояние. */
    void recover() {
        if (mood() == CALM) return;
        entityData.set(MOOD, CALM);
        getNavigation().stop();
        registerGoals();
    }

    /** Труп лежит на земле 10 секунд. */
    @Override
    protected void tickDeath() {
        ++deathTime;
        if (deathTime >= 200 && !level().isClientSide() && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(Entity.RemovalReason.KILLED);
        }
    }

    void setup(String race, int look, String name, String persona, double height) {
        entityData.set(RACE, race);
        entityData.set(LOOK, look);
        this.persona = persona;
        setCustomName(Component.literal(name));
        setCustomNameVisible(true);
        // размер и мощь зависят от ранга
        double size = switch (look) { case 7 -> 1.22; case 6 -> 1.13; case 3 -> 1.08; case 4, 5 -> 1.0; default -> 0.93; };
        getAttribute(Attributes.SCALE).setBaseValue(height * size);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(look == 7 ? 10 : look == 6 ? 7 : look == 3 ? 6 : look < 3 ? 3 : 4);
        double hp = look == 3 ? 45 : look < 3 ? 24 : 30;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
        setHealth((float) hp);
        if (look == 7) {
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
            setHealth(100);
        }
        if (isGuard()) {
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(60);
            setHealth(60);
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.1, true));
        goalSelector.addGoal(2, new MoveTowardsRestrictionGoal(this, 0.8));
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8.0f));
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.6));
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
        if (!level().isClientSide() && !owner.isEmpty() && isAlive() && mood() == CALM) follow();
        if (!level().isClientSide() && isAlive()) {
            live();
            if (role.startsWith("goddess:") && !owner.isEmpty()) Goddess.act(this);
            if (casting() > 0) entityData.set(CASTING, casting() - 1);
            ParticleOptions aura = aura();
            if (aura != null && tickCount % 12 == 0) {
                ((ServerLevel) level()).sendParticles(aura, getX(), getY() + getBbHeight() * 0.7, getZ(), 1, 0.3, 0.3, 0.3, 0.005);
            }
            // маги (посох) бьют заклинанием издалека
            LivingEntity target = getTarget();
            if (spellCooldown > 0) spellCooldown--;
            if (look() == 5 && mood() == CALM && target != null && spellCooldown == 0
                    && distanceToSqr(target) < 144 && hasLineOfSight(target)) {
                lookAt(target, 180, 180);
                cast(Spell.byRace(race()));
                target.hurt(damageSources().indirectMagic(this, this), 4);
                spellCooldown = 70;
            }
        }
        if (level().isClientSide() || mood() == CALM || !isAlive()) return;
        setTarget(null);
        if (mood() == FLEE && getNavigation().isDone()) {
            Player threat = level().getNearestPlayer(this, 24);
            if (threat != null) {
                Vec3 away = DefaultRandomPos.getPosAway(this, 16, 7, threat.position());
                if (away != null) getNavigation().moveTo(away.x, away.y, away.z, 1.4);
            }
        }
        if (--moodTicks <= 0) recover();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer sp) DndMod.instance.start(sp, this);
        return InteractionResult.sidedSuccess(level().isClientSide());
    }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("DndRace", race());
        tag.putInt("DndLook", look());
        tag.putString("DndPersona", persona);
        tag.putInt("DndWounds", wounds());
        tag.putBoolean("DndHollow", hollow());
        tag.putString("DndRole", role);
        tag.putString("DndSpouse", spouse);
        tag.putString("DndOwner", owner);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("DndRace")) entityData.set(RACE, tag.getString("DndRace"));
        entityData.set(LOOK, tag.getInt("DndLook"));
        persona = tag.getString("DndPersona");
        entityData.set(WOUNDS, tag.getInt("DndWounds"));
        entityData.set(HOLLOW, tag.getBoolean("DndHollow"));
        role = tag.getString("DndRole");
        spouse = tag.getString("DndSpouse");
        owner = tag.getString("DndOwner");
    }
}
