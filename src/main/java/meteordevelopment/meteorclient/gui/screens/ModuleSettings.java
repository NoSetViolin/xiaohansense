/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.screens;

import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.renderer.packer.GuiTexture;
import meteordevelopment.meteorclient.gui.screens.settings.ColorSettingScreen;
import meteordevelopment.meteorclient.gui.themes.meteor.ModuleDetailIcon;
import meteordevelopment.meteorclient.gui.themes.meteor.ModuleDetailStyle;
import meteordevelopment.meteorclient.gui.themes.meteor.ModuleDetailStyle.Lines;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.gui.utils.SettingsWidgetFactory;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.containers.WTable;
import meteordevelopment.meteorclient.gui.widgets.containers.WView;
import meteordevelopment.meteorclient.gui.widgets.input.WNumberEdit;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.gui.widgets.pressable.WCheckbox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WPressable;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT;
import static meteordevelopment.meteorclient.MeteorClient.mc;
import static meteordevelopment.meteorclient.gui.themes.meteor.ModuleDetailStyle.label;

/** Lays out visible settings in declaration order. Every line is a direct child of the scrolled view. */
final class ModuleSettings {
    private ModuleSettings() {}

    private enum Kind {
        Field(1, 92), Swatch(3, 96), Slider(2, 80);

        final int columns, height;

        Kind(int columns, int height) {
            this.columns = columns;
            this.height = height;
        }

        static Kind of(Setting<?> setting) {
            if (SettingsWidgetFactory.hasCustomFactory(setting)) return Field;
            if (setting instanceof ColorSetting) return Swatch;
            if (setting instanceof IntSetting i && !i.noSlider && i.sliderMax > i.sliderMin) return Slider;
            if (setting instanceof DoubleSetting d && !d.noSlider && d.sliderMax > d.sliderMin) return Slider;
            return Field;
        }
    }

    static void populate(WView view, SettingGroup group, double contentWidth) {
        List<WLine> lines = new ArrayList<>();
        WLine line = null;
        for (Setting<?> setting : group) {
            if (!setting.lastWasVisible) continue;
            Kind kind = Kind.of(setting);
            boolean wide = kind == Kind.Slider && view.theme.textWidth(setting.title) * 0.88 > view.theme.scale((contentWidth - 48) / 2 - 99);
            if (line == null || line.kind != kind || line.full || wide) {
                line = view.add(new WLine(kind, line != null && (kind != Kind.Slider || line.kind != Kind.Slider))).expandX().widget();
                lines.add(line);
            }
            line.full = wide || line.cells.size() + 1 == kind.columns;
            switch (kind) {
                case Swatch -> line.add(new WSwatch((ColorSetting) setting));
                case Slider -> line.add(new WNumber(setting));
                case Field -> {
                    WField field = line.add(new WField(setting.title, setting.description)).widget();
                    if (setting instanceof BoolSetting bool && !SettingsWidgetFactory.hasCustomFactory(setting)) {
                        WButton reset = field.editor.add(view.theme.button(GuiRenderer.RESET)).widget();
                        reset.tooltip = "Reset";
                        WCheckbox toggle = field.editor.add(new WSwitch(bool.get())).widget();
                        toggle.action = () -> bool.set(toggle.checked);
                        reset.action = () -> {
                            bool.reset();
                            toggle.checked = bool.get();
                        };
                        field.editor.reset = reset;
                    } else view.theme.addSettingEditor(field.editor, setting);
                }
            }
        }
        if (lines.size() > 4) for (WLine row : lines) row.compact = true;
    }

    static WTable moduleRow(WView view, String title, String description) {
        WLine line = view.add(new WLine(Kind.Field, !view.cells.isEmpty())).expandX().widget();
        line.compact = true;
        return line.add(new WField(title, description)).widget().editor;
    }

    private static final class WLine extends WContainer {
        final Kind kind;
        final boolean divider;
        boolean compact, full;

        WLine(Kind kind, boolean divider) {
            this.kind = kind;
            this.divider = divider;
        }

        @Override
        protected void onCalculateSize() {
            super.onCalculateSize();
            width = 0;
            height = Math.max(height + theme.scale(16), theme.scale(compact ? 70 : kind.height));
        }

