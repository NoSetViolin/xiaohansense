/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.systems.modules.render;

import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.mixininterface.ICamera;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.world.HighwayBuilder;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Time-based trailing and optional first-person smoothing adapted from NeoRaven CameraModule.
 * See META-INF/licenses/NeoRaven-ThirdPersonPlus.md for source and license.
 */
public class ThirdPersonPlus extends Module {
    private static final long OPEN_DURATION_NS = 1_500_000_000L;
    private static final long CLOSE_DURATION_NS = 300_000_000L;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgMotion = settings.createGroup("Motion Camera");

    public final Setting<Double> height = sgGeneral.add(new DoubleSetting.Builder()
        .name("height").description("Vertical offset from the player's eye height, in blocks.")
        .defaultValue(0).range(-4, 4).sliderRange(-4, 4).build());
    public final Setting<Double> distance = sgGeneral.add(new DoubleSetting.Builder()
        .name("distance").description("Third-person camera distance in blocks.")
        .defaultValue(4).range(0, 32).sliderRange(0, 16).build());
    public final Setting<Boolean> customFov = sgGeneral.add(new BoolSetting.Builder()
        .name("custom-fov").description("Use a separate third-person field of view.")
        .defaultValue(true).build());
    public final Setting<Integer> fov = sgGeneral.add(new IntSetting.Builder()
        .name("fov").description("Base third-person field of view. Zoom and vanilla FOV effects still apply.")
        .defaultValue(70).range(30, 150).sliderRange(30, 150).visible(customFov::get).build());
    public final Setting<Boolean> clip = sgGeneral.add(new BoolSetting.Builder()
        .name("clip").description("Allow the camera to pass through blocks.")
        .defaultValue(false).build());
    public final Setting<Boolean> motionCamera = sgMotion.add(new BoolSetting.Builder()
        .name("motion-camera").description("Smoothly trail behind movement using NeoRaven's action camera.")
        .defaultValue(true).onChanged(value -> reset()).build());
    public final Setting<Double> smoothing = sgMotion.add(new DoubleSetting.Builder()
        .name("smoothing").description("Follow delay: 95% corresponds to a 380 ms time constant.")
        .defaultValue(95).range(0, 100).sliderRange(0, 100).visible(motionCamera::get).build());
    public final Setting<Boolean> firstPerson = sgMotion.add(new BoolSetting.Builder()
        .name("first-person").description("Also smooth the first-person camera's look direction.")
        .defaultValue(false).visible(motionCamera::get).onChanged(value -> reset()).build());
    public final Setting<Boolean> smoothPitch = sgMotion.add(new BoolSetting.Builder()
        .name("smooth-pitch").description("Smooth vertical looking in first person as well as horizontal looking.")
        .defaultValue(true).visible(() -> motionCamera.get() && firstPerson.get()).build());

    private Entity lastEntity;
    private Level lastLevel;
    private CameraType lastPerspective;
    private Vec3 lastAnchor;
    private Vec3 trail;
    private long lastNanos;
    private float yaw;
    private float pitch;
    private boolean transitioning;
    private boolean closing;
    private long transitionStart;
    private double transitionFrom;
    private double transitionTarget;
    private double transitionAmount = 1;
    private CameraType transitionPerspective;

    private void beginTransition(double target) {
        transitioning = true;
        closing = target == 0;
        transitionFrom = transitionAmount;
        transitionTarget = target;
        transitionStart = 0;
        transitionPerspective = mc.options.getCameraType();
    }

    private void updateTransition(long now) {
        if (transitionStart == 0) transitionStart = now;
        long duration = closing ? CLOSE_DURATION_NS : OPEN_DURATION_NS;
        double t = Math.clamp((now - transitionStart) / (double) duration, 0, 1);
        double progress = closing ? t : 1 - Math.pow(1 - t, 8);
        transitionAmount = transitionFrom + (transitionTarget - transitionFrom) * progress;
        transitioning = t < 1;
    }

    private void cancelTransition() {
        if (closing && mc.options.getCameraType() == transitionPerspective) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        transitioning = false;
        closing = false;
        transitionStart = 0;
        transitionAmount = isActive() ? 1 : 0;
    }

