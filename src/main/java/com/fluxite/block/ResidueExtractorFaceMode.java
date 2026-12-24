package com.fluxite.block;

/** Per-face item mode of the residue extractor. Power is accepted on every face regardless.
 *  <ul><li>OFF - no item access.</li>
 *  <li>INPUT - crystals are accepted from pipes/hoppers and pulled from an adjacent inventory
 *      into the crystal slot.</li>
 *  <li>OUTPUT - extracted materials are pushed out of the 27-slot buffer (pipes may also pull).</li></ul> */
public enum ResidueExtractorFaceMode {
    OFF,
    INPUT,
    OUTPUT;

    public ResidueExtractorFaceMode next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public ResidueExtractorFaceMode previous() {
        return values()[(ordinal() + values().length - 1) % values().length];
    }
}
