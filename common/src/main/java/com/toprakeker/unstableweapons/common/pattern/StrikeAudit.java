package com.toprakeker.unstableweapons.common.pattern;

import java.util.List;
import java.util.Locale;

/**
 * What one nuke strike really did, per TNT, relative to the centre of its target column: the kick velocity the
 * platform applied, where the TNT was right before the strike's own first explosion ("pre") and where it was last
 * seen ("final", the end of the tick before it exploded). {@link #compare} measures a strike against a reference
 * strike of the same pattern, so a test can tell whether a strike that overlapped another one kept its shape.
 * Platforms feed it at the end of every tick (OSC {@code nuke audit}); the unit tests feed it from a simulation.
 */
public final class StrikeAudit {

    /**
     * @param kick  largest difference between an applied kick velocity and the pattern's (blocks/tick)
     * @param pre   largest horizontal distance between a TNT and the same TNT of the reference, right before the
     *              strike's first own explosion (blocks); NaN without a reference
     * @param fin   the same at each TNT's last tick (blocks); NaN without a reference
     */
    public record Result(double kick, double pre, double fin) {
    }

    private final int id;
    private final String label;
    private final double cx, cz;
    private final int n;
    private final int preAge;
    private final double[] wantKick; // 3 per TNT, NaN = no kick
    private final double[] gotKick;
    private final double[] pre; // x, z per TNT
    private final double[] last; // x, y, z per TNT
    private final boolean[] seen;
    private int shielded;
    private boolean overlapped;

    /**
     * @param label  what identifies the pattern ("rings size 10"): strikes with equal labels are comparable
     * @param cx     x of the target column centre (block x + 0.5), also cz
     */
    public StrikeAudit(int id, String label, double cx, double cz, List<TntSpawn> spawns) {
        this.id = id;
        this.label = label;
        this.cx = cx;
        this.cz = cz;
        this.n = spawns.size();
        this.wantKick = new double[3 * n];
        this.gotKick = new double[3 * n];
        this.pre = new double[2 * n];
        this.last = new double[3 * n];
        this.seen = new boolean[n];
        int minFuse = Integer.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            TntSpawn s = spawns.get(i);
            minFuse = Math.min(minFuse, s.fuse());
            wantKick[3 * i] = s.hasKick() ? s.kvx() : Double.NaN;
            wantKick[3 * i + 1] = s.hasKick() ? s.kvy() : Double.NaN;
            wantKick[3 * i + 2] = s.hasKick() ? s.kvz() : Double.NaN;
            gotKick[3 * i] = gotKick[3 * i + 1] = gotKick[3 * i + 2] = Double.NaN;
        }
        this.preAge = n == 0 ? 0 : minFuse - 1;
    }

    public int id() {
        return id;
    }

    public String label() {
        return label;
    }

    public int size() {
        return n;
    }

    /** The velocity TNT {@code i} had right after the platform kicked it. */
    public void kicked(int i, double vx, double vy, double vz) {
        gotKick[3 * i] = vx;
        gotKick[3 * i + 1] = vy;
        gotKick[3 * i + 2] = vz;
    }

    /**
     * TNT {@code i} at the end of a tick.
     * @param age moves it has made (spawn fuse - current fuse)
     */
    public void seen(int i, int age, double x, double y, double z) {
        seen[i] = true;
        last[3 * i] = x - cx;
        last[3 * i + 1] = y;
        last[3 * i + 2] = z - cz;
        if (age <= preAge) {
            pre[2 * i] = x - cx;
            pre[2 * i + 1] = z - cz;
        }
    }

    /** An explosion of another strike would have pushed one of this strike's TNT and was kept off. */
    public void shielded() {
        shielded++;
    }

    public int shieldedCount() {
        return shielded;
    }

    /** Another audited strike was alive at the same time: this one is no clean reference. */
    public void markOverlapped() {
        overlapped = true;
    }

    public boolean overlapped() {
        return overlapped;
    }

    /** Offset from the target centre at the last tick TNT {@code i} was seen: x, y (absolute), z. */
    public double[] lastOf(int i) {
        return new double[] {last[3 * i], last[3 * i + 1], last[3 * i + 2]};
    }

    public double[] preOf(int i) {
        return new double[] {pre[2 * i], pre[2 * i + 1]};
    }

    /** @param ref a clean strike of the same pattern, or null (then only the kick error is measured) */
    public Result compare(StrikeAudit ref) {
        double kick = 0;
        for (int i = 0; i < 3 * n; i++) {
            if (Double.isNaN(wantKick[i])) continue;
            kick = Math.max(kick, Double.isNaN(gotKick[i]) ? Double.POSITIVE_INFINITY : Math.abs(gotKick[i] - wantKick[i]));
        }
        if (ref == null || ref.n != n) return new Result(kick, Double.NaN, Double.NaN);
        double p = 0, f = 0;
        for (int i = 0; i < n; i++) {
            if (!seen[i] || !ref.seen[i]) {
                if (seen[i] != ref.seen[i]) p = f = Double.POSITIVE_INFINITY;
                continue;
            }
            p = Math.max(p, Math.hypot(pre[2 * i] - ref.pre[2 * i], pre[2 * i + 1] - ref.pre[2 * i + 1]));
            f = Math.max(f, Math.hypot(last[3 * i] - ref.last[3 * i], last[3 * i + 2] - ref.last[3 * i + 2]));
        }
        return new Result(kick, p, f);
    }

    /**
     * The log line: {@code strike audit id=7 nuke rings size 10 at 300 56 0 shot=2: tnt=1150 overlapped=true
     * shielded=412 ref=5 kick=0.000000 pre=0.000 final=0.412}.
     * @param shot how many audited strikes hit this block so far, this one included
     */
    public String line(int x, int y, int z, int shot, StrikeAudit ref) {
        Result r = compare(ref);
        return String.format(Locale.ROOT, "strike audit id=%d nuke %s at %d %d %d shot=%d: tnt=%d overlapped=%b shielded=%d "
                        + "ref=%s kick=%s pre=%s final=%s", id, label, x, y, z, shot, n, overlapped, shielded,
                ref == null ? "none" : Integer.toString(ref.id), num(r.kick(), "%.6f"), num(r.pre(), "%.3f"),
                num(r.fin(), "%.3f"));
    }

    private static String num(double v, String fmt) {
        if (Double.isNaN(v)) return "-";
        if (Double.isInfinite(v)) return "inf";
        return String.format(Locale.ROOT, fmt, v);
    }
}
