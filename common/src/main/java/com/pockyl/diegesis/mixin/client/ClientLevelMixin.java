package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.motion.BlockLooks;
import com.pockyl.diegesis.impl.client.motion.Motions;

/**
 * What a hand's motion out in the world needs to hear of: a block's change as the client learns of it, before its chunk is drawn
 * again, and the sound of it, which is held back until the hand is there. Neither loader has an event for the first.
 */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void diegesis$blockChanged(BlockPos pos, BlockState before, BlockState now, int flags, CallbackInfo ci) {
        Motions.get().onChange((ClientLevel) (Object) this, pos, before, now);
    }

    /** A block drawn as it was is heard and seen to do what it did: no flame on a candle the hand has not lit yet. */
    @ModifyVariable(method = "doAnimateTick", at = @At("STORE"), ordinal = 0, require = 0)
    private BlockState diegesis$animateLook(BlockState state, int x, int y, int z, int range, RandomSource random, Block marker,
            BlockPos.MutableBlockPos pos) {
        return BlockLooks.any() ? BlockLooks.look(pos.asLong(), state) : state;
    }

    @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;"
            + "Lnet/minecraft/sounds/SoundSource;FFJ)V", at = @At("HEAD"), cancellable = true)
    private void diegesis$holdSound(Player player, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source,
            float volume, float pitch, long seed, CallbackInfo ci) {
        ClientLevel level = (ClientLevel) (Object) this;
        if (Motions.handedOver(() -> level.playSeededSound(player, x, y, z, sound, source, volume, pitch, seed))
                || Motions.get().onSound(level, x, y, z, sound, source, volume, pitch, seed)) {
            ci.cancel();
        }
    }
}
