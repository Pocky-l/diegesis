# Client

Client code is optional: a station works with only its scene. Add it for animations, sounds and effects that react to
the state and to what the player does. Call `DiegesisClient` from client setup only (NeoForge: in a
`@Mod(value = MOD_ID, dist = Dist.CLIENT)` class or in `FMLClientSetupEvent`; Fabric: `onInitializeClient`) - a dedicated
server has no client classes.

## Behaviours

```java
DiegesisClient.registerBehavior(MyStations.STILL.id(), StillBehavior::new);
```

One behaviour object is created per station shown on this client - in use by the local player, by someone nearby, or
idle with `idle_visible` - so it may keep per-station fields. Every method runs on the render thread and has an empty
default.

| Method | When |
|---|---|
| `onOpen(view)` / `onClose(view)` | The local player starts / stops working at the station. |
| `tick(view)` | Every client tick while the station is shown. |
| `frame(view, deltaSeconds)` | Every frame before the station is drawn: smooth animation. |
| `holdsBlock(view)` | Whether the scene still stands in for a hidden block after the last player left: a lid falling shut. The block stays hidden while it returns true; asked every frame. |
| `onStateChanged(view, changes)` | Slots, controls, tanks or outputs changed, by any player or by the logic. `changes.slots()`, `controls()`, `outputs()`, `tanks()` name what. |
| `onEvent(view, event)` | The local player did something (below). |
| `onItemClick(view, node, stack, button, shift)` | The local player clicked a node with `stack` on the cursor (or let it go there), before it goes anywhere: return true when you handled it, usually with `sendAction`, and no slot sees the click. A bowl dipped into a soup, a tool touched to a part; `shift` for the whole stack at once. |
| `onKey(view, keyCode, scanCode, modifiers)` | A key went down while the player works at the station, before the library's own keys (leaving, going over, slot and drop keys); repeats of a held key too. Return true to take it. Take only what the station needs at that moment, such as typing into a field it shows. |
| `onChar(view, character, modifiers)` | A character typed while the player works at the station. Return true to take it. |
| `onScroll(view, node, amount)` | The mouse wheel over the scene, `node` under the cursor (null over nothing), before the library turns a control or a placed object: return true when you handled it. Going up or down a tower, leafing through something; `amount` positive away from the player. |
| `onInventoryShiftClick(view, slot, stack)` | Shift + click on a stack of the inventory: return true when the station takes it itself (a stack laid on a board), false for the usual move into its slots. |
| `onInventoryClick(view, slot, stack, button, shift)` | Any left or right click on an inventory slot with nothing on the cursor, before the library picks the stack up or moves it: return true when the station takes it itself (a fossil put into a machine by a plain click), and the click does nothing else. By default a Shift click goes to `onInventoryShiftClick`, every other one to the library. Not offered: clicks with a stack on the cursor, the middle button, the keys over a slot. |
| `onEffect(view, effect, node, data)` | The logic played an effect (`StationContext.effect`), after the effect itself. |

### Behaviours added by other mods

`DiegesisClient.addBehavior(stationId, factory)` adds a behaviour to a station type that has its own already, yours or
another mod's; `addBehavior(factory)` adds one to every station. It is a whole `StationBehavior`, created per shown station
like the station's own, and runs after it in the order added. Hooks that take input (`onItemClick`, `onScroll`, `onKey`,
`onChar`, `onInventoryClick`, `onInventoryShiftClick`) reach it only when no behaviour before it took the input, so it can
add a gesture but never take one away; `holdsBlock` holds while any says so. One that throws is logged once and the others
still run.

```java
DiegesisClient.addBehavior(ResourceLocation.fromNamespaceAndPath("othermod", "anvil"), view -> new StationBehavior() {
    @Override
    public void onEvent(StationView view, SceneEvent event) {
        if (event instanceof SceneEvent.ButtonPressed) {
            view.spawnParticles(DiegesisParticles.SPARK, null, 6, 0);
        }
    }
});
```

For a client-only station the behaviour is the whole client logic. For a server station it is purely visual: real
changes go through the server with `view.sendAction(action, data)` (arrives in `StationLogic.onCustomAction`).

Because every player near a server station runs its behaviour on the same synced state, looks driven by
`onStateChanged` and `frame` (a lamp that lights with a lever) are seen by everyone around.

### StationView

