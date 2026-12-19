/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.themes.meteor.widgets;

import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.gui.WidgetScreen;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.renderer.ProfileAvatar;
import meteordevelopment.meteorclient.gui.renderer.UiFade;
import meteordevelopment.meteorclient.gui.screens.ModuleScreen;
import meteordevelopment.meteorclient.gui.screens.ModulesScreen;
import meteordevelopment.meteorclient.gui.screens.settings.ColorSettingScreen;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme.UiSize;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.systems.profiles.Profile;
import meteordevelopment.meteorclient.systems.profiles.Profiles;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.SharedConstants;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.List;
import java.util.concurrent.CompletionException;

import static com.mojang.blaze3d.platform.InputConstants.*;
import static meteordevelopment.meteorclient.MeteorClient.mc;
import static meteordevelopment.meteorclient.utils.Utils.getWindowHeight;
import static meteordevelopment.meteorclient.utils.Utils.getWindowWidth;

/** Shared sidebar account button and its three-row popover. Layout reference: Fdiue/neverlose-last, ed68d3b. */
public final class WProfileMenu extends WWidget {
    private static final double WIDTH = 216, HEIGHT = 180;
    private static final double ROW = 30, SCALE_Y = 96, STYLE_Y = SCALE_Y + ROW, PROFILE_Y = STYLE_Y + ROW;
    private static final double SUN_X = 163, CHIP_X = 189;
    private static final double OPTIONS_WIDTH = 102, OPTIONS_HEIGHT = 72;
    private static final double PRESETS_MIN_WIDTH = 236, PRESETS_MAX_WIDTH = 390, PRESETS_MAX_HEIGHT = 280;
    private static final double PRESETS_LIST_Y = 56, PRESET_ROW_HEIGHT = 39;
    private static final double DELETE_INSET = 25.5, RENAME_INSET = DELETE_INSET + 28, ACTION_RADIUS = 13;
    private static final double SHADOW_OFFSET = 3, SHADOW_SOFTNESS = 7;
    private static final Color DARK_PANEL = new Color(35, 36, 44, 249);
    private static final Color LIGHT_PANEL = new Color(247, 248, 252, 245);
    private static final Color DARK_TEXT = new Color(212, 214, 225);
    private static final Color DARK_MUTED = new Color(142, 148, 162);
    private static final Color DARK_SELECTION = new Color(48, 53, 63);
    private static final Color LIGHT_SELECTION = new Color(214, 220, 232);
    private static final Color DARK_RULE = new Color(255, 255, 255, 15);
    private static final Color LIGHT_RULE = new Color(35, 48, 70, 25);
    private static final Color DARK_SHADOW = new Color(0, 0, 0, 102);
    private static final Color LIGHT_SHADOW = new Color(0, 0, 0, 45);
    private static final Color DELETE = new Color(225, 116, 126);

    private enum Target {
        Account, Scale, Theme, Accent, ProfilePage, DefaultSize, LargeSize, Inside, Outside,
        PresetsInside, PresetsInput, PresetsSubmit, PresetSelect, PresetRename, PresetDelete
    }

    private final ProfileAvatar avatar = new ProfileAvatar();
    private final String status;
    private final String version = "Minecraft " + SharedConstants.getCurrentVersion().id();
    private boolean open, options, profilesOpen, inputFocused, busy;
    private Target pressed;
    private String pressedProfileId = "";
    private String profileInput = "", createDraft = "", renameId = "", confirmDeleteId = "", notice = "";
    private long confirmDeleteUntil, noticeUntil;
    private int cursor, inputViewStart, inputViewEnd;
    private boolean inputSelected;
    private double lastMouseX, lastMouseY;
    private long presetWidthRevision = Long.MIN_VALUE;
    private double widestPresetName, presetWidthScale = Double.NaN;
    private double selection, opening, expand, profileOpening, scaleHover, styleHover, profileHover, profileScroll;

    public WProfileMenu(String status) {
        this.status = status;
    }

    public boolean isOpen() {
        return open;
    }

    @Override
    protected void onCalculateSize() {
        width = theme.scale(NeverloseUi.SIDEBAR_WIDTH - 18);
        height = theme.scale(38);
    }

    @Override
    protected void onCalculateWidgetPositions() {
        x = parent.x + theme.scale(9);
        double minimum = parent.y + theme.scale(88);
        double maximum = Math.max(minimum, getWindowHeight() - height);
        y = Math.clamp(parent.y + theme.scale(531), minimum, maximum);
    }

    // Both drawing and hit testing use this transform, including during the rise/scale animation.
    private record Panel(double x, double y, double unit) {
        double x(double offset) { return x + unit * offset; }
        double y(double offset) { return y + unit * offset; }
        boolean contains(double mx, double my, double w, double h) {
            return mx >= x && mx <= x(w) && my >= y && my <= y(h);
        }

        Panel animated(double width, double progress) {
            double shrink = (1 - progress) * 0.04;
            return new Panel(x(width * shrink / 2), y(16 * shrink + 9 * (1 - progress)), unit * (1 - shrink));
        }
    }

    private double appearance() {
        double t = 1 - opening;
        return 1 - t * t * t;
    }

    private Panel popup() {
        double unit = theme.scale(1);
        double top = Math.min(y + (height - HEIGHT * unit) / 2, getWindowHeight() - (HEIGHT + 8) * unit);
        return new Panel(x + width + 4 * unit, Math.max(0, top), unit).animated(WIDTH, appearance());
    }

    private Panel choices(Panel p) {
        return new Panel(p.x(WIDTH + 4), p.y(SCALE_Y - OPTIONS_HEIGHT / 2), p.unit).animated(OPTIONS_WIDTH, expand);
    }

