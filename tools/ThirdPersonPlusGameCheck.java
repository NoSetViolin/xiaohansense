/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.render.RenderAfterWorldEvent;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.*;
import meteordevelopment.orbit.listeners.ConsumerListener;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Test-only entrypoint; uses a copied world and is never packaged in the release. */
public class ThirdPersonPlusGameCheck implements ClientModInitializer {
    private int frame;
    private final Minecraft mc = Minecraft.getInstance();

    @Override
    public void onInitializeClient() {
        CompletableFuture.delayedExecutor(12, TimeUnit.SECONDS).execute(() ->
            mc.execute(() -> MeteorClient.EVENT_BUS.subscribe(
                new ConsumerListener<>(RenderAfterWorldEvent.class, e -> {
                    try { check(); } catch (Throwable failure) {
                        failure.printStackTrace();
                        System.exit(1);
                    }
                }))));
    }

    private void check() throws Exception {
        if (mc.player == null) return;
        frame++;
        if (frame == 1) {
            mc.getSingleplayerServer().execute(() -> {
                var server = mc.getSingleplayerServer();
                for (String command : new String[] {
                    "gamemode creative CameraCheck", "tp CameraCheck 0 100 0 0 0",
                    "item replace entity CameraCheck armor.head with minecraft:iron_helmet",
                    "fill -12 99 -12 12 99 12 minecraft:stone",
                    "fill -3 100 -3 3 106 -3 minecraft:stone",
                    "time set noon", "weather clear"
                }) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
            });
        }
        if (frame == 100) {
            runAssertions();
            mc.player.setXRot(15);
            mc.getSingleplayerServer().execute(() -> {
                var server = mc.getSingleplayerServer();
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
                    "fill -3 100 -3 3 106 -3 minecraft:air");
            });
            System.out.println("PASS: 3rd Person+ camera assertions");
        }
        if (frame == 103 || frame == 109 || frame == 145 || frame == 163 || frame == 166 || frame == 169) {
            int sample = frame;
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
                try (image) { image.writeToFile(Path.of((sample < 160 ? "opening-" : "closing-") + sample + ".png")); }
                catch (Exception failure) { throw new RuntimeException(failure); }
            });
        }
        if (frame == 160) Modules.get().get(ThirdPersonPlus.class).toggle();
        if (frame == 175) {
            require(mc.options.getCameraType() == CameraType.FIRST_PERSON, "real-time close restores first person");
            double finishEyeDistance = mc.gameRenderer.mainCamera().position().distanceTo(mc.player.getEyePosition());
            require(finishEyeDistance < 0.02, "real-time close arrives at eye position: " + finishEyeDistance);
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
                try (image) {
                    image.writeToFile(Path.of("third-person-plus.png"));
                    Files.writeString(Path.of("third-person-plus.ok"),
                        "PASS: 1500ms eased opening, 300ms linear return, continuous reversal, "
                            + "camera height/distance/front/back/FOV, first-person isolation, collision, "
                            + "trailing/cap/teleport/perspective reset, CameraTweaks/Freecam/Zoom priority, disable restore.\n");
                    mc.stop();
                } catch (Exception failure) { throw new RuntimeException(failure); }
            });
        }
    }

    private void runAssertions() throws Exception {
        Camera camera = mc.gameRenderer.mainCamera();
        require(mc.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(net.minecraft.world.item.Items.IRON_HELMET),
            "helmet fixture is equipped");
        Method align = Camera.class.getDeclaredMethod("alignWithEntity", float.class);
        align.setAccessible(true);
        Method calculateFov = Camera.class.getDeclaredMethod("calculateFov", float.class);
        calculateFov.setAccessible(true);
        Method setPosition = Camera.class.getDeclaredMethod("setPosition", Vec3.class);
        setPosition.setAccessible(true);
        ThirdPersonPlus module = Modules.get().get(ThirdPersonPlus.class);
        require(module != null && module.title.equals("3rd Person+"), "module registration/title");
        for (CameraType initial : CameraType.values()) {
            mc.options.setCameraType(initial);
            module.toggle();
            require(mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK,
                "enable immediately switches to rear third person from " + initial);
            align.invoke(mc.gameRenderer.mainCamera(), 1f);
            Field start = ThirdPersonPlus.class.getDeclaredField("transitionStart");
            start.setAccessible(true);
            start.setLong(module, System.nanoTime() - 1_500_000_000L);
            module.prepareCamera();
            align.invoke(mc.gameRenderer.mainCamera(), 1f);
            module.toggle();
            require(mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK,
                "disable keeps third person while camera returns, initial " + initial);
            start.setLong(module, System.nanoTime() - 300_000_000L);
            align.invoke(camera, 1f);
            require(mc.options.getCameraType() == CameraType.FIRST_PERSON,
                "disable switches to first person after camera arrives, initial " + initial);
        }
        mc.player.setYRot(0);
        mc.player.setXRot(0);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        align.invoke(camera, 1f);
        Vec3 eye = camera.position();
        float nativeFov = (float) calculateFov.invoke(camera, 1f);
        module.toggle();
        module.motionCamera.set(false);
        module.clip.set(true);
        module.height.set(2.0);
        module.distance.set(6.0);
        module.fov.set(100);
        Field openingStart = ThirdPersonPlus.class.getDeclaredField("transitionStart");
        openingStart.setAccessible(true);
        align.invoke(camera, 1f);
        near(camera.position().distanceTo(eye), 0, "opening begins at eye");
        near(module.selfModelAlpha(), 0, "self model hidden at opening start");
        openingStart.setLong(module, System.nanoTime() - 300_000_000L);
        align.invoke(camera, 1f);
        require(Math.abs((eye.z - camera.position().z) / 6 - 0.83222784) < 0.03, "ease-out midpoint");
        require(Math.abs((camera.position().y - eye.y) / 2 - 0.83222784) < 0.03, "height shares easing");
        openingStart.setLong(module, System.nanoTime() - 1_500_000_000L);
        align.invoke(camera, 1f);
        near(eye.z - camera.position().z, 6, "opening completes at 1500 ms");
        setPosition.invoke(camera, eye.add(0, 0, -1.5));
        require(module.selfModelAlpha() > 0.2f && module.selfModelAlpha() < 0.4f, "self model fades near camera");
        setPosition.invoke(camera, eye);
        near(module.selfModelAlpha(), 0, "self model hidden at eye");
        align.invoke(camera, 1f);
        module.toggle();
        require(!module.isActive(), "disable immediately updates module status");
        require(mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK, "closing retains third person until arrival");
        align.invoke(camera, 1f);
        near(eye.z - camera.position().z, 6, "closing starts without snapping");
        near(camera.position().y - eye.y, 2, "closing starts at configured height");
        for (int ms : new int[] {75, 150, 225}) {
            openingStart.setLong(module, System.nanoTime() - ms * 1_000_000L);
            align.invoke(camera, 1f);
            double remaining = 1 - ms / 300.0;
            require(Math.abs((eye.z - camera.position().z) / 6 - remaining) < 0.02, "linear distance at " + ms);
            require(Math.abs((camera.position().y - eye.y) / 2 - remaining) < 0.02, "linear height at " + ms);
            require(Math.abs(module.baseFov(60) - (60 + 40 * remaining)) <= 1, "linear FOV at " + ms);
        }
        double closingDistance = eye.z - camera.position().z;
        module.toggle();
        align.invoke(camera, 1f);
        near(eye.z - camera.position().z, closingDistance, "reverse closing without positional jump");
        openingStart.setLong(module, System.nanoTime() - 1_500_000_000L);
        align.invoke(camera, 1f);
        module.toggle();
        align.invoke(camera, 1f);
        openingStart.setLong(module, System.nanoTime() - 280_000_000L);
        align.invoke(camera, 1f);
        require(mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK, "still returning at 280 ms");
        near(module.selfModelAlpha(), 0, "self model hidden near end of return");
        openingStart.setLong(module, System.nanoTime() - 300_000_000L);
        align.invoke(camera, 1f);
        require(mc.options.getCameraType() == CameraType.FIRST_PERSON, "closing completes at 300 ms");
        near(camera.position().distanceTo(eye), 0, "closing arrives at eye");
        near((float) calculateFov.invoke(camera, 1f), nativeFov, "closing restores native FOV");
        module.toggle();
        align.invoke(camera, 1f);
        openingStart.setLong(module, System.nanoTime() - 1_500_000_000L);
        align.invoke(camera, 1f);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        align.invoke(camera, 1f);
        near(camera.position().distanceTo(eye), 0, "first-person position isolation");
        near((float) calculateFov.invoke(camera, 1f), nativeFov, "first-person FOV isolation");
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        align.invoke(camera, 1f);
        near(camera.position().y - eye.y, 2, "height");
        near(camera.position().z - eye.z, -6, "back distance");
        near((float) calculateFov.invoke(camera, 1f) / nativeFov, 100.0 / mc.options.fov().get(), "custom FOV");
        mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        align.invoke(camera, 1f);
        near(camera.position().z - eye.z, 6, "front distance");

        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        CameraTweaks tweaks = Modules.get().get(CameraTweaks.class);
        tweaks.toggle();
        tweaks.distance = 15;
        align.invoke(camera, 1f);
        near(camera.position().z - eye.z, -6, "distance priority");
        module.clip.set(false);
        align.invoke(camera, 1f);
        require(Math.abs(camera.position().z - eye.z) < 4, "native collision overrides CameraTweaks clip: " + camera.position() + " eye=" + eye);
        module.distance.set(0.0);
        module.height.set(-4.0);
        align.invoke(camera, 1f);
        require(camera.position().y >= 100, "height collision with floor");
        module.distance.set(6.0);
        module.height.set(2.0);
        tweaks.toggle();
        module.clip.set(true);

        Freecam freecam = Modules.get().get(Freecam.class);
        freecam.toggle();
        require(!module.thirdPerson(), "Freecam priority");
        align.invoke(camera, 1f);
        near((float) calculateFov.invoke(camera, 1f), nativeFov, "Freecam FOV");
        freecam.toggle();
        Zoom zoom = Modules.get().get(Zoom.class);
        zoom.toggle();
        float zoomFov = (float) calculateFov.invoke(camera, 1f);
        near(zoomFov, nativeFov * 100.0 / mc.options.fov().get() / zoom.getScaling(), "Zoom composition");
        zoom.toggle();

        module.height.set(0.0);
        module.motionCamera.set(true);
        setPosition.invoke(camera, eye);
        module.updateAnchor(camera, mc.player);
        Field clock = ThirdPersonPlus.class.getDeclaredField("lastNanos");
        clock.setAccessible(true);
        clock.setLong(module, System.nanoTime() - 16_000_000);
        setPosition.invoke(camera, eye.add(1, 0, 0));
        Vec3 followed = module.updateAnchor(camera, mc.player);
        require(followed.x > eye.x && followed.x < eye.x + 1, "time-based follow");
        for (int i = 2; i <= 15; i++) {
            clock.setLong(module, System.nanoTime() - 1_000_000);
            Vec3 target = eye.add(i * 2 - 2, 0, 0);
            setPosition.invoke(camera, target);
            followed = module.updateAnchor(camera, mc.player);
            require(followed.distanceTo(target) <= 6.0001, "six-block trail cap");
        }
        Vec3 teleport = eye.add(100, 0, 0);
        setPosition.invoke(camera, teleport);
        near(module.updateAnchor(camera, mc.player).distanceTo(teleport), 0, "teleport reset");
        mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        setPosition.invoke(camera, eye);
        near(module.updateAnchor(camera, mc.player).distanceTo(eye), 0, "perspective reset");
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        module.firstPerson.set(true);
        align.invoke(camera, 1f);
        clock.setLong(module, System.nanoTime() - 16_000_000);
        mc.player.setYRot(90);
        align.invoke(camera, 1f);
        require(camera.yRot() > 0 && camera.yRot() < 90, "first-person angle easing");
        FreeLook freeLook = Modules.get().get(FreeLook.class);
        freeLook.togglePerspective.set(false);
        freeLook.toggle();
        freeLook.cameraYaw = 45;
        align.invoke(camera, 1f);
        near(camera.yRot(), 45, "FreeLook rotation priority");
        freeLook.toggle();
        module.firstPerson.set(false);
        mc.player.setYRot(0);
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        module.toggle();
        align.invoke(camera, 1f);
        openingStart.setLong(module, System.nanoTime() - 300_000_000L);
        align.invoke(camera, 1f);
        require(mc.options.getCameraType() == CameraType.FIRST_PERSON, "disable restores first-person perspective");
        near(camera.position().distanceTo(eye), 0, "disable restores position");
        module.toggle();
        module.height.set(1.0);
        module.distance.set(6.0);
        require(mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK, "re-enable restores rear third person");
    }

    private static void near(double value, double expected, String label) {
        require(Math.abs(value - expected) < 0.002, label + ": " + value + " expected " + expected);
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
