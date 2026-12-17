/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */
package meteordevelopment.meteorclient.gui.themes.meteor.widgets.pressable;

import meteordevelopment.meteorclient.gui.WidgetScreen;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.themes.meteor.ModuleDetailStyle;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.gui.widgets.pressable.WPressable;
import meteordevelopment.meteorclient.utils.render.color.Color;

import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Vector sun/moon icons share the menu's scale, palette and animation preference. */
public final class WThemeModeButton extends WPressable {
    public boolean flat;
    private double light;

    @Override
    public void init() {
        light = NeverloseUi.isLight(theme) ? 1 : 0;
    }

    @Override
    protected void onCalculateSize() {
        width = height = theme.scale(34);
    }

    @Override
    protected void onPressed(int button) {
        if (button == MOUSE_BUTTON_LEFT && mouseOver && mc.gui.screen() instanceof WidgetScreen screen) {
            screen.toggleTheme(this);
        }
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        boolean isLight = NeverloseUi.isLight(theme);
        tooltip = isLight ? "Switch to dark mode" : "Switch to light mode";
        light = NeverloseUi.animate(theme, light, isLight ? 1 : 0, delta);
        Color tint;
        if (flat) {
            tint = mouseOver ? ModuleDetailStyle.accent(theme) : ModuleDetailStyle.text(theme);
        } else {
            Color fill = pressed ? NeverloseUi.buttonActive(theme)
                : mouseOver ? NeverloseUi.buttonHover(theme) : NeverloseUi.button(theme);
            NeverloseUi.control(renderer, theme, x, y, width, height, fill, mouseOver, height / 2);
            tint = NeverloseUi.text(theme);
        }

        double size = theme.scale(flat ? 19 : 16);
        double left = x + (width - size) / 2, top = y + (height - size) / 2;
        if (light == 0 || light == 1) {
            renderer.icon(left, top, size, light == 1 ? GuiRenderer.Icon.SUN : GuiRenderer.Icon.MOON, tint);
        } else {
            renderer.icon(left, top, size, (1 - light) * 60, GuiRenderer.Icon.SUN,
                new Color(tint.r, tint.g, tint.b, (int) Math.round(tint.a * light)));
            renderer.icon(left, top, size, light * 60, GuiRenderer.Icon.MOON,
                new Color(tint.r, tint.g, tint.b, (int) Math.round(tint.a * (1 - light))));
        }
    }
}
