package com.pockyl.diegesis.api.client.motion;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleFunction;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import com.pockyl.diegesis.impl.client.motion.Motions;

/**
 * A short motion of a player's hand out in the world, with no station and no scene: a book put into a shelf. The player sees
 * their own arm reach for the target, the thing in it go there, and the camera give a little; the players around see the body
 * do it. How it all moves is a clip, {@code assets/<namespace>/diegesis/motions/<path>.json} (reloaded with F3+T); what it
 * moves, and when the world shows the result, is said here.
 *
 * <p>Only drawing: nothing is sent, and the game goes on as without it. Never shown for a player working at a station, or with
 * tracked hands (VR).
 *
 * <pre>{@code
 * HandMotion.of(ResourceLocation.fromNamespaceAndPath("mymod", "shelf_put"), player)
 *         .target(spine, Direction.NORTH).hand(InteractionHand.MAIN_HAND)
 *         .thing(new Book()).look(pos, state -> state.setValue(SLOT, false), "touch")
 *         .play();
 * }</pre>
 */
@ApiStatus.Experimental
public final class HandMotion {
    /** A block's drawn state while the motion lasts; {@code over}: the states it is drawn over, null for those of the block now there. */
    public record Look(BlockPos pos, @Nullable Predicate<BlockState> over, UnaryOperator<BlockState> as, String until) {
    }

    /** Sounds of the game at the target, held back until a mark. */
    public record Sounds(Set<SoundEvent> events, String until) {
    }

    private final ResourceLocation clip;
    private final AbstractClientPlayer player;
    private Vec3 target = Vec3.ZERO;
    private Direction face = Direction.NORTH;
    private InteractionHand hand = InteractionHand.MAIN_HAND;
    private float camera = 1.0F;
    private MotionThing thing;
    private final List<Look> looks = new ArrayList<>();
    private Sounds sounds;
    private String drops;
    private BooleanSupplier landed = () -> true;
    private float speed = 1.0F;
    private boolean ownHand = true;
    private boolean body = true;
    private boolean givesWay;
    private float yaw = Float.NaN;
    private DoubleFunction<Vec3> way;
    private BooleanSupplier stays;
    private Runnable after;
    private final Map<String, List<Runnable>> marks = new HashMap<>();

    private HandMotion(ResourceLocation clip, AbstractClientPlayer player) {
        this.clip = Objects.requireNonNull(clip, "clip");
        this.player = Objects.requireNonNull(player, "player");
    }

    /** A motion of {@code player} by the clip of that id. */
    public static HandMotion of(ResourceLocation clip, AbstractClientPlayer player) {
        return new HandMotion(clip, player);
    }

    /** Where the hand goes: a point in the world, on a block's face that looks to {@code face}. */
    public HandMotion target(Vec3 point, Direction face) {
        this.target = point;
        this.face = face;
        return this;
    }

    /** Which hand; the main one by default. */
    public HandMotion hand(InteractionHand hand) {
        this.hand = hand;
        return this;
    }

    /** How much of the clip's camera the player gets, 0 to 1. */
    public HandMotion camera(float strength) {
        this.camera = strength;
        return this;
    }

    /** What the hand moves; the clip's {@code thing.shown} says when it is seen. */
    public HandMotion thing(MotionThing thing) {
        this.thing = thing;
        return this;
    }

    /**
     * Draws the block at {@code pos} as {@code as} makes of its state until the clip's mark {@code until}: the server's answer
     * comes before the hand does. Only what is drawn: the world's state is the server's. Several blocks (a door's two halves) may be
     * named, each by a call of its own.
     */
    public HandMotion look(BlockPos pos, UnaryOperator<BlockState> as, String until) {
        looks.add(new Look(pos.immutable(), null, as, until));
        return this;
    }

    /**
     * {@link #look(BlockPos, UnaryOperator, String)} of a block that becomes another one before the hand is there (a cauldron
     * that is filled): drawn over every state that passes {@code over}.
     */
    public HandMotion look(BlockPos pos, Predicate<BlockState> over, UnaryOperator<BlockState> as, String until) {
        looks.add(new Look(pos.immutable(), over, as, until));
        return this;
    }

    /**
     * What the hand is on moves, and the hand goes with it (a door's leaf): where in the world the target is when the clip's track
     * {@code target.move} says so, from 0 (as it begins) to 1.
     */
    public HandMotion moves(DoubleFunction<Vec3> way) {
        this.way = way;
        return this;
    }