    private Panel presets(Panel p) {
        double unit = p.unit;
        double width = presetsWidth(p);
        double height = presetsHeight(p);
        double right = p.x(WIDTH + 4);
        double left = p.x(-width - 4);
        double panelX = right + width * unit <= getWindowWidth() - 6 * unit ? right : Math.max(6 * unit, left);
        double panelY = Math.clamp(p.y(PROFILE_Y) - height * unit / 2, 6 * unit,
            Math.max(6 * unit, getWindowHeight() - (height + 6) * unit));
        return new Panel(panelX, panelY, unit).animated(width, profileAppearance());
    }

    private double presetsWidth(Panel p) {
        double textUnit = theme.scale(1);
        long revision = Profiles.get().getRevision();
        if (presetWidthRevision != revision || presetWidthScale != textUnit) {
            widestPresetName = 0;
            for (Profile profile : Profiles.get().getAll()) {
                widestPresetName = Math.max(widestPresetName, theme.textWidth(profile.getName()));
            }
            presetWidthRevision = revision;
            presetWidthScale = textUnit;
        }
        double wanted = Math.max(PRESETS_MIN_WIDTH, widestPresetName * 0.82 / textUnit + 108);
        double available = Math.max(190, getWindowWidth() / textUnit - 20);
        return Math.min(wanted, Math.min(PRESETS_MAX_WIDTH, available));
    }

    private double presetsHeight(Panel p) {
        int count = Profiles.get().getAll().size();
        double footerHeight = notice.isEmpty() ? 0 : 18;
        if (count == 0) return PRESETS_LIST_Y + footerHeight;
        double available = Math.min(PRESETS_MAX_HEIGHT, Math.max(72, getWindowHeight() / theme.scale(1) - 16));
        double listCapacity = Math.max(PRESET_ROW_HEIGHT, available - PRESETS_LIST_Y - 12 - footerHeight);
        double maximumRows = Math.floor(listCapacity / PRESET_ROW_HEIGHT) * PRESET_ROW_HEIGHT;
        double rows = Math.min(count * PRESET_ROW_HEIGHT, maximumRows);
        return PRESETS_LIST_Y + rows + 12 + footerHeight;
    }

    private double presetsListHeight(double panelHeight) {
        return Math.max(0, panelHeight - PRESETS_LIST_Y - 12 - (notice.isEmpty() ? 0 : 18));
    }

    private double profileAppearance() {
        double t = 1 - profileOpening;
        return 1 - t * t * t;
    }

    private Target target(double mx, double my) {
        if (isOver(mx, my)) return Target.Account;
        if (!open) return Target.Outside;
        Panel p = popup();
        if (profilesOpen && profileOpening > 0.02) {
            Panel list = presets(p);
            double panelWidth = presetsWidth(list), panelHeight = presetsHeight(list), unit = list.unit;
            if (list.contains(mx, my, panelWidth, panelHeight)) {
                double localX = (mx - list.x) / unit;
                double localY = (my - list.y) / unit;
                if (localY >= 11 && localY <= 47) {
                    if (localX >= panelWidth - 46) return Target.PresetsSubmit;
                    return Target.PresetsInput;
                }
                double listHeight = presetsListHeight(panelHeight);
                if (localY < PRESETS_LIST_Y || localY >= PRESETS_LIST_Y + listHeight) return Target.PresetsInside;
                int index = rowIndex(my, list);
                List<Profile> profiles = Profiles.get().getAll();
                if (index < 0 || index >= profiles.size()) return Target.PresetsInside;
                double rowY = PRESETS_LIST_Y + index * PRESET_ROW_HEIGHT - profileScroll;
                if (localY < rowY || localY >= rowY + PRESET_ROW_HEIGHT) return Target.PresetsInside;
                if (Math.abs(localX - (panelWidth - RENAME_INSET)) <= ACTION_RADIUS) return Target.PresetRename;
                if (Math.abs(localX - (panelWidth - DELETE_INSET)) <= ACTION_RADIUS) return Target.PresetDelete;
                return Target.PresetSelect;
            }
        }
        if (options) {
            Panel list = choices(p);
            if (list.contains(mx, my, OPTIONS_WIDTH, OPTIONS_HEIGHT)) {
                if (my < list.y(6) || my >= list.y(OPTIONS_HEIGHT - 6)) return Target.Inside;
                return my < list.y(OPTIONS_HEIGHT / 2) ? Target.DefaultSize : Target.LargeSize;
            }
        }
        if (!p.contains(mx, my, WIDTH, HEIGHT)) return Target.Outside;
        if (my < p.y(SCALE_Y - ROW / 2) || my >= p.y(PROFILE_Y + ROW / 2)) return Target.Inside;
        if (my < p.y(STYLE_Y - ROW / 2)) return Target.Scale;
        if (my < p.y(PROFILE_Y - ROW / 2)) return mx >= p.x((SUN_X + CHIP_X) / 2) ? Target.Accent : Target.Theme;
        return Target.ProfilePage;
    }

    @Override
    public boolean onMouseClicked(MouseButtonEvent click, boolean doubled) {
        if (!(theme instanceof MeteorGuiTheme) || (!open && !isOver(click.x(), click.y()))) return false;
        if (click.button() == MOUSE_BUTTON_LEFT) {
            lastMouseX = click.x();
            lastMouseY = click.y();
            pressed = target(click.x(), click.y());
            pressedProfileId = profileAction(pressed) ? profileIdAt(click.x(), click.y()) : "";
        }
        return true;
    }

