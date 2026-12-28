package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.network.DartThrowPayload;
import io.github.marcbalastegui.busybusiness.network.DartsPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * While it is the player's turn at the darts the right click throws one, whatever is in hand or in front, and the left
 * one does nothing: it used to throw, and broke the board (Marc, 28 Dec).
 */
public final class DartsTurn {
    private DartsTurn() {}

    private static boolean yours, held;

    public static void show(DartsPayload p) { yours = p.yours(); }

    public static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        if (!yours || !event.isUseItem() && !event.isAttack()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        Minecraft mc = Minecraft.getInstance();
        // A dart for each click: held down, the game clicks again and again.
        if (!event.isUseItem() || held || mc.player == null || mc.player.isSpectator()) return;
        mc.player.swing(InteractionHand.MAIN_HAND);
        PacketDistributor.sendToServer(new DartThrowPayload());
    }

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) yours = false;
        held = mc.options.keyUse.isDown();
    }
}
