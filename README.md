<p align="center">
  <img src="common/src/main/resources/logo.png" alt="Diegesis" width="160">
</p>

<h1 align="center">Diegesis</h1>

<p align="center">
  <b>A library for block interfaces inside the world.</b> Using a block moves the camera to it, and the player works with
  its 3D parts directly, with no menu screen.
</p>

<p align="center">
  <a href="https://www.curseforge.com/minecraft/mc-mods/diegesis"><img alt="CurseForge downloads" src="https://img.shields.io/curseforge/dt/1790227?logo=curseforge&label=CurseForge&color=F16436"></a>
  <a href="https://www.curseforge.com/minecraft/mc-mods/diegesis/files"><img alt="Minecraft 1.20.1, 1.21.1, 1.21.11, 26.1.2, 26.2, 26.3 and 26.4.1" src="https://img.shields.io/badge/Minecraft-1.20.1%20%7C%201.21.1%20%7C%201.21.11%20%7C%2026.1.2%20%7C%2026.2%20%7C%2026.3%20%7C%2026.4.1-62B47A"></a>
  <a href="https://files.minecraftforge.net"><img alt="Forge" src="https://img.shields.io/badge/Loader-Forge-DFA86A"></a>
  <a href="https://neoforged.net"><img alt="NeoForge" src="https://img.shields.io/badge/Loader-NeoForge-D7742F"></a>
  <a href="https://fabricmc.net"><img alt="Fabric" src="https://img.shields.io/badge/Loader-Fabric-C6BBA5"></a>
  <a href="docs/README.md"><img alt="Documentation" src="https://img.shields.io/badge/Docs-guide%20%26%20cookbook-4A6CB0"></a>
  <a href="https://discord.gg/mGkPKccJEf"><img alt="Discord: Pocky's Kitchen" src="https://img.shields.io/badge/Discord-Pocky's%20Kitchen-5865F2?logo=discord&logoColor=white"></a>
  <a href="LICENSE"><img alt="License MIT" src="https://img.shields.io/badge/License-MIT-blue"></a>
</p>

<p align="center">
  <img src="docs/showcase/soup.gif" alt="The cooking pot of Hands-On Delight, built with Diegesis" width="640">
  <br>
  <i>The cooking pot of <a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-delight">Hands-On Delight</a>, built with Diegesis.</i>
</p>

Diegesis adds nothing to the game by itself. Other mods use it to build block interfaces without menu screens. A
mod describes a **station** in Java (which blocks open it, what state it keeps, what the rules are) and a **scene** in
JSON (what is drawn where and what can be touched). Diegesis moves the camera to the block, handles the clicks and
dragging, keeps the state in sync with the server and shows it to other players.

## Built with Diegesis

