package com.pockyl.diegesis.impl.client.motion;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.joml.Vector3f;

import com.pockyl.diegesis.api.scene.player.PlayerKey;

/**
 * How a motion moves: its length, its named moments and its tracks, numbers over time. A file is
 * {@code {"seconds": 0.7, "marks": {"touch": 0.3}, "tracks": {"hand.reach": [[0, 0], [0.3, 1, "in"], [0.7, 0]]}}}: each key is a
 * time, a value and how the value gets there from the key before: one of {@link PlayerKey#EASES}, or {@code flow} (the default),
 * one smooth curve through the keys that never passes over them.
 */
public final class MotionClip {
    /** Every track there is, and what it is worth where a clip says nothing. */
    private static final Map<String, Float> TRACKS = Map.ofEntries(
            // The own arm: 0 where the held item is, 1 at the target; its height in the picture (0 under its edge).
            Map.entry("hand.reach", 0.0F), Map.entry("hand.raise", 1.0F),
            // How far what it held is put away before the arm comes (1 at once); how far it holds on to the thing.
            Map.entry("hand.stow", 1.0F), Map.entry("hand.hold", 0.0F),
            // Blocks off that: to the working side, up, forward; the arm's turn about itself, degrees.
            Map.entry("hand.x", 0.0F), Map.entry("hand.y", 0.0F), Map.entry("hand.z", 0.0F), Map.entry("hand.roll", 0.0F),
            // How far out to the working side of the shoulder the arm comes from, blocks: the elbow.
            Map.entry("hand.elbow", 0.0F),
            // How far what the hand is on has moved, 0 to 1.
            Map.entry("target.move", 0.0F),
            // The thing: seen or not, 0 in the hand and 1 at the target, pixels out of the target's face, degrees, size.
            Map.entry("thing.shown", 1.0F), Map.entry("thing.reach", 0.0F), Map.entry("thing.out", 0.0F),
            Map.entry("thing.pitch", 0.0F), Map.entry("thing.yaw", 0.0F), Map.entry("thing.roll", 0.0F), Map.entry("thing.size", 1.0F),
            // The thing's place in the hand, blocks: to the working side, up, forward.
            Map.entry("grip.x", 0.0F), Map.entry("grip.y", 0.0F), Map.entry("grip.z", 0.0F),
            // The camera: degrees (down, to the working side, over to the working side), blocks, the share of the turn to the target.
            Map.entry("camera.pitch", 0.0F), Map.entry("camera.yaw", 0.0F), Map.entry("camera.roll", 0.0F),
            Map.entry("camera.forward", 0.0F), Map.entry("camera.up", 0.0F), Map.entry("camera.look", 0.0F),
            // The body others see: the arm's way to the target, the lean and turn to it, degrees more of each.
            Map.entry("body.reach", 0.0F), Map.entry("body.weight", 0.0F), Map.entry("body.lean", 0.0F), Map.entry("body.twist", 0.0F),
            // A step up to a target out of the arm's reach, 0 to 1.
            Map.entry("body.step", 0.0F),
            // What the body's hand aims at, pixels up from the target: an arm without an elbow is not to point straight ahead.
            Map.entry("body.aim", 0.0F),
            // The other arm back, degrees.
            Map.entry("body.other", 0.0F),
            // The head over to the working side, degrees; the whole body up, pixels.
            Map.entry("body.head", 0.0F), Map.entry("body.up", 0.0F),
            // How much of what the body's hand holds is seen in it, 0 to 1.
            Map.entry("body.held", 1.0F));
    private static final String FLOW = "flow";

    private final float seconds;
    private final Map<String, Float> marks;
    private final Map<String, Track> tracks;

    private MotionClip(float seconds, Map<String, Float> marks, Map<String, Track> tracks) {
        this.seconds = seconds;
        this.marks = marks;
        this.tracks = tracks;
    }

