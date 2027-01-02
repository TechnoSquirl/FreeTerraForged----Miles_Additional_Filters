package addterrain.stack;

import addterrain.AdditionalTerrain;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * How far a preset's filters lower (or raise) the land at large, by how high it stands: what is left of their change once single
 * bumps, cracks and gullies are smoothed away (a Gaussian of SIGMA blocks), on average over land of that height. Measured once on
 * FreeTerraForged's own land (SinkCurvesTool, a test) and shipped in sink.json, one curve per climate and type ("cold_dry/Base").
 * The big pass lays it into the land before rivers are planned; the fine pass after them keeps only what the smoothing took away.
 */
public final class Sink {
    /** Blocks between the curves' points, from the sea (0) up. */
    public static final int BIN = 8;
    public static final int POINTS = 33;
    /** The width (blocks) of the smoothing that tells the land at large from its detail, in both passes. */
    public static final float SIGMA = 10.0F;

    private static volatile Map<String, float[]> shipped;

    private Sink() {
    }

    /** The shipped curves (none if the file is missing). */
    public static Map<String, float[]> shipped() {
        Map<String, float[]> s = shipped;
        if (s == null) {
            s = new HashMap<>();
            try (InputStream in = Sink.class.getResourceAsStream("/additional_terrain/sink.json")) {
                if (in != null) {
                    JsonObject curves = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("curves");
                    for (Map.Entry<String, JsonElement> e : curves.entrySet()) {
                        JsonArray a = e.getValue().getAsJsonArray();
                        float[] c = new float[POINTS];
                        for (int i = 0; i < POINTS && i < a.size(); i++) {
                            c[i] = a.get(i).getAsFloat();
                        }
                        s.put(e.getKey(), monotone(c));
                    }
                } else {
                    AdditionalTerrain.LOG.warn("Additional Terrain: no sink.json, so the big pass lowers no land");
                }
            } catch (Exception e) {
                AdditionalTerrain.LOG.error("Additional Terrain: could not read sink.json", e);
            }
            shipped = s;
        }
        return s;
    }

    /**
     * A curve as the land can take it: never above 0 (land is lowered, never raised), nothing at the sea, and the land after it still rising with the land before it (by a quarter at
     * least), so it never folds over itself or stands up in steps.
     */
    public static float[] monotone(float[] c) {
        float[] out = c.clone();
        // the user's rule: land is never raised (no basin filled, no water taken away by it): lowering only
        for (int i = 0; i < out.length; i++) {
            out[i] = Math.min(0.0F, out[i]);
        }
        out[0] = 0.0F;
        for (int i = 1; i < out.length; i++) {
            // h + f(h) rises by at least a quarter of BIN from one point to the next
            float least = out[i - 1] - 0.75F * BIN;
            if (out[i] < least) {
                out[i] = least;
            }
            float most = out[i - 1] + 0.75F * BIN;
            if (out[i] > most) {
                out[i] = most;
            }
        }
        return out;
    }

    /** A curve at a height above the sea (blocks); 0 at or below the sea, its last slope (gently) past its last point. */
    public static float at(float[] c, float h) {
        if (c == null || !(h > 0.0F)) {
            return 0.0F;
        }
        float u = h / BIN;
        int i = (int)u;
        if (i >= POINTS - 1) {
            float slope = Math.max(-0.5F, Math.min(0.0F, (c[POINTS - 1] - c[POINTS - 2]) / BIN));
            return c[POINTS - 1] + slope * (h - (POINTS - 1) * BIN);
        }
        float f = u - i;
        return c[i] + (c[i + 1] - c[i]) * f;
    }
}
