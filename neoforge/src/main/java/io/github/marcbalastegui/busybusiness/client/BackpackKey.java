package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.marcbalastegui.busybusiness.network.OpenBackpackPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** The key that opens the backpack on the player's back, or the one they carry (B, unless the player changes it). */
public final class BackpackKey {
    private BackpackKey() {}

    static final KeyMapping KEY = new KeyMapping("key.busybusiness.backpack", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.busybusiness");

    public static void register(RegisterKeyMappingsEvent event) { event.register(KEY); }

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (KEY.consumeClick()) {
            if (mc.player != null && mc.screen == null) PacketDistributor.sendToServer(new OpenBackpackPayload());
        }
    }
}
