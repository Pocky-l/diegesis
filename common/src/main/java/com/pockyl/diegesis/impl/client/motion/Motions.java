package com.pockyl.diegesis.impl.client.motion;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.client.SceneBuffers;
import com.pockyl.diegesis.api.client.motion.HandMotion;
import com.pockyl.diegesis.api.client.motion.WorldHooks;
import com.pockyl.diegesis.impl.client.body.BodyAnimator;
import com.pockyl.diegesis.impl.client.body.OtherAnimations;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.hands.Hands;
import com.pockyl.diegesis.impl.client.render.ShaderShadows;

/** The {@link HandMotion}s going on, and what starts them. Game thread only. */
public final class Motions {
    private static final Motions INSTANCE = new Motions();
    /** How long what a hand held takes to come up into view again, seconds: gently, the game's own way is a jerk. */
    private static final float COMES_UP = 0.45F;
    /** A held sound waits this many ticks for a motion at its place. */
    private static final int SOUND_WAITS = 2;
    /** How near (blocks) a sound and a motion's target are at the same place: a block's middle and a point of its face. */
    private static final double SAME_PLACE = 1.2;
    /** An item a block throws out: how far (blocks) from the target it may first be seen, how long (seconds) and how high it flies. */
    private static final double DROPS_WITHIN = 1.6;
    private static final float DROP_FLIES = 0.4F;
    private static final double DROP_ARC = 0.18;
    /** How long (nanoseconds) a use is the cause of what its block does. */
    private static final long USED_LATELY = 1_000_000_000L;
    /** Another player's change of a block: how wide (blocks) of it they may look, from how far, into how old a swing (ticks), and
     * how long a change waits for that. */
    private static final double AIMS_BY = 0.3;
    private static final double REACHES = 6.0;
    private static final int SWUNG = 4;
    private static final int CLAIM_WAITS = 3;

    /** In the order they began: of one hand's, the last has the hand. */
    private final List<PlayingMotion> playing = new ArrayList<>();
    private final List<Use> uses = new ArrayList<>();
    private final List<Change> changes = new ArrayList<>();
    private final List<Event> events = new ArrayList<>();
    /** The sounds that may come before the motion they wait for, and when they wait at all. */
    private final Map<SoundEvent, BooleanSupplier> soundsHeld = new HashMap<>();
    private final List<HeldSound> sounds = new ArrayList<>();
    private final float[] camera = new float[5];
    /** The items that wait for a hand, or come out of their block now. */
    private final Map<Entity, Drop> drops = new HashMap<>();
    private ClientLevel level;
    private long lastFrame;
    private double fov = 70.0;
    private MotionView view;
    /** Every body that does a motion or comes back from one. */
    private final Map<AbstractClientPlayer, MotionBody> bodies = new HashMap<>();
    /** What was read of such a player for drawing: the model is posed from that alone, later in the frame. */
    private final Map<Object, MotionBody> drawn = new WeakHashMap<>();
    /** When each of the own hands (main, off) came back from its last motion, nanoseconds; 0 long ago. */
    private final long[] back = new long[2];
    private boolean replaying;

    /** Frames drawn so far, and the one each of the own hands (main, off) was last drawn in by the game's own hand pass. */
    private int frameNo;
    private final int[] handPass = {-10, -10};
    private BlockPos lastUse;
    private InteractionHand lastHand;
    private long lastUseTime;

    private record Use(Predicate<BlockState> which, WorldHooks.BlockUse listener) {
    }

    private record Change(BiPredicate<BlockState, BlockState> which, WorldHooks.BlockChange listener) {
    }

    private record Event(Predicate<BlockState> which, WorldHooks.BlockEvent listener) {
    }

    /** A change nobody has been found for yet: the swing of the arm that made it comes a moment later. */
    private static final class Unclaimed {
        final ClientLevel level;
        final BlockPos pos;
        final BiConsumer<AbstractClientPlayer, InteractionHand> listener;
        int ticks;

        Unclaimed(ClientLevel level, BlockPos pos, BiConsumer<AbstractClientPlayer, InteractionHand> listener) {
            this.level = level;
            this.pos = pos;
            this.listener = listener;
        }
    }

