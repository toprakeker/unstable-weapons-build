package com.toprakeker.unstableweapons.ci;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.util.Hand;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Plays one scripted scene for the CI weapon videos (ci/video.py writes the scenario, runs ffmpeg).
 *
 * <p>Reads {@code <uw.ci.dir>/scenario.json}: {@code {"steps": [ {"op": ...}, ... ]}}. Steps run in order on the
 * client tick. Ops:
 * <ul>
 *   <li>{@code cmd value} – send a slash command as the player (no leading slash)</li>
 *   <li>{@code wait ticks} – wait client ticks (they follow /tick rate)</li>
 *   <li>{@code wait_ms ms} – wait real milliseconds</li>
 *   <li>{@code wait_terrain timeout_ticks} – wait until chunk meshes are built (falls back to the timeout)</li>
 *   <li>{@code look_at pos[x,y,z]} / {@code rotate yaw pitch}</li>
 *   <li>{@code slot value} – select a hotbar slot</li>
 *   <li>{@code use} – right click with the main hand (cast / reel / fire), {@code hold_use ticks} – hold right click</li>
 *   <li>{@code fly value} – creative flight on/off, {@code hud value} – false = F1, {@code perspective first|back|front}</li>
 *   <li>{@code mark value} – write a line to the status file; {@code sync value} – write it and wait for
 *       {@code ack-<value>} from the orchestrator (used for record/stop)</li>
 *   <li>{@code use_block} – right click the block in the crosshair; {@code click_slot slot [button] [type]} – click a
 *       slot of the open screen (type: PICKUP, QUICK_MOVE, SWAP, ...); {@code click_name value [button] [type]} – move the
 *       mouse onto the slot whose item is named {@code value} and click it (chest menus); {@code hover_name value} – only
 *       move the mouse there (its tooltip shows); {@code close_screen}</li>
 *   <li>{@code quit} – leave and close the game</li>
 * </ul>
 * Every step is logged with the prefix {@code [uw-ci]}.
 */
public final class ScenarioDriver implements ClientModInitializer {
    private Path dir;
    private JsonArray steps;
    private int index;
    private int waitTicks;
    private long waitUntilMs;
    private int holdTicks;
    private String waitingAck;
    private long ackDeadline;
    private int worldTicks;
    private boolean finished;
    private float panFromYaw, panFromPitch, panToYaw, panToPitch;
    private int panTotal, panDone;
    private boolean panCamera;
    /** Cinematic camera: an entity (summoned by name) the client renders from; null = the player's eyes. */
    private Entity cam;
    private String camWanted;
    private int camWaitTicks;
    private float camYaw, camPitch;

