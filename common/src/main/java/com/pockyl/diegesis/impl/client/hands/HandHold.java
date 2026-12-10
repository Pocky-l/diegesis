package com.pockyl.diegesis.impl.client.hands;

import com.pockyl.diegesis.impl.client.scene.NodeInstance;

/** What a closed tracked hand has hold of at a station, until it opens. */
interface HandHold {
    NodeInstance node();

    /** Every frame, with the hand as it is drawn. */
    void follow(HandPose pose);

    /**
     * The other hand, at {@code pose}, takes it over as it is now, with no word to the station: it is still held. False when
     * this hold cannot be passed.
     */
    default boolean retake(HandPose pose) {
        return false;
    }

    /** Whether {@code other} is a part of what is held, where the other hand may take hold of it. */
    default boolean covers(NodeInstance other) {
        return other == node();
    }

    /** The hand opened. */
    void release();

    /** Dropped without a word to the station: the station shut, or the hand was lost. */
    void cancel();
}
