package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import org.joml.Vector3f;

import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.diegesis.impl.action.StationAction;
import com.pockyl.diegesis.impl.action.StationAction.ClickKind;
import com.pockyl.diegesis.impl.action.StationAction.Target;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.focus.FocusInput;
import com.pockyl.diegesis.impl.client.focus.UiSounds;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;

/**
 * Items between a tracked hand and a station. The thing the player holds (the selected hotbar stack, which a VR mod shows
 * in the hand) is what the hand lays down or works with; a thing taken from the station comes into the hand. Each grip is
 * what the mouse does in three clicks: the stack onto the cursor, a click with it on the node, the rest back where it was.
 */
final class HandItems {
    private HandItems() {
    }

    /**
     * The held stack used on the node: offered to the station's own code first (a knife cuts, a sauce is poured), else one of
     * it laid into the node's slot or zone. False when the player holds nothing or the node takes none of it.
     */
    static boolean lay(ClientStation station, NodeInstance node, LocalPlayer player) {
        return lay(station, node, player, player.getInventory().getSelectedSlot());
    }

    /** As {@link #lay(ClientStation, NodeInstance, LocalPlayer)}, with the stack of the inventory slot {@code slot}. */
    static boolean lay(ClientStation station, NodeInstance node, LocalPlayer player, int slot) {
        return lay(station, node, player, slot, 1) > 0;
    }

    /**
     * As {@link #lay(ClientStation, NodeInstance, LocalPlayer, int)}, up to {@code count} of the stack, one after another until
     * the node takes no more. How many it took.
     */
    static int lay(ClientStation station, NodeInstance node, LocalPlayer player, int slot, int count) {
        Inventory inventory = player.getInventory();
        if (inventory.getItem(slot).isEmpty() || !player.containerMenu.getCarried().isEmpty() || slot == station.lockedSlot()
                || !station.perform(new StationAction.Click(new Target.Inventory(slot), 0, ClickKind.PICKUP))) {
            return 0;
        }
        int laid = 0;
        while (laid < count) {
            ItemStack carried = player.containerMenu.getCarried();
            if (carried.isEmpty()) {
                break;
            }
            // A tool works whole; of a stack the hand lays one thing at a time.
            int button = carried.getMaxStackSize() == 1 ? 0 : 1;
            int before = carried.getCount();
            boolean done = station.itemClick(node.id(), carried, button, false);
            if (!done) {
                Target target = FocusInput.itemTarget(station, node.definition());
                done = target != null && !(target instanceof Target.Output)
                        && station.perform(new StationAction.Click(target, button, ClickKind.PICKUP));
                if (done && laid == 0) {
                    UiSounds.putDown(node.worldPosition());
                }
            }
            if (!done) {
                break;
            }
            laid++;
            // What was used and not laid (a knife's cut) is done once: nothing left the hand to be counted on.
            ItemStack after = player.containerMenu.getCarried();
            if (!after.isEmpty() && after.getCount() >= before) {
                break;
            }
        }
        if (!player.containerMenu.getCarried().isEmpty()) {
            station.perform(new StationAction.Click(new Target.Inventory(slot), 0, ClickKind.PICKUP));
        }
        return laid;
    }

    /**
     * What lies in the node's slot or output taken into the hand: into the selected hotbar slot when that is empty, else into
     * a free one. False when there is nothing there to take, or no room for it.
     */
    static boolean take(ClientStation station, NodeInstance node, LocalPlayer player) {
        return takeInto(station, node, player) >= 0;
    }

    /** What lies in the node's slot or output, as a hand would take it; empty for none. */
    static ItemStack itemAtNode(ClientStation station, NodeInstance node) {
        Target target = FocusInput.itemTarget(station, node.definition());
        return target == null ? ItemStack.EMPTY : itemAt(station, target);
    }

    /** How many the last {@link #takeInto} took. */
    static int lastTaken;

    /** As {@link #take}: the inventory slot it went to, or -1 when nothing was taken. */
    static int takeInto(ClientStation station, NodeInstance node, LocalPlayer player) {
        if (!player.containerMenu.getCarried().isEmpty()) {
            return -1;
        }
        Target target = FocusInput.itemTarget(station, node.definition());
        Inventory inventory = player.getInventory();
        // Not into the hand: at a station it stays empty, what is taken goes to the inventory board.
        int into = target == null ? -1 : roomFor(station, inventory, itemAt(station, target));
        lastTaken = target == null ? 0 : itemAt(station, target).getCount();
        if (target == null || into < 0 || itemAt(station, target).isEmpty()
                || !station.perform(new StationAction.Click(target, 0, ClickKind.PICKUP))) {
            return -1;
        }
        UiSounds.pickUp(node.worldPosition());
        // An output is the server's to give: the click into the inventory goes after it, and lands what it gave.
        station.perform(new StationAction.Click(new Target.Inventory(into), 0, ClickKind.PICKUP));
        return into;
    }

