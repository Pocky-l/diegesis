package com.pockyl.diegesis.impl.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.client.NodeView;
import com.pockyl.diegesis.api.client.ParticleStyle;
import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.Box;
import com.pockyl.diegesis.api.scene.EmitterDefinition;
import com.pockyl.diegesis.api.scene.SceneDefinition;
import com.pockyl.diegesis.api.scene.TankBinding;
import com.pockyl.diegesis.api.state.StationHost;
import com.pockyl.diegesis.api.state.StationState;
import com.pockyl.diegesis.api.state.TankContents;
import com.pockyl.diegesis.api.state.TankSpec;
import com.pockyl.diegesis.api.station.Authority;
import com.pockyl.diegesis.api.station.StationContext;
import com.pockyl.diegesis.api.station.StationLogic;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.diegesis.impl.SubLevels;
import com.pockyl.diegesis.impl.action.ActionHandler;
import com.pockyl.diegesis.impl.action.StationAction;
import com.pockyl.diegesis.impl.client.fx.PourStreams;
import com.pockyl.diegesis.impl.client.fx.SceneParticles;
import com.pockyl.diegesis.impl.client.focus.FocusInput;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import com.pockyl.diegesis.impl.client.scene.SceneInstance;
import com.pockyl.diegesis.impl.client.scene.SceneLibrary;
import com.pockyl.diegesis.impl.network.Packets;
import com.pockyl.diegesis.impl.network.Presence;
import com.pockyl.diegesis.platform.ClientPlatform;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * A station shown on this client: in use by the local player, watched while someone nearby uses it, or idle (a block
 * entity whose scene stays visible). Holds the client's copy of the state, the scene's nodes and the behaviour. For a
 * client-only station it also runs the station logic, so it is the {@link StationContext} too.
 */
public final class ClientStation implements StationView, StationContext {
    private final StationType type;
    private final ClientLevel level;
    private final BlockPos pos;
    private Direction facing;
    /** Degrees past the facing the scene is turned ({@code Orientation.PLAYER_FREE}). */
    private float turn;
    /** Pixels the scene of a block station stands above its block ({@link #setLift}). */
    private float lift;
    private final StationState state;
    private final org.joml.Vector3f cameraMove = new org.joml.Vector3f();
    /** The plane the camera is mirrored across ({@code mirrorCamera}), or NaN. */
    private float cameraMirror = Float.NaN;
    private final boolean hostState;
    private final StationLogic logic;
    /** The logic's copy on this client, for what the block shows while nobody works at it ({@code idleLogic}). */
    private final StationLogic idleLogic;
    private StationBehavior behavior;
    private SceneInstance scene;
    /** Whether the scene draws the held item itself; null until asked, and again for a new scene. */
    private Boolean drawsHeld;
    private com.pockyl.diegesis.impl.client.fx.Reactions reactions = com.pockyl.diegesis.impl.client.fx.Reactions.NONE;
    private final Map<UUID, RemoteHolding> remote = new HashMap<>();
    private final SceneParticles particles = new SceneParticles();
    private final PourStreams pourStreams = new PourStreams();
    private final Map<String, com.pockyl.diegesis.impl.client.fx.StationLoop> loops = new HashMap<>();
    private static final java.util.Set<ResourceLocation> WARNED_PARTICLES = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** The longest step one frame advances by, as the frames' own time is capped. */
    private static final float LONGEST_FRAME = 0.1F;
    private final Matrix4f toWorldMatrix = new Matrix4f();
    private float age;
    /** Time not yet advanced while the station was out of view ({@link #frameUnseen}). */
    private float unseen;
    private boolean focused;
    /** Whether the local player came by using the block, not over from a neighbour. */
    private boolean openedByUse;
    private Predicate<ItemStack> inventoryFilter;
    private boolean carriedHidden;
    private boolean inSession;
    private String seat;
    private Component caption;
    private long captionStart;
    private long captionEnd;
    /** Where a held station's scene is and who holds it; null at a block station. */
    private com.pockyl.diegesis.impl.HeldFrame held;
    /** Who the scene goes with, before their eyes, and where they were as it opened: the local player; null for any other scene. */
    private Player follows;
    private Vec3 followsFrom = Vec3.ZERO;
    /** How far the scene has gone with them, as drawn this frame. */
    private Vec3 followed = Vec3.ZERO;
    /** How far another player has carried their scene, as the server tells of it. */
    private final com.pockyl.diegesis.impl.HeldTrail trail = new com.pockyl.diegesis.impl.HeldTrail();
    /** The scene on the tracked hand that holds the item, and how it lies there; null for a scene that hangs or stands. */
    private com.pockyl.diegesis.impl.client.hands.HandRide ride;
    private com.pockyl.diegesis.api.scene.OnHand onHand;
    /** Where an entity station's scene is and at which entity; null at a block or held station. */
    private com.pockyl.diegesis.impl.EntityFrame entityFrame;
    private final Matrix4f steadyMatrix = new Matrix4f();

    ClientStation(StationType type, ClientLevel level, BlockPos pos, Direction facing) {
        this(type, level, pos, facing, null, null);
    }

    /** A held station keyed at {@code pos}, its scene where {@code frame} puts it. */
    ClientStation(StationType type, ClientLevel level, BlockPos pos, com.pockyl.diegesis.impl.HeldFrame frame) {
        this(type, level, pos, frame.facing(), frame, null);
    }

    /** An entity station keyed at {@code pos}, its scene where {@code frame} puts it. */
    ClientStation(StationType type, ClientLevel level, BlockPos pos, com.pockyl.diegesis.impl.EntityFrame frame) {
        this(type, level, pos, frame.facing(), null, frame);
    }

    private ClientStation(StationType type, ClientLevel level, BlockPos pos, Direction facing, com.pockyl.diegesis.impl.HeldFrame frame,
            com.pockyl.diegesis.impl.EntityFrame entityFrame) {
        this.type = type;
        this.level = level;
        this.pos = pos.immutable();
        this.facing = facing;
        this.held = frame;
        this.entityFrame = entityFrame;
        if (frame != null) {
            this.turn = frame.turn();
        }
        if (entityFrame != null) {
            this.turn = entityFrame.turn();
        }
        StationState shared = null;
        if (entityFrame != null && level.getEntity(entityFrame.entity()) instanceof StationHost host
                && host.stationState().schema() == type.schema()) {
            // A modded entity that keeps the state itself sends it to clients its own way.
            shared = host.stationState();
        } else if (frame == null && entityFrame == null && level.getBlockEntity(pos) instanceof StationHost host
                && host.stationState().schema() == type.schema()) {
            // The block entity's copy is kept up to date by its own update packets; show it while idle.
            shared = host.stationState();
        }
        this.hostState = shared != null;
        this.state = shared != null ? shared : new StationState(type.schema());
        if (frame != null) {
            // What the stack carries: all a client-only station has, and the first look of a server one until its state comes.
            com.pockyl.diegesis.api.state.HeldStations.load(heldStack(), state, level.registryAccess());
            // The held item's own slots are read from the stack this client sees in the hand, from the first frame on.
            com.pockyl.diegesis.impl.HeldSlotStorage.bind(type, state, this::heldStack);
        }
        this.logic = type.authority() == Authority.CLIENT
                ? com.pockyl.diegesis.impl.Listeners.wrap(type.id(), type.logic().create(this)) : StationLogic.NONE;
        this.idleLogic = type.authority() == Authority.SERVER && type.idleLogic() ? startIdleLogic() : StationLogic.NONE;
        rebuildScene();
        this.behavior = createBehavior();
        sceneReady();
    }

    private StationLogic startIdleLogic() {
        try {
            StationLogic idle = type.logic().create(this);
            idle.tick(this);
            state.pollStorages();
            return idle;
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Idle logic of station {} at {} failed to start", type.id(), pos, e);
            return StationLogic.NONE;
        }
    }

    /** The station's own behaviour, followed by the ones other mods added ({@code DiegesisClient.addBehavior}). */
    private StationBehavior createBehavior() {
        StationBehavior own = ClientRegistry.behavior(type.id()).map(this::safeCreate).orElse(null);
        java.util.List<StationBehavior.Factory> extraFactories = ClientRegistry.extraBehaviors(type.id());
        if (extraFactories.isEmpty()) {
            return own != null ? own : new StationBehavior() {
            };
        }
        java.util.List<StationBehavior> all = new java.util.ArrayList<>();
        if (own != null) {
            all.add(own);
        }
        for (StationBehavior.Factory factory : extraFactories) {
            all.add(safeCreate(factory));
        }
        return new BehaviorChain(type.id(), all.toArray(new StationBehavior[0]));
    }

    private StationBehavior safeCreate(StationBehavior.Factory factory) {
        try {
            return factory.create(this);
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Behaviour of station {} failed to start", type.id(), e);
            return new StationBehavior() {
            };
        }
    }

