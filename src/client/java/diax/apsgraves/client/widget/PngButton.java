package diax.apsgraves.client.widget;

import diax.apsgraves.APS_Graves;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

@Environment(EnvType.CLIENT)
public class PngButton extends ButtonWidget {
    private static final Identifier SHEET = Identifier.of(APS_Graves.MOD_ID, "textures/gui/grave.png");
    private static final int U = 176;

    public PngButton(int x, int y, int width, Text message, PressAction onPress) {
        super(x, y, width, 16, message, onPress, DEFAULT_NARRATION_SUPPLIER);
    }

    @Override
    public void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        int v = !active ? 32 : isHovered() ? 16 : 0;
        int half = width / 2;
        context.drawTexture(SHEET, getX(), getY(), U, v, half, 16);
        context.drawTexture(SHEET, getX() + half, getY(), U + 64 - (width - half), v, width - half, 16);
        int color = active ? 0xFFFFFF : 0x808080;
        context.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, getMessage(), getX() + width / 2, getY() + 4, color);
    }
}
