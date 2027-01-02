package addterrain.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

/** Strongholds are looked for in the background; a chunk waits only for one that may lie in it. */
class RingSearchTest {
    private static final long SEED = 4413180762110032872L;

    @Test
    void ringsAsTheGameLaysThem() {
        // the game's strongholds: distance 32, spread 3, count 128; the first ring lies 4 to 6 distances out
        RingSearch search = new RingSearch(SEED, 32, 3, 128);
        for (int i = 0; i < 3; i++) {
            double out = Math.hypot(search.x(i), search.z(i));
            assertTrue(out >= 4 * 32 - 32 * 1.25 - 1 && out <= 4 * 32 + 32 * 1.25 + 1, "ring 1 at " + out);
        }
        assertEquals(new RingSearch(SEED, 32, 3, 128).x(77), search.x(77));
    }

    @Test
    void foundWhereTheSearchFindsIt() {
        RingSearch search = new RingSearch(SEED, 32, 3, 128);
        for (int i = 0; i < 128; i++) {
            ChunkPos found = new ChunkPos(search.x(i) + 3, search.z(i) - 2);
            search.add(() -> found);
        }
        assertTrue(search.whole());
        assertTrue(search.at(search.x(5) + 3, search.z(5) - 2));
        assertFalse(search.at(search.x(5), search.z(5)));
    }

    @Test
    void aChunkFarFromEveryRingPlaceDoesNotWait() throws Exception {
        RingSearch search = new RingSearch(SEED, 32, 3, 128);
        CountDownLatch slow = new CountDownLatch(1);
        for (int i = 0; i < 128; i++) {
            search.add(() -> {
                try {
                    slow.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return new ChunkPos(0, 0);
            });
        }
        try {
            assertTimeoutPreemptively(Duration.ofSeconds(5), () -> assertFalse(search.at(0, 0)));
        } finally {
            slow.countDown();
        }
    }

    @Test
    void nothingIsLookedForWhileChunksAreMade() throws Exception {
        java.util.concurrent.atomic.AtomicLong clock = new java.util.concurrent.atomic.AtomicLong(1_000_000_000_000L);
        java.util.concurrent.atomic.AtomicInteger looked = new java.util.concurrent.atomic.AtomicInteger();
        RingSearch.Quiet quiet = new RingSearch.Quiet(clock::get);
        quiet.chunk();
        RingSearch search = new RingSearch(SEED, 32, 3, 128, quiet, 5L);
        for (int i = 0; i < 128; i++) {
            ChunkPos found = new ChunkPos(search.x(i), search.z(i));
            search.add(() -> {
                looked.incrementAndGet();
                return found;
            });
        }
        Thread.sleep(200);
        assertEquals(0, looked.get());
        assertTrue(search.at(search.x(5), search.z(5)), "the one asked for is found at once");
        assertEquals(1, looked.get());
        clock.addAndGet(59_000_000_000L);
        Thread.sleep(100);
        assertEquals(1, looked.get());
        clock.addAndGet(2_000_000_000L);
        for (int i = 0; i < 100 && looked.get() < 128; i++) {
            Thread.sleep(20);
        }
        assertEquals(128, looked.get());
    }
}
