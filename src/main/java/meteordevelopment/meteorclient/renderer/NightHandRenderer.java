package meteordevelopment.meteorclient.renderer;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.jspecify.annotations.NonNull;

import java.nio.ByteBuffer;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Native-resolution item mask -> thin flowing contour/sparse cracks, then NeoRaven sword wisps. */
public final class NightHandRenderer implements AutoCloseable {
    private static NightHandRenderer active;
    private static boolean specialModel;
    private final HandMotionCapture capture = new HandMotionCapture(true);
    private final GpuTextureView[] targets = new GpuTextureView[1];
    private GpuTextureView maskDepth;
    private FixedUniformStorage<Data> uniforms;
    private final Data data = new Data();
    private final NightWispMotion[] wisps = {new NightWispMotion(), new NightWispMotion()};
    private final ItemStack[] items = {ItemStack.EMPTY, ItemStack.EMPTY};
    private final boolean[] swords = new boolean[2];
    private MeshBuilder wispMesh;
    private boolean capturing;
    private int width, height;
    private float amount;
    private long lastHandFrame;
    private float wispAspect;
    private final NightTrailPath.Brush trailBrush = this::drawTrailLight;
    private final Color color = new Color();

    public static void itemSide(int side) {
        if (active != null) active.capture.itemSide(side);
    }
    public static void specialModel(boolean item) { specialModel = item; }
    public static boolean capturesSpecialModel() { return active != null && specialModel; }

    public void frame() {
        amount = NightAtmosphere.amount();
        if (amount <= 0 || mc.level == null || !mc.options.getCameraType().isFirstPerson()) {
            close();
        } else if (System.nanoTime() - lastHandFrame > 250_000_000L) {
            for (var wisp : wisps) wisp.clear();
        }
    }

    public boolean begin(Matrix4fc projection, PlayerRenderState player) {
        var settings = NightAtmosphere.settings();
        if (amount <= 0 || settings == null || !mc.options.getCameraType().isFirstPerson()
            || !settings.handGlow.get() && !settings.swordWisps.get()) return false;
        var hands = player.firstPersonHandsAndItems;
        int main = mc.player != null && mc.player.getMainArm() == HumanoidArm.LEFT ? 0 : 1;
        updateItem(main, hands.mainHandItem);
        updateItem(1 - main, hands.offHandItem);
        capture.begin(projection, player, false);
        capturing = true;
        active = this;
        lastHandFrame = System.nanoTime();
        return true;
    }

    private void updateItem(int side, ItemStack stack) {
        if (!ItemStack.isSameItemSameComponents(items[side], stack)) {
            wisps[side].clear();
            items[side] = stack.copy();
        }
        swords[side] = stack.is(ItemTags.SWORDS);
    }

    public void finish(boolean success) {
        if (!capturing) return;
        capture.end();
        capturing = false;
        active = null;
        specialModel = false;
        if (!success) { close(); return; }
        Profiler.get().push("meteor_night_hand");
        try {
            var output = mc.gameRenderer.mainRenderTarget().getColorTextureView();
            if (output == null) return;
            var settings = NightAtmosphere.settings();
            if (settings.handGlow.get() && settings.glowStrength.get() > 0) {
                ensure(output);
                var encoder = RenderSystem.getDevice().createCommandEncoder();
                encoder.clearColorTexture(targets[0].texture(), new Vector4f(0, 0, 0, 0));
                encoder.clearDepthTexture(maskDepth.texture(), 0);
                if (capture.renderMask(targets[0], maskDepth)) {
                    uniforms.clear();
                    data.width = width; data.height = height;
                    data.outWidth = output.getWidth(0); data.outHeight = output.getHeight(0);
                    data.primary = settings.auroraColor.get(); data.secondary = settings.auroraSecondary.get();
                    data.alpha = amount * settings.glowStrength.get().floatValue();
                    data.time = NightAtmosphere.time();
                    data.crackDensity = settings.crackDensity.get().floatValue();
                    for (int side = 0; side < 2; side++) {
                        float[] b = capture.itemBounds(side);
                        if (Float.isFinite(b[0])) data.bounds[side].set((b[0] + 1) * .5f, (b[1] + 1) * .5f,
                            Math.max(.01f, (b[2] - b[0]) * .5f), Math.max(.01f, (b[3] - b[1]) * .5f));
                        else data.bounds[side].set(0, 0, 1, 1);
                    }
                    post(NightPipelines.OUTLINE, targets[0], output);
                }
            } else releaseTargets();
            if (settings.swordWisps.get()) renderWisps(output);
            else for (var wisp : wisps) wisp.clear();
        } catch (RuntimeException error) {
            close();
            NightAtmosphere.fail(error);
        } finally {
            Profiler.get().pop();
        }
    }

