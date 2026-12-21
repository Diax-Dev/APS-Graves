package diax.apsgraves.client.widget;

import diax.apsgraves.APS_Graves;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

@Environment(EnvType.CLIENT)
public final class Panel {
    public static final Identifier SHEET = Identifier.of(APS_Graves.MOD_ID, "textures/gui/death_log.png");
    public static final Identifier ICONS = Identifier.of(APS_Graves.MOD_ID, "textures/gui/cause_icons.png");
    private static final String[] CAUSES = {"fall", "fire", "drown", "explosion", "mob", "void", "magic", "starve", "player", "other"};

    private Panel() {
    }

    public static void draw(DrawContext context, int x, int y, int w, int h) {
        context.drawTexture(SHEET, x, y, 224.0F, 0.0F, 4, 4, 256, 256);
        context.drawTexture(SHEET, x + w - 4, y, 252.0F, 0.0F, 4, 4, 256, 256);
        context.drawTexture(SHEET, x, y + h - 4, 224.0F, 28.0F, 4, 4, 256, 256);
        context.drawTexture(SHEET, x + w - 4, y + h - 4, 252.0F, 28.0F, 4, 4, 256, 256);
        context.drawTexture(SHEET, x + 4, y, w - 8, 4, 228.0F, 0.0F, 24, 4, 256, 256);
        context.drawTexture(SHEET, x + 4, y + h - 4, w - 8, 4, 228.0F, 28.0F, 24, 4, 256, 256);
        context.drawTexture(SHEET, x, y + 4, 4, h - 8, 224.0F, 4.0F, 4, 24, 256, 256);
        context.drawTexture(SHEET, x + w - 4, y + 4, 4, h - 8, 252.0F, 4.0F, 4, 24, 256, 256);
        context.drawTexture(SHEET, x + 4, y + 4, w - 8, h - 8, 228.0F, 4.0F, 24, 24, 256, 256);
    }

    public static void causeIcon(DrawContext context, int x, int y, String cause) {
        int index = 9;
        for (int i = 0; i < CAUSES.length; i++) {
            if (CAUSES[i].equals(cause)) {
                index = i;
                break;
            }
        }
        context.drawTexture(ICONS, x, y, index * 16.0F, 0.0F, 16, 16, 160, 16);
    }

    public static void swatch(DrawContext context, int x, int y, int color, boolean lit) {
        if (!lit) {
            context.drawTexture(SHEET, x, y, 192.0F, 236.0F, 12, 12, 256, 256);
            return;
        }
        context.drawTexture(SHEET, x, y, 192.0F + (color % 4) * 16, 204.0F + (color / 4) * 16, 12, 12, 256, 256);
    }

    public static String formatTime(int seconds) {
        if (seconds < 0) return "";
        if (seconds < 60) return seconds + "s";
        if (seconds < 3600) return (seconds / 60) + "m";
        if (seconds < 86400) return (seconds / 3600) + "h " + ((seconds % 3600) / 60) + "m";
        return (seconds / 86400) + "d " + ((seconds % 86400) / 3600) + "h";
    }
}
