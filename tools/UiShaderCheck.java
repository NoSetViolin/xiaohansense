import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** Real GPU regression checks. Run with tools/check-ui-shaders.ps1 on Windows. */
public class UiShaderCheck {
    private static final int SIZE = 256;
    private static int vao, vbo, shape, glass, reveal, material, rgbBorder, checks;

    public static void main(String[] args) throws Exception {
        GLFWErrorCallback errors = GLFWErrorCallback.createPrint(System.err);
        errors.set();
        if (!glfwInit()) throw new AssertionError("GLFW initialization failed");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(SIZE, SIZE, "UI shader regression", 0, 0);
        if (window == 0) throw new AssertionError("Cannot create a hidden OpenGL 3.3 context");
        try {
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            System.out.println("GPU: " + glGetString(GL_RENDERER));
            shape = program("ui_shape.fsh");
            glass = program("ui_glass.fsh");
            reveal = program("ui_reveal.fsh");
            material = program("ui_material.fsh");
            rgbBorder = program("ui_rgb_border.fsh");
            vao = glGenVertexArrays();
            vbo = glGenBuffers();
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            int[] components = {2, 2, 2, 4, 2, 4, 4};
            int[] offsets = {0, 8, 16, 24, 40, 48, 52};
            for (int i = 0; i < components.length; i++) {
                glEnableVertexAttribArray(i);
                glVertexAttribPointer(i, components[i], i < 5 ? GL_FLOAT : GL_UNSIGNED_BYTE, i >= 5, 56, offsets[i]);
            }
            FloatBuffer matrices = BufferUtils.createFloatBuffer(32);
            matrices.put(new float[]{2f / SIZE, 0, 0, 0, 0, -2f / SIZE, 0, 0, 0, 0, 1, 0, -1, 1, 0, 1});
            matrices.put(new float[]{1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1}).flip();
            int ubo = glGenBuffers();
            glBindBuffer(GL_UNIFORM_BUFFER, ubo);
            glBufferData(GL_UNIFORM_BUFFER, matrices, GL_STATIC_DRAW);
            glBindBufferBase(GL_UNIFORM_BUFFER, 0, ubo);
            glUniformBlockBinding(shape, glGetUniformBlockIndex(shape, "MeshData"), 0);
            glUniformBlockBinding(glass, glGetUniformBlockIndex(glass, "MeshData"), 0);
            glUniformBlockBinding(reveal, glGetUniformBlockIndex(reveal, "MeshData"), 0);
            glUniformBlockBinding(material, glGetUniformBlockIndex(material, "MeshData"), 0);
            glUniformBlockBinding(rgbBorder, glGetUniformBlockIndex(rgbBorder, "MeshData"), 0);
            int target = texture(null);
            int fbo = glGenFramebuffers();
            glBindFramebuffer(GL_FRAMEBUFFER, fbo);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) throw new AssertionError("Incomplete target");
            glViewport(0, 0, SIZE, SIZE);

            checkIcons();

            clear();
            draw(shape, 32, 32, 128, 96, new float[]{24, 24, 24, 24}, 0, 1, 0xffffffff, 0xffffffff);
            check("solid center", pixel(96, 80)[3], 255, 255);
            check("rounded corner", pixel(32, 32)[3], 0, 0);
            check("outside", pixel(20, 80)[3], 0, 0);
            clear();
            draw(shape, 32.5f, 32, 128, 96, new float[]{0, 0, 0, 0}, 0, 1, 0xffffffff, 0xffffffff);
            check("fractional edge AA", pixel(32, 80)[3], 110, 145);
            clear();
            draw(shape, 32, 32, 128, 96, new float[]{24, 24, 0, 0}, 0, 1, 0xffffffff, 0xffffffff);
            check("top-only rounded", pixel(32, 32)[3], 0, 0);
            check("square bottom corner", pixel(32, 127)[3], 240, 255);
            clear();
            draw(shape, 32, 32, 128, 96, new float[]{24, 0, 0, 24}, 0, 1, 0xffffffff, 0xffffffff);
            check("left-only rounded", pixel(32, 127)[3], 0, 0);
            check("square right corner", pixel(159, 32)[3], 240, 255);
            clear();
            draw(shape, 32, 32, 128, 96, new float[]{24, 24, 24, 24}, 2, 1, 0xffffffff, 0xffffffff);
            check("outline hollow center", pixel(96, 80)[3], 0, 0);
            check("outline visible edge", pixel(96, 32)[3], 240, 255);
            check("outline inner edge", pixel(96, 38)[3], 0, 0);
            clear();
            draw(shape, 32, 32, 128, 96, new float[]{24, 24, 24, 24}, -1, 8, 0xffffffff, 0xffffffff);
            check("shadow falloff", pixel(168, 80)[3], 120, 180);
            check("shadow far tail", pixel(182, 80)[3], 1, 10);
            clear();
            draw(shape, 32, 32, 128, 96, new float[]{24, 24, 24, 24}, 0, 1, 0xff0000ff, 0x0000ffff);
            check("gradient red top", pixel(96, 40)[0], 225, 240);
            check("gradient blue bottom", pixel(96, 118)[2], 220, 240);

            checkFade();
            ByteBuffer backdrop = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
            for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++)
                backdrop.put((byte) (y >= SIZE / 2 ? 255 : 0)).put((byte) 0).put((byte) (y < SIZE / 2 ? 255 : 0)).put((byte) 255);
            backdrop.flip();
            texture(backdrop);
            glUseProgram(glass);
            glUniform1i(glGetUniformLocation(glass, "u_Texture"), 0);
            clear();
            draw(glass, 32, 32, 192, 192, new float[]{24, 24, 24, 24}, 0, 1, 0xffffff80, 0xffffff80);
            check("glass top orientation", pixel(96, 64)[0], 255, 255);
            check("glass bottom orientation", pixel(96, 200)[2], 255, 255);
            check("glass mask", pixel(32, 32)[3], 0, 0);
            check("glass alpha", pixel(96, 64)[3], 128, 128);

