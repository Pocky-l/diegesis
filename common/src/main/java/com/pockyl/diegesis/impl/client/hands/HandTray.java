package com.pockyl.diegesis.impl.client.hands;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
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
import com.pockyl.diegesis.impl.client.vr.VrSupport;

/**
 * The player's inventory while a station is worked at by tracked hands: every stack lies on a board of nine by four, the
 * hotbar its row nearest the body, held before the player's body like a tray: under the eyes, ahead of them along the way
 * the body faces, tilted back so its face looks up at the eyes ({@link HandsConfig#boardLevel}, {@link HandsConfig#boardAhead},
 * {@link HandsConfig#boardTilt}). It goes with the player as they walk and turn, not as they look round: the body's heading
 * turns only when the head stays turned past a bound (soon with the hands out that way or far round, else after a while),
 * and the board comes after a step, not after a lean. While a hand is at a stack or holds a thing nothing of it moves, but a real walk away. Where it would hang before a
 * worked part of the station (a furnace on the floor), it swings round the body to the side away from the station.
 * <p>
 * The slot a hand is at is lit. A grip at a stack takes one of it into the fist ({@link HandProps}); an item let go at the
 * board is back in its stack, or in the cell it is let go at. The hand itself is empty at a station: the selected slot goes
 * over to an empty one of the hotbar for as long as it is open.
 */
public final class HandTray {
    private static final int COLUMNS = 9;
    private static final int ROWS = Inventory.INVENTORY_SIZE / COLUMNS;
    /** From one stack to the next, in blocks: the board is 0.9 across and 0.4 deep, two forearms wide. */
    private static final double STEP = 0.10;
    /** How big a stack is drawn, in blocks; a little bigger with a hand at it. */
    private static final float SIZE = 0.078F;
    private static final float SIZE_AT = 0.095F;
    /** A hand is at a stack when it is this near it along the board, and no further before the board than {@link #REACH}, in blocks. */
    private static final double AT_WITHIN = 0.08;
    private static final double REACH = 0.3;
    private static final double BEHIND = 0.1;
    /**
     * The board turns with the body, read off the head (owner in the headset, 2026-12-10: "it turns now left, now right, and
     * jumps; make it stable"). The head's level way is taken from its side-to-side axis, which neither looking down at the
     * board nor tilting the head sideways turns, and eased over {@link #LOOK_EASE} so a jittery frame is nothing. The body has
     * turned once that eased way is {@link #TURN_BEYOND} off the board for {@link #TURN_AFTER} (a glance comes back sooner),
     * or {@link #TURN_AT_ONCE} off; looking down (at the board, at a station on the floor) only past {@link #TURN_DOWN}. It
     * then follows until within {@link #TURN_DONE}, smoothly ({@link #TURN_EASE}). Never while a hand is at a stack or holds
     * a thing. Radians and seconds.
     */
    private static final double TURN_BEYOND = Math.toRadians(25.0);
    private static final double TURN_AFTER = 0.4;
    private static final double TURN_AT_ONCE = Math.toRadians(60.0);
    private static final double TURN_DOWN = Math.toRadians(75.0);
    private static final double TURN_DONE = Math.toRadians(3.0);
    private static final double LOOK_EASE = 0.15;
    private static final double TURN_EASE = 0.25;
    /**
     * The head looks down at the board when its line of sight is this far under level: sin(60 degrees). A counter's station
     * before the body is looked at from about 45, the board from 65 to 75.
     */
    private static final double LOOKS_DOWN = 0.87;
    /**
     * The floor under the body is measured every tick and taken only once it has stood still at a new height for
     * {@link #FLOOR_TICKS} (a step up a stair, not a ray that grazed a counter's edge for a tick), and the board's height
     * eases to the new one ({@link #HEIGHT_EASE}): it never jumps. Blocks and seconds.
     */
    private static final double FLOOR_SAME = 0.06;
    private static final int FLOOR_TICKS = 5;
    private static final double HEIGHT_EASE = 0.3;
    /**
     * The eyes' height over the floor, taken when the board is hung, only grows after that: by a head held level higher than
     * it, past this much (a board hung while the player leant in to a station is raised once they stand up). Blocks.
     */
    private static final double STANDS_TALLER = 0.03;
    private static final double LEVEL_LOOK = 0.35;
    /**
     * The board's base is where the body stands: the headset taken back along the look by what bending the head forward puts
     * it ahead of the body ({@link #NECK} times how far the look points down), so looking down at the board or over a station
     * does not move it, a step does. The base follows that point all the time, eased ({@link #BODY_EASE}), so the board keeps
     * its distance from the body as the player shuffles up to a station a little at a time (owner in the headset, 2026-12-10:
     * "it reacts very slowly and in big steps, now too close, now too far"; it waited for 0.35 m, 0.6 of a block at the
     * world scale, and then caught up). Still only for the headset's own wobble: it starts once the point is {@link #STEP_ASIDE}
     * away and goes on until it is within {@link #SETTLED}. While a hand is at the board or holds a thing, only after a real
     * walk ({@link #STEP_HELD}). In the player's metres (times the VR world scale). Its height goes by the floor under the
     * headset and the eyes' height over it, never by a bent head.
     */
    private static final double NECK = 0.2;
    /**
     * How far down the look points (sine) when the eyes are where {@code board_ahead} is measured from: about 45 degrees, at a
     * station or the board. Looking further down the eyes are ahead of that, looking up behind it; the distance the owner set
     * from the eyes stays as it was.
     */
    private static final double LEAN_AT = 0.7;
    private static final double STEP_ASIDE = 0.05;
    private static final double STEP_HELD = 0.45;
    private static final double SETTLED = 0.01;
    private static final double BODY_EASE = 0.1;
    /** It never stays further behind a walking player than this, blocks. */
    private static final double LAG = 0.3;
    /** How quickly the board catches up with where it is going, seconds (time to come a little over half way). */
    private static final double EASE = 0.12;
    /** How far round the body it swings away from a worked part of the station it would hang before, radians: tried in turn. */
    private static final double[] ASIDE = {Math.toRadians(50.0), Math.toRadians(75.0)};
    /**
     * How often that is asked, ticks; it swings only when asked twice running, and comes back only after twice clear (a hand
     * passing before a part changes nothing); and the margin round the board a swung board needs before it comes back, blocks.
     */
    private static final int ASIDE_EVERY = 10;
    private static final int ASIDE_ASKED = 2;
    private static final double BACK_MARGIN = 0.08;
    /** How far the board reaches round its stacks, for what it hides, in blocks. */
    private static final double HIDES_BEYOND = 0.04;
    /** A slot's plate: half its side in blocks, how far behind the stacks, and its colours plain and with a hand at it. */
    private static final float PLATE = 0.044F;
    private static final float PLATE_BEHIND = 0.03F;
    private static final int PLATE_COLOR = 0x60101010;
    private static final int PLATE_AT_COLOR = 0xB0FFFFFF;
    /** A count's pixel in the stack's own size, and how far before the stack's middle it stands (a block item is that deep). */
    private static final float COUNT_PIXEL = 0.05F;
    private static final float COUNT_BEFORE = 0.3F;

