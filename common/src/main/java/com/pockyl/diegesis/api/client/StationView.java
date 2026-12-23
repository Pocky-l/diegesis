package com.pockyl.diegesis.api.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.state.StationState;
import com.pockyl.diegesis.api.station.StationType;

import java.util.Optional;
import java.util.function.Predicate;

/** A station shown on this client, as its {@link StationBehavior} sees it. */
public interface StationView {
    StationType type();

    Level level();

    BlockPos pos();

    /** The direction the station's front faces for this use; the scene is turned to it. */
    Direction facing();

    /**
     * How far past {@link #facing()} the scene is turned for this use, degrees, within -45 to 45: non-zero only for
     * {@code Orientation.PLAYER_FREE}, whose scene faces the player at their own angle. Positive turns the scene the way
     * north turns to east. A node that stands in for the block itself is kept square to the world by
     * {@code node.rotateTo(0, turn(), 0, 0)}.
     */
    default float turn() {
        return 0.0F;
    }

    /**
     * The hand that holds a held station's item ({@code StationType.isHeld()}); empty at a block station. At a held station
     * {@link #pos()} is only the place the library gave the scene in front of the holder's face, no block to read.
     */
    default java.util.Optional<net.minecraft.world.InteractionHand> heldHand() {
        return java.util.Optional.empty();
    }

    /**
     * Whether this held station's scene lies on the tracked hand (VR) that holds its item and turns with it
     * ({@link com.pockyl.diegesis.api.scene.OnHand}), instead of hanging in the air. {@link #pos()} stays the cell it was opened at
     * while the player walks off with it: take a place in the world from a node ({@link NodeView#worldPosition}). Experimental,
     * see {@link TrackedHand}.
     */
    default boolean isOnHand() {
        return false;
    }

