package com.pockyl.diegesis.fabric.mixin;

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
 * Sodium's copy of the world in a Fabric jar, where Minecraft's classes have intermediary names: the blocks in the camera's way
 * at a station are air there. So is a block whose scene draws it instead: as air it hides no face of the blocks around it
 * (Sodium decides that from the slice, not through {@code Block.shouldRenderFace}). Both only while the mesh is built
 * ({@code SodiumMeshingTaskMixin}): what reads the slice after it sees the world as it is. Loom remaps no descriptor of a target
 * outside Minecraft, so this one is written as it is at run time; in a development run the common mixin of the same name applies
 * instead.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.world.LevelSlice", remap = false)
abstract class SodiumWorldSliceMixin {
    @Inject(method = "getBlockState(III)Lnet/minecraft/class_2680;", at = @At("HEAD"), cancellable = true, require = 0)
    private void diegesis$clearBlock(int x, int y, int z, CallbackInfoReturnable<BlockState> cir) {
        if (ClearBlocks.hides(x, y, z) || HiddenBlocks.isHidden(x, y, z)) {
            if (ClearBlocks.meshing()) {
                cir.setReturnValue(Blocks.AIR.defaultBlockState());
            }
        } else {
            // Sodium without Indium never asks the model: the block read for the mesh is all there is to hear.
            HiddenBlocks.built(x, y, z);
        }
    }

    /** A block a hand is on its way to is drawn as it was, until the hand is there. */
    @Inject(method = "getBlockState(III)Lnet/minecraft/class_2680;", at = @At("RETURN"), cancellable = true, require = 0)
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
