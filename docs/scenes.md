# Scenes

A scene is everything a station shows and lets the player touch: a camera rig and a tree of nodes. It lives in
`assets/<namespace>/diegesis/scenes/<path>.json`; a station uses the scene with its own id unless
`StationType.Builder.scene(id)` names another. Scenes are resources: **F3+T** reloads them while the game runs, and a
resource pack can restyle them. A scene can also be built in code (`SceneDefinition.builder()`,
`DiegesisClient.registerScene`); a JSON file with the same id still wins.

Machine-readable reference: [`schema/scene.schema.json`](schema/scene.schema.json) (JSON Schema draft-07). Put
`"$schema": "https://raw.githubusercontent.com/Pocky-l/diegesis/main/docs/schema/scene.schema.json"` at the top of a
scene for completion and checks in VS Code, IntelliJ and other editors.

## Rules of the file

- **Units**: positions and sizes are Blockbench pixels; 16 = one block. Angles are degrees.
- **Space**: relative to the block's lower north-west corner, for a block **facing north** - its front is the -Z side,
  as Blockbench shows a block model. `x` 0..16 runs from the block's west to east side, `y` up, `z` from front to back.
  Seen by a player standing in front, +X is on the screen's **left**. The library turns the scene with the block's
  facing (see `orientation` in [Stations](stations.md)). Coordinates past 0..16 reach into neighbouring blocks
  (multiblocks, a camera in front of the block).
- **Strict**: a mistake makes the whole scene fail to load with a message in the log - a wrong value, a missing
  required field, or an unknown field (`Unknown field "lfit" (did you mean "lift"?)`). Keys starting with `$`
  (`"$schema"`, `"$comment"`) are allowed anywhere and ignored.
- **Colours** are `"#RRGGBB"`, `"#AARRGGBB"` or an ARGB integer.
- **Ids** of nodes are lower case letters, digits and `_`, unique in the scene.

## Scene

