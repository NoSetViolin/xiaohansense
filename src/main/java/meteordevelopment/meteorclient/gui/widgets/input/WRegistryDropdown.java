/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.widgets.input;

import meteordevelopment.meteorclient.gui.WidgetScreen;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.pressable.WPressable;
import meteordevelopment.meteorclient.utils.render.DisplayItemUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.locale.Language;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

import static com.mojang.blaze3d.platform.InputConstants.*;
import static meteordevelopment.meteorclient.MeteorClient.mc;
import static meteordevelopment.meteorclient.gui.themes.meteor.ModuleDetailStyle.*;
import static meteordevelopment.meteorclient.utils.Utils.getWindowHeight;
import static meteordevelopment.meteorclient.utils.Utils.getWindowWidth;

/** Searchable selector anchored to its setting. The popup is drawn after the settings view's clip ends. */
public final class WRegistryDropdown<T> extends WPressable {
    private final RegistrySelection<T> model;
    private final Map<T, ItemStack> icons = new HashMap<>();
    private Popup popup;
    private double hover;

    public WRegistryDropdown(RegistrySelection<T> model) {
        this.model = model;
    }

    @Override
    protected void onCalculateSize() {
        width = theme.scale(212);
        height = Math.max(theme.scale(30), theme.textHeight() + theme.scale(10));
    }

    @Override
    protected void onPressed(int button) {
        if (button != MOUSE_BUTTON_LEFT || !mouseOver || !(mc.gui.screen() instanceof WidgetScreen screen)) return;
        popup = new Popup(screen);
        screen.setPopup(popup);
    }

    @Override
    protected void onRender(GuiRenderer r, double mx, double my, double delta) {
        double u = theme.scale(1), cy = y + height / 2;
        hover = NeverloseUi.animate(theme, hover, mouseOver || popup != null ? 1 : 0, delta);
        Color ink = NeverloseUi.mix(text(theme), accent(theme), hover);
        NeverloseUi.glass(r, theme, x, y, width, height, 6 * u, NeverloseUi.cardSurface(theme),
            NeverloseUi.mix(rule(theme), accent(theme), hover * 0.65), 1);
        r.rotatedQuad(x + width - 19 * u, cy - 6 * u, 12 * u, 12 * u, popup == null ? 90 : -90, GuiRenderer.CHEVRON, ink);
        if (model.multiple == null) {
            T value = model.single == null ? null : model.single.get();
            String summary = model.level != null ? "Amplifiers" : value == null ? "None" : model.name.apply(value);
            double tx = x + 10 * u;
            if (value != null) tx = drawIcon(r, value, tx, cy, u);
            String title = NeverloseUi.fit(theme, summary, x + width - 27 * u - tx, 0.82);
            label(r, title, tx, cy, ink, 0.82);
            tooltip = title.equals(summary) ? null : summary;
            return;
        }
        StringJoiner names = new StringJoiner(", ");
        int count = 0;
        for (T value : model.multiple.get()) {
            if (!model.showInSummary(value)) continue;
            if (++count <= 3) names.add(model.name.apply(value));
        }
        String number = count > 1 ? Integer.toString(count) : "";
        double end = x + width - 27 * u;
        if (!number.isEmpty()) {
            end -= theme.textWidth(number) * 0.76;
            label(r, number, end, cy, accent(theme), 0.76);
            end -= 10 * u;
        }
        String summary = count == 0 ? "None" : names + (count > 3 ? "..." : "");
        label(r, NeverloseUi.fit(theme, summary, end - x - 10 * u, 0.82), x + 10 * u, cy,
            count == 0 ? muted(theme) : ink, 0.82);
    }

    private double drawIcon(GuiRenderer r, T value, double tx, double cy, double u) {
        if (model.icon == null) return tx;
        ItemStack icon = icons.computeIfAbsent(value, key -> {
            ItemStack stack = model.icon.apply(key);
            return stack.isEmpty() ? DisplayItemUtils.toStack(Items.BARRIER) : stack;
        });
        int ix = (int) Math.round(tx), iy = (int) Math.round(cy - 10 * u);
        r.post(() -> r.item(icon, ix, iy, (float) (1.25 * u), false));
        return tx + 28 * u;
    }

    private record Row<T>(String name, List<T> values, boolean heading) {}

