package com.fluxite.client.renderer;

import com.fluxite.block.FluxiteLampBlock;
import com.fluxite.item.FluxiteGeoBlockItem;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The ONE place that decides how a geo block looks as a held / inventory / dropped item.
 *
 * <h3>Why this exists</h3>
 * GeckoLib keeps a single {@link BakedGeoModel} per geo file, and every renderer that uses that
 * file (the in-world block entity renderer AND the item renderer) draws the very same
 * {@link GeoBone} objects. The block renderers/models mutate those bones every frame (hide an arm
 * because a neighbour is missing, spin a beam, lower a piston, aim the railgun head...), so the
 * item used to inherit whatever the last block drawn happened to leave behind. Change a lamp next
 * to you and the lamp in your hand changed too.
 *
 * <h3>What it does</h3>
 * Before an item is drawn, {@link #apply(BakedGeoModel)}:
 * <ol>
 *   <li>remembers every bone's hidden flag and position/rotation/scale,</li>
 *   <li>resets every bone to its authored (initial snapshot) transform and makes it visible,</li>
 *   <li>hides exactly the bones this pose lists.</li>
 * </ol>
 * After drawing, {@link #restore()} puts the bones back as they were, so the item can never leak
 * into the block renderers either. The result is a fully static item that does not depend on
 * world state, neighbouring blocks, block entity data or animation.
 *
 * <h3>Adding / changing an item's look</h3>
 * Edit {@link #forItem(FluxiteGeoBlockItem)} only. Nothing else in the mod decides item bone
 * visibility.
 */
public final class HeldItemPose {

    // ---- per-model bone lists ------------------------------------------------------------------

    /** Capacitor family: only the standalone piece is shown in item form. */
    private static final Set<String> CAPACITOR_NON_SINGLE = Set.of(
            "corner 1", "corner 2", "straight 1", "straight 2", "center", "face");

    /** Lamp bones whose visibility depends on layout/neighbours (see FluxiteLampBlockEntityRenderer). */
    private static final String[] LAMP_BONES = {
            "base", "1", "1config1", "1config2", "2", "2config1", "2config2",
            "north", "east", "south", "west"};

    /** Lamp bones that take the dye colour. */
    private static final Set<String> LAMP_TINTED = Set.of("base", "north", "east", "south", "west");

    // ---- pose data -----------------------------------------------------------------------------

    private final Set<String> hidden;
    private final Map<String, Float> offsetY;
    private final Set<String> tintedBones;
    private final int tintArgb;

    private HeldItemPose(Set<String> hidden, Map<String, Float> offsetY, Set<String> tintedBones, int tintArgb) {
        this.hidden = hidden;
        this.offsetY = offsetY;
        this.tintedBones = tintedBones;
        this.tintArgb = tintArgb;
    }

    /** Pose with these bones hidden and everything else visible at its authored transform. */
    private static HeldItemPose hiding(Set<String> hidden) {
        return new HeldItemPose(hidden, Map.of(), Set.of(), 0xFFFFFFFF);
    }

    private static final HeldItemPose SHOW_ALL = hiding(Set.of());

    /** Builds the static item pose for an item. Called once per item renderer. */
    public static HeldItemPose forItem(FluxiteGeoBlockItem item) {
        if (item.getBlock() instanceof FluxiteLampBlock lamp) {
            return lampPose(lamp);
        }
        return switch (item.getModelResource().getPath()) {
            case "geo/capacitor.geo.json", "geo/infused_capacitor.geo.json", "geo/synaptic_capacitor.geo.json" ->
                    hiding(CAPACITOR_NON_SINGLE);
            // Lone cable: centre piece with all six arms (reads as a cable); collision proxies never show.
            case "geo/cable.geo.json" -> hiding(Set.of("hitboxes"));
            // Straight piece, not the corner piece.
            case "geo/collector_extender.geo.json" -> hiding(Set.of("collector extender w"));
            // A fresh assembler has every side OFF, so every side plate is hidden.
            case "geo/assembler.geo.json" -> hiding(Set.of("top", "west", "east", "bottom", "south"));
            // Battery (full cage), ore assembler (beams un-spun), generator (pistons up), transformer
            // (energy core un-slid), railgun (head un-aimed), terminal, heater, solar, receiver,
            // fluxmeter, ore, infusion bridge: nothing hidden, authored transforms.
            default -> SHOW_ALL;
        };
    }

    /** Lamp: the exact look of a freshly placed lamp - its block's default CONFIG (layout 2,
     *  2config1) with no neighbours - computed with the SAME rules the block renderer uses, so
     *  the item and a newly placed block can never disagree. */
    private static HeldItemPose lampPose(FluxiteLampBlock lamp) {
        BlockState state = lamp.defaultBlockState();
        int config = state.getValue(FluxiteLampBlock.CONFIG);
        Set<String> hide = new java.util.HashSet<>();
        Map<String, Float> offsets = new HashMap<>();
        for (String bone : LAMP_BONES) {
            if (FluxiteLampBlockEntityRenderer.isHidden(bone, state, config)) {
                hide.add(bone);
            }
            float dy = FluxiteLampBlockEntityRenderer.offsetY(bone, config);
            if (dy != 0f) {
                offsets.put(bone, dy);
            }
        }
        return new HeldItemPose(Set.copyOf(hide), Map.copyOf(offsets), LAMP_TINTED,
                0xFF000000 | lamp.getDyeColor().getTextureDiffuseColor());
    }

    // ---- queries used by the renderer ----------------------------------------------------------

    public boolean isHidden(String bone) {
        return this.hidden.contains(bone);
    }

    /** Extra Y translation (block units) for a bone, 0 if none. */
    public float offsetY(String bone) {
        return this.offsetY.getOrDefault(bone, 0f);
    }

    /** ARGB colour to draw this bone with, or {@code fallback} when the pose doesn't tint it. */
    public int colorFor(String bone, int fallback) {
        return this.tintedBones.contains(bone) ? this.tintArgb : fallback;
    }

    // ---- apply / restore around a draw ---------------------------------------------------------

    // Render thread only, never re-entered, so one scratch buffer is enough.
    private BakedGeoModel appliedTo;
    private final List<GeoBone> bones = new ArrayList<>();
    private float[] saved = new float[0];
    private boolean[] savedHidden = new boolean[0];
    private boolean active;

    /** Puts every bone of {@code model} into this pose. Must be paired with {@link #restore()}. */
    public void apply(BakedGeoModel model) {
        if (this.active) {
            restore();
        }
        if (this.appliedTo != model) { // first use, or models were reloaded
            this.appliedTo = model;
            this.bones.clear();
            for (GeoBone top : model.topLevelBones()) {
                collect(top);
            }
            this.saved = new float[this.bones.size() * 9];
            this.savedHidden = new boolean[this.bones.size()];
        }
        for (int i = 0; i < this.bones.size(); i++) {
            GeoBone bone = this.bones.get(i);
            int o = i * 9;
            this.saved[o] = bone.getPosX();
            this.saved[o + 1] = bone.getPosY();
            this.saved[o + 2] = bone.getPosZ();
            this.saved[o + 3] = bone.getRotX();
            this.saved[o + 4] = bone.getRotY();
            this.saved[o + 5] = bone.getRotZ();
            this.saved[o + 6] = bone.getScaleX();
            this.saved[o + 7] = bone.getScaleY();
            this.saved[o + 8] = bone.getScaleZ();
            this.savedHidden[i] = bone.isHidden();

            var init = bone.getInitialSnapshot();
            bone.setPosX(init.getOffsetX());
            bone.setPosY(init.getOffsetY());
            bone.setPosZ(init.getOffsetZ());
            bone.setRotX(init.getRotX());
            bone.setRotY(init.getRotY());
            bone.setRotZ(init.getRotZ());
            bone.setScaleX(init.getScaleX());
            bone.setScaleY(init.getScaleY());
            bone.setScaleZ(init.getScaleZ());
            bone.setHidden(this.hidden.contains(bone.getName()));
        }
        this.active = true;
    }

    /** Gives every bone back the state it had before {@link #apply(BakedGeoModel)}. */
    public void restore() {
        if (!this.active) {
            return;
        }
        for (int i = 0; i < this.bones.size(); i++) {
            GeoBone bone = this.bones.get(i);
            int o = i * 9;
            bone.setPosX(this.saved[o]);
            bone.setPosY(this.saved[o + 1]);
            bone.setPosZ(this.saved[o + 2]);
            bone.setRotX(this.saved[o + 3]);
            bone.setRotY(this.saved[o + 4]);
            bone.setRotZ(this.saved[o + 5]);
            bone.setScaleX(this.saved[o + 6]);
            bone.setScaleY(this.saved[o + 7]);
            bone.setScaleZ(this.saved[o + 8]);
            bone.setHidden(this.savedHidden[i]);
        }
        this.active = false;
    }

    private void collect(GeoBone bone) {
        this.bones.add(bone);
        for (GeoBone child : bone.getChildBones()) {
            collect(child);
        }
    }
}