    /**
     * The handle at the board's right edge, top to bottom (owner in the headset, 2026-12-13: "the inventory is a little in the
     * way: a line on the right to take it by and move it where I want"): its middle this far right of the outer stacks' middle,
     * half its width, how near it a hand takes hold, in blocks; its colour plain and with a hand at it.
     */
    private static final double HANDLE_OUT = 0.075;
    private static final float HANDLE_HALF = 0.011F;
    private static final double HANDLE_WITHIN = 0.05;
    private static final int HANDLE_COLOR = 0xA0E8DCC0;
    private static final int HANDLE_AT_COLOR = 0xF0FFFFFF;
    /** The hand that moves the board by its handle, or null; from its palm to the board's middle as it took hold. */
    private static InteractionHand moving;
    private static Vec3 movingOffset = Vec3.ZERO;
    /** While moved: its place round the body off the heading (radians), ahead of the body (player's metres). */
    private static double movedTurn;
    private static double movedAhead;
    private static final boolean[] AT_HANDLE = new boolean[2];

    private static ClientStation shownFor;
    /** The board at the wrist is lowered: there is none until the palm turns to the face again. */
    private static boolean lowered;
    /** The board's size: 1 before the body, smaller at the wrist. */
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
    /** The slot a hand points at from afar to pull its stack to it ({@link HandPull}), lit as where a hand is; -1 for none. */
    static int aimed = -1;
    private static final Quaternionf FACING = new Quaternionf();
    /** The slot that was selected before the station emptied the hand; -1 when it did not. */
    private static int selectedBefore = -1;
    private static final int[] AT = {-1, -1};
    /** For how many ticks a stack has been on the cursor, which tracked hands do not have. */
    private static int cursorFullFor;

