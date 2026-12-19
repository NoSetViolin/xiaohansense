/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.systems.modules.world;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

public class TunnelDigger extends Module {
    private final Setting<Integer> left = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("left")
        .description("How many blocks to clear to the left of the tunnel.")
        .defaultValue(3)
        .range(0, 8)
        .sliderRange(0, 8)
        .build()
    );

    private final Setting<Integer> right = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("right")
        .description("How many blocks to clear to the right of the tunnel.")
        .defaultValue(3)
        .range(0, 8)
        .sliderRange(0, 8)
        .build()
    );

    private final Setting<Integer> height = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("height")
        .description("How many blocks to clear upward from your feet.")
        .defaultValue(4)
        .range(1, 8)
        .sliderRange(1, 8)
        .build()
    );

    private final Setting<SettingColor> outlineColor = settings.getDefaultGroup().add(new ColorSetting.Builder()
        .name("outline-color")
        .description("Color of the glowing tunnel range outline.")
        .defaultValue(new SettingColor(100, 220, 255, 220))
        .build()
    );

    private boolean mining;

    public TunnelDigger() {
        super(Categories.World, "tunnel-digger", "Automatically clears a tunnel in front of you and preserves its floor.");
    }

    @Override
    public void onDeactivate() {
        restoreSlot();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || mc.gui.screen() != null) {
            restoreSlot();
            return;
        }

        Direction forward = mc.player.getDirection();
        Direction leftDirection = forward.getCounterClockWise();
        BlockPos feet = mc.player.blockPosition();

        // Clear one block ahead per tick, starting near the center and the floor.
        for (int y = 0; y < height.get(); y++) {
            int maxSide = Math.max(left.get(), right.get());
            for (int distance = 0; distance <= maxSide; distance++) {
                if (distance <= right.get() && tryMine(rangeBlock(feet, forward, leftDirection, -distance, y))) return;
                if (distance > 0 && distance <= left.get() && tryMine(rangeBlock(feet, forward, leftDirection, distance, y))) return;
            }
        }

        restoreSlot();
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.player == null || mc.level == null || mc.gui.screen() != null) return;

        Direction forward = mc.player.getDirection();
        Direction leftDirection = forward.getCounterClockWise();
        BlockPos feet = mc.player.blockPosition();

        BlockPos first = rangeBlock(feet, forward, leftDirection, -right.get(), 0);
        BlockPos second = rangeBlock(feet, forward, leftDirection, left.get(), 0);
        double minX = Math.min(first.getX(), second.getX());
        double minZ = Math.min(first.getZ(), second.getZ());
        double maxX = Math.max(first.getX(), second.getX()) + 1;
        double maxZ = Math.max(first.getZ(), second.getZ()) + 1;
        double minY = feet.getY();
        double maxY = minY + height.get();
        Color color = outlineColor.get();
        event.renderer.boxLines(minX - 0.035, minY - 0.035, minZ - 0.035,
            maxX + 0.035, maxY + 0.035, maxZ + 0.035, color.copy().a(35), 0);
        event.renderer.boxLines(minX - 0.018, minY - 0.018, minZ - 0.018,
            maxX + 0.018, maxY + 0.018, maxZ + 0.018, color.copy().a(85), 0);
        event.renderer.boxLines(minX, minY, minZ, maxX, maxY, maxZ, color, 0);
    }

    private BlockPos rangeBlock(BlockPos feet, Direction forward, Direction leftDirection, int side, int y) {
        return feet.relative(forward).relative(leftDirection, side).above(y);
    }

    private boolean tryMine(BlockPos pos) {
        if (!PlayerUtils.isWithinReach(pos)) return false;
        BlockState state = mc.level.getBlockState(pos);
        if (!BlockUtils.canBreak(pos, state)) return false;

        FindItemResult tool = InvUtils.findFastestTool(state);
        if (!tool.found()) return false;

        int selectedSlot = mc.player.getInventory().getSelectedSlot();
        if (tool.slot() != selectedSlot) InvUtils.swap(tool.slot(), true);
        mining = true;
        BlockUtils.breakBlock(pos, true);
        return true;
    }

    private void restoreSlot() {
        if (!mining) return;
        InvUtils.swapBack();
        mining = false;
    }
}
