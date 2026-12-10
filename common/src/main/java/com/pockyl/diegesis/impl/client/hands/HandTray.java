package com.pockyl.diegesis.impl.client.hands;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.api.client.SceneBuffers;

/**
 * The player's inventory at a station worked at by tracked hands: every stack hangs in the air on a board of nine by four,
 * the hotbar its bottom row, before the station on the side the player stands at, square to it, at the height of their
 * chest and leaning back to be looked down on. The slot a hand is at is lit, from a little way off. To its right is one big
 * place where a thing let go or thrown is back in the inventory. A
 * grip at a stack takes one of it into the fist ({@link HandProps}); an item let go at the board is back in its stack. The
 * hand itself is empty at a station: the selected slot goes over to an empty one of the hotbar for as long as it is open.
 */
public final class HandTray {
    private static final int COLUMNS = 9;
    private static final int ROWS = Inventory.INVENTORY_SIZE / COLUMNS;
    /** From one stack to the next, in blocks. */
    private static final double STEP = 0.11;
    /** How big a stack is drawn, in blocks; a little bigger with a hand at it. */
    private static final float SIZE = 0.085F;
    private static final float SIZE_AT = 0.105F;
    /** A hand is at a stack when it is this near it along the board, and no further before the board than {@link #REACH}, in blocks. */
    private static final double AT_WITHIN = 0.08;
    private static final double REACH = 0.3;
    private static final double BEHIND = 0.1;
    /**
     * The board's middle from the station's: towards the player by the player's own distance less {@link #BEFORE_PLAYER}, but
     * never nearer the block than {@link #NEAREST} or further than {@link #FURTHEST}; and under their eyes. Blocks.
     */
    private static final double BEFORE_PLAYER = 0.35;
    private static final double NEAREST = 0.62;
    private static final double FURTHEST = 0.85;
    private static final double BELOW_EYES = 0.5;
    /**
     * Where the board hangs when before the station it would hide a part of it that is worked (a low furnace's mouth seen by a
     * player sitting at it): to the right of the block by this much, nearer the player by this share of their distance from it,
     * turned to their eyes. Blocks.
     */
    private static final double SIDE_RIGHT = 0.85;
    private static final double SIDE_NEARER = 0.6;
    /** The eyes this much higher or lower than when the board was hung (the player sat down or stood up): it is hung again. */
    private static final double RESEAT = 0.35;
    /** How far the board reaches round its stacks, for what it hides, in blocks. */
    private static final double HIDES_BEYOND = 0.04;
    /** How far the board leans back from upright, to face eyes that look down on it. */
    private static final double LEAN = Math.toRadians(35.0);
    /** The place where things go back into the inventory: half its side, and the gap between the board and it, in blocks. */
    /** A slot's plate: half its side in blocks, how far behind the stacks, and its colours plain and with a hand at it. */
    private static final float PLATE = 0.048F;
    private static final float PLATE_BEHIND = 0.03F;
    private static final int PLATE_COLOR = 0x60101010;
    private static final int PLATE_AT_COLOR = 0xB0FFFFFF;
    /** A count's pixel in the stack's own size, and how far before the stack's middle it stands (a block item is that deep). */
    private static final float COUNT_PIXEL = 0.05F;
    private static final float COUNT_BEFORE = 0.3F;

