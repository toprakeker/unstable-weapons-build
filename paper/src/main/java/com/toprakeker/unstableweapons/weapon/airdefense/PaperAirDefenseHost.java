package com.toprakeker.unstableweapons.weapon.airdefense;

import com.toprakeker.unstableweapons.common.airdefense.AirDefenseField;
import com.toprakeker.unstableweapons.common.airdefense.AirDefenseMath;
import com.toprakeker.unstableweapons.common.airdefense.AirDefenseSettings;
import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.compat.DamageApi;
import com.toprakeker.unstableweapons.weapon.CombatListener;
import com.toprakeker.unstableweapons.weapon.extra.WeaponSupport;
import java.util.Random;
import java.util.UUID;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/**
 * Paper side of a fountain: TNTPrimed entities (not persistent) with the launch velocity, and our own blast (no
 * block rays, blocks never break): living entities near it that the hurt rule picks get minecraft:explosion damage
 * without an attacker (vanilla numbers: distance, exposure) and knockback. Paper 1.20.1 - 1.20.3 have no damage
 * source API: plain damage there. Damage is times damageScale; the shooter (protectShooter) and its team
 * (protectTeam) are skipped; inside an entity's pop interval it gets knockback only.
 */
final class PaperAirDefenseHost implements AirDefenseField.Host {

    private static final Particle EMITTER = Compat.particle("EXPLOSION_EMITTER", "EXPLOSION_HUGE");
    private static final Particle SMALL = Compat.particle("EXPLOSION", "EXPLOSION_LARGE");
    private static final Particle SMOKE = Compat.particle("LARGE_SMOKE", "SMOKE_LARGE");
    private static final Particle SPARK = Compat.particle("FIREWORK", "FIREWORKS_SPARK");
    private static final Particle FLAME = Compat.particle("FLAME");

    private final World world;
    private final AirDefenseSettings.Params p;
    private final int tx, ty, tz;
    private final Random rng = new Random();
    private final Entity shooter;
    private final UUID shooterId;

    PaperAirDefenseHost(World world, AirDefenseSettings.Params p, int tx, int ty, int tz, Entity shooter) {
        this.world = world;
        this.p = p;
        this.tx = tx;
        this.ty = ty;
        this.tz = tz;
        this.shooter = shooter;
        this.shooterId = shooter == null ? null : shooter.getUniqueId();
    }

