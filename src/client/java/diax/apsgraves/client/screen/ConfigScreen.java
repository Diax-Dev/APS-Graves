package diax.apsgraves.client.screen;

import diax.apsgraves.client.ClientConfig;
import diax.apsgraves.client.widget.Panel;
import diax.apsgraves.client.widget.PngButton;
import diax.apsgraves.config.GraveConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class ConfigScreen extends Screen {
    private static final int WIDTH = 300;
    private static final int ROW_HEIGHT = 22;

    private record Row(String label, ClickableWidget widget) {
    }

    private final Screen parent;
    private final List<Row> rows = new ArrayList<>();
    private boolean serverTab;
    private int scroll;
    private int left;
    private int top;
    private int height2;
    private int listTop;
    private int visibleRows;

    public ConfigScreen(Screen parent) {
        super(Text.translatable("gui.apsgraves.config_title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        rows.clear();
        left = (width - WIDTH) / 2;
        height2 = Math.min(height - 20, 240);
        top = (height - height2) / 2;
        listTop = top + 52;
        visibleRows = Math.max(1, (height2 - 52 - 28) / ROW_HEIGHT);

        PngButton clientTab = addDrawableChild(new PngButton(left + 10, top + 8, 70, Text.translatable("gui.apsgraves.config_client"), button -> switchTab(false)));
        PngButton serverButton = addDrawableChild(new PngButton(left + 84, top + 8, 70, Text.translatable("gui.apsgraves.config_server"), button -> switchTab(true)));
        clientTab.active = serverTab;
        serverButton.active = !serverTab;
        addDrawableChild(new PngButton(left + WIDTH / 2 - 40, top + height2 - 22, 80, Text.translatable("gui.apsgraves.config_done"), button -> close()));

        Object target = serverTab ? GraveConfig.get() : ClientConfig.get();
        for (Field field : target.getClass().getFields()) {
            if (Modifier.isStatic(field.getModifiers()) || Modifier.isFinal(field.getModifiers()) || field.getName().equals("version")) continue;
            ClickableWidget widget = createWidget(target, field);
            if (widget == null) continue;
            addDrawableChild(widget);
            rows.add(new Row(prettify(field.getName()), widget));
        }
        clampScroll();
        layoutRows();
    }

    private void switchTab(boolean server) {
        serverTab = server;
        scroll = 0;
        clearChildren();
        init();
    }

    private static String prettify(String name) {
        String spaced = name.replaceAll("([a-z0-9])([A-Z])", "$1 $2");
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }

    private ClickableWidget createWidget(Object target, Field field) {
        Class<?> type = field.getType();
        try {
            if (type == boolean.class) {
                return new PngButton(0, 0, 76, state(field.getBoolean(target)), b -> {
                    try {
                        boolean value = !field.getBoolean(target);
                        field.setBoolean(target, value);
                        b.setMessage(state(value));
                    } catch (IllegalAccessException ignored) {
                    }
                });
            }
            if (type.isEnum()) {
                Object[] constants = type.getEnumConstants();
                return new PngButton(0, 0, 76, Text.literal(String.valueOf(field.get(target))), b -> {
                    try {
                        Object current = field.get(target);
                        int next = 0;
                        for (int i = 0; i < constants.length; i++) {
                            if (constants[i] == current) next = (i + 1) % constants.length;
                        }
                        field.set(target, constants[next]);
                        b.setMessage(Text.literal(String.valueOf(constants[next])));
                    } catch (IllegalAccessException ignored) {
                    }
                });
            }
            if (type == int.class || type == float.class || type == double.class || type == long.class) {
                TextFieldWidget input = new TextFieldWidget(textRenderer, 0, 0, 76, 16, Text.literal(field.getName()));
                input.setText(String.valueOf(field.get(target)));
                input.setChangedListener(text -> {
                    try {
                        if (type == int.class) field.setInt(target, Integer.parseInt(text.trim()));
                        else if (type == long.class) field.setLong(target, Long.parseLong(text.trim()));
                        else if (type == float.class) field.setFloat(target, Float.parseFloat(text.trim()));
                        else field.setDouble(target, Double.parseDouble(text.trim()));
                    } catch (Exception ignored) {
                    }
                });
                return input;
            }
        } catch (IllegalAccessException ignored) {
        }
        return null;
    }

    private static Text state(boolean value) {
        return Text.translatable(value ? "gui.apsgraves.config_on" : "gui.apsgraves.config_off");
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(scroll, Math.max(0, rows.size() - visibleRows)));
    }

    private void layoutRows() {
        for (int i = 0; i < rows.size(); i++) {
            ClickableWidget widget = rows.get(i).widget();
            boolean shown = i >= scroll && i < scroll + visibleRows;
            widget.visible = shown;
            widget.setX(left + WIDTH - 86);
            widget.setY(listTop + (i - scroll) * ROW_HEIGHT);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (verticalAmount != 0) {
            scroll -= (int) Math.signum(verticalAmount);
            clampScroll();
            layoutRows();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        Panel.draw(context, left, top, WIDTH, height2);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        if (serverTab) {
            context.drawText(textRenderer, Text.translatable("gui.apsgraves.config_server_note"), left + 10, top + 30, 0x6B2B2B, false);
        } else {
            context.drawText(textRenderer, title, left + 10, top + 30, 0x404040, false);
        }
        for (int i = scroll; i < Math.min(rows.size(), scroll + visibleRows); i++) {
            context.drawText(textRenderer, rows.get(i).label(), left + 10, listTop + (i - scroll) * ROW_HEIGHT + 4, 0x202020, false);
        }
    }

    @Override
    public void close() {
        GraveConfig.save();
        GraveConfig.load();
        ClientConfig.save();
        ClientConfig.load();
        client.setScreen(parent);
    }
}
