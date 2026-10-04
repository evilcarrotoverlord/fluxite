package com.fluxite.menu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Shared base for every Fluxite container screen. Tooltips used to drift per screen (some
 *  called renderTooltip explicitly, some relied on vanilla, RailgunScreen only drew its custom
 *  hovers) — this base guarantees vanilla slot tooltips on top of each screen's custom ones.
 *  <p>
 *  It also owns title-bar dragging: every screen copies the same three fields and two overrides,
 *  so a screen opts in by calling {@link #beginTitleBarDrag} from its mouseClicked. Dragging stays
 *  off until that call happens, which keeps screens without a title bar unaffected. */
public abstract class FluxiteScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {

    private boolean dragging;
    private double dragOffX, dragOffY;

    protected FluxiteScreen(T menu, Inventory playerInv, Component title) {
        super(menu, playerInv, title);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderCustomTooltips(graphics, mouseX, mouseY);
        renderTooltip(graphics, mouseX, mouseY);
    }

    /** Screen-specific hover tips (popup toggles, cube cells, bars). Slot tips always drawn by render(). */
    protected void renderCustomTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    /** Starts a title-bar drag after a click landed in the title bar; the window then follows the
     *  cursor until the button is released. */
    protected void beginTitleBarDrag(double mouseX, double mouseY) {
        dragging = true;
        dragOffX = mouseX - leftPos;
        dragOffY = mouseY - topPos;
    }

    /** Ends a title-bar drag. Screens whose own mouseReleased may short-circuit before calling
     *  super must call this explicitly, or the window would keep following the cursor. */
    protected void endTitleBarDrag() {
        dragging = false;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging) {
            leftPos = Mth.clamp((int) (mx - dragOffX), 0, Math.max(0, width - imageWidth));
            topPos = Mth.clamp((int) (my - dragOffY), 0, Math.max(0, height - imageHeight));
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }
}
