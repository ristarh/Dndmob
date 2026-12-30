package ru.dnd;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Повозка с лошадью: ездит по кругу как торговая или везёт игрока в город. */
public class Wagon extends Entity {
    static EntityType<Wagon> TYPE;
    private boolean hasHome, travelling;
    private double homeX, homeZ, targetX, targetZ;
    private int corner;

    public Wagon(EntityType<? extends Wagon> type, Level level) {
        super(type, level);
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("dnd")
                        .then(Commands.literal("wagon").requires(s -> s.hasPermission(2)).executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            Wagon wagon = TYPE.create(p.serverLevel());
                            if (wagon == null) return 0;
                            wagon.moveTo(p.getX() + 3, p.getY(), p.getZ(), p.getYRot(), 0);
                            p.serverLevel().addFreshEntity(wagon);
                            return 1;
                        }))
                        .then(Commands.literal("go").then(Commands.argument("city", StringArgumentType.word())
                                .suggests((c, b) -> { DndMod.instance.state.cities.keySet().forEach(b::suggest); return b.buildFuture(); })
                                .executes(c -> {
                                    ServerPlayer p = c.getSource().getPlayerOrException();
                                    State.City city = DndMod.instance.state.cities.get(StringArgumentType.getString(c, "city"));
                                    // под землю и на небо повозки не ездят
                                    if (!(p.getVehicle() instanceof Wagon wagon) || city == null || city.y < 30 || city.y > 150) {
                                        p.sendSystemMessage(Component.literal("Сядьте в повозку и выберите наземный город."));
                                        return 0;
                                    }
                                    wagon.targetX = city.x + 0.5;
                                    wagon.targetZ = city.z + 20.5;
                                    wagon.travelling = true;
                                    p.sendSystemMessage(Component.literal("Повозка отправляется в путь."));
                                    return 1;
                                })))));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        hasHome = tag.getBoolean("HasHome");
        homeX = tag.getDouble("HomeX");
        homeZ = tag.getDouble("HomeZ");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putBoolean("HasHome", hasHome);
        tag.putDouble("HomeX", homeX);
        tag.putDouble("HomeZ", homeZ);
    }

    @Override
    public boolean isPickable() { return !isRemoved(); }

    @Override
    protected boolean canAddPassenger(Entity passenger) { return getPassengers().size() < 1; }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!level().isClientSide()) player.startRiding(this);
        return InteractionResult.sidedSuccess(level().isClientSide());
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // убрать повозку можно только в творческом режиме
        if (!level().isClientSide() && source.getEntity() instanceof Player p && p.isCreative()) discard();
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) return;
        if (!hasHome) {
            hasHome = true;
            homeX = getX();
            homeZ = getZ();
        }
        double tx, tz, speed;
        if (travelling) {
            if (getPassengers().isEmpty()) {
                travelling = false;
                homeX = getX();
                homeZ = getZ();
                return;
            }
            tx = targetX;
            tz = targetZ;
            speed = 0.35;
        } else {
            if (!getPassengers().isEmpty()) return;   // ждёт, пока выберут дорогу
            tx = homeX + (corner == 1 || corner == 2 ? 12 : 0);
            tz = homeZ + (corner >= 2 ? 12 : 0);
            speed = 0.1;
        }
        double dx = tx - getX(), dz = tz - getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 0.5) {
            if (travelling) {
                travelling = false;
                homeX = getX();
                homeZ = getZ();
                ejectPassengers();
            } else {
                corner = (corner + 1) % 4;
            }
            return;
        }
        double x = getX() + dx / distance * speed, z = getZ() + dz / distance * speed;
        int ground = level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
        // торговая повозка не лезет на крыши и стены
        if (!travelling && Math.abs(ground - getY()) > 1.5) {
            corner = (corner + 1) % 4;
            return;
        }
        setYRot(Mth.rotLerp(0.15f, getYRot(), (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90));
        setPos(x, getY() + Mth.clamp(ground - getY(), -0.3, 0.3), z);
    }
}