    private final class Popup extends WWidget {
        private final WidgetScreen screen;
        private final WTextBox search;
        private final Column left = new Column(false), right = new Column(true);
        private final boolean dual = model.multiple != null;
        private Iterable<T> choices;
        private WTextBox editor;
        private T editing;
        private List<T> matches;
        private Language language;
        private double u, rowHeight, top, columnWidth, progress;
        private int visibleRows;
        private Column hovered, pressedColumn, dragging;
        private Row<T> pressedRow;
        private double dragOffset;

        Popup(WidgetScreen screen) {
            this.screen = screen;
            theme = WRegistryDropdown.this.theme;
            choices = model.choices();
            search = theme.textBox("", model.manual == null ? "Search" : "Search or enter ID and press Enter");
            search.init();
            search.action = this::filter;
            search.setFocused(true);
            filter();
        }

        private void layout() {
            var anchor = WRegistryDropdown.this;
            u = theme.scale(1);
            rowHeight = Math.max(1, Math.round(32 * u));
            width = Math.min((dual ? 476 : 322) * u, getWindowWidth() - 16 * u);
            columnWidth = (width - 16 * u) / (dual ? 2 : 1);
            x = Math.clamp(anchor.x + anchor.width - width, 8 * u, getWindowWidth() - width - 8 * u);
            double below = getWindowHeight() - anchor.y - anchor.height - 14 * u;
            double above = anchor.y - 14 * u;
            if (search.height == 0 || search.width != width - 24 * u) search.calculateSize();
            double header = search.height + (dual ? 42 : 16) * u;
            boolean up = below < header + 8 * u + 5 * rowHeight && above > below;
            visibleRows = Math.clamp((int) (((up ? above : below) - header - 8 * u) / rowHeight), 1, 9);
            int contentRows = Math.max(left.rows.size(), right.rows.size());
            visibleRows = Math.min(visibleRows, Math.max(1, contentRows));
            height = header + visibleRows * rowHeight + 8 * u;
            y = up ? anchor.y - 6 * u - height : anchor.y + anchor.height + 6 * u;
            top = y + header;
            search.x = x + 12 * u;
            search.y = y + 10 * u;
            search.width = width - 24 * u;
            search.calculateWidgetPositions();
            left.clampScroll();
            right.clampScroll();
        }

        private void filter() {
            language = Language.getInstance();
            matches = model.matches(choices, search.get().strip());
            left.first = right.first = 0;
            rebuild();
        }

        private void rebuild() {
            var selected = dual ? new HashSet<>(model.multiple.get()) : null;
            left.groups.clear();
            right.groups.clear();
            for (T value : matches) {
                Column column = dual && selected.contains(value) ? right : left;
                column.groups.computeIfAbsent(model.group.apply(value), _ -> new ArrayList<>()).add(value);
            }
            left.rebuild();
            right.rebuild();
            layout();
        }

        private void close() {
            finishEdit();
            search.setFocused(false);
            icons.clear();
            screen.setPopup(null);
            popup = null;
        }

        @Override
        protected void onRender(GuiRenderer r, double mx, double my, double delta) {
            if (language != Language.getInstance()) filter();
            layout();
            progress = NeverloseUi.animate(theme, progress, 1, delta * 2);
            r.tooltip = null;
            try (var ignored = r.fade(x - 20 * u, y - 20 * u, width + 40 * u, height + 44 * u, progress)) {
                r.scissorStart(0, 0, getWindowWidth(), getWindowHeight());
                if (NeverloseUi.effects(theme)) {
                    r.windowShadow(x, y + 4 * u, width, height, 13 * u, 14 * u, new Color(0, 0, 0, 94));
                }
                NeverloseUi.glass(r, theme, x, y, width, height, 13 * u, NeverloseUi.cardSurface(theme), track(theme), 1);
                search.render(r, mx, my, delta);
                left.draw(r, mx, my, delta);
                if (dual) {
                    r.quad(x + width / 2, top - 23 * u, 1, height - (top - y) + 10 * u, rule(theme));
                    right.draw(r, mx, my, delta);
                }
                r.scissorEnd();
            }
        }

        private Column columnAt(double mx, double my) {
            if (my < top || my >= top + visibleRows * rowHeight || mx < x + 8 * u || mx >= x + width - 8 * u) return null;
            return !dual || mx < x + width / 2 ? left : right;
        }

        @Override
        public void onMouseMoved(double mx, double my, double oldX, double oldY) {
            search.mouseMoved(mx, my, oldX, oldY);
            if (editor != null) editor.mouseMoved(mx, my, oldX, oldY);
            hovered = columnAt(mx, my);
            if (dragging != null) dragging.drag(my);
        }