    private void post(com.mojang.blaze3d.pipeline.RenderPipeline pipeline, GpuTextureView source, GpuTextureView destination) {
        MeshRenderer.begin().attachments(destination, null).pipeline(pipeline).fullscreen()
            .uniform("HandData", uniforms.write(data))
            .sampler("Sampler0", source, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)).end();
    }

    private void ensure(GpuTextureView output) {
        // A one-pixel line needs the original silhouette resolution, not an enlarged half-size mask.
        int w = output.getWidth(0), h = output.getHeight(0);
        if (targets[0] != null && width == w && height == h) return;
        releaseTargets();
        width = w; height = h;
        for (int i = 0; i < targets.length; i++) targets[i] = texture("NightMode hand " + i, GpuFormat.RGBA8_UNORM);
        maskDepth = texture("NightMode item depth", GpuFormat.D32_FLOAT);
        uniforms = new FixedUniformStorage<>("NightMode hand uniforms", 96, 1);
    }

    private GpuTextureView texture(String label, GpuFormat format) {
        var texture = RenderSystem.getDevice().createTexture(label, 15, format, width, height, 1, 1);
        try { return RenderSystem.getDevice().createTextureView(texture); }
        catch (RuntimeException e) { texture.close(); throw e; }
    }

    private void renderWisps(GpuTextureView output) {
        if (wispMesh == null) wispMesh = new MeshBuilder(NightPipelines.WISPS);
        wispMesh.begin();
        long now = System.nanoTime();
        var settings = NightAtmosphere.settings();
        float aspect = (float) output.getWidth(0) / output.getHeight(0);
        if (aspect != wispAspect) {
            for (var wisp : wisps) wisp.clear();
            wispAspect = aspect;
        }
        double life = settings.trailLifetime.get();
        for (int side = 0; side < 2; side++) {
            float[] b = capture.itemBounds(side);
            if (!swords[side] || !Float.isFinite(b[0]) || b[2] < -1 || b[0] > 1 || b[3] < -1 || b[1] > 1) {
                wisps[side].clear();
                continue;
            }
            // Actual post-animation geometry anchors the effect; bounds supply the displayed scale.
            double left = Math.max(-1, b[0]), right = Math.min(1, b[2]);
            double bottom = Math.max(-1, b[1]), top = Math.min(1, b[3]);
            double x = (left + right) * .5, y = (bottom + top) * .5;
            double radius = Math.clamp(Math.max((right - left) * aspect, top - bottom), .08, 1.8);
            NightWispMotion.Point[] desired = new NightWispMotion.Point[NightWispMotion.COUNT];
            for (int i = 0; i < NightWispMotion.COUNT; i++) {
                var drift = NightWispMotion.weapon(i, NightAtmosphere.time(), 1, radius, side * 51L + 7);
                desired[i] = new NightWispMotion.Point(x + drift.x / aspect, y + drift.z, 0);
            }
            wisps[side].update(now, side, desired, life);
            for (int i = 0; i < NightWispMotion.COUNT; i++) {
                var head = wisps[side].points[i];
                double size = Math.clamp(radius * .045, .012, .045);
                NightTrailPath.draw(wisps[side].trails[i], head, now, life, aspect, size, trailBrush);
                for (int layer = 0; layer < 3; layer++) {
                    double scale = layer == 0 ? 2.9 : layer == 1 ? 1.15 : .48;
                    float opacity = layer == 0 ? .58f : layer == 1 ? .95f : 1;
                    tint(layer, opacity);
                    quad(head.x, head.y, size * scale / aspect, size * scale);
                }
            }
        }
        wispMesh.end();
        if (wispMesh.getIndicesCount() > 0) MeshRenderer.begin().attachments(output, null)
            .pipeline(NightPipelines.WISPS).mesh(wispMesh).end();
    }

    private void drawTrailLight(double x, double y, double size, double weight) {
        // Normalize by travelled distance so a stationary sword cannot pile up a bright knot.
        tint(0, (float) (0.12 * weight));
        quad(x, y, 1.9 * size / wispAspect, 1.9 * size);
        tint(1, (float) (0.94 * weight));
        quad(x, y, 0.63 * size / wispAspect, 0.63 * size);
    }

    private void tint(int layer, float alpha) {
        var c = NightAtmosphere.settings().auroraColor.get();
        float white = layer == 0 ? 0 : layer == 1 ? .45f : 1;
        color.set((int) (c.r + (255 - c.r) * white), (int) (c.g + (255 - c.g) * white),
            (int) (c.b + (255 - c.b) * white), (int) (255 * Math.clamp(alpha * amount, 0, 1)));
    }

    private void quad(double x, double y, double rx, double ry) {
        wispMesh.ensureQuadCapacity();
        wispMesh.quad(v(x - rx, y - ry, -1, -1), v(x + rx, y - ry, 1, -1),
            v(x + rx, y + ry, 1, 1), v(x - rx, y + ry, -1, 1));
    }
    private int v(double x, double y, double u, double v) {
        return wispMesh.vec2(x, y).vec2(u, v).color(color).next();
    }

    private void releaseTargets() {
        for (int i = 0; i < targets.length; i++) { release(targets[i]); targets[i] = null; }
        release(maskDepth); maskDepth = null;
        if (uniforms != null) uniforms.close();
        uniforms = null;
    }
    private static void release(GpuTextureView view) {
        if (view != null) { var texture = view.texture(); view.close(); texture.close(); }
    }
    @Override public void close() {
        if (active == this) active = null;
        specialModel = false;
        capturing = false;
        capture.reset();
        releaseTargets();
        for (var wisp : wisps) wisp.clear();
        wispMesh = null;
    }

    private static final class Data implements DynamicGpuDataStorage.DynamicGpuData {
        float width, height, outWidth, outHeight, alpha, time, crackDensity;
        final Vector4f[] bounds = {new Vector4f(), new Vector4f()};
        Color primary, secondary;
        @Override public void write(@NonNull ByteBuffer buffer) {
            Std140Builder.intoBuffer(buffer).putVec4(width, height, outWidth, outHeight)
                .putVec4(bounds[0])
                .putVec4(primary.r / 255f, primary.g / 255f, primary.b / 255f, alpha)
                .putVec4(secondary.r / 255f, secondary.g / 255f, secondary.b / 255f, .22f)
                .putVec4(time, 1, 1, crackDensity)
                .putVec4(bounds[1]);
        }
    }
}