    static MotionClip parse(JsonObject json) {
        for (String key : json.keySet()) {
            if (!Set.of("seconds", "marks", "tracks").contains(key)) {
                throw new JsonParseException("no field \"" + key + "\"");
            }
        }
        float seconds = json.get("seconds").getAsFloat();
        Map<String, Float> marks = new HashMap<>();
        if (json.has("marks")) {
            json.getAsJsonObject("marks").entrySet().forEach(mark -> marks.put(mark.getKey(), mark.getValue().getAsFloat()));
        }
        Map<String, Track> tracks = new HashMap<>();
        json.getAsJsonObject("tracks").entrySet().forEach(entry -> {
            if (!TRACKS.containsKey(entry.getKey())) {
                throw new JsonParseException("no track \"" + entry.getKey() + "\"; there are " + TRACKS.keySet().stream().sorted().toList());
            }
            tracks.put(entry.getKey(), Track.parse(entry.getKey(), entry.getValue().getAsJsonArray()));
        });
        return new MotionClip(seconds, Map.copyOf(marks), Map.copyOf(tracks));
    }

    float seconds() {
        return seconds;
    }

    /** When a mark comes; the clip's end for one it does not name. */
    float mark(String name) {
        return marks.getOrDefault(name, seconds);
    }

    float at(String track, float time) {
        Track keys = tracks.get(track);
        return keys == null ? TRACKS.get(track) : keys.at(time);
    }

    private record Track(float[] times, float[] values, float[] slopes, PlayerKey[] eases) {
        static Track parse(String name, JsonArray keys) {
            int count = keys.size();
            if (count == 0) {
                throw new JsonParseException("track \"" + name + "\" has no keys");
            }
            float[] times = new float[count];
            float[] values = new float[count];
            PlayerKey[] eases = new PlayerKey[count];
            List<JsonElement> list = new ArrayList<>(keys.asList());
            for (int i = 0; i < count; i++) {
                JsonArray key = list.get(i).getAsJsonArray();
                times[i] = key.get(0).getAsFloat();
                values[i] = key.get(1).getAsFloat();
                String ease = key.size() > 2 ? key.get(2).getAsString() : FLOW;
                if (!ease.equals(FLOW)) {
                    if (!PlayerKey.EASES.contains(ease)) {
                        throw new JsonParseException("track \"" + name + "\": no ease \"" + ease + "\"; there are " + PlayerKey.EASES + " and flow");
                    }
                    eases[i] = new PlayerKey(0.0F, Optional.empty(), new Vector3f(), ease);
                }
                if (i > 0 && times[i] <= times[i - 1]) {
                    throw new JsonParseException("track \"" + name + "\": its keys are not in the order of time");
                }
            }
            return new Track(times, values, slopes(times, values), eases);
        }

        /** The curve's slope at each key: none where it turns round, so it never passes over a key. */
        private static float[] slopes(float[] times, float[] values) {
            float[] slopes = new float[times.length];
            for (int i = 1; i < times.length - 1; i++) {
                float before = (values[i] - values[i - 1]) / (times[i] - times[i - 1]);
                float after = (values[i + 1] - values[i]) / (times[i + 1] - times[i]);
                slopes[i] = before * after <= 0.0F ? 0.0F : 2.0F * before * after / (before + after);
            }
            return slopes;
        }

        float at(float time) {
            int last = times.length - 1;
            if (time <= times[0]) {
                return values[0];
            }
            if (time >= times[last]) {
                return values[last];
            }
            int i = 1;
            while (times[i] < time) {
                i++;
            }
            float span = times[i] - times[i - 1];
            float t = (time - times[i - 1]) / span;
            if (eases[i] != null) {
                return values[i - 1] + (values[i] - values[i - 1]) * eases[i].eased(t);
            }
            float t2 = t * t;
            float t3 = t2 * t;
            return (2.0F * t3 - 3.0F * t2 + 1.0F) * values[i - 1] + (t3 - 2.0F * t2 + t) * span * slopes[i - 1]
                    + (3.0F * t2 - 2.0F * t3) * values[i] + (t3 - t2) * span * slopes[i];
        }
    }
}
