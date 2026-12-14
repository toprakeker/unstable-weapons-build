package com.toprakeker.unstableweapons.menu;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.command.GiveService;
import com.toprakeker.unstableweapons.command.OrbitalCommand;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.global.ImmortalList;
import com.toprakeker.unstableweapons.common.menu.MenuHost;
import com.toprakeker.unstableweapons.common.rod.ArmedRod;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.Magazine;
import com.toprakeker.unstableweapons.common.weapon.MagazineEntry;
import com.toprakeker.unstableweapons.core.Permissions;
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
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

/** The menu's view of the Fabric mod for one player: every action goes through the same code as the commands. */
final class FabricMenuHost implements MenuHost {

    private final ServerPlayerEntity viewer;

    FabricMenuHost(ServerPlayerEntity viewer) {
        this.viewer = viewer;
    }

    private static UnstableWeapons mod() {
        return UnstableWeapons.get();
    }

    private MinecraftServer server() {
        return viewer.getEntityWorld().getServer();
    }

    @Override
    public boolean isAdmin() {
        return Permissions.isAdmin(viewer.getCommandSource());
    }

    @Override
    public boolean canUse() {
        return mod().permissions().canUse(viewer.getCommandSource());
    }

    @Override
    public String uuid() {
        return viewer.getUuidAsString();
    }

    @Override
    public String name() {
        return viewer.getName().getString();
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
        if (scope.equals("global")) Globals.apply(server());
        Settings s = scope.equals("global") ? global() : system(scope);
        String value = s == null || s.schema().get(path) == null ? "" : " = " + s.format(path);
        UnstableWeapons.LOG.info("menu: {} set {} {}{}", name(), scope, path, value);
    }

    @Override
    public List<PlayerRef> onlinePlayers() {
        List<PlayerRef> out = new ArrayList<>();
        for (ServerPlayerEntity p : server().getPlayerManager().getPlayerList()) {
            out.add(new PlayerRef(p.getUuidAsString(), p.getName().getString()));
        }
        return out;
    }

    @Override
    public Result give(GiveOrder o) {
        if (!canUse()) return Result.fail("You may not get weapons");
        Weapon w = mod().weapons().get(o.weapon());
        if (w == null) return Result.fail("Unknown weapon " + o.weapon());
        Consumer<NbtCompound> fill = null;
        if (o.victims() != null && !o.victims().isEmpty()) {
            List<String> ids = new ArrayList<>(), names = new ArrayList<>();
            for (PlayerRef r : o.victims()) {
                ids.add(r.uuid());
                names.add(r.name());
            }
            fill = d -> {
                d.putString(ArsenalIds.ITEM_TARGETS, String.join(",", ids));
                d.putString(ArsenalIds.ITEM_TARGET_NAMES, String.join(",", names));
            };
        } else if (o.spot() == Spot.HERE || o.spot() == Spot.LOOK) {
            BlockPos pos = viewer.getBlockPos();
            if (o.spot() == Spot.LOOK) {
                BlockPos looked = Targeting.lookedAtBlock(viewer);
                if (looked == null) return Result.fail("You are not looking at a block!");
                pos = looked.up();
            }
            BlockPos at = pos;
            String dim = viewer.getEntityWorld().getRegistryKey().getValue().toString();
            fill = d -> {
                d.putInt(ArsenalIds.ITEM_STASIS_X, at.getX());
                d.putInt(ArsenalIds.ITEM_STASIS_Y, at.getY());
                d.putInt(ArsenalIds.ITEM_STASIS_Z, at.getZ());
                d.putString(ArsenalIds.ITEM_STASIS_DIM, dim);
            };
        }
        GiveService.Result r = GiveService.give(List.of(viewer), viewer, w, o.variant(), o.amount(), o.infinite(),
                o.overrides(), fill);
        if (r.ok()) {
            UnstableWeapons.LOG.info("menu: {} got {} {}{}{}{}", name(), o.amount(), o.weapon(),
                    o.variant() == null ? "" : " " + o.variant(), o.infinite() ? " infinite" : "",
                    o.overrides() == null ? "" : " " + o.overrides());
        }
        return new Result(r.ok(), r.message());
    }

    @Override
    public Result giveMenuItem() {
        if (!viewer.getInventory().insertStack(MenuItems.menuStar())) viewer.dropItem(MenuItems.menuStar(), false);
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
        UnstableWeapons.LOG.info("menu: {} fired rod {} ({})", name(), id, r.weapon());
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
        return Magazines.load(server(), Magazines.key(viewer)).entries();
    }

    @Override
    public Result fireMagazine(boolean all) {
        if (!canUse()) return Result.fail("You may not fire the magazine");
        FireResult r = Magazines.fire(server(), Magazines.key(viewer), viewer, all);
        return r.fired() ? Result.ok("Magazine: " + r.message()) : Result.fail(r.message());
    }

    @Override
    public Result clearMagazine() {
        String key = Magazines.key(viewer);
        Magazine m = Magazines.load(server(), key);
        int n = m.clear();
        Magazines.save(server(), key, m);
        return Result.ok("Magazine cleared (" + n + " shots)");
    }

    @Override
    public Map<String, String> immortals() {
        return ImmortalityService.read(server());
    }

    @Override
    public Result setImmortal(PlayerRef p, boolean on) {
        if (!isAdmin()) return Result.fail("Only operators can change this");
        Map<String, String> list = ImmortalityService.read(server());
        ImmortalList.Result r = on ? ImmortalList.add(list, p.uuid(), p.name()) : ImmortalList.remove(list, p.uuid());
        if (r.ok()) {
            ImmortalityService.write(server(), list);
            UnstableWeapons.LOG.info("menu: {} set immortality of {} {}", name(), p.name(), on ? "on" : "off");
            try {
                ServerPlayerEntity target = server().getPlayerManager().getPlayer(UUID.fromString(p.uuid()));
                if (target != null && on) target.sendMessage(Text.literal("You are now immortal (never below half a heart)"), true);
            } catch (IllegalArgumentException ignored) {
                // stored by name
            }
        }
        return new Result(r.ok(), r.message());
    }

    @Override
    public void message(Result r) {
        if (r == null || r.message() == null || r.message().isEmpty()) return;
        viewer.sendMessage(Text.literal(r.message()).formatted(r.ok() ? Formatting.GREEN : Formatting.RED), false);
    }

    @Override
    public void suggest(String text, String command) {
        viewer.sendMessage(Text.literal(text + ": ").formatted(Formatting.YELLOW)
                .append(Text.literal(command).styled(s -> s.withColor(Formatting.AQUA).withUnderline(true)
                        .withClickEvent(new ClickEvent.SuggestCommand(command))
                        .withHoverEvent(new HoverEvent.ShowText(Text.literal("Click to put it in the chat box"))))), false);
    }

    @Override
    public void showHelp() {
        OrbitalCommand.help(viewer.getCommandSource(), "1");
    }

    @Override
    public void close() {
        // Menus closes the screen at the end of the tick (never inside the click packet)
    }
}
