package com.fluxite.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** Shared side-config popup: a 3x3 grid mapped onto the machine's sides, each cell tinted by the
 *  machine's own colour callback. Every occupied cell draws a small thumbnail of the block sitting
 *  on that side; hovering a cell shows the side + neighbour as a tooltip pinned to the mouse (not a
 *  fixed caption under the panel). Machines pass an {@code enabled} predicate to grey out sides they
 *  don't offer - e.g. the assembler only configures UP/DOWN/LEFT/RIGHT, never front/back. */
public final class SidePopup {

    public enum Role { BLANK, UP, DOWN, FRONT, BACK, LEFT, RIGHT }

    /** (row, col) -> role; FRONT sits under the cursor's centre. */
    public static final Role[][] CELLS = {
            {Role.BLANK, Role.UP, Role.BLANK},
            {Role.RIGHT, Role.FRONT, Role.LEFT},
            {Role.BACK, Role.DOWN, Role.BLANK}
    };

    public static final int CELL = 18;
    public static final int GAP = 2;
    public static final int PADDING = 6;
    public static final int GRID_X = (176 - (3 * CELL + 2 * GAP)) / 2;
    public static final int GRID_Y = -68;
    public static final int SIZE = 3 * CELL + 2 * GAP + PADDING * 2;

    private static final int COLOR_BLANK = 0xFF161616;

    private SidePopup() {}

    /** Popup role -> world direction, resolved against the machine's facing (batteries, which have
     *  no FACING property, always pass NORTH so FRONT = the north plate). */
    public static Direction resolve(Role role, Direction facing) {
        if (role == null || role == Role.BLANK) return null;
        return switch (role) {
            case UP -> Direction.UP;
            case DOWN -> Direction.DOWN;
            case FRONT -> facing;
            case BACK -> facing.getOpposite();
            case LEFT -> facing.getCounterClockWise();
            case RIGHT -> facing.getClockWise();
            case BLANK -> null;
        };
    }

    /** True while the cursor is inside the popup's whole footprint (grid + padding), so clicks and
     *  slot hovers underneath it are swallowed. */
    public static boolean inBounds(int leftPos, int topPos, double mouseX, double mouseY) {
        int bx = leftPos + GRID_X - PADDING;
        int by = topPos + GRID_Y - PADDING;
        return mouseX >= bx && mouseX < bx + SIZE && mouseY >= by && mouseY < by + SIZE;
    }

    /** The role under the cursor, or null (blank cells included). */
    public static Role roleAt(int leftPos, int topPos, double mouseX, double mouseY) {
        for (int row = 0; row < CELLS.length; row++) {
            for (int col = 0; col < CELLS[row].length; col++) {
                Role role = CELLS[row][col];
                if (role == Role.BLANK) continue;
                int cx = leftPos + GRID_X + col * (CELL + GAP);
                int cy = topPos + GRID_Y + row * (CELL + GAP);
                if (mouseX >= cx && mouseX < cx + CELL && mouseY >= cy && mouseY < cy + CELL) {
                    return role;
                }
            }
        }
        return null;
    }

    /** Draws the panel + grid. Disabled/blank cells render dark; enabled cells use cellColor and a
     *  thumbnail of their neighbour block. The hovered cell gets a mouse-pinned two-line tooltip
     *  ("Side - Mode" then the neighbour block name, via modeName). level/pos may be null (a battery
     *  in hand) - thumbs and neighbour names are then omitted. */
    public static void render(GuiGraphics graphics, Font font, int leftPos, int topPos,
                              Direction facing, Level level, BlockPos pos,
                              Predicate<Role> enabled, ToIntFunction<Role> cellColor,
                              Function<Role, String> modeName,
                              double mouseX, double mouseY) {
        render(graphics, font, leftPos, topPos, facing, level, pos, enabled, cellColor, modeName,
                SidePopup::roleName, mouseX, mouseY);
    }

    /** Same as above, but lets a static model label cells by absolute compass direction. */
    public static void render(GuiGraphics graphics, Font font, int leftPos, int topPos,
                              Direction facing, Level level, BlockPos pos,
                              Predicate<Role> enabled, ToIntFunction<Role> cellColor,
                              Function<Role, String> modeName, Function<Role, String> sideName,
                              double mouseX, double mouseY) {
        int bx = leftPos + GRID_X - PADDING;
        int by = topPos + GRID_Y - PADDING;
        graphics.fill(bx - 1, by - 1, bx + SIZE + 1, by + SIZE + 1, 0xFF000000);
        graphics.fill(bx, by, bx + SIZE, by + SIZE, 0xE0202020);

        for (int row = 0; row < CELLS.length; row++) {
            for (int col = 0; col < CELLS[row].length; col++) {
                Role role = CELLS[row][col];
                int cx = leftPos + GRID_X + col * (CELL + GAP);
                int cy = topPos + GRID_Y + row * (CELL + GAP);
                boolean active = role != Role.BLANK && enabled.test(role);
                graphics.fill(cx, cy, cx + CELL, cy + CELL, active ? cellColor.applyAsInt(role) : COLOR_BLANK);
                if (active) {
                    ItemStack neighbor = neighborItem(level, pos, role, facing);
                    if (!neighbor.isEmpty()) {
                        graphics.renderItem(neighbor, cx + 1, cy + 1);
                    }
                }
            }
        }

        Role hovered = roleAt(leftPos, topPos, mouseX, mouseY);
        if (hovered != null && enabled.test(hovered)) {
            String side = sideName.apply(hovered);
            String mode = modeName.apply(hovered);
            String neighbor = neighborName(level, pos, hovered, facing);
            graphics.renderTooltip(font, List.of(
                            Component.literal(side + " - " + mode).getVisualOrderText(),
                            Component.literal(neighbor).getVisualOrderText()),
                    (int) mouseX, (int) mouseY);
        }
    }

    private static String roleName(Role role) {
        return switch (role) {
            case UP -> "Up";
            case DOWN -> "Down";
            case FRONT -> "Front";
            case BACK -> "Back";
            case LEFT -> "Left";
            case RIGHT -> "Right";
            case BLANK -> "";
        };
    }

    /** Absolute compass label for a resolved world direction (static models have no front). */
    public static String directionName(Direction direction) {
        return switch (direction) {
            case UP -> "Up";
            case DOWN -> "Down";
            case NORTH -> "North";
            case SOUTH -> "South";
            case EAST -> "East";
            case WEST -> "West";
        };
    }

    private static ItemStack neighborItem(Level level, BlockPos pos, Role role, Direction facing) {
        if (level == null || pos == null) return ItemStack.EMPTY;
        Direction dir = resolve(role, facing);
        if (dir == null) return ItemStack.EMPTY;
        var item = level.getBlockState(pos.relative(dir)).getBlock().asItem();
        return item == null || item == Blocks.AIR.asItem() ? ItemStack.EMPTY : new ItemStack(item);
    }

    /** Localized name of the block one block away in the given direction, "Empty" for air, "-" in hand mode. */
    private static String neighborName(Level level, BlockPos pos, Role role, Direction facing) {
        if (level == null || pos == null) return "-";
        Direction dir = resolve(role, facing);
        if (dir == null) return "-";
        var state = level.getBlockState(pos.relative(dir));
        if (state.isAir()) return "Empty";
        return state.getBlock().getName().getString();
    }
}