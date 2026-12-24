package com.celestialascent.ascendant;

import com.celestialascent.boss.Telegraph;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import static com.celestialascent.ascendant.realm.StarsRealm.CONSTELLATION_HALF_WIDTH;
import static com.celestialascent.ascendant.realm.StarsRealm.CONSTELLATION_INNER;
import static com.celestialascent.ascendant.realm.StarsRealm.CONSTELLATION_REACH;
import static com.celestialascent.ascendant.realm.StarsRealm.STAR_RADIUS;
import static com.celestialascent.ascendant.realm.StarsRealm.STAR_SPACING;

/**
 * A constellation of the Stars realm's signature (spec §2.2 phase 3, decision E7): its stars, as offsets from his home's
 * middle (y 0), and its lines, each joining two of them. A value: both lists are unmodifiable copies, and two
 * constellations with the same stars and lines are equal. {@link FirstAscendant#constellation} shows and ignites one;
 * {@link #draw} draws it.
 */
public record Constellation(List<Vec3> stars, List<Edge> lines) {
    /** A line of a constellation: the indices of the two stars it joins. */
    public record Edge(int a, int b) {}

    public Constellation {
        stars = List.copyOf(stars);
        lines = List.copyOf(lines);
    }

    /**
     * The n-th of a realm (0 first): 6 stars, then 7, then 8, on the ring 6 to 22 round the middle and at least 6 apart,
     * joined in a closed loop in the order of their angle, and chords that join no neighbours up to 6 + n lines.
     */
    public static Constellation draw(long seed, int n) {
        Random r = new Random(seed);
        int count = 6 + Math.min(2, n);
        List<Vec3> stars = new ArrayList<>();
        for (int tries = 0; stars.size() < count && tries < 5000; tries++) {
            double a = r.nextDouble() * Math.PI * 2, d = CONSTELLATION_INNER + r.nextDouble() * (CONSTELLATION_REACH - CONSTELLATION_INNER);
            Vec3 s = new Vec3(Math.sin(a) * d, 0, Math.cos(a) * d);
            boolean apart = true;
            for (Vec3 o : stars) apart &= o.distanceTo(s) >= STAR_SPACING;
            if (apart) stars.add(s);
        }
        stars.sort(Comparator.comparingDouble(s -> Math.atan2(s.x, s.z)));
        List<Edge> lines = new ArrayList<>();
        for (int k = 0; k < stars.size(); k++) lines.add(new Edge(k, (k + 1) % stars.size()));
        int want = Math.min(6 + n, stars.size() * (stars.size() - 1) / 2);
        for (int tries = 0; lines.size() < want && tries < 5000; tries++) {
            int a = r.nextInt(stars.size()), b = r.nextInt(stars.size());
            if (Math.abs(a - b) <= 1 || Math.abs(a - b) == stars.size() - 1) continue; // the same star, or a loop line already
            Edge chord = new Edge(Math.min(a, b), Math.max(a, b));
            if (!lines.contains(chord)) lines.add(chord);
        }
        return new Constellation(stars, lines);
    }

    /** Its warning zones round {@code middle}: each line, and each star's own small circle. */
    public List<Telegraph> zones(Vec3 middle) {
        List<Telegraph> out = new ArrayList<>();
        for (Edge l : lines) out.add(Telegraph.line(middle.add(stars.get(l.a())), middle.add(stars.get(l.b())), CONSTELLATION_HALF_WIDTH));
        for (Vec3 s : stars) out.add(Telegraph.circle(middle.add(s), STAR_RADIUS));
        return out;
    }
}
