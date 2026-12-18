package com.pockyl.diegesis.impl.client.focus;

/**
 * The game's camera, which Diegesis places at the station at the end of its setup ({@code CameraMixin}). A camera mod may move the
 * camera after that: Leawind's Third Person 2.2.0 (Forge 1.20.1) places its own in Forge's camera angles event, so the station's
 * view stayed behind the player. The loader calls {@link #diegesis$restoreStationView()} last in that event.
 */
public interface StationCamera {
    /**
     * Puts back the station's camera this frame's setup placed, if any.
     *
     * @return false when the setup placed no station camera this frame (nothing worked at, or a mod ended the setup early)
     */
    boolean diegesis$restoreStationView();

    /** The yaw of the station's camera this frame, for the angles event. */
    float diegesis$stationYaw();

    /** The pitch of the station's camera this frame, for the angles event. */
    float diegesis$stationPitch();
}
