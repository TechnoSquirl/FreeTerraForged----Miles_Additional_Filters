package addterrain.stack;

/** A heightmap that knows the big pass shaping its land (SeaArches_HeightmapMixin), so its open-sea skip leaves the headlands alone. */
public interface HeadlandHost {
    void addterrain$big(BigPass big);

    BigPass addterrain$big();
}
