package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.api.client.HandFeel;

/**
 * Warmth: a palm near fire feels a faint slow swell now and then, the stronger the nearer, fading the longer it stays there:
 * it is felt on coming near, never as a buzz that runs on. Fire is a lit furnace, smoker or blast furnace, a lit campfire,
 * fire, lava, magma, and what Farmer's Delight counts as heat under a pot (its stove).
 */
final class HandWarmth {
    /** Nearer than this to a hot block the palm feels it, in blocks; the nearer the stronger. */
    private static final double FELT_WITHIN = 0.75;
    /** Ticks between two swells. */
    private static final int EVERY = 24;
    /** Ticks near the fire over which the swells fade to nothing. */
    private static final int FADES_OVER = 240;
    /** Ticks away from fire after which it is felt in full again. */
    private static final int FRESH_AFTER = 60;
    /** How strong the swell is at the edge of {@link #FELT_WITHIN}, as a share of the nearest. */
    private static final float FAINTEST = 0.4F;
    private static final TagKey<Block> HEAT_SOURCES = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("farmersdelight", "heat_sources"));

    private static final int[] NEAR_FOR = new int[InteractionHand.values().length];
    private static final int[] AWAY_FOR = new int[InteractionHand.values().length];
    private static final int[] NEXT = new int[InteractionHand.values().length];

    private HandWarmth() {
    }

    static void tick(Level level, InteractionHand hand, HandPose pose) {
        int i = hand.ordinal();
        double distance = pose == null || level == null ? Double.MAX_VALUE : nearestFire(level, pose.position());
        if (distance > FELT_WITHIN) {
            if (++AWAY_FOR[i] >= FRESH_AFTER) {
                NEAR_FOR[i] = 0;
            }
            NEXT[i] = 0;
            return;
        }
        AWAY_FOR[i] = 0;
        NEAR_FOR[i]++;
        if (--NEXT[i] > 0) {
            return;
        }
        NEXT[i] = EVERY;
        float fade = 1.0F - Math.min(1.0F, NEAR_FOR[i] / (float) FADES_OVER);
        float close = (float) (1.0 - distance / FELT_WITHIN);
        Hands.feel(hand, HandFeel.WARMTH, fade * (FAINTEST + (1.0F - FAINTEST) * close));
    }

    /** How far the palm is from the nearest hot block around it, in blocks (0 inside one); very far for none. */
    private static double nearestFire(Level level, Vec3 palm) {
        BlockPos centre = BlockPos.containing(palm);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double best = Double.MAX_VALUE;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    pos.set(centre.getX() + dx, centre.getY() + dy, centre.getZ() + dz);
                    if (!isFire(level.getBlockState(pos))) {
                        continue;
                    }
                    double x = Math.max(Math.max(pos.getX() - palm.x, 0.0), palm.x - pos.getX() - 1.0);
                    double y = Math.max(Math.max(pos.getY() - palm.y, 0.0), palm.y - pos.getY() - 1.0);
                    double z = Math.max(Math.max(pos.getZ() - palm.z, 0.0), palm.z - pos.getZ() - 1.0);
                    best = Math.min(best, Math.sqrt(x * x + y * y + z * z));
                }
            }
        }
        return best;
    }

    private static boolean isFire(BlockState state) {
        if (state.isAir() || state.hasProperty(BlockStateProperties.LIT) && !state.getValue(BlockStateProperties.LIT)) {
            return false;
        }
        return state.getBlock() instanceof AbstractFurnaceBlock && state.hasProperty(BlockStateProperties.LIT)
                || state.is(BlockTags.CAMPFIRES) || state.is(BlockTags.FIRE) || state.is(Blocks.LAVA) || state.is(Blocks.MAGMA_BLOCK)
                || state.is(HEAT_SOURCES);
    }
}
