/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */
package meteordevelopment.meteorclient.gui.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.themes.meteor.ModernWidgetStyle;

import java.util.ArrayList;
import java.util.List;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** A render-thread scope that fades a complete group, including overlapping opaque surfaces. */
public final class UiFade implements AutoCloseable {
    private static final UiFade NONE = new UiFade();
    private static final List<UiFade> layers = new ArrayList<>();
    private static int depth;
    private static boolean failed;
    private static UiShapeRenderer composite;

    private GuiRenderer renderer;
    private GpuTextureView background;
    private boolean captured, used;
    private int x, y, width, height;
    private double opacity, previousAlpha;

    private UiFade() {}

    static UiFade begin(GuiRenderer renderer, double x, double y, double width, double height, double opacity) {
        // Avoid copying during the imperceptible tail of an eased 8-bit transition.
        if (opacity >= 1 - 0.5 / 255 || !Double.isFinite(opacity)) return NONE;
        if (depth == layers.size()) layers.add(new UiFade());
        UiFade layer = layers.get(depth++);
        layer.renderer = renderer;
        layer.opacity = Math.max(0, opacity);
        layer.previousAlpha = renderer.getAlpha();
        layer.captured = false;
        if (opacity > 0 && layer.previousAlpha == 1 && !failed && ModernWidgetStyle.isModernScreen()) {
            renderer.flushLayer();
            try {
                layer.capture(x, y, width, height);
            } catch (RuntimeException e) {
                layer.release();
                failed = true;
                MeteorClient.LOG.warn("Could not capture menu background. Using per-element opacity until renderer reset.", e);
            }
        }
        if (!layer.captured) renderer.setAlpha(layer.previousAlpha * layer.opacity);
        return layer;
    }

    private void capture(double left, double top, double w, double h) {
        var source = mc.gameRenderer.mainRenderTarget().getColorTextureView();
        int sw = source.getWidth(0), sh = source.getHeight(0);
        x = Math.max(0, (int) Math.floor(left));
        y = Math.max(0, (int) Math.floor(top));
        width = Math.min(sw, (int) Math.ceil(left + w)) - x;
        height = Math.min(sh, (int) Math.ceil(top + h)) - y;
        if (width <= 0 || height <= 0) return;

        // Bucket the size to reuse the texture while a popover grows or shrinks by a few pixels.
        int tw = Math.min(sw, (width + 63) & ~63);
        int th = Math.min(sh, (height + 63) & ~63);
        if (background == null || background.getWidth(0) < tw || background.getHeight(0) < th
            || background.getWidth(0) > sw || background.getHeight(0) > sh
            || background.texture().getFormat() != source.texture().getFormat()) {
            release();
            var device = RenderSystem.getDevice();
            var texture = device.createTexture("Menu fade background", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                source.texture().getFormat(), tw, th, 1, 1);
            try {
                background = device.createTextureView(texture);
            } catch (RuntimeException e) {
                texture.close();
                throw e;
            }
        }
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(source.texture(), background.texture(),
            0, 0, 0, x, sh - y - height, width, height);
        captured = used = true;
    }

    @Override
    public void close() {
        if (this == NONE) return;
        depth--;
        if (captured) {
            // Drawing the original pixels back with (1 - opacity) gives mix(background, finished UI, opacity).
            renderer.flushLayer();
            if (composite == null) composite = new UiShapeRenderer();
            composite.renderFade(background, x, y, width, height, opacity);
        } else {
            renderer.setAlpha(previousAlpha);
        }
        renderer = null;
    }

    private void release() {
        if (background == null) return;
        var texture = background.texture();
        background.close();
        texture.close();
        background = null;
    }

    static void endFrame() {
        for (int i = 0; i < layers.size(); i++) {
            UiFade layer = layers.get(i);
            if (!layer.used) layer.release();
            layer.used = false;
        }
    }

    public static void clear() {
        for (UiFade layer : layers) layer.release();
        failed = false;
    }
}