- 🍲 **[Hands-On Delight](https://www.curseforge.com/minecraft/mc-mods/hands-on-delight)** - the cooking pot, cutting
  board and skillet of [Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight) open right in
  the world ([source](https://github.com/Pocky-l/handson-delight)).

Made something with Diegesis? Open an issue and it will be listed here.

## Features

- 🎥 **Camera** - using a station block moves the camera to a point set in the scene. Other players see you look at the
  block. With stations side by side, the cursor at the edge of the screen or A and D fly the camera over to the next one.
- 🧱 **Scenes from Blockbench** - nodes show [Blockbench](https://www.blockbench.net) models, items or blocks. They can
  be nested, moved, turned, scaled, faded and made to glow.
- 📦 **Item slots** - clicks work as in a vanilla menu, including shift-click, double click and dragging a stack across
  slots. The inventory stays at the bottom of the screen, slides in as a drawer or is laid out in the scene.
- ✋ **Carried objects** - the player picks objects up and moves them over the block. They lag slightly behind the
  cursor, lean and cast a shadow.
- 🫙 **Free placing** - items are put down anywhere on a station's shelves, turned and sized by hand, stacked into piles
  that move as one, flat things standing or lying. With physics on they fall, tip over and push each other, land with
  their own sound, and lanterns among them light the shelves.
- 🎛️ **Controls** - toggles, buttons, knobs and sliders. A lever, a switch, a button, a knob and a slider come ready to
  use with one line in a scene.
- 💧 **Liquids and pouring** - tanks hold real amounts of liquid that sway and ripple. Point a vessel at a tank to pour
  into it. The server checks every pour.
- ✨ **Particles, light and sound** - sparks, bubbles, steam, smoke and more, glowing parts that light up what is near
  them, and quiet station sounds a resource pack can replace.
- 🎯 **Triggers and events** - a carried object or the stack in the hand reports what it touches, dips into or holds over a
  flame, placed things report knocks, landings and falls, and zones react to the cursor.
- 🎆 **Reactions without code** - a scene file plays sparks, sounds, flashes of light or ripples when something happens,
  swaps or silences the library's sounds, and can show an effect to everyone nearby.
- 📖 **Recipe book** - a ready book that hangs beside a station and lists its recipes, what you can make now first, with
  tabs, a search and the recipes made lately. The player moves and sizes it, and a mod only gives it the recipes.
- 🧩 **Open to other mods** - any mod can listen to any station, refuse what it should not take, and add its own client
  effects beside the station's own.
- 🪑 **Multiblocks and seats** - a station can cover several blocks and seat several players, each with their own view.
- 🐄 **Stations at animals** - a station can belong to a kind of animal or other entity. Using one flies the camera to it,
  the animal stands still and turns its head to you, and what you leave on it stays with it.
- 🔌 **Blocks from other mods** - a station can sit on another mod's block and use that block's inventory, so hoppers
  keep working.
- 🌐 **Client-only or server** - client stations work on any server. Server stations check every action and share one
  state between all players.
- 🔄 **Hot reload** - F3+T reloads scene files while the game runs, and a mistyped field is reported with its name.
- 🐞 **Debug view** - F3+B or `/diegesis debug` shows every hit box, node id and slot.
- 🌈 **Shaders** - scenes are drawn like entities and item frames, so shader packs handle them the same way.
- 📚 **Documentation** - a guide, a cookbook and a JSON schema for scene files.

## Quick start

Common code (both sides):

```java
public static final StationType LAB_TABLE = Diegesis.station(new ResourceLocation("mymod", "lab_table"))
        .blocks(MyBlocks.LAB_TABLE.get())
        .schema(StationSchema.builder()
                .slots("rack", 3)
                .control("gas", ControlSpec.range(0, 1, 0))
                .build())
        .logic(LabTableLogic::new)      // optional server rules: outputs, buttons, custom actions
        .register();
```

Scene, `assets/mymod/diegesis/scenes/lab_table.json` (Blockbench pixels, block facing north):

```json
{
  "camera": {"position": [8, 32, -6], "target": [8, 16, 8], "fov": 55},
  "nodes": [
    {"id": "flask", "pos": [8, 16, 9], "visual": {"model": "mymod:diegesis/flask", "translucent": true},
     "grabbable": {"lift": 3}},
    {"id": "rack_0", "pos": [3, 16, 12], "slot": {"slot": "rack[0]", "display": "upright"}},
    {"id": "gas_knob", "template": "diegesis:control/knob", "pos": [13, 16, 3], "scale": 0.6,
     "control": {"control": "gas"}}
  ]
}
```

The camera keeps the width of a 16:9 shot in narrower windows: add `"keep_width": 0` to keep its height instead, or another
width / height for a shot framed for another shape.

Ready controls: `diegesis:control/lever`, `switch`, `button`, `knob` and `slider`. A node template is a node file
without an `id` in `assets/<namespace>/diegesis/nodes/`; the scene's own fields are laid over it (objects merge field
by field, `null` removes one). Your own control looks the same way: a moving `visual`, and `"base"` inside `control`
for the part that stays still, with `"pivot"` for the point a lever or knob turns round.

Interface options (all optional, defaults shown):

```json
"interface": {
  "hide_hud": true, "hide_chat": true, "hide_player": false,
  "inventory_panel": true, "show_counts": true, "counts_on_top": true, "show_bars": true, "highlight_color": "#4DFFFFFF",
  "shadows": true, "shadow_opacity": 0.5,
  "carry_lift": 2.5, "carry_stick": false, "carry_sway": 1.0, "sounds": true
}
```

Add `"carry_margin": 6` to keep carried things within 6 pixels of the block's sides (no limit by default).

The HUD slides away while the player works and comes back after (all optional, defaults shown); the vignette and other
whole-screen overlays stay unless `keep_vignette` is `false`, and F1 hides the station's own interface unless `hide_with_f1` is
`false`:

```json
"hud": {"slide": true, "seconds": 0.3, "keep_vignette": true, "hide_with_f1": true}
```

The player's own model works at the station too, and everyone around sees it: it walks up, stands in a calm pose, looks at and
reaches for what the player works on and plays a small gesture for each thing they do. Only the drawn model moves, the player
stays where they stood. The working player does not see their own body (`"self": "hands"` shows their arms in the scene).
While the player looks into the station's book the model reads one of its own (`book`).
All optional, the main defaults shown; poses and gestures are named data a scene can add to or replace
([docs/scenes.md](docs/scenes.md#player)):

```json
"player": {
  "animation": true, "self": "hidden", "hide_held": true, "idle": "work", "breath": 1, "look": 1, "swing": true, "fit": "required",
  "walk": {"enabled": true, "max_distance": 4, "speed": 3.4, "gap": 2},
  "reach": {"arm": "main", "min_stretch": 0.75, "max_stretch": 1.35, "lean": 28, "twist": 25, "lift": 1.5, "speed": 1},
  "gestures": {"stir": {"hold": true, "circle": 3, "period": 0.9}},
  "on": {"stroke@spoon": "stir"},
  "grips": {"spoon": [0, 9, 0]},
  "book": {"enabled": true, "nodes": ["book_open"], "size": 1, "linger": 0.9, "pose": "read"}
}
```

The inventory can live in the scene instead of the screen panel:
`"inventory": {"pos": [8, 15.2, -5.4], "rotation": [-18, 0, 0], "spacing": 2.2, "size": 1.75, "slot_color": "#66000000"}`
(add `"surface": "<block state>"` for a board under the slots).

With tracked hands (VR through Vivecraft) a door, lid or drawer follows the hand along its hinge or runners and stays where it
is let go, and a thing in the hand takes the size it will have on a station's shelf and stays exactly where and as turned as
the hand lets go of it (`"hand_snap": 6` in `placing`: degrees within which it settles square). The node names the control
that keeps where it stands ([docs/scenes.md](docs/scenes.md#joint)):
`"joint": {"control": "open", "type": "hinge", "axis": [0, 1, 0], "range": [0, 90], "pivot": [0, 0, 0], "latch": 0}`
(`"type": "slide"` and a range in pixels for a drawer).

A station held in the hand (a rod, a book) lies on the hand that holds it and turns with the wrist, while the other hand works on
it ([docs/scenes.md](docs/scenes.md#on_hand)). Without this block it hangs in the air in front of the player:
`"on_hand": {"at": [8, 8, 8], "rotation": [0, 0, 0], "size": 1, "ease": 0}`
(`at` is the point in the palm; `"ease": 0.1` holds a book steady).

Effects on events, written in the scene (all optional): sparks where a blade touches the grindstone, a sound swapped:

```json
"feedback": {
  "sounds": {"put_down": "mymod:station.clink"},
  "reactions": [{"on": "contact", "other": "grindstone", "steps": [
    {"type": "particles", "style": "diegesis:spark", "count": 6, "at": "point"}]}]
}
```

Client code (optional): `DiegesisClient.registerBehavior(id, MyBehavior::new)` for animations, sounds and effects that
react to the state and to what the player does. Another mod's station: `Diegesis.addListener` on both sides,
`DiegesisClient.addBehavior` on the client.

## Documentation

| Page | What is in it |
|---|---|
| [Getting started](docs/getting-started.md) | The dependency, a first station and scene, trying it in game. |
| [Scenes](docs/scenes.md) | Every field of a scene file, node templates, ready controls, debugging. |
| [Stations](docs/stations.md) | The station builder, schema, logic, state in a block entity, multiblocks. |
| [Client](docs/client.md) | Behaviours, node animation, scene events, effects, particles, liquids, sounds, the recipe book. |
| [Cookbook](docs/cookbook.md) | A board game, crafting on a block, a lever and a lamp, a gauge, pouring, a burner. |
| [JSON Schema](docs/schema/scene.schema.json) | Add `"$schema": "https://raw.githubusercontent.com/Pocky-l/diegesis/main/docs/schema/scene.schema.json"` to a scene for completion and checks in the editor. |

Questions about the API or a station you are building can go to [Pocky's Kitchen](https://discord.gg/mGkPKccJEf), our
Discord server.

## Compatibility

[![Embeddium](https://raw.githubusercontent.com/Pocky-l/diegesis/main/docs/compat/embeddium.png)](https://www.curseforge.com/minecraft/mc-mods/embeddium) ✅ **[Embeddium](https://www.curseforge.com/minecraft/mc-mods/embeddium)** - scenes, hidden blocks and particles draw as usual

[![Oculus](https://raw.githubusercontent.com/Pocky-l/diegesis/main/docs/compat/oculus.png)](https://www.curseforge.com/minecraft/mc-mods/oculus) ✅ **[Oculus](https://www.curseforge.com/minecraft/mc-mods/oculus)** - checked with and without a shader pack, liquids and glass included

[![Blur](https://raw.githubusercontent.com/Pocky-l/diegesis/main/docs/compat/blur.png)](https://modrinth.com/mod/blur-forge) ✅ **[Blur (Forge)](https://modrinth.com/mod/blur-forge)**, [![ReBlured](https://raw.githubusercontent.com/Pocky-l/diegesis/main/docs/compat/blur.png)](https://modrinth.com/mod/reblured) ✅ **[ReBlured](https://modrinth.com/mod/reblured)** and [![Blur+](https://raw.githubusercontent.com/Pocky-l/diegesis/main/docs/compat/blur_plus.png)](https://modrinth.com/mod/blur-plus) ✅ **[Blur+](https://modrinth.com/mod/blur-plus)** - stations stay sharp, other screens keep their blur

## Installation

1. Install [Forge](https://files.minecraftforge.net) for Minecraft 1.20.1, [NeoForge](https://neoforged.net) for 1.21.1,
   1.21.11, 26.1.2, 26.2, 26.3 or 26.4.1, or [Fabric](https://fabricmc.net) (with
   [Fabric API](https://www.curseforge.com/minecraft/mc-mods/fabric-api)) for any of these versions.
2. Put the jar into the `mods` folder of the client, and of the server for server stations. Client and server need the
   same version of Diegesis.

### Settings for VR

Standing in VR with [Vivecraft](https://www.curseforge.com/minecraft/mc-mods/vivecraft) you work the stations with your own
hands. `config/diegesis-hands.properties` changes how; a change in the file works at once, without a restart:

| Setting | Default | Meaning |
|---|---|---|
| `open_near` | `true` | A station opens as soon as your hand comes near it, and those beside it with it. `false`: only when you use its block or squeeze a hand right at it. |
| `board_follow` | `true` | The inventory board goes with you as you walk and turn. `false`: it stays where it appeared until you walk out of its reach. |
| `board` | `body` | `body`: the board hangs before you. `wrist`: it is at your off hand when you turn its palm to your face. |
| `board_level`, `board_ahead`, `board_turn`, `board_tilt` | `0.55`, `0.22`, `0`, `60` | Where it hangs: the share of your eyes' height, metres ahead of you, degrees round you to the right and its tilt. The handle at its right edge sets the first three. |
| `board_aside` | `false` | `true`: the board swings aside when it hides the part of the station you look at. Not with `board_follow=false`. |

## Building

```sh
./gradlew build                  # forge/build/libs and fabric/build/libs
./gradlew :forge:runGameTestServer
```

## Credits

- Author: **Pocky**.

<!-- more-mods:start -->
## More mods by Pocky

**🌦️ Weather & nature**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hoarfrost-snow-blizzards"><img src="docs/more-mods/hoarfrost.png" width="48" alt="Hoarfrost: Snow & Blizzards"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hoarfrost-snow-blizzards"><b>Hoarfrost: Snow & Blizzards</b></a> - seven kinds of snowfall, a living wind and soft snow on the land (<a href="https://github.com/Pocky-l/hoarfrost">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/petrichor-rain-storms"><img src="docs/more-mods/petrichor.png" width="48" alt="Petrichor: Rain & Storms"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/petrichor-rain-storms"><b>Petrichor: Rain & Storms</b></a> - realistic rain, puddles, drips and branching lightning (<a href="https://github.com/Pocky-l/petrichor">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/rustling-leaves"><img src="docs/more-mods/rustling_leaves.png" width="48" alt="Rustling Leaves"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/rustling-leaves"><b>Rustling Leaves</b></a> - falling leaves and leaf piles you can wade through and rake, client-side (<a href="https://github.com/Pocky-l/rustling-leaves">source</a>)</td>
  </tr>
</table>

**🎨 Graphics & performance**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/turbo-for-distant-horizons"><img src="docs/more-mods/dhturbo.png" width="48" alt="Turbo for Distant Horizons"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/turbo-for-distant-horizons"><b>Turbo for Distant Horizons</b></a> - Distant Horizons terrain generated several times faster (<a href="https://github.com/Pocky-l/dhturbo">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/shaders/pocky-shaders"><img src="docs/more-mods/pocky_shaders.png" width="48" alt="Pocky Shaders"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/shaders/pocky-shaders"><b>Pocky Shaders</b></a> - a cosy, natural shader pack that shows the weather of these mods (<a href="https://github.com/Pocky-l/pocky-shaders">source</a>)</td>
  </tr>
</table>

**🎄 Decoration**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/deck-the-fir"><img src="docs/more-mods/deck_the_fir.png" width="48" alt="Deck the Fir"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/deck-the-fir"><b>Deck the Fir</b></a> - a Christmas tree to decorate by hand with any item, lights and garlands (<a href="https://github.com/Pocky-l/deck-the-fir">source</a>)</td>
  </tr>
</table>

**🔮 Magic**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hextale"><img src="docs/more-mods/hextale.png" width="48" alt="HexTale"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hextale"><b>HexTale</b></a> - hextech magic to research, distil and bind with runes, inspired by Arcane and Thaumcraft (<a href="https://github.com/Pocky-l/HexTale">source</a>)</td>
  </tr>
</table>

**⚡ Tech & energy**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/mekanism-advancedgenerators"><img src="docs/more-mods/mekanismadvancedgenerators.png" width="48" alt="Mekanism Advanced Generators"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/mekanism-advancedgenerators"><b>Mekanism Advanced Generators</b></a> - nine tiers of solar panels, big solar generators, cubes and cables for Mekanism (<a href="https://github.com/Pocky-l/Mekanism-MoreSolarPanels">source</a>)</td>
  </tr>
</table>

**🛠️ Server tools**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/inventory-backups"><img src="docs/more-mods/inventorybackups.png" width="48" alt="Inventory Backups"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/inventory-backups"><b>Inventory Backups</b></a> - inventory and ender chest backups with one-click restore for admins (<a href="https://github.com/Pocky-l/inventory-backups">source</a>)</td>
  </tr>
</table>

**🧩 Libraries & addons**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-cobblemon"><img src="docs/more-mods/handson_cobblemon.png" width="48" alt="Hands-On Cobblemon"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-cobblemon"><b>Hands-On Cobblemon</b></a> - hold the Pokedex, pet your Pokemon and work Cobblemon's machines with your own hands (<a href="https://github.com/Pocky-l/handson-cobblemon">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-delight"><img src="docs/more-mods/handson_delight.png" width="48" alt="Hands-On Delight"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-delight"><b>Hands-On Delight</b></a> - cook in Farmer's Delight with your own hands, right on its blocks (<a href="https://github.com/Pocky-l/handson-delight">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-fishing"><img src="docs/more-mods/handson_fishing.png" width="48" alt="Hands-On Fishing"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-fishing"><b>Hands-On Fishing</b></a> - build your fishing rod by hand and reel in live fish, alone or with other fishing mods (<a href="https://github.com/Pocky-l/handson-fishing">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-furniture"><img src="docs/more-mods/handson_furniture.png" width="48" alt="Hands-On Furniture"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-furniture"><b>Hands-On Furniture</b></a> - open MrCrayfish's fridges, cabinets and drawers by hand and put food anywhere on their shelves (<a href="https://github.com/Pocky-l/handson-furniture">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-lets-do"><img src="docs/more-mods/handson_letsdo.png" width="48" alt="Hands-On Let's Do"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-lets-do"><b>Hands-On Let's Do</b></a> - work at the Let's Do stations with your own hands, right where they stand (<a href="https://github.com/Pocky-l/handson-letsdo">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-vanilla"><img src="docs/more-mods/handson_vanilla.png" width="48" alt="Hands-On Vanilla"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-vanilla"><b>Hands-On Vanilla</b></a> - craft and smelt with your own hands, right on the crafting table and the furnace, client-side (<a href="https://github.com/Pocky-l/handson-vanilla">source</a>)</td>
  </tr>
</table>

<!-- more-mods:end -->

## License

[MIT](LICENSE)
