package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.WanderingTraderRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.WanderingTrader;

/**
 * The wandering trader's renderer, with the carter's own clothes for the trader that brings the deliveries
 * (world/Carters). The client knows him by his name, which the server gives him and Minecraft sends over;
 * every other wandering trader looks as in vanilla.
 */
public final class CarterRenderer extends WanderingTraderRenderer {
    private static final ResourceLocation CARTER =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/carter.png");

    public CarterRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    static boolean isCarter(WanderingTrader trader) {
        Component name = trader.getCustomName();
        return name != null && name.getContents() instanceof TranslatableContents t
                && t.getKey().equals("busybusiness.carter.name");
    }

    @Override
    public ResourceLocation getTextureLocation(WanderingTrader trader) {
        return isCarter(trader) ? CARTER : super.getTextureLocation(trader);
    }
}
