/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.themes.meteor.widgets;

import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.gui.WidgetScreen;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.renderer.ProfileAvatar;
import meteordevelopment.meteorclient.gui.renderer.UiFade;
import meteordevelopment.meteorclient.gui.screens.settings.ColorSettingScreen;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme.UiSize;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.SharedConstants;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import static com.mojang.blaze3d.platform.InputConstants.*;
import static meteordevelopment.meteorclient.MeteorClient.mc;
import static meteordevelopment.meteorclient.utils.Utils.getWindowHeight;

/** Shared sidebar account button and its two-row popover. Layout reference: Fdiue/neverlose-last, ed68d3b. */
public final class WProfileMenu extends WWidget {
    private static final double WIDTH = 216, HEIGHT = 148;
    private static final double ROW = 30, SCALE_Y = 96, STYLE_Y = SCALE_Y + ROW;
    private static final double SUN_X = 163, CHIP_X = 189;
    private static final double OPTIONS_WIDTH = 102, OPTIONS_HEIGHT = 72;
    private static final double SHADOW_OFFSET = 3, SHADOW_SOFTNESS = 7;
    private static final Color DARK_PANEL = new Color(35, 36, 44, 249);
    private static final Color LIGHT_PANEL = new Color(247, 248, 252, 245);
    private static final Color DARK_TEXT = new Color(212, 214, 225);
    private static final Color DARK_MUTED = new Color(142, 148, 162);
    private static final Color DARK_SELECTION = new Color(48, 53, 63);
    private static final Color LIGHT_SELECTION = new Color(214, 220, 232);
    private static final Color DARK_RULE = new Color(255, 255, 255, 15);
    private static final Color LIGHT_RULE = new Color(35, 48, 70, 25);
    private static final Color DARK_SHADOW = new Color(0, 0, 0, 102);
    private static final Color LIGHT_SHADOW = new Color(0, 0, 0, 45);

    private enum Target { Account, Scale, Theme, Accent, DefaultSize, LargeSize, Inside, Outside }

    private final ProfileAvatar avatar = new ProfileAvatar();
    private final String status;
    private final String version = "Minecraft " + SharedConstants.getCurrentVersion().id();
    private boolean open, options;
    private Target pressed;
    private double selection, opening, expand, scaleHover, styleHover;

    public WProfileMenu(String status) {
        this.status = status;
    }

    public boolean isOpen() {
        return open;
    }

    @Override
    protected void onCalculateSize() {
        width = theme.scale(NeverloseUi.SIDEBAR_WIDTH - 18);
        height = theme.scale(38);
    }

    @Override
    protected void onCalculateWidgetPositions() {
        x = parent.x + theme.scale(9);
        y = parent.y + theme.scale(531);
    }

    // Both drawing and hit testing use this transform, including during the rise/scale animation.
    private record Panel(double x, double y, double unit) {
        double x(double offset) { return x + unit * offset; }
        double y(double offset) { return y + unit * offset; }
        boolean contains(double mx, double my, double w, double h) {
            return mx >= x && mx <= x(w) && my >= y && my <= y(h);
        }

        Panel animated(double width, double progress) {
            double shrink = (1 - progress) * 0.04;
            return new Panel(x(width * shrink / 2), y(16 * shrink + 9 * (1 - progress)), unit * (1 - shrink));
        }
    }

    private double appearance() {
        double t = 1 - opening;
        return 1 - t * t * t;
    }

    private Panel popup() {
        double unit = theme.scale(1);
        double top = Math.min(y + (height - HEIGHT * unit) / 2, getWindowHeight() - (HEIGHT + 8) * unit);
        return new Panel(x + width + 4 * unit, Math.max(0, top), unit).animated(WIDTH, appearance());
    }

    private Panel choices(Panel p) {
        return new Panel(p.x(WIDTH + 4), p.y(SCALE_Y - OPTIONS_HEIGHT / 2), p.unit).animated(OPTIONS_WIDTH, expand);
    }

    private Target target(double mx, double my) {
        if (isOver(mx, my)) return Target.Account;
        if (!open) return Target.Outside;
        Panel p = popup();
        if (options) {
            Panel list = choices(p);
            if (list.contains(mx, my, OPTIONS_WIDTH, OPTIONS_HEIGHT)) {
                if (my < list.y(6) || my >= list.y(OPTIONS_HEIGHT - 6)) return Target.Inside;
                return my < list.y(OPTIONS_HEIGHT / 2) ? Target.DefaultSize : Target.LargeSize;
            }
        }
        if (!p.contains(mx, my, WIDTH, HEIGHT)) return Target.Outside;
        if (my < p.y(SCALE_Y - ROW / 2) || my >= p.y(STYLE_Y + ROW / 2)) return Target.Inside;
        if (my < p.y(STYLE_Y - ROW / 2)) return Target.Scale;
        return mx >= p.x((SUN_X + CHIP_X) / 2) ? Target.Accent : Target.Theme;
    }