            int revealUbo = glGenBuffers();
            glBindBuffer(GL_UNIFORM_BUFFER, revealUbo);
            glBufferData(GL_UNIFORM_BUFFER, new float[]{160, 32, 64, 0}, GL_DYNAMIC_DRAW);
            glBindBufferBase(GL_UNIFORM_BUFFER, 1, revealUbo);
            glUniformBlockBinding(reveal, glGetUniformBlockIndex(reveal, "RevealData"), 1);
            glUseProgram(reveal);
            glUniform1i(glGetUniformLocation(reveal, "u_Texture"), 0);
            clear();
            draw(reveal, 32, 32, 192, 192, new float[]{24, 24, 24, 24}, 0, 1, 0xffffffff, 0xffffffff);
            check("reveal circle center exposes new theme", pixel(192, 64)[3], 0, 0);
            check("reveal outside preserves old theme", pixel(48, 180)[3], 255, 255);
            check("reveal old snapshot orientation", pixel(96, 64)[0], 255, 255);
            check("reveal rounded menu corner", pixel(32, 32)[3], 0, 0);
            check("reveal soft circle boundary", pixel(128, 64)[3], 10, 120);
            check("reveal does not spill outside menu", pixel(20, 80)[3], 0, 0);
            glBindBuffer(GL_UNIFORM_BUFFER, revealUbo);
            glBufferData(GL_UNIFORM_BUFFER, new float[]{160, 32, 300, 0}, GL_DYNAMIC_DRAW);
            clear();
            draw(reveal, 32, 32, 192, 192, new float[]{24, 24, 24, 24}, 0, 1, 0xffffffff, 0xffffffff);
            check("completed reveal removes old theme", pixel(48, 180)[3], 0, 0);

            ByteBuffer halfBackdrop = BufferUtils.createByteBuffer(SIZE * SIZE);
            for (int y = 0; y < SIZE / 2; y++) for (int x = 0; x < SIZE / 2; x++)
                halfBackdrop.put((byte) (y >= SIZE / 4 ? 255 : 0)).put((byte) 0).put((byte) (y < SIZE / 4 ? 255 : 0)).put((byte) 255);
            halfBackdrop.flip();
            texture(halfBackdrop, SIZE / 2);
            clear();
            draw(glass, 32, 32, 192, 192, new float[]{24, 24, 24, 24}, 0, 1, 0xffffffff, 0xffffffff);
            check("half-resolution glass top UV", pixel(96, 64)[0], 255, 255);
            check("half-resolution glass bottom UV", pixel(96, 200)[2], 255, 255);
            glUseProgram(material);
            glUniform1i(glGetUniformLocation(material, "u_Texture"), 0);
            clear();
            draw(material, 32, 32, 192, 192, new float[]{24, 24, 24, 24}, 2, 1, 0x404040c0, 0xffffffff);
            check("fused material scene and gray tint", pixel(96, 64)[0], 110, 112);
            check("fused material tint green", pixel(96, 64)[1], 47, 49);
            check("fused material rounded corner", pixel(32, 32)[3], 0, 0);
            check("fused material outline", pixel(96, 32)[0], 240, 255);
            check("fused material opacity", pixel(96, 64)[3], 255, 255);
            clear();
            draw(material, 32, 32, 192, 192, new float[]{24, 24, 24, 24}, 0, 0.25f, 0x404040c0, 0xffffffff);
            check("fused material animation alpha", pixel(96, 64)[3], 63, 64);

