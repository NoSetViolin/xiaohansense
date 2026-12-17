/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.screens.settings;

import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WidgetScreen;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.renderer.MenuWindowPosition;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.gui.themes.meteor.widgets.pressable.WThemeModeButton;
import meteordevelopment.meteorclient.gui.utils.Cell;
import meteordevelopment.meteorclient.gui.widgets.WQuad;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.containers.WView;
import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;
import meteordevelopment.meteorclient.gui.widgets.containers.WTable;
import meteordevelopment.meteorclient.gui.widgets.input.WIntEdit;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.gui.widgets.pressable.WCheckbox;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.utils.misc.NbtUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import static meteordevelopment.meteorclient.MeteorClient.mc;
import static meteordevelopment.meteorclient.utils.Utils.getWindowWidth;
import static meteordevelopment.meteorclient.utils.Utils.getWindowHeight;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;

public class ColorSettingScreen extends WidgetScreen {
    private static final Color[] HUE_COLORS = {new Color(255, 0, 0), new Color(255, 255, 0), new Color(0, 255, 0), new Color(0, 255, 255), new Color(0, 0, 255), new Color(255, 0, 255), new Color(255, 0, 0)};
    private static final Color WHITE = new Color(255, 255, 255);
    private static final Color BLACK = new Color(0, 0, 0);
    private static final Color CLEAR_BLACK = new Color(0, 0, 0, 0);
    private static final Color CHECKER_DARK = new Color(120, 120, 120);
    private static final Color CHECKER_LIGHT = new Color(175, 175, 175);

    public Runnable action;

    private final Setting<SettingColor> setting;

    private WQuad displayQuad;

    private WBrightnessQuad brightnessQuad;
    private WHueQuad hueQuad;

    private WIntEdit rItb, gItb, bItb, aItb;
    private WCheckbox rainbow;
    private WTextBox hex;
    private WView content;
    private WColorPanel panel;
    private double previousScale = -1;

    public ColorSettingScreen(GuiTheme theme, Setting<SettingColor> setting) {
        super(theme, "Select Color");

        this.setting = setting;
        animProgress = 0;
    }

    @Override
    public void initWidgets() {
        panel = super.add(new WColorPanel()).widget();
    }

    @Override
    public <W extends WWidget> Cell<W> add(W widget) {
        return content.add(widget);
    }

    @Override
    public void renderCustom(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        double scale = theme.scale(1);
        if (scale != previousScale) {
            previousScale = scale;
            invalidate();
            if (parent instanceof WidgetScreen screen) screen.invalidate();
        }
        super.renderCustom(graphics, mouseX, mouseY, delta);
    }

    @Override
    protected boolean rendersParent() {
        return parent instanceof WidgetScreen;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        double scale = mc.getWindow().getGuiScale();
        if (panel != null && !panel.isOver(click.x() * scale, click.y() * scale)) {
            if (click.button() == MOUSE_BUTTON_LEFT) onClose();
            return true;
        }
        super.mouseClicked(click, doubled);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        return true;
    }

    @Override
    public void resize(int width, int height) {
        super.resize(width, height);
        if (parent instanceof WidgetScreen screen) screen.invalidate();
    }

