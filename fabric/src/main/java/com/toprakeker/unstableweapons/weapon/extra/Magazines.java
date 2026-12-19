package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.compat.Nbt;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.weapon.Magazine;
import com.toprakeker.unstableweapons.common.weapon.MagazineEntry;
import com.toprakeker.unstableweapons.common.weapon.StrikeSequence;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.FireResult;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * Per-player strike magazines (ArsenalState section "magazines": key = player uuid, or "server" for the console /
 * command blocks; value = entries joined by '|') and running fire sequences.
 */
public final class Magazines {

    private record Running(StrikeSequence seq, UUID shooter) {
    }

    private static final List<Running> RUNNING = new ArrayList<>();

    private Magazines() {
    }

    public static String key(Entity owner) {
        return owner == null ? "server" : owner.getUuidAsString();
    }

    private static int capacity() {
        return UnstableWeapons.get().config().system(WeaponKeys.SYS_MAGAZINE).getInt("size");
    }

    public static Magazine load(MinecraftServer server, String key) {
        String raw = Nbt.string(ArsenalState.get(server).section(ArsenalState.SECTION_MAGAZINES), key).orElse("");
        return Magazine.decode(raw.isEmpty() ? List.of() : Arrays.asList(raw.split("\\|")), capacity());
    }

    public static void save(MinecraftServer server, String key, Magazine m) {
        ArsenalState st = ArsenalState.get(server);
        NbtCompound sec = st.section(ArsenalState.SECTION_MAGAZINES);
        if (m.isEmpty()) sec.remove(key);
        else sec.putString(key, String.join("|", m.encode()));
        st.markDirty();
    }

    /** Fires the magazine of {@code key}: all at once, or as a sequence (magazine interval). */
    public static FireResult fire(MinecraftServer server, String key, Entity shooter, boolean all) {
        Magazine m = load(server, key);
        if (m.isEmpty()) return FireResult.fail("Magazine is empty.");
        if (all) {
            int ok = 0;
            for (MagazineEntry e : m.entries()) if (fireEntry(server, e, shooter)) ok++;
            WeaponSupport.done("magazine", "all", 0, 0, 0, ok + "/" + m.size() + " strikes fired");
            return FireResult.ok(ok, "fired " + ok + "/" + m.size() + " magazine strikes at once");
        }
        int interval = UnstableWeapons.get().config().system(WeaponKeys.SYS_MAGAZINE).getInt("interval");
        RUNNING.add(new Running(new StrikeSequence(key, m.entries(), interval), shooter == null ? null : shooter.getUuid()));
        return FireResult.ok(0, "sequence of " + m.size() + " strikes, one every " + interval + " ticks");
    }

    /** @return sequences killed */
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

    public static void tick(MinecraftServer server) {
        if (RUNNING.isEmpty()) return;
        for (Iterator<Running> it = RUNNING.iterator(); it.hasNext(); ) {
            Running r = it.next();
            Entity shooter = WeaponSupport.entity(server, r.shooter);
            for (MagazineEntry e : r.seq.tick()) fireEntry(server, e, shooter);
            if (r.seq.finished()) {
                WeaponSupport.done("magazine", "sequence", 0, 0, 0, r.seq.fired() + "/" + r.seq.total() + " strikes"
                        + (r.seq.killed() ? ", killed" : ""));
                it.remove();
            }
        }
    }

    public static boolean fireEntry(MinecraftServer server, MagazineEntry e, Entity shooter) {
        Identifier dim = Identifier.tryParse(e.dimension());
        ServerWorld world = dim == null ? null : server.getWorld(RegistryKey.of(RegistryKeys.WORLD, dim));
        var weapons = UnstableWeapons.get().weapons();
        Weapon w = weapons.get(e.weapon());
        if (world == null || w == null || w.id().equals(WeaponKeys.MAGAZINE)) {
            UnstableWeapons.LOG.warn("magazine entry skipped: {}", e.encode());
            return false;
        }
        BlockPos pos = new BlockPos(e.x(), e.y(), e.z());
        return weapons.fire(w, new FireRequest(world, pos, FireRequest.topCentre(pos), shooter,
                weapons.settingsFor(w, new NbtCompound()), new NbtCompound(), FireRequest.Source.COMMAND)).fired();
    }
}
