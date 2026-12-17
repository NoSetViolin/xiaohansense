/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.themes.meteor.widgets.input;

import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorWidget;
import meteordevelopment.meteorclient.gui.themes.meteor.ModuleDetailStyle;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.gui.widgets.input.WDropdown;
import meteordevelopment.meteorclient.utils.render.color.Color;

import static meteordevelopment.meteorclient.gui.themes.meteor.ModernWidgetStyle.isModuleDetails;

public class WMeteorDropdown<T> extends WDropdown<T> implements MeteorWidget {
    public WMeteorDropdown(T[] values, T value) {
        super(values, value);
    }

    @Override
    public double pad() {
        return isModuleDetails() ? theme.scale(8) : super.pad();
    }

    @Override
    protected void onCalculateSize() {
        if (!isModuleDetails()) {
            super.onCalculateSize();
            return;
        }

        double pad = pad();
        maxValueWidth = 0;
        for (T value : values) {
            String text = value.toString();
            maxValueWidth = Math.max(maxValueWidth, theme.textWidth(text));
        }

        root.calculateSize();
        double textHeight = theme.textHeight();
        width = pad + maxValueWidth + pad + textHeight + pad;
        height = Math.max(theme.scale(30), pad + textHeight + pad);
        root.width = width;
    }

    @Override
    protected WDropdownRoot createRootWidget() {
        return new WRoot();
    }

    @Override
    protected WDropdownValue createValueWidget() {
        return new WValue();
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        MeteorGuiTheme theme = theme();
        double pad = pad();
        double s = theme.textHeight();
        String text = get().toString();
        double w = theme.textWidth(text);
        if (isModuleDetails()) {
            double cy = y + height / 2;
            double size = theme.scale(12);
            Color color = expanded || mouseOver ? ModuleDetailStyle.accent(theme) : ModuleDetailStyle.text(theme);
            ModuleDetailStyle.label(renderer, text, x + width - theme.scale(27) - w * 0.88, cy, color, 0.88);
            renderer.rotatedQuad(x + width - size - theme.scale(4), cy - size / 2, size, size,
                expanded ? -90 : 90, GuiRenderer.CHEVRON, color);
            return;
        }
        renderBackground(renderer, this, pressed, mouseOver);
        renderer.text(text, x + pad + maxValueWidth / 2 - w / 2, y + height / 2 - s / 2,
            theme.textColor.get(), false);
        renderer.rotatedQuad(x + pad + maxValueWidth + pad, y + height / 2 - s / 2, s, s, 0,
            GuiRenderer.TRIANGLE, theme.textColor.get());
    }

    private static class WRoot extends WDropdownRoot implements MeteorWidget {
        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            MeteorGuiTheme theme = theme();
            if (isModuleDetails()) {
                NeverloseUi.glass(renderer, theme, x, y, width, height, theme.scale(9),
                    NeverloseUi.cardSurface(theme), ModuleDetailStyle.track(theme), 1);
                return;
            }
            renderBackground(renderer, this, theme.outlineColor.get(), theme.backgroundColor.get());
        }
    }

    private class WValue extends WDropdownValue implements MeteorWidget {
        @Override
        protected void onCalculateSize() {
            double pad = pad();
            boolean material = isModuleDetails();
            String text = value.toString();

            width = pad + theme.textWidth(text) + pad;
            height = material ? Math.max(theme.scale(30), pad + theme.textHeight() + pad)
                : pad + theme.textHeight() + pad;
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            MeteorGuiTheme theme = theme();
            if (isModuleDetails()) {
                boolean selected = value.equals(get());
                Color ink = selected || mouseOver ? ModuleDetailStyle.accent(theme) : ModuleDetailStyle.text(theme);
                double cy = y + height / 2;
                ModuleDetailStyle.label(renderer, value.toString(), x + theme.scale(9), cy, ink, 0.83);
                double size = theme.scale(12);
                if (selected) renderer.quad(x + width - size - theme.scale(7), cy - size / 2, size, size, GuiRenderer.CHECK, ink);
                return;
            }

            Color color = theme.backgroundColor.get(pressed, mouseOver, true);
            int preA = color.a;
            color.a += color.a / 2;
            color.validate();

            renderBackground(renderer, this, theme.outlineColor.get(false, mouseOver), color);

            color.a = preA;

            String text = value.toString();
            double textWidth = theme.textWidth(text);
            double textHeight = theme.textHeight();
            renderer.text(text, x + width / 2 - textWidth / 2, y + height / 2 - textHeight / 2,
                theme.textColor.get(), false);
        }
    }
}
