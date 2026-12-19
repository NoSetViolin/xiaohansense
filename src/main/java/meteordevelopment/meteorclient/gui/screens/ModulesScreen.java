/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.screens;

import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.renderer.MenuWindowPosition;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.tabs.TabScreen;
import meteordevelopment.meteorclient.gui.tabs.Tabs;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.widgets.WProfileMenu;
import meteordevelopment.meteorclient.gui.themes.meteor.widgets.input.WMeteorTextBox;
import meteordevelopment.meteorclient.gui.themes.meteor.widgets.pressable.WThemeModeButton;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WPressable;
import meteordevelopment.meteorclient.systems.config.Config;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.misc.NbtUtils;
import meteordevelopment.meteorclient.utils.misc.input.Input;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.apache.commons.lang3.SystemUtils;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static meteordevelopment.meteorclient.MeteorClient.mc;
import static meteordevelopment.meteorclient.utils.Utils.getWindowHeight;
import static meteordevelopment.meteorclient.utils.Utils.getWindowWidth;
import static com.mojang.blaze3d.platform.InputConstants.*;

/** The module browser, laid out on the original Neverlose 830 x 580 design grid. */
public class ModulesScreen extends TabScreen {
    private static final int MODULE_COLUMNS = 4;
    private static final int MODULE_ROWS = 4;
    private static final int MODULES_PER_PAGE = MODULE_COLUMNS * MODULE_ROWS;
    private static final double MODULE_GRID_WIDTH = 590;
    private static final double MODULE_GRID_HEIGHT = 384;
    private static final double MODULE_CARD_HEIGHT = 60;
    private static final double MODULE_CARD_GAP = 12;
    private static final double MODULE_ROW_GAP = 20;
    private static String lastNavigationTitle = "Combat";
    private WNeverlosePanel panel;

    public ModulesScreen(GuiTheme theme) {
        super(theme, Tabs.get().getFirst());
    }

    @Override
    public void initWidgets() {
        if (theme instanceof MeteorGuiTheme meteorTheme) meteorTheme.applyModernPalette();
        panel = add(new WNeverlosePanel()).widget();
    }

