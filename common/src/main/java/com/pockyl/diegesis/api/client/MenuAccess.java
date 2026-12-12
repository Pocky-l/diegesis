package com.pockyl.diegesis.api.client;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;

/**
 * The open vanilla menu of a menu-backed station ({@code Authority.MENU}), from {@link StationView#menu()}. Everything sent
 * through it is what the vanilla screen would have sent.
 */
public interface MenuAccess {
    /** The menu itself: cast it for what its type offers ({@code AbstractFurnaceMenu.getBurnProgress()}). */
    AbstractContainerMenu handle();

    /** Ticks since the server opened the menu. */
    int ticksOpen();

    /** A click on a menu slot, as the vanilla screen makes it: predicted here, sent to the server. */
    void click(int menuSlot, int button, ContainerInput type);

    /**
     * Shift-clicks an inventory slot into the station, the way vanilla routes it. Called before the menu is open or right
     * after, it waits until the menu has been open the binding's {@code autoDelayTicks}; at most one such click goes out a tick.
     */
    void quickMoveFromInventory(int inventorySlot);

    /** A menu button (a stonecutter's result, an enchantment): {@code ServerboundContainerButtonClickPacket}. */
    void pressButton(int id);

    /**
     * Lays a recipe into the menu as the vanilla recipe book does ({@code ServerboundPlaceRecipePacket}): one set, or as many as fit
     * with {@code all}. The server takes only recipes the player has unlocked, in menus with a recipe book. Since Minecraft 26.x a
     * client knows recipes only as the recipe book shows them: {@code recipe} is the id of one of its entries
     * ({@code RecipeDisplayEntry.id()}), no longer the recipe's own id.
     */
    default void placeRecipe(net.minecraft.world.item.crafting.display.RecipeDisplayId recipe, boolean all) {
    }

    /**
     * Hands the menu over to a screen of the game's own, made by {@code screen} for it (a ridden animal's
     * {@code HorseInventoryScreen}, a chest's screen): the station closes, the menu stays open on the server, and the screen
     * works it as if it had opened it; closing that screen closes the menu, as in vanilla. Only while the local player works at
     * the station; otherwise nothing happens.
     *
     * @since 1.0.0-beta.26
     */
    default void showScreen(java.util.function.Function<AbstractContainerMenu, net.minecraft.client.gui.screens.Screen> screen) {
    }
}
