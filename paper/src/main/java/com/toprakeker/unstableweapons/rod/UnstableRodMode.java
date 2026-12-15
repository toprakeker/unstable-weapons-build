package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.rod.ArmedRod;
import com.toprakeker.unstableweapons.common.rod.RodBook;
import com.toprakeker.unstableweapons.common.rod.RodTarget;
import com.toprakeker.unstableweapons.common.rod.RodUses;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.core.YamlMaps;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.FireResult;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/**
 * Unstable rod mode (Paper twin of the Fabric class, same rules): every weapon rod owns its own bobber, many rods
 * can be armed at once, using an armed rod fires its weapon at ITS bobber, uses are spent, the rod breaks after the
 * last one. Targets are data (state.yml section "rods" + the rod's PDC); the glowing bobber is only the marker and
 * is re-spawned near its owner while they hold a fishing rod (glowing with /oconfig rod glow).
 * <p>Paper keeps one "current" hook per player: when another rod's bobber is that hook, the vanilla click would reel
 * it. The event is cancelled (the hook stays) and the new rod casts its own hook with launchProjectile.
 */
public final class UnstableRodMode implements RodMode {

    public static final String ID = "unstable";
    public static final String BOBBER_TAG = "uw_unstable_bobber";
    private static final int MAX_FLIGHT_TICKS = 200;
    private static final double VISUAL_RANGE = 30.0;

    private final RodBook book = new RodBook();
    private final Map<String, FishHook> visuals = new HashMap<>();
    private final Map<String, UUID> visualOwner = new HashMap<>();
    private final Map<String, Integer> flight = new HashMap<>();
    private int ticks;

    @Override
    public String id() {
        return ID;
    }

    public RodBook book() {
        return book;
    }

    private static UnstableWeaponsPlugin plugin() {
        return UnstableWeaponsPlugin.get();
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void onEnable() {
        visuals.clear();
        visualOwner.clear();
        flight.clear();
        int bad = book.load(YamlMaps.fromSection(plugin().state().section(ArsenalState.SECTION_RODS)));
        plugin().getLogger().info("unstable rods: " + book.size() + " armed rod(s) restored"
                + (bad > 0 ? ", " + bad + " unreadable skipped" : ""));
        // marker bobbers left over from a /reload (never saved by vanilla, but a reload keeps entities)
        for (World w : Bukkit.getWorlds()) {
            for (FishHook h : w.getEntitiesByClass(FishHook.class)) if (h.getScoreboardTags().contains(BOBBER_TAG)) h.remove();
        }
    }

    @Override
    public void onDisable() {
        save();
        for (FishHook h : visuals.values()) if (h.isValid()) h.remove();
        visuals.clear();
    }

    private void save() {
        ArsenalState state = plugin().state();
        if (state == null) return;
        YamlMaps.replace(state.section(ArsenalState.SECTION_RODS), book.toMap());
        state.markDirty();
    }

    // ------------------------------------------------------------------ clicks

    private static boolean isReel(PlayerFishEvent.State s) {
        return switch (s) {
            case REEL_IN, CAUGHT_FISH, CAUGHT_ENTITY, IN_GROUND, FAILED_ATTEMPT -> true;
            default -> false;
        };
    }

    @Override
    public void onFish(PlayerFishEvent event, RodUse u) {
        PlayerFishEvent.State s = event.getState();
        boolean cast = s == PlayerFishEvent.State.FISHING;
        if (!cast && !isReel(s)) return; // bite, lured, ...: vanilla
        Player player = u.player();
        ArsenalState state = plugin().state();
        String rodId = u.itemUuid();
        boolean infinite = RodItems.infinite(u.data());
        if (!infinite && (state.isBurned(rodId) || book.usesLeft(rodId, RodItems.uses(u.data())) <= 0)) {
            event.setCancelled(true);
            disarmQuietly(rodId);
            VanillaRodMode.destroy(player, u.hand());
            return;
        }
        ArmedRod armed = book.get(rodId);
        if (armed == null) armed = fromItem(u);
        if (armed != null) {
            event.setCancelled(true); // never reel / cast the vanilla way for an armed rod
            fire(armed, player, u.stack(), u.hand());
            RodHandler.firedIfKept(player, u.hand(), rodId);
            return;
        }
        if (cast) {
            // the vanilla cast goes ahead with this hook (spawned right after the event)
            track(u, player, event.getHook());
            return;
        }
        // the click would reel another rod's bobber (the player's current hook): keep it, cast this rod's own
        FishHook current = event.getHook();
        if (current != null && !current.getScoreboardTags().contains(BOBBER_TAG)) return; // a plain rod's hook: vanilla
        event.setCancelled(true);
        FishHook hook = player.launchProjectile(FishHook.class);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_FISHING_BOBBER_THROW, SoundCategory.NEUTRAL, 0.5f, 0.4f);
        track(u, player, hook);
    }

