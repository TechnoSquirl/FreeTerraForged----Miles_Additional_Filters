package addterrain.ftffix;

/**
 * The land beside a river with several waterfalls. FreeTerraForged lays it by the cliff of the nearest fall alone (FallCarver.cliff): halfway
 * between two of them it went from the one's height to the other's at once, in a dead straight wall (World 68, 96457 -4149 to 96484 -4136, falls
 * at 96439 -4144 and 96453 -4166). Here all falls within reach count, each the less the further off it lies than the nearest.
 *
 * <p>One of these for each thread: what FallCarver.cliff has found for the place being carved, until it is asked for the next.
 */
public final class FallCliffs {
    /** How far FreeTerraForged looks for falls (FallCarver.CLIFF). */
    public static final float REACH = 46.0F;
    private static final int MOST = 32;
    private static final ThreadLocal<FallCliffs> HERE = ThreadLocal.withInitial(FallCliffs::new);

    /** One fall's cliff (FallCarver.Cliff). */
    public interface Cliff {
        boolean addterrain$below();

        float addterrain$near();

        /** What FreeTerraForged makes of it alone. */
        float addterrain$alone(float y, float out);
    }

    private final Cliff[] cliffs = new Cliff[MOST];
    private final float[] far = new float[MOST], near = new float[MOST], value = new float[MOST];
    private int n, asked;
    private Object nearest;
    private float next, water, blended;
    private boolean looking;

    /** Whether FreeTerraForged's cliffs tell of themselves here (the mixin is in): else the nearest alone counts, as ever. */
    private static final class Told {
        private static final boolean OF = find();

        private static boolean find() {
            try {
                return Cliff.class.isAssignableFrom(Class.forName("etcodehome.freeterraforged.world.worldgen.glacier.FallCarver$Cliff", false, FallCliffs.class.getClassLoader()));
            } catch (ClassNotFoundException | LinkageError e) {
                return false;
            }
        }
    }

    public static FallCliffs here() {
        return HERE.get();
    }

    /** Falls are being looked for round a new place. */
    public void begin() {
        this.n = 0;
        this.asked = 0;
        this.nearest = null;
        this.blended = Float.NaN;
        this.looking = true;
    }

    /** A fall so far off (squared), whose cliff is made next; how near (squared) another has to be to be looked at. */
    public float found(float farSq) {
        this.next = (float) Math.sqrt(farSq);
        return Told.OF ? REACH * REACH : farSq;
    }

    public void made(Cliff cliff) {
        if (this.looking && this.n < MOST) {
            this.far[this.n] = this.next;
            this.cliffs[this.n++] = cliff;
        }
    }

    /** All are found: the nearest. */
    public Object end(Object last) {
        this.looking = false;
        int best = 0;
        for (int i = 1; i < this.n; i++) {
            best = this.far[i] < this.far[best] ? i : best;
        }
        return this.nearest = this.n == 0 ? last : this.cliffs[best];
    }

    /** The height evened out along the river, before it is held down to the water's own by a place below a fall. */
    public void blended(float y) {
        this.blended = y;
    }

    /** What the land goes by with all of them, or NaN where there are not two. First asked for the water's own height, then for that evened out. */
    public float at(Object cliff, float y, float out) {
        if (this.n < 2 || cliff != this.nearest) {
            return Float.NaN;
        }
        boolean first = this.asked++ == 0;
        float even = Float.isNaN(this.blended) ? y : this.blended;
        for (int i = 0; i < this.n; i++) {
            Cliff c = this.cliffs[i];
            this.near[i] = c.addterrain$near();
            float own = first || !c.addterrain$below() ? even : even + (Math.min(even, this.water) - even) * this.near[i];
            this.value[i] = c.addterrain$alone(first ? y : own, out);
        }
        float all = mix(this.far, this.near, this.value, this.n, y);
        if (first) {
            this.water = all;
        }
        return all;
    }

    /** The heights near n falls so far off (each nothing from where near is 0), made one. */
    public static float mix(float[] far, float[] near, float[] value, int n, float none) {
        if (n == 1) {
            return value[0];
        }
        float least = Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            least = Math.min(least, far[i]);
        }
        float scale = Math.max(0.5F, 0.3F * least), all = 0.0F, sum = 0.0F;
        for (int i = 0; i < n; i++) {
            float much = near[i] * (float) Math.exp((least - far[i]) / scale);
            all += much;
            sum += much * value[i];
        }
        return all > 1.0E-6F ? sum / all : none;
    }
}
