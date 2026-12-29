/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.screens;

import meteordevelopment.meteorclient.events.meteor.ModuleBindChangedEvent;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WidgetScreen;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.renderer.MenuWindowPosition;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.ModuleDetailStyle;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.gui.themes.meteor.widgets.WProfileMenu;
import meteordevelopment.meteorclient.gui.themes.meteor.widgets.pressable.WThemeModeButton;
import meteordevelopment.meteorclient.gui.widgets.WKeybind;
import meteordevelopment.meteorclient.gui.widgets.WMultiLabel;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.containers.WTable;
import meteordevelopment.meteorclient.gui.widgets.containers.WView;
import meteordevelopment.meteorclient.gui.widgets.input.WDropdown;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.gui.widgets.pressable.WCheckbox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WPressable;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.misc.NbtUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static meteordevelopment.meteorclient.MeteorClient.mc;
import static meteordevelopment.meteorclient.utils.Utils.getWindowHeight;
import static meteordevelopment.meteorclient.utils.Utils.getWindowWidth;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;

public class ModuleScreen extends WidgetScreen {
    private SettingGroup selectedGroup;
    private boolean moduleTab;
    private final Module module;
    private WModulePanel panel;
    private WKeybind keybind;

    public ModuleScreen(GuiTheme theme, Module module) {
        super(theme, module.title);
        this.module = module;
    }

    @Override
    public void initWidgets() {
        if (theme instanceof MeteorGuiTheme meteorTheme) meteorTheme.applyModernPalette();
        panel = add(new WModulePanel()).widget();
    }

    /** Rebuild the current module page after a profile is applied without changing its selected group. */
    public void refreshAfterProfileSwitch() {
        if (panel != null) {
            panel.refreshContent();
            invalidate();
        }
    }

    @Override
    public void tick() {
        super.tick();
        // A selection can change sibling visibility. Keep its anchor alive until the user finishes.
        if (panel != null && !hasPopup() && panel.visibilityChanged()) panel.refreshContent();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !Modules.get().isBinding();
    }

    @EventHandler
    private void onModuleBindChanged(ModuleBindChangedEvent event) {
        if (keybind != null) keybind.reset();
    }

    @Override
    public boolean toClipboard() {
        CompoundTag tag = new CompoundTag();
        tag.putString("name", module.name);
        CompoundTag settingsTag = module.settings.toTag();
        if (!settingsTag.isEmpty()) tag.put("settings", settingsTag);
        return NbtUtils.toClipboard(tag);
    }

    @Override
    public boolean fromClipboard() {
        CompoundTag tag = NbtUtils.fromClipboard();
        if (tag == null || !tag.getStringOr("name", "").equals(module.name)) return false;

        Optional<CompoundTag> settings = tag.getCompound("settings");
        if (settings.isPresent()) module.settings.fromTag(settings.get());
        else module.settings.reset();

        if (parent instanceof WidgetScreen widgetScreen) widgetScreen.reload();
        if (panel != null) panel.refreshContent();
        return true;
    }

    private Color text() { return NeverloseUi.text(theme); }
    private Color muted() { return NeverloseUi.muted(theme); }

    private final class WModulePanel extends WContainer {
        private static final int LEFT = 223;
        private static final int RIGHT = 799;
        private static final int TOP = 187;

        private final String category = module.category.name.toUpperCase(Locale.ROOT);
        private final List<SettingGroup> groups = new ArrayList<>();
        private WView view;
        private WBackButton back;
        private WFavoriteButton favorite;
        private WThemeModeButton mode;
        private WActiveButton active;
        private WProfileMenu profile;
        private WModuleTabs tabs;
        private String title;
        private ModuleDetailStyle.Lines description;
        private double titleScale;
        private boolean dragging;
        private double dragOffsetX;
        private double dragOffsetY;

        @Override
        public void init() {
            back = add(new WBackButton()).widget();
            favorite = add(new WFavoriteButton()).widget();
            mode = add(new WThemeModeButton()).widget();
            mode.flat = true;
            active = add(new WActiveButton()).widget();
            tabs = add(new WModuleTabs(this::select)).widget();
            view = add(theme.view()).widget();
            view.spacing = 0;
            profile = add(new WProfileMenu("Editing settings")).widget();
            refreshContent();
        }

        @Override
        protected boolean propagateEvents(WWidget widget) {
            return widget == profile || !profile.isOpen();
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
            // An upward-opening menu can cover the fixed tabs or an earlier setting.
            if (!profile.isOpen() && view.isFocused() && clickPopup(view, click, doubled)) return true;
            return super.mouseClicked(click, doubled);
        }

