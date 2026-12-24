package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** What {@code RenderType} keeps to itself in plain Minecraft: the library's own render types are made with it. */
@Mixin(RenderType.class)
public interface RenderTypeAccessor {
    @Invoker("create")
    static RenderType diegesis$create(String name, RenderSetup setup) {
        throw new AssertionError();
    }

    @Accessor("state")
    RenderSetup diegesis$setup();
}
