/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.systems.profiles;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.FileSetting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.misc.ISerializable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** A snapshot of module and menu parameters available through the current user interface. */
public final class Profile implements ISerializable<Profile> {
    private String id = UUID.randomUUID().toString();
    private String name = "Profile";
    private boolean validMetadata = true;

    public Profile(String name) {
        this.name = name;
    }

    public Profile() {
    }

    public Profile(Tag tag) {
        if (tag instanceof CompoundTag compoundTag) fromTag(compoundTag);
        else validMetadata = false;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    void setName(String name) {
        this.name = name;
    }

    boolean hasValidMetadata() {
        return validMetadata;
    }

    public Path getFile() {
        return Profiles.get().getProfilePath(id).toPath();
    }

    Snapshot captureSnapshot() {
        Map<String, CompoundTag> values = new LinkedHashMap<>();
        for (Module module : Profiles.get().getAccessibleModules()) {
            Path folder = moduleFolder(Path.of(""), module);
            put(values, folder.resolve("module/enabled.nbt"), booleanTag("enabled", module.isActive()));
            put(values, folder.resolve("module/favorite.nbt"), booleanTag("favorite", module.favorite));
            put(values, folder.resolve("module/toggle-on-release.nbt"), booleanTag("toggle-on-release", module.toggleOnBindRelease));
            put(values, folder.resolve("module/toggle-notifications.nbt"), booleanTag("toggle-notifications", module.chatFeedback));
            put(values, folder.resolve("module/keybind.nbt"), module.keybind.toTag());

            for (int groupIndex = 0; groupIndex < module.settings.groups.size(); groupIndex++) {
                SettingGroup group = module.settings.groups.get(groupIndex);
                int groupOccurrence = occurrence(module.settings.groups, groupIndex, group.name);
                int settingIndex = 0;
                for (Setting<?> setting : group) {
                    int currentIndex = settingIndex++;
                    GuiTheme activeTheme = GuiThemes.get();
                    if (activeTheme == null || !activeTheme.hasSettingEditor(setting)) continue;
                    int settingOccurrence = occurrence(group, currentIndex, setting.name);
                    put(values, settingFile(Path.of(""), module, group, groupOccurrence, setting, settingOccurrence), setting.toTag());
                }
            }
        }

        if (GuiThemes.get() instanceof MeteorGuiTheme theme) {
            put(values, Path.of("menu/scale.nbt"), theme.uiSize.toTag());
            put(values, Path.of("menu/style.nbt"), theme.modernLightMode.toTag());
            put(values, Path.of("menu/accent.nbt"), theme.menuAccent.toTag());
        }
        return new Snapshot(values);
    }

    void writeSnapshot(Snapshot snapshot) throws IOException {
        Path parent = Profiles.FOLDER.toPath().toAbsolutePath().normalize();
        Path folder = getFile().toAbsolutePath().normalize();
        if (!folder.startsWith(parent) || folder.equals(parent)) throw new IOException("Invalid profile directory.");

        Path staging = parent.resolve(id + ".staging-" + UUID.randomUUID());
        Path backup = parent.resolve(id + ".backup-" + UUID.randomUUID());
        boolean oldMoved = false;
        try {
            Files.createDirectories(parent);
            Files.createDirectories(staging);
            for (var entry : snapshot.values().entrySet()) {
                Path relative = Path.of(entry.getKey()).normalize();
                if (relative.isAbsolute() || relative.startsWith("..")) throw new IOException("Invalid profile parameter path.");
                Path target = staging.resolve(relative).normalize();
                if (!target.startsWith(staging)) throw new IOException("Invalid profile parameter path.");
                Files.createDirectories(target.getParent());
                NbtIo.write(entry.getValue(), target);
            }

            if (Files.exists(folder, LinkOption.NOFOLLOW_LINKS)) {
                moveDirectory(folder, backup);
                oldMoved = true;
            }
            moveDirectory(staging, folder);

            if (oldMoved) {
                try {
                    deleteTree(backup);
                } catch (IOException e) {
                    MeteorClient.LOG.warn("Saved profile '{}' but could not remove its previous snapshot at '{}'.", name, backup, e);
                }
            }
        } catch (IOException e) {
            if (oldMoved && !Files.exists(folder, LinkOption.NOFOLLOW_LINKS) && Files.exists(backup, LinkOption.NOFOLLOW_LINKS)) {
                try {
                    moveDirectory(backup, folder);
                } catch (IOException restoreError) {
                    e.addSuppressed(restoreError);
                }
            }
            throw e;
        } finally {
            try {
                deleteTree(staging);
            } catch (IOException e) {
                MeteorClient.LOG.warn("Could not remove profile staging folder '{}'.", staging, e);
            }
        }
    }

    Set<String> knownParameterPaths() {
        Set<String> paths = new HashSet<>();
        GuiTheme activeTheme = GuiThemes.get();
        for (Module module : Profiles.get().getAccessibleModules()) {
            Path folder = moduleFolder(Path.of(""), module);
            for (String file : List.of("enabled.nbt", "favorite.nbt", "toggle-on-release.nbt", "toggle-notifications.nbt", "keybind.nbt")) {
                paths.add(relativeKey(folder.resolve("module").resolve(file)));
            }
            for (int groupIndex = 0; groupIndex < module.settings.groups.size(); groupIndex++) {
                SettingGroup group = module.settings.groups.get(groupIndex);
                int groupOccurrence = occurrence(module.settings.groups, groupIndex, group.name);
                int settingIndex = 0;
                for (Setting<?> setting : group) {
                    int currentIndex = settingIndex++;
                    if (activeTheme == null || !activeTheme.hasSettingEditor(setting)) continue;
                    int settingOccurrence = occurrence(group, currentIndex, setting.name);
                    paths.add(relativeKey(settingFile(Path.of(""), module, group, groupOccurrence, setting, settingOccurrence)));
                }
            }
        }
        if (GuiThemes.get() instanceof MeteorGuiTheme) {
            paths.add("menu/scale.nbt");
            paths.add("menu/style.nbt");
            paths.add("menu/accent.nbt");
        }
        return Set.copyOf(paths);
    }

    Snapshot readSnapshot(Set<String> knownParameterPaths) throws IOException {
        Path folder = getFile().toAbsolutePath().normalize();
        Path parent = Profiles.FOLDER.toPath().toAbsolutePath().normalize();
        if (!folder.startsWith(parent) || folder.equals(parent) || !Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Profile data folder is missing.");
        }
        if (Files.isSymbolicLink(folder)) throw new IOException("Profile folder cannot be a symbolic link.");

        Map<String, CompoundTag> values = new LinkedHashMap<>();
        for (String key : knownParameterPaths) {
            Path relative = Path.of(key).normalize();
            if (relative.isAbsolute() || relative.startsWith("..")) throw new IOException("Invalid known profile parameter path.");
            Path path = folder.resolve(relative).normalize();
            if (!path.startsWith(folder)) throw new IOException("Invalid known profile parameter path.");
            for (Path ancestor = path.getParent(); ancestor != null && ancestor.startsWith(folder); ancestor = ancestor.getParent()) {
                if (Files.isSymbolicLink(ancestor)) throw new IOException("Profile contains a symbolic link.");
            }
            if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) continue;
            if (Files.isSymbolicLink(path)) throw new IOException("Profile contains a symbolic link.");
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) continue;
            CompoundTag tag = NbtIo.read(path);
            if (tag == null) throw new IOException("A profile parameter file is empty.");
            if (values.putIfAbsent(key, tag) != null) throw new IOException("Profile contains a duplicate parameter path.");
        }
        if (values.isEmpty()) throw new IOException("Profile has no saved parameters.");
        return new Snapshot(values);
    }

    void stageForDeletion(Path staged) throws IOException {
        Path folder = getFile().toAbsolutePath().normalize();
        Path parent = Profiles.FOLDER.toPath().toAbsolutePath().normalize();
        if (!folder.startsWith(parent) || folder.equals(parent)) throw new IOException("Invalid profile directory.");
        if (!Files.exists(folder, LinkOption.NOFOLLOW_LINKS)) return;
        moveDirectory(folder, staged);
    }

    void applySnapshot(Snapshot snapshot) throws IOException {
        List<ModuleChange> changes = new ArrayList<>();
        for (Module module : Profiles.get().getAccessibleModules()) {
            Path folder = moduleFolder(Path.of(""), module);
            ModuleChange change = new ModuleChange(module);
            change.enabledTag = snapshot.get(folder.resolve("module/enabled.nbt"));
            change.favoriteTag = snapshot.get(folder.resolve("module/favorite.nbt"));
            change.releaseTag = snapshot.get(folder.resolve("module/toggle-on-release.nbt"));
            change.notificationsTag = snapshot.get(folder.resolve("module/toggle-notifications.nbt"));
            change.keybindTag = snapshot.get(folder.resolve("module/keybind.nbt"));
            validateBoolean(change.enabledTag, "enabled");
            validateBoolean(change.favoriteTag, "favorite");
            validateBoolean(change.releaseTag, "toggle-on-release");
            validateBoolean(change.notificationsTag, "toggle-notifications");
            if (change.keybindTag != null) validateShape(module.keybind.toTag(), change.keybindTag, "keybind for " + module.name);

            for (int groupIndex = 0; groupIndex < module.settings.groups.size(); groupIndex++) {
                SettingGroup group = module.settings.groups.get(groupIndex);
                int groupOccurrence = occurrence(module.settings.groups, groupIndex, group.name);
                int settingIndex = 0;
                for (Setting<?> setting : group) {
                    int currentIndex = settingIndex++;
                    GuiTheme activeTheme = GuiThemes.get();
                    if (activeTheme == null || !activeTheme.hasSettingEditor(setting)) continue;
                    int settingOccurrence = occurrence(group, currentIndex, setting.name);
                    CompoundTag value = snapshot.get(settingFile(Path.of(""), module, group, groupOccurrence, setting, settingOccurrence));
                    if (value == null) continue;
                    validateSetting(setting, value, setting.name);
                    CompoundTag previous = setting.toTag();
                    if (!sameValue(previous, value)) change.settings.add(new SettingChange(setting, value, previous));
                }
            }

            change.capturePrevious();
            if (change.hasValues()) changes.add(change);
        }

        MeteorGuiTheme theme = GuiThemes.get() instanceof MeteorGuiTheme modern ? modern : null;
        CompoundTag scale = theme == null ? null : snapshot.get(Path.of("menu/scale.nbt"));
        CompoundTag style = theme == null ? null : snapshot.get(Path.of("menu/style.nbt"));
        CompoundTag accent = theme == null ? null : snapshot.get(Path.of("menu/accent.nbt"));
        validateSetting(theme == null ? null : theme.uiSize, scale, "ui-size");
        validateSetting(theme == null ? null : theme.modernLightMode, style, "modern-light-mode");
        validateSetting(theme == null ? null : theme.menuAccent, accent, "menu-accent");

        if (changes.isEmpty() && scale == null && style == null && accent == null) {
            throw new IOException("This profile contains no parameters available in the current menu.");
        }

        CompoundTag oldScale = scale == null || sameValue(theme.uiSize.toTag(), scale) ? null : theme.uiSize.toTag();
        CompoundTag oldStyle = style == null || sameValue(theme.modernLightMode.toTag(), style) ? null : theme.modernLightMode.toTag();
        CompoundTag oldAccent = accent == null || sameValue(theme.menuAccent.toTag(), accent) ? null : theme.menuAccent.toTag();
        boolean themeChanged = oldScale != null || oldStyle != null || oldAccent != null;
        try {
            for (ModuleChange change : changes) {
                if (change.enabledChanged && !change.targetActive && change.module.isActive()) change.module.disable();
                if (change.keybindChanged) applyKeybind(change.module, change.keybindTag);
                if (change.favoriteChanged) change.module.favorite = change.targetFavorite;
                if (change.releaseChanged) change.module.toggleOnBindRelease = change.targetRelease;
                if (change.notificationsChanged) change.module.chatFeedback = change.targetNotifications;
                for (SettingChange setting : change.settings) applySetting(setting.setting, setting.next);
                if (!change.settings.isEmpty()) change.module.settings.invalidate();
                if (change.enabledChanged && change.targetActive && !change.module.isActive()) change.module.enable();
            }

            if (theme != null && themeChanged) {
                if (oldScale != null) applySetting(theme.uiSize, scale);
                if (oldStyle != null) applySetting(theme.modernLightMode, style);
                if (oldAccent != null) applySetting(theme.menuAccent, accent);
                theme.applyModernPalette();
                GuiThemes.save();
            }
        } catch (RuntimeException e) {
            MeteorClient.LOG.error("Could not apply profile '{}' to the current UI settings.", name, e);
            for (ModuleChange change : changes) {
                for (SettingChange setting : change.settings) restoreSetting(setting.setting, setting.previous);
                if (change.keybindChanged) restoreKeybind(change.module, change.previousKeybind);
                if (change.favoriteChanged) change.module.favorite = change.previousFavorite;
                if (change.releaseChanged) change.module.toggleOnBindRelease = change.previousRelease;
                if (change.notificationsChanged) change.module.chatFeedback = change.previousNotifications;
                if (change.enabledChanged && change.module.isActive() != change.previousActive) {
                    if (change.previousActive) change.module.enable();
                    else change.module.disable();
                }
            }
            if (theme != null && themeChanged) {
                restoreSetting(theme.uiSize, oldScale);
                restoreSetting(theme.modernLightMode, oldStyle);
                restoreSetting(theme.menuAccent, oldAccent);
                theme.applyModernPalette();
                GuiThemes.save();
            }
            throw new IOException("Could not apply profile parameters. Current values were restored where possible.", e);
        }
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        tag.putString("name", name);
        return tag;
    }

    @Override
    public Profile fromTag(CompoundTag tag) {
        String loadedId = tag.getStringOr("id", "");
        String loadedName = tag.getStringOr("name", "");
        if (!isUuid(loadedId) || Profiles.cleanName(loadedName) == null || !Profiles.cleanName(loadedName).equals(loadedName)) {
            validMetadata = false;
            return this;
        }
        id = loadedId;
        name = loadedName;
        validMetadata = true;
        return this;
    }

    static void deleteTree(Path folder) throws IOException {
        if (!Files.exists(folder, LinkOption.NOFOLLOW_LINKS)) return;
        try (var paths = Files.walk(folder)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
    }

    static void moveDirectory(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException _) {
            Files.move(source, target);
        }
    }

    private static boolean isUuid(String value) {
        try {
            return UUID.fromString(value).toString().equalsIgnoreCase(value);
        } catch (IllegalArgumentException _) {
            return false;
        }
    }

    private static CompoundTag booleanTag(String name, boolean value) {
        CompoundTag tag = new CompoundTag();
        tag.putString("name", name);
        tag.putBoolean("value", value);
        return tag;
    }

    private static void validateBoolean(CompoundTag tag, String name) throws IOException {
        if (tag == null) return;
        if (!tag.getStringOr("name", "").equals(name) || tag.getBoolean("value").isEmpty()) {
            throw new IOException("Invalid " + name + " profile parameter.");
        }
    }

    private static void validateSetting(Setting<?> setting, CompoundTag tag, String name) throws IOException {
        if (tag == null) return;
        if (setting == null || !tag.getStringOr("name", "").equals(setting.name)) {
            throw new IOException("Invalid " + name + " profile parameter.");
        }
        if (setting instanceof FileSetting) {
            Tag file = tag.get("file");
            if (file != null && !(file instanceof net.minecraft.nbt.StringTag)) {
                throw new IOException("Invalid " + name + " profile parameter.");
            }
            return;
        }
        validateShape(setting.toTag(), tag, name);
    }

    private static void validateShape(CompoundTag template, CompoundTag candidate, String name) throws IOException {
        for (String key : template.keySet()) {
            Tag expected = template.get(key);
            Tag actual = candidate.get(key);
            if (actual == null || expected == null || !sameTagShape(expected, actual)) {
                throw new IOException("Invalid " + name + " profile parameter.");
            }
        }
    }

    private static boolean sameTagShape(Tag expected, Tag actual) {
        if (expected.getClass() != actual.getClass()) return false;
        if (expected instanceof net.minecraft.nbt.ListTag expectedList && actual instanceof net.minecraft.nbt.ListTag actualList
            && !expectedList.isEmpty() && !actualList.isEmpty()) {
            return sameTagShape(expectedList.getFirst(), actualList.getFirst());
        }
        return true;
    }

    private static boolean sameValue(CompoundTag first, CompoundTag second) {
        if (first == null || second == null) return false;
        CompoundTag left = first.copy();
        CompoundTag right = second.copy();
        left.remove("name");
        right.remove("name");
        return left.equals(right);
    }

    private static void applySetting(Setting<?> setting, CompoundTag tag) {
        if (setting instanceof FileSetting && !tag.contains("file")) setting.reset();
        else setting.fromTag(tag);
        if (!sameValue(setting.toTag(), tag)) {
            throw new IllegalArgumentException("Saved setting value is invalid for " + setting.name + ".");
        }
    }

    private static void restoreSetting(Setting<?> setting, CompoundTag tag) {
        if (tag == null) return;
        try {
            setting.fromTag(tag);
        } catch (RuntimeException e) {
            MeteorClient.LOG.error("Could not restore setting '{}' after a profile load failed.", setting.name, e);
        }
    }

    private static void applyKeybind(Module module, CompoundTag tag) {
        module.keybind.fromTag(tag);
        if (!module.keybind.toTag().equals(tag)) throw new IllegalArgumentException("Saved keybind is invalid for " + module.name + ".");
    }

    private static void restoreKeybind(Module module, CompoundTag tag) {
        try {
            module.keybind.fromTag(tag);
        } catch (RuntimeException e) {
            MeteorClient.LOG.error("Could not restore keybind for '{}' after a profile load failed.", module.name, e);
        }
    }

    private static Path moduleFolder(Path folder, Module module) {
        return folder.resolve("modules").resolve(encode(module.name, 0));
    }

    private static Path settingFile(Path folder, Module module, SettingGroup group, int groupOccurrence,
                                    Setting<?> setting, int settingOccurrence) {
        String groupName = encode(group.name, groupOccurrence);
        String settingName = encode(setting.name, settingOccurrence);
        return moduleFolder(folder, module).resolve("settings").resolve(groupName).resolve(settingName + ".nbt");
    }

    private static String encode(String value, int occurrence) {
        String normalized = value.toLowerCase(Locale.ROOT);
        StringBuilder slug = new StringBuilder(28);
        boolean separator = false;
        for (int i = 0; i < normalized.length() && slug.length() < 24; i++) {
            char c = normalized.charAt(i);
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') {
                slug.append(c);
                separator = false;
            } else if (!separator && !slug.isEmpty()) {
                slug.append('-');
                separator = true;
            }
        }
        while (!slug.isEmpty() && slug.charAt(slug.length() - 1) == '-') slug.setLength(slug.length() - 1);
        if (slug.isEmpty()) slug.append("value");

        try {
            String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
            return slug + "-" + digest.substring(0, 16) + (occurrence == 0 ? "" : "-" + (occurrence + 1));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable.", e);
        }
    }

    private static int occurrence(List<SettingGroup> groups, int index, String name) {
        int result = 0;
        for (int i = 0; i < index; i++) if (groups.get(i).name.equals(name)) result++;
        return result;
    }

    private static int occurrence(SettingGroup group, int index, String name) {
        int result = 0;
        int current = 0;
        for (Setting<?> setting : group) {
            if (current++ >= index) break;
            if (setting.name.equals(name)) result++;
        }
        return result;
    }

    private static void put(Map<String, CompoundTag> values, Path path, CompoundTag tag) {
        String key = relativeKey(path);
        if (values.putIfAbsent(key, tag.copy()) != null) throw new IllegalStateException("Duplicate profile parameter path: " + key);
    }

    private static String relativeKey(Path path) {
        return path.normalize().toString().replace('\\', '/');
    }

    record Snapshot(Map<String, CompoundTag> values) {
        Snapshot {
            Map<String, CompoundTag> copy = new LinkedHashMap<>();
            values.forEach((key, value) -> copy.put(key, value.copy()));
            values = Map.copyOf(copy);
        }

        CompoundTag get(Path path) {
            return values.get(relativeKey(path));
        }
    }

    private static final class ModuleChange {
        final Module module;
        final List<SettingChange> settings = new ArrayList<>();
        CompoundTag enabledTag, favoriteTag, releaseTag, notificationsTag, keybindTag;
        boolean previousActive, previousFavorite, previousRelease, previousNotifications;
        boolean enabledChanged, targetActive, favoriteChanged, targetFavorite;
        boolean releaseChanged, targetRelease, notificationsChanged, targetNotifications, keybindChanged;
        CompoundTag previousKeybind;

        private ModuleChange(Module module) {
            this.module = module;
            previousActive = module.isActive();
        }

        private void capturePrevious() {
            previousActive = module.isActive();
            previousFavorite = module.favorite;
            previousRelease = module.toggleOnBindRelease;
            previousNotifications = module.chatFeedback;
            if (enabledTag != null) {
                targetActive = enabledTag.getBooleanOr("value", false);
                enabledChanged = targetActive != previousActive;
            }
            if (favoriteTag != null) {
                targetFavorite = favoriteTag.getBooleanOr("value", false);
                favoriteChanged = targetFavorite != previousFavorite;
            }
            if (releaseTag != null) {
                targetRelease = releaseTag.getBooleanOr("value", false);
                releaseChanged = targetRelease != previousRelease;
            }
            if (notificationsTag != null) {
                targetNotifications = notificationsTag.getBooleanOr("value", true);
                notificationsChanged = targetNotifications != previousNotifications;
            }
            if (keybindTag != null) {
                previousKeybind = module.keybind.toTag();
                keybindChanged = !previousKeybind.equals(keybindTag);
            }
        }

        private boolean hasValues() {
            return enabledChanged || favoriteChanged || releaseChanged || notificationsChanged || keybindChanged || !settings.isEmpty();
        }
    }

    private record SettingChange(Setting<?> setting, CompoundTag next, CompoundTag previous) {
    }
}
