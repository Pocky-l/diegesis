package com.pockyl.diegesis.impl.client.body;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import com.pockyl.diegesis.api.client.ModelWork;
import com.pockyl.diegesis.api.client.puppet.ModelPuppet;
import com.pockyl.diegesis.api.client.puppet.PuppetPose;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.body.BodyMath;
import com.pockyl.diegesis.impl.network.BodyState;

/**
 * A player's model at a station whose own code plays it ({@link ModelPuppet}): this only asks it for a pose every frame, takes
 * the model over from the game softly and gives it back.
 */
final class PuppetBody extends BodyAnimation {
    private static final float TAKES = 0.3F;
    private static final float GIVES_BACK = 0.35F;
    /** Seconds a puppet has to bring the model of a player who left back to them. */
    private static final float PATIENCE = 4.0F;
    /** Further (blocks) than this from its player the model does not walk back. */
    private static final double TOO_FAR = 12.0;

    private final ModelPuppet.Factory factory;
    private final PuppetPose pose = new PuppetPose();
    private ModelPuppet puppet;
    private BodyState state = BodyState.NONE;
    private float taken;
    private float weight;
    private float leavingFor;
    private boolean released;
    private boolean finished;
    private Vec3 offset = Vec3.ZERO;
    private Vec3 ground = Vec3.ZERO;
    private float yaw;

    PuppetBody(AbstractClientPlayer player, ClientStation station, ModelPuppet.Factory factory) {
        super(player, station);
        this.factory = factory;
    }

    @Override
    void carryOn(BodyAnimation from) {
        if (from instanceof PuppetBody other && other.puppet != null && other.station().pos().equals(station().pos())) {
            // Back before it was gone: the same figure goes on.
            puppet = other.puppet;
            other.puppet = null;
            taken = other.taken;
            weight = other.weight;
            offset = other.offset;
            ground = other.ground;
            yaw = other.yaw;
        }
    }

    @Override
    void setState(BodyState next) {
        super.setState(next);
        state = next;
    }

    @Override
    void update(float dt, float partialTick) {
        AbstractClientPlayer player = player();
        boolean upright = player.isAlive() && !player.isSleeping() && !player.isFallFlying() && !player.isSpectator()
                && !player.isPassenger() && player.getPose() == Pose.STANDING;
        boolean stay = !isLeaving() && upright && station().scene() != null && !BodyCompat.yields(player);
        Vec3 real = player.getPosition(partialTick);
        float realYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        if (puppet == null) {
            if (!stay) {
                finished = isLeaving();
                return;
            }
            puppet = factory.create(station().pos(), player);
            released = false;
        }
        pose.gone = false;
        ItemStack carried = stay ? state.carried().getDefaultInstance() : ItemStack.EMPTY;
        puppet.frame(new ModelPuppet.Moment(station(), player, dt, real, realYaw, !stay, carried,
                stay && state.reaching() ? state.target() : null, player.isLocalPlayer()), pose);
        leavingFor = stay ? 0.0F : leavingFor + dt;
        released = !stay && (released || pose.gone || leavingFor > PATIENCE || !upright
                || pose.feet.distanceToSqr(real) > TOO_FAR * TOO_FAR);
        taken = Mth.clamp(taken + dt / (released ? -GIVES_BACK : TAKES), 0.0F, 1.0F);
        weight = BodyMath.smoothstep(0.0F, 1.0F, taken);
        offset = pose.feet.subtract(real).scale(weight);
        ground = offset.subtract(0.0, pose.air * weight, 0.0);
        yaw = Mth.rotLerp(weight, realYaw, pose.yaw);
        if (released && taken <= 0.0F) {
            dropWork();
            finished = isLeaving();
        }
    }

