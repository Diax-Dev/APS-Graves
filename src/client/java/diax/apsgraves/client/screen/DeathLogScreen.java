package diax.apsgraves.client.screen;

import diax.apsgraves.client.widget.Panel;
import diax.apsgraves.client.widget.PngButton;
import diax.apsgraves.network.LogClaimPayload;
import diax.apsgraves.network.LogEntry;
import diax.apsgraves.network.OpenLogPayload;
import diax.apsgraves.util.Epitaphs;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class DeathLogScreen extends Screen {
    private static final int WIDTH = 220;
    private static final int HEIGHT = 180;
    private static final int ROWS = 5;
    private static final int ROW_HEIGHT = 24;
    private static final int LIST_X = 9;
    private static final int LIST_Y = 34;
    private static final int ROW_WIDTH = 188;

    private List<LogEntry> entries;
    private int colorMask;
    private int selected = -1;
    private int scroll;
    private int left;
    private int top;
    private PngButton claimButton;
    private PngButton copyButton;

    public DeathLogScreen(OpenLogPayload payload) {
        super(Text.translatable("gui.apsgraves.log_title"));
        this.entries = new ArrayList<>(payload.entries());
        this.colorMask = payload.colorMask();
        if (!entries.isEmpty()) selected = 0;
    }

    public void update(OpenLogPayload payload) {
        LogEntry previous = selected >= 0 && selected < entries.size() ? entries.get(selected) : null;
        this.entries = new ArrayList<>(payload.entries());
        this.colorMask = payload.colorMask();
        selected = -1;
        if (previous != null) {
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).id().equals(previous.id())) {
                    selected = i;
                    break;
                }
            }
        }
        if (selected < 0 && !entries.isEmpty()) selected = 0;
        clampScroll();
        refreshButtons();
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        claimButton = addDrawableChild(new PngButton(left + 8, top + 160, 64, Text.translatable("gui.apsgraves.log_claim"), button -> {
            if (selected >= 0 && selected < entries.size()) {
                ClientPlayNetworking.send(new LogClaimPayload(entries.get(selected).id()));
            }
        }));
        copyButton = addDrawableChild(new PngButton(left + 76, top + 160, 64, Text.translatable("gui.apsgraves.log_copy"), button -> {
            if (selected >= 0 && selected < entries.size()) {
                LogEntry entry = entries.get(selected);
                client.keyboard.setClipboard(entry.x() + " " + entry.y() + " " + entry.z());
            }
        }));
        addDrawableChild(new PngButton(left + 144, top + 160, 68, Text.translatable("gui.apsgraves.log_close"), button -> close()));
        refreshButtons();
    }

    private void refreshButtons() {
        if (claimButton == null) return;
        boolean has = selected >= 0 && selected < entries.size();
        claimButton.active = has;
        copyButton.active = has;
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(scroll, Math.max(0, entries.size() - ROWS)));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (verticalAmount != 0) {
            scroll -= (int) Math.signum(verticalAmount);
            clampScroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int index = rowAt(mouseX, mouseY);
            if (index >= 0) {
                selected = index;
                refreshButtons();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private int rowAt(double mouseX, double mouseY) {
        double relX = mouseX - left - LIST_X;
        double relY = mouseY - top - LIST_Y;
        if (relX < 0 || relX >= ROW_WIDTH || relY < 0 || relY >= ROWS * ROW_HEIGHT) return -1;
        int index = scroll + (int) (relY / ROW_HEIGHT);
        return index < entries.size() ? index : -1;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        context.drawTexture(Panel.SHEET, left, top, 0.0F, 0.0F, WIDTH, HEIGHT, 256, 256);
        context.drawText(textRenderer, title, left + 8, top + 6, 0x404040, false);

        int count = 0;
        for (int i = 0; i < 8; i++) {
            boolean lit = (colorMask >> i & 1) != 0;
            if (lit) count++;
            Panel.swatch(context, left + 8 + i * 14, top + 18, i, lit);
        }
        context.drawText(textRenderer, Text.translatable("gui.apsgraves.log_collection", count, 8), left + 124, top + 20, 0x404040, false);

        if (entries.isEmpty()) {
            context.drawCenteredTextWithShadow(textRenderer, Text.translatable("gui.apsgraves.log_empty"), left + WIDTH / 2, top + 88, 0xFFFFFF);
            return;
        }

        for (int i = 0; i < ROWS; i++) {
            int index = scroll + i;
            if (index >= entries.size()) break;
            drawRow(context, entries.get(index), left + LIST_X, top + LIST_Y + i * ROW_HEIGHT, index == selected);
        }

        int track = ROWS * ROW_HEIGHT;
        context.drawTexture(Panel.SHEET, left + 202, top + LIST_Y, 6, track, 232.0F, 32.0F, 6, 16, 256, 256);
        int maxScroll = Math.max(1, entries.size() - ROWS);
        int handleY = entries.size() <= ROWS ? 0 : (track - 16) * scroll / maxScroll;
        context.drawTexture(Panel.SHEET, left + 202, top + LIST_Y + handleY, 224.0F, 32.0F, 6, 16, 256, 256);
    }

    private void drawRow(DrawContext context, LogEntry entry, int x, int y, boolean selectedRow) {
        context.drawTexture(Panel.SHEET, x, y, 0.0F, selectedRow ? 204.0F : 180.0F, ROW_WIDTH, ROW_HEIGHT, 256, 256);
        Panel.swatch(context, x + 5, y + 6, entry.color(), true);
        context.drawText(textRenderer, entry.x() + ", " + entry.y() + ", " + entry.z(), x + 22, y + 4, 0xFFFFFF, true);
        String dimension = entry.dimension().contains(":") ? entry.dimension().substring(entry.dimension().indexOf(':') + 1) : entry.dimension();
        String time = Panel.formatTime(entry.secondsLeft());
        context.drawText(textRenderer, time.isEmpty() ? dimension : dimension + " - " + time, x + 22, y + 14, 0xD0D0D0, false);
        String stacks = entry.stacks() < 0 ? "?" : Text.translatable("gui.apsgraves.log_items", entry.stacks()).getString();
        if (entry.linked()) stacks = "+ " + stacks;
        context.drawText(textRenderer, stacks, x + 164 - textRenderer.getWidth(stacks), y + 8, 0xFFFFA0, true);
        Panel.causeIcon(context, x + 168, y + 4, entry.cause());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int index = rowAt(mouseX, mouseY);
        if (index >= 0) {
            LogEntry entry = entries.get(index);
            List<Text> lines = new ArrayList<>();
            lines.add(Text.translatable("cause.apsgraves." + entry.cause()).formatted(Formatting.YELLOW));
            Text epitaph = Epitaphs.toText(entry.epitaph());
            if (!epitaph.getString().isEmpty()) lines.add(Text.literal("\"").append(epitaph).append("\"").formatted(Formatting.GRAY, Formatting.ITALIC));
            lines.add(Text.literal(entry.dimension()).formatted(Formatting.DARK_GRAY));
            context.drawTooltip(textRenderer, lines, mouseX, mouseY);
        }
    }
}
