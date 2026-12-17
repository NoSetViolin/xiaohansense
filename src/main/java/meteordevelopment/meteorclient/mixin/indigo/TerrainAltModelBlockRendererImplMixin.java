/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.mixin.indigo;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.vertex.QuadInstance;
import meteordevelopment.meteorclient.systems.modules.render.Xray;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.TerrainAltModelBlockRendererImpl;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SuppressWarnings("UnstableApiUsage")
@Mixin(TerrainAltModelBlockRendererImpl.class)
public abstract class TerrainAltModelBlockRendererImplMixin {
    @Shadow @Final private QuadInstance quadInstance;
    @Unique private int xrayAlpha;

    @Inject(method = "tesselateBlock(FFFLnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;J)V", at = @At("HEAD"), cancellable = true)
    private void onTesselateBlock(float x, float y, float z, BlockAndTintGetter level, BlockPos pos, BlockState state, BlockStateModel model, long seed, CallbackInfo ci) {
        xrayAlpha = Xray.getAlpha(state, pos);
        if (xrayAlpha == 0) ci.cancel();
    }

    // Indigo 10 overrides transform for terrain and stores the tint separately from the baked quad.
    @ModifyReturnValue(method = "transform", at = @At("RETURN"))
    private boolean applyTerrainAlpha(boolean visible, MutableQuadView quad) {
        if (visible && xrayAlpha > 0 && xrayAlpha < 255) {
            quad.chunkLayer(ChunkSectionLayer.TRANSLUCENT);
            quadInstance.setColor(ARGB.color(xrayAlpha, quadInstance.getColor()));
        }
        return visible;
    }
}
