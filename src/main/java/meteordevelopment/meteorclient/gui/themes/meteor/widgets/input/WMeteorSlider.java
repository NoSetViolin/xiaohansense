/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.themes.meteor.widgets.input;

import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorWidget;
import meteordevelopment.meteorclient.gui.themes.meteor.ModernWidgetStyle;
import meteordevelopment.meteorclient.gui.themes.meteor.ModuleDetailStyle;
import meteordevelopment.meteorclient.gui.widgets.input.WNumberEdit;
import meteordevelopment.meteorclient.gui.widgets.input.WSlider;
import meteordevelopment.meteorclient.utils.render.color.Color;

import static meteordevelopment.meteorclient.gui.themes.meteor.ModernWidgetStyle.renderPill;

public class WMeteorSlider extends WSlider implements MeteorWidget {
    public WMeteorSlider(double value, double min, double max) {
        super(value, min, max);
    }

    @Override
    protected double handleSize() {
        return parent instanceof WNumberEdit edit && edit.isStacked() ? theme.scale(11) : 0;
    }

    @Override
    protected void onCalculateSize() {
        width = theme.scale(20);
        height = theme.scale(20);
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        double handle = handleSize();
        if (handle == 0) {
            renderBar(renderer, valueWidth());
            return;
        }

        double cy = y + height / 2;
        double bar = theme.scale(3.8);
        double left = x + handle / 2;
        double range = width - handle;
        double fill = max > min ? valueWidth() : 0;
        double radius = handle * (dragging || handleMouseOver ? 0.61 : 0.5);
        renderer.roundedQuad(left - bar / 2, cy - bar / 2, range + bar, bar, bar / 2, ModuleDetailStyle.track(theme));
        renderer.roundedQuad(left - bar / 2, cy - bar / 2, fill + bar, bar, bar / 2, ModuleDetailStyle.accent(theme));
        renderer.roundedQuad(left + fill - radius, cy - radius, radius * 2, radius * 2, radius, Color.WHITE);
        renderer.roundedOutline(left + fill - radius, cy - radius, radius * 2, radius * 2, radius, theme.scale(0.7), ModuleDetailStyle.rule(theme));
    }

    private void renderBar(GuiRenderer renderer, double valueWidth) {
        MeteorGuiTheme theme = theme();

        double s = theme.scale(dragging || mouseOver ? 7 : 6);
        double x = this.x;
        double y = this.y + height / 2 - s / 2;

        renderPill(renderer, x, y, width, s, theme.sliderRight.get());
        if (valueWidth <= 0) return;

        renderer.scissorStart(x, y, Math.min(valueWidth, width), s);
        if (ModernWidgetStyle.isModernScreen()) renderer.roundedQuad(x, y, width, s, s / 2, theme.menuAccent.get());
        else renderPill(renderer, x, y, width, s, theme.sliderLeft.get());
        renderer.scissorEnd();
    }
}