    private static ClientStation shownFor;
    /** The board at the wrist is lowered: there is none until the palm turns to the face again. */
    private static boolean lowered;
    /** The board's size: 1 hanging, smaller at the wrist. */
    private static double scale = 1.0;
    private static final double WRIST_SCALE = 0.45;
    /** The palm turned to the face this much (the cosine between its face and the way to the eyes) shows the board; below the next it goes. */
    private static final double WRIST_SHOWN = 0.6;
    private static final double WRIST_LOWERED = 0.35;
    /** How far over the hand the board's lower edge is, blocks. */
    private static final double WRIST_ABOVE = 0.04;
    private static Vec3 middle = Vec3.ZERO;
    private static Vec3 across = new Vec3(1.0, 0.0, 0.0);
    /** Up the board's rows and out of its face, towards the player. */
    private static Vec3 up = new Vec3(0.0, 1.0, 0.0);
    private static Vec3 out = new Vec3(0.0, 0.0, 1.0);
    /** The side of the station the board was hung at: the way from there to the block. */
    private static Vec3 hungFor = Vec3.ZERO;
    /** The height of the eyes when the board was hung. */
    private static double hungAtEyes;
    /** The slot a hand points at from afar to pull its stack to it ({@link HandPull}), lit as where a hand is; -1 for none. */
    static int aimed = -1;
    private static final Quaternionf FACING = new Quaternionf();
    /** The slot that was selected before the station emptied the hand; -1 when it did not. */
    private static int selectedBefore = -1;
    private static final int[] AT = {-1, -1};
    /** For how many ticks a stack has been on the cursor, which tracked hands do not have. */
    private static int cursorFullFor;

    private HandTray() {
    }

    public static boolean isShown() {
        return !isHidden();
    }

    /** Not there: no station worked at, or the board at the wrist is lowered. */
    private static boolean isHidden() {
        return shownFor == null || lowered;
    }

    /** Whether the hand is at a stack of the board: its grip is the board's then, whatever of the station is behind it. */
    public static boolean isAtStack(InteractionHand hand) {
        return AT[hand.ordinal()] >= 0;
    }

    /** End of every client tick: the board comes with the station worked at and goes with it. */
    public static void tick() {
        LocalPlayer player = Minecraft.getInstance().player;
        ClientStation station = HandsSession.station();
        if (player == null || station == null || !HandsSession.isAt(station)) {
            if (shownFor != null) {
                shownFor = null;
                giveBackSelected(player);
            }
            AT[0] = AT[1] = -1;
            return;
        }
        // Round to another side of the station it comes too, but not from under a hand that is at it.
        boolean aside = !side(player, station).equals(hungFor);
        boolean reseated = Math.abs(player.getEyeY() - hungAtEyes) > RESEAT && !HandProps.holds(InteractionHand.MAIN_HAND)
                && !HandProps.holds(InteractionHand.OFF_HAND);
        if (HandsConfig.wristBoard()) {
            shownFor = station;
            wrist(player);
        } else if (station != shownFor || scale != 1.0 || (aside || reseated) && AT[0] < 0 && AT[1] < 0) {
            shownFor = station;
            lowered = false;
            scale = 1.0;
            place(player, station);
        }
        emptyHand(player, station);
        // Never at once: a laying has the stack on the cursor for the length of its own clicks, and the server's word comes after.
        cursorFullFor = player.containerMenu.getCarried().isEmpty() ? 0 : cursorFullFor + 1;
        if (cursorFullFor >= 3) {
            HandItems.emptyCursor(station, player);
            cursorFullFor = 0;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            HandPose pose = Hands.pose(hand);
            int at = pose == null || HandProps.holds(hand) || HandsSession.isBusy(hand) ? -1 : slotAt(player, pose.position());
            if (at != AT[hand.ordinal()] && at >= 0) {
                Hands.feel(hand, HandFeel.TICK);
            }
            AT[hand.ordinal()] = at;
        }
    }

