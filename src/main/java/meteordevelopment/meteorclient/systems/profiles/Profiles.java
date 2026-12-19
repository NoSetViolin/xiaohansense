/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.systems.profiles;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.systems.System;
import meteordevelopment.meteorclient.systems.Systems;
import meteordevelopment.meteorclient.systems.config.Config;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.misc.NbtUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.jspecify.annotations.NonNull;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Stores UI-created snapshots and the name of the last profile selected by the user. */
public final class Profiles extends System<Profiles> implements Iterable<Profile> {
    public static final File FOLDER = new File(MeteorClient.FOLDER, "ui-profiles");

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "xiaohansense-profile-storage");
        thread.setDaemon(true);
        return thread;
    });

    private final Set<String> pendingNames = ConcurrentHashMap.newKeySet();
    private final Set<String> pendingOperations = ConcurrentHashMap.newKeySet();
    private List<Profile> profiles = new ArrayList<>();
    private String selectedId = "";
    private long revision;

    public Profiles() {
        // Keep the previous profile index and its saved folders untouched.
        super("ui-profiles-index");
    }

    public static Profiles get() {
        return Systems.get(Profiles.class);
    }

    public List<Module> getAccessibleModules() {
        List<Module> result = new ArrayList<>();
        for (Module module : Modules.get().getAll()) {
            if (module.serialize && !Config.get().hiddenModules.get().contains(module)) result.add(module);
        }
        result.sort(Comparator.comparing(module -> module.title, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    public CompletableFuture<Profile> createAsync(String name) {
        String cleanName = cleanName(name);
        if (cleanName == null) return CompletableFuture.failedFuture(new IllegalArgumentException("Use a name of 1 to 32 characters without path separators or control characters."));
        String nameKey = cleanName.toLowerCase(Locale.ROOT);
        if (get(cleanName) != null || !pendingNames.add(nameKey)) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("A profile with this name already exists."));
        }

        Profile profile = new Profile(cleanName);
        Profile.Snapshot snapshot;
        try {
            snapshot = profile.captureSnapshot();
        } catch (RuntimeException e) {
            pendingNames.remove(nameKey);
            return CompletableFuture.failedFuture(e);
        }

        return CompletableFuture.runAsync(() -> write(profile, snapshot), IO)
            .thenCompose(_ -> onClientThread(() -> {
                if (get(cleanName) != null) throw new IllegalStateException("A profile with this name already exists.");
                String previousSelected = selectedId;
                profiles.add(profile);
                selectedId = profile.getId();
                if (!persistIndex()) {
                    profiles.remove(profile);
                    selectedId = previousSelected;
                    deleteLater(profile.getFile());
                    throw new IllegalStateException("Could not save the profile list.");
                }
                revision++;
                return profile;
            }))
            .whenComplete((_, _) -> pendingNames.remove(nameKey));
    }

    public boolean rename(Profile profile, String name) {
        if (!profiles.contains(profile)) return false;
        String clean = cleanName(name);
        if (clean == null) return false;
        if (pendingOperations.contains(profile.getId())) return false;
        Profile existing = get(clean);
        if (existing != null && existing != profile) return false;
        String nameKey = clean.toLowerCase(Locale.ROOT);
        if (!pendingNames.add(nameKey)) return false;

        String previousName = profile.getName();
        try {
            profile.setName(clean);
            if (persistIndex()) {
                revision++;
                return true;
            }
            profile.setName(previousName);
            return false;
        } finally {
            pendingNames.remove(nameKey);
        }
    }

    public CompletableFuture<Boolean> removeAsync(Profile profile) {
        if (!profiles.contains(profile) || !pendingOperations.add(profile.getId())) return CompletableFuture.completedFuture(false);
        Path staged = FOLDER.toPath().resolve(profile.getId() + ".deleting-" + UUID.randomUUID());
        return CompletableFuture.supplyAsync(() -> {
            try {
                profile.stageForDeletion(staged);
                return staged;
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }, IO).thenCompose(_ -> onClientThread(() -> {
            int index = profiles.indexOf(profile);
            if (index < 0) {
                restoreLater(staged, profile.getFile());
                return false;
            }

            String previousSelected = selectedId;
            profiles.remove(index);
            if (selectedId.equals(profile.getId())) selectedId = "";
            if (persistIndex()) {
                revision++;
                return true;
            }

            profiles.add(index, profile);
            selectedId = previousSelected;
            restoreLater(staged, profile.getFile());
            return false;
        })).thenCompose(removed -> {
            if (!removed) return CompletableFuture.completedFuture(false);
            return CompletableFuture.supplyAsync(() -> {
                try {
                    Profile.deleteTree(staged);
                } catch (IOException e) {
                    MeteorClient.LOG.warn("Removed profile '{}' from the profile list but could not delete '{}'.", profile.getName(), staged, e);
                }
                return true;
            }, IO);
        }).whenComplete((_, _) -> pendingOperations.remove(profile.getId()));
    }

    public CompletableFuture<Boolean> saveProfileAsync(Profile profile) {
        if (!profiles.contains(profile) || !pendingOperations.add(profile.getId())) return CompletableFuture.completedFuture(false);
        Profile.Snapshot snapshot;
        try {
            snapshot = profile.captureSnapshot();
        } catch (RuntimeException e) {
            MeteorClient.LOG.error("Could not capture profile '{}'.", profile.getName(), e);
            pendingOperations.remove(profile.getId());
            return CompletableFuture.completedFuture(false);
        }
        return CompletableFuture.supplyAsync(() -> {
            try {
                profile.writeSnapshot(snapshot);
                return true;
            } catch (IOException e) {
                MeteorClient.LOG.error("Could not save profile '{}'.", profile.getName(), e);
                return false;
            }
        }, IO).whenComplete((_, _) -> pendingOperations.remove(profile.getId()));
    }

    public CompletableFuture<Boolean> selectAsync(Profile profile) {
        if (!profiles.contains(profile) || !pendingOperations.add(profile.getId())) return CompletableFuture.completedFuture(false);
        Set<String> knownPaths;
        try {
            knownPaths = profile.knownParameterPaths();
        } catch (RuntimeException e) {
            pendingOperations.remove(profile.getId());
            return CompletableFuture.failedFuture(e);
        }
        return CompletableFuture.supplyAsync(() -> read(profile, knownPaths), IO).thenCompose(snapshot -> onClientThread(() -> {
            try {
                profile.applySnapshot(snapshot);
            } catch (IOException e) {
                throw new CompletionException(e);
            }
            selectedId = profile.getId();
            if (!persistIndex()) MeteorClient.LOG.error("Applied profile '{}' but could not persist its selected marker.", profile.getName());
            return true;
        })).whenComplete((_, _) -> pendingOperations.remove(profile.getId()));
    }

    public Profile getSelected() {
        for (Profile profile : profiles) if (selectedId.equals(profile.getId())) return profile;
        return null;
    }

    public Profile get(String name) {
        if (name == null) return null;
        for (Profile profile : profiles) {
            if (profile.getName().equalsIgnoreCase(name)) return profile;
        }
        return null;
    }

    public Profile getById(String id) {
        for (Profile profile : profiles) if (profile.getId().equals(id)) return profile;
        return null;
    }

    public List<Profile> getAll() {
        return List.copyOf(profiles);
    }

    public long getRevision() {
        return revision;
    }

    public File getProfilePath(String id) {
        try {
            UUID parsed = UUID.fromString(id);
            if (!parsed.toString().equalsIgnoreCase(id)) throw new IllegalArgumentException("Invalid profile identifier.");
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid profile identifier.", e);
        }
        return new File(FOLDER, id);
    }

    public static String cleanName(String value) {
        if (value == null) return null;
        String name = value.strip();
        if (name.isEmpty() || name.length() > 32) return null;
        for (int i = 0; i < name.length(); i++) {
            char character = name.charAt(i);
            if (Character.isISOControl(character) || "\\/:*?\"<>|".indexOf(character) >= 0) return null;
        }
        return name;
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.put("profiles", NbtUtils.listToTag(profiles));
        tag.putString("selected", selectedId);
        return tag;
    }

    @Override
    public Profiles fromTag(CompoundTag tag) {
        List<Profile> loaded = NbtUtils.listFromTag(tag.getListOrEmpty("profiles"), Profile::new);
        profiles = new ArrayList<>();
        Set<String> ids = ConcurrentHashMap.newKeySet();
        for (Profile profile : loaded) {
            if (!profile.hasValidMetadata() || !ids.add(profile.getId()) || get(profile.getName()) != null) {
                MeteorClient.LOG.warn("Ignored a profile entry with invalid or duplicate metadata.");
                continue;
            }
            profiles.add(profile);
        }
        selectedId = tag.getStringOr("selected", "");
        if (getById(selectedId) == null) selectedId = "";
        revision++;
        return this;
    }

    private boolean persistIndex() {
        Path file = new File(MeteorClient.FOLDER, "ui-profiles-index.nbt").toPath();
        Path temporary = null;
        try {
            Files.createDirectories(file.getParent());
            temporary = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
            NbtIo.write(toTag(), temporary);
            try {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException _) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            MeteorClient.LOG.error("Could not save the UI profile list.", e);
            return false;
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException e) {
                    MeteorClient.LOG.warn("Could not remove temporary profile index '{}'.", temporary, e);
                }
            }
        }
    }

    private static void write(Profile profile, Profile.Snapshot snapshot) {
        try {
            profile.writeSnapshot(snapshot);
        } catch (IOException e) {
            throw new CompletionException(e);
        }
    }

    private static Profile.Snapshot read(Profile profile, Set<String> knownPaths) {
        try {
            return profile.readSnapshot(knownPaths);
        } catch (IOException e) {
            throw new CompletionException(e);
        }
    }

    private static <T> CompletableFuture<T> onClientThread(Supplier<T> action) {
        CompletableFuture<T> result = new CompletableFuture<>();
        try {
            mc.execute(() -> {
                try {
                    result.complete(action.get());
                } catch (Throwable e) {
                    result.completeExceptionally(e);
                }
            });
        } catch (RuntimeException e) {
            result.completeExceptionally(e);
        }
        return result;
    }

    private static void deleteLater(Path folder) {
        CompletableFuture.runAsync(() -> {
            try {
                Profile.deleteTree(folder);
            } catch (IOException e) {
                MeteorClient.LOG.warn("Could not remove an unlisted profile folder '{}'.", folder, e);
            }
        }, IO);
    }

    private static void restoreLater(Path source, Path target) {
        CompletableFuture.runAsync(() -> {
            try {
                Profile.moveDirectory(source, target);
            } catch (IOException e) {
                MeteorClient.LOG.error("Could not restore profile folder '{}' to '{}'.", source, target, e);
            }
        }, IO);
    }

    @Override
    public @NonNull Iterator<Profile> iterator() {
        return getAll().iterator();
    }

    public boolean isEmpty() {
        return profiles.isEmpty();
    }
}
