package addterrain.stack;

/**
 * How near something stands to a place: 1 on it, falling off evenly all round to 0 at FAR blocks. What stands is looked for every 8 blocks, the
 * nearness kept for every 16 and read smoothly in between.
 */
final class Nearness {
    static final int FAR = 72;
    private static final int FINE = 8, STEP = 16, OUT = FAR / FINE;

    interface Stands {
        boolean at(int x, int z);
    }

    private final Stands stands;
    private final Store<Boolean> there = new Store<>(65536);
    private final Store<Float> kept = new Store<>(16384);

    Nearness(Stands stands) {
        this.stands = stands;
    }

    double at(double x, double z) {
        int ix = (int) Math.floor(x / STEP), iz = (int) Math.floor(z / STEP);
        double fx = x / STEP - ix, fz = z / STEP - iz;
        return (1.0 - fz) * ((1.0 - fx) * this.node(ix, iz) + fx * this.node(ix + 1, iz)) + fz * ((1.0 - fx) * this.node(ix, iz + 1) + fx * this.node(ix + 1, iz + 1));
    }

    private float node(int ix, int iz) {
        long key = Keys.of(ix, iz);
        Float k = this.kept.get(key);
        if (k == null) {
            int least = Integer.MAX_VALUE, cx = ix * STEP / FINE, cz = iz * STEP / FINE;
            for (int j = -OUT; j <= OUT; j++) {
                for (int i = -OUT; i <= OUT; i++) {
                    int d = i * i + j * j;
                    if (d < least && d <= OUT * OUT && this.there(cx + i, cz + j)) {
                        least = d;
                    }
                }
            }
            k = least == Integer.MAX_VALUE ? 0.0F : (float) Math.max(0.0, 1.0 - Math.sqrt(least) * FINE / FAR);
            this.kept.put(key, k);
        }
        return k;
    }

    private boolean there(int ix, int iz) {
        long key = Keys.of(ix, iz);
        Boolean t = this.there.get(key);
        if (t == null) {
            t = this.stands.at(ix * FINE, iz * FINE);
            this.there.put(key, t);
        }
        return t;
    }
}
