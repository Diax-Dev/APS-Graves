package diax.apsgraves.network;

import diax.apsgraves.APS_Graves;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

public record GraveInfoPayload(int syncId, String deathMessage, String cause, String epitaph, boolean canNote, List<String> noteNames, List<String> noteTexts) implements CustomPayload {
    public static final CustomPayload.Id<GraveInfoPayload> ID = new CustomPayload.Id<>(Identifier.of(APS_Graves.MOD_ID, "grave_info"));
    public static final PacketCodec<PacketByteBuf, GraveInfoPayload> CODEC = PacketCodec.of(GraveInfoPayload::write, GraveInfoPayload::read);

    private void write(PacketByteBuf buf) {
        buf.writeVarInt(syncId);
        buf.writeString(deathMessage);
        buf.writeString(cause);
        buf.writeString(epitaph);
        buf.writeBoolean(canNote);
        buf.writeVarInt(noteNames.size());
        for (int i = 0; i < noteNames.size(); i++) {
            buf.writeString(noteNames.get(i));
            buf.writeString(noteTexts.get(i));
        }
    }

    private static GraveInfoPayload read(PacketByteBuf buf) {
        int syncId = buf.readVarInt();
        String message = buf.readString();
        String cause = buf.readString();
        String epitaph = buf.readString();
        boolean canNote = buf.readBoolean();
        int size = buf.readVarInt();
        List<String> names = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            names.add(buf.readString());
            texts.add(buf.readString());
        }
        return new GraveInfoPayload(syncId, message, cause, epitaph, canNote, names, texts);
    }

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
