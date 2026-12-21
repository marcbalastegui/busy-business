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

    private static final ResourceLocation HIKER =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/hiker.png");
    /** Whether the hikers' clothes are drawn yet (DESIGN.md 6, "Entre aldeas"); until then they look like traders. */
    private static Boolean hikerDrawn;
    /** The sellers from outside on market day (Marc, 18 Dec: their own clothes); the same, until they are drawn. */
    private static final ResourceLocation VENDOR =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "textures/entity/vendor.png");
    private static Boolean vendorDrawn;

    public CarterRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    static boolean isCarter(WanderingTrader trader) {
        Component name = trader.getCustomName();
        return name != null && name.getContents() instanceof TranslatableContents t
                && t.getKey().equals("busybusiness.carter.name");
    }

    static boolean isHiker(WanderingTrader trader) {
        Component name = trader.getCustomName();
        return name != null && name.getContents() instanceof TranslatableContents t
                && t.getKey().equals("busybusiness.hiker.name");
    }

    static boolean isVendor(WanderingTrader trader) {
        Component name = trader.getCustomName();
        return name != null && name.getContents() instanceof TranslatableContents t
                && (t.getKey().equals("busybusiness.vendor.name") || t.getKey().equals("busybusiness.vendor.from"));
    }

    @Override
    public ResourceLocation getTextureLocation(WanderingTrader trader) {
        if (isVendor(trader)) {
            if (vendorDrawn == null) {
                vendorDrawn = net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(VENDOR).isPresent();
            }
            if (vendorDrawn) return VENDOR;
        }
        if (isHiker(trader)) {
            if (hikerDrawn == null) {
                hikerDrawn = net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(HIKER).isPresent();
            }
            if (hikerDrawn) return HIKER;
        }
        return isCarter(trader) ? CARTER : super.getTextureLocation(trader);
    }
}