    private final List<Unclaimed> unclaimed = new ArrayList<>();
    /** What starts now starts too late for the world to wait for it: the change has been seen. */
    private boolean late;

    /** A sound the game was to play, and the motion it waits for. */
    private static final class HeldSound {
        final ClientLevel level;
        final Vec3 at;
        final SoundEvent event;
        final Runnable play;
        PlayingMotion motion;
        boolean block;
        int ticks;

        HeldSound(ClientLevel level, Vec3 at, SoundEvent event, Runnable play) {
            this.level = level;
            this.at = at;
            this.event = event;
            this.play = play;
        }

        boolean due(List<PlayingMotion> playing) {
            return !playing.contains(motion) || motion.has(motion.motion().sounds().until());
        }
    }

    /** An item thrown out by a motion's block. */
    private static final class Drop {
        final PlayingMotion motion;
        /** When it came out, nanoseconds; 0 while it waits. */
        long out;

        Drop(PlayingMotion motion) {
            this.motion = motion;
        }
    }

    private Motions() {
    }

    public static Motions get() {
        return INSTANCE;
    }

    // ------------------------------------------------------------------------------------------------ what starts them

    public void addUse(Block block, WorldHooks.BlockUse listener) {
        addUse(state -> state.is(block), listener);
    }

    public void addUse(Predicate<BlockState> which, WorldHooks.BlockUse listener) {
        uses.add(new Use(which, listener));
    }

    public void addChange(Block block, WorldHooks.BlockChange listener) {
        addChange((before, now) -> before.is(block) && now.is(block), listener);
    }

    public void addChange(BiPredicate<BlockState, BlockState> which, WorldHooks.BlockChange listener) {
        changes.add(new Change(which, listener));
    }

    public void addPlayerChange(BiPredicate<BlockState, BlockState> which, WorldHooks.PlayerChange listener) {
        addChange(which, (level, pos, before, now) -> {
            BlockPos at = pos.immutable();
            byPlayer(level, at, (player, hand) -> listener.changed(player, hand, at, before, now));
        });
    }

    public void addEvent(Predicate<BlockState> which, WorldHooks.BlockEvent listener) {
        events.add(new Event(which, listener));
    }

    /** Tells {@code listener} whose doing it is what happens at {@code pos} now, at once or a moment later; nobody's, never. */
    public void byPlayer(ClientLevel level, BlockPos pos, BiConsumer<AbstractClientPlayer, InteractionHand> listener) {
        Unclaimed change = new Unclaimed(level, pos.immutable(), listener);
        if (!claim(change)) {
            unclaimed.add(change);
        }
    }

    private boolean claim(Unclaimed change) {
        LocalPlayer self = Minecraft.getInstance().player;
        InteractionHand own = usedLately(change.pos);
        if (own != null && self != null) {
            change.listener.accept(self, own);
            return true;
        }
        AABB box = new AABB(change.pos).inflate(AIMS_BY);
        for (AbstractClientPlayer player : change.level.players()) {
            LivingEntity.SwingDescription swing = player.getCurrentSwing();
            if (player == self || player.isSpectator() || swing == null || player.getSwingAnimation(1.0F) * swing.durationTicks() > SWUNG) {
                continue;
            }
            Vec3 eyes = player.getEyePosition();
            if (box.contains(eyes) || box.clip(eyes, eyes.add(player.getLookAngle().scale(REACHES))).isPresent()) {
                change.listener.accept(player, swing.hand());
                return true;
            }
        }
        return false;
    }

    public void addSounds(BooleanSupplier when, SoundEvent... events) {
        for (SoundEvent event : events) {
            soundsHeld.merge(event, when, (one, other) -> () -> one.getAsBoolean() || other.getAsBoolean());
        }
    }

    /** The local player is about to use a block, by the game's own use. */
    public void using(InteractionHand hand, BlockPos pos) {
        lastUse = pos.immutable();
        lastHand = hand;
        lastUseTime = Util.getNanos();
    }

    /** The hand that uses the block at {@code pos}, or did a moment ago; null when none did. */
    public InteractionHand usedLately(BlockPos pos) {
        return pos.equals(lastUse) && Util.getNanos() - lastUseTime < USED_LATELY ? lastHand : null;
    }

