/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */
package meteordevelopment.meteorclient.gui.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.renderer.MeshRenderer;
import meteordevelopment.meteorclient.renderer.MeteorRenderPipelines;
import meteordevelopment.meteorclient.utils.render.color.Color;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** A snapshot of the complete old menu is peeled away by a growing circular mask. */
public final class UiThemeReveal implements AutoCloseable {
    private static final double DURATION = 0.48;
    private static final UiShapeRenderer MASK = new UiShapeRenderer();
    private GpuTextureView snapshot;
    private WWidget panel, requestedPanel;
    private double requestedX, requestedY;
    private boolean requested, active;
    private double x, y, width, height, centerX, centerY, maxRadius, elapsed;

    public void request(MeteorGuiTheme theme, WWidget sourcePanel, double sourceX, double sourceY) {
        if (!theme.uiAnimations.get()) {
            close();
            toggle(theme);
            return;
        }
        // A second click before the next frame cancels the pending toggle.
        requested = !requested;
        requestedPanel = sourcePanel;
        requestedX = sourceX;
        requestedY = sourceY;
    }

    public boolean isActive() {
        return active || requested;
    }

    public void render(MeteorGuiTheme theme, double delta, double alpha) {
        if (active) {
            boolean moved = panel.x != x || panel.y != y || panel.width != width || panel.height != height;
            boolean resized = snapshot.getWidth(0) != mc.gameRenderer.mainRenderTarget().getColorTextureView().getWidth(0)
                || snapshot.getHeight(0) != mc.gameRenderer.mainRenderTarget().getColorTextureView().getHeight(0);
            if (moved || resized || !theme.uiAnimations.get()) {
                releaseSnapshot();
            } else {
                elapsed += Math.max(0, delta);
                double progress = Math.min(1, elapsed / DURATION);
                if (progress >= 1) releaseSnapshot();
                else {
                    double radius = maxRadius * (1 - Math.pow(1 - progress, 3));
                    double corner = theme.scale(NeverloseUi.WINDOW_RADIUS);
                    MASK.setAlpha(alpha);
                    MASK.begin();
                    MASK.rectangle(x, y, width, height, corner, corner, corner, corner, 0, 1, Color.WHITE, Color.WHITE);
                    MASK.end();
                    MASK.renderReveal(snapshot, centerX, centerY, radius);
                }
            }
        }
        if (!requested) return;
        requested = false;
        if (requestedPanel == null) return;
        panel = requestedPanel;
        x = panel.x;
        y = panel.y;
        width = panel.width;
        height = panel.height;
        centerX = requestedX - x;
        centerY = requestedY - y;
        maxRadius = Math.hypot(Math.max(centerX, width - centerX), Math.max(centerY, height - centerY)) + 2;

        // Called after the menu and any previous reveal have been submitted.
        // Repeated toggles therefore capture the visible composite without a flash.
        var source = mc.gameRenderer.mainRenderTarget().getColorTextureView();
        if (snapshot == null) {
            var texture = RenderSystem.getDevice().createTexture("Menu theme snapshot", 15,
                source.texture().getFormat(), source.getWidth(0), source.getHeight(0), 1, 1);
            try {
                snapshot = RenderSystem.getDevice().createTextureView(texture);
            } catch (RuntimeException e) {
                texture.close();
                throw e;
            }
        }
        MeshRenderer.begin()
            .attachments(snapshot, null)
            .pipeline(MeteorRenderPipelines.BLUR_PASSTHROUGH)
            .fullscreen()
            .sampler("u_Texture", source, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST))
            .end();
        elapsed = 0;
        active = true;
        toggle(theme);
    }

    private static void toggle(MeteorGuiTheme theme) {
        theme.modernLightMode.set(!theme.modernLightMode.get());
        theme.applyModernPalette();
        GuiThemes.save();
    }

    private void releaseSnapshot() {
        active = false;
        if (snapshot != null) {
            var texture = snapshot.texture();
            snapshot.close();
            texture.close();
            snapshot = null;
        }
    }

    @Override
    public void close() {
        releaseSnapshot();
        requested = false;
        panel = null;
        requestedPanel = null;
    }
}
