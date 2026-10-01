package com.fluxite.block;

/** Per-face item mode of the assembler.
 *  <ul><li>OFF - nothing: the plate hides and the face rejects item insertion.</li>
 *  <li>NEUTRAL - the face accepts item input from pipes/hoppers (plate visible, base texture).</li>
 *  <li>PUSH - NEUTRAL plus: finished items in the output slot are pushed out this face.</li></ul>
 *  There is no PULL mode - external inserters push items in; the machine never pulls. */
public enum AssemblerFaceMode {
    OFF,
    NEUTRAL,
    PUSH;

    public AssemblerFaceMode next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public AssemblerFaceMode previous() {
        return values()[(ordinal() + values().length - 1) % values().length];
    }
}