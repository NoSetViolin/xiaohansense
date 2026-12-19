/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.renderer;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.meteor.CustomFontChangedEvent;
import meteordevelopment.meteorclient.gui.WidgetScreen;
import meteordevelopment.meteorclient.renderer.text.BuiltinFontFace;
import meteordevelopment.meteorclient.renderer.text.CustomTextRenderer;
import meteordevelopment.meteorclient.renderer.text.FontFace;
import meteordevelopment.meteorclient.renderer.text.FontFamily;
import meteordevelopment.meteorclient.renderer.text.FontInfo;
import meteordevelopment.meteorclient.systems.config.Config;
import meteordevelopment.meteorclient.utils.PreInit;
import meteordevelopment.meteorclient.utils.render.FontUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class Fonts {
    public static final String[] BUILTIN_FONTS = {"JetBrains Mono", "Comfortaa", "Tw Cen MT", "Pixelation", "Google Sans Bold"};
    private static final String[] CJK_FALLBACK_FAMILIES = {
        "SimHei", "Microsoft YaHei", "Noto Sans CJK SC", "Noto Sans SC",
        "PingFang SC", "Hiragino Sans GB", "Malgun Gothic"
    };

    public static String DEFAULT_FONT_FAMILY;
    public static FontFace DEFAULT_FONT;

    public static final List<FontFamily> FONT_FAMILIES = new ArrayList<>();
    public static CustomTextRenderer RENDERER;
    private static CustomTextRenderer uiBoldRenderer;
    private static CustomTextRenderer statusRenderer;

    /** A separate proportional face for menus; does not overwrite HUD font preferences. */
    public static CustomTextRenderer uiRenderer() {
        return uiBoldRenderer();
    }

    public static CustomTextRenderer uiBoldRenderer() {
        if (uiBoldRenderer == null) {
            try {
                FontFace face = new BuiltinFontFace(new FontInfo("Google Sans", FontInfo.Type.Bold), "Google Sans Bold");
                uiBoldRenderer = new CustomTextRenderer(face, bundledCjkFallback(), false);
                MeteorClient.LOG.info("Menu font: Google Sans Bold with bundled Noto Sans SC SemiBold for Chinese.");
            } catch (Exception e) {
                MeteorClient.LOG.error("Failed to load bundled Google Sans Bold", e);
                uiBoldRenderer = createUiRenderer(FontInfo.Type.Bold);
            }
        }
        return uiBoldRenderer;
    }

    public static CustomTextRenderer statusRenderer() {
        if (statusRenderer == null) statusRenderer = createUiRenderer(FontInfo.Type.Bold);
        return statusRenderer;
    }

    private static CustomTextRenderer createUiRenderer(FontInfo.Type type) {
        FontFace face = DEFAULT_FONT;
        for (String name : new String[]{"Segoe UI", "Inter", "Noto Sans", "Arial", "Comfortaa"}) {
            FontFamily family = getFamily(name);
            if (family != null && family.get(type) != null) {
                face = family.get(type);
                break;
            }
        }
        try {
            CustomTextRenderer renderer = new CustomTextRenderer(face, findCjkFallback(), false);
            MeteorClient.LOG.info("Modern UI font: {} ({})", face.info.family(), type);
            return renderer;
        } catch (Exception e) {
            MeteorClient.LOG.error("Failed to load modern UI font", e);
            return RENDERER;
        }
    }

    private static FontFace bundledCjkFallback() {
        return new BuiltinFontFace(new FontInfo("Noto Sans SC", FontInfo.Type.Bold), "NotoSansSC-SemiBold");
    }

    private Fonts() {
    }

    @PreInit
    public static void refresh() {
        if (uiBoldRenderer != null && uiBoldRenderer != RENDERER) uiBoldRenderer.destroy();
        if (statusRenderer != null && statusRenderer != RENDERER) statusRenderer.destroy();
        uiBoldRenderer = null;
        statusRenderer = null;
        FONT_FAMILIES.clear();

        for (String builtinFont : BUILTIN_FONTS) {
            FontUtils.loadBuiltin(FONT_FAMILIES, builtinFont);
        }

        for (String fontPath : FontUtils.getSearchPaths()) {
            FontUtils.loadSystem(FONT_FAMILIES, new File(fontPath));
        }

        FONT_FAMILIES.sort(Comparator.comparing(FontFamily::getName));

        MeteorClient.LOG.info("Found {} font families.", FONT_FAMILIES.size());

        DEFAULT_FONT_FAMILY = FontUtils.getBuiltinFontInfo(BUILTIN_FONTS[1]).family();
        DEFAULT_FONT = getFamily(DEFAULT_FONT_FAMILY).get(FontInfo.Type.Regular);

        Config config = Config.get();
        load(config != null ? config.font.get() : DEFAULT_FONT);
    }

    public static void load(FontFace fontFace) {
        if (RENDERER != null) {
            if (RENDERER.fontFace.equals(fontFace)) return;
            else RENDERER.destroy();
        }

        try {
            FontFace fallback = findCjkFallback();
            RENDERER = new CustomTextRenderer(fontFace, fallback);
            if (fallback != null) MeteorClient.LOG.info("Using {} as CJK font fallback.", fallback.info.family());
            else MeteorClient.LOG.warn("No system CJK font was found; unsupported glyphs will use Minecraft's font renderer.");
            MeteorClient.EVENT_BUS.post(CustomFontChangedEvent.get());
        } catch (Exception e) {
            if (fontFace.equals(DEFAULT_FONT)) {
                throw new RuntimeException("Failed to load default font: " + fontFace, e);
            }

            MeteorClient.LOG.error("Failed to load font: {}", fontFace, e);
            load(Fonts.DEFAULT_FONT);
        }

        if (mc.gui.screen() instanceof WidgetScreen widgetScreen && Config.get().customFont.get()) {
            widgetScreen.invalidate();
        }
    }

    public static FontFamily getFamily(String name) {
        for (FontFamily fontFamily : Fonts.FONT_FAMILIES) {
            if (fontFamily.getName().equalsIgnoreCase(name)) {
                return fontFamily;
            }
        }

        return null;
    }

    private static FontFace findCjkFallback() {
        return findCjkFallback(FontInfo.Type.Regular);
    }

    private static FontFace findCjkFallback(FontInfo.Type type) {
        for (String familyName : CJK_FALLBACK_FAMILIES) {
            FontFamily family = getFamily(familyName);
            if (family == null) continue;

            FontFace face = family.get(type);
            if (face != null) return face;
        }

        return type == FontInfo.Type.Regular ? null : findCjkFallback(FontInfo.Type.Regular);
    }
}
