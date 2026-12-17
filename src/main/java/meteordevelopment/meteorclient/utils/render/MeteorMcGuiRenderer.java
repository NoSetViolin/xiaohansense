/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.utils.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiRenderState;

import java.util.List;

public class MeteorMcGuiRenderer extends GuiRenderer {
    public MeteorMcGuiRenderer(GuiRenderState renderState, FeatureRenderDispatcher featureRenderDispatcher, List<PictureInPictureRenderer<?>> pictureInPictureRenderers) {
        super(renderState, featureRenderDispatcher, pictureInPictureRenderers);
    }

    /** Allows the widget renderer to submit deferred items and fallback glyphs at a layer boundary. */
    public final class WidgetGraphics extends GuiGraphicsExtractor {
        public WidgetGraphics(Minecraft mc, GuiRenderState state, int mouseX, int mouseY) {
            super(mc, state, mouseX, mouseY);
        }

        public void submit() {
            MeteorMcGuiRenderer.this.render();
        }
    }
}
