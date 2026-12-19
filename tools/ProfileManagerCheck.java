/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.gui.WidgetScreen;
import meteordevelopment.meteorclient.gui.screens.ModulesScreen;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme.UiSize;
import meteordevelopment.meteorclient.gui.themes.meteor.widgets.WProfileMenu;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.renderer.Fonts;
import meteordevelopment.meteorclient.renderer.text.CustomTextRenderer;
import meteordevelopment.meteorclient.renderer.text.FontFace;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.config.Config;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.profiles.Profile;
import meteordevelopment.meteorclient.systems.profiles.Profiles;
import meteordevelopment.meteorclient.utils.misc.NbtUtils;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static com.mojang.blaze3d.platform.InputConstants.*;

/** Runs profile management through the isolated client's normal mouse and keyboard events. */
public final class ProfileManagerCheck implements ClientModInitializer {
    private static final String FIRST_NAME = "夜间-主配置 125%";
    private static final String RENAMED = "夜间-主题配置";
    private static final String SECOND_NAME = "备用 Profile";

    private final List<String> checks = new ArrayList<>();
    private final List<Module> originalHidden = new ArrayList<>();
    private final boolean inWorld = Files.isRegularFile(Path.of("saves/profile-menu/level.dat"));
    private Minecraft mc;
    private MeteorGuiTheme theme;
    private WidgetScreen browser;
    private Module hiddenModule, settingModule;
    private SettingGroup settingGroup;
    private BoolSetting booleanSetting;
    private boolean originalBoolean, savedBoolean, originalStyle;
    private UiSize originalSize;
    private Profile first, second;
    private CompoundTag layoutProfileState;
    private byte[] styleBytes, settingBytes;
    private Path settingFile;
    private WProfileMenu account;
    private int stage, ticks, total;
    private final List<Path> screenshots = new ArrayList<>();
    private volatile Exception screenshotError;
    private volatile int screenshotsWritten;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                mc = client;
                if (screenshotError != null) throw screenshotError;
                if (++total > 5400) throw new AssertionError("Timed out at stage " + stage);
                if (mc.gui.overlay() != null || GuiThemes.get() == null) return;
                if (inWorld ? mc.player == null || mc.level == null : mc.gui.screen() == null) return;
                mc.getFramerateLimitTracker().onInputReceived();
                if (++ticks < 12) return;
                ticks = 0;
                step();
            } catch (Throwable error) {
                error.printStackTrace();
                try { Files.writeString(Path.of("profile-manager.failed"), "Stage " + stage + ": " + error); }
                catch (Exception ignored) {}
                mc.stop();
            }
        });
    }

    private void step() throws Exception {
        switch (stage) {
            case 0 -> {
                if (inWorld) check(mc.getSingleplayerServer() != null, "Loaded the isolated singleplayer world");
                check(Profiles.get().isEmpty(), "Started with an isolated empty profile list");
                theme = (MeteorGuiTheme) GuiThemes.get();
                theme.uiAnimations.set(false);
                originalSize = theme.uiSize.get();
                originalStyle = theme.modernLightMode.get();
                originalHidden.addAll(Config.get().hiddenModules.get());
                chooseSettings();
                CustomTextRenderer menuFont = Fonts.uiBoldRenderer();
                check(menuFont == theme.textRenderer() && menuFont.fontFace.info.family().equals("Google Sans")
                    && menuFont.fontFace.info.type() == meteordevelopment.meteorclient.renderer.text.FontInfo.Type.Bold,
                    "The modern GUI uses bundled Google Sans Bold");
                check(!(boolean) field(menuFont, "allowVanillaFallback"),
                    "The modern GUI font never delegates missing glyphs to Minecraft");
                var cjkFontFactory = Fonts.class.getDeclaredMethod("bundledCjkFallback");
                cjkFontFactory.setAccessible(true);
                FontFace cjkFace = (FontFace) cjkFontFactory.invoke(null);
                Object[] cjkSizes = (Object[]) field(menuFont, "fallbackFonts");
                var cjkSupports = cjkSizes[0].getClass().getDeclaredMethod("supports", int.class);
                cjkSupports.setAccessible(true);
                String mixedSample = "夜间 Preset 125%";
                boolean glyphCoverage = mixedSample.codePoints().filter(Character::isIdeographic)
                    .allMatch(codePoint -> {
                        try { return (boolean) cjkSupports.invoke(cjkSizes[0], codePoint); }
                        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
                    });
                check(cjkFace.info.family().equals("Noto Sans SC") && cjkFace.info.type() == meteordevelopment.meteorclient.renderer.text.FontInfo.Type.Bold
                    && glyphCoverage, "The bundled Chinese font covers profile names and Chinese UI text");
                double mixedWidth = menuFont.getWidth(mixedSample, mixedSample.length(), false);
                String latinSample = " Preset 125%";
                double separateWidth = menuFont.getWidth("夜间", 2, false)
                    + menuFont.getWidth(latinSample, latinSample.length(), false);
                check(Math.abs(mixedWidth - separateWidth) < 0.01,
                    "Mixed Chinese and Latin text measures with the same per-font widths used for drawing");
                Path oldArchive = MeteorClient.FOLDER.toPath().resolve("profiles/profiles.nbt");
                Files.createDirectories(oldArchive.getParent());
                Files.writeString(oldArchive, "legacy-profile-archive-preserved");
                insert();
                stage++;
            }
            case 1 -> {
                check(mc.gui.screen() instanceof ModulesScreen, "Insert opened the module browser");
                browser = (WidgetScreen) mc.gui.screen();
                account = findWidget(browser, WProfileMenu.class);
                click(account);
                stage++;
            }
            case 2 -> {
                check(account.isOpen(), "Opened the lower-left user menu");
                clickProfileRow(account);
                stage++;
            }
            case 3 -> {
                check(mc.gui.screen() == browser && profilesOpen(), "Opened Presets beside the user menu without changing screens");
                capture("profile-manager-empty.png");
                clickPresetInput(account);
                type(FIRST_NAME, false);
                check(input().equals(FIRST_NAME), "Entered a Unicode profile name in the single input");
                clickPresetPlus(account);
                stage++;
            }
            case 4 -> {
                if (busy()) return;
                first = Profiles.get().get(FIRST_NAME);
                check(first != null && Profiles.get().getSelected() == first, "Created and selected the Chinese-named profile");
                checkSnapshot(first, hiddenModule);
                check(NbtIo.read(findSettingFile(first, settingModule, settingGroup, booleanSetting))
                    .getBooleanOr("value", !originalBoolean) == originalBoolean,
                    "Wrote the setting's actual value to its own parameter file");
                Profiles.get().fromTag(NbtIo.read(MeteorClient.FOLDER.toPath().resolve("ui-profiles-index.nbt")));
                first = Profiles.get().get(FIRST_NAME);
                check(first != null && Profiles.get().getSelected() == first, "Reloaded the profile list and selected marker");
                clickPresetInput(account);
                type(FIRST_NAME, false);
                clickPresetPlus(account);
                stage++;
            }
            case 5 -> {
                if (busy()) return;
                check(Profiles.get().getAll().size() == 1, "Rejected a duplicate profile name");
                check(notice().toLowerCase(Locale.ROOT).contains("already exists"), "Displayed the duplicate-name error");
                clickPresetInput(account);
                type("draft", true);
                clickPresetIcon(account, 0, false);
                keyPress(KEY_ESCAPE, 0);
                check(input().equals("draft") && profilesOpen(), "Escape restored the draft after cancelling rename");
                clickPresetIcon(account, 0, true);
                keyPress(KEY_ESCAPE, 0);
                check(input().equals("draft") && field(account, "confirmDeleteId").equals(""), "Escape cancelled delete without losing the draft");
                clickPresetInput(account);
                keyPress(KEY_A, MOD_CONTROL);
                keyPress(KEY_BACKSPACE, 0);
                originalBoolean = booleanSetting.get();
                savedBoolean = !originalBoolean;
                booleanSetting.set(savedBoolean);
                theme.modernLightMode.set(!originalStyle);
                theme.uiSize.set(UiSize.Large);
                clickPresetRow(account, 0);
                stage++;
            }
            case 6 -> {
                if (busy()) return;
                check(NbtIo.read(findSettingFile(first, settingModule, settingGroup, booleanSetting))
                    .getBooleanOr("value", !savedBoolean) == savedBoolean, "Clicking the active row saved the current setting");
                check(theme.modernLightMode.get() != originalStyle && theme.uiSize.get() == UiSize.Large,
                    "Saved the current menu style and scale");
                checkSnapshot(first, hiddenModule);
                capture("profile-manager-one.png");
                booleanSetting.set(originalBoolean);
                theme.modernLightMode.set(originalStyle);
                theme.uiSize.set(originalSize);
                clickPresetInput(account);
                type(SECOND_NAME, true);
                clickPresetPlus(account);
                stage++;
            }
            case 7 -> {
                if (busy()) return;
                second = Profiles.get().get(SECOND_NAME);
                check(second != null && Profiles.get().getAll().size() == 2, "Created a second profile");
                check(NbtIo.read(findSettingFile(second, settingModule, settingGroup, booleanSetting))
                    .getBooleanOr("value", !originalBoolean) == originalBoolean, "Stored the second profile's distinct setting value");
                stage = 70;
            }
            case 70 -> {
                capture("profile-manager.png");
                Object twoRows = presetsPanel(account);
                double scale = presetsUnit(twoRows) / mc.getWindow().getGuiScale();
                double x = (double) field(twoRows, "x") / mc.getWindow().getGuiScale() + (presetsWidth(account, twoRows) - 25.5) * scale;
                double y = (double) field(twoRows, "y") / mc.getWindow().getGuiScale() + 75.5 * scale;
                var left = new MouseButtonInfo(MOUSE_BUTTON_LEFT, 0);
                browser.mouseClicked(new MouseButtonEvent(x, y, left), false);
                browser.mouseReleased(new MouseButtonEvent(x, y + 39 * scale, left));
                check(field(account, "confirmDeleteId").equals(""), "Cross-row releases cancel the pressed action");
                var right = new MouseButtonEvent(x, y, new MouseButtonInfo(MOUSE_BUTTON_RIGHT, 0));
                browser.mouseClicked(right, false);
                browser.mouseReleased(right);
                check(field(account, "confirmDeleteId").equals(""), "Right-click did not trigger delete");
                layoutProfileState = Profiles.get().toTag().copy();
                List<Profile> layoutProfiles = new ArrayList<>();
                layoutProfiles.add(new Profile("夜间配置字宽检查甲乙丙丁戊己庚辛壬癸一二三四五六"));
                for (int i = 1; i < 10; i++) layoutProfiles.add(new Profile("Preset " + (i + 1)));
                CompoundTag crowdedState = new CompoundTag();
                crowdedState.put("profiles", NbtUtils.listToTag(layoutProfiles));
                crowdedState.putString("selected", "");
                Profiles.get().fromTag(crowdedState);
                setField(account, "profileScroll", 0.0);
                Object crowdedPanel = presetsPanel(account);
                double widthAtDefault = presetsWidth(account, crowdedPanel);
                check(widthAtDefault > 236 && widthAtDefault <= 390,
                    "A long CJK name grows the Presets card up to its width limit");
                double crowdedHeight = presetsHeight(account, crowdedPanel);
                check(crowdedHeight == 263,
                    "A long list grows the Presets card to a five-row scrolling height");
                check(Math.abs(presetsListHeight(account, crowdedPanel) % 39) < 0.001,
                    "The scrolling viewport ends on a complete profile row");
                theme.uiSize.set(UiSize.Large);
                Object largePanel = presetsPanel(account);
                double widthAtLarge = presetsWidth(account, largePanel);
                check(Math.abs(widthAtDefault - widthAtLarge) < 0.01,
                    "Profile width measurement remains stable at 100% and 125% menu scale");
                stage++;
            }
            case 71 -> {
                capture("profile-manager-long.png");
                Object largePanel = presetsPanel(account);
                scrollPresetList(largePanel, -1);
                check((double) field(account, "profileScroll") == 39,
                    "The visible profile list scrolls within its clipped bounds");
                scrollPresetList(largePanel, -20);
                clickPresetIcon(account, 4, false);
                check(input().equals("Preset 10"), "The last visible rename button targets the final scrolled profile");
                keyPress(KEY_ESCAPE, 0);
                browser.mouseMoved(1, 1);
                stage = 8;
            }
            case 8 -> {
                capture("profile-manager-many.png");
                Profiles.get().fromTag(layoutProfileState);
                first = Profiles.get().get(FIRST_NAME);
                second = Profiles.get().get(SECOND_NAME);
                setField(account, "profileScroll", 0.0);
                theme.uiSize.set(originalSize);
                clickPresetIcon(account, 0, false);
                keyPress(KEY_A, MOD_CONTROL);
                type(RENAMED, false);
                check(input().equals(RENAMED), "Reused the same input to rename a profile");
                clickPresetPlus(account);
                check(first == Profiles.get().get(RENAMED), "Renamed the profile without moving parameter files");
                stage++;
            }
            case 9 -> {
                Path styleFile = first.getFile().resolve("menu/style.nbt");
                styleBytes = Files.readAllBytes(styleFile);
                Files.writeString(styleFile, "broken profile parameter");
                clickPresetRow(account, 0);
                stage++;
            }
            case 10 -> {
                if (busy()) return;
                check(booleanSetting.get() == originalBoolean && theme.modernLightMode.get() == originalStyle
                    && theme.uiSize.get() == originalSize, "Rejected a broken snapshot without changing live settings");
                Files.write(first.getFile().resolve("menu/style.nbt"), styleBytes);
                Files.createDirectories(first.getFile().resolve("unrelated"));
                Files.writeString(first.getFile().resolve("unrelated/unknown.nbt"), "ignored invalid file");
                settingFile = findSettingFile(first, settingModule, settingGroup, booleanSetting);
                settingBytes = Files.readAllBytes(settingFile);
                Files.delete(settingFile);
                clickPresetRow(account, 0);
                stage++;
            }
            case 11 -> {
                if (busy()) return;
                check(booleanSetting.get() == originalBoolean, "A missing parameter kept the current setting value");
                check(theme.modernLightMode.get() != originalStyle && theme.uiSize.get() == UiSize.Large,
                    "Applied available menu values from the profile");
                check(Files.readString(first.getFile().resolve("unrelated/unknown.nbt")).equals("ignored invalid file"),
                    "Ignored invalid files outside the parameter paths");
                Files.write(settingFile, settingBytes);
                clickPresetRow(account, 1);
                stage++;
            }
            case 12 -> {
                if (busy()) return;
                check(Profiles.get().getSelected() == second && booleanSetting.get() == originalBoolean,
                    "Clicked a different list row to switch profiles");
                check(theme.modernLightMode.get() == originalStyle && theme.uiSize.get() == originalSize,
                    "Applied the other profile's menu values");
                clickPresetRow(account, 0);
                stage++;
            }
            case 13 -> {
                if (busy()) return;
                check(Profiles.get().getSelected() == first && booleanSetting.get() == savedBoolean,
                    "Switched back to the first profile's saved setting");
                clickPresetRow(account, 1);
                stage++;
            }
            case 14 -> {
                if (busy()) return;
                check(Profiles.get().getSelected() == second, "Selected the second profile before removing the first");
                clickPresetIcon(account, 0, true);
                check(!field(account, "confirmDeleteId").equals(""), "Delete asks for a second click on the same row");
                stage++;
            }
            case 15 -> {
                capture("profile-manager-delete-confirm.png");
                clickPresetIcon(account, 0, true);
                stage++;
            }
            case 16 -> {
                if (busy()) return;
                check(Profiles.get().get(RENAMED) == null && Profiles.get().getSelected() == second,
                    "Deleted the profile while keeping the other profile active");
                check(!Files.exists(first.getFile()), "Deleted the profile's per-parameter directory");
                insert();
                stage++;
            }
            case 17 -> {
                check(mc.gui.screen() != browser, "Insert hid the module browser");
                insert();
                stage++;
            }
            case 18 -> {
                check(mc.gui.screen() == browser && profilesOpen(), "Insert restored the open Presets popover");
                capture("profile-manager-restored.png");
                keyPress(KEY_ESCAPE, 0);
                keyPress(KEY_ESCAPE, 0);
                stage++;
            }
            case 19 -> {
                if (screenshotsWritten < screenshots.size()) return;
                for (Path image : screenshots) check(Files.size(image) > 0, "Captured " + image);
                check(mc.gui.screen() == browser && !account.isOpen(), "Escape closed the nested popovers without leaving the browser");
                Config.get().hiddenModules.set(new ArrayList<>(originalHidden));
                check(Files.readString(MeteorClient.FOLDER.toPath().resolve("profiles/profiles.nbt"))
                    .equals("legacy-profile-archive-preserved"), "Left the old profile archive untouched");
                Files.writeString(Path.of("profile-manager.ok"), String.join("\n", checks) + "\nPASS " + checks.size() + "\n");
                System.out.println("PROFILE_MANAGER_CHECK PASS " + checks.size());
                mc.stop();
                stage++;
            }
        }
    }

    private void chooseSettings() {
        List<Module> accessible = Profiles.get().getAccessibleModules();
        outer:
        for (Module module : accessible) {
            for (SettingGroup group : module.settings) {
                for (Setting<?> setting : group) {
                    if (setting instanceof BoolSetting bool && bool.isVisible() && theme.hasSettingEditor(bool)) {
                        settingModule = module;
                        settingGroup = group;
                        booleanSetting = bool;
                        break outer;
                    }
                }
            }
        }
        if (booleanSetting == null) throw new AssertionError("No visible boolean module setting was available.");
        originalBoolean = booleanSetting.get();
        hiddenModule = accessible.stream().filter(module -> module != settingModule).findFirst()
            .orElseThrow(() -> new AssertionError("No second visible module was available."));
        List<Module> hidden = new ArrayList<>(originalHidden);
        hidden.add(hiddenModule);
        Config.get().hiddenModules.set(hidden);
        check(!Profiles.get().getAccessibleModules().contains(hiddenModule), "Hidden modules are excluded from profile capture");
    }

    private void checkSnapshot(Profile profile, Module excludedModule) throws Exception {
        Path folder = profile.getFile();
        long fileCount;
        Set<String> paths = new HashSet<>();
        try (var files = Files.walk(folder)) {
            List<Path> parameters = files.filter(Files::isRegularFile).filter(path -> path.toString().endsWith(".nbt")).toList();
            fileCount = parameters.size();
            for (Path file : parameters) {
                String key = folder.relativize(file).toString().toLowerCase(Locale.ROOT);
                if (!paths.add(key)) throw new AssertionError("Duplicate case-insensitive profile parameter path " + key);
                CompoundTag tag = NbtIo.read(file);
                if (tag == null) throw new AssertionError("Invalid profile parameter file " + file);
            }
        }
        check(true, "Stored each parameter in a valid, unique NBT file");
        long expectedCount = 3;
        for (Module module : Profiles.get().getAccessibleModules()) {
            expectedCount += 5;
            for (SettingGroup group : module.settings) {
                for (Setting<?> setting : group) if (theme.hasSettingEditor(setting)) expectedCount++;
            }
        }
        check(fileCount == expectedCount, "Stored exactly the parameter files exposed by the current GUI settings editor");
        try (var menuFiles = Files.list(folder.resolve("menu"))) {
            check(menuFiles.filter(path -> path.toString().endsWith(".nbt")).count() == 3,
                "Stored exactly the three menu values exposed by the account menu");
        }
        check(!Files.exists(folder.resolve("modules").resolve(segment(excludedModule.name))),
            "Excluded the module hidden from the module browser");
        try (var roots = Files.list(folder)) {
            check(roots.map(path -> path.getFileName().toString()).allMatch(name -> name.equals("modules") || name.equals("menu")),
                "The profile contains no HUD, friend, waypoint, macro, or proxy data");
        }
    }

    private Path findSettingFile(Profile profile, Module module, SettingGroup group, Setting<?> setting) throws Exception {
        int groupIndex = module.settings.groups.indexOf(group);
        int groupOccurrence = 0;
        for (int i = 0; i < groupIndex; i++) if (module.settings.groups.get(i).name.equals(group.name)) groupOccurrence++;
        int settingOccurrence = 0;
        boolean found = false;
        for (Setting<?> current : group) {
            if (current == setting) {
                found = true;
                break;
            }
            if (current.name.equals(setting.name)) settingOccurrence++;
        }
        if (!found) throw new AssertionError("Setting was not in its group.");
        return profile.getFile().resolve("modules").resolve(segment(module.name, 0)).resolve("settings")
            .resolve(segment(group.name, groupOccurrence)).resolve(segment(setting.name, settingOccurrence) + ".nbt");
    }

    private static String segment(String value) throws Exception {
        return segment(value, 0);
    }

    private static String segment(String value, int occurrence) throws Exception {
        String normalized = value.toLowerCase(Locale.ROOT);
        StringBuilder slug = new StringBuilder(28);
        boolean separator = false;
        for (int i = 0; i < normalized.length() && slug.length() < 24; i++) {
            char c = normalized.charAt(i);
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') {
                slug.append(c);
                separator = false;
            } else if (!separator && !slug.isEmpty()) {
                slug.append('-');
                separator = true;
            }
        }
        while (!slug.isEmpty() && slug.charAt(slug.length() - 1) == '-') slug.setLength(slug.length() - 1);
        if (slug.isEmpty()) slug.append("value");
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        return slug + "-" + digest.substring(0, 16) + (occurrence == 0 ? "" : "-" + (occurrence + 1));
    }

    private boolean busy() throws Exception {
        return (boolean) field(account, "busy");
    }

    private boolean profilesOpen() throws Exception {
        return (boolean) field(account, "profilesOpen");
    }

    private String input() throws Exception {
        return (String) field(account, "profileInput");
    }

    private String notice() throws Exception {
        return (String) field(account, "notice");
    }

    private void type(String value, boolean clear) {
        if (clear) keyPress(KEY_A, MOD_CONTROL);
        mc.keyboardHandler.textInput(mc.getWindow().handle(), value);
    }

    private void keyPress(int key, int modifiers) {
        long handle = mc.getWindow().handle();
        mc.keyboardHandler.keyPress(handle, PRESS, new KeyEvent(key, key, modifiers, false));
        mc.keyboardHandler.keyPress(handle, RELEASE, new KeyEvent(key, key, modifiers, false));
    }

    private void clickProfileRow(WProfileMenu menu) throws Exception {
        var popupMethod = WProfileMenu.class.getDeclaredMethod("popup");
        popupMethod.setAccessible(true);
        Object popup = popupMethod.invoke(menu);
        double x = (double) field(popup, "x");
        double y = (double) field(popup, "y");
        double unit = (double) field(popup, "unit");
        click((WidgetScreen) mc.gui.screen(), x + 102 * unit, y + 156 * unit);
    }

    private Object presetsPanel(WProfileMenu menu) throws Exception {
        var popupMethod = WProfileMenu.class.getDeclaredMethod("popup");
        popupMethod.setAccessible(true);
        Object popup = popupMethod.invoke(menu);
        var presetsMethod = WProfileMenu.class.getDeclaredMethod("presets", popup.getClass());
        presetsMethod.setAccessible(true);
        return presetsMethod.invoke(menu, popup);
    }

    private double presetsWidth(WProfileMenu menu, Object panel) throws Exception {
        var method = WProfileMenu.class.getDeclaredMethod("presetsWidth", panel.getClass());
        method.setAccessible(true);
        return (double) method.invoke(menu, panel);
    }

    private double presetsHeight(WProfileMenu menu, Object panel) throws Exception {
        var method = WProfileMenu.class.getDeclaredMethod("presetsHeight", panel.getClass());
        method.setAccessible(true);
        return (double) method.invoke(menu, panel);
    }

    private double presetsListHeight(WProfileMenu menu, Object panel) throws Exception {
        var method = WProfileMenu.class.getDeclaredMethod("presetsListHeight", double.class);
        method.setAccessible(true);
        return (double) method.invoke(menu, presetsHeight(menu, panel));
    }

    private double presetsUnit(Object panel) throws Exception {
        return (double) field(panel, "unit");
    }

    private void clickPresetInput(WProfileMenu menu) throws Exception {
        Object panel = presetsPanel(menu);
        double unit = presetsUnit(panel);
        click((WidgetScreen) mc.gui.screen(), (double) field(panel, "x") + 50 * unit,
            (double) field(panel, "y") + 28 * unit);
    }

    private void clickPresetPlus(WProfileMenu menu) throws Exception {
        Object panel = presetsPanel(menu);
        double unit = presetsUnit(panel), width = presetsWidth(menu, panel);
        click((WidgetScreen) mc.gui.screen(), (double) field(panel, "x") + (width - 25.5) * unit,
            (double) field(panel, "y") + 28 * unit);
    }

    private void clickPresetRow(WProfileMenu menu, int index) throws Exception {
        Object panel = presetsPanel(menu);
        double unit = presetsUnit(panel);
        click((WidgetScreen) mc.gui.screen(), (double) field(panel, "x") + 60 * unit,
            (double) field(panel, "y") + (56 + index * 39 + 19.5) * unit);
    }

    private void clickPresetIcon(WProfileMenu menu, int index, boolean delete) throws Exception {
        Object panel = presetsPanel(menu);
        double unit = presetsUnit(panel), width = presetsWidth(menu, panel);
        double offset = width - (double) field(menu, delete ? "DELETE_INSET" : "RENAME_INSET");
        click((WidgetScreen) mc.gui.screen(), (double) field(panel, "x") + offset * unit,
            (double) field(panel, "y") + (56 + index * 39 + 19.5) * unit);
    }

    private void scrollPresetList(Object panel, double amount) throws Exception {
        double unit = presetsUnit(panel);
        double x = (double) field(panel, "x") + 100 * unit;
        double y = (double) field(panel, "y") + 145 * unit;
        double scale = mc.getWindow().getGuiScale();
        browser.mouseMoved(x / scale, y / scale);
        browser.mouseScrolled(x / scale, y / scale, 0, amount);
    }

    private <T extends WWidget> T findWidget(Object screen, Class<T> type) throws Exception {
        for (WWidget widget : widgets((WWidget) field(screen, "panel"))) {
            if (type.isInstance(widget)) return type.cast(widget);
        }
        throw new AssertionError("Could not find widget " + type.getSimpleName());
    }

    private static List<WWidget> widgets(WWidget root) {
        List<WWidget> result = new ArrayList<>();
        result.add(root);
        if (root instanceof WContainer container) {
            for (var cell : container.cells) result.addAll(widgets(cell.widget()));
        }
        return result;
    }

    private void click(WWidget widget) {
        click((WidgetScreen) mc.gui.screen(), widget.x + widget.width / 2, widget.y + widget.height / 2);
    }

    private void click(WidgetScreen screen, double x, double y) {
        double scale = mc.getWindow().getGuiScale();
        screen.mouseMoved(x / scale, y / scale);
        MouseButtonEvent event = new MouseButtonEvent(x / scale, y / scale, new MouseButtonInfo(MOUSE_BUTTON_LEFT, 0));
        screen.mouseClicked(event, false);
        screen.mouseReleased(event);
    }

    private void insert() {
        long handle = mc.getWindow().handle();
        mc.keyboardHandler.keyPress(handle, PRESS, new KeyEvent(KEY_INSERT, KEY_INSERT, 0, false));
        mc.keyboardHandler.keyPress(handle, REPEAT, new KeyEvent(KEY_INSERT, KEY_INSERT, 0, true));
        mc.keyboardHandler.keyPress(handle, RELEASE, new KeyEvent(KEY_INSERT, KEY_INSERT, 0, false));
    }

    private static Object field(Object instance, String name) throws Exception {
        for (Class<?> type = instance.getClass(); type != null; type = type.getSuperclass()) {
            try {
                var field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(instance);
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static void setField(Object instance, String name, Object value) throws Exception {
        for (Class<?> type = instance.getClass(); type != null; type = type.getSuperclass()) {
            try {
                var field = type.getDeclaredField(name);
                field.setAccessible(true);
                field.set(instance, value);
                return;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(name);
    }

    private void capture(String name) {
        if (mc.gui.screen() instanceof WidgetScreen screen) screen.mouseMoved(1, 1);
        screenshots.add(Path.of(name));
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) { image.writeToFile(Path.of(name)); screenshotsWritten++; }
            catch (Exception e) { screenshotError = e; }
        });
    }

    private void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        checks.add("PASS " + message);
        System.out.println("PROFILE_MANAGER_CHECK PASS " + message);
    }
}