    /** Whether the body board has its place yet (none from the moment no station is open). */
    private static boolean placed;
    /** The body's heading in the room (the player's own turns, not the world's): as drawn, and where it is going. Radians, Minecraft's yaw. */
    private static double heading;
    private static double headingWanted;
    /** The heading in the world as the board was last hung by it: what a board that stays put keeps. */
    private static double worldHeading;
    /** Whether the heading is following the head now, and for how long (seconds) the head has been turned past the bound. */
    private static boolean turning;
    private static double offFor;
    /** The head's level way in the room, eased ({@link #LOOK_EASE}). Radians, Minecraft's yaw. */
    private static double look;
    /** Where the body stands, along the floor, and whether it is coming after the eyes; the floor's height under it, as taken. */
    private static Vec3 base = Vec3.ZERO;
    private static boolean stepping;
    private static double feet;
    /** A new floor height seen under the body and for how many ticks running; the board's middle height as drawn. */
    private static double floorSeen;
    private static int floorSeenFor;
    private static double height;
    /**
     * How high the eyes stand over the floor as the board was hung (not as a head bends: that would take it along), and the VR
     * world scale (how many times bigger than the world the player is).
     */
    private static double standing = 1.62;
    private static double worldScale = 1.0;
    /** The heights it was hung by go into the log at its next drawing. */
    private static boolean reportPending;
    /** How far round the body the board is swung away from the station, as drawn and where it is going; radians. */
    private static double swing;
    private static double swingWanted;
    private static int asideIn;
    /** How many askings running found the board in the way, and found it clear. */
    private static int hidingFor;
    private static int clearFor;
    private static long lastFrame;

    private HandTray() {
    }

    public static boolean isShown() {
        return !isHidden();
    }

    /** Whether the body board, hung once, stays there ({@code board_follow=false}) until the player has gone out of its reach. */
    private static boolean staysPut() {
        return !HandsConfig.boardFollows();
    }

    /**
     * Whether the board is at the wrist, as the player chose. Not while a hand holds a station of its own: only one hand is free
     * then, and it could take nothing off itself.
     */
    private static boolean onWrist() {
        return HandsConfig.wristBoard() && HandsSession.heldStation() == null;
    }

    /** Not there: no station worked at, the board at the wrist is lowered, or the station has no use for it. */
    private static boolean isHidden() {
        return shownFor == null || lowered || takesNothing(shownFor);
    }

    /**
     * A held station without a slot or an output, such as a book: nothing on the board could go to it, and it would hang under the
     * pages. The mouse is shown no inventory there either, unless the scene lays one out itself.
     */
    private static boolean takesNothing(ClientStation station) {
        return station == HandsSession.heldStation() && !station.type().schema().hasItems() && (station.scene() == null
                || station.scene().inventoryLayout() == null && station.scene().definition().inventoryDrawer().isEmpty());
    }

    /** Whether the hand is at a stack of the board: its grip is the board's then, whatever of the station is behind it. */
    public static boolean isAtStack(InteractionHand hand) {
        return AT[hand.ordinal()] >= 0;
    }

    /** End of every client tick: the board comes with the stations open and goes with the last of them. */
    public static void tick() {
        LocalPlayer player = Minecraft.getInstance().player;
        ClientStation station = HandsSession.station();
        // Shown while a station is worked at, also while its menu or the server's word is on its way (the menu going over
        // from one station to the one beside): hidden and hung anew at each such change, it jumped. Not while a screen of the
        // game is open over the world: that screen has the inventory then; the board keeps its place for when it is closed.
        boolean paused = Hands.isPaused();
        if (player == null || station == null || paused) {
            if (shownFor != null) {
                shownFor = null;
                giveBackSelected(player);
            }
            if (!paused) {
                placed = false;
            }
            AT[0] = AT[1] = -1;
            AT_HANDLE[0] = AT_HANDLE[1] = false;
            moving = null;
            cursorFullFor = 0;
            return;
        }
        shownFor = station;
        if (onWrist()) {
            placed = false;
            wrist(player);
        } else {
            if (scale != 1.0) {
                scale = 1.0;
                lowered = false;
            }
            if (!placed) {
                follow(player, 1.0F);
            }
            if (!staysPut()) {
                measure(player);
            }
            if (!HandsConfig.boardAside() || staysPut()) {
                // Off by default (owner in the headset, 2026-12-10): at the navel the board lies on the way from the eyes to
                // nearly anything on a station, so it stood sideways whenever the player looked at what to take.
                swingWanted = 0.0;
            } else if (--asideIn <= 0) {
                asideIn = ASIDE_EVERY;
                swingAside(player, station);
            }
        }
        emptyHand(player, station);
        // Never at once: a laying has the stack on the cursor for the length of its own clicks, and the server's word comes after.
        cursorFullFor = player.containerMenu.getCarried().isEmpty() || !HandsSession.isAt(station) ? 0 : cursorFullFor + 1;
        if (cursorFullFor >= 3) {
            HandItems.emptyCursor(station, player);
            cursorFullFor = 0;
        }
        if (moving != null && (Hands.pose(moving) == null || !Hands.isClosed(moving))) {
            // Let go: it stays there, kept for the next stations and the next game.
            Hands.feel(moving, HandFeel.THUD, 0.5F);
            moving = null;
            HandsConfig.saveBoard((height - feet) / standing, movedAhead, Math.toDegrees(movedTurn));
        }
        for (InteractionHand hand : InteractionHand.values()) {
            HandPose pose = Hands.pose(hand);
            boolean handle = pose != null && moving == null && !HandProps.holds(hand) && !HandsSession.isBusy(hand)
                    && atHandle(pose.position());
            if (handle && !AT_HANDLE[hand.ordinal()]) {
                Hands.feel(hand, HandFeel.TICK);
            }
            AT_HANDLE[hand.ordinal()] = handle;
            int at = pose == null || handle || HandProps.holds(hand) || HandsSession.isBusy(hand) ? -1 : slotAt(player, pose.position());
            if (at != AT[hand.ordinal()] && at >= 0) {
                Hands.feel(hand, HandFeel.TICK);
            }
            AT[hand.ordinal()] = at;
        }
    }

