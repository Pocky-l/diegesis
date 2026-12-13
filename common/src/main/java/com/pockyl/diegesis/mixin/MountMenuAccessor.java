package com.pockyl.diegesis.mixin;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractMountInventoryMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * A ridden animal's own inventory in its menu: the chest's slots are over it, while the saddle and the armour are equipment
 * slots of containers of their own (since 1.21.5), so the menu's first slot no longer tells it.
 */
@Mixin(AbstractMountInventoryMenu.class)
public interface MountMenuAccessor {
    @Accessor("mountContainer")
    Container diegesis$mountContainer();
}
