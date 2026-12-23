package com.pockyl.diegesis.fabric.mixin;

import net.minecraft.client.resources.model.ModelDiscovery;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.fabric.DiegesisFabricClient;

import java.util.Map;

/**
 * The scene models take part in every search for the models to load. Fabric adds them in the game's own search only
 * ({@code ModelManager.discoverModelDependencies}); RPF runs a search of its own in its place, and every scene model was then baked as
 * the missing one. A model that is already part of the search is not added twice.
 */
@Mixin(ModelDiscovery.class)
public abstract class ModelDiscoveryMixin {
    @Shadow
    public abstract void addRoot(net.minecraft.client.resources.model.ResolvableModel model);

    @Inject(method = "resolve", at = @At("HEAD"))
    private void diegesis$addSceneModels(CallbackInfoReturnable<Map<Identifier, ResolvedModel>> info) {
        addRoot(resolver -> DiegesisFabricClient.sceneModelIds().forEach(resolver::markDependency));
    }
}
