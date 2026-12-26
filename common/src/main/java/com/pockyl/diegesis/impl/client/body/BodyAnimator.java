package com.pockyl.diegesis.impl.client.body;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.player.PlayerGesture;
import com.pockyl.diegesis.api.scene.player.PlayerGrip;
import com.pockyl.diegesis.api.scene.player.PlayerOptions;
import com.pockyl.diegesis.api.station.Authority;
import com.pockyl.diegesis.impl.action.StationAction;
import com.pockyl.diegesis.impl.body.BodyMath;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.ClientStations;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.focus.FocusInput;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import com.pockyl.diegesis.impl.network.BodyState;
import com.pockyl.diegesis.impl.network.Packets;
import com.pockyl.diegesis.platform.ClientPlatform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * The models of the players working at stations, on this client: the local player's own (driven by what they do in the
 * scene, and told to the server at a low rate) and the others' (driven by what the server passes on). Each is a
 * {@link BodyAnimation}; this class keeps them, steps them once a frame and hands them to the hooks that draw players.
 */
public final class BodyAnimator {
    private static final BodyAnimator INSTANCE = new BodyAnimator();
    /** The hand's place goes to the server only once it moved this far (pixels); how often: {@link BodyState#isDue}. */
    private static final float SEND_MOVE = 0.75F;
    /** A control being moved keeps its gesture for this long after its last step. */
    private static final float TURN_LINGER = 0.3F;
    /** The key the lasting gesture of {@code StationView.playGesture} is kept under. */
    private static final String BY_CODE = "code";
    /** The game's own arm swing, where nothing else can be shown, at most this often. */
    private static final long SWING_INTERVAL_MS = 300L;
    /**
     * From a third-person view the player's own body is drawn until the camera has come this far to the station, and again from
     * there on the way back: it sets off and comes home in the picture, but never stands in the scene.
     */
    private static final float SELF_GONE = 0.45F;
    /** How far apart (blocks) the models of players at one station stand. */
    private static final float SIDE_BY_SIDE = 0.95F;
    /**
     * The hand stays where it last worked for this long (seconds) after the cursor left everything: between two things, or
     * over the gap between two slots, it does not drop to the model's side and come up again.
     */
    private static final float REACH_LINGER = 0.7F;
    /** How long (seconds) after an act of the player (a press, a take, a put) the hand is at the place of it. */
    private static final float ACT_REACH = 0.6F;
    /** The least time (seconds) between two gestures to the pockets, and how long after a take the hand goes there. */
    private static final float POCKET_APART = 0.45F;
    private static final float POCKET_AFTER_TAKE = 0.45F;
    /**
     * The cursor on a thing of the scene ends the reading after this long (seconds): passing over one on the way back to the
     * book does not.
     */
    private static final float BOOK_GRACE = 0.3F;
    /** Seconds of nothing to do before the first idle gesture, and between two (from, to). */
    private static final float IDLE_FIRST = 3.0F;
    private static final float IDLE_EVERY = 3.0F;
    private static final float IDLE_MORE = 3.0F;

    /** How many frames a player read for drawing may go without a posed model before another mod is taken to draw them. */
    private static final int WATCH_FRAMES = 3;

    private final Map<UUID, BodyAnimation> animations = new HashMap<>();
    private final Map<UUID, Remote> remotes = new HashMap<>();
    private ClientLevel level;
    private long lastFrame = Util.getNanos();

    // What the local player's own model is told.
    private ClientStation localStation;
    private BodyState sent = BodyState.NONE;
    private long sentAt;
    private final Vector3f lastTarget = new Vector3f();
    /** For how long (seconds) the hand has had nothing to do; negative before its first reach here. */
    private float idleFor = -1.0F;
    private float acted = Float.MAX_VALUE;
    /** What the cursor carried a frame ago; null before the first frame at a station. */
    private Item lastCarried;
    /** What the station's code put into the model's hand as a tool, for while the cursor carries nothing. */
    private ItemStack handItem = ItemStack.EMPTY;
    private float sincePocket = Float.MAX_VALUE;
    /** A pocket gesture that waits for the one before it (a thing taken and put away in one click), and for how long. */
    private String queuedPocket = "";
    private float queuedIn;
    /** The node the station's code put into the hand, by id, or empty. */
    private String asked = "";
    /** For how long (seconds) the cursor has been off the station's book, and whether the station's code says the player reads. */
    private float sinceBook = Float.MAX_VALUE;
    private boolean askedReading;
    private String heldGesture = "";
    private String heldBy = "";
    private float heldFor;
    private String shot = "";
    private int beat;
    /** Seconds until the next idle gesture ({@code on.idle}) while the model stands with nothing to do. */
    private float fidgetIn = IDLE_FIRST;
    /** The idle gesture played last: not the next one. */
    private String lastIdle = "";
    /** Where the local player's cursor is on their station, in the world: what a model in the way fades for. */
    private Vec3 looked;
    private long lastSwing;

    /**
     * The models of this frame: the game reads each player into a render state and draws from that alone, so the state is
     * what leads from a model being posed back to its player's stance. A state lives for a frame; its entry goes with it.
     */
    private final Map<EntityRenderState, BodyAnimation> drawn = new WeakHashMap<>();
    /**
     * Players whose models were not posed for a few frames while they were read for drawing: another mod draws them with a
     * model of its own (Yes Steve Model), which takes no stance. Their model is that mod's alone, and it stays where the player
     * stands. A few frames, not one: a shader's shadow pass reads a player again before the first reading is drawn.
     */
    private final Set<UUID> drawnByOthers = new HashSet<>();
    /** The other players at stations read this frame and the last, by state, and when each was last read and posed. */
    private final Map<EntityRenderState, UUID> watched = new WeakHashMap<>();
    private final Map<UUID, Watch> watches = new HashMap<>();
    private int frameCount;
    // The player being read for drawing now, turned to its station for the length of the reading.
    private LivingEntity turned;
    private float bodyRot;
    private float bodyRotOld;
    private float headRot;
    private float headRotOld;

    private PlayerOptions.Self selfOverride;

    private BodyAnimator() {
    }

    public static BodyAnimator get() {
        return INSTANCE;
    }

