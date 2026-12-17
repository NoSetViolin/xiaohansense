/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.themes.meteor;

import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.utils.render.color.Color;

/** Clean-room rendering primitives for the 830 x 580 Neverlose layout. */
public final class NeverloseUi {
    public static final double DESIGN_WIDTH = 830;
    public static final double DESIGN_HEIGHT = 580;
    public static final double SIDEBAR_WIDTH = 192;
    public static final double HEADER_HEIGHT = 70;
    public static final double WINDOW_RADIUS = 12;

    public static final Color WINDOW = new Color(17, 17, 17, 252);
    public static final Color FRAME = new Color(35, 35, 38, 255);
    public static final Color FRAME_ACTIVE = new Color(46, 46, 50, 255);
    public static final Color GROUP = new Color(26, 26, 29, 255);
    public static final Color BUTTON = new Color(32, 32, 35, 255);
    public static final Color BUTTON_HOVER = new Color(43, 43, 47, 255);
    public static final Color BUTTON_ACTIVE = new Color(51, 51, 56, 255);
    public static final Color ACCENT = new Color(77, 125, 255, 255);
    public static final Color ACCENT_SOFT = new Color(77, 125, 255, 48);
    public static final Color TEXT = new Color(234, 234, 238, 255);
    public static final Color MUTED = new Color(148, 148, 158, 255);
    public static final Color BORDER = new Color(255, 255, 255, 8);
    public static final Color BORDER_HOVER = new Color(255, 255, 255, 18);
    public static final Color SEPARATOR = new Color(255, 255, 255, 14);

    private static final Color LIGHT_WINDOW = new Color(246, 246, 246, 252);
    private static final Color LIGHT_SIDEBAR = new Color(235, 240, 249, 230);
    private static final Color LIGHT_FRAME = new Color(222, 229, 240, 255);
    private static final Color LIGHT_FRAME_ACTIVE = new Color(211, 220, 240, 255);
    private static final Color LIGHT_GROUP = new Color(255, 255, 255, 255);
    private static final Color LIGHT_BUTTON = new Color(255, 255, 255, 235);
    private static final Color LIGHT_BUTTON_HOVER = new Color(239, 244, 253, 255);
    private static final Color LIGHT_BUTTON_ACTIVE = new Color(214, 222, 236, 255);
    private static final Color LIGHT_TEXT = new Color(28, 31, 42, 255);
    private static final Color LIGHT_MUTED = new Color(117, 128, 149, 255);
    private static final Color LIGHT_BORDER = new Color(69, 89, 125, 17);
    private static final Color LIGHT_BORDER_HOVER = new Color(45, 56, 82, 42);
    private static final Color LIGHT_SEPARATOR = new Color(69, 89, 125, 17);

    private NeverloseUi() {}

    public static double s(GuiTheme theme, double value) {
        return theme.scale(value);
    }

    public static boolean isLight(GuiTheme theme) {
        return theme instanceof MeteorGuiTheme meteorTheme && meteorTheme.modernLightMode.get();
    }

    public static Color windowColor(GuiTheme theme) { return isLight(theme) ? LIGHT_WINDOW : WINDOW; }
    public static Color sidebarColor(GuiTheme theme) { return isLight(theme) ? new Color(235, 235, 235, effects(theme) ? 170 : 255) : new Color(12, 12, 12, effects(theme) ? 174 : 255); }
    public static Color frame(GuiTheme theme) { return isLight(theme) ? LIGHT_FRAME : FRAME; }
    public static Color frameActive(GuiTheme theme) { return isLight(theme) ? LIGHT_FRAME_ACTIVE : FRAME_ACTIVE; }
    public static Color groupColor(GuiTheme theme) { return isLight(theme) ? LIGHT_GROUP : GROUP; }
    public static Color button(GuiTheme theme) { return isLight(theme) ? LIGHT_BUTTON : BUTTON; }
    public static Color buttonHover(GuiTheme theme) { return isLight(theme) ? LIGHT_BUTTON_HOVER : BUTTON_HOVER; }
    public static Color buttonActive(GuiTheme theme) { return isLight(theme) ? LIGHT_BUTTON_ACTIVE : BUTTON_ACTIVE; }
    public static Color text(GuiTheme theme) { return isLight(theme) ? new Color(28, 28, 28) : new Color(238, 238, 238); }
    public static Color muted(GuiTheme theme) { return isLight(theme) ? new Color(100, 100, 100) : new Color(166, 166, 166); }
    public static Color border(GuiTheme theme) { return isLight(theme) ? new Color(0, 0, 0, 22) : new Color(255, 255, 255, 22); }
    public static Color borderHover(GuiTheme theme) { return isLight(theme) ? new Color(0, 0, 0, 42) : new Color(255, 255, 255, 42); }
    public static Color separator(GuiTheme theme) { return isLight(theme) ? new Color(0, 0, 0, 17) : SEPARATOR; }
    public static Color cardSurface(GuiTheme theme) { return isLight(theme) ? new Color(246, 246, 246, 198) : new Color(32, 32, 32, 188); }
    public static Color activeSurface(GuiTheme theme) { return isLight(theme) ? new Color(164, 164, 164, 220) : new Color(96, 96, 96, 218); }

