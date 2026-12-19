/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import it.unimi.dsi.fastutil.Stack;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.renderer.operations.TextOperation;
import meteordevelopment.meteorclient.gui.renderer.packer.GuiTexture;
import meteordevelopment.meteorclient.gui.renderer.packer.TexturePacker;
import meteordevelopment.meteorclient.gui.renderer.packer.TextureRegion;
import meteordevelopment.meteorclient.gui.themes.meteor.ModernWidgetStyle;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.ModuleDetailIcon;
import meteordevelopment.meteorclient.renderer.text.TextRenderer;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.renderer.Renderer2D;
import meteordevelopment.meteorclient.renderer.Texture;
import meteordevelopment.meteorclient.utils.PostInit;
import meteordevelopment.meteorclient.utils.misc.Pool;
import meteordevelopment.meteorclient.utils.render.MeteorMcGuiRenderer;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.List;

import static meteordevelopment.meteorclient.MeteorClient.mc;
import static meteordevelopment.meteorclient.utils.Utils.getWindowHeight;
import static meteordevelopment.meteorclient.utils.Utils.getWindowWidth;

public class GuiRenderer {
    private static final Color WHITE = new Color(255, 255, 255);

    private static final TexturePacker TEXTURE_PACKER = new TexturePacker();
    private static Texture TEXTURE;

    public static GuiTexture CIRCLE;
    public static GuiTexture TRIANGLE;
    public static GuiTexture EDIT;
    public static GuiTexture RESET;
    public static GuiTexture FAVORITE_NO, FAVORITE_YES;
    public static GuiTexture COPY, PASTE;
    public static GuiTexture BRAND_LOGO, STATUS_LOGO;
    public static GuiTexture MENU_SCALE, STYLE, CHEVRON, SUN, CHECK;
    public static final GuiTexture[] STATUS_ICONS = new GuiTexture[6];

    public GuiTheme theme;

    private final Renderer2D r = new Renderer2D(false);
    private final Renderer2D rTex = new Renderer2D(true);
    private final UiShapeRenderer shapes = new UiShapeRenderer();
    private enum Batch { Color, Line, Texture, Shape, Icon, Glass, Material, Image, Text }
    private Batch batch;
    private GpuTextureView batchTexture;
    private GpuSampler batchSampler;
    private boolean building;
    private double alpha = 1;
    private double textSize = 1;
    private TextureRegion imageRegion;
    private final UiBackdrop backdrop = new UiBackdrop(4);

    private final Pool<Scissor> scissorPool = new Pool<>(Scissor::new);
    private final Stack<Scissor> scissorStack = new ObjectArrayList<>();

    private final Pool<TextOperation> textPool = new Pool<>(TextOperation::new);
    private final List<TextOperation> texts = new ObjectArrayList<>();

    private final List<Runnable> postTasks = new ObjectArrayList<>();

    public String tooltip, lastTooltip;
    public WWidget tooltipWidget;
    private double tooltipAnimProgress;

    private GuiGraphicsExtractor graphics;

    public static GuiTexture addTexture(Identifier id) {
        return TEXTURE_PACKER.add(id);
    }

    @PostInit
    public static void init() {
        CIRCLE = addTexture(MeteorClient.identifier("textures/icons/gui/circle.png"));
        TRIANGLE = addTexture(MeteorClient.identifier("textures/icons/gui/triangle.png"));
        EDIT = addTexture(MeteorClient.identifier("textures/icons/gui/edit.png"));
        RESET = addTexture(MeteorClient.identifier("textures/icons/gui/reset.png"));
        FAVORITE_NO = addTexture(MeteorClient.identifier("textures/icons/gui/favorite_no.png"));
        FAVORITE_YES = addTexture(MeteorClient.identifier("textures/icons/gui/favorite_yes.png"));

        COPY = addTexture(MeteorClient.identifier("textures/icons/gui/copy.png"));
        PASTE = addTexture(MeteorClient.identifier("textures/icons/gui/paste.png"));
        BRAND_LOGO = addTexture(MeteorClient.identifier("textures/icons/gui/xiaohsense.jpg"));
        MENU_SCALE = addTexture(MeteorClient.identifier("textures/icons/gui/menu_scale.png"));
        STYLE = addTexture(MeteorClient.identifier("textures/icons/gui/style.png"));
        CHEVRON = addTexture(MeteorClient.identifier("textures/icons/gui/chevron.png"));
        SUN = addTexture(MeteorClient.identifier("textures/icons/gui/sun.png"));
        CHECK = addTexture(MeteorClient.identifier("textures/icons/gui/check.png"));
        STATUS_LOGO = addTexture(MeteorClient.identifier("textures/icons/status/xh.png"));
        String[] statusIcons = {"user", "fps", "server", "version", "ping", "tps"};
        for (int i = 0; i < statusIcons.length; i++) {
            STATUS_ICONS[i] = addTexture(MeteorClient.identifier("textures/icons/status/" + statusIcons[i] + ".png"));
        }

        ModuleDetailIcon.init();
        TEXTURE = TEXTURE_PACKER.pack();
    }

