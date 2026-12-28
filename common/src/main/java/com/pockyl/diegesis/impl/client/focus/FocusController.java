package com.pockyl.diegesis.impl.client.focus;

import com.pockyl.diegesis.impl.Clamp;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.scene.CameraOrbit;
import com.pockyl.diegesis.api.scene.CameraParallax;
import com.pockyl.diegesis.api.scene.CameraRig;
import com.pockyl.diegesis.api.scene.CameraShot;
import com.pockyl.diegesis.api.scene.HudOptions;
import com.pockyl.diegesis.api.scene.InterfaceOptions;
import com.pockyl.diegesis.api.scene.SceneDefinition;
import com.pockyl.diegesis.api.station.Authority;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.anim.Easing;
import com.pockyl.diegesis.impl.client.hud.HudSlide;
import com.pockyl.diegesis.impl.client.render.ClearBlocks;
import com.pockyl.diegesis.impl.network.Packets;
import com.pockyl.diegesis.platform.ClientPlatform;

/**
 * The local player's work at a station: flies the camera to the station's rig and back, hides the HUD, keeps the
 * focus screen open and decides when interaction is allowed (after the server accepted, for server stations).
 *
 * <p>States: idle, entering (camera flying in), focused, exiting (flying back). Progress runs on real time, so the
 * flight is smooth at any frame rate and tick lag. Going over to a neighbouring station is entering it from where the camera
 * was at the station left, not from the player's eyes. A flight sets off at once and lands softly ({@link Easing#flight}), on a
 * slight arc, with the field of view and the first-person hand in step with it.
 */
public final class FocusController {
    private static final FocusController INSTANCE = new FocusController();
    /** Least height of the little arc the camera flies in, in blocks at the middle of the flight. */
    private static final double ARC_HEIGHT = 0.12;
    /** The arc's height as a part of the flight's length, for longer flights. */
    private static final double ARC_SHARE = 0.1;
    /** The part of a flight (in time) over which the first-person hand goes down, or, flying back, comes up again at its end. */
    private static final float HAND_SHARE = 0.3F;
    /** A little later the hand is no longer drawn: the game draws it a tick behind, so it is out of the picture by then. */
    private static final float HAND_GONE = 0.45F;
    /** How fast the camera settles on another seat, per second. */
    private static final float SEAT_GLIDE = 8.0F;
    /** The parallax of a camera without an orbit never takes it straight over or under its target, degrees. */
    private static final float STEEPEST_LEAN = 85.0F;
    /**
     * How long the camera waits for a server station's answer before the use counts as refused: a mod that broke the opening on
     * the server left the camera at a station that never came, until the player logged out.
     */
    private static final long ANSWER_TIMEOUT_MS = 2000L;

    private ClientStation station;
    private Phase phase = Phase.IDLE;
    private boolean confirmed;
    /** When the use went to the server, while its answer is awaited ({@link #confirmed} false). */
    private long askedAt;
    private float progress;
    private long lastFrameNanos;
    private boolean savedHideGui;
    private float startYaw;
    private float startPitch;
    /** Where the camera would look without the station, in the last frame: the way back heads there. */
    private float eyeYaw;
    private float eyePitch;
    /** Where the camera's base shot is now: the seat's, or the rig's; glides when the server gives another seat. */
    private final Vector3f basePosition = new Vector3f();
    private final Vector3f baseTarget = new Vector3f();
    /** The station's {@code moveCamera}, glided to. */
    private final Vector3f move = new Vector3f();
    /** Where the camera flies from while going over to a neighbour, and its field of view there; null otherwise. */
    private CameraPose flightFrom;
    private double flightFromFov;
    /** The station flown over from: the blocks kept out of its shots stay out until the camera arrives. */
    private ClientStation flightFromStation;
    private float flightTime;
    /** The flight was turned to another station half way: it sets off at speed (the camera is moving already). */
    private boolean flightOnward;
    /** Leaving half way over to a neighbour: the camera flies back from where it was then, not from the rig. */
    private CameraPose exitFrom;
    private double exitFromFov;
    /** The pose and field of view of the last frame. */
    private CameraPose lastPose;
    private double lastFov;
    /** Where the player looked before the use turned them to the station ({@link #begin}); null once that use is over. */
    private float[] lookBefore;
    /** The camera turned round the target ({@code camera.orbit}): degrees sideways and over, the share of the distance; glided. */
    private float orbitYaw;
    private float orbitPitch;
    private float orbitZoom = 1.0F;
    private float orbitYawTo;
    private float orbitPitchTo;
    private float orbitZoomTo = 1.0F;
    /** How far the movement keys took the camera up the orbit's rise ({@code orbit.keys}), pixels; glided. */
    private float orbitRise;
    private float orbitRiseTo;
    /** How far the camera leans after the cursor ({@code camera.parallax}), degrees sideways and over; glided. */
    private float leanYaw;
    private float leanPitch;
    /** The movement keys' speed round and up, -1..1 of the full one, eased in and out. */
    private float keyTurn;
    private float keyClimb;
    /** A turned node ({@code orbit.node}): its turn in the station's space, glided after the one the hand asks for. */
    private final Quaternionf nodeTurn = new Quaternionf();
    private final Quaternionf nodeTurnTo = new Quaternionf();
    /** A held scene flying out of the hand and back ({@code camera.held_from} {@code hand}). */
    private boolean handFlight;
    /** The eyes in the last frame, whether the hand holding the item is drawn on the right, and where it was seen as the scene opened. */
    private Vec3 lastEye = Vec3.ZERO;
    private boolean handRight = true;
    private Matrix4f handSeen = new Matrix4f();
    /** The player's own field of view in the last frame: the world's projection at both ends of the flight. */
    private double playerFov = 70.0;

    private FocusController() {
    }

    public static FocusController get() {
        return INSTANCE;
    }