    /**
     * What a hand reaching into a drop zone takes hold of: the node of that zone's slots that has an item and is nearest
     * to the palm (station space), or null. A pot's mouth is one big box; what floats in it is small.
     */
    static NodeInstance zoneItem(ClientStation station, NodeInstance zone, Vector3f palm) {
        String group = zone.definition().dropZone().orElse(null);
        if (group == null || station.scene() == null) {
            return null;
        }
        NodeInstance best = null;
        float bestDistance = Float.MAX_VALUE;
        Vector3f at = new Vector3f();
        for (NodeInstance node : station.scene().nodes()) {
            if (node.definition().slot().isEmpty() || !node.isEnabled()) {
                continue;
            }
            SlotRef slot = node.definition().slot().get().slot();
            if (!slot.group().equals(group) || station.state().getItem(slot).isEmpty()) {
                continue;
            }
            float distance = node.matrix().transformPosition(at.zero()).distanceSquared(palm);
            if (distance < bestDistance) {
                best = node;
                bestDistance = distance;
            }
        }
        return best;
    }

    /**
     * The inventory slot a stack coming out of the station goes to: one that has all the room for it in a stack of the same,
     * else an empty one, the selected slot last (at a station the hand stays empty). -1 for none.
     */
    static int roomFor(ClientStation station, Inventory inventory, ItemStack stack) {
        if (stack.isEmpty()) {
            return -1;
        }
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack there = inventory.getItem(slot);
            if (slot != station.lockedSlot() && ItemStack.isSameItemSameComponents(there, stack)
                    && there.getCount() + stack.getCount() <= Math.min(there.getMaxStackSize(), inventory.getMaxStackSize())) {
                return slot;
            }
        }
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            if (inventory.getItem(slot).isEmpty() && slot != inventory.getSelectedSlot() && slot != station.lockedSlot()) {
                return slot;
            }
        }
        int selected = inventory.getSelectedSlot();
        return inventory.getItem(selected).isEmpty() && selected != station.lockedSlot() ? selected : -1;
    }

    /**
     * Tracked hands have no cursor: a stack found on it (what the server gave for a bowl dipped while the bowls were on their
     * way) goes into the inventory.
     */
    static void emptyCursor(ClientStation station, LocalPlayer player) {
        ItemStack carried = player.containerMenu.getCarried();
        int into = roomFor(station, player.getInventory(), carried);
        if (into >= 0) {
            station.perform(new StationAction.Click(new Target.Inventory(into), 0, ClickKind.PICKUP));
        }
    }

    /**
     * Whether the node's slot could take one of {@code stack} as far as the client can tell: empty, or the same item with room.
     * The server still judges; this only spares clicks that would come to nothing.
     */
    static boolean mayTake(ClientStation station, NodeInstance node, ItemStack stack) {
        Target target = FocusInput.itemTarget(station, node.definition());
        if (target == null || target instanceof Target.Output) {
            return false;
        }
        ItemStack there = itemAt(station, target);
        return there.isEmpty() || ItemStack.isSameItemSameComponents(there, stack) && there.getCount() < there.getMaxStackSize();
    }

    /** As {@link #mayTake}, and the menu slot behind the node, if any, takes such a thing by its own rule. */
    static boolean wouldTake(ClientStation station, NodeInstance node, ItemStack stack) {
        if (!mayTake(station, node, stack)) {
            return false;
        }
        Target target = FocusInput.itemTarget(station, node.definition());
        return !(target instanceof Target.Station slot)
                || com.pockyl.diegesis.impl.client.menu.MenuSession.get().mayPlace(station, slot.slot(), stack);
    }

    /**
     * Moves {@code count} of what lies in the inventory slot {@code from} into the slot {@code to}, by the station's clicks: onto
     * an empty slot or the same item as far as there is room; the whole stack changes places with another item. False when
     * nothing could go there: what was taken out is in {@code from} again.
     */
    static boolean moveInInventory(ClientStation station, LocalPlayer player, int from, int to, int count) {
        Inventory inventory = player.getInventory();
        ItemStack source = inventory.getItem(from);
        ItemStack target = inventory.getItem(to);
        boolean whole = count >= source.getCount();
        boolean same = ItemStack.isSameItemSameComponents(source, target);
        if (from == to || source.isEmpty() || !player.containerMenu.getCarried().isEmpty() || from == station.lockedSlot()
                || to == station.lockedSlot() || !target.isEmpty() && !same && !whole
                || same && target.getCount() >= target.getMaxStackSize()) {
            return false;
        }
        if (!station.perform(new StationAction.Click(new Target.Inventory(from), 0, ClickKind.PICKUP))) {
            return false;
        }
        if (whole || !same && !target.isEmpty()) {
            // All of it at once: as much as there is room for, or in place of what lay there, which goes to where it came from.
            station.perform(new StationAction.Click(new Target.Inventory(to), 0, ClickKind.PICKUP));
        } else {
            for (int i = 0; i < count && !player.containerMenu.getCarried().isEmpty(); i++) {
                station.perform(new StationAction.Click(new Target.Inventory(to), 1, ClickKind.PICKUP));
            }
        }
        if (!player.containerMenu.getCarried().isEmpty()) {
            station.perform(new StationAction.Click(new Target.Inventory(from), 0, ClickKind.PICKUP));
        }
        return true;
    }

    private static ItemStack itemAt(ClientStation station, Target target) {
        if (target instanceof Target.Station slot) {
            return station.state().getItem(slot.slot());
        }
        if (target instanceof Target.Output output) {
            return station.state().getOutput(output.output());
        }
        return ItemStack.EMPTY;
    }
}
