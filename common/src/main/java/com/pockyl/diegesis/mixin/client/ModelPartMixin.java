package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.entity.EntityPoses;

import java.util.List;
import java.util.Map;

/**
 * Remembers the name each part of a model has under its parent, as the part is made: a model keeps its head and legs in fields
 * and forgets the root that named them, and an entity gesture finds them by those names.
 */
@Mixin(ModelPart.class)
abstract class ModelPartMixin {
    @Inject(method = "<init>(Ljava/util/List;Ljava/util/Map;)V", at = @At("RETURN"), require = 0)
    private void diegesis$name(List<ModelPart.Cube> cubes, Map<String, ModelPart> children, CallbackInfo ci) {
        EntityPoses.named(children);
    }
}
