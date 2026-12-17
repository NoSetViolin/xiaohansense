package meteordevelopment.meteorclient.renderer;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.IndexType;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.NoRender;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.jspecify.annotations.NonNull;

import java.nio.ByteBuffer;
import java.util.Random;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/**
 * Curtain geometry adapted from NeoRaven AuroraStyle, revision 5206cbb (GPL-3.0).
 * Retains the 56-column ribbons, seeded placement, moving lower rim and fading tops.
 * Drawn in the real sky pass, before terrain and transparency, without a screen-depth mask.
 */
public final class NightSkyRenderer implements AutoCloseable {
    private final Data data = new Data();
    private FixedUniformStorage<Data> uniforms;
    private MeshBuilder curtains;
    private GpuBufferSlice uniform, vertices, indices;
    private int count;
    private final Color vertexColor = new Color();
    private final Random random = new Random();
    private final Matrix4f skyRotation = new Matrix4f();
    private boolean prepared;

    public void prepare(SkyRenderState state) {
        prepared = false;
        float amount = NightAtmosphere.amount();
        var s = NightAtmosphere.settings();
        var camera = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        if (amount <= 0 || s == null || !s.sky.get() || !NightAtmosphere.overworld()
            || camera.entityRenderState.doesMobEffectBlockSky
            || camera.fogType != FogType.NONE && camera.fogType != FogType.ATMOSPHERIC) {
            if (amount <= 0) close();
            return;
        }
        try {
            if (uniforms == null) uniforms = new FixedUniformStorage<>("NightMode aurora sky", 192, 1);
            if (curtains == null) curtains = new MeshBuilder(NightPipelines.CURTAIN);
            skyRotation.set(camera.viewRotationMatrix).setTranslation(0, 0, 0);
            data.viewProjection.set(camera.projectionMatrix).mul(skyRotation);
            data.inverse.set(data.viewProjection).invert();
            data.base = s.skyColor.get();
            data.primary = s.auroraColor.get();
            data.secondary = s.auroraSecondary.get();
            data.amount = amount;
            data.time = NightAtmosphere.time();
            data.brightness = s.auroraBrightness.get().floatValue() * (0.15f + .85f * state.rainBrightness);
            data.fog = s.fog.get() && !Modules.get().get(NoRender.class).noFog()
                ? 1 - (float) Math.pow(1 - Math.min(.985, 1 - Math.pow(2, -3 * s.fogDensity.get())), amount) : 0;
            data.zeroToOne = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne() ? 1 : 0;
            uniforms.clear();
            uniform = uniforms.write(data);
            buildCurtains();
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            vertices = curtains.uploadVertexBuffer(encoder);
            indices = curtains.uploadIndexBuffer(encoder);
            count = curtains.getIndicesCount();
            prepared = true;
        } catch (RuntimeException error) {
            close();
            NightAtmosphere.fail(error);
        }
    }

    public void render(RenderPass pass) {
        if (!prepared) return;
        try {
            pass.setPipeline(RenderSystem.getCompiledPipeline(NightPipelines.SKY, pass.activeSubpass()));
            pass.setUniform("AuroraData", uniform);
            pass.setVertexBuffer(0, FullScreenRenderer.vbo.slice());
            pass.setIndexBuffer(FullScreenRenderer.ibo, IndexType.INT);
            pass.drawIndexed(6, 1, 0, 0, 0);
            pass.setPipeline(RenderSystem.getCompiledPipeline(NightPipelines.CURTAIN, pass.activeSubpass()));
            pass.setUniform("AuroraData", uniform);
            pass.setVertexBuffer(0, vertices);
            pass.setIndexBuffer(indices.buffer(), IndexType.INT);
            pass.drawIndexed(count, 1, (int) (indices.offset() / 4), 0, 0);
        } catch (RuntimeException error) {
            NightAtmosphere.fail(error);
        }
    }