    @Override
    public void onMenuHidden() {
        pressed = null;
        pressedProfileId = "";
    }

    @Override
    public void onMouseMoved(double mouseX, double mouseY, double lastMouseX, double lastMouseY) {
        this.lastMouseX = mouseX;
        this.lastMouseY = mouseY;
    }

    @Override
    public boolean onMouseReleased(MouseButtonEvent click) {
        if (click.button() != MOUSE_BUTTON_LEFT || pressed == null) return open;
        Target action = pressed;
        String actionProfileId = pressedProfileId;
        pressed = null;
        pressedProfileId = "";
        if (action != target(click.x(), click.y())
            || !actionProfileId.equals(profileAction(action) ? profileIdAt(click.x(), click.y()) : "")) return true;
        MeteorGuiTheme modern = (MeteorGuiTheme) theme;
        switch (action) {
            case Account -> {
                open = !open;
                options = false;
                closeProfiles();
            }
            case Outside -> {
                open = false;
                options = false;
                closeProfiles();
            }
            case Scale -> {
                options = !options;
                if (options) closeProfiles();
            }
            case DefaultSize, LargeSize -> {
                options = false;
                UiSize size = action == Target.DefaultSize ? UiSize.Default : UiSize.Large;
                if (modern.uiSize.get() != size) {
                    modern.uiSize.set(size);
                    GuiThemes.save();
                }
            }
            case Theme -> {
                options = false;
                closeProfiles();
                Panel p = popup();
                if (mc.gui.screen() instanceof WidgetScreen screen) screen.toggleTheme(parent, p.x(SUN_X), p.y(STYLE_Y));
            }
            case Accent -> {
                options = false;
                closeProfiles();
                ColorSettingScreen picker = new ColorSettingScreen(theme, modern.menuAccent);
                picker.onClosed(GuiThemes::save);
                mc.gui.setScreen(picker);
            }
            case ProfilePage -> {
                profilesOpen = !profilesOpen;
                options = false;
                inputFocused = false;
                if (!profilesOpen) closeProfiles();
            }
            case PresetsInput -> {
                inputFocused = true;
                placeInputCursor(click.x());
                inputSelected = false;
                confirmDeleteId = "";
            }
            case PresetsSubmit -> {
                inputFocused = false;
                inputSelected = false;
                submitProfileName();
            }
            case PresetSelect -> selectOrSaveProfile(click.x(), click.y());
            case PresetRename -> beginRename(click.x(), click.y());
            case PresetDelete -> deleteProfile(click.x(), click.y());
            case PresetsInside -> {
                inputFocused = false;
            }
            case Inside -> options = false;
        }
        invalidate();
        return true;
    }

    @Override
    public boolean onMouseScrolled(double amount) {
        if (profilesOpen) {
            Panel list = presets(popup());
            if (list.contains(lastMouseX, lastMouseY, presetsWidth(list), presetsHeight(list))) {
                double visible = presetsListHeight(presetsHeight(list));
                double content = Profiles.get().getAll().size() * PRESET_ROW_HEIGHT;
                profileScroll = Math.clamp(profileScroll - amount * PRESET_ROW_HEIGHT, 0, Math.max(0, content - visible));
                return true;
            }
        }
        return open;
    }

    @Override
    public boolean onKeyPressed(KeyEvent input) {
        if (!open) return false;
        if (input.key() == KEY_ESCAPE) {
            pressed = null;
            pressedProfileId = "";
            if (profilesOpen && (!renameId.isEmpty() || !confirmDeleteId.isEmpty())) cancelRowAction();
            else if (profilesOpen) {
                profilesOpen = false;
                inputFocused = false;
            } else if (options) options = false;
            else open = false;
            return true;
        }
        if (profilesOpen && inputFocused) return editProfileInput(input);
        return true;
    }