| Field | Default | Meaning |
|---|---|---|
| `camera` | see below | Where the camera goes while the player works here. At a held station its `position` is the player's eyes (`stations.md`, "Held stations"). |
| `work_plane` | `16` | Height of the surface carried objects and the held stack move over (the table top). |
| `idle_visible` | `true` | Draw the nodes while nobody works at the block. Needs a block entity at the block. |
| `nodes` | `[]` | The top-level nodes. |
| `inventory` | none | Lay the player's inventory out in the scene instead of the screen panel. |
| `inventory_drawer` | none | Keep the inventory in a drawer at a side of the screen. Not together with `inventory`. |
| `clear_view` | see below | What stands between the camera and the station dissolves. |
| `hud` | see below | How the game's HUD slides away when the player starts to work here. |
| `put_away` | `true` | A right click with a stack on the cursor that nothing in the scene takes (no slot, zone or station code) puts the stack back into the inventory, to the slot it came from while that is free. Code: `StationView.putAwayCarried()` does the same, for a station that uses right clicks itself. |
| `interface` | defaults | How the interface behaves and looks. |
| `carry_planes` | `[]` | Levels carried objects rise to over parts of the scene, or areas closed to them. |
| `pouring` | defaults | How pouring looks. |
| `placing` | none | Items put down anywhere on surfaces, see [placing](#placing). |
| `feedback` | defaults | The library's sounds at this station and effects played on events, see [feedback](#feedback). |
| `player` | defaults | What the player's own model does while they work here, and what they see of themselves, see [player](#player). |
| `entity` | defaults | At an [entity station](stations.md#entity-stations): where the entity looks and how its own model moves, see [entity](#entity). |
| `on_hand` | none | At a [held station](stations.md#held-stations) worked by tracked hands (VR): the scene lies on the hand that holds the item, see [on_hand](#on_hand). |

### camera

| Field | Default | Meaning |
|---|---|---|
| `position` | `[8, 36, -12]` | The camera's position: by default in front of the block, above it. |
| `target` | `[8, 16, 7]` | The point it looks at. |
| `fov` | `0` | Vertical field of view while focused, 0..170; 0 keeps the player's setting. |
| `transition` | `0.4` | Seconds the camera takes to fly in and out. |
| `inventory` | none | A second shot, `{"position", "target", "fov"}`, the camera glides to while the scene's inventory is shown (Tab with `"show": "toggle"`, or an item on the cursor) and back when it hides. Frame the inventory together with the slots it fills, so the laid-out inventory never has to cover the controls. |
| `glances` | `[]` | Other places the player's look can go to, see below. |
| `neighbors` | on | Going over to a station standing next to this one, see below. |
| `interactive_at` | `1` | The share of the flight in, 0..1, from which clicks already count: `1` waits until the camera has arrived. A station used all the time can take clicks during the last part of the flight (`0.6`). |
| `keep_width` | `1.7778` | The narrowest window shape (width / height) that sees the whole width of the shot, 16:9 by default. A narrower window (4:3, a game snapped to half a screen) gets a wider vertical field of view instead of losing the sides. Only with the rig's own `fov`; `0` keeps the vertical field of view in any window. |
| `held_from` | `"hand"` | Where a held station's scene comes from as it opens: `hand`, out of the hand holding the item (where it was seen in first person, standing as it stood there), flying and turning into place with the camera while the hand is left empty; it goes back the same way and the hand shows the item again as the camera lands. `below`: up from under the view. |
| `orbit` | none | Turning the subject in view, see [camera.orbit](#cameraorbit). |
| `backdrop` | none | The world behind the shot darkened, see [camera.backdrop](#camerabackdrop). |
| `parallax` | none | The camera leaning after the cursor, see [camera.parallax](#cameraparallax). |

Frame the shot with the debug view on (F3+B): it marks the camera target. A camera much closer than ~16 pixels to the
objects makes carried things look huge.

### camera.orbit

The player turns what they look at, as in a 3D editor: dragging with the left button where nothing in the scene takes the
press (a click without moving stays a click), and the wheel where nothing under the cursor is turned by it. With `node` the
camera stays where it is and that node turns in the hands, about the screen's up and across axes through its origin, freely
(a drag sideways turns its front to that side, a drag down tips it down), its children with it, and the wheel makes it bigger
or smaller; what hangs from it can follow with `NodeView.toScene`. Without `node` the camera swings round the shot's target
instead. Every open starts from the scene as it is, and leaving turns it back on the way.

```json
"camera": {"position": [8, 10.6, -3], "target": [8, 7.6, 8], "orbit": {"node": "rod_frame"}}
```

| Field | Default | Meaning |
|---|---|---|
| `node` | none | The node turned in the hands; none: the camera turns round the target. |
| `yaw` | `[-180, 180]` | Camera only: how far (degrees) it may swing sideways from the shot; 360 or more goes round without end. |
| `pitch` | `[-75, 80]` | Camera only: the lowest and highest it may look from, degrees above the target's level, within `[-89, 89]`. |
| `zoom` | `[0.55, 1.8]` | The nearest and furthest the camera may be, as a share of the shot's distance; a node is as much bigger or smaller (0.55: almost twice its size). |
| `speed` | `240` | Degrees turned for a drag over the window's whole height. |
| `step` | `0.15` | How much one notch of the wheel brings it nearer. |
| `glide` | `16` | How quickly the turn follows the hand, per second; higher is stiffer. |
| `keys` | none | Camera only: the movement keys walk the camera round and up and down, see [camera.orbit.keys](#cameraorbitkeys). |

### camera.orbit.keys

The movement keys walk an orbiting camera round its subject, for a thing the player goes all round, such as a tall tree:
left and right (A and D, or the arrows) take it round the target, forward and back (W and S) up and down along `rise`, the
target with it. A held key speeds up softly and a released one slows down softly; the camera glides after it as after a drag.
Going up, the camera looks down on the subject more and more by `tilt` and comes nearer by `distance`. While these keys walk the camera they no longer go
over to neighbours, glances or the drawer's edges. Since 1.0.0-beta.23.

```json
"orbit": {"yaw": [-360, 360], "keys": {"rise": [-10, 18], "tilt": [-8, 16], "distance": [1, 0.65], "turn": 100, "drag_rises": true}}
```

| Field | Default | Meaning |
|---|---|---|
| `turn` | `90` | Degrees a second the camera goes round while left or right is held. |
| `rise` | `[0, 0]` | How far (pixels) back and forward may take the camera and its target down and up from the shot, `[lowest, highest]`; `[0, 0]`: no way up or down. |
| `climb` | `16` | Pixels a second the camera goes up or down while forward or back is held. |
| `tilt` | `[0, 0]` | Degrees added to how far the camera looks down at the bottom and at the top of `rise`, evenly in between, within `[-60, 60]`; negative looks up. |
| `ease` | `0.3` | Seconds a held key takes to reach full speed, and a released one to stop. |
| `drag_rises` | `false` | A drag up or down takes the camera along `rise` (as forward and back do) instead of over the target. |
| `distance` | `[1, 1]` | How far the camera stays from its target at the bottom and at the top of `rise`, 1 being the shot's own distance, evenly in between, within `[0.1, 4]`: `[1, 0.6]` walks it up a cone round a thing that narrows upwards (a fir) instead of a cylinder. |
| `pitch` | `0` | Degrees a second forward and back swing the camera up and down over the target, within the orbit's `pitch`: for a thing looked at from all round, such as a table. `0`: they do not. Since 1.0.0-beta.33. |

### camera.parallax

The camera leans round the shot's target after the cursor, as a head does to look at a thing from the side it is reached for: the
cursor at the left shows more of the left of things, at the top more of what lies on them. It glides, and keeps still while
something in the scene is held (a stroke, a control, a carried node), so nothing moves under the hand. It works with
`orbit`, laid over the turn and within its `pitch`, and without. Since 1.0.0-beta.33.

```json
"camera": {"position": [8, 30, -14], "target": [8, 16, 8], "parallax": {"yaw": 6, "pitch": 3}}
```

| Field | Default | Meaning |
|---|---|---|
| `yaw` | `5` | Degrees the camera goes round the target with the cursor at the left or right edge of the window. |
| `pitch` | `3` | Degrees it goes up or down with the cursor at the top or bottom edge. |
| `glide` | `5` | How quickly it follows the cursor, per second; higher is stiffer. |

### camera.backdrop

While the player works here, everything further from the camera than the shot's target (and `behind`) is shaded: the
blocks and entities behind the scene, softly darker towards the corners of the screen. The scene's see-through parts are
drawn over it, so a scene in front of the face stays clear at night; make it bright too with `emissive` visuals. It comes
and goes with the camera's flight. On Minecraft 1.21.11 and 26.x the shade is drawn with the scene, before what the game
draws blended after it: water and weather behind it stay as they are (on 1.20.1 and 1.21.1 they are shaded too).

| Field | Default | Meaning |
|---|---|---|
| `color` | `"#05070A"` | The shade; its alpha is ignored. |
| `middle` | `0.55` | How dark the middle of the screen gets, 0..1. |
| `edge` | `0.92` | How dark the corners get, 0..1. |
| `behind` | `8` | Pixels past the target's distance where the shade begins: enough for the whole scene to stay in front. |

### camera.glances

A glance moves the look without leaving the station: the rig shows the table top, the cursor rests at the bottom of the
screen, the camera glides down to the inventory, and taking a stack there glides it back.

```json
"camera": {
  "position": [8, 37, -4], "target": [8, 16, 8], "fov": 55,
  "glances": [
    {"id": "inventory", "edge": "bottom", "position": [8, 31, -12.2], "target": [8, 15, -9.4]}
  ]
}
```

| Field | Default | Meaning |
|---|---|---|
| `id` | required | Unique in the scene, `[a-z0-9_]+`. Code and `SceneEvent.Glance` use it. |
| `edge` | none | `left`, `right`, `top` or `bottom`: where the cursor rests to look here. Without one only code does. One glance per edge, and not the edge of the `inventory_drawer`. |
| `zone` | `0.1` | How far from that edge the cursor counts as being at it, as a part of the screen. |
| `delay` | `0.12` | Seconds the cursor must rest there, so that passing by moves nothing. |
| `position`, `target` | required | The camera's place and the point it looks at. |
| `fov` | `0` | Field of view; 0 keeps the rig's. |
| `time` | `0.45` | Seconds the camera takes to get there and back. |
| `back_on_take` | `true` | Look back as soon as a stack comes onto the cursor here. |
| `back_zone` | `0.12` | The strip along the opposite edge that looks back; 0: no strip, only a taken stack or code ends the glance. |
| `hint` | `true` | Draw a small arrow at the edge the look can go to, or come back from. It grows stronger as the cursor comes near. |
| `hint_color` | `#D0FFFFFF` | The arrow's colour; its alpha is the strongest it gets. |

The cursor stays free the whole time: once the camera is there the player moves it over what the glance shows, and only
the opposite edge or a taken stack brings the look back. A stack put down keeps the camera there, so several slots can
be filled in a row. With a stack on the cursor the edge works the same way: that is how it gets back into the inventory.

A cursor still at an edge after coming back has to leave it first. A carried object, a control being turned, a spreading
drag and an open drawer never move the camera. With the screen's inventory panel at the bottom use another edge: the
panel covers that strip.

Client code: `StationView.glance(id)`, `glanceBack()`, `currentGlance()`, `SceneEvent.Glance`. In code:
`rig.withGlance(CameraGlance.at("inventory", Side.BOTTOM, position, target))`.

### gains

What the player gets at the station is seen going into the inventory: a stack that comes into it while they work there,
other than from their own cursor (a soup scooped with a bowl, pieces cut off, a dish taken), flies from the middle of the
station to its slot, which bounces as it lands. When the drawer does not show that slot (a `compact` drawer shows only
what the station uses), the stack stands next to the drawer for a moment. How many came shows as "+N": rising from
the slot as it lands, or beside the stack by the drawer. On by default.

| Field | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Gains are shown. |
| `time` | `0.45` | Seconds a stack flies. |
| `hold` | `1.6` | Seconds a stack whose slot is not on show stands next to the drawer. |
| `sound` | `true` | A soft pop as it lands. |
| `count` | `true` | "+N" shows how many came. |

In code: `SceneDefinition.builder().gains(GainOptions.OFF)`.

### camera.neighbors

Stations standing side by side work as one place: the cursor resting at the edge of the screen on the side another
station stands flies the camera over to it, and the player works there without leaving. The edge is the side the
station is on as the rig sees it: left, right, top for one further away, bottom for one behind. One straight above is on
the top edge and one straight below on the bottom edge (a fridge on its freezer). Both scenes must allow it; it is on by
default.

```json
"camera": {
  "position": [10, 32, -12], "target": [10, 1, 5.5],
  "neighbors": {"range": 2, "delay": 0.4}
}
```

| Field | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Neighbours are reachable from this station, and this station from theirs. |
| `range` | `3` | How far another station may stand, blocks along the floor; one up or down counts too. The nearest one on each edge wins. |
| `zone` | `0.03` | How far from the edge the cursor counts as being at it, as a part of the screen. |
| `delay` | `0.3` | Seconds the cursor must rest there, so that passing by moves nothing. |
| `time` | `0.45` | Seconds the camera takes to fly over. |
| `hint` | `true` | Draw a small arrow at an edge that leads to a neighbour; it shows only as the cursor comes near. |
| `hint_color` | `#D0FFFFFF` | The arrow's colour; its alpha is the strongest it gets. |
| `keys` | `true` | The movement and arrow keys go over at once to the neighbour on their side: A, D and left, right; W and up to the top edge, S and down to the bottom one. Where the cursor is does not matter. |

A station counts when the player could open it from where they stand: its open condition holds and it is within its
reach. An edge used by a glance stays the glance's. On the edge of the `inventory_drawer` the cursor stays over the inventory:
only the keys go over to a neighbour there, and no arrow is drawn. Nothing moves while a stack is on the cursor,
an object is in the hand or a glance is away, by the cursor or by a key. A cursor still at the edge on arrival has to leave it first, so the camera
never flies on by itself. The server ends the use of the station left as it opens the next one; the cursor stack goes
back to the inventory as on leaving. In code: `rig.withNeighbors(CameraNeighbors.NONE)`.

## Nodes

A node has a place, optionally a look, at most **one role** (grabbable, slot, output, control) and any number of
extras (tank, emitter, light). Children move, turn and scale with their parent - put a second role on a child node.

| Field | Default | Meaning |
|---|---|---|
| `id` | required | Unique in the scene. |
| `template` | none | Start from a node template (below). |
| `pos` | `[0, 0, 0]` | Position relative to the parent, or to the block corner for top-level nodes. |
| `rotation` | `[0, 0, 0]` | Euler degrees, applied y (yaw), then x (pitch), then z (roll). |
| `scale` | `1` | One factor, or `[x, y, z]`. |
| `visual` | none | What is drawn. A node without one is an invisible pivot or hit zone. |
| `collider` | derived | What the cursor can hit: `{"from": [x,y,z], "to": [x,y,z]}` in the node's own pixels. Derived from the visual's real model bounds or from the role when absent. |
| `trigger` | `false` | The collider is only a zone carried objects touch (`SceneEvent.Contact`); the cursor passes through it. |
| `pickable` | `true` | `false`: pure decoration with no hit box at all - the cursor and carried objects pass through it (a gauge needle, a coloured band drawn on a grabbable parent). Not allowed together with a role or `trigger`. |
| `drop_zone` | none | The name of a slot group: a stack clicked or let go on the node goes into it, merging with what is there or into the first empty slot, as into the mouth of a pot. The cursor passes through while the hand is empty or nothing fits, so slots behind it stay reachable. Needs a `collider`, no role. |
| `shift_strokes` | `false` | A press with Shift down on a node that takes `strokes` strokes too (read `Screen.hasShiftDown()` in the behaviour). Without it Shift reaches through such a node to the slot behind it, as shift-clicks are about items. Needs `strokes`. |
| `takes_items` | `false` | While a stack is on the cursor the node is hovered and clicked as with an empty hand, and the click goes to the behaviour's `onItemClick`: places a station lays things on by code show under the stack where it would go. Without it a carried stack sees only slots and drop zones. |
| `tooltip` | none | Text next to the cursor while it is over the node: a translation key (shown as written when no language has it). Line breaks (`
`) start new lines. Code changes it with `NodeView.setTooltip(Component)` (a gauge reading, what a vessel holds). A node with a tooltip can be hovered even when it does nothing else. |
| `grabbable` | none | Role: an object the player carries. |
| `slot` | none | Role: shows a station slot's item. |
| `output` | none | Role: shows a station output; clicking takes it. |
| `control` | none | Role: a button, toggle, knob or slider. |
| `joint` | none | A door, lid or drawer a tracked hand (VR) holds and moves along its hinge or slide, see [joint](#joint). No role. |
| `touch_screen` | `false` | A display: tracked hands (VR) work it with the fingertip on its front, the top (+Y) of its `collider`, which has to lie where the picture is. A grip on it does nothing, one that points at it from up to 6 blocks away presses where it points, and a beam shows the place. The behaviour gets what the mouse gives: `Click`, or `Stroke` with `strokes`. No role, drop zone or joint; the mouse sees no difference. See [Displays under a finger](client.md#displays-under-a-finger-vr). |
| `tank` | none | Shows a station tank as liquid (or a thick mass) in the node. |
| `emitter` | none | Gives off particles. |
| `light` | none | Shines on what is near. |
| `hidden` | `false` | Starts invisible; code shows it with `NodeView.setVisible(true)`. |
| `extra` | `{}` | Free-form JSON for your own code: `NodeView.extra()`. |
| `children` | `[]` | Nodes attached to this one. |
| `feedback` | none | The library's sounds for this node (`sounds`, as in [feedback](#feedback)) and its `marks`: what touching it means. |

Vanilla blocks drawn from planes (torches, flowers, rails) have a full 16-pixel model box: give them an explicit
`collider`, or they catch clicks meant for their neighbours.

What the cursor stops at: the nearest hit box along the cursor's ray among the nodes that can be used (a role, an
explicit `collider`, or a `tooltip`), and the laid-out inventory's slots while it is shown. A node with only a visual
and no explicit collider is never hit by the cursor (but carried objects still touch it), trigger zones never are,
and neither are nodes bound to a locked control unless they have a tooltip. Overlapping boxes: the one the ray enters
first wins, so a slot on a vessel's mouth must stick out above the vessel's own box. While an item is on the cursor only
slots are hit.

### visual

Exactly one of `model`, `item`, `block`.

| Field | Default | Meaning |
|---|---|---|
| `model` | - | A block model id: `mymod:diegesis/flask` = `assets/mymod/models/diegesis/flask.json`. Every model under `models/diegesis/` loads by itself; others need `DiegesisClient.registerModel(id)`. |
| `texture` | - | With `model`: every face of the model drawn from this block-atlas sprite instead of its own, at the same place on the sheet (`mymod:block/walnut_cabinet`). One model then serves every wood or colour whose sheets share a layout, another mod's too. With `mesh`, its texture (required). Since 1.0.0-beta.22. |
| `item` | - | An item id, drawn like an item frame shows it. |
| `block` | - | A block state, as in commands: `"minecraft:lever[face=floor,facing=north]"`. |
| `anchor` | `[8, 0, 8]` | The point of the model (its own pixels) that sits on the node's `pos`. The default, the middle of the model's bottom, makes `pos` the point the object stands on. |
| `tint` | `"#FFFFFFFF"` | Colour multiplied into the model. Alpha below FF makes it see-through. |
| `translucent` | `false` | The textures are see-through (glass): drawn after solid parts. Set by itself for a tint with alpha. |
| `emissive` | `false` | Drawn at full brightness. |
| `double_sided` | `false` | Faces are drawn from behind too, in the same pass: an open glass beaker shows its far walls through the near ones, and the liquid inside stays sorted with them. Block models only. |
| `glass` | `0` | How clear the faces are where they look straight at the camera, 0..1: they thicken towards a grazing angle, as glass does, so what stands behind or inside stays clear. `0.8` suits a vessel. Implies `translucent`. |
| `held` | `false` | At a [held station](stations.md#held-stations), the stack in the holder's hand, drawn as `item` draws an item but with its own tag (a model or enchantment glint that follows what the stack carries); nothing at a block station. In place of `model`, `mesh`, `item` or `block`. |
| `item_display` | `"fixed"` | Which of the item model's display transforms an `item` or `held` visual is drawn with: `fixed` as an item frame shows it; `none` draws the model in its own pixels, unturned, so child nodes can be put on its parts by the model's coordinates (a rod's reel seat) whatever its frame transform is; any other context by its name (`ground`, `gui`, `thirdperson_righthand`, ...). |
| `lit_as_block` | `false` | A block model or block state lit as the world lights the station's block: its faces shaded as a block's, the light of the blocks around and smooth lighting's shadows in its corners. Use it on the scene's copy of a block the station hides (`hidesBlock`), so that block and copy look the same as they swap; other models are lit as models. |

Models made in Blockbench ("Java Block/Item" format, exported as JSON) work as they are, with textures from your
mod's or vanilla's block atlas (`"texture": "mymod:block/flask_glass"`). A scale below 1 shrinks a 16-pixel model to
a prop on the table: `"scale": 0.4`.

### grabbable

The player picks the object up with the cursor and carries it. It follows the cursor with a little lag, leans into
its movement and casts a shadow of its shape.

| Field | Default | Meaning |
|---|---|---|
| `lift` | `4` | Height of the grip above the work surface while carried, 0..64. |
| `sway` | `1` | How much it leans while moving, 0..4. |
| `stay` | `false` | Stays where it is dropped instead of flying home. The new place is kept on this client only and is not saved. |
| `grip` | hit box middle | The point it is held by, in the node's pixels: a vial by its top. Tilts pivot round it. |
| `plane` | none | A plane of its own to move in instead of over the work surface: `{"point": [x,y,z], "normal": [0,0,-1], "bounds": {"from": .., "to": ..}}` (scene pixels; the default normal is an upright wall facing the front). Lift and carry planes then do not apply. |
| `contact` | whole hit box | The part that touches other nodes, a box in the node's pixels (a torch's flame). |
| `hold` | `"auto"` | How the hand keeps it. `auto`: a quick click leaves it in the hand until the next click, pressing and dragging carries it until the button is let go. `drag` or `click`: only that way. |

When it is let go, the behaviour gets `SceneEvent.Release(node, target)` with the node under it. While carried, its
`contact` box reports `SceneEvent.Contact` when it starts and stops touching another node's collider.

### carry_planes

Shape where carried objects go. Each entry:

| Field | Default | Meaning |
|---|---|---|
| `from`, `to` | required | Opposite corners of an area, `[x, z]` scene pixels. |
| `height` | none | The grip's height over the area: a vial rises over a tall flask instead of sliding into it. |
| `blend` | `4` | Pixels round the area over which objects climb to `height`, or stay away from a closed area. |
| `closed` | `false` | Objects may not enter the area (a torch stays outside the burner it lights). |
| `nodes` | all | The grabbable node ids it applies to. |

Nothing in a scene is solid: without carry planes, a carried object passes through other objects at its lift height.

The stack in the hand goes by the planes without `nodes` too: an upright station puts a plane with a `height` over its
block, so the stack stays at its front instead of following the floor behind it.

### slot

Shows the item of a station slot. It is clicked exactly like a vanilla container slot: left click picks up or puts
down the stack, right click splits or puts one, shift-click moves between the slot and the inventory, double click
gathers, dragging over several slots spreads.

| Field | Default | Meaning |
|---|---|---|
| `slot` | required | The station slot: `"grid[4]"`, or `"fuel"` for `fuel[0]`. |
| `display` | `"flat"` | `flat` lying on the surface, `upright` standing (facing the front), `hidden` not drawn (the scene shows what is in the slot its own way), `floating` hovering and turning. |
| `size` | `6` | Size of the slot (drop zone, highlight), 1..64; also of the item without `item_size`. |
| `item_size` | `size` | Size of the shown item when it differs. |
| `counts` | `"always"` | When the stack's count is drawn: `always`, `hover` (slots close together stay readable), `never`. |
| `highlight` | `true` | The square over the slot under the cursor. Off for things that are no slots to the eye, like food in a pot; the hover outline stays. An `upright` slot's square stands in the item's plane, behind it. |
| `idle_highlight` | `0` | How strongly the square shows while the cursor is elsewhere, 0..1 of the hovered one, so the places to put things are seen at a glance. |
| `ghost` | `[]` | What goes here, shown see-through and still in the empty slot to the player at the station, as vanilla's screens outline an empty armour slot: item ids or `#tags` (`["minecraft:coal", "#minecraft:logs"]`); several take turns. Ids of mods that are not installed are left out. A behaviour can set its own with `NodeView.setGhostItems`. |
| `ghost_alpha` | `0.4` | How opaque the ghost is, 0..1. |
| `ghost_period` | `1.5` | Seconds each of several ghosts is shown before the next. |
| `ghost_display` | as `display` | How the ghost stands (`flat`, `upright`, `floating`) when the slot itself is `hidden` because the mod draws its thing. Since 1.0.0-beta.33. |
| `count_facing` | `"up"` | `up`: the count lies on the slot, read from above; `front`: it stands at the item's foot facing the block's front, for an item standing in a hollow the camera looks into (a furnace's mouth); `camera`: at the item's foot, always turned to the camera like a name tag. |

A slot node needs no visual: it is an invisible pad on the surface. Put it where the block's texture shows a cell.

### output

Shows a result the station logic computes (`state().setOutput`); clicking it calls `StationLogic.takeOutput`.

| Field | Default | Meaning |
|---|---|---|
| `output` | required | The output's name. |
| `display` | `"floating"` | As for slots. |
| `size` | `8` | Size of the item and of its click zone. |
| `count_facing` | `"up"` | Which way the count faces: `up`, `front` or `camera`, as for a slot. |

### control

The node moves with the value of a station control: a knob or toggle turns round `axis` from `range[0]` (the
control's minimum) to `range[1]` (its maximum) in degrees; a slider or button moves along `axis` by that many pixels.
Axis, range and pivot are in the node's own space, after its rotation and scale.

| Field | Default | Meaning |
|---|---|---|
| `control` | required | The station control, declared in the schema. |
| `type` | required | `button` (click; springs back), `toggle` (click flips 0/1), `knob` (turned), `slider` (dragged). |
| `axis` | by type | button `[0,-1,0]`, toggle `[1,0,0]`, knob `[0,1,0]`, slider `[1,0,0]`. |
| `range` | by type | button `[0,1]`, toggle `[-25,25]`, knob `[135,-135]`, slider `[0,8]`. |
| `circular` | `true` | A knob is grabbed anywhere and turned by circling the mouse round it. `false`: drag up or right. The mouse wheel also turns knobs. |
| `pivot` | `[0, 0, 0]` | The point a knob or toggle turns round, in the node's pixels: a lever's hinge. |
| `base` | none | A visual that stays still while the node moves (a lever's plate, a slider's track), drawn where the node rests. |
| `smoothing` | `0.05` | Seconds the node takes to cover half the way to a new value. `0.05` follows the hand; `0.2`-`0.5` glides, for a needle bound to a value the logic sets in steps. |

Stepped controls (`ControlSpec.stepped`) snap with a detent sound. Locked controls (`ControlSpec.locked()`) are shown
but only the logic changes them: a lit burner, a progress gauge. A node bound to a locked control is a display - no
outline, no clicks, the cursor passes through it - so a gauge needle is just a knob node on the locked value:

```json
{"id": "needle", "pos": [0, 7, -0.2], "visual": {"model": "mymod:diegesis/needle"},
 "control": {"control": "heat", "type": "knob", "axis": [0, 0, 1], "range": [-90, 90], "circular": false, "smoothing": 0.25}}
```

### Ready controls

| Template | Type | Notes |
|---|---|---|
| `diegesis:control/lever` | toggle | Hinge plate + lever, turns round its hinge. |
| `diegesis:control/switch` | toggle | Rocker switch in a bezel, +-12 degrees. |
| `diegesis:control/button` | button | Steel bezel with a red cap, travels 0.8 pixels. |
| `diegesis:control/knob` | knob | Red knob on a dial with tick marks; minimum on the screen's left. |
| `diegesis:control/slider` | slider | Grip on steel rails; the value grows to the screen's right, +-4 pixels. |

Each is a full 16-pixel model; scale it down to fit: `"scale": 0.5` is a typical table-top control. They need only an
`id`, a `pos` and the control: `{"id": "gas", "template": "diegesis:control/knob", "pos": [12, 16, 4], "scale": 0.55,
"control": {"control": "gas"}}`. `"tint"` inside `visual` recolours one.

### joint

A door, lid or drawer worked by a tracked hand (VR): a grip on the node holds it, it follows the hand along its one way of
moving within its range, and let go it stays exactly where it is (half open, a crack, all the way). Where it stands is the
value of a station control, from the control's minimum (`range[0]`, shut) to its maximum (`range[1]`, open), set at once on
the player's client and sent as a dragged slider is, so the logic hears it (`onControlChanged`), the players around see it
and the station's state keeps it. Give the control a smooth range (`ControlSpec.range(0, 1, 0)`): a stepped one rounds the
place to its steps.

The library does not move the node: the station's code draws it at the control's value, as it does after a click (a door's
`rotateTo`, a drawer's `moveTo`), right there while `StationView.isHeldByHand(node)` says the hand holds it. The mouse is
not changed: a click on the node is still a `SceneEvent.Click`. The hand feels a tick as it leaves the frame, a knock as it
meets the frame, a bump at its open stop and a drawer's runners while it slides.

| Field | Default | Meaning |
|---|---|---|
| `control` | required | The station control whose value is where it stands, declared in the schema. |
| `type` | required | `hinge`: turns round `axis` through `pivot` (a door, a lid, a front let down). `slide`: moves along `axis` (a drawer). |
| `axis` | by type | hinge `[0,1,0]`, slide `[0,0,1]`. In the node's own space as written (its `pos`, `rotation`, `scale`), without the moves its code gives it. |
| `range` | by type | Degrees (hinge) or pixels (slide) at the control's minimum and maximum, in the sense a control node's are: hinge `[0,90]`, slide `[0,8]`. |
| `pivot` | `[0, 0, 0]` | A point on the hinge's axis, in the node's pixels. |
| `latch` | `0` | Let go this near to shut (a share of the range, up to 0.5), it shuts the rest of the way, as a catch or a seal takes it. `0`: it stays wherever it is let go. |

```json
{"id": "door", "pos": [0, 0, 3], "rotation": [0, 180, 0], "visual": {"model": "mymod:diegesis/door"},
 "joint": {"control": "open", "type": "hinge", "range": [0, 100], "latch": 0.03}}
```

### tank

Shows a station tank as liquid inside the node. It fills `inner` from the bottom as a real volume: tipping the vessel
moves the liquid but never changes how much there is. The surface rocks and carries ripples when the vessel is moved or
something falls in; a narrow tube chatters, a wide bowl swings slowly.

With a `spout`, a grabbable node pours. The player points it at another tank that takes the liquid - the cursor
anywhere on that tank or just above its opening. The vessel waits beside the tank, then tips until the liquid reaches
the spout, so a full vessel pours early and an emptying one goes on tipping. How far the liquid stands over the spout
is the flow; the **mouse wheel** asks for more or less. A stream runs into the other tank, raising ripples where it
lands. When the tank fills or the vessel runs dry, the vessel rights itself in place. Nothing is pulled in from afar: the
zone is the tank itself plus `pour_range`. The server paces pouring at the tanks' `pourRate`.

| Field | Default | Meaning |
|---|---|---|
| `tank` | required | The station tank. |
| `inner` | required | The box the liquid fills, node pixels. |
| `round` | `false` | A cylinder standing in `inner` instead of a box. |
| `spout` | none | Where liquid leaves, node pixels. Without one the node only receives. |
| `pour_range` | `2.5` | How far (pixels) round another tank the cursor still counts as pointing at it, 0.5..64. |
| `pour_angle` | `100` | How far the node tips at most, 0..135; it stops earlier once the liquid reaches the spout. Above 90 a bottle with a neck empties completely. |
| `opening` | top of `inner` | Where poured liquid goes in: the top of a flask's neck. |
| `pour_height` | `3` | How high over the other tank's opening the spout is held, 0..32: the stream is in plain view. |
| `mass` | none | Shows what the tank holds as a thick mass instead of a runny liquid: see [`tank.mass`](#tankmass). |
| `wall_gap` | `0` | How far (pixels, 0..8) the vessel's walls stand outside `inner`. A mass reaches across the gap and meets them with a little rise; the liquid stays inside `inner`, where its sides cannot show through the walls. |
| `inset` | `0.05` | How far (pixels, 0..2) the drawn liquid keeps off the sides of `inner`, and a mass off the walls: a liquid as wide as the vessel's inside shows through its walls where they meet. |

### tank.mass

A thick mass in the tank: a batter, a porridge, a dough, whipped butter, ice cream. Whatever moves through it
(`NodeView.leaveWake`, a whisk, a spoon) leaves its trail behind it, shaded on the flat surface as on a liquid's, fading as
`setWakeLook` says. With `relief` above 0 it pushes the mass aside instead into a real furrow with a ridge at each side and a
heap where the stroke stops, which flows back as firmly as it is made: a batter levels in a second or two, a porridge keeps
the furrows, ice cream keeps its peaks. A swirl (`setCurrent`) carries the relief and the texture round. It is lit by the
scene's light, rises a little and darkens where it meets the walls, and holds what floats in it (`setFloating`) partly sunk.
The level is the liquid's. Code shows a mass with `NodeView.setMass` and lets a liquid turn into it with `setThickness`
(lumps of the mass form in the liquid and grow together); a mass from the scene file is whole from the start.

```json
"tank": {"tank": "bowl", "inner": {"from": [3.3, 0.1, 3.3], "to": [12.7, 7.5, 12.7]}, "wall_gap": 0.3,
         "mass": {"texture": "mymod:block/porridge", "firmness": 0.45, "gloss": 0.3, "grain": 0.5}}
```

| Field | Default | Meaning |
|---|---|---|
| `texture` | required | A block-atlas sprite with the mass's own colours, drawn without light or shade (the relief makes those), repeated over the surface from the tank's middle. |
| `tint` | `#FFFFFF` | Multiplied into the texture. |
| `firmness` | `0.5` | How well it keeps its shape, 0..1: 0 a batter that levels in about a second, 0.5 a porridge that keeps a spoon's furrows, 1 ice cream or whipped butter that keep peaks and swirls. |
| `gloss` | `0.3` | How glossy, 0..1: 0 dough or mince, 1 butter or ice cream with soft highlights on the ridges turned to the light. |
| `grain` | `0.3` | How lumpy at a small scale, 0..1: 0 smooth, 1 oat flakes, crumbs, chopped leaves. |
| `tile` | `16` | How many pixels one repeat of the texture covers, 1..256: 16 is one texel a pixel, the density of the scene's models. |
| `cell` | `0` | How many pixels one cell of its surface covers, 0..16: the finest step its relief bends at. 0 is one texel of its texture (`tile / 16`), so the relief is as coarse as the pixels drawn on it. |
| `relief` | `0` | How far what moves through it shapes its surface, 0..1: 0 keeps it flat and shades the trail behind whatever moved through it, as on a liquid; 1 digs real furrows with a ridge at each side, which flow back as firmly as it is made. Grain and the lumps of a thickening liquid stand up only as far. |

### emitter

| Field | Default | Meaning |
|---|---|---|
| `particle` | required | A style: `diegesis:spark`, `bubble`, `bubble_pop`, `droplet`, `splash`, `steam`, `smoke`, `glint`, `dust`, `flame`, or your own (`DiegesisClient.registerParticle`). |
| `rate` | `4` | Particles per second, 0..200 (`NodeView.setEmitRate` changes it). |
| `offset` | `[0, 0, 0]` | Where they start, node pixels. |
| `velocity` | `[0, 0, 0]` | Start velocity, pixels per second; turns with the node. |
| `spread` | `0.5` | Random spread of the start, pixels. |
| `color` | style's | ARGB tint. |
| `core_color` | style's | ARGB tint of the style's core, if it has one. |
| `enabled` | `true` | Emits from the start (`NodeView.setEmitting`). |
| `scale` | `1` | Size factor over the style's size. |
| `in_liquid` | `false` | Start anywhere in the node's liquid and die at its surface: bubbles. |

The built-in styles' sizes, in pixels at `scale` 1, so you can pick a `scale` for your props (a flame under a burner
drawn at scale 0.5 reads at `scale` 3-4):

| Style | Size (px) | Life (s) | Moves |
|---|---|---|---|
| `spark` | 0.5-0.8 | 0.25-0.6 | flies and falls, stretched |
| `bubble` | 0.55-0.95 | 0.6-1.4 | rises, wobbles, dims with its depth; on the surface it becomes `bubble_pop` |
| `bubble_pop` | 0.8-1.3, swells | 0.45-0.85 | sits on the surface, pops and rings the liquid |
| `droplet` | 0.3-0.45 | 0.5-0.9 | falls fast, stretched |
| `splash` | 0.4-0.7 | 0.25-0.45 | falls |
| `steam` | 0.9-1.5, grows | 1.1-1.9 | white, appears softly, rises slowly |
| `smoke` | 0.8-1.3, grows | 1.5-2.5 | rises slowly |
| `glint` | 0.4-0.7 | 0.3-0.7 | stays, glows |
| `dust` | 0.15-0.3 | 1.0-2.0 | drifts down |
| `flame` | 0.35-0.6 | 0.25-0.5 | rises, glows |

### light

| Field | Default | Meaning |
|---|---|---|
| `level` | `14` | Brightness like a block's light, 0..15 (`NodeView.setLight`). |
| `radius` | `16` | How far it reaches, pixels. |
| `color` | `"#80FFD9A0"` | Colour of the soft light pool on the work surface; alpha is its strength, 0 draws none. |
| `flicker` | `0.12` | 0 for a steady lamp, up to 1. |
| `offset` | `[0, 0, 0]` | Where the light comes from, in the node's pixels: the middle of a long lamp whose model is anchored at its corner. |

The light brightens nodes near it (also while it is carried) and lights the surface under it. It does not light the
world: it is a scene effect.

## inventory

Without `inventory`, a station with slots or outputs shows the vanilla inventory panel at the bottom of the screen
(`interface.inventory_panel`). With it, the player's 36 slots lie in the scene: 4 rows of 9 in vanilla order - the
hotbar is the row nearest the player, slots 9-17 the farthest, column 0 on the player's left. They work like the
panel: clicks, shift-clicks, drags, tooltips, counts.

| Field | Default | Meaning |
|---|---|---|
| `pos` | required | Centre of the grid, scene pixels. |
| `rotation` | `[0, 0, 0]` | Turn of the grid, degrees; flat by default, `[-18, 0, 0]` tilts it towards a camera in front. |
| `spacing` | `2.6` | Pixels between slot centres. |
| `size` | `2.1` | Size of the items. |
| `surface` | none | A block state drawn as a board under the slots; floating slots without one. |
| `fade` | `1` | How much of the camera's flight time, 0 to 1, the blocks of `blocks` take to fade out: over the first share of the flight in, and back in over the last share of the flight back; `1` is the whole flight. Going over to a neighbour, the new station's blocks fade out while the old one's come back. `0` takes them out at once as the flight starts and puts them back as it ends. |
| `slot_color` | `"#66000000"` | Colour of each slot's square; alpha 0 hides them. |
| `show` | `"always"` | `toggle`: hidden until Tab (Tab hides it again), shown by itself while an item is on the cursor. |

## inventory_drawer

Keeps the inventory off the scene until it is wanted. An icon sits at a side of the screen; pointing at that side
slides the inventory out **over** the scene, and it slides back when the cursor leaves. A click on the icon or Tab pins it
open (Escape or Tab lets it go). While it is out it comes first: whatever lies under it in the scene is neither hovered
nor clicked, and the wheel does nothing there.

A stack on the cursor opens it like the cursor alone does, so an item taken from the scene can be put away; an object
in the hand or a control being turned does not, so that dragging a vessel to the edge opens nothing. Stacks can be
dragged straight out of it and let go over a slot in the scene.

```json
"inventory_drawer": {"side": "right", "style": "minimal"}
```

| Field | Default | Meaning |
|---|---|---|
| `side` | `"right"` | `left`, `right`, `top`, `bottom`. |
| `align` | `0.5` | Where along that side it sits: 0 at the start (left or top), 1 at the end. |
| `icon` | `"minecraft:bundle"` | The item on the icon. |
| `icon_texture` | none | A 16x16 texture on the icon instead, such as `"mymod:textures/gui/bag.png"`. |
| `hover_zone` | `10` | How wide (GUI pixels) the strip along the side is that opens it; 0: only the icon does. |
| `open_delay` | `0.08` | Seconds the cursor must stay there: passing by opens nothing. |
| `close_delay` | `0.35` | Seconds it waits after the cursor left: overshooting closes nothing. |
| `slide_time` | `0.18` | Seconds it takes to slide. |
| `margin` | `4` | Gap (GUI pixels) between the open drawer and the side of the screen. |
| `style` | `"panel"` | `panel`: the vanilla inventory panel. `minimal`: dark see-through squares. |
| `background` | `"#C0101216"` | Background of the `minimal` style. |
| `slot_color` | `"#66000000"` | Colour of a slot in the `minimal` style. |
| `always_open` | `false` | It slides out when the station opens and stays out, without an icon; Escape leaves the station at once. For stations worked from the inventory all the time. |
| `compact` | `false` | Only the stacks the station can use, in rows of up to nine, the drawer no bigger than they are; the `minimal` look. Client code picks them with `StationView.setInventoryFilter`, without one every stack that is not empty shows. A stack on the cursor gets one empty slot to go into. It changes shape only while the cursor is away from it. |
| `empty_slot` | `true` | A `compact` drawer with nothing to show (no stack the station can use) keeps one empty slot instead of vanishing, where a stack on the cursor gets its slot: the player sees where the inventory is and that nothing in it is of use here. `false`: it has no size then, as before 1.0.0-beta.22. With `layout: hotbar`, `false` shows no empty square over the hotbar while nothing is on the cursor (none to put something down, none where a stack was used up); a stack on the cursor still gets one. |
| `carry_size` | none | Size (pixels) of a stack taken from the drawer while it is carried over the scene, as big as the station's own items look. Without it the stack keeps the size of the last one carried. |
| `layout` | `"rows"` | `rows`: the drawer as above. `hotbar`: the hotbar stays where the HUD draws it and takes clicks (the HUD's own is gone at once and back at once), the off hand beside it at a menu station; over it a square for each other stack the station can use (`StationView.setInventoryFilter`), in the order they had when the station opened, with one empty square always (`empty_slot: false`: only while a stack is on the cursor). `side`, `align`, `icon`, `style` and `compact` do not apply. |
| `extra_rows` | `2` | The `hotbar` layout: how many rows over the inventory's show the stacks the player has beyond the vanilla inventory, kept by another mod (`DiegesisClient.addStackSource`), those the station can use; the mouse wheel over them goes through the rest, a thin bar beside them says how far. `0`: none show. |

Client code: `StationView.setInventoryOpen(boolean)`, `isInventoryOpen()`, `setInventoryFilter(Predicate<ItemStack>)`, `SceneEvent.InventoryDrawer`.
Stacks kept by another mod beyond the inventory: `DiegesisClient.addStackSource` (`docs/client.md`, "Other client calls").

## pouring

How pouring looks; every field is optional.

| Field | Default | Meaning |
|---|---|---|
| `hints` | `true` | While a vessel with liquid is in the hand, tanks that would take it are marked at their openings. |
| `hint_color` | `"#40FFFFFF"` | Colour of those marks. |
| `meter` | `true` | A small bar next to the cursor shows how full the tank being poured into is. |
| `stream` | `true` | The liquid runs in a continuous stream; `false` leaves only drops. |
| `stream_width` | `1.4` | How wide (pixels) the stream leaves the spout at full flow. |

## interface

Every field is optional.

| Field | Default | Meaning |
|---|---|---|
| `hide_hud` | `true` | Hide the HUD (hotbar, health, crosshair, effects). |
| `hide_chat` | `true` | Hide the chat. |
| `hide_player` | `false` | Never draw the local player's own body (others still see it), whatever [`player.self`](#player) says. The body is hidden by default already: `player.self` is the option to change. |
| `inventory_panel` | `true` | Without an `inventory` layout, show the vanilla panel; `false` shows no inventory. |
| `show_counts` | `true` | Write stack counts next to items in the scene. |
| `counts_on_top` | `true` | Counts are never hidden by a model. |
| `show_bars` | `true` | A worn item in a slot shows its durability bar (or any bar its item draws in a slot, such as energy), as a GUI slot does: turned to the camera over the item's lowest rows. |
| `highlight_color` | `"#4DFFFFFF"` | Colour over the slot under the cursor. |
| `shadows` | `true` | Carried things cast a shadow of their shape on the work surface. |
| `shadow_opacity` | `0.5` | How dark, 0..1. |
| `carry_lift` | `2.5` | How high the held stack floats over the work surface. |
| `carry_stick` | `false` | The held stack settles onto the slot under the cursor. |
| `carry_sway` | `1` | How much the held stack leans, 0..4. |
| `carry_margin` | none | How far beyond the block's sides carried things may go; no limit when absent. |
| `sounds` | `true` | The library's quiet sounds for picking up, putting down and controls. |
| `hover_outline` | `true` | Outline the usable object under the cursor while the hand is empty. |
| `outline_color` | `"#FFE6E6E6"` | Colour of that outline. |
| `carry_count_facing` | `"camera"` | Which way the held stack's count faces: `camera` (turned to the camera, as a name tag), `up` (lying over the stack) or `front` (standing towards the front). |

## clear_view

While a player works at the station, entities and the world's particles between the camera and the station dissolve: softly, towards
the edge of a cone round the line of sight, and they come back as the camera leaves. A figure in the way stays as a faint ghost at
the edge of the shot and never covers the scene; a campfire's smoke under a pot stops at the cone. Blocks in the camera's way are
left out of the picture: the blocks the camera stands in, from any of the scene's shots, and those between it and the work surface,
such as a wall cabinet over the station or a low ceiling; a neighbour that only grazes the edge of the view stays. Their
neighbours show their faces, light stays as it was, and the blocks fade out as the camera flies in and fade back as it flies back. The shot never moves, so what the scene hangs before the camera stays where it was
framed. Nobody else sees a change, and the scene's own particles stay. On by default; every field is optional.

| Field | Default | Meaning |
|---|---|---|
| `entities` | `true` | Entities dissolve. |
| `particles` | `true` | World particles dissolve. |
| `radius` | `16` | How wide the clear cone is at the station, pixels. |
| `soft` | `12` | How far beyond `radius` things come back to full strength, pixels. |
| `blocks` | `true` | Blocks in the camera's way are not drawn: those within 0.3 blocks of the camera in any shot of the scene (the rig's, seats', the inventory's, glances'), and those that stand before the work surface: before the camera's target, or before at least a third of the surface. The work surface is the block's top at the camera target's height and 4 pixels over it, 2 pixels in from the sides: put the target on the surface the player works on. A neighbour whose corner only grazes the view past the station's side stays. Blocks count by their visual shape, as for the vanilla third-person camera (glass never does); the station's own block always stays. A block beside the station that stands in the room over one of the scene's `placing` surfaces (at the station's height, up to the surface's `clearance`), such as a decoration before a pulled-out drawer, goes by its outline whatever its visual shape: what lies there would be drawn inside it. Works with Embeddium and Sodium. |
| `surface` | `"block"` | The work surface `blocks` keeps in view: `block`, the block's middle at the camera target's height as above; `placing`, the scene's `placing` surfaces where they are written, each on its own (a block counts when it stands before a third of one of them, checked across its width and depth at its height and 4 pixels over it), or the block's middle when the scene has none. For a station worked on outside its block, such as a drawer pulled out before it: counted over the block, the block on top of it is seen past the drawer's own front and goes from the picture though it hides nothing. |

## hud

When a player starts to work at the station, the game's HUD leaves the screen: every part of it slides off to the edge nearest
to it, the hotbar and the health down, the chat to the left, effects and a scoreboard to the right, boss bars up. Other mods'
overlays go the same way, each to the edge nearest to where it is drawn: on Forge every overlay by itself, on Fabric what mods
draw through `HudRenderCallback` as one part. What covers most of the screen (the vignette, frost) does not slide and stays
while the rest of the HUD is gone (`keep_vignette`). The HUD slides back while the camera flies back. Whether the HUD and the chat go at all is `interface.hide_hud` and
`interface.hide_chat`; a player who hid the HUD with F1 sees no slide. Every field is optional.

F1 at the station hides what the station draws over the scene as well: the inventory, tooltips, hints, captions and panels beside
the scene. Only the scene is left, for pictures and films; what is hidden takes no clicks. F1 again shows it. The player's HUD
follows F1 as anywhere, once the station is left (`hide_with_f1`).

| Field | Default | Meaning |
|---|---|---|
| `slide` | `true` | The parts slide away and back; `false`: they are gone and back at once. |
| `seconds` | `0.3` | How long the slide takes. |
| `keep_vignette` | `true` | What covers the whole screen stays while the rest of the HUD is gone: the vignette, frost, the view through a carved pumpkin, the portal's swirl, the game's own (other mods' screen layers go with the HUD, as F1 hides them). `false`: they go with the HUD. |
| `hide_with_f1` | `true` | F1, pressed at the station or before it was opened, hides the station's own interface too. `false`: it stays, and F1 does nothing at the station. |

## player

While a player works at the station their model works there too, and everyone around sees it. It walks up to the station as the
camera flies in and turns to it, stands in a calm pose, looks at what the player works on and reaches for it, plays a small
gesture for each thing they do (a press, a pour, a stir), and walks back as they leave. A scene needs to say nothing for this;
every field is optional, and all of it is data: poses and gestures are named sets of numbers.

Only the drawn model moves. The player stays where they stood: nothing can block, push or trap them on the way, and the moment
they leave they are in their own place. The model walks only over ground it could stand on, straight where the way is clear
and round a corner of the station's block where it is not (a player who stands beside or behind it), to a place no further
than `walk.max_distance`; where it cannot get to the side the camera looks from, it works from another side of the block.
Where there is no way at all, it works from where the player stands if that is within reach of the
work; where the station does not fit it at all (no place to stand and too far to reach, or work too high up a wall or down
a pit) it is not animated, unless the scene says `"fit": "any"`. Several players at one
station stand side by side. At a station with seats (`StationType.Builder.seat`) each stands at their own seat; a player
sitting on a seat, or at a held station, keeps their place and facing, and only the upper body works.

The working player does not see their own body: it would stand between them and the scene (`self`). From a third-person view
it is drawn while the camera sets off and again as it comes home.

The game's player model has no elbow, and armour, sleeves and other mods' layers all follow its straight arm, so the arm stays
straight: the shoulder aims it, the torso leans and turns as far as the reach asks, and the arm makes up what is left by
getting a little longer or shorter, softly, never snapping. A thing beyond that is pointed at. No arm goes through the torso or the head:
where a pose, a reach or a swing would put it there, it turns about its shoulder the shortest way out, round the front, out to
its side or up beside the head, only as far as it must (hands together before the chest stay together).

The others see it when the server has the library: each client is told where the working hand goes and which gesture plays,
a few small messages a second and only on change, and animates the model itself. That holds for every station at a block,
also one the server runs nothing of (a station over a block's own menu, one that lives on the client only): the server only
passes the look on. Where it cannot be (a server without the library, a held station that lives on the client only) the
player's own client still animates their model; the others see nothing of it on Minecraft 26.3, where a client can no longer
ask the game to swing its player's arm (`swing` is for the older versions).

| Field | Default | Meaning |
|---|---|---|
| `animation` | `true` | The model is animated at this station; `false` leaves it as the game holds it. |
| `self` | `"hidden"` | What the working player sees of their own model: `hidden` (nothing), `hands` (only the arms, in their skin with its sleeves, slim or wide, doing in the scene what the others see them do; each arm is there only while it works and fades out towards its shoulder, so no cut-off shoulder hangs in the picture) or `body` (the whole body, once the camera is out of its head). |
| `hide_held` | `true` | The items in the model's hands are put away while it works here: the hands are free for the station's things. Not at a held station, where the hands keep their things, but for the held item when the scene shows it itself (a node with `held`). Whatever the player has on the cursor is in the working hand for the players around: where their client shows the scene, the hand is under the one thing the scene draws there; where it shows only the model, the thing is in the fist, comes into it as it is taken and slips out of it as it is let go. |
| `walk` | see below | Walking up to the station and back. |
| `reach` | see below | How the hand gets to what the player works on. |
| `idle` | `"work"` | The pose held at the station, by name. |
| `breath` | `1` | How much the model lives while it stands there (breathing, a slow drift of the head), 0 to 4; `0` is stock-still. |
| `look` | `1` | How far the head follows what the player works on, 0 to 1. |
| `poses` | `{}` | Named poses of this scene, below. |
| `gestures` | `{}` | Named gestures of this scene, below. |
| `on` | `{}` | The gesture each action plays, below. |
| `swing` | `true` | Where nobody else can be shown the animation, a press, a take or a put swings the arm the game's own way. Does nothing on Minecraft 26.3: the game has no such request any more. |
| `grips` | `{}` | Where the hand holds the things of the scene, by node id, below. |
| `fit` | `"required"` | Where the model is animated at all. `required`: only where the station fits it: it has a place to stand at (or the player already stands within reach of the work), and the work is neither too high nor too low for its arm, risen or bowed as far as the reach allows. Elsewhere the model is left as the game holds it, and a press, a take or a put swings the arm the game's own way (`swing`). `any`: everywhere; it works from wherever the player stands, leaning and stretching as far as it can. |
| `book` | on | The model reading while the player looks into the station's book, below. |
| `fade` | `1` | How far a model fades (its alpha, 0.05 to 1; `1` never) while it stands between the camera of the player working here and what their cursor is on, or what their camera looks at, or the middle of the station (the camera's target). It comes back as soon as it is out of the way; what lies over it (armour, a cape, things in its hands) is left out while it is faded. Below `1`, `clear_view` leaves the models at this station whole: they fade this way instead. For a model the camera sees whole (`self: body`) at a station it walks round. |

### player.walk

| Field | Default | Meaning |
|---|---|---|
| `enabled` | `true` | The model walks up; `false`: it works from where the player stands. |
| `max_distance` | `4` | How far (blocks) the model may go from the player; a spot further away is not walked to. |
| `speed` | `3.4` | The quickest it walks, blocks a second. It sets off and arrives gently, so a short way is walked slowly: a step or two takes about a second. |
| `gap` | `2` | How far (pixels) from the block's side the model stands. Where a thing the hand holds (`grips`) lies beyond the block on that side, at the model's own height and in its way (a pan's handle that points at the cook), the model stands clear of it, up to 12 pixels further out, and a step to the side that brings the thing to its working hand. |
| `stand` | none | Where it stands, `[x, y, z]` in scene pixels (`y` is not used). Default: before the side of the block the camera looks from, or the side nearest to the player under a camera looking straight down. Give it for a station wider than its block. A station's seats come first: there the seat's own position is the place. |
| `beside` | `0` | Degrees (-180 to 180) its place is turned round the block's middle from the side the camera looks from, positive to the camera's left: the model stands beside the view instead of in it. Under an orbiting camera the working player's own model keeps beside the view, and moves round when the camera has turned more than 40 degrees from it. |
| `round` | `0` | A round station: the model stands on a circle this many pixels round the block's middle, whatever the block's square, and walks round along it (`follow`, `beside`). `0`: before a side of the block. |
| `follow` | `false` | It walks round the station (on the circle of `round`, or the one it stands on) to each thing a gesture plays at, the short way, stands `aside` of that thing on the side it comes from, and plays the gesture there; a gesture that set it off on more than a step waits for the arrival. The click itself is done at once. Two models keep 40 degrees apart and go round each other the other way. On its way it takes small quick steps in time with the ground it covers, the working hand before its belly, its eyes on the thing: a way of more than a few steps facing the way it goes (it turns first, and to the thing as it arrives), a shorter one side-stepping with its face to the station. It settles as it stops. In the camera's way it fades (`fade`) rather than walking round. |
| `linger` | `3` | With `follow`: seconds after the last gesture before it goes back to its own place; with `stays`, after the last piece of work before it goes aside. |
| `aside` | `25` | With `follow`: degrees round the middle it stands to the side of the thing it comes from. |
| `stays` | `false` | With `follow`: it moves only for work given by code (`DiegesisClient.queueWork`); the station's own gestures play where it stands. `linger` seconds after the last piece it goes to whichever of its two places `beside` the view (either side) is nearer, and stays there (with `beside` 0 where it worked). |
| `step_back` | `0` | With `stays`: pixels it steps back from what it did after the last piece of work, still facing it (never past `round`). |
| `lively` | none | With `round`: a lively model, see [player.walk.lively](#playerwalklively). None: it walks and moves as before. |
| `away` | `false` | With `follow`: it stands past the thing on the side away from the camera instead of the side it comes from, at least `aside` degrees and further round (4 at a time, up to 80) until it is out of the camera's line to the thing, then on towards the station's edge as the camera sees it while its hand still gets to the thing (13 pixels from its middle, level); for a thing straight before the camera, the side it comes from. So it never stands before what it works on, covers as little of the station as it can and needs no `fade`. With `lively` it also turns its working shoulder to the thing, so the arm reaches straight out, clear of its head. |
| `rests` | `true` | With `stays`: after the last piece it goes to the nearer of its places `beside` the view. `false`: it stays where it did the last piece until it is given more; nothing moves it but work. |
| `sit` | none | With `stays` and `rests`: it sits down at its rest place until more work comes: `{"poses": "sit_spread*2,sit_cross", "get_up": "get_up", "out": 6, "face": 50}`. `poses`: the scene's poses it sits in (a sitting pose lowers the body with `offset` and puts the legs forward), one chosen by chance each time, in the `on.idle` list form, the same on every client. Sitting it sways a little, breathes and glances about, plays no idle gestures and reaches for nothing. When work comes it plays `get_up` (keys from the seat up; without one it stands up in 0.8 s) and then sets off. `out`: pixels further from the middle than its circle, so stretched legs keep out of the station. `face`: degrees it turns from the middle towards the camera, at most. `beside`: degrees round from the side the camera looks from where it sits, the nearer way (0: `walk.beside`), so a model sitting out wide can stay in the picture beside the station. |

### player.walk.lively

A model that walks and stands as a body does, for a station it walks round (a fir): each way bends a little off the circle,
its own; the eyes find the thing first and the body sets off after them, getting going over the first steps and slowing down
over the last, its feet where they stand; it walks in a gait that suits the way and the moment; while it waits its weight goes
from one foot to the other, it glances about and now and then stands another way; one pose flows into the next. `{}` turns it
on with the defaults.

| Field | Default | Meaning |
|---|---|---|
| `wander` | `5` | How far (pixels) a way bends off the circle at the most, more on longer ways, little into the station, outwards on a stroll; the same on every client. |
| `notice` | `0.25` | Seconds the eyes are on a new piece of work before the body sets off from a stand. |
| `pause` | `0.35` | The share of longer strolls that stop half way for a look up the station. |
| `shift` | `4` | Seconds, about, between two shifts of its weight from one foot to the other while it stands (the body tilts over it, the other knee eases); `0`: none. |
| `glance` | `0.4` | The share of those shifts that come with a glance about: up the station, at whoever looks on, round it. |
| `flow` | `0.35` | Seconds, about, the body takes from one pose to the next, on a spring that sets off gently; also the least a gesture takes to come and to go, and a gesture with `then` passes into the next instead of going back to the stance between. The beats of a gesture go over it as quick as they are. |
| `stances` | `""` | Poses it stands in while it waits, one after another every 7 to 14 seconds, each flowing into the next, apart by commas, each may be weighted (`merry*2,calm`); each client its own. Empty: always `idle`. |
| `work` | `walk` | The gait to a piece of work. Every gait field takes several apart by commas, each may be weighted (`walk*2,shuffle`). |
| `near` | `shuffle` | The gait of a way of a step or two. |
| `done` | `skip` | The gait to its place after the last piece of work. |
| `stroll` | `amble` | The gait of an idle stroll (`stroll` of a gesture). |
| `back` | `back` | The gait of the steps back after work (`step_back`). |
| `gaits` | `{}` | The scene's own gaits by name, beside and over the built-in ones. |

Built-in gaits: `walk` (even steps), `shuffle` (small quick steps), `skip` (bouncy, a hop now and then), `amble` (slow, hands
behind the back, pose `amble`), `tiptoe` (careful, on its toes, pose `careful`), `side` (side steps, face to the station),
`back` (small steps backwards). A gait's fields:

| Field | Default | Meaning |
|---|---|---|
| `speed` | `1` | Its top pace, times a calm walk (about 1.6 blocks a second at the default `walk.speed`), 0.1 to 3. |
| `swing` | `26` | Degrees the legs swing at the top pace, 2 to 60; a step is as long as they swing, shorter while it gets going and slows down. |
| `bounce` | `0.6` | Pixels the body rises as the legs pass each other. |
| `dip` | `0.6` | How far (0 to 1) the knees give as the legs part. |
| `arms` | `0.6` | How far the free arms swing against the legs, times the legs; on springs, so they lag and go on a moment after it stops. |
| `lean` | `3` | Degrees the body leans forward while it walks (back on steps backwards). |
| `sway` | `3` | Degrees the body sways onto the foot it stands on. |
| `toes` | `0` | Pixels it walks up on its toes. |
| `hops` | `0` | The share of steps that are a little hop. |
| `head` | `2` | Degrees the head bobs with the steps; on a spring, with a small nod as it stops. |
| `side` | `false` | It side-steps with its face to the station instead of turning the way it goes. |
| `pose` | none | A pose it goes into while it walks and out of as it stops. |

### player.reach

The hand goes to the thing carried, the node a drag or stroke holds, or the point of the node under the cursor; with none of
them it rests, after staying a moment where it last worked, so it does not drop to the model's side between two things. A
node with a [grip](#grips) is taken by that point of it. A carried node without one is held by the point the cursor carries
it by (`grabbable.grip`), a stroked or dragged one is touched where the cursor touches it and, once the cursor has left it,
where it was last touched.

A model that rose to its work stays up: through one action (a thing in the hand, a gesture that lasts) it never comes down,
and between two things neither; it steps down only when what it reaches for has needed less height for a while. A reach
that would lift it less than about three pixels leaves it on the ground.

| Field | Default | Meaning |
|---|---|---|
| `arm` | `"main"` | Which hand works: `main` (the player's main hand), `off`, `right`, `left`. At a held station it is the hand that does not hold the item. |
| `min_stretch` | `0.75` | The shortest the arm gets, 1 being its own length, for things nearer than the arm is long. |
| `max_stretch` | `1.35` | The longest it gets; beyond that the hand points at the thing. |
| `lean` | `28` | The most (degrees) the torso leans towards a thing out of reach. |
| `twist` | `25` | The most (degrees) the torso turns towards a thing to the side. |
| `lift` | `1.5` | How far (pixels) above the thing the hand stays, so it never goes into it. |
| `rise` | `10` | The most (pixels) the whole model rises off the ground, as on tiptoe: for a thing too high for the arm, to bring the arm down into a thing (a pot) from above instead of through its wall, and to keep a raised arm out of the face. Solid blocks round the station are found by themselves. `0` keeps the feet down. Not on a seat or at a held station, not for a model whose idle pose sits or crouches (`offset` 2 pixels down or more), and not for a thing below its hips. |
| `stool` | `true` | A small wooden stool stands under the risen model, as high as it is off the ground: it stands on something it put there instead of hanging in the air. With `tiptoe`, only for a thing out of reach on tiptoe and with the hop. |
| `tiptoe` | `0` | Pixels (up to 4) the model rises on tiptoe on one leg, the other leg lifted back and the free arm out for balance, for a thing its arm does not reach standing flat; `0`: it rises flat-footed, as before. Things the arm reaches standing are reached standing. |
| `hop` | `0` | With `tiptoe`: pixels more it hops up for a thing still out of reach, the top of the hop at the gesture's `touch`. |
| `strain` | none | With `tiptoe`: a thing the arm does not get to standing reads as straining for it: `{"gesture": "place_high", "toes": 0.9, "lift": 0.5, "first": 0.55, "tilt": 8, "settle": 5}`, all timed from the work gesture's `touch`. It looks up flat-footed, goes up onto the toes of both feet `toes` seconds before the touch, lifts the other leg back and puts the free arm out `lift` seconds before it, stretches once with `first` of the hop and falls short, sinks a little and gets there on a second, higher stretch at the touch, the body leaning `tilt` degrees to the reaching hand and a little unsteady; it holds there a moment, comes down off its toes and bows `settle` degrees, feet a little apart. `gesture`: the scene's gesture played instead of the work's when the thing is out of reach standing (keys with the head up and the hand ready, a later `touch`), so the strain has time; it counts as the work's gesture (the work is done at its touch). |
| `arc` | `5` | The most (pixels) the hand lifts on its way to a thing some way off, so it comes down onto it and up out of it instead of sliding straight in. `0`: the straight way. |
| `speed` | `1` | How quickly the hand follows: `1` is the library's pace, `2` twice as quick. |
| `rest_right` | none | Where the right hand rests while it does not work, `[x, y, z]` in scene pixels (a hand on the table's edge). Default: the arm hangs as the idle pose says. |
| `rest_left` | none | The same for the left hand. |
| `tool` | see below | How a tool is held: `{"enabled": true, "tilt": 15, "swing": 5, "scale": 1}`. A tool the player works with (what the game knows as a tool on the cursor, or what the station's code puts into the hand with `StationView.setHandItem`) is in the model's fist, held by the handle, for the players around, instead of a small thing over the scene where the cursor is. `tilt`: degrees its tip is tipped down from the way a hanging arm holds it, whatever the arm does, so a blade points at the work. `swing`: degrees more for each pixel a gesture brings the hand down (the `cut` gesture: a chop). `scale`: its size, 1 being the game's own. `enabled: false` carries a tool as any other thing. `hold_items: true` (default `false`): everything else the cursor carries over the scene is in the fist too, as it is (not tipped), and not drawn over the scene: the player sees it in their own model's hand (`self: body`), those around in theirs; a preview the station draws itself still shows where it goes. |

### Grips

A grip says where on a thing the model's hand holds it: a point of a node, in the node's own pixels, which goes with the node
as it moves, turns and is animated. While the player holds or works that node (carries it, strokes it, drags or turns its
control, pushes it) the hand is on that point, wherever the cursor is: the cursor moves the thing, the hand goes with the
thing. A ladle whose bowl follows the cursor round the pot is held by the top of its handle; without a grip the hand would be
down in the pot, where the cursor is. A cursor that is only over the node brings the hand to its grip, ready to take it.

`grips` maps a node's id to its grip: `[x, y, z]`, or an object.

| Field | Default | Meaning |
|---|---|---|
| `at` | required | Where the working hand holds the node, in the node's own pixels (as its `collider` is written). |
| `other` | none | Where the other hand holds it too: a rolling pin by both ends, a heavy lid by both sides. |
| `when` | `"worked"` | `worked`: while the player works the node, or the station's code asks for it. `shown`: whenever the node is shown, for a tool the station brings in by itself (a hammer that is only there while it strikes). |

```json
"player": {
  "grips": {
    "ladle": [4.6, 15.5, 0],
    "hammer": {"at": [0, 7, 12], "when": "shown"},
    "pin": {"at": [-6, 1, 0], "other": [6, 1, 0]}
  }
}
```

A hand on a grip keeps to it: the gesture of the action still gives the body its pose, but does not move the hand off the
thing. For a tool the station's own code moves, `StationView.holdNode("hammer")` puts the node into the hand, by its grip or,
when the scene names none, by its own place, until `releaseNode()`; a hidden node is held once it shows. The players around
see the hand on the thing as their own client draws it; where a client does not show the scene (a station over a block's
own menu, seen by another player) the hand is where the working player's own client has it.

### Reading

While the player looks into the station's book of recipes (their cursor is on it), their model reads too: the working hand
takes a book out at the belt, both hands hold it open before the chest, the head goes down into it and a page is turned now
and then; when the player turns back to their work it shuts the book and puts it away, quicker when the hand is wanted.
Everyone around sees it; the reader's own hands (`self: hands`) leave the scene meanwhile, since the book they read is the
station's. A scene whose book is the node `book_open`, as the library's own `Book` is, needs to say nothing.

| Field | Default | Meaning |
|---|---|---|
| `enabled` | `true` | The model reads; `false` leaves it as it stands while the player reads, its hand at rest. |
| `nodes` | `["book_open"]` | The nodes of the scene that are the book, by id: the cursor on one of them is the player reading. |
| `texture` | the game's book | The texture the model's book is drawn in, laid out as the game's enchanting table book. |
| `size` | `1` | How big the book in the model's hands is. |
| `linger` | `0.9` | Seconds the model goes on reading once the cursor has left the book: crossing from the book to the scene and back does not put it away. On a thing of the scene the reading ends after a third of a second. |
| `pose` | `"read"` | The pose it reads in. |

```json
"player": {"book": {"nodes": ["book_open", "notes"], "linger": 1.5}}
```

For a book or a panel of the station's own that is no node of the scene, `StationView.setReading(true)` and
`setReading(false)` say when the player reads.

### Poses

A pose is a stance in degrees, written for a right-handed player; a left-handed one gets the mirror image. It only says how the
model holds itself: the reach is solved on top of it, so a hand that reaches ignores its arm's angles. Built in: `stand` (the
game's own), `work` (a slight lean over the table), `lean` (bent over the work, the free hand propped ahead), `pour` (the head
tilted to watch a stream), `proud` (straightened up, a hand on the hip), `read` (over a book held in both hands). A pose of
the scene under one of these names replaces it. The body goes from one pose to the next softly, and an arm that only one of
them holds is taken up or let go as softly.

| Field | Default | Meaning |
|---|---|---|
| `head` | `[0, 0, 0]` | `[nod, turn, tilt]` added to the head's look: down, to the right, to the right shoulder. |
| `body` | `[0, 0, 0]` | `[lean, twist, tilt]` of the torso about the hips: forward, to the right, to the right. |
| `right_arm`, `left_arm` | as the game holds it | `[raise, out, twist]` of the arm while it does not reach: raised forward (`90` points ahead, `180` up), spread away from the body, turned about itself. The spread turns about the axis from the back to the front after the raise: an arm raised past `90` spreads with a negative `out` (`[160, -25, 0]` is a V over the head; `[160, 25, 0]` would cross over it). Hands come together before the body by `twist` (`[70, 0, -45]`). |
| `right_leg`, `left_leg` | `[0, 0, 0]` | `[raise, out, twist]` of the leg, added to the game's own. |
| `offset` | `[0, 0, 0]` | Pixels the whole model is moved by: to its right, up, forward. |

### Gestures

A gesture is a small motion of the working hand about what it reaches for. Built in: `press`, `take` (a dip and back), `place`
(a thing let go over its place: a little lift, down, and away),
`pour`, `turn`, `stir`, `work` (a small scrub), `chop`, `cut` (a blade brought down once and lifted), `knead` (both hands), `shake`, `wave`, `from_pocket` and `to_pocket`
(the hand goes to the model's hip and back). A gesture of the scene under one of these names replaces it.

| Field | Default | Meaning |
|---|---|---|
| `seconds` | `0.35` | How long one play takes: the hand goes out to `move` and comes back, softly both ways. |
| `hold` | `false` | Runs for as long as what started it lasts (a pour, a drag, a stroke) instead of once: the hand stays out at `move`. |
| `move` | `[0, 0, 0]` | Pixels from the reach target to the gesture's far point, in the scene's own directions (`y` up): `[0, -2.5, 0]` is a press down. |
| `circle` | `0` | Radius (pixels) of a level circle the hand draws there, once every `period`. |
| `bob` | `0` | How far (pixels) the hand goes up and down there, once every `period`. |
| `period` | `0.8` | Seconds one circle or one bob takes. |
| `pose` | none | A pose blended in while the gesture plays. |
| `both_hands` | `false` | The other hand works beside the working one, in the other half of the beat. |
| `pocket` | `false` | The hand goes to the model's own hip, as into a pocket, and back to its work, instead of moving about what it reaches for; `move`, `circle` and `bob` are not used. What the player carries appears in the hand, or is gone from it, at the hip. |
| `touch` | `0.5` | Where in one play (0 to 1) the hand gets there, for work queued from code (`DiegesisClient.queueWork`): the station is told then. |
| `beats` | `0` | How many times `beat_pose` comes and goes over `pose` while the gesture plays: claps, nods, hops (a pose's `offset` up). |
| `beat_pose` | none | The pose of the beats. |
| `ease` | `0` | Seconds the gesture's pose takes to come in and to go out, softly, holding between; `0`: the library's quick stroke. |
| `then` | none | A gesture played right after this one ends (not after a piece of work's gesture): small scenes like "claps, then looks the tree over". |
| `rest` | `-1` | Played as an idle gesture (`on.idle`): seconds of standing still after it (and what it leads to) ends before the next; `-1`: the library's 3 to 6 s. |
| `keys` | `[]` | The gesture played as keys instead: see below. |
| `stroll` | `0` | Played as an idle gesture where the model `walk.stays` round a round station: first it strolls round to a new place, at most this many degrees further round than its `beside` place, never nearer the camera, now and then to the other side behind the station; the same place on every client. |

A gesture with `keys` is timed as an animator times one: a small move away before the move (anticipation), a little past the
goal and back, a slow settle. Each key says where the body and the hand are at a share of `seconds`; between two keys they go
the way the later key's `ease` says. The gesture starts and ends in the stance the model holds; `move`, `pose`, `beats` and
`ease` are not used.

```json
"place": {"seconds": 1.3, "touch": 0.5, "keys": [
  {"at": 0.2, "pose": "hang_ready", "move": [0, -2.5, 0], "ease": "out"},
  {"at": 0.48, "pose": "hang_in", "move": [0, 0.6, 0], "ease": "out"},
  {"at": 0.62, "pose": "hang_in"},
  {"at": 0.82, "pose": "hang_proud", "move": [0, -1.8, 0], "ease": "out"}]}
```

| Key field | Default | Meaning |
|---|---|---|
| `at` | `0` | When, as a share of the gesture, 0 to 1. |
| `pose` | none | The pose at this key; none: the stance. |
| `move` | `[0, 0, 0]` | Pixels from the reach target to the hand at this key, in the scene's own directions. |
| `ease` | `smooth` | How it comes here from the key before: `smooth` (slow out and in), `in` (slow away, quick here), `out` (quick away, slow here), `linear`, `back` (a little past this key and back), `hold` (stays, then is here at once). |

### on

Which gesture an action plays: a key is an action, or `"<action>@<node id>"` for one node; the value is a gesture's name, or
`"none"`. What is not written plays its default.

| Action | When | Default |
|---|---|---|
| `click` | A node without a role was clicked. | `press` |
| `press` | A button control was pressed. | `press` |
| `grab` | A node was picked up. | `take` |
| `release` | A carried node was let go. | `place` |
| `take` | A stack was taken from a slot or an output. | `take` |
| `place` | A stack was put into a slot or put down on a surface. | `place` |
| `pour` | A vessel pours; lasts as long as it does. | `pour` |
| `turn` | A control is being moved; lasts as long as it is. | `turn` |
| `stroke` | A stroke on a node with `strokes`; lasts while the button is held. | `work` |
| `shake` | A carried node was shaken once. | `shake` |
| `pocket_out` | A stack was taken out of the player's own inventory: the model takes it out of its pocket. | `from_pocket` |
| `pocket_in` | A stack was put away into the player's own inventory: the model puts it into its pocket. | `to_pocket` |
| `idle` | Now and then (every 1.6 to 4 seconds) while the model stands with nothing to do. Several gestures apart by commas: one of them each time, by chance, never the same twice running; `name*2` makes one twice as likely. A gesture that holds is not played. | `none` |
| `done` | After the last piece of work given by code (`DiegesisClient.queueWork`), once the model stands where it stays (`walk.stays`), facing what it did. Several as for `idle`; each client chooses for itself. `none` in the list plays nothing that time and may come again: `none*6,clap*2,cheer` is glad about one time in three. | `none` |

The pocket gestures need not keep time with the clicks: one that would start before the last has got going is left out.
The hand goes to a thing only when the player takes, carries, puts, holds or works it, and while a gesture plays there: a
pointer that only moves over the scene leaves the model at rest.

```json
"player": {
  "idle": "lean",
  "walk": {"stand": [8, 0, -6]},
  "reach": {"rest_left": [3, 16, 1]},
  "poses": {"watch": {"head": [8, 0, 10], "body": [4, 0, 3]}},
  "gestures": {
    "hammer": {"seconds": 0.45, "move": [0, -4, 0], "pose": "watch"},
    "stir": {"hold": true, "circle": 4.5, "period": 1.2}
  },
  "on": {"stroke@spoon": "stir", "click@anvil": "hammer", "click": "none"}
}
```

From a station's code, `StationView.playGesture("hammer")` plays a gesture by name for what only the code knows (the third
blow of three); a gesture that lasts runs until `stopGesture()`. In a scene built in code: `SceneDefinition.Builder.player(
PlayerOptions.builder()...build())`, with `PlayerPose.builder()`, `PlayerGesture.once(...)` / `held(...)` and
`PlayerOptions.Builder.grip("ladle", PlayerGrip.at(4.6F, 15.5F, 0.0F))`.

Work the model does by itself, after the click that asked for it: `DiegesisClient.queueWork(pos, playerUuid, new ModelWork(
point, "place", stack, distance, hand -> ...))` gives the model of that player at that station a piece of work. It carries
`stack` in its hand (an empty stack: nothing), walks to `point` (scene pixels) as for any thing it works on, standing
`distance` pixels from the middle of a round station (`0`: its `walk.round`), plays the gesture, and at the gesture's
`touch` lets go of the thing and calls back with where its hand is (world). Pieces given while it works wait their turn, and
the model hurries a little while more wait. The callback comes once, on the client thread: with `null` when the model never
gets there (the player left the station or went out of sight), so the station shows the result then. False from
`queueWork` means no model works there on this client: show the result at once. Every client queues the work for the
player it saw do it (the local player's own click, or the station's message about another player's), so all see the same.
While the model has work the station's own gestures wait and its middle does not fade it. `DiegesisClient.cancelWork(pos,
playerUuid, work)` calls a piece off (the thing was taken back before the hand got there): waiting its turn it is dropped,
under way the model stops before its touch and the thing leaves its hand; the callback comes at once with `null`.

Other mods: the stance is laid over the model as the game and other mods posed it, so a mod that poses the model's own parts
(Not Enough Animations) keeps working under it. Animations that Player Animation Library plays on a player (a walk and an
idle that never stop, an emote, an attack) are left out of that player's model from the moment it sets off for a station till
it is back with its player. A mod that draws the player with a model of its own

## feedback

How the scene answers what the player does. Nothing changes by default; every field is optional.

| Field | Default | Meaning |
|---|---|---|
| `sounds` | `{}` | The library's own sounds at this station, by name: `pick_up`, `put_down`, `grab`, `set_down`, `toggle`, `button`, `detent`, `pour`, `landing`. Each is a sound id (`"mymod:station.clink"`), `false` for silence, or `{"id": ..., "volume": 0.5, "pitch": 1.2}`, where `volume` and `pitch` multiply what the library plays (a hard landing still sounds louder, a fuller vessel higher) and `id` may be left out to keep the sound. A missing name sounds as it is; `interface.sounds: false` still silences them all. A node's own `feedback.sounds` (`grab`, `set_down`, `toggle`, `button`, `detent`, `pour`) wins over the scene's. |
| `reactions` | `[]` | Effects played when something happens, below. |
| `impact_min_speed` | `12` | How fast (pixels a second) placed things must knock together for an `impact`. |

```json
"feedback": {
  "sounds": {"put_down": "mymod:station.clink", "landing": false, "grab": {"pitch": 1.3}},
  "reactions": [
    {"on": "contact", "other": "grindstone", "min_speed": 20, "steps": [
      {"type": "particles", "style": "diegesis:spark", "count": 6, "at": "point"},
      {"type": "sound", "id": "minecraft:block.grindstone.use", "volume": 0.3, "pitch_by_speed": 0.2}]},
    {"on": "impact", "min_speed": 30, "effect": "mymod:clatter", "shared": true}]
}
```

### feedback.reactions

A reaction plays an effect when an event happens in the scene, before the behaviour's `onEvent`, at the event's node (at
the other node for the stack in the hand, which has none). It is only the look: it never changes the station's state. It is seen by the local player, and with `shared` by everyone near the station.

| Field | Default | Meaning |
|---|---|---|
| `on` | required | The event, below. |
| `node` | any | Only for this node: the one held, clicked, landed, or a control's node. |
| `other` | any | Only when the other node is this one: what was touched, poured into, landed on. |
| `mark` | any | Only when the other node carries this mark (`contact`, `exposed`, `unexposed`). |
| `min_speed` | `0` | Only at this speed or faster, pixels a second (events with a speed). |
| `effect` | none | An effect id: an effect file, one registered in code, or a particle style (a burst). |
| `steps` | none | The effect written out here instead of `effect`: a list of steps, below. |
| `cooldown` | `0.1` | Seconds before it plays again. |
| `shared` | `false` | Everyone near the station sees it too, through the server (at most 10 a second). Needs `effect`: the others play it from their own files. |

| `on` | When | `node` / `other` |
|---|---|---|
| `click` | A node without a role was clicked. | the node |
| `grab`, `release` | A grabbable was picked up, let go. | it / the node under it |
| `contact`, `contact_end` | A carried node started, stopped touching another. Speed: how fast it moved. | it / the touched node |
| `pour`, `pour_end` | A held vessel started, stopped pouring. | it / the vessel poured into |
| `control`, `button` | A control was moved, a button pressed. | the control's node |
| `impact` | Placed things knocked together, or into a wall (`placing.physics`). Speed: how hard; point: where. | the moving one / the one hit (none for a wall) |
| `landed` | A placed thing came to rest where it was put. Speed: how hard it landed. | it / what it landed on |
| `fell_off` | A placed thing fell off its surfaces. | it |
| `stream_landed` | A stream of liquid reached where it lands. Point: where. | the vessel it came from (none for code's streams) / the node it fills |
| `submerge`, `emerge` | A carried node went under a liquid's surface, came out again. | it / the tank's node |
| `item_contact`, `item_contact_end` | The stack in the hand started, stopped touching a trigger or marked node. Speed: how fast it moved. | none / the node |
| `exposed`, `unexposed` | A carried node or the stack in the hand started touching a node with a mark, left the last one with that mark. | it (none for the stack) / the marked node |

### Effect steps

An effect is a list of steps, written in a reaction's `steps` or in an effect file
(`assets/<namespace>/diegesis/effects/<path>.json`, `{"steps": [...]}`; its id plays it anywhere an effect id is taken). Each
step has a `type` and `at`: `node` (default: the effect's node), `other` (the event's other node) or `point` (where the event
happened; the node without one).

| `type` | Fields | Does |
|---|---|---|
| `particles` | `style` (required), `count` (`8`), `color`, `core_color`, `where` (`place`, `in_liquid`, `on_liquid`, `liquid_edge`), `offset` (`[0,0,0]`), `velocity`, `spread` (`0.4`) | A burst of scene particles. The liquid kinds need a node with a tank. Without `velocity`, falling kinds burst up a little and light ones drift. |
| `sound` | `id` (required), `volume` (`1`), `pitch` (`1`), `pitch_by_speed` (`0`) | A sound; `pitch_by_speed` raises it per 100 pixels a second of the event's speed. |
| `light` | `level` (`15`), `seconds` (`0.4`) | The node's own `light` flashes up and fades back. A node without `light` has nothing to flash. |
| `shake` | `pixels` (`0.3`), `seconds` (`0.3`) | The node shakes, calming down. |
| `emit` | `seconds` (`1`) | The node's own `emitter` runs for a while, also when it is switched off. |
| `ripple` | `strength` (`0.5`) | Ripples over the node's liquid, from the event's point when it has one. |
| `entity_sound` | `voice` (`ambient`, `hurt`), `id`, `volume` (`1`), `pitch` (`1`) | At an entity station: a sound of the entity's own at the entity, in its own voice (a calf higher than a cow); `id` plays that sound in its voice instead. |
| `entity_event` | `event` (`hearts`, `happy`, `angry`, `smoke`, `eat`, `shake`) or `id`, `count` (`7`) | At an entity station: what the game itself shows at the entity: particles of love, joy, anger or a failed taming, a sheep grazing (`eat`), a wolf shaking off water (`shake`); `id` is any other entity event of the game by its number. |
| `entity_gesture` | `gesture` | At an entity station: plays the gesture on the entity's own model (see [entity](#entity)) in place of the one playing; `stop` ends it. |

Steps that act on the entity have no `at`. With `shared` the players around see them; at a client-only station the
library sends them through the entity instead, to everyone near it who has the library (when the server has it too).

### Marks

A node's `feedback.marks` say what touching it means: `diegesis:fire`, `diegesis:hot`, `diegesis:wet`, `diegesis:sharp` or
any id of your own. A tank's node holding liquid is `diegesis:wet` and its liquid's id (`minecraft:lava`) by itself. Marks are
labels: nothing burns or gets wet unless the station's logic says so. A carried node or the stack in the hand touching a marked
node gives `SceneEvent.Exposed`; the behaviour sends an action and the logic decides what it means:

```json
{"id": "burner_flame", "collider": {"from": [7, 9, 7], "to": [9, 12, 9]}, "trigger": true,
 "feedback": {"marks": ["diegesis:fire"]}}
```

## entity

What the entity of an [entity station](stations.md#entity-stations) does while players work at it. Every field is optional;
a block or held station ignores it.

| Field | Default | Meaning |
|---|---|---|
| `look` | `held` | What its head follows: `held`, what a player holds out to it (a thing carried in the scene, the stack on the cursor) as it moves, else the player; `player`, the player who works at it; `ahead`, straight ahead; `free`, where the game turns it (the player, at a station that holds it still). The head turns as far as a head turns from the body, and eases there. |
| `idle` | none | A gesture played over and over while the station is open and no other plays: `"wag"`. |
| `gestures` | `{}` | The scene's own gestures by name, beside the library's (below); one of the same name wins. |

A gesture moves parts of the entity's own model, found by the names the game gives them (`head`, `body`, `tail` of a wolf,
`tail1` of a cat, `right_front_leg`...), over what the game's own animation does with them. A part the model lacks is left
out, so one gesture serves many animals. Layers with a model of their own (a sheep's wool, a cat's collar) move with it.

| Field | Default | Meaning |
|---|---|---|
| `seconds` | `1` | How long one play lasts. |
| `loop` | `false` | Plays again from the start until it is stopped. |
| `fade` | `0.2` | Seconds it takes to come in and to go back. |
| `parts` | `{}` | By part name: `rotate` and `move`, each a list of keys `[time, x, y, z]`. `rotate` is degrees about the part's own axes (x tips it forward and down, y turns it to the side, z rolls it), `move` is pixels (y up). Between keys it eases; before the first and after the last it stays there. |

The library's gestures: `wag` (the tail, looping), `tilt` (the head to one side, a dog's question), `nod`, `shake_head`,
`nuzzle` (the head pushed up into a hand), `chew`, `paw` (a front paw given), `rub` (body and head leaned and rubbed to one
side, a cat at a leg), `perk` (the head up, alert). Play one with an `entity_gesture` step or from code
(`StationView.playEntityGesture`).

```json
"entity": {
  "look": "held",
  "idle": "wag",
  "gestures": {
    "beg": {"seconds": 1.2, "parts": {
      "head": {"rotate": [[0, 0, 0, 0], [0.3, -12, 0, 18], [0.9, -12, 0, 18], [1.2, 0, 0, 0]]},
      "right_front_leg": {"rotate": [[0, 0, 0, 0], [0.3, -50, 0, 0], [0.9, -50, 0, 0], [1.2, 0, 0, 0]]}}}
  }
},
"feedback": {"reactions": [
  {"on": "button", "node": "pet", "steps": [
    {"type": "entity_gesture", "gesture": "tilt"}, {"type": "entity_event", "event": "hearts"}, {"type": "entity_sound"}]}
]}
```

## on_hand

In VR with tracked hands a held station is worked by hand: no camera flight, no cursor. Without this block its scene hangs in
the air before the player, where it was opened. With it the scene lies on the hand that holds the item, turns with the wrist and
goes along when the player walks; the other hand does the work. Nothing of it is used with the mouse or in seated VR.

| Field | Default | Meaning |
|---|---|---|
| `at` | `[8, 8, 8]` | The scene point that lies in the palm: where the fist holds the thing. |
| `rotation` | `[0, 0, 0]` | Degrees the scene is turned against the hand, as a node's `rotation`. Unturned, the scene's front (-Z) looks the way the hand points and its top (+Y) is the back of the hand. |
| `size` | `1` | How big 16 scene pixels are in the hand, in blocks (0.01 to 16). The VR mod's world scale comes on top. |
| `ease` | `0` | Seconds (0 to 2) the scene takes to come after the hand. 0: rigid, for a tool. 0.1: a hand's tremble is taken out, for a book. |

```json
"on_hand": {"at": [10, 7, 9], "rotation": [90, 0, 135], "size": 1.4}
```

A rod drawn as an item stands in the scene upright with its tip to the top right; this lays it along the hand. A station's code
can give the same values live: [client.md](client.md#held-stations-by-tracked-hands).

## Meshes

A visual can be any polygon model, not only Blockbench cubes: export OBJ from Blender (or any 3D tool), put it at
`assets/<namespace>/diegesis/meshes/<path>.obj` with one unit per pixel, and name it with a texture of the block atlas:

```json
"visual": {"mesh": "mymod:chess/king", "texture": "mymod:block/chess/white_king"}
```

- `v`, `vt`, `vn` and `f` are read (triangles, quads, larger polygons); materials and groups are ignored, one mesh has one
  texture. Normals are used as they are, so smooth shading comes through; without `vn` faces are flat.
- A texture under `textures/block/` is in the block atlas by itself. UVs stay inside the sprite: no tiling.
- The default `anchor` is the file's own origin. Keep the model's base at y 0 and the object stands on the node's `pos`.
- The same file can take any texture: white and black chess pieces are one mesh each, two sprites.
- Tint, `translucent`, `emissive`, `glass`, `double_sided`, shadows and the hover outline work as on block models.
- Keep them small: a mesh is drawn every frame, 100 to 300 faces per object is plenty.
- Objects close together, seen at an angle: `"precise": true` on the node hits the mesh's own polygons, so a box round one
  object does not catch a click meant for the one behind it. The `collider` stays the first, rough test.

## Repeating a node

`repeat` lays a node out on a grid: the 64 squares of a board are one entry. Each cell is the node `step` further on, with
the id `<id>_0`, `<id>_1`... (x counts fastest, then y, then z; child nodes get the same ending):

```json
{"id": "mark", "pos": [26.5, 14.7, 5.5], "repeat": {"count": [8, 1, 8], "step": [-3, 0, 3]}, "pickable": false, "hidden": true}
```

## Views from seats

A station with seats (see [Stations](stations.md#seats)) gives each its own view. Whoever holds no seat, or a seat without
a shot, sees `position` and `target`:

```json
"camera": {
  "position": [54, 44, 16], "target": [16, 14, 16],
  "seats": {
    "white": {"position": [16, 47, -13], "target": [16, 14, 13.5], "fov": 40},
    "black": {"position": [16, 47, 45], "target": [16, 14, 18.5], "fov": 40}
  }
}
```

## placing

Free placing: the player puts items down anywhere on the scene's surfaces, turned and sized as they like, and they stay there
for everyone to see. It shows a slot group with `placed()` rules; every item of the group is an object of the scene, so the
file has no node per item.

```json
"placing": {
  "group": "items",
  "item_size": 6,
  "surfaces": [
    {"from": [2, 2.5], "to": [30, 14.5], "height": 12, "clearance": 8, "aim_height": 7, "wall": 15}
  ]
}
```

| Field | Default | Meaning |
|---|---|---|
| `group` | required | The slot group that holds the items. |
| `surfaces` | required | Where they can stand, see below. |
| `item_size` | 6 | Pixels the longest side of an item measures at size 1. |
| `turn_step` | 15 | Degrees of one notch of the wheel. |
| `scale_range` | [0.5, 1.5] | The sizes a player can give an item, as factors of `item_size`. |
| `scale_step` | 0.1 | What one notch of the wheel changes the size by. |
| `turn_speed` | 1.2 | Degrees an item turns per GUI pixel of a drag. |
| `stacking` | true | Items can stand on each other; what stood on an item comes down when it is taken away. |
| `block_models` | true | A block item with a flat icon (a lantern, a torch, a flower pot) stands there as the block; one whose block model draws nothing (it is drawn by a block entity renderer) keeps its icon. |
| `item_light` | true | Items of blocks that give light shine on the scene, candles and torches burn. |
| `light_radius` | 11 | How far their light reaches, in pixels. |
| `light_color` | `#C0FFC888` | Colour of the pool of light they throw; alpha is its strength. |
| `shadows` | true | Items cast their shape on what they stand on. |
| `snap` | 0.25 | Positions are rounded to this many pixels; 0 keeps them as they are. |
| `preview_color` | `#A0FFFFFF` | Colour of the see-through copy that shows where the item in the hand would stand. |
| `counts` | `"never"` | When the count of a stack of more than one is written at its foot, facing the front: `always`, `hover` (while the cursor is on it), `never`. For places that keep whole stacks, such as the shelves of a cupboard. |
| `physics` | none | Items fall, tip over and push each other, see below. Without it they stand exactly as they are put. |
| `hover_lift` | `0` | Pixels an item rises while the cursor is on it. 0 keeps it still; the outline says what the cursor is on. |
| `frame_pose` | `false` | Every item stands as an item frame shows it. By default an item with a 3D model (a can, a jar, a bottle) stands as it is modelled, upright, where a frame would lay it on its back to face out of the wall; flat icons stand as in a frame either way. |
| `stack_low` | `0.45` | An item lower than this share of `item_size` is all top: pointed at anywhere, the stack in the hand goes on it (a lying book, a plate). |
| `stack_from` | `0.5` | Of a taller item, the share of its height from its foot up from which pointing at it means on top of it; lower, the stack goes in front of it. |
| `stack_snap` | `0.3` | Put on a wider thing, the stack in the hand goes where the cursor points on its top; within this share of that thing's half size from its middle (each way) it goes to the exact middle, so same things pile up neatly. 1: always the middle. |
| `stack_edge` | `0` | How far in from the edge of what it goes on the middle of the stack in the hand stays, as a share of its own half size: 0 lets its middle reach the edge, no further; 0.5 keeps half of it over the top. |
| `stack_align` | `12` | Degrees: a flat thing laid on a flat thing turned within this much of it (or of a quarter turn from it) takes its turn, so a pile of sheets lies square. 0: never. |
| `stack_shrink` | `0.75` | Of the size the player gave it, how small a thing put on another is made at most to fit under what is over it (never below `scale_range`). Where it does not fit at that, the mark shows it beside the pile and the pile's top gives a short nod. Taken again later, a squeezed thing has its own size back. 1: never smaller. |
| `right_puts_one` | `true` | A right click with a stack in the hand that does not move the mouse puts one of it down, as in a chest; the rest stays in the hand. Held and moved, the right button turns the stack as before. `false`: the right button only turns. |
| `turn_detents` | `90` | Degrees between the turns about the vertical a turn by hand (the right button held) settles on: square. |
| `turn_detent` | `3` | Degrees: a turn by hand let go of within this much of one of those settles onto it with a tiny turn; anywhere else it stays as it is. 0: never. The wheel keeps its `turn_step` notches. |
| `hand_snap` | `6` | Degrees: a thing put down by a tracked hand (VR) within this much of a square pose (any of its sides down, turned onto `turn_detents` about the vertical) settles onto it with a short turn; anywhere else it keeps the turn the hand gave it, on its side, standing or at a lean, and `physics` takes it from there. 0: never. |
| `grip_blend` | `12` | GUI pixels of the cursor's travel over which an item just taken goes from where it stood to under the cursor. Taken and put again without moving, it stands exactly where it stood; a drag of a placed item (with `physics`) keeps the point grabbed under the cursor, so small nudges work. 0: it jumps under the cursor at once. |
| `pick_min` | `0.75` | Pixels each side of an item's hit box measures at least for the cursor: a lying sheet seen edge-on or the tip of a slanted icon is still hit, though only where the cursor is on no item exactly. A slanted icon (a carrot, a sword) is hit on its narrow box round its pixels, not on its square. 0: the exact boxes. |

A surface:

| Field | Default | Meaning |
|---|---|---|
| `from`, `to` | required | Two corners, `[x, z]`. |
| `height` | required | Its height. |
| `clearance` | 64 | Room above it: an item that would not fit is made smaller. |
| `aim_height` | 0 | How the cursor finds a place. 0: it points at the surface itself, right for a table seen from above. A shelf seen from the front is too thin a sliver for that: with a height, the cursor points at a slope from the front edge (the side of the smaller z) up to this height over the back edge, so that low in the opening means at the front and high in the opening means at the back. |
| `wall` | none | The z of a wall behind the surface: light in the room falls on it too. |
| `open` | `[]` | With `physics`, the sides with no wall: `front` (-z), `back`, `left` (+x, the viewer's left), `right`. A thing pushed or pulled over such an edge falls off, onto a surface below or, with none there, out of the station into the player's inventory, and onto the ground in front of the station where the inventory is full. |
| `flat_rest` | `"stand"` | How a flat thing (an icon: bread, paper, a sword) is put down here unless the player turns it otherwise: `stand`, standing facing the front, right for a shelf seen from the front; `lie`, lying on its back with its top towards the far side, right for a drawer or box seen from above, where it reads whole and piles up. The stack in the hand takes the way of each surface it goes over; things that come without a place lie there too, and the same flat things go onto a pile of them first. |
| `fill` | `"back"` | Where a thing that comes without a place (shift-clicked in, brought by a hopper) is set out on this surface: `back`, from the back row to the front, each row from its middle out, to the side away from the camera first, right for a shelf; `middle`, as near the middle of the surface as there is room, then round it, nearest first, right for a plate or a turntable. |

What the player does: a stack on the cursor stands see-through where the cursor points. A click puts it down (as much of it as
a slot takes: with `maxStack(1)` one item, and the rest stays in the hand for the next place). A click on an item takes it,
with the turn and size it had; a drag moves it. The wheel turns what is in the hand or under the cursor, Shift+wheel tips it
towards the player, Control+wheel sizes it; the right button held turns it freely with the mouse. A right click without moving the mouse puts one of the stack down (`right_puts_one`, default true), the rest stays in the hand. Items settle on their lowest
point whichever way they are turned. Shift-click takes an item back into the inventory.

With tracked hands (VR) what the hand holds is what it puts down. Near the room over a surface (up to its `headroom`, else
its `clearance`) the thing in the fist takes the size and look the station gives it there, growing or shrinking over the last
few pixels on the way in. Let go of, or thrown, into that room it is put down right where it is, turned as the hand held it
(on its side, standing or at a lean; onto a square pose within `hand_snap`), and falls or tips from there as `physics` has it,
sliding on a little with the hand's way; over another thing it lands on it where it fits, pushed into one from the side it
stands beside it. Nothing snaps but the scene's own `snap`. A grip on an item takes it into the fist as it lies, where the
hand closed on it and at its size, so it can be put down again and turned without a jump. Placed items are no slots for the
hand: a thing let go at one is put down by it, never merged into it.

### placing.physics

```json
"placing": {"group": "items", "surfaces": [...], "physics": {}}
```

Things put down are solid. One let go of on its edge falls onto a side unless something holds it up; one put down where
another stands slides out of it (as a whole, so the other is not knocked over); one put on top of another stays there, and
comes down when the one below is taken away. Each item is a box the size of its model; the surface's edges are walls and its
clearance a ceiling; a flat icon drawn on the slant (a carrot, a fish) collides with the narrow box round its pixels, turned with them. Flat items (food icons) stand as they were turned and rock when bumped, as a roly-poly toy does, coming
back to that turn. The player who moves things works it out on their side and sends where everything came to rest; everyone
else sees the items glide there.

Each thing is a solid body with a weight: its size times how dense it is (a block by what it is made of: metal, stone, wood,
wool; anything else as water), and hard to turn as a solid box of that weight is. Things hit each other as such bodies do: a
stone block shoves an apple aside, an apple hardly moves the block; what hits stops dead (`bounce` gives a little back). A
thing grips what it stands on: pushed less hard than `friction` times its weight it stays where it is, pushed harder it
slides and soon stops; nothing slides on by itself.

What fits in is a matter of room, not slots. A thing put down where there is no room pushes the others as any thing does,
and what is crowded over an open edge falls out: into the inventory of the player at the station, and onto the ground in
front of the station where the inventory is full. An item that comes without a place (shift-clicked in, brought by a hopper)
stands on the first free spot, from the back of each surface to the front, made smaller where it does not fit at its size;
`StationView.hasRoomFor` says whether one more stack would fit somewhere.

The grip is exact, the body is physical. The stack in the hand is held by its top: the point held follows the cursor closely
(`carry_lag`) and alone decides where it lands. Below the grip it is a weight: it floats `hover` pixels over what is under it,
sways a little as it is carried (`swing`, at most `swing_angle`) and hangs still within `swing_calm` once the hand is still.
Carrying never disturbs what stands there: over an item it rises onto it at `climb` where the surface's `headroom` leaves
room for it on top, and where there is no room it keeps beside the item, at any speed, so it lands where it is seen. With
`hand_pushes` it is solid instead: it rises only when brought near gently, and swept in fast, or where there is no room
above, it pushes the item. Going to another surface (a shelf, a door's bin) it hops over in a short arc (`hop_time`),
touching nothing on the way. Let go of, it drops under the grip with the swing's tilt (a rigid item's tilt cut below its own
tipping angle, so the swing alone never knocks it over); with `toss` a moving hand tosses it on a little.

A pile is one thing: pointed at anywhere, the stack in the hand goes on its top, where the cursor points on that top (near
its middle on the middle, `stack_snap`), so two small things stand side by side on a big one and a pile can be fanned. A single item takes it on top where the
cursor is on its upper part (`stack_from`) or anywhere on a low thing (`stack_low`), and in front of it lower down.
Taken from a pile, a piece leaves what stood on it coming straight down by its height, still a pile.
Aimed at the top of an item, the stack in the hand goes on it, made as small as it must be to fit under the clearance (down
to `stack_shrink` of its size; smaller than that, it keeps beside the item). Put on another item, a thing stands as put
until something touches it or the item under it is moved or taken away.

Things move only when the hand means them to. The left button held on an item and moved drags it along its own surface (the
cursor past the edge keeps it there, it never drops onto a shelf behind); pressed into a wall at a slant it turns flat
against it. The right button held and moved turns it, `turn_power` times quicker than without physics. Either way the item
keeps its weight: the hand pulls it with `hand_force`, so what is in its way is pushed, tipped and knocked aside as far as
that force moves it, and what cannot give way (an item against a wall) stops it; let go of, it stays where it is (with `toss`, it slides and spins on a little).
A click without moving still takes it. Whatever is pushed, bumped or crowded over an open edge falls out (`fall_off: any`);
with `fall_off: held` only an item dragged by hand over it and let go of there does, and anything else meets the edge as a wall.

| Field | Default | Meaning |
|---|---|---|
| `gravity` | `157` | How fast things fall, pixels per second squared. 157 is the real one (9.81 m/s²) with a block a metre and 16 pixels a block; for a scene drawn at another scale, 9.81 times its pixels per metre. |
| `friction` | `0.6` | 0..1, how hard a thing grips what it stands on or touches, as a share of its weight: pushed less than that it stays put, pushed harder it slides and slows down. |
| `upright_flat` | `true` | Flat items (an icon: bread, a carrot) standing straight (within 10 degrees) stay standing and rock back when bumped; at a lean or lying they are thin rigid plates. `false`: thin rigid cards that fall over also standing straight. |
| `rock` | `25` | Degrees a flat item rocks at most when bumped; 0 keeps it rigidly upright. |
| `flat_depth` | `0` | Pixels of depth a flat item collides with at least (never under 0.2, and 0.02 more so that faces put against each other never share a plane and flicker). The physics, the stack in the hand and free spots all reckon with this one thickness. |
| `hover` | `1.5` | Pixels the stack in the hand floats over what is under it (0..8). |
| `carry_lag` | `0.035` | Seconds the point held takes to close half the way to the cursor. 0 follows at once. |
| `reach` | `4` | With `hand_pushes`, pixels around the stack in the hand within which it rises onto an item. |
| `climb` | `48` | Pixels a second the stack in the hand rises onto an item it comes near; it comes down three times as fast. |
| `swing` | `true` | The stack in the hand hangs from its top and swings as it is carried, as a weight does; `false` keeps it upright. |
| `swing_angle` | `12` | Degrees the stack in the hand swings out at most. |
| `swing_calm` | `0.15` | Seconds the swing takes to die down once the hand is still. |
| `hop_time` | `0.1` | Seconds the stack in the hand takes to hop over to another surface; 0 jumps there at once. |
| `toss` | `0` | 0..1, how much of the hand's speed a stack let go of while moving keeps (at most 24 pixels a second), and of its turning an item let go of while turned. 0 stops each where it is let go. |
| `hand_pushes` | `false` | The stack in the hand is solid: swept in fast it shoves and tips what it meets, and it rises onto items within `reach` only when brought near gently. `false`: it passes things by, rising onto them or keeping beside them. |
| `hand_force` | `40000` | How hard the hand pulls an item it drags or turns, as weight (cubic pixels times density) times pixels a second squared. An apple follows the cursor at once, a stone block comes slower, a row of them slower still, and what cannot give way (pressed against a wall) stops it: nothing is pressed into anything. |
| `turn_power` | `1.5` | How much quicker an item turns by hand with physics than `placing.turn_speed` says. |
| `fall_off` | `any` | What may go over an open edge: `any`, anything pushed, bumped or crowded there; `held`, only what the hand drags there. |
| `max_speed` | `80` | Pixels per second a thing moves at most: a push never flings it far. |
| `bounce` | `0` | 0..0.5, how much of the speed a thing hits something with it bounces back with. 0: it stops dead where it lands or hits. |
| `landing_sound` | `true` | A thing put down sounds when it touches what it lands on, and as what it is: a block with its own place sound, a flat thing a light tick, anything else lower the heavier it is; louder the faster it comes down. A thing let go of after a drag sounds only if it falls. `false`: the same sound at the click for everything. |
| `flush` | `0.3` | Pixels: put down this close to a neighbour or a wall, a thing lands touching it, with no sliver of a gap (never more than this along each way, never into anything). Kept beside an item it cannot go on, it goes to the side the cursor is nearer to, except on a shelf seen from the front (`aim_height`), where it goes in front. 0: where it was let go. |
| `flat_poses` | `"free"` | How a flat thing (an icon: bread, paper) may be turned. `free`: to any angle by the wheel (Shift+wheel tilts it in `turn_step` notches) or by hand; let go of, it rests as it falls: standing straight it stays standing and rocks back when bumped, at a lean it falls flat or leans on what is beside it, lying it does not rock and comes to rest dead flat. `two`: standing up or lying down only; Shift+wheel goes over to the other in one notch, and a turn by hand that ends between settles on the nearer. |
| `pile_rides` | `true` | A pile is one thing: what stands on an item goes along with it, standing as it stood, when the hand drags, turns (also by the wheel) or pushes that item, and falls only when the item tips over (more than 8 degrees), the pile would go through a wall, or a dragged thing hits the pile itself. Moved by the physics alone (settling in a heap, knocked by a falling thing), what stands on it comes to rest by the physics too. `false`: what stands on an item holds on by friction alone. |
| `push_out` | `12` | Pixels per second a thing put down, carried or crowded inside another glides out of it at most, without taking speed from that: nothing is flung out of a crowd. A crowd that cannot all fit (a full drawer) is left wedged after a second and comes to rest. 0: out at once. |
| `wake` | `"near"` | What a change at the station wakes. `near`: what it touches, and on from there what touched something that then moves or goes: take a thing from under a heap and what lay on it comes down, a heap elsewhere stays exactly as it is. A thing laid gently on a heap rests on it; one falling hard knocks what it hits. `all`: every item, as before 1.0.0-beta.15. |
| `fall_ease` | `0.008` | Seconds a thing moved by the physics is drawn behind where the physics has it (half the way): small, so a fall looks as fast as it is and stops dead. Things set somewhere by the server or the wheel glide as before. |

A surface's `headroom` (pixels, the `clearance` when not given) is how high over it the stack in the hand may be lifted to
pass over what stands there: more than the clearance where open air is over the surface (a drawer pulled out).

Surfaces on parts that move (a drawer, the shelves of a door) are written where the part stands at one of its ends: open,
or shut for a door that stops part way open and would turn its shelves askew. The cursor, the see-through preview and the
pool of light find them where they are now; the station's code moves
what stands on them with the part (`StationView.setSurfaceTransform`) and hides it all while it is shut away
(`setPlacingVisible`), or keeps it in sight but out of reach behind a shut glass door (`setPlacingReachable`).

The light of lights in the scene stays in the room it is in: a pool on the surface under it and on its `wall`, cut off at the
surface's edges, not through a board to the shelf below. Models drawn `lit_as_block` (the scene's copy of a cupboard) take it
too: their walls and boards brighten round a lantern standing among them, faces turned away from it stay dark, and the
surfaces stand between it and what is on their other side.

## captions

How the lines of `StationView.showCaption` look: `edge` (`top` or `bottom`), `color` (`#FFFFFFFF`), `background`
(`#80000000`; a zero alpha draws no band).

## Node templates

A node template is a node without an `id`, in `assets/<namespace>/diegesis/nodes/<path>.json`
([`schema/node.schema.json`](schema/node.schema.json)). A scene node with `"template": "<namespace>:<path>"` starts
from it and lays its own fields over it:

- objects merge field by field (`"control": {"control": "gas"}` keeps the template's control type, axis and base);
- other values replace the template's - also lists: a node's own `children` replace the template's;
- `null` removes a field of the template (`"base": null`);
- a template may start from another template; a loop is an error.

```json
{
  "visual": {"model": "mymod:diegesis/valve"},
  "control": {"type": "knob", "range": [0, -270], "base": {"model": "mymod:diegesis/valve_base"}},
  "scale": 0.5
}
```

## Debugging a scene

- **F3+B**, `/diegesis debug` or `DiegesisClient.setDebugView(true)`: hit boxes coloured by role with node ids, the
  laid-out inventory slots, the work plane, the camera target.
- **F3+T** reloads every scene and template. Watch the log for `Scene <id> (<file>) is broken: <reason>`.
- A node you cannot click is usually covered by a bigger collider in front of it (the debug view shows which).
- **Flicker**: faces that lie on each other fight for the same pixels, and a model that is clean on its own can do it in a
  scene. Check before you look: `python tools/scenes/depth_check.py` (needs numpy) puts the block's model, every node's
  model and every tank's walls in one space and lists the faces that touch. Point it at your mod with `--assets
  src/main/resources/assets`, and name the block's models in `tools/scenes/blocks.json`, a scene does not know them.

Solid parts must stay 0.05 px apart, measured in the scene, after the node's `scale`: closer ones flicker from a distance
of the station's drawing range. See-through parts need no gap from solid ones: glass may stand on the table and a liquid may
fill a sink to its walls, the see-through layer always wins. Two see-through faces in one plane are a problem again, as
their order then depends on the camera.
