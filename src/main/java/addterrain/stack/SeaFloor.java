package addterrain.stack;

import static addterrain.arches.ArchNoise.noise;
import static addterrain.arches.ArchNoise.smoothstep;

/**
 * What the sea has made of its floor off our coasts, from one stretch to the next: plain sand that slopes away; rock worn into ledges with
 * hollows and narrow channels, as the cliffs over it are; and off warm, sandy shores a shallow lagoon behind a reef. Heights are blocks over
 * the sea. The shallows by the shore stay as the coast's own forms leave them, and nothing comes near the surface.
 */
public final class SeaFloor {
    /** How far out it reaches (blocks). */
    public static final float FAR = 190.0F;
    /** The depth from which on it begins, and the least a reef leaves over it. */
    private static final double FROM = 2.5, OVER = 1.5;

    /** The sea's warmth at a place (-1 arctic to 1 tropical). */
    public interface Warmth {
        double at(double x, double z);
    }

    private final long seed;
    private final double much;
    private final Warmth warmth;
    private final Cliffs cliffs;

    /** How much of a cliff coast the nearest shore is (0 to 1): the rock goes on under the water there. */
    public interface Cliffs {
        double at(double x, double z);
    }

    public SeaFloor(long seed, double much, Warmth warmth) {
        this(seed, much, warmth, (x, z) -> 0.0);
    }

    public SeaFloor(long seed, double much, Warmth warmth, Cliffs cliffs) {
        this.cliffs = cliffs;
        this.seed = seed + 7300;
        this.much = much;
        this.warmth = warmth;
    }

    public double warmth(double x, double z) {
        return this.warmth.at(x, z);
    }

    /** How rugged the floor of a stretch is (0 plain sand, 1 rock in ledges). */
    public double rugged(double x, double z) {
        return Math.min(1.0, this.much) * smoothstep(-0.03, 0.2, this.stretch(x, z));
    }

    /** How much stronger than normal the slider asks for it. */
    private double more() {
        return Math.max(1.0, Math.min(1.6, this.much));
    }

    private double stretch(double x, double z) {
        return noise(this.seed, x / 430.0, z / 430.0, 0.3) + 0.12 * noise(this.seed + 1, x / 90.0, z / 90.0, 0.6) + 0.3 * this.cliffs.at(x, z);
    }

    /** How much a stretch is one of plain sand, where a lagoon may lie if it is warm (0 to 1). */
    double sandy(double x, double z) {
        return smoothstep(-0.06, -0.2, this.stretch(x, z));
    }

    /** How much of a lagoon and its reef a stretch has (0 to 1): warm, sandy ones. */
    public double reefs(double x, double z) {
        double sandy = this.sandy(x, z);
        return sandy <= 0.0 || this.much <= 0.0 ? 0.0 : Math.min(1.0, this.much) * sandy * smoothstep(0.3, 0.5, this.warmth.at(x, z));
    }

    /** How much of a reef's crest a place is that lies so far in from the shore (0 to 1). */
    public double crest(double distance, double x, double z) {
        double out = -distance - 82.0 - 22.0 * noise(this.seed + 2, x / 110.0, z / 110.0, 0.5) - 6.0 * noise(this.seed + 3, x / 21.0, z / 21.0, 0.2);
        // (here and there a pass through it)
        double pass = smoothstep(0.06, 0.16, Math.abs(noise(this.seed + 4, x / 95.0, z / 95.0, 0.8)));
        return pass * Math.exp(-out * out / (out > 0.0 ? 110.0 : 260.0));
    }

    /**
     * How much deeper than it was the floor lies so far in from the shore (distance; below 0 out at sea), before land that stands high
     * (mountain: 0 low, 1 mountains) with so much of a beach at its foot (0 to 1): off mountains it falls away soon, off a beach later and
     * less. A slope everywhere, and the same whatever stands on the floor: a wall stood round every island where this went by its depth
     * (world 69, 94959 59 840).
     */
    public double deeper(double distance, double mountain, double beach, double x, double z) {
        if (distance >= 0.0 || distance <= -FAR || mountain <= 0.0) {
            return 0.0;
        }
        double far = Math.max(0.0, -distance - 2.0 - 22.0 * beach - 2.5 * (1.0 + noise(this.seed + 21, x / 37.0, z / 37.0, 0.4)));
        double deep = (1.0 - 0.45 * beach) * (11.5 + 4.5 * noise(this.seed + 22, x / 120.0, z / 120.0, 0.6) + 1.8 * noise(this.seed + 23, x / 41.0, z / 41.0, 0.2));
        return mountain * deep * far * far / (far * far + 330.0) * smoothstep(-FAR, -FAR + 90.0, distance);
    }

