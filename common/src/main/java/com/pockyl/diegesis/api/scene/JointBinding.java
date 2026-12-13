package com.pockyl.diegesis.api.scene;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

import java.util.Optional;

/**
 * A door, lid or drawer a tracked hand (VR) moves by itself: shut on the node, the hand holds it and it follows the hand along
 * its one way of moving, a hinge turning round {@code axis} through {@code pivot} or a slide along {@code axis}, within
 * {@code range}; let go, it stays exactly where it is (half open, a crack, all the way). Its place is the value of a station
 * control, from the control's minimum ({@code range[0]}, shut) to its maximum ({@code range[1]}, open), sent as a control
 * change while it moves, so the station's logic hears it, the players around see it and the state keeps it. Give the control a
 * smooth range ({@code ControlSpec.range}): a stepped one rounds the place to its steps.
 *
 * <p>The library does not move the node: the station's code draws it at the control's value, as it does for a click. Axis,
 * pivot and range are in the node's own space where it stands at the start of the range (its {@code pos}, {@code rotation}
 * and {@code scale}, without the moves its code gives it), in the same sense as a control node's: a hinge turns by that many
 * degrees the way {@code rotation} turns, a slide moves that many pixels. The mouse is not changed: a click on the node is
 * still a click.
 *
 * @param control the station control whose value is where the node stands, declared in the station's schema
 * @param type    how it moves: about a hinge or along a slide
 * @param axis    the hinge's axis or the slide's way, in the node's own space
 * @param range   degrees (hinge) or pixels (slide) at the control's minimum and maximum
 * @param pivot   a point on the hinge's axis, in the node's pixels; the node's origin by default
 * @param latch   let go this near to shut (a share of the range, 0 to 0.5), it shuts the rest of the way, as a catch or a seal
 *                takes it; 0: it stays wherever it is let go
 */
public record JointBinding(String control, Type type, Vector3fc axis, float[] range, Vector3fc pivot, float latch) {
    public static final Codec<JointBinding> CODEC = StrictCodecs.record(instance -> instance.group(
            Codec.STRING.fieldOf("control").forGetter(JointBinding::control),
            Type.CODEC.fieldOf("type").forGetter(JointBinding::type),
            StrictCodecs.optional(StrictCodecs.VEC3, "axis").forGetter(j -> Optional.of(new Vector3f(j.axis))),
            StrictCodecs.optional(StrictCodecs.RANGE, "range").forGetter(j -> Optional.of(j.range)),
            StrictCodecs.optional(StrictCodecs.VEC3, "pivot", new Vector3f()).forGetter(j -> new Vector3f(j.pivot)),
            StrictCodecs.optional(Codec.floatRange(0.0F, 0.5F), "latch", 0.0F).forGetter(JointBinding::latch)
    ).apply(instance, (control, type, axis, range, pivot, latch) -> new JointBinding(control, type,
            axis.orElseGet(() -> new Vector3f(type.defaultAxis)), range.orElseGet(type.defaultRange::clone), pivot, latch)));

    public JointBinding {
        axis = new Vector3f(axis).normalize();
        if (!Float.isFinite(axis.x())) {
            throw new IllegalArgumentException("Joint axis must not be zero");
        }
        range = range.clone();
        pivot = new Vector3f(pivot);
    }

    /** A joint of {@code type} with its default axis and range, no latch. */
    public static JointBinding of(String control, Type type) {
        return new JointBinding(control, type, type.defaultAxis, type.defaultRange, new Vector3f(), 0.0F);
    }

    /** The same joint with another range: degrees or pixels at the control's minimum and maximum. */
    public JointBinding withRange(float shut, float open) {
        return new JointBinding(control, type, axis, new float[] {shut, open}, pivot, latch);
    }

    /** The same joint on another axis (and, for a hinge, through another point). */
    public JointBinding withAxis(Vector3fc value, Vector3fc through) {
        return new JointBinding(control, type, value, range, through, latch);
    }

    /** The same joint shutting by itself when let go within {@code share} of its range from shut. */
    public JointBinding withLatch(float share) {
        return new JointBinding(control, type, axis, range, pivot, share);
    }

    /** The movement for a value between 0 and 1 of the control's range. */
    public float movement(float fraction) {
        return range[0] + (range[1] - range[0]) * fraction;
    }

    /** How a joint moves. */
    public enum Type implements StringRepresentable {
        /** Turns round an axis: a door, a lid, a flap let down. */
        HINGE("hinge", new Vector3f(0.0F, 1.0F, 0.0F), new float[] {0.0F, 90.0F}),
        /** Moves along a straight way: a drawer, a sliding panel. */
        SLIDE("slide", new Vector3f(0.0F, 0.0F, 1.0F), new float[] {0.0F, 8.0F});

        public static final Codec<Type> CODEC = StringRepresentable.fromEnum(Type::values);

        private final String name;
        private final Vector3fc defaultAxis;
        private final float[] defaultRange;

        Type(String name, Vector3fc defaultAxis, float[] defaultRange) {
            this.name = name;
            this.defaultAxis = defaultAxis;
            this.defaultRange = defaultRange;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }
}
