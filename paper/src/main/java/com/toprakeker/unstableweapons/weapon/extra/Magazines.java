package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.weapon.Magazine;
import com.toprakeker.unstableweapons.common.weapon.MagazineEntry;
import com.toprakeker.unstableweapons.common.weapon.StrikeSequence;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.FireResult;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;

/** Per-player strike magazines (Paper twin; state.yml section magazines) and running fire sequences. */
public final class Magazines {

    private record Running(StrikeSequence seq, UUID shooter) {
    }

    private static final List<Running> RUNNING = new ArrayList<>();

    private Magazines() {
    }

    public static String key(Entity owner) {
        return owner == null ? "server" : owner.getUniqueId().toString();
    }

    private static UnstableWeaponsPlugin mod() {
        return UnstableWeaponsPlugin.get();
    }

    public static Magazine load(String key) {
        String raw = mod().state().section(ArsenalState.SECTION_MAGAZINES).getString(key, "");
        return Magazine.decode(raw.isEmpty() ? List.of() : Arrays.asList(raw.split("\\|")),
                mod().config().system(WeaponKeys.SYS_MAGAZINE).getInt("size"));
    }

    public static void save(String key, Magazine m) {
        var sec = mod().state().section(ArsenalState.SECTION_MAGAZINES);
        sec.set(key, m.isEmpty() ? null : String.join("|", m.encode()));
        mod().state().markDirty();
    }

    public static FireResult fire(String key, Entity shooter, boolean all) {
        Magazine m = load(key);
        if (m.isEmpty()) return FireResult.fail("Magazine is empty.");
        if (all) {
            int ok = 0;
            for (MagazineEntry e : m.entries()) if (fireEntry(e, shooter)) ok++;
            WeaponSupport.done("magazine", "all", 0, 0, 0, ok + "/" + m.size() + " strikes fired");
            return FireResult.ok(ok, "fired " + ok + "/" + m.size() + " magazine strikes at once");
        }
        int interval = mod().config().system(WeaponKeys.SYS_MAGAZINE).getInt("interval");
        RUNNING.add(new Running(new StrikeSequence(key, m.entries(), interval), shooter == null ? null : shooter.getUniqueId()));
        return FireResult.ok(0, "sequence of " + m.size() + " strikes, one every " + interval + " ticks");
    }

    public static int kill(String key) {
        int n = 0;
        for (Running r : RUNNING) {
            if (key == null || r.seq.owner().equals(key)) {
                if (!r.seq.finished()) n++;
                r.seq.kill();
            }
        }
        return n;
    }

    public static void tick() {
        if (RUNNING.isEmpty()) return;
        for (Iterator<Running> it = RUNNING.iterator(); it.hasNext(); ) {
            Running r = it.next();
            Entity shooter = WeaponSupport.entity(r.shooter);
            for (MagazineEntry e : r.seq.tick()) fireEntry(e, shooter);
            if (r.seq.finished()) {
                WeaponSupport.done("magazine", "sequence", 0, 0, 0, r.seq.fired() + "/" + r.seq.total() + " strikes"
                        + (r.seq.killed() ? ", killed" : ""));
                it.remove();
            }
        }
    }

    public static boolean fireEntry(MagazineEntry e, Entity shooter) {
        NamespacedKey k = NamespacedKey.fromString(e.dimension());
        World world = k == null ? null : Bukkit.getWorld(k);
        var weapons = mod().weapons();
        Weapon w = weapons.get(e.weapon());
        if (world == null || w == null || w.id().equals(WeaponKeys.MAGAZINE)) {
            mod().getLogger().warning("magazine entry skipped: " + e.encode());
            return false;
        }
        ItemData.Snapshot none = new ItemData.Snapshot();
        return weapons.fire(w, FireRequest.at(world.getBlockAt(e.x(), e.y(), e.z()), shooter, weapons.settingsFor(w, none), none,
                FireRequest.Source.COMMAND)).fired();
    }
}