    /** Steps every model once; called at the start of each frame, before anything is drawn. */
    public void frame() {
        frameCount++;
        long now = Util.getNanos();
        float dt = Math.min((now - lastFrame) / 1.0e9F, 0.1F);
        lastFrame = now;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            clear();
            return;
        }
        if (minecraft.level != level) {
            // Another level on the same server: the one left behind is told that the model is gone from its station.
            tellLeft();
            clear();
            level = minecraft.level;
        }
        driveLocal(minecraft.player, dt);
        if (animations.isEmpty() && remotes.isEmpty()) {
            return;
        }
        driveRemotes(minecraft.player);
        ClientStations.get().keepModelOnly(this::worksAt);
        float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Iterator<BodyAnimation> iterator = animations.values().iterator();
        while (iterator.hasNext()) {
            BodyAnimation animation = iterator.next();
            if (animation.player().isRemoved() || animation.player().level() != level) {
                animation.dropWork();
                iterator.remove();
                continue;
            }
            animation.update(dt, partialTick);
            if (animation.isFinished()) {
                animation.dropWork();
                iterator.remove();
            }
        }
    }

    private void clear() {
        animations.values().forEach(BodyAnimation::dropWork);
        animations.clear();
        remotes.clear();
        drawnByOthers.clear();
        watched.clear();
        watches.clear();
        localStation = null;
        sent = BodyState.NONE;
        turned = null;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The local player
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * The camera came back behind the own eyes in this very frame, after the models took their stance: without this the own model
     * was drawn at the station once more, right before the eyes (First-person Model).
     */
    public void landed() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && handStation(FocusController.get()) == null && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            dropOwn(player);
        }
    }

    /**
     * Back behind the own eyes, the own model is where the player stands at once: a body drawn in first person (First-person
     * Model) or a shader's shadow would trail behind the camera. Other players still see it walk back.
     */
    private void dropOwn(LocalPlayer player) {
        BodyAnimation own = animations.remove(player.getUUID());
        if (own != null) {
            own.dropWork();
        }
    }

    private void driveLocal(LocalPlayer player, float dt) {
        FocusController focus = FocusController.get();
        ClientStation byHand = handStation(focus);
        ClientStation station = byHand != null ? byHand : focus.station();
        boolean active = (byHand != null || focus.isActive() && !focus.isExiting() && station != null && station.isFocused())
                && station != null && station.scene() != null && station.scene().definition().player().animation();
        if (!active) {
            if (localStation != null) {
                BodyAnimation animation = animations.get(player.getUUID());
                if (animation != null) {
                    animation.leave();
                }
                tellLeft();
                localStation = null;
            }
            if (!focus.isActive() && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
                dropOwn(player);
            }
            return;
        }
        BodyAnimation animation = animations.get(player.getUUID());
        if (station != localStation || animation == null || animation.station() != station || animation.isLeaving()) {
            if (station != localStation) {
                // Over from another station: that one is left, also where this one's model is shown to nobody.
                tellLeft();
            }
            // The first frame here, or over from the station next to it: the model walks on from where it is drawn.
            BodyAnimation next = body(player, station);
            if (animation != null && animation.player() == player) {
                next.carryOn(animation);
            }
            if (animation != null) {
                animation.dropWork();
            }
            animations.put(player.getUUID(), next);
            animation = next;
            localStation = station;
            heldGesture = "";
            heldBy = "";
            shot = "";
            sent = BodyState.NONE;
            idleFor = -1.0F;
            acted = Float.MAX_VALUE;
            lastCarried = null;
            handItem = ItemStack.EMPTY;
            sincePocket = Float.MAX_VALUE;
            queuedPocket = "";
            asked = "";
            sinceBook = Float.MAX_VALUE;
            askedReading = false;
        }
        if (!heldGesture.isEmpty() && heldFor != Float.POSITIVE_INFINITY) {
            heldFor -= dt;
            if (heldFor <= 0.0F) {
                heldGesture = "";
                heldBy = "";
            }
        }
        PlayerOptions options = station.scene().definition().player();
        FocusInput.Work work = focus.isInteractive() ? FocusInput.get().work(station) : null;
        // The cursor on the station's book is the player reading: the hand has no work there.
        boolean onBook = work != null && work.node() != null && !work.held() && options.book().isBook(work.node().id());
        if (onBook) {
            work = null;
        }
        // A thing the station put into the hand, or a tool held whenever it shows, comes before what the cursor is at.
        NodeInstance tool = focus.isInteractive() ? tool(station, options) : null;
        String grip = "";
        if (tool != null) {
            Vector3fc at = options.grip(tool.id()).orElse(PlayerGrip.ORIGIN).at();
            lastTarget.set(tool.toScene(at.x(), at.y(), at.z()));
            grip = tool.id();
        } else if (work != null) {
            lastTarget.set(work.point());
            grip = work.held() ? work.node().id() : "";
        }
        Item carried = focus.isInteractive() ? player.containerMenu.getCarried().getItem() : Items.AIR;
        // A pointer that carries and works nothing says nothing to those who watch: the hand goes to a thing when the player
        // takes, carries, puts, holds or works it, and while a gesture plays there. Where the pointer is stays known for those.
        acted = Math.min(acted + dt, 1.0e6F);
        // The player's inventory is the model's pockets: what comes out of it or goes into it passes the model's hip.
        sincePocket = Math.min(sincePocket + dt, 1.0e6F);
        if (lastCarried != null && carried != lastCarried && FocusInput.get().hoveredInventorySlot() >= 0) {
            if (lastCarried == Items.AIR) {
                pocket(options, PlayerOptions.POCKET_OUT);
            } else if (carried == Items.AIR) {
                pocket(options, PlayerOptions.POCKET_IN);
            }
        }
        lastCarried = carried;
        if (!queuedPocket.isEmpty()) {
            queuedIn -= dt;
            if (queuedIn <= 0.0F) {
                String queued = queuedPocket;
                queuedPocket = "";
                pocket(options, queued);
            }
        }
        boolean busy = tool != null || work != null && (work.worked() || carried != Items.AIR) || !heldGesture.isEmpty()
                || acted < ACT_REACH;
        idleFor = busy ? 0.0F : idleFor < 0.0F ? idleFor : idleFor + dt;
        Vector3fc target = station.scene().definition().camera().target();
        looked = work != null ? station.toWorld(work.point().x(), work.point().y(), work.point().z())
                : station.toWorldSteady(target.x(), target.y(), target.z());
        BodyAnimation walking = animations.get(player.getUUID());
        fidget(options, dt, busy || onBook || askedReading || walking != null && walking.occupied());
        sinceBook = onBook || askedReading ? 0.0F : Math.min(sinceBook + dt, 1.0e6F);
        // Reading goes on for a moment after the cursor has left the book, and ends when the hand has work to do.
        boolean reading = options.book().enabled() && focus.isInteractive() && tool == null && carried == Items.AIR
                && sinceBook < (busy ? BOOK_GRACE : options.book().linger());
        boolean reaching = !reading && (busy || idleFor >= 0.0F && idleFor < REACH_LINGER);
        // A tool is in the model's fist: what the game knows as one on the cursor, or what the station put into the hand.
        Item inHand = carried;
        boolean asTool = carried.components().has(net.minecraft.core.component.DataComponents.TOOL);
        if (carried == Items.AIR && !handItem.isEmpty() && focus.isInteractive()) {
            inHand = handItem.getItem();
            asTool = true;
        }
        BodyState next = new BodyState(true, reaching, lastTarget, heldGesture, shot, beat, inHand, grip, reading,
                asTool && options.reach().tool().enabled());
        // Worked by tracked hands (VR): the model's arms go where the hands are, for those around too when their server
        // passes the hands on.
        BodyState mine = station == handStation(focus) ? next.withHands(trackedHands(station)) : next;
        animation.setState(mine);
        share(station, ClientStations.get().serverHasFeature(BodyState.FEATURE_HANDS) ? mine : next);
    }

    /**
     * The station worked at by tracked hands (VR, the camera not flown to it), or null. Not one on the player's own hand: they go
     * about with it, and their model walks as ever.
     */
    private static ClientStation handStation(FocusController focus) {
        if (!com.pockyl.diegesis.impl.client.hands.Hands.isActive() || focus.isActive()) {
            return null;
        }
        ClientStation station = com.pockyl.diegesis.impl.client.hands.HandsSession.station();
        return station != null && !station.isOnHand() && com.pockyl.diegesis.impl.client.hands.HandsSession.isAt(station) ? station : null;
    }

    /** Where the tracked hands are, in the station's own space. */
    private static BodyState.Hands trackedHands(ClientStation station) {
        com.pockyl.diegesis.impl.client.hands.HandPose main = com.pockyl.diegesis.impl.client.hands.Hands.pose(
                net.minecraft.world.InteractionHand.MAIN_HAND);
        com.pockyl.diegesis.impl.client.hands.HandPose off = com.pockyl.diegesis.impl.client.hands.Hands.pose(
                net.minecraft.world.InteractionHand.OFF_HAND);
        Vector3f mainAt = main == null ? new Vector3f()
                : com.pockyl.diegesis.impl.client.hands.Hands.palmAt(station, main, new org.joml.Matrix4f());
        Vector3f offAt = off == null ? new Vector3f()
                : com.pockyl.diegesis.impl.client.hands.Hands.palmAt(station, off, new org.joml.Matrix4f());
        return new BodyState.Hands(mainAt, offAt, main != null, off != null);
    }

    /**
     * The node the model has in its hand whatever the cursor does: the one the station's code asked for, else the first shown
     * node whose grip holds whenever it shows; null for none.
     */
    private NodeInstance tool(ClientStation station, PlayerOptions options) {
        if (!asked.isEmpty()) {
            NodeInstance node = station.scene().node(asked);
            if (node != null && node.isVisible()) {
                return node;
            }
        }
        for (Map.Entry<String, PlayerGrip> entry : options.grips().entrySet()) {
            if (entry.getValue().when() == PlayerGrip.When.SHOWN) {
                NodeInstance node = station.scene().node(entry.getKey());
                if (node != null && node.isVisible()) {
                    return node;
                }
            }
        }
        return null;
    }

    /**
     * Puts the node {@code node} into the model's hand, by the scene's grip for it or by its own place, until
     * {@link #releaseNode}: for a tool the station's code moves. False when the scene has no such node or nobody works here.
     */
    public boolean holdNode(ClientStation station, String node) {
        if (station != localStation || station.scene() == null || station.scene().node(node) == null) {
            return false;
        }
        asked = node;
        return true;
    }

    /** What the station's code says the model holds as a tool while the cursor carries nothing; empty for nothing. */
    public void setHandItem(ClientStation station, ItemStack tool) {
        if (station == localStation) {
            handItem = tool == null ? ItemStack.EMPTY : tool;
        }
    }

    /** Takes the node the station's code put into the model's hand out of it. */
    public void releaseNode(ClientStation station) {
        if (station == localStation) {
            asked = "";
        }
    }

    /**
     * Says whether the local player reads at {@code station} (a book or a panel of the station's own that is no node of its
     * scene): the model has its book out for as long. False when the scene's model does not read or nobody works here.
     */
    public boolean setReading(ClientStation station, boolean reading) {
        if (station != localStation || station.scene() == null || !station.scene().definition().player().book().enabled()) {
            return false;
        }
        askedReading = reading;
        return true;
    }

    /** Whether the players around can be shown this station's models: the server has the library and passes them on. */
    private static boolean canShare(ClientStation station) {
        // A station the server runs nothing of is passed on too while it stands at a block: the server only needs the library.
        if (station.type().authority() != Authority.SERVER && (station.isHeld() || station.isEntity())) {
            return false;
        }
        return ClientPlatform.INSTANCE.serverHasChannel() && ClientStations.get().serverHasFeature(BodyState.FEATURE);
    }

    private void share(ClientStation station, BodyState next) {
        long now = Util.getMillis();
        if (!canShare(station) || next.isNear(sent, SEND_MOVE) || !BodyState.isDue(sent, next, now - sentAt)) {
            return;
        }
        sent = next;
        sentAt = now;
        ClientPlatform.INSTANCE.sendToServer(new Packets.BodyUpdate(station.pos(), station.facing(), Math.round(station.turn()), next));
    }

    /**
     * Tells the server that the local player's model has left the station it was told to be at. Said once and at once,
     * whatever went out a moment ago: nothing says it again.
     */
    private void tellLeft() {
        if (localStation != null && sent.active() && Minecraft.getInstance().getConnection() != null && canShare(localStation)) {
            ClientPlatform.INSTANCE.sendToServer(new Packets.BodyUpdate(localStation.pos(), localStation.facing(),
                    Math.round(localStation.turn()), BodyState.NONE));
            sentAt = Util.getMillis();
        }
        sent = BodyState.NONE;
    }

    /** Something the local player did in the scene: the gesture the scene gives that action plays. */
    public void onEvent(ClientStation station, SceneEvent event) {
        if (station != localStation || station.scene() == null) {
            return;
        }
        PlayerOptions options = station.scene().definition().player();
        if (event instanceof SceneEvent.Click click) {
            play(options, PlayerOptions.CLICK, click.node());
        } else if (event instanceof SceneEvent.ButtonPressed) {
            play(options, PlayerOptions.PRESS, null);
        } else if (event instanceof SceneEvent.Grab grab) {
            play(options, PlayerOptions.GRAB, grab.node());
        } else if (event instanceof SceneEvent.Release release) {
            play(options, PlayerOptions.RELEASE, release.node());
        } else if (event instanceof SceneEvent.Shake shake) {
            play(options, PlayerOptions.SHAKE, shake.node());
        } else if (event instanceof SceneEvent.Pour pour) {
            if (pour.pouring()) {
                hold(options, PlayerOptions.POUR, pour.node(), Float.POSITIVE_INFINITY);
            } else {
                release(PlayerOptions.POUR);
            }
        } else if (event instanceof SceneEvent.ControlMoved) {
            hold(options, PlayerOptions.TURN, null, TURN_LINGER);
        } else if (event instanceof SceneEvent.Stroke stroke) {
            if (stroke.phase() == SceneEvent.Stroke.Phase.END) {
                release(PlayerOptions.STROKE);
            } else if (stroke.phase() != SceneEvent.Stroke.Phase.HOVER && !heldBy.equals(PlayerOptions.STROKE)) {
                hold(options, PlayerOptions.STROKE, stroke.node(), Float.POSITIVE_INFINITY);
            }
        }
    }

    /** An action the local player sends from the scene; {@code handEmpty} is whether their cursor held nothing before it. */
    public void onAction(ClientStation station, StationAction action, boolean handEmpty) {
        if (station != localStation || station.scene() == null) {
            return;
        }
        PlayerOptions options = station.scene().definition().player();
        if (action instanceof StationAction.Click click && click.kind() == StationAction.ClickKind.PUT_AWAY) {
            if (!handEmpty) {
                pocket(options, PlayerOptions.POCKET_IN);
            }
        } else if (action instanceof StationAction.Click click && click.kind() == StationAction.ClickKind.QUICK_MOVE) {
            if (click.target() instanceof StationAction.Target.Inventory) {
                pocket(options, PlayerOptions.POCKET_OUT);
            } else {
                // Taken off the station and put away in one click: the hand takes it, then goes to the pocket.
                play(options, PlayerOptions.TAKE, null);
                queuedPocket = PlayerOptions.POCKET_IN;
                queuedIn = POCKET_AFTER_TAKE;
            }
        } else if (action instanceof StationAction.Place) {
            play(options, PlayerOptions.PLACE, null);
        } else if (action instanceof StationAction.Click click && !(click.target() instanceof StationAction.Target.Inventory)
                && click.kind() != StationAction.ClickKind.PUT_AWAY) {
            play(options, handEmpty ? PlayerOptions.TAKE : PlayerOptions.PLACE, null);
        }
    }

    /**
     * Work for the model of {@code player} at the station at {@code pos} ({@code DiegesisClient.queueWork}); false when there is no
     * model at work there on this client, or one that is not drawn as this library animates it.
     */
    public boolean queueWork(BlockPos pos, UUID player, com.pockyl.diegesis.api.client.ModelWork work) {
        BodyAnimation animation = animations.get(player);
        if (animation == null || !animation.station().pos().equals(pos) || animation.isLeaving() || !animation.fits()
                || of(animation.player()) == null) {
            return false;
        }
        animation.queue(work);
        return true;
    }

    /** Forgets a piece of work given with {@link #queueWork} ({@code DiegesisClient.cancelWork}); false when it was not there. */
    public boolean cancelWork(BlockPos pos, UUID player, com.pockyl.diegesis.api.client.ModelWork work) {
        BodyAnimation animation = animations.get(player);
        return animation != null && animation.station().pos().equals(pos) && animation.cancel(work);
    }

    /** A gesture asked for by name from a station's code; false when the scene has no such gesture or nobody works here. */
    public boolean playGesture(ClientStation station, String name) {
        if (station != localStation || station.scene() == null) {
            return false;
        }
        Optional<PlayerGesture> gesture = station.scene().definition().player().gesture(name);
        if (gesture.isEmpty()) {
            return false;
        }
        if (gesture.get().hold()) {
            heldGesture = name;
            heldBy = BY_CODE;
            heldFor = Float.POSITIVE_INFINITY;
        } else {
            shoot(station.scene().definition().player(), name);
        }
        return true;
    }

    /** Ends the lasting gesture a station's code started. */
    public void stopGesture(ClientStation station) {
        if (station == localStation) {
            release(BY_CODE);
        }
    }

    /** A thing out of the pockets or into them; left out when the one before it has hardly begun (quick clicks). */
    private void pocket(PlayerOptions options, String action) {
        if (sincePocket < POCKET_APART) {
            return;
        }
        sincePocket = 0.0F;
        play(options, action, null);
    }

    private void play(PlayerOptions options, String action, String node) {
        Optional<String> name = options.gestureFor(action, node);
        if (name.isEmpty()) {
            return;
        }
        Optional<PlayerGesture> gesture = options.gesture(name.get());
        if (gesture.isPresent() && gesture.get().hold()) {
            // A lasting gesture given to a single act runs for its own length.
            heldGesture = name.get();
            heldBy = action;
            heldFor = gesture.get().seconds();
        } else if (gesture.isPresent()) {
            shoot(options, name.get());
        }
    }

    /**
     * Now and then, while the model stands with nothing to do, one of the scene's idle gestures ({@code on.idle}, several apart
     * by commas, by chance, never the same twice running): a look up, a sway. It reaches for nothing, so it moves no one round
     * the station.
     */
    private void fidget(PlayerOptions options, float dt, boolean busy) {
        if (busy) {
            fidgetIn = Math.max(fidgetIn, IDLE_FIRST);
            return;
        }
        fidgetIn -= dt;
        if (fidgetIn > 0.0F) {
            return;
        }
        java.util.Random random = java.util.concurrent.ThreadLocalRandom.current();
        fidgetIn = IDLE_EVERY + random.nextFloat() * IDLE_MORE;
        String names = options.on().get(PlayerOptions.IDLE);
        if (names == null || names.isEmpty() || names.equals(PlayerOptions.NONE)) {
            return;
        }
        String name = choose(names, lastIdle, random);
        if (options.gesture(name).isPresent() && !options.gesture(name).get().hold()) {
            // The rest after it, counted from its end (the model is busy while it plays): its own, or the library's.
            float rest = options.gesture(name).get().rest();
            if (rest >= 0.0F) {
                fidgetIn = rest;
            }
            lastIdle = name;
            shot = name;
            beat = beat + 1 & 0xFF;
        }
    }

    /**
     * One of {@code names} (gestures apart by commas, each may be weighted as {@code name*2}), by chance after the weights, and
     * not {@code last} while there is another; empty for none.
     */
    static String choose(String names, String last, java.util.Random random) {
        if (names == null || names.isEmpty() || names.equals(PlayerOptions.NONE)) {
            return "";
        }
        String[] each = names.split(",");
        String[] name = new String[each.length];
        float[] weight = new float[each.length];
        float total = 0.0F;
        int kinds = 0;
        for (int i = 0; i < each.length; i++) {
            String entry = each[i].trim();
            int star = entry.indexOf('*');
            name[i] = (star < 0 ? entry : entry.substring(0, star)).trim();
            float w = 1.0F;
            if (star >= 0) {
                try {
                    w = Math.max(0.0F, Float.parseFloat(entry.substring(star + 1).trim()));
                } catch (NumberFormatException e) {
                    w = 1.0F;
                }
            }
            weight[i] = name[i].isEmpty() ? 0.0F : w;
            if (weight[i] > 0.0F && !name[i].equals(last)) {
                kinds++;
            }
        }
        for (int i = 0; i < each.length; i++) {
            if (kinds > 0 && name[i].equals(last)) {
                weight[i] = 0.0F;
            }
            total += weight[i];
        }
        if (total <= 0.0F) {
            return "";
        }
        float at = random.nextFloat() * total;
        for (int i = 0; i < each.length; i++) {
            at -= weight[i];
            if (at < 0.0F && weight[i] > 0.0F) {
                return name[i];
            }
        }
        for (int i = each.length - 1; i >= 0; i--) {
            if (weight[i] > 0.0F) {
                return name[i];
            }
        }
        return "";
    }

    private void shoot(PlayerOptions options, String name) {
        shot = name;
        acted = 0.0F;
        beat = beat + 1 & 0xFF;
        LocalPlayer player = Minecraft.getInstance().player;
        long now = Util.getMillis();
        BodyAnimation own = player == null ? null : animations.get(player.getUUID());
        boolean shown = localStation != null && canShare(localStation) && (own == null || own.fits());
        if (player != null && options.swing() && localStation != null && !shown && now - lastSwing >= SWING_INTERVAL_MS) {
            // Nobody can be shown the model at work, or it does not work here at all: the game's own swing is what every player sees.
            lastSwing = now;
            player.swing(InteractionHand.MAIN_HAND);
        }
    }

    private void hold(PlayerOptions options, String action, String node, float seconds) {
        Optional<String> name = options.gestureFor(action, node);
        if (name.isPresent() && options.gesture(name.get()).isPresent()) {
            heldGesture = name.get();
            heldBy = action;
            heldFor = seconds;
        }
    }

    private void release(String by) {
        if (heldBy.equals(by)) {
            heldGesture = "";
            heldBy = "";
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The players around
    // ---------------------------------------------------------------------------------------------------------------

    /** What the server passed on of another player at the station at {@code pos}. */
    public void remote(BlockPos pos, UUID player, BodyState state) {
        remote(pos, player, Direction.NORTH, 0, state);
    }

    /**
     * What the server passed on of another player at the station at {@code pos}; {@code facing} and {@code turn} are how its
     * scene stands on that player's client, for a station this client has no word of from the server.
     */
    public void remote(BlockPos pos, UUID player, Direction facing, int turn, BodyState state) {
        Remote known = remotes.get(player);
        if (state.active()) {
            if (known != null && known.pos.equals(pos)) {
                known.facing = facing;
                known.turn = turn;
                known.state = state;
            } else {
                remotes.put(player, new Remote(pos.immutable(), facing, turn, state));
            }
            return;
        }
        if (known != null && known.pos.equals(pos)) {
            remotes.remove(player);
            BodyAnimation animation = animations.get(player);
            if (animation != null) {
                animation.leave();
            }
        }
    }

    /** The station at {@code pos} is no longer shown here: the models at it go back. */
    public void forget(BlockPos pos) {
        Iterator<Map.Entry<UUID, Remote>> iterator = remotes.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Remote> entry = iterator.next();
            if (entry.getValue().pos.equals(pos)) {
                BodyAnimation animation = animations.get(entry.getKey());
                if (animation != null) {
                    animation.leave();
                }
                iterator.remove();
            }
        }
    }

    private boolean worksAt(BlockPos pos) {
        for (Remote remote : remotes.values()) {
            if (remote.pos.equals(pos)) {
                return true;
            }
        }
        return false;
    }

    private void driveRemotes(LocalPlayer local) {
        Iterator<Map.Entry<UUID, Remote>> iterator = remotes.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Remote> entry = iterator.next();
            UUID id = entry.getKey();
            if (id.equals(local.getUUID())) {
                continue;
            }
            Remote remote = entry.getValue();
            BodyAnimation animation = animations.get(id);
            if (level.isLoaded(remote.pos)) {
                remote.seen = true;
            } else if (remote.seen) {
                // The block has gone out of sight: the server tells this client no more of it, the model's leave neither. It
                // tells all of it again when the block is back.
                if (animation != null) {
                    animation.leave();
                }
                iterator.remove();
                continue;
            }
            // Either may not be here yet: the player not in sight, the station's first state still on its way.
            Player player = level.getPlayerByUUID(id);
            if (!(player instanceof AbstractClientPlayer client)) {
                continue;
            }
            ClientStation station = ClientStations.get().forModel(remote.pos, remote.facing, remote.turn);
            if (station == null) {
                if (animation != null && remote.seen && animation.station().pos().equals(remote.pos)) {
                    // The block is no station any more (broken, replaced): nothing is left to stand at.
                    animation.leave();
                }
                continue;
            }
            if (animation == null || animation.station() != station || animation.player() != client || animation.isLeaving()) {
                BodyAnimation next = body(client, station);
                if (animation != null && animation.player() == client) {
                    next.carryOn(animation);
                }
                if (animation != null) {
                    animation.dropWork();
                }
                animations.put(id, next);
                animation = next;
            }
            animation.setState(entry.getValue().state);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Drawing
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * How far (blocks) to its left {@code animation}'s model stands from the station's spot, so that several players working
     * there stand side by side: by its turn among them in the order of their ids, which every client knows alike.
     */
    float aside(BodyAnimation animation) {
        if (animations.size() < 2) {
            return 0.0F;
        }
        int count = 0;
        int before = 0;
        UUID own = animation.player().getUUID();
        for (BodyAnimation other : animations.values()) {
            if (other.station().pos().equals(animation.station().pos()) && !other.isLeaving()) {
                count++;
                if (other.player().getUUID().compareTo(own) < 0) {
                    before++;
                }
            }
        }
        return count < 2 ? 0.0F : (before - (count - 1) / 2.0F) * SIDE_BY_SIDE;
    }

    /** The models working at {@code station} now, not those on their way back. */
    List<BodyAnimation> at(ClientStation station) {
        List<BodyAnimation> at = new ArrayList<>();
        for (BodyAnimation animation : animations.values()) {
            if (animation.station().pos().equals(station.pos()) && !animation.isLeaving()) {
                at.add(animation);
            }
        }
        at.sort(java.util.Comparator.comparing(animation -> animation.player().getUUID()));
        return at;
    }

    /** The eyes of the first player whose model works at {@code station} on this client, or null. */
    public Vec3 workerEyes(ClientStation station) {
        List<BodyAnimation> working = at(station);
        return working.isEmpty() ? null : working.get(0).player().getEyePosition();
    }

    /**
     * Where a player whose model works at {@code station} holds something out, as their client last said: a thing carried in
     * the scene or a stack in the hand reaching for a place; null when nobody does.
     */
    public Vec3 heldOut(ClientStation station) {
        for (BodyAnimation animation : at(station)) {
            BodyState state = animation.bodyState();
            if (state.active() && state.reaching() && (state.carried() != net.minecraft.world.item.Items.AIR || !state.grip().isEmpty())) {
                return station.toWorld(state.target().x(), state.target().y(), state.target().z());
            }
        }
        return null;
    }

    /** The camera of the local player while they work at {@code station}; null while they do not. */
    Vec3 localEye(ClientStation station) {
        FocusController focus = FocusController.get();
        if (localStation == null || !localStation.pos().equals(station.pos()) || !focus.isActive() || focus.isExiting()) {
            return null;
        }
        return Minecraft.getInstance().gameRenderer.getMainCamera().position();
    }

    /** What the local player's cursor is on at {@code station}, or what its camera looks at; null while they do not work there. */
    Vec3 localLooked(ClientStation station) {
        return localStation != null && localStation.pos().equals(station.pos()) ? looked : null;
    }

    /**
     * Whether {@code entity} is a model at a station that fades it out of the way itself ({@code player.fade}): {@code clear_view}
     * leaves it whole, as it is drawn away from where its player stands (often by the camera, in the clear cone).
     */
    public boolean fadesItself(Entity entity) {
        if (animations.isEmpty()) {
            return false;
        }
        BodyAnimation animation = of(entity);
        return animation != null && animation.station().scene() != null
                && animation.station().scene().definition().player().fade() < 1.0F;
    }

    /** How much of the player of {@code state} is drawn (alpha): less for a model that stands in the way of the view. */
    public float drawnFade(Object state) {
        BodyAnimation animation = drawn.isEmpty() ? null : drawn.get(state);
        return animation == null ? 1.0F : animation.fade();
    }

    /** The animation of {@code entity}'s model, or null when it is drawn as the game draws it. */
    public BodyAnimation of(Entity entity) {
        if (animations.isEmpty() || !(entity instanceof Player)) {
            return null;
        }
        BodyAnimation animation = animations.get(entity.getUUID());
        if (animation == null || animation.player() != entity) {
            return null;
        }
        // A model of another mod's own has no stance to take: moved and turned to the station it would only slide there.
        if (drawnByOthers.contains(entity.getUUID())) {
            return null;
        }
        // While another mod draws the player its own way the model is theirs, once it is back from the station: it goes back
        // as it does when the station is left, not in one frame.
        return animation.shows() || !BodyCompat.yields(animation.player()) ? animation : null;
    }

    /** How far the head of {@code entity}'s model is from where the game has it over the drawn feet, or null for no model. */
    public Vec3 headShift(Entity entity) {
        BodyAnimation animation = of(entity);
        return animation == null ? null : animation.headShift();
    }

    /** How far from its player {@code entity}'s model is drawn, or null for not at all. */
    public Vec3 offset(Entity entity) {
        BodyAnimation animation = of(entity);
        return animation == null ? null : animation.offset();
    }

    /**
     * Before a player is read for drawing: turns it the way its model faces at the station. The game reads the facing from the
     * entity into its render state, so every renderer of it follows, and {@link #afterDraw} puts it back.
     */
    public void beforeDraw(Entity entity) {
        BodyAnimation animation = of(entity);
        if (animation == null || !animation.turns() || turned != null) {
            return;
        }
        LivingEntity living = animation.player();
        turned = living;
        bodyRot = living.yBodyRot;
        bodyRotOld = living.yBodyRotO;
        headRot = living.yHeadRot;
        headRotOld = living.yHeadRotO;
        // The head keeps its own turn on the body: the model's look at the work is laid over it with the stance.
        float head = Mth.wrapDegrees(headRot - bodyRot);
        living.yBodyRot = animation.yaw();
        living.yBodyRotO = animation.yaw();
        living.yHeadRot = animation.yaw() + head;
        living.yHeadRotO = animation.yaw() + head;
    }

    public void afterDraw(Entity entity) {
        if (turned != entity || turned == null) {
            return;
        }
        turned.yBodyRot = bodyRot;
        turned.yBodyRotO = bodyRotOld;
        turned.yHeadRot = headRot;
        turned.yHeadRotO = headRotOld;
        turned = null;
    }

    /**
     * After the game read {@code entity} into {@code state}: the state is drawn where the model stands, its hands hold what
     * the model's hands hold, and it leads to the stance when its models are posed.
     */
    public void extracted(Entity entity, EntityRenderState state) {
        if (state instanceof ArmedEntityRenderState armed && entity instanceof LivingEntity living) {
            leaveToScene(living, armed);
        }
        watch(entity, state);
        BodyAnimation animation = of(entity);
        if (animation == null || state == null) {
            return;
        }
        Vec3 offset = animation.offset();
        ModelShadow.cast(entity, state, offset, animation.groundOffset(), animation.airborne());
        state.x += offset.x;
        state.y += offset.y;
        state.z += offset.z;
        drawn.put(state, animation);
        BodyCompat.keepOut(animation.player(), state, animation.others());
        if (state.nameTagAttachment != null) {
            // The name goes with the head: risen on a stool, sunk on a seat, leant over the work.
            state.nameTagAttachment = state.nameTagAttachment.add(animation.headShift());
        }
        if (state instanceof ArmedEntityRenderState armed) {
            hands(animation, armed);
        }
    }

    /**
     * Notes that another player at a station is read into {@code state}, and whether their model has been posed lately. The own
     * body is not watched: hidden by default, and its model drives the hands and the camera too.
     */
    private void watch(Entity entity, EntityRenderState state) {
        if (state == null || !(entity instanceof Player) || entity == Minecraft.getInstance().player
                || !animations.containsKey(entity.getUUID())) {
            return;
        }
        UUID player = entity.getUUID();
        Watch watch = watches.get(player);
        if (watch == null || frameCount - watch.read > WATCH_FRAMES) {
            // Not read for a while: out of view or away from stations. Its count starts again.
            watch = new Watch(frameCount);
            watches.put(player, watch);
        }
        watch.read = frameCount;
        watched.put(state, player);
        if (frameCount - watch.posed >= WATCH_FRAMES) {
            drawnByOthers.add(player);
        } else {
            drawnByOthers.remove(player);
        }
    }

    /** When a watched player was last read for drawing and when their model was last posed, in frames. */
    private static final class Watch {
        int read;
        int posed;

        Watch(int frame) {
            read = frame;
            posed = frame;
        }
    }

    /**
     * A held station whose scene shows the held item itself (a rod laid out before the face): it has left the hand for the
     * scene, and is not drawn in both. The other hand keeps its own thing.
     */
    private static void leaveToScene(LivingEntity entity, ArmedEntityRenderState state) {
        InteractionHand inScene = ClientStations.get().handInScene(entity);
        if (inScene == null) {
            return;
        }
        boolean right = (inScene == InteractionHand.MAIN_HAND) == (entity.getMainArm() == HumanoidArm.RIGHT);
        if (right) {
            state.rightHandItemState.clear();
            state.rightHandItemStack = ItemStack.EMPTY;
        } else {
            state.leftHandItemState.clear();
            state.leftHandItemStack = ItemStack.EMPTY;
        }
    }

    /**
     * A player working at a station has their hands free for it: what they held when they came is put away from the model's
     * hands for as long as it works there ({@code player.hide_held}). What they carry to the station on their cursor is in
     * the working hand instead, for the players around.
     */
    private static void hands(BodyAnimation animation, ArmedEntityRenderState state) {
        boolean hides = animation.hidesHeld();
        if (hides && animation instanceof PuppetBody puppet) {
            // A puppet's hands hold what it says, not what the player does.
            hold(puppet.held(HumanoidArm.RIGHT), HumanoidArm.RIGHT, animation.player(), state);
            hold(puppet.held(HumanoidArm.LEFT), HumanoidArm.LEFT, animation.player(), state);
            return;
        }
        if (hides) {
            state.rightHandItemState.clear();
            state.leftHandItemState.clear();
            state.rightHandItemStack = ItemStack.EMPTY;
            state.leftHandItemStack = ItemStack.EMPTY;
        }
        ItemStack carried = animation.carried();
        if (carried.isEmpty()) {
            return;
        }
        boolean right = animation.workingSide() == HumanoidArm.RIGHT;
        // The hands that keep their own things (a held station's item in the other hand): the carried one only joins them, in
        // a working hand that is empty.
        if (!hides && !(right ? state.rightHandItemStack : state.leftHandItemStack).isEmpty()) {
            return;
        }
        hold(carried, right ? HumanoidArm.RIGHT : HumanoidArm.LEFT, animation.player(), state);
    }

    /** Puts {@code stack} into a hand of what is drawn of {@code player}. */
    private static void hold(ItemStack stack, HumanoidArm arm, LivingEntity player, ArmedEntityRenderState state) {
        boolean right = arm == HumanoidArm.RIGHT;
        Minecraft.getInstance().getItemModelResolver().updateForLiving(right ? state.rightHandItemState : state.leftHandItemState,
                stack, right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND, player);
        if (right) {
            state.rightHandItemStack = stack;
        } else {
            state.leftHandItemStack = stack;
        }
    }

    /** After the game posed {@code model} from {@code state}: lays the station's stance over it, when the state is a working player's. */
    public void pose(HumanoidModel<?> model, Object state) {
        if (!watched.isEmpty()) {
            UUID player = watched.get(state);
            Watch watch = player == null ? null : watches.get(player);
            if (watch != null) {
                watch.posed = frameCount;
            }
        }
        if (drawn.isEmpty()) {
            return;
        }
        BodyAnimation animation = drawn.get(state);
        if (animation != null) {
            animation.apply(model);
        }
    }

    /**
     * After the player of {@code state} was handed over for drawing: the stool its model stands on while it is risen to its work.
     *
     * @param poseStack as the entity was drawn with, before its own place
     * @param x         where it was drawn, from the camera
     */
    public void drawStool(EntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector, double x, double y, double z) {
        if (drawn.isEmpty()) {
            return;
        }
        BodyAnimation animation = drawn.get(state);
        if (animation == null || animation.stool() <= 0.0F) {
            return;
        }
        float yaw = animation.turns() || !(state instanceof LivingEntityRenderState living) ? animation.yaw() : living.bodyRot;
        poseStack.pushPose();
        poseStack.translate(x, y + animation.seated() * BodyMath.PIXEL, z);
        StoolRenderer.draw(poseStack, collector, state.lightCoords, yaw, animation.stool());
        poseStack.popPose();
    }

    /**
     * After the player of {@code state} was handed over for drawing: the book in its model's hands while it reads.
     *
     * @param poseStack as the entity was drawn with, before its own place
     * @param x         where it was drawn, from the camera
     */
    public void drawBook(EntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector, double x, double y, double z) {
        if (drawn.isEmpty()) {
            return;
        }
        BodyAnimation animation = drawn.get(state);
        if (animation == null || animation.bookSize() <= 0.01F) {
            return;
        }
        float yaw = animation.turns() || !(state instanceof LivingEntityRenderState living) ? animation.yaw() : living.bodyRot;
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        BookRenderer.draw(poseStack, collector, state.lightCoords, yaw, animation);
        poseStack.popPose();
    }

    /** The model of a player at a station: played by the station's own code where it has a puppet for it. */
    private static BodyAnimation body(AbstractClientPlayer player, ClientStation station) {
        return com.pockyl.diegesis.impl.client.ClientRegistry.puppet(station.type().id())
                .<BodyAnimation>map(factory -> new PuppetBody(player, station, factory))
                .orElseGet(() -> new BodyAnimation(player, station));
    }

    /** As the game scales the model of the player of {@code state}, its soles at the origin: a puppet's tips and squashes it. */
    public void tip(Object state, PoseStack poseStack) {
        if (puppet(state) instanceof PuppetBody puppet) {
            puppet.tip(poseStack);
        }
    }

    /** Before what hangs on the back of the player of {@code state} is drawn: to where a puppet has the back. */
    public void toBack(Object state, PoseStack poseStack) {
        if (puppet(state) instanceof PuppetBody puppet) {
            puppet.toBack(poseStack);
        }
    }

    /** How large what the puppet of the player of {@code state} holds is drawn; 1 for anyone else. */
    public float puppetHeldSize(Object state) {
        return puppet(state) instanceof PuppetBody puppet && puppet.hidesHeld() ? puppet.heldSize() : 1.0F;
    }

    private BodyAnimation puppet(Object state) {
        return drawn.isEmpty() ? null : drawn.get(state);
    }

    /**
     * Before what the working hand of the player of {@code state} carries is handed over for drawing: its size as it comes
     * into the hand and leaves it, and a tool's turn in the fist. Nothing for the other hand or for what the player holds
     * themselves.
     */
    public void holdCarried(Object state, ItemStack stack, HumanoidArm arm, PoseStack poseStack) {
        if (drawn.isEmpty()) {
            return;
        }
        BodyAnimation animation = drawn.get(state);
        if (animation == null || arm != animation.workingSide()) {
            return;
        }
        ItemStack carried = animation.carried();
        if (!carried.isEmpty() && stack.getItem() == carried.getItem()) {
            animation.holdCarried(poseStack);
        }
    }

    /** The game's models were loaded anew: what was baked from them is baked again. */
    public void onModelsReloaded() {
        BookRenderer.reload();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The local player's own view of themselves
    // ---------------------------------------------------------------------------------------------------------------

    /** What the player working at {@code station} sees of their own model. */
    public PlayerOptions.Self self(ClientStation station) {
        if (selfOverride != null) {
            return selfOverride;
        }
        return station == null || station.scene() == null ? PlayerOptions.Self.HIDDEN : station.scene().definition().player().self();
    }

    /**
     * Whether the local player's own body is drawn in this frame, while a station has the camera.
     *
     * @param thirdPerson     the game's view is a third-person one
     * @param cameraOutOfHead the camera has left the player's head
     */
    public boolean drawsSelf(FocusController focus, boolean thirdPerson, boolean cameraOutOfHead) {
        // In the saddle of the station's own animal the rider is part of what is worked on: the animal without them looks
        // riderless, and nothing of the scene is behind them.
        if (self(focus.station()) == PlayerOptions.Self.BODY || ridesStationEntity(focus.station())) {
            return thirdPerson || cameraOutOfHead;
        }
        return thirdPerson && focus.arrival() < SELF_GONE;
    }

    /** Whether the local player rides the entity {@code station} belongs to. */
    private static boolean ridesStationEntity(ClientStation station) {
        LocalPlayer player = Minecraft.getInstance().player;
        net.minecraft.world.entity.Entity vehicle = player == null ? null : player.getVehicle();
        return vehicle != null && station != null && station.isEntity() && station.entity().map(vehicle::equals).orElse(false);
    }

    /**
     * Whether the stack on the local player's cursor is in their own model's fist at {@code station} now
     * ({@code reach.tool.hold_items}, the own body drawn): the scene leaves it out.
     */
    public boolean holdsCarried(ClientStation station) {
        LocalPlayer player = Minecraft.getInstance().player;
        BodyAnimation animation = player == null ? null : of(player);
        return animation != null && animation.station() == station && self(station) == PlayerOptions.Self.BODY && animation.holdsItems();
    }

    /** The local player's animation when their own hands are drawn in the scene now, else null. */
    public BodyAnimation ownHands(ClientStation station) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || station != localStation || self(station) != PlayerOptions.Self.HANDS) {
            return null;
        }
        BodyAnimation animation = of(player);
        return animation != null && animation.station() == station && animation.weight() > 0.02F ? animation : null;
    }

    /** For tools: shows the working player's own model as {@code self} whatever the scene says; null gives the scene its say. */
    public void overrideSelf(PlayerOptions.Self self) {
        selfOverride = self;
    }

    /** What the server last passed on of another player's model. */
    private static final class Remote {
        final BlockPos pos;
        Direction facing;
        int turn;
        BodyState state;
        /** Whether this client has had the block since: one it has lost is one the server tells it nothing of. */
        boolean seen;

        Remote(BlockPos pos, Direction facing, int turn, BodyState state) {
            this.pos = pos;
            this.facing = facing;
            this.turn = turn;
            this.state = state;
        }
    }
}
