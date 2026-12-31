package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.crime.Crime;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.DoorBlock;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Illegal things and what they do (DESIGN.md 6, paso 8, decided by Marc on 17 Dec; the figures are
 * proposals). Being seen with one in use takes them all away and is a crime, as stealing; whoever lands in the cells is
 * searched. What is in the lined sash is never found.
 * <ul>
 *   <li><b>Lockpick</b>: opens a locked door, or not, and may break (never with a steady hand).</li>
 *   <li><b>Poison</b>: on a villager or an animal.</li>
 *   <li><b>Sleeping powder</b>: a villager or a golem sleeps for a while, and sees nothing.</li>
 *   <li><b>Fake pass</b>: the golems leave a wanted player alone for a while.</li>
 *   <li><b>Thief's cloak</b>: seen at half the distance at night ({@link Crimes}).</li>
 *   <li><b>Loaded dice</b>: against the beerman ({@link Tavern}).</li>
 *   <li><b>Fake emeralds</b>: stores, the kiosk, the beerman and the estates take them; some days later they are
 *   found out. The offices and the dealer are not fooled.</li>
 * </ul>
 */
public final class Contraband {
    private Contraband() {}

    static final double PICK_OPENS = 0.6, PICK_BREAKS = 0.35;
    private static final int POISON_TICKS = 20 * 20, SLEEP_TICKS = 20 * 40, PASS_TICKS = 20 * 60 * 10;
    /** Fake emeralds are found out after this many days, and up to this many more. */
    private static final int FOUND_AFTER = 2, FOUND_SPREAD = 3;
    private static final String PASS = BusyBusiness.MOD_ID + ":pass", ASLEEP = BusyBusiness.MOD_ID + ":asleep";

    /** Who sleeps from the powder, and until when (game time). */
    private static final Map<UUID, Long> SLEEPERS = new HashMap<>();

    public static boolean isIllegal(ItemStack s) {
        Item i = s.getItem();
        return i == ModContent.HERB_SMOKE.get() || i == ModContent.MUSHROOM_POWDER.get() || i == ModContent.BITTER_ROOT.get()
                || i == ModContent.LOCKPICK.get() || i == ModContent.POISON.get() || i == ModContent.LOADED_DICE.get()
                || i == ModContent.FAKE_PASS.get() || i == ModContent.SLEEPING_POWDER.get()
                || i == ModContent.FAKE_SEAL.get() || i == ModContent.FAKE_EMERALD.get() || i == ModContent.THIEF_CLOAK.get();
    }

