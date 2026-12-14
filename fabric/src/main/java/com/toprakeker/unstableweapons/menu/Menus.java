package com.toprakeker.unstableweapons.menu;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.menu.Click;
import com.toprakeker.unstableweapons.common.menu.MenuSession;
import com.toprakeker.unstableweapons.common.menu.Page;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;

/**
 * Open chest menus on Fabric: one {@link MenuSession} per player (several players at once are independent). A click
 * runs the session's action at once; the new page is drawn at the end of the server tick (a page switch opens a new
 * screen, the same title and size only refill the items), never inside the click packet's handling. Closing the
 * screen, disconnecting or a stopped server ends the session.
 */
public final class Menus {

    private static final class Open {
        final MenuSession session;
        MenuScreenHandler handler;
        SimpleInventory inv;
        String title;
        int rows;

        Open(MenuSession session) {
            this.session = session;
        }
    }

    private static final Map<UUID, Open> OPEN = new HashMap<>();
    private static final Set<UUID> DIRTY = new LinkedHashSet<>();
    /** Players whose screen is being replaced by a new page (their close event is not the end of the menu). */
    private static final Set<UUID> SWITCHING = new LinkedHashSet<>();

    private Menus() {
    }

    /** One line in UnstableWeapons.onInitialize. */
    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Menus::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> forget(handler.getPlayer().getUuid()));
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (world.isClient() || !(player instanceof ServerPlayerEntity sp)) return ActionResult.PASS;
            if (!MenuItems.isMenuStar(sp.getStackInHand(hand))) return ActionResult.PASS;
            open(sp);
            return ActionResult.SUCCESS;
        });
    }

    /** Opens the main menu (a fresh session). */
    public static void open(ServerPlayerEntity p) {
        Open o = new Open(new MenuSession(new FabricMenuHost(p)));
        OPEN.put(p.getUuid(), o);
        render(p, o);
    }

    /** The session of a player's open menu, or null. */
    public static MenuSession session(ServerPlayerEntity p) {
        Open o = OPEN.get(p.getUuid());
        return o == null ? null : o.session;
    }

    static void clicked(ServerPlayerEntity p, MenuScreenHandler h, int slot, Click c) {
        Open o = OPEN.get(p.getUuid());
        if (o == null || o.handler != h || o.session.closed()) return;
        try {
            o.session.click(slot, c);
        } catch (RuntimeException e) {
            UnstableWeapons.LOG.error("menu click failed for {} (slot {}, page {})", p.getName().getString(), slot,
                    o.session.last() == null ? "?" : o.session.last().id(), e);
            p.sendMessage(MenuItems.text("Something went wrong: " + e.getMessage(), "red"), false);
        }
        DIRTY.add(p.getUuid());
    }

    static void closed(ServerPlayerEntity p, MenuScreenHandler h) {
        if (SWITCHING.contains(p.getUuid())) return;
        Open o = OPEN.get(p.getUuid());
        if (o != null && o.handler == h) {
            o.session.markClosed();
            OPEN.remove(p.getUuid());
        }
    }

    private static void forget(UUID id) {
        Open o = OPEN.remove(id);
        if (o != null) o.session.markClosed();
        DIRTY.remove(id);
    }

    private static void tick(MinecraftServer server) {
        if (DIRTY.isEmpty()) return;
        List<UUID> ids = new ArrayList<>(DIRTY);
        DIRTY.clear();
        for (UUID id : ids) {
            Open o = OPEN.get(id);
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
            if (o == null || p == null) {
                forget(id);
                continue;
            }
            if (o.session.closed()) {
                OPEN.remove(id);
                if (p.currentScreenHandler == o.handler) p.closeHandledScreen();
                continue;
            }
            render(p, o);
        }
    }

    private static void render(ServerPlayerEntity p, Open o) {
        Page page = o.session.page();
        MinecraftServer server = p.getEntityWorld().getServer();
        if (o.handler != null && p.currentScreenHandler == o.handler && page.rows() == o.rows && page.title().equals(o.title)) {
            fill(o.inv, page, server);
            o.handler.sendContentUpdates();
            return;
        }
        SimpleInventory inv = new SimpleInventory(page.size());
        fill(inv, page, server);
        int rows = page.rows();
        MenuScreenHandler[] made = new MenuScreenHandler[1];
        SWITCHING.add(p.getUuid());
        try {
            p.openHandledScreen(new SimpleNamedScreenHandlerFactory((syncId, playerInv, player) -> {
                made[0] = new MenuScreenHandler(syncId, playerInv, inv, rows);
                return made[0];
            }, Text.literal(page.title())));
        } finally {
            SWITCHING.remove(p.getUuid());
        }
        if (made[0] == null) {
            OPEN.remove(p.getUuid());
            return;
        }
        o.handler = made[0];
        o.inv = inv;
        o.title = page.title();
        o.rows = rows;
    }

    private static void fill(SimpleInventory inv, Page page, MinecraftServer server) {
        for (int i = 0; i < page.size(); i++) inv.setStack(i, MenuItems.stack(page.icon(i), server));
    }

    /** Clicks the button called {@code name} on the player's open page through the real screen handler (tests). */
    public static String clickByName(ServerPlayerEntity p, String name, Click c) {
        Open o = OPEN.get(p.getUuid());
        if (o == null || o.session.last() == null) return "no menu open";
        // a click earlier in this tick: draw its page now, so this click hits what the player would see
        if (DIRTY.remove(p.getUuid()) && !o.session.closed()) render(p, o);
        if (o.session.closed()) return "menu closed";
        Page page = o.session.last();
        int slot = page.find(name);
        if (slot < 0) slot = page.findPrefix(name);
        if (slot < 0) return "no button '" + name + "' on page " + page.id();
        if (p.currentScreenHandler != o.handler) return "menu screen not open";
        int button = c.right() ? 1 : 0;
        var action = c.shift() ? net.minecraft.screen.slot.SlotActionType.QUICK_MOVE
                : net.minecraft.screen.slot.SlotActionType.PICKUP;
        o.handler.onSlotClick(slot, button, action, p);
        return null;
    }

    /** "page-id: name@slot, ..." of the player's open page (tests, logs). */
    public static String describe(ServerPlayerEntity p) {
        Open o = OPEN.get(p.getUuid());
        if (o == null || o.session.last() == null) return "no menu open";
        Page page = o.session.last();
        StringBuilder b = new StringBuilder(page.id()).append(" '").append(page.title()).append("':");
        page.buttons().forEach((slot, btn) -> b.append(' ').append(btn.icon().name()).append('@').append(slot).append(','));
        return b.toString();
    }
}
