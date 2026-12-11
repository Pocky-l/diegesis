package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.renderer.entity.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How big and dark an entity's shadow is, for the shadow cast under a player's model where it is drawn. */
@Mixin(EntityRenderer.class)
public interface EntityRendererAccessor {
    @Accessor("shadowRadius")
    float diegesis$shadowRadius();

    @Accessor("shadowStrength")
    float diegesis$shadowStrength();
}
