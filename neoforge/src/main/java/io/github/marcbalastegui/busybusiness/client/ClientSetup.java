package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** What only the player's side registers: the screens of the mod's menus and the carter's looks. */
public final class ClientSetup {
    private ClientSetup() {}

    public static void screens(RegisterMenuScreensEvent event) {
        event.register(ModContent.STOREROOM_MENU.get(), StoreroomScreen::new);
        event.register(ModContent.SASH_MENU.get(), SashScreen::new);
    }

    public static void layers(RegisterGuiLayersEvent event) {
        // Under everything else on the screen: the cards are part of the world.
        event.registerBelowAll(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "magnifier"),
                MagnifierView::render);
        // What visions and euphoria do to the eyes (DESIGN.md 6, paso 8).
        event.registerBelowAll(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "trip"), Trip::render);
        // The mark of having been seen, in the cells or wanted (DESIGN.md 6, "Delitos").
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "crime"), CrimeMark::render);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "arm"), ArmView::render);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "cards"), CardsView::render);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "pole"), PoleView::render);
    }

    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EntityType.WANDERING_TRADER, CarterRenderer::new);
        event.registerEntityRenderer(EntityType.IRON_GOLEM, GuardianRenderers.Golems::new);
        event.registerEntityRenderer(EntityType.VILLAGER, GuardianRenderers.Villagers::new);
        event.registerEntityRenderer(ModContent.DART.get(), DartRenderer::new);
        event.registerEntityRenderer(ModContent.WHIRLWIND.get(), WhirlwindRenderer::new);
        event.registerEntityRenderer(ModContent.SAND_GUST.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerEntityRenderer(ModContent.POLE_GRIP.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
    }

    public static void models(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(BackpackLayer.MODEL, BackpackLayer::model);
        for (Bodies b : Bodies.values()) event.registerLayerDefinition(GestureModel.layerOf(b), b == Bodies.USUAL ? GestureModel::layer : () -> Tailor.layer(b));
        for (CharacterModels c : CharacterModels.values()) event.registerLayerDefinition(c.layer, c.make);
        event.registerLayerDefinition(FirefighterModel.LAYER, FirefighterModel::layer);
        event.registerLayerDefinition(CommanderModel.LAYER, CommanderModel::layer);
    }

    /** The tremor has no icon: it is seen in the hands. */
    public static void effects(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
        event.registerMobEffect(new net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions() {
            @Override public boolean isVisibleInInventory(net.minecraft.world.effect.MobEffectInstance instance) { return false; }
            @Override public boolean isVisibleInGui(net.minecraft.world.effect.MobEffectInstance instance) { return false; }
        }, ModContent.TREMOR.get());
    }

    /** The water of a flood is muddy. */
    public static void colours(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> 0x8A7F5C, ModContent.FLOOD.get());
    }

    /** The broom, the hammer, the sack and the lute. */
    public static void props(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event) { Props.register(event); }

    /** Grey hair over the villagers' clothes, for the elders; the backpack, on the nomad and the players; and on these, the thief's cloak. */
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        ArmView.reload();
        FishingView.reload();
        Tailor.reload();
        SkinTones.reload();
        Neighbours.reload();
        var renderer = event.getRenderer(EntityType.VILLAGER);
        if (renderer instanceof net.minecraft.client.renderer.entity.VillagerRenderer villagers) {
            villagers.addLayer(new Outfits(villagers));
            villagers.addLayer(new ElderLayer(villagers));
            villagers.addLayer(new ThiefLayer(villagers));
            villagers.addLayer(new TravelPackLayer(villagers));
            villagers.addLayer(new BackpackLayer<>(villagers, event.getEntityModels().bakeLayer(BackpackLayer.MODEL).getChild("pack"),
                    m -> m.root().getChild("body"), 3.5f));
        }
        if (event.getRenderer(EntityType.CAMEL) instanceof net.minecraft.client.renderer.entity.CamelRenderer camels) camels.addLayer(new BalesLayer(camels));
        for (var skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer players) {
                players.addLayer(new BackpackLayer<>(players,
                        event.getEntityModels().bakeLayer(BackpackLayer.MODEL).getChild("pack"), m -> m.body, 2.3f));
                players.addLayer(new CloakLayer(players, event.getEntityModels()
                        .bakeLayer(net.minecraft.client.model.geom.ModelLayers.PLAYER_OUTER_ARMOR)));
            }
        }
    }

    /** The sky of the overworld, as it is, but that the sand in the air dims its light ({@link StormSky#dim}). */
    public static void skies(net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent event) {
        event.register(net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD_EFFECTS, new net.minecraft.client.renderer.DimensionSpecialEffects.OverworldEffects() {
            @Override
            public void adjustLightmapColors(net.minecraft.client.multiplayer.ClientLevel level, float partialTicks, float skyDarken, float flicker, float skyLight, int lamp, int sky, org.joml.Vector3f colours) {
                StormSky.dim(lamp, colours);
            }
        });
    }
}