    /** Refresh module cards after a profile is applied while preserving search and page state. */
    public void refreshAfterProfileSwitch() {
        if (panel != null) panel.refreshModules();
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent value) {
        if (locked) return false;
        boolean control = SystemUtils.IS_OS_MAC
            ? Input.modsMatch(value.modifiers(), MOD_SUPER)
            : Input.modsMatch(value.modifiers(), MOD_CONTROL);
        if (control && value.key() == KEY_F && panel != null && !panel.profile.isOpen()) {
            panel.focusSearch();
            return true;
        }
        return super.keyPressed(value);
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent input) {
        int c = input.codepoint();
        if (!locked && panel != null && !panel.profile.isOpen() && !panel.search.isFocused()
            && (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z')) {
            panel.focusSearch();
        }
        return super.charTyped(input);
    }

    @Override
    public boolean toClipboard() {
        return NbtUtils.toClipboard(Modules.get());
    }

    @Override
    public boolean fromClipboard() {
        return NbtUtils.fromClipboard(Modules.get());
    }

    private final class WNeverlosePanel extends WContainer {
        private final List<NavigationItem> navigation = new ArrayList<>();
        private final List<WNavigationTab> tabs = new ArrayList<>();
        private NavigationItem selected;
        private NavigationItem selectedBeforeSearch;
        private WTextBox search;
        private WThemeModeButton mode;
        private WModuleGrid moduleGrid;
        private WProfileMenu profile;
        private int modulePage;
        private int pageCount = 1;
        private List<Module> visibleModules = List.of();
        private boolean searchActive;
        private double dragOffsetX, dragOffsetY;
        private boolean dragging;

        @Override
        public boolean render(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            if (super.render(renderer, mouseX, mouseY, delta)) return true;
            for (WNavigationTab tab : tabs) tab.renderLabel(renderer);
            return false;
        }

        @Override
        public void init() {
            buildNavigation();
            search = add(theme.textBox("", "Search modules")).widget();
            if (search instanceof WMeteorTextBox textBox) textBox.pill = true;
            search.action = this::onSearchChanged;
            mode = add(new WThemeModeButton()).widget();

            for (NavigationItem item : navigation) tabs.add(add(new WNavigationTab(item)).widget());

            moduleGrid = add(new WModuleGrid()).widget();
            profile = add(new WProfileMenu("Local profile")).widget();
            refreshModules();
            ModulesScreen.this.taskAfterRender = this::refreshModules;
        }

        @Override
        protected boolean propagateEvents(WWidget widget) {
            return widget == profile || !profile.isOpen();
        }

        private void buildNavigation() {
            String[] definitions = { "Combat", "Player", "Movement", "Render", "World", "Misc" };

            for (String definition : definitions) {
                for (Category category : Modules.loopCategories()) {
                    if (category.name.equalsIgnoreCase(definition)
                        && Modules.get().getGroup(category).stream().anyMatch(this::isVisible)) {
                        navigation.add(new NavigationItem(category.name, category, false));
                        break;
                    }
                }
            }

            navigation.add(new NavigationItem("All Modules", null, false));
            navigation.add(new NavigationItem("Favorites", null, true));
            selected = findNavigation(lastNavigationTitle);
            if (selected == null) selected = navigation.getFirst();
            lastNavigationTitle = selected.title;
        }

        private boolean isVisible(Module module) {
            return !Config.get().hiddenModules.get().contains(module);
        }

        private NavigationItem findNavigation(String title) {
            for (NavigationItem item : navigation) if (item.title.equalsIgnoreCase(title)) return item;
            return null;
        }

        private boolean isAllModules(NavigationItem item) {
            return item.category == null && !item.favorite;
        }

        private void select(NavigationItem item) {
            if (searchActive && !isAllModules(item)) {
                search.set("");
                searchActive = false;
                selectedBeforeSearch = null;
            }
            if (selected == item) return;
            selected = item;
            lastNavigationTitle = item.title;
            modulePage = 0;
            refreshModules();
        }

        private void onSearchChanged() {
            boolean hasFilter = !search.get().trim().isEmpty();
            if (hasFilter && !searchActive) {
                searchActive = true;
                selectedBeforeSearch = selected;
                NavigationItem all = findNavigation("All Modules");
                if (all != null) selected = all;
            } else if (!hasFilter && searchActive) {
                searchActive = false;
                if (selectedBeforeSearch != null) selected = selectedBeforeSearch;
                selectedBeforeSearch = null;
            }
            modulePage = 0;
            refreshModules();
        }

        private List<Module> filteredModules() {
            String filter = search == null ? "" : search.get().trim().toLowerCase(Locale.ROOT);
            boolean globalSearch = !filter.isEmpty();
            List<Module> modules = new ArrayList<>();

            for (Module module : Modules.get().getAll()) {
                if (!isVisible(module)) continue;
                if (!globalSearch && selected.favorite && !module.favorite) continue;
                if (!globalSearch && selected.category != null && !selected.category.equals(module.category)) continue;
                if (!filter.isEmpty() && !module.title.toLowerCase(Locale.ROOT).contains(filter)
                    && !module.description.toLowerCase(Locale.ROOT).contains(filter)) continue;
                modules.add(module);
            }
            modules.sort(Comparator.comparing(module -> module.title, String.CASE_INSENSITIVE_ORDER));
            return modules;
        }

        private void refreshModules() {
            if (moduleGrid == null) return;
            List<Module> modules = filteredModules();
            visibleModules = modules;
            pageCount = Math.max(1, (modules.size() + MODULES_PER_PAGE - 1) / MODULES_PER_PAGE);
            modulePage = Math.clamp(modulePage, 0, pageCount - 1);
            moduleGrid.clear();
            int start = modulePage * MODULES_PER_PAGE;
            for (int i = start; i < Math.min(start + MODULES_PER_PAGE, modules.size()); i++) {
                moduleGrid.add(new WModuleCard(modules.get(i)));
            }
            invalidate();
        }

        private void changePage(int direction) {
            int next = Math.clamp(modulePage + direction, 0, pageCount - 1);
            if (next == modulePage) return;
            modulePage = next;
            refreshModules();
        }

        private void focusSearch() {
            search.setCursorMax();
            search.setFocused(true);
        }

        private double s(double value) {
            return NeverloseUi.s(theme, value);
        }

        @Override
        protected void onCalculateSize() {
            width = s(NeverloseUi.DESIGN_WIDTH);
            height = s(NeverloseUi.DESIGN_HEIGHT);
        }

        @Override
        protected void onCalculateWidgetPositions() {
            var position = MenuWindowPosition.place(width, height);
            x = position.x();
            y = position.y();

            search.x = x + s(434);
            search.y = y + s(29);
            search.width = s(322);
            search.height = s(34);
            mode.x = x + s(772);
            mode.y = y + s(29);
            mode.width = s(34);
            mode.height = s(34);

            double tabY = y + s(114);
            int libraryIndex = 0;
            for (int i = 0; i < tabs.size(); i++) {
                WNavigationTab tab = tabs.get(i);
                if (tab.item.category == null) tabY = y + s(422 + libraryIndex++ * 42);
                tab.x = x + s(12);
                tab.y = tabY;
                tab.width = s(168);
                tab.height = s(36);
                tabY += s(42);
            }

            moduleGrid.x = x + s(216);
            moduleGrid.y = y + s(112);
            moduleGrid.width = s(MODULE_GRID_WIDTH);
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            NeverloseUi.window(renderer, theme, x, y, width, height);
            renderer.quad(x + s(192), y, s(1), height, NeverloseUi.separator(theme));
            renderer.quad(x + s(216), y + s(94), width - s(240), s(1), NeverloseUi.separator(theme));

            NeverloseUi.brand(renderer, theme, x, y);
            renderer.textScaled("CATEGORIES", x + s(24), y + s(96), NeverloseUi.muted(theme), 0.68);
            renderer.textScaled("LIBRARY", x + s(24), y + s(401), NeverloseUi.muted(theme), 0.68);

            renderer.textScaled(NeverloseUi.fit(theme, selected.title, s(206), 1.5), x + s(216), y + s(24), NeverloseUi.text(theme), 1.5);
            int active = 0;
            for (Module module : visibleModules) if (module.isActive()) active++;
            renderer.textScaled(visibleModules.size() + " modules  /  " + active + " enabled", x + s(216), y + s(58), NeverloseUi.muted(theme), 0.78);

            double footerY = y + s(550), footerScale = 0.72;
            double left = moduleGrid.x, right = left + moduleGrid.width;
            Color muted = NeverloseUi.muted(theme);
            String pageLabel = (pageCount > 1 ? "Scroll to change page   " : "") + (modulePage + 1) + " / " + pageCount;
            String hint = "Right click to configure";
            renderer.textScaled("Left click to toggle", left, footerY, muted, footerScale);
            renderer.textScaled(pageLabel, (left + right - theme.textWidth(pageLabel) * footerScale) / 2, footerY, muted, footerScale);
            renderer.textScaled(hint, right - theme.textWidth(hint) * footerScale, footerY, muted, footerScale);
        }

        @Override
        public boolean onMouseClicked(MouseButtonEvent click, boolean doubled) {
            if (!doubled && click.button() == MOUSE_BUTTON_LEFT && click.x() >= x && click.x() <= x + width
                && click.y() >= y && click.y() <= y + s(94)) {
                dragging = true;
                dragOffsetX = click.x() - x;
                dragOffsetY = click.y() - y;
                return true;
            }
            return false;
        }

        @Override
        public void onMenuHidden() {
            dragging = false;
        }

        @Override
        public boolean onMouseReleased(MouseButtonEvent click) {
            if (dragging && click.button() == MOUSE_BUTTON_LEFT) {
                dragging = false;
                return true;
            }
            return false;
        }

        @Override
        public void onMouseMoved(double mouseX, double mouseY, double lastMouseX, double lastMouseY) {
            if (!dragging) return;
            double nextX = Math.clamp(mouseX - dragOffsetX, 0, Math.max(0, getWindowWidth() - width));
            double nextY = Math.clamp(mouseY - dragOffsetY, 0, Math.max(0, getWindowHeight() - height));
            move(nextX - x, nextY - y);
            MenuWindowPosition.moved(x, y);
        }

        private final class WNavigationTab extends WPressable {
            private final NavigationItem item;
            private double selection;
            private double hover;

            private WNavigationTab(NavigationItem item) {
                this.item = item;
                selection = selected == item ? 1 : 0;
            }

            @Override
            protected void onCalculateSize() {
                width = s(170);
                height = s(31);
            }

            @Override
            protected void onPressed(int button) {
                if (button == MOUSE_BUTTON_LEFT) select(item);
            }

            @Override
            protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
                boolean active = selected == item;
                selection = NeverloseUi.animate(theme, selection, active ? 1 : 0, delta);
                hover = NeverloseUi.animate(theme, hover, mouseOver ? 1 : 0, delta);
                if (selection > 0 || hover > 0) {
                    Color selectedFill = NeverloseUi.activeSurface(theme);
                    Color fill = NeverloseUi.mix(NeverloseUi.buttonHover(theme), selectedFill, selection);
                    fill.a = 196;
                    NeverloseUi.glass(renderer, theme, x, y, width, height, s(8), fill, Math.max(selection, hover));
                }
                NeverloseUi.icon(renderer, item.title, x + s(12), y + height / 2 - s(8), s(16),
                    NeverloseUi.mix(NeverloseUi.muted(theme), NeverloseUi.accent(theme), selection));
            }

            private void renderLabel(GuiRenderer renderer) {
                renderer.text(item.title, x + s(38), y + height / 2 - theme.textHeight() / 2,
                    NeverloseUi.mix(NeverloseUi.muted(theme), NeverloseUi.text(theme), selection), false);
            }
        }

        private final class WModuleGrid extends WContainer {
            @Override
            public boolean render(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
                if (super.render(renderer, mouseX, mouseY, delta)) return true;
                // Cards never overlap: batch all glass surfaces, then all labels.
                for (var cell : cells) ((WModuleCard) cell.widget()).renderTitle(renderer);
                return false;
            }

            @Override
            protected void onCalculateSize() {
                width = s(MODULE_GRID_WIDTH);
                height = s(MODULE_GRID_HEIGHT);
            }

            @Override
            protected void onCalculateWidgetPositions() {
                double cardWidth = (width - s((MODULE_COLUMNS - 1) * MODULE_CARD_GAP)) / MODULE_COLUMNS;
                double cardsHeight = s(MODULE_ROWS * MODULE_CARD_HEIGHT + (MODULE_ROWS - 1) * MODULE_ROW_GAP);
                double cardsY = y + (height - cardsHeight) / 2;
                for (int i = 0; i < cells.size(); i++) {
                    var card = cells.get(i).widget();
                    card.x = x + (i % MODULE_COLUMNS) * (cardWidth + s(MODULE_CARD_GAP));
                    card.y = cardsY + (i / MODULE_COLUMNS) * s(MODULE_CARD_HEIGHT + MODULE_ROW_GAP);
                    card.width = cardWidth;
                    card.height = s(MODULE_CARD_HEIGHT);
                }
            }

            @Override
            public boolean onMouseScrolled(double amount) {
                if (!mouseOver || amount == 0) return false;
                changePage(amount < 0 ? 1 : -1);
                return true;
            }

            @Override
            protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
                if (!cells.isEmpty()) return;
                String message = "No modules found";
                renderer.textScaled(message, x + width / 2 - theme.textWidth(message) * 0.85 / 2,
                    y + height / 2 - theme.textHeight() * 0.85 / 2, NeverloseUi.muted(theme), 0.85);
            }
        }