    private void initContent() {
        // Top
        displayQuad = add(new WColorPreview()).expandX().widget();

        brightnessQuad = add(new WBrightnessQuad()).expandX().widget();

        hueQuad = add(new WHueQuad()).expandX().widget();

        // RGBA
        WTable rgbaTable = add(theme.table()).expandX().widget();

        rgbaTable.add(theme.label("R:"));
        rItb = rgbaTable.add(theme.intEdit(setting.get().r, 0, 255, 0, 255, true)).expandX().widget();
        rItb.action = this::rgbaChanged;

        rgbaTable.add(theme.label("G:"));
        gItb = rgbaTable.add(theme.intEdit(setting.get().g, 0, 255, 0, 255, true)).expandX().widget();
        gItb.action = this::rgbaChanged;
        rgbaTable.row();

        rgbaTable.add(theme.label("B:"));
        bItb = rgbaTable.add(theme.intEdit(setting.get().b, 0, 255, 0, 255, true)).expandX().widget();
        bItb.action = this::rgbaChanged;

        rgbaTable.add(theme.label("A:"));
        aItb = rgbaTable.add(theme.intEdit(setting.get().a, 0, 255, 0, 255, true)).expandX().widget();
        aItb.action = this::rgbaChanged;

        WHorizontalList hexRow = add(theme.horizontalList()).expandX().widget();
        hexRow.add(theme.label("HEX")).padRight(8);
        hex = hexRow.add(theme.textBox(hexValue(), "#RRGGBBAA")).expandX().widget();
        hex.tooltip = "Hex color: #RRGGBB or #RRGGBBAA";
        hex.action = () -> {
            String value = hex.get().trim();
            if (value.matches("#?[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")) {
                SettingColor parsed = parseHex(value.startsWith("#") ? value : "#" + value);
                if (parsed != null) {
                    parsed.rainbow = setting.get().rainbow;
                    setting.set(parsed);
                    setFromSetting();
                    callAction();
                }
            }
        };
        hex.actionOnUnfocused = () -> hex.set(hexValue());

        // Rainbow
        WHorizontalList rainbowList = add(theme.horizontalList()).expandX().widget();
        rainbowList.add(theme.label("Rainbow: "));
        rainbow = theme.checkbox(setting.get().rainbow);
        rainbow.action = () -> {
            setting.get().rainbow = rainbow.checked;
            setting.onChanged();
            callAction();
        };
        rainbowList.add(rainbow).expandCellX().right();

        // Bottom
        WHorizontalList bottomList = add(theme.horizontalList()).expandX().widget();

        WButton backButton = bottomList.add(theme.button("Done")).expandX().widget();
        backButton.action = this::onClose;

        WButton copyButton = bottomList.add(theme.button(GuiRenderer.COPY)).widget();
        copyButton.action = this::toClipboard;
        copyButton.tooltip = "Copy config";

        WButton pasteButton = bottomList.add(theme.button(GuiRenderer.PASTE)).widget();
        pasteButton.action = this::fromClipboard;
        pasteButton.tooltip = "Paste config";

        WButton resetButton = bottomList.add(theme.button(GuiRenderer.RESET)).widget();
        resetButton.action = () -> {
            setting.reset();
            setFromSetting();
            callAction();
        };
        resetButton.tooltip = "Reset";

        hueQuad.calculateFromSetting(false);
        brightnessQuad.calculateFromColor(setting.get(), false);
    }

    private void setFromSetting() {
        SettingColor c = setting.get();

        if (c.r != rItb.get()) rItb.set(c.r);
        if (c.g != gItb.get()) gItb.set(c.g);
        if (c.b != bItb.get()) bItb.set(c.b);
        if (c.a != aItb.get()) aItb.set(c.a);
        rainbow.checked = c.rainbow;

        displayQuad.color.set(setting.get());
        hueQuad.calculateFromSetting(true);
        brightnessQuad.calculateFromColor(setting.get(), true);
        if (hex != null && !hex.isFocused()) hex.set(hexValue());
    }

    private void callAction() {
        if (hex != null && !hex.isFocused()) hex.set(hexValue());
        if (action != null) action.run();
    }

    private String hexValue() {
        SettingColor c = setting.get();
        return String.format("#%02X%02X%02X%02X", c.r, c.g, c.b, c.a);
    }

    private final class WColorPanel extends WContainer {
        private WButton close;
        private WThemeModeButton mode;

        @Override public void init() {
            content = add(theme.view()).widget();
            content.spacing = 10;
            content.scrollOnlyWhenMouseOver = true;
            close = add(theme.button("×")).widget();
            close.tooltip = "Close color picker";
            close.action = ColorSettingScreen.this::onClose;
            mode = add(new WThemeModeButton()).widget();
            initContent();
        }

        @Override public void calculateSize() {
            content.maxHeight = Math.max(1, theme.scale(552 - 86));
            super.calculateSize();
        }

