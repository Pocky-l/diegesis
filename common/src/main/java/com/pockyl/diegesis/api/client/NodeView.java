package com.pockyl.diegesis.api.client;

import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.scene.NodeDefinition;
import com.pockyl.diegesis.api.scene.Visual;

/**
 * A node of a shown scene, for client code to animate. Offsets, extra rotation and scale are added on top of the node's
 * place from the scene file and of what the player does with it; they belong to this client only.
 */
public interface NodeView {
    String id();

    NodeDefinition definition();

    /** The node's free-form {@code extra} data from the scene file. */
    default JsonObject extra() {
        return definition().extra();
    }

    boolean isVisible();

    /** Shows or hides the node and its children. */
    void setVisible(boolean visible);

    /** Moves the node by {@code x, y, z} pixels from its place, over {@code seconds} (0 = at once), eased. */
    void moveTo(float x, float y, float z, float seconds);

    /**
     * Moves the node like {@link #moveTo}, but over an arc: {@code height} pixels above the straight way at the middle. A
     * game piece picked up and set down, a thing tossed across the table.
     */
    void hopTo(float x, float y, float z, float height, float seconds);

    /** Whether a {@link #moveTo} or {@link #hopTo} has not arrived yet. */
    boolean isMoving();

    /**
     * Where a point of this node, in its own pixels, is in the scene's pixels now: after its moves, turns and sizes, its parents'
     * too, as last drawn. Things that hang from a turning node (a line from a rod's tip) follow it with this.
     */
    default org.joml.Vector3f toScene(float x, float y, float z) {
        return new org.joml.Vector3f(x, y, z);
    }

    /**
     * Switches the player's use of the node off or on: while off it stays visible, but the cursor passes through it and it
     * cannot be taken, clicked or turned. Pieces that are not the player's to move, a control out of order.
     */
    void setEnabled(boolean enabled);

    boolean isEnabled();

    /**
     * Takes the hover outline over for the player working at the station: from the first call on code alone decides, the
     * cursor no longer does. The piece they picked stays outlined, a piece they cannot act on stays without one.
     */
    void setOutlined(boolean outlined);

    /**
     * Outlines only the part of the node the player sees, never what other things in front of it hide: one of a stack of
     * baskets shows as its own band, not as its whole shape through the ones over it. Off by default: the outline is the node's
     * whole silhouette, as a glowing entity's. Under a shader pack the whole silhouette stays.
     */
    default void setOutlineSeenOnly(boolean seenOnly) {
    }

    /**
     * Draws the node's own visual and shape over everything else while the local player works at the station, smooth like a
     * {@link NodePainter#smooth()} painter: a badge beside an object that the block itself or a neighbour must never hide. For
     * everybody else it is drawn with the scene as before.
     */
    default void setOnTop(boolean onTop) {
    }

    /** Turns the node by extra Euler degrees (applied y, x, z) over {@code seconds}, eased. */
    void rotateTo(float x, float y, float z, float seconds);

    /** Scales the node by {@code factor} over {@code seconds}, eased. */
    void scaleTo(float factor, float seconds);

    /**
     * Keeps the node turning about its own axes at {@code x, y, z} degrees per second (a stirrer bar, a fan), on top of
     * {@link #rotateTo}; all zeros stops it where it is.
     */
    void spin(float x, float y, float z);

    /** Shakes the node by up to {@code pixels} in every direction, dying away over {@code seconds} (a bump, a burst). */
    void shake(float pixels, float seconds);

    /**
     * Draws another visual instead of the scene file's, in the visual's own tint; {@code null} goes back to it. The hit box
     * stays the scene's.
     */
    void setVisual(Visual visual);

    /** The visual drawn now: the one set by code, else the scene file's. */
    java.util.Optional<Visual> visual();

    /**
     * Changes the text shown next to the cursor over the node ({@code null}: the scene file's {@code tooltip} again). A
     * gauge reading, the name of what a sample tube holds.
     */
    void setTooltip(Component text);

    /**
     * The item a node draws itself (a result hovering over the work, painted by the behaviour): its tooltip shows next to the cursor
     * over the node, as over a slot, and recipe viewers' keys work there. Empty: none, the text tooltip again.
     */
    default void setTooltipItem(net.minecraft.world.item.ItemStack stack) {
    }