        private final class WModuleCard extends WPressable {
            private final Module module;
            private double anim;
            private double hover;
            private double press;
            private int pressedButton = -1;
            private double titleWidth = -1, titleScale, firstWidth, secondWidth, titleHeight, lineHeight;
            private String firstLine, secondLine;

            private WModuleCard(Module module) {
                this.module = module;
                anim = module.isActive() ? 1 : 0;
            }

            @Override
            protected void onCalculateSize() {
                width = s((MODULE_GRID_WIDTH - (MODULE_COLUMNS - 1) * MODULE_CARD_GAP) / MODULE_COLUMNS);
                height = s(MODULE_CARD_HEIGHT);
                titleWidth = -1;
            }

            @Override
            public boolean onMouseClicked(MouseButtonEvent click, boolean doubled) {
                if (!isOver(click.x(), click.y())
                    || (click.button() != MOUSE_BUTTON_LEFT && click.button() != MOUSE_BUTTON_RIGHT)) return false;
                pressedButton = click.button();
                pressed = true;
                return true;
            }

            @Override
            public boolean onMouseReleased(MouseButtonEvent click) {
                if (!pressed || click.button() != pressedButton) return false;
                pressed = false;
                pressedButton = -1;
                if (isOver(click.x(), click.y())) onPressed(click.button());
                return true;
            }

