package com.fluxite.client;

import com.fluxite.block.FluxmeterBlockEntity;
import com.fluxite.block.FluxmeterFaceMode;
import com.fluxite.energy.FeFormat;
import com.fluxite.menu.AdvancedModularMachineScreen;
import com.fluxite.menu.FluxiteScreen;
import com.fluxite.menu.FluxmeterMenu;
import com.fluxite.network.FluxmeterLimitPacket;
import com.fluxite.network.FluxmeterLabelPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Fluxmeter GUI: live throughput (1 s average), the shared side-config popup and a numeric per-tick cap with an
 *  on/off toggle. The meter has no FACING property, so the popup always resolves against NORTH -
 *  its FRONT cell is the monitor face and stays greyed out. */
public class FluxmeterScreen extends FluxiteScreen<FluxmeterMenu> {

    private static final int TOGGLE_BUTTON_X = 150;
    private static final int TOGGLE_BUTTON_Y = 46;
    private static final int TOGGLE_BUTTON_SIZE = 18;

    private static final int LABEL_LABEL_X = 8;
    private static final int LABEL_LABEL_Y = 28;
    private static final int LABEL_BOX_X = 42;
    private static final int LABEL_BOX_Y = 24;
    private static final int LABEL_BOX_WIDTH = 126;
    private static final int LABEL_BOX_HEIGHT = 16;

    private static final int LIMIT_LABEL_X = 8;
    private static final int LIMIT_LABEL_Y = 87;
    private static final int LIMIT_BOX_X = 46;
    private static final int LIMIT_BOX_Y = 82;
    private static final int LIMIT_BOX_WIDTH = 78;
    private static final int LIMIT_BOX_HEIGHT = 16;
    private static final int LIMIT_TOGGLE_X = 130;
    private static final int LIMIT_TOGGLE_Y = 82;
    private static final int LIMIT_TOGGLE_WIDTH = 38;
    private static final int LIMIT_TOGGLE_HEIGHT = 16;

    private static final int COLOR_BLANK = 0xFF161616;
    private static final int[] MODE_CELL_COLOR = {
            0xFF3A3F45, // DISABLED
            0xFF4E7C86, // INPUT (teal, matches the monitor pixel)
            0xFF9E4C4C  // OUTPUT (dark red, matches the output UV)
    };

    private boolean popupOpen = false;
    private EditBox limitBox;
    private EditBox labelBox;

    public FluxmeterScreen(FluxmeterMenu menu, Inventory playerInv, Component title) {
        super(menu, playerInv, title);
        this.imageWidth = 176;
        this.imageHeight = 204;
        this.titleLabelX = 8;
        this.titleLabelY = 9;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 104;
    }