    @Override
    public boolean onMouseClicked(MouseButtonEvent click, boolean doubled) {
        if (!(theme instanceof MeteorGuiTheme) || (!open && !isOver(click.x(), click.y()))) return false;
        if (click.button() == MOUSE_BUTTON_LEFT) pressed = target(click.x(), click.y());
        return true;
    }

    @Override
    public void onMenuHidden() {
        pressed = null;
    }

    @Override
    public boolean onMouseReleased(MouseButtonEvent click) {
        if (click.button() != MOUSE_BUTTON_LEFT || pressed == null) return open;
        Target action = pressed;
        pressed = null;
        if (action != target(click.x(), click.y())) return true;
        MeteorGuiTheme modern = (MeteorGuiTheme) theme;
        switch (action) {
            case Account, Outside -> {
                open = action == Target.Account && !open;
                options = false;
            }
            case Scale -> options = !options;
            case DefaultSize, LargeSize -> {
                options = false;
                UiSize size = action == Target.DefaultSize ? UiSize.Default : UiSize.Large;
                if (modern.uiSize.get() != size) {
                    modern.uiSize.set(size);
                    GuiThemes.save();
                }
            }
            case Theme -> {
                options = false;
                Panel p = popup();
                if (mc.gui.screen() instanceof WidgetScreen screen) screen.toggleTheme(parent, p.x(SUN_X), p.y(STYLE_Y));
            }
            case Accent -> {
                options = false;
                ColorSettingScreen picker = new ColorSettingScreen(theme, modern.menuAccent);
                picker.onClosed(GuiThemes::save);
                mc.gui.setScreen(picker);
            }
            case Inside -> options = false;
        }
        return true;
    }

    @Override
    public boolean onMouseScrolled(double amount) {
        return open;
    }

    @Override
    public boolean onKeyPressed(KeyEvent input) {
        if (!open) return false;
        if (input.key() == KEY_ESCAPE) {
            pressed = null;
            if (options) options = false;
            else open = false;
        }
        return true;
    }

    @Override
    public boolean onCharTyped(CharacterEvent input) {
        return open;
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        boolean light = NeverloseUi.isLight(theme);
        String username = mc.getUser().getName();
        Color text = light ? NeverloseUi.text(theme) : DARK_TEXT;
        Color muted = light ? NeverloseUi.muted(theme) : DARK_MUTED;
        Color rule = light ? LIGHT_RULE : DARK_RULE;
        double unit = theme.scale(1);
        Panel button = new Panel(x, y, unit);
        selection = NeverloseUi.animate(theme, selection, open ? 1 : mouseOver ? 0.55 : 0, delta * 16 / 14);
        renderer.quad(x, y - 12 * unit, width, Math.max(1, unit * 0.8), NeverloseUi.separator(theme));
        if (selection > 0) renderer.roundedQuad(x, y, width, height, 6 * unit,
            NeverloseUi.mix(Color.CLEAR, light ? LIGHT_SELECTION : DARK_SELECTION, selection));
        avatar.render(renderer, button.x(7), button.y(5), unit * 28);
        label(renderer, button, username, 43, 12, width / unit - 64, 0.78, text);
        label(renderer, button, status, 43, 27, width / unit - 64, 0.66, muted);
        if (!(theme instanceof MeteorGuiTheme modern)) return;
        renderer.quad(x + width - (12 - selection) * unit, button.y(14.5), 9 * unit, 9 * unit, GuiRenderer.CHEVRON, text);

        opening = NeverloseUi.animate(theme, opening, open ? 1 : 0, delta * 15 / 14);
        double appear = appearance();
        expand = NeverloseUi.animate(theme, expand, options ? 1 : 0, delta * 1.6);
        if (appear <= 0) return;
        renderer.tooltip = null;
        Target hovered = target(mouseX, mouseY);
        scaleHover = NeverloseUi.animate(theme, scaleHover, options || hovered == Target.Scale ? 1 : 0, delta);
        styleHover = NeverloseUi.animate(theme, styleHover, hovered == Target.Theme || hovered == Target.Accent ? 1 : 0, delta);

        Panel p = popup();
        double u = p.unit;
        Panel list = expand > 0 ? choices(p) : null;
        double right = list == null ? p.x(WIDTH) : list.x(OPTIONS_WIDTH);
        try (var ignored = fade(renderer, p, right, HEIGHT, appear)) {
            surface(renderer, p, WIDTH, HEIGHT, 19, light);
            renderer.quad(p.x(20), p.y(75), (WIDTH - 40) * u, Math.max(1, u * 0.8), rule);
            highlight(renderer, p, WIDTH, SCALE_Y, scaleHover, light);
            highlight(renderer, p, WIDTH, STYLE_Y, styleHover, light);
            avatar.render(renderer, p.x(19), p.y(14), 38 * u);
            label(renderer, p, username, 65, 25, 133, 0.80, text);
            label(renderer, p, version, 65, 42, 133, 0.73, text);
            label(renderer, p, status, 65, 59, 133, 0.66, modern.menuAccent.get());
            label(renderer, p, "Menu Scale", 49, SCALE_Y, 91, 0.80, text);
            label(renderer, p, "Style", 49, STYLE_Y, 91, 0.80, text);
            String size = modern.uiSize.get().toString();
            label(renderer, p, size, 185 - theme.textWidth(size) * 0.8 / unit, SCALE_Y, 48, 0.80, text);
            renderer.quad(p.x(20), p.y(SCALE_Y - 6.5), 13 * u, 13 * u, GuiRenderer.MENU_SCALE, text);
            renderer.quad(p.x(20), p.y(STYLE_Y - 6.5), 13 * u, 13 * u, GuiRenderer.STYLE, text);
            renderer.quad(p.x(187), p.y(SCALE_Y - 6), 12 * u, 12 * u, GuiRenderer.CHEVRON, text);
            renderer.icon(p.x(SUN_X - 6), p.y(STYLE_Y - 6), 12 * u,
                light ? GuiRenderer.Icon.MOON : GuiRenderer.Icon.SUN, hovered == Target.Theme ? modern.menuAccent.get() : text);
            renderer.roundedQuad(p.x(CHIP_X - 7.5), p.y(STYLE_Y - 7.5), 15 * u, 15 * u, 4.5 * u, modern.menuAccent.get());
            renderer.roundedOutline(p.x(CHIP_X - 7.5), p.y(STYLE_Y - 7.5), 15 * u, 15 * u, 4.5 * u,
                Math.max(1, u * 0.8), hovered == Target.Accent ? text : NeverloseUi.border(theme));
            if (list != null) {
                try (var choices = fade(renderer, list, list.x(OPTIONS_WIDTH), OPTIONS_HEIGHT, expand)) {
                    surface(renderer, list, OPTIONS_WIDTH, OPTIONS_HEIGHT, 15, light);
                    option(renderer, list, UiSize.Default, 21, hovered == Target.DefaultSize, modern, text, light);
                    option(renderer, list, UiSize.Large, 51, hovered == Target.LargeSize, modern, text, light);
                }
            }
        }
    }