    public void begin(GuiGraphicsExtractor graphics) {
        begin(graphics, true);
    }

    public GpuTextureView backdropTexture() {
        return backdrop.texture();
    }

    public void begin(GuiGraphicsExtractor graphics, boolean captureBackdrop) {
        this.graphics = graphics;
        if (captureBackdrop && ModernWidgetStyle.isModernScreen()
            && (!(theme instanceof MeteorGuiTheme meteor) || meteor.uiEffects.get() != MeteorGuiTheme.UiEffects.Off)) {
            backdrop.capture(1);
        }
        this.graphics.nextStratum();

        var matrices = graphics.pose();
        matrices.pushMatrix();
        matrices.scale(1.0f / mc.getWindow().getGuiScale());

        scissorStart(0, 0, getWindowWidth(), getWindowHeight());
    }

    public void end() {
        scissorEnd();

        for (Runnable task : postTasks) task.run();
        postTasks.clear();

        graphics.pose().popMatrix();
        graphics.nextStratum();
        if (graphics instanceof MeteorMcGuiRenderer.WidgetGraphics widgets) widgets.submit();
    }

    public void beginRender() {
        r.begin();
        rTex.begin();
        shapes.begin();
        batch = null;
        batchTexture = null;
        batchSampler = null;
        imageRegion = null;
        building = true;
    }

    private void selectBatch(Batch next) {
        selectBatch(next, null, null);
    }

    private void selectBatch(Batch next, GpuTextureView texture, GpuSampler sampler) {
        if (batch != null && (batch != next || batchTexture != texture || batchSampler != sampler)) {
            flush();
        }
        batch = next;
        batchTexture = texture;
        batchSampler = sampler;
    }

    public void endRender() {
        endRender(null);
    }

    private void flush() {
        if (!building || batch == null) return;
        endRender(scissorStack.isEmpty() ? null : scissorStack.top());
        beginRender();
    }

    void flushLayer() {
        if (!building) return;
        flush();
        if (graphics instanceof MeteorMcGuiRenderer.WidgetGraphics widgets) widgets.submit();
    }

    /** Bounds include any shadows and children drawn before closing the scope. */
    public UiFade fade(double x, double y, double width, double height, double opacity) {
        return UiFade.begin(this, x, y, width, height, opacity);
    }

    public void endRender(Scissor scissor) {
        if (scissor != null) scissor.push();

        r.end();
        rTex.end();
        shapes.end();
        building = false;

        if (batch == Batch.Color || batch == Batch.Line) r.render();
        boolean externalTexture = batch == Batch.Texture && batchTexture != null;
        if (batch == Batch.Texture) rTex.render("u_Texture", externalTexture ? batchTexture : TEXTURE.getTextureView(),
            externalTexture ? batchSampler : TEXTURE.getSampler());
        if (batch == Batch.Icon) shapes.renderIcons();
        if (batch == Batch.Shape || batch == Batch.Glass || batch == Batch.Material || batch == Batch.Image) {
            shapes.render(batchTexture, imageRegion, batch == Batch.Material, batchSampler);
        }

        if (!texts.isEmpty()) {
            theme.textRenderer().begin(graphics, theme.scale(theme.textScale() * textSize));
            for (TextOperation text : texts) text.run(textPool);
            theme.textRenderer().end();
            texts.clear();
        }

        if (scissor != null) scissor.pop();
    }