    public static void brand(GuiRenderer renderer, GuiTheme theme, double x, double y) {
        meteordevelopment.meteorclient.gui.renderer.UiBrand.render(renderer, theme, x, y);
    }

    public static Color accent(GuiTheme theme) {
        return theme instanceof MeteorGuiTheme modern ? modern.menuAccent.get() : ACCENT;
    }

    public static void window(GuiRenderer renderer, GuiTheme theme, double x, double y, double width, double height) {
        double radius = s(theme, WINDOW_RADIUS);
        boolean effects = effects(theme);
        boolean high = theme instanceof MeteorGuiTheme meteor && meteor.uiEffects.get() == MeteorGuiTheme.UiEffects.High;
        if (effects) renderer.windowShadow(x, y + s(theme, 5), width, height, radius,
            s(theme, high ? 16 : 9), new Color(0, 0, 0, isLight(theme) ? 52 : 105));
        var backdrop = effects ? renderer.backdropTexture() : null;
        Color base = windowColor(theme);
        if (backdrop != null) {
            // Both panes are submitted in one material batch, with no covered opaque base.
            renderer.glassMaterial(x, y, width, height, radius, backdrop,
                new Color(base.r, base.g, base.b, isLight(theme) ? 184 : 150), Color.WHITE, 0, 1);
            renderer.leftGlassMaterial(x, y, s(theme, SIDEBAR_WIDTH), height, radius, backdrop, sidebarColor(theme));
        } else {
            renderer.roundedQuad(x, y, width, height, radius, new Color(base.r, base.g, base.b, 255));
            Color sidebar = sidebarColor(theme);
            renderer.roundedLeftQuad(x, y, s(theme, SIDEBAR_WIDTH), height, radius, new Color(sidebar.r, sidebar.g, sidebar.b, 255));
        }
        outline(renderer, theme, x, y, width, height, radius, border(theme));
    }

    public static void group(GuiRenderer renderer, GuiTheme theme, double x, double y, double width, double height) {
        glass(renderer, theme, x, y, width, height, s(theme, 10), cardSurface(theme), border(theme), 1);
    }

    public static void control(GuiRenderer renderer, GuiTheme theme, double x, double y, double width, double height,
                               Color fill, boolean hovered) {
        control(renderer, theme, x, y, width, height, fill, hovered, s(theme, 8));
    }

    public static void control(GuiRenderer renderer, GuiTheme theme, double x, double y, double width, double height,
                               Color fill, boolean hovered, double radius) {
        glass(renderer, theme, x, y, width, height, radius, new Color(fill.r, fill.g, fill.b, Math.min(fill.a, 196)),
            hovered ? borderHover(theme) : border(theme), 1);
    }

    /** Sample the shared scene blur once per surface, then apply a neutral gray mask. */
    public static void glass(GuiRenderer renderer, GuiTheme theme, double x, double y, double width, double height,
                             double radius, Color tint) {
        glass(renderer, theme, x, y, width, height, radius, tint, 1);
    }

    public static void glass(GuiRenderer renderer, GuiTheme theme, double x, double y, double width, double height,
                             double radius, Color tint, double opacity) {
        glass(renderer, theme, x, y, width, height, radius, tint, null, opacity);
    }