    private static Team team(Scoreboard sb, Entity e) {
        try {
            return sb == null ? null : sb.getEntityTeam(e);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    @Override
    public Object spawnTnt(double x, double y, double z, double vx, double vy, double vz, int fuse) {
        TNTPrimed tnt = Compat.spawn(world, new Location(world, x, y, z), TNTPrimed.class, t -> {
            t.setFuseTicks(fuse);
            t.setVelocity(new Vector(vx, vy, vz));
            t.setPersistent(false);
            t.addScoreboardTag(AirDefenseSettings.TNT_TAG);
        });
        if (tnt == null) return null;
        AirDefenses.LIVE.add(tnt);
        return tnt;
    }

    @Override
    public boolean gone(Object tnt) {
        TNTPrimed t = (TNTPrimed) tnt;
        boolean gone = t.isDead() || !t.isValid();
        if (gone) AirDefenses.LIVE.remove(t);
        return gone;
    }

    @Override
    public void discard(Object tnt) {
        AirDefenses.LIVE.remove(tnt);
        ((TNTPrimed) tnt).remove();
    }

    private void particle(Particle type, double x, double y, double z, int count, double d, double speed) {
        if (type != null) world.spawnParticle(type, x, y, z, count, d, d, d, speed, null, true);
    }

    @Override
    public void spark(double x, double y, double z, double vx, double vy, double vz) {
        if (SPARK != null) world.spawnParticle(SPARK, x, y, z, 0, vx, vy, vz, 1.0, null, true);
    }

    @Override
    public void launchFx(double x, double y, double z, boolean smoke, boolean sound) {
        if (smoke) {
            particle(SMOKE, x, y, z, 3, 0.3, 0.02);
            particle(FLAME, x, y, z, 4, 0.2, 0.05);
        }
        if (sound) world.playSound(new Location(world, x, y, z), Sound.ENTITY_TNT_PRIMED, SoundCategory.BLOCKS, 2.0f, 0.8f + rng.nextFloat() * 0.4f);
    }

    @Override
    public void blast(AirDefenseField field, double x, double y, double z, boolean sound) {
        particle(p.largeParticle() ? EMITTER : SMALL, x, y, z, 1, 0, 0);
        if (p.smoke() > 0) particle(SMOKE, x, y, z, p.smoke(), 0.6, 0.01);
        Location at = new Location(world, x, y, z);
        if (sound) world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.BLOCKS, 4.0f,
                (1.0f + (rng.nextFloat() - rng.nextFloat()) * 0.2f) * 0.7f);
        if (p.hurt().equals("none") || p.power() <= 0) return;
        double r = AirDefenseMath.reach(p.power());
        DamageApi api = Compat.damage();
        Scoreboard sb = p.protectTeam() && shooter != null ? org.bukkit.Bukkit.getScoreboardManager().getMainScoreboard() : null;
        Team team = sb == null ? null : team(sb, shooter);
        for (LivingEntity le : world.getNearbyLivingEntities(at, r + 1, r + 1, r + 1)) {
            if (le.isDead()) continue;
            if (le instanceof Player pl && pl.getGameMode() == GameMode.SPECTATOR) continue;
            if (!AirDefenseMath.hurts(p.hurt(), le.isGliding(), le.isOnGround(), le.isInWater())) continue;
            boolean isShooter = shooterId != null && shooterId.equals(le.getUniqueId());
            Team t = team == null ? null : team(sb, le);
            boolean sameTeam = team != null && t != null && team.getName().equals(t.getName());
            if (AirDefenseMath.shielded(p.protectShooter(), p.protectTeam(), isShooter, sameTeam)) continue;
            Location pos = le.getLocation();
            double dist = pos.toVector().distance(new Vector(x, y, z));
            if (dist > r) continue;
            BoundingBox b = le.getBoundingBox();
            double exposure = AirDefenseMath.exposure(b.getMinX(), b.getMinY(), b.getMinZ(), b.getMaxX(), b.getMaxY(), b.getMaxZ(),
                    x, y, z, (ax, ay, az, sx, sy, sz) -> clear(ax, ay, az, sx, sy, sz));
            float damage = AirDefenseMath.scaledDamage(p.power(), dist, exposure, p.damageScale());
            if (damage > 0 && !field.spares(le.getUniqueId().toString())) {
                if (p.ignoreCooldown()) CombatListener.skipCooldown(le);
                int before = le.getNoDamageTicks();
                if (api != null) api.explosion(le, damage);
                else le.damage(damage);
                if (le.isDead() || le.getNoDamageTicks() > before) field.hit(le.getName());
            }
            double kb = AirDefenseMath.knockback(p.power(), dist, exposure, p.knockback());
            if (kb > 0 && !le.isDead()) {
                Vector dir = new Vector(pos.getX() - x, le.getEyeLocation().getY() - y, pos.getZ() - z);
                double len = dir.length();
                if (len > 1e-6) le.setVelocity(le.getVelocity().add(dir.multiply(kb / len)));
            }
        }
    }

    private boolean clear(double ax, double ay, double az, double sx, double sy, double sz) {
        Vector dir = new Vector(sx - ax, sy - ay, sz - az);
        double len = dir.length();
        if (len < 1e-6) return true;
        return world.rayTraceBlocks(new Location(world, ax, ay, az), dir.multiply(1 / len), len, FluidCollisionMode.NEVER, true) == null;
    }

    @Override
    public void done(AirDefenseField field, String summary) {
        AirDefenses.finished(summary);
        WeaponSupport.done(AirDefenseSettings.WEAPON, "default", tx, ty, tz, summary);
    }
}