    public boolean isActive() {
        return phase != Phase.IDLE;
    }

    /** Whether the camera is flying back after the player left. */
    public boolean isExiting() {
        return phase == Phase.EXITING;
    }

    /**
     * Whether the player may interact: the server (if any) accepted, and the camera arrived, or flew in as far as the rig's
     * {@code interactive_at} lets clicks in.
     */
    public boolean isInteractive() {
        if (!confirmed) {
            return false;
        }
        if (phase == Phase.FOCUSED) {
            return true;
        }
        float from = rig().interactiveAt();
        return phase == Phase.ENTERING && flightFrom == null && from < 1.0F && progress >= from;
    }

    public ClientStation station() {
        return station;
    }

    /** Starts working at a station; {@code awaitServer} for server stations until the server answers. */
    public void begin(ClientStation target, boolean awaitServer) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        // What the hand holds is meant for the station, except fire: a flint and steel is never laid down in a place.
        target.setOpenedByUse(!com.pockyl.diegesis.api.station.StationTags.isIgniter(player.getMainHandItem()));
        if (phase == Phase.EXITING && station != null && station.pos().equals(target.pos())) {
            // Used again while the camera was still flying back: turn round from where it is. The HUD state saved at
            // the first entry stays the one to restore.
            station = target;
            float at = blend();
            // The way in starts from the look the way back was heading to, so the camera turns round where it is.
            startYaw = eyeYaw;
            startPitch = eyePitch;
            exitFrom = null;
            lookBefore = null;
            confirmed = !awaitServer;
            askedAt = Util.getMillis();
            phase = Phase.ENTERING;
            // From where the camera is: the way in eases differently from the way back.
            progress = Easing.flightInverse(at);
            hudLeaves(minecraft);
            HotbarLayout.reset();
            lastFrameNanos = Util.getNanos();
            if (confirmed) {
                station.setFocusedInternal(true);
            }
            openScreen(minecraft);
            return;
        }
        if (phase != Phase.IDLE) {
            return;
        }
        station = target;
        confirmed = !awaitServer;
        askedAt = Util.getMillis();
        phase = Phase.ENTERING;
        progress = 0.0F;
        lastFrameNanos = Util.getNanos();
        // Where the camera looked in the last frame: the player's eyes, or a third-person view of a camera mod.
        startYaw = minecraft.gameRenderer.mainCamera().yRot();
        startPitch = minecraft.gameRenderer.mainCamera().xRot();
        savedHideGui = minecraft.gui.hud.isHidden();
        hudLeaves(minecraft);
        flightFrom = null;
        exitFrom = null;
        FocusInput.get().look().reset();
        resetOrbit();
        startHand(minecraft, player, target);
        FocusInput.get().neighbors().reset();
        FocusInput.get().gains().reset();
        // The rows over the hotbar take the order of the inventory as it is now, not as it was the last time here.
        HotbarLayout.reset();
        snapBaseShot();
        lookBefore = new float[] {player.getYRot(), player.getXRot()};
        lookAtStation(player);
        if (confirmed) {
            station.setFocusedInternal(true);
        }
        openScreen(minecraft);
    }

    /** What the hand asked for undone: the turn glides back to the scene's own. */
    private void resetOrbitTargets() {
        orbitYawTo = 0.0F;
        orbitPitchTo = 0.0F;
        orbitZoomTo = 1.0F;
        orbitRiseTo = 0.0F;
        keyTurn = 0.0F;
        keyClimb = 0.0F;
        nodeTurnTo.identity();
    }

    /** The camera back at the rig's own shot. */
    private void resetOrbit() {
        orbitYaw = 0.0F;
        orbitYawTo = 0.0F;
        orbitPitch = 0.0F;
        orbitPitchTo = 0.0F;
        orbitZoom = 1.0F;
        orbitZoomTo = 1.0F;
        orbitRise = 0.0F;
        orbitRiseTo = 0.0F;
        leanYaw = 0.0F;
        leanPitch = 0.0F;
        keyTurn = 0.0F;
        keyClimb = 0.0F;
        nodeTurn.identity();
        nodeTurnTo.identity();
    }

    /** Whether the movement keys walk the camera of the station worked at ({@code orbit.keys}). */
    public boolean orbitTakesKeys() {
        CameraOrbit orbit = orbit();
        return orbit != null && orbit.cameraKeys().isPresent();
    }

    /** Moves the orbit's targets by the movement keys held now, eased in and out over {@code dt} seconds. */
    private void walkOrbit(CameraOrbit orbit, float dt) {
        com.pockyl.diegesis.api.scene.OrbitKeys keys = orbit.cameraKeys().orElse(null);
        if (keys == null) {
            return;
        }
        boolean free = phase != Phase.EXITING && isInteractive() && FocusScreen.leavesMovementKeys();
        float turnWanted = free ? FocusScreen.movementAxis(true) : 0.0F;
        float climbWanted = free && (keys.rises() || keys.pitch() > 0.0F) ? FocusScreen.movementAxis(false) : 0.0F;
        float rate = keys.ease() <= 0.0F ? 1.0F : dt / keys.ease();
        keyTurn += Clamp.clamp(turnWanted - keyTurn, -rate, rate);
        keyClimb += Clamp.clamp(climbWanted - keyClimb, -rate, rate);
        if (keyTurn != 0.0F) {
            // Left takes the camera to its left, as a drag to the right does.
            orbitYawTo += keyTurn * keys.turn() * dt;
            if (!orbit.endless()) {
                orbitYawTo = Clamp.clamp(orbitYawTo, orbit.yaw()[0], orbit.yaw()[1]);
            }
        }
        if (keyClimb != 0.0F) {
            pitchBy(orbit, keyClimb * keys.pitch() * dt);
            orbitRiseTo = Clamp.clamp(orbitRiseTo + keyClimb * keys.climb() * dt, keys.rise()[0], keys.rise()[1]);
        }
    }

    /** Swings an orbiting camera up over its target by so many degrees, as far as the orbit goes. */
    private void pitchBy(CameraOrbit orbit, float degrees) {
        float elevation = CameraSwing.elevation(basePosition, baseTarget);
        orbitPitchTo = Clamp.clamp(orbitPitchTo + degrees, orbit.pitch()[0] - elevation, orbit.pitch()[1] - elevation);
    }

    /**
     * Leans the camera after the cursor. While a gesture holds something in the scene it stays as it is: what is held must not move
     * under the hand, nor the hand's work turn with the camera. A rig without a parallax (null) does not lean.
     */
    private void lean(CameraParallax parallax, float dt) {
        if (parallax == null) {
            leanYaw = 0.0F;
            leanPitch = 0.0F;
            return;
        }
        FocusInput input = FocusInput.get();
        boolean leaving = phase == Phase.EXITING;
        if (!leaving && input.isHoldingObject()) {
            return;
        }
        Window window = Minecraft.getInstance().getWindow();
        boolean follows = !leaving && isInteractive();
        float yawTo = follows ? parallax.yaw() * CameraSwing.share(input.cursorX(), window.getGuiScaledWidth()) : 0.0F;
        float pitchTo = follows ? -parallax.pitch() * CameraSwing.share(input.cursorY(), window.getGuiScaledHeight()) : 0.0F;
        float glide = 1.0F - (float) Math.exp(-dt * parallax.glide());
        leanYaw += (yawTo - leanYaw) * glide;
        leanPitch += (pitchTo - leanPitch) * glide;
    }

    /** Notes how a held station opening now leaves the hand: from these eyes, in this hand. */
    private void startHand(Minecraft minecraft, LocalPlayer player, ClientStation station) {
        handFlight = station.isHeld();
        lastEye = minecraft.gameRenderer.mainCamera().position();
        boolean main = station.heldHand().orElse(InteractionHand.MAIN_HAND) == InteractionHand.MAIN_HAND;
        handRight = main == (player.getMainArm() == HumanoidArm.RIGHT);
        handSeen = HandPlace.lastSeen(handRight, station.heldStack(), player, minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true));
    }

    /** Whether {@code held} is the held station worked at and its scene flies out of the hand and back. */
    public boolean fromHand(ClientStation held) {
        return handFlight && held != null && held == station && rig().heldFrom() == CameraRig.HeldFrom.HAND;
    }

    /**
     * Where the hand is that {@code held}'s scene leaves and goes back to: flying in, the look the player had as it opened and the
     * hand as it was last seen; flying back, the look the camera lands on and the hand as the game would draw it now. The eyes are
     * this frame's either way, as the camera's are: a walking player takes the hand along. Null when it does not fly from the hand.
     */
    public HandHome heldHome(ClientStation held) {
        if (!fromHand(held)) {
            return null;
        }
        Minecraft minecraft = Minecraft.getInstance();
        float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Matrix4f bob = HandPlace.bob();
        return phase == Phase.EXITING && minecraft.player != null
                ? new HandHome(lastEye, eyeYaw, eyePitch, handRight, playerFov, bob, HandPlace.resting(handRight, minecraft.player, partialTick))
                : new HandHome(lastEye, startYaw, startPitch, handRight, playerFov, bob, handSeen);
    }

    /** Whether the held scene has taken its item out of {@code hand}, which stays up and waits for it. */
    public boolean emptied(InteractionHand hand) {
        return phase != Phase.IDLE && fromHand(station) && station.heldHand().orElse(null) == hand;
    }

    /**
     * The first-person view a held item is seen in: the eyes, their look, the hand's side, the world's field of view, this frame's walk
     * bob laid over the world, and the item's place in the view ({@link HandPlace}).
     */
    public record HandHome(Vec3 eye, float yaw, float pitch, boolean right, double fov, Matrix4f bob, Matrix4f item) {
    }

    /** The orbit of the station worked at, while the player may turn it; null without one. */
    public CameraOrbit orbit() {
        if (station == null || !isInteractive()) {
            return null;
        }
        return rig().orbit().orElse(null);
    }

    /** Turns an orbiting camera by a drag of {@code dx} and {@code dy}, as shares of the window's height. */
    public void orbitBy(float dx, float dy) {
        CameraOrbit orbit = orbit();
        if (orbit == null) {
            return;
        }
        if (orbit.node().isPresent()) {
            // The camera stays: the node turns about the screen's up and across axes, in the station's space.
            Vector3f forward = new Vector3f(baseTarget).sub(basePosition);
            if (forward.lengthSquared() < 1.0E-6F) {
                return;
            }
            forward.normalize();
            Vector3f across = forward.cross(0.0F, 1.0F, 0.0F, new Vector3f());
            if (across.lengthSquared() < 1.0E-6F) {
                across.set(1.0F, 0.0F, 0.0F);
            }
            across.normalize();
            Vector3f up = across.cross(forward, new Vector3f()).normalize();
            float side = (float) Math.toRadians(dx * orbit.speed());
            float down = (float) Math.toRadians(dy * orbit.speed());
            Quaternionf step = new Quaternionf().rotateAxis(down, across).rotateAxis(side, up);
            nodeTurnTo.premul(step).normalize();
            return;
        }
        orbitYawTo -= dx * orbit.speed();
        if (!orbit.endless()) {
            orbitYawTo = Clamp.clamp(orbitYawTo, orbit.yaw()[0], orbit.yaw()[1]);
        }
        com.pockyl.diegesis.api.scene.OrbitKeys keys = orbit.cameraKeys().orElse(null);
        if (keys != null && keys.dragRises()) {
            // Down the window takes the camera up, as a drag down looks down on the subject from higher.
            orbitRiseTo = Clamp.clamp(orbitRiseTo + dy * 1.5F * (keys.rise()[1] - keys.rise()[0]), keys.rise()[0], keys.rise()[1]);
            return;
        }
        pitchBy(orbit, dy * orbit.speed());
    }

    /** Brings an orbiting camera nearer (the wheel up) or further. */
    public void zoomBy(double amount) {
        CameraOrbit orbit = orbit();
        if (orbit == null || amount == 0.0) {
            return;
        }
        float factor = amount > 0.0 ? 1.0F - orbit.step() : 1.0F / (1.0F - orbit.step());
        orbitZoomTo = Clamp.clamp(orbitZoomTo * factor, orbit.zoom()[0], orbit.zoom()[1]);
    }

    /**
     * The node of {@code orbit.node} turned and sized as the hand asked, glided by {@code glide}: its own rotation stays, the turn
     * is laid over it in the station's space (as code turns are applied after the node's rotation, the turn is taken into the
     * node's frame), the size about its origin.
     */
    private void turnNode(String id, float glide) {
        if (station == null || station.scene() == null) {
            return;
        }
        com.pockyl.diegesis.impl.client.scene.NodeInstance node = station.scene().node(id);
        if (node == null) {
            return;
        }
        nodeTurn.slerp(nodeTurnTo, glide).normalize();
        Quaternionf own = node.definition().transform().quaternion();
        Quaternionf local = new Quaternionf(own).conjugate().mul(nodeTurn).mul(own);
        Vector3f angles = local.getEulerAnglesYXZ(new Vector3f());
        node.rotateTo((float) Math.toDegrees(angles.x), (float) Math.toDegrees(angles.y), (float) Math.toDegrees(angles.z), 0.0F);
        node.scaleTo(1.0F / orbitZoom, 0.0F);
    }

    /** {@code position} swung round {@code target} by the orbit and the parallax, both taken up the orbit's rise, in the station's pixels. */
    private void orbited(Vector3f position, Vector3f target) {
        CameraOrbit orbit = rig().orbit().filter(turning -> turning.node().isEmpty()).orElse(null);
        if (orbit == null) {
            if (leanYaw != 0.0F || leanPitch != 0.0F) {
                CameraSwing.swing(position, target, leanYaw, leanPitch, 1.0F, -STEEPEST_LEAN, STEEPEST_LEAN);
            }
            return;
        }
        com.pockyl.diegesis.api.scene.OrbitKeys keys = orbit.cameraKeys().orElse(null);
        float tilt = keys == null ? 0.0F : keys.tiltAt(orbitRise);
        float near = keys == null ? 1.0F : keys.distanceAt(orbitRise);
        if (orbitRise != 0.0F) {
            position.y += orbitRise;
            target.y += orbitRise;
        }
        float yaw = orbitYaw + leanYaw;
        float pitch = orbitPitch + tilt + leanPitch;
        float far = orbitZoom * near;
        if (yaw != 0.0F || pitch != 0.0F || far != 1.0F) {
            CameraSwing.swing(position, target, yaw, pitch, far, orbit.pitch()[0], orbit.pitch()[1]);
        }
    }

    private static void openScreen(Minecraft minecraft) {
        CameraMods.giveWay();
        minecraft.gui.setScreen(new FocusScreen());
    }

    /** Whether the camera is flying over to a neighbour. */
    public boolean isGoingOver() {
        return phase == Phase.ENTERING && flightFrom != null;
    }

    /**
     * Goes over from the station worked at to {@code target}, a neighbour: the camera flies from where it is to the new rig in
     * {@code seconds}, the focus screen stays, and the station left hears that the player has gone. Flying over already, the
     * camera turns to {@code target} from where it is (owner, 2026-11-09: two quick presses of D go two stations on at once).
     */
    public void goOver(ClientStation target, boolean awaitServer, float seconds) {
        LocalPlayer player = Minecraft.getInstance().player;
        boolean onward = isGoingOver();
        if (player == null || !canGoOver()) {
            return;
        }
        flightOnward = onward;
        FocusInput.get().cancel();
        FocusInput.get().look().reset();
        FocusInput.get().neighbors().reset();
        ClientStation left = station;
        boolean wasConfirmed = confirmed;
        target.setOpenedByUse(false);
        flightFrom = lastPose;
        flightFromFov = lastFov;
        flightFromStation = left;
        flightTime = seconds;
        lookBefore = null;
        station = target;
        HotbarLayout.reset();
        confirmed = !awaitServer;
        askedAt = Util.getMillis();
        phase = Phase.ENTERING;
        progress = 0.0F;
        lastFrameNanos = Util.getNanos();
        // The new station is seen as its scene has it, not turned as the last one was left.
        resetOrbit();
        snapBaseShot();
        lookAtStation(player);
        // The station left hears of it with the flight under way: what it hands over (a book in the air) knows where to.
        if (wasConfirmed) {
            left.setFocusedInternal(false);
        }
        if (confirmed) {
            station.setFocusedInternal(true);
        }
    }

    /**
     * Whether {@link #goOver} would go now: at a station or flying over already, with the camera posed once. Checked before
     * anything is sent, so that a station left (its menu closed) is never one the camera stays at.
     */
    public boolean canGoOver() {
        return (phase == Phase.FOCUSED || isGoingOver()) && station != null && lastPose != null && !station.isHeld();
    }

    /** How far the camera has flown over to a neighbouring station, eased, 0 to 1; 1 when it is not flying over. */
    public float goingOver() {
        return flightFrom == null ? 1.0F : blend();
    }

    private void snapBaseShot() {
        CameraRig rig = rig();
        CameraShot seat = seatShot(rig);
        basePosition.set(seat != null ? seat.position() : rig.position());
        baseTarget.set(seat != null ? seat.target() : rig.target());
        move.set(station == null ? new Vector3f() : station.cameraMove());
    }

    /** The view from the local player's seat, or null. */
    private CameraShot seatShot(CameraRig rig) {
        return station == null ? null : station.seat().map(seat -> rig.seats().get(seat)).orElse(null);
    }

    /** The server accepted the player at {@code target}. */
    public void confirm(ClientStation target) {
        if (station != null && station.pos().equals(target.pos()) && phase != Phase.EXITING && phase != Phase.IDLE) {
            station = target;
            if (!confirmed) {
                confirmed = true;
                lookBefore = null;
                station.setFocusedInternal(true);
            }
        }
    }

    /**
     * The server refused, or never answered. Before the station was accepted the player was never at it: the camera is back at
     * their eyes at once, as if the use had not happened (a claim or spawn protection refuses every such click, and each flew
     * the camera in and out). After going over to a neighbour it still holds the player at the station left: that ends too,
     * with the flight back.
     */
    public void abort(BlockPos pos) {
        if (station != null && station.pos().equals(pos)) {
            if (!confirmed && flightFrom == null) {
                stepAside(pos);
            } else {
                exit(true);
            }
        }
    }

    /**
     * Another mod answered the use of the station at {@code pos} with a screen of its own (a menu the station does not take, a
     * screen opened on the click), or the use was refused before the station was accepted: the station steps aside at once, as
     * if it had never opened. The camera is back at the
     * player's eyes, looking where they looked before the use, and the HUD is in place, so that screen shows over the world as
     * it would without the library. A flight back behind it moved the HUD under that screen (Amendments' lectern editor).
     */
    public void stepAside(BlockPos pos) {
        if (station == null || !station.pos().equals(pos) || phase == Phase.IDLE || phase == Phase.EXITING) {
            return;
        }
        float[] look = confirmed || flightFrom != null ? null : lookBefore;
        exit(true);
        Minecraft minecraft = Minecraft.getInstance();
        setHudHidden(minecraft, savedHideGui);
        HudSlide.reset();
        LocalPlayer player = minecraft.player;
        if (look != null && player != null) {
            player.setYRot(look[0]);
            player.setXRot(look[1]);
            player.yRotO = look[0];
            player.xRotO = look[1];
            player.yHeadRot = look[0];
        }
        phase = Phase.IDLE;
        progress = 0.0F;
        confirmed = false;
        station = null;
        flightFrom = null;
        flightFromStation = null;
        exitFrom = null;
        lastPose = null;
        lookBefore = null;
        ClearBlocks.clear();
    }

    /** The server ended the player's use. */
    public void serverClosed(BlockPos pos) {
        if (station != null && station.pos().equals(pos) && phase != Phase.IDLE) {
            exit(false);
        }
    }

    /** The player leaves (Escape, inventory key, another screen). */
    public void requestExit() {
        exit(true);
    }

    private void exit(boolean tellServer) {
        if (phase == Phase.IDLE || phase == Phase.EXITING) {
            return;
        }
        if (tellServer && station.type().authority() == Authority.SERVER) {
            ClientPlatform.INSTANCE.sendToServer(new Packets.Close());
        }
        if (station.type().authority() == Authority.MENU) {
            com.pockyl.diegesis.impl.client.menu.MenuSession.get().leave(station);
        }
        FocusInput.get().cancel();
        if (confirmed) {
            station.setFocusedInternal(false);
        }
        if (flightFrom != null && lastPose != null) {
            // Half way over to a neighbour: back from where the camera is, over the whole way out.
            exitFrom = lastPose;
            exitFromFov = lastFov;
            flightFrom = null;
            progress = 1.0F;
        } else if (phase == Phase.ENTERING) {
            // Turning back half way in: from where the camera is, as the way back eases differently from the way in.
            progress = 1.0F - Easing.flightInverse(1.0F - blend());
        }
        phase = Phase.EXITING;
        Minecraft minecraft = Minecraft.getInstance();
        if (!savedHideGui && sliding()) {
            // The HUD comes back while the camera flies back.
            setHudHidden(minecraft, false);
            HudSlide.in(hud());
        }
        if (minecraft.gui.screen() instanceof FocusScreen) {
            minecraft.gui.setScreen(null);
        }
    }

    /**
     * The HUD leaves: it slides off the screen while the scene hides it and the player had it shown, and is hidden once it is off
     * ({@link #frame}); otherwise it is hidden at once, as before there was a slide.
     */
    private void hudLeaves(Minecraft minecraft) {
        HudSlide.keepHotbar(station != null && station.scene() != null
                && station.scene().definition().inventoryDrawer().map(drawer -> drawer.keepsHotbar()).orElse(false));
        if (!savedHideGui && sliding()) {
            setHudHidden(minecraft, false);
            HudSlide.out(hud());
        } else {
            hudGone(minecraft);
        }
    }

    /** The HUD is hidden at once, what other mods draw of it too. */
    private void hudGone(Minecraft minecraft) {
        setHudHidden(minecraft, true);
        if (sliding()) {
            HudSlide.outAtOnce();
        }
    }

    /**
     * F1 at a station: hides the interface the station draws over the scene, or shows it again. The player's own HUD goes with
     * it as F1 has it anywhere: that shows once the station is left.
     *
     * @return false if F1 means nothing here
     */
    public boolean toggleInterface() {
        if (!holdsScreen() || !hud().hideWithF1()) {
            return false;
        }
        savedHideGui = !savedHideGui;
        hudGone(Minecraft.getInstance());
        return true;
    }

    /** Whether nothing flat is drawn over the station's scene, and none of it takes the mouse: the player hid the HUD with F1. */
    public boolean hidesInterface() {
        return holdsScreen() && savedHideGui && hud().hideWithF1();
    }

    /** Whether the station's scene lets the HUD slide away rather than vanish. */
    private boolean sliding() {
        return options().hideHud() && hud().slide();
    }

    /** Whether the station's scene keeps what covers the whole screen (the vignette) while the HUD is gone. */
    public boolean keepsVignette() {
        return hud().keepVignette();
    }

    /**
     * Whether the game's camera overlays (the vignette, frost, a pumpkin's view) are drawn by this mod now: the station hid the
     * HUD, which takes them with it on this version, the scene keeps them, and the player had not hidden the HUD with F1.
     */
    public boolean drawsCameraOverlays() {
        return isActive() && !savedHideGui && options().hideHud() && keepsVignette() && Minecraft.getInstance().gui.hud.isHidden();
    }

    private HudOptions hud() {
        return station == null || station.scene() == null ? HudOptions.DEFAULT : station.scene().definition().hud();
    }

    /** Drops everything at once (level change, disconnect). */
    public void reset() {
        if (phase != Phase.IDLE) {
            setHudHidden(Minecraft.getInstance(), savedHideGui);
        }
        HudSlide.reset();
        com.pockyl.diegesis.impl.client.menu.MenuSession.get().reset();
        FocusInput.get().cancel();
        FocusInput.get().look().reset();
        phase = Phase.IDLE;
        station = null;
        confirmed = false;
        flightFrom = null;
        flightFromStation = null;
        exitFrom = null;
        lastPose = null;
        lookBefore = null;
        ClearBlocks.clear();
    }

    /**
     * Whether a focus screen open now belongs to a station: the camera is flying in or is there. Flying back or idle, the station
     * has been left and any focus screen is a stale one.
     */
    public boolean holdsScreen() {
        return phase == Phase.ENTERING || phase == Phase.FOCUSED;
    }

    /**
     * Closes a focus screen that came back after its station was left. A screen another mod opens over ours (QuestLog's quest
     * popup) remembers ours and opens it again when it closes; the station had gone by then, so that screen took the mouse and
     * the keys, and its Escape only asked a station that was no longer there to close: the player was locked in. Checked each
     * frame while a station is worked at and each client tick, as the screen may come back after the camera is home.
     */
    public static void dropStaleScreen(Minecraft minecraft) {
        if (minecraft.gui.screen() instanceof FocusScreen && !INSTANCE.holdsScreen()) {
            minecraft.gui.setScreen(null);
        }
    }

    /** Advances the camera flight; once per frame, before the camera is set up. */
    public void frame() {
        HudSlide.frame();
        dropStaleScreen(Minecraft.getInstance());
        if (phase == Phase.IDLE) {
            return;
        }
        if (!confirmed && station != null && station.type().authority() == Authority.SERVER && holdsScreen()
                && Util.getMillis() - askedAt > ANSWER_TIMEOUT_MS) {
            // No answer came: something on the server broke the opening. The use counts as refused.
            abort(station.pos());
            if (phase == Phase.IDLE) {
                return;
            }
        }
        if (phase != Phase.EXITING && HudSlide.gone() && !Minecraft.getInstance().gui.hud.isHidden()) {
            // All of it is off the screen: hidden now, as F1 hides it.
            setHudHidden(Minecraft.getInstance(), true);
        }
        long now = Util.getNanos();
        float dt = Math.min((now - lastFrameNanos) / 1.0e9F, 0.1F);
        lastFrameNanos = now;
        if (station != null) {
            station.settleOnHolder(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
        }
        FocusInput.get().look().advance(dt);
        CameraOrbit turning = rig().orbit().orElse(null);
        if (turning != null) {
            if (phase == Phase.EXITING) {
                // Leaving, it turns back as the scene had it, on the way home.
                resetOrbitTargets();
            }
            walkOrbit(turning, dt);
            float glide = 1.0F - (float) Math.exp(-dt * turning.glide());
            orbitYaw += (orbitYawTo - orbitYaw) * glide;
            orbitRise += (orbitRiseTo - orbitRise) * glide;
            orbitPitch += (orbitPitchTo - orbitPitch) * glide;
            orbitZoom += (orbitZoomTo - orbitZoom) * glide;
            turning.node().ifPresent(id -> turnNode(id, glide));
        }
        CameraRig currentRig = rig();
        lean(currentRig.parallax().orElse(null), dt);
        CameraShot seat = seatShot(currentRig);
        float settle = 1.0F - (float) Math.exp(-dt * SEAT_GLIDE);
        basePosition.lerp(seat != null ? seat.position() : currentRig.position(), settle);
        baseTarget.lerp(seat != null ? seat.target() : currentRig.target(), settle);
        if (station != null) {
            move.lerp(station.cameraMove(), settle);
        }
        float duration = Math.max(flightFrom != null ? flightTime : currentRig.transition(), 0.01F);
        Minecraft minecraft = Minecraft.getInstance();
        if (phase == Phase.ENTERING) {
            progress = Math.min(1.0F, progress + dt / duration);
            if (progress >= 1.0F) {
                phase = Phase.FOCUSED;
                flightFrom = null;
                flightFromStation = null;
                flightOnward = false;
            }
        } else if (phase == Phase.EXITING) {
            progress = Math.max(0.0F, progress - dt / duration);
            if (progress <= 0.0F) {
                setHudHidden(minecraft, savedHideGui);
                if (savedHideGui) {
                    // Hidden by F1, it did not slide back: in its place for when F1 shows it again.
                    HudSlide.reset();
                }
                phase = Phase.IDLE;
                station = null;
                flightFromStation = null;
                exitFrom = null;
                lastPose = null;
                handFlight = false;
                ClearBlocks.clear();
                return;
            }
        }
        ClearBlocks.keep(station, flightFromStation, dt);
        if ((phase == Phase.FOCUSED || phase == Phase.ENTERING) && !(minecraft.gui.screen() instanceof FocusScreen)
                && !com.pockyl.diegesis.impl.client.ClientRegistry.isChildScreen(minecraft.gui.screen())) {
            if (!confirmed && minecraft.gui.screen() != null) {
                // A screen came before the station was accepted: another mod answered the use with it.
                stepAside(station.pos());
                return;
            }
            // Another screen replaced ours (chat, inventory, death): leave the station.
            exit(true);
        }
        if (minecraft.player == null || !minecraft.player.isAlive()) {
            exit(true);
        }
    }

    /** The scene's camera rig, or the default when the scene is missing. */
    public CameraRig rig() {
        if (station == null || station.scene() == null) {
            return CameraRig.DEFAULT;
        }
        SceneDefinition scene = station.scene().definition();
        return scene.camera();
    }

    /** The interface options of the station worked at, or the defaults. */
    public InterfaceOptions options() {
        if (station == null || station.scene() == null) {
            return InterfaceOptions.DEFAULT;
        }
        return station.scene().definition().ui();
    }

    /** What the camera looks at, in the station's pixels. */
    public org.joml.Vector3fc baseTarget() {
        return mirrored(new Vector3f(baseTarget)).add(move);
    }

    /** {@code point} mirrored as the station mirrors its camera ({@code StationView.mirrorCamera}). */
    private Vector3f mirrored(Vector3f point) {
        float plane = station == null ? Float.NaN : station.cameraMirror();
        if (!Float.isNaN(plane)) {
            point.x = 2.0F * plane - point.x;
        }
        return point;
    }

    /**
     * How far the camera is between the player's eyes (0) and the rig (1), eased: flying in or back it sets off at once and lands
     * softly, so the way back runs the curve from its other end.
     */
    public float blend() {
        if (flightFrom != null) {
            return flightOnward ? Easing.outCubic(progress) : Easing.flight(progress);
        }
        return phase == Phase.EXITING ? 1.0F - Easing.flight(1.0F - progress) : Easing.flight(progress);
    }

    /**
     * How much of the player's own view the camera still has this frame: 1 at the eye, falling over the flight in, rising again
     * over the flight back; 0 at the station and while going over to a neighbour.
     */
    public float eyeShare() {
        if (phase == Phase.IDLE || station == null) {
            return 1.0F;
        }
        return flightFrom != null ? 0.0F : 1.0F - blend();
    }

    /**
     * How far the camera's flight in, back or over to a neighbour has gone in time, 0 to 1, not eased: rising flying in or over,
     * falling flying back, 1 at the station.
     */
    public float flightProgress() {
        return phase == Phase.IDLE ? 0.0F : progress;
    }

    /**
     * How far the camera has come from the player's view to the station worked at, eased: rising while it flies in, falling while
     * it flies back, 1 at the station and while going over to a neighbour, 0 when nobody works at one. What comes with the
     * station (the inventory, an addon's book) shows by it, in step with the camera.
     */
    public float arrival() {
        if (phase == Phase.IDLE) {
            return 0.0F;
        }
        return phase == Phase.FOCUSED || flightFrom != null ? 1.0F : blend();
    }

    /**
     * How far the first-person hand has gone down, 0 to 1: over the first part of the flight in, and up again over the last part
     * of the flight back, as when the held item changes, instead of vanishing and popping back.
     */
    public float handAway() {
        if (phase == Phase.IDLE || fromHand(station)) {
            // A held scene from the hand takes the item out of it: the hand is not drawn, and is back where it was at the end.
            return 0.0F;
        }
        if (phase == Phase.FOCUSED || flightFrom != null) {
            return 1.0F;
        }
        float t = Clamp.clamp(progress / HAND_SHARE, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** Whether the first-person hand is out of the picture, so it is not drawn at all. */
    public boolean isHandGone() {
        if (phase != Phase.IDLE && fromHand(station)) {
            return true;
        }
        return phase == Phase.FOCUSED || flightFrom != null || phase != Phase.IDLE && progress >= HAND_GONE;
    }

    /**
     * The camera pose for this frame, or null when the camera is the player's own. {@code eye}, {@code eyeYaw} and
     * {@code eyePitch} are where the camera would be without the station, as vanilla or a camera mod placed it (the start and
     * end of the flight).
     */
    public CameraPose cameraPose(Vec3 eye, float eyeYaw, float eyePitch) {
        if (phase == Phase.IDLE || station == null) {
            return null;
        }
        this.eyeYaw = eyeYaw;
        this.eyePitch = eyePitch;
        lastEye = eye;
        float t = blend();
        CameraPose from;
        CameraPose to = rigPose();
        if (flightFrom != null) {
            from = flightFrom;
        } else if (phase == Phase.EXITING) {
            from = new CameraPose(eye, eyeYaw, eyePitch);
            if (exitFrom != null) {
                to = exitFrom;
            }
        } else {
            from = new CameraPose(eye, startYaw, startPitch);
        }
        Vec3 path = to.position().subtract(from.position());
        Vec3 pos = from.position().add(path.scale(t)).add(arc(path).scale(Math.sin(Math.PI * t)));
        float yaw = from.yaw() + Mth.wrapDegrees(to.yaw() - from.yaw()) * t;
        float pitch = Mth.lerp(t, from.pitch(), to.pitch());
        lastPose = new CameraPose(pos, yaw, pitch);
        return lastPose;
    }

    /**
     * Which way and how far the middle of a flight along {@code path} bows out of the straight line: up, square to the path, by a
     * small part of its length. Flying in and up to a station the camera swings up and over onto it rather than sliding along a
     * rail; going over to a neighbour beside it, it makes a small hop.
     */
    private static Vec3 arc(Vec3 path) {
        double length = path.length();
        if (length < 1.0E-4) {
            return Vec3.ZERO;
        }
        Vec3 along = path.scale(1.0 / length);
        // Up, less its part along the path: square to the path, in the upright plane through it.
        Vec3 bow = new Vec3(0.0, 1.0, 0.0).subtract(along.scale(along.y));
        double size = bow.length();
        if (size < 1.0E-3) {
            return Vec3.ZERO;
        }
        return bow.scale(Math.max(ARC_HEIGHT, length * ARC_SHARE) / size);
    }

    /** Where the camera is at the rig this frame: the seat's or the rig's shot, moved by the inventory shot and a glance. */
    private CameraPose rigPose() {
        CameraRig rig = rig();
        Vector3f position = new Vector3f(basePosition);
        Vector3f target = new Vector3f(baseTarget);
        float shot = inventoryShot();
        if (shot > 0.0F) {
            com.pockyl.diegesis.api.scene.CameraShot inventory = rig.inventory().get();
            position.lerp(inventory.position(), shot);
            target.lerp(inventory.target(), shot);
        }
        Glance look = FocusInput.get().look();
        if (look.amount() > 0.0F) {
            position.lerp(look.shot().position(), look.amount());
            target.lerp(look.shot().target(), look.amount());
        }
        mirrored(position).add(move);
        mirrored(target).add(move);
        orbited(position, target);
        // Where the scene comes to rest: a held scene rises into place while the view goes to it, the camera must not ride along.
        Vec3 rigPos = station.toWorldSteady(position.x(), position.y(), position.z());
        Vec3 rigTarget = station.toWorldSteady(target.x(), target.y(), target.z());
        Vec3 dir = rigTarget.subtract(rigPos);
        float rigYaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        float rigPitch = (float) -Math.toDegrees(Math.atan2(dir.y, Math.sqrt(dir.x * dir.x + dir.z * dir.z)));
        return new CameraPose(rigPos, rigYaw, rigPitch);
    }

    /** The field of view while focused, blended from the player's {@code original}. */
    public double fov(double original) {
        playerFov = original;
        if (phase == Phase.IDLE) {
            return original;
        }
        CameraRig rig = rig();
        CameraShot seat = seatShot(rig);
        float rigFov = seat != null && seat.fov() > 0.0F ? seat.fov() : rig.fov();
        float shot = inventoryShot();
        if (shot > 0.0F && rig.inventory().get().fov() > 0.0F) {
            rigFov = Mth.lerp(shot, rigFov <= 0.0F ? (float) original : rigFov, rig.inventory().get().fov());
        }
        Glance look = FocusInput.get().look();
        if (look.amount() > 0.0F && look.shot().fov() > 0.0F) {
            rigFov = Mth.lerp(look.amount(), rigFov <= 0.0F ? (float) original : rigFov, look.shot().fov());
        }
        double there = rigFov <= 0.0F ? original : keepWidth(rigFov, rig.keepWidth());
        if (flightFrom != null) {
            lastFov = zoom(blend(), flightFromFov > 0.0 ? flightFromFov : there, there);
        } else if (phase == Phase.EXITING && exitFrom != null) {
            lastFov = zoom(blend(), original, exitFromFov);
        } else {
            lastFov = zoom(blend(), original, there);
        }
        return lastFov;
    }

    /**
     * The field of view {@code t} of the way from {@code from} to {@code to} degrees, evenly in how much the picture is magnified:
     * evenly in degrees, most of a zoom in came at the end of the flight, after the camera had nearly arrived.
     */
    private static double zoom(float t, double from, double to) {
        double a = Math.tan(Math.toRadians(Clamp.clamp(from, 1.0, 179.0)) / 2.0);
        double b = Math.tan(Math.toRadians(Clamp.clamp(to, 1.0, 179.0)) / 2.0);
        return 2.0 * Math.toDegrees(Math.atan(a * Math.pow(b / a, t)));
    }

    /**
     * The vertical field of view that shows the width {@code fov} shows in a window of shape {@code keep} (width / height), when
     * the window is narrower: the game keeps the vertical field, so a 4:3 window or a tall one lost the sides of the shot, where
     * stations put their books.
     */
    private static double keepWidth(double fov, float keep) {
        Window window = Minecraft.getInstance().getWindow();
        double aspect = window.getHeight() > 0 ? (double) window.getWidth() / window.getHeight() : keep;
        if (keep <= 0.0F || aspect >= keep) {
            return fov;
        }
        double wider = 2.0 * Math.toDegrees(Math.atan(Math.tan(Math.toRadians(fov) / 2.0) * keep / aspect));
        return Math.min(wider, 170.0);
    }

    /** How far the camera is towards the rig's inventory shot, 0 to 1, eased; 0 without one. */
    private float inventoryShot() {
        if (station == null || rig().inventory().isEmpty() || phase == Phase.IDLE) {
            return 0.0F;
        }
        return Easing.inOutCubic(FocusInput.get().inventoryReveal());
    }

    /** Turns the player to the station, so the people around see them look at it. */
    private void lookAtStation(LocalPlayer player) {
        Vec3 eye = player.getEyePosition();
        org.joml.Vector3fc target = rig().target();
        // A held scene's middle is where the shot looks, in front of the face; a block's is its top.
        Vec3 center = station.isHeld() ? station.toWorldSteady(target.x(), target.y(), target.z())
                : station.center().add(0.0, 0.3, 0.0);
        Vec3 dir = center.subtract(eye);
        player.setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
        player.setXRot((float) -Math.toDegrees(Math.atan2(dir.y, Math.sqrt(dir.x * dir.x + dir.z * dir.z))));
        player.yHeadRot = player.getYRot();
    }

    /** Hides or shows the HUD as F1 does (Minecraft 26.x keeps the flag in its HUD, which only toggles it). */
    private static void setHudHidden(Minecraft minecraft, boolean hidden) {
        if (minecraft.gui.hud.isHidden() != hidden) {
            minecraft.gui.hud.toggle();
        }
    }

    public record CameraPose(Vec3 position, float yaw, float pitch) {
    }

    private enum Phase {
        IDLE, ENTERING, FOCUSED, EXITING
    }
}
