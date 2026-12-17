/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

import com.mojang.blaze3d.systems.RenderSystem;
import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.renderer.UiFade;
import meteordevelopment.meteorclient.gui.screens.ModuleScreen;
import meteordevelopment.meteorclient.gui.screens.ModulesScreen;
import meteordevelopment.meteorclient.gui.screens.settings.ColorSettingScreen;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.NightMode;
import meteordevelopment.meteorclient.utils.render.DisplayItemUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.Items;
import org.joml.Vector4f;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Fixed-progress, real framebuffer checks. No test hooks in the production renderer. */
public final class MenuFadeCheck implements ClientModInitializer {
    private enum View { Menu, Search, Account, Choices, Nested, Details, Tooltip, Palette, Stack }
    private static final View[] VIEWS = View.values();
    private static final int STEPS = 4;
    private static final int FIXED_FRAMES = VIEWS.length * (STEPS + 1);
    private static final Path DISMISS = Path.of("Palette-dismiss.png");
    private final AtomicInteger saved = new AtomicInteger();
    private Minecraft mc;
    private MeteorGuiTheme theme;
    private Browser browser;
    private int ticks, elapsed, index = -1;
    private View view;
    private double progress;
    private volatile Throwable error;

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                mc = client;
                if (error != null) throw error;
                if (++elapsed > 1200) throw new AssertionError("Timeout at frame " + index);
                if (mc.gui.overlay() != null || GuiThemes.get() == null || mc.gui.screen() == null) return;
                mc.getFramerateLimitTracker().onInputReceived();
                if (++ticks < (index < 0 ? 25 : 4)) return;
                ticks = 0;
                if (index == FIXED_FRAMES) {
                    if (saved.get() != index + 1) return;
                    if (mc.gui.screen() != browser) throw new AssertionError("Palette did not return to the same parent");
                    verify();
                    Files.writeString(Path.of("menu-fade.ok"), "PASS " + saved.get() + " frames");
                    mc.stop();
                    return;
                }
                if (index >= 0) capture(frame(view, index % (STEPS + 1)));
                if (++index == FIXED_FRAMES) {
                    mc.gui.screen().onClose();
                    return;
                }
                view = VIEWS[index / (STEPS + 1)];
                progress = index % (STEPS + 1) / (double) STEPS;
                if (progress != 0) return;
                theme = (MeteorGuiTheme) GuiThemes.get();
                theme.uiAnimations.set(true);
                theme.uiSize.set(MeteorGuiTheme.UiSize.Large);
                theme.uiEffects.set(MeteorGuiTheme.UiEffects.High);
                theme.modernLightMode.set(false);
                theme.applyModernPalette();
                mc.gui.setScreen(browser = new Browser());
                if (view == View.Details) mc.gui.setScreen(new Details());
                if (view == View.Palette || view == View.Stack) mc.gui.setScreen(new Palette());
            } catch (Throwable failure) {
                failure.printStackTrace();
                try { Files.writeString(Path.of("menu-fade.failed"), failure.toString()); } catch (Exception ignored) {}
                mc.stop();
            }
        });
    }

    private void capture(Path file) {
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(file);
                saved.incrementAndGet();
            } catch (Throwable failure) { error = failure; }
        });
    }

    private void clearScene() {
        var target = mc.gameRenderer.mainRenderTarget().getColorTextureView();
        RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.texture(), new Vector4f(.82f, .86f, .91f, .17f));
    }

    private final class Browser extends ModulesScreen {
        Browser() { super(MenuFadeCheck.this.theme); }

        @Override public void initWidgets() {
            super.initWidgets();
            add(new WWidget() {
                @Override protected void onCalculateSize() { width = height = 1; }
                @Override protected void onRender(GuiRenderer renderer, double x, double y, double delta) {
                    if (view == View.Search) {
                        renderer.post(() -> renderer.item(DisplayItemUtils.toStack(Items.GOLDEN_APPLE, 4), 460, 155, 4, true));
                        renderer.text("组合透明度", 570, 173, Color.WHITE, false);
                    }
                    renderer.tooltip = view == View.Tooltip ? "Tooltip 图示" : null;
                    field(renderer, "tooltipAnimProgress", view == View.Tooltip ? progress : 0d);
                }
            });
        }

        @Override public void renderCustom(GuiGraphicsExtractor graphics, int x, int y, float delta) {
            if (mc.gui.screen() == this) clearScene();
            animProgress = view == View.Menu || view == View.Search || view == View.Nested ? progress : 1;
            Object panel = field(this, "panel");
            if (view == View.Search) {
                WTextBox search = (WTextBox) field(panel, "search");
                search.setFocused(true);
                field(search, "cursorVisible", true);
                field(search, "animProgress", .8d);
            }
            Object profile = field(panel, "profile");
            double face = view == View.Account ? progress : view == View.Choices ? 1 : view == View.Nested ? .5 : 0;
            field(profile, "opening", 1 - Math.cbrt(1 - face));
            field(profile, "expand", view == View.Choices ? progress : view == View.Nested ? .5d : 0d);
            super.renderCustom(graphics, 100, 100, 0);
        }
    }

    private final class Details extends ModuleScreen {
        Details() { super(MenuFadeCheck.this.theme, Modules.get().get(NightMode.class)); }
        @Override public void renderCustom(GuiGraphicsExtractor graphics, int x, int y, float delta) {
            clearScene();
            animProgress = progress;
            super.renderCustom(graphics, 100, 100, 0);
        }
    }

    private final class Palette extends ColorSettingScreen {
        Palette() { super(MenuFadeCheck.this.theme, MenuFadeCheck.this.theme.menuAccent); }
        @Override public void renderCustom(GuiGraphicsExtractor graphics, int x, int y, float delta) {
            clearScene();
            animProgress = view == View.Palette ? progress : 1;
            field(this, "stackOpacity", view == View.Stack ? progress : 1d);
            // Capture the exact handoff frame before the next browser render can cover a flash.
            boolean dismiss = index == FIXED_FRAMES;
            super.renderCustom(graphics, 100, 100, dismiss ? 2 : 0);
            if (dismiss) capture(DISMISS);
        }
    }

    private static Path frame(View view, int step) { return Path.of(view + "-" + step * 100 / STEPS + ".png"); }

    private void verify() throws Exception {
        if ((int) field(UiFade.class, "depth") != 0 || (boolean) field(UiFade.class, "failed"))
            throw new AssertionError("Unbalanced fade scope or capture failure");
        for (Object layer : (List<?>) field(UiFade.class, "layers")) {
            if (field(layer, "background") != null) throw new AssertionError("A completed fade retained its background");
        }
        BufferedImage scene = ImageIO.read(frame(View.Menu, 0).toFile());
        BufferedImage menu = ImageIO.read(frame(View.Menu, STEPS).toFile());
        BufferedImage dismissed = ImageIO.read(DISMISS.toFile());
        for (int y = 0; y < scene.getHeight(); y++) for (int x = 0; x < scene.getWidth(); x++) {
            if (((scene.getRGB(x, y) ^ scene.getRGB(0, 0)) & 0xFFFFFF) != 0)
                throw new AssertionError("Menu leaked into the empty scene at " + x + "," + y);
            if (((dismissed.getRGB(x, y) ^ menu.getRGB(x, y)) & 0xFFFFFF) != 0)
                throw new AssertionError("Parent changed on the palette dismissal frame at " + x + "," + y);
        }
        for (View v : VIEWS) {
            BufferedImage full = ImageIO.read(frame(v, STEPS).toFile());
            BufferedImage previous = switch (v) {
                case Menu -> scene;
                case Choices -> ImageIO.read(frame(View.Account, STEPS).toFile());
                default -> menu;
            };
            int changed = 0;
            for (int y = 0; y < full.getHeight(); y++) for (int x = 0; x < full.getWidth(); x++) {
                if (((previous.getRGB(x, y) ^ full.getRGB(x, y)) & 0xFFFFFF) != 0) changed++;
            }
            if (changed < 100) throw new AssertionError(v + " content is missing");
            if (v == View.Account || v == View.Choices) continue; // These move as well as fade.
            BufferedImage base = v == View.Palette || v == View.Tooltip ? menu : scene;
            for (int step = 0; step < STEPS; step++) {
                BufferedImage current = ImageIO.read(frame(v, step).toFile());
                for (int y = 0; y < current.getHeight(); y++) for (int x = 0; x < current.getWidth(); x++) {
                    int a = base.getRGB(x, y), b = full.getRGB(x, y), pixel = current.getRGB(x, y);
                    for (int shift = 0; shift < 24; shift += 8) {
                        int expected = (a >> shift & 255) * (STEPS - step) + (b >> shift & 255) * step;
                        if (Math.abs((pixel >> shift & 255) * STEPS - expected) > 2 * STEPS)
                            throw new AssertionError(v + " fade at step " + step + " diverged at " + x + "," + y);
                    }
                }
            }
        }
        // Sample an empty horizontal strip across the old inner edge, below the avatar and above the rule.
        WWidget profile = (WWidget) field(field(browser, "panel"), "profile");
        double unit = theme.scale(1);
        double left = profile.x + profile.width + 4 * unit;
        double top = Math.min(profile.y + profile.height / 2 - 74 * unit, scene.getHeight() - 156 * unit);
        for (int step = 1; step < STEPS; step++) {
            checkEdge(View.Account, step, left + 21 * unit, top + 60 * unit);
            checkEdge(View.Choices, step, left + 236 * unit, top + 100 * unit);
        }
    }

    private void checkEdge(View view, int step, double x, double y) throws Exception {
        BufferedImage current = ImageIO.read(frame(view, step).toFile());
        for (int i = (int) x - 5; i <= (int) x + 5; i++) {
            int a = current.getRGB(i, (int) y), b = current.getRGB(i + 1, (int) y);
            for (int shift = 0; shift < 24; shift += 8) {
                if (Math.abs((a >> shift & 255) - (b >> shift & 255)) > 2)
                    throw new AssertionError(view + " has an inner shadow edge at " + i + "," + y);
            }
        }
    }

    private static Object field(Object owner, String name, Object... value) {
        for (Class<?> type = owner instanceof Class<?> c ? c : owner.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                if (value.length != 0) field.set(owner, value[0]);
                return field.get(owner);
            } catch (NoSuchFieldException ignored) {
            } catch (IllegalAccessException error) { throw new AssertionError(error); }
        }
        throw new AssertionError(name);
    }
}