    private ArmedRod fromItem(RodUse u) {
        ItemData.Snapshot d = u.data();
        String dim = d.getString(ArsenalIds.ITEM_BOBBER_DIM);
        if (dim == null) return null;
        ArmedRod r = book.arm(u.itemUuid(), u.player().getUniqueId().toString(), u.player().getName(), u.weapon().id(), dim,
                d.getDouble(ArsenalIds.ITEM_BOBBER_X, 0), d.getDouble(ArsenalIds.ITEM_BOBBER_Y, 0),
                d.getDouble(ArsenalIds.ITEM_BOBBER_Z, 0));
        if (d.getString(ArsenalIds.ITEM_AIM_Y) != null) {
            String ad = d.getString(ArsenalIds.ITEM_AIM_DIM);
            r.aim(ad != null ? ad : dim, new int[] {d.getInt(ArsenalIds.ITEM_AIM_X, 0), d.getInt(ArsenalIds.ITEM_AIM_Y, 0),
                    d.getInt(ArsenalIds.ITEM_AIM_Z, 0)});
        }
        r.land();
        return r;
    }

    private void track(RodUse u, Player player, FishHook hook) {
        if (hook == null) return;
        int[] aim = lookedAt(player); // where the player looks while casting: the rod's target
        mark(hook);
        Location l = hook.getLocation();
        ArmedRod a = book.arm(u.itemUuid(), player.getUniqueId().toString(), player.getName(), u.weapon().id(),
                dimId(player.getWorld()), l.getX(), l.getY(), l.getZ());
        a.aim(dimId(player.getWorld()), aim);
        if (aim != null) {
            plugin().getLogger().info("unstable rod " + a.id() + " (" + a.weapon() + ") aimed at " + aim[0] + " " + aim[1] + " "
                    + aim[2] + " by " + player.getName());
        }
        visuals.put(a.id(), hook);
        visualOwner.put(a.id(), player.getUniqueId());
        flight.put(a.id(), 0);
        save();
    }

    /** Most chunks one cast may load while looking for its target (each unloaded chunk is a sync load). */
    private static final int MAX_CHUNK_LOADS = 24;

    /** The block the player looks at (eye ray, first non-air block within rod.aimRange), or null. */
    static int[] lookedAt(Player player) {
        var g = plugin().config().global();
        int range = g.schema().get("rod.aimRange") != null ? g.getInt("rod.aimRange") : 512;
        if (range <= 0) return null;
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection();
        World world = player.getWorld();
        java.util.Set<Long> ready = new java.util.HashSet<>();
        int[] loads = {0};
        return com.toprakeker.unstableweapons.common.rod.RodAim.trace(eye.getX(), eye.getY(), eye.getZ(), dir.getX(), dir.getY(),
                dir.getZ(), range, world.getMinHeight(), world.getMaxHeight() - 1, (x, y, z) -> {
                    int cx = x >> 4, cz = z >> 4;
                    long key = ((long) cx << 32) ^ (cz & 0xffffffffL);
                    if (!ready.contains(key)) {
                        if (!world.isChunkLoaded(cx, cz)) {
                            if (loads[0]++ >= MAX_CHUNK_LOADS) return com.toprakeker.unstableweapons.common.rod.RodAim.Cell.UNKNOWN;
                            world.getChunkAt(cx, cz); // loads (or generates) it
                        }
                        ready.add(key);
                    }
                    return world.getBlockAt(x, y, z).getType().isAir()
                            ? com.toprakeker.unstableweapons.common.rod.RodAim.Cell.AIR
                            : com.toprakeker.unstableweapons.common.rod.RodAim.Cell.SOLID;
                });
    }