    private void buildCurtains() {
        curtains.begin();
        double t = data.time;
        // Directions at a unit radius; projection is placed at far depth in the vertex shader.
        for (int k = 0; k < 3; k++) {
            random.setSeed(k * 7919L + 13);
            // Overlapping arcs with shared slow rotation avoid dark azimuth gaps.
            // Lower rims sit around 8–13 degrees above the horizon, visible while looking level.
            double center = -Math.PI / 2 + k * (Math.PI * 2 / 3) + (random.nextDouble() - .5) * .16
                + t * .004;
            double span = Math.toRadians(155 + random.nextDouble() * 15);
            double bottom = .10 + .025 * k + .03 * random.nextDouble();
            double height = .45 + .15 * random.nextDouble();
            double scroll = t * .012 + random.nextDouble();
            int previousLow = -1, previousHigh = -1;
            for (int j = 0; j <= 56; j++) {
                double u = j / 56.0, phi = center - span / 2 + span * u;
                double radius = 1 + .07 * fbm(phi * 1.7 + t * .03, k * 131 + 7)
                    + .03 * Math.sin(phi * 5 + t * .2);
                double b = bottom + fbm(phi * 3.4 - t * .035, k * 131 + 12) * height * .22;
                double top = b + height * (.8 + .2 * noise(phi * 3 + t * .05, k * 131 + 16));
                double alpha = smooth(u / .08) * smooth((1 - u) / .08)
                    * (.78 + .22 * Math.sin(phi * 9 - t * .6 + k));
                double x = Math.cos(phi) * radius, z = Math.sin(phi) * radius;
                double phase = u * 7 + scroll;
                vertexColor.set(255, 255, 255, (int) (255 * Math.clamp(alpha, 0, 1)));
                // Sky directions stay independent of camera position. Share each column between adjacent quads.
                curtains.ensureQuadCapacity();
                int low = curtains.vec3Local(x, b - .045, z).vec2(phase, 0).color(vertexColor).next();
                int high = curtains.vec3Local(x, top, z).vec2(phase, 1).color(vertexColor).next();
                if (j > 0) curtains.quad(previousLow, low, high, previousHigh);
                previousLow = low;
                previousHigh = high;
            }
        }
        curtains.end();
    }

    private static double smooth(double f) { f = Math.clamp(f, 0, 1); return f * f * (3 - 2 * f); }
    private static double hash(int i, int seed) {
        long n = (i * 374761393L + seed * 668265263L);
        n = (n ^ n >> 13) * 1274126177L;
        return (n & 0x7fffffff) / (double) 0x7fffffff;
    }
    private static double noise(double x, int seed) {
        int i = (int) Math.floor(x);
        return hash(i, seed) + (hash(i + 1, seed) - hash(i, seed)) * smooth(x - i);
    }
    private static double fbm(double x, int seed) {
        return .57 * noise(x, seed) + .28 * noise(x * 2.03, seed + 17) + .15 * noise(x * 4.11, seed + 37);
    }

    @Override public void close() {
        if (uniforms != null) uniforms.close();
        uniforms = null;
        curtains = null;
        uniform = vertices = indices = null;
        prepared = false;
    }

    private static final class Data implements DynamicGpuDataStorage.DynamicGpuData {
        final Matrix4f inverse = new Matrix4f(), viewProjection = new Matrix4f();
        Color base, primary, secondary;
        float amount, time, brightness, fog, zeroToOne;
        @Override public void write(@NonNull ByteBuffer buffer) {
            Std140Builder.intoBuffer(buffer).putMat4f(inverse).putMat4f(viewProjection)
                .putVec4(base.r / 255f, base.g / 255f, base.b / 255f, amount)
                .putVec4(primary.r / 255f, primary.g / 255f, primary.b / 255f, brightness)
                .putVec4(secondary.r / 255f, secondary.g / 255f, secondary.b / 255f, time)
                .putVec4(fog, zeroToOne, 0, 0);
        }
    }
}
