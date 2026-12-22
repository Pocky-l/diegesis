package com.pockyl.diegesis.api.station;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.SlotStorage;
import com.pockyl.diegesis.api.state.StationSchema;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * A kind of in-world interface, bound to blocks (what happens when a player uses such a block), to items (a held station:
 * using the item opens its scene in front of the player's face, {@link Builder#heldItems}) or to entities (an entity station:
 * using an animal opens its scene round the animal, {@link Builder#entities}). Create one with
 * {@link Diegesis#station(ResourceLocation)} in common code, so the server and the client both know it.
 *
 * <pre>{@code
 * public static final StationType LAB_TABLE = Diegesis.station(MyMod.id("lab_table"))
 *         .block(MyBlocks.LAB_TABLE)   // a RegistryObject or any supplier: looked up when first needed
 *         .schema(StationSchema.builder().control("gas", ControlSpec.range(0, 1, 0)).build())
 *         .logic(LabTableLogic::new)
 *         .register();
 * }</pre>
 *
 * The scene (what is drawn and touched) is {@code assets/<namespace>/diegesis/scenes/<path>.json} for the station's id
 * unless {@link Builder#scene} names another.
 */
public final class StationType {
    private final ResourceLocation id;
    private final Set<Block> blocks;
    private final List<Supplier<? extends Collection<? extends Block>>> lateBlocks;
    private volatile Set<Block> resolvedLateBlocks;
    private final Anchor anchor;
    private final List<TagKey<Block>> tags;
    private final Predicate<BlockState> condition;
    private final Authority authority;
    private final StationSchema schema;
    private final ResourceLocation scene;
    private final StationLogic.Factory logic;
    private final OpenCondition openCondition;
    private final Orientation orientation;
    private final double reach;
    private final boolean shared;
    private final List<Seat> seats;
    private final boolean hidesBlock;
    private final Span hidden;
    private final boolean idleLogic;
    private final MenuBinding menu;
    private final Set<Item> heldItems;
    private final List<Supplier<? extends Item>> lateHeldItems;
    private volatile Set<Item> resolvedHeldItems;
    private final List<TagKey<Item>> heldTags;
    private final Predicate<ItemStack> heldCondition;
    private final HeldOpenCondition heldOpenCondition;
    private final Map<String, Function<ItemStack, SlotStorage>> heldSlots;
    private final boolean leavesWhenHurt;
    private final boolean opensByTouch;
    private final Set<EntityType<?>> entityTypes;
    private final List<Supplier<? extends EntityType<?>>> lateEntityTypes;
    private volatile Set<EntityType<?>> resolvedEntityTypes;
    private final List<TagKey<EntityType<?>>> entityTags;
    private final List<Predicate<EntityType<?>>> entityKindTests;
    private final Predicate<Entity> entityCondition;
    private final EntityOpenCondition entityOpenCondition;
    private final boolean holdsEntityStill;
    private final boolean followsEntity;

    private StationType(Builder builder) {
        this.id = builder.id;
        this.blocks = Set.copyOf(builder.blocks);
        this.lateBlocks = List.copyOf(builder.lateBlocks);
        this.anchor = builder.anchor;
        this.tags = List.copyOf(builder.tags);
        this.condition = builder.condition;
        this.authority = builder.authority;
        this.schema = builder.schema;
        this.scene = builder.scene != null ? builder.scene : builder.id;
        this.logic = builder.logic;
        this.openCondition = builder.openCondition;
        this.orientation = builder.orientation;
        this.reach = builder.reach;
        this.shared = builder.shared;
        this.seats = List.copyOf(builder.seats);
        this.hidesBlock = builder.hidesBlock;
        this.hidden = builder.hidden;
        this.idleLogic = builder.idleLogic;
        this.menu = builder.menu;
        this.heldItems = Set.copyOf(builder.heldItems);
        this.lateHeldItems = List.copyOf(builder.lateHeldItems);
        this.heldTags = List.copyOf(builder.heldTags);
        this.heldCondition = builder.heldCondition;
        this.heldOpenCondition = builder.heldOpenCondition;
        this.heldSlots = Collections.unmodifiableMap(new LinkedHashMap<>(builder.heldSlots));
        this.leavesWhenHurt = builder.leavesWhenHurt;
        this.opensByTouch = builder.opensByTouch;
        this.entityTypes = Set.copyOf(builder.entityTypes);
        this.lateEntityTypes = List.copyOf(builder.lateEntityTypes);
        this.entityTags = List.copyOf(builder.entityTags);
        this.entityKindTests = List.copyOf(builder.entityKindTests);
        this.entityCondition = builder.entityCondition;
        this.entityOpenCondition = builder.entityOpenCondition;
        this.holdsEntityStill = builder.holdsEntityStill;
        this.followsEntity = builder.followsEntity;
    }

    /**
     * Whether this is an entity station: bound to kinds of entities (animals, mobs, a minecart), not blocks. Using such an
     * entity opens the scene round it, the camera flies to it as to a block, and kept state lives on the entity
     * ({@link com.pockyl.diegesis.api.state.EntityStations}).
     */
    public boolean isEntity() {
        return !entityTypes.isEmpty() || !lateEntityTypes.isEmpty() || !entityTags.isEmpty() || !entityKindTests.isEmpty();
    }

    /**
     * Whether an entity belongs to this entity station: of one of its kinds, alive, never a player, and {@link Builder#whenEntity}
     * lets it through. Whether a use opens it is {@link #entityOpenCondition()}'s to say.
     */
    public boolean matchesEntity(Entity entity) {
        if (entity == null || !isEntity() || !entity.isAlive() || entity instanceof Player) {
            return false;
        }
        EntityType<?> kind = entity.getType();
        boolean listed = entityTypes.contains(kind) || entityTags.stream().anyMatch(kind::is)
                || !lateEntityTypes.isEmpty() && lateEntityTypes().contains(kind)
                || entityKindTests.stream().anyMatch(test -> test.test(kind));
        return listed && entityCondition.test(entity);
    }

    /** The kinds given as suppliers to {@link Builder#entity(Supplier)}, once they are all registered (empty until then). */
    private Set<EntityType<?>> lateEntityTypes() {
        Set<EntityType<?>> resolved = resolvedEntityTypes;
        if (resolved != null) {
            return resolved;
        }
        Set<EntityType<?>> found = new LinkedHashSet<>();
        for (Supplier<? extends EntityType<?>> supplier : lateEntityTypes) {
            EntityType<?> kind;
            try {
                kind = supplier.get();
            } catch (RuntimeException notYet) {
                return Set.of();
            }
            if (kind == null) {
                return Set.of();
            }
            found.add(kind);
        }
        resolvedEntityTypes = Set.copyOf(found);
        return resolvedEntityTypes;
    }

    /** Whether a use of the entity opens the station ({@link Builder#openWhenEntity}). */
    public EntityOpenCondition entityOpenCondition() {
        return entityOpenCondition;
    }

    /**
     * Whether a mob stands still while players work at its station, its head turned to them ({@link Builder#letEntityMove}).
     * Only a server station holds it: a client-only one cannot stop a mob the server moves.
     */
    public boolean holdsEntityStill() {
        return holdsEntityStill;
    }

    /** Whether the scene and the camera go with the entity as it moves ({@link Builder#followEntity}). */
    public boolean followsEntity() {
        return followsEntity;
    }

    /**
     * The slot groups of a held station that are windows on slots the held item keeps itself ({@link Builder#heldSlots}), each
     * with how to find those slots on a stack; empty for most stations.
     */
    public Map<String, Function<ItemStack, SlotStorage>> heldSlots() {
        return heldSlots;
    }

    /** Whether tracked hands open the station only by a grip or a touch ({@link Builder#opensByTouch()}). */
    public boolean opensByTouch() {
        return opensByTouch;
    }

    /** Whether a player taking damage leaves the station ({@link Builder#leaveWhenHurt()}). */
    public boolean leavesWhenHurt() {
        return leavesWhenHurt;
    }

    /**
     * Whether this is a held station: bound to items, not blocks. Using such an item opens the scene in front of the player's
     * face, and the state lives on the stack ({@link com.pockyl.diegesis.api.state.HeldStations}).
     */
    public boolean isHeld() {
        return !heldItems.isEmpty() || !lateHeldItems.isEmpty() || !heldTags.isEmpty();
    }

    /** Whether a held stack belongs to this held station: one of its items, and {@link Builder#whenHeld} lets it through. */
    public boolean matchesHeld(ItemStack stack) {
        if (stack.isEmpty() || !isHeld()) {
            return false;
        }
        boolean listed = heldItems.contains(stack.getItem()) || heldTags.stream().anyMatch(stack::is)
                || !lateHeldItems.isEmpty() && lateHeldItems().contains(stack.getItem());
        return listed && heldCondition.test(stack);
    }

    /** The items given as suppliers to {@link Builder#heldItem(Supplier)}, once they are all registered (empty until then). */
    private Set<Item> lateHeldItems() {
        Set<Item> resolved = resolvedHeldItems;
        if (resolved != null) {
            return resolved;
        }
        Set<Item> found = new LinkedHashSet<>();
        for (Supplier<? extends Item> supplier : lateHeldItems) {
            Item item;
            try {
                item = supplier.get();
            } catch (RuntimeException notYet) {
                return Set.of();
            }
            if (item == null) {
                return Set.of();
            }
            found.add(item);
        }
        resolvedHeldItems = Set.copyOf(found);
        return resolvedHeldItems;
    }

    /** Whether a use of the held item opens the station ({@link Builder#openWhenHeld}). */
    public HeldOpenCondition heldOpenCondition() {
        return heldOpenCondition;
    }

    /** The vanilla menu a {@link Authority#MENU} station works through, or null. */
    public MenuBinding menuBinding() {
        return menu;
    }

    /** Whether the scene stands in for the block's own model while the station is in use. */
    public boolean hidesBlock() {
        return hidesBlock;
    }

    /**
     * The blocks the scene stands in for while the station is in use ({@link Builder#hidesBlocks}): the main block alone unless the
     * station names more. Empty when it hides none.
     */
    public java.util.Collection<BlockPos> hiddenBlocks(BlockGetter level, BlockPos pos) {
        if (!hidesBlock) {
            return List.of();
        }
        java.util.Collection<BlockPos> more = hidden.blocks(level, pos);
        if (more.isEmpty()) {
            return List.of(pos);
        }
        Set<BlockPos> all = new LinkedHashSet<>();
        all.add(pos);
        more.forEach(block -> all.add(block.immutable()));
        return all;
    }

    /** Whether the logic also runs on clients while nobody works at the station ({@link Builder#idleLogic}). */
    public boolean idleLogic() {
        return idleLogic;
    }

    /** The places at the station, in the order they were added; empty when it has none. */
    public List<Seat> seats() {
        return seats;
    }

    /** The seat closest to a world position among those {@code free} lets through; empty when none is left. */
    public java.util.Optional<Seat> nearestSeat(net.minecraft.core.BlockPos pos, net.minecraft.core.Direction facing,
            net.minecraft.world.phys.Vec3 player, Predicate<Seat> free) {
        Seat best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Seat seat : seats) {
            double distance = seat.worldPosition(pos, facing).distanceToSqr(player);
            if (distance < bestDistance && free.test(seat)) {
                best = seat;
                bestDistance = distance;
            }
        }
        return java.util.Optional.ofNullable(best);
    }

    public static Builder builder(ResourceLocation id) {
        return new Builder(id);
    }

    public ResourceLocation id() {
        return id;
    }

    /** Blocks matched directly (fast lookup); see also {@link #tags()} and {@link #lateBlocks()}. */
    public Set<Block> blocks() {
        return blocks;
    }

    /** Whether the station also names blocks through suppliers ({@link Builder#block(Supplier)}, {@link Builder#blocks(Supplier)}). */
    public boolean hasLateBlocks() {
        return !lateBlocks.isEmpty();
    }

    /** The blocks given as suppliers, looked up once they are all registered (empty until then). */
    public Set<Block> lateBlocks() {
        Set<Block> resolved = resolvedLateBlocks;
        if (resolved != null) {
            return resolved;
        }
        Set<Block> found = new LinkedHashSet<>();
        for (Supplier<? extends Collection<? extends Block>> supplier : lateBlocks) {
            Collection<? extends Block> some;
            try {
                some = supplier.get();
            } catch (RuntimeException notYet) {
                return Set.of();
            }
            if (some == null) {
                return Set.of();
            }
            for (Block block : some) {
                if (block == null) {
                    return Set.of();
                }
                found.add(block);
            }
        }
        resolvedLateBlocks = Set.copyOf(found);
        return resolvedLateBlocks;
    }

    /** Where the station of a used block lives: the block itself, or the main block of a multiblock. */
    public Anchor anchor() {
        return anchor;
    }

    public List<TagKey<Block>> tags() {
        return tags;
    }

    /** Whether a block state belongs to this station. */
    public boolean matches(BlockState state) {
        boolean listed = blocks.contains(state.getBlock()) || tags.stream().anyMatch(state::is)
                || !lateBlocks.isEmpty() && lateBlocks().contains(state.getBlock());
        return listed && condition.test(state);
    }

    public Authority authority() {
        return authority;
    }

    public StationSchema schema() {
        return schema;
    }

    /** The scene id: {@code assets/<namespace>/diegesis/scenes/<path>.json}. */
    public ResourceLocation scene() {
        return scene;
    }

    public StationLogic.Factory logic() {
        return logic;
    }

    public OpenCondition openCondition() {
        return openCondition;
    }

    public Orientation orientation() {
        return orientation;
    }

    /** How far (blocks, from the eyes to the block centre) a player may be to work at the station. */
    public double reach() {
        return reach;
    }

    /** Whether several players may work at the same block at once, sharing its state. */
    public boolean shared() {
        return shared;
    }

    @Override
    public String toString() {
        return "StationType[" + id + "]";
    }

    /** Decides whether using the block opens the station; otherwise the block's normal use happens. */
    @FunctionalInterface
    public interface OpenCondition {
        /** Like vanilla: sneaking with an item in hand uses the item instead of the block. */
        OpenCondition DEFAULT = (player, pos, state) -> !(player.isSecondaryUseActive()
                && (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()));

        /** Runs on the client when the block is used and again on the server; false leaves the block its normal use. */
        boolean test(Player player, BlockPos pos, BlockState state);
    }

    /** Decides whether using a held station's item opens the station; otherwise the item's own use happens. */
    @FunctionalInterface
    public interface HeldOpenCondition {
        /** As at a block station: sneaking uses the item itself. */
        HeldOpenCondition DEFAULT = (player, hand, stack) -> !player.isSecondaryUseActive();

        /** Runs on the client when the item is used and again on the server; false leaves the item its own use. */
        boolean test(Player player, InteractionHand hand, ItemStack stack);
    }

    /**
     * Decides whether using an entity opens its entity station; otherwise the entity's normal use happens (milking a cow with a
     * bucket, feeding it, putting on a lead). Several entity stations may take one kind of entity, told apart by this: the first
     * registered whose condition passes opens.
     */
    @FunctionalInterface
    public interface EntityOpenCondition {
        /**
         * Sneaking uses the entity as without the library (a donkey's chest, a horse's inventory), and nobody rides it: a ridden
         * horse is no place to work at.
         */
        EntityOpenCondition DEFAULT = (player, entity) -> !player.isSecondaryUseActive() && !entity.isVehicle();

        /**
         * Runs on the client when the entity is used with the main hand and again on the server; false leaves the entity its
         * normal use. Read the hand's item from {@code player} to open only with a tool (shears, a brush).
         */
        boolean test(Player player, Entity entity);
    }

    /**
     * Finds the block a station belongs to. A station spanning several blocks (a long table, a machine of four blocks)
     * lives at one main block: every part opens the same station there, and its scene is placed and turned from that
     * block (it may reach beyond it - scene coordinates past 16 pixels are the neighbouring blocks).
     */
    @FunctionalInterface
    public interface Anchor {
        /** Every block is its own station. */
        Anchor SELF = (level, pos, state) -> pos;

        /**
         * The main block's position for a use of the block at {@code pos}; {@code pos} itself for the main block. The
         * main block must match the station too.
         */
        BlockPos resolve(BlockGetter level, BlockPos pos, BlockState state);
    }

    /**
     * The other blocks of a multiblock station that its scene stands in for together with the main block, for one that
     * {@link Builder#hidesBlocks}: a tower whose parts lift off, a long table whose leaves fold.
     */
    @FunctionalInterface
    public interface Span {
        /** Only the main block. */
        Span NONE = (level, pos) -> List.of();

        /** The other blocks to hide with the main block at {@code pos}; asked every tick while the station is in use. */
        java.util.Collection<BlockPos> blocks(BlockGetter level, BlockPos pos);
    }

    /** How the scene is turned for a use of the station. */
    public enum Orientation {
        /** The block's facing property when it has one, otherwise towards the player who opens it. */
        AUTO,
        /** Always the block's facing property ({@code facing} or {@code horizontal_facing}); north when missing. */
        BLOCK,
        /** Towards the player who opens the station. */
        PLAYER,
        /**
         * Towards the player who opens the station at their own angle round the block, not only the four sides: the scene's front
         * faces the player exactly, so the camera comes from where they stand. For a block that looks alike from every side (an
         * enchanting table). {@link #resolve} gives the nearest side; the client's {@code StationView.turn()} says how far past
         * it the scene is turned, so that a node standing in for the block itself can be turned back to the world's sides.
         */
        PLAYER_FREE,
        /** Never turned: the scene as authored, front to the north. */
        FIXED,
        /**
         * The block's facing property turned round; north when missing. For blocks whose facing names their back, such as
         * furniture that takes the direction its placer looked in: the scene's front is then the block's front.
         */
        BLOCK_OPPOSITE;

        /** The facing for a use of the station by a player standing in {@code playerDirection} from it. */
        public Direction resolve(BlockState state, Direction towardsPlayer) {
            Direction fromBlock = blockFacing(state);
            return switch (this) {
                case AUTO -> fromBlock != null ? fromBlock : towardsPlayer;
                case BLOCK -> fromBlock != null ? fromBlock : Direction.NORTH;
                case PLAYER, PLAYER_FREE -> towardsPlayer;
                case FIXED -> Direction.NORTH;
                case BLOCK_OPPOSITE -> fromBlock != null ? fromBlock.getOpposite() : Direction.NORTH;
            };
        }

        private static Direction blockFacing(BlockState state) {
            if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            }
            if (state.hasProperty(BlockStateProperties.FACING)) {
                Direction facing = state.getValue(BlockStateProperties.FACING);
                return facing.getAxis().isHorizontal() ? facing : null;
            }
            return null;
        }
    }

    public static final class Builder {
        private boolean hidesBlock;
        private Span hidden = Span.NONE;
        private boolean idleLogic;
        private final ResourceLocation id;
        private final Set<Block> blocks = new LinkedHashSet<>();
        private final List<Supplier<? extends Collection<? extends Block>>> lateBlocks = new java.util.ArrayList<>();
        private Anchor anchor = Anchor.SELF;
        private final List<TagKey<Block>> tags = new java.util.ArrayList<>();
        private Predicate<BlockState> condition = state -> true;
        private Authority authority = Authority.SERVER;
        private StationSchema schema = StationSchema.EMPTY;
        private ResourceLocation scene;
        private StationLogic.Factory logic = station -> StationLogic.NONE;
        private OpenCondition openCondition = OpenCondition.DEFAULT;
        private Orientation orientation = Orientation.AUTO;
        private double reach = 6.0;
        private boolean shared = true;
        private final List<Seat> seats = new java.util.ArrayList<>();
        private MenuBinding menu;
        private final Set<Item> heldItems = new LinkedHashSet<>();
        private final List<Supplier<? extends Item>> lateHeldItems = new java.util.ArrayList<>();
        private final List<TagKey<Item>> heldTags = new java.util.ArrayList<>();
        private Predicate<ItemStack> heldCondition = stack -> true;
        private HeldOpenCondition heldOpenCondition = HeldOpenCondition.DEFAULT;
        private final Map<String, Function<ItemStack, SlotStorage>> heldSlots = new LinkedHashMap<>();
        private boolean orientationSet;
        private boolean anchorSet;
        private boolean leavesWhenHurt;
        private boolean opensByTouch;
        private final Set<EntityType<?>> entityTypes = new LinkedHashSet<>();
        private final List<Supplier<? extends EntityType<?>>> lateEntityTypes = new java.util.ArrayList<>();
        private final List<TagKey<EntityType<?>>> entityTags = new java.util.ArrayList<>();
        private final List<Predicate<EntityType<?>>> entityKindTests = new java.util.ArrayList<>();
        private Predicate<Entity> entityCondition = entity -> true;
        private EntityOpenCondition entityOpenCondition = EntityOpenCondition.DEFAULT;
        private boolean holdsEntityStill = true;
        private boolean followsEntity;

        private Builder(ResourceLocation id) {
            this.id = Objects.requireNonNull(id);
        }

        /** The blocks that open this station. */
        public Builder blocks(Block... values) {
            blocks.addAll(List.of(values));
            return this;
        }

        /**
         * A block that opens this station, looked up when it is first needed: for blocks registered after the station is
         * built (a Forge {@code RegistryObject}, a Fabric field filled in the mod initializer).
         */
        public Builder block(Supplier<? extends Block> value) {
            Objects.requireNonNull(value);
            lateBlocks.add(() -> {
                Block block = value.get();
                return block == null ? null : List.of(block);
            });
            return this;
        }

        /**
         * Blocks that open this station, all looked up together when first needed: for a set that is only known once every block is
         * registered, such as every block of a kind another mod adds (its own twins of other mods' blocks). The supplier is asked
         * until it answers: null, a null block or an exception means "not yet". An empty collection is an answer.
         */
        public Builder blocks(Supplier<? extends Collection<? extends Block>> values) {
            lateBlocks.add(Objects.requireNonNull(values));
            return this;
        }

        /** The main block of a multiblock station (see {@link Anchor}); every block is its own station by default. */
        public Builder anchor(Anchor value) {
            anchor = Objects.requireNonNull(value);
            anchorSet = true;
            return this;
        }

        /** Every block in a tag opens this station. */
        public Builder tag(TagKey<Block> tag) {
            tags.add(tag);
            return this;
        }

        /** Only block states passing {@code value} open the station (e.g. only the lower half of a tall block). */
        public Builder when(Predicate<BlockState> value) {
            condition = value;
            return this;
        }

        /** {@link Authority#SERVER} by default. */
        public Builder authority(Authority value) {
            authority = value;
            return this;
        }

        /**
         * The station works through the block's own vanilla menu ({@link Authority#MENU}): the use goes to the server as in
         * vanilla, the menu it opens is taken without its screen, and the station's slots and outputs show the menu slots the
         * binding names. Works on any server. Register such a station from the client entry point.
         */
        public Builder menu(MenuBinding binding) {
            menu = Objects.requireNonNull(binding);
            authority = Authority.MENU;
            return this;
        }

        /** Shorthand for {@code authority(Authority.CLIENT)}. */
        public Builder clientOnly() {
            return authority(Authority.CLIENT);
        }

        public Builder schema(StationSchema value) {
            schema = value;
            return this;
        }

        /** Another scene than the one named like the station. */
        public Builder scene(ResourceLocation value) {
            scene = value;
            return this;
        }

        public Builder logic(StationLogic.Factory value) {
            logic = value;
            return this;
        }

        public Builder openWhen(OpenCondition value) {
            openCondition = value;
            return this;
        }

        public Builder orientation(Orientation value) {
            orientation = value;
            orientationSet = true;
            return this;
        }

        public Builder reach(double blocks) {
            reach = blocks;
            return this;
        }

        /** One player at a time; others get the block's normal use while it is busy. */
        public Builder exclusive() {
            shared = false;
            return this;
        }

        /**
         * The block's own model is not drawn while the station is in use, for everyone who sees it: the scene shows the block
         * instead, so its parts can open and move. The block is back when the last player has left. Works on any block, also
         * another mod's; its block entity renderer, if it has one, goes on drawing.
         */
        public Builder hidesBlock() {
            hidesBlock = true;
            return this;
        }

        /**
         * {@link #hidesBlock()} for a multiblock: the other blocks {@code span} names are hidden with the main block, for everyone
         * who sees the station, while it is in use. Each must be one of the station's blocks (they open it through its
         * {@link #anchor}), so that its model can be left out; their block entity renderers go on drawing.
         */
        public Builder hidesBlocks(Span span) {
            hidesBlock = true;
            hidden = Objects.requireNonNull(span);
            return this;
        }

        /**
         * Shows the block's real state in an {@code idle_visible} scene while nobody works at the station, with no traffic: every
         * client near it makes its own copy of the logic and runs {@link StationLogic#tick} on it. For stations on blocks whose block
         * entity is no {@code StationHost} but sends its content to clients anyway: the logic binds the slots as on the server, and
         * must only read and set the state there, it is no authority. Once somebody works at the station the server's state takes over.
         */
        public Builder idleLogic() {
            idleLogic = true;
            return this;
        }

        /**
         * A place at the station. A player who opens the station takes the free seat nearest to them and sees it through the
         * scene's {@code camera.seats} shot of that seat; with every seat taken they watch from the rig's own camera.
         */
        public Builder seat(Seat value) {
            if (seats.stream().anyMatch(seat -> seat.id().equals(value.id()))) {
                throw new IllegalArgumentException("Station " + id + " has two seats named " + value.id());
            }
            seats.add(value);
            return this;
        }

        /**
         * Makes this a held station: using one of these items opens its scene in front of the player's face, with no block. The
         * scene's camera rig is put at the player's eyes and the state lives on the stack. A station is either held or bound to
         * blocks.
         */
        public Builder heldItems(Item... values) {
            heldItems.addAll(List.of(values));
            return this;
        }

        /** {@link #heldItems} for an item looked up when first needed (a Forge {@code RegistryObject}, a Fabric field). */
        public Builder heldItem(Supplier<? extends Item> value) {
            lateHeldItems.add(Objects.requireNonNull(value));
            return this;
        }

        /** {@link #heldItems} for every item in a tag. */
        public Builder heldTag(TagKey<Item> tag) {
            heldTags.add(Objects.requireNonNull(tag));
            return this;
        }

        /** Only held stacks passing {@code value} open the station (an unassembled rod, a sieve with its mesh). */
        public Builder whenHeld(Predicate<ItemStack> value) {
            heldCondition = Objects.requireNonNull(value);
            return this;
        }

        /** Whether a use of the held item opens the station; every use but a sneaking one by default. */
        public Builder openWhenHeld(HeldOpenCondition value) {
            heldOpenCondition = Objects.requireNonNull(value);
            return this;
        }

        /**
         * Makes a slot group of a held station a window on slots the held item keeps itself, as a block station's group is bound to
         * its block's inventory ({@link com.pockyl.diegesis.api.state.StationState#bindSlots}): another mod's item that carries
         * its own inventory (a Forge item handler on the stack, as Aquaculture's rods keep their hook, bait, line and bobber).
         * {@code storage} gives a stack's slots; the library asks it on the server for the stack in the hand and on each client
         * for the stack it sees there, so the slots show from the first frame and what the item's own screens change shows too.
         * What a player puts in is checked by the storage ({@link SlotStorage#mayPlace},
         * {@link SlotStorage#limit}) as well as by the group's rules. The items stay in the item:
         * the group is not part of the state saved on the stack, and it must be {@code kept()}, never given back on leaving.
         *
         * <pre>{@code
         * .heldSlots("tackle", stack -> new RodTackle(stack))   // four slots over the rod's item handler
         * }</pre>
         */
        public Builder heldSlots(String group, Function<ItemStack, SlotStorage> storage) {
            heldSlots.put(Objects.requireNonNull(group), Objects.requireNonNull(storage));
            return this;
        }

        /**
         * Tracked hands (VR) open the station only when they ask for it: a grip at its block, or a finger put into it. By default it
         * opens as soon as a hand comes near, which is wrong for a block that starts up, plays a sound or takes over when it opens
         * (a computer one only walks past). Nothing for the mouse, which always asks by a click. Experimental, see
         * {@code TrackedHand}.
         */
        public Builder opensByTouch() {
            opensByTouch = true;
            return this;
        }

        /**
         * A player who takes damage leaves the station at once, the camera back at their eyes: for work that stops when a mob
         * attacks (a rod built by hand at night). Off by default: the player stays until they leave or are pushed out of reach.
         */
        public Builder leaveWhenHurt() {
            leavesWhenHurt = true;
            return this;
        }

        /**
         * Makes this an entity station: using one of these kinds of entities with the main hand opens its scene round the entity,
         * and the camera flies to it as to a block. The scene is authored as for a block, with the entity standing in the middle
         * of the 16-pixel cell (its feet at 8, 0, 8) facing north (its head towards -Z); it is placed where the entity stands,
         * turned as its body is, at full size. A mob stands still while worked at ({@link #letEntityMove}); the station ends when
         * the entity dies, goes away or is moved more than a block. A station is bound to blocks, to items or to entities.
         *
         * <pre>{@code
         * Diegesis.station(MyMod.id("shearing"))
         *         .entities(EntityType.SHEEP)
         *         .whenEntity(entity -> entity instanceof Sheep sheep && !sheep.isBaby())
         *         .openWhenEntity((player, entity) -> player.getMainHandItem().is(Items.SHEARS))
         *         .logic(ShearingLogic::new)
         *         .register();
         * }</pre>
         */
        public Builder entities(EntityType<?>... values) {
            entityTypes.addAll(List.of(values));
            return this;
        }

        /** {@link #entities} for a kind looked up when first needed (a Forge {@code RegistryObject}, a Fabric field). */
        public Builder entity(Supplier<? extends EntityType<?>> value) {
            lateEntityTypes.add(Objects.requireNonNull(value));
            return this;
        }

        /** {@link #entities} for every kind of entity in a tag. */
        public Builder entityTag(TagKey<EntityType<?>> tag) {
            entityTags.add(Objects.requireNonNull(tag));
            return this;
        }

        /**
         * {@link #entities} for every kind passing {@code test}, asked whenever an entity is matched: kinds another mod registers,
         * known by their namespace or name and not listed one by one (each breed of a horse mod).
         *
         * @since 1.0.0-beta.26
         */
        public Builder entitiesWhere(Predicate<EntityType<?>> test) {
            entityKindTests.add(Objects.requireNonNull(test));
            return this;
        }

        /** Only entities passing {@code value} have the station (grown ones, a sheep with wool, a tamed horse). */
        public Builder whenEntity(Predicate<Entity> value) {
            entityCondition = Objects.requireNonNull(value);
            return this;
        }

        /** Whether a use of the entity opens the station; every use but a sneaking one, of an entity nobody rides, by default. */
        public Builder openWhenEntity(EntityOpenCondition value) {
            entityOpenCondition = Objects.requireNonNull(value);
            return this;
        }

        /**
         * The mob goes on with what it does while players work at its station: it is not held still. Its scene stays where it
         * opened, so the station ends once the mob has walked a block away. For a scene that needs the mob only to open.
         */
        public Builder letEntityMove() {
            holdsEntityStill = false;
            return this;
        }

        /**
         * The scene and the camera go with the entity wherever it is moved meanwhile (pushed, led on a lead, carried by water,
         * walking off on a server without the library), instead of the station ending a block from where it opened. It ends
         * once the entity is {@link com.pockyl.diegesis.impl.EntityFrame#MAX_FOLLOW} blocks away. Its turn stays as it opened
         * while the mob is held still; with {@link #letEntityMove} the scene turns with its body too.
         *
         * @since 1.0.0-beta.26
         */
        public Builder followEntity() {
            followsEntity = true;
            return this;
        }

        public StationType build() {
            boolean held = !heldItems.isEmpty() || !lateHeldItems.isEmpty() || !heldTags.isEmpty();
            boolean entity = !entityTypes.isEmpty() || !lateEntityTypes.isEmpty() || !entityTags.isEmpty()
                    || !entityKindTests.isEmpty();
            if (held && entity) {
                throw new IllegalStateException("Station " + id + " is bound to items and to entities: a station has one of them");
            }
            if (held) {
                checkHeld();
            } else if (entity) {
                checkEntity();
            } else if (blocks.isEmpty() && tags.isEmpty() && lateBlocks.isEmpty()) {
                throw new IllegalStateException("Station " + id + " has no blocks");
            }
            checkHeldSlots(held);
            if (authority == Authority.CLIENT && schema.hasItems()) {
                throw new IllegalStateException("Station " + id + " is client-only but has slots or outputs: items can only move"
                        + " between a player and a station through the server");
            }
            if (menu != null && menu.acceptsMount() && !entity) {
                throw new IllegalStateException("Station " + id + " takes a mount's inventory (MenuBinding.mount()) but is not bound"
                        + " to entities: use entities(..)");
            }
            if (authority == Authority.MENU) {
                checkMenu();
            } else if (menu != null) {
                throw new IllegalStateException("Station " + id + " has a menu binding but authority " + authority);
            }
            return new StationType(this);
        }

        private void checkHeld() {
            String what = !blocks.isEmpty() || !tags.isEmpty() || !lateBlocks.isEmpty() ? "blocks"
                    : authority == Authority.MENU || menu != null ? "a menu"
                    : hidesBlock ? "a hidden block"
                    : !seats.isEmpty() ? "seats"
                    : anchorSet ? "an anchor"
                    : idleLogic ? "idle logic" : null;
            if (what != null) {
                throw new IllegalStateException("Station " + id + " is held (bound to items) and cannot have " + what);
            }
            if (orientationSet && orientation != Orientation.PLAYER_FREE) {
                com.pockyl.diegesis.DiegesisMod.LOGGER.warn("Station {} is held: its orientation is ignored", id);
            }
            // The scene always faces the player at their own angle, and nobody else can join the one holding it.
            orientation = Orientation.PLAYER_FREE;
            shared = false;
        }

        private void checkEntity() {
            String what = !blocks.isEmpty() || !tags.isEmpty() || !lateBlocks.isEmpty() ? "blocks"
                    // A ridden animal's inventory is the one menu an entity opens by itself (MenuBinding.mount).
                    : menu != null && !menu.acceptsMount() ? "a menu other than a mount's (MenuBinding.mount())"
                    : hidesBlock ? "a hidden block"
                    : !seats.isEmpty() ? "seats"
                    : anchorSet ? "an anchor"
                    : idleLogic ? "idle logic" : null;
            if (what != null) {
                throw new IllegalStateException("Station " + id + " is bound to entities and cannot have " + what);
            }
            if (orientationSet && orientation != Orientation.FIXED) {
                com.pockyl.diegesis.DiegesisMod.LOGGER.warn("Station {} is bound to entities: its scene turns as the entity's body,"
                        + " the orientation is ignored", id);
            }
            orientation = Orientation.FIXED;
        }

        private void checkHeldSlots(boolean held) {
            if (heldSlots.isEmpty()) {
                return;
            }
            if (!held) {
                throw new IllegalStateException("Station " + id + " binds slots to the held item but is not held: use heldItems(..)");
            }
            heldSlots.keySet().forEach(name -> {
                StationSchema.SlotGroup group = schema.slotGroups().get(name);
                if (group == null) {
                    throw new IllegalStateException("Station " + id + " binds slot group " + name + " to the held item but has no such group");
                }
                if (group.rules().returnOnClose()) {
                    throw new IllegalStateException("Station " + id + ": slot group " + name + " is the held item's own and would give its"
                            + " items back on leaving: make its rules kept()");
                }
            });
        }

        private void checkMenu() {
            if (menu == null) {
                throw new IllegalStateException("Station " + id + " has authority MENU but no menu binding: use menu(..)");
            }
            schema.slotGroups().forEach((name, group) -> {
                int bound = menu.groupSize(name);
                if (bound != group.size()) {
                    throw new IllegalStateException("Station " + id + ": slot group " + name + " has " + group.size()
                            + " slots, its menu binding " + (bound == 0 ? "none" : bound));
                }
            });
            for (String output : schema.outputs()) {
                if (!menu.outputs().containsKey(output)) {
                    throw new IllegalStateException("Station " + id + ": output " + output + " has no menu slot");
                }
            }
        }

        /** Builds the station and registers it with {@link Diegesis#register}. */
        public StationType register() {
            return Diegesis.register(build());
        }
    }
}
