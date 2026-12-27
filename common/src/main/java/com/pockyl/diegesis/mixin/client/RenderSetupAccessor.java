package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.function.Function;

/** A render type's pipelines for improved transparency, not public: a type without them must stay out of its passes. */
@Mixin(RenderSetup.class)
public interface RenderSetupAccessor {
    @Accessor("pipelineProvider")
    Function<@Nullable OitStage, @Nullable RenderPipeline> diegesis$pipelineProvider();
}
