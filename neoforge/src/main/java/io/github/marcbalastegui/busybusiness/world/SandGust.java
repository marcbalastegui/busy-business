package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A thick gust of sand that the worst storms throw at whoever is out in them (Marc, 1 Jan): it is heard coming, it hurts, and it
 * bursts on them or on the first wall. Not saved. The figures are a proposal: one every 10 to 25 seconds for each player in
 * the open, one in three of them well aimed (the others go by), a heart, and it never kills.
 */
public final class SandGust extends Entity {
    private static final double SPEED = 0.8, NEAR = 1.8, WIDE = 6, SHOVES = 0.3;
    private static final float LOUD = 0.6f;
    /** As long as it is heard coming. */
    private static final int FLIES = 23, LASTS = 60, FROM = 200, TO = 500;
    private static final byte BURSTS = 60;
    private static final float HURTS = 2, LEAVES = 1;

    /** When the next one is for each player. */
    private static final Map<UUID, Long> NEXT = new HashMap<>();

    public SandGust(EntityType<? extends SandGust> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** Every second in the worst of a sandstorm: for each who is out in it. */
    static void tick(ServerLevel level, ShopWorld.VillageEntry v) {
        long now = level.getGameTime();
        for (ServerPlayer p : level.players()) {
            if (!p.blockPosition().closerThan(v.bell, ShopService.radius(v) + 24) || p.isSpectator() || !p.isAlive() || !level.canSeeSky(BlockPos.containing(p.getEyePosition()))) continue;
            Long next = NEXT.get(p.getUUID());
            if (next == null || next - now > TO) NEXT.put(p.getUUID(), now + FROM + level.random.nextInt(TO - FROM));
            else if (now >= next) {
                NEXT.remove(p.getUUID());
                at(level, p, level.random.nextInt(3) == 0 ? 0 : (NEAR + level.random.nextDouble() * (WIDE - NEAR)) * (level.random.nextBoolean() ? 1 : -1));
            }
        }
    }

    /** One for this player, so far to a side of them. Public for the tests and the command. */
    public static SandGust at(ServerLevel level, ServerPlayer p, double aside) {
        Vec3 way = new Vec3(Surge.WIND_X, -0.05, Surge.WIND_Z).normalize();
        Vec3 to = p.position().add(-Surge.WIND_Z * aside, p.getBbHeight() * 0.6, Surge.WIND_X * aside);
        SandGust c = new SandGust(ModContent.SAND_GUST.get(), level);
        c.moveTo(to.subtract(way.scale(SPEED * FLIES)).subtract(0, c.getBbHeight() / 2, 0));
        c.setDeltaMovement(way.scale(SPEED));
        level.addFreshEntity(c);
        // From where it comes, but near enough to be heard over the wind.
        Vec3 heard = to.subtract(way.scale(6));
        level.playSound(null, heard.x, heard.y, heard.z, ModContent.GUST_FLIES.get(), SoundSource.WEATHER, LOUD, 0.94f + level.random.nextFloat() * 0.12f);
        return c;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) { }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) { }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) { }

    @Override
    public boolean isPickable() { return false; }

    /** Always the same way: where it is now is known on both sides. */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) { }

    @Override
    public void tick() {
        super.tick();
        Vec3 from = position().add(0, getBbHeight() / 2, 0), step = getDeltaMovement();
        if (level() instanceof ServerLevel level) {
            for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, new AABB(from, from.add(step)).inflate(0.45), x -> x.isAlive() && !x.isSpectator())) {
                hit(level, p);
                return;
            }
            // At first it may come through a wall further off: what counts is what there is before the player.
            if (tickCount > LASTS || tickCount > 4 && level.clip(new ClipContext(from, from.add(step), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) {
                burst(level);
                return;
            }
        }
        setPos(position().add(step));
    }

    private void hit(ServerLevel level, ServerPlayer p) {
        float much = Math.min(HURTS, p.getHealth() - LEAVES);
        // A shield held up against the wind stops it.
        boolean hurt = much > 0 && p.hurt(level.damageSources().thrown(this, null), much);
        if (hurt && !p.isCreative()) {
            p.push(Surge.WIND_X * SHOVES, 0.08, Surge.WIND_Z * SHOVES);
            p.hurtMarked = true;
        }
        burst(level);
    }

    private void burst(ServerLevel level) {
        double y = getY() + getBbHeight() / 2;
        level.broadcastEntityEvent(this, BURSTS);
        level.playSound(null, getX(), y, getZ(), ModContent.GUST_HITS.get(), SoundSource.WEATHER, LOUD, 0.94f + level.random.nextFloat() * 0.12f);
        discard();
    }

    @Override
    public void handleEntityEvent(byte what) {
        if (what != BURSTS) {
            super.handleEntityEvent(what);
            return;
        }
        io.github.marcbalastegui.busybusiness.client.SandGusts.burst(position().add(0, getBbHeight() / 2, 0), getId());
    }
}