    /**
     * The board at the wrist (a client choice, {@link HandsConfig#wristBoard}): smaller, over the off hand and facing the eyes
     * while its palm is turned to the face; lowered, it goes. Kept while a hand is at one of its stacks.
     */
    private static void wrist(LocalPlayer player) {
        scale = WRIST_SCALE;
        HandPose pose = Hands.pose(InteractionHand.OFF_HAND);
        if (pose == null) {
            lowered = true;
            return;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 at = pose.position();
        // The left hand's palm faces the controller's right side.
        org.joml.Vector3f palm = new Quaternionf(pose.rotation()).transform(new org.joml.Vector3f(1.0F, 0.0F, 0.0F));
        Vec3 toEye = eye.subtract(at).normalize();
        double facing = palm.x * toEye.x + palm.y * toEye.y + palm.z * toEye.z;
        if (lowered && facing > WRIST_SHOWN) {
            lowered = false;
        } else if (!lowered && facing < WRIST_LOWERED && AT[0] < 0 && AT[1] < 0) {
            lowered = true;
        }
        if (!lowered) {
            hangFacing(at.add(0.0, ROWS * step() / 2.0 + WRIST_ABOVE, 0.0), eye);
        }
    }

    /** Hangs the board's middle at {@code at}, its face square to the eyes. */
    private static void hangFacing(Vec3 at, Vec3 eye) {
        Vec3 ahead = at.subtract(eye);
        if (ahead.lengthSqr() < 1.0e-6) {
            return;
        }
        ahead = ahead.normalize();
        Vec3 level = new Vec3(-ahead.z, 0.0, ahead.x);
        across = level.lengthSqr() < 1.0e-6 ? new Vec3(1.0, 0.0, 0.0) : level.normalize();
        out = ahead.scale(-1.0);
        up = out.cross(across);
        middle = at;
        FACING.setFromNormalized(new Matrix3f((float) across.x, (float) across.y, (float) across.z, (float) up.x, (float) up.y, (float) up.z,
                (float) out.x, (float) out.y, (float) out.z));
    }

    /** The distance between two stacks of the board as it is drawn now, blocks. */
    private static double step() {
        return STEP * scale;
    }

    /** The side of the station the player stands at, as the level way from there to the block: one of the four. */
    private static Vec3 side(LocalPlayer player, ClientStation station) {
        Vec3 block = Vec3.atCenterOf(station.pos());
        Vec3 eye = player.getEyePosition();
        double x = block.x - eye.x;
        double z = block.z - eye.z;
        return Math.abs(x) >= Math.abs(z) ? new Vec3(Math.signum(x) == 0.0 ? 1.0 : Math.signum(x), 0.0, 0.0) : new Vec3(0.0, 0.0, Math.signum(z));
    }

    /**
     * Before the station on the player's side of it, square to the block, between it and them at the height of their chest,
     * leaning back. At the block and not at the player: it is where it was when they look back, and standing right before the
     * station they have it at the chest.
     */
    private static void place(LocalPlayer player, ClientStation station) {
        Vec3 block = Vec3.atCenterOf(station.pos());
        Vec3 eye = player.getEyePosition();
        Vec3 ahead = side(player, station);
        hungFor = ahead;
        hungAtEyes = eye.y;
        double away = Math.max(NEAREST, Math.min(FURTHEST, new Vec3(block.x - eye.x, 0.0, block.z - eye.z).dot(ahead) - BEFORE_PLAYER));
        hang(new Vec3(block.x, eye.y - BELOW_EYES, block.z).subtract(ahead.scale(away)), ahead);
        if (hides(eye, station)) {
            // Before the station it would stand between the eyes and the work: it goes to the right of the block, turned to them.
            Vec3 right = new Vec3(-ahead.z, 0.0, ahead.x);
            double distance = Math.max(0.0, new Vec3(block.x - eye.x, 0.0, block.z - eye.z).dot(ahead));
            Vec3 at = new Vec3(block.x, eye.y - BELOW_EYES, block.z).add(right.scale(SIDE_RIGHT)).subtract(ahead.scale(distance * SIDE_NEARER));
            Vec3 towards = new Vec3(at.x - eye.x, 0.0, at.z - eye.z);
            hang(at, towards.lengthSqr() < 1.0e-4 ? ahead : towards.normalize());
        }
    }

    /** Hangs the board's middle at {@code at}, square to the level way {@code ahead} from the player to it, leaning back. */
    private static void hang(Vec3 at, Vec3 ahead) {
        Vec3 right = new Vec3(-ahead.z, 0.0, ahead.x);
        across = right;
        Vec3 upright = across.cross(new Vec3(0.0, 1.0, 0.0));
        up = new Vec3(0.0, Math.cos(LEAN), 0.0).subtract(upright.scale(Math.sin(LEAN)));
        out = across.cross(up);
        middle = at;
        // Items are drawn with their face along +Z: turned so that their +X runs along the board.
        FACING.setFromNormalized(new Matrix3f((float) across.x, (float) across.y, (float) across.z, (float) up.x, (float) up.y, (float) up.z,
                (float) out.x, (float) out.y, (float) out.z));
    }

    /** With a stack in the hand at a station the hand could not be closed on anything else: an empty hotbar slot is selected instead. */
    private static void emptyHand(LocalPlayer player, ClientStation station) {
        Inventory inventory = player.getInventory();
        if (inventory.getSelectedItem().isEmpty()) {
            return;
        }
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            if (inventory.getItem(slot).isEmpty() && slot != station.lockedSlot()) {
                if (selectedBefore < 0) {
                    selectedBefore = inventory.getSelectedSlot();
                }
                inventory.setSelectedSlot(slot);
                return;
            }
        }
    }