    /** The headset, or without one the player's own eyes and look (the stand-in hands of the tests). */
    private static VrSupport.Head head(LocalPlayer player, float partialTick) {
        VrSupport.Head head = VrSupport.head();
        return head != null ? head : new VrSupport.Head(player.getEyePosition(partialTick), player.getViewVector(partialTick),
                player.getUpVector(partialTick), 0.0);
    }

    /**
     * The level way the head faces, as a yaw: square to its side-to-side axis (the line through the ears), which stays level
     * as the head looks down or up and turns only a little as it tilts sideways. The old reading (the look, or the top of the
     * head once the look pointed down) flipped from one to the other at a level look and swung with every tilt.
     */
    private static double yawOf(VrSupport.Head head) {
        Vec3 right = head.forward().cross(head.up());
        double x = right.z;
        double z = -right.x;
        if (x * x + z * z < 1.0e-6) {
            return Math.atan2(-head.forward().x, head.forward().z);
        }
        return Math.atan2(-x, z);
    }

    private static double wrap(double angle) {
        return Math.atan2(Math.sin(angle), Math.cos(angle));
    }

    /** Whether a hand is at a stack or holds a thing: then the board keeps still under it. */
    private static boolean isHeld() {
        return moving != null || AT[0] >= 0 || AT[1] >= 0 || HandProps.holds(InteractionHand.MAIN_HAND) || HandProps.holds(InteractionHand.OFF_HAND);
    }

    /**
     * Every drawn frame (and once when hung): the heading and the base come after the head as the body would, eased by the time
     * since the frame before, and the board is hung from them. Only here, from the pose the frame is drawn with: moved from the
     * tick too, by another pose, it went to and fro.
     */
    private static void follow(LocalPlayer player, float partialTick) {
        VrSupport.Head head = head(player, partialTick);
        worldScale = VrSupport.worldScale();
        double now = yawOf(head) - head.turn();
        long time = System.nanoTime();
        if (placed && staysPut()) {
            Vec3 body = body(head);
            if (moving != null || !HandBoard.isOutOfReach(Math.hypot(body.x - base.x, body.z - base.z), worldScale)) {
                stay(head, time);
                return;
            }
            // Walked away from: it is hung anew before the player.
            placed = false;
        }
        if (!placed) {
            placed = true;
            heading = headingWanted = look = now;
            base = body(head);
            // Under where the body stands, not under a head leant over the station: that would be its top.
            feet = floorSeen = floorUnder(player, base);
            floorSeenFor = 0;
            stepping = turning = false;
            offFor = 0.0;
            standing = Math.max(0.5 * worldScale, head.position().y - feet);
            height = heightWanted();
            swing = swingWanted = 0.0;
            asideIn = 0;
            hidingFor = clearFor = 0;
            lastFrame = time;
            hangAtBody(head);
            reportPending = true;
            return;
        }
        double seconds = Math.min(0.1, (time - lastFrame) / 1.0e9);
        lastFrame = time;
        if (seconds <= 0.0) {
            // No time since the last call: hung as it is.
            hangAtBody(head);
            return;
        }
        look += wrap(now - look) * (1.0 - Math.exp(-seconds / LOOK_EASE));
        double share = 1.0 - Math.exp(-seconds / EASE);
        boolean held = isHeld();

        double off = wrap(look - heading);
        if (held) {
            // A hand at a stack or holding a thing: it stays where it is.
            turning = false;
            headingWanted = heading;
            offFor = 0.0;
        } else if (turning) {
            headingWanted = look;
            turning = Math.abs(off) > TURN_DONE;
        } else {
            boolean down = head.forward().y < -LOOKS_DOWN;
            // A board put aside by its handle is looked at by turning the head to it: that is no turn of the body.
            double aside = HandsConfig.boardTurn();
            boolean atBoard = Math.abs(aside) > TURN_BEYOND && Math.abs(wrap(off - aside)) < TURN_BEYOND;
            offFor = !atBoard && Math.abs(off) > (down ? TURN_DOWN : TURN_BEYOND) ? offFor + seconds : 0.0;
            if (offFor >= TURN_AFTER || !down && !atBoard && Math.abs(off) > TURN_AT_ONCE) {
                // The body turned: the board comes before it again, no longer swung aside for the station it faced.
                turning = true;
                offFor = 0.0;
                headingWanted = look;
                swingWanted = 0.0;
                hidingFor = clearFor = 0;
            }
        }
        heading += wrap(headingWanted - heading) * (1.0 - Math.exp(-seconds / TURN_EASE));

        Vec3 body = body(head);
        double along = Math.hypot(body.x - base.x, body.z - base.z);
        if (!stepping && along > (held ? STEP_HELD : STEP_ASIDE) * worldScale) {
            stepping = true;
        }
        if (stepping) {
            double follows = 1.0 - Math.exp(-seconds / BODY_EASE);
            base = new Vec3(base.x + (body.x - base.x) * follows, base.y, base.z + (body.z - base.z) * follows);
            Vec3 behind = new Vec3(base.x - body.x, 0.0, base.z - body.z);
            if (behind.length() > LAG * worldScale) {
                behind = behind.normalize().scale(LAG * worldScale);
                base = new Vec3(body.x + behind.x, base.y, body.z + behind.z);
            }
            stepping = behind.length() > SETTLED * worldScale && !(held && along < STEP_HELD * worldScale);
        }
        swing += (swingWanted - swing) * share;
        if (moving != null) {
            moveByHandle(head);
            return;
        }
        height += (heightWanted() - height) * (1.0 - Math.exp(-seconds / HEIGHT_EASE));
        hangAtBody(head);
    }