    private void sceneReady() {
        if (scene != null && behavior != null) {
            fire(() -> behavior.onSceneReady(this));
        }
    }

    /** Rebuilds the nodes from the current scene file (after F3+T). */
    void rebuildScene() {
        SceneDefinition definition = SceneLibrary.INSTANCE.scene(type.scene());
        if (definition == null) {
            if (scene != null || age == 0.0F) {
                DiegesisMod.LOGGER.warn("Station {} has no scene {} (assets/{}/diegesis/scenes/{}.json)", type.id(), type.scene(),
                        type.scene().getNamespace(), type.scene().getPath());
            }
            scene = null;
            reactions = com.pockyl.diegesis.impl.client.fx.Reactions.NONE;
            return;
        }
        if (held != null) {
            // A held scene's camera is the player's eyes: a scene without its own shot gets the held one.
            definition = definition.withCamera(definition.camera().forHeld());
        }
        scene = new SceneInstance(this, definition);
        drawsHeld = null;
        reactions = com.pockyl.diegesis.impl.client.fx.Reactions.of(definition);
        scene.update(state, 0.0F);
        sceneReady();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // StationView / StationContext
    // ---------------------------------------------------------------------------------------------------------------

    @Override
    public StationType type() {
        return type;
    }

    @Override
    public Level level() {
        return level;
    }

    @Override
    public BlockPos pos() {
        return pos;
    }

    @Override
    public BlockState blockState() {
        return level.getBlockState(pos);
    }

    @Override
    public Direction facing() {
        return facing;
    }

    void setFacing(Direction value) {
        if (held == null && entityFrame == null && value != facing) {
            facing = value;
            turn = 0.0F;
        }
    }

    @Override
    public float turn() {
        return turn;
    }

    /** Turns the scene {@code degrees} past the facing (-45 to 45). */
    void setTurn(float degrees) {
        turn = Math.max(-45.0F, Math.min(45.0F, degrees));
    }

    /** The turn a facing gives the scene, degrees, north to east positive. */
    static float yaw(Direction facing) {
        return switch (facing) {
            case EAST -> 90.0F;
            case SOUTH -> 180.0F;
            case WEST -> 270.0F;
            default -> 0.0F;
        };
    }

    @Override
    public StationState state() {
        return state;
    }

    /** Whether this is a held station, its scene in front of a player's face. */
    public boolean isHeld() {
        return held != null;
    }

    /** Where the held station's scene is; null at a block station. */
    public com.pockyl.diegesis.impl.HeldFrame heldFrame() {
        return held;
    }

    /** Moves a held station's scene to where the server says it is. */
    void setHeldFrame(com.pockyl.diegesis.impl.HeldFrame frame) {
        if (follows != null) {
            // The scene goes with the player here: they see it where their own client has them.
            return;
        }
        if (held != null && frame != null) {
            if (frame.holder() == held.holder() && frame.hand() == held.hand() && frame.yaw() == held.yaw()) {
                trail.towards(new Vec3((double) frame.x() - held.x(), (double) frame.y() - held.y(), (double) frame.z() - held.z()));
                return;
            }
            trail.reset();
            held = frame;
            facing = frame.facing();
            turn = frame.turn();
        }
    }

    /** From now on the held station's scene goes with {@code player}, who opens it: it stays before their eyes however they move. */
    void followHolder(Player player) {
        follows = player;
        followsFrom = player.position();
    }

    /** Takes the scene to where its holder is this frame; once per frame, before the camera is set up. */
    public void settleOnHolder(float partialTick) {
        if (follows != null) {
            followed = follows.getPosition(partialTick).subtract(followsFrom);
        }
    }

    /** How far the held scene has been carried from where it opened. */
    private Vec3 carried() {
        return follows != null ? followed : trail.at(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true));
    }

    /**
     * A held station's scene is put on the tracked hand that holds its item, when the scene or the station's code says how it
     * lies there; asked once, as the station opens. Whether it rides.
     */
    public boolean mountOnHand() {
        if (held == null || scene == null || ride != null
                || com.pockyl.diegesis.impl.client.hands.Hands.drawn(held.hand()) == null) {
            return ride != null;
        }
        onHand = askOnHand(scene.definition().onHand()).orElse(null);
        if (onHand != null) {
            ride = new com.pockyl.diegesis.impl.client.hands.HandRide();
            settleOnHand(0.0F);
        }
        return ride != null;
    }

    /** Whether the scene rides on the tracked hand that holds the item. */
    @Override
    public boolean isOnHand() {
        return ride != null;
    }

    /** The scene goes with the hand it rides on; {@code seconds} since the last time. An untracked hand leaves it where it was. */
    public void settleOnHand(float seconds) {
        com.pockyl.diegesis.api.client.WorldHand hand = com.pockyl.diegesis.impl.client.hands.Hands.drawn(held.hand());
        if (hand == null) {
            return;
        }
        if (seconds > 0.0F) {
            onHand = askOnHand(scene == null ? Optional.empty() : scene.definition().onHand()).orElse(onHand);
        }
        ride.settle(hand.position(), hand.rotation(), com.pockyl.diegesis.impl.client.hands.Hands.room(), onHand,
                com.pockyl.diegesis.impl.client.vr.VrSupport.worldScale(), seconds);
    }

    private Optional<com.pockyl.diegesis.api.scene.OnHand> askOnHand(Optional<com.pockyl.diegesis.api.scene.OnHand> own) {
        try {
            Optional<com.pockyl.diegesis.api.scene.OnHand> answer = behavior.onHand(this, own);
            return answer == null ? own : answer;
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Client code of station {} at {} failed", type.id(), pos, e);
            return own;
        }
    }

    /**
     * Where the station is now, for what is heard, lit and measured there: the block of its key, wherever a moving structure has it, the hand its scene rides on,
     * which the player carries about, or what a held scene's shot looks at, wherever its holder has taken it.
     */
    public Vec3 place() {
        if (ride != null) {
            return ride.origin();
        }
        if (held == null || scene == null) {
            return center();
        }
        org.joml.Vector3fc target = scene.definition().camera().target();
        return toWorldSteady(target.x(), target.y(), target.z());
    }

    /** As {@link #place}, the block there. */
    public BlockPos placeBlock() {
        return ride == null && held == null ? pos : BlockPos.containing(place());
    }

    /**
     * As {@link #stationToWorld}, from the corner of another block than the key: near the scene, where a scene carried far from
     * its key is still drawn exactly.
     */
    public Matrix4f stationToBlock(BlockPos block, Matrix4f dest) {
        return ride != null ? ride.stationToKey(block, dest)
                : held != null ? heldToBlock(block, dest)
                : stationToWorld(dest).translateLocal(pos.getX() - block.getX(), pos.getY() - block.getY(), pos.getZ() - block.getZ());
    }

    /** How big a station pixel is in the world, in blocks. */
    public float pixel() {
        return ride == null ? 1.0F / 16.0F : ride.pixel();
    }

    /** Whether this is an entity station, its scene round an entity. */
    public boolean isEntity() {
        return entityFrame != null;
    }

    /** Where the entity station's scene is; null at a block or held station. */
    public com.pockyl.diegesis.impl.EntityFrame entityFrame() {
        return entityFrame;
    }

