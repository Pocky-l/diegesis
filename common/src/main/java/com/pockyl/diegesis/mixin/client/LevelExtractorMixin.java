package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.util.Continuation;
import net.minecraft.world.level.blockscan.BlockStateConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.render.ClearBlocks;

/**
 * No dark picture of a block over the whole screen while the camera of a station stands in one. Since Minecraft 26.4 the game looks
 * for the block over the view round the camera, no longer round the player's head: a block left out of the picture
 * ({@link ClearBlocks}) still covered it whole, and so would any block the camera flies through. At a held station the camera
 * is the player's own eyes: there only the blocks left out are passed over. Neither loader has a hook before the block is chosen
 * on both: NeoForge's event only refuses the one found first, Fabric has none. NeoForge moved the search into a method of its own
 * that also gives the block's position.
 */
@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
    @ModifyArg(method = {"getViewBlockingState", "getViewBlockingStateAndPos"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/blockscan/BlockMatcher;forEachUntil(Lnet/minecraft/world/level/blockscan/BlockStateConsumer;)Z"))
    private static BlockStateConsumer diegesis$seeThroughAtStation(BlockStateConsumer search) {
        FocusController focus = FocusController.get();
        if (!focus.isActive()) {
            return search;
        }
        ClientStation station = focus.station();
        boolean away = station != null && !station.isHeld();
        return (pos, state) -> away || ClearBlocks.hides(pos) ? Continuation.CONTINUE : search.apply(pos, state);
    }
}
