package com.pockyl.diegesis.impl.client.motion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Blocks drawn in another state than they are in, while a hand is on its way to them. Only the chunk meshes ask
 * ({@code RenderChunkRegionMixin}, {@code SodiumWorldSliceMixin}); the world itself is never changed.
 */
public final class BlockLooks {
    /** Never changed once published: the mesh builders read it on their own threads. */
    private static volatile Map<Long, List<UnaryOperator<BlockState>>> looks = Map.of();

    private BlockLooks() {
    }

    public static boolean any() {
        return !looks.isEmpty();
    }

    /** What the block at {@code pos}, in {@code state}, is drawn as. */
    public static BlockState look(long pos, BlockState state) {
        List<UnaryOperator<BlockState>> here = looks.get(pos);
        if (here == null) {
            return state;
        }
        BlockState drawn = state;
        for (UnaryOperator<BlockState> look : here) {
            drawn = look.apply(drawn);
        }
        return drawn;
    }

    static void hold(BlockPos pos, UnaryOperator<BlockState> look) {
        change(pos, look, true);
    }

    static void release(BlockPos pos, UnaryOperator<BlockState> look) {
        change(pos, look, false);
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            BlockState state = level.getBlockState(pos);
            Minecraft.getInstance().levelRenderer.blockChanged(level, pos, state, state, 8);
        }
    }

    private static synchronized void change(BlockPos pos, UnaryOperator<BlockState> look, boolean add) {
        Map<Long, List<UnaryOperator<BlockState>>> next = new HashMap<>(looks);
        List<UnaryOperator<BlockState>> here = new ArrayList<>(next.getOrDefault(pos.asLong(), List.of()));
        if (add) {
            here.add(look);
        } else {
            here.remove(look);
        }
        if (here.isEmpty()) {
            next.remove(pos.asLong());
        } else {
            next.put(pos.asLong(), List.copyOf(here));
        }
        looks = Map.copyOf(next);
    }
}
