package addterrain.stack.types;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * One terrain type of the Additional Terrain page (one of today's presets: Base, Realms, Fantasy, a real place, or a point-like one
 * such as volcanoes). Areas (whole mountain ranges, lowland regions) are won by a weighted roll among the types switched on that fit
 * their climate and ground; a type's sprinkle is the share of the small patches inside areas others won that it takes. Point-like
 * types are only sprinkled, never win an area.
 */
public final class TerrainType {
    /** FreeTerraForged's six climates as the filter stack groups them (TerrainStack.GROUPS without "all"). */
    public static final List<String> CLIMATES = List.of("cold_dry", "cold_wet", "temperate_dry", "temperate_wet", "hot_dry", "hot_wet");
    /** The kinds of ground an area can be. */
    public static final List<String> GROUNDS = List.of("mountains", "lowlands");
    public static final float MOST_RARITY = 10.0F;

    public static final Codec<TerrainType> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.STRING.fieldOf("name").forGetter(t -> t.name),
        Codec.BOOL.optionalFieldOf("on", true).forGetter(t -> t.on),
        Codec.FLOAT.optionalFieldOf("rarity", 1.0F).forGetter(t -> t.rarity),
        Codec.FLOAT.optionalFieldOf("sprinkle", 0.0F).forGetter(t -> t.sprinkle),
        Codec.STRING.listOf().optionalFieldOf("climates", CLIMATES).forGetter(t -> List.copyOf(t.climates)),
        Codec.STRING.listOf().optionalFieldOf("grounds", GROUNDS).forGetter(t -> List.copyOf(t.grounds)),
        Codec.BOOL.optionalFieldOf("point", false).forGetter(t -> t.point)
    ).apply(i, TerrainType::new));

    public final String name;
    public boolean on;
    /** Its weight in the roll for an area, 0 to MOST_RARITY (0: it never wins one). */
    public float rarity;
    /** The share (0 to 1) of the small patches inside areas another type won that take this one. */
    public float sprinkle;
    public final Set<String> climates = new LinkedHashSet<>();
    public final Set<String> grounds = new LinkedHashSet<>();
    public final boolean point;

    public TerrainType(String name, boolean on, float rarity, float sprinkle, List<String> climates, List<String> grounds, boolean point) {
        this.name = name;
        this.on = on;
        this.rarity = Math.max(0.0F, Math.min(MOST_RARITY, rarity));
        this.sprinkle = Math.max(0.0F, Math.min(1.0F, sprinkle));
        this.climates.addAll(climates);
        this.grounds.addAll(grounds);
        this.point = point;
    }

    public TerrainType copy() {
        return new TerrainType(this.name, this.on, this.rarity, this.sprinkle, List.copyOf(this.climates), List.copyOf(this.grounds), this.point);
    }

    /** Whether it may win an area of this climate (index into CLIMATES) and ground (index into GROUNDS). */
    public boolean wins(int climate, int ground) {
        return this.on && !this.point && this.rarity > 0.0F && this.fits(climate, ground);
    }

    /** Whether it may be sprinkled into an area of this climate and ground. */
    public boolean sprinkles(int climate, int ground) {
        return this.on && this.sprinkle > 0.0F && this.fits(climate, ground);
    }

    public boolean fits(int climate, int ground) {
        return climate >= 0 && climate < CLIMATES.size() && ground >= 0 && ground < GROUNDS.size()
            && this.climates.contains(CLIMATES.get(climate)) && this.grounds.contains(GROUNDS.get(ground));
    }
}