    @Override
    public void onInitializeClient() {
        String d = System.getProperty("uw.ci.dir", "");
        if (d.isEmpty()) {
            log("no -Duw.ci.dir, driver idle");
            return;
        }
        dir = Path.of(d);
        try {
            JsonObject root = JsonParser.parseString(Files.readString(dir.resolve("scenario.json"))).getAsJsonObject();
            steps = root.getAsJsonArray("steps");
        } catch (Exception e) {
            log("cannot read scenario: " + e);
            status("error scenario " + e);
            return;
        }
        log("scenario with " + steps.size() + " steps");
        status("boot");
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(MinecraftClient client) {
        if (finished) return;
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            worldTicks = 0;
            return;
        }
        if (worldTicks++ == 0) {
            log("in world as " + player.getName().getString() + ", DISPLAY=" + System.getenv("DISPLAY")
                    + ", window " + client.getWindow().getWidth() + "x" + client.getWindow().getHeight()
                    + " fb " + client.getWindow().getFramebufferWidth() + "x" + client.getWindow().getFramebufferHeight());
            status("joined");
        }
        if (panDone < panTotal) {
            panDone++;
            double t = (double) panDone / panTotal;
            t = t * t * (3 - 2 * t); // smoothstep
            float y = (float) (panFromYaw + (panToYaw - panFromYaw) * t);
            float p = (float) (panFromPitch + (panToPitch - panFromPitch) * t);
            if (panCamera) {
                camYaw = y;
                camPitch = p;
            } else {
                setRotation(player, y, p);
            }
        }
        if (camWanted != null) {
            for (Entity e : client.world.getEntities()) {
                if (e.getCustomName() != null && camWanted.equals(e.getCustomName().getString())) {
                    cam = e;
                    break;
                }
            }
            if (cam != null) {
                log("camera entity " + camWanted + " at " + cam.getX() + " " + cam.getY() + " " + cam.getZ());
                client.setCameraEntity(cam);
                camWanted = null;
            } else if (--camWaitTicks <= 0) {
                log("camera entity " + camWanted + " not found, staying on the player");
                status("error camera " + camWanted);
                camWanted = null;
            } else {
                return;
            }
        }
        if (cam != null) {
            if (cam.isRemoved()) {
                log("camera entity removed, back to the player");
                cam = null;
                client.setCameraEntity(player);
            } else {
                // also resets the interpolation start, so the camera does not wobble between frames
                cam.refreshPositionAndAngles(cam.getX(), cam.getY(), cam.getZ(), camYaw, camPitch);
                cam.setHeadYaw(camYaw);
                if (client.getCameraEntity() != cam) client.setCameraEntity(cam);
            }
        }
        if (holdTicks > 0) {
            client.options.useKey.setPressed(true);
            if (--holdTicks == 0) {
                client.options.useKey.setPressed(false);
                if (client.interactionManager != null) client.interactionManager.stopUsingItem(player);
                log("released use");
            }
            return;
        }
        if (waitTicks > 0) {
            waitTicks--;
            return;
        }
        if (waitUntilMs > 0) {
            if (System.currentTimeMillis() < waitUntilMs) return;
            waitUntilMs = 0;
        }
        if (waitingAck != null) {
            if (Files.exists(dir.resolve("ack-" + waitingAck))) {
                log("ack " + waitingAck);
                waitingAck = null;
            } else if (System.currentTimeMillis() > ackDeadline) {
                log("no ack for " + waitingAck + ", giving up");
                status("error no-ack " + waitingAck);
                quit(client);
                return;
            } else {
                return;
            }
        }
        // run steps until one of them waits
        while (index < steps.size() && waitTicks == 0 && waitUntilMs == 0 && waitingAck == null && holdTicks == 0
                && camWanted == null && !finished) {
            JsonObject step = steps.get(index++).getAsJsonObject();
            try {
                run(client, player, step);
            } catch (Exception e) {
                log("step " + index + " failed: " + e);
                status("error step " + index + " " + e);
            }
        }
        if (index >= steps.size() && !finished && waitTicks == 0 && waitUntilMs == 0 && waitingAck == null
                && holdTicks == 0 && camWanted == null) {
            log("scenario finished");
            status("done");
            quit(client);
        }
    }

