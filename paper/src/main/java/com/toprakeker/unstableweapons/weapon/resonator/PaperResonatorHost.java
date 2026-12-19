package com.toprakeker.unstableweapons.weapon.resonator;

import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.resonator.ResonatorHost;
import com.toprakeker.unstableweapons.common.resonator.ResonatorRules;
import com.toprakeker.unstableweapons.common.resonator.ResonatorSettings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.Vibration;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.BoundingBox;

/** Paper side of a Sonic Resonator strike: particles / sounds, targets, sonic_boom damage (DamageType.SONIC_BOOM). */
final class PaperResonatorHost implements ResonatorHost {

    private record Spec(org.bukkit.Particle type, Object data) {
    }

    private final World w;
    private final Entity shooter;
    private final UUID shooterId;
    private final ResonatorSettings.Params p;
    private final BlockData ground;
    private final Map<Particle, Spec> cache = new HashMap<>();

    PaperResonatorHost(World w, double x, double y, double z, Entity shooter, ResonatorSettings.Params p) {
        this.w = w;
        this.shooter = shooter;
        this.shooterId = shooter == null ? null : shooter.getUniqueId();
        this.p = p;
        BlockData g = w.getBlockAt((int) Math.floor(x), (int) Math.floor(y - 0.5), (int) Math.floor(z)).getBlockData();
        this.ground = g.getMaterial().isAir() ? Material.GRASS_BLOCK.createBlockData() : g;
    }

    private Spec spec(Particle pe) {
        return cache.computeIfAbsent(pe, k -> switch (k.kind()) {
            case SONIC_BOOM -> spec(null, "SONIC_BOOM");
            case SCULK_SOUL -> spec(null, "SCULK_SOUL");
            case SCULK_CHARGE_POP -> spec(null, "SCULK_CHARGE_POP");
            case EXPLOSION -> spec(null, "EXPLOSION", "EXPLOSION_LARGE"); // particle names before 1.20.5 second
            case EXPLOSION_EMITTER -> spec(null, "EXPLOSION_EMITTER", "EXPLOSION_HUGE");
            case SCULK_CHARGE -> spec(0f, "SCULK_CHARGE");
            case BLOCK_GROUND -> spec(ground, "BLOCK", "BLOCK_CRACK");
            case BLOCK_SCULK -> spec(Material.SCULK.createBlockData(), "BLOCK", "BLOCK_CRACK");
            case PILLAR_GROUND -> spec(ground, "DUST_PILLAR", "BLOCK_CRACK"); // dust pillar: 1.20.5+
            case DUST -> spec(new org.bukkit.Particle.DustOptions(Color.fromRGB(k.rgb()), k.scale()), "DUST", "REDSTONE");
            case DUST_FADE -> spec(new org.bukkit.Particle.DustTransition(Color.fromRGB(k.rgb()), Color.fromRGB(k.rgb2()),
                    k.scale()), "DUST_COLOR_TRANSITION");
            case FLASH -> spec(Color.fromARGB(0xFF000000 | k.rgb()), "FLASH"); // coloured since 1.21.9
            case SHRIEK -> spec(k.data(), "SHRIEK");
            case VIBRATION -> spec(new Vibration(
                    new Vibration.Destination.BlockDestination(new Location(w, k.tx(), k.ty(), k.tz())), k.data()), "VIBRATION");
        });
    }

    private static Spec spec(Object data, String... names) {
        org.bukkit.Particle type = Compat.particle(names);
        return type == null ? null : new Spec(type, Compat.particleData(type, data));
    }

    @Override
    public void particle(Particle pe, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        Spec s = spec(pe);
        if (s != null) w.spawnParticle(s.type(), x, y, z, count, dx, dy, dz, speed, s.data(), true);
    }