        @Override protected void onCalculateSize() {
            width = Math.min(theme.scale(430), Math.max(1, getWindowWidth() - theme.scale(24)));
            height = Math.min(theme.scale(552), Math.max(1, getWindowHeight() - theme.scale(24)));
        }

        @Override protected void onCalculateWidgetPositions() {
            var menu = MenuWindowPosition.place(theme.scale(NeverloseUi.DESIGN_WIDTH), theme.scale(NeverloseUi.DESIGN_HEIGHT));
            x = Math.clamp(menu.x() + theme.scale((NeverloseUi.DESIGN_WIDTH + 192) / 2.0) - width / 2,
                0, Math.max(0, getWindowWidth() - width));
            y = Math.clamp(menu.y() + theme.scale(NeverloseUi.DESIGN_HEIGHT) / 2 - height / 2,
                0, Math.max(0, getWindowHeight() - height));
            content.x = x + theme.scale(20);
            content.y = y + theme.scale(70);
            content.width = width - theme.scale(40);
            content.height = Math.min(content.height, height - theme.scale(86));
            close.x = x + width - theme.scale(20) - close.width;
            close.y = y + theme.scale(18);
            mode.x = close.x - theme.scale(10) - mode.width;
            mode.y = y + theme.scale(16);
        }

        @Override protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            var menu = MenuWindowPosition.place(theme.scale(NeverloseUi.DESIGN_WIDTH), theme.scale(NeverloseUi.DESIGN_HEIGHT));
            renderer.roundedQuad(menu.x(), menu.y(), theme.scale(NeverloseUi.DESIGN_WIDTH), theme.scale(NeverloseUi.DESIGN_HEIGHT),
                theme.scale(12), new Color(0, 0, 0, 70));
            if (NeverloseUi.effects(theme)) renderer.windowShadow(x, y + theme.scale(4), width, height, theme.scale(18),
                theme.scale(16), new Color(0, 0, 0, 110));
            NeverloseUi.glass(renderer, theme, x, y, width, height, theme.scale(18),
                NeverloseUi.cardSurface(theme), NeverloseUi.border(theme), 1);
            renderer.textScaled("Color", x + theme.scale(20), y + theme.scale(15), NeverloseUi.text(theme), 1.2);
            renderer.textScaled(NeverloseUi.fit(theme, setting.title, width - theme.scale(150), .8),
                x + theme.scale(20), y + theme.scale(40), NeverloseUi.muted(theme), .8);
            renderer.quad(x + theme.scale(20), y + theme.scale(59), width - theme.scale(40),
                Math.max(1, theme.scale(.75)), NeverloseUi.separator(theme));
        }
    }

    private final class WColorPreview extends WQuad {
        WColorPreview() { super(new Color(setting.get())); }
        @Override protected void onCalculateSize() { width = theme.scale(100); height = theme.scale(24); }
        @Override protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            double tile = Math.max(1, theme.scale(6));
            renderer.scissorStart(x, y, width, height);
            for (int row = 0; row < Math.ceil(height / tile); row++) {
                for (int column = 0; column < Math.ceil(width / tile); column++) {
                    renderer.quad(x + column * tile, y + row * tile, tile, tile,
                        (row + column) % 2 == 0 ? CHECKER_DARK : CHECKER_LIGHT);
                }
            }
            renderer.quad(x, y, width, height, color);
            renderer.scissorEnd();
            NeverloseUi.outline(renderer, theme, x, y, width, height, 0, NeverloseUi.border(theme));
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (setting.get().rainbow) setFromSetting();
    }

    private void rgbaChanged() {
        Color c = setting.get();

        c.r = rItb.get();
        c.g = gItb.get();
        c.b = bItb.get();
        c.a = aItb.get();

        c.validate();

        if (c.r != rItb.get()) rItb.set(c.r);
        if (c.g != gItb.get()) gItb.set(c.g);
        if (c.b != bItb.get()) bItb.set(c.b);
        if (c.a != aItb.get()) aItb.set(c.a);

        displayQuad.color.set(c);
        hueQuad.calculateFromSetting(true);
        brightnessQuad.calculateFromColor(setting.get(), true);

        setting.onChanged();
        callAction();
    }

    private void hsvChanged() {
        double hh, p, q, t, ff;
        int i;

        double r = 0;
        double g = 0;
        double b = 0;
        boolean calculated = false;

        if (brightnessQuad.saturation <= 0.0) {
            r = brightnessQuad.value;
            g = brightnessQuad.value;
            b = brightnessQuad.value;
            calculated = true;
        }

        if (!calculated) {
            hh = hueQuad.hueAngle;
            if (hh >= 360.0) hh = 0.0;
            hh /= 60.0;
            i = (int) hh;
            ff = hh - i;
            p = brightnessQuad.value * (1.0 - brightnessQuad.saturation);
            q = brightnessQuad.value * (1.0 - (brightnessQuad.saturation * ff));
            t = brightnessQuad.value * (1.0 - (brightnessQuad.saturation * (1.0 - ff)));

            switch (i) {
                case 0 -> {
                    r = brightnessQuad.value;
                    g = t;
                    b = p;
                }
                case 1 -> {
                    r = q;
                    g = brightnessQuad.value;
                    b = p;
                }
                case 2 -> {
                    r = p;
                    g = brightnessQuad.value;
                    b = t;
                }
                case 3 -> {
                    r = p;
                    g = q;
                    b = brightnessQuad.value;
                }
                case 4 -> {
                    r = t;
                    g = p;
                    b = brightnessQuad.value;
                }
                default -> {
                    r = brightnessQuad.value;
                    g = p;
                    b = q;
                }
            }
        }

        Color c = setting.get();

        c.r = (int) (r * 255);
        c.g = (int) (g * 255);
        c.b = (int) (b * 255);
        c.validate();

        rItb.set(c.r);
        gItb.set(c.g);
        bItb.set(c.b);

        displayQuad.color.set(c);
        setting.onChanged();
        callAction();
    }

    private class WBrightnessQuad extends WWidget {
        double saturation, value;

        double handleX, handleY;

        boolean dragging;
        double lastMouseX, lastMouseY;

        @Override
        protected void onCalculateSize() {
            width = theme.scale(100);
            height = theme.scale(160);
        }

        @Override protected void onCalculateWidgetPositions() {
            handleX = saturation * width;
            handleY = (1 - value) * height;
        }

        void calculateFromColor(Color c, boolean calculateNow) {
            double min = Math.min(Math.min(c.r, c.g), c.b);
            double max = Math.max(Math.max(c.r, c.g), c.b);
            double delta = max - min;

            value = max / 255;

            if (delta == 0) saturation = 0;
            else saturation = delta / max;

            if (calculateNow) {
                handleX = saturation * width;
                handleY = (1 - value) * height;
            }
        }

        @Override
        public boolean onMouseClicked(MouseButtonEvent click, boolean doubled) {
            if (doubled || click.button() != MOUSE_BUTTON_LEFT) return false;

            if (mouseOver) {
                dragging = true;
                setFocused(true);

                handleX = click.x() - x;
                handleY = click.y() - y;
                handleMoved();

                return true;
            }

            return false;
        }

        @Override
        public void onMenuHidden() {
            dragging = false;
            setFocused(false);
        }

        @Override
        public boolean onMouseReleased(MouseButtonEvent click) {
            if (dragging) {
                dragging = false;
                setFocused(false);
            }

            return false;
        }

        @Override
        public void onMouseMoved(double mouseX, double mouseY, double lastMouseX, double lastMouseY) {
            if (dragging) {
                if (mouseX >= this.x && mouseX <= this.x + width) {
                    handleX += mouseX - lastMouseX;
                } else {
                    if (handleX > 0 && mouseX < this.x) handleX = 0;
                    else if (handleX < width && mouseX > this.x + width) handleX = width;
                }

                if (mouseY >= this.y && mouseY <= this.y + height) {
                    handleY += mouseY - lastMouseY;
                } else {
                    if (handleY > 0 && mouseY < this.y) handleY = 0;
                    else if (handleY < height && mouseY > this.y + height) handleY = height;
                }

                handleMoved();
            }

            this.lastMouseX = mouseX;
            this.lastMouseY = mouseY;
        }

        void handleMoved() {
            double handleXPercentage = Math.clamp(handleX / Math.max(1, width), 0, 1);
            double handleYPercentage = Math.clamp(handleY / Math.max(1, height), 0, 1);

            saturation = handleXPercentage;
            value = 1 - handleYPercentage;

            hsvChanged();
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            hueQuad.calculateColor();

            renderer.quad(x, y, width, height, WHITE, hueQuad.color, hueQuad.color, WHITE);
            renderer.quad(x, y, width, height, CLEAR_BLACK, CLEAR_BLACK, BLACK, BLACK);

            double s = Math.max(2, theme.scale(4));
            renderer.roundedOutline(x + handleX - s, y + handleY - s, s * 2, s * 2, s, 1, BLACK);
            renderer.roundedOutline(x + handleX - s + 1, y + handleY - s + 1, s * 2 - 2, s * 2 - 2, s - 1, 1, WHITE);
        }
    }

    @Override
    public boolean toClipboard() {
        return NbtUtils.toClipboard(setting.get());
    }

    @Override
    public boolean fromClipboard() {
        if (NbtUtils.fromClipboard(setting.get())) {
            // The color was deserialised onto the existing object, so Setting#set -
            // and with it onChanged() - was never reached.
            setting.get().validate();
            setting.onChanged();
        } else {
            String clipboard = mc.keyboardHandler.getClipboard().trim();
            SettingColor parsed;

            parsed = parseRGBA(clipboard);
            if (parsed == null) {
                parsed = parseHex(clipboard);
                if (parsed == null) return false;
            }

            parsed.validate();
            setting.set(parsed);
        }

        callAction();

        setFromSetting();

        return true;
    }

    private SettingColor parseRGBA(String string) {
        String[] rgba = string.replaceAll("[^0-9|,]", "").split(",");
        if (rgba.length < 3 || rgba.length > 4) return null;

        SettingColor color;
        try {
            color = new SettingColor(Integer.parseInt(rgba[0]), Integer.parseInt(rgba[1]), Integer.parseInt(rgba[2]));
            if (rgba.length == 4) color.a = Integer.parseInt(rgba[3]);
        } catch (NumberFormatException _) {
            return null;
        }

        return color;
    }

    private SettingColor parseHex(String string) {
        if (!string.startsWith("#")) return null;
        String hex = string.toLowerCase().replaceAll("[^0-9a-f]", "");
        if (hex.length() != 6 && hex.length() != 8) return null;

        SettingColor color;
        try {
            color = new SettingColor(Integer.parseInt(hex.substring(0, 2), 16), Integer.parseInt(hex.substring(2, 4), 16), Integer.parseInt(hex.substring(4, 6), 16));
            if (hex.length() == 8) color.a = Integer.parseInt(hex.substring(6, 8), 16);
        } catch (NumberFormatException _) {
            return null;
        }

        return color;
    }

    private class WHueQuad extends WWidget {
        private double hueAngle;
        private double handleX;

        private final Color color = new Color();

        private boolean dragging;
        private double lastMouseX;

        @Override
        protected void onCalculateSize() {
            width = theme.scale(75);
            height = theme.scale(14);
        }

        void calculateFromSetting(boolean calculateNow) {
            Color c = setting.get();
            boolean calculated = false;

            double min, max, delta;

            min = Math.min(c.r, c.g);
            min = min < c.b ? min : c.b;

            max = Math.max(c.r, c.g);
            max = max > c.b ? max : c.b;

            delta = max - min;
            if (delta < 0.00001) {
                hueAngle = 0;
                calculated = true;
            }

            if (!calculated) {
                if (max <= 0.0) { // NOTE: if Max is == 0, this divide would cause a crash
                    // if max is 0, then r = g = b = 0
                    // s = 0, h is undefined
                    hueAngle = 0;
                    calculated = true;
                }

                if (!calculated) {
                    if (c.r >= max) hueAngle = (c.g - c.b) / delta; // between yellow & magenta
                    else if (c.g >= max) hueAngle = 2.0 + (c.b - c.r) / delta; // between cyan & yellow
                    else hueAngle = 4.0 + (c.r - c.g) / delta; // between magenta & cyan

                    hueAngle *= 60.0; // degrees

                    if (hueAngle < 0.0) hueAngle += 360.0;
                }
            }

            if (calculateNow) {
                double huePercentage = hueAngle / 360;
                handleX = huePercentage * width;
            }
        }

        @Override
        protected void onCalculateWidgetPositions() {
            handleX = hueAngle / 360 * width;
            super.onCalculateWidgetPositions();
        }

        void calculateColor() {
            double hh, p, q, t, ff;
            int i;

            hh = hueAngle;
            if (hh >= 360.0) hh = 0.0;
            hh /= 60.0;
            i = (int) hh;
            ff = hh - i;
            p = 1 * (1.0 - 1);
            q = 1 * (1.0 - (1 * ff));
            t = 1 * (1.0 - (1 * (1.0 - ff)));

            double r;
            double g;
            double b;

            switch (i) {
                case 0 -> {
                    r = 1;
                    g = t;
                    b = p;
                }
                case 1 -> {
                    r = q;
                    g = 1;
                    b = p;
                }
                case 2 -> {
                    r = p;
                    g = 1;
                    b = t;
                }
                case 3 -> {
                    r = p;
                    g = q;
                    b = 1;
                }
                case 4 -> {
                    r = t;
                    g = p;
                    b = 1;
                }
                default -> {
                    r = 1;
                    g = p;
                    b = q;
                }
            }

            color.r = (int) (r * 255);
            color.g = (int) (g * 255);
            color.b = (int) (b * 255);
            color.validate();
        }

        @Override
        public boolean onMouseClicked(MouseButtonEvent click, boolean doubled) {
            if (doubled || click.button() != MOUSE_BUTTON_LEFT) return false;

            if (mouseOver) {
                dragging = true;
                setFocused(true);

                handleX = click.x() - x;
                calculateHueAngleFromHandleX();
                hsvChanged();

                return true;
            }

            return false;
        }

        @Override
        public void onMenuHidden() {
            dragging = false;
            setFocused(false);
        }

        @Override
        public boolean onMouseReleased(MouseButtonEvent click) {
            if (dragging) {
                dragging = false;
                setFocused(false);
            }

            return mouseOver;
        }

        @Override
        public void onMouseMoved(double mouseX, double mouseY, double lastMouseX, double lastMouseY) {
            if (dragging) {
                if (mouseX >= this.x && mouseX <= this.x + width) {
                    handleX += mouseX - lastMouseX;
                    handleX = Math.clamp(handleX, 0, width);
                } else {
                    if (handleX > 0 && mouseX < this.x) handleX = 0;
                    else if (handleX < width && mouseX > this.x + width) handleX = width;
                }

                calculateHueAngleFromHandleX();
                hsvChanged();
            }

            this.lastMouseX = mouseX;
        }

        void calculateHueAngleFromHandleX() {
            double handleXPercentage = Math.clamp(handleX / Math.max(1, width), 0, 1);
            hueAngle = handleXPercentage * 360;
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            double sectionWidth = (width) / (HUE_COLORS.length - 1);
            double sectionX = x;

            for (int i = 0; i < HUE_COLORS.length - 1; i++) {
                renderer.quad(sectionX, y, sectionWidth, height, HUE_COLORS[i], HUE_COLORS[i + 1], HUE_COLORS[i + 1], HUE_COLORS[i]);
                sectionX += sectionWidth;
            }

            double s = theme.scale(2);
            renderer.quad(x + handleX - s / 2, y, s, height, WHITE);
        }
    }
}