            clear();
            draw(material, 0, 12, 96, 26, new float[]{0, 6, 6, 0}, 0, 1, 0x20202026, 0xffffffff);
            draw(material, 0, 40, 128, 26, new float[]{0, 6, 6, 0}, 0, 1, 0x20202026, 0xffffffff);
            check("HUD square top-left touches screen edge", pixel(0, 12)[3], 240, 255);
            check("HUD square bottom-left touches screen edge", pixel(0, 37)[3], 240, 255);
            check("HUD rounded top-right", pixel(95, 12)[3], 0, 0);
            check("HUD rounded bottom-right", pixel(95, 37)[3], 0, 0);
            check("HUD first gap pixel", pixel(16, 38)[3], 0, 0);
            check("HUD second gap pixel", pixel(16, 39)[3], 0, 0);
            check("HUD next card begins after two pixels", pixel(16, 40)[3], 255, 255);
            int darkHud = pixel(16, 24)[0];
            check("HUD dark tint uses 15 percent opacity", pixel(16, 24)[1], 4, 6);
            clear();
            draw(material, 0, 12, 96, 26, new float[]{0, 6, 6, 0}, 0, 1, 0xf6f6f626, 0xffffffff);
            check("HUD light tint follows theme", pixel(16, 24)[0], 253, 255);
            check("HUD light tint uses 15 percent opacity", pixel(16, 24)[1], 36, 38);
            check("HUD dark tint follows theme", darkHud, 221, 223);

            int borderUbo = glGenBuffers();
            glBindBuffer(GL_UNIFORM_BUFFER, borderUbo);
            glBufferData(GL_UNIFORM_BUFFER, new float[]{0, 0, 0, 0}, GL_DYNAMIC_DRAW);
            glBindBufferBase(GL_UNIFORM_BUFFER, 1, borderUbo);
            glUniformBlockBinding(rgbBorder, glGetUniformBlockIndex(rgbBorder, "BorderData"), 1);
            clear();
            draw(rgbBorder, 32, 32, 128, 96, new float[]{0, 12, 12, 0}, 2, 1, 0xffffffff, 0xffffffff);
            check("RGB border center contains no emission", pixel(96, 80)[0], 0, 0);
            check("RGB alpha masks full card interior", pixel(96, 80)[3], 255, 255);
            check("RGB border square left edge", pixel(32, 32)[3], 240, 255);
            check("RGB border rounded right corner", pixel(159, 32)[3], 0, 0);
            check("RGB border crisp edge", pixel(158, 80)[3], 240, 255);
            int[] phaseZero = pixel(158, 80);
            check("RGB edge red at initial phase", phaseZero[0], 250, 255);
            check("RGB edge uses 26 percent saturation", phaseZero[0] - phaseZero[2], 65, 67);
            glBindBuffer(GL_UNIFORM_BUFFER, borderUbo);
            glBufferData(GL_UNIFORM_BUFFER, new float[]{0.5f, 0, 0, 0}, GL_DYNAMIC_DRAW);
            clear();
            draw(rgbBorder, 32, 32, 128, 96, new float[]{0, 12, 12, 0}, 2, 1, 0xffffffff, 0xffffffff);
            check("RGB animation advances pale red", pixel(158, 80)[0], 188, 190);
            check("RGB animation advances blue", pixel(158, 80)[2], 245, 255);
            checkBloom(target);