    /**
     * What the node's slot shows see-through while it is empty, instead of the scene file's {@code ghost}: the things that go here
     * now, worked out by the behaviour (a water bottle, the payment the block takes). Several take turns; an empty list shows
     * nothing; {@code null} goes back to the scene file's.
     */
    default void setGhostItems(java.util.List<net.minecraft.world.item.ItemStack> stacks) {
    }

    /** Multiplies an ARGB colour into the node's visual (alpha below 255 fades it). */
    void setTint(int argb);

    /** Switches the node's particle emitter (from the scene file) on or off. */
    void setEmitting(boolean emitting);

    /**
     * Changes how many particles a second the node's emitter gives off (the scene file's {@code rate} until then): a
     * flame that grows with the gas knob.
     */
    void setEmitRate(float perSecond);

    /**
     * Draws the node's liquid in another colour whatever it is made of, an ARGB value; 0 goes back to the liquid's own. The
     * colour drifts there as a mixture's does: a soup that takes the colour of what is in it.
     */
    void setLiquidColor(int argb);

    /**
     * How restless the node's liquid surface is, 0 (still) to 1 (a rolling boil); the surface churns and swells with it.
     */
    void setAgitation(float amount);

    /**
     * Leaves a trail on the node's liquid at {@code x, z} (the node's pixels): call it as something moves through, a spoon, a finger. The trail is
     * a furrow in the liquid's own colour, lit on one side; it stays in the liquid, goes round with {@link #setCurrent}, runs out and fades as
     * {@link #setWakeLook} says. Square tanks seen from above. In a mass ({@link #setMass}) it pushes the mass aside: a real furrow with a
     * ridge at each side, which flows back as firmly as the mass is made.
     */
    void leaveWake(float x, float z);

    /**
     * The same for something of its own size: {@code width} is how wide the trail starts, in the node's pixels, {@code strength} how deep it
     * is, 0 to 1.
     */
    void leaveWake(float x, float z, float width, float strength);

    /**
     * How long trails stay on the node's liquid, in seconds, and how clearly they stand out, 0 to 1 (by default 2.5 and 0.6): thin water forgets a
     * stir at once, a thick soup keeps it. Call it as the liquid changes.
     */
    void setWakeLook(float seconds, float contrast);

    /** How clear the trails of what floats on the node's liquid are, 0 to 1: pieces leave them by themselves as they move fast enough. 0 leaves none. */
    void setFloatingWake(float strength);

    /**
     * How hard the node's liquid seethes along the walls, 0 to 1, where a pot starts to boil: specks of foam come and go on the surface
     * next to them. Square tanks seen from above. {@code StationView.spawnAtLiquidEdge} adds the small bubbles.
     */
    void setEdgeBoil(float amount);

    /**
     * How uneven the node's liquid looks, 0 (one colour) to 1: lighter and darker patches on the surface, pixel by pixel, that go round
     * with {@link #setCurrent}. A soup with fat on it. Works on square tanks seen from above; it drifts there.
     */
    void setMottle(float amount);

    /**
     * Keeps the node's liquid at the level it shows for {@code seconds}, whatever the tank holds meanwhile, then lets it rise or
     * fall to the tank's amount over about {@code over} seconds (0 for the usual quick settle): a bucket brought over and tipped
     * before its water runs in, while the logic filled the tank at the click.
     */
    void holdLevel(float seconds, float over);

    /**
     * Foam on the node's liquid: {@code coverage} 0 (none) to 1 (a head over all of it), in {@code argb}. It clings to the walls
     * first and lies in uneven patches further in, goes round with {@link #setCurrent}, and grows or settles over a second: a
     * beer's head, scum on a stock. Works on square tanks seen from above.
     */
    void setFoam(float coverage, int argb);

    /**
     * Shows {@code liquid} in the node's tank at {@code fraction} of its box, 0 to 1, whatever the station's tank holds: a mug that
     * code fills at a tap, a glass carried away. The level eases there as a tank's does, and the liquid looks as registered for it.
     * The first call, or one with another liquid, shows it at that level at once, as a new vessel; {@code null} follows the station's
     * tank again. Nothing happens without a tank.
     */
    void showLiquid(net.minecraft.resources.ResourceLocation liquid, float fraction);

    /**
     * Sends ripples over the node's liquid from a point, in the node's pixels: something dropped in, a stirring rod.
     * {@code strength} is about the wave's height in pixels; nothing happens without a tank.
     */
    void ripple(float x, float z, float strength);