    private static void mark(FishHook h) {
        h.addScoreboardTag(BOBBER_TAG);
        h.setGlowing(glow());
    }

    /** /oconfig rod glow: armed bobbers glow (off by default, glowing shows through walls to everyone). */
    private static boolean glow() {
        var g = plugin().config().global();
        return g.schema().get("rod.glow") != null && g.getBool("rod.glow");
    }

    // ------------------------------------------------------------------ firing

    /** Fires an armed rod at its bobber; {@code stack}/{@code hand} null for /orbital rods fire. */
    public FireResult fire(ArmedRod armed, Entity shooter, ItemStack stack, EquipmentSlot hand) {
        String rodId = armed.id();
        FishHook vis = visuals.remove(rodId);
        visualOwner.remove(rodId);
        flight.remove(rodId);
        if (vis != null && vis.isValid()) {
            follow(armed, vis);
            vis.remove();
        }
        book.disarm(rodId);
        World world = worldOf(armed.hasAim() && armed.aimDim() != null ? armed.aimDim() : armed.dim());
        Weapon weapon = plugin().weapons().get(armed.weapon());
        Player player = shooter instanceof Player p ? p : null;
        FireResult result;
        if (world == null || weapon == null) {
            result = FireResult.fail(world == null ? "Dimension " + armed.dim() + " is not loaded" : "Unknown weapon " + armed.weapon());
        } else {
            ItemData.Snapshot data = stack != null ? ItemData.read(stack) : new ItemData.Snapshot();
            int bx, by, bz;
            Vector point;
            Entity hooked = armed.hooked() != null ? findEntity(armed.hooked()) : null;
            if (hooked != null && !hooked.isDead()) data.put(ArsenalIds.ITEM_HOOKED, hooked.getUniqueId().toString());
            if (armed.hasAim()) { // the block the caster looked at (the hooked entity stays the victim of mafia / thorns)
                int[] a = armed.aimBlock();
                bx = a[0];
                by = a[1];
                bz = a[2];
                point = new Vector(bx + 0.5, by + 1.0, bz + 0.5);
            } else if (hooked != null && !hooked.isDead() && hooked.getWorld().equals(world)) {
                Location hl = hooked.getLocation();
                bx = hl.getBlockX();
                by = hl.getBlockY() - 1;
                bz = hl.getBlockZ();
                point = hl.toVector();
                data.put(ArsenalIds.ITEM_HOOKED, hooked.getUniqueId().toString());
            } else {
                by = RodTarget.blockY(armed.x(), armed.y(), armed.z(), world.getMinHeight(),
                        (x, y, z) -> world.getBlockAt(x, y, z).getType().isAir());
                bx = (int) Math.floor(armed.x());
                bz = (int) Math.floor(armed.z());
                point = new Vector(armed.x(), by + 1.0, armed.z());
            }
            var weapons = plugin().weapons();
            result = weapons.fire(weapon, new FireRequest(world, bx, by, bz, point, shooter, weapons.settingsFor(weapon, data),
                    data, FireRequest.Source.ROD));
            String name = weapon.info().displayName();
            String where = " at " + bx + ", " + by + ", " + bz;
            if (stack != null && player != null) {
                spend(player, stack, hand, rodId, name, where, result);
            } else if (stack == null && armed.owner() != null) {
                // fired without the item (/orbital rods fire): the owner's rod is used up all the same
                Player owner = Bukkit.getPlayer(UUID.fromString(armed.owner()));
                ItemStack rod = RodItems.find(owner, rodId);
                if (rod != null) spendElsewhere(owner, rod, rodId);
                if (player != null) feedback(player, Component.text(name + " fired" + where, NamedTextColor.GOLD));
            } else if (player != null) {
                feedback(player, Component.text(name + " fired" + where, NamedTextColor.GOLD));
            }
        }
        save();
        return result;
    }

