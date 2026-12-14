package com.toprakeker.unstableweapons.menu;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.command.GiveService;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.global.ImmortalList;
import com.toprakeker.unstableweapons.common.menu.MenuHost;
import com.toprakeker.unstableweapons.common.rod.ArmedRod;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.Magazine;
import com.toprakeker.unstableweapons.common.weapon.MagazineEntry;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.core.Targeting;
import com.toprakeker.unstableweapons.global.Globals;
import com.toprakeker.unstableweapons.global.ImmortalityService;
import com.toprakeker.unstableweapons.rod.UnstableRodMode;
import com.toprakeker.unstableweapons.weapon.FireResult;
import com.toprakeker.unstableweapons.weapon.Weapon;
import com.toprakeker.unstableweapons.weapon.extra.Magazines;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/** The menu's view of the Paper plugin for one player: every action goes through the same code as the commands. */
final class PaperMenuHost implements MenuHost {

    private final Player viewer;

    PaperMenuHost(Player viewer) {
        this.viewer = viewer;
    }

    private static UnstableWeaponsPlugin mod() {
        return UnstableWeaponsPlugin.get();
    }

    @Override
    public boolean isAdmin() {
        return viewer.hasPermission(ArsenalIds.PERM_ADMIN);
    }

    @Override
    public boolean canUse() {
        return isAdmin() || mod().permissions().hasTimedGrant(viewer.getName()) || mod().permissions().isTrusted(viewer);
    }

    @Override
    public String uuid() {
        return viewer.getUniqueId().toString();
    }

    @Override
    public String name() {
        return viewer.getName();
    }

    @Override
    public List<String> weaponIds() {
        return mod().weapons().ids();
    }

    @Override
    public String weaponName(String id) {
        Weapon w = mod().weapons().get(id);
        return w == null ? null : w.info().displayName();
    }

    @Override
    public Settings system(String id) {
        return mod().config().system(id);
    }

    @Override
    public Settings global() {
        return mod().config().global();
    }

    @Override
    public void saved(String scope, String path) {
        mod().configFile().save();
        if (scope.equals("global")) Globals.apply();
        Settings s = scope.equals("global") ? global() : system(scope);
        String value = s == null || s.schema().get(path) == null ? "" : " = " + s.format(path);
        mod().getLogger().info("menu: " + name() + " set " + scope + " " + path + value);
    }

