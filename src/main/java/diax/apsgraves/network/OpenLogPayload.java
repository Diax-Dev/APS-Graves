package diax.apsgraves.network;

import diax.apsgraves.APS_Graves;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

public record OpenLogPayload(List<LogEntry> entries, int colorMask) implements CustomPayload {
    public static final CustomPayload.Id<OpenLogPayload> ID = new CustomPayload.Id<>(Identifier.of(APS_Graves.MOD_ID, "open_log"));
    public static final PacketCodec<PacketByteBuf, OpenLogPayload> CODEC = PacketCodec.of(OpenLogPayload::write, OpenLogPayload::read);

    private void write(PacketByteBuf buf) {
        buf.writeVarInt(colorMask);
        buf.writeVarInt(entries.size());
        for (LogEntry entry : entries) entry.write(buf);
    }

    private static OpenLogPayload read(PacketByteBuf buf) {
        int mask = buf.readVarInt();
        int size = buf.readVarInt();
        List<LogEntry> list = new ArrayList<>();
        for (int i = 0; i < size; i++) list.add(LogEntry.read(buf));
        return new OpenLogPayload(list, mask);
    }

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