    /**
     * The stack that is this held station, as the holder has it in their hand now (also another player's, for a station seen
     * nearby): what a {@code "held": true} visual draws. {@code ItemStack.EMPTY} at a block station.
     */
    default net.minecraft.world.item.ItemStack heldStack() {
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    /**
     * The entity this entity station is at ({@code StationType.isEntity()}), as this client sees it; empty at a block or held
     * station, and while the entity is out of this client's sight. {@link #pos()} is then only the cell the station is keyed at.
     */
    default java.util.Optional<net.minecraft.world.entity.Entity> entity() {
        return java.util.Optional.empty();
    }

    /** This client's copy of the state (the server's for server stations, kept in sync; read it, do not change it). */
    StationState state();

    /** Whether the local player is working at the station right now. */
    boolean isFocused();

    /**
     * Whether anybody works at the station right now, the local player or another one. While so, a station that
     * {@code hidesBlock()} is drawn by its scene alone: show the scene's copy of the block then, and only then.
     */
    boolean isInUse();

    /**
     * Whether the block's own model is left out of the world in this frame, for a station that {@code hidesBlock()}: draw the
     * scene's copy of the block exactly then, and the two swap without a blink. It follows {@link #isInUse} and
     * {@code StationBehavior.holdsBlock} a frame late, and after them stays true until the chunk, built on another thread, shows
     * the block again.
     */
    default boolean isBlockHidden() {
        return isInUse();
    }

    /** The seat the local player holds here ({@code StationType.Builder.seat}); empty when they have none. */
    Optional<String> seat();

    /** Seconds since the station appeared on this client. */
    float age();

    Optional<NodeView> node(String id);

    /** Converts a point in the scene (Blockbench pixels, before the facing turn) to world coordinates. */
    Vec3 toWorld(float x, float y, float z);

    /**
     * Sends a mod-defined action to the station logic ({@code StationLogic.onCustomAction}) - on the server for a
     * server station, directly for a client-only one. Only while the local player works at the station.
     */
    void sendAction(String action, CompoundTag data);

    /**
     * Plays an effect here at once and shows it to everyone near the station: the server passes it on to their clients, which
     * play it as one the logic sent (their behaviours hear it in {@code onEffect}). Only the look, never a change of state; at
     * most 10 a second reach the others and the data must stay small (256 bytes). Use it for what only this client knows,
     * such as a knock in the scene's physics. At a client-only station, or while the local player does not work here, it is
     * played here only.
     *
     * @param node the node it plays at, or {@code null} for the station's middle
     */
    @org.jetbrains.annotations.ApiStatus.Experimental
    default void shareEffect(ResourceLocation effect, String node, CompoundTag data) {
    }

    /**
     * At an entity station, plays the gesture {@code gesture} on the entity's own model (the scene's {@code entity.gestures}, else
     * the library's: {@code wag}, {@code tilt}, {@code nod}, {@code shake_head}, {@code nuzzle}, {@code chew}, {@code paw},
     * {@code rub}, {@code perk}) in place of the one playing, here and for the players around who have the library (through
     * the server, also at a client-only station). False when the station has no entity in sight or no such gesture.
     */
    default boolean playEntityGesture(String gesture) {
        return false;
    }

    /** Ends the gesture playing on the entity of an entity station, here and for the players around. */
    default void stopEntityGesture() {
    }

    /** The gesture playing on the entity of an entity station and not ending, if any. */
    default java.util.Optional<String> entityGesture() {
        return java.util.Optional.empty();
    }

    /**
     * At an entity station, plays one entity step at the entity here and for the players around (an {@code entity_sound},
     * {@code entity_event} or {@code entity_gesture} written in code: {@code new EffectStep.EntityEvent("hearts", -1, 7)}).
     * Other steps are ignored.
     */
    default void playEntityStep(com.pockyl.diegesis.api.scene.fx.EffectStep step) {
    }

    /**
     * At an entity station the local player works at, uses the entity as the game's right click does, with the first stack of
     * the player's inventory that {@code stack} takes in the hand for that click (the main hand's own first, then the hotbar,
     * the off hand, then the rest of the inventory, swapped into the hand and back). The click goes to the server as the
     * game's own, so the result is the game's (wool shorn, milk in the bucket, a wolf tamed, love), on any server, and works
     * from a client-only station. {@code ItemStack::isEmpty} uses it with an empty hand. False when no stack is taken, the
     * entity is out of reach or the game did nothing with the click here.
     */
    default boolean useEntity(java.util.function.Predicate<net.minecraft.world.item.ItemStack> stack) {
        return false;
    }

    /**
     * Whether shift is held now, as the station's own clicks see it: for a {@code SceneEvent.Click} or a key that does more
     * with shift. Read it here rather than from {@code Screen.hasShiftDown()}, which test drivers cannot press.
     */
    default boolean isShiftDown() {
        return com.pockyl.diegesis.impl.client.focus.FocusScreen.shiftDown();
    }

    /**
     * Throws a burst of scene particles from a node (its origin; the station's centre for {@code null}).
     *
     * @param particle a style id ({@link DiegesisParticles} or registered)
     * @param color    an ARGB tint, or 0 for the style's own colour
     */
    void spawnParticles(ResourceLocation particle, String node, int count, int color);

    /** {@link #spawnParticles(ResourceLocation, String, int, int)} with a tint for the style's core too; 0 is the style's own core colour. */
    default void spawnParticles(ResourceLocation particle, String node, int count, int color, int coreColor) {
        spawnParticles(particle, node, count, color);
    }

    /**
     * Scene particles at a point of the scene (pixels, before the facing turn), flying off with {@code velocity}
     * (pixels per second) give or take a little.
     *
     * @param color an ARGB tint, or 0 for the style's own colour
     */
    void spawnParticles(ResourceLocation particle, Vector3fc at, Vector3fc velocity, float spread, int count, int color);

    /** {@link #spawnParticles(ResourceLocation, Vector3fc, Vector3fc, float, int, int)} with a tint for the style's core too; 0 is the style's own core colour. */
    default void spawnParticles(ResourceLocation particle, Vector3fc at, Vector3fc velocity, float spread, int count, int color,
            int coreColor) {
        spawnParticles(particle, at, velocity, spread, count, color);
    }

    /**
     * Scene particles anywhere inside the liquid of a node with a {@code tank} (wherever the node is now, also while it is
     * carried or tipped); they rise with {@code velocity} (pixels per second, in the node's space) and die at the
     * surface. Nothing happens while the tank is empty. Glints in a reacting brew, bubbles from a dropped stone.
     */
    void spawnInLiquid(ResourceLocation particle, String node, int count, int color, Vector3fc velocity);

    /** {@link #spawnInLiquid(ResourceLocation, String, int, int, Vector3fc)} with a tint for the style's core too; 0 is the style's own core colour. */
    default void spawnInLiquid(ResourceLocation particle, String node, int count, int color, int coreColor, Vector3fc velocity) {
        spawnInLiquid(particle, node, count, color, velocity);
    }

    /**
     * Scene particles leaving the surface of a node's liquid, at random points of it, with {@code velocity} (pixels per second, in
     * the node's space): steam off a soup. Nothing happens while the tank is empty.
     */
    void spawnOnLiquid(ResourceLocation particle, String node, int count, int color, Vector3fc velocity);

    /** {@link #spawnOnLiquid(ResourceLocation, String, int, int, Vector3fc)} with a tint for the style's core too; 0 is the style's own core colour. */
    default void spawnOnLiquid(ResourceLocation particle, String node, int count, int color, int coreColor, Vector3fc velocity) {
        spawnOnLiquid(particle, node, count, color, velocity);
    }

    /**
     * Scene particles on the surface of a node's liquid along its walls, where a pot starts to boil: small bubbles, {@code scale} times the
     * style's size, that stay where they are and ring the liquid when they end. Use {@code DiegesisParticles.BUBBLE_POP}.
     */
    void spawnAtLiquidEdge(ResourceLocation particle, String node, int count, int color, float scale);

    /** {@link #spawnAtLiquidEdge(ResourceLocation, String, int, int, float)} with a tint for the style's core too; 0 is the style's own core colour. */
    default void spawnAtLiquidEdge(ResourceLocation particle, String node, int count, int color, int coreColor, float scale) {
        spawnAtLiquidEdge(particle, node, count, color, scale);
    }

    /**
     * Keeps a stream of liquid running this frame from {@code from} down to {@code to} (scene pixels, before the facing turn), as
     * the stream of a vessel poured by hand looks: a bottle an animation tips over a pot, milk poured over a cake. Call it every
     * frame while it runs; once the calls stop, the stream lets go of {@code from} and falls the rest of the way. Calls with the
     * same {@code key} feed one stream.
     *
     * @param color      ARGB colour of the liquid
     * @param flow       how thick it runs, 0 to 1 (the scene's {@code pouring.stream_width} at 1)
     * @param liquidNode a node with a tank whose liquid the stream lands in and stirs up with rings, or {@code null}: it only splashes
     */
    default void pourStream(String key, Vector3fc from, Vector3fc to, int color, float flow, String liquidNode) {
    }

    /**
     * Where the local player's cursor points on the level plane at {@code height} (scene pixels, before the facing turn): a spoon
     * following the hand over a soup. Empty when the player is not working here or looks away from the plane.
     */
    Optional<org.joml.Vector3f> cursorOn(float height);

    /**
     * Where a point of the local player's screen ({@code x, y} fractions of its width and height, 0,0 the top left) lies on the level
     * plane at {@code height} (scene pixels, before the facing turn): things coming from the player's side, as food from the
     * inventory at the bottom of the screen. Empty when the player is not working here or that point looks away from the plane.
     */
    Optional<org.joml.Vector3f> screenOn(float x, float y, float height);

    /**
     * Where the local player's cursor points on the plane through a node at {@code height} over its origin, in the node's own pixels: a
     * page, a map on a table, also while the node is tilted and moves. Empty when the player is not working here, or there is no such node.
     */
    Optional<org.joml.Vector3f> pointerOn(String node, float height);

    /**
     * Leaves the station for the local player, as Escape does, however it is worked: the program on a display was closed. Worked by
     * tracked hands (VR) it shuts at the next tick and does not open again just because a hand is still near: a grip or a finger on
     * it does that. Nothing when the player is not working here.
     */
    default void leave() {
    }

    /**
     * Opens the scene's inventory for the local player, or closes it: slides the {@code inventory_drawer} out and pins it,
     * or shows an inventory laid out with {@code "show": "toggle"}. Only while the player works at the station.
     */
    void setInventoryOpen(boolean open);

    /** Whether the scene's inventory is out for the local player. */
    boolean isInventoryOpen();

    /**
     * Which of the local player's stacks a {@code compact} inventory drawer shows: the ones the station can use. Null, the
     * default, shows every stack that is not empty.
     */
    void setInventoryFilter(Predicate<ItemStack> filter);

    /**
     * Moves what stands on a surface of the scene's {@code placing} with a part that moves: a drawer sliding out, the shelves
     * of a door. {@code transform} is in station pixels, from where the surface is written in the scene to where it is now;
     * write the surface where the part stands open, so that the cursor finds its places there. The identity, the default,
     * leaves the items where they are.
     *
     * @param surface the surface's index in the scene's {@code placing.surfaces}
     */
    default void setSurfaceTransform(int surface, Matrix4fc transform) {
    }

    /**
     * Whether the items of the scene's {@code placing} are drawn: off while they are shut away, inside a cupboard whose
     * copy the scene no longer shows. On by default; set it every frame it should hold.
     */
    default void setPlacingVisible(boolean visible) {
    }

    /**
     * Whether the items of the scene's {@code placing} can be reached: picked up, moved, and the surfaces take what the hand
     * carries. Off while they are seen but out of reach, behind the shut glass door of an oven. On by default; set it every
     * frame it should hold.
     */
    default void setPlacingReachable(boolean reachable) {
    }

    /**
     * Whether the items on one surface of the scene's {@code placing} are drawn, and the surface takes any: off while that
     * surface is shut away (one of two drawers pushed in) and the rest are open. On by default; kept until set again.
     *
     * @param surface the surface's index in the scene's {@code placing.surfaces}
     */
    default void setSurfaceVisible(int surface, boolean visible) {
    }

    /**
     * Whether the scene's {@code placing} has room for one more stack of {@code stack}: a free spot on a surface shown now where
     * it stands clear of the items there (at its full size, or smaller down to {@code scale_range}'s least). What fits in is a
     * matter of room, not of slots: a station asks before it takes a stack in by a shift-click. False without a placing.
     */
    default boolean hasRoomFor(net.minecraft.world.item.ItemStack stack) {
        return false;
    }

    /**
     * Whether the library leaves out the stack on the local player's cursor while it is over the scene: the station draws it
     * itself, as the tool it is (a knife over a board that comes down when clicked). Set it every frame it should hold; it is off
     * again when the player leaves.
     */
    void setCarriedHidden(boolean hidden);

    /**
     * Keeps the stroke going after its button came up, until the next click, which ends it and does nothing else: a short click on
     * a stroke node can take the object in hand (a spoon to stir with) so that nobody has to hold the button. Works only while the
     * behaviour hears that stroke's {@code SceneEvent.Stroke} END; the stroke starts again with START.
     */
    void holdStroke();

    /**
     * Whether the local player came to the station by using its block, not by going over from a neighbour: what they held in the
     * hand was meant for it (food to put down, a knife to cut with). Holds while they work here. False when they came with an
     * igniter in the hand ({@code StationTags.IGNITERS}): they meant to light the block, and fire never goes into a place.
     */
    boolean openedByUse();

    /**
     * Takes the stack in the player's inventory slot {@code slot} (0-35, the hotbar first) onto the cursor, as a click on it in the
     * drawer does; the server's answer decides. When the player leaves, it goes back to that slot if that is still free.
     */
    void takeFromInventory(int slot);

    /**
     * Puts the stack on the cursor back into the player's inventory, to the slot it was taken from while that is free, as a right
     * click that nothing in the scene takes does (scene option {@code put_away}); the server's answer decides. For a station whose
     * own right click would otherwise use the stack, such as a knife over food.
     */
    void putAwayCarried();

    /**
     * Glides the local player's camera to a glance of the rig ({@code camera.glances}); it stays there until the player
     * looks back or {@link #glanceBack()}. Only while the player works at the station.
     *
     * @return false when the scene has no such glance or the player is not working here
     */
    boolean glance(String id);

    /** Glides the camera back from a glance to the rig. */
    void glanceBack();

    /** The glance the local player looks at or is on the way to. */
    Optional<String> currentGlance();

    /**
     * Moves the whole camera of the station (its shot, seat, inventory shot and glances) by {@code x}, {@code y}, {@code z} scene
     * pixels; it glides there. For a station whose work moves, such as a tower worked at different heights. Kept until set again.
     * Set from {@code onSceneReady} or {@code onOpen}, the camera flies straight to the moved shot.
     */
    default void moveCamera(float x, float y, float z) {
    }

    /**
     * Mirrors the station's camera (its shot, inventory shot and glances) across the upright plane {@code x} = {@code plane}
     * scene pixels: a shot from the front left looks from the front right. For a block that comes in two hands, such as a
     * cupboard whose door hangs on either side, so that the camera stands on the side the door leaves free. {@code NaN} turns it
     * off. Set from {@code onSceneReady} or {@code onOpen}; kept until set again.
     */
    default void mirrorCamera(float plane) {
    }

    /**
     * Stands the whole scene this many pixels higher than its block, lower when negative: its look, its camera and where the
     * cursor finds things. For a block that another mod draws raised or sunk where it stands (Culinary Compat sets Farmer's
     * Delight's cookware a pixel lower on Cooking for Blockheads' counters), so that the scene stays where the block is seen.
     * A block station's only; set from {@code onSceneReady}, kept until set again.
     *
     * @since 1.0.0-beta.22
     */
    default void setLift(float pixels) {
    }

    /** How far the scene stands above its block ({@link #setLift}), pixels. */
    default float lift() {
        return 0.0F;
    }

    /** The plane the camera is mirrored across ({@link #mirrorCamera}), or {@code NaN}. */
    default float cameraMirror() {
        return Float.NaN;
    }

    /** How far the camera is moved by {@link #moveCamera}, scene pixels. */
    default org.joml.Vector3fc cameraMove() {
        return new org.joml.Vector3f();
    }

    /**
     * Shows a short line at the edge of the screen while the local player works at the station (scene field
     * {@code captions}): whose turn it is, what just happened. It replaces the line shown before.
     *
     * @param text    the line; {@code null} clears it
     * @param seconds how long it stays; 0 or less until it is replaced
     */
    void showCaption(net.minecraft.network.chat.Component text, float seconds);

    /**
     * Lays something drawn by the mod over the scene for the local player: a book of recipes, a map. It takes the mouse until it is
     * closed; {@code null} closes it. Only while the player works at the station.
     */
    void showOverlay(ScreenOverlay overlay);

    /**
     * Keeps a sound going at the station for as long as it is wanted: simmering, a machine running, a stir. Call it every frame or now and
     * then with what you want now; it glides to that volume and pitch, starts by itself and fades out at a volume of 0. The sound's file must
     * loop without a seam. {@code name} tells a station's loops apart.
     */
    void loopSound(String name, SoundEvent sound, float volume, float pitch);

    /** Plays a sound at a node (or the station's centre for {@code null}). */
    void playSound(SoundEvent sound, String node, float volume, float pitch);

    /**
     * The open vanilla menu of a menu-backed station ({@code StationType.Builder.menu}) while the local player works at it;
     * null for other stations and before the server has opened it.
     */
    default MenuAccess menu() {
        return null;
    }

    /**
     * Plays a gesture of the scene's {@code player} options on the local player's own model, by its name (a built-in one such
     * as {@code "press"} or {@code "stir"}, or one the scene defines): for what the station's own code knows and the library
     * cannot guess, a hammer blow on the third click. Everyone around sees it. A gesture that lasts ({@code "hold": true}) runs
     * until {@link #stopGesture()}. Returns false when the scene has no gesture of that name or the local player does not work
     * here.
     */
    default boolean playGesture(String gesture) {
        return false;
    }

    /** Ends the lasting gesture started by {@link #playGesture}. */
    default void stopGesture() {
    }

    /**
     * Puts a node of the scene into the hand of the local player's own model, for a tool the station's own code moves (a
     * hammer that strikes by itself after a click): the hand holds it by the scene's grip for it ({@code player.grips}), or by
     * the node's own place when the scene names none, and goes with it wherever the code takes it, until
     * {@link #releaseNode()}. Everyone around sees it. A node that is hidden is not held until it shows. Returns false when
     * the scene has no such node or the local player does not work here.
     */
    default boolean holdNode(String node) {
        return false;
    }

    /** Takes the node {@link #holdNode} put into the model's hand out of it. */
    default void releaseNode() {
    }

    /**
     * Says what the local player's own model holds in its working hand as a tool while the cursor carries nothing (a knife
     * offered from the inventory that cuts at a click): the players around see it in the model's fist, held by the handle
     * ({@code player.reach.tool}). What the cursor carries comes before it. An empty stack takes it out again; it is
     * forgotten when the station is left.
     */
    default void setHandItem(ItemStack tool) {
    }

    /**
     * Says that the local player reads now (true) or has stopped (false): their model takes its book out, holds it open and
     * looks into it, and puts it away again, as it does by itself while the cursor is on the scene's book
     * ({@code player.book.nodes}). For a book or a panel of the station's own that is no node of the scene. Everyone around
     * sees it. Returns false when the scene's model does not read or the local player does not work here.
     */
    default boolean setReading(boolean reading) {
        return false;
    }

    /**
     * The tracked hand that works at the station (the one with a thing in its fist, else the main hand) feels a buzz in its
     * controller for {@code seconds}, {@code strength} from 0 to 1: a blade meeting the food, a board under it. Nothing with
     * the mouse or when the station is not worked by tracked hands (VR). Experimental, see {@link TrackedHand}.
     */
    default void pulseHand(float seconds, float strength) {
    }

    /**
     * The tracked hand that works at the station (as for {@link #pulseHand}) feels one of the library's named feels, at
     * {@code share} (0 to 1) of its strength: a station's own hand work in the same language as the rest (a hammer's blow
     * is {@link HandFeel#KNOCK}, a saw cutting {@link HandFeel#GRIND}). Nothing with the mouse. Experimental, see
     * {@link TrackedHand}.
     */
    default void feelHand(HandFeel feel, float share) {
    }

    /** As {@link #feelHand(HandFeel, float)}, in the given hand: the one that holds the work still feels each blow too. */
    default void feelHand(net.minecraft.world.InteractionHand hand, HandFeel feel, float share) {
    }

    /**
     * The local player's main hand while the station is worked by tracked hands (VR) and not by the mouse; empty otherwise.
     * With it there is no cursor: {@link #cursorOn} answers with this hand over the asked plane. Experimental, see
     * {@link TrackedHand}.
     */
    default Optional<TrackedHand> trackedHand() {
        return Optional.empty();
    }

    /**
     * Either of the local player's tracked hands by name, while the station is worked by tracked hands (VR) and that hand is
     * tracked; empty otherwise. For two-handed work: the hand that does not hold the tool steadies what the other works (food
     * on a board, a blade on an anvil). Its stack is what that hand holds (the off hand slot for the off hand). Experimental,
     * see {@link TrackedHand}.
     */
    default Optional<TrackedHand> trackedHand(net.minecraft.world.InteractionHand hand) {
        return Optional.empty();
    }

    /**
     * Whether a tracked hand (VR) of the local player holds node {@code node} now: a door or drawer held by its {@code joint},
     * a carried thing. A joint's control follows the hand while it is held: draw the node right where the control is, without a
     * motion of its own towards it. False with the mouse. Experimental, see {@link TrackedHand}.
     */
    default boolean isHeldByHand(String node) {
        return false;
    }

    /**
     * What the tracked hand {@code hand} holds in its fist as a thing taken out of the inventory (VR), while the station is
     * worked by tracked hands; empty for an open hand, for one that only holds its hotbar stack, and with the mouse. Unlike
     * {@link TrackedHand#stack()} it is never what the player merely holds. Experimental, see {@link TrackedHand}.
     */
    default ItemStack inFist(net.minecraft.world.InteractionHand hand) {
        return ItemStack.EMPTY;
    }

    /**
     * The thing in the tracked hand's fist is not drawn for a moment (a tenth of a second): ask every frame while the station
     * shows it where it is about to go instead (an ornament already on the branch the fist is at), so the fist hides nothing.
     * Nothing with the mouse. Experimental, see {@link TrackedHand}.
     */
    default void hideInFist(net.minecraft.world.InteractionHand hand) {
    }

    /**
     * Lays up to {@code count} of what the tracked hand {@code hand} holds in its fist into the slot of node {@code node}, with
     * the same clicks as letting it go there, wherever the hand is: for hand work the station sees itself (a pinch of powder
     * sprinkled over the stand into its fuel). How many it took; 0 with the mouse, with nothing in the fist, or when the
     * slot takes none. What is left stays in the fist. Experimental, see {@link TrackedHand}.
     */
    default int layFromHand(net.minecraft.world.InteractionHand hand, String node, int count) {
        return 0;
    }

    /**
     * What the station's server is about to put into the player's inventory for an action just sent (done food lifted out of
     * a pan by a hand shut on it) is held in the fist of the tracked hand {@code hand} once it arrives, as a thing taken out
     * of a slot is: it is in the inventory, and let go anywhere it stays there (or is laid where it is let go, as any thing
     * in the fist). Nothing with the mouse, or when the hand has opened or took something else before the stack came.
     * Experimental, see {@link TrackedHand}.
     */
    default void takeIntoHand(net.minecraft.world.InteractionHand hand, ItemStack stack) {
    }

    /**
     * Whether what points at the station is held down now: the left mouse button, or with tracked hands the grip of the
     * pointing hand. For a drag a behaviour follows by itself.
     */
    default boolean isPointerHeld() {
        return false;
    }

    /**
     * The tracked hand whose finger is on the {@code touch_screen} node, or that points at it: the one {@link #pointerOn} answers for.
     * Empty with the mouse and while neither hand is at it. Experimental, see {@link TrackedHand}.
     */
    default Optional<net.minecraft.world.InteractionHand> pointerHand(String node) {
        return Optional.empty();
    }
}
