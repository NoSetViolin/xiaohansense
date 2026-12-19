/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.widgets.input;

import meteordevelopment.meteorclient.gui.screens.settings.base.SortingHelper;
import meteordevelopment.meteorclient.settings.BlockListSetting;
import meteordevelopment.meteorclient.settings.EntityTypeListSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.utils.misc.Names;
import meteordevelopment.meteorclient.utils.render.DisplayItemUtils;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Registry-specific rules shared by the collapsed summary and the two selection columns. */
record RegistrySelection<T>(Setting<? extends Collection<T>> setting, Registry<T> registry, Predicate<T> include,
                            Function<T, String> name, Function<T, ItemStack> icon, Function<T, String> group,
                            Function<T, T> paired) {
    static RegistrySelection<Block> blocks(BlockListSetting setting) {
        var blocks = BuiltInRegistries.BLOCK;
        return new RegistrySelection<>(setting, blocks, block -> !blocks.getKey(block).getPath().endsWith("_wall_banner")
            && (setting.filter == null ? block != Blocks.AIR : setting.filter.test(block)), Names::get,
            DisplayItemUtils::toStack, _ -> "", block -> {
                var id = blocks.getKey(block);
                if (!id.getPath().endsWith("_banner")) return null;
                return blocks.getOptional(id.withPath(path -> path.replaceFirst("_banner$", "_wall_banner"))).orElse(null);
            });
    }

    static RegistrySelection<EntityType<?>> entities(EntityTypeListSetting setting) {
        return new RegistrySelection<>(setting, BuiltInRegistries.ENTITY_TYPE,
            type -> setting.filter == null || setting.filter.test(type), Names::get, RegistrySelection::entityIcon,
            type -> switch (type.getCategory()) {
                case CREATURE -> "Animals";
                case WATER_AMBIENT, WATER_CREATURE, UNDERGROUND_WATER_CREATURE, AXOLOTLS -> "Water Animals";
                case MONSTER -> "Monsters";
                case AMBIENT -> "Ambient";
                case MISC -> "Misc";
            }, _ -> null);
    }

    private static ItemStack entityIcon(EntityType<?> type) {
        if (type == EntityTypes.PLAYER) return DisplayItemUtils.toStack(Items.PLAYER_HEAD);
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        var items = BuiltInRegistries.ITEM;
        // Item components may not have been bound yet on the title screen.
        var item = items.getOptional(id.withSuffix("_spawn_egg")).or(() -> items.getOptional(id));
        if (item.isPresent()) return DisplayItemUtils.toStack(item.get());
        if (mc.level != null) {
            var egg = SpawnEggItem.byId(type);
            if (egg.isPresent()) return DisplayItemUtils.toStack(egg.get().value());
        }
        return DisplayItemUtils.toStack(Items.EGG);
    }

    List<T> matches(String query) {
        List<T> result = new ArrayList<>();
        SortingHelper.sort(registry, include, value -> new String[] { name.apply(value), registry.getKey(value).toString() }, query)
            .forEach(result::add);
        if (query.isBlank()) result.sort(Comparator.comparingInt(value -> switch (group.apply(value)) {
            case "Animals" -> 0;
            case "Water Animals" -> 1;
            case "Monsters" -> 2;
            case "Ambient" -> 3;
            default -> 4;
        }));
        return result;
    }

    void transfer(List<T> values, boolean select) {
        var current = setting.get();
        var changed = new LinkedHashSet<T>();
        for (T value : values) {
            changed.add(value);
            T companion = paired.apply(value);
            if (companion != null) changed.add(companion);
        }
        if (select) {
            changed.removeAll(current);
            if (changed.isEmpty()) return;
            current.addAll(changed);
        } else if (!current.removeAll(changed)) return;
        setting.onChanged();
    }
}