    private UiFade fade(GuiRenderer renderer, Panel p, double right, double height, double opacity) {
        double margin = Math.ceil(3 * SHADOW_SOFTNESS * p.unit) + 2;
        return renderer.fade(p.x - margin, p.y - margin, right - p.x + 2 * margin,
            (height + SHADOW_OFFSET) * p.unit + 2 * margin, opacity);
    }

    private void option(GuiRenderer renderer, Panel p, UiSize size, double cy, boolean hovered, MeteorGuiTheme modern,
                        Color text, boolean light) {
        if (hovered) highlight(renderer, p, OPTIONS_WIDTH, cy, 1, light);
        if (modern.uiSize.get() == size) {
            renderer.quad(p.x(15), p.y(cy - 6), 12 * p.unit, 12 * p.unit, GuiRenderer.CHECK, modern.menuAccent.get());
        }
        label(renderer, p, size.toString(), 37, cy, 55, 0.8, text);
    }

    private void surface(GuiRenderer renderer, Panel p, double w, double h, double radius, boolean light) {
        double u = p.unit;
        if (NeverloseUi.effects(theme)) {
            renderer.windowShadow(p.x, p.y(SHADOW_OFFSET), w * u, h * u, radius * u, SHADOW_SOFTNESS * u,
                light ? LIGHT_SHADOW : DARK_SHADOW);
        }
        NeverloseUi.tintedGlass(renderer, theme, p.x, p.y, w * u, h * u, radius * u, light ? LIGHT_PANEL : DARK_PANEL,
            light ? LIGHT_RULE : DARK_RULE, 1);
    }

    private void highlight(GuiRenderer renderer, Panel p, double w, double cy, double opacity, boolean light) {
        if (opacity <= 0) return;
        renderer.roundedQuad(p.x(6), p.y(cy - ROW / 2), (w - 12) * p.unit, ROW * p.unit, 8 * p.unit,
            NeverloseUi.mix(Color.CLEAR, light ? LIGHT_SELECTION : DARK_SELECTION, opacity));
    }

    private void label(GuiRenderer renderer, Panel p, String value, double left, double cy, double maxWidth,
                       double size, Color color) {
        double scale = size * p.unit / theme.scale(1);
        renderer.textScaled(NeverloseUi.fit(theme, value, maxWidth * p.unit, scale), p.x(left),
            p.y(cy) - theme.textHeight() * scale / 2, color, scale);
    }
}