    @Override
    public void apply(PlayerModel<?> model) {
        if (weight <= 0.001F) {
            return;
        }
        part(model.head, pose.head);
        part(model.body, pose.body);
        part(model.rightArm, pose.rightArm);
        part(model.leftArm, pose.leftArm);
        part(model.rightLeg, pose.rightLeg);
        part(model.leftLeg, pose.leftLeg);
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    private void part(ModelPart part, PuppetPose.Part to) {
        float a = weight;
        part.x = Mth.lerp(a, part.x, to.at.x);
        part.y = Mth.lerp(a, part.y, to.at.y);
        part.z = Mth.lerp(a, part.z, to.at.z);
        part.xRot = turn(a, part.xRot, to.turn.x);
        part.yRot = turn(a, part.yRot, to.turn.y);
        part.zRot = turn(a, part.zRot, to.turn.z);
        part.yScale = Mth.lerp(a, part.yScale, to.length);
    }

    private static float turn(float share, float from, float to) {
        if (share >= 1.0F) {
            return to;
        }
        return from + Mth.wrapDegrees((to - from) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD * share;
    }

    /** Tips and squashes the whole model: called where the game scales it, the soles at the origin, y down. */
    void tip(PoseStack poseStack) {
        if (weight <= 0.001F) {
            return;
        }
        float wide = Mth.lerp(weight, 1.0F, pose.wide);
        poseStack.scale(wide, Mth.lerp(weight, 1.0F, pose.tall), wide);
        if (pose.tipForward != 0.0F || pose.tipRight != 0.0F) {
            float at = pose.tipAt / 16.0F;
            poseStack.translate(0.0F, -at, 0.0F);
            poseStack.mulPose(Axis.XP.rotation(pose.tipForward * weight));
            poseStack.mulPose(Axis.ZP.rotation(-pose.tipRight * weight));
            poseStack.translate(0.0F, at, 0.0F);
        }
    }

    /** To the model's back, from where the game has it. */
    void toBack(PoseStack poseStack) {
        PuppetPose.Part body = pose.body;
        float scale = weight / 16.0F;
        poseStack.translate(body.at.x * scale, body.at.y * scale, body.at.z * scale);
        poseStack.mulPose(new Quaternionf().rotationZYX(body.turn.z * weight, body.turn.y * weight, body.turn.x * weight));
    }

    /** How large what it holds is drawn. */
    float heldSize() {
        return pose.heldSize;
    }

    /** What a hand holds. */
    ItemStack held(HumanoidArm arm) {
        return arm == HumanoidArm.RIGHT ? pose.rightHand : pose.leftHand;
    }

    @Override
    void queue(ModelWork next) {
        if (puppet == null || !puppet.work(next)) {
            next.done().accept(null);
        }
    }

    @Override
    boolean cancel(ModelWork piece) {
        return puppet != null && puppet.cancelWork(piece);
    }

    @Override
    void dropWork() {
        if (puppet != null) {
            ModelPuppet gone = puppet;
            puppet = null;
            gone.removed();
        }
    }

    @Override
    boolean isFinished() {
        return finished;
    }

    @Override
    public float weight() {
        return weight;
    }

    @Override
    public Vec3 offset() {
        return offset;
    }

    @Override
    public Vec3 groundOffset() {
        return ground;
    }

    @Override
    public float airborne() {
        return pose.air * weight;
    }

    @Override
    public float yaw() {
        return yaw;
    }

    @Override
    public boolean turns() {
        return weight > 0.0F;
    }

    @Override
    public boolean shows() {
        return weight > 0.001F;
    }

    @Override
    float others() {
        return 1.0F - weight;
    }

    @Override
    public boolean hidesHeld() {
        return weight > 0.5F;
    }

    @Override
    public ItemStack carried() {
        return weight > 0.5F ? pose.rightHand : ItemStack.EMPTY;
    }

    @Override
    public void holdCarried(PoseStack poseStack) {
    }

    @Override
    public HumanoidArm workingSide() {
        return HumanoidArm.RIGHT;
    }

    @Override
    public boolean holdsItems() {
        return weight > 0.5F;
    }

    @Override
    boolean occupied() {
        return true;
    }

    @Override
    public boolean fits() {
        return true;
    }

    @Override
    public float fade() {
        return 1.0F;
    }

    @Override
    public Vec3 headShift() {
        return pose.crown.subtract(pose.feet).subtract(0.0, 1.8, 0.0).scale(weight);
    }
}
