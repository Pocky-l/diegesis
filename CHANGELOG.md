# Changelog

All notable changes to this mod are documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0-beta.36+1.20.1] - 2026-12-29
### Fixed
- When another mod's recipe or item fails while a station asks about it, the game no longer crashes: the station leaves that item or that part of the scene out and writes the error to the log.
- A thing that opens in your hand, such as a journal or a fishing rod, opens and stays open while you move: flying, falling, gliding or riding. Before, it shut as soon as you were 1.5 blocks away.
- It also stays before your face as you move, and players near you see it there.

## [1.0.0-beta.35+1.20.1] - 2026-12-28
### Fixed
- Going over to a neighbouring station with A, D or the mouse keeps you on the same side of the row. Before, the next station could turn sideways, and you walked round it.
- Fabric, for mod makers: a scene that hides its block and draws the block's own state with `lit_as_block` shows it whichever way the block faces. Before, it was missing when the block faced north.

## [1.0.0-beta.34+1.20.1] - 2026-12-27
### Fixed
- Fabric: a block's station opens again when another mod takes the click first, such as [Visual Workbench](https://www.curseforge.com/minecraft/mc-mods/visual-workbench).

## [1.0.0-beta.33+1.20.1] - 2026-12-27
### Added
- Scene option `camera.parallax`: the camera leans a little after the cursor and shows more of the side you reach for. It keeps still while something is held.
- Scene option `camera.orbit.keys.pitch`: forward and back swing the camera up and down over the station.
- Scene option `ghost_display`: how the see-through hint of an empty slot stands when the mod draws the slot's thing itself.
- For mod makers: `FirstPersonHands` takes the player's own hand from a mod that draws the hands itself, such as Punchy!, while your mod draws it, and tells whether you may.
- For mod makers: `FirstPersonHands.isDrawn` tells whether the game draws a hand of the player's now.
- For mod makers: `OtherAnimationMods.animates` tells whether another mod plays an animation on a player now.
- For mod makers: `SmoothTexture` draws a painted picture smoothly instead of in pixels, and reads it in the background beforehand.
- For mod makers: a book of spreads can have its own paper for each page (`BookSource.paper`), of any size.
- For mod makers: `PageStyle` sets the size of a book's pages on its covers, their ink, and whether the ribbon and the page arrows show.
- For mod makers: a book can have a body of its own, cut from its item's model (`BookBody`), so the book that opens is the one the player held.
- For mod makers: `BookStyle.withFromHand` lets a held book fly out of the hand and back into it.
- For mod makers: `PageStyle` can bend a page as it turns (`withCurls`) and make the page arrows smaller (`withArrowSize`).
- For mod makers: `BookSource.linked` answers a click on a link that is no page, such as a choice on a page.
- For mod makers: `BookStyle.withSway` sets how much an open book floats as it hangs, and whether it keeps still while the cursor is on a link.
- For mod makers: `BookSource.besideDrawer` draws what sticks out of an open book past its right page, such as bookmarks, and it can be clicked.

### Fixed
- Going over from a station with a turned camera to the one beside it: the new station is no longer seen turned the same way.
- First-person Model: leaving a station no longer flashes your own body before your eyes for a frame.
- First-person Model: its body stays away while a mod built on Diegesis draws your hand. Before, it covered the view.
- First-person Model and mods like it: a hand animation no longer draws a second arm beside the body's.
- Epic Fight with Serious Player Animations or Custom Player Animations: a hand animation gives way to Epic Fight from the start, not only after the first station.
- Punchy!: a hand animation that gives way to Punchy!'s hands no longer stops the swing of your hand or pulls down what you hold.
- Punchy!: a hand animation gives way only while Punchy! draws that hand. With Punchy! switched off, or with an item it leaves to Minecraft, you see the animation again.
- Punchy!: if you switch Diegesis off in Punchy!'s menu, or use a Punchy! too old to share the hands, you no longer see two hands during an animation.
- A mod that plays a sound outside the game's own thread no longer crashes the game during a hand animation.

## [1.0.0-beta.31+1.20.1] - 2026-12-25
### Fixed
- Forge: blocks open their stations again beside a mod that adds data of its own to every menu. Before, the camera moved and the block's usual screen opened instead.
- Forge: the fishing rod you build in your hands (Hands-On Fishing) is no longer hidden or cut by a wall right in front of you, with or without a shader pack.
- An open recipe book or journal costs less to draw, most of all while a page turns: the picture it is drawn into is kept instead of being made anew many times a second.
- A recipe book or journal you move slowly with the mouse no longer jerks back and forth. The same goes for anything else you drag at a station.
- A book or rod opened from the hand while you walk or look around leaves the hand from where you see it and comes back to the same spot. Before, it jumped at both ends.

## [1.0.0-beta.30+1.20.1] - 2026-12-25
### Added
- VR: `open_near=false` in `config/diegesis-hands.properties` keeps stations from opening as you walk up to them. They open when you use the block or squeeze a hand right at it.
- VR: `board_follow=false` in the same file keeps the inventory board where it appeared instead of moving with you. Walk out of its reach and it comes to you again.

### Fixed
- A block on a ship of Valkyrien Skies or Create: Interactive opens its own screen instead of a station. Before, the camera flew off into an empty sky or the station shut at once.