    public static void glass(GuiRenderer renderer, GuiTheme theme, double x, double y, double width, double height,
                             double radius, Color tint, Color border, double opacity) {
        if (opacity <= 0) return;
        if (tint.r != tint.g || tint.g != tint.b) {
            int gray = (int) Math.round(tint.r * 0.2126 + tint.g * 0.7152 + tint.b * 0.0722);
            tint = new Color(gray, gray, gray, tint.a);
        }
        tintedGlass(renderer, theme, x, y, width, height, radius, tint, border, opacity);
    }

    public static void tintedGlass(GuiRenderer renderer, GuiTheme theme, double x, double y, double width, double height,
                                   double radius, Color tint, Color border, double opacity) {
        opacity = Math.clamp(opacity, 0, 1);
        if (opacity == 0) return;
        var backdrop = effects(theme) && ModernWidgetStyle.isModernScreen() ? renderer.backdropTexture() : null;
        if (backdrop != null) {
            renderer.glassMaterial(x, y, width, height, radius, backdrop, tint,
                border == null ? Color.WHITE : border, border == null ? 0 : Math.max(0.75, s(theme, 0.75)), opacity);
        } else {
            renderer.roundedQuad(x, y, width, height, radius, new Color(tint.r, tint.g, tint.b, (int) (255 * opacity)));
            if (border != null) outline(renderer, theme, x, y, width, height, radius,
                opacity == 1 ? border : new Color(border.r, border.g, border.b, (int) (border.a * opacity)));
        }
    }

    public static void outline(GuiRenderer renderer, GuiTheme theme, double x, double y, double width, double height,
                               double radius, Color color) {
        double line = Math.max(0.75, s(theme, 0.75));
        renderer.roundedOutline(x, y, width, height, radius, line, color);
    }

    public static boolean effects(GuiTheme theme) {
        return !(theme instanceof MeteorGuiTheme meteor) || meteor.uiEffects.get() != MeteorGuiTheme.UiEffects.Off;
    }

    public static double animate(GuiTheme theme, double current, double target, double delta) {
        if (current == target) return target;
        if (theme instanceof MeteorGuiTheme meteor && !meteor.uiAnimations.get()) return target;
        double next = current + (target - current) * (1 - Math.exp(-14 * Math.max(0, delta)));
        return Math.abs(next - target) < 0.001 ? target : next;
    }

    public static Color mix(Color from, Color to, double progress) {
        progress = Math.max(0, Math.min(1, progress));
        return new Color((int) Math.round(from.r + (to.r - from.r) * progress),
            (int) Math.round(from.g + (to.g - from.g) * progress),
            (int) Math.round(from.b + (to.b - from.b) * progress),
            (int) Math.round(from.a + (to.a - from.a) * progress));
    }

    /** Ellipsis by actual font metrics, including surrogate pairs. */
    public static String fit(GuiTheme theme, String text, double width, double size) {
        if (theme.textWidth(text) * size <= width) return text;
        String suffix = "...";
        if (theme.textWidth(suffix) * size > width) return "";
        int end = text.length();
        while (end > 0 && theme.textWidth(text.substring(0, end) + suffix) * size > width)
            end = text.offsetByCodePoints(end, -1);
        return text.substring(0, end) + suffix;
    }

    public static void icon(GuiRenderer renderer, String name, double x, double y, double size, Color color) {
        GuiRenderer.Icon icon = switch (name) {
            case "Combat" -> GuiRenderer.Icon.SWORDS;
            case "Player" -> GuiRenderer.Icon.PERSON;
            case "Movement" -> GuiRenderer.Icon.SEND;
            case "Render" -> GuiRenderer.Icon.EYE;
            case "World" -> GuiRenderer.Icon.GLOBE;
            case "Misc" -> GuiRenderer.Icon.SLIDERS;
            case "Favorites" -> GuiRenderer.Icon.STAR;
            case "Search" -> GuiRenderer.Icon.SEARCH;
            default -> GuiRenderer.Icon.GRID;
        };
        renderer.icon(x, y, size, icon, color);
    }
}
