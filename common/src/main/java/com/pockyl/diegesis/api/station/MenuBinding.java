package com.pockyl.diegesis.api.station;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * How a menu-backed station ({@link Authority#MENU}) maps onto the block's vanilla menu: which menu types it takes, which
 * menu slots its slot groups and outputs show. Any other menu the server opens for the use (a plugin's chest screen, a
 * mod's own table) is left alone: its vanilla screen opens and the station leaves.
 *
 * <pre>{@code
 * MenuBinding.of(MenuType.CRAFTING).output("result", 0).slots("grid", 1, 9).build()
 * }</pre>
 */
public final class MenuBinding {
    /** Ticks the server has to open the menu after the use; then the station gives up and the camera flies back. */
    public static final int DEFAULT_OPEN_TIMEOUT = 30;
    /** Ticks an automatic click waits after the menu opened. */
    public static final int DEFAULT_AUTO_DELAY = 3;

    private final List<MenuType<?>> accepted;
    private final Set<ResourceLocation> acceptedNames;
    private final Map<String, SlotRange> slots;
    private final Map<String, Integer> outputs;
    private final int openTimeoutTicks;
    private final int autoDelayTicks;
    private final boolean mount;

    private MenuBinding(Builder builder) {
        this.accepted = List.copyOf(builder.accepted);
        this.acceptedNames = Set.copyOf(builder.acceptedNames);
        this.slots = Map.copyOf(builder.slots);
        this.outputs = Map.copyOf(builder.outputs);
        this.openTimeoutTicks = builder.openTimeoutTicks;
        this.autoDelayTicks = builder.autoDelayTicks;
        this.mount = builder.mount;
    }

    /** A binding taking menus of these types. */
    public static Builder of(MenuType<?>... accepted) {
        if (accepted.length == 0) {
            throw new IllegalArgumentException("A menu binding needs at least one menu type");
        }
        return new Builder(List.of(accepted));
    }

    /**
     * A binding taking only the menu types of these registry names: the menu of another mod, which registers it after stations
     * are built and need not be installed at all.
     */
    public static Builder named(ResourceLocation... names) {
        if (names.length == 0) {
            throw new IllegalArgumentException("A menu binding needs at least one menu type");
        }
        return new Builder(List.of()).alsoAccepts(names);
    }

    /**
     * A binding taking the inventory of an animal one rides (a horse, donkey, mule, llama or camel), which the server opens with a
     * packet of its own and a menu without a type: on shift + use of the animal, or the inventory key in its saddle. Only for an
     * entity station ({@link StationType.Builder#entities}): the station opens when that inventory arrives for one of its
     * entities, never on the use itself. The menu's slots are vanilla's: 0 the saddle, 1 the armour (a llama's carpet), from 2 the
     * chest, {@code 3 * columns} of them. A group bound past what the animal has, or to a slot it does not use (a llama's saddle),
     * shows nothing and takes nothing.
     *
     * <pre>{@code
     * MenuBinding.mount().slots("saddle", 0, 1).slots("armor", 1, 1).slots("chest", 2, 15).build()
     * }</pre>
     *
     * @since 1.0.0-beta.26
     */
    public static Builder mount() {
        Builder builder = new Builder(List.of());
        builder.mount = true;
        return builder;
    }

    /** Whether this binding takes a ridden animal's inventory ({@link #mount}). */
    public boolean acceptsMount() {
        return mount;
    }

    public boolean accepts(MenuType<?> type) {
        return type != null && (accepted.contains(type) || !acceptedNames.isEmpty() && acceptedNames.contains(BuiltInRegistries.MENU.getKey(type)));
    }

    /** Menu types taken by their registry name ({@link Builder#alsoAccepts}), whether or not their mod is installed. */
    public Set<ResourceLocation> acceptedNames() {
        return acceptedNames;
    }

    public List<MenuType<?>> accepted() {
        return accepted;
    }

    /** Slot group name to the menu slots it shows. */
    public Map<String, SlotRange> slots() {
        return slots;
    }

    /** Output name to the menu slot it shows. */
    public Map<String, Integer> outputs() {
        return outputs;
    }

    public int openTimeoutTicks() {
        return openTimeoutTicks;
    }

    public int autoDelayTicks() {
        return autoDelayTicks;
    }

    /** {@code count} menu slots from {@code first}. */
    public record SlotRange(int first, int count) {
    }

    public static final class Builder {
        private final List<MenuType<?>> accepted;
        private final Set<ResourceLocation> acceptedNames = new LinkedHashSet<>();
        private final Map<String, SlotRange> slots = new LinkedHashMap<>();
        private final Map<String, Integer> outputs = new LinkedHashMap<>();
        private int openTimeoutTicks = DEFAULT_OPEN_TIMEOUT;
        private int autoDelayTicks = DEFAULT_AUTO_DELAY;
        private boolean mount;

        private Builder(List<MenuType<?>> accepted) {
            this.accepted = accepted;
        }

        /**
         * Also takes the menu types of these registry names: another mod's menu that has the same slots as the accepted ones (a mod
         * that gives the crafting table a menu of its own built on vanilla's, Visual Workbench's {@code visualworkbench:crafting}).
         * Named, not given as types: that mod registers them after stations are built, and need not be installed at all.
         */
        public Builder alsoAccepts(ResourceLocation... names) {
            for (ResourceLocation name : names) {
                acceptedNames.add(Objects.requireNonNull(name));
            }
            return this;
        }

        /** The station's slot group {@code group} shows {@code count} menu slots from {@code firstMenuSlot}. */
        public Builder slots(String group, int firstMenuSlot, int count) {
            if (firstMenuSlot < 0 || count <= 0) {
                throw new IllegalArgumentException("Bad menu slots for " + group + ": " + firstMenuSlot + " + " + count);
            }
            slots.put(Objects.requireNonNull(group), new SlotRange(firstMenuSlot, count));
            return this;
        }

        /** The station's output {@code name} shows menu slot {@code menuSlot}; a click takes from it as from that slot. */
        public Builder output(String name, int menuSlot) {
            if (menuSlot < 0) {
                throw new IllegalArgumentException("Bad menu slot for " + name + ": " + menuSlot);
            }
            outputs.put(Objects.requireNonNull(name), menuSlot);
            return this;
        }

        /** Ticks the server has to open the menu, {@value #DEFAULT_OPEN_TIMEOUT} by default. */
        public Builder openTimeoutTicks(int ticks) {
            openTimeoutTicks = Math.max(1, ticks);
            return this;
        }

        /** Ticks an automatic click waits after the menu opened, {@value #DEFAULT_AUTO_DELAY} by default, never below 2. */
        public Builder autoDelayTicks(int ticks) {
            autoDelayTicks = Math.max(2, ticks);
            return this;
        }

        public MenuBinding build() {
            return new MenuBinding(this);
        }
    }
}
