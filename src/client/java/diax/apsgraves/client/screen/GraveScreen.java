package diax.apsgraves.client.screen;

import diax.apsgraves.APS_Graves;
import diax.apsgraves.client.ClientConfig;
import diax.apsgraves.client.widget.Panel;
import diax.apsgraves.client.widget.PngButton;
import diax.apsgraves.network.GraveInfoPayload;
import diax.apsgraves.util.Epitaphs;
import diax.apsgraves.screen.GraveScreenHandler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class GraveScreen extends HandledScreen<GraveScreenHandler> {
    private static final Identifier TEXTURE = Identifier.of(APS_Graves.MOD_ID, "textures/gui/grave.png");
    private PngButton xpButton;
    private PngButton previousButton;
    private PngButton nextButton;
    private GraveInfoPayload info;

    public GraveScreen(GraveScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        backgroundWidth = 176;
        backgroundHeight = 240;
        playerInventoryTitleY = 148;
    }

    @Override
    protected void init() {
        super.init();
        addDrawableChild(new PngButton(x + 8, y + 127, 46, Text.translatable("gui.apsgraves.take_all"), button ->
                client.interactionManager.clickButton(handler.syncId, GraveScreenHandler.TAKE_ALL)));
        xpButton = addDrawableChild(new PngButton(x + 56, y + 127, 46, Text.translatable("gui.apsgraves.xp", 0), button ->
                client.interactionManager.clickButton(handler.syncId, GraveScreenHandler.CLAIM_XP)));
        previousButton = addDrawableChild(new PngButton(x + 108, y + 127, 16, Text.literal("<"), button ->
                client.interactionManager.clickButton(handler.syncId, GraveScreenHandler.PREVIOUS_PAGE)));
        nextButton = addDrawableChild(new PngButton(x + 152, y + 127, 16, Text.literal(">"), button ->
                client.interactionManager.clickButton(handler.syncId, GraveScreenHandler.NEXT_PAGE)));
    }

    @Override
    protected void handledScreenTick() {
        super.handledScreenTick();
        int xp = handler.getExperience();
        xpButton.active = xp > 0;
        xpButton.setMessage(Text.translatable("gui.apsgraves.xp", xp));
        boolean paged = handler.getPages() > 1;
        previousButton.visible = paged;
        nextButton.visible = paged;
        previousButton.active = handler.getPage() > 0;
        nextButton.active = handler.getPage() < handler.getPages() - 1;
    }

    @Override
    protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
        context.drawTexture(TEXTURE, x, y, 0, 0, backgroundWidth, backgroundHeight);
        drawInfo(context);
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        super.drawForeground(context, mouseX, mouseY);
        if (handler.getPages() > 1) {
            context.drawCenteredTextWithShadow(textRenderer, Text.translatable("gui.apsgraves.page", handler.getPage() + 1, handler.getPages()), 138, 131, 0xFFFFFF);
        }
        int expiry = handler.getExpiryMinutes();
        int open = handler.getPublicMinutes();
        if (expiry >= 0) {
            context.drawTexture(TEXTURE, 120, 4, 192, 48, 14, 14);
            context.drawText(textRenderer, Text.translatable("gui.apsgraves.minutes", expiry), 136, 8, 0xFF8080, false);
        } else if (open > 0) {
            context.drawTexture(TEXTURE, 120, 4, 192, 48, 14, 14);
            context.drawText(textRenderer, Text.translatable("gui.apsgraves.minutes", open), 136, 8, 0xFFD060, false);
        }
    }

    public void setInfo(GraveInfoPayload payload) {
        this.info = payload;
    }

    private void drawInfo(DrawContext context) {
        if (info == null || !ClientConfig.get().showGraveInfoPanel) return;
        int panelWidth = 118;
        int textWidth = panelWidth - 14;
        int panelX = x + backgroundWidth + 4;
        if (panelX + panelWidth > width) panelX = x - panelWidth - 4;
        if (panelX < 0) return;

        List<OrderedText> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        if (!info.deathMessage().isEmpty()) {
            for (OrderedText line : textRenderer.wrapLines(Text.literal(info.deathMessage()), textWidth)) {
                lines.add(line);
                colors.add(0xFFFFFF);
            }
        }
        Text epitaph = Epitaphs.toText(info.epitaph());
        if (!epitaph.getString().isEmpty()) {
            lines.add(OrderedText.EMPTY);
            colors.add(0xAAAAAA);
            for (OrderedText line : textRenderer.wrapLines(Text.literal("\"").append(epitaph).append("\"").formatted(Formatting.ITALIC), textWidth)) {
                lines.add(line);
                colors.add(0xAAAAAA);
            }
        }
        if (!info.noteNames().isEmpty()) {
            lines.add(OrderedText.EMPTY);
            colors.add(0xFFFFFF);
            lines.add(Text.translatable("gui.apsgraves.notes").formatted(Formatting.UNDERLINE).asOrderedText());
            colors.add(0xFFE9A0);
            for (int i = 0; i < info.noteNames().size(); i++) {
                for (OrderedText line : textRenderer.wrapLines(Text.literal(info.noteNames().get(i) + ": " + info.noteTexts().get(i)), textWidth)) {
                    lines.add(line);
                    colors.add(0xFFE9A0);
                }
            }
        } else if (info.canNote()) {
            lines.add(OrderedText.EMPTY);
            colors.add(0x888888);
            for (OrderedText line : textRenderer.wrapLines(Text.translatable("gui.apsgraves.note_hint"), textWidth)) {
                lines.add(line);
                colors.add(0x888888);
            }
        }

        int panelHeight = 30 + lines.size() * 10 + 6;
        panelHeight = Math.min(panelHeight, backgroundHeight);
        Panel.draw(context, panelX, y, panelWidth, panelHeight);
        Panel.causeIcon(context, panelX + 6, y + 6, info.cause());
        context.drawText(textRenderer, Text.translatable("cause.apsgraves." + info.cause()), panelX + 26, y + 10, 0x404040, false);
        int lineY = y + 28;
        int limit = y + panelHeight - 10;
        for (int i = 0; i < lines.size(); i++) {
            if (lineY > limit) break;
            context.drawText(textRenderer, lines.get(i), panelX + 7, lineY, colors.get(i), false);
            lineY += 10;
        }
    }
}
