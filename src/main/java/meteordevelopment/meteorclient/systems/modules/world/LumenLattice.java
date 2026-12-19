/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.systems.modules.world;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class LumenLattice extends Module {
    private static final int TORCH_LIGHT = Blocks.TORCH.defaultBlockState().getLightEmission();
    private static final int GRID_SEARCH_RADIUS = 32;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Integer> scanRadius = sgGeneral.add(new IntSetting.Builder()
        .name("scan-radius")
        .description("Horizontal radius around you to check for dark spaces.")
        .defaultValue(8)
        .range(2, 16)
        .sliderRange(4, 12)
        .build()
    );

    private final Setting<Integer> gridSpacing = sgGeneral.add(new IntSetting.Builder()
        .name("grid-spacing")
        .description("Spacing between aligned torch positions. Smaller values provide more complete coverage.")
        .defaultValue(12)
        .range(8, 12)
        .sliderRange(8, 12)
        .build()
    );

    private final Setting<Integer> minimumLight = sgGeneral.add(new IntSetting.Builder()
        .name("minimum-light")
        .description("Place torches where block light is below this level.")
        .defaultValue(1)
        .range(1, 14)
        .sliderRange(1, 8)
        .build()
    );

    private final Setting<Integer> placeDelay = sgGeneral.add(new IntSetting.Builder()
        .name("place-delay")
        .description("Ticks to wait between torch placements.")
        .defaultValue(4)
        .range(0, 20)
        .sliderRange(0, 10)
        .build()
    );

    private final Setting<Double> placeRange = sgGeneral.add(new DoubleSetting.Builder()
        .name("place-range")
        .description("Maximum distance for placing a torch.")
        .defaultValue(4.5)
        .min(0)
        .sliderMax(6)
        .build()
    );

    private final List<BlockPos> darkCells = new ArrayList<>();
    private final List<Candidate> candidates = new ArrayList<>();
    private int timer;
    private int gridOriginX;
    private int gridOriginZ;
    private boolean gridInitialized;
    private Level gridLevel;

    public LumenLattice() {
        super(Categories.World, "lumen-lattice", "Places torches in a tidy grid to fill nearby dark areas.");
    }

    @Override
    public void onDeactivate() {
        timer = 0;
        darkCells.clear();
        candidates.clear();
    }

    @EventHandler
    private void onTickPre(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;
        if (gridLevel != mc.level) {
            gridLevel = mc.level;
            gridInitialized = false;
        }
        if (timer++ < placeDelay.get()) return;
        timer = 0;

        FindItemResult torch = InvUtils.findInHotbar(Blocks.TORCH.asItem());
        if (!torch.found()) {
            error("No torches found in your hotbar.");
            toggle();
            return;
        }

        findDarkCells();
        if (darkCells.isEmpty()) return;

        findCandidates();
        Candidate best = candidates.stream()
            .max(Comparator.comparingInt(Candidate::coverage)
                .thenComparingDouble(candidate -> -mc.player.distanceToSqr(candidate.pos.getX() + 0.5, candidate.pos.getY() + 0.5, candidate.pos.getZ() + 0.5)))
            .orElse(null);

        if (best != null && best.coverage > 0) BlockUtils.place(best.pos, torch, true, -50, false);
    }

    private void findDarkCells() {
        darkCells.clear();
        BlockPos origin = mc.player.blockPosition();
        int radius = scanRadius.get();

        for (int y = origin.getY() - 2; y <= origin.getY() + 2; y++) {
            for (int x = origin.getX() - radius; x <= origin.getX() + radius; x++) {
                for (int z = origin.getZ() - radius; z <= origin.getZ() + radius; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!mc.level.getBlockState(pos).isAir()) continue;
                    if (mc.level.getBrightness(LightLayer.BLOCK, pos) >= minimumLight.get()) continue;
                    darkCells.add(pos);
                }
            }
        }
    }

    private void findCandidates() {
        candidates.clear();
        BlockPos origin = mc.player.blockPosition();
        if (!gridInitialized) initializeGrid(origin);
        if (!gridInitialized) return;

        int radius = scanRadius.get();
        int spacing = gridSpacing.get();
        int lightRadius = TORCH_LIGHT - minimumLight.get();
        int minX = gridOriginX + Math.floorDiv(origin.getX() - radius - gridOriginX, spacing) * spacing;
        int maxX = gridOriginX + Math.floorDiv(origin.getX() + radius - gridOriginX, spacing) * spacing;
        int minZ = gridOriginZ + Math.floorDiv(origin.getZ() - radius - gridOriginZ, spacing) * spacing;
        int maxZ = gridOriginZ + Math.floorDiv(origin.getZ() + radius - gridOriginZ, spacing) * spacing;

        for (int y = origin.getY() - 2; y <= origin.getY() + 2; y++) {
            for (int x = minX; x <= maxX; x += spacing) {
                for (int z = minZ; z <= maxZ; z += spacing) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!mc.level.getBlockState(pos.below()).isFaceSturdy(mc.level, pos.below(), Direction.UP)) continue;
                    if (!BlockUtils.canPlace(pos) || !PlayerUtils.isWithin(Vec3.atCenterOf(pos), placeRange.get())) continue;

                    int coverage = 0;
                    for (BlockPos dark : darkCells) {
                        int distance = Math.abs(dark.getX() - x) + Math.abs(dark.getY() - y) + Math.abs(dark.getZ() - z);
                        if (distance <= lightRadius) coverage++;
                    }
                    if (coverage > 0) candidates.add(new Candidate(pos, coverage));
                }
            }
        }
    }

    private void initializeGrid(BlockPos origin) {
        GridPhase phase = findExistingGridPhase(origin);
        if (phase != null) {
            gridOriginX = phase.x;
            gridOriginZ = phase.z;
            gridInitialized = true;
            return;
        }

        // No nearby torch pattern was found. Start a new grid at the nearest placeable floor position.
        int reach = (int) Math.ceil(placeRange.get());
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;

        for (int y = origin.getY() - 2; y <= origin.getY() + 2; y++) {
            for (int x = origin.getX() - reach; x <= origin.getX() + reach; x++) {
                for (int z = origin.getZ() - reach; z <= origin.getZ() + reach; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!mc.level.getBlockState(pos.below()).isFaceSturdy(mc.level, pos.below(), Direction.UP)) continue;
                    if (!BlockUtils.canPlace(pos) || !PlayerUtils.isWithin(Vec3.atCenterOf(pos), placeRange.get())) continue;

                    double distance = mc.player.distanceToSqr(x + 0.5, y + 0.5, z + 0.5);
                    if (distance < bestDistance) {
                        best = pos;
                        bestDistance = distance;
                    }
                }
            }
        }

        if (best != null) {
            gridOriginX = best.getX();
            gridOriginZ = best.getZ();
            gridInitialized = true;
        }
    }

    private GridPhase findExistingGridPhase(BlockPos origin) {
        int spacing = gridSpacing.get();
        int minBlockX = origin.getX() - GRID_SEARCH_RADIUS;
        int maxBlockX = origin.getX() + GRID_SEARCH_RADIUS;
        int minBlockZ = origin.getZ() - GRID_SEARCH_RADIUS;
        int maxBlockZ = origin.getZ() + GRID_SEARCH_RADIUS;
        int minChunkX = Math.floorDiv(minBlockX, 16);
        int maxChunkX = Math.floorDiv(maxBlockX, 16);
        int minChunkZ = Math.floorDiv(minBlockZ, 16);
        int maxChunkZ = Math.floorDiv(maxBlockZ, 16);
        Map<Long, GridPhase> phases = new HashMap<>();

        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                if (!mc.level.getChunkSource().hasChunk(chunkX, chunkZ)) continue;

                int startX = Math.max(minBlockX, chunkX * 16);
                int endX = Math.min(maxBlockX, chunkX * 16 + 15);
                int startZ = Math.max(minBlockZ, chunkZ * 16);
                int endZ = Math.min(maxBlockZ, chunkZ * 16 + 15);

                for (int y = origin.getY() - 2; y <= origin.getY() + 2; y++) {
                    for (int x = startX; x <= endX; x++) {
                        for (int z = startZ; z <= endZ; z++) {
                            BlockPos pos = new BlockPos(x, y, z);
                            if (!mc.level.getBlockState(pos).is(Blocks.TORCH)) continue;
                            if (!mc.level.getBlockState(pos.below()).isFaceSturdy(mc.level, pos.below(), Direction.UP)) continue;

                            int phaseX = Math.floorMod(x, spacing);
                            int phaseZ = Math.floorMod(z, spacing);
                            long key = ((long) phaseX << 32) | (phaseZ & 0xffffffffL);
                            GridPhase phase = phases.computeIfAbsent(key, ignored -> new GridPhase(phaseX, phaseZ));
                            phase.count++;
                            phase.distance = Math.min(phase.distance, mc.player.distanceToSqr(x + 0.5, y + 0.5, z + 0.5));
                        }
                    }
                }
            }
        }

        return phases.values().stream()
            .max(Comparator.comparingInt((GridPhase phase) -> phase.count)
                .thenComparingDouble(phase -> -phase.distance))
            .orElse(null);
    }

    private record Candidate(BlockPos pos, int coverage) {
    }

    private static class GridPhase {
        private final int x;
        private final int z;
        private int count;
        private double distance = Double.MAX_VALUE;

        private GridPhase(int x, int z) {
            this.x = x;
            this.z = z;
        }
    }
}
