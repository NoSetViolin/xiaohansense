/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.renderer;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.*;
import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

public abstract class MeteorRenderPipelines {
    private static final List<RenderPipeline> PIPELINES = new ArrayList<>();

    // Snippets

    private static final BindGroupLayout MESH_BIND_GROUP = BindGroupLayout.builder()
        .withUniform("MeshData", UniformType.UNIFORM_BUFFER)
        .build();

    private static final RenderPipeline.Snippet MESH_UNIFORMS = RenderPipeline.builder()
        .withBindGroupLayout(MESH_BIND_GROUP)
        .buildSnippet();

    // World

    public static final RenderPipeline WORLD_COLORED = add(new ExtendedRenderPipelineBuilder(MESH_UNIFORMS)
        .withLocation(MeteorClient.identifier("pipeline/world_colored"))
        .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(MeteorClient.identifier("pos_color"))
        .withFragmentShader(MeteorClient.identifier("pos_color"))
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withCull(false)
        .build()
    );

    public static final RenderPipeline WORLD_COLORED_LINES = add(new ExtendedRenderPipelineBuilder(MESH_UNIFORMS)
        .withLineSmooth()
        .withLocation(MeteorClient.identifier("pipeline/world_colored_lines"))
        .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR).withPrimitiveTopology(PrimitiveTopology.DEBUG_LINES)
        .withVertexShader(MeteorClient.identifier("pos_color"))
        .withFragmentShader(MeteorClient.identifier("pos_color"))
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withCull(false)
        .build()
    );

    public static final RenderPipeline WORLD_COLORED_DEPTH = add(new ExtendedRenderPipelineBuilder(MESH_UNIFORMS)
        .withLocation(MeteorClient.identifier("pipeline/world_colored_depth"))
        .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(MeteorClient.identifier("pos_color"))
        .withFragmentShader(MeteorClient.identifier("pos_color"))
        .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withCull(false)
        .build()
    );

    public static final RenderPipeline WORLD_COLORED_LINES_DEPTH = add(new ExtendedRenderPipelineBuilder(MESH_UNIFORMS)
        .withLineSmooth()
        .withLocation(MeteorClient.identifier("pipeline/world_colored_lines_depth"))
        .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR).withPrimitiveTopology(PrimitiveTopology.DEBUG_LINES)
        .withVertexShader(MeteorClient.identifier("pos_color"))
        .withFragmentShader(MeteorClient.identifier("pos_color"))
        .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withCull(false)
        .build()
    );

    // UI

    public static final RenderPipeline UI_COLORED = add(new ExtendedRenderPipelineBuilder(MESH_UNIFORMS)
        .withLocation(MeteorClient.identifier("pipeline/ui_colored"))
        .withVertexBinding(0, MeteorVertexFormats.POS2_COLOR).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(MeteorClient.identifier("pos_color"))
        .withFragmentShader(MeteorClient.identifier("pos_color"))
        .withShaderDefine("UI")
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withCull(true)
        .build()
    );

    public static final RenderPipeline UI_COLORED_LINES = add(new ExtendedRenderPipelineBuilder(MESH_UNIFORMS)
        .withLocation(MeteorClient.identifier("pipeline/ui_colored_lines"))
        .withVertexBinding(0, MeteorVertexFormats.POS2_COLOR).withPrimitiveTopology(PrimitiveTopology.DEBUG_LINES)
        .withVertexShader(MeteorClient.identifier("pos_color"))
        .withFragmentShader(MeteorClient.identifier("pos_color"))
        .withShaderDefine("UI")
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withCull(true)
        .build()
    );

    public static final RenderPipeline UI_TEXTURED = add(new ExtendedRenderPipelineBuilder(MESH_UNIFORMS)
        .withLocation(MeteorClient.identifier("pipeline/ui_textured"))
        .withVertexBinding(0, MeteorVertexFormats.POS2_TEXTURE_COLOR).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(MeteorClient.identifier("pos_tex_color"))
        .withFragmentShader(MeteorClient.identifier("pos_tex_color"))
        .withBindGroupLayout(BindGroupLayout.builder()
            .withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER)
            .build())
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withCull(true)
        .build()
    );

    public static final RenderPipeline UI_SHAPE = uiShape("ui_shape");
    public static final RenderPipeline UI_ICON = uiShape("ui_icon");
    public static final RenderPipeline UI_GLASS = uiShape("ui_glass");
    public static final RenderPipeline UI_FADE = uiShape("ui_fade");
    public static final RenderPipeline UI_MATERIAL = uiShape("ui_material");
    public static final RenderPipeline UI_IMAGE = uiShape("ui_image");
    public static final RenderPipeline UI_REVEAL = uiShape("ui_reveal");
    public static final RenderPipeline UI_RGB_BORDER = uiShape("ui_rgb_border");

    private static RenderPipeline uiShape(String shader) {
        BlendFunction blending = switch (shader) {
            case "ui_rgb_border" -> new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA);
            case "ui_fade" -> new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ZERO, BlendFactor.ONE);
            default -> BlendFunction.TRANSLUCENT;
        };
        RenderPipeline.Builder builder = new ExtendedRenderPipelineBuilder(MESH_UNIFORMS)
            .withLocation(MeteorClient.identifier("pipeline/" + shader))
            .withVertexBinding(0, MeteorVertexFormats.UI_SHAPE).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withVertexShader(MeteorClient.identifier("ui_shape"))
            .withFragmentShader(MeteorClient.identifier(shader))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withColorTargetState(new ColorTargetState(blending))
            .withCull(false);
        if (shader.equals("ui_rgb_border")) {
            builder.withBindGroupLayout(BindGroupLayout.builder().withUniform("BorderData", UniformType.UNIFORM_BUFFER).build());
        } else if (!shader.equals("ui_shape") && !shader.equals("ui_icon")) {
            var uniforms = BindGroupLayout.builder().withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER);
            if (shader.equals("ui_image")) uniforms.withUniform("ImageData", UniformType.UNIFORM_BUFFER);
            if (shader.equals("ui_reveal")) uniforms.withUniform("RevealData", UniformType.UNIFORM_BUFFER);
            builder.withBindGroupLayout(uniforms.build());
        }
        return add(builder.build());
    }

    public static final RenderPipeline UI_TEXT = add(new ExtendedRenderPipelineBuilder(MESH_UNIFORMS)
        .withLocation(MeteorClient.identifier("pipeline/ui_text"))
        .withVertexBinding(0, MeteorVertexFormats.POS2_TEXTURE_COLOR).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(MeteorClient.identifier("text"))
        .withFragmentShader(MeteorClient.identifier("text"))
        .withBindGroupLayout(BindGroupLayout.builder()
            .withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER)
            .build())
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withCull(true)
        .build()
    );

    // Post Process

    public static final RenderPipeline MOTION_WORLD = motionPipeline("motion_world", false);
    public static final RenderPipeline MOTION_TILES = motionPipeline("motion_tiles", false);
    public static final RenderPipeline MOTION_HAND = motionPipeline("motion_hand", true);
    public static final RenderPipeline MOTION_VELOCITY = motionPipeline("motion_velocity", false);
    public static final RenderPipeline MOTION_ACCUMULATE = motionPipeline("motion_accumulate", false);
    public static final RenderPipeline MOTION_COMPOSITE = add(new ExtendedRenderPipelineBuilder()
        .withLocation(MeteorClient.identifier("pipeline/motion_composite"))
        .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(MeteorClient.identifier("passthrough")).withFragmentShader(MeteorClient.identifier("passthrough"))
        .withBindGroupLayout(BindGroupLayout.builder().withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER).build())
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
        .withCull(false).build());

    private static RenderPipeline motionPipeline(String shader, boolean blend) {
        boolean velocity = shader.equals("motion_velocity");
        var bindings = BindGroupLayout.builder()
            .withUniform("MotionData", UniformType.UNIFORM_BUFFER)
            .withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER);
        if (shader.equals("motion_world")) bindings.withUniform("u_Depth", UniformType.COMBINED_IMAGE_SAMPLER);
        if (shader.equals("motion_accumulate")) bindings.withUniform("u_History", UniformType.COMBINED_IMAGE_SAMPLER);
        if (shader.equals("motion_hand")) bindings
            .withUniform("u_Velocity", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_Tiles", UniformType.COMBINED_IMAGE_SAMPLER);
        return add(new ExtendedRenderPipelineBuilder()
            .withLocation(MeteorClient.identifier("pipeline/" + shader))
            .withVertexBinding(0, velocity ? MeteorVertexFormats.MOTION : MeteorVertexFormats.POS2)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withVertexShader(MeteorClient.identifier(velocity ? shader : "passthrough"))
            .withFragmentShader(MeteorClient.identifier(shader))
            .withBindGroupLayout(bindings.build())
            .withDepthStencilState(velocity ? DepthStencilState.DEFAULT : new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withColorTargetState(blend
                ? new ColorTargetState(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA))
                : ColorTargetState.DEFAULT)
            .withCull(false).build());
    }

    public static final RenderPipeline NIGHT_MODE_COPY = nightModePipeline(false);
    public static final RenderPipeline NIGHT_MODE = nightModePipeline(true);

    private static RenderPipeline nightModePipeline(boolean effect) {
        var bindings = BindGroupLayout.builder().withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER);
        if (effect) bindings
            .withUniform("u_Depth", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("NightData", UniformType.UNIFORM_BUFFER);
        return add(new ExtendedRenderPipelineBuilder()
            .withLocation(MeteorClient.identifier("pipeline/" + (effect ? "night_mode" : "night_mode_copy")))
            .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withVertexShader(MeteorClient.identifier("passthrough"))
            .withFragmentShader(MeteorClient.identifier(effect ? "night_mode" : "passthrough"))
            .withBindGroupLayout(bindings.build())
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withCull(false)
            .build());
    }

    public static final RenderPipeline POST_OUTLINE = add(new ExtendedRenderPipelineBuilder()
        .withLocation(MeteorClient.identifier("pipeline/post/outline"))
        .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(MeteorClient.identifier("post-process/base"))
        .withFragmentShader(MeteorClient.identifier("post-process/outline"))
        .withBindGroupLayout(BindGroupLayout.builder()
            .withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("PostData", UniformType.UNIFORM_BUFFER)
            .withUniform("OutlineData", UniformType.UNIFORM_BUFFER)
            .build())
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withCull(false)
        .build()
    );

    public static final RenderPipeline POST_IMAGE = add(new ExtendedRenderPipelineBuilder(MESH_UNIFORMS)
        .withLocation(MeteorClient.identifier("pipeline/post/image"))
        .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(MeteorClient.identifier("post-process/base"))
        .withFragmentShader(MeteorClient.identifier("post-process/image"))
        .withBindGroupLayout(BindGroupLayout.builder()
            .withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_TextureI", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("PostData", UniformType.UNIFORM_BUFFER)
            .withUniform("ImageData", UniformType.UNIFORM_BUFFER)
            .build())
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withCull(false)
        .build()
    );

    // Blur

    public static final RenderPipeline UI_BLOOM = add(new ExtendedRenderPipelineBuilder()
        .withLocation(MeteorClient.identifier("pipeline/ui_bloom"))
        .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(MeteorClient.identifier("passthrough"))
        .withFragmentShader(MeteorClient.identifier("ui_bloom"))
        .withBindGroupLayout(BindGroupLayout.builder()
            .withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_Mask", UniformType.COMBINED_IMAGE_SAMPLER)
            .build())
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)))
        .withCull(false)
        .build()
    );

    public static final RenderPipeline BLUR_DOWN = add(new ExtendedRenderPipelineBuilder(MESH_UNIFORMS)
        .withLocation(MeteorClient.identifier("pipeline/blur/down"))
        .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(MeteorClient.identifier("blur"))
        .withFragmentShader(MeteorClient.identifier("blur_down"))
        .withBindGroupLayout(BindGroupLayout.builder()
            .withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("BlurData", UniformType.UNIFORM_BUFFER)
            .build())
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withCull(false)
        .build()
    );

    public static final RenderPipeline BLUR_UP = add(new ExtendedRenderPipelineBuilder(MESH_UNIFORMS)
        .withLocation(MeteorClient.identifier("pipeline/blur/up"))
        .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(MeteorClient.identifier("blur"))
        .withFragmentShader(MeteorClient.identifier("blur_up"))
        .withBindGroupLayout(BindGroupLayout.builder()
            .withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("BlurData", UniformType.UNIFORM_BUFFER)
            .build())
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withCull(false)
        .build()
    );

    public static final RenderPipeline BLUR_PASSTHROUGH = add(new ExtendedRenderPipelineBuilder(MESH_UNIFORMS)
        .withLocation(MeteorClient.identifier("pipeline/blur/up"))
        .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(MeteorClient.identifier("passthrough"))
        .withFragmentShader(MeteorClient.identifier("passthrough"))
        .withBindGroupLayout(BindGroupLayout.builder().withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER).build())
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withCull(false)
        .build()
    );

    private static RenderPipeline add(RenderPipeline pipeline) {
        PIPELINES.add(pipeline);
        return pipeline;
    }

    public static void precompile(PipelineCache cache) {
        var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        for (RenderPipeline pipeline : PIPELINES) {
            RenderPassLayout layout = pipeline.wantsDepthTexture()
                ? RenderPassLayout.simple("Meteor", target.getColorTexture().getFormat(), target.getDepthTexture().getFormat())
                : RenderPassLayout.simple("Meteor", target.getColorTexture().getFormat());
            if (cache.get(pipeline, layout.subpass(0)) == null) {
                throw new IllegalStateException("Failed to compile Meteor pipeline " + pipeline.getLocation());
            }
        }
    }

    private MeteorRenderPipelines() {
    }
}
