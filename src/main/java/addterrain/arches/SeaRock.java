package addterrain.arches;

/**
 * What lies on the rocks, stacks and islands we raise out of the sea. They take their biome from the coast they lie off; what that lays on
 * its own broad land (red sand, dirt, mud, moss) lay on them in spots, and the clean rock looked muddy (world 68, 97079 -2734). So they are
 * bare rock, with grass only where a level top bears it, and plain sand in the middle of a broad dry one.
 */
final class SeaRock {
    enum Cover {
        KEEP, ROCK, SAND
    }

    /** How high over the sea (blocks) the waves keep it bare, and how far its ground may fall within a few blocks to bear soil. */
    private static final int WASHED = 4, LEVEL = 2;

    private SeaRock() {
    }

    /** over: its top over the sea; drop: how far it falls within REACH blocks; grassy: grass lies on it; broad: in the middle of a broad island. */
    static Cover on(int over, int drop, boolean grassy, boolean broad) {
        if (over <= 0) {
            return Cover.KEEP;
        }
        if (over <= WASHED || drop > LEVEL) {
            return Cover.ROCK;
        }
        return grassy ? Cover.KEEP : broad ? Cover.SAND : Cover.ROCK;
    }

    /** Whether a block is of the kinds biomes lay in patches that look muddy on rock and sand. */
    static boolean muddy(String block) {
        return block.contains("mud") && !block.contains("brick") || block.equals("dirt") || block.equals("coarse_dirt") || block.equals("rooted_dirt") || block.equals("red_sand")
            || block.equals("moss_block") || block.endsWith("_soil") || block.equals("clay");
    }

    static final int REACH = 3;

    /** The most the ground falls from a place within REACH blocks. */
    static int drop(ArchFill.Ground ground, int x, int z, int top) {
        int low = top;
        for (int k = 0; k < 8; k++) {
            int dx = k < 3 ? -REACH : k > 4 ? REACH : 0, dz = k == 0 || k == 3 || k == 5 ? -REACH : k == 2 || k == 4 || k == 7 ? REACH : 0;
            low = Math.min(low, ground.top(x + dx, z + dz));
        }
        return top - low;
    }
}