    @Override
    public boolean onCharTyped(CharacterEvent input) {
        if (profilesOpen && inputFocused) {
            if (busy) return true;
            String value = input.codepointAsString();
            if (value.codePointCount(0, value.length()) == 1) {
                insertProfileText(value);
                invalidate();
            }
            return true;
        }
        return open;
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        boolean light = NeverloseUi.isLight(theme);
        String username = mc.getUser().getName();
        Color text = light ? NeverloseUi.text(theme) : DARK_TEXT;
        Color muted = light ? NeverloseUi.muted(theme) : DARK_MUTED;
        Color rule = light ? LIGHT_RULE : DARK_RULE;
        double unit = theme.scale(1);
        Panel button = new Panel(x, y, unit);
        selection = NeverloseUi.animate(theme, selection, open ? 1 : mouseOver ? 0.55 : 0, delta * 16 / 14);
        renderer.quad(x, y - 12 * unit, width, Math.max(1, unit * 0.8), NeverloseUi.separator(theme));
        if (selection > 0) renderer.roundedQuad(x, y, width, height, 6 * unit,
            NeverloseUi.mix(Color.CLEAR, light ? LIGHT_SELECTION : DARK_SELECTION, selection));
        avatar.render(renderer, button.x(7), button.y(5), unit * 28);
        label(renderer, button, username, 43, 12, width / unit - 64, 0.78, text);
        label(renderer, button, status, 43, 27, width / unit - 64, 0.66, muted);
        if (!(theme instanceof MeteorGuiTheme modern)) return;
        renderer.quad(x + width - (12 - selection) * unit, button.y(14.5), 9 * unit, 9 * unit, GuiRenderer.CHEVRON, text);

        opening = NeverloseUi.animate(theme, opening, open ? 1 : 0, delta * 15 / 14);
        double appear = appearance();
        expand = NeverloseUi.animate(theme, expand, options ? 1 : 0, delta * 1.6);
        profileOpening = NeverloseUi.animate(theme, profileOpening, profilesOpen ? 1 : 0, delta * 1.8);
        if (!confirmDeleteId.isEmpty() && System.nanoTime() > confirmDeleteUntil) confirmDeleteId = "";
        if (!notice.isEmpty() && System.nanoTime() > noticeUntil && !busy) notice = "";
        if (appear <= 0) return;
        renderer.tooltip = null;
        Target hovered = target(mouseX, mouseY);
        scaleHover = NeverloseUi.animate(theme, scaleHover, options || hovered == Target.Scale ? 1 : 0, delta);
        styleHover = NeverloseUi.animate(theme, styleHover, hovered == Target.Theme || hovered == Target.Accent ? 1 : 0, delta);
        profileHover = NeverloseUi.animate(theme, profileHover, profilesOpen || hovered == Target.ProfilePage ? 1 : 0, delta);

        Panel p = popup();
        double u = p.unit;
        Panel list = expand > 0 && !profilesOpen ? choices(p) : null;
        double right = list == null ? p.x(WIDTH) : list.x(OPTIONS_WIDTH);
        try (var ignored = fade(renderer, p, right, HEIGHT, appear)) {
            surface(renderer, p, WIDTH, HEIGHT, 19, light);
            renderer.quad(p.x(20), p.y(75), (WIDTH - 40) * u, Math.max(1, u * 0.8), rule);
            renderer.quad(p.x(20), p.y(PROFILE_Y - 15), (WIDTH - 40) * u, Math.max(1, u * 0.8), rule);
            highlight(renderer, p, WIDTH, SCALE_Y, scaleHover, light);
            highlight(renderer, p, WIDTH, STYLE_Y, styleHover, light);
            highlight(renderer, p, WIDTH, PROFILE_Y, profileHover, light);
            avatar.render(renderer, p.x(19), p.y(14), 38 * u);
            label(renderer, p, username, 65, 25, 133, 0.80, text);
            label(renderer, p, version, 65, 42, 133, 0.73, text);
            label(renderer, p, status, 65, 59, 133, 0.66, modern.menuAccent.get());
            label(renderer, p, "Menu Scale", 49, SCALE_Y, 91, 0.80, text);
            label(renderer, p, "Style", 49, STYLE_Y, 91, 0.80, text);
            label(renderer, p, "Profile", 49, PROFILE_Y, 130, 0.80, text);
            String size = modern.uiSize.get().toString();
            label(renderer, p, size, 185 - theme.textWidth(size) * 0.8 / unit, SCALE_Y, 48, 0.80, text);
            renderer.quad(p.x(20), p.y(SCALE_Y - 6.5), 13 * u, 13 * u, GuiRenderer.MENU_SCALE, text);
            renderer.quad(p.x(20), p.y(STYLE_Y - 6.5), 13 * u, 13 * u, GuiRenderer.STYLE, text);
            renderer.icon(p.x(20), p.y(PROFILE_Y - 6.5), 13 * u, GuiRenderer.Icon.PERSON,
                hovered == Target.ProfilePage || profilesOpen ? modern.menuAccent.get() : text);
            renderer.quad(p.x(187), p.y(SCALE_Y - 6), 12 * u, 12 * u, GuiRenderer.CHEVRON, text);
            renderer.quad(p.x(187), p.y(PROFILE_Y - 6), 12 * u, 12 * u, GuiRenderer.CHEVRON, text);
            renderer.icon(p.x(SUN_X - 6), p.y(STYLE_Y - 6), 12 * u,
                light ? GuiRenderer.Icon.MOON : GuiRenderer.Icon.SUN, hovered == Target.Theme ? modern.menuAccent.get() : text);
            renderer.roundedQuad(p.x(CHIP_X - 7.5), p.y(STYLE_Y - 7.5), 15 * u, 15 * u, 4.5 * u, modern.menuAccent.get());
            renderer.roundedOutline(p.x(CHIP_X - 7.5), p.y(STYLE_Y - 7.5), 15 * u, 15 * u, 4.5 * u,
                Math.max(1, u * 0.8), hovered == Target.Accent ? text : NeverloseUi.border(theme));
            if (list != null) {
                try (var choices = fade(renderer, list, list.x(OPTIONS_WIDTH), OPTIONS_HEIGHT, expand)) {
                    surface(renderer, list, OPTIONS_WIDTH, OPTIONS_HEIGHT, 15, light);
                    option(renderer, list, UiSize.Default, 21, hovered == Target.DefaultSize, modern, text, light);
                    option(renderer, list, UiSize.Large, 51, hovered == Target.LargeSize, modern, text, light);
                }
            }
        }
        if (profileOpening > 0) renderPresets(renderer, p, mouseX, mouseY, modern, light);
    }