            clear();
            glEnable(GL_BLEND);
            glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            draw(shape, 32, 32, 128, 96, new float[]{24, 24, 24, 24}, 0, 1, 0x0000ffff, 0x0000ffff);
            draw(shape, 32, 32, 128, 96, new float[]{24, 24, 24, 24}, 0, 1, 0xff000080, 0xff000080);
            check("painter order red", pixel(96, 80)[0], 127, 129);
            check("painter order blue", pixel(96, 80)[2], 126, 128);
            glDisable(GL_BLEND);
            clear();
            glEnable(GL_SCISSOR_TEST);
            glScissor(64, 0, 64, SIZE);
            draw(shape, 32, 32, 128, 96, new float[]{24, 24, 24, 24}, 0, 1, 0xffffffff, 0xffffffff);
            glDisable(GL_SCISSOR_TEST);
            check("scissor inside", pixel(96, 80)[3], 255, 255);
            check("scissor outside", pixel(48, 80)[3], 0, 0);
            check("OpenGL error", glGetError(), GL_NO_ERROR, GL_NO_ERROR);
            System.out.println("PASS: " + checks + " GPU pixel checks; UI, RGB border and Bloom shader programs compiled and linked.");
        } finally {
            glfwDestroyWindow(window);
            glfwTerminate();
            errors.free();
        }
    }

    private static int program(String fragment) throws Exception {
        return program("ui_shape.vsh", fragment);
    }

    private static int program(String vertex, String fragment) throws Exception {
        Path shaders = Path.of("src/main/resources/assets/meteor-client/shaders");
        int vs = compile(GL_VERTEX_SHADER, Files.readString(shaders.resolve(vertex)));
        int fs = compile(GL_FRAGMENT_SHADER, Files.readString(shaders.resolve(fragment)));
        int program = glCreateProgram();
        glAttachShader(program, vs);
        glAttachShader(program, fs);
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == 0) throw new AssertionError(glGetProgramInfoLog(program));
        glDeleteShader(vs);
        glDeleteShader(fs);
        return program;
    }

    private static void checkIcons() throws Exception {
        int icons = program("ui_icon.fsh");
        glUniformBlockBinding(icons, glGetUniformBlockIndex(icons, "MeshData"), 0);
        // Compare native pixel coverage to an 8x8 supersampled reference at fractional positions.
        for (int id = 0; id <= 16; id++) {
            for (int size : new int[]{16, 20, 24}) {
                float angle = (id == 9 || id == 10) && size == 16 ? 0.47f : 0;
                int side = size + 4;
                ByteBuffer nativePixels = iconPixels(icons, id, size, angle, 1);
                ByteBuffer reference = iconPixels(icons, id, size, angle, 8);
                int ink = 0, partial = 0, error = 0;
                for (int i = 0; i < side * side; i++) {
                    int alpha = nativePixels.get(4 * i + 3) & 255;
                    int sum = 0;
                    for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
                        int index = (i / side * 8 + y) * side * 8 + i % side * 8 + x;
                        sum += reference.get(4 * index + 3) & 255;
                    }
                    ink += alpha;
                    if (alpha > 8 && alpha < 247) partial++;
                    error += Math.abs(alpha - (sum + 32) / 64);
                }
                String label = "icon " + id + " at " + size + "px";
                check(label + " ink coverage", ink / (size * size), 25, 150);
                check(label + " antialiased edge", partial, size, size * size);
                check(label + " total coverage error", error, 0, 3 * size * size);
            }
        }
        clear();
        draw(icons, 32, 32, 32, 32, new float[4], 7, 0, 0xffffffff, 0xffffffff);
        check("unselected favorite stays hollow", pixel(48, 48)[3], 0, 0);
        clear();
        draw(icons, 32, 32, 32, 32, new float[4], 11, 0, 0x548aff80, 0xffffffff);
        check("filled favorite tint", pixel(48, 48)[0], 84, 84);
        check("filled favorite alpha", pixel(48, 48)[3], 128, 128);
        glDeleteProgram(icons);
    }

    private static ByteBuffer iconPixels(int program, int id, int size, float angle, int scale) {
        clear();
        draw(program, 2.25f * scale, 2.5f * scale, size * scale, size * scale, new float[4],
            id, angle, 0xffffffff, 0xffffffff);
        int side = (size + 4) * scale;
        ByteBuffer pixels = BufferUtils.createByteBuffer(side * side * 4);
        glReadPixels(0, SIZE - side, side, side, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        return pixels;
    }

    private static void checkFade() throws Exception {
        int fade = program("ui_fade.fsh");
        glUniformBlockBinding(fade, glGetUniformBlockIndex(fade, "MeshData"), 0);
        glUseProgram(fade);
        glUniform1i(glGetUniformLocation(fade, "u_Texture"), 0);
        // A 96x64 copy at the lower left of a larger allocation. Its alpha must not affect the blend.
        ByteBuffer data = BufferUtils.createByteBuffer(128 * 128 * 4);
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            data.put((byte) (y >= 32 && y < 64 ? 255 : 0)).put((byte) 0).put((byte) (x < 96 ? 200 : 0)).put((byte) 0);
        }
        int copy = texture(data.flip(), 128);
        glEnable(GL_BLEND);
        glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
        for (int step = 0; step <= 4; step++) {
            glClearColor(0, 1, 0, 0.6f);
            glClear(GL_COLOR_BUFFER_BIT);
            draw(fade, 67, 45, 96, 64, new float[4], 0, step / 4f, 0xffffffff, 0xffffffff);
            int[] top = pixel(162, 45);
            check("fade top row", top[0], (4 - step) * 255 / 4, (4 - step) * 255 / 4 + 1);
            check("fade group opacity", top[1], step * 255 / 4, step * 255 / 4 + 1);
            check("fade last column", top[2], (4 - step) * 50 - 1, (4 - step) * 50 + 1);
            check("fade preserves target alpha", top[3], 153, 153);
            check("fade bottom row", pixel(67, 108)[0], 0, 0);
            check("fade does not sample the AA margin", pixel(163, 45)[1], 255, 255);
        }
        glDisable(GL_BLEND);
        glDeleteTextures(copy);
        glDeleteProgram(fade);
    }

    private static void checkBloom(int target) throws Exception {
        int down = program("blur.vsh", "blur_down.fsh");
        int up = program("blur.vsh", "blur_up.fsh");
        int composite = program("passthrough.vsh", "ui_bloom.fsh");
        int emission = texture(null);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, emission, 0);
        clear();
        glEnable(GL_BLEND);
        glBlendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        draw(rgbBorder, 32, 32, 128, 96, new float[]{0, 12, 12, 0}, 2, 1, 0xffffffff, 0xffffffff);
        draw(rgbBorder, 32, 130, 160, 26, new float[]{0, 6, 6, 0}, 2, 1, 0xffffffff, 0xffffffff);
        glDisable(GL_BLEND);
        int quarter = texture(null, SIZE / 4);
        int eighth = texture(null, SIZE / 8);
        int blurUbo = glGenBuffers();
        glBindBufferBase(GL_UNIFORM_BUFFER, 2, blurUbo);
        glUniformBlockBinding(down, glGetUniformBlockIndex(down, "BlurData"), 2);
        glUniformBlockBinding(up, glGetUniformBlockIndex(up, "BlurData"), 2);
        int fullscreenVao = glGenVertexArrays();
        int fullscreenVbo = glGenBuffers();
        glBindVertexArray(fullscreenVao);
        glBindBuffer(GL_ARRAY_BUFFER, fullscreenVbo);
        glBufferData(GL_ARRAY_BUFFER, new float[]{-1, -1, -1, 1, 1, 1, 1, -1}, GL_STATIC_DRAW);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 8, 0);
        blurPass(down, emission, quarter, SIZE / 4, blurUbo);
        blurPass(down, quarter, eighth, SIZE / 8, blurUbo);
        blurPass(up, eighth, quarter, SIZE / 4, blurUbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0);
        glViewport(0, 0, SIZE, SIZE);
        clear();
        glBindTexture(GL_TEXTURE_2D, quarter);
        glUseProgram(composite);
        glUniform1i(glGetUniformLocation(composite, "u_Texture"), 0);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, emission);
        glUniform1i(glGetUniformLocation(composite, "u_Mask"), 1);
        glActiveTexture(GL_TEXTURE0);
        glDrawArrays(GL_TRIANGLE_FAN, 0, 4);
        int[] halo = pixel(164, 80);
        check("Bloom spreads colored light outside border", halo[1] + halo[2], 1, 140);
        check("Bloom is excluded from inner edge", pixel(158, 80)[0], 0, 0);
        check("Bloom is excluded from card center", pixel(96, 80)[0], 0, 0);
        check("Bloom is excluded from neighboring card", pixel(96, 131)[0], 0, 0);
        check("Bloom survives in the two-pixel card gap", pixel(96, 128)[0], 1, 160);
        check("Bloom follows rounded corner outside card", pixel(158, 33)[0], 1, 160);
        int haloMax = Math.max(halo[0], Math.max(halo[1], halo[2]));
        int haloMin = Math.min(halo[0], Math.min(halo[1], halo[2]));
        check("Bloom halo retains low saturation", (haloMax - haloMin) * 100 / Math.max(1, haloMax), 0, 35);
        check("Bloom distant scene stays dark", pixel(230, 80)[1], 0, 0);
        glClearColor(0.2f, 0.2f, 0.2f, 0.6f);
        glClear(GL_COLOR_BUFFER_BIT);
        glEnable(GL_BLEND);
        glBlendFuncSeparate(GL_ONE, GL_ONE, GL_ZERO, GL_ONE);
        glDrawArrays(GL_TRIANGLE_FAN, 0, 4);
        int[] combined = pixel(164, 80);
        check("Bloom adds emission to existing scene", combined[1] + combined[2], 103, 242);
        check("Bloom preserves scene alpha", combined[3], 153, 153);
        check("Bloom leaves inner edge unchanged", pixel(158, 80)[1], 51, 51);
        check("Bloom leaves neighboring card unchanged", pixel(96, 131)[1], 51, 51);
        check("Bloom leaves distant scene unchanged", pixel(230, 80)[1], 51, 51);
        glDisable(GL_BLEND);
        glBindVertexArray(vao);
        glDeleteVertexArrays(fullscreenVao);
        glDeleteBuffers(fullscreenVbo);
        glDeleteBuffers(blurUbo);
        glDeleteTextures(emission);
        glDeleteTextures(quarter);
        glDeleteTextures(eighth);
    }

    private static void blurPass(int program, int source, int target, int size, int uniform) {
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0);
        glViewport(0, 0, size, size);
        glBindBuffer(GL_UNIFORM_BUFFER, uniform);
        glBufferData(GL_UNIFORM_BUFFER, new float[]{0.5f / size, 0.5f / size, 1.3f, 0}, GL_DYNAMIC_DRAW);
        glBindTexture(GL_TEXTURE_2D, source);
        glUseProgram(program);
        glUniform1i(glGetUniformLocation(program, "u_Texture"), 0);
        glDrawArrays(GL_TRIANGLE_FAN, 0, 4);
    }

    private static int compile(int type, String source) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == 0) throw new AssertionError(glGetShaderInfoLog(shader));
        return shader;
    }

    private static int texture(ByteBuffer data) {
        return texture(data, SIZE);
    }

    private static int texture(ByteBuffer data, int size) {
        int texture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, size, size, 0, GL_RGBA, GL_UNSIGNED_BYTE, data);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        return texture;
    }

    private static void clear() { glClearColor(0, 0, 0, 0); glClear(GL_COLOR_BUFFER_BIT); }

    private static void draw(int program, float x, float y, float width, float height, float[] radii,
                             float stroke, float softness, int top, int bottom) {
        float padding = stroke < 0 ? (float) Math.ceil(softness * 3) : 1.5f;
        float[][] points = {{-padding, -padding}, {-padding, height + padding}, {width + padding, height + padding}, {width + padding, -padding}};
        ByteBuffer vertices = BufferUtils.createByteBuffer(4 * 56).order(ByteOrder.nativeOrder());
        for (float[] local : points) {
            vertices.putFloat(x + local[0]).putFloat(y + local[1]).putFloat(local[0]).putFloat(local[1]);
            vertices.putFloat(width).putFloat(height);
            for (float radius : radii) vertices.putFloat(radius);
            vertices.putFloat(stroke).putFloat(softness);
            for (int color : new int[]{top, bottom}) for (int shift : new int[]{24, 16, 8, 0}) vertices.put((byte) (color >>> shift));
        }
        vertices.flip();
        glUseProgram(program);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, vertices, GL_STREAM_DRAW);
        glDrawArrays(GL_TRIANGLE_FAN, 0, 4);
    }

    private static int[] pixel(int x, int y) {
        ByteBuffer rgba = BufferUtils.createByteBuffer(4);
        glReadPixels(x, SIZE - 1 - y, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, rgba);
        return new int[]{rgba.get(0) & 255, rgba.get(1) & 255, rgba.get(2) & 255, rgba.get(3) & 255};
    }

    private static void check(String name, int value, int min, int max) {
        if (value < min || value > max) throw new AssertionError(name + ": " + value + " outside " + min + ".." + max);
        checks++;
    }
}