        private boolean clickPopup(WContainer parent, MouseButtonEvent click, boolean doubled) {
            for (var cell : parent.cells) {
                WWidget widget = cell.widget();
                if (widget instanceof WDropdown<?> menu && menu.clickPopup(click, doubled)) return true;
                if (widget instanceof WContainer nested && clickPopup(nested, click, doubled)) return true;
            }
            return false;
        }

        private void select(SettingGroup group) {
            if (Modules.get().isBinding()) return;
            selectedGroup = group;
            moduleTab = group == null;
            view.resetScroll();
            rebuildPage();
        }

        private void refreshContent() {
            groups.clear();
            for (SettingGroup group : module.settings.groups) {
                boolean visible = false;
                for (Setting<?> setting : group) {
                    setting.lastWasVisible = setting.isVisible();
                    visible |= setting.lastWasVisible;
                }
                if (visible) groups.add(group);
            }
            if (!moduleTab && !groups.contains(selectedGroup)) {
                selectedGroup = groups.isEmpty() ? null : groups.getFirst();
                view.resetScroll();
            }
            rebuildPage();
        }

        private void rebuildPage() {
            tabs.update(groups, selectedGroup);
            view.clear();
            keybind = null;
            if (selectedGroup != null) ModuleSettings.populate(view, selectedGroup, RIGHT - LEFT);
            else moduleControls();
            invalidate();
        }

        private void moduleControls() {
            WTable bind = ModuleSettings.moduleRow(view, "Bind", "Choose a key or mouse button to toggle this module.");
            keybind = bind.add(theme.keybind(module.keybind)).widget();
            keybind.actionOnSet = () -> Modules.get().setModuleToBind(module);
            WButton reset = bind.add(theme.button(GuiRenderer.RESET)).widget();
            reset.tooltip = "Reset";
            reset.action = keybind::resetBind;

            WTable release = ModuleSettings.moduleRow(view, "Toggle on release", "Toggle again when you release the bound key.");
            WCheckbox releaseToggle = release.add(new ModuleSettings.WSwitch(module.toggleOnBindRelease)).widget();
            releaseToggle.action = () -> module.toggleOnBindRelease = releaseToggle.checked;

            WTable feedback = ModuleSettings.moduleRow(view, "Toggle notifications", "Show a notification when this module changes state.");
            WCheckbox feedbackToggle = feedback.add(new ModuleSettings.WSwitch(module.chatFeedback)).widget();
            feedbackToggle.action = () -> module.chatFeedback = feedbackToggle.checked;

            WTable sharing = ModuleSettings.moduleRow(view, "Configuration", "Copy or paste the settings for this module.");
            sharing.add(theme.button("Copy")).widget().action = ModuleScreen.this::toClipboard;
            sharing.add(theme.button("Paste")).widget().action = ModuleScreen.this::fromClipboard;

            WWidget custom = module.getWidget(theme);
            if (custom instanceof WMultiLabel label) label.limitWidth(RIGHT - LEFT - 6);
            if (custom != null) view.add(custom).expandX().padTop(12);
        }

        private boolean visibilityChanged() {
            for (SettingGroup group : module.settings.groups) {
                for (Setting<?> setting : group) {
                    if (setting.isVisible() != setting.lastWasVisible) return true;
                }
            }
            return false;
        }

        @Override
        public void calculateSize() {
            view.maxHeight = theme.scale(372);
            super.calculateSize();
        }

        @Override
        protected void onCalculateSize() {
            width = theme.scale(NeverloseUi.DESIGN_WIDTH);
            height = theme.scale(NeverloseUi.DESIGN_HEIGHT);
        }

