package com.pockyl.diegesis.impl.client.hands;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.scene.Box;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.ClientStations;
import com.pockyl.diegesis.impl.client.focus.FocusInput;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import com.pockyl.diegesis.impl.client.scene.PlacedShape;
import com.pockyl.diegesis.impl.client.scene.SceneInstance;
import com.pockyl.diegesis.impl.network.Packets;
import com.pockyl.diegesis.platform.ClientPlatform;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Items as things for tracked hands. At a station, a grip in the air takes one item out of the stack the player holds into
 * the fist; opening the hand lets it fly with the hand's speed, it falls, bounces off blocks and lies where it lands; a grip
 * of either hand near it catches it, in the air or lying. Come to a node of the station that takes items, it is laid in for
 * good, as a grip with the stack there lays one. Until then it is still one of the stack in the inventory, only shown out
 * here: nothing is ever there twice, and what lies about goes back into the stack when the player walks away.
 */
public final class HandProps {
    /** A grip this near a lying or flying item catches it, in blocks. */
    private static final double CATCH_WITHIN = 0.35;
    /** The other hand takes the held thing over when it shuts this near it, in blocks: passed from hand to hand. */
    private static final double TAKE_WITHIN = 0.3;
    /** A thing caught or taken over stays where it was against the fist, but never further from the palm than this, in blocks. */
    private static final float HOLD_OFF = 0.12F;
    /** A placed thing taken back by a grip keeps its place against the palm up to this far from it, blocks. */
    private static final float GRIP_OFF = 0.3F;
    private static final double GRAVITY = 0.04;
    private static final double DRAG = 0.98;
    private static final double BOUNCE = 0.35;
    private static final double SLIDE = 0.7;
    /** Slower than this on the ground it lies still, blocks a tick. */
    private static final double LIES_UNDER = 0.07;
    /** The fastest a thrown thing leaves the hand, blocks a tick. */
    private static final double FASTEST = 1.4;
    /** Further than this from the player what lies about is back in the stack, in blocks. */
    private static final double GONE_BEYOND = 8.0;
    /** How far over a liquid's surface (and under its floor) a thing in the fist is already in it, in station pixels. */
    private static final float DIP_REACH = 2.0F;
    /** For how many ticks after a dip what the station gave for it is looked for in the inventory. */
    private static final int GIVEN_WITHIN = 40;
    /** A fist kept shut at the stack it took from takes more of it: after this many ticks, then one more every few, ever faster. */
    private static final int MORE_AFTER = 10;
    private static final int MORE_EVERY = 4;
    /**
     * Sowing: a fist with things in it that comes down onto a slot of the station lays one there, as seeds are put in a row; this
     * near over the slot's box it is on it, and it must rise this far over it before it lays there again. Station pixels. The
     * fist is where its hand is drawn ({@link HandSolid}): pressed onto a table it rests on the top and slides along it, so a row
     * is laid by sliding the fist over it, one in each slot it comes onto.
     */
    private static final float SOW_ON = 2.0F;
    /**
     * A fist held over a slot lays there after this many ticks, at once when its hand is pressed onto the station (the drawn
     * hand resting on its top, the real one this far under it, blocks): passed over on its way, it lays nothing.
     */
    private static final int SOW_DWELL = 3;
    private static final double SOW_PRESSED = 0.01;
    private static final float SOW_OFF = 4.0F;
    /** How long a thing waits on a station's block for that station to open (its menu to come), ticks. */
    private static final int WAIT_TICKS = 60;
    /** A thing thrown onto the station's block goes into a slot when it comes this near the block (blocks over its top, and round it). */
    private static final double ONTO_BLOCK = 0.12;
    /** How big a count over an item thing is drawn (blocks a font pixel) and how far over it. */
    private static final float COUNT_PIXEL = 0.009F;
    private static final double COUNT_OVER = 0.2;
    /** How big an item out of the hand is drawn, in blocks. */
    private static final float SIZE = 0.4F;
    /**
     * A block is drawn this much bigger: at {@link #SIZE} its cube (0.2 block) has faces in the planes of the hand Vivecraft draws
     * round the palm (0.1 block thick), and their textures fought.
     */
    private static final float BLOCK_GROWN = 1.3F;
    /** A thing pulled to a hand ({@link HandPull}) gets there in this many ticks, rising over the straight way by this share of it. */
    private static final int PULL_TICKS = 9;
    private static final double PULL_ARC = 0.18;
    /** A thing pointed at to be pulled lies this near the hand's line at most, in blocks. */
    private static final double AIM_WITHIN = 0.2;

    /**
     * How an item lies in the fist: its picture's diagonal, from the grip at the lower left to the point at the upper right
     * (a knife's blade, a carrot's tip), along the way the hand points. An item is drawn as in an item frame, turned half
     * round about its vertical, so that diagonal runs from the lower right to the upper left of the drawn model: turned by
     * 45 degrees the other way. (Turned by +45, the blade lay across the fist, to the hand's left, while the stations judged
     * it along the hand: a VR knife cut only from one side of the line, owner in the headset, 2026-12-10.)
     */
    private static final Quaternionf IN_FIST = new Quaternionf().rotateX((float) Math.toRadians(-90.0)).rotateZ((float) Math.toRadians(-45.0));
    private static final List<Prop> PROPS = new ArrayList<>();
    private static final boolean[] WAS_CLOSED = new boolean[InteractionHand.values().length];
    /** What a station's server is about to give into each hand's fist ({@link #expect}); null for nothing. */
    private static final Expected[] EXPECTED = new Expected[InteractionHand.values().length];
    private static ClientLevel level;

    /** A stack on its way from the server into the inventory, to be held by the fist that took it: the inventory before it. */
    private static final class Expected {
        final ItemStack stack;
        final ItemStack[] before;
        int within = GIVEN_WITHIN;

        Expected(ItemStack stack, ItemStack[] before) {
            this.stack = stack;
            this.before = before;
        }
    }

    private HandProps() {
    }

    /** Items out of the stack in the inventory slot {@code slot}: one as taken, more by a fist kept shut at the stack. */
    private static final class Prop {
        ItemStack stack;
        int slot;
        Vec3 position;
        Vec3 before;
        Vec3 velocity = Vec3.ZERO;
        final Quaternionf turn = new Quaternionf();
        /** How it lies in the fist: its turn against the hand's, and its place from the palm in the hand's own frame. */
        final Quaternionf inHand = new Quaternionf(IN_FIST);
        final Vector3f offHand = new Vector3f();
        /** How big it was drawn (half its longest side, blocks) when that place was taken: the place grows and shrinks with it. */
        float offSize;
        /** The size the player gave it on a station's shelf, of the scene's item size: put down, it has that size again. */
        float wanted = 1.0F;
        /** What it would be let go of now near a station's shelf ({@link HandPlace#look}); null for none. */
        HandPlace.Look look;
        /** How far it is into that shelf's look (0 its own, 1 the station's), this tick and the last. */
        float inside;
        float insideBefore;
        final Vector3f spinAxis = new Vector3f(1.0F, 0.0F, 0.0F);
        float spin;
        /** The hand it is in; null when it flies or lies. */
        InteractionHand holder;
        boolean lies;
        /** Whether the fist is still at the stack it took from, and for how many ticks; once away it takes no more. */
        boolean atSource = true;
        int atSourceFor;
        int moreIn = MORE_EVERY;
        /** Whether it is under a liquid of the station now: going under is one use of it on that liquid's node. */
        /** The node that takes items in whose box it is falling now and how low it falls there (world), or null. */
        NodeInstance into;
        double intoFloor;
        /** The node that took none of it when it came down into it. */
        NodeInstance refusedBy;
        boolean dipped;
        /** The slot the fist last laid one into while it is still on it, and whether it has been off every slot since it took. */
        NodeInstance sownAt;
        boolean sowReady;
        /** The slot the fist is over now, for how many ticks: one passed over on the way is not laid into. */
        NodeInstance sowingOver;
        int sowingFor;
        /** Tipped far enough to pour, and poured: it pours again only once righted. */
        boolean tipped;
        /** The node of the station it was taken out of: a fist kept shut there takes more of it (a crafting result again). */
        NodeInstance takenFrom;
        /** Whether it came onto the station's block and no slot there took it. */
        boolean refusedOnBlock;
        /** After such a use: what the inventory held then, and for how many ticks more what it gave is looked for. */
        ItemStack[] dippedWith;
        int givenWithin;
        /** The hand it is pulled to, where from and for how many ticks it has flown; null when it is not pulled. */
        InteractionHand pulledTo;
        Vec3 pullFrom;
        int pullTick;
        /**
         * The block of a station not open yet (its menu or the server's word on its way) that it came onto, where it waits to be
         * laid in, for how many ticks more, and the node a hand let it go at there (null: the nearest that takes it). The block
         * it waited at once: refused there, it is not held back again.
         */
        BlockPos waitsAt;
        int waitsFor;
        String waitNode;
        BlockPos waitedAt;

        Prop(ItemStack stack, int slot, Vec3 position, InteractionHand holder) {
            this.stack = stack;
            this.slot = slot;
            this.position = position;
            this.before = position;
            this.holder = holder;
        }
    }

    /** Whether the hand has an item thing in its fist. */
    public static boolean holds(InteractionHand hand) {
        for (Prop prop : PROPS) {
            if (prop.holder == hand) {
                return true;
            }
        }
        return false;
    }

    /** Whether a grip of the hand would catch or take an item now: what makes the grip the stations' and not the game's. */
    public static boolean wants(InteractionHand hand) {
        LocalPlayer player = Minecraft.getInstance().player;
        HandPose pose = Hands.pose(hand);
        return player != null && pose != null && (nearest(pose.position()) != null || passed(hand, pose.position()) != null
                || source(player, hand, pose) >= 0);
    }

