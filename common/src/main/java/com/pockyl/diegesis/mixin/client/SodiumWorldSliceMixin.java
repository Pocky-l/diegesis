package com.pockyl.diegesis.mixin.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.HiddenBlocks;
import com.pockyl.diegesis.impl.client.motion.BlockLooks;
import com.pockyl.diegesis.impl.client.render.ClearBlocks;

/**
 * Sodium builds chunk meshes from its own copy of the world: the blocks in the camera's way at a station, and those a scene stands
 * in for, are air there too. As air it hides no face of the blocks around it, and Sodium lights those faces through
 * {@code LevelRenderer.getLightColor} ({@code LightColorMixin}): for a block it takes as opaque, Sodium gives no light at all.
 * Both only while the mesh is built ({@code SodiumMeshingTaskMixin}): what reads the slice after it sees the world as it is.
 * Every block its mesh builder reads, by position or by coordinates, goes through this method. Without
 * Sodium the class is missing and nothing is applied. The descriptor names Mojang's classes: a development run's. A Fabric jar
 * has intermediary names at run time, where the Fabric mixin of the same name applies instead.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.world.LevelSlice", remap = false)
abstract class SodiumWorldSliceMixin {
    @Inject(method = "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("HEAD"), cancellable = true,
            require = 0)
    private void diegesis$clearBlock(int x, int y, int z, CallbackInfoReturnable<BlockState> cir) {
        if (ClearBlocks.hides(x, y, z) || HiddenBlocks.isHidden(x, y, z)) {
            if (ClearBlocks.meshing()) {
                cir.setReturnValue(Blocks.AIR.defaultBlockState());
            }
        } else {
            HiddenBlocks.built(x, y, z);
        }
    }

    /** A block a hand is on its way to is drawn as it was, until the hand is there. */
    @Inject(method = "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"), cancellable = true, require = 0)
    private void diegesis$heldLook(int x, int y, int z, CallbackInfoReturnable<BlockState> cir) {
        if (BlockLooks.any() && ClearBlocks.meshing()) {
            BlockState state = cir.getReturnValue();
            BlockState look = BlockLooks.look(BlockPos.asLong(x, y, z), state);
            if (look != state) {
                cir.setReturnValue(look);
            }
        }
    }
}