        @Override
        protected void onCalculateWidgetPositions() {
            double gap = theme.scale(kind == Kind.Slider ? 42 : 22);
            double column = (width + gap) / cells.size() - gap;
            for (int i = 0; i < cells.size(); i++) {
                WWidget widget = cells.get(i).widget();
                widget.x = x + i * (column + gap);
                widget.width = column;
                widget.y = y + (height - widget.height) / 2;
            }
        }

        @Override
        protected void onRender(GuiRenderer r, double mx, double my, double delta) {
            if (divider) r.quad(x, y, width, 1, ModuleDetailStyle.rule(theme));
        }
    }

    static final class WSwitch extends WCheckbox {
        private double progress;

        WSwitch(boolean checked) {
            super(checked);
            progress = checked ? 1 : 0;
        }

        @Override
        protected void onCalculateSize() {
            width = theme.scale(35);
            height = theme.scale(30);
        }

        @Override
        protected void onRender(GuiRenderer r, double mx, double my, double delta) {
            progress = NeverloseUi.animate(theme, progress, checked ? 1 : 0, delta * 1.5);
            ModuleDetailStyle.toggle(r, theme, x, y + height / 2, progress, mouseOver);
        }
    }

    private static final class WEditor extends WTable {
        WButton reset;

        @Override
        protected void renderWidget(WWidget widget, GuiRenderer r, double mx, double my, double delta) {
            if (widget != reset || parent.mouseOver) super.renderWidget(widget, r, mx, my, delta);
        }
    }

    private static final class WField extends WContainer {
        private final String title, description;
        private String heading;
        private Lines summary;
        private boolean stacked;
        private WEditor editor;

        WField(String title, String description) {
            this.title = title;
            this.description = description;
        }

        @Override
        public void init() {
            editor = add(new WEditor()).widget();
            editor.horizontalSpacing = 8;
        }

        @Override
        protected void onCalculateSize() {
            // Large multi-line editors keep the entire row width and their own input handlers.
            stacked = editor.height > theme.scale(55) || editor.width > theme.scale(335);
            width = 0;
            height = stacked ? editor.height + theme.scale(68) : Math.max(editor.height, theme.scale(52));
        }

        @Override
        protected void onCalculateWidgetPositions() {
            if (stacked) {
                editor.width = width;
                editor.x = x;
                editor.y = y + height - editor.height;
            } else {
                if (editor.cells.stream().anyMatch(cell -> cell.widget() instanceof WTextBox || cell.widget() instanceof WNumberEdit)) editor.width = Math.max(editor.width, theme.scale(246));
                editor.x = x + width - editor.width;
                editor.y = y + (height - editor.height) / 2;
            }
            double space = stacked ? width : editor.x - x - theme.scale(20);
            heading = NeverloseUi.fit(theme, title, space, 0.96);
            summary = ModuleDetailStyle.wrap(theme, description, space, 0.76);
            tooltip = !heading.equals(title) || summary.clipped() ? title + "\n" + description : null;
        }

        @Override
        protected void onRender(GuiRenderer r, double mx, double my, double delta) {
            double cy = stacked ? y + theme.scale(30) : y + height / 2;
            double titleY = cy - theme.scale(summary.first().isBlank() ? 0 : summary.second().isEmpty() ? 11 : 17);
            label(r, heading, x, titleY, ModuleDetailStyle.text(theme), 0.96);
            if (summary.first().isBlank()) return;
            label(r, summary.first(), x, titleY + theme.scale(22), ModuleDetailStyle.muted(theme), 0.76);
            if (!summary.second().isEmpty()) label(r, summary.second(), x, titleY + theme.scale(38), ModuleDetailStyle.muted(theme), 0.76);
        }
    }

    /** Keep the factory's reset, keyboard entry, slider limits and on-release callbacks together. */
    private static final class WNumber extends WTable {
        final Setting<?> setting;
        private final GuiTexture icon;
        private WNumberEdit edit;
        private WWidget reset;
        private String title;

        WNumber(Setting<?> setting) {
            this.setting = setting;
            icon = ModuleDetailIcon.number(setting);
            tooltip = setting.description;
        }