    private void spend(Player player, ItemStack stack, EquipmentSlot hand, String rodId, String name, String where, FireResult result) {
        ItemData.Snapshot d = ItemData.read(stack);
        boolean infinite = RodItems.infinite(d);
        RodUses.AfterFire after = RodUses.afterFire(book.usesLeft(rodId, RodItems.uses(d)), infinite);
        if (after.broken()) {
            plugin().state().burn(rodId);
            book.forgetUses(rodId);
            VanillaRodMode.destroy(player, hand);
            feedback(player, Component.text(name + " fired" + where + ", rod broke", NamedTextColor.GOLD));
        } else {
            RodItems.clearBobber(stack);
            if (!infinite) book.setUses(rodId, after.left());
            RodItems.applyUses(stack, after.left(), infinite);
            player.getInventory().setItem(hand, stack);
            feedback(player, Component.text(name + " fired" + where + (infinite ? "" : ", " + after.left() + " use(s) left"),
                    NamedTextColor.GOLD));
        }
        if (!result.fired()) feedback(player, Component.text(result.message(), NamedTextColor.RED));
    }

    /** A use of a rod that is somewhere in the owner's inventory (fired by command): used up = removed at once. */
    private void spendElsewhere(Player owner, ItemStack rod, String rodId) {
        ItemData.Snapshot d = ItemData.read(rod);
        boolean infinite = RodItems.infinite(d);
        RodUses.AfterFire after = RodUses.afterFire(book.usesLeft(rodId, RodItems.uses(d)), infinite);
        if (after.broken()) {
            plugin().state().burn(rodId);
            book.forgetUses(rodId);
            RodItems.breakRod(owner, rodId);
        } else {
            RodItems.clearBobber(rod);
            if (!infinite) book.setUses(rodId, after.left());
            RodItems.applyUses(rod, after.left(), infinite);
        }
    }

    public ArmedRod disarmQuietly(String rodId) {
        FishHook vis = visuals.remove(rodId);
        visualOwner.remove(rodId);
        flight.remove(rodId);
        if (vis != null && vis.isValid()) vis.remove();
        ArmedRod r = book.disarm(rodId);
        if (r != null) save();
        return r;
    }

    public ArmedRod armVirtual(String rodId, String weapon, World world, double x, double y, double z, Player owner) {
        ArmedRod r = book.arm(rodId, owner == null ? null : owner.getUniqueId().toString(), owner == null ? null : owner.getName(),
                weapon, dimId(world), x, y, z);
        r.land();
        save();
        return r;
    }