    // Runs from the camera hook even after the module has unsubscribed on disable.
    // Complete before vanilla reads the perspective so hands/body use the same state.
    public void prepareCamera() {
        if (!transitioning) return;
        if (!cameraAvailable() || Modules.get().isDeactivating()
            || mc.options.getCameraType() != transitionPerspective
            || (lastLevel != null && lastLevel != mc.level)
            || (lastEntity != null && lastEntity != mc.getCameraEntity())
            || (lastAnchor != null && mc.getCameraEntity().position().distanceToSqr(lastAnchor) > 64)) {
            cancelTransition();
            reset();
            return;
        }
        updateTransition(System.nanoTime());
        if (closing && !transitioning) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            reset();
            closing = false;
        }
    }

    public float cameraDistance() {
        return (float) (distance.get() * transitionAmount);
    }

    public ThirdPersonPlus() {
        super(Categories.Render, "3rd-person+", "Adjust third-person height, distance and FOV with a smooth motion camera.", "third-person", "thirdperson");
    }

    @Override
    public void onActivate() {
        boolean reversing = closing && cameraAvailable()
            && mc.options.getCameraType() == transitionPerspective
            && lastLevel == mc.level && lastEntity == mc.getCameraEntity();
        if (!reversing) {
            reset();
            transitionAmount = 0;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        beginTransition(1);
    }

    @Override
    public void onDeactivate() {
        if (Modules.get().isDeactivating() || !cameraAvailable()
            || mc.options.getCameraType().isFirstPerson() || transitionAmount <= 0) {
            cancelTransition();
            transitionAmount = 0;
            reset();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            return;
        }
        beginTransition(0);
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        clearCamera();
    }

    public void clearCamera() {
        cancelTransition();
        reset();
    }

    private void reset() {
        lastEntity = null;
        lastLevel = null;
        lastPerspective = null;
        lastAnchor = null;
        trail = null;
        lastNanos = 0;
    }

    private boolean cameraAvailable() {
        return mc.level != null && mc.getCameraEntity() != null
            && !Modules.get().isActive(Freecam.class) && !Modules.get().isActive(HighwayBuilder.class);
    }

    public boolean ownsCamera() {
        return (isActive() || closing) && cameraAvailable();
    }

    public float selfModelAlpha() {
        if (!ownsCamera() || mc.player == null || mc.options.getCameraType().isFirstPerson()) return 1;
        double distance = mc.gameRenderer.mainCamera().position().distanceTo(mc.player.getEyePosition());
        return (float) Math.clamp((distance - 0.8) / 2.2, 0, 1);
    }

    public boolean thirdPerson() {
        return ownsCamera() && !mc.options.getCameraType().isFirstPerson();
    }

    public int baseFov(int original) {
        return thirdPerson() && customFov.get()
            ? (int) Math.round(original + (fov.get() - original) * transitionAmount) : original;
    }

    // Called once per camera update, after the native eye anchor (including minecart interpolation)
    // has been established and before mirroring and the native third-person collision sweep.
    public Vec3 updateAnchor(Camera camera, Entity entity) {
        if (!ownsCamera()) {
            cancelTransition();
            reset();
            return camera.position();
        }

        Vec3 anchor = camera.position();
        CameraType perspective = mc.options.getCameraType();
        long now = System.nanoTime();
        if (transitioning && lastAnchor != null
            && entity.position().distanceToSqr(lastAnchor) > 64) {
            cancelTransition();
            perspective = mc.options.getCameraType();
        }
        double elapsed = (now - lastNanos) / 1_000_000.0;
        boolean snap = lastNanos == 0 || lastEntity != entity || lastLevel != mc.level
            || lastPerspective != perspective || elapsed > 250 || mc.isPaused()
            || lastAnchor == null || anchor.distanceToSqr(lastAnchor) > 64;
        double rate = smoothing.get() <= 0 ? 1
            : 1 - Math.exp(-Math.min(100, elapsed) / (Math.max(1, smoothing.get()) * 4));
        if (snap) {
            trail = anchor;
            yaw = camera.yRot();
            pitch = camera.xRot();
        }
        lastNanos = now;
        lastEntity = entity;
        lastLevel = mc.level;
        lastPerspective = perspective;
        lastAnchor = anchor;

        if (perspective.isFirstPerson()) {
            trail = anchor;
            if (motionCamera.get() && firstPerson.get() && !Modules.get().isActive(FreeLook.class)) {
                yaw += Mth.wrapDegrees(camera.yRot() - yaw) * (float) rate;
                pitch = smoothPitch.get() ? pitch + (camera.xRot() - pitch) * (float) rate : camera.xRot();
                ((ICamera) camera).meteor$setRot(yaw, pitch);
            } else {
                yaw = camera.yRot();
                pitch = camera.xRot();
            }
            return anchor;
        }

        trail = motionCamera.get() ? trail.add(anchor.subtract(trail).scale(rate)) : anchor;
        Vec3 offset = trail.subtract(anchor);
        if (offset.lengthSqr() > 36) offset = offset.normalize().scale(6);
        // Keep the state bounded too, so high-speed travel cannot create a long recovery tail.
        trail = anchor.add(offset);
        Vec3 desired = anchor.add(trail.subtract(anchor).add(0, height.get(), 0).scale(transitionAmount));
        return clip.get() ? desired : collide(anchor, desired, entity);
    }

    private Vec3 collide(Vec3 start, Vec3 end, Entity entity) {
        Vec3 movement = end.subtract(start);
        double length = movement.length();
        if (length < 1.0e-6) return end;
        double allowed = 1;
        // Match the native camera's small cube sweep; test the height/trailing leg before zoom.
        for (int i = 0; i < 8; i++) {
            Vec3 corner = new Vec3(((i & 1) * 2 - 1) * 0.1,
                (((i >> 1) & 1) * 2 - 1) * 0.1, (((i >> 2) & 1) * 2 - 1) * 0.1);
            Vec3 from = start.add(corner);
            var hit = entity.level().clip(new ClipContext(from, end.add(corner),
                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
            if (hit.getType() != HitResult.Type.MISS) {
                allowed = Math.min(allowed, Math.max(0, (from.distanceTo(hit.getLocation()) - 0.05) / length));
            }
        }
        return start.add(movement.scale(allowed));
    }
}