    public static int count() {
        return PROPS.size();
    }

    /**
     * Every item thing goes back into its stack at once, in the fists, in the air or lying about: each is still one of its
     * stack in the inventory, so nothing is lost or made twice. What a station is about to give is looked for no more.
     */
    public static void putBack() {
        PROPS.clear();
        java.util.Arrays.fill(EXPECTED, null);
    }

    /** For the test driver: every item thing, where it is and what it does. */
    public static List<String> describe() {
        List<String> lines = new ArrayList<>();
        for (Prop prop : PROPS) {
            lines.add(String.format(java.util.Locale.ROOT, "prop %s x" + prop.stack.getCount() + " slot=%d at %.3f %.3f %.3f %s", prop.stack.getItem(), prop.slot,
                    prop.position.x, prop.position.y, prop.position.z, prop.holder != null ? "in " + prop.holder : prop.pulledTo != null ? "pulled to " + prop.pulledTo : prop.lies ? "lies" : "flies"));
            Vector3f euler = prop.turn.getEulerAnglesYXZ(new Vector3f());
            lines.add(String.format(java.util.Locale.ROOT, "  size %.4f inside %.2f wanted %.2f turn yxz %.1f %.1f %.1f%s", drawnSize(prop, prop.inside),
                    prop.inside, prop.wanted, Math.toDegrees(euler.y), Math.toDegrees(euler.x), Math.toDegrees(euler.z),
                    prop.look == null ? "" : String.format(java.util.Locale.ROOT, " would stand %.2f %.2f %.2f scale %.2f", prop.look.pose().x(),
                            prop.look.pose().y() + prop.look.pose().lift(), prop.look.pose().z(), prop.look.pose().scale())));
        }
        lines.add(HandBelt.describe());
        for (InteractionHand hand : InteractionHand.values()) {
            if (GLOWS[hand.ordinal()] != null) {
                lines.add("glow " + hand + " " + GLOWS[hand.ordinal()].id());
            }
            HandPose pose = Hands.pose(hand);
            if (pose != null) {
                lines.add(String.format(java.util.Locale.ROOT, "speed %s %.3f %.3f %.3f", hand, pose.velocity().x, pose.velocity().y,
                        pose.velocity().z));
            }
        }
        return lines;
    }