            @Override
            protected void onPressed(int button) {
                if (button == MOUSE_BUTTON_LEFT) {
                    module.toggle();
                    module.sendToggledMsg();
                }
                else if (button == MOUSE_BUTTON_RIGHT) mc.gui.setScreen(theme.moduleScreen(module));
            }

            @Override
            protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
                anim = NeverloseUi.animate(theme, anim, module.isActive() ? 1 : 0, delta);
                hover = NeverloseUi.animate(theme, hover, mouseOver ? 1 : 0, delta);
                press = NeverloseUi.animate(theme, press, pressed && mouseOver ? 1 : 0, delta);

                // Fill and outline share the window's radius and the card's exact hit bounds.
                double radius = s(NeverloseUi.WINDOW_RADIUS);
                Color fill = NeverloseUi.mix(NeverloseUi.cardSurface(theme), NeverloseUi.activeSurface(theme), anim);
                fill = NeverloseUi.mix(fill, NeverloseUi.activeSurface(theme), hover * 0.16 + press * 0.12);
                Color border = NeverloseUi.mix(NeverloseUi.border(theme), NeverloseUi.borderHover(theme), hover);
                Color activeBorder = NeverloseUi.isLight(theme) ? new Color(0, 0, 0, 70) : new Color(255, 255, 255, 74);
                border = NeverloseUi.mix(border, activeBorder, anim);
                NeverloseUi.glass(renderer, theme, x, y, width, height, radius, fill, border, 1);
            }

