/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.themes.meteor;

import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.utils.render.color.Color;

import static meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi.isLight;
import static meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi.mix;

/** Shared typography, contrast and controls for the single module detail surface. */
public final class ModuleDetailStyle {
    private static final Color DARK_TEXT = new Color(245, 244, 248);
    private static final Color LIGHT_TEXT = new Color(36, 33, 43);
    private static final Color DARK_MUTED = new Color(189, 187, 200);
    private static final Color LIGHT_MUTED = new Color(99, 95, 108);
    private static final Color DARK_RULE = new Color(237, 232, 255, 33);
    private static final Color LIGHT_RULE = new Color(45, 37, 61, 35);
    private static final Color DARK_TRACK = new Color(224, 223, 242, 64);
    private static final Color LIGHT_TRACK = new Color(65, 53, 89, 49);
    private static final Color DARK_ACCENT = new Color(255, 205, 226);
    private static final Color LIGHT_ACCENT = new Color(142, 51, 94);
    private static final Color INK = new Color(66, 40, 54);

    private ModuleDetailStyle() {}

    public static Color text(GuiTheme theme) { return isLight(theme) ? LIGHT_TEXT : DARK_TEXT; }
    public static Color muted(GuiTheme theme) { return isLight(theme) ? LIGHT_MUTED : DARK_MUTED; }
    public static Color rule(GuiTheme theme) { return isLight(theme) ? LIGHT_RULE : DARK_RULE; }
    public static Color track(GuiTheme theme) { return isLight(theme) ? LIGHT_TRACK : DARK_TRACK; }

    public static Color accent(GuiTheme theme) {
        if (!(theme instanceof MeteorGuiTheme modern) || !modern.menuAccent.wasChanged()) {
            return isLight(theme) ? LIGHT_ACCENT : DARK_ACCENT;
        }
        // A user-selected highlight doubles as small text. Keep it legible on either surface.
        Color c = modern.menuAccent.get();
        double luma = (c.r * 0.213 + c.g * 0.715 + c.b * 0.072) / 255;
        double amount = isLight(theme) ? (luma - 0.39) / Math.max(0.01, luma) : (0.72 - luma) / Math.max(0.01, 1 - luma);
        if (amount <= 0 && c.a == 255) return c;
        Color result = mix(c, isLight(theme) ? Color.BLACK : Color.WHITE, amount);
        result.a = 255;
        return result;
    }

    public static void toggle(GuiRenderer r, GuiTheme theme, double x, double cy, double progress, boolean hover) {
        double u = theme.scale(1);
        double radius = (hover ? 7.7 : 7.2) * u;
        double cx = x + (9.5 + 16 * progress) * u;
        Color tint = mix(track(theme), accent(theme), progress);
        Color knob = mix(Color.WHITE, isLight(theme) ? Color.WHITE : INK, progress);
        r.roundedQuad(x, cy - 9.5 * u, 35 * u, 19 * u, 9.5 * u, tint);
        r.roundedQuad(cx - radius, cy - radius, radius * 2, radius * 2, radius, knob);
    }

    public static void label(GuiRenderer r, String text, double x, double cy, Color color, double size) {
        r.textScaled(text, x, cy - r.theme.textHeight() * size / 2, color, size);
    }

    public record Lines(String first, String second, boolean clipped) {}

    /** Wrap only during layout, using the same font and scale as the rendered lines. */
    public static Lines wrap(GuiTheme theme, String text, double width, double size) {
        String first = NeverloseUi.fit(theme, text, width, size);
        if (first.equals(text)) return new Lines(text, "", false);
        int split = first.lastIndexOf(' ');
        if (split <= 0) split = first.length() - 3;
        if (split <= 0) return new Lines(first, "", true);
        String rest = text.substring(split).stripLeading();
        String second = NeverloseUi.fit(theme, rest, width, size);
        return new Lines(text.substring(0, split), second, !second.equals(rest));
    }
}
