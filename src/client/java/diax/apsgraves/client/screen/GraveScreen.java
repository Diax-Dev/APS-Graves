package diax.apsgraves.client.screen;

import diax.apsgraves.APS_Graves;
import diax.apsgraves.client.widget.PngButton;
import diax.apsgraves.screen.GraveScreenHandler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

@Environment(EnvType.CLIENT)
public class GraveScreen extends HandledScreen<GraveScreenHandler> {
    private static final Identifier TEXTURE = Identifier.of(APS_Graves.MOD_ID, "textures/gui/grave.png");
    private PngButton xpButton;
    private PngButton previousButton;
    private PngButton nextButton;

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

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);
        drawMouseoverTooltip(context, mouseX, mouseY);
    }
}