    private static void giveBackSelected(LocalPlayer player) {
        if (player != null && selectedBefore >= 0 && player.getInventory().getSelectedItem().isEmpty()) {
            player.getInventory().setSelectedSlot(selectedBefore);
        }
        selectedBefore = -1;
    }

    /** Where the stack of an inventory slot hangs, in the world. */
    static Vec3 placeOf(int slot) {
        int column = slot % COLUMNS;
        // The hotbar (slots 0 to 8) is the bottom row; the inventory's rows go up from it in their own order, top row highest.
        int row = slot < COLUMNS ? 0 : ROWS - slot / COLUMNS;
        return middle.add(across.scale((column - (COLUMNS - 1) / 2.0) * step())).add(up.scale((row - (ROWS - 1) / 2.0) * step()));
    }

    /**
     * Whether the board, hung as it is, stands between the eyes and a part of the station that is worked (a slot, a place things
     * are dropped into, a control or a thing to take), or a part of the station stands between the eyes and the board (the
     * skillet's handle reaching out over it).
     */
    private static boolean hides(Vec3 eye, ClientStation station) {
        com.pockyl.diegesis.impl.client.scene.SceneInstance scene = station.scene();
        if (scene == null) {
            return false;
        }
        for (com.pockyl.diegesis.impl.client.scene.NodeInstance node : scene.nodes()) {
            com.pockyl.diegesis.api.scene.Box box = node.collider();
            var definition = node.definition();
            if (box == null || !node.isEnabled() || node.isPointedAt() || definition.slot().isEmpty() && definition.dropZone().isEmpty()
                    && definition.control().isEmpty() && definition.grabbable().isEmpty()) {
                continue;
            }
            org.joml.Vector3f middleOf = node.matrix().transformPosition(new org.joml.Vector3f(box.from()).add(box.to()).mul(0.5F));
            if (crosses(eye, station.toWorld(middleOf.x, middleOf.y, middleOf.z))) {
                return true;
            }
        }
        return covered(eye, station, scene);
    }

