/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.themes.meteor;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.renderer.packer.GuiTexture;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;

import java.util.Locale;

/** Small shared glyphs, packed once with the rest of the menu. */
public enum ModuleDetailIcon {
    CLOCK, CONTRAST, DROP, GAUGE, KEYBOARD, LEVELS, SPAN, SPARK, SWITCH, TUNE;

    private GuiTexture texture;

    public static void init() {
        for (ModuleDetailIcon icon : values()) {
            String file = icon.name().toLowerCase(Locale.ROOT);
            icon.texture = GuiRenderer.addTexture(MeteorClient.identifier("textures/icons/gui/detail/" + file + ".png"));
        }
    }

    public static GuiTexture group(SettingGroup group) {
        if (group == null) return KEYBOARD.texture;
        boolean hasSwitch = false, numeric = true;
        for (Setting<?> s : group) {
            if (!s.lastWasVisible) continue;
            if (s instanceof ColorSetting) return SPARK.texture;
            if (s instanceof BoolSetting) hasSwitch = true;
            if (!(s instanceof IntSetting || s instanceof DoubleSetting)) numeric = false;
        }
        if (numeric) return LEVELS.texture;
        return hasSwitch && !group.name.equalsIgnoreCase("General") ? SWITCH.texture : TUNE.texture;
    }

    public static GuiTexture number(Setting<?> setting) {
        String name = setting.name.toLowerCase(Locale.ROOT);
        if (name.contains("brightness") || name.contains("glow")) return GuiRenderer.SUN;
        if (name.contains("speed") || name.contains("rate")) return GAUGE.texture;
        if (name.contains("time") || name.contains("delay") || name.contains("duration")) return CLOCK.texture;
        if (name.contains("tint") || name.contains("density")) return DROP.texture;
        if (name.contains("exposure") || name.contains("opacity") || name.contains("alpha")) return CONTRAST.texture;
        if (name.contains("distance") || name.contains("range") || name.contains("width")) return SPAN.texture;
        return TUNE.texture;
    }
}