    private void renderPresets(GuiRenderer renderer, Panel parentPanel, double mouseX, double mouseY,
                               MeteorGuiTheme modern, boolean light) {
        Panel p = presets(parentPanel);
        double u = p.unit, w = presetsWidth(p), h = presetsHeight(p);
        Color text = light ? NeverloseUi.text(theme) : DARK_TEXT;
        Color muted = light ? NeverloseUi.muted(theme) : DARK_MUTED;
        Color rule = light ? LIGHT_RULE : DARK_RULE;
        double listTop = PRESETS_LIST_Y;
        double visible = presetsListHeight(h);
        List<Profile> profiles = Profiles.get().getAll();
        double maxScroll = Math.max(0, profiles.size() * PRESET_ROW_HEIGHT - visible);
        profileScroll = Math.clamp(profileScroll, 0, maxScroll);
        Target hovered = target(mouseX, mouseY);

        try (var ignored = fade(renderer, p, p.x(w), h, profileAppearance())) {
            surface(renderer, p, w, h, 18, light);
            double inputW = w - 56;
            double inputY = 13;
            Color inputFill = light ? new Color(246, 246, 250, 232) : new Color(19, 20, 25, 220);
            renderer.roundedQuad(p.x(12), p.y(inputY), inputW * u, 30 * u, 7 * u, inputFill);
            renderer.roundedOutline(p.x(12), p.y(inputY), inputW * u, 30 * u, 7 * u, Math.max(1, u * 0.75),
                inputFocused ? modern.menuAccent.get() : NeverloseUi.border(theme));
            String shown = profileInput.isEmpty() && !inputFocused ? "Profile name" : profileInput;
            Color inputColor = profileInput.isEmpty() && !inputFocused ? muted : text;
            double fieldScale = 0.82 * u / theme.scale(1);
            double textX = p.x(21), textY = p.y(inputY + (30 - theme.textHeight() * fieldScale / u) / 2);
            double fieldTextWidth = Math.max(0, inputW - 20) * u;
            String fitted;
            if (profileInput.isEmpty()) {
                inputViewStart = inputViewEnd = 0;
                fitted = NeverloseUi.fit(theme, shown, fieldTextWidth, fieldScale);
            } else {
                updateProfileInputRange(fieldTextWidth, fieldScale);
                fitted = profileInput.substring(inputViewStart, inputViewEnd);
            }
            if (inputSelected && !profileInput.isEmpty()) {
                double selectionWidth = Math.min(fieldTextWidth,
                    theme.textWidth(profileInput.substring(inputViewStart, inputViewEnd)) * fieldScale);
                renderer.roundedQuad(textX - 2 * u, p.y(inputY + 7), selectionWidth + 4 * u, 16 * u, 3 * u,
                    NeverloseUi.mix(Color.CLEAR, modern.menuAccent.get(), 0.38));
            }
            renderer.textScaled(fitted, textX, textY, inputColor, fieldScale);
            if (inputFocused && (System.currentTimeMillis() / 500) % 2 == 0) {
                int visibleCursor = Math.clamp(cursor, inputViewStart, inputViewEnd);
                double before = theme.textWidth(profileInput.substring(inputViewStart, visibleCursor)) * fieldScale;
                renderer.quad(textX + before, p.y(inputY + 7), Math.max(1, u), 16 * u, modern.menuAccent.get());
            }

            double plusX = w - DELETE_INSET - 13.5;
            boolean submitHover = hovered == Target.PresetsSubmit;
            renderer.roundedQuad(p.x(plusX), p.y(inputY), 27 * u, 30 * u, 7 * u,
                submitHover ? NeverloseUi.buttonHover(theme) : NeverloseUi.button(theme));
            renderer.roundedOutline(p.x(plusX), p.y(inputY), 27 * u, 30 * u, 7 * u, Math.max(1, u * 0.75),
                submitHover ? NeverloseUi.borderHover(theme) : NeverloseUi.border(theme));
            double iconX = p.x(plusX + 13.5), iconY = p.y(inputY + 15);
            if (!renameId.isEmpty()) drawCheck(renderer, iconX, iconY, u, modern.menuAccent.get());
            else drawPlus(renderer, iconX, iconY, u, text);
            if (submitHover) renderer.tooltip = !renameId.isEmpty() ? "Save this name" : "Create a profile from current settings";

            if (visible > 0) {
                renderer.quad(p.x(12), p.y(50), (w - 24) * u, Math.max(1, u * 0.8), rule);
                renderer.scissorStart(p.x, p.y(listTop), w * u, visible * u);
                try {
                    int first = Math.max(0, (int) (profileScroll / PRESET_ROW_HEIGHT));
                    int last = Math.min(profiles.size(), (int) Math.ceil((profileScroll + visible) / PRESET_ROW_HEIGHT));
                    for (int i = first; i < last; i++) {
                        Profile profile = profiles.get(i);
                        double rowY = listTop + i * PRESET_ROW_HEIGHT - profileScroll;
                        double centerY = rowY + PRESET_ROW_HEIGHT / 2;
                        boolean active = Profiles.get().getSelected() == profile;
                        boolean rowHovered = profileAction(hovered) && rowIndex(mouseY, p) == i;
                        if (active || rowHovered) {
                            Color source = active ? NeverloseUi.activeSurface(theme) : (light ? LIGHT_SELECTION : DARK_SELECTION);
                            Color fill = new Color(source.r, source.g, source.b, active ? 94 : 104);
                            renderer.roundedQuad(p.x(7), p.y(centerY - 16), (w - 14) * u, 32 * u, 8 * u, fill);
                        }
                        if (active) renderer.roundedQuad(p.x(9), p.y(centerY - 9), 2 * u, 18 * u, u, modern.menuAccent.get());
                        String title = NeverloseUi.fit(theme, profile.getName(), (w - 99) * u, fieldScale);
                        double titleY = p.y(centerY) - theme.textHeight() * fieldScale / 2;
                        renderer.textScaled(title, textX, titleY, active ? modern.menuAccent.get() : text, fieldScale);
                        if (rowHovered) renderer.tooltip = !title.equals(profile.getName()) ? profile.getName()
                            : active ? "Click to save current settings" : "Click to switch to this profile";

                        double renameCx = p.x(w - RENAME_INSET), deleteCx = p.x(w - DELETE_INSET), cy = p.y(centerY);
                        boolean renameHover = rowHovered && hovered == Target.PresetRename;
                        boolean deleteHover = rowHovered && hovered == Target.PresetDelete;
                        if (renameHover) {
                            iconBackplate(renderer, renameCx, cy, u, light);
                            renderer.tooltip = "Rename this profile";
                        }
                        drawPencil(renderer, renameCx, cy, u, renameHover ? modern.menuAccent.get() : text);
                        if (profile.getId().equals(confirmDeleteId)) {
                            renderer.roundedQuad(deleteCx - 11 * u, cy - 10 * u, 22 * u, 20 * u, 6 * u, DELETE);
                            drawCheck(renderer, deleteCx, cy, u, Color.WHITE);
                            if (deleteHover) renderer.tooltip = "Click delete again to confirm · Escape cancels";
                        } else {
                            drawTrash(renderer, deleteCx, cy, u, deleteHover ? DELETE : text);
                            if (deleteHover) renderer.tooltip = "Delete this profile";
                        }
                    }
                } finally {
                    renderer.scissorEnd();
                }
            }
            if (!notice.isEmpty()) {
                double noticeScale = 0.66 * u / theme.scale(1);
                String message = NeverloseUi.fit(theme, notice, (w - 24) * u, noticeScale);
                boolean error = notice.startsWith("Could") || notice.startsWith("Use") || notice.startsWith("A profile");
                double noticeWidth = theme.textWidth(message) * noticeScale / u;
                double noticeHeight = theme.textHeight() * noticeScale / u;
                renderer.textScaled(message, p.x((w - noticeWidth) / 2), p.y(h - 12 - noticeHeight), error ? DELETE : muted, noticeScale);
            }
            drawScrollbar(renderer, p, w, listTop, visible, profiles.size() * PRESET_ROW_HEIGHT, profileScroll, u, muted);
        }
    }