    /**
     * Holds the game's {@code events} at the target back until the clip's mark {@code until}; without any, the first sound of a block
     * there, and what the game lets a block be heard and seen to do (a composter's sparkles, a jukebox's music, the swing of a bell
     * that has a {@link #look}). A sound that may come before the motion starts must have been named to {@link WorldHooks#holdSounds} before.
     */
    public HandMotion sounds(String until, SoundEvent... events) {
        this.sounds = new Sounds(Set.of(events), until);
        return this;
    }

    /**
     * The items the block throws out while the hand is on its way are seen from the clip's mark {@code until} only, and come out
     * of the target then.
     */
    public HandMotion drops(String until) {
        this.drops = until;
        return this;
    }

    /**
     * Whether the world shows the motion's outcome: until it does, the thing stays where it ended, a second at most (a slow
     * server).
     */
    public HandMotion landed(BooleanSupplier landed) {
        this.landed = landed;
        return this;
    }

    /**
     * At its end the motion stays as its clip ends for as long as {@code more} says so (a chest that is open); then {@code after} runs,
     * which may start another motion from there. Not run for a motion that was cut short or had nothing to stay for.
     */
    public HandMotion stays(BooleanSupplier more, Runnable after) {
        this.stays = more;
        this.after = after;
        return this;
    }

    /** Runs {@code what} at the clip's mark {@code mark}. */
    public HandMotion on(String mark, Runnable what) {
        marks.computeIfAbsent(mark, name -> new ArrayList<>()).add(what);
        return this;
    }

    /** How fast the clip goes, 1 as it is written. */
    public HandMotion speed(float speed) {
        this.speed = Math.max(speed, 0.05F);
        return this;
    }

    /** Whether the player sees their own arm do it; on by default. Off, the block and its sounds wait for nothing. */
    public HandMotion ownHand(boolean shown) {
        this.ownHand = shown;
        return this;
    }

    /** Whether the player's model does it, for others and in third person; on by default. */
    public HandMotion body(boolean shown) {
        this.body = shown;
        return this;
    }

    /**
     * Whether the motion gives way to other mods that animate the player ({@link OtherAnimationMods}): the model leaves it be
     * while another mod has the model (an emote, a weapon's swing, a parkour move, a model of its own), and the own arm while
     * another mod draws the first-person hands. Off by default: the motion is laid over theirs.
     */
    public HandMotion givesWay(boolean yes) {
        this.givesWay = yes;
        return this;
    }

    /** The yaw (degrees) a target on a top or underside is turned by, as if from a player who looks so; the player's by default. */
    public HandMotion yaw(float degrees) {
        this.yaw = degrees;
        return this;
    }

    /** Whether {@code player} does a motion at {@code target} now. */
    public static boolean isPlaying(AbstractClientPlayer player, Vec3 target) {
        return Motions.get().isPlaying(player, target);
    }

    /** Starts it. False when it cannot be shown: no such clip, the player works at a station, tracked hands. */
    public boolean play() {
        return Motions.get().play(this);
    }

    public ResourceLocation clip() {
        return clip;
    }

    public AbstractClientPlayer player() {
        return player;
    }

    public Vec3 target() {
        return target;
    }

    public Direction face() {
        return face;
    }

    /** Where the target moves; null when it stays. */
    public @Nullable DoubleFunction<Vec3> way() {
        return way;
    }

    public InteractionHand hand() {
        return hand;
    }

    /** The arm of {@link #hand()}. */
    public HumanoidArm arm() {
        return hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
    }

    public float camera() {
        return camera;
    }

    public @Nullable MotionThing thing() {
        return thing;
    }

    public List<Look> looks() {
        return looks;
    }

    public float speed() {
        return speed;
    }

    public boolean ownHand() {
        return ownHand;
    }

    public boolean body() {
        return body;
    }

    public boolean givesWay() {
        return givesWay;
    }

    /** The yaw a target on a top or underside is turned by. */
    public float yaw() {
        return Float.isNaN(yaw) ? player.getYRot() : yaw;
    }

    public @Nullable Sounds sounds() {
        return sounds;
    }

    /** The mark the block's dropped items are seen from; null when from the first. */
    public @Nullable String drops() {
        return drops;
    }

    public BooleanSupplier landed() {
        return landed;
    }

    /** Whether the motion stays at its end; null when it never does. */
    public @Nullable BooleanSupplier stays() {
        return stays;
    }

    /** What runs when it stayed and does no more. */
    public @Nullable Runnable after() {
        return after;
    }

    /** What runs at each mark. */
    public Map<String, List<Runnable>> marks() {
        return marks;
    }
}
