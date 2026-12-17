/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.screens;

import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.renderer.packer.GuiTexture;
import meteordevelopment.meteorclient.gui.themes.meteor.ModuleDetailIcon;
import meteordevelopment.meteorclient.gui.themes.meteor.ModuleDetailStyle;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;

/** A measured, single-line strip. Arrows and the wheel step through overflowing groups. */
final class WModuleTabs extends WWidget {
    private static final double SIZE = 0.85;
    private final List<Tab> tabs = new ArrayList<>();
    private final Consumer<SettingGroup> select;
    private int selected, first, end, pressed = -1;
    private boolean overflow;
    private double iconSpace, underline = -1, length;

    WModuleTabs(Consumer<SettingGroup> select) {
        this.select = select;
    }

    void update(List<SettingGroup> groups, SettingGroup current) {
        tabs.clear();
        for (SettingGroup group : groups) tabs.add(new Tab(group));
        tabs.add(new Tab(null));
        selected = current == null ? groups.size() : groups.indexOf(current);
        pressed = -1;
        invalidate();
    }

    @Override
    protected void onCalculateSize() {
        height = theme.scale(45);
    }

    @Override
    protected void onCalculateWidgetPositions() {
        double u = theme.scale(1);
        double gap = 16 * u;
        double total = -gap;
        for (Tab tab : tabs) {
            tab.width = theme.textWidth(tab.name) * SIZE;
            total += tab.width + gap;
        }
        // On crowded strips the glyphs yield to the group names before scrolling is needed.
        iconSpace = total + 22 * u * tabs.size() <= width ? 22 * u : 0;
        for (Tab tab : tabs) tab.width += iconSpace;
        overflow = total > width;
        double available = width - (overflow ? 64 * u : 0);
        first = overflow ? Math.min(first, selected) : 0;
        // Keep the active item visible and use spare room on the left after a resize.
        double occupied = -gap;
        for (int i = first; i <= selected; i++) occupied += Math.min(available, tabs.get(i).width) + gap;
        while (occupied > available && first < selected) occupied -= Math.min(available, tabs.get(first++).width) + gap;
        while (first > 0 && occupied + gap + tabs.get(first - 1).width <= available) occupied += gap + tabs.get(--first).width;

        end = first;
        double used = -gap;
        while (end < tabs.size()) {
            Tab tab = tabs.get(end);
            tab.width = Math.min(available, tab.width);
            if (end > first && used + gap + tab.width > available) break;
            tab.display = NeverloseUi.fit(theme, tab.name, tab.width - iconSpace + 0.01, SIZE);
            used += gap + tab.width;
            end++;
        }
        if (end - first > 1) gap += Math.min(17 * u, (available - used) / (end - first - 1));
        double left = 0;
        for (int i = first; i < end; i++) {
            Tab tab = tabs.get(i);
            tab.left = left;
            left += tab.width + gap;
        }
    }

    private int hit(double mx, double my) {
        if (!isOver(mx, my)) return -1;
        double local = mx - x;
        if (overflow && local >= width - theme.scale(56)) return tabs.size() + (local >= width - theme.scale(28) ? 1 : 0);
        for (int i = first; i < end; i++) {
            Tab tab = tabs.get(i);
            if (local >= tab.left - theme.scale(6) && local < tab.left + tab.width + theme.scale(6)) return i;
        }
        return -1;
    }

    @Override
    public boolean onMouseClicked(MouseButtonEvent click, boolean doubled) {
        if (click.button() != MOUSE_BUTTON_LEFT) return false;
        pressed = hit(click.x(), click.y());
        return pressed >= 0;
    }

    @Override
    public void onMenuHidden() {
        pressed = -1;
    }

    @Override
    public boolean onMouseReleased(MouseButtonEvent click) {
        if (click.button() != MOUSE_BUTTON_LEFT || pressed < 0) return false;
        int target = pressed;
        pressed = -1;
        if (hit(click.x(), click.y()) == target) {
            choose(target < tabs.size() ? target : target == tabs.size() ? first - 1 : end);
        }
        return true;
    }

    @Override
    public boolean onMouseScrolled(double amount) {
        if (!mouseOver || amount == 0) return false;
        choose(selected + (amount > 0 ? -1 : 1));
        return true;
    }

    private void choose(int index) {
        if (index >= 0 && index < tabs.size() && index != selected) select.accept(tabs.get(index).group);
    }

    @Override
    protected void onRender(GuiRenderer r, double mx, double my, double delta) {
        double u = theme.scale(1), cy = y + height / 2;
        int hover = hit(mx, my);
        tooltip = null;
        Color accent = ModuleDetailStyle.accent(theme);
        r.quad(x, y + height - 1, width, 1, ModuleDetailStyle.rule(theme));
        for (int i = first; i < end; i++) {
            Tab tab = tabs.get(i);
            Color color = i == selected ? accent : i == hover ? ModuleDetailStyle.text(theme) : ModuleDetailStyle.muted(theme);
            double tx = x + tab.left;
            if (hover == i && !tab.display.equals(tab.name)) tooltip = tab.name;
            if (iconSpace > 0) r.quad(tx, cy - 7.5 * u, 15 * u, 15 * u, tab.icon, color);
            ModuleDetailStyle.label(r, tab.display, tx + iconSpace, cy, color, SIZE);
        }
        if (overflow) {
            arrow(r, x + width - 42 * u, cy, -u, first > 0, hover == tabs.size());
            arrow(r, x + width - 14 * u, cy, u, end < tabs.size(), hover == tabs.size() + 1);
        }
        Tab active = tabs.get(selected);
        underline = underline < 0 ? active.left : NeverloseUi.animate(theme, underline, active.left, delta * 1.6);
        length = length == 0 ? active.width : NeverloseUi.animate(theme, length, active.width, delta * 1.6);
        r.roundedQuad(x + underline, y + height - 2.6 * u, length, 2.6 * u, 1.3 * u, accent);
    }

    private void arrow(GuiRenderer r, double x, double y, double u, boolean enabled, boolean hover) {
        Color color = !enabled ? ModuleDetailStyle.track(theme) : hover ? ModuleDetailStyle.accent(theme) : ModuleDetailStyle.muted(theme);
        double size = Math.abs(u) * 11;
        r.rotatedQuad(x - size / 2, y - size / 2, size, size, u < 0 ? 180 : 0, GuiRenderer.CHEVRON, color);
    }

    private static final class Tab {
        final SettingGroup group;
        final String name;
        final GuiTexture icon;
        String display;
        double left, width;

        Tab(SettingGroup group) {
            this.group = group;
            name = group == null ? "Module" : group.name;
            icon = ModuleDetailIcon.group(group);
        }
    }
}