    public void scissorStart(double x, double y, double width, double height) {
        if (!scissorStack.isEmpty()) {
            Scissor parent = scissorStack.top();
            double right = Math.min(x + Math.max(0, width), parent.x + parent.width);
            double bottom = Math.min(y + Math.max(0, height), parent.y + parent.height);
            x = Math.max(x, parent.x);
            y = Math.max(y, parent.y);
            width = Math.max(0, right - x);
            height = Math.max(0, bottom - y);

            endRender(parent);
        }

        Scissor current = scissorPool.get().set(x, y, width, height);
        scissorStack.push(current);
        graphics.enableScissor(current.x, current.y, current.x + current.width, current.y + current.height);

        beginRender();
    }

    public void scissorEnd() {
        Scissor scissor = scissorStack.pop();

        endRender(scissor);

        scissor.push();
        for (Runnable task : scissor.postTasks) task.run();
        scissor.pop();

        graphics.disableScissor();
        if (!scissorStack.isEmpty()) beginRender();

        scissorPool.free(scissor);
    }

    public boolean renderTooltip(GuiGraphicsExtractor graphics, double mouseX, double mouseY, double delta) {
        if (theme instanceof MeteorGuiTheme modern && !modern.uiAnimations.get()) {
            tooltipAnimProgress = tooltip == null ? 0 : 1;
        } else {
            tooltipAnimProgress = Math.clamp(tooltipAnimProgress + (tooltip != null ? 1 : -1) * delta * 14, 0, 1);
        }

        boolean toReturn = false;

        if (tooltipAnimProgress > 0) {
            if (tooltip != null && !tooltip.equals(lastTooltip)) {
                tooltipWidget = theme.tooltip(tooltip);
                tooltipWidget.init();
                tooltipWidget.calculateSize();
            }

            double deltaX = -tooltipWidget.x + mouseX + 12;
            double deltaY = -tooltipWidget.y + mouseY + 12;

            if (mouseX + 12 + tooltipWidget.width > getWindowWidth())
                deltaX = -tooltipWidget.x + getWindowWidth() - tooltipWidget.width;
            if (mouseY + 12 + tooltipWidget.height > getWindowHeight())
                deltaY = -tooltipWidget.y + getWindowHeight() - tooltipWidget.height;

            tooltipWidget.move(deltaX, deltaY);

            try (var ignored = fade(tooltipWidget.x, tooltipWidget.y, tooltipWidget.width, tooltipWidget.height, tooltipAnimProgress)) {
                begin(graphics, false);
                tooltipWidget.render(this, mouseX, mouseY, delta);
                end();
            }

            lastTooltip = tooltip;
            toReturn = true;
        }

        tooltip = null;
        return toReturn;
    }

    public double getAlpha() {
        return alpha;
    }

    public void setAlpha(double a) {
        a = Double.isFinite(a) ? Math.clamp(a, 0, 1) : 1;
        // Pending text must use the alpha of the batch that queued it.
        if (a != alpha) flush();
        alpha = a;
        r.setAlpha(a);
        rTex.setAlpha(a);
        shapes.setAlpha(a);

        theme.textRenderer().setAlpha(a);
    }

    public void tooltip(String text) {
        tooltip = text;
    }

    public void quad(double x, double y, double width, double height, Color cTopLeft, Color cTopRight, Color cBottomRight, Color cBottomLeft) {
        if (width <= 0 || height <= 0) return;
        selectBatch(Batch.Color);
        r.quad(x, y, width, height, cTopLeft, cTopRight, cBottomRight, cBottomLeft);
    }

    public void quad(double x, double y, double width, double height, Color colorLeft, Color colorRight) {
        quad(x, y, width, height, colorLeft, colorRight, colorRight, colorLeft);
    }

    public void quad(double x, double y, double width, double height, Color color) {
        quad(x, y, width, height, color, color);
    }

    public void quad(WWidget widget, Color color) {
        quad(widget.x, widget.y, widget.width, widget.height, color);
    }

    public void line(double x1, double y1, double x2, double y2, Color color) {
        selectBatch(Batch.Line);
        r.line(x1, y1, x2, y2, color);
    }

