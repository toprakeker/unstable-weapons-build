package com.toprakeker.unstableweapons.menu;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.menu.Click;
import com.toprakeker.unstableweapons.common.menu.MenuSession;
import com.toprakeker.unstableweapons.common.menu.Page;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * Open chest menus on Paper: an Inventory owned by a {@link Holder} per player. Every click and drag in a view whose
 * top inventory is a menu is cancelled (also clicks in the player's own inventory: shift-click, number keys, double
 * click collect); plain / shift left / right clicks on a menu slot run the session's action and the page is drawn on
 * the next tick (opening another inventory inside the click event is not allowed). Close, quit and plugin disable
 * end the session.
 */
public final class Menus implements Listener {

    /** Marks our inventories; one per open page. */
    public static final class Holder implements InventoryHolder {
        final UUID player;
        final MenuSession session;
        Inventory inv;
        String title;
        int rows;

        Holder(UUID player, MenuSession session) {
            this.player = player;
            this.session = session;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private static final Map<UUID, Holder> OPEN = new HashMap<>();
    private static final Set<UUID> SWITCHING = new HashSet<>();
    private static final Set<UUID> SCHEDULED = new HashSet<>();

    /** One line in UnstableWeaponsPlugin.onEnable. */
    public static void init(UnstableWeaponsPlugin plugin) {
        Bukkit.getPluginManager().registerEvents(new Menus(), plugin);
    }

    public static void open(Player p) {
        Holder h = new Holder(p.getUniqueId(), new MenuSession(new PaperMenuHost(p)));
        OPEN.put(p.getUniqueId(), h);
        render(p, h);
    }

    public static MenuSession session(Player p) {
        Holder h = OPEN.get(p.getUniqueId());
        return h == null ? null : h.session;
    }

    private static void render(Player p, Holder h) {
        Page page = h.session.page();
        Inventory top = p.getOpenInventory().getTopInventory();
        if (h.inv != null && top == h.inv && h.rows == page.rows() && page.title().equals(h.title)) {
            fill(h.inv, page);
            return;
        }
        Holder fresh = h;
        fresh.inv = Bukkit.createInventory(fresh, page.size(), Component.text(page.title()));
        fresh.title = page.title();
        fresh.rows = page.rows();
        fill(fresh.inv, page);
        SWITCHING.add(p.getUniqueId());
        try {
            p.openInventory(fresh.inv);
        } finally {
            SWITCHING.remove(p.getUniqueId());
        }
    }

    private static void fill(Inventory inv, Page page) {
        for (int i = 0; i < page.size(); i++) inv.setItem(i, MenuItems.stack(page.icon(i)));
    }

    private static void later(Player p) {
        if (!SCHEDULED.add(p.getUniqueId())) return;
        Bukkit.getScheduler().runTask(UnstableWeaponsPlugin.get(), () -> {
            SCHEDULED.remove(p.getUniqueId());
            Holder h = OPEN.get(p.getUniqueId());
            if (h == null || !p.isOnline()) return;
            if (h.session.closed()) {
                OPEN.remove(p.getUniqueId());
                if (p.getOpenInventory().getTopInventory() == h.inv) p.closeInventory();
                return;
            }
            render(p, h);
        });
    }

    private static Click click(InventoryClickEvent e) {
        return switch (e.getClick()) {
            case LEFT -> Click.LEFT;
            case RIGHT -> Click.RIGHT;
            case SHIFT_LEFT -> Click.SHIFT_LEFT;
            case SHIFT_RIGHT -> Click.SHIFT_RIGHT;
            default -> Click.OTHER;
        };
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Holder h)) return;
        e.setCancelled(true);
        e.setResult(Event.Result.DENY);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (OPEN.get(p.getUniqueId()) != h || h.session.closed()) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= h.inv.getSize()) return;
        try {
            h.session.click(slot, click(e));
        } catch (RuntimeException ex) {
            UnstableWeaponsPlugin.get().getLogger().log(Level.SEVERE, "menu click failed for " + p.getName(), ex);
            p.sendMessage(MenuItems.text("Something went wrong: " + ex.getMessage(), "red"));
        }
        later(p);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Holder) {
            e.setCancelled(true);
            e.setResult(Event.Result.DENY);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder(false) instanceof Holder h)) return;
        if (SWITCHING.contains(h.player)) return;
        Holder cur = OPEN.get(h.player);
        if (cur == h && e.getInventory() == h.inv) {
            h.session.markClosed();
            OPEN.remove(h.player);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Holder h = OPEN.remove(e.getPlayer().getUniqueId());
        if (h != null) h.session.markClosed();
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!MenuItems.isMenuStar(e.getItem())) return;
        e.setCancelled(true);
        e.setUseItemInHand(Event.Result.DENY);
        e.setUseInteractedBlock(Event.Result.DENY);
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(UnstableWeaponsPlugin.get(), () -> {
            if (p.isOnline()) open(p);
        });
    }

    /** Clicks the button called {@code name} on the player's open page (tests; the same session path as a click). */
    public static String clickByName(Player p, String name, Click c) {
        Holder h = OPEN.get(p.getUniqueId());
        if (h == null || h.session.last() == null) return "no menu open";
        Page page = h.session.last();
        int slot = page.find(name);
        if (slot < 0) slot = page.findPrefix(name);
        if (slot < 0) return "no button '" + name + "' on page " + page.id();
        h.session.click(slot, c);
        later(p);
        return null;
    }

    public static String describe(Player p) {
        Holder h = OPEN.get(p.getUniqueId());
        if (h == null || h.session.last() == null) return "no menu open";
        Page page = h.session.last();
        StringBuilder b = new StringBuilder(page.id()).append(" '").append(page.title()).append("':");
        page.buttons().forEach((slot, btn) -> b.append(' ').append(btn.icon().name()).append('@').append(slot).append(','));
        return b.toString();
    }

    /** Plugin disable: close every menu. */
    public static void closeAll() {
        for (UUID id : new HashSet<>(OPEN.keySet())) {
            Holder h = OPEN.remove(id);
            if (h != null) h.session.markClosed();
            Player p = Bukkit.getPlayer(id);
            if (p != null && h != null && p.getOpenInventory().getTopInventory() == h.inv) p.closeInventory();
        }
    }
}
