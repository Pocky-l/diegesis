package com.pockyl.diegesis.impl.client.focus;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.client.StackSource;
import com.pockyl.diegesis.api.station.Authority;
import com.pockyl.diegesis.impl.action.StationAction.Target;
import com.pockyl.diegesis.impl.client.ClientRegistry;
import com.pockyl.diegesis.impl.client.ClientStation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The drawer's {@code hotbar} layout: the hotbar where the HUD draws it, now taking clicks, the off hand beside it at a menu
 * station, and over it rows of the other stacks the station can use. Those rows keep the order they had when the station
 * opened: a stack used up leaves an empty slot where it was, a new one comes at the end, and one empty slot is always there
 * to put something down. Over those, rows of the stacks the player has beyond the inventory, kept by other mods ({@link StackSource}):
 * the mouse wheel over them goes through the rest, and a click on one is its source's. Everything here is in GUI pixels and drawn as
 * the HUD draws the hotbar, so the swap is not seen.
 */
final class HotbarLayout {
    private static final Identifier HOTBAR = Identifier.withDefaultNamespace("hud/hotbar");
    private static final Identifier HOTBAR_SELECTION = Identifier.withDefaultNamespace("hud/hotbar_selection");
    private static final Identifier OFFHAND_LEFT = Identifier.withDefaultNamespace("hud/hotbar_offhand_left");
    private static final Identifier OFFHAND_RIGHT = Identifier.withDefaultNamespace("hud/hotbar_offhand_right");
    private static final int BAR_WIDTH = 182;
    private static final int BAR_HEIGHT = 22;
    private static final int SLOT_PITCH = 20;
    private static final int COLUMNS = 9;
    /** Between the hotbar and the first row over it. */
    private static final int ROW_GAP = 2;
    private static final int HIGHLIGHT = 0x80FFFFFF;
    /**
     * A slot over the hotbar: a square of its own, dark and see-through with a thin light rim, so that it reads on a sunny
     * table and at night, and does not pass for a second hotbar.
     */
    private static final int SLOT_FILL = 0x9C14161A;
    private static final int SLOT_RIM = 0x55FFFFFF;
    private static final int SLOT_HALF = 9;
    private static final int FIRST_MAIN = 9;

    /** The thin bar beside the rows of other mods' stacks that says where in them the wheel has gone. */
    private static final int SCROLL_TRACK = 0x40FFFFFF;
    private static final int SCROLL_THUMB = 0xB0FFFFFF;

    private static final List<Integer> UPPER = new ArrayList<>();
    private static ClientStation upperFor;
    /** Stacks kept by other mods that the station can use, in their sources' order. */
    private static final List<Extra> EXTRAS = new ArrayList<>();
    /** How many rows of them show, from the drawer; the first of them shown. */
    private static int extraRows;
    private static int extraScroll;
    /** The one under the cursor when last drawn, or -1. */
    private static int hoveredExtra = -1;
    private static boolean sourceFailed;

    /** A stack another mod keeps for the player: its source and its index there. */
    private record Extra(StackSource source, int index, ItemStack stack) {
    }

    private HotbarLayout() {
    }

    /** Which slots the rows over the hotbar show, and which stacks of other mods over them ({@code rows} rows of them); once a frame. */
    static void update(ClientStation station, Inventory inventory, int rows) {
        update(station, inventory, rows, true);
    }