        @Override
        public void init() {
            theme.addSettingEditor(this, setting);
            edit = (WNumberEdit) cells.getFirst().widget();
            edit.stackSlider();
            reset = cells.getLast().widget();
        }

        @Override
        protected void onCalculateSize() {
            width = 0;
            height = edit.height;
        }

        @Override
        protected void onCalculateWidgetPositions() {
            edit.x = x;
            edit.y = y;
            edit.width = width;
            reset.x = x;
            reset.width = theme.scale(18);
            reset.y = y + theme.scale(14) - reset.height / 2;
            title = NeverloseUi.fit(theme, setting.title, width - theme.scale(98), 0.88);
            if (!title.equals(setting.title)) tooltip = setting.title + " — " + setting.description;
        }

        @Override
        protected void renderWidget(WWidget widget, GuiRenderer r, double mx, double my, double delta) {
            if (widget != reset || mouseOver) super.renderWidget(widget, r, mx, my, delta);
        }

        @Override
        protected void onRender(GuiRenderer r, double mx, double my, double delta) {
            double u = theme.scale(1), cy = y + 14 * u;
            if (!mouseOver) r.quad(x, cy - 8 * u, 16 * u, 16 * u, icon, ModuleDetailStyle.muted(theme));
            label(r, title, x + 24 * u, cy, ModuleDetailStyle.text(theme), 0.88);
        }
    }

    static final class WSwatch extends WPressable {
        private static final HexFormat HEX = HexFormat.of().withUpperCase();
        final ColorSetting setting;
        private int lastColor;
        private Lines title;
        private String hex;

        WSwatch(ColorSetting setting) {
            this.setting = setting;
            tooltip = setting.title + " — " + setting.description + " Right-click to reset.";
        }

        @Override
        protected void onCalculateSize() {
            width = 0;
            height = theme.scale(56);
        }

        @Override
        protected void onCalculateWidgetPositions() {
            title = ModuleDetailStyle.wrap(theme, setting.title, width - theme.scale(69), 0.84);
        }

        @Override
        public boolean onMouseReleased(MouseButtonEvent click) {
            if (!pressed) return false;
            pressed = false;
            if (!isOver(click.x(), click.y())) return true;
            if (click.button() == MOUSE_BUTTON_LEFT) mc.gui.setScreen(new ColorSettingScreen(theme, setting));
            else if (click.button() == MOUSE_BUTTON_RIGHT) setting.reset();
            return true;
        }

        @Override
        protected void onRender(GuiRenderer r, double mx, double my, double delta) {
            double u = theme.scale(1), cy = y + height / 2;
            Color color = setting.get();
            if (hex == null || lastColor != color.getPacked()) {
                lastColor = color.getPacked();
                int rgb = (color.r << 16) | (color.g << 8) | color.b;
                hex = "#" + (color.a == 255 ? HEX.toHexDigits(rgb, 6) : HEX.toHexDigits((rgb << 8) | color.a));
            }
            double size = 36 * u;
            Color border = mouseOver ? ModuleDetailStyle.accent(theme) : ModuleDetailStyle.track(theme);
            r.roundedQuad(x, cy - size / 2, size, size, size / 2, color);
            r.roundedOutline(x, cy - size / 2, size, size, size / 2, mouseOver ? 2 * u : u, border);
            Color text = mouseOver ? ModuleDetailStyle.accent(theme) : ModuleDetailStyle.text(theme);
            boolean twoLines = !title.second().isEmpty();
            label(r, title.first(), x + 48 * u, cy - (twoLines ? 18 : 9) * u, text, 0.84);
            if (twoLines) label(r, title.second(), x + 48 * u, cy - u, text, 0.84);
            label(r, hex, x + 48 * u, cy + (twoLines ? 17 : 10) * u, ModuleDetailStyle.muted(theme), 0.74);
            double tip = x + width - 7 * u;
            Color arrow = mouseOver ? ModuleDetailStyle.accent(theme) : ModuleDetailStyle.muted(theme);
            r.line(tip - 4 * u, cy - 2 * u, tip, cy + 2 * u, arrow);
            r.line(tip, cy + 2 * u, tip + 4 * u, cy - 2 * u, arrow);
        }
    }
}