    /**
     * Where the entity station's scene is drawn this frame: where it opened, or, at a station that follows its entity, where the
     * entity is now (between ticks, so the scene and the camera glide with it).
     */
    private com.pockyl.diegesis.impl.EntityFrame shownFrame() {
        if (!type.followsEntity()) {
            return entityFrame;
        }
        net.minecraft.world.entity.Entity entity = level.getEntity(entityFrame.entity());
        return entity == null ? entityFrame
                : entityFrame.following(entity, pos, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true), !type.holdsEntityStill());
    }

    /** Moves an entity station's scene to where the server says it is. */
    void setEntityFrame(com.pockyl.diegesis.impl.EntityFrame frame) {
        if (entityFrame != null && frame != null) {
            entityFrame = frame;
            facing = frame.facing();
            turn = frame.turn();
        }
    }

    @Override
    public Optional<net.minecraft.world.entity.Entity> entity() {
        return entityFrame == null ? Optional.empty() : Optional.ofNullable(level.getEntity(entityFrame.entity()));
    }

    /**
     * The hand of {@code entity} whose item this held station shows in its scene (a node drawn as the held item), so it is
     * not in that hand meanwhile; null for anyone else, a block station, or a scene that does not draw the item.
     */
    public net.minecraft.world.InteractionHand handInScene(net.minecraft.world.entity.Entity entity) {
        if (held == null || scene == null || entity.getId() != held.holder()) {
            return null;
        }
        if (drawsHeld == null) {
            boolean[] found = new boolean[1];
            scene.definition().forEachNode(node -> found[0] |= node.visual().filter(com.pockyl.diegesis.api.scene.Visual::held).isPresent());
            drawsHeld = found[0];
        }
        return drawsHeld ? held.hand() : null;
    }

    @Override
    public Optional<net.minecraft.world.InteractionHand> heldHand() {
        return held == null ? Optional.empty() : Optional.of(held.hand());
    }

    @Override
    public ItemStack heldStack() {
        if (held == null) {
            return ItemStack.EMPTY;
        }
        return level.getEntity(held.holder()) instanceof Player holder ? holder.getItemInHand(held.hand()) : ItemStack.EMPTY;
    }

    /** The local player's inventory slot that is this held station while they work at it, or -1. */
    public int lockedSlot() {
        Player player = Minecraft.getInstance().player;
        return held == null || player == null || player.getId() != held.holder() ? -1
                : com.pockyl.diegesis.impl.HeldFrame.inventorySlot(player, held.hand());
    }

    @Override
    public Collection<? extends Player> users() {
        Player player = Minecraft.getInstance().player;
        return focused && player != null ? List.of(player) : List.of();
    }

    @Override
    public boolean isFocused() {
        return focused;
    }

    @Override
    public boolean isInUse() {
        return isInSession();
    }

    @Override
    public boolean isBlockHidden() {
        if (!type.hidesBlock() || held != null || entityFrame != null) {
            return false;
        }
        if (HiddenBlocks.isStoodIn(pos)) {
            return true;
        }
        // A multiblock's scene stands in for every block of it until the last is drawn by the chunks again: they are built and put
        // on screen apart, and a scene gone with its main block left the others missing for a few frames.
        net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
        if (level != null) {
            for (BlockPos other : type.hiddenBlocks(level, pos)) {
                if (HiddenBlocks.isStoodIn(other)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public float age() {
        return age;
    }

    @Override
    public Optional<String> seat() {
        return Optional.ofNullable(seat);
    }

    @Override
    public Optional<String> seatOf(Player player) {
        return player == Minecraft.getInstance().player ? seat() : Optional.empty();
    }

    /** Which seat the local player holds: guessed when they use the block, then what the server says. */
    public void setSeat(String value) {
        seat = value == null || value.isEmpty() ? null : value;
    }

    @Override
    public void showCaption(Component text, float seconds) {
        long now = net.minecraft.Util.getMillis();
        if (text == null || !text.equals(caption)) {
            captionStart = now;
        }
        caption = text;
        captionEnd = seconds > 0.0F ? now + (long) (seconds * 1000.0F) : Long.MAX_VALUE;
    }

    /** The line to show now, or null. */
    public Component caption() {
        return caption != null && net.minecraft.Util.getMillis() < captionEnd ? caption : null;
    }

    /** How solid the caption is now, 0 to 1: it fades in and out. */
    public float captionAlpha() {
        long now = net.minecraft.Util.getMillis();
        float in = (now - captionStart) / 200.0F;
        float out = captionEnd == Long.MAX_VALUE ? 1.0F : (captionEnd - now) / 300.0F;
        return Mth.clamp(Math.min(in, out), 0.0F, 1.0F);
    }

    @Override
    public Optional<NodeView> node(String id) {
        return scene == null ? Optional.empty() : Optional.ofNullable(scene.node(id));
    }

    @Override
    public Vec3 toWorld(float x, float y, float z) {
        return SubLevels.toWorld(level, pos, toLevel(x, y, z), true);
    }

    /**
     * Station space to the level's coordinates of the block: the same as {@link #toWorld} on the ground; on a moving structure,
     * where its blocks are kept rather than where they are seen.
     */
    public Vec3 toLevel(float x, float y, float z) {
        if (held != null) {
            BlockPos block = placeBlock();
            Vector3f at = stationToBlock(block, toWorldMatrix).transformPosition(new Vector3f(x, y, z));
            return new Vec3((double) block.getX() + at.x, (double) block.getY() + at.y, (double) block.getZ() + at.z);
        }
        Vector3f point = stationToWorld(toWorldMatrix).transformPosition(new Vector3f(x, y, z));
        // In doubles: a block kept far away by a moving structure is past where floats tell blocks apart.
        return new Vec3((double) pos.getX() + point.x, (double) pos.getY() + point.y, (double) pos.getZ() + point.z);
    }

    /** {@code dest} set to the matrix from block-relative coordinates to the world's, as drawn this frame. */
    public Matrix4d blockToWorld(Matrix4d dest) {
        return SubLevels.blockToWorld(level, pos, true, dest);
    }

    /** Where the middle of the block is in the world, as drawn this frame. */
    public Vec3 center() {
        return SubLevels.center(level, pos, true);
    }

    /**
     * {@link #toWorld} where the scene comes to rest: a held scene rises into place from the hands while the view goes to it, and
     * the camera must not ride along.
     */
    public Vec3 toWorldSteady(float x, float y, float z) {
        if (held == null) {
            return toWorld(x, y, z);
        }
        Vector3f point = held.stationToKey(steadyMatrix).transformPosition(new Vector3f(x, y, z));
        return carried().add((double) pos.getX() + point.x, (double) pos.getY() + point.y, (double) pos.getZ() + point.z);
    }

    /** How far (blocks) a held scene still is below its place: it comes up from the hands as the hand goes down, and back. */
    private float heldRise() {
        com.pockyl.diegesis.impl.client.focus.FocusController focus = com.pockyl.diegesis.impl.client.focus.FocusController.get();
        if (focus.station() != this) {
            return 0.0F;
        }
        float left = 1.0F - focus.arrival();
        return left <= 0.0F ? 0.0F : HELD_RISE * left * left;
    }

    /** Blocks a held scene rises from as it opens. */
    private static final float HELD_RISE = 0.45F;
    /** The game's field of view for the first-person hands, whatever the player's setting. */
    private static final double HAND_FOV = 70.0;

    /**
     * A held scene coming out of the hand ({@code camera.held_from} {@code hand}) on {@code dest}, the scene at rest. At the start
     * of the flight the scene's held item lies exactly where the game drew it in first person (the arm's place, the model's
     * first-person display transform, the hands' own field of view against the world's), so the item seems to leave the hand;
     * in step with the camera it moves straight to its place, turning and sizing on the way about the shot's target. Leaving,
     * the same way back into the hand as the camera lands. False when it does not come from the hand.
     */
    private boolean fromHand(Matrix4f dest, BlockPos block) {
        com.pockyl.diegesis.impl.client.focus.FocusController focus = com.pockyl.diegesis.impl.client.focus.FocusController.get();
        com.pockyl.diegesis.impl.client.focus.FocusController.HandHome home = focus.heldHome(this);
        if (home == null) {
            return false;
        }
        float left = 1.0F - focus.arrival();
        if (left <= 0.0F) {
            return true;
        }
        Matrix4f flight = handFlight(home, dest, block);
        if (flight == null) {
            // No item drawn from the hand in this scene: it comes up from below as before.
            float rise = heldRise();
            dest.translateLocal(0.0F, -rise, 0.0F);
            return true;
        }
        org.joml.Vector3fc target = focus.rig().target();
        Vector3f middle = dest.transformPosition(new Vector3f(target.x(), target.y(), target.z()));
        Vector3f moved = flight.transformPosition(new Vector3f(middle));
        // The turn, size and the rest of the flight's linear part, eased from none to all of it.
        org.joml.Matrix3f linear = flight.get3x3(new org.joml.Matrix3f());
        org.joml.Quaternionf turn = linear.getNormalizedRotation(new org.joml.Quaternionf());
        Vector3f size = linear.getScale(new Vector3f());
        org.joml.Matrix3f fitted = new org.joml.Matrix3f().rotation(turn).scale(size);
        org.joml.Matrix3f rest = fitted.invert(new org.joml.Matrix3f()).mul(linear);
        org.joml.Matrix3f eased = new org.joml.Matrix3f().rotation(new org.joml.Quaternionf().slerp(turn, left))
                .scale(1.0F + (size.x - 1.0F) * left, 1.0F + (size.y - 1.0F) * left, 1.0F + (size.z - 1.0F) * left)
                .mul(new org.joml.Matrix3f().lerp(rest, left));
        dest.translateLocal(-middle.x, -middle.y, -middle.z).mulLocal(new Matrix4f().set(eased))
                .translateLocal(middle.x + (moved.x - middle.x) * left, middle.y + (moved.y - middle.y) * left,
                        middle.z + (moved.z - middle.z) * left);
        return true;
    }

    /**
     * The move that takes the scene at rest ({@code rest}, station pixels to blocks from {@code block}'s corner) to where its held item was drawn in
     * first person from {@code home}; null without a node showing the held item or a painter drawing it.
     */
    private Matrix4f handFlight(com.pockyl.diegesis.impl.client.focus.FocusController.HandHome home, Matrix4f rest, BlockPos block) {
        ItemStack stack = heldStack();
        if (scene == null || stack.isEmpty()) {
            return null;
        }
        com.pockyl.diegesis.impl.client.scene.NodeInstance node = null;
        for (com.pockyl.diegesis.impl.client.scene.NodeInstance candidate : scene.nodes()) {
            if (candidate.definition().visual().map(com.pockyl.diegesis.api.scene.Visual::held).orElse(false)) {
                node = candidate;
                break;
            }
        }
        Minecraft minecraft = Minecraft.getInstance();
        net.minecraft.client.resources.model.BakedModel model = minecraft.getItemRenderer().getModel(stack, level, minecraft.player, 0);
        if (node == null) {
            for (com.pockyl.diegesis.impl.client.scene.NodeInstance candidate : scene.nodes()) {
                if (candidate.painter() instanceof com.pockyl.diegesis.impl.client.scene.HandHeld painter && painter.fliesFromHand()) {
                    Matrix4f atRest = new Matrix4f(rest).mul(candidate.matrix()).mul(painter.itemInNode(new Matrix4f()));
                    return inHand(home, painter.itemModel(model), block).mul(atRest.invert());
                }
            }
            return null;
        }
        com.pockyl.diegesis.api.scene.Visual visual = node.definition().visual().get();
        // The item where the scene draws it, from the model's blocks (before the item renderer's own half-block shift).
        com.mojang.blaze3d.vertex.PoseStack shown = new com.mojang.blaze3d.vertex.PoseStack();
        if (visual.itemDisplay() != net.minecraft.world.item.ItemDisplayContext.NONE) {
            model.getTransforms().getTransform(visual.itemDisplay()).apply(false, shown);
        }
        org.joml.Vector3fc anchor = visual.anchor();
        Matrix4f atRest = new Matrix4f(rest).mul(node.matrix()).translate(8.0F - anchor.x(), 8.0F - anchor.y(), 8.0F - anchor.z())
                .scale(16.0F).mul(shown.last().pose());
        return inHand(home, model, block).mul(atRest.invert());
    }

    /**
     * The held item as the game draws it in the hand, from blocks about its model's middle to blocks from {@code block}'s corner: view space turned back
     * to the world at the eyes, the hands' field of view made the world's under the walk's bob, the item's place in the view, the first-person display transform.
     */
    private Matrix4f inHand(com.pockyl.diegesis.impl.client.focus.FocusController.HandHome home, net.minecraft.client.resources.model.BakedModel model,
            BlockPos block) {
        com.mojang.blaze3d.vertex.PoseStack held = new com.mojang.blaze3d.vertex.PoseStack();
        model.getTransforms().getTransform(home.right() ? net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                : net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_LEFT_HAND).apply(!home.right(), held);
        float widen = (float) (Math.tan(Math.toRadians(home.fov()) / 2.0) / Math.tan(Math.toRadians(HAND_FOV) / 2.0));
        return new Matrix4f()
                .translation((float) (home.eye().x - block.getX()), (float) (home.eye().y - block.getY()), (float) (home.eye().z - block.getZ()))
                .rotateY((float) Math.toRadians(-(home.yaw() + 180.0F))).rotateX((float) Math.toRadians(-home.pitch()))
                .mul(home.bob().invert(new Matrix4f())).scale(widen, widen, 1.0F).mul(home.item())
                .mul(held.last().pose());
    }

    @Override
    public void sendAction(String action, CompoundTag data) {
        if (focused) {
            perform(new StationAction.Custom(action, data.copy()));
        }
    }

    @Override
    public void spawnParticles(ResourceLocation particle, String node, int count, int color) {
        spawnParticles(particle, node, count, color, 0);
    }

    @Override
    public void spawnParticles(ResourceLocation particle, String node, int count, int color, int coreColor) {
        ParticleStyle style = style(particle);
        if (style == null) {
            return;
        }
        Vector3f at = new Vector3f(8.0F, scene == null ? 16.0F : scene.definition().workPlane(), 8.0F);
        if (node != null && scene != null && scene.node(node) != null) {
            scene.node(node).matrix().getTranslation(at);
        }
        // Falling kinds (sparks, drops) burst upwards and arc; light ones drift.
        Vector3f velocity = new Vector3f(0.0F, style.gravity() > 20.0F ? 16.0F : 2.0F, 0.0F);
        particles.spawn(style, at, velocity, 0.4F, count, color, coreColor, 1.0F);
    }

    @Override
    public void spawnParticles(ResourceLocation particle, Vector3fc at, Vector3fc velocity, float spread, int count, int color) {
        spawnParticles(particle, at, velocity, spread, count, color, 0);
    }

    @Override
    public void spawnParticles(ResourceLocation particle, Vector3fc at, Vector3fc velocity, float spread, int count, int color,
            int coreColor) {
        ParticleStyle style = style(particle);
        if (style != null) {
            particles.spawn(style, at, velocity, spread, count, color, coreColor, 1.0F);
        }
    }

    private static ParticleStyle style(ResourceLocation particle) {
        ParticleStyle style = ClientRegistry.particle(particle);
        if (style == null && WARNED_PARTICLES.add(particle)) {
            DiegesisMod.LOGGER.warn("Unknown scene particle {}: register it with DiegesisClient.registerParticle", particle);
        }
        return style;
    }

    public SceneParticles particles() {
        return particles;
    }

    @Override
    public void pourStream(String key, Vector3fc from, Vector3fc to, int color, float flow, String liquidNode) {
        if (scene != null) {
            pourStreams.feed(key, from, to, color, liquidNode == null ? null : scene.node(liquidNode), flow);
        }
    }

    public PourStreams pourStreams() {
        return pourStreams;
    }

    @Override
    public void setInventoryFilter(Predicate<ItemStack> filter) {
        inventoryFilter = filter == null ? null : com.pockyl.diegesis.impl.Guarded.items(filter);
    }

    @Override
    public void setPlacingVisible(boolean visible) {
        if (scene != null) {
            scene.setPlacingVisible(visible);
        }
    }

    @Override
    public void setPlacingReachable(boolean reachable) {
        if (scene != null) {
            scene.setPlacingReachable(reachable);
        }
    }

    @Override
    public boolean hasRoomFor(ItemStack stack) {
        return scene != null && scene.hasRoomFor(stack);
    }

    @Override
    public void setSurfaceVisible(int surface, boolean visible) {
        if (scene != null) {
            scene.setSurfaceVisible(surface, visible);
        }
    }

    @Override
    public void setSurfaceTransform(int surface, org.joml.Matrix4fc transform) {
        if (scene != null) {
            scene.setSurfaceTransform(surface, transform);
        }
    }

    @Override
    public void setCarriedHidden(boolean hidden) {
        carriedHidden = hidden;
    }

    @Override
    public void holdStroke() {
        if (focused) {
            FocusInput.get().holdStroke(this);
        }
    }

    @Override
    public boolean openedByUse() {
        return focused && openedByUse;
    }

    /** Set by the focus as the player comes: by using the block, or over from a neighbour. */
    public void setOpenedByUse(boolean value) {
        openedByUse = value;
    }

    @Override
    public void takeFromInventory(int slot) {
        if (focused && slot >= 0 && slot < net.minecraft.world.entity.player.Inventory.INVENTORY_SIZE && slot != lockedSlot()) {
            perform(new StationAction.Click(new StationAction.Target.Inventory(slot), 0, StationAction.ClickKind.PICKUP));
        }
    }

    @Override
    public void putAwayCarried() {
        Player player = Minecraft.getInstance().player;
        if (focused && player != null && !player.containerMenu.getCarried().isEmpty()
                && perform(new StationAction.Click(new StationAction.Target.Inventory(0), 1, StationAction.ClickKind.PUT_AWAY))) {
            com.pockyl.diegesis.impl.client.focus.UiSounds.putDown(place());
        }
    }

    @Override
    public boolean playGesture(String gesture) {
        return com.pockyl.diegesis.impl.client.body.BodyAnimator.get().playGesture(this, gesture);
    }

    @Override
    public void stopGesture() {
        com.pockyl.diegesis.impl.client.body.BodyAnimator.get().stopGesture(this);
    }

    @Override
    public boolean holdNode(String node) {
        return com.pockyl.diegesis.impl.client.body.BodyAnimator.get().holdNode(this, node);
    }

    @Override
    public void releaseNode() {
        com.pockyl.diegesis.impl.client.body.BodyAnimator.get().releaseNode(this);
    }

    @Override
    public void setHandItem(ItemStack tool) {
        com.pockyl.diegesis.impl.client.body.BodyAnimator.get().setHandItem(this, tool);
    }

    @Override
    public boolean setReading(boolean reading) {
        return com.pockyl.diegesis.impl.client.body.BodyAnimator.get().setReading(this, reading);
    }

    @Override
    public com.pockyl.diegesis.api.client.MenuAccess menu() {
        return com.pockyl.diegesis.impl.client.menu.MenuSession.get().accessFor(this);
    }

    /** The server opened this menu station's menu for the local player. */
    public void menuOpened() {
        fire(() -> behavior.onMenuOpened(this));
    }

    /** This menu station ended without the local player leaving it. */
    public void menuRefused(com.pockyl.diegesis.api.client.MenuRefusal why) {
        fire(() -> behavior.onMenuRefused(this, why));
    }

    /** Whether the station draws the stack on the cursor itself, while the local player works here. */
    public boolean isCarriedHidden() {
        return carriedHidden && focused;
    }

    /** What a compact drawer shows: never null. A held station's own stack is never offered: it is the station. */
    public Predicate<ItemStack> inventoryFilter() {
        Predicate<ItemStack> filter = inventoryFilter == null ? stack -> true : inventoryFilter;
        if (held == null) {
            return filter;
        }
        ItemStack self = heldStack();
        return stack -> stack != self && filter.test(stack);
    }

    @Override
    public void setInventoryOpen(boolean open) {
        if (focused) {
            FocusInput.get().setInventoryOpen(open);
        }
    }

    @Override
    public boolean isInventoryOpen() {
        return focused && FocusInput.get().isInventoryOpen();
    }

    @Override
    public boolean glance(String id) {
        return focused && FocusInput.get().glance(id);
    }

    @Override
    public void moveCamera(float x, float y, float z) {
        cameraMove.set(x, y, z);
    }

    @Override
    public org.joml.Vector3fc cameraMove() {
        return cameraMove;
    }

    @Override
    public void mirrorCamera(float plane) {
        cameraMirror = plane;
    }

    @Override
    public void setLift(float pixels) {
        lift = pixels;
    }

    @Override
    public float lift() {
        return lift;
    }

    @Override
    public float cameraMirror() {
        return cameraMirror;
    }

    @Override
    public void glanceBack() {
        if (focused) {
            FocusInput.get().glanceBack();
        }
    }

    @Override
    public Optional<String> currentGlance() {
        return focused ? Optional.ofNullable(FocusInput.get().currentGlance()) : Optional.empty();
    }

    @Override
    public void showOverlay(com.pockyl.diegesis.api.client.ScreenOverlay overlay) {
        if (focused) {
            com.pockyl.diegesis.impl.client.focus.FocusScreen.showOverlay(overlay);
        }
    }

    @Override
    public void loopSound(String name, SoundEvent sound, float volume, float pitch) {
        com.pockyl.diegesis.impl.client.fx.StationLoop loop = loops.get(name);
        if (loop == null || loop.isStopped()) {
            if (volume <= 0.0F) {
                return;
            }
            loop = new com.pockyl.diegesis.impl.client.fx.StationLoop(sound, this::place, pitch, () -> ClientStations.get().at(pos) == this);
            loops.put(name, loop);
            Minecraft.getInstance().getSoundManager().play(loop);
        }
        loop.want(volume, pitch);
    }

    @Override
    public void playSound(SoundEvent sound, String node, float volume, float pitch) {
        if (Minecraft.getInstance().isPaused()) {
            // The game's own sounds hold while it is paused; a new one would play over the pause menu.
            return;
        }
        Vec3 at = node == null ? place() : node(node).map(NodeView::worldPosition).orElseGet(this::place);
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.BLOCKS, volume, pitch,
                level.getRandom(), at.x, at.y, at.z));
    }

    @Override
    public void effect(ResourceLocation effect, String node, CompoundTag data) {
        String at = node == null || node.isEmpty() ? null : node;
        playEffect(effect, at, data);
        com.pockyl.diegesis.impl.Listeners.effect(logic, this, effect, at, data);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Library side
    // ---------------------------------------------------------------------------------------------------------------

    public SceneInstance scene() {
        return scene;
    }

    public StationBehavior behavior() {
        return behavior;
    }

    public boolean isInSession() {
        return inSession || focused;
    }

    /** Whether the behaviour still draws the block after the session: a lid closing. */
    boolean holdsBlock() {
        if (behavior == null || scene == null || held != null || entityFrame != null) {
            return false;
        }
        try {
            return behavior.holdsBlock(this);
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Client code of station {} at {} failed", type.id(), pos, e);
            return false;
        }
    }

    void setInSession(boolean value) {
        inSession = value;
    }

    boolean hasHostState() {
        return hostState;
    }

    /** Whether the station should still be drawn although nobody uses it. */
    boolean isIdleVisible() {
        return held == null && entityFrame == null && scene != null && scene.definition().idleVisible() && level.getBlockEntity(pos) != null;
    }

    /**
     * Whether the station is still there for the client to keep: its block, for a held station its session, for an entity
     * station its session and the entity where its scene is (a client-only one ends so when the animal walks off).
     */
    public boolean stillThere() {
        if (entityFrame != null) {
            return isShown() && entityFrame.holds(level.getEntity(entityFrame.entity()), pos, type.followsEntity());
        }
        return held != null ? isShown() : type.matches(level.getBlockState(pos));
    }

    /**
     * Whether the scene is drawn at all: a held or entity station only while it is open, watched, or its camera is still turning
     * back (a held scene sinks back into the hands); afterwards it is gone at once, never back at full height for a frame.
     */
    public boolean isShown() {
        return held == null && entityFrame == null || isInSession()
                // Opened by tracked hands: from the first frame, so the item does not vanish until the server answers.
                || held != null && com.pockyl.diegesis.impl.client.hands.HandsSession.station() == this
                || com.pockyl.diegesis.impl.client.focus.FocusController.get().station() == this;
    }

    public void setFocusedInternal(boolean value) {
        if (value == focused) {
            return;
        }
        focused = value;
        if (!value) {
            carriedHidden = false;
            // The server tells nobody who leaves by themselves; if others stay there, its next update brings the session back.
            inSession = false;
        }
        Player player = Minecraft.getInstance().player;
        if (value) {
            if (type.authority() == Authority.CLIENT && player != null) {
                fire(() -> {
                    logic.updateOutputs(this);
                    logic.onOpen(this, player);
                });
            }
            fire(() -> behavior.onOpen(this));
        } else {
            if (type.authority() == Authority.CLIENT && player != null) {
                fire(() -> logic.onClose(this, player));
            }
            fire(() -> behavior.onClose(this));
        }
    }

    /**
     * Station space (pixels, front to the north) to block-relative world space: turned about the block centre to the
     * facing, like a block model rotated in a blockstate file, and on by the free turn. A scene on a tracked hand is turned any
     * way at all.
     */
    public Matrix4f stationToWorld(Matrix4f dest) {
        if (ride != null) {
            return ride.stationToKey(pos, dest);
        }
        if (held != null) {
            return heldToBlock(pos, dest);
        }
        if (entityFrame != null) {
            return shownFrame().stationToKey(dest).translateLocal(0.0F, lift / 16.0F, 0.0F);
        }
        float yaw = yaw(facing) + turn;
        return dest.identity().translate(0.5F, lift / 16.0F, 0.5F).rotateY((float) Math.toRadians(-yaw)).translate(-0.5F, 0.0F, -0.5F)
                .scale(1.0F / 16.0F);
    }

    /** Station space of a held scene to blocks from the corner of {@code block}: before its holder, or on its way out of their hand. */
    private Matrix4f heldToBlock(BlockPos block, Matrix4f dest) {
        held.stationToBlock(pos, carried(), block, dest);
        if (!fromHand(dest, block)) {
            float rise = heldRise();
            if (rise != 0.0F) {
                dest.translateLocal(0.0F, -rise, 0.0F);
            }
        }
        return dest;
    }

    /** Applies a player action: directly for a client-only station, predicted and sent for a server one. */
    /**
     * Applies a player action: directly for a client-only station, predicted and sent for a server one. Returns
     * whether it (probably) did something - for feedback such as sounds; the server stays the judge.
     */
    public boolean perform(StationAction action) {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        com.pockyl.diegesis.impl.client.body.BodyAnimator.get().onAction(this, action, player.containerMenu.getCarried().isEmpty());
        if (type.authority() == Authority.CLIENT) {
            return !ActionHandler.movesItems(action) && apply(logic, player, action);
        }
        if (type.authority() == Authority.MENU) {
            // The vanilla menu's own clicks: predicted by the menu, sent as the vanilla screen sends them.
            return com.pockyl.diegesis.impl.client.menu.MenuSession.get().perform(this, action);
        }
        if (player.containerMenu != player.inventoryMenu && ActionHandler.movesItems(action)
                && com.pockyl.diegesis.impl.client.hands.Hands.isActive()) {
            // Items move through the inventory's own menu: a menu station open beside gives its menu up first.
            com.pockyl.diegesis.impl.client.hands.HandsSession.menusGiveWay();
        }
        boolean done = true;
        if (action instanceof StationAction.Click click && click.target() instanceof StationAction.Target.Output output) {
            // Outputs need the server's logic: only guess that something is there to take.
            done = !state.getOutput(output.output()).isEmpty();
        } else if (action instanceof StationAction.Click click && click.kind() == StationAction.ClickKind.PUT_AWAY) {
            // Never guessed: the slot it goes back to is remembered by the server. A guess from the client's own memory put a knife
            // into a slot the server never filled, and the server, seeing no change there, never took that phantom back.
            done = !player.containerMenu.getCarried().isEmpty();
        } else if (!(action instanceof StationAction.Custom) && !(action instanceof StationAction.Press)) {
            // Show the result at once; the server's answer confirms or corrects it.
            done = apply(StationLogic.NONE, player, action);
        }
        ClientPlatform.INSTANCE.sendToServer(new Packets.Action(pos, action));
        return done;
    }

    void tick() {
        trail.tick();
        if (type.authority() == Authority.CLIENT && focused) {
            fire(() -> logic.tick(this));
        }
        if (idleLogic != StationLogic.NONE && !isInSession()) {
            fire(() -> {
                idleLogic.tick(this);
                state.pollStorages();
            });
        }
        fire(() -> behavior.tick(this));
    }

    /**
     * Advances a station out of view or far away: the time is kept until it reaches {@code step} seconds, then advanced at once, so
     * that the station goes on as in a slower game at a part of the cost. What is left is advanced with the next full frame.
     */
    public void frameUnseen(float dt, float step) {
        unseen += dt;
        stepLeft -= dt;
        if (stepLeft <= 0.0F) {
            // The next step a little sooner or later, so that stations out of view do not all step in the same frame.
            stepLeft = step * (0.75F + 0.5F * (float) Math.random());
            frame(0.0F);
        }
    }

    /** Seconds to the next step of {@link #frameUnseen}; each station starts at its own point. */
    private float stepLeft = (float) Math.random() * 0.05F;

    /** Advances animations by {@code frameTime} seconds and what was kept while out of view; called once per frame before drawing. */
    public void frame(float frameTime) {
        float dt = Math.min(frameTime + unseen, LONGEST_FRAME);
        unseen = 0.0F;
        age += dt;
        StationState.Changes changes = state.takeChanges();
        if (!changes.isEmpty()) {
            fire(() -> behavior.onStateChanged(this, changes));
        }
        fire(() -> behavior.frame(this, dt));
        for (RemoteHolding holding : remote.values()) {
            holding.update(dt);
        }
        if (scene != null) {
            // A scene nobody works at whose every part has come to rest is drawn as it stands: a few hundred cupboards cost
            // the frame nothing then. A node set moving (its behaviour's frame comes first), a change of the state or a player
            // wakes it in the same frame, and it is still brought up to date now and then (a block entity's contents can
            // change with no state change).
            boolean rests = !scene.takeStirred() && resting && changes.isEmpty() && mayRest();
            if (rests && (restKept += dt) < REST_STEP) {
                particles.update(dt);
                return;
            }
            // Not all at once: a few thousand cupboards woken together would come up to date in the same frame.
            restKept = rests ? restKept - REST_STEP : (float) Math.random() * REST_STEP;
            scene.update(state, dt);
            emit(dt);
            feedRemoteStreams();
            pourStreams.update(dt, this, scene.definition().pouring());
            scene.takeStirred();
            resting = mayRest() && scene.isAtRest();
        }
        particles.update(dt);
    }

    /** Whether the scene rests (see {@link #frame}): nobody at it and no part of it moving. */
    public boolean isResting() {
        return resting && scene != null && mayRest();
    }

    /** How often a resting scene is still brought up to date, in seconds; each station starts at its own point of it. */
    private static final float REST_STEP = 0.5F;
    /** Whether the scene came to rest in its last update; the time it has rested since. */
    private boolean resting;
    private float restKept = (float) Math.random() * REST_STEP;

    /** Whether nothing but its own parts could move the scene: nobody at it, nothing poured, no particles in the air. */
    private boolean mayRest() {
        return !inSession && !focused && held == null && remote.isEmpty() && particles.isEmpty() && pourStreams.isEmpty()
                && com.pockyl.diegesis.impl.client.focus.FocusController.get().station() != this;
    }

    /** What other players pour runs here too. */
    private void feedRemoteStreams() {
        for (RemoteHolding holding : remote.values()) {
            NodeInstance held = holding.node == null ? null : scene.node(holding.node);
            NodeInstance source = held == null ? null : held.pourer();
            NodeInstance target = holding.pourInto.isEmpty() ? null : scene.node(holding.pourInto);
            if (source != null && target != null && target.liquid() != null && holding.flow > 0.0F) {
                pourStreams.feed(source, target, holding.flow);
            }
        }
    }

    /** Lets every switched-on emitter give off its particles for this frame. */
    private void emit(float dt) {
        burnPlaced(dt);
        for (NodeInstance node : scene.nodes()) {
            if (!node.isEmitting() || !node.isVisible()) {
                continue;
            }
            EmitterDefinition emitter = node.definition().emitter().get();
            int due = node.emitDue(dt, node.emitRate());
            if (due <= 0) {
                continue;
            }
            ParticleStyle style = style(emitter.particle());
            if (style == null) {
                continue;
            }
            if (emitter.inLiquid()) {
                emitInLiquid(node, emitter, style, due);
                continue;
            }
            Vector3f at = node.matrix().transformPosition(new Vector3f(emitter.offset()));
            // The velocity turns with the node but keeps its length: a scaled-down node must not slow its particles.
            Vector3f velocity = new Vector3f(emitter.velocity());
            float speed = velocity.length();
            if (speed > 0.0F) {
                node.matrix().transformDirection(velocity).normalize().mul(speed);
            }
            particles.spawn(style, at, velocity, emitter.spread(), due, emitter.color().orElse(0), emitter.coreColor().orElse(0),
                    emitter.scale());
        }
    }

    /** Candles and torches standing in the scene burn. */
    private void burnPlaced(float dt) {
        ParticleStyle flame = style(com.pockyl.diegesis.api.client.DiegesisParticles.FLAME);
        for (NodeInstance node : scene.placedNodes()) {
            if (flame != null && node.placed().burns(dt)) {
                particles.spawn(flame, node.placed().flamePosition(), new Vector3f(0.0F, 0.15F, 0.0F), 0.05F, 1, 0, 0, 1.3F);
            }
        }
    }

    @Override
    public void spawnInLiquid(ResourceLocation particle, String node, int count, int color, Vector3fc velocity) {
        spawnInLiquid(particle, node, count, color, 0, velocity);
    }

    @Override
    public void spawnInLiquid(ResourceLocation particle, String node, int count, int color, int coreColor, Vector3fc velocity) {
        ParticleStyle style = style(particle);
        NodeInstance instance = scene == null || node == null ? null : scene.node(node);
        if (style != null && instance != null) {
            inLiquid(instance, style, count, color, coreColor, velocity, 1.0F);
        }
    }

    @Override
    public void spawnOnLiquid(ResourceLocation particle, String node, int count, int color, Vector3fc velocity) {
        spawnOnLiquid(particle, node, count, color, 0, velocity);
    }

    @Override
    public void spawnOnLiquid(ResourceLocation particle, String node, int count, int color, int coreColor, Vector3fc velocity) {
        ParticleStyle style = style(particle);
        NodeInstance instance = scene == null || node == null ? null : scene.node(node);
        TankBinding binding = instance == null ? null : instance.definition().tank().orElse(null);
        if (style != null && binding != null && !state.getTank(binding.tank()).isEmpty()) {
            particles.spawnOnLiquid(style, instance.matrix(), binding.inner(), surfaceOf(instance, binding), velocity, count, color, coreColor,
                    1.0F);
        }
    }

    @Override
    public void spawnAtLiquidEdge(ResourceLocation particle, String node, int count, int color, float scale) {
        spawnAtLiquidEdge(particle, node, count, color, 0, scale);
    }

    @Override
    public void spawnAtLiquidEdge(ResourceLocation particle, String node, int count, int color, int coreColor, float scale) {
        ParticleStyle style = style(particle);
        NodeInstance instance = scene == null || node == null ? null : scene.node(node);
        TankBinding binding = instance == null ? null : instance.definition().tank().orElse(null);
        if (style != null && binding != null && !state.getTank(binding.tank()).isEmpty()) {
            particles.spawnAtEdge(style, instance.matrix(), binding.inner(), surfaceOf(instance, binding), count, color, coreColor, scale,
                    instance.liquid());
        }
    }

    /** The height of a node's liquid now, in its pixels. */
    private static float surfaceOf(NodeInstance node, TankBinding binding) {
        Box inner = binding.inner();
        return inner.from().y() + (inner.to().y() - inner.from().y()) * node.liquid().fraction();
    }

    @Override
    public boolean isPointerHeld() {
        if (com.pockyl.diegesis.impl.client.hands.HandsSession.isAt(this)) {
            return com.pockyl.diegesis.impl.client.hands.HandsSession.isPointerHeld(this);
        }
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
        return org.lwjgl.glfw.GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(), org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT)
                == org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }

    @Override
    public void pulseHand(float seconds, float strength) {
        com.pockyl.diegesis.impl.client.hands.HandsSession.pulseWorking(this, seconds, strength);
    }

    @Override
    public void feelHand(com.pockyl.diegesis.api.client.HandFeel feel, float share) {
        com.pockyl.diegesis.impl.client.hands.HandsSession.feelWorking(this, null, feel, share);
    }

    @Override
    public void feelHand(net.minecraft.world.InteractionHand hand, com.pockyl.diegesis.api.client.HandFeel feel, float share) {
        com.pockyl.diegesis.impl.client.hands.HandsSession.feelWorking(this, hand, feel, share);
    }

    @Override
    public Optional<com.pockyl.diegesis.api.client.TrackedHand> trackedHand() {
        return com.pockyl.diegesis.impl.client.hands.HandsSession.isAt(this)
                ? com.pockyl.diegesis.impl.client.hands.HandsSession.mainHand(this) : Optional.empty();
    }

    @Override
    public int layFromHand(net.minecraft.world.InteractionHand hand, String node, int count) {
        return com.pockyl.diegesis.impl.client.hands.HandsSession.isAt(this)
                ? com.pockyl.diegesis.impl.client.hands.HandProps.layFrom(this, hand, node, count) : 0;
    }

    @Override
    public void hideInFist(net.minecraft.world.InteractionHand hand) {
        if (com.pockyl.diegesis.impl.client.hands.HandsSession.isAt(this)) {
            com.pockyl.diegesis.impl.client.hands.HandProps.hideAWhile(hand);
        }
    }

    @Override
    public ItemStack inFist(net.minecraft.world.InteractionHand hand) {
        return com.pockyl.diegesis.impl.client.hands.HandsSession.isAt(this)
                ? com.pockyl.diegesis.impl.client.hands.HandProps.heldStack(hand) : ItemStack.EMPTY;
    }

    @Override
    public void takeIntoHand(net.minecraft.world.InteractionHand hand, ItemStack stack) {
        if (com.pockyl.diegesis.impl.client.hands.HandsSession.isAt(this)) {
            com.pockyl.diegesis.impl.client.hands.HandProps.expect(hand, stack);
        }
    }

    @Override
    public boolean isHeldByHand(String node) {
        return com.pockyl.diegesis.impl.client.hands.HandsSession.isAt(this)
                && com.pockyl.diegesis.impl.client.hands.HandsSession.holds(this, node);
    }

    @Override
    public Optional<com.pockyl.diegesis.api.client.TrackedHand> trackedHand(net.minecraft.world.InteractionHand hand) {
        return com.pockyl.diegesis.impl.client.hands.HandsSession.isAt(this)
                ? com.pockyl.diegesis.impl.client.hands.HandsSession.hand(this, hand) : Optional.empty();
    }

    @Override
    public Optional<Vector3f> cursorOn(float height) {
        if (com.pockyl.diegesis.impl.client.hands.HandsSession.isAt(this)) {
            // Worked by tracked hands: there is no cursor, the pointing hand is over the plane where a cursor would be on it.
            return com.pockyl.diegesis.impl.client.hands.HandsSession.pointOn(this, height);
        }
        return focused ? FocusInput.get().cursorOn(this, height) : Optional.empty();
    }

    @Override
    public Optional<Vector3f> screenOn(float x, float y, float height) {
        if (com.pockyl.diegesis.impl.client.hands.HandsSession.isAt(this)) {
            return com.pockyl.diegesis.impl.client.hands.HandsSession.screenOn(this, x, y, height);
        }
        return focused ? FocusInput.get().screenOn(this, x, y, height) : Optional.empty();
    }

    @Override
    public Optional<Vector3f> pointerOn(String node, float height) {
        NodeInstance instance = scene == null ? null : scene.node(node);
        if (instance != null && com.pockyl.diegesis.impl.client.hands.HandsSession.isAt(this)) {
            return com.pockyl.diegesis.impl.client.hands.HandsSession.pointOnNode(this, instance, height);
        }
        return focused && instance != null ? FocusInput.get().pointerOn(this, instance, height) : Optional.empty();
    }

    @Override
    public Optional<net.minecraft.world.InteractionHand> pointerHand(String node) {
        NodeInstance instance = scene == null ? null : scene.node(node);
        return instance != null && com.pockyl.diegesis.impl.client.hands.HandsSession.isAt(this)
                ? com.pockyl.diegesis.impl.client.hands.HandScreens.hand(this, instance) : Optional.empty();
    }

    /** Offers a click on an inventory slot, the cursor empty, to the behaviour; true when it took it. */
    public boolean inventoryClick(int slot, ItemStack stack, int button, boolean shift) {
        try {
            return behavior.onInventoryClick(this, slot, stack, button, shift);
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Client code of station {} at {} failed", type.id(), pos, e);
            return false;
        }
    }

    /** Offers a key going down to the behaviour, before the library's own keys; true when it took it. */
    public boolean key(int keyCode, int scanCode, int modifiers) {
        try {
            return behavior.onKey(this, keyCode, scanCode, modifiers);
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Client code of station {} at {} failed", type.id(), pos, e);
            return false;
        }
    }

    /** Tells the behaviour that typing with tracked hands is over ({@link StationBehavior#onTypingEnd}). */
    public void typingEnded() {
        fire(() -> behavior.onTypingEnd(this));
    }

    /** Offers a typed character to the behaviour; true when it took it. */
    public boolean typed(char character, int modifiers) {
        try {
            return behavior.onChar(this, character, modifiers);
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Client code of station {} at {} failed", type.id(), pos, e);
            return false;
        }
    }

    @Override
    public void leave() {
        com.pockyl.diegesis.impl.client.focus.FocusController focus = com.pockyl.diegesis.impl.client.focus.FocusController.get();
        if (focus.isActive() && focus.station() == this) {
            focus.requestExit();
        } else {
            com.pockyl.diegesis.impl.client.hands.HandsSession.leaveByCode(this);
        }
    }

    /** What a finger dragged on the display {@code node} does ({@link StationBehavior#touchScroll}): 0 for a stroke. */
    public float touchScroll(String node) {
        try {
            return behavior.touchScroll(this, node);
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Client code of station {} at {} failed", type.id(), pos, e);
            return 0.0F;
        }
    }

    /** Offers a turn of the mouse wheel over the scene to the behaviour; true when it took it. */
    public boolean scroll(String node, double amount) {
        try {
            return behavior.onScroll(this, node, amount);
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Client code of station {} at {} failed", type.id(), pos, e);
            return false;
        }
    }

    /** A tracked hand shut at the station: its own code first ({@link StationBehavior#onHandGrip}). */
    public boolean handGrip(net.minecraft.world.InteractionHand hand, String node) {
        try {
            return behavior.onHandGrip(this, hand, node);
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Client code of station {} at {} failed", type.id(), pos, e);
            return false;
        }
    }

    /** Whether a grip of the tracked hand would be the station's own code's now ({@link StationBehavior#wantsHand}). */
    public boolean handWanted(net.minecraft.world.InteractionHand hand) {
        try {
            return behavior.wantsHand(this, hand);
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Client code of station {} at {} failed", type.id(), pos, e);
            return false;
        }
    }

    /** A tracked hand opened with a thing in its fist: the station's own code first ({@link StationBehavior#onHandLetGo}). */
    public boolean handLetGo(net.minecraft.world.InteractionHand hand, ItemStack stack) {
        try {
            return behavior.onHandLetGo(this, hand, stack);
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Client code of station {} at {} failed", type.id(), pos, e);
            return false;
        }
    }

    public boolean itemClick(String node, ItemStack stack, int button, boolean shift) {
        try {
            return behavior.onItemClick(this, node, stack, button, shift);
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Client code of station {} at {} failed", type.id(), pos, e);
            return false;
        }
    }

    /** Bubbles and the like: anywhere in the node's liquid, rising to its surface. */
    private void emitInLiquid(NodeInstance node, EmitterDefinition emitter, ParticleStyle style, int due) {
        inLiquid(node, style, due, emitter.color().orElse(0), emitter.coreColor().orElse(0), emitter.velocity(), emitter.scale());
    }

    private void inLiquid(NodeInstance node, ParticleStyle style, int count, int color, int coreColor, Vector3fc velocity, float scale) {
        TankBinding binding = node.definition().tank().orElse(null);
        TankSpec spec = binding == null ? null : type.schema().tanks().get(binding.tank());
        if (spec == null) {
            return;
        }
        TankContents contents = state.getTank(binding.tank());
        if (contents.isEmpty()) {
            return;
        }
        particles.spawnInLiquid(style, node.matrix(), binding.inner(), surfaceOf(node, binding), velocity, count, color, coreColor, scale,
                node.liquid());
    }

    public void onEvent(SceneEvent event) {
        com.pockyl.diegesis.impl.client.body.BodyAnimator.get().onEvent(this, event);
        if (!reactions.isEmpty()) {
            fire(() -> reactions.handle(this, event));
        }
        fire(() -> behavior.onEvent(this, event));
    }

    /**
     * An event the library found itself (physics, liquids, exposure): the scene's reactions to {@code on} first, then the
     * behaviour. {@code nodeSlot} and {@code otherSlot} name placed things by their slot for the reactions' filters.
     */
    public void onEvent(SceneEvent event, com.pockyl.diegesis.api.scene.fx.Reaction.On on, String node, String nodeSlot, String other,
            String otherSlot, float speed, org.joml.Vector3fc point) {
        if (reactions.wants(on)) {
            fire(() -> reactions.fire(this, on, node, nodeSlot, other, otherSlot, speed, point));
        }
        fire(() -> behavior.onEvent(this, event));
    }

    /** The scene's reactions, for events found by the library itself (physics, liquids). */
    public com.pockyl.diegesis.impl.client.fx.Reactions reactions() {
        return reactions;
    }

    /**
     * Plays an effect here: an effect file's steps, else the handler registered in code, else a burst of the particle style of
     * that id. Then the behaviour hears of it.
     */
    void playEffect(ResourceLocation effect, String node, CompoundTag data) {
        playLook(effect, node, data);
        fire(() -> behavior.onEffect(this, effect, node, data));
    }

    @Override
    public void shareEffect(ResourceLocation effect, String node, CompoundTag data) {
        playLook(effect, node, data);
        if (focused && type.authority() == Authority.SERVER) {
            ClientPlatform.INSTANCE.sendToServer(new Packets.Action(pos, new StationAction.Effect(effect, node == null ? "" : node, data)));
        } else if (focused && entityFrame != null) {
            // No station of the server's: what it does to the entity reaches those around through the entity.
            com.pockyl.diegesis.api.scene.fx.EffectDefinition file = com.pockyl.diegesis.impl.client.fx.FxLibrary.effect(effect);
            if (file != null) {
                com.pockyl.diegesis.impl.client.entity.EntityCues.share(this, file);
            }
        }
    }

    @Override
    public boolean playEntityGesture(String gesture) {
        net.minecraft.world.entity.Entity entity = entity().orElse(null);
        if (entity == null || scene == null) {
            return false;
        }
        java.util.Optional<com.pockyl.diegesis.api.scene.entity.EntityGesture> found = scene.definition().entity().gesture(gesture);
        if (found.isEmpty()) {
            return false;
        }
        com.pockyl.diegesis.impl.client.entity.EntityPoses.get().play(entity, gesture, found.get());
        com.pockyl.diegesis.impl.client.entity.EntityCues.share(this, new com.pockyl.diegesis.api.scene.fx.EffectStep.Gesture(gesture));
        return true;
    }

    @Override
    public void stopEntityGesture() {
        entity().ifPresent(entity -> {
            com.pockyl.diegesis.impl.client.entity.EntityPoses.get().stop(entity);
            com.pockyl.diegesis.impl.client.entity.EntityCues.share(this, new com.pockyl.diegesis.api.scene.fx.EffectStep.Gesture("stop"));
        });
    }

    @Override
    public java.util.Optional<String> entityGesture() {
        return entity().map(entity -> com.pockyl.diegesis.impl.client.entity.EntityPoses.get().playingOn(entity));
    }

    @Override
    public void playEntityStep(com.pockyl.diegesis.api.scene.fx.EffectStep step) {
        if (com.pockyl.diegesis.impl.client.entity.EntityCues.isEntityStep(step)) {
            com.pockyl.diegesis.impl.client.entity.EntityCues.play(this, step);
            com.pockyl.diegesis.impl.client.entity.EntityCues.share(this, step);
        }
    }

    @Override
    public boolean useEntity(java.util.function.Predicate<net.minecraft.world.item.ItemStack> stack) {
        return focused && entity().map(entity -> com.pockyl.diegesis.impl.client.entity.EntityUse.use(entity, stack)).orElse(false);
    }

    /** {@link #playEffect} without telling the behaviour: a scene's own reaction. */
    public void playLook(ResourceLocation effect, String node, CompoundTag data) {
        com.pockyl.diegesis.api.scene.fx.EffectDefinition file = com.pockyl.diegesis.impl.client.fx.FxLibrary.effect(effect);
        if (file != null) {
            fire(() -> com.pockyl.diegesis.impl.client.fx.EffectPlayer.play(this, file, node, data));
            return;
        }
        java.util.Optional<com.pockyl.diegesis.api.client.EffectHandler> handler = ClientRegistry.effect(effect);
        if (handler.isPresent()) {
            fire(() -> handler.get().play(this, node, data));
        } else if (com.pockyl.diegesis.impl.client.fx.FxLibrary.particle(effect) != null) {
            spawnParticles(effect, node, data.contains("count") ? data.getInt("count") : 12, data.getInt("color"),
                    data.getInt("core_color"));
        }
    }

    /** Plays steps written in a scene here. */
    public void playSteps(com.pockyl.diegesis.api.scene.fx.EffectDefinition steps, String node, CompoundTag data) {
        fire(() -> com.pockyl.diegesis.impl.client.fx.EffectPlayer.play(this, steps, node, data));
    }

    /** What another player at this station holds now. */
    void setRemote(UUID player, Presence presence) {
        RemoteHolding previous = remote.remove(player);
        if (previous != null && previous.node != null && scene != null && (presence.isEmpty() || !previous.node.equals(presence.node()))) {
            NodeInstance node = scene.node(previous.node);
            if (node != null) {
                node.showRemoteCarry(null);
                node.setTilt(new Vector3f(1.0F, 0.0F, 0.0F), 0.0F, 0.0F);
            }
        }
        if (presence.isEmpty()) {
            return;
        }
        RemoteHolding holding = previous != null && previous.matches(presence) ? previous : new RemoteHolding(presence);
        holding.target.set(presence.pos());
        holding.rotation.set(presence.rotation());
        holding.pourInto = presence.pourInto();
        holding.flow = presence.flow();
        remote.put(player, holding);
        if (holding.node != null && scene != null) {
            NodeInstance node = scene.node(holding.node);
            if (node != null && !node.isHeld()) {
                node.showRemoteCarry(presence.pos());
                node.setTilt(presence.tilt(), presence.tilt().length(), presence.turn());
            }
        }
    }

    /** Items other players carry over this station, for the renderer. */
    public Collection<RemoteHolding> remoteHoldings() {
        return remote.values();
    }

    /** What the player {@code player} carries over this station as this client shows it, or null. */
    public RemoteHolding remoteHolding(UUID player) {
        return remote.get(player);
    }

    void clearRemote() {
        com.pockyl.diegesis.impl.client.body.BodyAnimator.get().forget(pos);
        for (UUID player : List.copyOf(remote.keySet())) {
            setRemote(player, Presence.NONE);
        }
    }

    /** The action done here; false too when the station's code fails at it. */
    private boolean apply(StationLogic by, Player player, StationAction action) {
        try {
            return ActionHandler.apply(this, by, player, action);
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Action {} at station {} at {} failed", action, type.id(), pos, e);
            return false;
        }
    }

    private void fire(Runnable callback) {
        try {
            callback.run();
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Client code of station {} at {} failed", type.id(), pos, e);
        }
    }

    /** An item or node another player carries, smoothed between their updates. */
    public static final class RemoteHolding {
        private final String node;
        private final ItemStack item;
        private final Vector3f target = new Vector3f();
        private final Vector3f rotation = new Vector3f();
        private final Vector3f shown = new Vector3f();
        private boolean placed;
        private String pourInto = "";
        private float flow;
        private boolean inHand;

        RemoteHolding(Presence presence) {
            this.node = presence.node().isEmpty() ? null : presence.node();
            this.item = presence.carried();
        }

        boolean matches(Presence presence) {
            return (node == null ? presence.node().isEmpty() : node.equals(presence.node())) && ItemStack.matches(item, presence.carried());
        }

        void update(float dt) {
            if (!placed) {
                shown.set(target);
                placed = true;
            }
            float k = 1.0F - (float) Math.pow(0.5, dt / 0.06F);
            shown.lerp(target, k);
        }

        /** The carried item, empty when the player carries a node instead. */
        public ItemStack item() {
            return item;
        }

        /** Whether the player's model holds the item in its fist (a tool): the scene then does not draw it over the cursor. */
        public boolean inHand() {
            return inHand;
        }

        public void setInHand(boolean value) {
            inHand = value;
        }

        public Vector3fc position() {
            return shown;
        }

        /** The lean of the carried thing, degrees about x and z. */
        public Vector3fc rotation() {
            return rotation;
        }
    }
}