    @Override
    protected void init() {
        super.init();
        popupOpen = false;
        limitBox = new EditBox(font, leftPos + LIMIT_BOX_X, topPos + LIMIT_BOX_Y,
                LIMIT_BOX_WIDTH, LIMIT_BOX_HEIGHT, Component.translatable("fluxite.fluxmeter.limit"));
        limitBox.setMaxLength(18);
        limitBox.setValue(Long.toString(menu.blockEntity.getLimit()));
        limitBox.setFilter(text -> text.isEmpty() || text.matches("[0-9]*"));
        addRenderableWidget(limitBox);

        labelBox = new EditBox(font, leftPos + LABEL_BOX_X, topPos + LABEL_BOX_Y,
                LABEL_BOX_WIDTH, LABEL_BOX_HEIGHT, Component.translatable("fluxite.fluxmeter.label"));
        labelBox.setMaxLength(FluxmeterBlockEntity.MAX_LABEL_LENGTH);
        labelBox.setValue(menu.blockEntity.getLabel());
        addRenderableWidget(labelBox);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (limitBox != null) {
            limitBox.setX(leftPos + LIMIT_BOX_X);
            limitBox.setY(topPos + LIMIT_BOX_Y);
            if (!limitBox.isFocused()) {
                limitBox.setValue(Long.toString(menu.blockEntity.getLimit()));
            }
        }
        if (labelBox != null) {
            labelBox.setX(leftPos + LABEL_BOX_X);
            labelBox.setY(topPos + LABEL_BOX_Y);
            if (!labelBox.isFocused()) {
                labelBox.setValue(menu.blockEntity.getLabel());
            }
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (popupOpen) {
            SidePopup.Role role = SidePopup.roleAt(leftPos, topPos, mouseX, mouseY);
            if (role != null) {
                applyRole(role, button);
                return true;
            }
            if (SidePopup.inBounds(leftPos, topPos, mouseX, mouseY)) {
                return true;
            }
        }
        if (button == 0 && AdvancedModularMachineScreen.inRect(mouseX, mouseY,
                leftPos + TOGGLE_BUTTON_X, topPos + TOGGLE_BUTTON_Y, TOGGLE_BUTTON_SIZE, TOGGLE_BUTTON_SIZE)) {
            popupOpen = !popupOpen;
            return true;
        }
        if (button == 0 && AdvancedModularMachineScreen.inRect(mouseX, mouseY,
                leftPos + LIMIT_TOGGLE_X, topPos + LIMIT_TOGGLE_Y, LIMIT_TOGGLE_WIDTH, LIMIT_TOGGLE_HEIGHT)) {
            commitLimit();
            if (minecraft != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, FluxmeterBlockEntity.BUTTON_TOGGLE_LIMIT);
            }
            return true;
        }
        // Clicking anywhere outside the box drops the typed value into the machine first.
        if (limitBox != null && limitBox.isFocused()
                && !AdvancedModularMachineScreen.inRect(mouseX, mouseY, leftPos + LIMIT_BOX_X,
                topPos + LIMIT_BOX_Y, LIMIT_BOX_WIDTH, LIMIT_BOX_HEIGHT)) {
            commitLimit();
        }
        if (labelBox != null && labelBox.isFocused()
                && !AdvancedModularMachineScreen.inRect(mouseX, mouseY, leftPos + LABEL_BOX_X,
                topPos + LABEL_BOX_Y, LABEL_BOX_WIDTH, LABEL_BOX_HEIGHT)) {
            commitLabel();
        }
        if (button == 0 && !popupOpen && AdvancedModularMachineScreen.inTitleBar(mouseX, mouseY, leftPos, topPos, imageWidth)) {
            beginTitleBarDrag(mouseX, mouseY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean enter = keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER;
        if (enter && limitBox != null && limitBox.isFocused()) {
            commitLimit();
            limitBox.setFocused(false);
            setFocused(null);
            return true;
        }
        if (enter && labelBox != null && labelBox.isFocused()) {
            commitLabel();
            labelBox.setFocused(false);
            setFocused(null);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_TAB) {
            if (limitBox != null && limitBox.isFocused()) commitLimit();
            if (labelBox != null && labelBox.isFocused()) commitLabel();
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        commitLimit();
        commitLabel();
        super.onClose();
    }

    /** Parses the box and sends the cap if it changed; an unparseable value just reverts. */
    private void commitLimit() {
        if (limitBox == null) return;
        String text = limitBox.getValue().trim();
        long value;
        try {
            value = text.isEmpty() ? menu.blockEntity.getLimit() : Long.parseLong(text);
        } catch (NumberFormatException ex) {
            limitBox.setValue(Long.toString(menu.blockEntity.getLimit()));
            return;
        }
        if (value != menu.blockEntity.getLimit()) {
            PacketDistributor.sendToServer(new FluxmeterLimitPacket(menu.pos(), value));
        }
    }

    /** Sends the caption if it changed; the block entity trims and length-caps it. */
    private void commitLabel() {
        if (labelBox == null) return;
        String text = labelBox.getValue().strip();
        if (!text.equals(menu.blockEntity.getLabel())) {
            PacketDistributor.sendToServer(new FluxmeterLabelPacket(menu.pos(), text));
        }
    }

    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        if (SidePopup.inBounds(leftPos, topPos, mouseX, mouseY)) return false;
        return super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    private void applyRole(SidePopup.Role role, int button) {
        if (minecraft == null) return;
        Direction dir = SidePopup.resolve(role, menu.blockEntity.getFront());
        if (dir == null || !menu.blockEntity.isConfigurable(dir)) return;

        int id = FluxmeterBlockEntity.BUTTON_SIDE_MODE_BASE + dir.ordinal()
                + (button == 1 ? FluxmeterBlockEntity.BUTTON_SIDE_MODE_REVERSE : 0);
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private int colorFor(SidePopup.Role role) {
        Direction dir = SidePopup.resolve(role, menu.blockEntity.getFront());
        if (dir == null) return COLOR_BLANK;
        FluxmeterFaceMode mode = menu.blockEntity.getFaceMode(dir);
        return MODE_CELL_COLOR[mode.ordinal()];
    }

    private boolean enabled(SidePopup.Role role) {
        return role != SidePopup.Role.FRONT && role != SidePopup.Role.BLANK;
    }

    private String modeName(SidePopup.Role role) {
        Direction dir = SidePopup.resolve(role, menu.blockEntity.getFront());
        if (dir == null) return "-";
        return faceName(menu.blockEntity.getFaceMode(dir));
    }

    private String sidesSummary() {
        StringBuilder sb = new StringBuilder();
        for (Direction dir : new Direction[]{Direction.UP, Direction.DOWN, Direction.NORTH,
                Direction.SOUTH, Direction.WEST, Direction.EAST}) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(shortName(dir)).append(' ').append(faceName(menu.blockEntity.getFaceMode(dir)));
        }
        return sb.toString();
    }

    private static String shortName(Direction dir) {
        return switch (dir) {
            case EAST -> "E";
            case WEST -> "W";
            case UP -> "Up";
            case DOWN -> "Down";
            case NORTH -> "N";
            case SOUTH -> "S";
        };
    }

    private static String faceName(FluxmeterFaceMode mode) {
        return switch (mode) {
            case DISABLED -> "Off";
            case INPUT -> "In";
            case OUTPUT -> "Out";
        };
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0xDDDDDD, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xDDDDDD, false);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        AdvancedModularMachineScreen.drawNineSlice(graphics, x, y, imageWidth, imageHeight);
        AdvancedModularMachineScreen.drawTitleBar(graphics, x, y, imageWidth);

        // The meter's own menu has only the player inventory; draw the backing cells so the
        // slots are visible (they were invisible but still clickable).
        for (Slot slot : menu.slots) {
            AdvancedModularMachineScreen.drawSlot(graphics, x + slot.x - 1, y + slot.y - 1);
        }

        renderThroughput(graphics, x, y);
        renderToggleButton(graphics, x, y, mouseX, mouseY);
        renderLimitToggle(graphics, x, y, mouseX, mouseY);

        graphics.drawString(font, Component.translatable("fluxite.fluxmeter.limit"), x + LIMIT_LABEL_X, y + LIMIT_LABEL_Y, 0xAAAAAA, false);
        graphics.drawString(font, Component.translatable("fluxite.fluxmeter.label"), x + LABEL_LABEL_X, y + LABEL_LABEL_Y, 0xAAAAAA, false);
    }

    private void renderThroughput(GuiGraphics graphics, int x, int y) {
        long throughput = menu.blockEntity.getThroughput();
        String[] lines = FluxmeterBlockEntity.throughputLines(throughput);
        String value = FeFormat.format(throughput) + " RF/t";
        graphics.drawString(font, Component.translatable("fluxite.fluxmeter.throughput"), x + 8, y + 46, 0xAAAAAA, false);
        graphics.drawString(font, value, x + 8, y + 57, 0x66E0FF, true);
        graphics.drawString(font, lines[0] + " " + lines[1], x + 8, y + 68, 0x888888, false);
    }

    private void renderToggleButton(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        int bx = x + TOGGLE_BUTTON_X;
        int by = y + TOGGLE_BUTTON_Y;
        AdvancedModularMachineScreen.drawButton(graphics, bx, by, TOGGLE_BUTTON_SIZE, TOGGLE_BUTTON_SIZE, popupOpen, mouseX, mouseY);
        AdvancedModularMachineScreen.drawButtonIcon(graphics, bx, by, TOGGLE_BUTTON_SIZE, popupOpen);
    }

    private void renderLimitToggle(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        int bx = x + LIMIT_TOGGLE_X;
        int by = y + LIMIT_TOGGLE_Y;
        boolean on = menu.blockEntity.isLimitEnabled();
        boolean hover = AdvancedModularMachineScreen.inRect(mouseX, mouseY, bx, by, LIMIT_TOGGLE_WIDTH, LIMIT_TOGGLE_HEIGHT);
        AdvancedModularMachineScreen.drawButton(graphics, bx, by, LIMIT_TOGGLE_WIDTH, LIMIT_TOGGLE_HEIGHT, on, mouseX, mouseY);
        String label = Component.translatable(on ? "fluxite.fluxmeter.limit.on" : "fluxite.fluxmeter.limit.off").getString();
        int labelX = bx + (LIMIT_TOGGLE_WIDTH - font.width(label)) / 2;
        int labelY = by + (LIMIT_TOGGLE_HEIGHT - 8) / 2;
        int color = on ? 0x66E0FF : hover ? 0xE0E0E0 : 0x999999;
        graphics.drawString(font, label, labelX, labelY, color, false);
    }

    private void renderPopup(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        var be = menu.blockEntity;
        SidePopup.render(graphics, font, x, y, be.getFront(), be.getLevel(), be.getBlockPos(),
                this::enabled, this::colorFor, this::modeName, mouseX, mouseY);
    }

    @Override
    protected void renderCustomTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        if (popupOpen) {
            renderPopup(graphics, leftPos, topPos, mouseX, mouseY);
        }
        if (!popupOpen && AdvancedModularMachineScreen.inRect(mouseX, mouseY,
                leftPos + TOGGLE_BUTTON_X, topPos + TOGGLE_BUTTON_Y, TOGGLE_BUTTON_SIZE, TOGGLE_BUTTON_SIZE)) {
            graphics.renderTooltip(font, Component.literal(sidesSummary()), mouseX, mouseY);
        }
        if (AdvancedModularMachineScreen.inRect(mouseX, mouseY,
                leftPos + LIMIT_TOGGLE_X, topPos + LIMIT_TOGGLE_Y, LIMIT_TOGGLE_WIDTH, LIMIT_TOGGLE_HEIGHT)) {
            graphics.renderTooltip(font, Component.translatable("fluxite.fluxmeter.limit.tooltip"), mouseX, mouseY);
        }
        if (AdvancedModularMachineScreen.inRect(mouseX, mouseY,
                leftPos + LABEL_BOX_X, topPos + LABEL_BOX_Y, LABEL_BOX_WIDTH, LABEL_BOX_HEIGHT)) {
            graphics.renderTooltip(font, Component.translatable("fluxite.fluxmeter.label.tooltip"), mouseX, mouseY);
        }
    }
}
