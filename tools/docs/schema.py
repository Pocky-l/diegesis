"""Writes the JSON schemas of Diegesis scene and node template files, and checks them against the code.

    python tools/docs/schema.py          # write docs/schema/scene.schema.json and node.schema.json
    python tools/docs/schema.py --check  # also compare the fields with the codecs and validate the shipped files

The field descriptions below are the source; the JSON files are generated from them. When a codec in
common/src/main/java/com/pockyl/diegesis/api/scene gains, loses or renames a field, change it here too: --check fails
until both agree.
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "docs" / "schema"
BASE_URL = "https://raw.githubusercontent.com/Pocky-l/diegesis/main/docs/schema/"

# ---------------------------------------------------------------------------------------------------------------------
# Value types
# ---------------------------------------------------------------------------------------------------------------------

VEC3 = {"$ref": "#/definitions/vec3"}
XZ = {"$ref": "#/definitions/xz"}
COLOR = {"$ref": "#/definitions/color"}
ID = {"$ref": "#/definitions/resource_location"}
NODE_ID = {"$ref": "#/definitions/node_id"}
BLOCK_STATE = {"$ref": "#/definitions/block_state"}
BOX = {"$ref": "#/definitions/box"}
VISUAL = {"$ref": "#/definitions/visual"}
DISPLAY = {"type": "string", "enum": ["flat", "upright", "floating", "hidden"]}


def num(lo=None, hi=None, integer=False):
    schema = {"type": "integer" if integer else "number"}
    if lo is not None:
        schema["minimum"] = lo
    if hi is not None:
        schema["maximum"] = hi
    return schema


BOOL = {"type": "boolean"}
STRING = {"type": "string"}


def field(schema, description, default=None):
    out = dict(schema)
    out["description"] = description
    if default is not None:
        out["default"] = default
    return out


# Each object: (java file, description, {field: schema}, required fields, extra keywords)
OBJECTS = {}


def obj(name, java, description, fields, required=(), **extra):
    OBJECTS[name] = (java, description, fields, list(required), extra)


obj("scene", "SceneDefinition",
    "A Diegesis scene: what a station shows and lets the player touch. File: assets/<namespace>/diegesis/scenes/<path>.json."
    " Coordinates are Blockbench pixels (16 = one block) relative to the block's corner, for a block facing north"
    " (its front on the -Z side); the library turns the scene with the block.",
    {
        "camera": field({"$ref": "#/definitions/camera"}, "Where the camera goes while the player works here."),
        "work_plane": field(num(), "Height (pixels) of the surface carried objects and the held stack move over, usually"
                                   " the table top.", 16),
        "idle_visible": field(BOOL, "Draw the nodes while nobody works at the block (needs a block entity).", True),
        "nodes": field({"type": "array", "items": {"$ref": "#/definitions/node"}}, "The top-level nodes."),
        "inventory": field({"$ref": "#/definitions/inventory"}, "Lays the player's 36 inventory slots out in the scene"
                                                                " instead of the vanilla panel on the screen."),
        "interface": field({"$ref": "#/definitions/interface"}, "How the interface behaves and looks."),
        "carry_planes": field({"type": "array", "items": {"$ref": "#/definitions/carry_plane"}},
                              "Levels carried objects rise to over parts of the scene, or areas closed to them."),
        "inventory_drawer": field({"$ref": "#/definitions/inventory_drawer"},
                                  "Keeps the inventory in a drawer at a side of the screen; not together with inventory."),
        "pouring": field({"$ref": "#/definitions/pouring"}, "How pouring looks."),
        "captions": field({"$ref": "#/definitions/captions"}, "How the lines of StationView.showCaption look."),
        "clear_view": field({"$ref": "#/definitions/clear_view"}, "What stands between the camera and the station dissolves, or is left out of the picture."),
        "gains": field({"$ref": "#/definitions/gains"}, "What the player gets at the station flies into the inventory."),
        "put_away": field(BOOL, "A right click with a stack on the cursor that nothing in the scene takes puts the stack back"
                                " into the inventory, to the slot it came from while that is free.", True),
        "placing": field({"$ref": "#/definitions/placing"}, "Lets items be put down anywhere on the scene's surfaces, turned and"
                                                            " sized freely."),
        "hud": field({"$ref": "#/definitions/hud"}, "How the game's HUD slides away when the player starts to work here, and"
                                                    " back when they leave."),
        "feedback": field({"$ref": "#/definitions/feedback"}, "The library's sounds at this station, effects played on"
                                                              " events (reactions), and the impact threshold."),
        "player": field({"$ref": "#/definitions/player"}, "What the player's own model does while they work here: walking"
                                                          " up, reaching, gestures, and what they see of themselves."),
        "entity": field({"$ref": "#/definitions/entity"}, "At an entity station: where the entity looks and how its own model"
                                                          " moves (gestures)."),
        "on_hand": field({"$ref": "#/definitions/on_hand"}, "At a held station worked by tracked hands (VR): the scene lies on"
                                                            " the hand that holds the item and turns with it. Without it the"
                                                            " scene hangs in the air before the player."),
    })

obj("on_hand", "OnHand", "How the scene of a held station lies on the tracked hand (VR) that holds its item; every field is"
                         " optional.", {
    "at": field(VEC3, "The scene point that lies in the palm.", [8, 8, 8]),
    "rotation": field(VEC3, "Degrees the scene is turned against the hand, as a node's rotation. Unturned, the scene's front"
                            " (-Z) looks the way the hand points and its top is the hand's back.", [0, 0, 0]),
    "size": field(num(0.01, 16), "How big 16 scene pixels are in the hand, in blocks.", 1),
    "ease": field(num(0, 2), "Seconds the scene takes to come after the hand: 0 is rigid (a rod), 0.1 steadies what is read"
                             " (a book).", 0),
})

obj("camera", "CameraRig", "The camera rig used while a player works at the station.", {
    "position": field(VEC3, "Camera position, scene pixels.", [8, 36, -12]),
    "target": field(VEC3, "The point the camera looks at, scene pixels.", [8, 16, 7]),
    "fov": field(num(0, 170), "Vertical field of view in degrees while focused; 0 keeps the player's setting.", 0),
    "transition": field(num(0, 10), "Seconds the camera takes to fly in and out.", 0.4),
    "inventory": field({"$ref": "#/definitions/camera_shot"}, "A second shot the camera glides to while the scene's"
                                                              " inventory is shown, and back when it hides."),
    "seats": field({"type": "object", "additionalProperties": {"$ref": "#/definitions/camera_shot"}},
                   "The view from each seat of the station, by seat id: a player in a seat sees that shot. Who has no seat,"
                   " or a seat without a shot, sees the rig's own."),
    "glances": field({"type": "array", "items": {"$ref": "#/definitions/camera_glance"}},
                     "Other places the player's look can go to: the cursor resting at an edge of the screen, or code,"
                     " glides the camera there and back."),
    "neighbors": field({"$ref": "#/definitions/camera_neighbors"},
                       "Going over to a station standing next to this one: the cursor resting at the edge of the screen on"
                       " its side flies the camera there."),
    "keep_width": field(num(0, 10), "The narrowest window shape (width / height) that sees the whole width of the shot: a"
                                    " narrower window gets a wider vertical field of view instead of losing the sides. Only"
                                    " with the rig's own fov; 0 keeps the vertical field of view.", 1.7778),
    "interactive_at": field(num(0, 1), "The share of the flight in from which clicks already count; 1 waits until the camera"
                                       " has arrived.", 1),
    "held_from": field({"enum": ["hand", "below"]}, "Where a held station's scene comes from as it opens and goes back to as it"
                                                    " closes: out of the hand that holds the item, or up from below.", "hand"),
    "orbit": field({"$ref": "#/definitions/camera_orbit"}, "Turning the subject in view by dragging where nothing takes the"
                                                           " press, and sizing it with the wheel."),
    "backdrop": field({"$ref": "#/definitions/camera_backdrop"}, "The world behind the shot darkened while working here."),
    "parallax": field({"$ref": "#/definitions/camera_parallax"}, "The camera leans round the target after the cursor."),
})

PAIR = {"type": "array", "items": num(), "minItems": 2, "maxItems": 2}

obj("camera_orbit", "CameraOrbit", "Turning the subject in view, as in a 3D editor: a node of the scene turned in the hands"
                                   " (node), or the camera swung round the shot's target.", {
    "node": field(NODE_ID, "The node that turns about the screen's axes through its origin, its children with it; the camera"
                           " stays. Without it the camera turns round the target."),
    "yaw": field(PAIR, "Camera only: how far (degrees) it may swing sideways; 360 or more goes round without end.", [-180, 180]),
    "pitch": field(PAIR, "Camera only: the lowest and highest it may look from, degrees above the target, within [-89, 89].",
                   [-75, 80]),
    "zoom": field(PAIR, "The nearest and furthest the camera may be, as a share of its distance; a node is as much bigger or"
                        " smaller.", [0.55, 1.8]),
    "speed": field(num(1, 2000), "Degrees turned for a drag over the window's whole height.", 240),
    "step": field(num(0, 0.9), "How much nearer one notch of the wheel brings it.", 0.15),
    "glide": field(num(1, 100), "How quickly the turn follows the hand, per second.", 16),
    "keys": field({"$ref": "#/definitions/orbit_keys"}, "Camera only: the movement keys walk the camera round the target and up"
                                                        " and down along a rise."),
})

obj("orbit_keys", "OrbitKeys", "The movement keys walk an orbiting camera: left and right round the target, forward and back"
                               " up and down, the target with it.", {
    "turn": field(num(0, 720), "Degrees a second the camera goes round while left or right is held.", 90),
    "rise": field(PAIR, "How far (pixels) back and forward may take the camera and its target down and up, [lowest, highest].",
                  [0, 0]),
    "climb": field(num(0, 512), "Pixels a second the camera goes up or down while forward or back is held.", 16),
    "tilt": field(PAIR, "Degrees added to how far the camera looks down at the bottom and at the top of the rise, within"
                        " [-60, 60]; negative looks up.", [0, 0]),
    "ease": field(num(0, 5), "Seconds a held key takes to reach full speed, and a released one to stop.", 0.3),
    "drag_rises": field(BOOL, "A drag up or down takes the camera along the rise instead of over the target.", False),
    "distance": field(PAIR, "How far the camera stays from its target at the bottom and at the top of the rise, 1 being the"
                            " shot's own distance, within [0.1, 4]: [1, 0.6] walks it up a cone.", [1, 1]),
    "pitch": field(num(0, 720), "Degrees a second forward and back swing the camera up and down over the target, within the"
                                " orbit's pitch; 0: they do not.", 0),
})

obj("camera_parallax", "CameraParallax", "The camera leans round the shot's target after the cursor, and keeps still while something in the"
                                         " scene is held.", {
    "yaw": field(num(0, 45), "Degrees the camera goes round with the cursor at the left or right edge.", 5),
    "pitch": field(num(0, 45), "Degrees it goes up or down with the cursor at the top or bottom edge.", 3),
    "glide": field(num(0.5, 100), "How quickly it follows the cursor, per second.", 5),
})

obj("camera_backdrop", "CameraBackdrop", "Everything further than the shot's target is shaded, the middle and the corners"
                                         " of the screen each as dark as set; the scene in front is not.", {
    "color": field(COLOR, "The shade (its alpha is ignored).", "#05070A"),
    "middle": field(num(0, 1), "How dark the middle of the screen gets.", 0.55),
    "edge": field(num(0, 1), "How dark the corners get.", 0.92),
    "behind": field(num(0, 256), "Pixels past the target's distance where the shade begins.", 8),
})

obj("gains", "GainOptions", "What the player gets at the station, seen going into the inventory; every field is optional.", {
    "enabled": field(BOOL, "A stack that comes into the inventory, other than from the player's own cursor, flies from the station to"
                           " its slot, which bounces as it lands.", True),
    "time": field(num(0.05, 3), "Seconds a stack flies.", 0.45),
    "hold": field(num(0, 10), "Seconds a stack whose slot the drawer does not show stands next to the drawer.", 1.6),
    "sound": field(BOOL, "A soft pop as it lands.", True),
    "count": field(BOOL, "\"+N\" shows how many came: rising from the slot, or beside the stack by the drawer.", True),
})

obj("camera_neighbors", "CameraNeighbors", "Going over to neighbouring stations without leaving; every field is optional.", {
    "enabled": field(BOOL, "Neighbours are reachable from this station, and this station from theirs.", True),
    "range": field({"type": "integer", "minimum": 1, "maximum": 8},
                   "How far another station may stand, blocks along the floor; one up or down counts too.", 3),
    "zone": field(num(0.005, 0.3), "How far from the edge the cursor counts as being at it, as a part of the screen.", 0.03),
    "delay": field(num(0, 2), "Seconds the cursor must rest there, so that passing by moves nothing.", 0.3),
    "time": field(num(0.05, 5), "Seconds the camera takes to fly over.", 0.45),
    "hint": field(BOOL, "Draw a small arrow at an edge that leads to a neighbour, as the cursor comes near it.", True),
    "hint_color": field(COLOR, "Colour of the arrow; its alpha is the strongest it gets, with the cursor at the edge.",
                        "#D0FFFFFF"),
    "keys": field(BOOL, "The movement and arrow keys go over at once to the neighbour on their side: A, D and left,"
                         " right; W and up to the top edge, S and down to the bottom one.", True),
})

obj("camera_glance", "CameraGlance", "A place the player's look can go to while working at the station.", {
    "id": field(NODE_ID, "Unique in the scene; StationView.glance and SceneEvent.Glance use it."),
    "edge": field({"type": "string", "enum": ["left", "right", "top", "bottom"]},
                  "The edge of the screen the cursor rests at to look here; without one only code does. One glance per"
                  " edge, and not the inventory drawer's."),
    "zone": field(num(0.01, 0.5), "How far from that edge the cursor counts as being at it, as a part of the screen.", 0.1),
    "delay": field(num(0, 2), "Seconds the cursor must rest there, so that passing by moves nothing.", 0.12),
    "position": field(VEC3, "Camera position, scene pixels."),
    "target": field(VEC3, "The point the camera looks at, scene pixels."),
    "fov": field(num(0, 170), "Field of view in degrees; 0 keeps the rig's.", 0),
    "time": field(num(0, 10), "Seconds the camera takes to get there and back.", 0.45),
    "back_on_take": field(BOOL, "Look back as soon as a stack comes onto the cursor here.", True),
    "back_zone": field(num(0, 0.5), "The strip along the opposite edge that looks back, as a part of the screen; 0: no"
                                    " strip, only a taken stack or code ends the glance.", 0.12),
    "hint": field(BOOL, "Draw a small arrow at the edge the look can go to or come back from.", True),
    "hint_color": field(COLOR, "Colour of the arrow; its alpha is the strongest it gets, with the cursor at the edge.",
                        "#D0FFFFFF"),
}, required=["id", "position", "target"])

obj("clear_view", "ClearViewOptions", "Keeps the view of the station free while a player works at it; every field is optional.", {
    "entities": field(BOOL, "Entities dissolve.", True),
    "particles": field(BOOL, "The world's particles dissolve; the scene's own never do.", True),
    "radius": field(num(0, 256), "How wide the clear cone is at the station, in pixels.", 16),
    "soft": field(num(1, 256), "How far beyond radius things come back to full strength, in pixels.", 12),
    "blocks": field(BOOL, "Blocks the camera stands in, or that stand between it and the station's work surface (a wall cabinet"
                          " over the station, a low ceiling), are not drawn while the player works here. The shot stays as"
                          " written.", True),
    "surface": field({"enum": ["block", "placing"]}, "The work surface blocks must leave in view: the block's middle at the"
                                                     " height of the camera's target, or the scene's placing surfaces where"
                                                     " they are written, each on its own (a drawer pulled out before the"
                                                     " block).", "block"),
    "fade": field(num(0, 1), "How much of the camera's flight time the blocks left out take to fade out on the way in, and"
                             " back in on the way back; 1 is the whole flight, 0 takes them out at once.", 1),
})

VEC4_KEY = {"type": "array", "items": {"type": "number"}, "minItems": 4, "maxItems": 4}

obj("entity", "entity/EntityOptions", "What the entity of an entity station does while players work at it; every field is"
                                      " optional.", {
    "look": field({"type": "string", "enum": ["held", "player", "ahead", "free"]},
                  "What its head follows: what a player holds out (a carried thing, the cursor's stack), else the player;"
                  " the player; straight ahead; or where the game turns it.", "held"),
    "idle": field({"type": "string"}, "A gesture played over and over while the station is open and no other plays."),
    "gestures": field({"type": "object", "additionalProperties": {"$ref": "#/definitions/entity_gesture"}},
                      "The scene's own gestures by name, beside the library's (wag, tilt, nod, shake_head, nuzzle, chew, paw,"
                      " rub, perk)."),
})

obj("entity_gesture", "entity/EntityGesture", "A movement of the entity's own model: its parts, by the names the game gives"
                                              " them, turned and moved over time.", {
    "seconds": field(num(0.05, 60), "How long one play lasts.", 1),
    "loop": field(BOOL, "Plays again from the start until stopped.", False),
    "fade": field(num(0, 5), "Seconds it takes to come in and to go back.", 0.2),
    "parts": field({"type": "object", "additionalProperties": {"$ref": "#/definitions/entity_track"}},
                   "By part name (head, body, tail, tail1, right_front_leg...): how that part turns and moves."),
})

obj("entity_track", "entity/EntityGesture", "How one part of the entity's model goes.", {
    "rotate": field({"type": "array", "items": VEC4_KEY}, "Keys [time, x, y, z]: degrees about the part's own axes (x tips"
                                                          " it forward and down, y turns, z rolls)."),
    "move": field({"type": "array", "items": VEC4_KEY}, "Keys [time, x, y, z]: pixels, y up."),
})

obj("hud", "HudOptions", "How the game's HUD leaves and comes back; every field is optional.", {
    "slide": field(BOOL, "Every part of the HUD slides off to the screen edge nearest to it (the hotbar down, the chat left),"
                         " other mods' overlays too; false: it is gone and back at once.", True),
    "seconds": field(num(0.05, 3), "How long the slide takes.", 0.3),
    "keep_vignette": field(BOOL, "What covers the whole screen (the vignette, frost, a carved pumpkin's view, the portal's swirl,"
                           " other mods' screen tints) stays while the rest of the HUD is gone; false: it goes with the HUD.", True),
    "hide_with_f1": field(BOOL, "F1 hides what the station draws over the scene too (the inventory, tooltips, hints, captions, panels"
                          " beside the scene); false: that stays, and F1 does nothing at the station.", True),
})

ACTIONS = ["click", "press", "grab", "release", "take", "place", "pour", "turn", "stroke", "shake", "pocket_out", "pocket_in",
           "idle", "done"]
ANGLES = {"type": "array", "items": {"type": "number"}, "minItems": 3, "maxItems": 3}

obj("player", "player/PlayerOptions",
    "The player's model at the station, seen by everyone around: it walks up, stands in a calm pose, looks at and reaches"
    " for what the player works on, and plays a small gesture for each thing they do. All of it is data; every field is"
    " optional.", {
        "animation": field(BOOL, "The model is animated at this station; false leaves it as the game holds it.", True),
        "self": field({"type": "string", "enum": ["hidden", "hands", "body"]},
                      "What the working player sees of their own model: nothing (it would stand between them and the"
                      " scene), only the arms in their skin doing what the others see, or the whole body.", "hidden"),
        "hide_held": field(BOOL, "The items in the model's hands are put away while it works here.", True),
        "walk": field({"$ref": "#/definitions/player_walk"}, "Walking up to the station and back."),
        "reach": field({"$ref": "#/definitions/player_reach"}, "How the hand gets to what the player works on."),
        "idle": field(STRING, "The pose held at the station, by name: stand, work, lean, pour, proud, or one of \"poses\".",
                      "work"),
        "breath": field(num(0, 4), "How much the model lives while it stands there (breathing, a slow drift of the head):"
                                   " 0 stock-still, 1 the library's.", 1),
        "look": field(num(0, 1), "How far the head follows what the player works on.", 1),
        "poses": field({"type": "object", "additionalProperties": {"$ref": "#/definitions/player_pose"}},
                       "Named poses of this scene; a built-in name (stand, work, lean, pour, proud) replaces the built-in pose."),
        "gestures": field({"type": "object", "additionalProperties": {"$ref": "#/definitions/player_gesture"}},
                          "Named gestures of this scene; a built-in name (press, take, place, pour, turn, stir, work, chop,"
                          " knead, shake, wave) replaces the built-in gesture."),
        "on": field({"type": "object", "additionalProperties": {"type": "string"},
                     "propertyNames": {"pattern": "^(" + "|".join(ACTIONS) + ")(@.+)?$"}},
                    "The gesture each action plays: \"<action>\" or \"<action>@<node id>\" for one node, to a gesture's"
                    " name or \"none\". Actions: " + ", ".join(ACTIONS) + ". Defaults: click and press play press, grab"
                    " and take play take, release and place play place, pour plays pour, turn plays turn, stroke plays"
                    " work, shake plays shake."),
        "swing": field(BOOL, "Where nobody else can be shown the animation (a server without the library, a client-only"
                             " station), a press, a take or a put swings the arm the game's own way.", True),
        "fit": field({"type": "string", "enum": ["required", "any"]},
                     "Where the model is animated at all. required: only where the station fits it (a place to stand at or"
                     " the work within reach of where the player stands, and the work neither too high nor too low for the"
                     " arm); elsewhere it is left as the game holds it. any: everywhere, leaning and stretching.", "required"),
        "grips": field({"type": "object", "additionalProperties": {"anyOf": [VEC3, {"$ref": "#/definitions/player_grip"}]}},
                       "Where the hand holds the things of the scene, by node id: [x, y, z] in the node's own pixels, or an"
                       " object. While the player holds or works that node the hand is on that point of it, wherever the"
                       " cursor is."),
        "fade": field(num(0.05, 1), "How far a model fades (alpha; 1 never) while it stands between the working player's"
                                    " camera and what their cursor is on.", 1),
        "book": field({"$ref": "#/definitions/player_book"},
                      "The model reading while the player looks into the station's book: it takes a book of its own out,"
                      " holds it open in both hands, looks into it, and puts it away."),
    })

obj("player_book", "player/PlayerBook",
    "The model reading: while the player's cursor is on the station's book the model has a book of its own out.", {
        "enabled": field(BOOL, "The model reads; false leaves it as it stands while the player reads.", True),
        "nodes": field({"type": "array", "items": {"type": "string"}},
                       "The nodes of the scene that are the book, by id: the cursor on one of them is the player reading.",
                       ["book_open"]),
        "texture": field({"type": "string"},
                         "The texture the model's book is drawn in, laid out as the game's enchanting table book.",
                         "minecraft:textures/entity/enchanting_table_book.png"),
        "size": field(num(0.25, 4), "How big the book in the model's hands is, 1 being the library's.", 1),
        "linger": field(num(0, 10), "Seconds the model goes on reading once the cursor has left the book.", 0.9),
        "pose": field({"type": "string"}, "The pose it reads in, by name.", "read"),
    })

obj("player_grip", "player/PlayerGrip",
    "Where the model's hand holds a node: a point of it, in its own pixels, that goes with it as it moves and is animated.", {
        "at": field(VEC3, "Where the working hand holds the node, in the node's own pixels."),
        "other": field(VEC3, "Where the other hand holds it too (a rolling pin by both ends)."),
        "when": field({"type": "string", "enum": ["worked", "shown"]},
                      "worked: while the player works the node (carries, strokes, drags, turns, pushes it) or the station's"
                      " code asks for it. shown: whenever the node is shown, for a tool the station brings in by itself.",
                      "worked"),
    }, required=["at"])

obj("player_walk", "player/PlayerWalk",
    "The model walking up as the player starts to work, and back as they leave. Only the drawn model moves: the player"
    " stays where they stood. It walks only over ground it could stand on, on a clear straight line.", {
        "enabled": field(BOOL, "The model walks up; false: it works from where the player stands.", True),
        "max_distance": field(num(0, 8), "How far (blocks) the model may go from the player.", 4),
        "speed": field(num(0.5, 12), "Blocks a second.", 3.4),
        "gap": field(num(0, 32), "How far (pixels) from the block's side the model stands.", 2),
        "stand": field(VEC3, "Where it stands, scene pixels (y is not used). Default: before the side of the block the"
                             " camera looks from."),
        "beside": field(num(-180, 180), "Degrees its place is turned round the block's middle from the side the camera"
                                        " looks from, positive to the camera's left: beside the view, not in it.", 0),
        "round": field(num(0, 64), "A round station: it stands on a circle this many pixels round the block's middle and"
                                   " walks round along it. 0: before a side of the block.", 0),
        "follow": field(BOOL, "It walks round the station, the short way, to each thing a gesture plays at, stands beside"
                              " it and plays the gesture there.", False),
        "linger": field(num(0, 60), "With follow: seconds after the last gesture before it goes back to its place.", 3),
        "aside": field(num(0, 90), "With follow: degrees round the middle it stands to the side of the thing it comes from.",
                       25),
        "stays": field(BOOL, "With follow: it moves only for work given by code, then after linger goes aside, beside the view.", False),
        "step_back": field(num(0, 32), "With stays: pixels it steps back from what it did after the last piece of work.", 0),
        "lively": field({"$ref": "#/definitions/player_lively"}, "With round: the model walks and stands as a body does;"
                                                                  " {} turns it on with the defaults. None: as before."),
        "away": field(BOOL, "With follow: past the thing on the side away from the camera, round until out of the camera's line"
                            " to it; lively turns the working shoulder to it.", False),
        "rests": field(BOOL, "With stays: after the last piece it goes aside beside the view; false: it stays where it worked.",
                       True),
        "sit": field({"$ref": "#/definitions/player_sit"}, "With stays and rests: it sits down at its rest place until more work"
                                                           " comes. None: it stands there."),
    })

obj("player_sit", "player/PlayerSit",
    "The model sitting at its rest place after its work round a round station.", {
        "poses": field(STRING, "The scene's poses it sits in, one chosen by chance each time, in the on.idle list form."),
        "get_up": field(STRING, "The scene's gesture it gets up with when work comes, before it sets off; empty: a plain stand up.",
                        ""),
        "out": field(num(0, 32), "Pixels further out than its circle its rest place is, so stretched legs keep out of the station.",
                     0),
        "face": field(num(0, 180), "Degrees it turns from the station's middle towards the camera while it sits, at most.", 0),
        "beside": field(num(0, 180), "Degrees round from the camera's side where it sits, the nearer way; 0: walk.beside.", 0),
    }, required=("poses",))

obj("player_lively", "player/PlayerLively",
    "A lively model round a round station: its ways bend, it sets off and slows down, walks in gaits, shifts its weight,"
    " glances about, changes its stance, and one pose flows into the next.", {
        "wander": field(num(0, 16), "How far (pixels) a way bends off the circle at the most.", 5),
        "pause": field(num(0, 1), "The share of longer strolls that stop half way for a look.", 0.35),
        "notice": field(num(0, 1.5), "Seconds the eyes are on a new piece of work before the body sets off.", 0.25),
        "shift": field(num(0, 30), "Seconds, about, between two shifts of its weight while it stands; 0: none.", 4),
        "glance": field(num(0, 1), "The share of weight shifts that come with a glance about.", 0.4),
        "flow": field(num(0, 1.5), "Seconds, about, from one pose to the next on a spring; the least a gesture takes to"
                                   " come and go; a gesture with then passes into the next.", 0.35),
        "gaits": field({"type": "object", "additionalProperties": {"$ref": "#/definitions/player_gait"}},
                       "The scene's own gaits by name, beside and over the built-in walk, shuffle, skip, amble, tiptoe,"
                       " side and back."),
        "work": field(STRING, "The gait to a piece of work; a list \"a*2,b\" picks by weight.", "walk"),
        "near": field(STRING, "The gait of a way of a step or two.", "shuffle"),
        "done": field(STRING, "The gait to its place after the last piece of work.", "skip"),
        "stroll": field(STRING, "The gait of an idle stroll.", "amble"),
        "back": field(STRING, "The gait of the steps back after work.", "back"),
        "stances": field(STRING, "Poses it stands in while it waits, by turns every 7 to 14 s (\"merry*2,calm\"); empty:"
                                 " always idle.", ""),
    })

obj("player_gait", "player/PlayerGait", "How the model steps in one gait of a lively walk.", {
    "speed": field(num(0.1, 3), "Its top pace, times a calm walk (about 1.6 blocks a second).", 1),
    "swing": field(num(2, 60), "Degrees the legs swing at the top pace; a step is as long as they swing.", 26),
    "bounce": field(num(0, 4), "Pixels the body rises as the legs pass each other.", 0.6),
    "dip": field(num(0, 1), "How far the knees give as the legs part.", 0.6),
    "arms": field(num(0, 2), "How far the free arms swing against the legs, times the legs.", 0.6),
    "lean": field(num(-20, 30), "Degrees the body leans forward while it walks.", 3),
    "sway": field(num(0, 12), "Degrees the body sways onto the foot it stands on.", 3),
    "toes": field(num(0, 3), "Pixels it walks up on its toes.", 0),
    "hops": field(num(0, 1), "The share of steps that are a little hop.", 0),
    "head": field(num(0, 10), "Degrees the head bobs with the steps.", 2),
    "side": field(BOOL, "It side-steps with its face to the station.", False),
    "pose": field(STRING, "A pose it goes into while it walks."),
})

obj("player_reach", "player/PlayerReach",
    "The shoulder aims the arm at the thing; when that is not enough the torso leans and turns, and the arm makes up the"
    " rest by stretching a little, softly.", {
        "arm": field({"type": "string", "enum": ["main", "off", "right", "left"]}, "Which hand works.", "main"),
        "min_stretch": field(num(0.4, 1), "The shortest the arm gets, 1 being its own length.", 0.75),
        "max_stretch": field(num(1, 3), "The longest it gets; beyond that the hand points.", 1.35),
        "lean": field(num(0, 60), "The most (degrees) the torso leans towards a thing out of reach.", 28),
        "twist": field(num(0, 60), "The most (degrees) the torso turns towards a thing to the side.", 25),
        "lift": field(num(0, 16), "How far (pixels) above the thing the hand stays.", 1.5),
        "rise": field(num(0, 16), "The most (pixels) the whole model rises off the ground, as on tiptoe, for a thing too high"
                                  " or to come into a thing from above.", 10),
        "stool": field(BOOL, "A small wooden stool stands under the risen model, as high as it is off the ground.", True),
        "tiptoe": field(num(0, 4), "Pixels the model rises on tiptoe on one leg for a thing its arm does not reach standing.", 0),
        "hop": field(num(0, 16), "With tiptoe: pixels more it hops up for a thing still out of reach, at the gesture's touch.", 0),
        "strain": field({"$ref": "#/definitions/player_strain"}, "With tiptoe: a reach out of reach standing reads as straining for"
                                                                 " it. None: it rises and hops at once."),
        "arc": field(num(0, 16), "The most (pixels) the hand lifts on its way to a thing some way off.", 5),
        "speed": field(num(0.1, 10), "How quickly the hand follows: 1 the library's pace.", 1),
        "rest_right": field(VEC3, "Where the right hand rests while it does not work, scene pixels; default: the arm hangs"
                                  " as the idle pose says."),
        "rest_left": field(VEC3, "The same for the left hand."),
        "tool": field({"$ref": "#/definitions/player_tool"}, "How a tool the player works with is held in the fist."),
    })

obj("player_strain", "player/PlayerStrain",
    "With tiptoe: straining for a thing out of reach standing, timed from the touch of the work's gesture.", {
        "gesture": field(STRING, "The scene's gesture played instead of the work's when the thing is out of reach standing; empty:"
                                 " the work's own.", ""),
        "toes": field(num(0.1, 3), "Seconds before the touch it goes up onto the toes of both feet.", 0.9),
        "lift": field(num(0.1, 3), "Seconds before the touch it lifts the other leg back, on one toe.", 0.5),
        "first": field(num(0, 1), "How much of the hop its first stretch gets, falling short; 0: one stretch.", 0.55),
        "tilt": field(num(0, 30), "Degrees the body leans towards the reaching hand while it stretches.", 8),
        "settle": field(num(0, 20), "Degrees the body bows as it comes down off its toes.", 5),
    })

obj("player_tool", "player/PlayerTool",
    "A tool the player works with (a knife, an axe, shears) is in the model's fist, held by the handle, for the players"
    " around.", {
        "enabled": field(BOOL, "Tools are held in the fist; false carries a tool as any other thing.", True),
        "tilt": field(num(-180, 180), "Degrees the tool's tip is tipped down from the way a hanging arm holds it.", 15),
        "swing": field(num(0, 45), "Degrees the tip goes down for each pixel a gesture brings the hand down.", 5),
        "scale": field(num(0.25, 4), "How big the tool in the hand is, 1 being the game's own size.", 1),
        "hold_items": field({"type": "boolean", "default": False}, "Whatever else the cursor carries is in the model's fist too, not drawn over the scene."),
    })

obj("player_pose", "player/PlayerPose",
    "A named stance: degrees, written for a right-handed player (a left-handed one gets the mirror image).", {
        "head": field(ANGLES, "[nod, turn, tilt] added to the head's look: down, to the right, to the right shoulder.", [0, 0, 0]),
        "body": field(ANGLES, "[lean, twist, tilt] of the torso about the hips: forward, to the right, to the right.", [0, 0, 0]),
        "right_arm": field(ANGLES, "[raise, out, twist] of the right arm while it does not reach: raised forward (90 points"
                                   " ahead), spread from the body, turned about itself. Default: as the game holds it."),
        "left_arm": field(ANGLES, "The same for the left arm."),
        "right_leg": field(ANGLES, "[raise, out, twist] of the right leg, added to the game's own.", [0, 0, 0]),
        "left_leg": field(ANGLES, "The same for the left leg.", [0, 0, 0]),
        "offset": field(VEC3, "Pixels the whole model is moved by: to its right, up, forward.", [0, 0, 0]),
    })

obj("player_gesture", "player/PlayerGesture",
    "A named small motion of the working hand: where it goes from what it reaches for, whether it circles or bobs there,"
    " and the pose the body takes meanwhile.", {
        "seconds": field(num(0.05, 10), "How long one play takes: out to \"move\" and back.", 0.35),
        "hold": field(BOOL, "Runs for as long as what started it lasts (a pour, a drag, a stroke) instead of once.", False),
        "move": field(VEC3, "Pixels from the reach target to the gesture's far point, in the scene's directions (y up):"
                            " [0, -2.5, 0] is a press down.", [0, 0, 0]),
        "circle": field(num(0, 16), "Radius (pixels) of a level circle the hand draws, once every \"period\".", 0),
        "bob": field(num(0, 16), "How far (pixels) the hand goes up and down, once every \"period\".", 0),
        "period": field(num(0.05, 10), "Seconds one circle or one bob takes.", 0.8),
        "pose": field(STRING, "A pose blended in while the gesture plays."),
        "both_hands": field(BOOL, "The other hand works beside the working one.", False),
        "pocket": field(BOOL, "The hand goes to the model's own hip, as into a pocket, and back to its work.", False),
        "touch": field(num(0, 1), "Where in one play (0 to 1) the hand gets there, for work queued from code.", 0.5),
        "beats": field({"type": "integer", "minimum": 0, "maximum": 32}, "How many times beat_pose comes and goes over pose.", 0),
        "beat_pose": field(STRING, "The pose of the beats."),
        "ease": field(num(0, 5), "Seconds the pose takes to come in and to go out softly; 0: the library's quick stroke.", 0),
        "then": field(STRING, "A gesture played right after this one ends (not after a piece of work's gesture)."),
        "rest": field(num(-1, 60), "As an idle gesture: seconds of standing still after it before the next; -1: the library's.", -1),
        "stroll": field(num(0, 150), "As an idle gesture round a round station the model stays at: degrees it may stroll round first.", 0),
        "keys": field({"type": "array", "items": {"$ref": "#/definitions/player_key"}},
                      "The gesture played as keys instead, from the stance through the keys and back; move, pose, beats and"
                      " ease are then not used."),
    })

obj("player_key", "player/PlayerKey", "One key of a gesture played as keys.", {
    "at": field(num(0, 1), "When, as a share of the gesture.", 0),
    "pose": field(STRING, "The pose at this key; none: the stance."),
    "move": field(VEC3, "Pixels from the reach target to the hand at this key, in the scene's directions.", [0, 0, 0]),
    "ease": field({"enum": ["smooth", "in", "out", "linear", "back", "hold"]}, "How it comes here from the key before.",
                  "smooth"),
})

obj("captions", "CaptionOptions", "How the lines of StationView.showCaption look; every field is optional.", {
    "edge": field({"enum": ["top", "bottom"]}, "The screen edge they sit at.", "top"),
    "color": field(COLOR, "The text's colour.", "#FFFFFFFF"),
    "background": field(COLOR, "The band behind the text; a zero alpha draws none.", "#80000000"),
})

obj("placing", "PlacingOptions", "Free placing: items of a slot group with placed() rules stand anywhere on these surfaces.", {
    "group": field(NODE_ID, "The slot group that holds the items."),
    "surfaces": field({"type": "array", "minItems": 1, "items": {"$ref": "#/definitions/place_surface"}}, "Where they can stand."),
    "item_size": field(num(0.5, 64), "Pixels the longest side of an item measures at size 1.", 6),
    "turn_step": field(num(1, 180), "Degrees of one notch of the wheel.", 15),
    "scale_range": field({"type": "array", "items": num(), "minItems": 2, "maxItems": 2}, "The sizes a player can give an item.", [0.5, 1.5]),
    "scale_step": field(num(0.01, 4), "What one notch of the wheel changes the size by.", 0.1),
    "turn_speed": field(num(0.05, 8), "Degrees an item turns per GUI pixel of a drag.", 1.2),
    "stacking": field(BOOL, "Items can stand on each other.", True),
    "block_models": field(BOOL, "A block item with a flat icon stands there as the block.", True),
    "item_light": field(BOOL, "Items of blocks that give light shine on the scene, candles and torches burn.", True),
    "light_radius": field(num(1, 256), "How far their light reaches, in pixels.", 11),
    "light_color": field(COLOR, "Colour of the pool of light they throw; alpha is its strength.", "#C0FFC888"),
    "shadows": field(BOOL, "Items cast their shape on what they stand on.", True),
    "snap": field(num(0, 16), "Positions are rounded to this many pixels; 0 keeps them.", 0.25),
    "preview_color": field(COLOR, "Colour of the see-through copy of the item in the hand.", "#A0FFFFFF"),
    "counts": field({"type": "string", "enum": ["always", "hover", "never"]},
                    "When the count of a stack of more than one is written at its foot.", "never"),
    "physics": field({"$ref": "#/definitions/placing_physics"},
                     "Items fall, tip over and push each other; without it they stand exactly as put."),
    "hover_lift": field(num(0, 4), "Pixels an item rises while the cursor is on it; 0 keeps it still.", 0),
    "frame_pose": field(BOOL, "Every item stands as an item frame shows it; false: 3D item models stand as they are modelled.", False),
    "stack_low": field(num(0, 1), "An item lower than this share of item_size is all top: pointed at anywhere, the stack goes on it.", 0.45),
    "stack_from": field(num(0, 1), "Of a taller item, the share of its height from its foot up from which pointing means on top of it.", 0.5),
    "stack_snap": field(num(0, 1), "On a wider thing, within this share of its half size from its middle the stack goes to the middle; 1: always.", 0.3),
    "stack_edge": field(num(0, 0.5), "How far in from the edge of what it goes on the stack's middle stays, as a share of its own half size.", 0),
    "stack_align": field(num(0, 45), "Degrees within which a flat thing laid on a flat thing takes its turn; 0: never.", 12),
    "stack_shrink": field(num(0.25, 1), "Of its size, how small a thing put on another is made at most to fit; 1: never smaller.", 0.75),
    "right_puts_one": field({"type": "boolean"}, "A right click with the stack in the hand that does not move the mouse puts one of it down; held and moved, it turns the stack.", True),
    "turn_detents": field(num(1, 180), "Degrees between the turns about the vertical a turn by hand settles on.", 90),
    "turn_detent": field(num(0, 20), "Degrees within which a turn by hand let go of settles onto a detent; 0: never.", 3),
    "grip_blend": field(num(0, 64), "GUI pixels of travel over which an item just taken goes from where it stood to under the cursor; 0: at once.", 12),
    "pick_min": field(num(0, 2), "Pixels each side of an item's hit box measures at least for the cursor, where it is on no item exactly; 0: exact.", 0.75),
    "hand_snap": field(num(0, 45), "Degrees within which a thing put down by a tracked hand settles onto a square pose; elsewhere it keeps the hand's turn. 0: never.", 6),
}, required=["group", "surfaces"])

obj("placing_physics", "PlacingPhysics", "Solid placed items: they fall, tip over and shove each other.", {
    "gravity": field(num(1, 4000), "How fast things fall, pixels per second squared; 157 is the real one at 16 pixels a metre.", 157),
    "friction": field(num(0, 1), "How hard a thing grips what it stands on or touches, as a share of its weight.", 0.6),
    "upright_flat": field(BOOL, "Flat items (icons) standing straight stay standing and rock back when bumped; at a lean they are plates; false: cards.", True),
    "rock": field(num(0, 45), "Degrees a flat item rocks at most when bumped; 0 keeps it rigidly upright.", 25),
    "flat_depth": field(num(0, 2), "Pixels of depth a flat item collides with at least; 0: as thin as it is drawn.", 0),
    "hover": field(num(0, 8), "Pixels the stack in the hand floats over what is under it.", 1.5),
    "carry_lag": field(num(0, 1), "Seconds the point held takes to close half the way to the cursor; 0 follows at once.", 0.035),
    "reach": field(num(0, 8), "With hand_pushes: pixels around the stack in the hand within which it rises onto an item.", 4),
    "climb": field(num(1, 1000), "Pixels per second the stack in the hand rises onto an item it comes near.", 48),
    "swing": field(BOOL, "The stack in the hand hangs from its top and swings as it is carried; false keeps it upright.", True),
    "swing_angle": field(num(0, 60), "Degrees the stack in the hand swings out at most.", 12),
    "swing_calm": field(num(0.1, 2), "Seconds the swing takes to die down once the hand is still.", 0.15),
    "hop_time": field(num(0, 0.5), "Seconds the stack in the hand takes to hop over to another surface; 0 jumps there at once.", 0.1),
    "toss": field(num(0, 1), "How much of the hand's speed (and turning) a thing let go of while moving keeps; 0 stops it.", 0),
    "hand_pushes": field(BOOL, "The stack in the hand is solid and, swept in fast, shoves what it meets; false: it passes things by.",
                         False),
    "hand_force": field(num(1000, 10000000), "How hard the hand pulls an item it drags or turns: a heavy thing comes slower, and what does not give way stops it.", 40000),
    "turn_power": field(num(1, 3), "How much quicker an item turns by hand with physics than placing.turn_speed says.", 1.5),
    "fall_off": field({"enum": ["held", "any"]}, "What may go over an open edge: only what the hand drags there, or anything.", "any"),
    "max_speed": field(num(10, 400), "Pixels per second a thing moves at most.", 80),
    "bounce": field(num(0, 0.5), "How much of the speed a thing hits something with it bounces back with; 0 stops it dead.", 0),
    "landing_sound": field(BOOL, "A thing put down sounds as it touches what it lands on, as what it is; false: at the click.", True),
    "flush": field(num(0, 1), "Pixels: put down this close to a neighbour or a wall, a thing lands touching it; 0: off.", 0.3),
    "flat_poses": field({"enum": ["two", "free"]}, "How a flat thing may be turned: free (any angle, resting as it falls) or two (standing or lying only).", "free"),
    "pile_rides": field(BOOL, "What stands on an item goes along with it when the hand drags, turns or pushes it; false: by friction alone.", True),
    "push_out": field(num(0, 200), "Pixels per second a thing put or crowded inside another glides out of it at most, without speed; 0: at once.", 12),
    "wake": field({"enum": ["near", "all"]}, "What a change wakes: near (what it touches, and on from there what moves) or all (every item).", "near"),
    "fall_ease": field(num(0, 0.5), "Seconds a thing moved by the physics is drawn behind it (half the way); small, so falls look real.", 0.008),
})

obj("place_surface", "PlaceSurface", "A level surface items can stand on.", {
    "from": field(XZ, "One corner, [x, z]."),
    "to": field(XZ, "The opposite corner, [x, z]."),
    "height": field(num(), "Its height in scene pixels."),
    "clearance": field(num(0.5, 256), "Room above it, in pixels.", 64),
    "aim_height": field(num(0, 256), "0: the cursor points at the surface. Otherwise at a slope up to this height over the back edge.", 0),
    "wall": field(num(), "The z of a wall behind the surface: light in the room falls on it too."),
    "open": field({"type": "array", "items": {"enum": ["front", "back", "left", "right"]}},
                  "Sides with no wall (physics): a thing pushed over them falls off, onto a surface below or into the inventory.", []),
    "headroom": field(num(0, 256), "Physics: how high over the surface the stack in the hand may be lifted; the clearance by default."),
    "flat_rest": field({"enum": ["stand", "lie"]}, "How a flat thing (an icon) is put down here: standing facing the front, or lying on its back.", "stand"),
    "fill": field({"enum": ["back", "middle"]}, "Where a thing that comes without a place is set out: from the back row, or from the middle of the surface outwards (a plate).", "back"),
}, required=["from", "to", "height"])

obj("camera_shot", "CameraShot", "Another view of the scene, in the rig's coordinates.", {
    "position": field(VEC3, "Camera position, scene pixels."),
    "target": field(VEC3, "The point the camera looks at, scene pixels."),
    "fov": field(num(0, 170), "Field of view in degrees; 0 keeps the rig's.", 0),
}, required=["position", "target"])

obj("node", "NodeDefinition",
    "One object of the scene. It has a place, optionally a look, and behaviours. At most one of grabbable, slot,"
    " output, control (put others on child nodes). Children move with their parent.",
    {
        "id": field(NODE_ID, "Unique in the scene; behaviours and code refer to the node by it."),
        "template": field(ID, "A node template, assets/<namespace>/diegesis/nodes/<path>.json, whose fields this node"
                              " starts from: objects merge field by field, null removes a field. Built-in:"
                              " diegesis:control/lever, switch, button, knob, slider."),
        "repeat": field({"type": "object", "additionalProperties": False, "required": ["count", "step"],
                         "properties": {"count": VEC3, "step": VEC3}},
                        "The node once per cell of a grid: count [x, y, z] cells, each step [x, y, z] pixels further on, ids"
                        " <id>_0, <id>_1... (x counts fastest; children get the same ending)."),
        "pos": field(VEC3, "Position relative to the parent (or the block corner), pixels.", [0, 0, 0]),
        "rotation": field(VEC3, "Euler degrees, applied y (yaw), then x (pitch), then z (roll).", [0, 0, 0]),
        "scale": field({"oneOf": [num(), VEC3]}, "A factor: one number, or one per axis.", 1),
        "visual": field(VISUAL, "What is drawn; without one the node is an invisible pivot or hit zone."),
        "collider": field(BOX, "What the cursor can hit, in the node's own pixels; derived from the visual (or the"
                               " role) when absent. Give plane-made vanilla blocks (torches, plants) an explicit one."),
        "strokes": field(BOOL, "A press on the node starts a stroke: SceneEvent.Stroke every frame until the button is let go. Role-less nodes only.", False),
    "precise": field(BOOL, "A mesh visual is hit only where its polygons are, not anywhere in the collider.", False),
        "trigger": field(BOOL, "The collider is only a zone carried objects touch (SceneEvent.Contact); the cursor"
                               " passes through it.", False),
        "pickable": field(BOOL, "false: pure decoration without a hit box; the cursor and carried objects pass through"
                                " it (a needle, a part drawn on a grabbable parent).", True),
        "tooltip": field(STRING, "Text next to the cursor while it is over the node: a translation key (shown as"
                                 " written when no language has it). Code can change it (NodeView.setTooltip)."),
        "grabbable": field({"$ref": "#/definitions/grabbable"}, "The player can pick the node up and carry it."),
        "slot": field({"$ref": "#/definitions/slot"}, "The node is a place for the item of a station slot."),
        "drop_zone": field({"type": "string"}, "A slot group: a stack clicked or let go here goes into that group. The cursor passes through while nothing fits."),
        "shift_strokes": field({"type": "boolean", "default": False}, "A press with Shift down strokes on this strokes node too, instead of reaching through it to the slot behind."),
        "takes_items": field({"type": "boolean", "default": False}, "While a stack is on the cursor the node is hovered and its click goes to onItemClick, for places a station lays things on by code."),
        "touch_screen": field(BOOL, "A display: tracked hands (VR) work it with the fingertip on the top (+Y) of its collider; its code gets"
                                    " what the mouse gives. No role, drop zone or joint.", False),
        "output": field({"$ref": "#/definitions/output"}, "The node shows a station output; clicking takes it."),
        "control": field({"$ref": "#/definitions/control"}, "The node is a button, toggle, knob or slider driving a"
                                                            " station control."),
        "joint": field({"$ref": "#/definitions/joint"}, "A door, lid or drawer a tracked hand (VR) holds and moves along"
                                                        " its hinge or slide; where it is let go is a control's value. No role."),
        "tank": field({"$ref": "#/definitions/tank"}, "Shows a station tank as liquid inside the node; with a spout"
                                                      " the node pours. Combines with any role."),
        "emitter": field({"$ref": "#/definitions/emitter"}, "Gives off scene particles."),
        "light": field({"$ref": "#/definitions/light"}, "Shines on the objects around it and lights the work surface."),
        "hidden": field(BOOL, "Starts invisible; code can show it (NodeView.setVisible).", False),
        "extra": field({"type": "object"}, "Free-form data for the mod's own code (NodeView.extra())."),
        "children": field({"type": "array", "items": {"$ref": "#/definitions/node"}}, "Nodes attached to this one."),
        "feedback": field({"$ref": "#/definitions/node_feedback"}, "The library's sounds for this node, and marks saying what"
                                                                   " touching it means (diegesis:fire, diegesis:wet...)."),
    }, required=["id"])

CUES = ["pick_up", "put_down", "grab", "set_down", "toggle", "button", "detent", "pour", "landing"]
SOUNDS = {"type": "object", "propertyNames": {"enum": CUES}, "additionalProperties": {"$ref": "#/definitions/sound_cue"},
          "description": "The library's sounds by name (" + ", ".join(CUES) + "); a missing one sounds as it is."}
EVENTS = ["click", "grab", "release", "contact", "contact_end", "pour", "pour_end", "control", "button", "impact", "landed",
          "fell_off", "stream_landed", "submerge", "emerge", "item_contact", "item_contact_end", "exposed", "unexposed"]
AT = {"type": "string", "enum": ["node", "other", "point"]}

obj("feedback", "fx/FeedbackOptions", "How the scene answers what the player does; nothing changes by default.", {
    "sounds": field(SOUNDS, "The library's sounds at this station."),
    "reactions": field({"type": "array", "items": {"$ref": "#/definitions/reaction"}}, "Effects played when things happen."),
    "impact_min_speed": field(num(0, 10000), "How fast (pixels a second) placed things must knock together to count as an"
                                             " impact.", 12),
})

obj("node_feedback", "fx/NodeFeedback", "A node's own sounds and marks.", {
    "sounds": field(SOUNDS, "The library's sounds for this node, over the scene's."),
    "marks": field({"type": "array", "items": ID}, "What touching the node exposes a carried thing to: diegesis:fire,"
                                                   " diegesis:hot, diegesis:wet, diegesis:sharp or any id. A tank with"
                                                   " liquid is diegesis:wet and its liquid's id by itself."),
})

obj("sound_cue_object", "fx/SoundCue", "A library sound changed: another id, or the same louder or higher.", {
    "id": field(ID, "The sound event played instead; the library's own without it."),
    "volume": field(num(0, 4), "Times the library's volume.", 1),
    "pitch": field(num(0.1, 4), "Times the library's pitch.", 1),
})

obj("reaction", "fx/Reaction", "Plays an effect when something happens in the scene; only the look.", {
    "on": field({"type": "string", "enum": EVENTS}, "The event."),
    "node": field(STRING, "Only for this node (held, clicked, landed; for control and button the control's node)."),
    "other": field(STRING, "Only when the other node of the event is this one (touched, poured into, landed on)."),
    "mark": field(ID, "Only when the other node carries this mark."),
    "min_speed": field(num(0, 10000), "Only at this speed or faster, pixels a second.", 0),
    "effect": field(ID, "An effect id: an effect file, one registered in code, or a particle style."),
    "steps": field({"type": "array", "items": {"$ref": "#/definitions/effect_step"}}, "The effect written out here."),
    "cooldown": field(num(0, 60), "Seconds before it plays again.", 0.1),
    "shared": field(BOOL, "Everyone near sees it too (needs an effect id).", False),
}, required=["on"])

obj("effect_step", "fx/EffectStep", "One thing an effect does; \"type\" says which, and only its fields apply.", {
    "type": field({"type": "string", "enum": ["particles", "sound", "light", "shake", "emit", "ripple", "entity_sound",
                                              "entity_event", "entity_gesture"]}, "What the step does."),
    "style": field(ID, "particles: the particle style."),
    "count": field(num(1, 64, integer=True), "particles, entity_event: how many.", 8),
    "voice": field({"type": "string", "enum": ["ambient", "hurt"]}, "entity_sound: which of its own sounds.", "ambient"),
    "event": field({"type": "string", "enum": ["hearts", "happy", "angry", "smoke", "eat", "shake"]},
                   "entity_event: what the game shows at the entity."),
    "gesture": field({"type": "string"}, "entity_gesture: the gesture to play on the entity's model; stop ends it."),
    "color": field(COLOR, "particles: ARGB tint; the style's own without it."),
    "core_color": field(COLOR, "particles: ARGB tint of the style's core; the style's own core colour without it."),
    "where": field({"type": "string", "enum": ["place", "in_liquid", "on_liquid", "liquid_edge"]},
                   "particles: at the place, anywhere in its liquid, off its surface, or along its walls.", "place"),
    "offset": field(VEC3, "particles: pixels from the place.", [0, 0, 0]),
    "velocity": field(VEC3, "particles: start velocity, pixels a second; a small burst without it."),
    "spread": field(num(0, 32), "particles: random spread of the start, pixels.", 0.4),
    "id": field({"anyOf": [ID, num(0, 127, integer=True)]}, "sound, entity_sound: the sound event; entity_event: the game's"
                                                            " entity event number."),
    "volume": field(num(0, 4), "sound: volume.", 1),
    "pitch": field(num(0.1, 4), "sound: pitch.", 1),
    "pitch_by_speed": field(num(-4, 4), "sound: how much higher per 100 pixels a second of the event's speed.", 0),
    "level": field(num(1, 15, integer=True), "light: how bright the node's own light flashes.", 15),
    "seconds": field(num(0.05, 30), "light, shake, emit: how long."),
    "pixels": field(num(0, 4), "shake: how far.", 0.3),
    "strength": field(num(0, 4), "ripple: about the wave's height in pixels.", 0.5),
    "at": field(AT, "Where: the effect's node, the event's other node, or the event's point.", "node"),
}, required=["type"])

obj("visual", "Visual", "What a node looks like: exactly one of model, mesh, item, block.", {
    "mesh": field(ID, "A polygon model, assets/<namespace>/diegesis/meshes/<path>.obj; one unit is one pixel. Needs texture."),
    "texture": field(ID, "The mesh's texture, a sprite of the block atlas: mymod:block/chess/king for"
                         " assets/mymod/textures/block/chess/king.png, or any vanilla block texture. With a model: every"
                         " face drawn from this sprite instead of its own, at the same place on the sheet."),
    "model": field(ID, "A block model id, e.g. mymod:diegesis/flask for assets/mymod/models/diegesis/flask.json"
                       " (every model under models/diegesis/ is loaded by itself; others need"
                       " DiegesisClient.registerModel)."),
    "item": field(ID, "An item id, drawn like an item frame shows it."),
    "block": field(BLOCK_STATE, "A block state as in commands: \"minecraft:lever[face=floor,facing=north]\"."),
    "anchor": field(VEC3, "The point of the model (its own pixels) that sits on the node's position; the default is the"
                          " centre of the model's bottom.", [8, 0, 8]),
    "tint": field(COLOR, "ARGB colour multiplied into the model; alpha below FF makes it see-through.", "#FFFFFFFF"),
    "translucent": field(BOOL, "The model has see-through textures (glass): drawn after solid parts, sorted.", False),
    "emissive": field(BOOL, "Drawn at full brightness.", False),
    "double_sided": field(BOOL, "Faces are drawn from behind too: the inner walls of an open glass vessel.", False),
    "glass": field(num(0, 1), "How clear the faces are where they look straight at the camera: they thicken towards a"
                              " grazing angle, as glass does. 0 draws the texture as it is. Implies translucent.", 0),
    "lit_as_block": field(BOOL, "A block model or block state lit as the world lights the station's block: faces shaded as a"
                                " block's, the light around it, smooth lighting's corner shadows. For the scene's copy of a"
                                " block it hides.", False),
    "held": field(BOOL, "At a held station, the stack in the holder's hand, drawn as an item with its own tag; nothing at a"
                        " block station. In place of model, mesh, item or block.", False),
    "item_display": field({"enum": ["none", "thirdperson_lefthand", "thirdperson_righthand", "firstperson_lefthand",
                                    "firstperson_righthand", "head", "gui", "ground", "fixed"]},
                          "Which of the item model's display transforms an item or held visual is drawn with: fixed as an item"
                          " frame shows it; none in the model's own pixels, unturned.", "fixed"),
}, oneOf=[{"required": ["model"]}, {"required": ["mesh", "texture"]}, {"required": ["item"]}, {"required": ["block"]},
          {"required": ["held"], "properties": {"held": {"const": True}}}])

obj("box", "Box", "An axis-aligned box, pixels.", {
    "from": field(VEC3, "One corner."),
    "to": field(VEC3, "The opposite corner."),
}, required=["from", "to"])

obj("grabbable", "Grabbable", "An object the player picks up with the cursor and carries.", {
    "lift": field(num(0, 64), "How high (pixels) the grip is held above the work surface.", 4),
    "sway": field(num(0, 4), "How much it leans while moving; 0 keeps it upright.", 1),
    "stay": field(BOOL, "Stays where it is dropped instead of flying back home.", False),
    "grip": field(VEC3, "The point it is held by, node pixels (a vial by its top); the middle of its hit box by"
                        " default."),
    "plane": field({"$ref": "#/definitions/grab_plane"}, "A plane of its own it moves in instead of the work surface"
                                                         " (lift and carry planes then do not apply)."),
    "contact": field(BOX, "The part that touches other things (a torch's flame), node pixels; the whole hit box when"
                          " absent."),
    "hold": field({"type": "string", "enum": ["auto", "drag", "click"]},
                  "auto: a quick click leaves it in the hand until the next click, pressing and dragging carries it until"
                  " the button is let go; drag or click: only that way.", "auto"),
})

obj("grab_plane", "GrabPlane", "A plane a grabbable moves in; its grip follows the cursor on it.", {
    "point": field(VEC3, "A point of the plane, scene pixels."),
    "normal": field(VEC3, "The plane's facing; [0, 0, -1] is an upright wall facing the block's front.", [0, 0, -1]),
    "bounds": field(BOX, "Where on the plane the grip may go, scene pixels; anywhere when absent."),
}, required=["point"])

obj("carry_plane", "CarryPlane",
    "With a height: a level carried objects rise to over an area (a vial goes up over a tall flask). Closed: an area"
    " objects may not enter (a torch stays outside a burner). Where planes overlap the highest wins.", {
        "from": field(XZ, "One corner of the area, [x, z] scene pixels."),
        "to": field(XZ, "The opposite corner."),
        "height": field(num(), "Height (scene pixels) of the object's grip over the area."),
        "blend": field(num(0, 64), "Pixels round the area over which objects climb to it (or stay away from a closed"
                                   " one).", 4),
        "closed": field(BOOL, "Objects may not enter the area.", False),
        "nodes": field({"type": "array", "items": NODE_ID}, "The grabbable nodes it applies to; all when empty."),
    }, required=["from", "to"])

obj("slot", "SlotBinding", "A place for an item of a station slot; clicked like a vanilla slot.", {
    "slot": field({"type": "string", "pattern": "^[a-z0-9_]+(\\[[0-9]+\\])?$"},
                  "The station slot: \"grid[4]\", or \"fuel\" for index 0."),
    "display": field(DISPLAY, "flat: lying on the surface; upright: standing, facing the camera side; floating:"
                              " hovering and turning.", "flat"),
    "size": field(num(1, 64), "Size of the slot (drop zone, highlight) in pixels; also of the item without"
                              " item_size.", 6),
    "item_size": field(num(0.5, 64), "Size of the shown item, when it differs from the slot's."),
    "counts": field({"type": "string", "enum": ["always", "hover", "never"]},
                    "When the stack's count is drawn; hover keeps slots close together readable.", "always"),
    "highlight": field(BOOL, "The square over the slot under the cursor; off for things that are no slots to the eye.", True),
    "count_facing": field({"type": "string", "enum": ["up", "front", "camera"]},
                          "up: the count lies on the slot; front: it stands at the item's foot facing the front; camera: at the"
                          " item's foot, always turned to the camera like a name tag.", "up"),
    "idle_highlight": field(num(0, 1), "How strongly the square shows while the cursor is elsewhere, 0..1 of the hovered one.", 0),
    "ghost": field({"type": "array", "items": STRING},
                   "What goes here, shown see-through in the empty slot to the player at the station: item ids or #tags,"
                   " taking turns."),
    "ghost_alpha": field(num(0, 1), "How opaque the ghost is.", 0.4),
    "ghost_period": field(num(0.1, 60), "Seconds each of several ghosts is shown.", 1.5),
    "ghost_display": field(DISPLAY, "How the ghost stands when not as the slot's items do, such as in a hidden slot."),
}, required=["slot"])

obj("output", "OutputBinding", "Shows a result the station logic computes; clicking takes it.", {
    "output": field(STRING, "The station output's name."),
    "display": field(DISPLAY, "How the result is shown.", "floating"),
    "size": field(num(1, 64), "Size of the item and of the click zone, pixels.", 8),
    "count_facing": field({"type": "string", "enum": ["up", "front", "camera"]},
                          "Which way the count faces: up (default), front, camera.", "up"),
}, required=["output"])

obj("control", "ControlBinding",
    "A control the player operates with the mouse. Knob/toggle turn round axis from range[0] to range[1] degrees;"
    " slider/button move along axis by that many pixels. Axis, range and pivot are in the node's own space.", {
        "control": field(STRING, "The station control (declared in the schema)."),
        "type": field({"type": "string", "enum": ["button", "toggle", "knob", "slider"]},
                      "button: click, springs back; toggle: click flips 0/1; knob: turned; slider: dragged."),
        "axis": field(VEC3, "Turn axis or travel direction. Defaults: button [0,-1,0], toggle [1,0,0], knob [0,1,0],"
                            " slider [1,0,0]."),
        "range": field({"type": "array", "items": num(), "minItems": 2, "maxItems": 2},
                       "Movement at the minimum and maximum value. Defaults: button [0,1], toggle [-25,25], knob"
                       " [135,-135], slider [0,8]."),
        "circular": field(BOOL, "A knob is grabbed anywhere and turned by circling the mouse round it; false turns it"
                                " by dragging up or right.", True),
        "pivot": field(VEC3, "The point a knob or toggle turns round, node pixels (a lever's hinge).", [0, 0, 0]),
        "base": field(VISUAL, "What stays still while the node moves (a lever's plate, a slider's track); drawn where"
                              " the node rests, not clickable."),
        "smoothing": field(num(0, 10), "Seconds the node takes to cover half the way to a new value; larger glides (a"
                                       " gauge needle on a locked control).", 0.05),
    }, required=["control", "type"])

obj("joint", "JointBinding",
    "A door, lid or drawer a tracked hand (VR) moves: held by a grip it follows the hand along its hinge (turning round"
    " axis through pivot) or slide (along axis) within range, and stays where it is let go. Where it is is the control's"
    " value, from its minimum (range[0]) to its maximum (range[1]); the station's code draws the node there. Axis, pivot and"
    " range are in the node's own space as written, without the moves its code gives it. The mouse still clicks the node.", {
        "control": field(STRING, "The station control whose value is where it stands; give it a smooth range."),
        "type": field({"type": "string", "enum": ["hinge", "slide"]}, "hinge: a door or lid turning round axis; slide: a"
                                                                       " drawer moving along axis."),
        "axis": field(VEC3, "Hinge axis or slide way. Defaults: hinge [0,1,0], slide [0,0,1]."),
        "range": field({"type": "array", "items": num(), "minItems": 2, "maxItems": 2},
                       "Degrees (hinge) or pixels (slide) at the control's minimum and maximum. Defaults: hinge [0,90],"
                       " slide [0,8]."),
        "pivot": field(VEC3, "A point on the hinge's axis, node pixels.", [0, 0, 0]),
        "latch": field(num(0, 0.5), "Let go this near to shut (a share of the range), it shuts the rest of the way, as a"
                                    " catch or a seal takes it; 0 stays wherever it is let go.", 0),
    }, required=["control", "type"])

obj("tank", "TankBinding", "Shows a station tank as liquid inside the node.", {
    "tank": field(STRING, "The station tank's name."),
    "inner": field(BOX, "The space the liquid fills, node pixels."),
    "round": field(BOOL, "The liquid is a cylinder standing in inner instead of a box.", False),
    "spout": field(VEC3, "Where liquid leaves when poured, node pixels; without one the node only receives."),
    "pour_range": field(num(0.5, 64), "How far (pixels) round another tank the cursor still counts as pointing at it.", 2.5),
    "pour_angle": field(num(0, 135), "How far (degrees) the node tips at most; it stops earlier once the liquid reaches"
                                     " the spout.", 100),
    "opening": field(VEC3, "Where poured liquid goes in, node pixels; the middle of inner's top when absent."),
    "pour_height": field(num(0, 32), "How high (pixels) over the other tank's opening the spout is held.", 3),
    "mass": field({"$ref": "#/definitions/mass"}, "Shows what the tank holds as a thick mass instead of a runny liquid."),
    "wall_gap": field(num(0, 8), "How far (pixels) the vessel's walls stand outside inner: a mass reaches across the gap to"
                                 " them, the liquid stays inside inner.", 0),
    "inset": field(num(0, 2), "How far (pixels) the drawn liquid keeps off the sides of inner, and a mass off the walls: a liquid"
                              " as wide as the vessel's inside shows through its walls.", 0.05),
}, required=["tank", "inner"])

obj("mass", "MassLook", "A thick mass in a tank: a batter, a porridge, a dough, whipped butter, ice cream. It has relief that"
    " whatever moves through it furrows, flows back as firmly as it is made, and holds what floats in it.", {
    "texture": field(ID, "A block-atlas sprite with the mass's own colours, drawn without light or shade, repeated over the"
                         " surface from the tank's middle."),
    "tint": field(COLOR, "Multiplied into the texture.", "#FFFFFFFF"),
    "firmness": field(num(0, 1), "How well it keeps its shape: 0 a batter that levels in about a second, 0.5 a porridge"
                                 " that keeps a spoon's furrows, 1 ice cream that keeps its peaks.", 0.5),
    "gloss": field(num(0, 1), "How glossy: 0 dough or mince, 1 butter or ice cream with highlights on its ridges.", 0.3),
    "grain": field(num(0, 1), "How lumpy at a small scale: 0 smooth, 1 oat flakes or crumbs.", 0.3),
    "tile": field(num(1, 256), "How many pixels one repeat of the texture covers; 16 is one texel a pixel.", 16),
    "cell": field(num(0, 16), "How many pixels one cell of its surface covers, the finest step its relief bends at; 0 for"
                              " one texel of its texture (tile / 16).", 0),
    "relief": field(num(0, 1), "How far what moves through it shapes its surface: 0 keeps it flat and shades the trail behind"
                               " whatever moved through it; 1 digs real furrows with ridges.", 0),
}, required=["texture"])

obj("emitter", "EmitterDefinition", "Gives off scene particles; code can switch it (NodeView.setEmitting).", {
    "particle": field(ID, "A particle style: diegesis:spark, bubble, droplet, splash, steam, smoke, glint, dust,"
                          " flame, or one registered with DiegesisClient.registerParticle."),
    "rate": field(num(0, 200), "Particles per second.", 4),
    "offset": field(VEC3, "Where they start, node pixels.", [0, 0, 0]),
    "velocity": field(VEC3, "Start velocity, pixels per second; turns with the node.", [0, 0, 0]),
    "spread": field(num(0, 64), "Random spread of the start position, pixels.", 0.5),
    "color": field(COLOR, "ARGB tint; the style's own colour when absent."),
    "core_color": field(COLOR, "ARGB tint of the style's core; the style's own core colour when absent."),
    "enabled": field(BOOL, "Emits from the start.", True),
    "scale": field(num(0.05, 20), "Size factor over the style's size.", 1),
    "in_liquid": field(BOOL, "Start anywhere in the node's liquid and end at its surface (bubbles); offset and"
                             " spread are then unused.", False),
}, required=["particle"])

obj("light", "LightDefinition", "The node shines on the scene (also while carried).", {
    "level": field(num(0, 15, integer=True), "Brightness like a block's light.", 14),
    "radius": field(num(1, 256), "How far it reaches, pixels.", 16),
    "color": field(COLOR, "ARGB colour of the light pool on the surface; alpha is its strength, 0 draws none.",
                   "#80FFD9A0"),
    "flicker": field(num(0, 1), "How much it wavers: 0 a steady lamp, 1 a wild flame.", 0.12),
    "offset": field(VEC3, "Where the light comes from, node pixels (the middle of a long lamp).", [0, 0, 0]),
})

obj("inventory", "InventoryLayout",
    "The player's 36 slots laid out in the scene, vanilla order: hotbar the row nearest the player, slots 9-17 the"
    " farthest; column 0 on the player's left.", {
        "pos": field(VEC3, "Centre of the slot grid, scene pixels."),
        "rotation": field(VEC3, "The grid's turn in degrees (y, x, z); flat without one.", [0, 0, 0]),
        "spacing": field(num(0.5, 32), "Pixels between slot centres.", 2.6),
        "size": field(num(0.5, 32), "Size of the items, pixels.", 2.1),
        "surface": field(BLOCK_STATE, "A block drawn as a board under the slots; without one they float."),
        "slot_color": field(COLOR, "ARGB colour of each slot's square; alpha 0 hides them.", "#66000000"),
        "show": field({"type": "string", "enum": ["always", "toggle"]},
                      "toggle: hidden until Tab (Tab hides again), shown while an item is on the cursor.", "always"),
    }, required=["pos"])

obj("inventory_drawer", "InventoryDrawer",
    "The inventory in a drawer at a side of the screen: an icon sits there, pointing at the side slides the inventory out"
    " over the scene, and while it is out it comes first. Every field is optional.", {
        "side": field({"type": "string", "enum": ["left", "right", "top", "bottom"]}, "The side of the screen.", "right"),
        "align": field(num(0, 1), "Where along that side it sits: 0 at the start (left or top), 1 at the end.", 0.5),
        "icon": field(ID, "The item drawn on the icon.", "minecraft:bundle"),
        "icon_texture": field(ID, "A 16x16 texture drawn on the icon instead, e.g. mymod:textures/gui/bag.png."),
        "hover_zone": field(num(0, 64), "How wide (GUI pixels) the strip along the side is that opens it; 0: only the"
                                        " icon does.", 10),
        "open_delay": field(num(0, 2), "Seconds the cursor must stay there, so that passing by opens nothing.", 0.08),
        "close_delay": field(num(0, 5), "Seconds it waits after the cursor left.", 0.35),
        "slide_time": field(num(0, 2), "Seconds it takes to slide.", 0.18),
        "margin": field(num(0, 64), "Gap (GUI pixels) between the open drawer and the side of the screen.", 4),
        "style": field({"type": "string", "enum": ["panel", "minimal"]},
                       "panel: the vanilla inventory panel; minimal: dark see-through squares.", "panel"),
        "background": field(COLOR, "Background of the minimal style.", "#C0101216"),
        "slot_color": field(COLOR, "Colour of a slot in the minimal style.", "#66000000"),
        "always_open": field(BOOL, "It slides out when the station opens and stays out, without an icon; Escape leaves"
                                   " the station at once.", False),
        "compact": field(BOOL, "Only the stacks the station can use (StationView.setInventoryFilter), in rows of up to"
                               " nine, the drawer no bigger than they are.", False),
        "empty_slot": field(BOOL, "A compact drawer with nothing to show keeps one empty slot instead of vanishing; with layout hotbar, false shows the empty square over the hotbar only while a stack is on the cursor.", True),
        "layout": field({"type": "string", "enum": ["rows", "hotbar"]}, "rows: the drawer at its side. hotbar: the hotbar stays where the HUD has it and"
                                                " takes clicks; over it the other stacks the station can use, in a fixed order, with"
                                                " one empty slot always.", "rows"),
        "carry_size": field(num(1, 64), "Size (pixels) of a stack taken from the drawer while it is carried over the scene;"
                                        " without it the stack keeps the size of the last one carried."),
        "extra_rows": field({"type": "integer", "minimum": 0, "maximum": 8},
                            "The hotbar layout: rows over the inventory's showing the stacks kept by another mod beyond the"
                            " inventory that the station can use; the wheel goes through the rest. 0: none.", 2),
    })

obj("pouring", "PourOptions", "How pouring looks; every field is optional.", {
    "hints": field(BOOL, "While a vessel with liquid is in the hand, tanks that would take it are marked at their"
                         " openings.", True),
    "hint_color": field(COLOR, "Colour of those marks.", "#40FFFFFF"),
    "meter": field(BOOL, "A small bar next to the cursor shows how full the tank being poured into is.", True),
    "stream": field(BOOL, "The liquid runs in a continuous stream; false leaves only drops.", True),
    "stream_width": field(num(0.05, 8), "How wide (pixels) the stream leaves the spout at full flow.", 1.4),
})

obj("interface", "InterfaceOptions", "How the interface behaves and looks; every field is optional.", {
    "hide_hud": field(BOOL, "Hide the HUD (hotbar, health, crosshair).", True),
    "hide_chat": field(BOOL, "Hide the chat.", True),
    "hide_player": field(BOOL, "Do not draw the local player's own body (others still see it).", False),
    "inventory_panel": field(BOOL, "Without an inventory layout, show the vanilla inventory panel (stations with"
                                   " items); false shows no inventory.", True),
    "show_counts": field(BOOL, "Write stack counts next to items in the scene.", True),
    "counts_on_top": field(BOOL, "Draw counts over everything.", True),
    "show_bars": field(BOOL, "A worn item in a slot shows its durability bar, as a GUI slot does.", True),
    "highlight_color": field(COLOR, "ARGB colour over the slot under the cursor.", "#4DFFFFFF"),
    "shadows": field(BOOL, "Carried things cast a shadow of their shape.", True),
    "shadow_opacity": field(num(0, 1), "How dark those shadows are.", 0.5),
    "carry_lift": field(num(0, 32), "How high (pixels) the held stack floats over the work surface.", 2.5),
    "carry_stick": field(BOOL, "The held stack settles onto the slot under the cursor.", False),
    "carry_sway": field(num(0, 4), "How much the held stack leans as it moves.", 1),
    "carry_margin": field(num(0, 256), "How far (pixels) beyond the block's sides carried things may go; no limit"
                                       " when absent."),
    "sounds": field(BOOL, "The library's quiet sounds for picking up, putting down and controls.", True),
    "hover_outline": field(BOOL, "Outline the usable object under the cursor.", True),
    "outline_color": field(COLOR, "Colour of that outline.", "#FFE6E6E6"),
    "carry_count_facing": field({"type": "string", "enum": ["up", "front", "camera"]},
                                "Which way the held stack's count faces: turned to the camera, lying flat or standing"
                                " towards the front.", "camera"),
})

TYPES = {
    "vec3": {"type": "array", "items": {"type": "number"}, "minItems": 3, "maxItems": 3,
             "description": "[x, y, z] in Blockbench pixels (16 = one block)."},
    "xz": {"type": "array", "items": {"type": "number"}, "minItems": 2, "maxItems": 2,
           "description": "[x, z] in scene pixels."},
    "color": {"oneOf": [{"type": "string", "pattern": "^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$"}, {"type": "integer"}],
              "description": "\"#RRGGBB\", \"#AARRGGBB\" or an ARGB integer."},
    "resource_location": {"type": "string", "pattern": "^([a-z0-9_.-]+:)?[a-z0-9_./-]+$",
                          "description": "A namespaced id, e.g. \"mymod:diegesis/flask\"."},
    "node_id": {"type": "string", "pattern": "^[a-z0-9_]+$", "description": "Lower case letters, digits and _."},
    "block_state": {"oneOf": [{"type": "string"}, {"type": "object"}],
                    "description": "\"minecraft:lever[face=floor]\", or vanilla's {\"Name\": ..., \"Properties\": ...}."},
    "sound_cue": {"oneOf": [{"const": False}, {"$ref": "#/definitions/resource_location"},
                            {"$ref": "#/definitions/sound_cue_object"}],
                  "description": "false for silence, a sound id, or {\"id\", \"volume\", \"pitch\"}."},
}

ROLES = ["grabbable", "slot", "output", "control"]
ONE_ROLE = {"not": {"anyOf": [{"required": [a, b]} for i, a in enumerate(ROLES) for b in ROLES[i + 1:]]}}


def build_object(name, loose):
    java, description, fields, required, extra = OBJECTS[name]
    props = {}
    for key, schema in fields.items():
        props[key] = {"anyOf": [schema, {"type": "null"}], "description": schema.get("description", "")} if loose else schema
    out = {"type": "object", "description": description, "properties": props,
           "patternProperties": {"^\\$": {}}, "additionalProperties": False}
    if not loose:
        if required:
            out["required"] = required
        out.update(extra)
        if name == "node":
            out.update(ONE_ROLE)
    return out


def schema_for(root, loose_root):
    """The scene schema (root = scene) or the template schema (root = a node without required fields)."""
    defs = dict(TYPES)
    for name in OBJECTS:
        defs[name] = build_object(name, False)
    # A node with a template: every field may be partial (it is merged first) or null (removes the template's).
    loose = {}
    for name in OBJECTS:
        if name in ("scene",):
            continue
        loose[name] = build_object(name, True)
    for name, schema in loose.items():
        defs[name + "_partial"] = rewrite_refs(schema)
    node = defs["node"]
    defs["node"] = {"if": {"type": "object", "required": ["template"]},
                    "then": {"allOf": [{"$ref": "#/definitions/node_partial"}], "required": ["id"]},
                    "else": node}
    defs["node_strict"] = node
    # draft-07 ignores keywords next to "$ref", so references that carry siblings go through allOf.
    top = {"allOf": [{"$ref": "#/definitions/" + ("node_partial" if loose_root else root)}]}
    out = {"$schema": "http://json-schema.org/draft-07/schema#",
           "$id": BASE_URL + ("node.schema.json" if loose_root else "scene.schema.json"),
           "title": "Diegesis node template" if loose_root else "Diegesis scene",
           "description": ("A node template, assets/<namespace>/diegesis/nodes/<path>.json: node fields without an id;"
                           " a scene node naming it with \"template\" starts from them." if loose_root
                           else OBJECTS["scene"][1])}
    out.update(top)
    out["definitions"] = defs
    return out


def rewrite_refs(schema):
    """In partial objects, nested objects are partial too (a template's control may lack its type)."""
    text = json.dumps(schema)
    for name in OBJECTS:
        if name not in ("scene", "node"):
            text = text.replace('"#/definitions/%s"' % name, '"#/definitions/%s_partial"' % name)
    return json.loads(text)


def write():
    OUT.mkdir(parents=True, exist_ok=True)
    for file, root, loose in (("scene.schema.json", "scene", False), ("node.schema.json", "node", True)):
        (OUT / file).write_text(json.dumps(schema_for(root, loose), indent=2) + "\n", encoding="utf-8", newline="\n")
        print("wrote", (OUT / file).relative_to(ROOT))


def codec_fields(java):
    path = ROOT / "common/src/main/java/com/pockyl/diegesis/api/scene" / (java + ".java")
    text = path.read_text(encoding="utf-8")
    names = set(re.findall(r'StrictCodecs\.optional\([^;]*?"([a-z0-9_]+)"', text))
    names |= set(re.findall(r'fieldOf\("([a-z0-9_]+)"\)', text))
    return names


def check():
    import jsonschema
    problems = []
    transform = codec_fields("Transform")
    for name, (java, _, fields, _, _) in OBJECTS.items():
        expected = codec_fields(java)
        if name == "node":
            expected |= transform | {"template", "repeat"}
        # Two records in one file: a gesture and the track of one of its parts.
        if name == "entity_gesture":
            expected -= {"rotate", "move"}
        elif name == "entity_track":
            expected &= {"rotate", "move"}
        if expected != set(fields):
            problems.append("%s (%s.java): code has %s, schema has %s" % (
                name, java, sorted(expected - set(fields)), sorted(set(fields) - expected)))
    scene_schema = schema_for("scene", False)
    node_schema = schema_for("node", True)
    templates = list(ROOT.glob("common/src/main/resources/assets/*/diegesis/nodes/**/*.json"))
    for path, schema in [(p, node_schema) for p in templates]:
        errors = list(jsonschema.Draft7Validator(schema).iter_errors(json.loads(path.read_text(encoding="utf-8"))))
        for error in errors:
            problems.append("%s: %s at %s" % (path.relative_to(ROOT), error.message, list(error.absolute_path)))
    # The schema must accept a scene that uses the common parts, and reject what the codecs reject.
    good = {"interface": {"hide_hud": True}, "nodes": [
        {"id": "lever", "template": "diegesis:control/lever", "pos": [8, 12, 8]},
        {"id": "gem", "pos": [4, 10, 4], "visual": {"item": "minecraft:diamond"}}]}
    for error in jsonschema.Draft7Validator(scene_schema).iter_errors(good):
        problems.append("schema rejects a good scene: %s at %s" % (error.message, list(error.absolute_path)))
    bad = [{"nodes": [{"id": "a", "pos": [1, 2]}]}, {"interface": {"carry_lfit": 3}},
           {"nodes": [{"id": "a", "grabbable": {}, "slot": {"slot": "x"}}]},
           {"nodes": [{"id": "a", "visual": {"model": "x:y", "item": "minecraft:stick"}}]},
           {"nodes": [{"id": "Bad"}]}, {"nodes": [{"id": "k", "control": {"control": "gas"}}]},
           {"nodes": [{"template": "diegesis:control/knob"}]}]
    for sample in bad:
        if jsonschema.Draft7Validator(scene_schema).is_valid(sample):
            problems.append("schema accepts a bad scene: %s" % json.dumps(sample))
    good = {"$schema": BASE_URL + "scene.schema.json",
            "nodes": [{"id": "k", "template": "diegesis:control/knob", "control": {"control": "gas", "base": None}}]}
    if not jsonschema.Draft7Validator(scene_schema).is_valid(good):
        problems.append("schema rejects a templated node")
    print("checked %d templates" % len(templates))
    for problem in problems:
        print("PROBLEM:", problem)
    return not problems


if __name__ == "__main__":
    write()
    if "--check" in sys.argv and not check():
        sys.exit(1)