    /** Whether a part of the station with a hit box is in the way from the eyes to the board's middle, corners or edges. */
    private static boolean covered(Vec3 eye, ClientStation station, com.pockyl.diegesis.impl.client.scene.SceneInstance scene) {
        double halfAcross = COLUMNS * step() / 2.0 * 0.9;
        double halfUp = ROWS * step() / 2.0 * 0.9;
        java.util.List<Vec3> points = new java.util.ArrayList<>();
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                points.add(middle.add(across.scale(x * halfAcross)).add(up.scale(y * halfUp)));
            }
        }
        for (com.pockyl.diegesis.impl.client.scene.NodeInstance node : scene.nodes()) {
            com.pockyl.diegesis.api.scene.Box box = node.collider();
            if (box == null || !node.isEnabled() || node.isPointedAt()) {
                continue;
            }
            net.minecraft.world.phys.AABB world = null;
            for (int corner = 0; corner < 8; corner++) {
                org.joml.Vector3f local = node.matrix().transformPosition(new org.joml.Vector3f((corner & 1) == 0 ? box.from().x() : box.to().x(),
                        (corner & 2) == 0 ? box.from().y() : box.to().y(), (corner & 4) == 0 ? box.from().z() : box.to().z()));
                Vec3 at = station.toWorld(local.x, local.y, local.z);
                net.minecraft.world.phys.AABB point = new net.minecraft.world.phys.AABB(at, at);
                world = world == null ? point : world.minmax(point);
            }
            for (Vec3 point : points) {
                if (world.contains(point) || world.clip(eye, point).isPresent()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether the line from {@code from} to {@code to} goes through the board between them. */
    private static boolean crosses(Vec3 from, Vec3 to) {
        Vec3 way = to.subtract(from);
        double towards = way.dot(out);
        if (Math.abs(towards) < 1.0e-6) {
            return false;
        }
        double t = middle.subtract(from).dot(out) / towards;
        if (t <= 0.0 || t >= 1.0) {
            return false;
        }
        Vec3 on = from.add(way.scale(t)).subtract(middle);
        return Math.abs(on.dot(across)) <= COLUMNS * step() / 2.0 + HIDES_BEYOND && Math.abs(on.dot(up)) <= ROWS * step() / 2.0 + HIDES_BEYOND;
    }

    /**
     * The inventory slot whose place on the board the point is at, whatever lies there (an empty one too), or -1: where a thing
     * let go at the board goes.
     */
    static int cellAt(Vec3 point) {
        if (isHidden() || point.distanceToSqr(middle) > 1.0) {
            return -1;
        }
        double before = point.subtract(middle).dot(out);
        if (before < -BEHIND || before > REACH) {
            return -1;
        }
        int best = -1;
        double bestDistance = step() * 0.75;
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            double distance = slot == shownFor.lockedSlot() ? Double.MAX_VALUE : along(slot, point);
            if (distance <= bestDistance) {
                best = slot;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** The inventory slot whose stack the point is at and that has an item left to take, or -1. */
    static int slotAt(LocalPlayer player, Vec3 point) {
        if (isHidden() || point.distanceToSqr(middle) > 1.0) {
            return -1;
        }
        double before = point.subtract(middle).dot(out);
        if (before < -BEHIND || before > REACH) {
            return -1;
        }
        int best = -1;
        double bestDistance = (AT_WITHIN * scale);
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            double distance = stack.isEmpty() || slot == shownFor.lockedSlot() ? Double.MAX_VALUE : along(slot, point);
            if (distance <= bestDistance && HandProps.out(slot) < stack.getCount()) {
                best = slot;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** How far the point is from a slot's stack along the board's face, whatever its way before it. */
    private static double along(int slot, Vec3 point) {
        Vec3 from = point.subtract(placeOf(slot));
        return Math.hypot(from.dot(across), from.dot(up));
    }

    /** Where a ray from {@code origin} along {@code direction} meets the board's face, or null when it does not come to it. */
    static Vec3 meets(Vec3 origin, Vec3 direction) {
        if (isHidden()) {
            return null;
        }
        double towards = direction.dot(out);
        if (Math.abs(towards) < 1.0e-6) {
            return null;
        }
        double t = middle.subtract(origin).dot(out) / towards;
        return t <= 0.0 ? null : origin.add(direction.scale(t));
    }

    /** Whether the point is still at the stack of the slot: a fist kept there takes more of it. */
    static boolean isNear(int slot, Vec3 point) {
        double before = point.subtract(middle).dot(out);
        return !isHidden() && before >= -BEHIND && before <= REACH && along(slot, point) <= (AT_WITHIN * scale) * 1.5;
    }

    /** Whether the point is at the board: an item let go here goes back into its stack. */
    static boolean isAt(Vec3 point) {
        if (isHidden()) {
            return false;
        }
        Vec3 from = point.subtract(middle);
        return Math.abs(from.dot(across)) < COLUMNS * step() / 2.0 + 0.05 && Math.abs(from.dot(up)) < ROWS * step() / 2.0 + 0.05
                && from.dot(out) > -0.12 && from.dot(out) < REACH;
    }

    /** Draws the stacks; the pose stack is the level's (camera at the origin). */
    public static void render(PoseStack poseStack, SceneBuffers buffers, Vec3 camera) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (shownFor != null && HandsConfig.wristBoard() && player != null) {
            // At the wrist it goes with the hand frame by frame.
            wrist(player);
        }
        if (isHidden() || player == null || minecraft.level == null) {
            return;
        }
        // Every slot has its plate, so the board is seen as one thing and its empty places too; lit where a hand is.
        VertexConsumer plates = buffers.getBuffer(RenderTypes.debugQuads());
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            Vec3 at = placeOf(slot);
            poseStack.pushPose();
            poseStack.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            poseStack.mulPose(FACING);
            plate(plates, poseStack.last().pose(), (PLATE * (float) scale), -PLATE_BEHIND, slot == AT[0] || slot == AT[1] || slot == aimed ? PLATE_AT_COLOR : PLATE_COLOR);
            poseStack.popPose();
        }
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            // A stack all of which is out in the hands or in the air is not here.
            int left = stack.getCount() - HandProps.out(slot);
            if (stack.isEmpty() || left <= 0) {
                continue;
            }
            Vec3 at = placeOf(slot);
            float size = slot == AT[0] || slot == AT[1] || slot == aimed ? (SIZE_AT * (float) scale) : (SIZE * (float) scale);
            poseStack.pushPose();
            poseStack.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            poseStack.mulPose(FACING);
            poseStack.scale(size, size, size);
            com.pockyl.diegesis.impl.client.render.SceneDraw.item(stack, ItemDisplayContext.FIXED,
                    LightCoordsUtil.getLightCoords(minecraft.level, BlockPos.containing(at)), OverlayTexture.NO_OVERLAY, poseStack, buffers,
                    minecraft.level, 0);
            if (left > 1) {
                count(poseStack, buffers, minecraft.font, Integer.toString(left));
            }
            poseStack.popPose();
        }
    }

    /** A square in the board's face, {@code half} to each side and {@code z} before it; both ways round, seen from behind as well. */
    private static void plate(VertexConsumer buffer, Matrix4f pose, float half, float z, int color) {
        for (int side = 0; side < 2; side++) {
            float x = side == 0 ? half : -half;
            buffer.addVertex(pose, -x, -half, z).setColor(color);
            buffer.addVertex(pose, x, -half, z).setColor(color);
            buffer.addVertex(pose, x, half, z).setColor(color);
            buffer.addVertex(pose, -x, half, z).setColor(color);
        }
    }

    /** How many are left of a stack, at its lower right corner as in a slot, lit whatever the light there. */
    private static void count(PoseStack poseStack, SceneBuffers buffers, Font font, String text) {
        poseStack.pushPose();
        poseStack.translate(0.55F - font.width(text) * COUNT_PIXEL, -0.5F + font.lineHeight * COUNT_PIXEL, COUNT_BEFORE);
        poseStack.scale(COUNT_PIXEL, -COUNT_PIXEL, COUNT_PIXEL);
        com.pockyl.diegesis.impl.client.book.SceneText.drawInBatch(net.minecraft.network.chat.Component.literal(text), 0.0F, 0.0F, 0xFFFFFFFF, true,
                poseStack.last().pose(), buffers, Font.DisplayMode.NORMAL, 0,
                LightCoordsUtil.FULL_BRIGHT);
        poseStack.popPose();
    }

    /** For the test driver: where a slot's stack hangs. */
    public static Vec3 cell(int slot) {
        return placeOf(slot);
    }

    /** For the test driver. */
    public static String describe() {
        return isHidden() ? "tray none" : String.format(java.util.Locale.ROOT, "tray at %.2f %.2f %.2f slot0 %s slot9 %s selectedBefore=%d",
                middle.x, middle.y, middle.z, placeOf(0), placeOf(9), selectedBefore);
    }
}