    public List<ArmedRod> clear(String ownerUuid) {
        List<ArmedRod> out = new ArrayList<>();
        for (ArmedRod r : new ArrayList<>(book.all())) {
            if (ownerUuid == null || ownerUuid.equals(r.owner())) {
                disarmQuietly(r.id());
                out.add(r);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void tick() {
        if (book.size() == 0 && visuals.isEmpty()) return;
        ticks++;
        boolean dirty = false;
        for (ArmedRod r : List.copyOf(book.all())) {
            FishHook vis = visuals.get(r.id());
            if (vis != null && !vis.isValid()) {
                visuals.remove(r.id());
                visualOwner.remove(r.id());
                vis = null;
            }
            if (r.landed()) continue;
            if (vis == null) {
                dirty |= landed(r);
                continue;
            }
            int t = flight.merge(r.id(), 1, Integer::sum);
            boolean rest = vis.isOnGround() || vis.isInWater() || vis.getHookedEntity() != null
                    || vis.getState() == FishHook.HookState.BOBBING || t >= MAX_FLIGHT_TICKS;
            follow(r, vis);
            if (rest) dirty |= landed(r);
        }
        if (ticks % 10 == 0) keepMarkers();
        if (dirty) save();
    }

    private boolean landed(ArmedRod r) {
        flight.remove(r.id());
        if (!r.land()) return false;
        Player owner = r.owner() == null ? null : Bukkit.getPlayer(UUID.fromString(r.owner()));
        ItemStack rod = RodItems.find(owner, r.id());
        if (rod != null) RodItems.putBobber(rod, r);
        if (owner != null) {
            Weapon w = plugin().weapons().get(r.weapon());
            String name = w == null ? r.weapon() : w.info().displayName();
            int[] a = r.aimBlock();
            String at = a != null ? a[0] + ", " + a[1] + ", " + a[2]
                    : r.blockX() + ", " + (int) Math.floor(r.y()) + ", " + r.blockZ();
            feedback(owner, Component.text(name + " armed at " + at, NamedTextColor.YELLOW));
        }
        return true;
    }

    private static void follow(ArmedRod r, FishHook vis) {
        Entity hooked = vis.getHookedEntity();
        if (hooked != null) r.hook(hooked.getUniqueId().toString());
        Location l = vis.getLocation();
        r.move(dimId(l.getWorld()), l.getX(), l.getY(), l.getZ(), false);
    }

    private void keepMarkers() {
        boolean active = plugin().rodModes().current() == this;
        for (ArmedRod r : List.copyOf(book.all())) {
            if (!r.landed()) continue;
            FishHook vis = visuals.get(r.id());
            Player owner = r.owner() == null ? null : Bukkit.getPlayer(UUID.fromString(r.owner()));
            if (vis != null) {
                boolean stale = !active || owner == null || !owner.isValid() || owner.isDead()
                        || !owner.getUniqueId().equals(visualOwner.get(r.id()));
                if (!stale) continue;
                vis.remove();
                visuals.remove(r.id());
                visualOwner.remove(r.id());
            }
            if (!active || owner == null || owner.isDead() || !owner.isValid()) continue;
            if (!dimId(owner.getWorld()).equals(r.dim())) continue;
            boolean rodInHand = owner.getInventory().getItemInMainHand().getType() == Material.FISHING_ROD
                    || owner.getInventory().getItemInOffHand().getType() == Material.FISHING_ROD;
            if (!rodInHand) continue;
            Location at = new Location(owner.getWorld(), r.x(), r.y(), r.z());
            if (owner.getLocation().distanceSquared(at) >= VISUAL_RANGE * VISUAL_RANGE) continue;
            if (!owner.getWorld().isChunkLoaded((int) r.blockX() >> 4, (int) r.blockZ() >> 4)) continue;
            FishHook h = owner.launchProjectile(FishHook.class);
            h.teleport(at);
            h.setVelocity(new Vector());
            mark(h);
            visuals.put(r.id(), h);
            visualOwner.put(r.id(), owner.getUniqueId());
        }
    }

    // ------------------------------------------------------------------ helpers

    private static Entity findEntity(String uuid) {
        try {
            return Bukkit.getEntity(UUID.fromString(uuid));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static World worldOf(String dim) {
        NamespacedKey key = NamespacedKey.fromString(dim);
        return key == null ? null : Bukkit.getWorld(key);
    }

    static String dimId(World w) {
        return w.getKey().toString();
    }

    private static void feedback(Player p, Component text) {
        if (plugin().profiles().of(p).feedback()) p.sendActionBar(text);
    }
}