    private int rowIndex(double mouseY, Panel p) {
        double localY = (mouseY - p.y) / p.unit;
        double visible = presetsListHeight(presetsHeight(p));
        if (localY < PRESETS_LIST_Y || localY >= PRESETS_LIST_Y + visible) return -1;
        return (int) Math.floor((localY - PRESETS_LIST_Y + profileScroll) / PRESET_ROW_HEIGHT);
    }

    private void updateProfileInputRange(double availableWidth, double textScale) {
        int caret = Math.clamp(cursor, 0, profileInput.length());
        int start = caret;
        while (start > 0) {
            int previous = profileInput.offsetByCodePoints(start, -1);
            if (theme.textWidth(profileInput.substring(previous, caret)) * textScale > availableWidth) break;
            start = previous;
        }

        int end = caret;
        while (end < profileInput.length()) {
            int next = profileInput.offsetByCodePoints(end, 1);
            if (theme.textWidth(profileInput.substring(start, next)) * textScale > availableWidth) break;
            end = next;
        }
        inputViewStart = start;
        inputViewEnd = end;
    }

    private void placeInputCursor(double mouseX) {
        if (profileInput.isEmpty()) {
            cursor = 0;
            return;
        }
        Panel p = presets(popup());
        double unit = p.unit, width = presetsWidth(p);
        double scale = 0.82 * unit / theme.scale(1);
        updateProfileInputRange(Math.max(0, width - 76) * unit, scale);
        double relativeX = mouseX - p.x(21);
        int nearest = inputViewStart;
        double previousWidth = 0;
        for (int next = inputViewStart; next < inputViewEnd;) {
            next = profileInput.offsetByCodePoints(next, 1);
            double nextWidth = theme.textWidth(profileInput.substring(inputViewStart, next)) * scale;
            if (relativeX < (previousWidth + nextWidth) / 2) break;
            nearest = next;
            previousWidth = nextWidth;
        }
        cursor = nearest;
    }

    private void insertProfileText(String inserted) {
        String before = inputSelected ? "" : profileInput.substring(0, Math.clamp(cursor, 0, profileInput.length()));
        String after = inputSelected ? "" : profileInput.substring(Math.clamp(cursor, 0, profileInput.length()));
        int capacity = 32 - before.length() - after.length();
        StringBuilder accepted = new StringBuilder();
        for (int offset = 0; offset < inserted.length();) {
            int codePoint = inserted.codePointAt(offset);
            offset += Character.charCount(codePoint);
            int length = Character.charCount(codePoint);
            if (validNameCodePoint(codePoint) && accepted.length() + length <= capacity) accepted.appendCodePoint(codePoint);
        }
        if (accepted.isEmpty()) return;
        profileInput = before + accepted + after;
        cursor = before.length() + accepted.length();
        inputSelected = false;
        setNotice("");
    }

    private void drawScrollbar(GuiRenderer renderer, Panel p, double w, double top, double visible, double content,
                               double scroll, double u, Color muted) {
        if (content <= visible || visible <= 0) return;
        double trackY = p.y(top), trackH = visible * u, thumbH = Math.max(18 * u, visible / content * visible * u);
        double range = Math.max(1, (content - visible) * u);
        double thumbY = trackY + (trackH - thumbH) * (scroll * u / range);
        renderer.roundedQuad(p.x(w - 3.5), thumbY, 2 * u, thumbH, u, new Color(muted.r, muted.g, muted.b, 110));
    }

