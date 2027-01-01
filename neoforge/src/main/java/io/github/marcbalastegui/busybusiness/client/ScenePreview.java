package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.StreamSupport;

/**
 * Development only (the scenePreview run): plays by itself. It makes a new world with the seed given and does, one after
 * the other, the lines of steps.txt in its folder, also those added while it runs: "/command", "wait ticks",
 * "shot name", "hit" and "use" (the nearest villager), "view first|back|front", "jump", "click left|right", "hold" and "let" (forward|back|sprint|jump), "gui on|off", "chat", "lids percent" (as when drunk), "pose who GESTURE item", "scroll by" (at the cards), "look yaw pitch", "say words", "sounds" (how many are playing; those of the mod are in the log), "climb on|off" (the greasy pole, with the key, as somebody who knows how) and "quit".
 */
public final class ScenePreview {
    private static String films = "";
    private static int frame, frames;

    private ScenePreview() {}

    private static boolean made;
    private static int done, waits;
    private static boolean climbs, rests;

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!made && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
            made = true;
            mc.options.pauseOnLostFocus = false;
            mc.options.renderDistance().set(12);
            mc.getSoundManager().addListener((sound, what, range) -> {
                if (sound.getLocation().getNamespace().equals(BusyBusiness.MOD_ID)) BusyBusiness.LOGGER.info("Heard: {} {}", sound.getLocation(), sound.getSound().getLocation());
            });
            // "world name" as the first line: that one of saves, instead of a new one.
            try {
                List<String> steps = Files.readAllLines(mc.gameDirectory.toPath().resolve("steps.txt"));
                if (!steps.isEmpty() && steps.get(0).startsWith("world ")) {
                    mc.createWorldOpenFlows().openWorld(steps.get(0).substring(6).strip(), () -> BusyBusiness.LOGGER.error("The world does not open"));
                    return;
                }
            } catch (IOException e) {
                BusyBusiness.LOGGER.error("The steps could not be read", e);
            }
            mc.createWorldOpenFlows().createFreshLevel("scene-" + System.currentTimeMillis(),
                    new LevelSettings("Scene", GameType.CREATIVE, false, Difficulty.EASY, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(Long.parseLong(System.getProperty("busybusiness.scene")), true, false),
                    WorldPresets::createNormalWorldDimensions, mc.screen);
        }
        if (climbs && mc.player != null && mc.player.getVehicle() instanceof io.github.marcbalastegui.busybusiness.world.PoleGrip g) {
            rests = rests ? g.grip() < Math.min(0.75f, g.mostGrip() - 0.01f) : g.grip() < 0.2f;
            net.minecraft.client.KeyMapping.set(mc.options.keyUp.getKey(), !rests && !g.isWarned());
        }
        if (mc.level != null && frame < frames) {
            Screenshot.grab(mc.gameDirectory, String.format("%s_%03d.png", films, frame++), mc.getMainRenderTarget(), m -> {});
        }
        if (mc.player == null || mc.level == null || mc.gameMode == null || waits-- > 0) return;
        waits = 0;
        try {
            Path file = mc.gameDirectory.toPath().resolve("steps.txt");
            List<String> steps = Files.exists(file) ? Files.readAllLines(file) : List.of();
            if (done >= steps.size()) return;
            String step = steps.get(done++).strip();
            BusyBusiness.LOGGER.info("Scene {}: {}", done, step);
            act(mc, step);
        } catch (IOException e) {
            BusyBusiness.LOGGER.error("The steps could not be read", e);
        }
    }

    private static void act(Minecraft mc, String step) {
        String[] w = step.split(" ", 2);
        if (step.startsWith("/")) {
            mc.player.connection.sendCommand(step.substring(1));
            waits = 2;
            return;
        }
        switch (w[0]) {
            case "wait" -> waits = Integer.parseInt(w[1]);
            case "shot" -> Screenshot.grab(mc.gameDirectory, w[1] + ".png", mc.getMainRenderTarget(), m -> {});
            case "film" -> { // name and how many ticks: a picture of each
                String[] p = w[1].split(" ");
                films = p[0];
                frames = Integer.parseInt(p[1]);
                frame = 0;
            }
            case "hit", "use" -> StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
                    .filter(e -> e instanceof Villager).min(Comparator.comparingDouble((Entity e) -> e.distanceToSqr(mc.player))).ifPresent(e -> {
                        if (w[0].equals("hit")) mc.gameMode.attack(mc.player, e);
                        else mc.gameMode.interact(mc.player, e, InteractionHand.MAIN_HAND);
                    });
            case "view" -> mc.options.setCameraType(w[1].equals("back") ? CameraType.THIRD_PERSON_BACK : w[1].equals("front") ? CameraType.THIRD_PERSON_FRONT
                    : CameraType.FIRST_PERSON);
            case "jump" -> net.minecraft.client.KeyMapping.click(mc.options.keyJump.getKey());
            case "click" -> net.minecraft.client.KeyMapping.click((w[1].equals("left") ? mc.options.keyAttack : mc.options.keyUse).getKey());
            case "look" -> { // where to, without leaving the seat
                String[] p = w[1].split(" ");
                mc.player.setYRot(Float.parseFloat(p[0]));
                mc.player.setXRot(Float.parseFloat(p[1]));
            }
            case "scroll" -> CardsView.scroll(Integer.parseInt(w[1]));
            case "lands" -> io.github.marcbalastegui.busybusiness.world.Brawl.lands = Double.parseDouble(w[1]);
            case "hold", "let" -> {
                var key = switch (w[1]) {
                    case "jump" -> mc.options.keyJump;
                    case "sprint" -> mc.options.keySprint;
                    case "back" -> mc.options.keyDown;
                    default -> mc.options.keyUp;
                };
                net.minecraft.client.KeyMapping.set(key.getKey(), w[0].equals("hold"));
            }
            case "climb" -> {
                climbs = w[1].equals("on");
                if (!climbs) net.minecraft.client.KeyMapping.set(mc.options.keyUp.getKey(), false);
            }
            case "gui" -> mc.options.hideGui = w[1].equals("off");
            case "pose" -> { // which of the villagers there are, from west to east; the gesture; and what in the hand
                String[] p = w[1].split(" ");
                StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false).filter(e -> e instanceof Villager).sorted(Comparator.comparingDouble(Entity::getX))
                        .skip(Integer.parseInt(p[0])).findFirst().ifPresent(e -> GestureModel.show(new io.github.marcbalastegui.busybusiness.network.GesturePayload(e.getId(),
                                io.github.marcbalastegui.busybusiness.world.Gesture.valueOf(p[1]), 2000, net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(p[2])))));
            }
            case "lids" -> Drunkenness.lids(new io.github.marcbalastegui.busybusiness.network.LidsPayload(80, Integer.parseInt(w[1])));
            case "chat" -> mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen(""));
            case "say" -> mc.player.connection.sendChat(w[1]);
            case "close" -> mc.setScreen(null);
            case "take" -> { // or "take ride"; the job of the caravan there is: its bell is in the first camel, which only the server knows
                var server = mc.getSingleplayerServer();
                server.execute(() -> server.getPlayerList().getPlayers().forEach(w.length > 1 ? io.github.marcbalastegui.busybusiness.world.Caravans::rideAny : io.github.marcbalastegui.busybusiness.world.Caravans::takeAny));
            }
            case "sounds" -> {
                BusyBusiness.LOGGER.info("{}", mc.getSoundManager().getDebugString());
                Echo.report();
                BusyBusiness.LOGGER.info("{}", Euphoria.report());
                BusyBusiness.LOGGER.info("{}", Drunkenness.report());
                BusyBusiness.LOGGER.info("{}", SteadyHand.report());
                BusyBusiness.LOGGER.info("{}, {} pictures a second", Visions.report(), mc.getFps());
            }
            case "quit" -> mc.stop();
            default -> { }
        }
    }
}
