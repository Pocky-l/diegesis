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
    public sealed interface ClientPacket extends Packet permits Open, Close, Action, PresenceUpdate, OpenHeld {
    }

    /** Server to client. */
    public sealed interface ServerPacket extends Packet permits Opened, Denied, Closed, StateSync, PresenceRelay, Effect, Stations, HeldPlace,
            OfferHeld {
    }

    public static ClientPacket readClient(RegistryFriendlyByteBuf buf) {
        int id = buf.readByte();
        return switch (id) {
            case 0 -> new Open(buf.readBlockPos());
            case 1 -> new Close();
            case 2 -> new Action(buf.readBlockPos(), StationAction.read(buf));
            case 3 -> new PresenceUpdate(buf.readBlockPos(), Presence.read(buf));
            case 4 -> new OpenHeld(buf.readBlockPos(), com.pockyl.diegesis.impl.HeldFrame.read(buf));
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
            default -> throw new IllegalArgumentException("Unknown server message " + id);
        };
    }

    /** The player used a station block and wants to work at it. */
    public record Open(BlockPos pos) implements ClientPacket {
        @Override
        public int id() {
            return 0;
        }

        @Override
        public void writeBody(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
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
