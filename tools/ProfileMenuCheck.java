/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

import com.mojang.blaze3d.platform.NativeImage;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.gui.WidgetScreen;
import meteordevelopment.meteorclient.gui.renderer.UiThemeReveal;
import meteordevelopment.meteorclient.gui.screens.ModuleScreen;
import meteordevelopment.meteorclient.gui.screens.ModulesScreen;
import meteordevelopment.meteorclient.gui.screens.settings.ColorSettingScreen;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme.UiSize;
import meteordevelopment.meteorclient.gui.themes.meteor.widgets.WProfileMenu;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.input.WDropdown;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.texture.Base64TextureProvider2d;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.ClientAsset;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import org.lwjgl.sdl.SDLVideo;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.function.Supplier;

import static com.mojang.blaze3d.platform.InputConstants.*;

/** Isolated client fixture. Exercise the normal screen input path without adding hooks to the mod. */
public final class ProfileMenuCheck implements ClientModInitializer {
    private final List<String> checks = new ArrayList<>();
    private final boolean inWorld = Files.isRegularFile(Path.of("saves/profile-menu/level.dat"));
    private Minecraft mc;
    private MeteorGuiTheme theme;
    private WidgetScreen screen;
    private WidgetScreen detail;
    private ColorSettingScreen palette;
    private WContainer panel;
    private WProfileMenu profile;
    private int stage, ticks, total;
    private volatile Throwable pixelError;
    private volatile int verifiedSkins;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                mc = client;
                if (++total > 1800) throw new AssertionError("Timeout at stage " + stage);
                if (pixelError != null) throw pixelError;
                if (mc.gui.overlay() != null || GuiThemes.get() == null) return;
                if (inWorld ? mc.player == null || mc.level == null : mc.gui.screen() == null) return;
                mc.getFramerateLimitTracker().onInputReceived();
                if (stage == 6 && ticks == 1) capture("transition");
                if (++ticks < (stage == 0 ? 25 : 16)) return;
                ticks = 0;
                step();
            } catch (Throwable e) {
                e.printStackTrace();
                try { Files.writeString(Path.of("profile-menu.failed"), "Stage " + stage + ": " + e); }
                catch (Exception ignored) {}
                mc.stop();
            }
        });
    }

    private void step() throws Exception {
        switch (stage++) {
            case 0 -> {
                if (inWorld) check(mc.getSingleplayerServer() != null, "Loaded the isolated singleplayer world");
                theme = (MeteorGuiTheme) GuiThemes.get();
                theme.uiSize.set(UiSize.Large);
                theme.uiAnimations.set(true);
                theme.modernLightMode.set(false);
                insert();
                check(mc.gui.screen() instanceof ModulesScreen, "Insert opens the browser");
                bindScreen();
                WTextBox search = (WTextBox) field(panel, "search");
                text("3!");
                check(!search.isFocused() && search.get().isEmpty(), "Non-letters do not start a search");
                String letters = "AbCdEfGhIjKlMnOpQrStUvWxYz";
                StringBuilder received = new StringBuilder();
                for (int i = 0; i < letters.length(); i++) {
                    int key = KEY_A + i;
                    char c = letters.charAt(i);
                    long handle = mc.getWindow().handle();
                    mc.keyboardHandler.keyPress(handle, PRESS, new KeyEvent(key, c, 0, false));
                    text(String.valueOf(c));
                    mc.keyboardHandler.keyPress(handle, RELEASE, new KeyEvent(key, c, 0, false));
                    if (search.isFocused()) received.append(search.get());
                    search.set("");
                    search.setFocused(false);
                }
                check(letters.contentEquals(received), "All 26 letters start search exactly once before the first frame");
                search.action.run();
            }
            case 1 -> {
                capture("closed");
                double oldX = panel.x + theme.scale(536), oldY = panel.y + theme.scale(552);
                check(panel.cells.stream().noneMatch(cell -> cell.widget() instanceof WDropdown<?> || cell.widget().isOver(oldX, oldY)),
                    "Old footer scale selector and its hit area are gone");
                click(oldX, oldY, MOUSE_BUTTON_LEFT);
                check(!profile.isOpen() && theme.uiSize.get() == UiSize.Large, "Footer text has no scale action");
                screen.mouseClicked(event(profile.x + 10, profile.y + 10, MOUSE_BUTTON_LEFT), false);
                screen.mouseReleased(event(1, 1, MOUSE_BUTTON_LEFT));
                check(!profile.isOpen(), "Releasing outside the account button cancels");
                click(profile);
                check(profile.isOpen(), "Clicking the account opens its popover");
            }
            case 2 -> {
                capture("dark-125");
                WWidget card = firstCard();
                double scale = mc.getWindow().getGuiScale();
                screen.mouseMoved((card.x + 5) / scale, (card.y + 5) / scale);
                screen.mouseScrolled((card.x + 5) / scale, (card.y + 5) / scale, 0, -1);
                screen.keyPressed(new KeyEvent(KEY_F, KEY_F, MOD_CONTROL, false));
                text("abc");
                check((int) field(panel, "modulePage") == 0, "Wheel does not turn pages behind the popover");
                check(!((WTextBox) field(panel, "search")).isFocused(), "Search shortcut is blocked");
                popupClick(193, 96);
                check((boolean) field(profile, "options"), "Scale chevron opens the options");
            }
            case 3 -> {
                capture("scale-125");
                escape();
                check(profile.isOpen() && !(boolean) field(profile, "options"), "Escape dismisses just the options");
                popupClick(80, 96);
                popupClick(270, 81);
                check(theme.uiSize.get() == UiSize.Default, "Scale switches to 100%");
            }
            case 4 -> {
                checkScale();
                capture("dark-100");
                popupClick(80, 96);
                popupClick(270, 111);
                check(theme.uiSize.get() == UiSize.Large, "Scale switches back to 125%");
            }
            case 5 -> {
                checkScale();
                popupClick(163, 126);
                check(reveal().isActive(), "Style starts the reveal");
            }
            case 6 -> {
                check(theme.modernLightMode.get() && !reveal().isActive(), "Light theme reveal completes");
                capture("light-125");
                popupClick(189, 126);
                check(mc.gui.screen() instanceof ColorSettingScreen picker && picker.parent == screen,
                    "Accent chip opens the palette over the browser");
            }
            case 7 -> {
                WTextBox hex = (WTextBox) field(mc.gui.screen(), "hex");
                hex.set("#12A4DD");
                hex.action.run();
                checkAccent();
                capture("palette");
                escape();
            }
            case 8 -> {
                check(mc.gui.screen() == screen && profile.isOpen(), "Palette restores the same open popover");
                var file = MeteorClient.FOLDER.toPath().resolve("gui/themes/" + theme.name + ".nbt");
                var saved = NbtIo.read(file);
                check(saved != null && saved.getCompound("settings").equals(theme.toTag().getCompound("settings")),
                    "Theme and accent have been saved to disk");
                popupClick(163, 126);
            }
            case 9 -> {
                check(!theme.modernLightMode.get() && !reveal().isActive(), "Dark theme reveal completes");
                checkAccent();
                capture("custom-accent");
                WWidget card = firstCard();
                Module module = (Module) field(card, "module");
                boolean active = module.isActive();
                click(card);
                check(!profile.isOpen() && module.isActive() == active, "Outside click cannot toggle the underlying card");
                click(profile);
                escape();
                check(!profile.isOpen() && mc.gui.screen() == screen, "Escape closes only the popover");
                click(card.x + 10, card.y + 10, MOUSE_BUTTON_RIGHT);
                check(mc.gui.screen() instanceof ModuleScreen, "Normal detail navigation still works");
                bindScreen();
            }
            case 10 -> {
                click(profile);
                check(profile.isOpen(), "Details share the account button");
            }
            case 11 -> {
                capture("details");
                theme.uiEffects.set(MeteorGuiTheme.UiEffects.Off);
                theme.uiAnimations.set(false);
                SDLVideo.SDL_SetWindowSize(mc.getWindow().handle(), 854, 480);
            }
            case 12 -> {
                check(mc.getWindow().getHeight() == 480 && profile.y + profile.height <= 480,
                    "Account stays inside the small window");
                popupClick(163, 126);
                check(theme.modernLightMode.get() && !reveal().isActive(), "Animations off applies Style immediately");
                popupClick(80, 96);
            }
            case 13 -> {
                capture("small-no-effects");
                popupClick(270, 81);
                check(theme.uiSize.get() == UiSize.Default, "Small-window scale options are clickable");
                useTestSkin(64);
            }
            case 14 -> captureSkin("skin-64");
            case 15 -> useTestSkin(32);
            case 16 -> captureSkin("skin-32");
            case 17 -> {
                check(verifiedSkins == 2, "Both standard and legacy skins show face and hat in both avatars");
                click(profile);
                check(!profile.isOpen(), "Account toggles closed");
                mc.gui.setScreen(screen.parent);
                bindScreen();
            }
            case 18 -> {
                check(screen instanceof ModulesScreen, "Back to the browser at small window size");
                capture("footer-small");
                WWidget card = firstCard();
                double x = (card.x + 10) / mc.getWindow().getGuiScale();
                double y = (card.y + 10) / mc.getWindow().getGuiScale();
                screen.mouseMoved(x, y);
                screen.mouseScrolled(x, y, 0, -1);
                check((int) field(panel, "modulePage") == 1, "Wheel advances pages after popover closes");
            }
            case 19 -> {
                capture("footer-next-page");
                click(profile);
                popupClick(80, 96);
                popupClick(270, 111);
            }
            case 20 -> {
                check(theme.uiSize.get() == UiSize.Large && (int) field(panel, "modulePage") == 1,
                    "Changing Menu Scale keeps the current page");
                insert();
            }
            case 21 -> {
                reopen();
                check(mc.gui.screen() == screen && profile.isOpen() && (int) field(panel, "modulePage") == 1,
                    "Insert restores the popover and current page with animations off");
                escape();
                theme.uiAnimations.set(true);
                text("s");
                check((int) field(panel, "modulePage") == 0, "Quick search starts on page one");
            }
            case 22 -> insert();
            case 23 -> {
                reopen();
                text("P");
                WTextBox search = (WTextBox) field(panel, "search");
                check(mc.gui.screen() == screen && search.isFocused() && search.get().equals("sP"),
                    "Insert works in a focused search and restores the cursor");
                insert();
                insert();
            }
            case 24 -> {
                check(mc.gui.screen() == screen, "Quick second press reverses hiding");
                WWidget card = firstCard();
                click(card.x + 5, card.y + 5, MOUSE_BUTTON_RIGHT);
                detail = (ModuleScreen) mc.gui.screen();
                insert();
            }
            case 25 -> {
                reopen();
                check(mc.gui.screen() == detail && detail.parent == screen, "Insert restores the detail page and its browser");
                palette = new ColorSettingScreen(theme, theme.menuAccent);
                mc.gui.setScreen(palette);
            }
            case 26 -> {
                WTextBox hex = (WTextBox) field(palette, "hex");
                hex.set("#12");
                hex.setFocused(true);
            }
            case 27 -> insert();
            case 28 -> {
                reopen();
                WTextBox hex = (WTextBox) field(palette, "hex");
                check(mc.gui.screen() == palette && hex.isFocused() && hex.get().equals("#12"),
                    "Insert restores a modal with its unfinished HEX edit");
                escape();
            }
            case 29 -> {
                check(mc.gui.screen() == detail, "Escape from the restored palette returns to details");
                WWidget tabs = (WWidget) field(field(detail, "panel"), "tabs");
                double scale = mc.getWindow().getGuiScale();
                detail.mouseMoved((tabs.x + 4) / scale, (tabs.y + 4) / scale);
                for (int i = 0; i < ((List<?>) field(tabs, "tabs")).size(); i++) tabs.mouseScrolled(-1);
            }
            case 30 -> {
                WWidget button = (WWidget) field(field(detail, "keybind"), "button");
                var click = event(button.x + 4, button.y + 4, MOUSE_BUTTON_LEFT);
                detail.mouseClicked(click, false);
                detail.mouseReleased(click);
                check(Modules.get().isBinding(), "Module key capture started");
                insert();
            }
            case 31 -> {
                check(!Modules.get().isBinding() && !((Module) field(detail, "module")).keybind.isSet(),
                    "Insert cancels key capture without assigning a key");
                reopen();
                check(mc.gui.screen() == detail && field(detail, "keybind") != null, "Selected settings tab is preserved");
                escape();
            }
            case 32 -> {
                check(mc.gui.screen() == screen && ((WTextBox) field(panel, "search")).get().equals("sP"),
                    "Escape from details restores the original results");
                screen.mouseClicked(event(panel.x + 35, panel.y + 30, MOUSE_BUTTON_LEFT), false);
                check((boolean) field(panel, "dragging"), "Menu drag started");
                insert();
            }
            case 33 -> {
                reopen();
                check(!(boolean) field(panel, "dragging"), "Dragging is released when hidden");
                Files.writeString(Path.of("profile-menu.ok"), String.join("\n", checks) + "\nPASS " + checks.size());
                mc.stop();
            }
        }
    }

    private void bindScreen() throws Exception {
        screen = (WidgetScreen) mc.gui.screen();
        panel = (WContainer) field(screen, "panel");
        profile = (WProfileMenu) field(panel, "profile");
    }

    private WWidget firstCard() throws Exception {
        return ((WContainer) field(panel, "moduleGrid")).cells.getFirst().widget();
    }

    private void checkScale() {
        double scale = theme.uiSize.get().menuScale;
        check(Math.abs(panel.width - 830 * scale) < 1 && Math.abs(profile.height - 38 * scale) < 1 && profile.isOpen(),
            "Menu and account resize in place at " + theme.uiSize.get());
    }

    private void checkAccent() {
        var color = theme.menuAccent.get();
        check(color.r == 18 && color.g == 164 && color.b == 221, "Custom accent is #12A4DD");
    }

    private UiThemeReveal reveal() throws Exception {
        return (UiThemeReveal) field(screen, "themeReveal");
    }

    private static Object field(Object instance, String name) throws Exception {
        for (Class<?> type = instance.getClass(); type != null; type = type.getSuperclass()) {
            try {
                var f = type.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(instance);
            } catch (NoSuchFieldException ignored) {}
        }
        throw new NoSuchFieldException(name);
    }

    private void escape() {
        mc.gui.screen().keyPressed(new KeyEvent(KEY_ESCAPE, KEY_ESCAPE, 0, false));
    }

    private void insert() {
        long handle = mc.getWindow().handle();
        mc.keyboardHandler.keyPress(handle, PRESS, new KeyEvent(KEY_INSERT, KEY_INSERT, 0, false));
        mc.keyboardHandler.keyPress(handle, REPEAT, new KeyEvent(KEY_INSERT, KEY_INSERT, 0, true));
        mc.keyboardHandler.keyPress(handle, RELEASE, new KeyEvent(KEY_INSERT, KEY_INSERT, 0, false));
    }

    private void reopen() {
        check(mc.gui.screen() == screen.parent, "Insert hides all menu layers");
        insert();
    }

    private void text(String text) {
        mc.keyboardHandler.textInput(mc.getWindow().handle(), text);
    }

    private MouseButtonEvent event(double x, double y, int button) {
        double scale = mc.getWindow().getGuiScale();
        return new MouseButtonEvent(x / scale, y / scale, new MouseButtonInfo(button, 0));
    }

    private void click(double x, double y, int button) {
        var event = event(x, y, button);
        screen.mouseClicked(event, false);
        screen.mouseReleased(event);
        screen.mouseMoved(0, 0);
    }

    private void click(WWidget widget) {
        click(widget.x + widget.width / 2, widget.y + widget.height / 2, MOUSE_BUTTON_LEFT);
    }

    private double popupX() {
        return profile.x + profile.width + theme.scale(4);
    }

    private double popupY() {
        return Math.max(0, Math.min(profile.y + (profile.height - theme.scale(180)) / 2,
            mc.getWindow().getHeight() - theme.scale(188)));
    }

    private void popupClick(double x, double y) {
        click(popupX() + theme.scale(x), popupY() + theme.scale(y), MOUSE_BUTTON_LEFT);
    }

    private void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        checks.add("PASS " + message);
        System.out.println("PROFILE_CHECK PASS " + message);
    }

    private void capture(String name) {
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) { image.writeToFile(Path.of(name + ".png")); }
            catch (Exception e) { pixelError = e; }
        });
    }

    // In a world, assign a distinct skin to the local player so the default cannot pass by accident.
    private void useTestSkin(int height) throws Exception {
        var image = new BufferedImage(64, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                image.setRGB(8 + x, 8 + y, x < 4 ? 0xffff0000 : 0xff0000ff);
                if (y < 3) image.setRGB(40 + x, 8 + y, 0xff00ff00);
            }
        }
        var png = new ByteArrayOutputStream();
        ImageIO.write(image, "png", png);
        var path = inWorld ? Identifier.parse("profile_check:textures/face_" + height + ".png")
            : DefaultPlayerSkin.get(mc.getUser().getProfileId()).body().texturePath();
        mc.getTextureManager().registerProvider(path, new Base64TextureProvider2d(Base64.getEncoder().encodeToString(png.toByteArray())));
        if (inWorld) {
            var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            var skin = new PlayerSkin(new ClientAsset.ResourceTexture(path, path), null, null, mc.player.getSkin().model(), false);
            var lookup = PlayerInfo.class.getDeclaredField("skinLookup");
            lookup.setAccessible(true);
            lookup.set(info, (Supplier<PlayerSkin>) () -> skin);
            check(mc.player.getSkin().body().texturePath().equals(path), "Local player uses test skin 64x" + height);
        }
    }

    private void captureSkin(String name) {
        double bx = profile.x + theme.scale(7), by = profile.y + theme.scale(5), small = theme.scale(28);
        double px = popupX() + theme.scale(19), py = popupY() + theme.scale(14), large = theme.scale(38);
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(Path.of(name + ".png"));
                verifyAvatar(image, bx, by, small);
                verifyAvatar(image, px, py, large);
                verifiedSkins++;
            } catch (Throwable error) { pixelError = error; }
        });
    }

    private static void verifyAvatar(NativeImage image, double x, double y, double size) {
        int left = image.getPixel((int) (x + size * .25), (int) (y + size * .60)) & 0xffffff;
        int right = image.getPixel((int) (x + size * .75), (int) (y + size * .60)) & 0xffffff;
        int top = image.getPixel((int) (x + size * .50), (int) (y + size * .20)) & 0xffffff;
        if (left != 0xff0000 || right != 0x0000ff || top != 0x00ff00) {
            throw new AssertionError("Wrong face/hat pixels: %06X %06X %06X".formatted(left, right, top));
        }
    }
}