        @Override
        protected void onCalculateWidgetPositions() {
            var position = MenuWindowPosition.place(width, height);
            x = position.x();
            y = position.y();
            double u = theme.scale(1);
            back.x = x + 12 * u;
            back.y = y + 118 * u + (theme.textHeight() - back.height) / 2;
            active.x = x + 706 * u - active.width;
            active.y = y + 57 * u - active.height / 2;
            favorite.x = x + 790 * u - favorite.width / 2;
            favorite.y = y + 57 * u - favorite.height / 2;
            mode.x = x + 751 * u - mode.width / 2;
            mode.y = y + 57 * u - mode.height / 2;
            tabs.x = view.x = x + LEFT * u;
            tabs.y = y + TOP * u - tabs.height;
            tabs.width = view.width = (RIGHT - LEFT) * u;
            view.y = y + TOP * u;

            double room = active.x - tabs.x - 18 * u;
            titleScale = Math.clamp(room / Math.max(1, theme.textWidth(module.title)), 1.24, 2.0);
            title = NeverloseUi.fit(theme, module.title, room, titleScale);
            description = ModuleDetailStyle.wrap(theme, module.description, tabs.width, 0.83);
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            NeverloseUi.window(renderer, theme, x, y, width, height);
            double u = theme.scale(1), left = tabs.x;
            renderer.quad(x + 192 * u, y, u, height, NeverloseUi.separator(theme));
            NeverloseUi.brand(renderer, theme, x, y);
            Color accent = ModuleDetailStyle.accent(theme);
            NeverloseUi.icon(renderer, module.category.name, left, y + 26 * u, 16 * u, accent);
            ModuleDetailStyle.label(renderer, category, left + 24 * u, y + 34 * u, accent, 0.68);
            ModuleDetailStyle.label(renderer, title, left - u, y + 74 * u, ModuleDetailStyle.text(theme), titleScale);
            double cy = y + (description.second().isEmpty() ? 111 : 105) * u;
            ModuleDetailStyle.label(renderer, description.first(), left, cy, ModuleDetailStyle.muted(theme), 0.83);
            if (!description.second().isEmpty()) ModuleDetailStyle.label(renderer, description.second(), left, cy + 18 * u, ModuleDetailStyle.muted(theme), 0.83);
            renderer.quad(x + 727 * u, y + 47.5 * u, 1, 19 * u, ModuleDetailStyle.track(theme));
            boolean clipped = !title.equals(module.title) || description.clipped();
            tooltip = clipped && mouseX >= left && mouseY < tabs.y ? module.title + " — " + module.description : null;
        }

        @Override
        public boolean onMouseClicked(MouseButtonEvent click, boolean doubled) {
            if (!doubled && click.button() == MOUSE_BUTTON_LEFT && click.x() >= x && click.x() <= x + width
                && click.y() >= y && click.y() <= y + theme.scale(70)) {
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

    }

    private final class WBackButton extends WPressable {
        @Override
        protected void onCalculateSize() {
            width = theme.scale(168);
            height = theme.scale(36);
        }

        @Override
        protected void onPressed(int button) {
            if (button == MOUSE_BUTTON_LEFT) mc.gui.setScreen(ModuleScreen.this.parent);
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            if (mouseOver) NeverloseUi.glass(renderer, theme, x, y, width, height, theme.scale(5), NeverloseUi.cardSurface(theme));
            double cy = y + height / 2;
            Color color = mouseOver ? text() : muted();
            renderer.icon(x + theme.scale(15), cy - theme.scale(8), theme.scale(16), GuiRenderer.Icon.BACK, color);
            renderer.text("Back", x + theme.scale(48), cy - theme.textHeight() / 2, color, false);
        }
    }

    private final class WFavoriteButton extends WPressable {
        @Override
        protected void onCalculateSize() {
            width = height = theme.scale(34);
        }

        @Override
        protected void onPressed(int button) {
            if (button == MOUSE_BUTTON_LEFT && mouseOver) module.favorite = !module.favorite;
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            tooltip = module.favorite ? "Remove from favorites" : "Add to favorites";
            double size = theme.scale(19);
            renderer.icon(x + (width - size) / 2, y + (height - size) / 2, size,
                module.favorite ? GuiRenderer.Icon.STAR_FILLED : GuiRenderer.Icon.STAR,
                module.favorite || mouseOver ? ModuleDetailStyle.accent(theme) : ModuleDetailStyle.text(theme));
        }
    }

    private final class WActiveButton extends WPressable {
        private double progress = module.isActive() ? 1 : 0;

        @Override
        protected void onCalculateSize() {
            width = theme.scale(48) + Math.max(theme.textWidth("Enabled"), theme.textWidth("Disabled")) * 0.84;
            height = theme.scale(34);
        }

        @Override
        public boolean onMouseReleased(MouseButtonEvent click) {
            if (!isOver(click.x(), click.y())) pressed = false;
            return super.onMouseReleased(click);
        }

        @Override
        protected void onPressed(int button) {
            if (button == MOUSE_BUTTON_LEFT) {
                module.toggle();
                module.sendToggledMsg();
            }
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            progress = NeverloseUi.animate(theme, progress, module.isActive() ? 1 : 0, delta * 1.5);
            String state = module.isActive() ? "Enabled" : "Disabled";
            double cy = y + height / 2;
            double left = x + width - theme.scale(35);
            ModuleDetailStyle.label(renderer, state, left - theme.scale(11) - theme.textWidth(state) * 0.84, cy, ModuleDetailStyle.text(theme), 0.84);
            ModuleDetailStyle.toggle(renderer, theme, left, cy, progress, mouseOver);
        }
    }
}