## [1.0.0-beta.29+1.20.1] - 2026-12-23
### Added
- For mod makers, VR: `WorldHands` gives a mod the player's tracked hands and headset anywhere in the world, and a `HandUse` takes a hand's grip there. Experimental.
- For mod makers, VR: `HandLook` draws what a hand holds in place of the game's item, and `HandUse.stillsSwing` and `stillsUse` keep Vivecraft from hitting with it or eating it.
- For mod makers, VR: `AirThing` is a thing that hangs in the world for the hands to work, `HandBeam` points at it, and `Book.openInAir` is a book of pages there.
- For mod makers, VR: `WorldHands.button` and `isTriggerDown` tell the trigger from the grip, `typeInto` takes typed letters, `openStation` opens a station by code.
- VR: held stations (a rod or a book opened from the hand) are worked by hand while standing, with no screen and no camera flight. Pressing use again closes.
- VR: a page of a book held in one hand is turned by taking its outer edge with the other and carrying it over the spine.
- VR: scene nodes with `touch_screen` are displays worked by the fingertip, or from further off by a thin beam and the trigger.
- Scene option `on_hand` and `StationBehavior.onHand`: the scene of a held station lies on the tracked hand that holds the item.
- `DiegesisClient.openHeldByGesture` and `closeHeld`: a mod opens a held station by a gesture of its own.
- `StationType.Builder.opensByTouch()`: in VR such a station opens by a grip or a touch, not by a hand coming near.
- `StationView.leave()`: a station can be left from its own code. `HandFeel.SOFT`: a soft thing under the palm.
- Particle styles can have a core (`core`, `core_color`): a second layer of sprites in a colour of its own.

