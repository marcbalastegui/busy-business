package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.network.MagnifierActionPayload;
import io.github.marcbalastegui.busybusiness.world.Magnifier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

/** The key that shows the village at a glance while the magnifier is in hand (Tab, unless the player changes it). */
public final class MagnifierKey {
    private MagnifierKey() {}

    /** Only with the magnifier in hand: the rest of the time the key is as if it did not exist. */
    private static final IKeyConflictContext IN_HAND = new IKeyConflictContext() {
        @Override
        public boolean isActive() {
            Minecraft mc = Minecraft.getInstance();
            return mc.screen == null && mc.player != null && Magnifier.holds(mc.player);
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) { return this == other; }
    };

    static final KeyMapping KEY = new KeyMapping("key.busybusiness.magnifier", IN_HAND,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_TAB, "key.categories.busybusiness");

    public static void register(RegisterKeyMappingsEvent event) { event.register(KEY); }

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (KEY.consumeClick()) {
            if (mc.player != null && mc.screen == null && Magnifier.holds(mc.player)) {
                PacketDistributor.sendToServer(MagnifierActionPayload.of(MagnifierActionPayload.Action.OVERVIEW));
            }
        }
    }
}
