/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.gui.WidgetScreen;
import meteordevelopment.meteorclient.gui.screens.ModuleScreen;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.input.WRegistryDropdown;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.ESP;
import meteordevelopment.meteorclient.systems.modules.render.Xray;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import org.lwjgl.sdl.SDLVideo;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static com.mojang.blaze3d.platform.InputConstants.*;

public final class RegistryDropdownCheck implements ClientModInitializer {
    private final List<String> checks = new ArrayList<>();
    private final List<Path> screenshots = new ArrayList<>();
    private volatile Exception screenshotError;
    private volatile int screenshotsWritten;
    private Minecraft mc;
    private ModuleScreen screen;
    private WRegistryDropdown<?> anchor;
    private WWidget popup;
    private MeteorGuiTheme theme;
    private Collection<?> blocks, entities;
    private int stage, ticks, total;
    private final boolean inWorld = Files.exists(Path.of("saves/profile-menu/level.dat"));

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                mc = client;
                if (screenshotError != null) throw screenshotError;
                if (++total > 2400) throw new AssertionError("Timed out at stage " + stage);
                if (mc.gui.overlay() != null || GuiThemes.get() == null) return;
                if (inWorld ? mc.player == null || mc.level == null : mc.gui.screen() == null) return;
                if (stage == 0 && inWorld && mc.gui.screen() != null) return;
                mc.getFramerateLimitTracker().onInputReceived();
                if (++ticks < 12) return;
                ticks = 0;
                step();
            } catch (Throwable error) {
                error.printStackTrace();
                try { Files.writeString(Path.of("dropdown.failed"), "Stage " + stage + ": " + error); }
                catch (Exception ignored) {}
                mc.stop();
            }
        });
    }

    private void step() throws Exception {
        switch (stage) {
            case 0 -> {
                theme = (MeteorGuiTheme) GuiThemes.get();
                theme.uiSize.set(MeteorGuiTheme.UiSize.Default);
                theme.modernLightMode.set(false);
                var xray = Modules.get().get(Xray.class);
                blocks = (Collection<?>) xray.settings.get("whitelist").get();
                screen = new ModuleScreen(theme, xray);
                mc.gui.setScreen(screen);
            }
            case 1 -> {
                capture("summary.png");
                anchor = findWidget(screen, WRegistryDropdown.class);
                open();
                check(popup.y >= anchor.y + anchor.height, "Xray opens below the setting");
            }
            case 2 -> {
                capture("blocks.png");
                double s = mc.getWindow().getGuiScale();
                screen.mouseScrolled((popup.x + 22) / s, (popup.y + popup.height - 32) / s, 0, -2);
                check((int) field(field(popup, "left"), "first") > 0 && (int) field(field(popup, "right"), "first") == 0,
                    "Only hovered column scrolls");
                mc.keyboardHandler.textInput(mc.getWindow().handle(), "minecraft:stone");
            }
            case 3 -> {
                row(false, 0);
                check(blocks.contains(Blocks.STONE), "Left click adds stone");
                row(true, 0);
                check(!blocks.contains(Blocks.STONE), "Right column returns stone");
                check(field(screen, "popup") == popup, "Repeated transfers leave popup open");
                if (inWorld) insert();
            }
            case 4 -> {
                if (inWorld) {
                    check(mc.gui.screen() == null, "Insert hides dropdown and module together");
                    insert();
                }
            }
            case 5 -> {
                check(mc.gui.screen() == screen, "Restored original module screen, current " + mc.gui.screen());
                check(field(screen, "popup") == popup, "Restored same popup");
                String query = ((WTextBox) field(popup, "search")).get();
                check(query.equals("minecraft:stone"), "Retained search text, got " + query);
                screen.keyPressed(new KeyEvent(KEY_ESCAPE, KEY_ESCAPE, 0, false));
                check(field(screen, "popup") == null && mc.gui.screen() == screen, "Escape closes only popup");
                theme.modernLightMode.set(true);
                theme.uiSize.set(MeteorGuiTheme.UiSize.Large);
                var esp = Modules.get().get(ESP.class);
                entities = (Collection<?>) esp.settings.get("entities").get();
                screen = new ModuleScreen(theme, esp);
                mc.gui.setScreen(screen);
            }
            case 6 -> {
                anchor = findWidget(screen, WRegistryDropdown.class);
                var view = anchor.getView();
                view.mouseOver = true;
                view.onMouseScrolled(-30);
            }
            case 7 -> {
                open();
                check(popup.y + popup.height <= anchor.y, "ESP opens upward near bottom");
            }
            case 8 -> {
                capture("entities.png");
                mc.keyboardHandler.textInput(mc.getWindow().handle(), "minecraft:zombie");
            }
            case 9 -> {
                row(false, 1);
                check(entities.contains(EntityTypes.ZOMBIE), "Selected zombie");
                row(true, 1);
                check(!entities.contains(EntityTypes.ZOMBIE) && entities.contains(EntityTypes.PLAYER), "Removed zombie only");
                SDLVideo.SDL_SetWindowSize(mc.getWindow().handle(), 854, 480);
            }
            case 10 -> {
                check(popup.x >= 0 && popup.y >= 0 && popup.x + popup.width <= mc.getWindow().getWidth()
                    && popup.y + popup.height <= mc.getWindow().getHeight(), "Popup fits after resize");
                capture("small.png");
                click(screen, 2, 2);
                check(mc.gui.screen() == screen && field(screen, "popup") == null, "Outside click dismisses in place");
            }
            default -> {
                if (screenshotsWritten < screenshots.size()) return;
                Files.write(Path.of("dropdown.ok"), checks);
                mc.stop();
            }
        }
        stage++;
    }

    private void open() throws Exception {
        click(anchor);
        popup = (WWidget) field(screen, "popup");
        check(popup != null && mc.gui.screen() == screen, "Dropdown overlays current module");
    }

    private void row(boolean right, int index) throws Exception {
        click(screen, popup.x + popup.width * (right ? 0.75 : 0.25),
            (double) field(popup, "top") + (index + 0.5) * (double) field(popup, "rowHeight"));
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
        System.out.println("DROPDOWN_CHECK PASS " + message);
    }
}
