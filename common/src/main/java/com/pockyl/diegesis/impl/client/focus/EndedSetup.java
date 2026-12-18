package com.pockyl.diegesis.impl.client.focus;

/**
 * The game's camera, which Diegesis places at the end of its setup ({@code CameraMixin}). A camera mod may end the setup early:
 * Leawind's Third Person 2.x (Fabric 1.20.1, NeoForge 1.21.1) places its camera before the setup's last step and cancels the
 * rest, so a hook at the end never ran: the station's camera stayed behind the player, the flight never moved on and the body
 * animation never began. The game renderer calls {@link #diegesis$endSetup()} right after the setup returns.
 */
public interface EndedSetup {
    /** Does what the end of the last setup does, once, if the setup returned before reaching its end. */
    void diegesis$endSetup();
}
