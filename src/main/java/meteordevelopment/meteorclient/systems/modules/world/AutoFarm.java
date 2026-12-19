/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.systems.modules.world;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BeetrootBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarrotBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.PotatoBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

public class AutoFarm extends Module {
    private final Setting<Double> range = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("range")
        .description("Maximum distance to harvest and replant crops.")
        .defaultValue(5)
        .min(1)
        .max(6)
        .sliderMin(1)
        .sliderMax(6)
        .build()
    );

    private final Setting<Boolean> replant = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("replant")
        .description("Replants crops at positions harvested while this module is active.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> plantHeldSeeds = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("plant-held-seeds")
        .description("Plants the selected crop on an empty valid planting surface.")
        .defaultValue(true)
        .build()
    );

    private final Setting<PlantSelection> plant = settings.getDefaultGroup().add(new EnumSetting.Builder<PlantSelection>()
        .name("plant")
        .description("Crop to plant on empty farmland. Follow hand uses the crop held in either hand.")
        .defaultValue(PlantSelection.FollowHand)
        .build()
    );

    private final Setting<Integer> speed = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("speed")
        .description("Maximum planting and harvesting actions per second.")
        .defaultValue(4)
        .range(1, 20)
        .sliderRange(1, 20)
        .build()
    );

    private final Map<BlockPos, Crop> harvested = new HashMap<>();
    private int actionProgress;
    private BlockPos miningTarget;

    public AutoFarm() {
        super(Categories.World, "auto-farm", "Automatically harvests mature crops and replants them.");
    }

    @Override
    public void onActivate() {
        harvested.clear();
        actionProgress = 20 - speed.get();
        miningTarget = null;
    }

    @Override
    public void onDeactivate() {
        harvested.clear();
        actionProgress = 0;
        miningTarget = null;
        InvUtils.swapBack();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null) return;
        if (miningTarget != null) {
            BlockState state = mc.level.getBlockState(miningTarget);
            Crop crop = cropAt(miningTarget, state);
            if (crop != null && isMature(state, crop)) {
                BlockUtils.breakBlock(miningTarget, true);
                return;
            }
            miningTarget = null;
        }
        actionProgress += speed.get();
        if (actionProgress < 20) {
            return;
        }
        actionProgress -= 20;

        Vec3 eyes = mc.player.getEyePosition();
        double rangeSq = range.get() * range.get();
        int blockRange = (int) Math.ceil(range.get());
        BlockPos origin = BlockPos.containing(eyes);
        BlockPos nearestReplant = null;
        Crop replantCrop = null;
        BlockPos nearestEmptyFarmland = null;
        Crop selectedCrop = getSelectedCrop();
        BlockPos nearestHarvest = null;
        boolean harvestByInteraction = false;

        for (int x = -blockRange; x <= blockRange; x++) {
            for (int y = -blockRange; y <= blockRange; y++) {
                for (int z = -blockRange; z <= blockRange; z++) {
                    BlockPos pos = origin.offset(x, y, z);
                    double distance = pos.distToCenterSqr(eyes);
                    if (distance > rangeSq || !PlayerUtils.isWithinReach(pos)) continue;

                    BlockState state = mc.level.getBlockState(pos);
                    Crop crop = cropAt(pos, state);
                    if (crop != null) harvested.put(pos.immutable(), crop);

                    if (state.canBeReplaced()) {
                        if (plantHeldSeeds.get() && selectedCrop != null && hasPlantingSurface(pos, selectedCrop)
                            && (nearestEmptyFarmland == null || distance < nearestEmptyFarmland.distToCenterSqr(eyes))) {
                            nearestEmptyFarmland = pos.immutable();
                        }

                        if (replant.get()) {
                            Crop known = harvested.get(pos);
                            if (known != null && hasPlantingSurface(pos, known)
                                && (nearestReplant == null || distance < nearestReplant.distToCenterSqr(eyes))) {
                                nearestReplant = pos.immutable();
                                replantCrop = known;
                            }
                        }
                    }

                    if (crop == null || !isMature(state, crop)) continue;
                    if (nearestHarvest == null || distance < nearestHarvest.distToCenterSqr(eyes)) {
                        nearestHarvest = pos.immutable();
                        harvestByInteraction = crop == Crop.BERRIES;
                    }
                }
            }
        }

        if (nearestEmptyFarmland != null && tryPlant(nearestEmptyFarmland, selectedCrop)) return;

        // Replanting comes first so a newly harvested spot can be replanted on a later tick.
        if (nearestReplant != null && tryPlant(nearestReplant, replantCrop)) return;
        if (nearestHarvest == null) return;

        if (harvestByInteraction) {
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(nearestHarvest), Direction.UP, nearestHarvest, false);
            BlockUtils.interact(hit, InteractionHand.MAIN_HAND, true);
        } else {
            miningTarget = nearestHarvest;
            BlockUtils.breakBlock(nearestHarvest, true);
        }
    }

    private boolean tryPlant(BlockPos pos, Crop crop) {
        FindItemResult seed = InvUtils.findInHotbar(crop.seed);
        boolean pulledFromInventory = false;
        if (!seed.found()) {
            FindItemResult inventorySeed = InvUtils.find(crop.seed);
            if (!inventorySeed.isMain() || !mc.player.containerMenu.getCarried().isEmpty()) return false;

            int selectedSlot = mc.player.getInventory().getSelectedSlot();
            InvUtils.quickSwap().from(inventorySeed.slot()).toHotbar(selectedSlot);
            seed = new FindItemResult(selectedSlot, inventorySeed.count());
            pulledFromInventory = true;
        }

        if (seed.isOffhand()) {
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0, 0.5, 0), Direction.UP, pos.below(), false);
            BlockUtils.interact(hit, InteractionHand.OFF_HAND, true);
        } else if (pulledFromInventory) {
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0, 0.5, 0), Direction.UP, pos.below(), false);
            BlockUtils.interact(hit, InteractionHand.MAIN_HAND, true);
        } else {
            InvUtils.swap(seed.slot(), true);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0, 0.5, 0), Direction.UP, pos.below(), false);
            BlockUtils.interact(hit, InteractionHand.MAIN_HAND, true);
            InvUtils.swapBack();
        }
        harvested.remove(pos);
        return true;
    }

    private Crop cropAt(BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof CarrotBlock) return Crop.CARROTS;
        if (state.getBlock() instanceof PotatoBlock) return Crop.POTATOES;
        if (state.getBlock() instanceof BeetrootBlock) return Crop.BEETROOTS;
        if (state.is(Blocks.WHEAT)) return Crop.WHEAT;
        if (state.is(Blocks.NETHER_WART)) return Crop.NETHER_WART;
        if (state.getBlock() instanceof SweetBerryBushBlock) return Crop.BERRIES;
        return null;
    }

    private Crop getHeldCrop() {
        Crop mainHandCrop = Crop.fromSeed(mc.player.getMainHandItem().getItem());
        if (mainHandCrop != null) return mainHandCrop;
        return Crop.fromSeed(mc.player.getOffhandItem().getItem());
    }

    private Crop getSelectedCrop() {
        return plant.get() == PlantSelection.FollowHand ? getHeldCrop() : plant.get().crop;
    }

    private boolean isMature(BlockState state, Crop crop) {
        if (crop == Crop.BERRIES) return state.getValue(SweetBerryBushBlock.AGE) >= 2;
        if (crop == Crop.NETHER_WART) return state.getValue(BlockStateProperties.AGE_3) == 3;
        return state.getBlock() instanceof CropBlock block && block.isMaxAge(state);
    }

    private boolean hasPlantingSurface(BlockPos pos, Crop crop) {
        BlockState surface = mc.level.getBlockState(pos.below());
        if (crop == Crop.NETHER_WART) return surface.is(Blocks.SOUL_SAND);
        if (crop == Crop.BERRIES) return surface.is(BlockTags.DIRT);
        return surface.is(BlockTags.SUPPORTS_CROPS);
    }

    private enum Crop {
        WHEAT(Items.WHEAT_SEEDS),
        CARROTS(Items.CARROT),
        POTATOES(Items.POTATO),
        BEETROOTS(Items.BEETROOT_SEEDS),
        NETHER_WART(Items.NETHER_WART),
        BERRIES(Items.SWEET_BERRIES);

        private final Item seed;

        private static Crop fromSeed(Item item) {
            for (Crop crop : values()) {
                if (crop.seed == item) return crop;
            }
            return null;
        }

        Crop(Item seed) {
            this.seed = seed;
        }
    }

    private enum PlantSelection {
        FollowHand(null, "Follow hand"),
        Wheat(Crop.WHEAT, "Wheat seeds"),
        Carrots(Crop.CARROTS, "Carrots"),
        Potatoes(Crop.POTATOES, "Potatoes"),
        Beetroots(Crop.BEETROOTS, "Beetroot seeds"),
        NetherWart(Crop.NETHER_WART, "Nether wart"),
        SweetBerries(Crop.BERRIES, "Sweet berries");

        private final Crop crop;
        private final String label;

        PlantSelection(Crop crop, String label) {
            this.crop = crop;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