            private void renderTitle(GuiRenderer renderer) {
                if (titleWidth != width || titleScale != s(1)) updateTitle();
                double textY = y + (height - titleHeight - (secondLine == null ? 0 : lineHeight)) / 2;
                Color color = NeverloseUi.text(theme);
                renderer.textScaled(firstLine, x + (width - firstWidth) / 2, textY, color, 0.95);
                if (secondLine != null) renderer.textScaled(secondLine, x + (width - secondWidth) / 2,
                    textY + lineHeight, color, 0.95);
            }

            private void updateTitle() {
                titleWidth = width;
                titleScale = s(1);
                tooltip = null;
                String text = module.title;
                double maxWidth = width - s(28);
                double scale = 0.95;
                titleHeight = theme.textHeight() * scale;
                lineHeight = s(19);
                firstLine = text;
                secondLine = null;
                firstWidth = theme.textWidth(text) * scale;
                if (firstWidth <= maxWidth) return;
                int end = text.length();
                while (end > 0 && theme.textWidth(text.substring(0, end)) * scale > maxWidth) {
                    end = text.offsetByCodePoints(end, -1);
                }
                if (end == 0) {
                    firstLine = "";
                    firstWidth = 0;
                    tooltip = text;
                    return;
                }
                int space = text.lastIndexOf(' ', end);
                if (space > 0) end = space;
                firstLine = text.substring(0, end).stripTrailing();
                String remaining = text.substring(end).stripLeading();
                secondLine = NeverloseUi.fit(theme, remaining, maxWidth, scale);
                if (!secondLine.equals(remaining)) tooltip = module.title;
                firstWidth = theme.textWidth(firstLine) * scale;
                secondWidth = theme.textWidth(secondLine) * scale;
            }
        }
    }

    private record NavigationItem(String title, Category category, boolean favorite) {}
}
