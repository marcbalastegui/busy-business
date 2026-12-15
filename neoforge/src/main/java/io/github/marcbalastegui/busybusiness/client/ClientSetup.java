package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** What only the player's side registers: the screens of the mod's menus and the carter's looks. */
public final class ClientSetup {
    private ClientSetup() {}

    public static void screens(RegisterMenuScreensEvent event) {
        event.register(ModContent.STOREROOM_MENU.get(), StoreroomScreen::new);
    }

    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EntityType.WANDERING_TRADER, CarterRenderer::new);
    }
}
