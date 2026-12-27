package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A whirlwind of the worst sandstorms (Marc, 27 Dec): it crosses the village the way the wind blows, turns round and lifts a
 * little whoever is in its way, without killing them, and takes along awnings and lanterns. A stake driven in before it
 * undoes it. Not saved. The figures are a proposal.
 */
public final class Whirlwind extends Entity {
    /** How high it is, how wide at the top, and from how far it pulls. */
    public static final double HIGH = 13, WIDE = 3.6;
    private static final double PULLS = 4.5, LIFTS = 2.4, SPEED = 0.17;
    /** Ticks it lasts, between one thing torn off and the next, and how many at most; how near a stake undoes it. */
    private static final int LASTS = 640, TEARS_EVERY = 9, TEARS = 14, STAKE_NEAR = 2;

    private BlockPos bell;
    private int torn;

    public Whirlwind(EntityType<? extends Whirlwind> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    Whirlwind(ServerLevel level, BlockPos bell, Vec3 at) {
        this(ModContent.WHIRLWIND.get(), level);
        this.bell = bell;
        moveTo(at);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) { }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) { }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) { }

    @Override
    public boolean isPickable() { return false; }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) { return distance < 96 * 96; }

    /** Where it will be this many ticks from now, with its swaying. */
    Vec3 ahead(int ticks) {
        double sway = 2 * (Math.cos(tickCount * 0.045) - Math.cos((tickCount + ticks) * 0.045));
        return position().add(way().scale(SPEED * ticks)).add(-Surge.WIND_Z * sway, 0, Surge.WIND_X * sway);
    }

    private static Vec3 way() { return new Vec3(Surge.WIND_X, 0, Surge.WIND_Z); }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel level) {
            ShopWorld.VillageEntry v = bell == null ? null : ShopWorld.get(level).villages.get(bell);
            if (v == null || tickCount > LASTS) {
                discard();
                return;
            }
            double sway = Math.sin(tickCount * 0.045) * 0.09;
            setPos(getX() + Surge.WIND_X * SPEED - Surge.WIND_Z * sway, getY(), getZ() + Surge.WIND_Z * SPEED + Surge.WIND_X * sway);
            if (stake(level)) return;
            if (tickCount % TEARS_EVERY == 0 && torn < TEARS && Wreckage.tear(level, v, blockPosition(), (int) WIDE, 7)) torn++;
            if (tickCount % 20 == 1) level.playSound(null, blockPosition(), SoundEvents.ELYTRA_FLYING, SoundSource.WEATHER, 0.7f, 0.55f);
        }
        for (Entity e : level().getEntities(this, new AABB(position(), position()).inflate(PULLS, 0, PULLS).expandTowards(0, HIGH / 2, 0), Whirlwind::takes)) carry(e);
    }

    /** The windkeepers know how to stand, and a golem is too heavy. */
    private static boolean takes(Entity e) {
        return e instanceof LivingEntity && !(e instanceof IronGolem) && !(e instanceof ArmorStand) && !e.isPassenger() && !Windkeepers.isNamed(e)
                && !(e instanceof Mob m && m.isNoAi()) && !(e instanceof Player p && (p.isSpectator() || p.getAbilities().flying));
    }

    /** On the side that moves them; and nobody is hurt by the fall. */
    private void carry(Entity e) {
        if (!level().isClientSide) e.resetFallDistance();
        Vec3 out = e.position().subtract(position()).multiply(1, 0, 1);
        double far = out.length();
        if (far > PULLS || !e.isControlledByLocalInstance()) return;
        // Under a roof the wind does not get at them.
        if (!level().canSeeSky(BlockPos.containing(e.getX(), e.getEyeY(), e.getZ()))) return;
        double much = 1 - far / (PULLS + 1);
        Vec3 round = far < 0.05 ? new Vec3(1, 0, 0) : new Vec3(-out.z / far, 0, out.x / far), in = far < 0.05 ? Vec3.ZERO : out.scale(-1 / far);
        Vec3 push = round.scale(0.11 * much).add(in.scale(0.035 * much)).add(way().scale(0.05 * much));
        double up = e.getY() - getY() < LIFTS ? 0.13 * much : 0;
        Vec3 d = e.getDeltaMovement();
        e.setDeltaMovement(d.x + push.x, Math.min(0.32, d.y + up), d.z + push.z);
    }

    private boolean stake(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(blockPosition().offset(-STAKE_NEAR, -2, -STAKE_NEAR), blockPosition().offset(STAKE_NEAR, 2, STAKE_NEAR))) {
            if (!level.getBlockState(p).is(ModContent.WIND_STAKE.get())) continue;
            undo(level);
            return true;
        }
        return false;
    }

    /** It falls apart. */
    void undo(ServerLevel level) {
        for (int i = 0; i < 7; i++) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()), getX(), getY() + 0.5 + i * 1.4, getZ(), 40, 0.5 + i * 0.25, 0.5, 0.5 + i * 0.25, 0.1);
        }
        level.playSound(null, blockPosition(), SoundEvents.SAND_BREAK, SoundSource.WEATHER, 2f, 0.6f);
        level.playSound(null, blockPosition(), SoundEvents.BREEZE_DEATH, SoundSource.WEATHER, 0.8f, 0.7f);
        Sandstorms.undone(bell);
        discard();
    }
}