    /**
     * Floats {@code count} things on the node's liquid, taken in turns from {@code floaters}. They come and go one by one, so a soup can
     * fill up as it cooks and thin out as it is served; things no longer in the list leave. Nothing happens without a tank; an empty
     * list clears it. {@link #setCurrent} carries them round. In a mass ({@link #setMass}) they are held in it, partly sunk: they neither
     * bob nor turn, go round with the mass and stay where something pushes them.
     */
    void setFloating(java.util.List<Floater> floaters, int count);

    /**
     * What stands in the node's liquid: x, z and radius of each, one after the other, in the node's pixels. What floats is pushed aside and
     * goes round them, as round a spoon. Call it every frame while they move; nothing takes them away. Floaters push each other by themselves.
     */
    void setFloatingObstacles(float... xzRadius);

    /**
     * How far round its middle each floating thing keeps the others off, as a part of its size, 0.1 to 1: at the default 0.36 they lie
     * partly over each other as things crowded on a soup do; about 0.5 keeps them side by side, as the leaves of a salad. Held in a mass
     * they also give way to what stands in it over a moment instead of at once.
     */
    default void setFloatingClearance(float share) {
    }

    /** How fast the node's liquid turns, radians per second, the sign saying which way round: it carries what floats on it. */
    void setCurrent(float radiansPerSecond);

    /**
     * Shows what the node's tank holds as a thick mass instead of a runny liquid ({@code null}: as the scene file says, a runny liquid
     * unless its {@code tank} names a {@code mass}). The level is the liquid's; the mass has relief that {@link #leaveWake} furrows, its
     * own texture carried round by {@link #setCurrent}, light and gloss, and holds what floats ({@link #setFloating}) partly sunk instead
     * of afloat. Square and round tanks seen from above; a tipped vessel keeps it where it is, as a mass does.
     */
    default void setMass(com.pockyl.diegesis.api.scene.MassLook look) {
    }

    /**
     * How far the node's liquid has turned into its mass ({@link #setMass}), 0 (still the liquid) to 1 (all mass, the default): as it
     * thickens, lumps of the mass form in the liquid and grow together, the liquid takes the mass's colour and the relief grows in. It
     * drifts there over a few frames. Nothing changes without a mass.
     */
    default void setThickness(float amount) {
    }

    /**
     * Raises the node's mass into a mound at {@code x, z} (the node's pixels), {@code radius} pixels round, {@code height} pixels high at
     * its middle: a scoop of ice cream put on, a dollop of cream. A negative height takes a hollow out, as a spoon does. It flows as the
     * mass flows. Nothing happens without a mass.
     */
    default void mound(float x, float z, float radius, float height) {
    }

    /**
     * Draws a shape made by code at the node, in the node's pixels, with {@code texture} (a sprite of the block atlas); null takes
     * it away. It goes with the node's visual, if there is one. Call it again when the shape changes. A tint with an alpha below
     * 255 ({@link #setTint}) makes it see-through.
     */
    void setShape(MeshShape shape, net.minecraft.resources.ResourceLocation texture);

    /** Draws by code at the node every frame, with the scene: a vanilla model, text on a page; {@code null} takes it away. */
    void setPainter(NodePainter painter);

    /** {@link #setShape}; with {@code glowing} it is drawn at full brightness, for marks that must read in the dark as well. */
    void setShape(MeshShape shape, net.minecraft.resources.ResourceLocation texture, boolean glowing);

    /** Changes the light the node gives (0-15); see the scene's {@code light}. */
    void setLight(int level);

    /** Where the node's origin is in the world right now. */
    Vec3 worldPosition();

    /**
     * The node's matrix in scene space (pixels, before the facing turn) as drawn this frame: also while it is carried or
     * tipped. Points in the node's own pixels go through it to the scene, for {@code StationView.spawnParticles}.
     */
    Matrix4fc sceneMatrix();

    /** Where the node's origin is in scene space right now (pixels, before the facing turn). */
    default Vector3f scenePosition() {
        return sceneMatrix().transformPosition(new Vector3f());
    }

    /** Whether the cursor is over the node. */
    boolean isHovered();

    /** Whether the local player is carrying the node. */
    boolean isHeld();

    /**
     * Lets a tracked hand (VR) work the node from a distance by pointing at it, as a page on a wall is read, where other
     * nodes are worked by touch: a grip while pointing is a click on it, and {@link StationView#pointerOn} follows the
     * hand's line. Nothing changes for the mouse. Experimental, see {@link TrackedHand}.
     */
    default void setPointedAt(boolean value) {
    }
}