    private void run(MinecraftClient client, ClientPlayerEntity player, JsonObject s) {
        String op = s.get("op").getAsString();
        if (!s.has("again")) log("step " + index + "/" + steps.size() + " " + s);
        switch (op) {
            case "cmd" -> {
                String c = s.get("value").getAsString();
                if (c.startsWith("/")) c = c.substring(1);
                player.networkHandler.sendChatCommand(c);
            }
            case "wait" -> waitTicks = s.get("ticks").getAsInt();
            case "wait_ms" -> waitUntilMs = System.currentTimeMillis() + s.get("ms").getAsLong();
            case "wait_terrain" -> waitTerrain(client, s.has("timeout_ticks") ? s.get("timeout_ticks").getAsInt() : 200);
            case "look_at" -> {
                JsonArray p = s.getAsJsonArray("pos");
                boolean onCam = s.has("who") && s.get("who").getAsString().equals("camera");
                if (onCam && cam == null) {
                    log("look_at camera without a camera entity, skipped");
                    return;
                }
                Entity from = onCam ? cam : player;
                double dx = p.get(0).getAsDouble() - from.getX();
                double dy = p.get(1).getAsDouble() - (onCam ? from.getY() : from.getEyeY());
                double dz = p.get(2).getAsDouble() - from.getZ();
                float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
                float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                int ticks = s.has("ticks") ? s.get("ticks").getAsInt() : 0;
                if (ticks <= 0) {
                    if (onCam) {
                        camYaw = yaw;
                        camPitch = pitch;
                    } else {
                        setRotation(player, yaw, pitch);
                    }
                } else {
                    // smooth pan over `ticks` client ticks (non-blocking: the next steps run meanwhile)
                    panCamera = onCam;
                    panFromYaw = onCam ? camYaw : player.getYaw();
                    panFromPitch = onCam ? camPitch : player.getPitch();
                    float dyaw = yaw - panFromYaw;
                    dyaw = (float) (dyaw - 360.0 * Math.floor((dyaw + 180.0) / 360.0));
                    panToYaw = panFromYaw + dyaw;
                    panToPitch = pitch;
                    panTotal = ticks;
                    panDone = 0;
                }
            }
            case "rotate" -> setRotation(player, s.get("yaw").getAsFloat(), s.get("pitch").getAsFloat());
            case "slot" -> player.getInventory().setSelectedSlot(s.get("value").getAsInt());
            case "use" -> {
                if (client.interactionManager == null) return;
                var result = client.interactionManager.interactItem(player, Hand.MAIN_HAND);
                if (result.isAccepted()) player.swingHand(Hand.MAIN_HAND);
                log("use -> " + result + " holding " + player.getMainHandStack());
            }
            case "hold_use" -> {
                if (client.interactionManager == null) return;
                var result = client.interactionManager.interactItem(player, Hand.MAIN_HAND);
                log("hold_use start -> " + result + " holding " + player.getMainHandStack());
                client.options.useKey.setPressed(true);
                holdTicks = s.get("ticks").getAsInt();
            }
            case "fly" -> {
                player.getAbilities().flying = s.get("value").getAsBoolean();
                player.sendAbilitiesUpdate();
            }
            case "hud" -> client.options.hudHidden = !s.get("value").getAsBoolean();
            case "perspective" -> client.options.setPerspective(switch (s.get("value").getAsString()) {
                case "back" -> Perspective.THIRD_PERSON_BACK;
                case "front" -> Perspective.THIRD_PERSON_FRONT;
                default -> Perspective.FIRST_PERSON;
            });
            case "camera" -> {
                String name = s.get("value").getAsString();
                if (name.equals("player")) {
                    cam = null;
                    client.setCameraEntity(player);
                } else {
                    camWanted = name;
                    camWaitTicks = s.has("timeout_ticks") ? s.get("timeout_ticks").getAsInt() : 200;
                }
            }
            case "fov" -> client.options.getFov().setValue(s.get("value").getAsInt());
            case "mark" -> status(s.get("value").getAsString());
            case "sync" -> {
                waitingAck = s.get("value").getAsString();
                ackDeadline = System.currentTimeMillis() + (s.has("timeout_ms") ? s.get("timeout_ms").getAsLong() : 60000);
                status("sync " + waitingAck);
            }
            case "quit" -> {
                status("done");
                quit(client);
            }
            case "use_block" -> { // right click the block in the crosshair (open a barrel, press a button)
                if (client.interactionManager == null) return;
                // own ray from the current look (the crosshair target is only refreshed by the next frame)
                if (player.raycast(player.getBlockInteractionRange(), 1.0f, false) instanceof net.minecraft.util.hit.BlockHitResult hit
                        && hit.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK) {
                    var result = client.interactionManager.interactBlock(player, Hand.MAIN_HAND, hit);
                    if (result.isAccepted()) player.swingHand(Hand.MAIN_HAND);
                    log("use_block " + hit.getBlockPos() + " -> " + result);
                } else {
                    log("use_block: no block in the crosshair (" + client.crosshairTarget + ")");
                }
            }
            case "click_slot" -> { // click a slot of the open screen: slot, button (0 left / 1 right), type (PICKUP, QUICK_MOVE, ...)
                if (client.interactionManager == null) return;
                var handler = player.currentScreenHandler;
                var type = net.minecraft.screen.slot.SlotActionType.valueOf(s.has("type") ? s.get("type").getAsString() : "PICKUP");
                client.interactionManager.clickSlot(handler.syncId, s.get("slot").getAsInt(),
                        s.has("button") ? s.get("button").getAsInt() : 0, type, player);
                log("click_slot " + s.get("slot").getAsInt() + " " + type + " in " + handler.getClass().getSimpleName());
            }
            case "click_name", "hover_name" -> { // hover / click the slot of the open screen whose item is named `value`
                if (client.interactionManager == null) return;
                var handler = player.currentScreenHandler;
                String want = s.get("value").getAsString();
                int found = -1;
                for (int i = 0; i < handler.slots.size(); i++) {
                    var sl = handler.slots.get(i);
                    if (sl.inventory == player.getInventory()) continue;
                    if (!sl.getStack().isEmpty() && sl.getStack().getName().getString().equals(want)) {
                        found = i;
                        break;
                    }
                }
                if (found < 0) {
                    log(op + ": no '" + want + "' in " + handler.getClass().getSimpleName());
                    status("error " + op + " " + want);
                    return;
                }
                hover(client, handler, found);
                if (op.equals("hover_name")) {
                    log("hover_name '" + want + "' = slot " + found);
                    return;
                }
                var type = net.minecraft.screen.slot.SlotActionType.valueOf(s.has("type") ? s.get("type").getAsString() : "PICKUP");
                client.interactionManager.clickSlot(handler.syncId, found, s.has("button") ? s.get("button").getAsInt() : 0, type, player);
                log("click_name '" + want + "' = slot " + found + " " + type);
            }
            case "close_screen" -> {
                player.closeHandledScreen();
                log("close_screen");
            }
            default -> log("unknown op " + op);
        }
    }

