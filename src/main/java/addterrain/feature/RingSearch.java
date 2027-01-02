package addterrain.feature;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.Util;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;

/**
 * STRONGHOLDS_IN_BACKGROUND: the search for the strongholds, which lie in rings round the middle of the world. Every time a world
 * loads the game looks at the biomes round each of the 128, and no chunk gets its structures before all are found. In FTF a biome
 * needs the land with its rivers, and so the rivers of every continent for 24 000 blocks round 0, 0 were planned first, wherever the
 * players were.
 *
 * <p>Where each is to be looked for is known at once, and it is never found further than seven chunks from there. So a chunk that is
 * not that near to one has none and need not wait, and one that is waits for that one alone. The others are found in the background once
 * no chunk has been made for a while (begun at once, they had the processor plan some thirteen continents nobody was near, for half a
 * minute after each start, just when the land round the player was wanted), or when somebody needs them all; each exactly where the
 * game finds it.
 */
public final class RingSearch {
    /** How far (chunks) from where it is looked for one may be found: 112 blocks, from the middle of a chunk. */
    private static final int NEAR = 8;
    private static final Set<RingSearch> LIVE = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final Quiet GAME = new Quiet(System::nanoTime);

    /** Whether the game has been making no chunks for a while. */
    static final class Quiet {
        private static final long LONG = 60_000_000_000L;
        private final LongSupplier clock;
        private volatile long last;

        Quiet(LongSupplier clock) {
            this.clock = clock;
            this.last = clock.getAsLong();
        }

        void chunk() {
            this.last = this.clock.getAsLong();
        }

        boolean now() {
            return this.clock.getAsLong() - this.last > LONG;
        }
    }

    /** A chunk is being made. */
    public static void chunk() {
        GAME.chunk();
    }

    private static final class One implements Runnable {
        final CompletableFuture<ChunkPos> found = new CompletableFuture<>();
        final AtomicBoolean begun = new AtomicBoolean();
        final Supplier<ChunkPos> search;

        One(Supplier<ChunkPos> search) {
            this.search = search;
        }

        @Override
        public void run() {
            if (!this.begun.compareAndSet(false, true)) {
                return;
            }
            try {
                this.found.complete(this.search.get());
            } catch (Throwable t) {
                this.found.completeExceptionally(t);
            }
        }
    }

    private final List<One> all = new ArrayList<>();
    private final int[] xs, zs;
    private final Quiet quiet;
    private final long look;
    private volatile boolean stopped;

    public RingSearch(long seed, int distance, int spread, int count) {
        this(seed, distance, spread, count, GAME, 2000L);
    }

    /** @param look how often to see whether it is quiet (ms) */
    RingSearch(long seed, int distance, int spread, int count, Quiet quiet, long look) {
        this.quiet = quiet;
        this.look = look;
        this.xs = new int[count];
        this.zs = new int[count];
        // (ChunkGeneratorStructureState.generateRingPositions, number for number)
        RandomSource random = RandomSource.create();
        random.setSeed(seed);
        double turn = random.nextDouble() * Math.PI * 2.0;
        for (int i = 0, inRing = 0, ring = 0; i < count; i++) {
            double out = (double) (4 * distance + distance * ring * 6) + (random.nextDouble() - 0.5) * ((double) distance * 2.5);
            this.xs[i] = (int) Math.round(Math.cos(turn) * out);
            this.zs[i] = (int) Math.round(Math.sin(turn) * out);
            random.fork();
            turn += Math.PI * 2.0 / (double) spread;
            if (++inRing == spread) {
                ring++;
                inRing = 0;
                spread += 2 * spread / (ring + 1);
                spread = Math.min(spread, count - i);
                turn += random.nextDouble() * Math.PI * 2.0;
            }
        }
        LIVE.add(this);
    }

    /** Where the i-th is looked for (chunk x and z). */
    int x(int i) {
        return this.xs[i];
    }

    int z(int i) {
        return this.zs[i];
    }

    /** The next one's search, in the order the game asks for them. */
    public synchronized CompletableFuture<ChunkPos> add(Supplier<ChunkPos> search) {
        One one = new One(search);
        this.all.add(one);
        if (this.whole()) {
            Thread thread = new Thread(this::whenQuiet, "additional-terrain-strongholds");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            thread.start();
        }
        return one.found;
    }

    /** The rest, one after another, each only when it is quiet. */
    private void whenQuiet() {
        for (int i = 0; i < this.xs.length; i++) {
            One one = this.get(i);
            while (!one.begun.get()) {
                if (this.stopped) {
                    return;
                }
                if (this.quiet.now()) {
                    one.run();
                } else {
                    try {
                        Thread.sleep(this.look);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        }
    }

    /** Whether a chunk has one, waiting only for those it may be. */
    public boolean at(int x, int z) {
        for (int i = 0; i < this.xs.length; i++) {
            if (Math.abs(x - this.xs[i]) <= NEAR && Math.abs(z - this.zs[i]) <= NEAR) {
                One one = this.get(i);
                // looked for right here if nobody has begun
                one.run();
                ChunkPos at = one.found.join();
                if (at.x == x && at.z == z) {
                    return true;
                }
            }
        }
        return false;
    }

    private synchronized One get(int i) {
        return this.all.get(i);
    }

    /** Whether all are being looked for: before that the list is not whole. */
    public synchronized boolean whole() {
        return this.all.size() == this.xs.length;
    }

    /** Somebody needs all of them now (an eye of ender, /locate): found with all cores, as the game does. */
    public synchronized void hurry() {
        for (One one : this.all) {
            if (!one.begun.get()) {
                Util.backgroundExecutor().execute(one);
            }
        }
    }

    /** The world is closed: what has not been begun is left. */
    public static void stop() {
        synchronized (LIVE) {
            LIVE.forEach(search -> search.stopped = true);
        }
    }
}