    /** End of every client tick, after the stations' own use of the hands. */
    public static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (minecraft.level != level || player == null) {
            level = minecraft.level;
            PROPS.clear();
        }
        if (player == null || level == null) {
            return;
        }
        if (!Hands.isActive()) {
            PROPS.clear();
            return;
        }
        if (Hands.isPaused()) {
            // A screen over the world (the inventory): what is out in the hands or about is back in its stack, where that
            // screen shows it and may move it; nothing flies on, lands or is dropped meanwhile. A hand kept shut through
            // it is no grip once it is closed.
            putBack();
            for (InteractionHand hand : InteractionHand.values()) {
                WAS_CLOSED[hand.ordinal()] = Hands.isClosed(hand);
            }
            return;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            boolean closed = Hands.isClosed(hand);
            boolean shut = closed && !WAS_CLOSED[hand.ordinal()];
            WAS_CLOSED[hand.ordinal()] = closed;
            HandPose pose = Hands.pose(hand);
            if (shut && pose != null && !holds(hand) && !HandsSession.isBusy(hand)) {
                grip(player, hand, pose);
            }
        }
        for (InteractionHand hand : InteractionHand.values()) {
            expected(player, hand);
        }
        HandPull.tick(player);
        HandBelt.tick(player);
        glow();
        Iterator<Prop> iterator = PROPS.iterator();
        int[] out = new int[player.getInventory().getContainerSize()];
        while (iterator.hasNext()) {
            Prop prop = iterator.next();
            given(player, prop);
            ItemStack inSlot = player.getInventory().getItem(prop.slot);
            if (prop.holder != null && prop.tipped && !inSlot.isEmpty() && !ItemStack.isSameItemSameComponents(inSlot, prop.stack)
                    && pours(prop.stack)) {
                // Poured out: what the server made of it (an empty bucket, a glass bottle) is what the fist holds now.
                prop.stack = inSlot.copyWithCount(1);
            }
            // Still one of that stack: the stack gone, changed or grown smaller than what is out of it, it is no more.
            if (!ItemStack.isSameItemSameComponents(inSlot, prop.stack) || (out[prop.slot] += prop.stack.getCount()) > inSlot.getCount()
                    || prop.position.distanceTo(player.position()) > GONE_BEYOND) {
                iterator.remove();
                continue;
            }
            prop.before = prop.position;
            prop.insideBefore = prop.inside;
            if (prop.holder != null) {
                held(player, prop);
            } else if (!prop.lies) {
                fly(player, prop);
            }
            if (prop.velocity != null) {
                lookAgain(prop);
            }
            if (prop.holder == null && (prop.velocity == null || prop.lies && drop(player, prop))) {
                iterator.remove();
            }
        }
    }

    /**
     * A grip in the air: takes over what the other hand holds there, else catches the nearest item thing, else takes one out
     * of the stack the player holds. What is taken over or caught keeps its turn and place against the new fist, so passing a
     * thing from hand to hand is how it is turned about.
     */
    private static void grip(LocalPlayer player, InteractionHand hand, HandPose pose) {
        HandBelt.Hung hung = HandBelt.take(player, pose.position());
        if (hung != null) {
            // Taken off the belt: out of its slot into the fist, as from the board.
            hold(player, hand, hung.slot(), hung.stack().getCount(), pose);
            if (holds(hand)) {
                Hands.feel(hand, HandFeel.POP);
                return;
            }
            HandBelt.put(player, hung.slot(), hung.stack(), pose.position());
        }
        Prop passed = passed(hand, pose.position());
        if (passed != null) {
            InteractionHand from = passed.holder;
            takeInto(passed, pose);
            Hands.feel(hand, HandFeel.POP);
            Hands.feel(from, HandFeel.TICK);
            return;
        }
        Prop near = nearest(pose.position());
        if (near != null) {
            takeInto(near, pose);
            near.lies = false;
            Hands.feel(hand, HandFeel.POP);
            return;
        }
        int slot = source(player, hand, pose);
        if (slot >= 0) {
            ItemStack one = player.getInventory().getItem(slot).copyWithCount(1);
            PROPS.add(new Prop(one, slot, pose.position(), hand));
            Hands.feel(hand, HandFeel.POP);
        }
    }

    /**
     * The inventory slot a grip of the hand takes one item from, or -1: the stack of the station's inventory board the hand is
     * at ({@link HandTray}), while it has more than is out of it already.
     */
    private static int source(LocalPlayer player, InteractionHand hand, HandPose pose) {
        if (!player.containerMenu.getCarried().isEmpty()) {
            return -1;
        }
        return HandTray.slotAt(player, pose.position());
    }

    /** How many items of the inventory slot are out as things. */
    static int out(int slot) {
        int out = 0;
        for (Prop prop : PROPS) {
            if (prop.slot == slot) {
                out += prop.stack.getCount();
            }
        }
        return out;
    }

    /**
     * The way the thing in the hand's fist points, in the world (a knife's blade, a carrot's tip), or null when it holds none:
     * along the hand as it was taken, elsewhere once passed from hand to hand.
     */
    public static Vector3f heldDirection(InteractionHand hand, HandPose pose) {
        for (Prop prop : PROPS) {
            if (prop.holder == hand) {
                Quaternionf turn = new Quaternionf(pose.rotation()).mul(prop.inHand).mul(new Quaternionf(IN_FIST).conjugate());
                return turn.transform(new Vector3f(0.0F, 0.0F, -1.0F));
            }
        }
        return null;
    }

    /** What the hand holds as a thing; empty for none. */
    public static ItemStack heldStack(InteractionHand hand) {
        for (Prop prop : PROPS) {
            if (prop.holder == hand) {
                return prop.stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * Lays up to {@code count} of what the hand holds in its fist into the node {@code nodeId} of the station worked at, with
     * the clicks of sowing, wherever the hand is; how many it took. What is left stays in the fist.
     */
    public static int layFrom(ClientStation station, InteractionHand hand, String nodeId, int count) {
        LocalPlayer player = Minecraft.getInstance().player;
        NodeInstance node = station.scene() == null ? null : station.scene().node(nodeId);
        if (player == null || node == null || count <= 0 || !HandsSession.isAt(station)) {
            return 0;
        }
        for (Prop prop : PROPS) {
            if ((prop.holder == hand || prop == lettingGo && hand == lettingGoFrom) && !prop.stack.isEmpty()) {
                int laid = HandItems.lay(station, node, player, prop.slot, Math.min(count, prop.stack.getCount()));
                prop.stack.shrink(laid);
                return laid;
            }
        }
        return 0;
    }

    /** Until when (nanoseconds) the thing in each fist is not drawn: a station shows it where it is about to go. */
    private static final long[] HIDDEN_UNTIL = new long[InteractionHand.values().length];
    private static final long HIDDEN_FOR = 100_000_000L;

    /** The thing in the hand's fist is not drawn for a tenth of a second ({@code StationView.hideInFist}). */
    public static void hideAWhile(InteractionHand hand) {
        HIDDEN_UNTIL[hand.ordinal()] = System.nanoTime() + HIDDEN_FOR;
    }

    /** The thing a hand is opening on, while the stations' own code is asked about it: still in that hand for {@link #layFrom}. */
    private static Prop lettingGo;
    private static InteractionHand lettingGoFrom;

    private static boolean letGoToStation(InteractionHand hand, Prop prop) {
        lettingGo = prop;
        lettingGoFrom = hand;
        try {
            return HandsSession.offerLetGo(hand, prop.stack.copy());
        } finally {
            lettingGo = null;
            lettingGoFrom = null;
        }
    }

    /** Whether a grip of the hand would take over what the other hand holds: the stations leave such a grip alone. */
    public static boolean passes(InteractionHand hand) {
        HandPose pose = Hands.pose(hand);
        return pose != null && !holds(hand) && passed(hand, pose.position()) != null;
    }

    /** What the other hand holds within reach of this palm, or null. */
    private static Prop passed(InteractionHand hand, Vec3 palm) {
        Prop best = null;
        double bestDistance = TAKE_WITHIN;
        for (Prop prop : PROPS) {
            double distance = prop.position.distanceTo(palm);
            if (prop.holder != null && prop.holder != hand && distance <= bestDistance) {
                best = prop;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** Into the hand's fist as the thing is now: its turn against the hand's kept, its place drawn in close to the palm. */
    private static void takeInto(Prop prop, HandPose pose) {
        Quaternionf hand = new Quaternionf(pose.rotation());
        prop.inHand.set(hand).conjugate().mul(prop.turn).normalize();
        Vec3 from = prop.position.subtract(pose.position());
        Vector3f off = new Vector3f((float) from.x, (float) from.y, (float) from.z);
        if (off.length() > HOLD_OFF) {
            off.normalize(HOLD_OFF);
        }
        hand.transformInverse(off, prop.offHand);
        prop.offSize = drawnSize(prop, prop.inside);
        prop.holder = pose.hand();
        prop.velocity = Vec3.ZERO;
        prop.atSource = false;
    }

    /**
     * Where the thing in the fist is (the middle of what a station would make of it, the point its hand look hangs from), and its
     * turn set from the hand's. Its place against the palm grows and shrinks with it: the hand keeps the point it holds it by.
     */
    private static Vec3 inFist(Prop prop, HandPose pose) {
        return inFist(prop, pose, prop.inside);
    }

    private static Vec3 inFist(Prop prop, HandPose pose, float inside) {
        prop.turn.set(pose.rotation()).mul(prop.inHand);
        Vector3f off = pose.rotation().transform(prop.offHand, new Vector3f());
        if (prop.offSize > 0.0F) {
            off.mul(drawnSize(prop, inside) / prop.offSize);
        }
        return pose.position().add(off.x, off.y, off.z);
    }

    /** What the thing would be let go of where it is now, near a station's shelf (or nothing), and how far into it it is. */
    private static void lookAgain(Prop prop) {
        prop.look = prop.pulledTo != null || prop.lies ? null : HandPlace.look(prop.position, prop.turn, prop.stack, prop.wanted);
        prop.inside = prop.look == null ? 0.0F : prop.look.inside();
    }

    /** How big an item is drawn out of a station, in blocks a unit of its hand model. */
    private static float handScale(ItemStack stack) {
        return stack.getItem() instanceof BlockItem ? SIZE * BLOCK_GROWN : SIZE;
    }

    /** The item as the hand draws it (as in an item frame), measured. */
    private static PlacedShape handShape(ItemStack stack) {
        return PlacedShape.of(stack, level, false, true);
    }

    /**
     * Half the thing's longest side as drawn, blocks: its own size in the hand, the size the station will give it once in the
     * room of its shelf, and between them on the way in ({@code inside}).
     */
    private static float drawnSize(Prop prop, float inside) {
        float own = handScale(prop.stack) * handShape(prop.stack).longest();
        HandPlace.Look look = prop.look;
        if (look == null || inside <= 0.0F) {
            return own;
        }
        return own + (look.scale() * look.shape().longest() - own) * Math.min(1.0F, inside);
    }

    private static Prop nearest(Vec3 palm) {
        Prop best = null;
        double bestDistance = CATCH_WITHIN;
        for (Prop prop : PROPS) {
            double distance = prop.position.distanceTo(palm);
            if (prop.holder == null && distance <= bestDistance) {
                best = prop;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** In the fist: with the hand, until it opens; then it flies with the hand's speed, or is laid where the hand is. */
    private static void held(LocalPlayer player, Prop prop) {
        HandPose pose = Hands.pose(prop.holder);
        if (pose == null) {
            prop.holder = null;
            return;
        }
        prop.position = inFist(prop, pose);
        if (Hands.isClosed(prop.holder)) {
            more(player, prop, pose);
            moreFromStation(player, prop, pose);
            dip(player, prop, pose);
            tip(player, prop, pose);
            sow(player, prop);
            return;
        }
        prop.atSource = false;
        InteractionHand hand = prop.holder;
        prop.holder = null;
        if (prop.stack.isEmpty()) {
            // All of it was sown.
            prop.velocity = null;
            return;
        }
        if (HandBelt.put(player, prop.slot, prop.stack, pose.position())) {
            // Let go at the hip: it hangs at the belt, still in its slot.
            Hands.feel(hand, HandFeel.THUD, 0.5F);
            prop.velocity = null;
            return;
        }
        if (!HandTray.isAt(pose.position()) && letGoToStation(hand, prop)) {
            // Taken by the station's own code where the hand opened (an ornament hung on a branch); the rest is back in its stack.
            Hands.feel(hand, HandFeel.THUD, 0.5F);
            prop.velocity = null;
            return;
        }
        if (HandTray.isAt(pose.position())) {
            // Let go at the inventory board: into the slot it was let go at, else back in its stack.
            int cell = HandTray.cellAt(pose.position());
            ClientStation station = HandsSession.station();
            if (cell >= 0 && cell != prop.slot && station != null && HandsSession.isAt(station)
                    && HandItems.moveInInventory(station, player, prop.slot, cell, prop.stack.getCount())) {
                Hands.feel(hand, HandFeel.THUD, 0.5F);
            }
            prop.velocity = null;
            return;
        }
        Hands.Touch touch = Hands.touch(pose);
        prop.refusedBy = null;
        if (touch != null && !HandsSession.isAt(touch.station())
                && waitFor(player, prop, touch.station().pos(), prop.position, touch.node().id())) {
            // Let go at a station beside that waits for its menu, or whose menu is on its way: it is asked for, and the thing
            // is laid where the hand left it once it is open.
            Hands.feel(hand, HandFeel.THUD, 0.5F);
            return;
        }
        // In the room of a station's free placing (a fridge's shelf, a drawer), away from its slots: it is put down right there.
        boolean atSlot = touch != null && HandsSession.isAt(touch.station()) && takesItems(touch.station(), touch.node());
        if (!atSlot && HandPlace.put(player, prop.slot, prop.stack.getCount(), prop.position, prop.turn, pose.velocity(), prop.wanted)) {
            prop.velocity = null;
            Hands.feel(hand, HandFeel.THUD, 0.5F);
            return;
        }
        // Over a pot it is let fall, to be in when it is down in the soup; elsewhere it is laid where the hand is.
        if (touch != null && HandsSession.isAt(touch.station()) && !fallsIn(touch.station(), pose.position())
                && HandItems.lay(touch.station(), touch.node(), player, prop.slot, prop.stack.getCount()) > 0) {
            // Put down by hand onto a thing of the station that takes it; what it has no room for is back in its stack.
            prop.velocity = null;
            Hands.feel(hand, HandFeel.THUD);
            return;
        }
        // At a scene in the hand or hung in the air there is nothing the thing could fall onto beside the slot: let go close to
        // one that takes it, it is in.
        ClientStation inAir = HandsSession.heldStation();
        NodeInstance close = inAir == null || !HandsSession.isAt(inAir) ? null : closeTaking(inAir, prop.stack, prop.position, pose.position());
        if (close != null && HandItems.lay(inAir, close, player, prop.slot, prop.stack.getCount()) > 0) {
            prop.velocity = null;
            Hands.feel(hand, HandFeel.THUD);
            return;
        }
        Vec3 speed = pose.velocity();
        prop.velocity = speed.length() > FASTEST ? speed.normalize().scale(FASTEST) : speed;
        // It tumbles the faster the harder it is thrown, about an axis across its way.
        Vec3 across = prop.velocity.cross(new Vec3(0.0, 1.0, 0.0));
        if (across.lengthSqr() > 1.0e-6) {
            prop.spinAxis.set((float) across.x, (float) across.y, (float) across.z).normalize();
        }
        prop.spin = (float) Math.min(0.9, prop.velocity.length() * 1.6);
    }

    /** How near (station pixels) to what takes it a thing is let go of at a held station to be laid into it. */
    private static final float CLOSE_ENOUGH = 3.5F;

    /**
     * The node of a held station nearest to the thing or to the palm that holds it, within {@link #CLOSE_ENOUGH} of its box, that
     * would take the stack; null for none.
     */
    private static NodeInstance closeTaking(ClientStation station, ItemStack stack, Vec3 thing, Vec3 palm) {
        NodeInstance nearest = null;
        float best = CLOSE_ENOUGH;
        if (station.scene() == null) {
            return null;
        }
        for (NodeInstance node : station.scene().nodes()) {
            if (!node.isEnabled() || !takesItems(station, node) || !HandItems.wouldTake(station, node, stack)) {
                continue;
            }
            float distance = Math.min(Hands.distance(node, stationPoint(station, thing)), Hands.distance(node, stationPoint(station, palm)));
            if (distance < best) {
                best = distance;
                nearest = node;
            }
        }
        return nearest;
    }

    /** The middle things are looked for round, for what flies at the station. */
    private static Vec3 middleOf(ClientStation station) {
        return station.isHeld() ? HandsSession.centre(station) : Vec3.atCenterOf(station.pos());
    }

    /** The fist kept shut at the stack it took from: one more of it now and then, sooner each time, up to all that is left. */
    private static void more(LocalPlayer player, Prop prop, HandPose pose) {
        if (!prop.atSource) {
            return;
        }
        if (!HandTray.isNear(prop.slot, pose.position())) {
            prop.atSource = false;
            return;
        }
        if (++prop.atSourceFor < MORE_AFTER || --prop.moreIn > 0) {
            return;
        }
        int taken = prop.stack.getCount();
        if (out(prop.slot) >= player.getInventory().getItem(prop.slot).getCount()) {
            return;
        }
        prop.stack.setCount(taken + 1);
        prop.moreIn = Math.max(1, MORE_EVERY - taken / 3);
        Hands.feel(prop.holder, HandFeel.TICK, 0.8F);
    }

    /**
     * Sows: the fist with things in it comes down onto a slot of the open station that may take one, and one is laid there; it
     * lays there again only once it has risen off it. Slid on to the next slot it lays there: a row is one stroke. A slot that
     * takes none is still felt as the fist comes onto it, so the grid is felt cell by cell. Not at the inventory board's stack it
     * is still taking from.
     */
    private static void sow(LocalPlayer player, Prop prop) {
        ClientStation station = HandsSession.stationAt(prop.position);
        SceneInstance scene = station == null ? null : station.scene();
        if (scene == null || !HandsSession.isAt(station) || prop.atSource || prop.stack.isEmpty()) {
            prop.sownAt = null;
            return;
        }
        Vector3f at = sowPoint(station, prop);
        if (prop.sownAt != null && within(prop.sownAt, at, SOW_OFF)) {
            return;
        }
        prop.sownAt = null;
        NodeInstance on = slotUnder(scene, at);
        if (on != prop.sowingOver) {
            // Come over another slot: felt, so the grid is felt cell by cell; lit by the glow while it is there.
            prop.sowingOver = on;
            prop.sowingFor = 0;
            if (on != null) {
                Hands.feel(prop.holder, HandFeel.TICK);
            }
        }
        if (on == null) {
            prop.sowReady = true;
            return;
        }
        if (++prop.sowingFor < SOW_DWELL && HandSolid.depth(prop.holder) < SOW_PRESSED) {
            return;
        }
        prop.sownAt = on;
        // Taken out of this slot, the fist is still on it: nothing goes back before it has been off every slot. The places of a
        // held station are parts of one thing close together, no grid: what the hand brings past them stays in it until let go.
        if (!prop.sowReady || station.isHeld() || !HandItems.mayTake(station, on, prop.stack)) {
            return;
        }
        if (HandItems.lay(station, on, player, prop.slot, 1) > 0) {
            prop.stack.shrink(1);
            Hands.feel(prop.holder, HandFeel.THUD, 0.7F);
        }
    }

    /** Where the fist sows, in station pixels: where its hand is drawn, resting on the station's top while the real one is under it. */
    private static Vector3f sowPoint(ClientStation station, Prop prop) {
        return stationPoint(station, prop.holder == null ? prop.position : prop.position.add(HandSolid.offset(prop.holder)));
    }

    /** The slot of the scene the station point is on (in its box or a little over it), or null. */
    private static NodeInstance slotUnder(SceneInstance scene, Vector3f at) {
        for (NodeInstance node : scene.nodes()) {
            if (node.definition().slot().isPresent() && node.placed() == null && node.isEnabled() && within(node, at, SOW_ON)) {
                return node;
            }
        }
        return null;
    }

    /** Whether the station point is in the node's box or up to {@code above} pixels over it. */
    private static boolean within(NodeInstance node, Vector3f at, float above) {
        Box box = node.collider();
        if (box == null) {
            return false;
        }
        Vector3f local = node.matrix().invert(new Matrix4f()).transformPosition(at, new Vector3f());
        return local.x >= box.from().x() && local.x <= box.to().x() && local.z >= box.from().z() && local.z <= box.to().z()
                && local.y >= box.from().y() - 0.05F && local.y <= box.to().y() + above;
    }

    /**
     * The fist kept shut at the thing of the station it took from takes it again now and then, sooner each time: a crafting
     * table's result is made once more each time, while there is the room and the makings for it.
     */
    private static void moreFromStation(LocalPlayer player, Prop prop, HandPose pose) {
        NodeInstance from = prop.takenFrom;
        ClientStation station = HandsSession.stationAt(pose.position());
        if (from == null) {
            return;
        }
        Hands.Touch touch = Hands.touch(pose);
        if (station == null || !HandsSession.isAt(station) || touch == null || touch.node() != from) {
            prop.takenFrom = null;
            return;
        }
        if (++prop.atSourceFor < MORE_AFTER || --prop.moreIn > 0) {
            return;
        }
        int before = player.getInventory().getItem(prop.slot).getCount();
        int slot = HandItems.takeInto(station, from, player);
        if (slot != prop.slot) {
            // Nothing more there, or it went to another stack: what was taken is in the inventory, the fist takes no more.
            prop.takenFrom = null;
            return;
        }
        int taken = player.getInventory().getItem(prop.slot).getCount() - before;
        prop.stack.grow(taken > 0 ? taken : HandItems.lastTaken);
        prop.moreIn = Math.max(1, MORE_EVERY - prop.atSourceFor / 30);
        Hands.feel(prop.holder, HandFeel.POP, 0.6F);
    }

    /** Into the fist what the hand just took out of the station into the inventory slot {@code slot}: {@code taken} of that stack. */
    static void hold(LocalPlayer player, InteractionHand hand, int slot, int taken, HandPose pose) {
        hold(player, hand, slot, taken, pose, null);
    }

    /** As {@link #hold}, taken out of the node {@code from} of the station: kept shut there, the fist takes more of it. */
    static void hold(LocalPlayer player, InteractionHand hand, int slot, int taken, HandPose pose, NodeInstance from) {
        hold(player, hand, slot, taken, pose, from, null);
    }

    /**
     * As {@link #hold}; a placed thing ({@code lay}: where it was drawn) comes into the fist as it lay, where the hand closed on
     * it, at its size there, turned as it was against the hand: put down again without moving, it stands exactly so.
     */
    static void hold(LocalPlayer player, InteractionHand hand, int slot, int taken, HandPose pose, NodeInstance from, HandPlace.Taken lay) {
        ItemStack stack = player.getInventory().getItem(slot);
        int count = Math.min(taken, stack.getCount() - out(slot));
        if (stack.isEmpty() || count <= 0 || holds(hand)) {
            return;
        }
        Prop prop = new Prop(stack.copyWithCount(count), slot, pose.position(), hand);
        if (lay != null) {
            Quaternionf palm = new Quaternionf(pose.rotation());
            prop.turn.set(lay.turn());
            prop.inHand.set(palm).conjugate().mul(lay.turn()).normalize();
            Vec3 from2 = lay.center().subtract(pose.position());
            Vector3f off = new Vector3f((float) from2.x, (float) from2.y, (float) from2.z);
            if (off.length() > GRIP_OFF) {
                off.normalize(GRIP_OFF);
            }
            palm.transformInverse(off, prop.offHand);
            prop.wanted = lay.wanted();
            prop.position = pose.position().add(off.x, off.y, off.z);
            prop.before = prop.position;
            lookAgain(prop);
            prop.insideBefore = prop.inside;
            prop.offSize = drawnSize(prop, prop.inside);
        }
        prop.atSource = false;
        prop.takenFrom = from;
        // Taken out of a soup, the fist is still in it: that is no dip, or one of what was just taken would go back in at once.
        // It dips again only once it has come up out of the liquid.
        prop.dipped = true;
        PROPS.add(prop);
    }

    /**
     * A thing in the fist put under a liquid of the open station is used on that liquid's node, once each time it goes
     * under: a bowl dipped into a soup scoops it. What the station gives for it is in the fist afterwards ({@link #given}).
     */
    private static void dip(LocalPlayer player, Prop prop, HandPose pose) {
        ClientStation station = HandsSession.stationAt(prop.position);
        SceneInstance scene = station == null ? null : station.scene();
        if (scene == null || !HandsSession.isAt(station)) {
            prop.dipped = false;
            return;
        }
        Vector3f at = stationPoint(station, prop.position);
        Vector3f local = new Vector3f();
        Matrix4f toNode = new Matrix4f();
        NodeInstance under = null;
        for (NodeInstance node : scene.nodes()) {
            if (node.liquid() == null || node.definition().tank().isEmpty() || !node.isVisible() || node.liquid().fraction() <= 0.01F) {
                continue;
            }
            Box inner = node.definition().tank().get().inner();
            float surface = inner.from().y() + (inner.to().y() - inner.from().y()) * node.liquid().fraction();
            node.matrix().invert(toNode).transformPosition(at, local);
            if (local.x >= inner.from().x() && local.x <= inner.to().x() && local.z >= inner.from().z() && local.z <= inner.to().z()
                    && local.y >= inner.from().y() - DIP_REACH && local.y <= surface + DIP_REACH) {
                under = node;
                break;
            }
        }
        if (under == null) {
            prop.dipped = false;
            return;
        }
        if (prop.dipped) {
            return;
        }
        prop.dipped = true;
        // The station hears it as the cursor's click there would be heard: on the smallest thing to be clicked the fist is in.
        NodeInstance clicked = under;
        float smallest = Float.MAX_VALUE;
        for (NodeInstance node : scene.nodes()) {
            Box box = node.collider();
            if (box == null || !node.isEnabled() || !node.definition().pickable()) {
                continue;
            }
            node.matrix().invert(toNode).transformPosition(at, local);
            float size = (box.to().x() - box.from().x()) * (box.to().y() - box.from().y()) * (box.to().z() - box.from().z());
            if (size < smallest && local.x >= box.from().x() && local.x <= box.to().x() && local.y >= box.from().y() && local.y <= box.to().y()
                    && local.z >= box.from().z() && local.z <= box.to().z()) {
                clicked = node;
                smallest = size;
            }
        }
        if (HandItems.lay(station, clicked, player, prop.slot, 1) > 0) {
            Hands.feel(prop.holder, HandFeel.THICK);
            Inventory inventory = player.getInventory();
            prop.dippedWith = new ItemStack[Inventory.INVENTORY_SIZE];
            for (int slot = 0; slot < prop.dippedWith.length; slot++) {
                prop.dippedWith[slot] = inventory.getItem(slot).copy();
            }
            prop.givenWithin = GIVEN_WITHIN;
        }
    }

    /**
     * The station's server is about to put {@code stack} into the inventory for what {@code hand} just did there (done food
     * lifted out of a pan): once it has come, the fist holds it, as if taken out of a slot.
     */
    public static void expect(InteractionHand hand, ItemStack stack) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || hand == null || stack.isEmpty() || holds(hand)) {
            return;
        }
        Inventory inventory = player.getInventory();
        ItemStack[] before = new ItemStack[Inventory.INVENTORY_SIZE];
        for (int slot = 0; slot < before.length; slot++) {
            before[slot] = inventory.getItem(slot).copy();
        }
        EXPECTED[hand.ordinal()] = new Expected(stack.copy(), before);
    }

    /**
     * A stack expected for {@code hand}: the inventory slot that gained it is what the fist holds now. Given up when the hand
     * opened, holds something else, or nothing came in time (a full inventory drops it at the player's feet).
     */
    private static void expected(LocalPlayer player, InteractionHand hand) {
        Expected expected = EXPECTED[hand.ordinal()];
        if (expected == null) {
            return;
        }
        HandPose pose = Hands.pose(hand);
        if (pose == null || !Hands.isClosed(hand) || holds(hand) || --expected.within <= 0) {
            EXPECTED[hand.ordinal()] = null;
            return;
        }
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < expected.before.length; slot++) {
            ItemStack now = inventory.getItem(slot);
            ItemStack then = expected.before[slot];
            // By the item alone: what the server made of it may carry tags the client's copy has not (a quality, a cook's name).
            int gained = now.isEmpty() || !now.is(expected.stack.getItem()) ? 0
                    : ItemStack.isSameItemSameComponents(then, now) ? now.getCount() - then.getCount() : now.getCount();
            if (gained > 0) {
                EXPECTED[hand.ordinal()] = null;
                hold(player, hand, slot, gained, pose);
                Hands.feel(hand, HandFeel.POP);
                return;
            }
        }
    }

    /**
     * After a dip: the stack of the inventory that became another item or grew is what the station gave for the thing (a bowl
     * of soup for a bowl), and the fist holds one of that from then on instead of what it dipped.
     */
    private static void given(LocalPlayer player, Prop prop) {
        if (prop.givenWithin <= 0 || prop.holder == null) {
            prop.givenWithin = 0;
            return;
        }
        prop.givenWithin--;
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < prop.dippedWith.length; slot++) {
            ItemStack now = inventory.getItem(slot);
            ItemStack then = prop.dippedWith[slot];
            if (!now.isEmpty() && (!ItemStack.isSameItemSameComponents(now, then) || now.getCount() > then.getCount())
                    && !ItemStack.isSameItemSameComponents(now, prop.stack)) {
                prop.slot = slot;
                prop.stack = now.copyWithCount(1);
                prop.givenWithin = 0;
                return;
            }
        }
    }

    /** A point of the world in the station's own space (pixels of its scene). */
    private static Vector3f stationPoint(ClientStation station, Vec3 point) {
        BlockPos pos = station.pos();
        return station.stationToWorld(new Matrix4f()).invert().transformPosition(
                new Vector3f((float) (point.x - pos.getX()), (float) (point.y - pos.getY()), (float) (point.z - pos.getZ())));
    }

    /**
     * Come to lie in the world, the thing is a dropped item there: the server takes it out of the stack and lays it, and this
     * client's stack is less by it at once. False on a server that does not know of it: there it stays a view of its stack.
     */
    private static boolean drop(LocalPlayer player, Prop prop) {
        BlockPos in = BlockPos.containing(prop.position);
        BlockPos under = BlockPos.containing(prop.position.subtract(0.0, 0.05, 0.0));
        if (HandsSession.isOpen(in) || HandsSession.isOpen(under)
                || com.pockyl.diegesis.impl.client.DiegesisClientRuntime.handStationAt(player, in) != null
                || com.pockyl.diegesis.impl.client.DiegesisClientRuntime.handStationAt(player, under) != null) {
            // Come to lie on a station that took none of it: back into its stack, never left on the block as a dropped item.
            return true;
        }
        if (!ClientPlatform.INSTANCE.serverHasChannel() || !ClientStations.get().serverHasFeature(Packets.FEATURE_DROP)) {
            return false;
        }
        ClientPlatform.INSTANCE.sendToServer(new Packets.DropAt(prop.slot, prop.stack.getCount(), prop.position.x, prop.position.y,
                prop.position.z));
        player.getInventory().removeItem(prop.slot, prop.stack.getCount());
        return true;
    }

    /** In the air: falls, bounces off what it hits, lies still once slow on the ground; a station's node may take it. */
    private static void fly(LocalPlayer player, Prop prop) {
        if (prop.pulledTo != null) {
            pulled(prop);
            return;
        }
        if (prop.waitsAt != null) {
            waiting(player, prop);
            return;
        }
        if (land(player, prop)) {
            // In the station: in its stack again.
            prop.velocity = null;
            return;
        }
        Vec3 velocity = prop.velocity.add(0.0, -GRAVITY, 0.0).scale(DRAG);
        if (prop.into != null) {
            // On its way down inside what takes it: no block of the world is in its way there, and it does not fly out of the side.
            velocity = new Vec3(velocity.x * 0.6, velocity.y, velocity.z * 0.6);
            Vec3 down = prop.position.add(velocity);
            prop.position = new Vec3(down.x, Math.max(down.y, prop.intoFloor), down.z);
            prop.velocity = velocity;
            return;
        }
        Vec3 next = prop.position.add(velocity);
        BlockHitResult hit = level.clip(new ClipContext(prop.position, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        BlockHitResult cube = stationCube(player, prop.position, hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : next);
        if (cube != null) {
            if (intoStation(player, prop, cube, velocity)) {
                return;
            }
            // Its block is solid to it, whatever the shape of the block: it bounces off or lies on top, never falls through.
            hit = cube;
        } else if (hit.getType() == HitResult.Type.BLOCK && intoHollow(player, prop, hit, velocity)) {
            prop.velocity = null;
            return;
        }
        if (cube == null && hit.getType() == HitResult.Type.BLOCK && waitFor(player, prop, hit.getBlockPos(), hit.getLocation().add(
                new Vec3(hit.getDirection().getStepX(), hit.getDirection().getStepY(), hit.getDirection().getStepZ()).scale(0.02)), null)) {
            // Onto the block of a station not open yet (a crafting table beside the one with the menu): it waits there.
            return;
        }
        if (hit.getType() == HitResult.Type.BLOCK) {
            Direction face = hit.getDirection();
            Vec3 normal = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
            double into = velocity.dot(normal);
            Vec3 along = velocity.subtract(normal.scale(into)).scale(SLIDE);
            velocity = along.add(normal.scale(-into * BOUNCE));
            next = hit.getLocation().add(normal.scale(0.02));
            prop.spin *= 0.5F;
            if (face == Direction.UP && velocity.length() < LIES_UNDER) {
                velocity = Vec3.ZERO;
                prop.lies = true;
                prop.spin = 0.0F;
            }
        }
        BlockPos within = BlockPos.containing(prop.position);
        net.minecraft.world.phys.AABB block = new net.minecraft.world.phys.AABB(within);
        if (HandsSession.openAt(within) != null && block.contains(prop.position) && !block.contains(next) && next.y < block.maxY) {
            // In an open station's block it stays there until taken or lying: past the pan's low rim it does not fly on out of the
            // side or fall out of the bottom, it comes down inside (and goes back into its stack if nothing takes it).
            double x = Math.max(block.minX + 0.02, Math.min(block.maxX - 0.02, next.x));
            double z = Math.max(block.minZ + 0.02, Math.min(block.maxZ - 0.02, next.z));
            velocity = new Vec3(x == next.x ? velocity.x : 0.0, velocity.y, z == next.z ? velocity.z : 0.0);
            double y = next.y;
            if (y < block.minY + 0.02) {
                y = block.minY + 0.02;
                velocity = Vec3.ZERO;
                prop.lies = true;
                prop.spin = 0.0F;
            }
            next = new Vec3(x, y, z);
        }
        prop.position = next;
        prop.velocity = velocity;
        if (prop.spin > 0.001F) {
            prop.turn.premul(new Quaternionf().rotationAxis(prop.spin, prop.spinAxis));
        }
    }

    /**
     * Where a thing flying from {@code from} to {@code to} comes into the whole block of a station (open, or one a hand opens
     * there): its face and point; null for none. Not when it starts inside one (lying there, or on its way into a pot). The
     * block's own shape does not count: a skillet's is a low pan, a thing thrown at it flew through the rest of its block, over
     * it, and fell beside the stove (owner in the headset, 2026-12-10).
     */
    private static BlockHitResult stationCube(LocalPlayer player, Vec3 from, Vec3 to) {
        BlockHitResult best = null;
        double nearest = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(Math.min(from.x, to.x), Math.min(from.y, to.y), Math.min(from.z, to.z)),
                BlockPos.containing(Math.max(from.x, to.x), Math.max(from.y, to.y), Math.max(from.z, to.z)))) {
            net.minecraft.world.phys.AABB block = new net.minecraft.world.phys.AABB(pos);
            if (block.contains(from) || !HandsSession.isOpen(pos)
                    && com.pockyl.diegesis.impl.client.DiegesisClientRuntime.handStationAt(player, pos) == null) {
                continue;
            }
            BlockHitResult hit = net.minecraft.world.phys.shapes.Shapes.block().clip(from, to, pos);
            if (hit != null && hit.getType() == HitResult.Type.BLOCK && hit.getLocation().distanceToSqr(from) < nearest) {
                nearest = hit.getLocation().distanceToSqr(from);
                best = new BlockHitResult(hit.getLocation(), hit.getDirection(), pos.immutable(), false);
            }
        }
        return best;
    }

    /**
     * A flying thing came into the block of a station ({@link #stationCube}): an open one takes it there (a slot on the block,
     * the pan's place), or it flies on into what takes things under it (a pot's mouth); one not open yet is asked for and the
     * thing waits for it ({@link #waitFor}). False when none of that: the block is then solid to it.
     */
    private static boolean intoStation(LocalPlayer player, Prop prop, BlockHitResult cube, Vec3 velocity) {
        BlockPos pos = cube.getBlockPos();
        ClientStation open = HandsSession.openAt(pos);
        if (open == null) {
            Direction face = cube.getDirection();
            return waitFor(player, prop, pos, cube.getLocation().add(new Vec3(face.getStepX(), face.getStepY(), face.getStepZ()).scale(0.02)), null);
        }
        if (!HandsSession.isAt(open) || open.scene() == null) {
            return false;
        }
        // Just inside the block, where it came in: taken there, or on in, kept inside the block by the flight.
        prop.position = cube.getLocation().add(velocity.normalize().scale(0.01));
        prop.velocity = velocity;
        if (land(player, prop)) {
            prop.velocity = null;
        }
        return true;
    }

    /**
     * On its way to the hand that pulled it: along an arc from where it was to where the palm is now, slowing as it comes; caught
     * if the hand is still shut when it gets there, else it flies on from there and falls, to be caught by a grip as any thing.
     */
    private static void pulled(Prop prop) {
        HandPose pose = Hands.pose(prop.pulledTo);
        if (pose == null) {
            prop.pulledTo = null;
            return;
        }
        prop.pullTick++;
        double t = Math.min(1.0, prop.pullTick / (double) PULL_TICKS);
        double eased = 1.0 - (1.0 - t) * (1.0 - t);
        Vec3 target = pose.position();
        double lift = prop.pullFrom.distanceTo(target) * PULL_ARC * 4.0 * t * (1.0 - t);
        Vec3 next = prop.pullFrom.lerp(target, eased).add(0.0, lift, 0.0);
        prop.velocity = next.subtract(prop.position);
        prop.position = next;
        prop.turn.premul(new Quaternionf().rotationAxis(0.25F, prop.spinAxis));
        if (t < 1.0) {
            return;
        }
        InteractionHand hand = prop.pulledTo;
        prop.pulledTo = null;
        if (Hands.isClosed(hand) && !holds(hand)) {
            takeInto(prop, pose);
            Hands.feel(hand, HandFeel.POP);
        }
    }

    /**
     * Pulls to the hand {@code count} of the inventory slot's stack, from {@code from} in the world (a stack of the board, or
     * what the hand just took out of the station from afar). False when there is none of it to show.
     */
    static boolean pull(LocalPlayer player, InteractionHand hand, int slot, int count, Vec3 from) {
        ItemStack stack = player.getInventory().getItem(slot);
        int shown = Math.min(count, stack.getCount() - out(slot));
        if (stack.isEmpty() || shown <= 0 || holds(hand)) {
            return false;
        }
        Prop prop = new Prop(stack.copyWithCount(shown), slot, from, null);
        prop.atSource = false;
        startPull(prop, hand);
        PROPS.add(prop);
        return true;
    }

    /** The thing lying or flying about nearest along the hand's line within {@code reach} blocks, where it is; null for none. */
    static Vec3 lyingAlong(Vec3 origin, Vec3 direction, double reach) {
        Vec3 best = null;
        double bestAlong = reach;
        for (Prop prop : PROPS) {
            if (prop.holder != null || prop.pulledTo != null) {
                continue;
            }
            Vec3 to = prop.position.subtract(origin);
            double along = to.dot(direction);
            if (along > 0.0 && along < bestAlong && to.subtract(direction.scale(along)).length() <= AIM_WITHIN) {
                best = prop.position;
                bestAlong = along;
            }
        }
        return best;
    }

    /** Pulls to the hand the thing lying or flying at {@code at} ({@link #lyingAlong}); false when it is gone. */
    static boolean pullLying(InteractionHand hand, Vec3 at) {
        for (Prop prop : PROPS) {
            if (prop.holder == null && prop.pulledTo == null && prop.position.distanceToSqr(at) < 1.0e-4 && !holds(hand)) {
                prop.lies = false;
                startPull(prop, hand);
                return true;
            }
        }
        return false;
    }

    private static void startPull(Prop prop, InteractionHand hand) {
        prop.pulledTo = hand;
        prop.pullFrom = prop.position;
        prop.pullTick = 0;
        prop.into = null;
        prop.velocity = Vec3.ZERO;
    }

    /** Whether a thing is on its way to the hand. */
    static boolean pulling(InteractionHand hand) {
        for (Prop prop : PROPS) {
            if (prop.pulledTo == hand) {
                return true;
            }
        }
        return false;
    }

    /**
     * The thing came to {@code pos}, the block of a station that is not open for the hands yet: the station is asked for (a
     * menu station gets the menu, as a grip there would take it), and the thing waits at {@code at} to be laid in once it is.
     * False when there is no such station, it is open already (then it is laid as anywhere), or it was waited for once.
     */
    private static boolean waitFor(LocalPlayer player, Prop prop, BlockPos pos, Vec3 at, String node) {
        if (pos.equals(prop.waitedAt) || HandsSession.openAt(pos) != null || !HandsSession.wakeFor(player, pos)) {
            return false;
        }
        prop.waitsAt = pos.immutable();
        prop.waitedAt = prop.waitsAt;
        prop.waitsFor = WAIT_TICKS;
        prop.waitNode = node;
        prop.position = at;
        prop.velocity = Vec3.ZERO;
        prop.lies = false;
        prop.into = null;
        return true;
    }

    /**
     * Waiting on the block of a station that is not open yet: laid in once it is (where the hand let it go, else as a thing
     * come onto its block); back into its stack if it never opens, or takes none of it. Never dropped there.
     */
    private static void waiting(LocalPlayer player, Prop prop) {
        ClientStation open = HandsSession.openAt(prop.waitsAt);
        if (open == null) {
            if (--prop.waitsFor <= 0 || !HandsSession.isOpen(prop.waitsAt)) {
                prop.velocity = null;
            }
            return;
        }
        prop.waitsAt = null;
        NodeInstance node = prop.waitNode == null || open.scene() == null ? null : open.scene().node(prop.waitNode);
        if (node != null && takesItems(open, node) && HandItems.lay(open, node, player, prop.slot, prop.stack.getCount()) > 0
                || prop.waitNode != null || land(player, prop)) {
            // Laid in, or let go by the hand where nothing takes it: back into its stack.
            prop.velocity = null;
            return;
        }
        // Thrown at it: it hops on into the block, towards its middle, and comes down there (into the pan, onto a slot).
        Vec3 middle = Vec3.atCenterOf(prop.waitedAt);
        prop.velocity = new Vec3((middle.x - prop.position.x) * HOP, 0.12, (middle.z - prop.position.z) * HOP);
    }

    /** The share of the way to a waited-for station's middle a thing thrown at it hops each tick once the station is open. */
    private static final double HOP = 0.2;

    /** Whether the item thing is at a node of the open station that takes items, and was laid into it. */
    private static boolean land(LocalPlayer player, Prop prop) {
        prop.into = null;
        ClientStation station = HandsSession.stationAt(prop.position);
        SceneInstance scene = station == null ? null : station.scene();
        if (scene == null || !HandsSession.isAt(station) || prop.position.distanceToSqr(middleOf(station)) > 2.25
                || !player.containerMenu.getCarried().isEmpty()) {
            return false;
        }
        if (prop.velocity.y <= 0.0 && HandPlace.isOver(prop.position)
                && HandPlace.put(player, prop.slot, prop.stack.getCount(), prop.position, prop.turn, prop.velocity, prop.wanted)) {
            // Come down into the room of a station's free placing: put down where it is, to fall and slide on from there.
            return true;
        }
        Vector3f at = stationPoint(station, prop.position);
        if (ontoBlock(player, station, scene, prop, at)) {
            return true;
        }
        // Only on its way down, and only what is right under it: thrown past a pot it flies on.
        if (prop.velocity.y > 0.0) {
            return false;
        }
        // Inside the box of what takes items (a pot's mouth) it is on its way in, however fast it came: a quick throw is never
        // over it. It is in once it has come down to the liquid there, or to the box's floor: seen to fall into the soup.
        Taker taker = taker(station, scene, at, 0.0F);
        if (taker != null && taker.node() != prop.refusedBy) {
            // Into a thing on the hand it does not fall for long: the hand would have turned it over meanwhile.
            if (!station.isOnHand() && at.y > taker.floor() + 0.5F) {
                prop.into = taker.node();
                prop.intoFloor = station.toWorld(at.x, taker.floor(), at.z).y;
                return false;
            }
            if (HandItems.lay(station, taker.node(), player, prop.slot, prop.stack.getCount()) > 0) {
                return true;
            }
            prop.refusedBy = taker.node();
            return false;
        }
        Vector3f down = Hands.down(station);
        SceneInstance.Hit hit = scene.pick(at.sub(down), down, node -> node.isEnabled() && takesItems(station, node));
        // Right over a flat thing (a board, a rack's place) it is laid; into a deep one it falls first, and is in from inside.
        Box under = hit == null ? null : hit.node().collider();
        boolean flat = under == null || under.to().y() - under.from().y() <= 2.0F;
        return hit != null && flat && hit.distance() <= 3.0F
                && HandItems.lay(station, hit.node(), player, prop.slot, prop.stack.getCount()) > 0;
    }

    /** A liquid in the fist pours from this tilt of the fist's top from straight up (degrees), runs full by the next. */
    private static final float TIP_POURS = 100.0F;
    private static final float TIP_FULL = 150.0F;
    /** Righted to this tilt, it may pour again. */
    private static final float TIP_RIGHTED = 60.0F;
    /** How far under the neck a thing of the station is poured into, pixels. */
    private static final float TIP_REACH = 14.0F;

    /**
     * A liquid in the fist (a bucket, a bottle) tipped over a thing of the station pours: a stream runs from its neck while it
     * is tipped past level, the more the further, and the thing right under the stream gets it as the mouse's click with that
     * stack there gives it (a kettle's opening fills), once a tip: righted, it may pour again.
     */
    private static void tip(LocalPlayer player, Prop prop, HandPose pose) {
        if (!pours(prop.stack)) {
            prop.tipped = false;
            return;
        }
        Vector3f up = new Quaternionf(pose.rotation()).transform(new Vector3f(0.0F, 1.0F, 0.0F));
        float tilt = (float) Math.toDegrees(Math.acos(Math.max(-1.0F, Math.min(1.0F, up.y))));
        if (tilt < TIP_RIGHTED) {
            prop.tipped = false;
            return;
        }
        if (tilt < TIP_POURS) {
            return;
        }
        float flow = Math.min(1.0F, 0.3F + 0.7F * (tilt - TIP_POURS) / (TIP_FULL - TIP_POURS));
        Vec3 neck = prop.position.add(up.x * 0.12, up.y * 0.12, up.z * 0.12);
        stream(prop.stack, neck, flow);
        Hands.feel(pose.hand(), HandFeel.THICK, 0.6F * flow);
        ClientStation station = HandsSession.stationAt(neck);
        SceneInstance scene = station == null ? null : station.scene();
        if (prop.tipped || scene == null || !HandsSession.isAt(station) || !player.containerMenu.getCarried().isEmpty()) {
            return;
        }
        // Into what takes things or holds a liquid: a lid or a book under the stream is not poured on.
        SceneInstance.Hit under = scene.pick(stationPoint(station, neck), Hands.down(station),
                node -> node.isEnabled() && (takesItems(station, node) || node.definition().tank().isPresent()));
        if (under == null || under.distance() > TIP_REACH) {
            return;
        }
        prop.tipped = true;
        if (HandItems.lay(station, under.node(), player, prop.slot, 1) > 0) {
            // What it turns into (an empty bucket) stays in the fist once the server has said (the tick's slot check).
            Hands.feel(pose.hand(), HandFeel.THUD, 0.6F);
        }
    }

    /** Whether the stack holds a liquid that pours: a filled bucket, a bottle of a drink or of honey. */
    private static boolean pours(ItemStack stack) {
        Item item = stack.getItem();
        return item instanceof net.minecraft.world.item.BucketItem && !stack.is(Items.BUCKET)
                || item instanceof net.minecraft.world.item.MilkBucketItem || item instanceof net.minecraft.world.item.PotionItem
                || item instanceof net.minecraft.world.item.HoneyBottleItem;
    }

    /** A few drops of the stream from the neck, falling. */
    private static void stream(ItemStack stack, Vec3 neck, float flow) {
        net.minecraft.core.particles.ParticleOptions drop;
        if (stack.is(Items.LAVA_BUCKET)) {
            drop = net.minecraft.core.particles.ParticleTypes.FALLING_LAVA;
        } else if (stack.getItem() instanceof net.minecraft.world.item.HoneyBottleItem) {
            drop = net.minecraft.core.particles.ParticleTypes.FALLING_HONEY;
        } else if (stack.getItem() instanceof net.minecraft.world.item.PotionItem
                || stack.getItem() instanceof net.minecraft.world.item.MilkBucketItem) {
            int color = stack.getItem() instanceof net.minecraft.world.item.PotionItem
                    ? stack.getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
                    net.minecraft.world.item.alchemy.PotionContents.EMPTY).getColor() : 0xF4F4F0;
            drop = new net.minecraft.core.particles.DustParticleOptions(
                    new Vector3f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F), 0.8F);
        } else {
            drop = net.minecraft.core.particles.ParticleTypes.FALLING_WATER;
        }
        int count = 1 + Math.round(2.0F * flow);
        for (int i = 0; i < count; i++) {
            double spread = 0.02 * flow;
            level.addParticle(drop, neck.x + (level.random.nextDouble() - 0.5) * spread, neck.y - i * 0.05,
                    neck.z + (level.random.nextDouble() - 0.5) * spread, 0.0, -0.2 * flow, 0.0);
        }
    }

    /** Per hand: the slot lit as where what the fist holds would go. */
    private static final NodeInstance[] GLOWS = new NodeInstance[InteractionHand.values().length];
    /** How many ticks of a throw are followed to find where it would come down. */
    private static final int FOLLOWED = 30;

    /**
     * A thing in a closed fist at a station lights the slot it would go into if the hand opened now: the one it is at, else
     * the one it would fall or be thrown into, followed as it would fly. Nothing is lit where it would go nowhere.
     */
    private static void glow() {
        for (InteractionHand hand : InteractionHand.values()) {
            Prop held = null;
            for (Prop prop : PROPS) {
                if (prop.holder == hand && !prop.stack.isEmpty()) {
                    held = prop;
                }
            }
            HandPose pose = Hands.pose(hand);
            NodeInstance now = held == null || pose == null || !Hands.isClosed(hand) ? null : landing(held, pose);
            InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            NodeInstance before = GLOWS[hand.ordinal()];
            GLOWS[hand.ordinal()] = now;
            if (before != null && before != now && before != GLOWS[other.ordinal()] && before != Hands.at(hand)
                    && before != Hands.at(other)) {
                before.setHovered(false);
            }
            if (now != null) {
                // Every tick: the touch's light may have been taken off it.
                now.setHovered(true);
            }
        }
    }

    /** The slot what the hand holds would go into, let go now with the hand's speed, or null. */
    private static NodeInstance landing(Prop prop, HandPose pose) {
        ClientStation station = HandsSession.stationAt(prop.position);
        SceneInstance scene = station == null ? null : station.scene();
        if (scene == null || !HandsSession.isAt(station)) {
            return null;
        }
        // On a slot it sows into: that slot, lit as the fist slides from one to the next.
        NodeInstance sowing = prop.atSource ? null : slotUnder(scene, sowPoint(station, prop));
        if (sowing != null) {
            return HandItems.wouldTake(station, sowing, prop.stack) ? sowing : null;
        }
        Hands.Touch touch = Hands.touch(pose);
        if (touch != null && touch.station() == station) {
            if (takesItems(station, touch.node()) && HandItems.wouldTake(station, touch.node(), prop.stack)) {
                return touch.node();
            }
            if (!station.isHeld()) {
                return null;
            }
        }
        if (station.isHeld()) {
            NodeInstance close = closeTaking(station, prop.stack, prop.position, pose.position());
            if (close != null || touch != null && touch.station() == station) {
                return close;
            }
        }
        Vec3 position = prop.position;
        Vec3 speed = pose.velocity();
        if (speed.length() > FASTEST) {
            speed = speed.normalize().scale(FASTEST);
        }
        Vec3 middle = middleOf(station);
        Vector3f down = Hands.down(station);
        // A held station has no block of its own to come down onto.
        net.minecraft.world.phys.AABB onto = station.isHeld() ? null : new net.minecraft.world.phys.AABB(station.pos())
                .inflate(0.03, 0.0, 0.03).expandTowards(0.0, ONTO_BLOCK, 0.0);
        for (int step = 0; step < FOLLOWED; step++) {
            speed = speed.add(0.0, -GRAVITY, 0.0).scale(DRAG);
            Vec3 next = position.add(speed);
            if (next.distanceToSqr(middle) <= 2.25) {
                Vector3f at = stationPoint(station, next);
                Taker taker = taker(station, scene, new Vector3f(at), 0.0F);
                if (taker != null) {
                    return HandItems.wouldTake(station, taker.node(), prop.stack) ? taker.node() : null;
                }
                if (speed.y <= 0.0) {
                    SceneInstance.Hit hit = scene.pick(new Vector3f(at).sub(down), new Vector3f(down),
                            node -> node.isEnabled() && takesItems(station, node));
                    Box under = hit == null ? null : hit.node().collider();
                    if (hit != null && (under == null || under.to().y() - under.from().y() <= 2.0F) && hit.distance() <= 3.0F) {
                        return HandItems.wouldTake(station, hit.node(), prop.stack) ? hit.node() : null;
                    }
                }
                if (onto != null && onto.contains(next)) {
                    return nearestTaking(station, scene, prop.stack, at);
                }
            }
            BlockHitResult hit = level.clip(new ClipContext(position, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    Minecraft.getInstance().player));
            if (hit.getType() == HitResult.Type.BLOCK) {
                if (station.isHeld() || !hit.getBlockPos().equals(station.pos())) {
                    return null;
                }
                // Against the station's block: into a hollow there, else onto its top.
                Vec3 inside = hit.getLocation().add(speed.normalize().scale(HOLLOW_PAST / 16.0));
                Taker taker = taker(station, scene, stationPoint(station, inside), 0.0F);
                if (taker != null) {
                    return HandItems.wouldTake(station, taker.node(), prop.stack) ? taker.node() : null;
                }
                return hit.getDirection() == Direction.UP ? nearestTaking(station, scene, prop.stack, stationPoint(station, hit.getLocation()))
                        : null;
            }
            position = next;
        }
        return null;
    }

    /** The slot nearest to the station point that would take the stack, as a thing come onto the block finds one; or null. */
    private static NodeInstance nearestTaking(ClientStation station, SceneInstance scene, ItemStack stack, Vector3f at) {
        NodeInstance nearest = null;
        float best = Float.MAX_VALUE;
        for (NodeInstance node : scene.nodes()) {
            if (node.definition().slot().isPresent() && node.placed() == null && node.isEnabled() && node.collider() != null
                    && HandItems.wouldTake(station, node, stack)) {
                float distance = middleOf(node).distanceSquared(at);
                if (distance < best) {
                    best = distance;
                    nearest = node;
                }
            }
        }
        return nearest;
    }

    /**
     * A thing thrown against the station's block where a node that takes things opens in its face (a furnace's firebox) goes
     * through the block's face into that node's slot, from any side and on its way up too. True when the slot took it;
     * refused, it bounces off the face.
     */
    private static boolean intoHollow(LocalPlayer player, Prop prop, BlockHitResult hit, Vec3 velocity) {
        ClientStation station = HandsSession.openAt(hit.getBlockPos());
        SceneInstance scene = station == null ? null : station.scene();
        if (scene == null || !HandsSession.isAt(station) || !hit.getBlockPos().equals(station.pos())
                || !player.containerMenu.getCarried().isEmpty()) {
            return false;
        }
        // Half a pixel past the face, along the way it flies.
        Vec3 inside = hit.getLocation().add(velocity.normalize().scale(HOLLOW_PAST / 16.0));
        Taker taker = taker(station, scene, stationPoint(station, inside), 0.0F);
        if (taker == null || taker.node() == prop.refusedBy) {
            return false;
        }
        if (HandItems.lay(station, taker.node(), player, prop.slot, prop.stack.getCount()) > 0) {
            return true;
        }
        prop.refusedBy = taker.node();
        return false;
    }

    /** How far past the face of the station's block a thrown thing is looked for in a hollow, pixels. */
    private static final float HOLLOW_PAST = 0.5F;

    /**
     * A thing that comes onto the station's block (thrown from afar onto a crafting table) goes into the slot nearest to it that
     * takes it: it never lies on the block beside the slots. True when one took it.
     */
    private static boolean ontoBlock(LocalPlayer player, ClientStation station, SceneInstance scene, Prop prop, Vector3f at) {
        if (station.isHeld()) {
            // Its key is a cell of air.
            return false;
        }
        net.minecraft.world.phys.AABB block = new net.minecraft.world.phys.AABB(station.pos()).inflate(0.03, 0.0, 0.03)
                .expandTowards(0.0, ONTO_BLOCK, 0.0);
        if (!block.contains(prop.position)) {
            prop.refusedOnBlock = false;
            return false;
        }
        if (prop.refusedOnBlock || taker(station, scene, new Vector3f(at), 16.0F) != null
                && taker(station, scene, new Vector3f(at), 16.0F).node().definition().dropZone().isPresent()) {
            // Over a pot's mouth it falls in to be seen going into the soup: that is the drop zone's way, not this one.
            return false;
        }
        java.util.List<NodeInstance> slots = new java.util.ArrayList<>();
        for (NodeInstance node : scene.nodes()) {
            if (node.definition().slot().isPresent() && node.placed() == null && node.isEnabled() && node.collider() != null && HandItems.mayTake(station, node, prop.stack)) {
                slots.add(node);
            }
        }
        slots.sort(java.util.Comparator.comparingDouble(node -> middleOf(node).distanceSquared(at)));
        for (NodeInstance node : slots) {
            if (HandItems.lay(station, node, player, prop.slot, prop.stack.getCount()) > 0) {
                return true;
            }
        }
        prop.refusedOnBlock = true;
        return false;
    }

    private static Vector3f middleOf(NodeInstance node) {
        Box box = node.collider();
        return node.matrix().transformPosition(new Vector3f(box.from()).add(box.to()).mul(0.5F));
    }

    /**
     * Whether a thing let go at the point would fall into a node that takes things dropped in and has a way to fall there (a
     * pot's mouth). A slot is laid into where the hand opens, however deep its box: a furnace's mouth, a grindstone's place.
     */
    private static boolean fallsIn(ClientStation station, Vec3 point) {
        SceneInstance scene = station.scene();
        if (scene == null || station.isOnHand()) {
            // Into a thing in the hand it is laid at once, whichever way that is turned.
            return false;
        }
        Vector3f at = stationPoint(station, point);
        Taker taker = taker(station, scene, at, 16.0F);
        return taker != null && taker.node().definition().dropZone().isPresent() && at.y > taker.floor() + 1.5F;
    }

    /** A node that takes items and how low a thing falls in it: its box's floor or the liquid standing over that (station space). */
    private record Taker(NodeInstance node, float floor) {
    }

    /**
     * The node that takes items whose box the point is in (station space), or up to {@code above} pixels over it; null for
     * none.
     */
    private static Taker taker(ClientStation station, SceneInstance scene, Vector3f at, float above) {
        Vector3f local = new Vector3f();
        Matrix4f toNode = new Matrix4f();
        for (NodeInstance node : scene.nodes()) {
            Box box = node.collider();
            if (box == null || !node.isEnabled() || !takesItems(station, node)) {
                continue;
            }
            node.matrix().invert(toNode).transformPosition(at, local);
            if (local.x < box.from().x() || local.x > box.to().x() || local.y < box.from().y() - 0.05F || local.y > box.to().y() + above
                    || local.z < box.from().z() || local.z > box.to().z()) {
                continue;
            }
            float floor = node.matrix().transformPosition(new Vector3f(local.x, box.from().y(), local.z)).y;
            for (NodeInstance tank : scene.nodes()) {
                if (tank.liquid() == null || tank.definition().tank().isEmpty() || !tank.isVisible() || tank.liquid().fraction() <= 0.01F) {
                    continue;
                }
                Box inner = tank.definition().tank().get().inner();
                tank.matrix().invert(toNode).transformPosition(at, local);
                if (local.x >= inner.from().x() && local.x <= inner.to().x() && local.z >= inner.from().z() && local.z <= inner.to().z()) {
                    float surface = inner.from().y() + (inner.to().y() - inner.from().y()) * tank.liquid().fraction();
                    floor = Math.max(floor, tank.matrix().transformPosition(new Vector3f(local.x, surface, local.z)).y);
                }
            }
            return new Taker(node, floor);
        }
        return null;
    }

    private static boolean takesItems(ClientStation station, NodeInstance node) {
        // A thing standing in a free placing is no slot to lay into: what comes there is put down beside or on it.
        return node.placed() == null && (node.definition().dropZone().isPresent() || node.definition().slot().isPresent());
    }

    /** Draws the item things; the pose stack is the level's (camera at the origin). */
    public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 camera, float partialTick) {
        if (Hands.isActive()) {
            HandBelt.render(poseStack, buffers, camera, partialTick);
        }
        if (PROPS.isEmpty() || level == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        long now = System.nanoTime();
        for (Prop prop : PROPS) {
            if (prop.holder != null && now < HIDDEN_UNTIL[prop.holder.ordinal()]) {
                // Shown by the station where it is about to go.
                continue;
            }
            float inside = prop.insideBefore + (prop.inside - prop.insideBefore) * partialTick;
            Vec3 at = prop.holder != null ? heldNow(prop, inside) : prop.before.lerp(prop.position, partialTick);
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(at));
            poseStack.pushPose();
            poseStack.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            poseStack.mulPose(prop.turn);
            HandPlace.Look look = prop.look;
            if (look != null && inside >= 0.5F) {
                // Lit as the station lights what stands on its shelf.
                light = com.pockyl.diegesis.impl.client.render.SceneRenderer.stationLight(level, look.station().placeBlock());
            }
            float size = handScale(prop.stack);
            if (look == null || inside <= 0.0F) {
                poseStack.scale(size, size, size);
                com.pockyl.diegesis.impl.client.render.WorldItems.render(prop.stack, light, poseStack, buffers, level, 0);
            } else {
                // Near a station's shelf: drawn as the station will draw it there, growing or shrinking to the size it will have, so
                // what is let go of is what the hand held. Its middle moves from where the hand look has it onto the point it is
                // held by, which is where it is put down.
                Vector3f shift = new Vector3f(handShape(prop.stack).center()).mul(size * (1.0F - Math.min(1.0F, inside)));
                poseStack.translate(shift.x, shift.y, shift.z);
                float drawn = drawnSize(prop, inside) / Math.max(1.0e-4F, look.shape().longest());
                poseStack.scale(drawn, drawn, drawn);
                look.shape().draw(prop.stack, poseStack, buffers, light, level, 0);
            }
            poseStack.popPose();
            if (prop.stack.getCount() > 1) {
                count(poseStack, buffers, minecraft, at.subtract(camera), Integer.toString(prop.stack.getCount()));
            }
        }
    }

    /** How many the thing is, over it and turned to the eye, lit whatever the light there. */
    private static void count(PoseStack poseStack, MultiBufferSource buffers, Minecraft minecraft, Vec3 at, String text) {
        Font font = minecraft.font;
        poseStack.pushPose();
        poseStack.translate(at.x, at.y + COUNT_OVER, at.z);
        poseStack.mulPose(minecraft.gameRenderer.getMainCamera().rotation());
        // Not mirrored across as on 1.20.1: the camera's rotation turned round since, and a mirrored text faces away and is culled.
        poseStack.scale(COUNT_PIXEL, -COUNT_PIXEL, COUNT_PIXEL);
        font.drawInBatch(text, -font.width(text) / 2.0F, -font.lineHeight, 0xFFFFFF, true, poseStack.last().pose(), buffers,
                Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }

    /** In the fist it is drawn where the hand is this frame, not where the last tick left it. */
    private static Vec3 heldNow(Prop prop, float inside) {
        HandPose pose = Hands.pose(prop.holder);
        if (pose == null) {
            return prop.position;
        }
        return inFist(prop, pose, inside);
    }
}
