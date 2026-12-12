package com.pockyl.diegesis.forge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.ModList;

import com.pockyl.diegesis.impl.network.Packets;
import com.pockyl.diegesis.platform.Platform;

public final class ForgePlatform implements Platform {
    @Override
    public boolean isModLoaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    @Override
    public boolean hasChannel(ServerPlayer player) {
        return player.connection != null && ForgeNetwork.present(player.connection.connection);
    }

    @Override
    public void send(ServerPlayer player, Packets.ServerPacket packet) {
        if (hasChannel(player)) {
            ForgeNetwork.send(player, packet);
        }
    }

    /** The player whose use of a block {@link #mayUseBlock} is asking about, while it asks. */
    private static ServerPlayer probing;
    /** Whether the asked event reached {@link #endUseProbe}, and whether the block was refused by then. */
    private static boolean probeEnded;
    private static boolean probeDenied;

    @Override
    public boolean mayUseBlock(ServerPlayer player, BlockPos pos) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        probing = player;
        probeEnded = false;
        probeDenied = false;
        try {
            boolean cancelled = ForgeHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit).isCanceled();
            return probeEnded ? !probeDenied : !cancelled;
        } finally {
            probing = null;
        }
    }

    /** The player whose use of an entity {@link #mayUseEntity} is asking about, while it asks. */
    private static ServerPlayer probingEntity;
    private static boolean entityProbeEnded;
    private static boolean entityProbeDenied;

    @Override
    public boolean mayUseEntity(ServerPlayer player, net.minecraft.world.entity.Entity entity) {
        probingEntity = player;
        entityProbeEnded = false;
        entityProbeDenied = false;
        try {
            net.minecraft.world.InteractionResult result = ForgeHooks.onInteractEntity(player, entity, InteractionHand.MAIN_HAND);
            return entityProbeEnded ? !entityProbeDenied : result == null;
        } finally {
            probingEntity = null;
        }
    }

    /**
     * Ends the event {@link #mayUseEntity} fires before the listeners of the lowest priorities, as {@link #endUseProbe} does for
     * blocks: claim mods answer early, what comes last does the click's work (it must not happen: the station opens instead).
     */
    static void endEntityProbe(PlayerInteractEvent.EntityInteract event) {
        if (probingEntity == null || entityProbeEnded || event.getEntity() != probingEntity || event.getLevel().isClientSide()) {
            return;
        }
        entityProbeEnded = true;
        entityProbeDenied = event.isCanceled();
        event.setCanceled(true);
    }

    /**
     * Ends the event {@link #mayUseBlock} fires before the listeners of the lowest priorities: only whether the use may happen is
     * asked, and claim mods answer early (Open Parties and Claims at HIGHEST, FTB Chunks through Architectury at HIGH). What
     * comes last does the click's work: Tinkers' Construct, with an empty hand and its chestplate worn, uses the block itself
     * and always cancels, which took a board's item into the hand, opened the pot's own menu and refused every station.
     */
    static void endUseProbe(PlayerInteractEvent.RightClickBlock event) {
        if (probing == null || probeEnded || event.getEntity() != probing || event.getLevel().isClientSide()) {
            return;
        }
        probeEnded = true;
        // Flan refuses the block alone and lets the item through: the event itself is not cancelled then.
        probeDenied = event.isCanceled() || event.getUseBlock() == Event.Result.DENY;
        event.setCanceled(true);
    }
}