    /**
     * The board keeps its place in the world: the heading is the room's, so what the room turns by (a turn by the stick) is taken
     * off it. Only its handle moves it.
     */
    private static void stay(VrSupport.Head head, long time) {
        heading = headingWanted = look = HandBoard.headingKept(worldHeading, head.turn());
        stepping = turning = false;
        offFor = 0.0;
        swing = swingWanted = 0.0;
        lastFrame = time;
        if (moving != null) {
            moveByHandle(head);
        } else {
            hangAtBody(head);
        }
    }

    /**
     * Where the body stands under the head, as {@code board_ahead} counts it: the headset taken back along its level look by
     * what a head bent forward puts it ahead ({@link #NECK} times how far the look points down past {@link #LEAN_AT}).
     */
    private static Vec3 body(VrSupport.Head head) {
        Vec3 eye = head.position();
        double yaw = yawOf(head);
        double lean = NECK * worldScale * (Math.max(0.0, -head.forward().y) - LEAN_AT);
        return new Vec3(eye.x + Math.sin(yaw) * lean, eye.y, eye.z - Math.cos(yaw) * lean);
    }

    /** Where the board's middle is going: its share of the eyes' height over the floor under the body. */
    private static double heightWanted() {
        return feet + standing * HandsConfig.boardLevel();
    }

    /**
     * Every tick: the floor under the body, taken once it has stood still at a new height for a few ticks, as the lower of the
     * floors under the base and under the eyes (a head leant over a counter has the counter's top under it); and the eyes'
     * height over it, raised by a head held level higher than it was.
     */
    private static void measure(LocalPlayer player) {
        VrSupport.Head head = head(player, 1.0F);
        Vec3 eye = head.position();
        double floor = Math.min(floorUnder(player, new Vec3(base.x, eye.y, base.z)), floorUnder(player, eye));
        if (Math.abs(floor - floorSeen) > FLOOR_SAME) {
            floorSeen = floor;
            floorSeenFor = 0;
        } else if (++floorSeenFor >= FLOOR_TICKS && Math.abs(floorSeen - feet) > FLOOR_SAME) {
            feet = floorSeen;
        }
        double over = eye.y - feet;
        if (Math.abs(head.forward().y) < LEVEL_LOOK && over > standing + STANDS_TALLER * worldScale && over < 2.4 * worldScale) {
            standing = over;
        }
    }

