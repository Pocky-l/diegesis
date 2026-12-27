package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A render type's pipelines for improved transparency, not public: a type without them must stay out of its passes. */
@Mixin(RenderSetup.class)
public interface RenderSetupAccessor {
    @Accessor("oitPipelineSet")
    @Nullable OitPipelineSet diegesis$oitPipelineSet();
}
