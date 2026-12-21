package diax.apsgraves.util;

import diax.apsgraves.block.GraveColor;
import diax.apsgraves.config.GraveConfig;
import net.minecraft.registry.RegistryKey;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public final class MapLinks {
    private static final int[] XAERO_COLORS = {12, 6, 14, 10, 9, 1, 13, 15};

    private MapLinks() {
    }

    public static boolean enabled() {
        GraveConfig config = GraveConfig.get();
        return config.copyCoordsLink || config.mapLinkMode != GraveConfig.MapLink.NONE;
    }

    public static Text build(BlockPos pos, RegistryKey<World> dimension, GraveColor color) {
        GraveConfig config = GraveConfig.get();
        MutableText out = Text.empty();
        if (config.copyCoordsLink) {
            out.append(Text.translatable("message.apsgraves.copy_coords").styled(style -> style
                    .withColor(Formatting.AQUA)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, pos.getX() + " " + pos.getY() + " " + pos.getZ()))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.translatable("message.apsgraves.copy_hover")))));
        }
        GraveConfig.MapLink mode = config.mapLinkMode;
        if (mode == GraveConfig.MapLink.XAERO || mode == GraveConfig.MapLink.BOTH) {
            out.append(Text.literal(" " + xaero(pos, dimension, color)));
        }
        if (mode == GraveConfig.MapLink.JOURNEYMAP || mode == GraveConfig.MapLink.BOTH) {
            out.append(Text.literal(" " + journeyMap(pos, dimension)));
        }
        return out;
    }

    public static String xaero(BlockPos pos, RegistryKey<World> dimension, GraveColor color) {
        int tint = XAERO_COLORS[color == null ? 0 : color.ordinal()];
        return "xaero-waypoint:Grave:G:" + pos.getX() + ":" + pos.getY() + ":" + pos.getZ() + ":" + tint + ":false:0:Internal-" + xaeroDimension(dimension.getValue()) + "-waypoints";
    }

    private static String xaeroDimension(Identifier id) {
        if (World.OVERWORLD.getValue().equals(id)) return "overworld";
        if (World.NETHER.getValue().equals(id)) return "the-nether";
        if (World.END.getValue().equals(id)) return "the-end";
        return "dim%" + id.getNamespace() + "$" + id.getPath();
    }

    public static String journeyMap(BlockPos pos, RegistryKey<World> dimension) {
        Identifier id = dimension.getValue();
        String dim;
        if (World.OVERWORLD.getValue().equals(id)) dim = "0";
        else if (World.NETHER.getValue().equals(id)) dim = "-1";
        else if (World.END.getValue().equals(id)) dim = "1";
        else dim = id.toString();
        return "[name:Grave, x:" + pos.getX() + ", y:" + pos.getY() + ", z:" + pos.getZ() + ", dim:" + dim + "]";
    }
}