`type()`, `level()`, `pos()`, `facing()`, `state()` (read only), `isFocused()`, `isInUse()` (anybody works there now),
`heldHand()` and `heldStack()` (at a held station, the hand and the stack it is, also another player's; empty at a block),
`isOnHand()` (its scene lies on that tracked hand, VR),
`entity()` (at an entity station, the entity as this client sees it; empty at a block or held station),
`useEntity(stack -> ...)` (at an entity station the local player works at, the game's own right click on the entity with the
first inventory stack the test takes in the hand for that click: shears for wool, a bucket for milk, food for love; the result
is the game's, on any server, also from a client-only station), `playEntityGesture(name)`, `stopEntityGesture()`,
`entityGesture()` (a gesture of the entity's own model, `scenes.md`, "entity", seen by the players around),
`playEntityStep(step)` (an `entity_sound`, `entity_event` or `entity_gesture` step made in code),
`isBlockHidden()` (a `hidesBlock()` station's block is left out of the world in this frame: show the scene's copy of the block
exactly then, and the two swap in one frame without a blink), `age()` (seconds shown),
`node(id)`, `toWorld(x, y, z)` (scene pixels to world), `sendAction(action, data)`, `isShiftDown()` (shift as the
station's clicks see it: read it for a `Click` that does more with shift, not `Screen.hasShiftDown()`),
`spawnParticles(style, node, count, color)`, `spawnParticles(style, at, velocity, spread, count, color)`,
`spawnInLiquid(style, node, count, color, velocity)` (anywhere inside a tank node's liquid, wherever the node is now -
also carried or tipped - rising to the surface: glints in a reacting brew; they dim with their depth, and a style with a `surface`
goes on there), `spawnOnLiquid(style, node, count, color, velocity)` (leaving the surface at random points: steam off a soup),
`spawnAtLiquidEdge(style, node, count, color, scale)` (small bubbles on the surface along the walls: use `BUBBLE_POP`),
`pourStream(key, from, to, color, flow, liquidNode)` (a stream of liquid from one point to another, in scene pixels, as a vessel poured
by hand runs: call it every frame while it runs, and it lets go of `from` and falls the rest of the way once the calls stop; it rings
`liquidNode`'s liquid where it lands, or only splashes for `null`: a bottle an animation tips over a pot),
`loopSound(name, sound, volume, pitch)` (a sound that goes on while it is wanted, gliding to the volume and pitch asked for and fading out at 0),
`cursorOn(height)` (where the cursor points on the level plane at that height, in scene pixels: a spoon following the hand),
`pointerOn(node, height)` (the cursor on the plane through a node, in its own pixels: what a painted page was clicked at),
`showOverlay(overlay)` (a `ScreenOverlay` the mod draws in GUI pixels over the scene: a book of recipes, a map; it has the mouse until Escape, a
click it refuses or `showOverlay(null)`; one whose `beside()` is true stays open as a panel at the screen's edge, takes the mouse only
where `contains(x, y)` says, and leaves clicks elsewhere and the keys to the station),
`playSound(sound, node, volume, pitch)`,
`setInventoryOpen(boolean)` and `isInventoryOpen()` (the `inventory_drawer` or a toggled laid-out inventory),
`setInventoryFilter(predicate)` (which stacks a `compact` drawer shows: the ones the station can use),
`setSurfaceTransform(surface, matrix)` (what stands on a surface of the `placing` moves with a part: a drawer sliding out, the
shelves of a door; write the surface where the part stands open) and `setPlacingVisible(boolean)` (the placed items are drawn or not:
off while they are shut away; set it every frame it should hold), `setPlacingReachable(boolean)` (the placed items can be
picked and the surfaces take items: off while they are seen but out of reach, behind the shut glass door of an oven; set it every
frame it should hold),
`setCarriedHidden(boolean)` (the library leaves out the stack on the cursor while it is over the scene, so the station draws it
as the tool it is: a knife that comes down when clicked; set it every frame it should hold),
`glance(id)`, `glanceBack()` and `currentGlance()` (the camera's `glances`: show the player something at a moment of your
choosing; a glance without an `edge` exists for this), `moveCamera(x, y, z)` and `cameraMove()` (the whole camera, its
shot, seat, inventory shot and glances, moved by that many scene pixels and gliding there: work at another height of a tower),
`mirrorCamera(x)` and `cameraMirror()` (the whole camera mirrored across the upright plane at scene x: a block that comes in two
hands, such as a cupboard whose door hangs on either side, is seen from the side the door leaves free; `NaN` turns it off)), `setLift(pixels)` and `lift()` (the whole scene, its look, camera and what the cursor finds, stood that many pixels
above its block, below when negative: a block another mod draws raised or sunk where it stands, since 1.0.0-beta.22), `playGesture(name)` and
`stopGesture()` (a gesture of the scene's `player` options on the local player's own model, seen by everyone around, for what
only the code knows: a hammer blow on the third click; a gesture that lasts runs until stopped, since 1.0.0-beta.23),
`holdNode(id)` and `releaseNode()` (a node put into the hand of the local player's model, by the scene's grip for it
(`player.grips`) or by its own place, for a tool the station's code moves: the hand goes with it until it is released, since
1.0.0-beta.23), `setReading(true | false)` (the local player reads: their model has its book out and looks into it, as it does
by itself while the cursor is on the scene's book, `player.book`; for a book or a panel that is no node of the scene, since
1.0.0-beta.23), `setHandItem(stack)` (what the local player's model holds in its fist as a tool while the cursor carries
nothing, for a tool taken for the player at a click: a knife offered from the inventory; an empty stack takes it out, `player.reach.tool`,
since 1.0.0-beta.23).

### NodeView

Offsets set by code are added on top of the node's place from the scene and of what the player does with it; they
belong to this client only.

| Method | Effect |
|---|---|
| `setVisible(boolean)` | Shows or hides the node and its children. |
| `moveTo(x, y, z, seconds)` | Moves it by that many pixels from its place, eased (0 seconds = at once). |
| `rotateTo(x, y, z, seconds)` | Extra Euler degrees (y, x, z), eased. |
| `scaleTo(factor, seconds)` | Extra scale, eased. |
| `spin(x, y, z)` | Keeps it turning about its own axes at that many degrees per second (a stirrer, a fan); `spin(0, 0, 0)` stops it where it is. |
| `shake(pixels, seconds)` | Shakes it by up to that many pixels, dying away (a bump, a burst, a tapped glass). |
| `setVisual(visual)` | Draws another visual (`Visual.ofItem(..)`, `Visual.ofModel(..)`); `null` goes back to the scene's. The hit box stays the scene's. |
| `setTooltip(component)` | The text next to the cursor over the node; `null` goes back to the scene's `tooltip`. |
| `setTint(argb)` | Colour multiplied into its visual; alpha fades it. |
| `setEmitting(boolean)`, `setEmitRate(perSecond)` | Its emitter. |
| `setAgitation(0..1)` | How restless its liquid surface is: 1 is a rolling boil. |
| `setLiquidColor(argb)` | Draws its liquid in another colour whatever it is made of (0: its own again); it drifts there. A soup that takes the colour of what is in it. |
| `ripple(x, z, strength)` | Sends ripples over its liquid from a point in the node's pixels: something dropped in, a stirring rod. `strength` is about the wave's height in pixels. |
| `setFloating(floaters, count)` | Floats `count` things on its liquid, in turns from a list of `Floater(sprite, color, size[, solid])`: slices of voxels built from the sprite's pixels (or, not solid, the flat sprite), riding the waves; a strong current turns them over now and then. They come up from below one by one, overshoot and ring the surface; things no longer in the list leave. Built-in tintable sprites: `Floater.COIN`, `CHUNK`, `NUGGET`, `SHRED`, `LEAF`, `DROP`. In a mass they are held in it instead: berries in a porridge, leaves in a salad. |
| `setFloatingObstacles(x, z, radius, ...)` | What stands in its liquid, in the node's pixels: what floats is pushed aside and goes round it, as round a spoon. Call it every frame while it moves. Floaters push each other by themselves. |
| `setFloatingClearance(share)` | How far round its middle each floating thing keeps the others off, as a part of its size, 0.1..1: 0.36 by default (crowded on a soup, partly over each other), about 0.5 side by side, as a salad's leaves. Held in a mass they give way to what stands in it over a moment, not at once. |
| `setOnTop(true)` | Draws its own visual and shape over everything while the local player works at the station, smooth as a `NodePainter` with `smooth()`: a badge beside an object that the block or a neighbour must not hide. A tank's liquid comes along inside its walls: a mug held low before a keg's tap, not cut by the floor. Others see it drawn with the scene. |
| `setOutlineSeenOnly(true)` | The hover outline goes round only what the player sees of the node: one basket of a stack outlines as its own band, not as its whole shape through the baskets over it. Off by default (the whole silhouette, as a glowing entity's); under a shader pack the whole silhouette stays. |
| `setPainter(painter)` | Draws by code at the node every frame, with the scene (`NodePainter.paint(poseStack, buffers, light)`, in the node's pixels): a vanilla model, text and items on a page. `DiegesisClient.tinted(buffers, argb)` tints or fades what is drawn through it, block items too. |
| `leaveWake(x, z[, width, strength])` | Leaves a trail on its liquid: call it as something moves through. A furrow in the liquid's own colour, lit on one side, that stays in the liquid, goes round with `setCurrent`, runs out and fades. `width` in the node's pixels, `strength` 0 to 1. Square tanks seen from above. In a mass (`setMass`) it pushes the mass aside: a real furrow with a ridge at each side and a heap where the stroke stops, which flows back as firmly as the mass is made. |
| `setWakeLook(seconds, contrast)` | How long trails stay on its liquid and how clearly they stand out, 0 to 1 (default 2.5 and 0.6): thin water forgets a stir at once, a thick soup keeps it. |
| `setFloatingWake(0..1)` | How clear the trails of what floats on its liquid are (default 0.7): pieces leave them as they move, the faster the clearer, and none on calm water. 0 leaves none. |
| `setEdgeBoil(0..1)` | How hard its liquid seethes along the walls, where a pot starts to boil: specks of foam come and go there. Square tanks seen from above. |
| `showLiquid(id, 0..1)` | Shows that liquid in its tank at that fraction of the box, whatever the station's tank holds: a mug filled at a tap by code. The level eases there; `null` follows the tank again. |
| `setFoam(0..1, argb)` | Foam on its liquid: clings to the walls first, lies in patches further in, grows and settles over a second. A beer's head. Square tanks seen from above. |
| `holdLevel(seconds, over)` | Its liquid keeps the level it shows for `seconds`, then goes to the tank's amount over about `over` seconds: a stream poured by hand that has yet to land. |
| `setMottle(0..1)` | How uneven its liquid looks: lighter and darker patches on the surface, pixel by pixel, that go round with `setCurrent`. Square tanks seen from above. |
| `setCurrent(radiansPerSecond)` | How fast its liquid turns, the sign saying which way round: it carries what floats on it, and a mass's relief and texture. |
| `setMass(MassLook)` | Shows what its tank holds as a thick mass instead of a runny liquid: a batter, a porridge, a dough, whipped butter, ice cream (`null`: as the scene's `tank.mass` says, a liquid without one). One lit mesh with relief that `leaveWake` furrows, the look's texture at the scene's texel density turning with `setCurrent`, grain, sheen on ridges turned to the light by its `gloss`, a rise and a darker edge where it meets the walls. What floats (`setFloating`) is held in it partly sunk: it neither bobs nor turns over, goes round with the mass and stays where it is pushed. Ripples die as it thickens; it does not slosh. `MassLook.of(texture).firm(0..1).glossy(0..1).grainy(0..1).tinted(rgb).tiled(pixels)`, fields as in [`tank.mass`](scenes.md#tankmass). Square and round tanks seen from above. |
| `setThickness(0..1)` | How far its liquid has turned into its mass (default 1): lumps of the mass form in the liquid and grow together, the liquid takes the mass's colour, the relief grows in. A milk whisked into porridge, water and flour into dough. It drifts there over a few frames; nothing changes without a mass. |
| `mound(x, z, radius, height)` | Raises its mass into a mound at that point, `radius` and `height` in the node's pixels: a scoop of ice cream, a dollop of cream. A negative height takes a hollow out, as a spoon does. It flows as the mass flows. |
| `setLight(0..15)` | Its light. |
| `extra()` | The node's `extra` JSON from the scene. |
| `sceneMatrix()`, `scenePosition()` | Where it is drawn this frame in scene pixels (before the facing turn), also while carried: points of the node go through the matrix for `spawnParticles`. |
| `worldPosition()`, `visual()`, `isHovered()`, `isHeld()`, `isVisible()` | Queries. |

### Scene events

`SceneEvent` is a sealed interface that gains events in new versions; test it with `instanceof` patterns, or give a
`switch` over it a `default` branch:

| Event | When |
|---|---|
| `Hover(node)` | The cursor moved onto a node, or off every node (`node == null`). |
| `Click(node, button)` | A node without a role but with a collider was clicked. |
| `Grab(node)` | A grabbable was picked up. |
| `Release(node, target)` | It was let go; `target` is the node under it (or null). |
| `Contact(node, other, touching, speed)` | A carried node's contact box started or stopped touching another node's collider; `speed` in pixels per second. Trigger nodes (`"trigger": true`) are zones for exactly this. |
| `Pour(node, target, pouring)` | The vessel the local player holds started or stopped pouring into `target`. |
| `InventoryDrawer(open)` | The inventory drawer slid out or back. |
| `Glance(glance, looking)` | The camera set off for a glance, or back from it. |
| `ControlMoved(control, value)` | The local player moved a control. |
| `ButtonPressed(control)` | The local player pressed a button. |
| `Impact(slot, other, speed, mass, point)` | With `placing.physics`: a placed thing knocked into another (`other` its slot) or into a wall or the floor (`other` null), at least `feedback.impact_min_speed` fast. At most every 0.1 second per thing, never while things rest; a put-down landing is a `Landed` instead. |
| `Landed(slot, on, speed, mass, flat)` | With physics: a thing put down touched what it lands on (`on` its slot, null for a surface), once, also with the landing sound off. |
| `FellOff(slot)` | With physics: a placed thing fell off its surfaces; it goes back to the inventory next. |
| `StreamLanded(source, target, point, color)` | A stream of liquid reached where it lands, once per stream: the player's pour (`source` the vessel) or `pourStream` (`source` null); `target` the node it fills. |
| `Submerge(node, tank, under, depth)` | A carried node went under the liquid of `tank`'s node, or came out (also when let go). `depth` in pixels below the surface. |
| `ItemContact(stack, other, touching, speed)` | The stack in the hand started or stopped touching a node that is a `trigger` or has marks: judged as the player sees it, the stack over the node on the screen and not far in front of or behind it. |
| `Shake(node, length, speed)` | A carried node was swung one way and turned back: one stroke of a shake (a sieve, a shaker). Once per swing of at least 2 pixels within 0.6 seconds; `length` in pixels, `speed` in pixels per second. |
| `Exposed(node, mark, source, exposed)` | A carried node (`node`), or the stack in the hand (`node` null), started touching a node with `mark`, or left the last one (also when let go). Marks are labels; the logic decides what they do. |

The scene, physics and liquid events are seen by the local player's client only: the server has no scene and no physics,
so it cannot check them. Show them to others with `shareEffect`, and let real changes go through `sendAction`, where the
logic checks what it can (the item is in the player's hand, the burner is on).

```java
@Override
public void onEvent(StationView view, SceneEvent event) {
    if (event instanceof SceneEvent.Contact contact && contact.touching() && "burner_mouth".equals(contact.other())
            && "torch".equals(contact.node())) {
        view.sendAction("ignite", new CompoundTag());   // the server decides whether it lights
    }
}
```

## Shapes made by code

`NodeView.setShape(shape, texture)` draws polygons made by code at a node, and `DiegesisClient.registerItemShape(item, stack -> shape,
texture)` makes them the look of an item, from its data: in inventories, hands, frames and on shelves. Build a `MeshShape` with
`MeshShape.builder().corner(x, y, z, u, v, nx, ny, nz)`, four corners per face, counter-clockwise from outside, in pixels; the
texture is a sprite of the block atlas, and colour can be nothing but texture coordinates on a sheet. Build a new one when the
shape changes: every frame of a stroke is fine. The item still needs a model file, for its display transforms.

## Strokes

A role-less node with `"strokes": true` reports `SceneEvent.Stroke(node, phase, button, point)` while a button is held on it:
`START`, then `MOVE` every frame, also when the mouse rests, then `END`; with no button down, `HOVER` every frame while the cursor
is over the node, to show what a press would do. `point` is the cursor on the upright plane through the
node's origin that faces the camera, in scene pixels, also beside the node and in the air. It is what shaping, painting or wiping
needs: disable the node (`setEnabled(false)`) while there is nothing to work on, and send the result with `sendAction` a few
times a second, not every frame.

A long stroke need not keep the button down. Calling `view.holdStroke()` while the behaviour hears an `END` (after a short
click, say) starts the stroke again with `START`; it goes on until the next click, which ends it with `END` and does nothing
else: a spoon taken by a click stirs while the mouse moves and is put down by the next click.

### Displays under a finger (VR)

A node with `"touch_screen": true` is a display: tracked hands work it with the fingertip instead of a grip, or from
further off (up to 6 blocks) by a grip of a hand that points at it, with nothing in between: a thin beam goes from the hand to that
place. Used from afar, a client-only station with a display opens there too. The behaviour does what it does for the mouse:

- `pointerOn(node, height)` is the point under the finger, and empty while no finger is at the display or points at it;
  `isPointerHeld()` is true while the finger is down; `pointerHand(node)` is the hand it belongs to. With both hands at it that is
  the one that is down, then the one that pressed last;
- with `strokes` the finger gives `HOVER`, `START`, `MOVE` every frame and `END`; `point` lies on the display. The point stays
  where the finger went down until it moves more than about two centimetres, so a small button is hit by a shaking hand. Without
  `strokes` a tap is a `Click`;
- the finger may go through the display: it stays down and is drawn on the glass.

```java
@Override
public float touchScroll(StationView view, String node) {
    // A drag that starts over the list scrolls it, one row of 10 pixels for each step of onScroll; elsewhere it drags.
    return view.pointerOn(node, 0.0F).filter(this::isOverList).isPresent() ? 10.0F : 0.0F;
}
```

Where a drag scrolls, `START` and `END` come together once the finger comes up without one. Put the top of the node's `collider`
at the picture: the finger is down when it passes that. `view.leave()` leaves the station from its own code, whichever way it is
worked. `DiegesisClient.textInput(true)` brings up the headset's keyboard; its letters come to `onChar` and `onKey` until
`textInput(false)` or `onTypingEnd`.

## Moving things by code

`NodeView.moveTo` goes in a straight line; `hopTo(x, y, z, height, seconds)` over an arc, like a piece picked up and set
down, and `isMoving()` says whether it arrived. `toScene(x, y, z)` gives where a point of the node, in its own pixels, is in
the scene's pixels now (after its turns and its parents'), for what hangs from a node the player turns (`camera.orbit`). `setEnabled(false)` keeps a node visible but lets the cursor pass through
it: pieces while it is the other player's turn. `setOutlined(true)` draws the hover outline by code: the piece picked.

Nodes with a `collider` and no role report clicks as `SceneEvent.Click`: choosing things by clicks needs no grabbable. For
choosing a place, a preview (a see-through copy shown on `SceneEvent.Hover`) reads better than an object dragged after the
cursor, and the place clicked is exactly the one under the cursor.

Behaviours exist for every station shown, also for people walking by. Put the scene in order from the state in
`onSceneReady` (the first time and after F3+T) and `onStateChanged`, not in `onOpen`.

`StationView.showCaption(text, seconds)` shows a short line at the edge of the screen while the local player works at the
station: whose turn it is, what just happened. 0 seconds keeps it until it is replaced; the scene's `captions` set its look.

## Effects

An effect is something the logic plays for everyone who sees the station (`station.effect(id, node, data)`). Register
what it does on the client:

```java
DiegesisClient.registerEffect(ResourceLocation.fromNamespaceAndPath("mymod", "pop"), (view, node, data) -> {
    view.spawnParticles(DiegesisParticles.SPARK, node, data.getInt("count"), 0);
    view.playSound(SoundEvents.FIRECHARGE_USE, node, 0.3F, 1.5F);
});
```

The built-in particle styles are effects already: `station.effect(DiegesisParticles.STEAM, "flask")`.

An effect can also be a file, `assets/<namespace>/diegesis/effects/<path>.json`, made of the steps of
[scenes](scenes.md#effect-steps): particles, a sound, a flash of light, a shake, a while of a node's emitter, ripples. F3+T
reloads it, and a file wins over an effect registered in code under the same id, so a resource pack can restyle it.

```json
{"steps": [
  {"type": "particles", "style": "diegesis:dust", "count": 6, "spread": 1.0},
  {"type": "sound", "id": "minecraft:block.stone.hit", "volume": 0.3, "pitch": 1.2}]}
```

Data an effect gets from a reaction, and may get from the logic: `other` (the event's other node), `x`, `y`, `z` (its point in
scene pixels), `speed`, and `count`, `color`, `core_color` for particle styles played as effects.

`view.shareEffect(id, node, data)` plays an effect here at once and has the server show it to everyone near: for what only
this client knows, such as a knock in the scene's physics. Only the look; at most 10 a second reach the others, with up to
256 bytes of data. The others' behaviours hear it in `onEffect`, and server listeners in `StationListener.onEffect`.

## Particles

Scene particles are drawn inside the interface, in scene space: they turn with the station, stay put relative to the
block and are drawn over its see-through parts, sorted, writing no depth. Built-in styles (`DiegesisParticles`): `SPARK`, `BUBBLE`,
`BUBBLE_POP`, `DROPLET`, `SPLASH`, `STEAM`, `SMOKE`, `GLINT`, `DUST`, `FLAME`. `BUBBLE` is white, so a tint shows as it is: rising in a
liquid it dims with its depth, and on the surface it turns into `BUBBLE_POP`, which swells, pops and sends a small ring over the
liquid. `STEAM` is white too and fades in; `SMOKE` is the grey one. A style of your own uses any sprites of the particle atlas
(textures in `assets/<namespace>/textures/particle/` are `<namespace>:<name>`), with `fadeIn(part)` to appear softly and
`surface(styleId)` for what it becomes where it reaches a liquid's surface:

```java
DiegesisClient.registerParticle(ResourceLocation.fromNamespaceAndPath("mymod", "ember"),
        ParticleStyle.builder(ResourceLocation.withDefaultNamespace("flame"))
                .color(0xFFFF9040).size(0.2F, 0.4F).life(0.4F, 0.9F)
                .gravity(-8.0F).drag(0.9F).emissive().wobble(0.2F).build());
```

Builder: `color`, `size(min, max)` (pixels), `life(min, max)` (seconds), `gravity` (pixels/s^2; negative rises),
`drag` (0..1, the part of the speed lost per second), `emissive()`, `stretch()` (along the motion: sparks, drops),
`grow(factor)` (how many times larger by the end), `pop()` (vanishes at the end instead of fading), `wobble(pixels)`
(sideways wandering). Several sprites play as an animation over the particle's life.

`core(sprites)` adds a second layer with a colour of its own, `coreColor(argb)` (white without it): a white heart with blue edges
is one sprite of the edges and one of the inside, on the same canvas. The core has as many sprites as the style and is drawn over
them frame by frame, at the same size and place. A colour given to a spawn tints the style's sprites and leaves the core as it is;
each spawn method also takes a core colour right after the colour (`spawnParticles(style, node, count, color, coreColor)`, 0 is the
style's own), and an emitter, an effect step and effect data have `core_color`.

A style can be a file too, `assets/<namespace>/diegesis/particles/<path>.json`, with the builder's fields: `sprites` (a list,
or `{"base": "minecraft:spark", "count": 8}` for `spark_0` .. `spark_7`), `color`, `size`, `life`, `gravity`, `drag`,
`emissive`, `stretch`, `grow`, `fade` (`false` pops), `wobble`, `fade_in`, `surface`, `core` (written as `sprites`), `core_color`. A file wins over a style registered in
code under the same id, and every style is an effect id as well.

```json
{"sprites": ["minecraft:flame"], "color": "#FFFF9040", "size": [0.2, 0.4], "life": [0.4, 0.9],
 "gravity": -8.0, "drag": 0.9, "emissive": true, "wobble": 0.2}
```

## Liquids

Water and lava have looks; describe any other liquid id your tanks hold:

```java
DiegesisClient.registerLiquid(ResourceLocation.fromNamespaceAndPath("mymod", "ember_tincture"), LiquidLook.of(0xD0FF6020).glowing());
```

`LiquidLook(color, sprite, emissive)`: the ARGB colour (alpha = how thick the liquid is: `0xFF` hides what lies behind
it, `0xD0` reads as a solid colour with the bottom still showing, `0x60` stays clear; it deepens with the depth below the
surface), a block-atlas sprite drawn on the liquid (`LiquidLook.LIQUID_SPRITE`, the default of `LiquidLook.of`, shows the
colour as it is; `LiquidLook.WATER_SPRITE` is vanilla's, grey and see-through by itself, so it comes out dimmer and
thinner), glowing. `.thick(0..1)` sets how thick it moves: waves run slower, die sooner and catch less light, and the surface rocks
less (a soup 0.6). A mixture blends its parts by amount and drifts to a new colour;
`DiegesisClient.liquidColor(contents)` gives that colour for particles of the same tint.

## Sounds

`DiegesisSounds` holds quiet station sounds for client code: `PICK_UP`, `PUT_DOWN`, `GRAB`, `SET_DOWN`, `TOGGLE`,
`BUTTON`, `DETENT`, `POUR`, `SLOSH`, `BUBBLE`, `SPARK`, `STEAM` (`view.playSound(DiegesisSounds.POUR, "flask", 0.5F,
1.0F)`). The library plays the item, grab and control sounds by itself unless the scene sets
`"interface": {"sounds": false}`. A scene swaps, changes or silences each of them for its station, a node for itself
(`feedback.sounds`, see [scenes](scenes.md#feedback)), and a resource pack can replace any of them everywhere
(`assets/diegesis/sounds.json`).

## Recipe book

A ready book of recipes for any station (`com.pockyl.diegesis.api.client.book`): a green cloth book hanging in the air beside
the station. The left page lists what can be made, what the player can make now first, with tabs, a search and the switch
"only what can be made now"; the right page shows the recipe under the cursor or the one picked, and a click on a thing that
goes in shows that thing's own recipe. It arrives shut with the camera and opens once the camera is in, the ribbon shuts it,
the wheel and Page Up/Down turn its pages, and the player can move it, size it by its top right corner and put it back with a
right click. Open or shut, the tab, the size and place and the recipes made lately are kept on the client. Item icons on its
pages are lit as in the inventory.

You write only the data, a `BookSource`:

```java
DiegesisClient.addBook(MyMod.id("press"), view -> new BookSource() {
    @Override
    public List<BookPage> pages(StationView view) {
        return pressRecipes(); // BookPage(key, result, ingredients[, foot, note, kind, group])
    }

    @Override
    public void picked(StationView view, BookPage page, boolean shift) {
        // lay the recipe into the station; nothing by default (a book that only shows)
    }
});
```

and give the scene a hidden node with a collider where the open book hangs:

```json
{"id": "book_open", "pos": [22.5, 22, 5], "rotation": [-56, 0, 0], "scale": 0.85, "hidden": true,
 "collider": {"from": [-5.3, -0.4, -3.9], "to": [5.3, 1.4, 3.9]},
 "extra": {"rest": {"offset": [-8.1, -5.9, 3], "turn": [54, 21, 17], "scale": 0.4}}}
```

`extra.rest` (optional) lays the book shut on the station when it is put away: `offset` pixels from where it hangs, `turn`
degrees, `scale`. Without it the shut book hangs in the air.

| `BookSource` method | Default | |
|---|---|---|
| `pages(view)` | | Every page; return the same list while nothing changed. |
| `inStation(view)` | none | Stacks in the station, counted as the player's (besides the inventory and the cursor). |
| `picked(view, page, shift)` | nothing | A click on a result: lay the recipe (`shift`: as many as fit). |
| `current(view)` | null | The key of the page the station makes now: the book opens there. |
| `tabs(view)` | none | `BookTab.all(icon, name)`, `new BookTab(kind, icon, name)`, `BookTab.recent(icon, name)`; names show in tooltips, empty tabs are hidden. |
| `memory()` | `""` | The name the book's memory is kept under (one per kind of book). |
| `hasFilter()`, `filterIcon()`, `filtering()`, `setFiltering(on)` | off | The switch "only what can be made now", kept in the book's memory unless you keep it yourself. |
| `openByDefault()` | false | Open until the player shuts it. |
| `shown()` | true | False hides the book (a config option). |
| `isNew(page)`, `seen(page)` | false | New recipes go first with a red mark, their tab nods. |
| `sorted()` | true | False keeps your order within the bands (new, ready, the rest). |
| `hovered(view, page)` | nothing | The page under the cursor, every frame. |
| `followsCurrent()` | false | The right page follows `current` when the pick is no longer listed. |
| `drawer(page)` | null | A `BookPageDrawer` that draws the right page of `page` itself (a journal, a bestiary) on a `PageCanvas`: icons lit as in the GUI, black shapes, text (wrapped, centred), rectangles on layers, hit areas with tooltips (lines or an item's own), pictures from a texture (`image`) and links that turn the book to another page (`link`). Null keeps the recipe layout. |
| `known(page)` | true | False lists the page's result as a black shape, its name in faint ink: a fish not caught yet. |
| `marksReady()` | true | False lists every page alike, with no green wash or faded icons: a book whose pages are not made. |
| `listedAsLines()` | false | The list as a table of contents: each page's icon, its name (the result's name) and its `note` at the right, eight lines a page. |
| `spreads()` | false | Each page is a spread: both pages are its own, drawn by `leftDrawer(page)` and `drawer(page)`, and the book is read by turning (arrows in the bottom corners, the wheel, Page Up/Down, links on the pages) instead of from a list. Pages come in the order `pages` gives (keep `sorted()` false); leave the bottom corners clear for the arrows. |
| `leftDrawer(page)` | null | In a book of spreads, the `BookPageDrawer` of the left page (its fold at the right, `canvas.leftPage()` true). |
| `paper(page, left)` | null | In a book of spreads, a `PagePaper(texture, mirrored)` for that page: any texture, stretched over the whole page in place of the book's paper and the shade of its fold. `mirrored` turns a sheet made for a right page into a left one. Since 1.0.0-beta.32. |
| `besideDrawer()`, `besideReach()` | null, 0 | In a book of spreads, a `BookPageDrawer` for what sticks out past the outer edge of the right page (bookmarks): it draws on that page's canvas from `canvas.width()` on, never on a sheet going over on layers 0 to 15 (a page has 0 to 3), and its links and tooltips answer the cursor as far out as `besideReach()` page units. The node's collider must reach as far. Since 1.0.0-beta.32. |

`BookStyle.DEFAULT` with its `with...` methods changes the look and what the book offers: `withNode(id)`, `withTextures(cover,
paper)` (64 x 32 and 128 x 128, laid out as `diegesis:textures/entity/book.png` and `book_paper.png`), `withVolume(supplier)`,
`withSearch(false)`, `withMovable(false)`, `withLeastLight(0..15)` (default 12: never darker than a torch-lit room), `withKeepPointed(true)` (the right page keeps the
recipe pointed at last after the cursor leaves the list, as before 1.0.0-beta.28; by default it goes back to the one picked
by a click, so the recipes crossed on the way over to read it do not take its place), `withSway(0.1F, true)` (since 1.0.0-beta.32: how
much of the usual floating the hanging book has, and whether it stops while the cursor is on a link or an arrow; the usual is 0.28 of a
scene pixel up and down, a lot for a book close to the camera), `withPages(PageStyle)`. Pass it as the third argument of `addBook`.

`PageStyle.DEFAULT` (since 1.0.0-beta.32) has `withSize(1.1F)` (larger pages on the same covers, up to 1.15; still 72 x 96 units),
`withInk(argb)`, `withRibbon(false)` (the player then shuts the book by leaving the station) and `withArrows(false)` (the corner
arrows of a spread show only under the cursor), `withArrowSize(0.55F)` (smaller arrows) and `withCurls(true)` (a page bends as it turns).

A book can have a body of its own in place of the cloth one: `withBody(new BookBody(models, hinge, pageWidth, pageHeight, pages, rim))`,
five block models `<models>_spine`, `_front_cover`, `_back_cover`, `_front_pages`, `_back_pages` cut from the book's item model and left
where they are in it (the Javadoc of `BookBody` says how it must stand). Call `body.register()` once at client start. In a station opened
from a held item `withFromHand(true)` lets it fly out of the hand and back. A click on a link whose key is no page of the book goes
to `BookSource.linked(view, key)`: a choice on a page. All since 1.0.0-beta.32.

Pixel art is drawn crisp. A painted picture or paper is given as `SmoothTexture.of(id)` wherever a texture's id is asked for: linear
filtering with smaller copies, under any shader pack. Its first call reads the file, so call `SmoothTexture.prepare(id)` a moment
earlier, for the pages next to the one on show, and keep the id it returns. Since 1.0.0-beta.32.

A behaviour that wants the book itself makes `new Book(source, style)` and adds `book.behavior()` with `addBehavior`, or calls
`setPainter(book)`, `opened`, `shut`, `frame`, `click`, `scroll`, `key` and `typed` from its own hooks. `Book.hoveredStack()`
gives recipe viewers the item under the cursor in the open book, `Book.typing()` tells when the player types into its search.
The book takes the wheel and keys after the station's own behaviour, so a station's own gestures always win.

## Hand motions

A motion of the player's hand at a block without a station: `com.pockyl.diegesis.api.client.motion` (experimental). Client
side only, nothing is sent; other players' motions are started from what their action changes.

```java
WorldHooks.holdSounds(SoundEvents.CHISELED_BOOKSHELF_INSERT);
WorldHooks.onBlockUse(Blocks.CHISELED_BOOKSHELF, (player, hand, hit, state) ->
        HandMotion.of(ResourceLocation.fromNamespaceAndPath("mymod", "shelf_put"), player)
                .target(point, face)                       // the point of the world the hand goes to, and the face it is on
                .hand(hand)
                .camera(1.0F)                              // how much the camera gives; 0 keeps it still
                .thing((pose, buffers, view) -> ...)       // what the hand carries, in pixels: x right, y up, z out of the face
                .look(hit.getBlockPos(), s -> before, "touch")  // how the block is drawn until that mark
                .sounds("touch", SoundEvents.CHISELED_BOOKSHELF_INSERT)  // held back until it
                .on("touch", () -> ...)
                .play());
```

| Option | |
|---|---|
| `look(pos, as, until)` | How a block is drawn until a mark; call it again for another block (a door's other half). Its particles wait too. |
| `sounds(until, events...)` | The game's sounds held until a mark; without events, the block's first sound, its sparkles and its music, and what a block with a `look` does by itself (a bell's swing). |
| `look(pos, over, as, until)` | The same for a block that becomes another one first (a cauldron filled): drawn over the states `over` takes. |
| `moves(share -> point)` | The target moves with the track `target.move` (a door's leaf), and the hand with it. |
| `drops(until)` | Items the block throws out are seen from a mark on, and fly out of the target then. |
| `camera(0..1)`, `speed(1.0)` | How much the camera moves; how fast the clip goes. |
| `ownHand(false)`, `body(false)` | Without the player's own arm; without the player's model. |
| `givesWay(true)` | The model leaves it be while a playerAnimator animation plays on it. |
| `stays(more, after)` | At its end the motion stays as its clip ends while `more` is true (a chest that is open), then runs `after`, which may start the next motion from there. |
| `yaw(degrees)` | How a target on a top or underside is turned; as the player looks by default. |

`WorldHooks` tells what happens in the world:

| Call | |
|---|---|
| `onBlockUse(block or predicate, listener)` | The local player used a block; not when another mod took the click. |
| `onBlockChange(block or predicate, listener)` | A block changed, whoever did it. |
| `onPlayerChange(predicate, listener)` | A block changed by a player: the local one, or one who swings an arm at it. The way to start most motions. |
| `onBlockEvent(predicate, listener)` | A block is about to do something by itself (a chest's lid): a motion started there can hold it back. |
| `byPlayer(level, pos, listener)` | Whose hand did what happens at that place now, found as `onPlayerChange` finds it. |
| `usedLately(pos)` | The hand the local player used that block with a moment ago, or null. |
| `holdSounds(when, events...)` | Sounds held only while `when` is true; without it, always. |

A change the client knows at once (a door, berries) starts a motion in `onPlayerChange`; what only the server answers (a lever,
a composter) is better started by `onBlockUse`.

`BedMotion.register((player, state) -> ...)` has players lie down and get up by movement: the model sits down on the bed and leans
back, the player's own view goes down to the pillow and up again. Null for a bed leaves it as the game has it.

A motion does not play at a station or in VR; a new one of the same hand takes over from the last, and attacking or using an
item ends it at once. Other mods keep their say: where one draws the first person itself (a body seen from within), the motion
shows on that body and the world does not wait for it; Punchy! leaves the hand to the motion while it lasts (see below).

The clip is `assets/<namespace>/diegesis/motions/<path>.json`, reloaded with F3 + T: `seconds`, `marks` (name to time) and
`tracks`, each a list of `[time, value]` or `[time, value, ease]` with the ease into that key: none for a soft curve through
them all, or `smooth`, `in`, `out`, `linear`, `back`, `hold`.

| Track | |
|---|---|
| `hand.reach`, `hand.raise` | 0 at rest to 1 at the target; 0 under the picture to 1 in it. |
| `hand.x`, `.y`, `.z`, `hand.roll` | The fist moved aside (blocks), rolled (degrees). |
| `hand.elbow` | How far out to the side the arm comes from, blocks. |
| `target.move` | How far what the hand is on has moved, 0 to 1 (`moves`). |
| `hand.stow` | What the hand held put away first, 0 to 1: the arm comes after it. |
| `hand.hold` | How far the fist follows the thing wherever it goes, 0 to 1. |
| `thing.shown`, `thing.size` | Seen from 0.5; its size. |
| `thing.reach`, `thing.out` | 0 in the fist to 1 on the target; how far out of the face there, pixels. |
| `thing.pitch`, `.yaw`, `.roll` | Its turn, degrees. |
| `grip.x`, `.y`, `.z` | Where off the fist it is held, blocks. |
| `camera.pitch`, `.yaw`, `.roll`, `.forward`, `.up`, `.look` | The camera: degrees, blocks, the share of the way it turns to the target. |
| `body.reach`, `body.weight` | The model's arm to the target; its torso with it. |
| `body.lean`, `.twist`, `.head`, `.up`, `.step` | The torso leant and turned, the head over (degrees), the body up (pixels), a step up to a target out of reach. |
| `body.aim` | What the model's hand aims at, pixels up from the target. |
| `body.other` | The other arm back, degrees. |
| `body.held` | How much of what the model's hand holds is seen, 1 to 0. |

The model follows its tracks through soft springs, so others see no jerk even when motions follow one another.

### Hands another mod draws

Punchy! draws the player's own hands all the time. A mod that draws a hand itself without a `HandMotion` takes it from there
while it does, by `FirstPersonHands` (experimental), so there are never two hands on the screen. Without such a mod installed every
hand is free, and the calls change nothing.

```java
// Once, as the client starts. Asked every frame: read a field or two.
FirstPersonHands.take("mymod/petting", hand -> hand == InteractionHand.MAIN_HAND && Petting.isOn());

// Where the hand is drawn, and wherever its pass is changed for it (depth, the hidden HUD):
if (Petting.isOn() && FirstPersonHands.mayDraw(InteractionHand.MAIN_HAND)) { ... }
```

| Call | |
|---|---|
| `take(id, drawing)` | Takes a hand for as long as `drawing` is true for it. A `HandMotion` that does not give way does this by itself. |
| `mayDraw(hand)` | Whether the hand is yours in this frame. It may take a moment; it stays false when the player told the other mod to keep its hands. Then draw nothing of your own. |
| `canTake(hand)` | False when the hand cannot be had, as far as is known: for what needs its hands and has another way to show itself. |
| `drawnElsewhere(hand)` | Whether another mod draws the hand when nobody takes it: what gives way asks this once, as it begins. |

`OtherAnimationMods.animates(player)` tells the same of a player's model: whether another mod plays an emote, a swing or a model of
its own on it, so that a pose of yours can stay away. For a player posed for a screen of yours ask `animatesInScreen(player)`.

## Tracked hands in the world

The player's hands in VR (Vivecraft 1.3.0 and later) away from any station: `com.pockyl.diegesis.api.client.WorldHands`
(experimental, client side only). A device held and worked, a pet stroked, a rod with a reel to turn. Without VR everything here
is empty and nothing is asked. At a station a behaviour gets the hands as `view.trackedHand(hand)`, in the station's pixels.

| Call | |
|---|---|
| `isVr()`, `isTracking()` | In VR at all, seated too; with tracked hands. |
| `hand(hand)` | A `WorldHand` for work: palm, turn, velocity (blocks a tick), whether its grip is shut. Empty while a screen is open. A hand at rest points along -Z, its back up. |
| `drawnHand(hand)` | The same where the hand is drawn, also under a screen. |
| `head()` | The headset: place, forward, up. |
| `scale()` | The VR mod's world scale: draw what is at a hand this much bigger. |
| `isFirstEye()` | The level is drawn once per eye: step what moves by the frame only when this is true. |
| `feel(hand, HandFeel, share)` | One of the named buzzes in the hand. |
| `placeHand(hand, at)` | The drawn hand sits at a point of the world this frame, on the knob it turns. `hand(..)` stays the real one. Say it every frame; once you stop, it eases back. |
| `typeInto(TypeSink)` | What the player types goes to the sink with no screen open, and the headset's keyboard comes up; `null` ends it. At a station use `DiegesisClient.textInput`. |
| `button(hand)` | What shut the grip: `TRIGGER`, `GRIP` or `UNKNOWN`, for a use that presses with one and takes hold with the other. Always have an answer for `UNKNOWN`. |
| `isTriggerDown(hand)` | Whether the finger is on the trigger in this very frame, the grip squeezed or not (main hand: the button bound to attack). For a throw: `release` comes some ticks later. |
| `station()`, `openStation(pos)` | The station the hands work at; opens the one of a block as a use would. |
| `register(id, HandUse)`, `registerLook(id, HandLook)`, `registerThing(id, AirThing)` | While the client starts. The first one registered is asked first. |

A `HandUse` takes a hand's grip (trigger or grip button). A thing of a station goes first, then the uses, then the game:

```java
WorldHands.register(ResourceLocation.fromNamespaceAndPath("mymod", "reel"), new HandUse() {
    @Override public boolean wants(WorldHand hand) { return isAtKnob(hand); }   // a grip now would be mine
    @Override public void press(WorldHand hand) { }                              // it shut
    @Override public void hold(WorldHand hand) { turn(hand.position()); }        // every tick while shut
    @Override public void release(InteractionHand hand) { }                      // opened, lost, or a screen came up
    @Override public boolean takesHand(InteractionHand hand) { return holdsRod(hand); }   // no station sees this hand
    @Override public boolean stillsSwing(InteractionHand hand) { return holdsRod(hand); } // its swings hit, dig and row nothing
    @Override public boolean stillsUse(InteractionHand hand) { return holdsRod(hand); }   // near the face it is not eaten or blown
});
```

`WorldHand.tip()` is the finger of the drawn hand. `FingerTouch` tells a touch, a tap and a drag of it on a flat face of your own;
displays in a scene have `touch_screen` ([Displays under a finger](#displays-under-a-finger-vr)).

A `HandLook` draws the stack in a tracked hand instead of the game and the VR mod, which show a bare hand then:

```java
WorldHands.registerLook(ResourceLocation.fromNamespaceAndPath("mymod", "rod"), new HandLook() {
    @Override public boolean draws(InteractionHand hand, ItemStack stack) { return stack.is(MyItems.ROD); }
    @Override public void frame(WorldHand hand, ItemStack stack, float partialTick) {
        WorldHands.placeHand(InteractionHand.OFF_HAND, knob(hand));   // once a frame, before any eye
    }
    @Override public void draw(WorldHand hand, ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, float partialTick) {
        // once per eye: the palm at the origin, the hand pointing along -Z, a unit a block to the player
    }
});
```

Vivecraft's arm ends at that origin and reaches 0.3 back along +Z, 0.1 wide and high: what lies in the fist passes through its
front end. `drawsEmpty(hand)` keeps the look on in an empty hand, for the last item of a stack that is spent and still seen.

An `AirThing` is a thing of your own that hangs in the world, no block and no entity: a tablet left in the air. `isShown()` and
`frame(partialTick)` come once a frame, `draw(pose, camera, buffers, partialTick)` once per eye with the level's pose (the camera at the
origin), hidden by what stands before it. A `HandUse` works it. For a hand that points at it draw the library's own beam:

```java
if (HandBeam.isClear(hand.tip(), end)) {                                 // no block, no creature in between
    HandBeam.draw(pose, buffers, camera, hand.tip(), end, pressed);
}
```

A book of pages hangs so too, with the pages, links and memory it has at a station: `new Book(source, style)` of your own (its source
is asked with no view, null), never one given to a station. Its space is a book node's: pixels, on its back, head at +Z, left page at +X.

| Call | What it does |
|---|---|
| `openInAir()`, `shutInAir()` | Opens and shuts it; `openness()` is how far it is. It has no ribbon. |
| `frameInAir(dt, from, way, held)` | Once a frame, with the line the working hand points along; `clickInAir()` presses there. |
| `meet(from, way)` | Where such a line comes down on the pages: the end of a beam. |
| `takePage(at)`, `carryPage(at)`, `letGoPage()` | A hand, or the end of its beam, takes the outer third of a page and carries it over. |
| `turnPage(way)`, `isOnAnything()` | Turns by itself; whether a click there would do anything. |

## Held stations by tracked hands

A held station opened in standing VR is worked by the hands (`stations.md`, "Held stations"). With `on_hand` in its scene, or
`SceneDefinition.Builder.onHand(OnHand)`, it lies on the hand that holds the item. A mod that draws its item in the hand
itself gives the numbers of its `HandLook` live, so that nothing jumps as the scene opens:

```java
@Override
public Optional<OnHand> onHand(StationView view, Optional<OnHand> own) {   // every frame while it is open
    // the scene point in the palm, degrees against the hand, blocks for 16 pixels, seconds to come after the hand
    return Optional.of(OnHand.of(MyRod.GRIP, MyRod.turnInHand(), MyRod.size(), 0.0F));
}
```

`own` is what the scene says; return it to leave it so. Whether the scene lies on the hand or hangs is settled as it opens: empty
then, it hangs. `new OnHand(at, quaternion, size, ease)` takes the turn as a quaternion.

| Call | |
|---|---|
| `DiegesisClient.openHeldByGesture(hand)` | Opens the held station of what that hand holds by a gesture of your own (a `HandUse`: the free hand shut on the rod). The station's `openWhenHeld` is asked with the player sneaking or not, whichever lets it open. False when nothing opened, also while one is open. |
| `DiegesisClient.closeHeld()` | Closes the held station the tracked hands work at, as a press of the use button does. False when none is open for them. |
| `StationView.isOnHand()` | The scene lies on the hand. `pos()` stays the cell it was opened at while the player walks: take a place in the world from `node.worldPosition()`. |

- `trackedHand(hand)` is empty for the hand that holds the item, and no `HandLook` draws there: the scene stands in for the item.
- A thing let go of within 3.5 pixels of a slot or a drop zone that takes it goes in; a closed fist lays nothing in passing.
- A slot on a thing that is itself a control gives its item before the thing turns.
- A `Book` on the hand lies still. The free hand takes a page by the outer third and carries it over the spine; let go before the
  spine, the page falls back. A grip that lifts nothing is a click, so arrows and links work as elsewhere.

## Other client calls

| Call | |
|---|---|
| `DiegesisClient.registerScene(id, scene)` | A scene built in code (a JSON file with the same id wins). |
| `DiegesisClient.registerModel(id)` | Load a block model outside `models/diegesis/` for scenes. |
| `DiegesisClient.setDebugView(on)` / `isDebugView()` | The debug view. |
| `DiegesisClient.isFocused()`, `focusedStation()`, `station(pos)` | What the local player works at; a shown station. |
| `DiegesisClient.arrival()` | How far the camera has come to the station worked at, 0 to 1: rising as it flies in, falling as it flies back after `onClose`. A book or a badge that hangs by the station can appear and go with it, in step with the camera. |
| `DiegesisClient.openHeld(hand)` | Opens the held station of the stack in the local player's hand as a use would. |
| `DiegesisClient.heldStation(stack)` | The open held station whose subject is this very stack: an item renderer that draws the subject reads the live state from it (what the client predicts, a crank's value while it turns) instead of the stack's tag. |
| `DiegesisClient.addStackSource(source)` | Stacks the player has beyond the vanilla inventory, kept by your mod (an inventory extended past its 36 slots, a backpack): a `StackSource` gives them (`stacks(player)`, asked every frame, a fixed order) and answers a click on one (`click(view, index, button, shift)`), bringing the stack into the inventory, as they are in no slot a station reaches. The `hotbar` drawer shows those the station can use in rows over the inventory's (`extra_rows`), with tooltips and recipe viewer keys. |
| `DiegesisClient.playEntityGesture(entity, name)`, `playEntityGesture(entity, name, gesture)`, `stopEntityGesture(entity)`, `entityGesture(entity)` | A gesture of an entity's own model (`scenes.md`, "entity") with no station: an animal answering what the player does to it out in the world, together with a hand motion. The players around who have the library see it too, through a server with the library. |
| `DiegesisClient.playEntityStep(entity, step)` | An `entity_sound`, `entity_event` or `entity_gesture` step at an entity with no station, here and for the players around. |
| `DiegesisClient.lookEntityAt(entity, () -> point, seconds)` | The entity's head follows the point on this client for that long (food held out, the hand); a `null` point lets it go early. It wins over a station's own look. |
| `DiegesisClient.isSceneDrawn(pos)` | Whether the station's scene is drawn this frame. A block entity renderer the scene stands in for stops exactly then: a station is kept a little farther away than its scene is drawn. |

## Rendering and shaders

Scenes are drawn after the world's entities with the same render types as entities and item frames (block atlas,
cutout and translucent), so shader packs (Iris, Oculus) light them like other entities. Scene objects do not cast
shader shadows; the library draws its own soft shadows for carried things.
