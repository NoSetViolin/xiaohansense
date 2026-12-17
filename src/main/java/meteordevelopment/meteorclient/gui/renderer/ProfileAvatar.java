/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.renderer;

import com.mojang.authlib.GameProfile;
import com.mojang.renderpearl.api.textures.FilterMode;
import meteordevelopment.meteorclient.gui.renderer.packer.TextureRegion;
import meteordevelopment.meteorclient.mixin.MinecraftAccessor;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** The game owns the texture. Keep only the asynchronous title-screen lookup, never a GPU view. */
public final class ProfileAvatar {
    private static final TextureRegion FACE = region(8, 64);
    private static final TextureRegion HAT = region(40, 64);
    private static final TextureRegion LEGACY_FACE = region(8, 32);
    private static final TextureRegion LEGACY_HAT = region(40, 32);

    private SkinManager manager;
    private GameProfile profile;
    private CompletableFuture<Optional<PlayerSkin>> lookup;

    private static TextureRegion region(int x, int height) {
        TextureRegion uv = new TextureRegion(8, 8);
        uv.x1 = x / 64.0;
        uv.x2 = (x + 8) / 64.0;
        uv.y1 = 8.0 / height;
        uv.y2 = 16.0 / height;
        return uv;
    }

    private PlayerSkin skin() {
        if (mc.player != null) return mc.player.getSkin();

        // Minecraft.getGameProfile() joins the profile future. Never wait for it on a menu frame.
        var fallback = DefaultPlayerSkin.get(mc.getUser().getProfileId());
        var future = ((MinecraftAccessor) mc).meteor$getProfileFuture();
        if (future.state() != Future.State.SUCCESS || future.resultNow() == null) return fallback;
        var current = future.resultNow().profile();
        if (!current.id().equals(mc.getUser().getProfileId())) return fallback;
        if (profile != current || manager != mc.getSkinManager()) {
            profile = current;
            manager = mc.getSkinManager();
            lookup = manager.get(profile);
        }
        return lookup.state() == Future.State.SUCCESS ? lookup.resultNow().orElse(fallback) : fallback;
    }

    public void render(GuiRenderer renderer, double x, double y, double size) {
        var texture = mc.getTextureManager().getTexture(skin().body().texturePath()).textureView();
        if (texture.getWidth(0) < 64 || texture.getHeight(0) < 32) {
            var fallback = DefaultPlayerSkin.get(mc.getUser().getProfileId());
            texture = mc.getTextureManager().getTexture(fallback.body().texturePath()).textureView();
        }
        boolean legacy = texture.getWidth(0) == texture.getHeight(0) * 2;
        renderer.roundedImage(x, y, size, size, size / 2, texture, legacy ? LEGACY_FACE : FACE, FilterMode.NEAREST, Color.WHITE);
        renderer.roundedImage(x, y, size, size, size / 2, texture, legacy ? LEGACY_HAT : HAT, FilterMode.NEAREST, Color.WHITE);
    }
}