    private boolean editProfileInput(KeyEvent input) {
        if (busy) return true;
        int key = input.key();
        boolean control = (input.modifiers() & (MOD_CONTROL | MOD_SUPER)) != 0;
        if (control && key == KEY_A) {
            inputSelected = true;
            cursor = profileInput.length();
        } else if (control && key == KEY_C) {
            if (inputSelected) mc.keyboardHandler.setClipboard(profileInput);
        } else if (control && key == KEY_X) {
            if (inputSelected) {
                mc.keyboardHandler.setClipboard(profileInput);
                profileInput = "";
                cursor = 0;
                inputSelected = false;
            }
        } else if (control && key == KEY_V) {
            insertProfileText(mc.keyboardHandler.getClipboard());
        } else if (key == KEY_RETURN || key == KEY_NUMPADENTER) {
            inputFocused = false;
            submitProfileName();
        } else if (key == KEY_BACKSPACE || key == KEY_DELETE) {
            if (inputSelected) {
                profileInput = "";
                cursor = 0;
            } else if (key == KEY_BACKSPACE && cursor > 0) {
                int start = profileInput.offsetByCodePoints(cursor, -1);
                profileInput = profileInput.substring(0, start) + profileInput.substring(cursor);
                cursor = start;
            } else if (key == KEY_DELETE && cursor < profileInput.length()) {
                int end = profileInput.offsetByCodePoints(cursor, 1);
                profileInput = profileInput.substring(0, cursor) + profileInput.substring(end);
            }
            inputSelected = false;
        } else if (key == KEY_LEFT) {
            if (inputSelected) {
                cursor = 0;
                inputSelected = false;
            }
            else if (cursor > 0) cursor = profileInput.offsetByCodePoints(cursor, -1);
        } else if (key == KEY_RIGHT) {
            if (inputSelected) {
                cursor = profileInput.length();
                inputSelected = false;
            }
            else if (cursor < profileInput.length()) cursor = profileInput.offsetByCodePoints(cursor, 1);
        } else if (key == KEY_HOME) {
            cursor = 0;
            inputSelected = false;
        } else if (key == KEY_END) {
            cursor = profileInput.length();
            inputSelected = false;
        }
        invalidate();
        return true;
    }

    private void submitProfileName() {
        if (busy) return;
        confirmDeleteId = "";
        String name = profileInput.strip();
        if (name.isEmpty() || name.length() > 32) {
            setNotice("Use a name of 1 to 32 characters");
            return;
        }
        if (!renameId.isEmpty()) {
            Profile profile = Profiles.get().getById(renameId);
            if (profile == null) {
                renameId = "";
                setNotice("Could not find profile");
                return;
            }
            if (Profiles.get().rename(profile, name)) {
                cancelRowAction();
            } else setNotice("A profile with this name already exists");
            invalidate();
            return;
        }
        busy = true;
        Profiles.get().createAsync(name).whenComplete((profile, error) -> mc.execute(() -> {
            busy = false;
            if (error == null && profile != null) {
                profileInput = "";
                cursor = 0;
                inputFocused = false;
                inputSelected = false;
                double visible = presetsListHeight(presetsHeight(popup()));
                profileScroll = Math.max(0, Profiles.get().getAll().size() * PRESET_ROW_HEIGHT - visible);
                setNotice("");
            } else {
                Throwable cause = error;
                while (cause instanceof CompletionException && cause.getCause() != null) cause = cause.getCause();
                String message = cause == null ? "Could not create profile" : cause.getMessage();
                setNotice(message == null || message.isBlank() ? "Could not create profile" : message);
            }
            invalidate();
        }));
    }

    private void selectOrSaveProfile(double mouseX, double mouseY) {
        if (busy) return;
        Profile profile = profileAt(mouseX, mouseY);
        if (profile == null) return;
        cancelRowAction();
        if (Profiles.get().getSelected() == profile) {
            busy = true;
            Profiles.get().saveProfileAsync(profile).whenComplete((saved, error) -> mc.execute(() -> {
                busy = false;
                setNotice(error == null && Boolean.TRUE.equals(saved) ? "" : "Could not save profile");
                invalidate();
            }));
            return;
        }
        busy = true;
        Profiles.get().selectAsync(profile).whenComplete((loaded, error) -> mc.execute(() -> {
            busy = false;
            boolean success = error == null && Boolean.TRUE.equals(loaded);
            setNotice(success ? "" : "Could not switch profile");
            if (success) refreshParentAfterSwitch();
            invalidate();
        }));
    }

    private void beginRename(double mouseX, double mouseY) {
        if (busy) return;
        Profile profile = profileAt(mouseX, mouseY);
        if (profile == null) return;
        confirmDeleteId = "";
        if (renameId.isEmpty()) createDraft = profileInput;
        renameId = profile.getId();
        profileInput = profile.getName();
        cursor = profileInput.length();
        inputFocused = true;
        inputSelected = false;
        setNotice("");
    }

    private void deleteProfile(double mouseX, double mouseY) {
        if (busy) return;
        Profile profile = profileAt(mouseX, mouseY);
        if (profile == null) return;
        if (!renameId.isEmpty()) cancelRowAction();
        inputFocused = false;
        inputSelected = false;
        if (!profile.getId().equals(confirmDeleteId) || System.nanoTime() > confirmDeleteUntil) {
            confirmDeleteId = profile.getId();
            confirmDeleteUntil = System.nanoTime() + 4_000_000_000L;
            setNotice("");
            return;
        }
        confirmDeleteId = "";
        busy = true;
        Profiles.get().removeAsync(profile).whenComplete((removed, error) -> mc.execute(() -> {
            busy = false;
            if (error == null && Boolean.TRUE.equals(removed)) {
                double visible = presetsListHeight(presetsHeight(popup()));
                profileScroll = Math.clamp(profileScroll, 0,
                    Math.max(0, Profiles.get().getAll().size() * PRESET_ROW_HEIGHT - visible));
                setNotice("");
            } else setNotice("Could not delete profile");
            invalidate();
        }));
    }