    /** Stable identifiers for the distance functions in ui_icon.fsh. */
    public enum Icon {
        SWORDS(0), PERSON(1), SEND(2), EYE(3), GLOBE(4), SLIDERS(5), GRID(6), STAR(7),
        SEARCH(8), SUN(9), MOON(10), STAR_FILLED(11), BACK(12), PENCIL(13), TRASH(14), PLUS(15), CHECK(16);

        private final int id;

        Icon(int id) { this.id = id; }
    }

    public void icon(double x, double y, double size, Icon icon, Color color) {
        icon(x, y, size, 0, icon, color);
    }

    public void icon(double x, double y, double size, double rotation, Icon icon, Color color) {
        if (size <= 0 || !Double.isFinite(x + y + size + rotation) || color.a == 0) return;
        selectBatch(Batch.Icon);
        shapes.icon(x, y, size, icon.id, Math.toRadians(rotation), color);
    }

    public void fill(WWidget widget, Color color) {
        if (alpha <= 0) return;
        int argb = Color.fromRGBA(color.r, color.g, color.b, (int) (color.a * alpha));
        graphics.fill((int) widget.x, (int) widget.y, (int) (widget.x + widget.width), (int) (widget.y + widget.height), argb);
    }

    public void quad(double x, double y, double width, double height, GuiTexture texture, Color color) {
        selectBatch(Batch.Texture);
        rTex.texQuad(x, y, width, height, texture.get(width, height), color);
    }

    /** Analytic, anti-aliased rounded rectangle; independent of the icon atlas. */
    public void roundedQuad(double x, double y, double width, double height, double radius, Color color) {
        roundedGradient(x, y, width, height, radius, color, color);
    }

    /** Draws a rectangle with only its top two corners rounded. */
    public void roundedTopQuad(double x, double y, double width, double height, double radius, Color color) {
        selectBatch(Batch.Shape);
        shapes.rectangle(x, y, width, height, radius, radius, 0, 0, 0, 1, color, color);
    }

    /** Draws a rectangle with only its left two corners rounded. */
    public void roundedLeftQuad(double x, double y, double width, double height, double radius, Color color) {
        selectBatch(Batch.Shape);
        shapes.rectangle(x, y, width, height, radius, 0, 0, radius, 0, 1, color, color);
    }

    public void roundedGradient(double x, double y, double width, double height, double radius, Color top, Color bottom) {
        selectBatch(Batch.Shape);
        shapes.rectangle(x, y, width, height, radius, radius, radius, radius, 0, 1, top, bottom);
    }

    public void roundedOutline(double x, double y, double width, double height, double radius, double thickness, Color color) {
        if (thickness <= 0) return;
        selectBatch(Batch.Shape);
        shapes.rectangle(x, y, width, height, radius, radius, radius, radius, thickness, 1, color, color);
    }

    public void roundedShadow(double x, double y, double width, double height, double radius, double softness, Color color) {
        selectBatch(Batch.Shape);
        shapes.rectangle(x, y, width, height, radius, radius, radius, radius, -1, softness, color, color);
    }

    public void windowShadow(double x, double y, double width, double height, double radius, double softness, Color color) {
        selectBatch(Batch.Shape);
        shapes.windowShadow(x, y, width, height, radius, softness, color);
    }

    /** Samples a full-window backdrop through a rounded mask in one draw. */
    public void roundedBackdrop(double x, double y, double width, double height, double radius, GpuTextureView texture, Color tint) {
        if (texture == null) return;
        selectBatch(Batch.Glass, texture, null);
        shapes.rectangle(x, y, width, height, radius, radius, radius, radius, 0, 1, tint, tint);
    }

    public void glassMaterial(double x, double y, double width, double height, double radius, GpuTextureView texture,
                              Color tint, Color border, double thickness, double opacity) {
        if (texture == null) return;
        selectBatch(Batch.Material, texture, null);
        shapes.material(x, y, width, height, radius, thickness, tint, border, alpha * opacity);
    }

    public void leftGlassMaterial(double x, double y, double width, double height, double radius, GpuTextureView texture, Color tint) {
        if (texture == null) return;
        selectBatch(Batch.Material, texture, null);
        shapes.material(x, y, width, height, radius, 0, 0, radius, 0, tint, Color.WHITE, alpha);
    }