    /** Puts the mouse cursor on a slot of the open container screen, so the video shows that item's tooltip. */
    private static void hover(MinecraftClient client, net.minecraft.screen.ScreenHandler handler, int slotIndex) {
        if (!(client.currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?> hs)) return;
        var sl = handler.slots.get(slotIndex);
        int rows = handler instanceof net.minecraft.screen.GenericContainerScreenHandler g ? g.getRows() : 3;
        double gx = (hs.width - 176) / 2.0 + sl.x + 8;
        double gy = (hs.height - (114 + rows * 18)) / 2.0 + sl.y + 8;
        double scale = client.getWindow().getScaleFactor();
        double px = gx * scale, py = gy * scale;
        try {
            org.lwjgl.glfw.GLFW.glfwSetCursorPos(client.getWindow().getHandle(), px, py);
        } catch (Throwable ignored) {
            // no real cursor (headless): the fields below are enough for the tooltip
        }
        for (String[] names : new String[][] {{"x", "y"}, {"field_1795", "field_1794"}}) {
            try {
                var fx = net.minecraft.client.Mouse.class.getDeclaredField(names[0]);
                var fy = net.minecraft.client.Mouse.class.getDeclaredField(names[1]);
                fx.setAccessible(true);
                fy.setAccessible(true);
                fx.setDouble(client.mouse, px);
                fy.setDouble(client.mouse, py);
                return;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // try the next mapping
            }
        }
        log("hover: cannot move the mouse");
    }

    private static void setRotation(ClientPlayerEntity player, float yaw, float pitch) {
        player.setYaw(yaw);
        player.setPitch(pitch);
        player.setHeadYaw(yaw);
        player.setBodyYaw(yaw);
        // While the cinematic camera entity is active the client sends no movement packets for the player
        // (ClientPlayerEntity only does when it is the camera), so the server would keep the old look direction:
        // send the new rotation explicitly (rods cast / crosshair aim follow it).
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getCameraEntity() != player && player.networkHandler != null) {
            player.networkHandler.sendPacket(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.LookAndOnGround(
                    yaw, pitch, player.isOnGround(), player.horizontalCollision));
        }
    }

    /** Chunk meshes done? Looked up by name so a mapping rename only costs the timeout, not the build. */
    private void waitTerrain(MinecraftClient client, int timeout) {
        Boolean done = null;
        for (String name : new String[] {"isTerrainRenderComplete", "isRenderingReady"}) {
            try {
                Method m = client.worldRenderer.getClass().getMethod(name);
                done = (Boolean) m.invoke(client.worldRenderer);
                break;
            } catch (ReflectiveOperationException | ClassCastException ignored) {
                // try the next name
            }
        }
        if (done == null) {
            log("terrain check unavailable, waiting " + timeout + " ticks");
            waitTicks = timeout;
        } else if (!done && timeout > 0) {
            // re-run this step next tick with a smaller budget
            JsonObject again = new JsonObject();
            again.addProperty("op", "wait_terrain");
            again.addProperty("timeout_ticks", timeout - 1);
            again.addProperty("again", true);
            steps.set(--index, again);
            waitTicks = 1;
        } else {
            log("terrain " + (done ? "ready" : "still building, timeout"));
        }
    }

    private void quit(MinecraftClient client) {
        finished = true;
        client.options.useKey.setPressed(false);
        client.execute(client::scheduleStop);
    }

    private void status(String line) {
        try {
            Files.writeString(dir.resolve("status"), System.currentTimeMillis() + " " + line + "\n",
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            log("status write failed: " + e);
        }
    }

    private static void log(String msg) {
        System.out.println("[uw-ci] " + msg);
    }
}