    @Override
    public List<PlayerRef> onlinePlayers() {
        List<PlayerRef> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) out.add(new PlayerRef(p.getUniqueId().toString(), p.getName()));
        return out;
    }

    @Override
    public Result give(GiveOrder o) {
        if (!canUse()) return Result.fail("You may not get weapons");
        Weapon w = mod().weapons().get(o.weapon());
        if (w == null) return Result.fail("Unknown weapon " + o.weapon());
        Consumer<PersistentDataContainer> fill = null;
        if (o.victims() != null && !o.victims().isEmpty()) {
            List<String> ids = new ArrayList<>(), names = new ArrayList<>();
            for (PlayerRef r : o.victims()) {
                ids.add(r.uuid());
                names.add(r.name());
            }
            fill = pdc -> {
                pdc.set(ItemData.key(ArsenalIds.ITEM_TARGETS), PersistentDataType.STRING, String.join(",", ids));
                pdc.set(ItemData.key(ArsenalIds.ITEM_TARGET_NAMES), PersistentDataType.STRING, String.join(",", names));
            };
        } else if (o.spot() == Spot.HERE || o.spot() == Spot.LOOK) {
            Block at = viewer.getLocation().getBlock();
            if (o.spot() == Spot.LOOK) {
                Block looked = Targeting.lookedAtBlock(viewer);
                if (looked == null) return Result.fail("You are not looking at a block!");
                at = looked.getRelative(0, 1, 0);
            }
            int x = at.getX(), y = at.getY(), z = at.getZ();
            String dim = viewer.getWorld().getKey().toString();
            fill = pdc -> {
                pdc.set(ItemData.key(ArsenalIds.ITEM_STASIS_X), PersistentDataType.INTEGER, x);
                pdc.set(ItemData.key(ArsenalIds.ITEM_STASIS_Y), PersistentDataType.INTEGER, y);
                pdc.set(ItemData.key(ArsenalIds.ITEM_STASIS_Z), PersistentDataType.INTEGER, z);
                pdc.set(ItemData.key(ArsenalIds.ITEM_STASIS_DIM), PersistentDataType.STRING, dim);
            };
        }
        GiveService.Result r = GiveService.give(List.of(viewer), viewer, w, o.variant(), o.amount(), o.infinite(),
                o.overrides(), fill);
        if (r.ok()) {
            mod().getLogger().info("menu: " + name() + " got " + o.amount() + " " + o.weapon()
                    + (o.variant() == null ? "" : " " + o.variant()) + (o.infinite() ? " infinite" : "")
                    + (o.overrides() == null ? "" : " " + o.overrides()));
        }
        return new Result(r.ok(), r.message());
    }

    @Override
    public Result giveMenuItem() {
        for (ItemStack left : viewer.getInventory().addItem(MenuItems.menuStar()).values()) {
            viewer.getWorld().dropItem(viewer.getLocation(), left);
        }
        return Result.ok("Gave you the Weapon Menu star: right click it to open this menu");
    }

    private static UnstableRodMode unstable() {
        return (UnstableRodMode) mod().rodModes().get(UnstableRodMode.ID);
    }

    @Override
    public List<ArmedRod> rods() {
        List<ArmedRod> out = new ArrayList<>();
        for (ArmedRod r : unstable().book().all()) if (uuid().equals(r.owner())) out.add(r);
        return out;
    }

    private ArmedRod own(String id) {
        ArmedRod r = unstable().book().get(id);
        return r != null && uuid().equals(r.owner()) ? r : null;
    }

    @Override
    public Result fireRod(String id) {
        ArmedRod r = own(id);
        if (r == null) return Result.fail("That rod is not armed any more");
        FireResult res = unstable().fire(r, viewer, null, null);
        if (!res.fired()) return Result.fail(res.message());
        mod().getLogger().info("menu: " + name() + " fired rod " + id + " (" + r.weapon() + ")");
        return Result.ok("Fired your " + r.weapon() + " rod");
    }

    @Override
    public Result disarmRod(String id) {
        if (own(id) == null) return Result.fail("That rod is not armed any more");
        ArmedRod r = unstable().disarmQuietly(id);
        return r == null ? Result.fail("That rod is not armed any more") : Result.ok("Disarmed your " + r.weapon() + " rod");
    }

    @Override
    public Result clearRods() {
        int n = unstable().clear(uuid()).size();
        return Result.ok("Disarmed " + n + " rod(s)");
    }

    @Override
    public List<MagazineEntry> magazine() {
        return Magazines.load(Magazines.key(viewer)).entries();
    }

    @Override
    public Result fireMagazine(boolean all) {
        if (!canUse()) return Result.fail("You may not fire the magazine");
        FireResult r = Magazines.fire(Magazines.key(viewer), viewer, all);
        return r.fired() ? Result.ok("Magazine: " + r.message()) : Result.fail(r.message());
    }

    @Override
    public Result clearMagazine() {
        String key = Magazines.key(viewer);
        Magazine m = Magazines.load(key);
        int n = m.clear();
        Magazines.save(key, m);
        return Result.ok("Magazine cleared (" + n + " shots)");
    }

    @Override
    public Map<String, String> immortals() {
        return ImmortalityService.read();
    }

    @Override
    public Result setImmortal(PlayerRef p, boolean on) {
        if (!isAdmin()) return Result.fail("Only operators can change this");
        Map<String, String> list = ImmortalityService.read();
        ImmortalList.Result r = on ? ImmortalList.add(list, p.uuid(), p.name()) : ImmortalList.remove(list, p.uuid());
        if (r.ok()) {
            ImmortalityService.write(list);
            mod().getLogger().info("menu: " + name() + " set immortality of " + p.name() + " " + (on ? "on" : "off"));
            try {
                Player target = Bukkit.getPlayer(UUID.fromString(p.uuid()));
                if (target != null && on) target.sendActionBar(Component.text("You are now immortal (never below half a heart)"));
            } catch (IllegalArgumentException ignored) {
                // stored by name
            }
        }
        return new Result(r.ok(), r.message());
    }

    @Override
    public void message(Result r) {
        if (r == null || r.message() == null || r.message().isEmpty()) return;
        viewer.sendMessage(Component.text(r.message(), r.ok() ? NamedTextColor.GREEN : NamedTextColor.RED));
    }

    @Override
    public void suggest(String text, String command) {
        viewer.sendMessage(Component.text(text + ": ", NamedTextColor.YELLOW)
                .append(Component.text(command, NamedTextColor.AQUA).decorate(TextDecoration.UNDERLINED)
                        .clickEvent(ClickEvent.suggestCommand(command))
                        .hoverEvent(HoverEvent.showText(Component.text("Click to put it in the chat box")))));
    }

    @Override
    public void showHelp() {
        viewer.performCommand("orbital help");
    }

    @Override
    public void close() {
        // Menus closes the inventory on the next tick (never inside the click event)
    }
}