### Fixed
- VR: typing in the search of a recipe book works at a station you work at by hand. The letters no longer go to the game's keys.
- VR: what the hands hold from the hotbar is no longer drawn over the hands at a station.
- VR: enchanted things in tracked hands glint again, and their parts cover each other as they should.
- A rod's or book's scene no longer stays in the air when it is closed right after an action on a slow connection.
- With [Jacaranda](https://modrinth.com/mod/jacaranda) a rare or enchanted item in a recipe book no longer covers the whole book in purple.

## [1.0.0-beta.28+1.20.1] - 2026-12-15
### Added
- `StationBehavior.onInventoryClick`: a station can take any left or right click on a stack of the inventory, not only Shift + click. Stations that use `onInventoryShiftClick` work as before.
- `BookStyle.withKeepPointed(true)` keeps the right page of a book on the recipe pointed at last, as the book did before.

### Fixed
- The item counts of stations around you no longer show through walls and through the station's own block. At the station you work at they still stand over everything, so no item ever covers its number.
- Punchy!: a hand motion of an addon (lighting a candle with flint and steel) no longer leaves the held item floating in the air on its own. Punchy!'s own hand shows the use.
- Leaving a station in first person, your body and its shadow are back with you at once instead of trailing behind the camera (First-person Model, shaders).
- Recipe books of addons: the recipe you clicked stays on the right page while you move the cursor over to it, instead of the recipes it crosses on the way.
- Leawind's Third Person 2.2.0: in its third-person view the camera flies to the station and you can work there; Leawind's view is back when you leave.

## [1.0.0-beta.27+1.20.1] - 2026-12-14
### Added
- Item tag `diegesis:never_opens_stations`: with one of its items in the main hand, a station's block or entity is used as without the library. Other mods add their tools to it through a data pack.
- Item tag `diegesis:igniters`: other mods' lighters count as a flint and steel does.

### Fixed
- Primal Magick's wands and staff transform a crafting table again instead of opening its station.
- Opening a station with a flint and steel or a fire charge in your hand no longer puts it inside (an oven took it as an ingredient). On an unlit campfire or candle it lights it, as without the library.
- When a claim, spawn protection or another mod refuses the click on a station's block, the camera stays with you. A station the server fails to open no longer holds the camera until you log out.
- A held station worked at in first person no longer vanishes in packs where another mod changes the view while the world is drawn: it showed only in third person.

## [1.0.0-beta.26+1.20.1] - 2026-12-13
### Added
- Entity stations: a station can belong to animals and other entities instead of blocks, with its state kept on the entity.
- Animals answer: they turn their heads to what the player holds out and play gestures, sounds and events, seen by the players around.
- `StationView.useEntity` makes the game's own use of an item on the entity, so a client-only station shears, milks and feeds as the game does.
- A ridden animal's inventory as a station, on any server: horses, donkeys, mules, llamas and camels, with the places other mods add to it.
- Entity stations follow their entity as it moves, and the rider of a station's animal stays in the picture.
- `MenuAccess.showScreen` hands a menu station's menu over to the game's own screen.
- Entity stations for kinds picked by a test, and an animal's armour, carpet and other mods' layer models move with its gestures.
- VR: a station's own code answers a tracked hand's grip first, and a ridden animal's station works by hand.
- VR: the inventory board has a handle. Move the board where it suits you and it stays there.
- For mod makers, with no station: `DiegesisClient.playEntityGesture`, `playEntityStep` and `lookEntityAt` let an animal answer out in the world.
- A worn item lying in a station's slot shows its durability bar, as in a slot of a screen; scenes can turn it off with `show_bars`.
- VR: doors, lids and drawers follow the hand along their hinge or runners and stay where you let go of them, half open or a crack; scenes give a node a `joint`.
- VR: things you let go of or throw onto a station's shelves stay where your hand put them and fall from there, and a grip takes them back.
- VR: a thing in your hand takes its shelf size as you reach in and stays exactly where and as turned as you let go: on its side, standing or leaning on a wall.
- For mod makers: `hand_snap` in `placing` sets how near a square pose a thing put down by hand settles onto it (6 degrees).
- For mod makers: `StationView.isHeldByHand` says whether a tracked hand holds a node.

### Fixed
- A station's book keeps its pages, pictures and words in packs whose other mods leave the frame's depth or culling changed.

## [1.0.0-beta.25+1.20.1] - 2026-12-12
### Added
- For mod makers: `OtherAnimationMods` lists the mods a hand motion that gives way leaves the player to, and takes
  more mod ids from an addon's settings.
### Changed
- Hand motions give way to every animation mod the library knows: emotes, ParCool!, Epic Fight, Mo' Bends, Yes Steve Model, Entity Model Features player models and more.
- A player's model at a station steps back while an emote plays on that player or a mod draws the whole player, as it did for Epic Fight's battle mode.
### Fixed
- Stations no longer go on moving and sounding while the game is paused: a cooking pot with a dish in it
  kept bubbling under the pause menu ([Hands-On Delight #73](https://github.com/Pocky-l/handson-delight/issues/73)).
- A block where a drawer pulls out, such as a decoration with no collision, no longer hides what lies in the open drawer.

## [1.0.0-beta.24+1.20.1] - 2026-12-11
### Added
- F1 at a station hides its whole interface, for a clean picture or film; F1 again brings it back.
- In VR, the stations within reach of your hands are open together, so you can work the pot and the pan beside it at once.
- In VR, the inventory board is held before your body like a tray and goes with you as you walk and turn.
- For mod makers: hand motions out in the world, without a station: the arm, the camera and the player's model play one clip (`HandMotion`).
- For mod makers: `BedMotion` has players lie down in a bed and get up by movement, seen by others too.
- For mod makers: a station's own code can move the players' models (`DiegesisClient.registerPuppet`).
- For mod makers: the player's model can walk round a round station to the things it works on (`walk.round`, `walk.lively`).
- For mod makers: the player's model can carry a thing to its place and put it there by hand (`DiegesisClient.queueWork`).
- For mod makers: the player's model can reach high things on tiptoe (`reach.tiptoe`, `reach.hop`, `reach.strain`) and sit down to rest (`walk.sit`).
- For mod makers: gestures can be played as `keys`, lead into one another (`then`) and follow the last piece of work (`on.done`).
- For mod makers: the player's model can hold what the cursor carries in its fist (`reach.tool.hold_items`).
- For mod makers: `shift_strokes` on nodes, `empty_slot: false` on hotbar drawers and `StationView.takeIntoHand` for VR.

### Fixed
- Claims of [Flan](https://www.curseforge.com/minecraft/mc-mods/flan) now protect stations too: a stranger could open a station in somebody's claim and take from it.
- Your own model at a station no longer vanishes while the camera goes round it.
- A player's model at a station no longer puts an arm through its own body or head.
- The shadow of a player's model at a station lies on the ground under its feet.
- In VR, things thrown or let go onto a station land in it, also when it is low or not open yet.
- In VR, things put into a station after using a crafting table are no longer lost.
- In VR, a pot's ladle let go anywhere goes back into the pot.
- In VR, blocks, water and glass no longer cover the inventory board and the recipe book.
- In VR, opening the inventory or another screen puts the board away and rests your hands.
- In VR, a thing in your fist points where your hand points.

## [1.0.0-beta.23.1+1.20.1] - 2026-12-11
### Fixed
- Third person (F5) no longer crashes with some mods: a player's name tag over their model at a station left the drawing out of step.

## [1.0.0-beta.23+1.20.1] - 2026-12-10
### Added
- The players around see you work at a station: your model walks up, reaches for what you take, holds tools by their handles, gestures as you work and walks back.
- First VR support with [Vivecraft](https://www.curseforge.com/minecraft/mc-mods/vivecraft): work the stations with your own hands in standing VR. More is coming.
- For mod makers: a scene's `player` block sets poses, gestures and grips, and `StationView.playGesture`, `holdNode` and `setHandItem` drive the model from code.
- While you look into a station's recipe book, your model takes out a book and reads it.
- [Yes Steve Model](https://www.curseforge.com/minecraft/mc-mods/yes-steve-model) players stay in place at a station, and [Customizable Player Models](https://www.curseforge.com/minecraft/mc-mods/custom-player-models) and [Figura](https://www.curseforge.com/minecraft/mc-mods/figura) models do the station's work.
- A server and a client with different versions of Diegesis still play together.
- An orbiting camera can be walked round and up a tall thing with the movement keys (`orbit.keys`).

### Fixed
- In VR the controller's inventory button leaves a station, and a click into a recipe book's search brings up the VR keyboard.
- A 3D item pack no longer turns items flat at the stations.
- A station opens even when another mod handles the click on its block, such as [Visual Workbench](https://www.curseforge.com/minecraft/mc-mods/visual-workbench) at a crafting table.

### Changed
- You no longer see your own body at a station (`"player": {"self": "body"}` brings it back).
- The items in your hands are put away from your model while it works at a station.

## [1.0.0-beta.22+1.20.1] - 2026-12-05
### Added
- A menu station can take another mod's menu by its registry name alone (`MenuBinding.named`), whether or not that mod is installed.
- Stacks another mod keeps beyond the inventory (an extended inventory, a backpack) can be offered at the stations, in rows of their own over the hotbar (`DiegesisClient.addStackSource`).
- A visual can draw its model in another texture (`Visual.withTexture`), so one model serves every wood whose sheets share a layout, another mod's too.
- A scene can stand higher or lower than its block (`StationView.setLift`), with its camera and what the cursor finds: for a block another mod draws raised or sunk.

### Changed
- A compact inventory drawer with nothing the station can use keeps one empty slot instead of vanishing (`InventoryDrawer.withEmptySlot`).

## [1.0.0-beta.21+1.20.1] - 2026-12-01
### Added
- Books of spreads: each page uses both sides of the open book and is read by turning, as a guide or a journal is (`BookSource.spreads`, `leftDrawer`).
- A page drawn by its mod can show pictures from a texture (`PageCanvas.image`) and links that turn the book to another page (`PageCanvas.link`).

## [1.0.0-beta.20+1.20.1] - 2026-12-01
### Added
- Held stations: a scene opened from an item in your hand, shown before your face with no block, its state kept on the item ([#13](https://github.com/Pocky-l/diegesis/issues/13)).
- A held station's slots can be the held item's own inventory (`heldSlots`), and a bound storage can limit what goes in.
- A held scene comes out of your hand as it opens and goes back into it as you leave (`camera.held_from`).
- Scene `visual.held` (the item in the hand) and `visual.item_display` (which display transform an item is drawn with).
- Scene event `Shake` and `StationType.Builder.leaveWhenHurt()`: taking damage leaves the station.
- Scene `camera.orbit`: drag to turn what you look at as in a 3D editor, the wheel brings it nearer.
- Scene `camera.backdrop`: the world behind the shot is darkened while you work, so the scene stands out even at night.
- A recipe book for any station in the API (`DiegesisClient.addBook`), with tabs, search and recipes made lately ([#13](https://github.com/Pocky-l/diegesis/issues/13)).
- Books that are not recipe books: pages drawn by the mod, a table of contents, pages not found yet shown as black shapes.
- An overlay can stay open beside the scene as a panel the player picks things from while working (`ScreenOverlay.beside`).
- `NodeView.toScene`: where a point of a node is in the scene now.

### Changed
- Network protocol 4: the server and its players need this version of Diegesis together.

### Fixed
- Many stations in one place no longer slow the game down: a wall of 4000 kitchen drawers went from 10 to 300 frames a second.
- Forge: with a [Tinkers' Construct](https://www.curseforge.com/minecraft/mc-mods/tinkers-construct) chestplate and an empty hand, stations opened again instead of sliding the HUD away.

## [1.0.0-beta.19.4+1.20.1] - 2026-11-26
### Fixed
- Opening a station again starts the slots over the hotbar from the inventory as it is, instead of the shuffled order of the last visit.
- Coloured-light mods keep the light of a lamp in the camera's way at a station, and on Fabric with [Sodium](https://modrinth.com/mod/sodium) the light of the station's own block.
- With [Spatial GUI](https://modrinth.com/mod/spatial-gui), screens at a station stay flat in front of you. A recipe viewer's page no longer hangs out of view, and the recipe book keeps its contents.
- A liquid no longer shows through the wall of its pot as a thin line when you look from the side at the height of its surface.

## [1.0.0-beta.19.3+1.20.1] - 2026-11-25
### Fixed
- Items of blocks that are drawn only by their block entity (Vinery's wine bottles) are no longer invisible when placed in a scene: they show their icon.

## [1.0.0-beta.19.2+1.20.1] - 2026-11-25
### Added
- Thick masses in tanks (`tank.mass`, `tank.wall_gap`): a porridge, a dough or whipped butter that a whisk furrows and pushes aside, with what lies in it held there.
- `NodeView.setFloatingClearance`: how far floating things keep the others off, as a share of their size.
- Scene `tank.inset`: how far a liquid is drawn inside its vessel.

### Fixed
- A liquid as wide as the inside of its vessel no longer shows through the vessel's walls.

## [1.0.0-beta.19.1+1.20.1] - 2026-11-25
### Added
- `StationType.Builder.blocks(Supplier<Collection<Block>>)`: one station for a set of blocks looked up when first needed, such as every block of one kind another mod adds.

### Fixed
- A crash when a station opened or closed while another mod's HUD left a pose pushed and popped it later (`NoSuchElementException` in `HudSlide.begin`).
- With Souls Combat HUD, a station's slot row (the ingredients under a stove or a skillet) is shown again instead of being pushed off the bottom of the screen.

## [1.0.0-beta.19+1.20.1] - 2026-11-24
### Fixed
- With Fabulous graphics, a book page showing a slime block, honey, ice or stained glass no longer leaves that cell empty and draws the rest of the page large across the screen.
- A nether star or an enchanted item on a station's page no longer makes every page lose its smooth edges for the rest of the session, and it shows with its glint.
- Blocks beside a station block, or beside one that moves out of the camera's way, no longer show black faces at the station and while the camera flies.
- Models for stations of mods that are not installed are no longer loaded: no more pages of missing texture warnings in the log.
- A station's screen stays where it is clicked when another mod's HUD drawing leaves its position changed.

## [1.0.0-beta.18+1.20.1] - 2026-11-23
### Changed
- Blocks in the camera's way at a station, such as a wall cabinet over a counter, now fade out smoothly as the camera flies in and fade back as it flies out, instead of vanishing and popping back.
### Added
- `clear_view.fade` (`ClearViewOptions.withFade`): how much of the camera's flight those blocks take to fade; `0` keeps the old instant switch.

## [1.0.0-beta.17.1+1.20.1] - 2026-11-23
### Fixed
- A shallow liquid seen from low down no longer shows dark wedges over its far half, and no dark lines run down the front of a pan or along a vessel's walls.
- The game no longer crashes when things are moved at a furnace or another menu station while Satchels (or another mod that adds slots to a menu when its screen opens) is installed.
- The faded items that show what goes into an empty slot no longer let the world behind the station show through: cobblestone in a furnace now shows the furnace's back wall behind it.
- A lectern's book (or another station's book) behind the station being used no longer shows through the blocks in front of it.

## [1.0.0-beta.17+1.20.1] - 2026-11-22
### Fixed
- Stations no longer show from far away when a zoom or FOV mod is installed: the station keeps its own field of view at any FOV setting.

## [1.0.0-beta.16+1.20.1] - 2026-11-22
### Changed
- Stations away from the player cost far less: scenes out of view are not drawn and move in coarser steps, and far liquids are drawn in less detail.
- A town full of cooking pots costs about half as much again: floating things are drawn with fewer corners, and far stations in view move in steps of a thirtieth of a second.
### Fixed
- Closing a screen another mod opened over a station, such as a [QuestLog](https://modrinth.com/mod/questlog) quest popup, no longer leaves the player unable to move or open the menu.

## [1.0.0-beta.15+1.20.1] - 2026-11-20
### Added
- `Diegesis.addListener`: a mod can watch any station, its own or another mod's, hear what players do there and refuse it.
- `DiegesisClient.addBehavior`: client code added to any station beside its own behaviour, for one station type or all of them.
- `StationView.isShiftDown()`: whether shift is held, as the station's own clicks see it.
- Effect files (`diegesis/effects/*.json`): particles, a sound, a flash of light, a shake, a node's emitter or ripples, played by id anywhere.
- Particle style files (`diegesis/particles/*.json`), with every field of the builder.
- Scene option `feedback.sounds`, and the same on a node: swap, change or silence each of the library's own sounds.
- Scene option `feedback.reactions`: play an effect when something happens in the scene, written in the scene file alone.
- `StationView.shareEffect` and shared reactions: an effect played on one client is seen by everyone near the station.
- `StationListener.onEffect` hears every effect played at a station.
- Scene events `Impact`, `Landed` and `FellOff` from the placing physics, `StreamLanded` where a stream of liquid lands, and `Submerge` when a carried thing goes under a liquid.
- Scene option `feedback.impact_min_speed`: how hard placed things must knock together to count.
- Scene option `clear_view.surface: "placing"` keeps the placing surfaces in view, so an open drawer no longer hides the block on top of it.
- Node option `feedback.marks` and the events `Exposed` and `ItemContact`: a carried thing or the held stack put into fire or liquid is reported.
- Scene options `placing.physics.push_out`, `wake` and `fall_ease`.
### Changed
- The network format changed: client and server need the same Diegesis.
- `SceneEvent` gains new events in this version: a `switch` over it needs a `default` branch.
- Placed things fall at real speed: `placing.physics.gravity` is 157 by default, `200` gives the old fall.
- Heaps of placed things come to rest and stay there: no more jumping, spinning or creeping, and things put inside each other glide apart.
- Putting a thing down or taking one wakes only what it touches (`wake: near`); `wake: all` keeps the old way.
- A pile rides its base when the hand moves the base; when the base only settles or is knocked, what stands on it comes to
  rest by the physics instead of being carried into its neighbours.
### Fixed
- A block that another mod opens its own screen for (Amendments' lectern) no longer flies the camera back behind that screen.

## [1.0.0-beta.14+1.20.1] - 2026-11-20
### Added
- Orientation `PLAYER_FREE` and `StationView.turn()`: a station's scene faces the player at their own angle round the block.
- Slot options `ghost`, `ghost_alpha`, `ghost_period` and `NodeView.setGhostItems`: an empty slot shows what goes into it, see-through.
- Free placing option `right_puts_one` (on by default): a right click puts one of the stack in the hand down, as in a chest.
- Surface option `fill: "middle"` sets out shift-clicked things from the middle of the surface, as on a plate.
- Surface option `flat_rest: "lie"` lays flat things on their back, for drawers and boxes seen from above.
- Scene option `hud.keep_vignette`: `false` lets the vignette and other whole-screen overlays go with the HUD.
- New `stack_*`, `turn_detent*`, `pick_min`, `grip_blend` and `physics.*` placing options bring back the old behaviour where wanted.
### Changed
- Free placing is calmer: piles move as one, things stack where the cursor points and never pass through each other.
- A placed item is picked by its pixels, stays under the cursor when dragged and goes back where it stood when put again.
- With physics, flat things turn to any angle and rest as they fall: standing, lying flat or leaning on a neighbour.
- With physics, a put-down sounds as it lands, a shadow marks where it will land and other players see a long drag as it goes.
- An item put on another shrinks at most a quarter to fit, and a turn by hand let go of near square settles onto it.
- `ItemPose` has a `wanted` size. The network format of poses changed: client and server need the same Diegesis.
- On Forge, the vignette, frost and other mods' whole-screen overlays no longer vanish at a station.
### Fixed
- Tools that take a right click on a block, such as [Create Aeronautics](https://modrinth.com/mod/create-aeronautics)' honey glue or a wrench, now work on station blocks.
- A menu station used from the edge of reach no longer opens the block's vanilla screen.
- A menu station left and used again at once no longer opens with its menu shut on the server.
- A block taken out of the camera's way takes along what stands on it and what its block entity draws.
- `DiegesisClient.tinted` fades items drawn as entity models too, so a ghost banner is see-through.
- A door or lid lit as a block no longer flickers as the camera moves, and a swinging door is lit by the room it faces.
- With physics, placed things no longer jump back, jitter in stacks or start moving again when the station changes.
- With physics, a box pushed part way over an open edge sits flat until it passes its balance point.

## [1.0.0-beta.13+1.20.1] - 2026-11-18
### Added
- Slot option `idle_highlight`: the slot's square shows faintly while the cursor is elsewhere.
- `NodeView.setTooltipItem`: a node that draws an item itself shows its tooltip and takes recipe viewers' keys, as a slot does.
- `DiegesisClient.items(buffers)`: buffers for an item a node painter draws, with depth and its enchantment glint.
- Menu stations go over to neighbouring stations: the movement keys and the screen edge reach a furnace beside a crafting table.
- Interface option `carry_count_facing`: which way the count of the stack in the hand faces.
### Changed
- The square under the cursor on an `upright` slot stands in the item's plane, behind it, no longer flat at its foot.
- The count of the stack in the hand is turned to the camera (`"carry_count_facing": "up"` keeps the old look).
### Fixed
- Enchanted items in a scene show their glint again.
- Stack counts drawn on top are no longer cut by a block standing in front of them.
- A multiblock station's scene shown at rest is drawn once, at its main block, no longer again at each of its other blocks.
- A block model lit as a block takes its light from the world block it stands in, so a multiblock's scene is shaded block by block.
- A multiblock's scene stays until all its blocks are back, and its own blocks are never cleared from the camera's way: no holes as the camera flies in or out.
- Stirring a shallow liquid no longer flattens its waves as if under a lid.
- The game no longer crashes on start with [AsyncParticles](https://modrinth.com/mod/asyncparticles), and its GPU particles fade in front of a station.
- Claim mods such as [Open Parties and Claims](https://modrinth.com/mod/open-parties-and-claims) and spawn protection keep a station closed to players who may not use the block.
- No sliver of the hand stays in view at a station under an [Iris](https://modrinth.com/mod/iris) or [Oculus](https://modrinth.com/mod/oculus) shader pack.

Thanks to LeDok for the AsyncParticles, claim and shader pack fixes ([#5](https://github.com/Pocky-l/diegesis/pull/5),
[#6](https://github.com/Pocky-l/diegesis/pull/6), [#7](https://github.com/Pocky-l/diegesis/pull/7), [#8](https://github.com/Pocky-l/diegesis/pull/8)).

## [1.0.0-beta.12+1.20.1] - 2026-11-17
### Added
- `StationView.setPlacingReachable`: placed items stay in sight but out of reach, behind the shut glass door of an oven.
### Fixed
- A block beside the station no longer disappears when the camera only looks past its corner: `clear_view` leaves out
  only blocks that stand in the way.
- A station straight above or below (a fridge on its freezer) is reached from the top or bottom edge of the screen, by
  the cursor or by W and S, no longer from the left edge.
- A neighbour on the side of the inventory drawer is reached by its key, where the cursor would be over the inventory.
- Items that come into a `placing` without a place (a shift-click, a hopper) stand in the middle of a row first, where
  they are seen.

## [1.0.0-beta.11+1.20.1] - 2026-11-16
### Added
- `placing.physics`: placed items have weight. They fall, tip over, push each other and drop off open edges into the
  player's inventory.
- With placing physics, items dragged or turned by hand move as solid things: a stone block shoves an apple aside, an apple
  hardly moves the block.
- `placing.counts`: the count of a placed stack written beside it (`always`, `hover` or `never`).
- Station orientation `BLOCK_OPPOSITE`, for blocks whose facing names their back.
- `StationView.setSurfaceTransform`, `setPlacingVisible` and `setSurfaceVisible`: shelves move and hide with a drawer or a door.
- `StationView.mirrorCamera(x)`: the station's camera mirrored, for blocks that come in a left and a right hand.
- `StationView.hasRoomFor(stack)`. Items brought in without a place stand on the first free spot of a surface.
- `placing.frame_pose` and `placing.hover_lift`: 3D items stand upright as modelled, and a hovered item no longer jumps up.
- `StationBehavior.onKey` and `onChar`: a station takes keys and typed characters, for a search field.
- `MenuBinding.Builder.alsoAccepts(names)`: a menu station also takes another mod's menu of the same slots, such as
  [Visual Workbench](https://modrinth.com/mod/visual-workbench)'s crafting table.
- `count_facing: camera` for slots and outputs, `count_facing` for outputs.
- [Mouse Tweaks](https://modrinth.com/mod/mouse-tweaks) works at every station as its config sets it.
- The mouse wheel over a slot with a stack in the hand puts one in or takes one back; the middle drag shares a stack over
  the slots it crosses.

### Changed
- Lights in a scene brighten the models around them and flicker slowly and smoothly.

### Fixed
- At a large render distance the recipe book and the cooking badge of
  [Hands-On Delight](https://www.curseforge.com/minecraft/mc-mods/hands-on-delight) vanished and clicks could miss.
- A scene that stands in for its block no longer blinks when the block comes back
  ([Hands-On Delight #30](https://github.com/Pocky-l/handson-delight/issues/30)).
- A block a scene stands in for no longer hides the faces of the blocks around it.
- Counts turned to the camera are no longer cut by a chest, glass or particles next to the station.
- A resource pack that retextures white concrete no longer shows through the slot highlights.
- The stack in the hand stays at the front of an upright station, and no longer fills the screen for a frame when taken
  from the drawer.
- Many smaller fixes with placing physics.

## [1.0.0-beta.10+1.20.1] - 2026-11-15
### Added
- Node option `takes_items`: while a stack is on the cursor the node is hovered too and its click goes to `onItemClick`, for
  places a station lays things on by code.
- `StationBehavior.onScroll(view, node, amount)`: the mouse wheel over the scene goes to the station's code first.
- `StationView.moveCamera(x, y, z)`: code moves the station's whole camera, which glides there, for work at another height.
- `StationType.Builder.hidesBlocks(Span)`: a multiblock station hides its other blocks with the main one while it is
  in use, so its scene can lift a tower apart.
- `NodeView.setOutlineSeenOnly(true)`: the hover outline goes round the part of the node the player sees, not its whole
  shape through what stands in front of it (one basket of a stack). Under a shader pack the whole shape stays outlined.
- Menu stations (`StationType.Builder.menu(MenuBinding)`, `Authority.MENU`): a station that works through the block's own
  vanilla menu, opened on the server by the block's normal use and never shown. Its slots show the menu's slots and every
  click is the one the vanilla screen sends, so it moves items on any server, with or without Diegesis there.
  `StationView.menu()` (`MenuAccess`), `StationBehavior.onMenuOpened` and `onMenuRefused`.
- At a menu station the keys of a vanilla container screen work over a slot: 1-9 and the off-hand key swap, Q throws one
  (Ctrl+Q the stack), the pick button copies a stack in creative mode, and a click past the block throws the stack in the
  hand.
- `DiegesisClient.toScreen(world)` and `stationScreenClass()`, for laying recipe viewers' overlays round a station.
- A drag that spreads the stack in the hand over several slots shows, as a vanilla screen does, what each slot will hold
  and how many stay in the hand.
- `DiegesisClient.registerChildScreen`: a screen such as a recipe viewer's page may open over a station without ending it;
  the player is back at the station when it returns. `DiegesisClient.hoveredStack()` (the item under the cursor at a station)
  and `isStationScreen(screen)` for recipe viewers' keys.
- At a menu station the mouse wheel moves one item at a time, as Mouse Tweaks does: down over a stack sends one to the other
  side (inventory and station), up brings one more of the same into it.
- `MenuAccess.placeRecipe(recipe, all)`: lays a recipe into a menu station the way the vanilla recipe book does.
- Drawer option `layout: hotbar`: the hotbar stays where the HUD has it and takes clicks, the off hand beside it at a
  menu station, and over it a square for each other stack the station can use, in the order they had when the station
  opened, with one empty square always: nothing moves while the player works.
- Drawer option `carry_size`: a stack taken from the inventory drawer is carried over the scene at that size, as big as the
  station's own items, instead of the size of the last stack carried.
- Slot option `count_facing: front`: the count stands at the item's foot facing the block's front, readable when the camera
  looks into a hollow of a wall rather than down onto a table.
- Camera option `interactive_at`: clicks count from that share of the flight in (default 1: once the camera has arrived).

### Fixed
- With InvMove, the keys that go over to a neighbouring station also walked the player away from it:
  the player stands still while working at a station.
- Items in a scene keep their depth when tipped: a bucket being poured, or anything leaning, no longer shows dark lines
  across its face where its one-pixel sides were drawn over it.
- The shadow of a carried item is even: it no longer shows darker stripes and bands where the item's front and back overlapped.
- Opening a station with a named entity or another player in the camera's way crashed with Iris on Sodium 0.5 (#3). Name
  labels, lines and glints of things in the way stay solid now; their bodies still fade.
- Smooth painters that draw text (Hands-On Delight's recipe book) are drawn smooth with Iris on Sodium too; before, they fell
  back to the scene's own drawing.
- With a shader pack, things standing in the camera's way cast their whole shadow.
- Where a graphics driver refuses the targets smooth painters are drawn into, they are still drawn over the finished frame,
  only without smoothing; before, they went back into the scene, where a block beside the station could cover them.
- A station whose open check fails no longer crashes the game when its block is used: the block keeps its own use and
  the error is logged once.

## [1.0.0-beta.9+1.20.1] - 2026-11-14
### Added
- `NodeView.setFoam(coverage, color)`: foam on a tank's liquid, clinging to the walls first and lying in patches further in,
  growing and settling over a second: a beer's head, scum on a stock.
- `NodeView.holdLevel(seconds, over)`: a tank's liquid keeps the level it shows for a while and then rises or falls to
  what the tank holds over the given time, so that a bucket brought over and tipped fills it as its stream runs.
- `StationBehavior.holdsBlock(view)`: a station that hides its block keeps it hidden after the last player left for as
  long as this says, so that its scene can finish closing, as a lid falling shut.
- `NodeView.showLiquid(liquid, fraction)`: a tank shows a liquid at a level set by code, whatever the station's tank
  holds: a mug filled at a tap.
- A node drawn over everything (`setOnTop`) takes its tank's liquid along, so that a mug held low before a keg's tap is
  not cut by the floor.
  A stream poured into such a node is drawn with it, so that it runs into the vessel instead of ending at its rim.
- `StationView.isBlockHidden()`: whether a station's block is left out of the world in this frame, for the scene's copy of
  it to show exactly then.
- Visual option `lit_as_block` (`Visual.asLitAsBlock()`): a block model lit as the world lights the station's block,
  faces shaded as a block's, the light around it and smooth lighting's corner shadows, so that a scene's copy of a block
  it hides no longer looks lit up beside the block.

### Changed
- Splashes and drops are as big as vanilla's and splashes last longer, so that they are seen from a station's camera.
  Splashes are vanilla's in white, so that they take a liquid's colour: in honey they were black.
- A full tank shows its liquid's surface, foam and patches as a fuller one does: at 100% the plain top of the box stood in
  for it.
- Ripples show on a cloudy or foamy liquid too (`setMottle`, `setFoam`, trails): their slopes catch the light as on a
  clear one, where before they only moved its surface unseen.

### Fixed
- A station that hides its block swaps it for its scene in one frame: the block's chunk is rebuilt at once, as for a
  block a player places, instead of a few frames later, so the block no longer blinks or shows twice as a player comes
  and goes.

## [1.0.0-beta.8+1.20.1] - 2026-11-13
### Added
- `DiegesisClient.arrival()`: how far the camera has come to the station worked at, so that what hangs by a station can
  appear and go in step with the camera.
- `DiegesisClient.isSceneDrawn(pos)`: whether a station's scene is drawn in this frame, for a block entity renderer
  that the scene stands in for.
- Camera option `keep_width`, 16:9 by default: a window narrower than that, such as 4:3 or a game snapped to half a
  screen, sees the whole width of the station's shot with more above and below, instead of losing its sides.

### Changed
- The camera flies to a station and back faster: 0.4 seconds instead of 0.6, and 0.45 instead of 0.65 over to a
  neighbour. It sets off at once and lands softly, on a slight arc, and the zoom, the inventory and the first-person
  hand go in step with it: the hand goes down and comes back up instead of vanishing and popping back. Scenes that set
  their own `transition` keep it.

### Fixed
- With [Sodium](https://modrinth.com/mod/sodium) 0.5.11 or older, or [Rubidium](https://modrinth.com/mod/rubidium),
  opening a station while smoke, flames or other particles are in view, such as by a lit stove or a campfire, no longer
  crashes the game with "does not implement interface VertexBufferWriter". Particles in the way of the camera still
  fade, now with any renderer. With Sodium 0.5.3 or older and Rubidium the same crash came from an item or a mob
  standing in the way: there they now stay solid.
- Using a station again while the camera flies back from it no longer jerks the view round.
- A stack whose data another mod changes all the time, such as food a spoilage mod ages every second, no longer
  flies into the inventory with "+N" again and again while you work at a station.
- With [Real Camera](https://www.curseforge.com/minecraft/mc-mods/real-camera) the camera keeps the station's view: Real
  Camera rests while you work at a station and takes the camera back when you leave. Before, the view ended at odd
  angles with the work off screen.
- With [Leawind's Third Person](https://www.curseforge.com/minecraft/mc-mods/leawind-third-person) the station's view
  wins too, and the camera flies in from the third-person view and back to it.

## [1.0.0-beta.7+1.20.1] - 2026-11-11
### Added
- `StationView.pourStream`: a stream of liquid between two points of a scene, run by code, that looks and lands like the
  stream of a vessel poured by hand. For a bottle an animation tips over a pot.
- `NodeView.setOnTop`: a node drawn over everything while the player works at the station, as the recipe book of a
  station is, so that a block or a neighbour never hides it.
- The HUD slides away when you start to work at a station and comes back when you leave: the hotbar down, the chat to
  the left, every other part and other mods' overlays to the edge of the screen nearest to them. Scene option `hud`
  (`slide`, `seconds`); `"slide": false` hides it at once as before.

### Fixed
- Smoke and flames of a campfire under a station no longer pop in at the edge of the clear view: world particles shrink
  as they fade there, so the ones drawn without transparency come back smoothly too.
- Items in a scene take their tint: an item meant to be see-through, such as a knife or a bowl offered from the
  inventory, is see-through instead of solid.

## [1.0.0-beta.6+1.20.1] - 2026-11-10
### Fixed
- Wall cabinets, a low ceiling or a wall over a station no longer block the camera: the blocks in its way are hidden
  while you work there and come back when you leave. Works with Embeddium and Sodium. Scene option `clear_view.blocks`.
- Joining a world on Fabric no longer crashes.
- Armourer's Workshop skins no longer turn invisible after work at a station.
- On Fabric with Sodium 0.5, a tossed skillet no longer leaves a second, still pan behind.

## [1.0.0-beta.5]
### Fixed
- With Blur (Forge), ReBlured or Blur+ on Minecraft 1.20.1, the whole station was blurred while the player worked at
  it, and only the slots stayed sharp. Station screens are now on their exclusion lists, so stations stay sharp and
  other screens keep their blur.

## [1.0.0-beta.4]
### Added
- `NodePainter.smooth()`: a painter hanging in front of the scene, such as a book before the camera, is drawn
  supersampled over the frame while the player works at the station, so its edges have no steps.
- `StationView.screenOn(x, y, height)`: where a point of the player's screen lies in the scene, for things that come
  from the player's side, such as food from the inventory at the bottom of the screen.
- Gains show how many came as "+N": it rises from the slot as the stack lands, or stands beside the stack by the
  drawer. `"count": false` in `gains` turns it off. A stack by the drawer now shrinks away instead of vanishing.

### Fixed
- `GLINT` was green whatever colour it was given: it used the game's bone meal sparkle. It now twinkles out as a
  firework spark and takes the colour asked for.
- A or D pressed while the camera flies over to a neighbour was lost. It now turns the camera on to the next station
  at once, so two quick presses go two stations on. A held key no longer repeats, and a key already held when a
  station opens does nothing.

## [1.0.0-beta.3] - 2026-11-08
### Added
- Stations standing next to each other: the cursor at the edge of the screen, or A and D, moves the camera over to the
  next one without leaving. Scene option `camera.neighbors`.
- What the player gets at a station flies into the inventory, and the slot bounces as it lands. Scene option `gains`.
- A right click with a stack that nothing in the scene takes puts it back into the slot it came from. Scene option
  `put_away`.
- `compact` inventory drawers show only the stacks a station can use.
- Calls for stations that use the stack on the cursor as a tool: `StationView.takeFromInventory`, `setCarriedHidden`,
  `setInventoryFilter`, `openedByUse`, `isInUse`, `holdStroke`, `putAwayCarried`, plus
  `StationBehavior.onInventoryShiftClick` and `DiegesisClient.goingOver`.

### Changed
- The server tells joining players which stations it has, so on a server without an addon its blocks keep their own
  menus. Client and server need the same version of Diegesis.
- A stack taken from the inventory onto the cursor goes back to its slot when the player leaves the station.

### Fixed
- Block items, such as a carrot or a mushroom, did not fade when drawn through `DiegesisClient.tinted`.
- A move the server turned down could stay on show on the client for slots bound to a block's own inventory.
- An action that arrived in the same tick as its block was broken could put items into a block that was gone.

## [1.0.0-beta.2] - 2026-11-08
### Fixed
- The game crashed at startup with the Forge version.

## [1.0.0-beta.1] - 2026-11-07

First beta. The API may still change before 1.0.0.

### Added
- Stations. Using the block moves the camera to it, and the player works with the block's parts instead of a menu.
- Scenes in JSON with Blockbench models, items and blocks. F3+T reloads them, and a mistyped field is reported.
- Item slots that work like a vanilla container, with shift-click, double click and drag to spread.
- Objects the player picks up and carries, levers, buttons, knobs and sliders. Ready-made controls take one line in a
  scene.
- Liquids in tanks that sway and ripple, and pouring from one vessel into another.
- Particles, light and sounds in scenes.
- Stations on blocks from other mods, using the block's own inventory.
- Seats, stations over several blocks, client-only stations and server stations that everyone nearby sees.
- A guide, a cookbook and a JSON schema for scene files.
- Forge and Fabric for Minecraft 1.20.1.
