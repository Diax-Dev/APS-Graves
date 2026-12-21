package diax.apsgraves.network;

import diax.apsgraves.APS_Graves;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

import java.util.UUID;

public record LogClaimPayload(UUID id) implements CustomPayload {
    public static final CustomPayload.Id<LogClaimPayload> ID = new CustomPayload.Id<>(Identifier.of(APS_Graves.MOD_ID, "log_claim"));
    public static final PacketCodec<PacketByteBuf, LogClaimPayload> CODEC = PacketCodec.of(LogClaimPayload::write, LogClaimPayload::read);

    private void write(PacketByteBuf buf) {
        buf.writeUuid(id);
    }

    private static LogClaimPayload read(PacketByteBuf buf) {
        return new LogClaimPayload(buf.readUuid());
    }

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