    @Override
    public void sound(Sound s, double x, double y, double z, float volume, float pitch) {
        org.bukkit.Sound e = switch (s) {
            case HEARTBEAT -> org.bukkit.Sound.ENTITY_WARDEN_HEARTBEAT;
            case SONIC_CHARGE -> org.bukkit.Sound.ENTITY_WARDEN_SONIC_CHARGE;
            case SONIC_BOOM -> org.bukkit.Sound.ENTITY_WARDEN_SONIC_BOOM;
            case SHRIEK -> org.bukkit.Sound.BLOCK_SCULK_SHRIEKER_SHRIEK;
            case ROAR -> org.bukkit.Sound.ENTITY_WARDEN_ROAR;
            case CATALYST_BLOOM -> org.bukkit.Sound.BLOCK_SCULK_CATALYST_BLOOM;
            case SCULK_SPREAD -> org.bukkit.Sound.BLOCK_SCULK_SPREAD;
            case EXPLODE -> org.bukkit.Sound.ENTITY_GENERIC_EXPLODE;
        };
        w.playSound(new Location(w, x, y, z), e, SoundCategory.PLAYERS, volume, pitch);
    }

    private static Team team(Scoreboard sb, Entity e) {
        try {
            return sb.getEntityTeam(e);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    @Override
    public List<? extends Target> scan(double cx, double cz, double radius, double ringY) {
        // everyone under the ring: the circle, feet below the ring, down to the bottom; the shooter and its team too
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = shooter == null ? null : team(sb, shooter);
        BoundingBox column = new BoundingBox(cx - radius, ResonatorRules.COLUMN_MIN_Y, cz - radius,
                cx + radius, ringY, cz + radius);
        List<Target> out = new ArrayList<>();
        for (Entity en : w.getNearbyEntities(column, en -> en instanceof LivingEntity)) {
            LivingEntity e = (LivingEntity) en;
            if (e.isDead() || !e.isValid()) continue;
            Location l = e.getLocation();
            if (!ResonatorRules.hits(l.getX(), l.getY(), l.getZ(), cx, cz, radius, ringY)) continue;
            boolean isShooter = e == shooter || (shooterId != null && shooterId.equals(e.getUniqueId()));
            Team t = team == null ? null : team(sb, e);
            boolean sameTeam = team != null && t != null && team.getName().equals(t.getName());
            out.add(new Hit(e, ResonatorRules.blameShooter(e instanceof Player, isShooter, sameTeam)));
        }
        return out;
    }

    @Override
    public void log(String line) {
        UnstableWeaponsPlugin.get().getLogger().info(line);
    }

    private static int totems(LivingEntity e) {
        EntityEquipment eq = e.getEquipment();
        if (eq == null) return 0;
        int n = 0;
        for (ItemStack it : new ItemStack[] {eq.getItemInMainHand(), eq.getItemInOffHand()}) {
            if (it != null && it.getType() == Material.TOTEM_OF_UNDYING) n += it.getAmount();
        }
        return n;
    }

    private final class Hit implements Target {
        final LivingEntity e;
        final boolean blame;

        Hit(LivingEntity e, boolean blame) {
            this.e = e;
            this.blame = blame;
        }

        @Override
        public boolean valid() {
            return e.isValid() && !e.isDead() && e.getWorld().equals(w);
        }

        @Override
        public double x() {
            return e.getLocation().getX();
        }

        @Override
        public double y() {
            return e.getLocation().getY();
        }

        @Override
        public double z() {
            return e.getLocation().getZ();
        }

        @Override
        public Object key() {
            return e.getUniqueId();
        }

        @Override
        public Outcome hit() {
            double hb = e.getHealth();
            int db = e instanceof Player pl ? pl.getStatistic(org.bukkit.Statistic.DEATHS) : 0;
            int tb = totems(e);
            int nb = e.getNoDamageTicks();
            Entity by = blame && shooter != null && shooter.isValid() ? shooter : null;
            if (Compat.damage() != null) Compat.damage().sonicBoom(e, p.damage(), by);
            else if (by != null) e.damage(p.damage(), by); // before 1.20.4: no sonic_boom damage type
            else e.damage(p.damage());
            if (e.isDead() || e.getHealth() <= 0 || !e.isValid()) return Outcome.DEATH;
            if (e instanceof Player pl && pl.getStatistic(org.bukkit.Statistic.DEATHS) > db) return Outcome.DEATH;
            return totems(e) < tb || e.getHealth() < hb || e.getNoDamageTicks() > nb ? Outcome.SURVIVED : Outcome.BLOCKED;
        }
    }
}