        @Override
        public boolean onMouseClicked(MouseButtonEvent click, boolean doubled) {
            if (editor != null && editor.isOver(click.x(), click.y())) return editor.mouseClicked(click, doubled);
            finishEdit();
            if (!isOver(click.x(), click.y())) close();
            else if (search.isOver(click.x(), click.y())) search.mouseClicked(click, doubled);
            else if (click.button() == MOUSE_BUTTON_LEFT && hovered != null) {
                if (hovered.scrollbarAt(click.x())) {
                    dragging = hovered;
                    dragOffset = click.y() - dragging.thumbY();
                    if (dragOffset < 0 || dragOffset > dragging.thumbHeight()) dragOffset = dragging.thumbHeight() / 2;
                    dragging.drag(click.y());
                } else {
                    pressedColumn = hovered;
                    pressedRow = hovered.rowAt(click.y());
                    if (pressedRow != null && pressedRow.heading() && click.x() < hovered.start() + columnWidth - 88 * u) {
                        pressedRow = null;
                    }
                }
            }
            return true;
        }

        @Override
        public boolean onMouseReleased(MouseButtonEvent click) {
            search.mouseReleased(click);
            if (editor != null) editor.mouseReleased(click);
            if (pressedRow != null && click.button() == MOUSE_BUTTON_LEFT && pressedColumn == columnAt(click.x(), click.y())
                && pressedRow == pressedColumn.rowAt(click.y()) && !pressedColumn.scrollbarAt(click.x())) {
                T value = pressedRow.values().getFirst();
                if (dual) {
                    model.transfer(pressedRow.values(), pressedColumn == left);
                    rebuild();
                    (pressedColumn == left ? right : left).reveal(value);
                } else if (model.level != null) editLevel(value);
                else if (model.single.set(value)) close();
            }
            pressedRow = null;
            dragging = null;
            return true;
        }

        @Override
        public void onMenuHidden() {
            pressedRow = null;
            dragging = null;
            search.onMenuHidden();
            if (editor != null) editor.onMenuHidden();
        }

        @Override
        public boolean onMouseScrolled(double amount) {
            if (hovered != null && amount != 0) {
                finishEdit();
                hovered.first -= (int) Math.copySign(Math.max(1, Math.round(Math.abs(amount) * 3)), amount);
                hovered.clampScroll();
            }
            return true;
        }

        private void editLevel(T value) {
            search.setFocused(false);
            editing = value;
            editor = theme.textBox(Integer.toString(model.level.applyAsInt(value)), (_, c) -> c >= '0' && c <= '9');
            editor.init();
            editor.calculateSize();
            editor.setCursorMax();
            editor.setFocused(true);
        }

        private void finishEdit() {
            if (editor == null) return;
            try {
                model.setLevel.accept(editing, editor.get().isEmpty() ? 0 : Integer.parseInt(editor.get()));
            } catch (NumberFormatException ignored) {
                // Keep the previous value on integer overflow.
            }
            editor = null;
            editing = null;
            search.setFocused(true);
        }

        private void enter() {
            if (editor != null) finishEdit();
            else if (model.single != null && !matches.isEmpty()) {
                if (model.single.set(matches.getFirst())) close();
            } else if (model.manual != null && !search.get().isBlank()) {
                T value = model.manual.apply(search.get().strip());
                if (value == null) return;
                model.transfer(List.of(value), true);
                if (!matches.contains(value)) {
                    choices = model.choices();
                    filter();
                } else rebuild();
                right.reveal(value);
            }
        }

        @Override
        public boolean onKeyPressed(KeyEvent input) {
            if (input.key() == KEY_ESCAPE) close();
            else if (input.key() == KEY_RETURN || input.key() == KEY_NUMPADENTER) enter();
            else if (editor != null) editor.keyPressed(input);
            else search.keyPressed(input);
            return true;
        }

        @Override
        public boolean onKeyRepeated(KeyEvent input) {
            (editor == null ? search : editor).keyRepeated(input);
            return true;
        }

        @Override
        public boolean onCharTyped(CharacterEvent input) {
            (editor == null ? search : editor).charTyped(input);
            return true;
        }

        private final class Column {
            final boolean selected;
            final Map<String, List<T>> groups = new LinkedHashMap<>();
            final List<Row<T>> rows = new ArrayList<>();
            int first, count;

            Column(boolean selected) {
                this.selected = selected;
            }

