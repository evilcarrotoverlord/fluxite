package com.fluxite.compat.jade;

import com.fluxite.energy.FeFormat;
import com.fluxite.menu.AdvancedModularMachineScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec2;
import snownee.jade.api.ui.Element;
import snownee.jade.api.ui.IDisplayHelper;

/**
 * The mod's own energy bar, drawn in Jade's tooltip.
 *
 * <p>Jade's own {@code EnergyView} always renders Jade's bar sprite - the extension-provider API
 * hard-binds the view type to {@code EnergyView}, so there is no way to swap the texture through
 * that route. This element is added through {@code ITooltip#add(IElement)} instead, and it calls
 * the very same {@code drawEnergyBar} the machine GUIs call, so the in-world readout is literally
 * the same art rather than a lookalike.
 */
public class FluxiteEnergyBarElement extends Element {

/** Matched to the machine GUIs (AdvancedModularMachineScreen.ENERGY_BAR_WIDTH) so the in-world
     *  bar is the same width and reads as the same component, not a shrunken strip. */
    private static final int BAR_WIDTH = 100;
    private static final int BAR_HEIGHT = 14;
    /** The art's top and bottom rows are fixed 3px caps; everything past that is the middle row. */
    private static final int CAP_HEIGHT = 6;
    /** Optical nudge - the value sits a pixel below true centre, which lines it up with the
     *  glyphs in the bar art rather than the font's own line box. */
    private static final int TEXT_DROP = 1;

    private final long current;
    private final long max;
    private final int colorArgb;

    public FluxiteEnergyBarElement(long current, long max, int colorArgb) {
        this.current = Math.max(0L, current);
        this.max = Math.max(1L, max);
        this.colorArgb = colorArgb;
    }

    @Override
    public Vec2 getSize() {
        return new Vec2(BAR_WIDTH, BAR_HEIGHT);
    }

    @Override
    public void render(GuiGraphics graphics, float x, float y, float alpha, float scale) {
        // Thickened through the bar art's own middle row, not by scaling the whole sprite - the
        // 3px caps and the seam stay crisp at their natural size.
        AdvancedModularMachineScreen.drawEnergyBar(graphics, Math.round(x), Math.round(y),
                BAR_WIDTH, current, max, colorArgb, BAR_HEIGHT - CAP_HEIGHT);

        // Value sits on top of the bar, centred on both axes, as Jade's own energy readout does.
        String text = text();
        var font = Minecraft.getInstance().font;
        int textX = Math.round(x) + (BAR_WIDTH - font.width(text)) / 2;
        int textY = Math.round(y) + (BAR_HEIGHT - font.lineHeight) / 2 + TEXT_DROP;
        IDisplayHelper.get().drawText(graphics, text, textX, textY, 0xFFFFFF);
    }

    @Override
    public String getMessage() {
        return text();
    }

    @Override
    public String getCachedMessage() {
        return text();
    }

    private String text() {
        return FeFormat.format(current) + " / " + FeFormat.format(max) + " FE";
    }
}