# Stations

A station type binds an interface to blocks and declares the state it keeps and the rules it follows. It is code that
runs on **both sides**: build it with `Diegesis.station(id)` and register it with `Diegesis.register(type)` (or
`.register()` on the builder) during mod setup, the same on the client and the server.

```java
public static final StationType STILL = Diegesis.station(ResourceLocation.fromNamespaceAndPath("mymod", "still"))
        .block(MyBlocks.STILL)
        .schema(StationSchema.builder()
                .slots("input", 2, SlotRules.DEFAULT.maxStack(16).accepts(stack -> stack.is(MyTags.DISTILLABLE)))
                .slots("bottles", 3, SlotRules.DEFAULT.kept())
                .tank("boiler", TankSpec.of(1000).accepts(liquid -> liquid.equals(WATER)).kept())
                .control("heat", ControlSpec.stepped(0, 3, 3, 0))
                .control("lit", ControlSpec.toggle(false).locked())
                .control("start", ControlSpec.button())
                .output("spirit")
                .build())
        .logic(StillLogic::new)
        .build();
```

## Builder

| Method | Default | Meaning |
|---|---|---|
| `blocks(Block...)` | - | Blocks that open the station. |
| `block(Supplier<? extends Block>)` | - | A block looked up when first needed: a NeoForge `DeferredBlock`, a Fabric field filled in `onInitialize`. |
| `blocks(Supplier<? extends Collection<? extends Block>>)` | - | Several blocks looked up together when first needed: a set known only once every block is registered, such as all the blocks of one kind another mod adds. Asked again while it gives null or throws; an empty collection is an answer. |
| `tag(TagKey<Block>)` | - | Every block in the tag opens it. |
| `when(Predicate<BlockState>)` | all states | Only some states open it (the lower half of a tall block). |
| `anchor(Anchor)` | every block alone | Multiblocks: which block the station lives at (below). |
| `authority(Authority)` / `clientOnly()` | `SERVER` | Who owns the state (below). |
| `menu(MenuBinding)` | none | Work through the block's own vanilla menu (`MENU` authority, below). |
| `schema(StationSchema)` | empty | Slots, tanks, controls, outputs. |
| `scene(ResourceLocation)` | the station id | Another scene than `assets/<ns>/diegesis/scenes/<path>.json` of the id. |
| `logic(StationLogic.Factory)` | none | The rules; one logic object per station in use. |
| `openWhen(OpenCondition)` | vanilla-like | `(player, pos, state)`: whether a use opens the station; false leaves the block its normal use. The default lets sneaking with an item in hand use the item. |
| `orientation(Orientation)` | `AUTO` | How the scene is turned: `AUTO` (the block's facing if it has one, else towards the player), `BLOCK`, `PLAYER`, `FIXED` (as authored), `BLOCK_OPPOSITE` (the block's facing turned round, for blocks whose facing names their back), `PLAYER_FREE` (towards the player at their own angle round the block, not only the four sides, for blocks alike from every side; `StationView.turn()` gives the degrees past `facing()`, and a node standing in for the block is kept square to the world by `rotateTo(0, turn(), 0, 0)`). |
| `reach(double)` | `6` | How far (blocks) from the eyes to the block centre a player may work. |
| `exclusive()` | shared | One player at a time; others get the block's normal use while it is busy. |
| `hidesBlock()` | off | The block's own model is not drawn while the station is in use: the scene shows it instead, so its parts can open and move. Any block, also another mod's. |
| `hidesBlocks(span)` | off | `hidesBlock()` for a multiblock: the other blocks `span` names (asked every tick, from the main block) are left out with the main block, for a tower whose parts lift off. Each must be one of the station's blocks. |
| `opensByTouch()` | off | Tracked hands (VR) open the station only by a grip at its block or a finger put into it. By default it opens as soon as a hand comes near, unless the player turned that off (`open_near=false` in `config/diegesis-hands.properties`). A mod's own rule can open it with `WorldHands.openStation`. Nothing for the mouse. |
| `leaveWhenHurt()` | off | A player who takes damage leaves the station at once: work that stops when a mob attacks. |
| `heldItems(Item...)`, `heldItem(Supplier)`, `heldTag(TagKey<Item>)` | - | Makes a [held station](#held-stations): using the item opens the scene in front of the player's face, with no block. |
| `whenHeld(Predicate<ItemStack>)` | every stack | Only some held stacks open it. |
| `openWhenHeld(HeldOpenCondition)` | not sneaking | `(player, hand, stack)`: whether a use of the held item opens the station; false leaves the item its own use. |
| `heldSlots(group, stack -> SlotStorage)` | - | A slot group of a held station is the [held item's own slots](#the-held-items-own-slots) (a Forge item handler on the stack), not the station's. |
| `entities(EntityType...)`, `entity(Supplier)`, `entityTag(TagKey<EntityType<?>>)`, `entitiesWhere(Predicate<EntityType<?>>)` | - | Makes an [entity station](#entity-stations): using such an entity (an animal, a mob, a minecart) opens the scene round it. |
| `whenEntity(Predicate<Entity>)` | every one alive | Only some entities have the station (grown ones, a sheep with wool). |
| `openWhenEntity(EntityOpenCondition)` | not sneaking, not ridden | `(player, entity)`: whether a use with the main hand opens the station; false leaves the entity its normal use. |
| `letEntityMove()` | held still | The mob goes on with what it does while players work at it. |
| `idleLogic()` | off | Shows the block's real state in an `idle_visible` scene while nobody works at the station, with no traffic: every client near it runs its own copy of the logic's `tick`. For blocks that are no `StationHost` but send their content to clients anyway; the logic binds the slots as on the server and only reads and sets the state there. |

At least one block, supplier or tag is required, or, for a held station, an item or item tag, or, for an entity station,
an entity type or tag.

## Authority: client or server

- **`SERVER`** (default): the server checks and applies every action, items move safely between the player and the
  station, every player sees the same state, and the players around see what each user carries. The server needs
  Diegesis; on a server without it the block works as it does without the library.
- **`CLIENT`** (`clientOnly()`): the client alone. It works on any server, also one without Diegesis, but nobody else
  sees what the player does and no items can move (a client-only station cannot have slots or outputs). Use it for
  visual stations, previews and animations: a furnace that shows its fire up close, a toy. Its `StationLogic` runs on
  the client.
- **`MENU`** (`menu(MenuBinding)`): the block's own vanilla menu. The use goes to the server as vanilla sends it, the
  menu the server opens is taken without its screen, the station's slot groups and outputs show the menu slots the
  binding names, and every click at the station is the click the vanilla screen would send (also number keys, the
  off-hand key, Q, the pick button in creative mode and a click past the block, which throws the stack). Items move, and it
  works on any server, with or without Diegesis: nothing is sent but vanilla packets. Register such a station from the
  client entry point; no `StationLogic` runs. Any other menu the server opens for the use (a plugin's screen, a mod's own
  menu) opens its vanilla screen and the station leaves; a use the server does not answer in time ends it quietly. A mod
  that replaces the block's menu by one of its own with the same slots is taken too when the binding names it:
  `alsoAccepts(new ResourceLocation("visualworkbench", "crafting"))` (by name, as that mod registers it later and may be
  missing). A station for a menu only another mod has is bound by name alone:
  `MenuBinding.named(id).slots(...)`.

  ```java
  Diegesis.station(id("crafting_table"))
          .blocks(Blocks.CRAFTING_TABLE)
          .schema(StationSchema.builder().slots("grid", 9).output("result").build())
          .menu(MenuBinding.of(MenuType.CRAFTING).output("result", 0).slots("grid", 1, 9).build())
          .register();
  ```

  Client code: `StationView.menu()` (`MenuAccess`: the menu itself for its data, clicks, `quickMoveFromInventory` for an
  automatic shift-click that waits until the menu has been open a moment, `pressButton`, `showScreen` to hand the menu over
  to the game's own screen for it: the station closes, the menu stays open), `StationBehavior.onMenuOpened`
  and `onMenuRefused` (`TIMEOUT`, `OTHER_MENU`, `CLOSED_BY_SERVER`). On `OTHER_MENU` (another mod's menu answered the use)
  the station steps aside at once, the camera back at the player's eyes and the HUD in place, so that mod's screen shows as
  it would without Diegesis; the block's uses go to that mod while its block state stays the same. Menu stations go over to neighbours of
  every kind like the others: the menu of the station left is closed, and the block gone over to gets a use of its own, sent
  once any earlier use has been answered.

  At a menu station the wheel over a stack moves one item at a time (down: to the other side, up: one more of the same here).
  With a stack in the hand, at any station, the wheel over a slot puts one of it in (down) or takes one of the same back into
  the hand (up), and a drag with the middle button shares the stack evenly over the slots crossed (in creative mode at a menu
  station, a full stack into each, as vanilla does). A screen
  registered with `DiegesisClient.registerChildScreen` (a recipe viewer's page) opens over any station without ending it;
  `DiegesisClient.hoveredStack()` tells a viewer's key handler what is under the cursor.

## Schema

The schema is the state the scene binds to by name. Names are lower case letters, digits and `_`, unique across slot
groups, tanks, controls and outputs.

- **Slot groups** `slots(name, count[, rules])` - `count` slots, `name[0]` .. `name[count - 1]`.
  `SlotRules.DEFAULT` takes any item in full stacks and gives it back when the last player leaves.
  `.maxStack(n)`, `.accepts(predicate)`, `.kept()` (the items stay in the block; needs a `StationHost`), `.placed()` (the
  items are put down by hand on the surfaces of the scene's [`placing`](scenes.md#placing); shift-clicks and double clicks in
  the inventory pass these slots by). `StationState.getPose(slot)` says where such an item stands, `setPose` moves it.
- **Tanks** `tank(name, TankSpec)` - liquids in millibuckets. `TankSpec.of(capacity)`, `.accepts(id -> ...)`,
  `.pourRate(mbPerSecond)` (the fastest a player may pour; checked by the server), `.kept()`,
  `.filledWith(liquid, amount)` (what a fresh tank holds). A liquid is an id: a fluid's (`minecraft:water`) or any id
  you make up for a reagent. `TankContents` holds one liquid or a mixture.
- **Controls** `control(name, ControlSpec)` - `ControlSpec.range(min, max, initial)` (smooth),
  `stepped(min, max, steps, initial)`, `toggle(on)`, `button()` (no value; each press reaches the logic).
  `.locked()`: players cannot change it, only the logic (`state().setControl`) - a status the scene shows.
- **Outputs** `output(name)` - a result the logic computes, such as a crafting result.

## Logic

`StationLogic` holds the rules. It runs where the state lives (the server for server stations). The library has
already checked an action against the schema (slot exists, item fits the rules, value in range) before it asks the
logic. Every method has a harmless default.

| Method | When |
|---|---|
| `onOpen(station, player)` / `onClose(station, player)` | A player starts / stops working (left, walked away, logged out). |
| `mayPlace(station, player, slot, stack)` / `mayTake(station, player, slot)` | Before an item goes in or out. |
| `onTaken(station, player, slot, stack)` | A player took a stack out of a slot: what a vanilla result slot does on taking (experience, recipes). |
| `updateOutputs(station)` | After every slot change and when the station opens: compute outputs, `state().setOutput(name, stack)`. |
| `takeOutput(station, player, output)` | A player takes an output: consume its cost, return the item (or `ItemStack.EMPTY`). `updateOutputs` runs after. |
| `onSlotChanged(station, slot)` | A slot's item changed. |
| `onControlChanged(station, player, control, value)` | A player set a control (value already clamped). |
| `onButton(station, player, control)` | A player pressed a button. |
| `mayPour(station, player, from, to, liquid)` / `onPoured(...)` | Pouring between tanks: allow it, then react (mix with `state().setTank`). |
| `onCustomAction(station, player, action, data)` | A mod-defined action from `StationView.sendAction` on the client. Check `data` like any input. |
| `tick(station)` | Every tick while at least one player works at the station. |

A logic object lives while the station is in use; anything that must outlive it belongs in the `StationState` of a
`StationHost`.

`StationContext` gives the logic `type()`, `level()`, `pos()`, `blockState()`, `facing()`, `state()`, `users()`,
`blockEntity()` and `effect(id, node[, data])`: plays an effect for everyone who sees the station. Each built-in
particle style (`DiegesisParticles.SPARK` ...) is also an effect - a burst at the node (`data`: `count`, `color`, `core_color`).

## Keeping state in the block: StationHost

Without a host, the state lives only while players work at the station: kept slots or tanks need one. Let the block
entity implement `StationHost` and save the state:

```java
public class StillBlockEntity extends BlockEntity implements StationHost {
    private final StationState station = new StationState(MyStations.STILL.schema());

    @Override
    public StationState stationState() {
        return station;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("station", station.save(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        station.load(tag.getCompound("station"), registries);
    }

    // Clients see the items on the block while nobody works at it (idle_visible scenes).
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
```

The library marks the block entity changed and sends the block update whenever a player changes the state. Drop the
kept items in your block's `onRemove` (`station.getItems(group)`).

`kept()` decides what lasts between uses, with a host too: when the last player leaves, slots that are not kept give
their items back and tanks that are not kept start over from their `filledWith` contents (a water bottle that is full
again next time). Controls keep their values; set them in `onClose` if they should not (turn the gas off).

### Work that goes on while nobody is at the block

`StationLogic.tick` runs only while someone works at the station. A machine that keeps brewing after the player walks
away ticks in its block entity and changes the host's state; the library syncs it to everyone watching:

```java
public static void serverTick(Level level, BlockPos pos, BlockState state, StillBlockEntity still) {
    if (Diegesis.activeStation((ServerLevel) level, pos).isPresent()) {
        return; // the station's logic ticks while it is in use
    }
    boolean changed = brew(still.stationState()); // your own work on tanks, slots or controls
    if (changed) {
        still.setChanged();
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS); // idle viewers get the update tag
    }
}
```

## Multiblocks

A station spanning several blocks (a long table) lives at one main block. Give the builder an `Anchor` that finds the
main block from any part; every part then opens the same station there, and the scene is placed and turned from that
block (scene coordinates past 16 reach into the other parts).

```java
.anchor((level, pos, state) -> state.getValue(PART) == Part.MAIN ? pos : pos.relative(state.getValue(FACING).getCounterClockWise()))
```

The main block must match the station too.

## Seats

For stations where it matters who is where: the two sides of a board, the posts of a crew.

```java
.seat(Seat.sitting("white", 16, 8, -8))   // scene pixels: the surface the player sits on
.seat(Seat.sitting("black", 16, 8, 40))   // Seat.at(...) is a place to stand at
```

A player who opens the station takes the free seat nearest to them and sees it through the scene's `camera.seats`. With
`sitting` they sit down there, and everyone around sees them sit; leaving stands them up on the seat. When all seats are
taken, others can still open the station and watch from the rig's own view. The logic asks `context.seatOf(player)` and
`context.playerAt(seat)`, the client `view.seat()`; during `onClose` the player still holds the seat.

## The station's own data

Slots, tanks and controls cover what a player touches. For anything else (a board position, a score, a list of what has
been found) a station has one `CompoundTag`:

```java
CompoundTag data = context.state().data();   // a copy
data.putString("fen", board.toFen());
context.state().setData(data);               // saved with the state, sent to every client
```

It goes to the clients in one piece on every change, so keep it small. On the client read `view.state().data()` in
`onStateChanged` (`changes.data()` is true) and in `onSceneReady`. With a `StationHost` it stays after everyone left, and
passers-by get it through the block entity's update tag.

## Stations on other mods' blocks

A station can take over a block of another mod without touching it: name the block, and its use opens the station instead
of its menu. The block entity stays the owner of its items, so it goes on working, hoppers reach it and it drops them when
broken. Bind the slot groups to its inventory in the logic's constructor:

```java
public PotLogic(StationContext station) {
    Container pot = (Container) station.blockEntity();
    station.state().bindSlots("ingredients", SlotStorage.of(pot, 0, 6));
}
```

`SlotStorage.of` wraps a vanilla `Container`; for anything else implement `size`, `get` and `set` (a NeoForge `IItemHandler` is
three lines). A bound group reads and writes the storage directly, what changes there by itself reaches the players on the next
tick, and `save(registries)` leaves it out. Declare such groups `kept()`: nothing is handed back on close. A storage that
checks what goes in overrides `mayPlace(index, stack)` (an item handler's `isItemValid`) and `limit(index, stack)` (its slot
limit): a player's click, a quick move and a drop on a zone ask them together with the group's own rules.

Values the block's menu shows (progress, heat) go into locked controls or the station's data from `tick`. With
`hidesBlock()` the scene draws the block itself, so its parts can move: rebuild the block's shape from its model, read its
state in `onSceneReady`, show the copy while `StationView.isBlockHidden()` (not `isInUse()`, which runs a frame
ahead of the chunk and blinks) and turn it when the station faces another way than the
block. A player without your
mod, or on a server without it, keeps the block's menu.

## Items that never open a station

Some items have their own use on a block or an animal that a station would cut short: a wand held on a crafting table to
turn it into another block, a tool that works on any block it touches. Put such items in the item tag
`diegesis:never_opens_stations`, and with one of them in the main hand no block or entity station opens: the use goes on
as without the library. Your mod needs no dependency on Diegesis for this, only a file in its data:

```json
// data/diegesis/tags/items/never_opens_stations.json (data/diegesis/tags/item/... from 1.21)
{
  "values": [
    { "id": "yourmod:wand", "required": false }
  ]
}
```

Modpacks can add items the same way. The tag comes from the server, so on a server without Diegesis it is empty. In code
the tag is `StationTags.NEVER_OPENS_STATIONS`.

Fire is never meant for a station. A flint and steel, a fire charge and the items of the tag `diegesis:igniters` (another
mod adds its lighter the same way) are never laid down when a station opens: with one in the main hand
`StationView.openedByUse()` is false, so a behaviour that puts what the hand holds into a place leaves it in the hand. On a
block the game's own flint and steel lights (an unlit campfire, candle or candle cake) the station stays closed and the
block is lit. A station on another block that is lit by hand, such as a stove, leaves igniters out in its open condition
(`StationTags.isIgniter`), so the stove's own use lights it.

## Listening to any station

A mod can watch stations it did not make, or add rules to its own from another place: register a `StationListener` during
mod setup, the same on both sides.

```java
Diegesis.addListener(new ResourceLocation("othermod", "furnace"), new StationListener() {
    @Override
    public boolean mayPlace(StationContext station, Player player, SlotRef slot, ItemStack stack) {
        return !stack.is(MyTags.CURSED);   // refuse; never allows what the station refused
    }

    @Override
    public void onPoured(StationContext station, Player player, String from, String to, TankContents poured) {
        MyAdvancements.POURED.trigger((ServerPlayer) player, poured);
    }
});
Diegesis.addListener(new StationListener() { ... });   // every station of every mod
```

A listener has the logic's hooks (`onOpen`, `onClose`, `mayPlace`, `mayTake`, `mayPour`, `onSlotChanged`, `onTaken`,
`onPoured`, `onControlChanged`, `onButton`, `onPoseChanged`, `onCustomAction`) and `onEffect`, which hears every effect
played at the station. It runs where the logic runs, after the logic's own hook, and never while a client only predicts an
action.

- The `may` methods only refuse: the station's logic is asked first, then the listeners in the order they were added, and the
  first `false` ends it. A listener is not asked when the logic already refused.
- A listener never computes outputs or ticks; those stay the station's.
- One that throws is logged once and skipped for that call; the others still run.
- Listeners are picked up when a station starts being used: add them during setup.

## Held stations

A held station is bound to an item instead of a block: a sieve shaken over a bowl, a rod built part by part, a mortar.
Using the item (a right click in the air, or on a block that does nothing with it, either hand) opens its scene in front of
the player's face; the item's own use does not run. Everything else is a station as above: the schema, the logic, the scene
file, behaviours, listeners, effects and every gesture.

```java
public static final StationType SIEVE = Diegesis.station(new ResourceLocation("mymod", "sieve"))
        .heldItem(MyItems.SIEVE)
        .schema(StationSchema.builder()
                .slots("mesh", 1, SlotRules.DEFAULT.kept())   // stays on the sieve
                .slots("flour", 1)                            // given back on leaving
                .output("sifted")
                .build())
        .logic(SieveLogic::new)
        .register();
```

- **Where the scene is.** The scene's camera `position` is put at the player's eyes and the scene turned to their look
  (any angle; it stays upright), so the camera's `position` and `target` decide how far in front and how low the work
  floats. Author it as for a block facing north, the work in the 16-pixel cell. A scene without its own camera gets
  `CameraRig.HELD`: eyes at `[8, 14, -4]`, looking at `[8, 6, 8]`, about three quarters of a block in front.
- **Camera and movement.** The camera stays at the eyes and turns to the work; the body is not drawn, and the scene comes out
  of the hand that holds the item and goes back into it as you leave (`camera.held_from`; `below`: the hand goes down and
  the scene rises from under the view). The scene goes with the player: opened while they fly, fall, glide or ride, it stays
  before their eyes, and everyone around sees it there. Dead, in another dimension, or with another stack in the hand (also
  one that looks the same), the player leaves.
- **State on the stack.** The state lives in the stack's `minecraft:custom_data` component under `HeldStations.KEY`,
  written on the server whenever it changes: kept slots, tanks, controls and the station's data go wherever the item goes;
  slots that are not kept give their items back on leaving. Read it from your own code with
  `HeldStations.state(stack, type, registries)` (a tooltip, an item model, the item's own use) and set an item up with
  `HeldStations.save(stack, state, registries)`; `registries` is `level.registryAccess()`. One stack keeps one state:
  give held stations items that do not stack.
- **The held stack is the station.** Its slot cannot be clicked, picked, spread over or gathered while the scene is open,
  on the client and on the server. `StationContext.heldHand()` and `heldStack()` (and the same on `StationView`) name
  it; `pos()` is only the cell the library gave the scene, no block to read, and `blockEntity()` is null.
- **Opening from code**: `Diegesis.openHeld(serverPlayer, hand)` asks the player's client to open the held station of
  the stack in that hand, skipping `openWhenHeld` (the scene opens a moment later, once the client has placed it);
  `DiegesisClient.openHeld(hand)` opens it from client code as a use would.
- **By tracked hands (VR).** Standing in VR the scene opens without a camera flight or a screen: hung in the air where it
  was opened, or on the hand that holds the item, with the scene's [`on_hand`](scenes.md#on_hand). The hand that holds
  the item is not there for the station, the other one does everything; the inventory board hangs before the body, with
  the item's own slot locked (no board at a station without slots and outputs, such as a book, as the mouse has no panel there). Another press of the use button closes it and does nothing else. A scene on the hand goes
  along with a walking player; one hung in the air is left by walking off. Stations around do not open meanwhile. More:
  [client.md](client.md#held-stations-by-tracked-hands).
- **Not at a held station**: `menu`, `hidesBlock`, seats, anchors and `idleLogic` (`build()` refuses them); `orientation`
  is ignored. The scene's `camera.neighbors` and `idle_visible` do nothing, `lit_as_block` has no block to follow.
- Several held stations for one item: the first registered whose items and `whenHeld` match opens.

### The held item's own slots

An item that already keeps an inventory of its own (another mod's: Aquaculture's rods keep their hook, bait, line and
bobber in a Forge item handler on the stack) is worked through that inventory, as a block station works through its
block's: `heldSlots(group, storage)` makes the group a window on the stack's slots, never a second copy that its own
screens would not know about.

```java
public static final StationType ROD = Diegesis.station(new ResourceLocation("mymod", "rod"))
        .heldItem(MyItems.ROD)
        .schema(StationSchema.builder().slots("tackle", 4, SlotRules.DEFAULT.kept()).build())
        .heldSlots("tackle", stack -> new HandlerSlots(stack))   // size, get, set, mayPlace, limit over its item handler
        .register();
```

- The library asks `storage` for the stack in the hand on the server, and on each client for the stack that client sees
  there (asked again whenever the hand holds another stack object, as after every inventory update): the slots show from
  the first frame, and a change made by the item's own screen shows at the station.
- What a player puts in is checked by the storage's `mayPlace` and `limit` as well as by the group's rules, on the client
  for the look and on the server for real. The storage writes the stack itself; the stack reaches the players as any
  changed item does.
- The group is the item's: `HeldStations.state` and the state saved on the stack leave it out, and it must be `kept()`
  (`build()` refuses a group that would give the item's own contents back on leaving, a group the schema lacks, and
  `heldSlots` on a station that is not held).
- Players near a held station see its scene in front of the user, with what they carry, as at a block. When it lies on a
  tracked hand they see the item in that hand, which changes as parts go on.

## Entity stations

An entity station is bound to kinds of entities instead of blocks: a cow milked into a pail, a sheep sheared and brushed,
saddlebags on a donkey, a horse shod. Using such an entity with the main hand opens its scene round it and the camera flies
to it as to a block; the entity's own use does not happen. Everything else is a station as above.

```java
public static final StationType SHEARING = Diegesis.station(ResourceLocation.fromNamespaceAndPath("mymod", "shearing"))
        .entities(EntityType.SHEEP)
        .whenEntity(entity -> entity instanceof Sheep sheep && !sheep.isBaby() && !sheep.isSheared())
        .openWhenEntity((player, entity) -> player.getMainHandItem().is(Items.SHEARS))
        .schema(StationSchema.builder().slots("fleece", 3).build())
        .logic(ShearingLogic::new)
        .register();
```

- **Where the scene is.** Author it as for a block, with the entity standing in the middle of the 16-pixel cell (its feet
  at `[8, 0, 8]`) facing north (its head towards -Z). The scene is laid where the entity stands as the station opens,
  turned as its body is, at full size: refuse young or odd-sized ones with `whenEntity` when the scene does not fit them.
  The entity itself is drawn by the game as always, never faded by the clear view; put the station's things round it and
  invisible nodes with a `collider` over its parts (the udder, the wool) to make them clickable. Give the scene a camera
  that sees the entity whole: from the side, two or three blocks away.
- **The entity holds still.** A mob stands where it is while anybody works at its station, its body as the scene lies
  round it, and turns its head to the player who came first (as far as a head turns without the body). Its own goals wait
  meanwhile; `letEntityMove()` leaves it to them. At a client-only station the server holds it for the player when it has
  the library too; on a server without it the mob goes its own ways and the station ends when it walks off.
- **It answers.** Its head follows what the player holds out (the scene's `entity.look`), its own model plays gestures (a
  wag, a head tilt, a nuzzle; `entity.gestures`), and effects play its own sounds, hearts and the game's own animations
  (`entity_sound`, `entity_event`, `entity_gesture` steps; `StationView.playEntityGesture`). See `scenes.md`, "entity".
- **The game's own use.** `StationView.useEntity(stack -> ...)` makes the right click the player would make on the entity,
  with a stack of their inventory in the hand: wool shorn, milk in the bucket, love, a wolf tamed, exactly as the game does
  it, also from a client-only station on a server without the library.
- **Following it**: with `followEntity()` the scene and the camera go with the entity wherever it is moved meanwhile, and
  the station ends only eight blocks away (`EntityFrame.MAX_FOLLOW`). A player riding the station's entity is drawn on it
  and never cleared out of the view.
- **It ends** when the entity dies or is gone, is moved more than a block from where its scene is (pushed, pulled on a
  lead, carried off by water), no longer passes `whenEntity` (a sheep sheared bare), or the player walks out of reach.
- **State on the entity.** Kept slots, tanks, controls and the station's data are saved with the entity, one state per
  station (`EntityStations.KEY` in its saved data), written on the server whenever they change, so they go with it
  through chunks, dimensions and restarts. Slots that are not kept give their items back on leaving. Read it with
  `EntityStations.state(entity, type)`, set an entity up with `EntityStations.save(entity, type, state)`. When the entity
  is killed or discarded, the items in its stations' slots fall where it was, as a chest's content falls from a broken
  chest. An entity of your own that is a `StationHost` keeps the state itself instead.
- **The entity is the station.** `StationContext.entity()` and `StationView.entity()` name it (the client's is empty while
  the entity is out of that client's sight); `pos()` is only the cell the station is keyed at (where the entity stood, or
  a free one beside it), no block to read, and `blockEntity()` is null. Milk, shear and feed through the entity.
- **Who opens it.** One entity has one station open at a time; a shared one takes more players, an `exclusive()` one
  only one. Several entity stations may take one kind of entity, told apart by `openWhenEntity` (one with a bucket, one
  with a brush): the first registered whose condition passes opens. Claim and protection mods that guard animals through
  the loader's entity-use event keep it closed where they would refuse the click. The station opens before other mods hear
  the click, so make the condition as narrow as the work: a station on any use with an empty hand takes every such click.
- **Opening from code**: `Diegesis.openEntity(serverPlayer, entity, typeId)` asks the player's client to open the
  entity's station (`typeId` null: the first that takes it), skipping `openWhenEntity`; `Diegesis.activeStation(entity)`
  is the station open there, if any.
- **A ridden animal's inventory** (horse, donkey, mule, llama, camel): `menu(MenuBinding.mount()...)` makes an entity
  station over the inventory the game itself opens, with shift + use or the inventory key in the saddle, on any server. It
  never opens on the use: the server's opening of that inventory opens it, round the animal, instead of the game's screen.
  The menu's slots are vanilla's: 0 the saddle, 1 the armour (a llama's carpet), from 2 the chest (three rows of the
  animal's chest width). A group bound past what this animal has, or to a slot it does not use, shows nothing and takes
  nothing; a server with the library holds the animal still meanwhile. Places other mods add to the inventory (a lead's,
  a banner's, horseshoes') sit anywhere in the menu: `mountExtras("extra", 3)` binds a group to them in menu order, found in
  each menu as it opens (`MenuBinding.addedMountSlots`: the animal's side, past the saddle and armour, but the chest's plain
  slots). `mountPlaces(menu -> ...)` picks them instead, for a mod that adds a chest grid of its own beside its places.

  ```java
  Diegesis.station(new ResourceLocation("mymod", "saddlebags"))
          .entities(EntityType.HORSE, EntityType.DONKEY, EntityType.MULE, EntityType.LLAMA, EntityType.CAMEL)
          .schema(StationSchema.builder().slots("saddle", 1).slots("armor", 1).slots("chest", 15).build())
          .menu(MenuBinding.mount().slots("saddle", 0, 1).slots("armor", 1, 1).slots("chest", 2, 15).build())
          .register();
  ```
- **Not at an entity station**: blocks, held items, a menu other than a mount's, `hidesBlock`, seats, anchors and
  `idleLogic` (`build()` refuses them); `orientation` is ignored. The scene's `camera.neighbors` and `idle_visible` do nothing. Players with
  tracked VR hands get the entity's own use for now.
- Players near an entity station see its scene round the entity, with what each user carries, as at a block.

## Opening from code

`Diegesis.open(serverPlayer, pos)` opens the station at `pos` from server code (for example from your block's `use`
when you decide yourself), returning false when the block is not a station, the player is too far or their client
lacks Diegesis - then show your usual GUI. `Diegesis.close(player)` ends their work; `Diegesis.activeStation(level,
pos)` is the station in use there, if any.

## What the library guarantees

- Item moves are atomic and checked on the server: no duplication with lag, double clicks, or several players at once.
- Clients may send at most 40 actions a second; more are dropped.
- Session items (slots that are not kept) go back to the player on the last close, at logout (before the player is
  saved), or drop at the block when the player is gone.
- Pouring is paced by the server at the tanks' pour rate, whatever the client sends.