    /** The use of a block is over, on this client; {@code claimed}: another mod took it before the game's own. */
    public void onUse(LocalPlayer player, InteractionHand hand, BlockHitResult hit, InteractionResult result, boolean claimed) {
        if (uses.isEmpty() && changes.isEmpty() || result == null || !result.consumesAction() || player.isSpectator()) {
            return;
        }
        using(hand, hit.getBlockPos());
        if (claimed) {
            return;
        }
        BlockState state = player.level().getBlockState(hit.getBlockPos());
        for (Use use : uses) {
            if (use.which().test(state)) {
                use.listener().used(player, hand, hit, state);
            }
        }
    }

    /**
     * What another mod does to the level from a thread of its own is done again on the game's, in the order it came: nothing here is
     * made for two threads. True when {@code again} will run there.
     */
    public static boolean handedOver(Runnable again) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isSameThread()) {
            return false;
        }
        minecraft.execute(again);
        return true;
    }

    /** A block of the level changed; its chunk is not drawn again yet. */
    public void onChange(ClientLevel level, BlockPos pos, BlockState before, BlockState now) {
        if (before == now || changes.isEmpty()) {
            return;
        }
        BlockPos at = pos.immutable();
        if (handedOver(() -> onChange(level, at, before, now))) {
            return;
        }
        for (Change change : changes) {
            if (change.which().test(before, now)) {
                change.listener().changed(level, pos, before, now);
            }
        }
    }

    /** Takes a sound the game is about to play; true when it is played later. */
    public boolean onSound(ClientLevel level, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume,
            float pitch, long seed) {
        if (replaying) {
            return false;
        }
        BooleanSupplier when = soundsHeld.get(sound.value());
        boolean waits = when != null && when.getAsBoolean();
        if (!waits && playing.isEmpty()) {
            return false;
        }
        HeldSound held = new HeldSound(level, new Vec3(x, y, z), sound.value(),
                () -> level.playSeededSound(Minecraft.getInstance().player, x, y, z, sound, source, volume, pitch, seed));
        held.block = source == SoundSource.BLOCKS;
        claim(held);
        if (held.motion == null && !waits) {
            return false;
        }
        sounds.add(held);
        return true;
    }

    /** Takes what a block is to be heard and seen to do; true when it does so later. */
    public boolean onLevelEvent(ClientLevel level, BlockPos pos, Runnable play) {
        if (replaying || playing.isEmpty() || level == null) {
            return false;
        }
        Vec3 at = Vec3.atCenterOf(pos);
        for (PlayingMotion each : playing) {
            if (each.holdsEvents() && each.motion().target().distanceToSqr(at) <= SAME_PLACE * SAME_PLACE) {
                HeldSound held = new HeldSound(level, at, null, play);
                held.motion = each;
                sounds.add(held);
                return true;
            }
        }
        return false;
    }

    /** Takes what the block at {@code pos} itself is to do (a bell's swing, a note); true when it does so later. */
    public boolean onBlockEvent(ClientLevel level, BlockPos pos, Block block, int type, int data) {
        if (replaying || level == null) {
            return false;
        }
        if (!events.isEmpty()) {
            BlockState state = level.getBlockState(pos);
            for (Event each : events) {
                if (state.is(block) && each.which().test(state)) {
                    each.listener().happened(level, pos, state, type, data);
                }
            }
        }
        for (PlayingMotion each : playing) {
            if (each.holdsBlockEvent(pos)) {
                HeldSound held = new HeldSound(level, Vec3.atCenterOf(pos), null, () -> level.blockEvent(pos, block, type, data));
                held.motion = each;
                sounds.add(held);
                return true;
            }
        }
        return false;
    }

    /** Whether {@code entity} is not seen: an item a block threw out, whose hand is on its way; a body on its way to bed. */
    public boolean hides(Entity entity) {
        if (Beds.get().hides(entity)) {
            return true;
        }
        if (playing.isEmpty() || !(entity instanceof ItemEntity)) {
            return false;
        }
        Drop drop = drops.get(entity);
        if (drop == null) {
            for (PlayingMotion each : playing) {
                if (each.holdsDrop(entity.tickCount)
                        && each.motion().target().distanceToSqr(entity.position()) <= DROPS_WITHIN * DROPS_WITHIN) {
                    drop = new Drop(each);
                    drops.put(entity, drop);
                    break;
                }
            }
        }
        return drop != null && drop.out == 0L;
    }

    /** How far from where it is an item that comes out of its block is drawn; null when it is not. */
    private Vec3 dropOffset(Entity entity) {
        Drop drop = drops.get(entity);
        if (drop == null || drop.out == 0L) {
            return null;
        }
        float on = Math.min((lastFrame - drop.out) / 1.0e9F / DROP_FLIES, 1.0F);
        Vec3 from = drop.motion.motion().target().subtract(entity.getPosition(partialTick()));
        double left = (1.0 - on) * (1.0 - on);
        return from.scale(left).add(0.0, Math.sin(on * Math.PI) * DROP_ARC, 0.0);
    }

    private void stepDrops(long now) {
        if (!drops.isEmpty()) {
            drops.entrySet().removeIf(each -> {
                Drop drop = each.getValue();
                if (drop.out == 0L && (!playing.contains(drop.motion) || drop.motion.has(drop.motion.motion().drops()))) {
                    drop.out = now;
                }
                return each.getKey().isRemoved() || drop.out != 0L && now - drop.out > DROP_FLIES * 1.0e9F;
            });
        }
    }

    private void claim(HeldSound held) {
        for (PlayingMotion each : playing) {
            // A sound a clip waits for by name may be at the player too: shears at a beehive are.
            if (each.holds(held.event, held.block) && (each.motion().target().distanceToSqr(held.at) <= SAME_PLACE * SAME_PLACE
                    || each.names(held.event) && each.player().position().distanceToSqr(held.at) <= SAME_PLACE * SAME_PLACE)) {
                each.soundTaken = true;
                held.motion = each;
                return;
            }
        }
    }

    private void playSounds(boolean tick) {
        for (Iterator<HeldSound> it = sounds.iterator(); it.hasNext(); ) {
            HeldSound held = it.next();
            if (held.motion == null) {
                claim(held);
            }
            if (held.motion != null ? !held.due(playing) : !tick || ++held.ticks <= SOUND_WAITS) {
                continue;
            }
            it.remove();
            replaying = true;
            try {
                held.play.run();
            } finally {
                replaying = false;
            }
        }
    }

    public boolean play(HandMotion motion) {
        MotionClip clip = MotionLibrary.clip(motion.clip());
        AbstractClientPlayer player = motion.player();
        if (clip == null) {
            DiegesisMod.LOGGER.warn("No motion {}", motion.clip());
            return false;
        }
        if (!free(player) || player == Minecraft.getInstance().player && busyElsewhere()) {
            return false;
        }
        boolean seen = PlayingMotion.firstPerson(player) ? willShowHand(motion) : motion.body();
        PlayingMotion next = new PlayingMotion(motion, clip, seen && !late);
        for (PlayingMotion each : playing) {
            if (each.player() == player && each.arm() == next.arm() && each.hasHand()) {
                boolean home = each.isHome();
                each.takenOver();
                if (!home) {
                    next.startFrom(each.fist());
                }
            }
        }
        playing.add(next);
        return true;
    }

    /** Whether {@code player} does a motion at {@code target} now. */
    public boolean isPlaying(Entity player, Vec3 target) {
        for (PlayingMotion each : playing) {
            if (each.player() == player && each.motion().target().distanceToSqr(target) < 1.0e-4) {
                return true;
            }
        }
        return false;
    }

    /** Whether the player does something with their hands that a motion must not be in the way of: attacks, mines, draws a bow, eats. */
    private static boolean busyElsewhere() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player.isUsingItem() || minecraft.gui.screen() == null && minecraft.options.keyAttack.isDown();
    }

    /**
     * Whether the game draws the player's own {@code hand} now. It does not with the HUD hidden, and when another mod draws the first
     * person in its own way (Epic Fight, a body seen from within): there a motion shows no arm, and nothing waits for one.
     */
    public boolean isHandDrawn(InteractionHand hand) {
        return frameNo - handPass[hand.ordinal()] <= 2;
    }

    int frameNo() {
        return frameNo;
    }

    /** Whether the player sees this motion of theirs with their own eyes as an arm of the game's hand pass. */
    private boolean seesArm(PlayingMotion motion) {
        // Not while another mod draws the hands and the motion gives way (Punchy!): the thing would hang in the air without its
        // arm, and the view would lean for a hand that is not there. That mod's hand shows the use; the motion gives way whole.
        return showsOwnHand(motion) && isHandDrawn(motion.motion().hand());
    }

    /** Whether nothing else has the player's body or view: a station, tracked hands. */
    private static boolean free(AbstractClientPlayer player) {
        if (player.isRemoved() || player.isSpectator() || player.isDeadOrDying() || BodyAnimator.get().of(player) != null) {
            return false;
        }
        return player != Minecraft.getInstance().player || !FocusController.get().isActive() && !Hands.isVr();
    }

    // ------------------------------------------------------------------------------------------------ every frame

    /** Steps every motion once, before anything of the frame is drawn. */
    public void frame() {
        long now = Util.getNanos();
        float dt = Math.min((now - lastFrame) / 1.0e9F, 0.1F);
        lastFrame = now;
        Minecraft minecraft = Minecraft.getInstance();
        frameNo++;
        if (minecraft.level != level) {
            level = minecraft.level;
            playing.forEach(PlayingMotion::stop);
            playing.clear();
            bodies.clear();
            drawn.clear();
            sounds.clear();
            drops.clear();
            unclaimed.clear();
        }
        if (!minecraft.isPaused()) {
            for (Iterator<PlayingMotion> it = playing.iterator(); it.hasNext(); ) {
                PlayingMotion each = it.next();
                boolean had = each.hasHand();
                if (had && each.player() == minecraft.player && busyElsewhere()) {
                    // The hand is wanted at once; what it was bringing gets there by itself.
                    each.takenOver();
                }
                boolean over = !free(each.player()) || each.step(dt);
                if (had && (over || !each.hasHand()) && each.player() == minecraft.player && showsOwnHand(each) && !each.endsBare()) {
                    back[each.motion().hand().ordinal()] = now;
                }
                if (over) {
                    each.stop();
                    it.remove();
                }
            }
        }
        for (PlayingMotion each : List.copyOf(playing)) {
            if (each.stayedUntilNow() && each.motion().after() != null) {
                each.motion().after().run();
            }
        }
        OwnHands.frame(minecraft.isPaused() ? 0.0F : dt);
        Beds.get().frame(minecraft.isPaused() ? 0.0F : dt);
        playSounds(false);
        stepDrops(now);
        if (!minecraft.isPaused()) {
            for (PlayingMotion each : playing) {
                if (each.hasHand() && each.motion().body()) {
                    bodies.computeIfAbsent(each.player(), player -> new MotionBody(player, each));
                }
            }
            bodies.values().removeIf(body -> !free(body.player()) || body.step(forBody(body.player()), dt));
        }
    }

    /** End of every client tick. */
    public void tick() {
        playSounds(true);
        if (!unclaimed.isEmpty()) {
            late = true;
            unclaimed.removeIf(change -> change.level != Minecraft.getInstance().level || claim(change) || ++change.ticks >= CLAIM_WAITS);
            late = false;
        }
    }

    /** The field of view the world is drawn with in this frame. */
    public void setFov(double degrees) {
        fov = degrees;
    }

    /** What the camera is moved by: pitch, yaw, roll (degrees), forward and up (blocks); null when nothing moves it. */
    public float[] camera(float yaw, float pitch, Vec3 eye) {
        Arrays.fill(camera, 0.0F);
        boolean any = false;
        for (PlayingMotion each : playing) {
            if (PlayingMotion.firstPerson(each.player()) && seesArm(each)) {
                each.addCamera(camera, yaw, pitch, eye);
                any = true;
            }
        }
        return any ? camera : null;
    }

    /** How far (degrees) the picture leans over. */
    public float roll() {
        return playing.isEmpty() ? 0.0F : camera[2];
    }

    static float partialTick() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
    }

    /** Draws the things on their way into {@code buffers}. {@code pose}: the level's. */
    public void render(SceneBuffers buffers, PoseStack pose, Camera from) {
        if (playing.isEmpty() || ShaderShadows.isDrawing()) {
            return;
        }
        view = new MotionView(from, fov);
        float partialTick = partialTick();
        for (PlayingMotion each : playing) {
            boolean own = PlayingMotion.firstPerson(each.player());
            if (own && !seesArm(each)) {
                // With a body seen from within, the thing is in that body's hand; else there is no hand at all.
                MotionBody body = bodies.get(each.player());
                if (body == null || !body.isPosed() || !each.motion().ownHand()) {
                    continue;
                }
                own = false;
            }
            if (own) {
                each.moveFist(view);
            }
            each.drawThing(pose, buffers, view, own, bodies.get(each.player()), partialTick);
        }
    }

    // ------------------------------------------------------------------------------------------------ arms and bodies

    private PlayingMotion withHand(Entity player, HumanoidArm arm) {
        for (int i = playing.size() - 1; i >= 0; i--) {
            PlayingMotion each = playing.get(i);
            if (each.player() == player && each.hasHand() && (arm == null || each.arm() == arm)) {
                return each;
            }
        }
        return null;
    }

    /** The motion the body of {@code player} does: none while another mod has the model and the motion gives way. */
    private PlayingMotion forBody(AbstractClientPlayer player) {
        PlayingMotion motion = withHand(player, null);
        return motion == null || !motion.motion().body()
                || motion.motion().givesWay() && OtherAnimations.takesFromMotion(player) ? null : motion;
    }

    /** The motion the own {@code hand} is seen to do. */
    private PlayingMotion forHand(AbstractClientPlayer player, InteractionHand hand) {
        PlayingMotion motion = playing.isEmpty() ? null : withHand(player, arm(player, hand));
        return motion == null || !showsOwnHand(motion) ? null : motion;
    }

    /**
     * Whether a motion shows the own arm: not when another mod draws that hand (Punchy!) and the motion gives way, or the other
     * mod keeps the hand though the motion takes it. Then nothing waits for ours.
     */
    private static boolean showsOwnHand(PlayingMotion motion) {
        return motion.motion().ownHand()
                && (motion.motion().givesWay() ? !motion.leavesHand() : OwnHands.mayDraw(motion.motion().hand()));
    }

    /** The same for a motion about to begin: a hand it takes from another mod is not the game's yet. */
    private boolean willShowHand(HandMotion motion) {
        if (!motion.ownHand()) {
            return false;
        }
        return OwnHands.drawnElsewhere(motion.hand())
                ? !motion.givesWay() && OwnHands.canTake(motion.hand()) && !Minecraft.getInstance().gui.hud.isHidden()
                : isHandDrawn(motion.hand());
    }

    /** Whether a motion that does not give way has the player's own {@code hand}, which it takes from a mod that draws the hands. */
    public boolean takesHand(InteractionHand hand) {
        LocalPlayer player = Minecraft.getInstance().player;
        PlayingMotion motion = playing.isEmpty() || player == null ? null : withHand(player, arm(player, hand));
        return motion != null && motion.motion().ownHand() && !motion.motion().givesWay();
    }

    private static HumanoidArm arm(AbstractClientPlayer player, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
    }

    /** Draws the player's own hand in a motion instead of the game; false when that hand does none. */
    public boolean drawOwnHand(AbstractClientPlayer player, InteractionHand hand, ItemStack stack, PoseStack pose,
            SubmitNodeCollector collector, int light) {
        handPass[hand.ordinal()] = frameNo;
        PlayingMotion motion = forHand(player, hand);
        if (motion == null) {
            return false;
        }
        motion.seen(stack);
        if (motion.stowed() < 1.0F) {
            return false;
        }
        if (Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof AvatarRenderer<?> renderer) {
            motion.drawArm(pose, collector, light, renderer);
        }
        return true;
    }

    /** Whether what the player's own {@code hand} holds is kept out of view: not a bare hand, which the arm comes back to. */
    public boolean lowers(LocalPlayer player, InteractionHand hand) {
        PlayingMotion motion = player == null ? null : forHand(player, hand);
        return motion != null && !motion.endsBare();
    }

    /**
     * How far down what the own {@code hand} holds is drawn, 0 to 1, when the game has it {@code equipped} down: out of the picture
     * as a motion begins and up again after it.
     */
    public float stowed(AbstractClientPlayer player, InteractionHand hand, float equipped) {
        PlayingMotion motion = forHand(player, hand);
        if (motion != null) {
            return motion.stowed();
        }
        float since = (Util.getNanos() - back[hand.ordinal()]) / 1.0e9F;
        return back[hand.ordinal()] == 0L || since >= COMES_UP ? equipped
                : Math.max(equipped, 1.0F - com.pockyl.diegesis.impl.body.BodyMath.smoothstep(0.0F, COMES_UP, since));
    }

    private MotionBody body(Entity entity) {
        return bodies.isEmpty() || !(entity instanceof AbstractClientPlayer player) ? null : bodies.get(player);
    }

    /**
     * After the game read {@code entity} into {@code state}: it is drawn where a motion has it, its arm does not swing too (that
     * would jerk it), its hand is empty while the motion moves what it holds, and it leads to the body its model is posed by.
     */
    public void extracted(Entity entity, EntityRenderState state) {
        if (state == null) {
            return;
        }
        Beds.get().extracted(entity, state);
        if (state instanceof ArmedEntityRenderState armed && moves(entity)) {
            armed.swingAnimation = 0.0F;
        }
        if (bodies.isEmpty() && drops.isEmpty()) {
            return;
        }
        Vec3 offset = BodyAnimator.get().offset(entity) == null ? offset(entity) : null;
        if (offset != null) {
            state.x += offset.x;
            state.y += offset.y;
            state.z += offset.z;
        }
        MotionBody body = body(entity);
        if (body == null) {
            return;
        }
        drawn.put(state, body);
        if (state instanceof ArmedEntityRenderState armed) {
            if (held(body, body.arm()) < 0.02F) {
                if (body.arm() == HumanoidArm.RIGHT) {
                    armed.rightHandItemState.clear();
                    armed.rightHandItemStack = ItemStack.EMPTY;
                } else {
                    armed.leftHandItemState.clear();
                    armed.leftHandItemStack = ItemStack.EMPTY;
                }
            }
        }
    }

    /** How far the model of {@code entity}, or an item, is drawn from where it stands; null when it is not. */
    private Vec3 offset(Entity entity) {
        if (!drops.isEmpty() && entity instanceof ItemEntity) {
            return dropOffset(entity);
        }
        MotionBody body = body(entity);
        return body == null || !body.isPosed() || PlayingMotion.firstPerson(body.player()) ? null : body.step(partialTick());
    }

    /** How much of what a hand of the player of {@code state} holds is seen in it, 0 to 1. */
    public float held(Object state, HumanoidArm arm) {
        MotionBody body = drawn.isEmpty() ? null : drawn.get(state);
        return body == null ? 1.0F : held(body, arm);
    }

    private static float held(MotionBody body, HumanoidArm arm) {
        return !body.isPosed() || body.arm() != arm ? 1.0F : body.held();
    }

    /** Whether the own hands show no swing of the game's: what it is for is the motion one of them does. */
    public boolean stillsSwing(AbstractClientPlayer player) {
        if (Beds.get().stills(player)) {
            return true;
        }
        for (PlayingMotion each : playing) {
            if (each.player() == player && each.hasHand() && showsOwnHand(each)) {
                return true;
            }
        }
        return false;
    }

    /** Whether a hand of {@code entity} does a motion now: the game's swing of its arm would jerk it. */
    private boolean moves(Entity entity) {
        return Beds.get().stills(entity) || !playing.isEmpty() && entity instanceof AbstractClientPlayer player && forBody(player) != null;
    }

    /** After the game posed {@code model} from {@code state}: lays over it what the motions of its player have it do. */
    public void pose(HumanoidModel<?> model, Object state) {
        MotionBody body = drawn.isEmpty() ? null : drawn.get(state);
        if (body != null) {
            body.apply(model, partialTick());
        }
        Beds.get().pose(model, state);
    }
}
