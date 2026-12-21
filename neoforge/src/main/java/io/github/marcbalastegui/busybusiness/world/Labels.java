package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Words that float up for a moment over something that happened (a customer's purchase, the carter's load): a text
 * display, as Minecraft draws name tags, that rises slowly and goes after a few seconds. Never saved: they carry the
 * carter's tag, so one left over by a restart is removed when the world loads ({@link Carters#onEntityJoin}).
 */
public final class Labels {
    private Labels() {}

    /** How long a label stays, in ticks. */
    static final int LIFE_TICKS = 70;
    /** How far it rises each tick, in blocks. */
    static final double RISE = 0.012;

    private record Label(ServerLevel level, Display.TextDisplay entity, int[] left) {}

    private static final List<Label> LABELS = new ArrayList<>();

    /** Shows {@code text} floating at {@code at} for a few seconds. */
    static void show(ServerLevel level, Vec3 at, Component text) {
        Display.TextDisplay d = EntityType.TEXT_DISPLAY.create(level);
        if (d == null) return;
        // The text and the look are only reachable through the entity's saved data.
        CompoundTag tag = new CompoundTag();
        d.saveWithoutId(tag);
        tag.putString("text", Component.Serializer.toJson(text, level.registryAccess()));
        tag.putString("billboard", "center");
        tag.putInt("background", 0x60000000);
        tag.putInt("teleport_duration", 3);
        tag.putBoolean("shadow", true);
        d.load(tag);
        d.moveTo(at.x, at.y, at.z);
        d.getPersistentData().putBoolean(Carters.TAG, true);
        level.addFreshEntity(d);
        LABELS.add(new Label(level, d, new int[] {LIFE_TICKS}));
    }

    /** Every tick: labels rise, and go when their time is up. */
    static void tick(ServerLevel level) {
        for (Iterator<Label> it = LABELS.iterator(); it.hasNext(); ) {
            Label l = it.next();
            if (l.level() != level) continue;
            Display.TextDisplay d = l.entity();
            if (--l.left()[0] <= 0 || d.isRemoved()) {
                d.discard();
                it.remove();
            } else {
                d.teleportTo(d.getX(), d.getY() + RISE, d.getZ());
            }
        }
    }
}