    /** Takes away everything illegal the player carries (not what is in a lined sash). Returns whether there was any. */
    public static boolean seize(ServerPlayer player) {
        var inv = player.getInventory();
        boolean any = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.getItem() instanceof io.github.marcbalastegui.busybusiness.item.BackpackItem) {
                any |= io.github.marcbalastegui.busybusiness.item.BackpackItem.remove(s, Contraband::isIllegal);
                continue;
            }
            if (s.isEmpty() || !isIllegal(s)) continue;
            s.setCount(0); // the stack itself too: it may be the one in use
            inv.setItem(i, ItemStack.EMPTY);
            any = true;
        }
        if (any) player.sendSystemMessage(Component.translatable("busybusiness.contraband.seized"));
        return any;
    }

    /** The player used or bought something illegal here: if somebody saw it, what follows. */
    public static void used(ServerPlayer player, UUID unaware) {
        if (!Crimes.counts(player)) return;
        ServerLevel level = player.serverLevel();
        Crimes.village(level, player.blockPosition())
                .ifPresent(v -> Crimes.report(level, player, v, Crime.CONTRABAND, 0, unaware));
    }

    static boolean wearsCloak(Player player) { return player.getItemBySlot(EquipmentSlot.CHEST).is(ModContent.THIEF_CLOAK.get()); }

    // ---------------------------------------------------------------- in hand

    /** Poison and sleeping powder, on somebody. */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        ItemStack hand = event.getItemStack();
        boolean poison = hand.is(ModContent.POISON.get()), powder = hand.is(ModContent.SLEEPING_POWDER.get());
        if (!poison && !powder || event.isCanceled()) return;
        if (!(event.getTarget() instanceof LivingEntity target) || target instanceof Player) return;
        if (powder && !(target instanceof Villager) && !(target instanceof IronGolem)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)
                || player.isSpectator()) return;
        // The people the mod puts there (the beerman, the priest) are not to be touched.
        if (target.isInvulnerable() || powder && isAsleep(target)) return;
        if (poison) poison(player, hand, target);
        else {
            hand.consume(1, player);
            sleep(player.serverLevel(), (Mob) target);
            used(player, target.getUUID());
        }
    }

    private static void poison(ServerPlayer player, ItemStack hand, LivingEntity target) {
        ServerLevel level = player.serverLevel();
        hand.consume(1, player);
        target.addEffect(new MobEffectInstance(MobEffects.POISON, POISON_TICKS, 1));
        level.playSound(null, target.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.7f, 0.8f);
        if (!(target instanceof Villager mc) || !Crimes.counts(player)) return;
        // From behind (or asleep), the victim does not know who it was.
        UUID unaware = isAsleep(mc) || mc.isSleeping() || Keys.behind(player, mc) ? mc.getUUID() : null;
        Reputation.villageOf(level, mc.getUUID()).or(() -> Crimes.village(level, mc.blockPosition()))
                .ifPresent(v -> Crimes.report(level, player, v, mc.isBaby() ? Crime.GRAVE : Crime.ASSAULT, 0, unaware));
    }

    /** The lockpick, on a door locked to the player. */
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || !event.getItemStack().is(ModContent.LOCKPICK.get())
                || !(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)
                || player.isSpectator()) return;
        if (pick(level, player, event.getItemStack(), event.getPos(), level.getRandom().nextDouble(), level.getRandom().nextDouble())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /** How likely it is to open, with these hands. */
    public static double opens(LivingEntity who) { return isShaking(who) ? PICK_OPENS / 2 : PICK_OPENS; }

    /** How likely it is to break the lockpick, with these hands. */
    public static double breaks(LivingEntity who) {
        return who.hasEffect(ModContent.STEADY_HAND) ? 0 : isShaking(who) ? PICK_BREAKS * 2 : PICK_BREAKS;
    }

    private static boolean isShaking(LivingEntity who) { return who.hasEffect(ModContent.TREMOR) && !who.hasEffect(ModContent.STEADY_HAND); }

    /** With a steady hand, an arrow or a trident lands exactly where one looks, its fall and one's own steps allowed for. Not from a crossbow, which may shoot three apart. */
    public static void onShoot(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk() || !(event.getEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow arrow)
                || arrow.tickCount > 0 || !(arrow.getOwner() instanceof LivingEntity who) || !who.hasEffect(ModContent.STEADY_HAND)
                || arrow.getWeaponItem() != null && arrow.getWeaponItem().getItem() instanceof net.minecraft.world.item.CrossbowItem) return;
        var moving = who.getKnownMovement();
        var carried = new net.minecraft.world.phys.Vec3(moving.x, who.onGround() ? 0 : moving.y, moving.z);
        double speed = arrow.getDeltaMovement().subtract(carried).length();
        if (speed < 0.05) return; // not shot, only dropped there
        var aim = aim(who, arrow, speed);
        arrow.shoot(aim.x, aim.y, aim.z, (float) speed, 0);
    }

    /** As far as a steady hand allows for the fall, in blocks. */
    private static final double SIGHTED = 120;

    /** Which way to shoot to hit what is under the cross: a little over it, as it falls. Too far or at the sky, straight. */
    private static net.minecraft.world.phys.Vec3 aim(LivingEntity who, net.minecraft.world.entity.projectile.AbstractArrow arrow, double speed) {
        var eye = who.getEyePosition();
        var look = who.getLookAngle();
        var far = eye.add(look.scale(SIGHTED));
        net.minecraft.world.phys.HitResult hit = who.level().clip(new net.minecraft.world.level.ClipContext(eye, far, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, who));
        boolean ground = hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS;
        if (ground) far = hit.getLocation();
        var somebody = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(who.level(), who, eye, far,
                new net.minecraft.world.phys.AABB(eye, far).inflate(1), x -> !x.isSpectator() && x.isPickable() && x != arrow, 0.3f);
        if (!ground && somebody == null) return look;
        var to = (somebody == null ? far : somebody.getLocation()).subtract(arrow.position());
        // As the game moves them: each tick it goes its speed, then loses a hundredth of it, and then falls faster.
        double gone = 0, fallen = 0, keeps = 1, falls = 0, step = 0.05;
        for (int tick = 0; tick < 100; tick++) {
            for (double part = step; part < 1 + step / 2; part += step) {
                var need = to.add(0, fallen + part * falls, 0).scale(1 / (gone + part * keeps));
                if (need.length() <= speed) return need;
            }
            gone += keeps;
            fallen += falls;
            keeps *= 0.99;
            falls = falls * 0.99 + arrow.getGravity();
        }
        return look;
    }

    /** One try with the lockpick, with the luck given. False if it is no locked door. Public for the game tests. */
    public static boolean pick(ServerLevel level, ServerPlayer player, ItemStack tool, BlockPos pos, double opens, double breaks) {
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof DoorBlock door) || state.getValue(DoorBlock.OPEN)) return false;
        Optional<ShopWorld.VillageEntry> v = Crimes.village(level, pos)
                .filter(x -> Crimes.isHouse(level, x, pos) && !Crimes.ownLand(x, player, pos));
        if (v.isEmpty() || !Keys.isLocked(level, player, v.get(), pos)) return false;
        boolean open = opens < opens(player);
        if (open) {
            door.setOpen(player, level, state, pos, true);
            level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.5f, 1.7f);
        } else {
            level.playSound(null, pos, SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, 0.6f, 1.6f);
        }
        boolean broke = breaks < breaks(player);
        if (broke) {
            tool.consume(1, player);
            level.playSound(null, pos, SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.8f, 1.3f);
        }
        player.displayClientMessage(Component.translatable("busybusiness.lockpick." + (open ? "open" : "failed")
                + (broke ? "_broke" : "")), true);
        if (Crimes.counts(player)) {
            Crimes.report(level, player, v.get(), open ? Crime.TRESPASS : Crime.CONTRABAND, 0);
        }
        return true;
    }

    /** The fake pass: for a wanted player, used up at once. */
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getItemStack().is(ModContent.FAKE_PASS.get()) || !(event.getEntity() instanceof ServerPlayer player)
                || player.isSpectator()) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        usePass(player, event.getItemStack());
    }

    /** Public for the game tests. */
    public static boolean usePass(ServerPlayer player, ItemStack pass) {
        ServerLevel level = player.serverLevel();
        boolean wanted = ShopWorld.get(level).villages.values().stream()
                .anyMatch(v -> v.life != null && v.life.justice().isWanted(player.getUUID()));
        if (!wanted || hasPass(player)) {
            player.displayClientMessage(Component.translatable(wanted ? "busybusiness.pass.already" : "busybusiness.pass.no_need"), true);
            return false;
        }
        pass.consume(1, player);
        player.getPersistentData().putLong(PASS, level.getGameTime() + PASS_TICKS);
        Crimes.calm(level, player);
        level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 0.9f);
        player.sendSystemMessage(Component.translatable("busybusiness.pass.used", PASS_TICKS / 20 / 60));
        return true;
    }

    public static boolean hasPass(ServerPlayer player) {
        return player.getPersistentData().getLong(PASS) > player.level().getGameTime();
    }

    // ---------------------------------------------------------------- asleep

    public static boolean isAsleep(Entity e) { return e.getPersistentData().contains(ASLEEP); }

    /** Public for the game tests. */
    public static void sleep(ServerLevel level, Mob who) {
        long until = level.getGameTime() + SLEEP_TICKS;
        who.stopRiding();
        who.getNavigation().stop();
        who.setTarget(null);
        // Those who already stood still (NoAI) go on like that afterwards.
        who.getPersistentData().putBoolean(ASLEEP, who.isNoAi());
        who.setNoAi(true);
        if (who instanceof Villager) who.setPose(Pose.SLEEPING);
        SLEEPERS.put(who.getUUID(), until);
        level.playSound(null, who.blockPosition(), SoundEvents.FOX_SLEEP, SoundSource.NEUTRAL, 1f, 0.8f);
    }

    static void wake(Mob who) {
        who.setNoAi(who.getPersistentData().getBoolean(ASLEEP));
        who.getPersistentData().remove(ASLEEP);
        if (who instanceof Villager) who.setPose(Pose.STANDING);
        SLEEPERS.remove(who.getUUID());
    }

    /** Wakes whoever has slept enough, or was hit. */
    static void tick(ServerLevel level) {
        for (var e : Map.copyOf(SLEEPERS).entrySet()) {
            if (!(level.getEntity(e.getKey()) instanceof Mob mob)) continue;
            if (!isAsleep(mob)) SLEEPERS.remove(e.getKey());
            else if (level.getGameTime() >= e.getValue() || mob.hurtTime > 0) wake(mob);
        }
    }

    /** Saved while asleep: awake when the world comes back. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.loadedFromDisk() && event.getEntity() instanceof Mob mob && isAsleep(mob)) wake(mob);
    }

    // ---------------------------------------------------------------- afterwards

    /** What each substance leaves when it wears off. */
    public static void onExpired(MobEffectEvent.Expired event) {
        var e = event.getEffectInstance();
        LivingEntity who = event.getEntity();
        if (e == null || !(who.level() instanceof ServerLevel level)) return;
        MobEffectInstance then = e.is(ModContent.VISIONS) ? new MobEffectInstance(ModContent.PARANOIA, 20 * 90)
                : e.is(ModContent.EUPHORIA) ? new MobEffectInstance(MobEffects.HUNGER, 20 * 45, 1)
                : e.is(ModContent.STEADY_HAND) ? new MobEffectInstance(ModContent.TREMOR, 20 * 20) : null;
        if (then == null) return;
        // Not from inside the list of effects Minecraft is going through.
        var server = level.getServer();
        server.tell(new TickTask(server.getTickCount() + 1, () -> {
            if (who.isAlive()) who.addEffect(then);
        }));
    }

    // ---------------------------------------------------------------- fake emeralds

    /**
     * The player pays these emeralds in a deal by chat. With fake ones in the main hand, those go first. False (and it
     * tells them) if they have not enough.
     */
    static boolean pay(ServerPlayer player, int emeralds, ShopWorld.VillageEntry v) {
        ItemStack hand = player.getMainHandItem();
        int fakes = v != null && hand.is(ModContent.FAKE_EMERALD.get()) ? Math.min(emeralds, hand.getCount()) : 0;
        int good = emeralds - fakes;
        if (player.getInventory().countItem(Items.EMERALD) < good) {
            player.displayClientMessage(Component.translatable("busybusiness.estate.no_money", emeralds), true);
            return false;
        }
        if (fakes > 0) hand.shrink(fakes);
        takeGood(player, good);
        if (fakes > 0) paidWithFakes(player.serverLevel(), v, player.getUUID(), null, null, fakes);
        return true;
    }

    /** Takes real emeralds from the pockets; there have to be enough. */
    static void takeGood(ServerPlayer player, int emeralds) {
        int left = emeralds;
        for (ItemStack s : player.getInventory().items) {
            if (left <= 0) break;
            if (!s.is(Items.EMERALD)) continue;
            int n = Math.min(left, s.getCount());
            s.shrink(n);
            left -= n;
        }
    }

    /** Noted until they are found out, some nights later. */
    static void paidWithFakes(ServerLevel level, ShopWorld.VillageEntry v, UUID player, UUID keeper, UUID shop, int units) {
        if (v.life == null) return;
        v.life.justice().passFakes(ShopService.today(v), player, keeper, shop, units,
                FOUND_AFTER + level.getRandom().nextInt(FOUND_SPREAD));
        ShopWorld.get(level).setDirty();
    }
}