    /** Whether sand lies on rock at a place so deep (blocks), whose steepest way down is so many blocks, off land so high (mountain: 0 to 1). */
    public boolean sand(int x, int z, int depth, int drop, double mountain) {
        double much = 0.34 - 0.08 * Math.max(0, drop - 1) - 0.55 * Math.max(0, drop - 2) - 0.12 * mountain - 0.14 * this.rugged(x, z) - 0.05 * Math.max(0, depth - 8);
        return much + 0.62 * noise(this.seed + 24, x / 31.0, z / 31.0, 0.3) + 0.22 * noise(this.seed + 25, x / 8.0, z / 8.0, 0.7) > 0.22 * (addterrain.arches.ArchNoise.unit(this.seed + 26, x, z) - 0.5);
    }

    /** The floor at a place that lies so far in from the shore (distance; below 0 out at sea), given the one there. */
    public double apply(double floor, double distance, double x, double z) {
        if (this.much <= 0.0 || floor > -FROM || distance < -FAR) {
            return floor;
        }
        double depth = -floor, out = smoothstep(-FAR, -FAR + 45.0, distance), in = smoothstep(FROM, FROM + 9.0, depth) * out, rugged = this.rugged(x, z), to = depth;
        if (rugged > 0.0 && depth < 60.0) {
            double m = rugged * in * smoothstep(60.0, 42.0, depth);
            // ledges: the slope gathered into steps, their edges ragged, each stretch's of its own height
            double step = 4.4 + 2.0 * noise(this.seed + 5, x / 260.0, z / 260.0, 0.1), f = depth / step + 0.45 * noise(this.seed + 6, x / 34.0, z / 34.0, 0.7) + 0.14 * noise(this.seed + 7, x / 9.0, z / 9.0, 0.4);
            double t = f - Math.floor(f);
            to += m * step * (smoothstep(0.1, 1.0, t) - t) * (0.55 + 0.45 * noise(this.seed + 8, x / 70.0, z / 70.0, 0.9));
            // the platform under the cliffs goes down to lower ones, along lines that wander, worn to a slope: here shorter and there long
            // (the user, world 69: "it should be smooth ... gradual erroded transition")
            double away = -distance, sheer = 20.0 + 22.0 * smoothstep(-0.25, 0.35, noise(this.seed + 15, x / 85.0, z / 85.0, 0.2));
            double first = 22.0 + 20.0 * noise(this.seed + 16, x / 75.0, z / 75.0, 0.6) + 5.0 * noise(this.seed + 17, x / 17.0, z / 17.0, 0.1);
            double second = first + 42.0 + 26.0 * noise(this.seed + 18, x / 90.0, z / 90.0, 0.3);
            // (never more than the floor is deep already: it comes on as a slope)
            // (and they run out before the ledges end, or the floor broke off there: world 70, 100951 -2238)
            to += in * rugged * out * smoothstep(60.0, 26.0, depth) * this.more() * ((4.2 + 2.6 * noise(this.seed + 19, x / 130.0, z / 130.0, 0.5)) * smoothstep(first, first + sheer, away)
                + (4.8 + 3.0 * noise(this.seed + 20, x / 130.0, z / 130.0, 0.5)) * smoothstep(second, second + sheer, away));
            // hollows the sea has ground out, and narrow channels
            double deep = m * smoothstep(3.0, 6.0, depth) * Math.min(1.6, this.much);
            to += deep * 4.5 * smoothstep(0.1, 0.7, noise(this.seed + 9, x / 47.0, z / 47.0, 0.2));
            double channel = Math.max(0.0, 1.0 - Math.abs(noise(this.seed + 10, x / 74.0, z / 74.0, 0.5)) / 0.24);
            to += deep * 3.2 * channel * channel * (3.0 - 2.0 * channel);
            to += m * 0.8 * noise(this.seed + 11, x / 6.5, z / 6.5, 0.3);
        } else {
            // (built up from a floor the light reaches, none out of the deep: a wall fell off behind it)
            double reef = this.reefs(x, z) * smoothstep(62.0, 20.0, depth);
            if (reef > 0.0) {
                // the lagoon: a level floor of sand, here deeper and there a shoal, as far as the reef
                double off = -distance - 82.0 - 22.0 * noise(this.seed + 2, x / 110.0, z / 110.0, 0.5), lagoon = smoothstep(6.0, -14.0, off);
                double level = 6.2 + 2.2 * noise(this.seed + 12, x / 58.0, z / 58.0, 0.4), flat = to + (Math.min(to, level) - to) * lagoon;
                double crest = 2.3 + 1.1 * noise(this.seed + 13, x / 13.0, z / 13.0, 0.2), c = this.crest(distance, x, z) * smoothstep(36.0, 12.0, depth);
                to += reef * in * (flat + (Math.min(flat, crest) - flat) * c - to);
            }
            // (and the sand has banks of its own)
            to += in * 0.9 * Math.min(1.0, this.much) * smoothstep(3.0, 8.0, depth) * noise(this.seed + 14, x / 40.0, z / 40.0, 0.5);
        }
        return -Math.max(Math.min(depth, OVER), to);
    }
}