            void rebuild() {
                rows.clear();
                count = 0;
                groups.forEach((group, values) -> {
                    if (!group.isEmpty()) rows.add(new Row<>(group, values, true));
                    for (T value : values) rows.add(new Row<>(model.name.apply(value), List.of(value), false));
                    count += values.size();
                });
                clampScroll();
            }

            void clampScroll() {
                first = Math.clamp(first, 0, Math.max(0, rows.size() - visibleRows));
            }

            void reveal(T value) {
                for (int i = 0; i < rows.size(); i++) {
                    Row<T> row = rows.get(i);
                    if (!row.heading() && row.values().getFirst() == value) {
                        first = Math.clamp(first, Math.max(0, i - visibleRows + 1), i);
                        return;
                    }
                }
            }

            Row<T> rowAt(double my) {
                int index = first + (int) ((my - top) / rowHeight);
                return index >= 0 && index < rows.size() ? rows.get(index) : null;
            }

            double start() { return selected ? x + width / 2 : x + 8 * u; }
            double thumbHeight() { return Math.max(18 * u, visibleRows * rowHeight * visibleRows / rows.size()); }
            double travel() { return visibleRows * rowHeight - thumbHeight(); }
            double thumbY() { return top + travel() * first / (rows.size() - visibleRows); }
            boolean scrollbarAt(double mx) { return rows.size() > visibleRows && mx >= start() + columnWidth - 10 * u; }

            void drag(double my) {
                first = (int) Math.round((my - top - dragOffset) / travel() * (rows.size() - visibleRows));
                clampScroll();
            }

            void draw(GuiRenderer r, double mx, double my, double delta) {
                double start = start(), end = start + columnWidth - 10 * u;
                Color highlight = accent(theme);
                if (dual) label(r, (selected ? "Selected  " : "Available  ") + count, start + 9 * u, top - 16 * u,
                    selected ? highlight : muted(theme), 0.76);
                if (rows.isEmpty()) label(r, search.get().isBlank() ? "None" : "No matches", start + 9 * u,
                    top + rowHeight / 2, muted(theme), 0.78);
                if (rows.size() > visibleRows) {
                    r.roundedQuad(end + 4 * u, thumbY(), 3 * u, thumbHeight(), 1.5 * u,
                        dragging == this || (hovered == this && scrollbarAt(mx)) ? highlight : track(theme));
                }
                for (int i = first; i < Math.min(rows.size(), first + visibleRows); i++) {
                    Row<T> row = rows.get(i);
                    double cy = top + (i - first + 0.5) * rowHeight;
                    boolean over = columnAt(mx, my) == this && rowAt(my) == row && !scrollbarAt(mx) && dragging == null;
                    if (row.heading() && mx < start + columnWidth - 88 * u) over = false;
                    if (over) r.roundedQuad(start + 3 * u, cy - rowHeight / 2 + u, end - start - 3 * u,
                        rowHeight - 2 * u, 7 * u, new Color(highlight.r, highlight.g, highlight.b, 34));
                    double tx = start + 10 * u;
                    if (row.heading()) {
                        label(r, row.name(), tx, cy, muted(theme), 0.72);
                        String action = selected ? "Clear" : "Select all";
                        label(r, action, end - 6 * u - theme.textWidth(action) * 0.69, cy, over ? highlight : muted(theme), 0.69);
                        continue;
                    }
                    T value = row.values().getFirst();
                    tx = drawIcon(r, value, tx, cy, u);
                    double textEnd = end - 5 * u;
                    if (model.level != null) {
                        textEnd -= 106 * u;
                        if (editing == value) {
                            editor.x = textEnd + 6 * u;
                            editor.y = cy - rowHeight / 2;
                            editor.width = 100 * u;
                            editor.height = rowHeight;
                            editor.calculateWidgetPositions();
                            editor.render(r, mx, my, delta);
                        } else {
                            String number = Integer.toString(model.level.applyAsInt(value));
                            label(r, number, end - 10 * u - theme.textWidth(number) * 0.8, cy, highlight, 0.8);
                        }
                    } else if (model.single != null && value.equals(model.single.get())) {
                        textEnd -= 20 * u;
                        r.icon(textEnd + 5 * u, cy - 7 * u, 14 * u, GuiRenderer.Icon.CHECK, highlight);
                    }
                    String title = NeverloseUi.fit(theme, row.name(), textEnd - tx, 0.8);
                    label(r, title, tx, cy, over ? highlight : text(theme), 0.8);
                    if (over && !title.equals(row.name())) r.tooltip(row.name());
                }
            }
        }
    }
}