    private Profile profileAt(double mouseX, double mouseY) {
        Panel p = presets(popup());
        if (!p.contains(mouseX, mouseY, presetsWidth(p), presetsHeight(p))) return null;
        int index = rowIndex(mouseY, p);
        List<Profile> profiles = Profiles.get().getAll();
        return index >= 0 && index < profiles.size() ? profiles.get(index) : null;
    }

    private String profileIdAt(double mouseX, double mouseY) {
        Profile profile = profileAt(mouseX, mouseY);
        return profile == null ? "" : profile.getId();
    }

    private static boolean profileAction(Target target) {
        return target == Target.PresetSelect || target == Target.PresetRename || target == Target.PresetDelete;
    }

    private void closeProfiles() {
        profilesOpen = false;
        cancelRowAction();
    }

    private void cancelRowAction() {
        if (!renameId.isEmpty()) {
            renameId = "";
            profileInput = createDraft;
            createDraft = "";
            cursor = profileInput.length();
        }
        confirmDeleteId = "";
        inputFocused = false;
        inputSelected = false;
        setNotice("");
    }

    private void setNotice(String value) {
        notice = value;
        noticeUntil = System.nanoTime() + 3_200_000_000L;
    }

    private void refreshParentAfterSwitch() {
        for (var screen = mc.gui.screen(); screen instanceof WidgetScreen widgetScreen; screen = widgetScreen.parent) {
            if (widgetScreen instanceof ModulesScreen modulesScreen) modulesScreen.refreshAfterProfileSwitch();
            else if (widgetScreen instanceof ModuleScreen moduleScreen) moduleScreen.refreshAfterProfileSwitch();
        }
    }

    private void drawPlus(GuiRenderer renderer, double cx, double cy, double unit, Color color) {
        renderer.icon(cx - 7 * unit, cy - 7 * unit, 14 * unit, GuiRenderer.Icon.PLUS, color);
    }

    private void drawCheck(GuiRenderer renderer, double cx, double cy, double unit, Color color) {
        renderer.icon(cx - 7 * unit, cy - 7 * unit, 14 * unit, GuiRenderer.Icon.CHECK, color);
    }

    private void drawPencil(GuiRenderer renderer, double cx, double cy, double unit, Color color) {
        renderer.icon(cx - 8 * unit, cy - 8 * unit, 16 * unit, GuiRenderer.Icon.PENCIL, color);
    }

    private void drawTrash(GuiRenderer renderer, double cx, double cy, double unit, Color color) {
        renderer.icon(cx - 8 * unit, cy - 8 * unit, 16 * unit, GuiRenderer.Icon.TRASH, color);
    }

    private void iconBackplate(GuiRenderer renderer, double cx, double cy, double unit, boolean light) {
        renderer.roundedQuad(cx - 11 * unit, cy - 10 * unit, 22 * unit, 20 * unit, 6 * unit,
            light ? LIGHT_SELECTION : DARK_SELECTION);
    }

    private UiFade fade(GuiRenderer renderer, Panel p, double right, double height, double opacity) {
        double margin = Math.ceil(3 * SHADOW_SOFTNESS * p.unit) + 2;
        return renderer.fade(p.x - margin, p.y - margin, right - p.x + 2 * margin,
            (height + SHADOW_OFFSET) * p.unit + 2 * margin, opacity);
    }

    private void option(GuiRenderer renderer, Panel p, UiSize size, double cy, boolean hovered, MeteorGuiTheme modern,
                        Color text, boolean light) {
        if (hovered) highlight(renderer, p, OPTIONS_WIDTH, cy, 1, light);
        if (modern.uiSize.get() == size) {
            renderer.quad(p.x(15), p.y(cy - 6), 12 * p.unit, 12 * p.unit, GuiRenderer.CHECK, modern.menuAccent.get());
        }
        label(renderer, p, size.toString(), 37, cy, 55, 0.8, text);
    }

    private void surface(GuiRenderer renderer, Panel p, double w, double h, double radius, boolean light) {
        double u = p.unit;
        if (NeverloseUi.effects(theme)) {
            renderer.windowShadow(p.x, p.y(SHADOW_OFFSET), w * u, h * u, radius * u, SHADOW_SOFTNESS * u,
                light ? LIGHT_SHADOW : DARK_SHADOW);
        }
        NeverloseUi.tintedGlass(renderer, theme, p.x, p.y, w * u, h * u, radius * u, light ? LIGHT_PANEL : DARK_PANEL,
            light ? LIGHT_RULE : DARK_RULE, 1);
    }

    private void highlight(GuiRenderer renderer, Panel p, double w, double cy, double opacity, boolean light) {
        if (opacity <= 0) return;
        renderer.roundedQuad(p.x(6), p.y(cy - ROW / 2), (w - 12) * p.unit, ROW * p.unit, 8 * p.unit,
            NeverloseUi.mix(Color.CLEAR, light ? LIGHT_SELECTION : DARK_SELECTION, opacity));
    }

    private void label(GuiRenderer renderer, Panel p, String value, double left, double cy, double maxWidth,
                       double size, Color color) {
        double scale = size * p.unit / theme.scale(1);
        renderer.textScaled(NeverloseUi.fit(theme, value, maxWidth * p.unit, scale), p.x(left),
            p.y(cy) - theme.textHeight() * scale / 2, color, scale);
    }

    private static boolean validNameCodePoint(int codePoint) {
        return !Character.isISOControl(codePoint) && "\\/:*?\"<>|".indexOf(codePoint) < 0;
    }
}
