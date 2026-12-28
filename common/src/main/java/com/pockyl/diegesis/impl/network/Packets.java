package com.pockyl.diegesis.impl.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import com.pockyl.diegesis.impl.action.StationAction;

import java.util.Objects;
import java.util.UUID;

/**
 * Every message of the library. All travel in two payloads, one per direction ({@link DiegesisNetwork.ToServer},
 * {@link DiegesisNetwork.ToClient}); the first byte names the message. Optional on both sides: a client without the library never gets them, a server without it never answers, and
 * then blocks keep their vanilla behaviour.
 */
public final class Packets {
    /** A list of ids: a VarInt count, then each as a string (what FriendlyByteBuf's list methods wrote before Minecraft 26.x). */
    private static final StreamCodec<io.netty.buffer.ByteBuf, java.util.List<Identifier>> IDENTIFIERS =
            Identifier.STREAM_CODEC.apply(ByteBufCodecs.list());

    private Packets() {
    }

    public sealed interface Packet permits ClientPacket, ServerPacket {
        int id();

        void writeBody(RegistryFriendlyByteBuf buf);

        default void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(id());
            writeBody(buf);
        }
    }

    /** Client to server. */
    public sealed interface ClientPacket extends Packet permits Open, Close, Action, PresenceUpdate, OpenHeld, Hello, BodyUpdate,
            DropAt, Join, Leave, OpenEntity, HoldEntity, EntityCue, OpenOnHand {
    }

    /** Server to client. */
    public sealed interface ServerPacket extends Packet permits Opened, Denied, Closed, StateSync, PresenceRelay, Effect, Stations, HeldPlace,
            OfferHeld, BodyRelay, Features, EntityPlace, OfferEntity, EntityCueRelay {
    }

    public static ClientPacket readClient(RegistryFriendlyByteBuf buf) {
        int id = buf.readByte();
        return switch (id) {
            // An older client sends no side.
            case 0 -> new Open(buf.readBlockPos(), buf.isReadable() ? Direction.from2DDataValue(buf.readByte()) : null);
            case 1 -> new Close();
            case 2 -> new Action(buf.readBlockPos(), StationAction.read(buf));
            case 3 -> new PresenceUpdate(buf.readBlockPos(), Presence.read(buf));
            case 4 -> new OpenHeld(buf.readBlockPos(), com.pockyl.diegesis.impl.HeldFrame.read(buf));
            case 5 -> new Hello(buf.readVarInt());
            case 7 -> new DropAt(buf.readVarInt(), buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble());
            case 8 -> new Join(buf.readBlockPos());
            case 9 -> new Leave(buf.readBlockPos());
            case 10 -> new OpenEntity(buf.readBlockPos(), buf.readIdentifier(), buf.readVarInt());
            case 11 -> new HoldEntity(buf.readVarInt(), buf.readIdentifier(), buf.readFloat(), buf.readBoolean());
            case 12 -> new EntityCue(buf.readVarInt(), Objects.requireNonNullElseGet(buf.readNbt(), CompoundTag::new));
            case 13 -> new OpenOnHand(buf.readBlockPos(), com.pockyl.diegesis.impl.HeldFrame.read(buf), buf.readBoolean(), buf.readBoolean());
            case 6 -> new BodyUpdate(buf.readBlockPos(), Direction.from3DDataValue(buf.readByte()), buf.readByte(), BodyState.read(buf));
            default -> throw new IllegalArgumentException("Unknown client message " + id);
        };
    }

    public static ServerPacket readServer(RegistryFriendlyByteBuf buf) {
        int id = buf.readByte();
        return switch (id) {
            case 10 -> new Opened(buf.readBlockPos(), buf.readIdentifier(), buf.readEnum(Direction.class), buf.readByteArray(),
                    buf.readUtf());
            case 11 -> new Denied(buf.readBlockPos());
            case 12 -> new Closed(buf.readBlockPos());
            case 13 -> new StateSync(buf.readBlockPos(), buf.readIdentifier(), buf.readEnum(Direction.class), buf.readBoolean(),
                    buf.readByteArray());
            case 14 -> new PresenceRelay(buf.readBlockPos(), buf.readUUID(), Presence.read(buf));
            case 15 -> new Effect(buf.readBlockPos(), buf.readIdentifier(), buf.readUtf(64),
                    Objects.requireNonNullElseGet(buf.readNbt(), CompoundTag::new));
            case 16 -> new Stations(IDENTIFIERS.decode(buf));
            case 17 -> new HeldPlace(buf.readBlockPos(), buf.readIdentifier(), com.pockyl.diegesis.impl.HeldFrame.read(buf));
            case 18 -> new OfferHeld(buf.readBoolean() ? net.minecraft.world.InteractionHand.OFF_HAND
                    : net.minecraft.world.InteractionHand.MAIN_HAND);
            case 19 -> new BodyRelay(buf.readBlockPos(), buf.readUUID(), Direction.from3DDataValue(buf.readByte()), buf.readByte(),
                    BodyState.read(buf));
            case 20 -> new Features(buf.readVarInt());
            case 21 -> new EntityPlace(buf.readBlockPos(), buf.readIdentifier(), com.pockyl.diegesis.impl.EntityFrame.read(buf));
            case 22 -> new OfferEntity(buf.readVarInt(), buf.readIdentifier());
            case 23 -> new EntityCueRelay(buf.readVarInt(), Objects.requireNonNullElseGet(buf.readNbt(), CompoundTag::new));
            default -> throw new IllegalArgumentException("Unknown server message " + id);
        };
    }

    /**
     * The player used a station block and wants to work at it. {@code side}: the side of the block they work from when they go over
     * from a neighbour, null for where they stand. It comes last: an older server leaves it unread.
     */
    public record Open(BlockPos pos, @org.jetbrains.annotations.Nullable Direction side) implements ClientPacket {
        public Open(BlockPos pos) {
            this(pos, null);
        }

        @Override
        public int id() {
            return 0;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            if (side != null) {
                buf.writeByte(side.get2DDataValue());
            }
        }
    }

    /**
     * The player used a held station's item and wants its scene where {@code frame} puts it, keyed at {@code pos} (a cell
     * in front of their face that no other station uses). The frame's holder is ignored: it is the sender.
     */
    public record OpenHeld(BlockPos pos, com.pockyl.diegesis.impl.HeldFrame frame) implements ClientPacket {
        @Override
        public int id() {
            return 4;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            frame.write(buf);
        }
    }

    /**
     * The part of the protocol that is a held station on a tracked hand ({@link OpenOnHand}); a bit beside
     * {@link #FEATURE_ENTITY}.
     */
    public static final int FEATURE_ON_HAND = 32;

    /**
     * As {@link OpenHeld}, by a player with tracked hands. Sent only to a server that named {@link #FEATURE_ON_HAND}; another one
     * gets {@link OpenHeld} and ends the station when the player walks off from where they opened it.
     *
     * @param rides   the scene rides on the hand: they may walk about with it, and nobody else is shown it (they see the item in
     *                the hand)
     * @param gesture opened by a gesture of a mod's own, no use of the item: whether the player sneaks does not matter
     */
    public record OpenOnHand(BlockPos pos, com.pockyl.diegesis.impl.HeldFrame frame, boolean rides, boolean gesture) implements ClientPacket {
        @Override
        public int id() {
            return 13;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            frame.write(buf);
            buf.writeBoolean(rides);
            buf.writeBoolean(gesture);
        }
    }

    /** The player left the station. */
    public record Close() implements ClientPacket {
        @Override
        public int id() {
            return 1;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
        }
    }

    public record Action(BlockPos pos, StationAction action) implements ClientPacket {
        @Override
        public int id() {
            return 2;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            action.write(buf);
        }
    }

    public record PresenceUpdate(BlockPos pos, Presence presence) implements ClientPacket {
        @Override
        public int id() {
            return 3;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            presence.write(buf);
        }
    }

    /** The server accepted the player at the station; {@code state} is the full state. */
    public record Opened(BlockPos pos, Identifier type, Direction facing, byte[] state, String seat) implements ServerPacket {
        @Override
        public int id() {
            return 10;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeIdentifier(type);
            buf.writeEnum(facing);
            buf.writeByteArray(state);
            buf.writeUtf(seat);
        }
    }

    /** The server refused (too far, busy, block changed); the client flies the camera back. */
    public record Denied(BlockPos pos) implements ServerPacket {
        @Override
        public int id() {
            return 11;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
        }
    }

    /** The server ended the player's use (walked away, block broken, closed by code). */
    public record Closed(BlockPos pos) implements ServerPacket {
        @Override
        public int id() {
            return 12;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
        }
    }

    /** State of a station in use, to its users and the players around it; {@code full} replaces, otherwise changes. */
    public record StateSync(BlockPos pos, Identifier type, Direction facing, boolean full, byte[] data) implements ServerPacket {
        @Override
        public int id() {
            return 13;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeIdentifier(type);
            buf.writeEnum(facing);
            buf.writeBoolean(full);
            buf.writeByteArray(data);
        }
    }

    /** What another player at the station holds. */
    public record PresenceRelay(BlockPos pos, UUID player, Presence presence) implements ServerPacket {
        @Override
        public int id() {
            return 14;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeUUID(player);
            presence.write(buf);
        }
    }

    public record Effect(BlockPos pos, Identifier effect, String node, CompoundTag data) implements ServerPacket {
        @Override
        public int id() {
            return 15;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeIdentifier(effect);
            buf.writeUtf(node, 64);
            buf.writeNbt(data);
        }
    }

    /**
     * The station types the server has, sent when a player joins: the client opens only those, and a block whose addon the server
     * lacks keeps its own use (a menu) instead of a station the server would deny.
     */
    public record Stations(java.util.List<Identifier> types) implements ServerPacket {
        @Override
        public int id() {
            return 16;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            IDENTIFIERS.encode(buf, types);
        }
    }

    /**
     * The parts of the protocol added since ({@link BodyState#FEATURE}), a bit each, sent after {@link Stations}: a client sends
     * what belongs to one only to a server that names it, and answers with its own ({@link Hello}), so two versions of the
     * library still play together. A message of its own: the game drops a connection whose message is longer than its reader
     * expects, while a client of before skips a message it does not know.
     */
    public record Features(int features) implements ServerPacket {
        @Override
        public int id() {
            return 20;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(features);
        }
    }

    /**
     * The client's answer to {@link Features} of a server that named some: the ones this client has, so the server sends it
     * only messages it can read.
     */
    public record Hello(int features) implements ClientPacket {
        @Override
        public int id() {
            return 5;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(features);
        }
    }

    /** The part of the protocol that is {@link Join} and {@link Leave}; a bit beside {@link BodyState#FEATURE}. */
    public static final int FEATURE_MANY = 8;

    /**
     * The player wants to work at the station at {@code pos} as well, keeping those they work at open (tracked hands at stations
     * side by side). Sent only to a server that named {@link #FEATURE_MANY}; the answer is {@link Opened} or {@link Denied}.
     */
    public record Join(BlockPos pos) implements ClientPacket {
        @Override
        public int id() {
            return 8;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
        }
    }

    /** The player left the station at {@code pos} only; sent only to a server that named {@link #FEATURE_MANY}. */
    public record Leave(BlockPos pos) implements ClientPacket {
        @Override
        public int id() {
            return 9;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
        }
    }

    /**
     * The part of the protocol that is entity stations ({@link OpenEntity}, {@link EntityPlace}, {@link OfferEntity}); a bit beside
     * {@link BodyState#FEATURE}. A client without it is told nothing of entity stations.
     */
    public static final int FEATURE_ENTITY = 16;

    /**
     * The player used an entity and wants to work at its station {@code type}, keyed at {@code pos} (the cell it stands in, or
     * the nearest one no other station uses). Sent only to a server that named {@link #FEATURE_ENTITY}; the answer is
     * {@link EntityPlace} and {@link Opened}, or {@link Denied}.
     */
    public record OpenEntity(BlockPos pos, Identifier type, int entity) implements ClientPacket {
        @Override
        public int id() {
            return 10;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeIdentifier(type);
            buf.writeVarInt(entity);
        }
    }

    /**
     * Where the entity station keyed at {@code pos} is and at which entity: sent to each player before the first state of that
     * station they get ({@link Opened} or a full {@link StateSync}).
     */
    public record EntityPlace(BlockPos pos, Identifier type, com.pockyl.diegesis.impl.EntityFrame frame) implements ServerPacket {
        @Override
        public int id() {
            return 21;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeIdentifier(type);
            frame.write(buf);
        }
    }

    /**
     * Server code asks the client to open the entity station {@code type} at {@code entity} ({@code Diegesis.openEntity}): the
     * client flies its camera there and asks back with {@link OpenEntity}.
     */
    public record OfferEntity(int entity, Identifier type) implements ServerPacket {
        @Override
        public int id() {
            return 22;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeIdentifier(type);
        }
    }

    /**
     * The player works at the client-only entity station {@code type} at {@code entity} and asks the server to hold it still,
     * its body at {@code bodyYaw} ({@code hold}), or lets it go. Sent only to a server that named {@link #FEATURE_ENTITY}.
     */
    public record HoldEntity(int entity, Identifier type, float bodyYaw, boolean hold) implements ClientPacket {
        @Override
        public int id() {
            return 11;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeIdentifier(type);
            buf.writeFloat(bodyYaw);
            buf.writeBoolean(hold);
        }
    }

    /**
     * Something the player's station showed at {@code entity} (its sound, an event, a gesture of its model; an effect step and
     * what it needs) for the server to pass on to the players around ({@link EntityCueRelay}). Sent only to a server that
     * named {@link #FEATURE_ENTITY}.
     */
    public record EntityCue(int entity, CompoundTag cue) implements ClientPacket {
        @Override
        public int id() {
            return 12;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeNbt(cue);
        }

        /** The most a cue may take on the wire, in bytes. */
        public static final int MAX_BYTES = 2048;

        /** How many bytes the cue takes on the wire. */
        public static int sizeOf(CompoundTag cue) {
            FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            try {
                buf.writeNbt(cue);
                return buf.writerIndex();
            } finally {
                buf.release();
            }
        }
    }

    /** Another player's {@link EntityCue}: played at the entity by the clients that see it. */
    public record EntityCueRelay(int entity, CompoundTag cue) implements ServerPacket {
        @Override
        public int id() {
            return 23;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeNbt(cue);
        }
    }

    /** The part of the protocol that is {@link DropAt}; a bit beside {@link BodyState#FEATURE}. */
    public static final int FEATURE_DROP = 2;

    /**
     * Items of the sender's inventory slot that came to lie in the world where their tracked hand threw them: {@code count} of
     * the stack leave it and lie at that place as a dropped item. Sent only to a server that named {@link #FEATURE_DROP}.
     */
    public record DropAt(int slot, int count, double x, double y, double z) implements ClientPacket {
        @Override
        public int id() {
            return 7;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(slot);
            buf.writeVarInt(count);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
        }
    }

    /**
     * What the sender's own model does at the station it works at. {@code facing} and {@code turn} (whole degrees) are how the
     * scene stands on the sender's client: the players around need them for a station the server knows nothing of (one over
     * a block's own menu, or one that lives on the client), whose scene turns to whoever opened it.
     */
    public record BodyUpdate(BlockPos pos, Direction facing, int turn, BodyState body) implements ClientPacket {
        public BodyUpdate(BlockPos pos, BodyState body) {
            this(pos, Direction.NORTH, 0, body);
        }

        @Override
        public int id() {
            return 6;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeByte(facing.get3DDataValue());
            buf.writeByte(turn);
            body.write(buf);
        }
    }

    /** What another player's model does at the station; {@code facing} and {@code turn} as in {@link BodyUpdate}. */
    public record BodyRelay(BlockPos pos, UUID player, Direction facing, int turn, BodyState body) implements ServerPacket {
        public BodyRelay(BlockPos pos, UUID player, BodyState body) {
            this(pos, player, Direction.NORTH, 0, body);
        }

        @Override
        public int id() {
            return 19;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeUUID(player);
            buf.writeByte(facing.get3DDataValue());
            buf.writeByte(turn);
            body.write(buf);
        }
    }

    /**
     * Where the held station keyed at {@code pos} is and who holds it: sent to each player before the first state of that
     * station they get ({@link Opened} or a full {@link StateSync}).
     */
    public record HeldPlace(BlockPos pos, Identifier type, com.pockyl.diegesis.impl.HeldFrame frame) implements ServerPacket {
        @Override
        public int id() {
            return 17;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeIdentifier(type);
            frame.write(buf);
        }
    }

    /**
     * Server code asks the client to open the held station of the stack in {@code hand} ({@code Diegesis.openHeld}): only the
     * client knows the scene, so it places it and asks back with {@link OpenHeld}.
     */
    public record OfferHeld(net.minecraft.world.InteractionHand hand) implements ServerPacket {
        @Override
        public int id() {
            return 18;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBoolean(hand == net.minecraft.world.InteractionHand.OFF_HAND);
        }
    }
}