    /**
     * As {@link #update(ClientStation, Inventory, int)}; {@code keepEmpty} false (the drawer's {@code empty_slot} off, nothing
     * on the cursor) shows no empty square: none to put something down, and none where a stack was used up.
     */
    static void update(ClientStation station, Inventory inventory, int rows, boolean keepEmpty) {
        Predicate<ItemStack> filter = station.inventoryFilter();
        if (upperFor != station) {
            upperFor = station;
            UPPER.clear();
            extraScroll = 0;
        }
        updateExtras(inventory, filter, rows);
        for (int slot = FIRST_MAIN; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && filter.test(stack) && !UPPER.contains(slot)) {
                UPPER.add(slot);
            }
        }
        if (!keepEmpty) {
            UPPER.removeIf(slot -> inventory.getItem(slot).isEmpty());
        } else if (UPPER.stream().noneMatch(slot -> inventory.getItem(slot).isEmpty())) {
            for (int slot = FIRST_MAIN; slot < Inventory.INVENTORY_SIZE; slot++) {
                if (inventory.getItem(slot).isEmpty() && !UPPER.contains(slot)) {
                    UPPER.add(slot);
                    break;
                }
            }
        }
    }

    private static void updateExtras(Inventory inventory, Predicate<ItemStack> filter, int rows) {
        EXTRAS.clear();
        extraRows = rows;
        if (rows <= 0) {
            return;
        }
        for (StackSource source : ClientRegistry.stackSources()) {
            try {
                List<ItemStack> stacks = source.stacks(inventory.player);
                for (int index = 0; index < stacks.size(); index++) {
                    ItemStack stack = stacks.get(index);
                    if (stack != null && !stack.isEmpty() && filter.test(stack)) {
                        EXTRAS.add(new Extra(source, index, stack));
                    }
                }
            } catch (RuntimeException failure) {
                // Another mod's source that fails takes nothing else away: its stacks are left out.
                if (!sourceFailed) {
                    sourceFailed = true;
                    DiegesisMod.LOGGER.warn("A mod's stacks beyond the inventory could not be read at a station", failure);
                }
            }
        }
        extraScroll = Math.max(0, Math.min(extraScroll, extraRowCount() - extraRows));
    }

    /** A new station starts its own order. */
    static void reset() {
        UPPER.clear();
        upperFor = null;
        EXTRAS.clear();
        extraScroll = 0;
        hoveredExtra = -1;
    }

    /** All the rows the stacks of other mods would take. */
    private static int extraRowCount() {
        return (EXTRAS.size() + COLUMNS - 1) / COLUMNS;
    }

    /** The rows of other mods' stacks on show. */
    private static int shownExtraRows() {
        return Math.min(extraRows, extraRowCount());
    }

    /** The GUI centre of the {@code n}th stack of other mods, or null when it is scrolled out of sight. */
    private static int[] extraCenter(int n) {
        int at = n - extraScroll * COLUMNS;
        if (at < 0 || at >= shownExtraRows() * COLUMNS) {
            return null;
        }
        int row = rows() + at / COLUMNS;
        return new int[] {width() / 2 - 80 + at % COLUMNS * SLOT_PITCH, height() - BAR_HEIGHT / 2 - (row + 1) * BAR_HEIGHT - 2 * ROW_GAP};
    }

    /** The stack of other mods under a GUI point, as an index into {@link #EXTRAS}, or -1. */
    private static int extraAt(double x, double y) {
        for (int n = extraScroll * COLUMNS; n < EXTRAS.size(); n++) {
            int[] at = extraCenter(n);
            if (at == null) {
                break;
            }
            if (x >= at[0] - 10 && x < at[0] + 10 && y >= at[1] - 10 && y < at[1] + 10) {
                return n;
            }
        }
        return -1;
    }

    /** The area of the rows of other mods' stacks, {left, top, right, bottom}, with the scroll bar; null when none show. */
    private static int[] extraArea() {
        int shown = shownExtraRows();
        if (shown == 0) {
            return null;
        }
        int left = width() / 2 - BAR_WIDTH / 2;
        int bottom = height() - BAR_HEIGHT - rows() * BAR_HEIGHT - 2 * ROW_GAP;
        return new int[] {left, bottom - shown * BAR_HEIGHT, left + 2 + COLUMNS * SLOT_PITCH + 4, bottom};
    }

    private static boolean overExtras(double x, double y) {
        int[] area = extraArea();
        return area != null && x >= area[0] && x < area[2] && y >= area[1] && y < area[3];
    }

    /** The stack of other mods under the cursor when last drawn; empty for none. */
    static ItemStack hoveredExtraStack() {
        return hoveredExtra >= 0 && hoveredExtra < EXTRAS.size() ? EXTRAS.get(hoveredExtra).stack() : ItemStack.EMPTY;
    }

    /** A click over the rows of other mods' stacks: the source's of the stack under it. True when over them, taken or not. */
    static boolean clickExtra(ClientStation station, double x, double y, int button, boolean shift) {
        if (!overExtras(x, y)) {
            return false;
        }
        int n = extraAt(x, y);
        if (n >= 0) {
            Extra extra = EXTRAS.get(n);
            try {
                extra.source().click(station, extra.index(), button, shift);
            } catch (RuntimeException failure) {
                DiegesisMod.LOGGER.warn("A mod's stack beyond the inventory could not be taken at a station", failure);
            }
        }
        return true;
    }

    /** The wheel over the rows of other mods' stacks goes through them a row at a time. True when over them. */
    static boolean scrollExtras(double x, double y, double amount) {
        if (!overExtras(x, y)) {
            return false;
        }
        int step = amount > 0 ? -1 : amount < 0 ? 1 : 0;
        extraScroll = Math.max(0, Math.min(extraScroll + step, extraRowCount() - extraRows));
        return true;
    }

    private static int width() {
        return Minecraft.getInstance().getWindow().getGuiScaledWidth();
    }

    private static int height() {
        return Minecraft.getInstance().getWindow().getGuiScaledHeight();
    }

    /** Whether the off hand has a place: at a menu station, while it holds something the station can use. */
    private static boolean showsOffhand(ClientStation station, Inventory inventory) {
        ItemStack stack = inventory.getItem(Inventory.SLOT_OFFHAND);
        return station.type().authority() == Authority.MENU && !stack.isEmpty() && station.inventoryFilter().test(stack);
    }

    private static boolean offhandLeft() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null || player.getMainArm() == HumanoidArm.RIGHT;
    }

    /** The GUI centre of an inventory slot, or null when it is not shown. */
    static int[] center(ClientStation station, Inventory inventory, int slot) {
        int middle = width() / 2;
        int bottom = height() - BAR_HEIGHT / 2;
        if (slot >= 0 && slot < COLUMNS) {
            return new int[] {middle - 80 + slot * SLOT_PITCH, bottom};
        }
        if (slot == Inventory.SLOT_OFFHAND) {
            return showsOffhand(station, inventory) ? new int[] {middle + (offhandLeft() ? -109 : 109), bottom} : null;
        }
        int index = UPPER.indexOf(slot);
        if (index < 0) {
            return null;
        }
        int row = index / COLUMNS;
        return new int[] {middle - 80 + index % COLUMNS * SLOT_PITCH, bottom - (row + 1) * BAR_HEIGHT - ROW_GAP};
    }

    /** The inventory slot under a GUI point, -2 over the bars between slots, -1 elsewhere. */
    static int slotAt(ClientStation station, Inventory inventory, double x, double y) {
        for (int slot : shown(station, inventory)) {
            int[] at = center(station, inventory, slot);
            if (at != null && x >= at[0] - 10 && x < at[0] + 10 && y >= at[1] - 10 && y < at[1] + 10) {
                return slot;
            }
        }
        return contains(station, inventory, x, y) ? -2 : -1;
    }

    /** Whether a GUI point lies on the bars. */
    static boolean contains(ClientStation station, Inventory inventory, double x, double y) {
        int left = width() / 2 - BAR_WIDTH / 2;
        int top = height() - BAR_HEIGHT;
        if (x >= left && x < left + BAR_WIDTH && y >= top) {
            return true;
        }
        for (int row = 0; row < rows(); row++) {
            int rowTop = top - (row + 1) * BAR_HEIGHT - ROW_GAP;
            int count = Math.min(COLUMNS, UPPER.size() - row * COLUMNS);
            if (x >= left && x < left + 2 + count * SLOT_PITCH && y >= rowTop && y < rowTop + BAR_HEIGHT) {
                return true;
            }
        }
        if (overExtras(x, y)) {
            return true;
        }
        int[] off = center(station, inventory, Inventory.SLOT_OFFHAND);
        return off != null && x >= off[0] - 12 && x < off[0] + 12 && y >= off[1] - 12 && y < off[1] + 12;
    }

    private static int rows() {
        return (UPPER.size() + COLUMNS - 1) / COLUMNS;
    }

    private static List<Integer> shown(ClientStation station, Inventory inventory) {
        List<Integer> slots = new ArrayList<>(COLUMNS + UPPER.size() + 1);
        for (int slot = 0; slot < COLUMNS; slot++) {
            slots.add(slot);
        }
        slots.addAll(UPPER);
        if (showsOffhand(station, inventory)) {
            slots.add(Inventory.SLOT_OFFHAND);
        }
        return slots;
    }

    /** Draws the bars as the HUD draws the hotbar, the rows over it in the same look, and the stacks on them. */
    static void render(GuiGraphicsExtractor graphics, Font font, ClientStation station, Inventory inventory, int hoveredSlot, int mouseX,
            int mouseY) {
        int left = width() / 2 - BAR_WIDTH / 2;
        int top = height() - BAR_HEIGHT;
        graphics.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, HOTBAR, left, top, BAR_WIDTH, BAR_HEIGHT);
        graphics.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, HOTBAR_SELECTION, left - 1 + inventory.getSelectedSlot() * SLOT_PITCH, top - 1, 24, 23);
        for (int slot : UPPER) {
            square(graphics, center(station, inventory, slot));
        }
        renderExtras(graphics, font, mouseX, mouseY);
        if (showsOffhand(station, inventory)) {
            int[] off = center(station, inventory, Inventory.SLOT_OFFHAND);
            graphics.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, offhandLeft() ? OFFHAND_LEFT : OFFHAND_RIGHT, off[0] - (offhandLeft() ? 11 : 18), top - 1, 29, 24);
        }
        for (int slot : shown(station, inventory)) {
            int[] at = center(station, inventory, slot);
            ItemStack stack = inventory.getItem(slot);
            ItemStack spread = FocusInput.get().spreadPreview(new Target.Inventory(slot));
            if (!spread.isEmpty()) {
                // What the drag in progress will leave here, as a vanilla screen shows it.
                stack = spread;
            }
            if (!stack.isEmpty()) {
                // A stack that has just landed here bounces.
                float scale = FocusInput.get().gains().slotScale(slot);
                graphics.pose().pushMatrix();
                graphics.pose().translate(at[0], at[1]);
                graphics.pose().scale(scale, scale);
                graphics.item(stack, -8, -8);
                graphics.itemDecorations(font, stack, -8, -8);
                graphics.pose().popMatrix();
            }
            if (slot == hoveredSlot || FocusInput.get().isSpreadTarget(new Target.Inventory(slot))) {
                highlight(graphics, at);
            }
        }
    }

    /** The rows of other mods' stacks, in the look of the rows under them, and the bar that says how far the wheel has gone. */
    private static void renderExtras(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
        hoveredExtra = extraAt(mouseX, mouseY);
        for (int n = extraScroll * COLUMNS; n < EXTRAS.size(); n++) {
            int[] at = extraCenter(n);
            if (at == null) {
                break;
            }
            square(graphics, at);
            ItemStack stack = EXTRAS.get(n).stack();
            graphics.item(stack, at[0] - 8, at[1] - 8);
            graphics.itemDecorations(font, stack, at[0] - 8, at[1] - 8);
            if (n == hoveredExtra) {
                highlight(graphics, at);
            }
        }
        int all = extraRowCount();
        int[] area = extraArea();
        if (area != null && all > extraRows) {
            int x = area[2] - 2;
            int height = area[3] - area[1] - 2;
            int thumb = Math.max(4, height * extraRows / all);
            int y = area[1] + 1 + (height - thumb) * extraScroll / Math.max(1, all - extraRows);
            graphics.fill(x, area[1] + 1, x + 1, area[3] - 1, SCROLL_TRACK);
            graphics.fill(x, y, x + 1, y + thumb, SCROLL_THUMB);
        }
    }

    /** A slot over the hotbar: its own dark square with a light rim. */
    private static void square(GuiGraphicsExtractor graphics, int[] at) {
        int x0 = at[0] - SLOT_HALF;
        int y0 = at[1] - SLOT_HALF;
        int x1 = at[0] + SLOT_HALF;
        int y1 = at[1] + SLOT_HALF;
        graphics.fill(x0, y0, x1, y1, SLOT_FILL);
        graphics.fill(x0, y0, x1, y0 + 1, SLOT_RIM);
        graphics.fill(x0, y1 - 1, x1, y1, SLOT_RIM);
        graphics.fill(x0, y0 + 1, x0 + 1, y1 - 1, SLOT_RIM);
        graphics.fill(x1 - 1, y0 + 1, x1, y1 - 1, SLOT_RIM);
    }

    private static void highlight(GuiGraphicsExtractor graphics, int[] at) {
        graphics.fillGradient(at[0] - 8, at[1] - 8, at[0] + 8, at[1] + 8, HIGHLIGHT, HIGHLIGHT);
    }
}