    public void rightGlassMaterial(double x, double y, double width, double height, double radius, GpuTextureView texture, Color tint) {
        if (texture == null) return;
        selectBatch(Batch.Material, texture, null);
        shapes.material(x, y, width, height, 0, radius, radius, 0, 0, tint, Color.WHITE, alpha);
    }

    public void roundedLeftBackdrop(double x, double y, double width, double height, double radius, GpuTextureView texture, Color tint) {
        if (texture == null) return;
        selectBatch(Batch.Glass, texture, null);
        shapes.rectangle(x, y, width, height, radius, 0, 0, radius, 0, 1, tint, tint);
    }

    public void roundedImage(double x, double y, double width, double height, double radius, GuiTexture texture, Color tint) {
        roundedImage(x, y, width, height, radius, TEXTURE.getTextureView(), texture.get(width, height), FilterMode.LINEAR, tint);
    }

    public void roundedImage(double x, double y, double width, double height, double radius, GpuTextureView texture,
                             TextureRegion region, FilterMode filter, Color tint) {
        if (batch == Batch.Image) flush();
        selectBatch(Batch.Image, texture, RenderSystem.getSamplerCache().getClampToEdge(filter));
        imageRegion = region;
        shapes.rectangle(x, y, width, height, radius, radius, radius, radius, 0, 1, tint, tint);
    }

    public void rotatedQuad(double x, double y, double width, double height, double rotation, GuiTexture texture, Color color) {
        selectBatch(Batch.Texture);
        rTex.texQuad(x, y, width, height, rotation, texture.get(width, height), color);
    }

    public void triangle(double x1, double y1, double x2, double y2, double x3, double y3, Color color) {
        selectBatch(Batch.Color);
        r.triangle(x1, y1, x2, y2, x3, y3, color);
    }

    public void text(String text, double x, double y, Color color, boolean title) {
        textScaled(text, x, y, color, title ? 1.25 : 1);
    }

    public void brandText(String text, TextRenderer font, double x, double y, Color color, double size, double widthScale) {
        Scissor scissor = scissorStack.top();
        endRender(scissor);
        scissor.push();
        var matrices = RenderSystem.getModelViewStack();
        matrices.pushMatrix();
        try {
            matrices.translate((float) x, (float) y, 0).scale((float) widthScale, 1, 1);
            font.setAlpha(alpha);
            font.begin(graphics, theme.scale(theme.textScale() * size));
            try {
                font.render(text, 0, 0, color, false);
            } finally {
                font.end();
            }
        } finally {
            matrices.popMatrix();
            scissor.pop();
            beginRender();
        }
    }

    public void textScaled(String text, double x, double y, Color color, double size) {
        if (size <= 0 || !Double.isFinite(size)) return;
        if (batch == Batch.Text && textSize != size) flush();
        selectBatch(Batch.Text);
        textSize = size;
        texts.add(getOp(textPool, x, y, color).set(text, theme.textRenderer(), false));
    }

    public void texture(double x, double y, double width, double height, double rotation, Texture texture) {
        selectBatch(Batch.Texture, texture.getTextureView(), texture.getSampler());
        rTex.texQuad(x, y, width, height, rotation, 0, 0, 1, 1, WHITE);
    }

    public void texture(double x, double y, double width, double height, double rotation, GpuTextureView texture) {
        selectBatch(Batch.Texture, texture, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
        // Framebuffer textures use the opposite vertical origin from GUI assets.
        rTex.texQuad(x, y, width, height, rotation, 0, 1, 1, 0, WHITE);
    }

    public void post(Runnable task) {
        scissorStack.top().postTasks.add(task);
    }

    public void item(ItemStack itemStack, int x, int y, float scale, boolean overlay) {
        if (alpha <= 0) return;
        RenderUtils.drawItem(graphics, itemStack, x, y, scale, overlay, null, false);
    }

    public void absolutePost(Runnable task) {
        postTasks.add(task);
    }

    private <T extends GuiRenderOperation<T>> T getOp(Pool<T> pool, double x, double y, Color color) {
        T op = pool.get();
        op.set(x, y, color);
        return op;
    }
}
