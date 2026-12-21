package diax.apsgraves.network;

import net.minecraft.network.PacketByteBuf;

import java.util.UUID;

public record LogEntry(UUID id, int color, int x, int y, int z, String dimension, int secondsLeft, int stacks, boolean linked, String cause, String epitaph) {
    public void write(PacketByteBuf buf) {
        buf.writeUuid(id);
        buf.writeVarInt(color);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeString(dimension);
        buf.writeInt(secondsLeft);
        buf.writeInt(stacks);
        buf.writeBoolean(linked);
        buf.writeString(cause);
        buf.writeString(epitaph);
    }

    public static LogEntry read(PacketByteBuf buf) {
        return new LogEntry(buf.readUuid(), buf.readVarInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readString(), buf.readInt(), buf.readInt(),
                buf.readBoolean(), buf.readString(), buf.readString());
    }
}