    /**
     * The floor under the headset: in VR the player's own position is at the headset's height, not at the feet. Without
     * anything under it within reach, the eyes' usual height under them.
     */
    private static double floorUnder(LocalPlayer player, Vec3 eye) {
        double far = 3.0 * worldScale;
        net.minecraft.world.phys.BlockHitResult hit = player.level().clip(new net.minecraft.world.level.ClipContext(eye,
                eye.subtract(0.0, far, 0.0), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK ? hit.getLocation().y : eye.y - 1.62 * worldScale;
    }

    /** Hangs the board before the body as the heading, base, height and swing are now, round the body where it was put. */
    private static void hangAtBody(VrSupport.Head head) {
        worldHeading = heading + head.turn();
        set(bodyBoard(base, heading + head.turn() + swing + HandsConfig.boardTurn(), HandsConfig.boardAhead()));
    }

    /**
     * The board follows the hand that holds its handle, still facing the body: its middle where the palm keeps it, its place
     * round the body, ahead of it and over the floor taken from there (within what the file allows).
     */
    private static void moveByHandle(VrSupport.Head head) {
        HandPose pose = Hands.pose(moving);
        if (pose == null) {
            return;
        }
        Vec3 wanted = pose.position().add(movingOffset);
        double dx = wanted.x - base.x;
        double dz = wanted.z - base.z;
        double straight = heading + head.turn() + swing;
        movedTurn = Math.max(-Math.toRadians(150.0), Math.min(Math.toRadians(150.0), wrap(Math.atan2(-dx, dz) - straight)));
        movedAhead = Math.max(0.2, Math.min(0.7, Math.hypot(dx, dz) / worldScale));
        height = Math.max(feet + standing * 0.3, Math.min(feet + standing * 0.9, wanted.y));
        set(bodyBoard(base, straight + movedTurn, movedAhead));
    }

    /** Whether the hand is at the board's handle: a grip there moves the board. */
    public static boolean isAtHandle(InteractionHand hand) {
        HandPose pose = Hands.pose(hand);
        return moving == null && pose != null && !HandProps.holds(hand) && atHandle(pose.position());
    }

    /** A grip at the handle takes the board, to move it; false when the hand is not at it. */
    static boolean grabHandle(InteractionHand hand, HandPose pose) {
        if (!isAtHandle(hand)) {
            return false;
        }
        moving = hand;
        movingOffset = middle.subtract(pose.position());
        movedTurn = HandsConfig.boardTurn();
        movedAhead = HandsConfig.boardAhead();
        return true;
    }

    private static boolean atHandle(Vec3 point) {
        if (isHidden() || onWrist() || !placed) {
            return false;
        }
        Vec3 from = point.subtract(middle);
        double before = from.dot(out);
        return Math.abs(from.dot(across) - handleAcross()) < HANDLE_WITHIN && Math.abs(from.dot(up)) < ROWS * step() / 2.0 + 0.03
                && before > -BEHIND && before < REACH;
    }

    /** How far right of the board's middle its handle runs, blocks. */
    private static double handleAcross() {
        return COLUMNS * step() / 2.0 + HANDLE_OUT * scale;
    }

    /** The board's middle, across, up and out before the body with its base at {@code from}, facing the world yaw {@code yaw}. */
    private static Vec3[] bodyBoard(Vec3 from, double yaw, double aheadMetres) {
        Vec3 ahead = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3 at = new Vec3(from.x, height, from.z).add(ahead.scale(aheadMetres * worldScale));
        double tilt = HandsConfig.boardTilt();
        Vec3 right = new Vec3(-ahead.z, 0.0, ahead.x);
        // Leaning back: its upper rows further from the body and higher, its face up to the eyes.
        Vec3 rows = new Vec3(0.0, Math.cos(tilt), 0.0).add(ahead.scale(Math.sin(tilt)));
        return new Vec3[] {at, right, rows, right.cross(rows)};
    }

    private static void set(Vec3[] board) {
        middle = board[0];
        across = board[1];
        up = board[2];
        out = board[3];
        // Items are drawn with their face along +Z: turned so that their +X runs along the board.
        FACING.setFromNormalized(new Matrix3f((float) across.x, (float) across.y, (float) across.z, (float) up.x, (float) up.y, (float) up.z,
                (float) out.x, (float) out.y, (float) out.z));
    }

    /**
     * Every {@link #ASIDE_EVERY} ticks while the board keeps still: before a worked part of the station it swings round the body
     * away from the station, as little as clears it; it comes back before the body once that would hide nothing with a margin.
     * Both only when asked twice running, and once swung it keeps its side: it never flips from one side to the other.
     */
    private static void swingAside(LocalPlayer player, ClientStation station) {
        if (!placed || turning || stepping || isHeld() || !HandsSession.isAt(station)) {
            return;
        }
        VrSupport.Head head = head(player, 1.0F);
        Vec3 eye = head.position();
        double yaw = headingWanted + head.turn() + HandsConfig.boardTurn();
        if (!hides(eye, station, bodyBoard(base, yaw, HandsConfig.boardAhead()), swingWanted == 0.0 ? 0.0 : BACK_MARGIN)) {
            hidingFor = 0;
            if (++clearFor >= ASIDE_ASKED) {
                swingWanted = 0.0;
            }
            return;
        }
        clearFor = 0;
        if (swingWanted != 0.0) {
            // Swung already: further on the same side only if it still hides something there.
            if (hides(eye, station, bodyBoard(base, yaw + swingWanted, HandsConfig.boardAhead()), 0.0) && Math.abs(swingWanted) < ASIDE[ASIDE.length - 1]) {
                swingWanted = Math.signum(swingWanted) * ASIDE[ASIDE.length - 1];
            }
            return;
        }
        if (++hidingFor < ASIDE_ASKED) {
            return;
        }
        hidingFor = 0;
        // Away from the station first: a station on the right sends it to the left.
        Vec3 block = station.isHeld() ? HandsSession.centre(station) : Vec3.atCenterOf(station.pos());
        double right = (block.x - eye.x) * Math.cos(yaw) * -1.0 + (block.z - eye.z) * -Math.sin(yaw);
        double away = right > 0.0 ? -1.0 : 1.0;
        for (double side : new double[] {away, -away}) {
            for (double angle : ASIDE) {
                if (!hides(eye, station, bodyBoard(base, yaw + side * angle, HandsConfig.boardAhead()), 0.0)) {
                    swingWanted = side * angle;
                    return;
                }
            }
        }
        swingWanted = away * ASIDE[ASIDE.length - 1];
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
        Vec3 right = level.lengthSqr() < 1.0e-6 ? new Vec3(1.0, 0.0, 0.0) : level.normalize();
        Vec3 face = ahead.scale(-1.0);
        set(new Vec3[] {at, right, face.cross(right), face});
    }

    /** The distance between two stacks of the board as it is drawn now, blocks. */
    private static double step() {
        return STEP * scale;
    }

    /** With a stack in the hand at a station the hand could not be closed on anything else: an empty hotbar slot is selected instead. */
    private static void emptyHand(LocalPlayer player, ClientStation station) {
        Inventory inventory = player.getInventory();
        // A hand that is a mod's own use of it in the world keeps what it holds: the stations have nothing to do with it.
        // Nor is the item whose own station is open taken out of the hand it is worked in.
        if (inventory.getSelectedItem().isEmpty() || Hands.uses().isHidden(InteractionHand.MAIN_HAND)
                || HandsSession.isHolder(InteractionHand.MAIN_HAND)) {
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
        // The hotbar (slots 0 to 8) is the row nearest the body; the inventory's rows go on from it in their own order, top row furthest.
        int row = slot < COLUMNS ? 0 : ROWS - slot / COLUMNS;
        return middle.add(across.scale((column - (COLUMNS - 1) / 2.0) * step())).add(up.scale((row - (ROWS - 1) / 2.0) * step()));
    }

    /**
     * Whether the board, hung as {@code board} (middle, across, up, out), stands between the eyes and a part of the station
     * that is worked (a slot, a place things are dropped into, a control or a thing to take), with {@code margin} round it.
     */
    private static boolean hides(Vec3 eye, ClientStation station, Vec3[] board, double margin) {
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
            if (crosses(eye, station.toWorld(middleOf.x, middleOf.y, middleOf.z), board, margin)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the line from {@code from} to {@code to} goes through the board between them. */
    private static boolean crosses(Vec3 from, Vec3 to, Vec3[] board, double margin) {
        Vec3 way = to.subtract(from);
        double towards = way.dot(board[3]);
        if (Math.abs(towards) < 1.0e-6) {
            return false;
        }
        double t = board[0].subtract(from).dot(board[3]) / towards;
        if (t <= 0.0 || t >= 1.0) {
            return false;
        }
        Vec3 on = from.add(way.scale(t)).subtract(board[0]);
        return Math.abs(on.dot(board[1])) <= COLUMNS * step() / 2.0 + HIDES_BEYOND + margin
                && Math.abs(on.dot(board[2])) <= ROWS * step() / 2.0 + HIDES_BEYOND + margin;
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
        if (shownFor != null && player != null) {
            // It goes with the hand or the body frame by frame, not only from tick to tick.
            if (onWrist()) {
                wrist(player);
            } else if (placed) {
                follow(player, minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true));
            }
        }
        if (isHidden() || player == null || minecraft.level == null) {
            return;
        }
        if (reportPending && !onWrist()) {
            // Once each time it is hung: the heights it was hung by, for a report from a headset.
            reportPending = false;
            VrSupport.Head head = VrSupport.head();
            com.pockyl.diegesis.DiegesisMod.LOGGER.info(String.format(java.util.Locale.ROOT,
                    "[hands] board hung: floor %.2f, eyes over it %.2f, entity feet %.2f%s, entity eyes %.2f, headset %s, turn %.1f, drawn from camera %.2f %.2f %.2f, board middle %.2f %.2f %.2f, world scale %.2f",
                    feet, standing, player.getY(), player.onGround() ? " on ground" : "", player.getEyeY(), head == null ? "none"
                            : String.format(java.util.Locale.ROOT, "%.2f %.2f %.2f", head.position().x, head.position().y, head.position().z),
                    head == null ? 0.0 : Math.toDegrees(head.turn()), camera.x, camera.y, camera.z, middle.x, middle.y, middle.z,
                    VrSupport.worldScale()));
        }
        // Seen over everything: the depth over the whole board, plates, stacks and counts, is made its own first.
        poseStack.pushPose();
        poseStack.translate(middle.x - camera.x, middle.y - camera.y, middle.z - camera.z);
        poseStack.mulPose(FACING);
        float halfAcross = (float) (COLUMNS * step() / 2.0 + HIDES_BEYOND);
        float halfUp = (float) (ROWS * step() / 2.0 + HIDES_BEYOND);
        float deep = PLATE_BEHIND + SIZE_AT * (float) scale;
        boolean handle = !onWrist();
        float right = handle ? (float) (handleAcross() + HANDLE_HALF + 0.01) : halfAcross;
        com.pockyl.diegesis.impl.client.render.OnTopDepth.clear(poseStack.last().pose(), -halfAcross, -halfUp, -deep, right,
                halfUp, deep);
        poseStack.popPose();
        if (handle) {
            // The handle: a bar down the right edge, lit with a hand at it or holding it.
            poseStack.pushPose();
            poseStack.translate(middle.x - camera.x, middle.y - camera.y, middle.z - camera.z);
            poseStack.mulPose(FACING);
            bar(buffers.getBuffer(RenderTypes.debugQuads()), poseStack.last().pose(), (float) handleAcross(), (float) (ROWS * step() / 2.0),
                    -PLATE_BEHIND, moving != null || AT_HANDLE[0] || AT_HANDLE[1] ? HANDLE_AT_COLOR : HANDLE_COLOR);
            poseStack.popPose();
        }
        // Every slot has its plate, so the board is seen as one thing and its empty places too; lit where a hand is.
        // The slot whose item is the station in the hand has none: it is out, and nothing can be put in its place.
        int locked = shownFor.lockedSlot();
        VertexConsumer plates = buffers.getBuffer(RenderTypes.debugQuads());
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            if (slot == locked) {
                continue;
            }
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
            if (stack.isEmpty() || left <= 0 || slot == locked) {
                continue;
            }
            Vec3 at = placeOf(slot);
            float size = slot == AT[0] || slot == AT[1] || slot == aimed ? (SIZE_AT * (float) scale) : (SIZE * (float) scale);
            poseStack.pushPose();
            poseStack.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            poseStack.mulPose(FACING);
            poseStack.scale(size, size, size);
            com.pockyl.diegesis.impl.client.render.SceneDraw.item(stack, ItemDisplayContext.FIXED,
                    LevelRenderer.getLightColor(minecraft.level, BlockPos.containing(at)), OverlayTexture.NO_OVERLAY, poseStack, buffers,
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

    /** The handle's bar, {@code x} right of the middle, {@code half} up and down; both ways round. */
    private static void bar(VertexConsumer buffer, Matrix4f pose, float x, float half, float z, int color) {
        for (int side = 0; side < 2; side++) {
            float a = side == 0 ? x - HANDLE_HALF : x + HANDLE_HALF;
            float b = side == 0 ? x + HANDLE_HALF : x - HANDLE_HALF;
            buffer.addVertex(pose, a, -half, z).setColor(color);
            buffer.addVertex(pose, b, -half, z).setColor(color);
            buffer.addVertex(pose, b, half, z).setColor(color);
            buffer.addVertex(pose, a, half, z).setColor(color);
        }
    }

    /** For the test driver: the middle of the board's handle. */
    public static Vec3 handle() {
        return middle.add(across.scale(handleAcross()));
    }

    /** How many are left of a stack, at its lower right corner as in a slot, lit whatever the light there. */
    private static void count(PoseStack poseStack, SceneBuffers buffers, Font font, String text) {
        poseStack.pushPose();
        poseStack.translate(0.55F - font.width(text) * COUNT_PIXEL, -0.5F + font.lineHeight * COUNT_PIXEL, COUNT_BEFORE);
        poseStack.scale(COUNT_PIXEL, -COUNT_PIXEL, COUNT_PIXEL);
        font.drawInBatch(text, 0.0F, 0.0F, 0xFFFFFFFF, true, poseStack.last().pose(), buffers::getBuffer, Font.DisplayMode.NORMAL, 0,
                LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }

    /** For the test driver: where a slot's stack hangs. */
    public static Vec3 cell(int slot) {
        return placeOf(slot);
    }

    /** For the test driver. */
    public static String describe() {
        LocalPlayer player = Minecraft.getInstance().player;
        Vec3 eye = player == null ? middle : player.getEyePosition();
        return isHidden() ? "tray none" : String.format(java.util.Locale.ROOT,
                "tray at %.2f %.2f %.2f (from eyes: %.2f along, %.2f down) heading %.0f swing %.0f%s slot0 %s slot9 %s selectedBefore=%d",
                middle.x, middle.y, middle.z, Math.hypot(middle.x - eye.x, middle.z - eye.z), eye.y - middle.y, Math.toDegrees(heading),
                Math.toDegrees(swing), turning ? " turning" : "", placeOf(0), placeOf(9), selectedBefore);
    }
}
