/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.widgets.input;

import meteordevelopment.meteorclient.renderer.Fonts;
import meteordevelopment.meteorclient.renderer.text.FontFace;
import meteordevelopment.meteorclient.renderer.text.FontInfo;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.misc.MyPotion;
import meteordevelopment.meteorclient.utils.misc.Names;
import meteordevelopment.meteorclient.utils.network.PacketUtils;
import meteordevelopment.meteorclient.utils.render.DisplayItemUtils;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import static meteordevelopment.meteorclient.MeteorClient.mc;
import static meteordevelopment.meteorclient.gui.widgets.input.RegistrySelection.*;

/** Bind each setting to a source of choices without coupling the dropdown to a module. */
public final class SettingSelectors {
    private SettingSelectors() {}

    public static RegistrySelection<Block> block(BlockSetting setting) {
        return single(setting, () -> BuiltInRegistries.BLOCK, Names::get)
            .filter(block -> block != Blocks.AIR && visibleBlock(block, setting.filter))
            .id(BuiltInRegistries.BLOCK::getKey).icon(DisplayItemUtils::toStack);
    }

    private static boolean visibleBlock(Block block, Predicate<Block> filter) {
        return !BuiltInRegistries.BLOCK.getKey(block).getPath().endsWith("_wall_banner")
            && (filter == null ? block != Blocks.AIR : filter.test(block));
    }

    public static RegistrySelection<Block> blocks(BlockListSetting setting) {
        var blocks = BuiltInRegistries.BLOCK;
        return multiple(setting, () -> blocks, Names::get)
            .filter(block -> visibleBlock(block, setting.filter))
            .id(blocks::getKey).icon(DisplayItemUtils::toStack).paired(block -> {
                var id = blocks.getKey(block);
                if (!id.getPath().endsWith("_banner")) return null;
                return blocks.getOptional(id.withPath(path -> path.replaceFirst("_banner$", "_wall_banner"))).orElse(null);
            });
    }

    public static RegistrySelection<Item> item(ItemSetting setting) {
        return single(setting, () -> BuiltInRegistries.ITEM, Names::get)
            .filter(item -> item != Items.AIR && (setting.filter == null || setting.filter.test(item)))
            .id(BuiltInRegistries.ITEM::getKey).icon(DisplayItemUtils::toStack);
    }

    public static RegistrySelection<Item> items(ItemListSetting setting) {
        return multiple(setting, () -> BuiltInRegistries.ITEM, Names::get)
            .filter(item -> item != Items.AIR && (setting.get().contains(item) || setting.filter == null || setting.filter.test(item)))
            .id(BuiltInRegistries.ITEM::getKey).icon(DisplayItemUtils::toStack);
    }

    public static RegistrySelection<EntityType<?>> entities(EntityTypeListSetting setting) {
        return multiple(setting, () -> BuiltInRegistries.ENTITY_TYPE, Names::get)
            .filter(setting.filter).id(BuiltInRegistries.ENTITY_TYPE::getKey).icon(SettingSelectors::entityIcon)
            .group(type -> switch (type.getCategory()) {
                case CREATURE -> "Animals";
                case WATER_AMBIENT, WATER_CREATURE, UNDERGROUND_WATER_CREATURE, AXOLOTLS -> "Water Animals";
                case MONSTER -> "Monsters";
                case AMBIENT -> "Ambient";
                case MISC -> "Misc";
            }, List.of("Animals", "Water Animals", "Monsters", "Ambient", "Misc"));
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

    public static RegistrySelection<?> modules(ModuleListSetting setting) {
        return multiple(setting, () -> Modules.get().getAll(), module -> module.title)
            .aliases(module -> module.aliases);
    }

    public static RegistrySelection<?> packets(PacketListSetting setting) {
        return multiple(setting, PacketUtils::getPackets, packet -> packet.id().getPath())
            .filter(setting.filter).aliases(packet -> new String[] { packet.toString() });
    }

    public static RegistrySelection<?> particles(ParticleTypeListSetting setting) {
        return multiple(setting, () -> BuiltInRegistries.PARTICLE_TYPE, Names::get).id(BuiltInRegistries.PARTICLE_TYPE::getKey);
    }

    public static RegistrySelection<?> sounds(SoundEventListSetting setting) {
        return multiple(setting, () -> BuiltInRegistries.SOUND_EVENT, sound -> sound.location().getPath())
            .aliases(sound -> new String[] { sound.location().toString(), I18n.get("subtitles." + sound.location().getPath()) });
    }

    public static RegistrySelection<?> menus(ScreenHandlerListSetting setting) {
        return multiple(setting, () -> BuiltInRegistries.MENU, type -> BuiltInRegistries.MENU.getKey(type).toString());
    }

    public static RegistrySelection<?> storage(StorageBlockListSetting setting) {
        return multiple(setting, () -> StorageBlockListSetting.REGISTRY, type -> Names.get(storageItem(type)))
            .id(BuiltInRegistries.BLOCK_ENTITY_TYPE::getKey).icon(type -> DisplayItemUtils.toStack(storageItem(type)));
    }

    private static Item storageItem(BlockEntityType<?> type) {
        return BuiltInRegistries.ITEM.getOptional(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type)).orElse(Items.BARRIER);
    }

    public static RegistrySelection<?> effects(StatusEffectListSetting setting) {
        return multiple(setting, () -> BuiltInRegistries.MOB_EFFECT, Names::get)
            .id(BuiltInRegistries.MOB_EFFECT::getKey).icon(SettingSelectors::effectIcon);
    }

    public static RegistrySelection<MobEffect> amplifiers(StatusEffectAmplifierMapSetting setting) {
        return levels(() -> setting.get().keySet().stream().sorted(Comparator.comparing(Names::get)).toList(),
            (MobEffect effect) -> Names.get(effect), effect -> setting.get().getInt(effect), (effect, level) -> {
                if (setting.get().put(effect, level) != level) setting.onChanged();
            }).id(BuiltInRegistries.MOB_EFFECT::getKey).icon(SettingSelectors::effectIcon);
    }

    private static ItemStack effectIcon(MobEffect effect) {
        ItemStack stack = DisplayItemUtils.toStack(Items.POTION);
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(effect.getColor()),
            List.of(), Optional.empty()));
        return stack;
    }

    public static RegistrySelection<MyPotion> potions(PotionSetting setting) {
        return single(setting, () -> List.of(MyPotion.values()), SettingSelectors::potionName)
            .icon(value -> value.potion.get()).aliases(value -> new String[] { value.name() });
    }

    private static String potionName(MyPotion value) {
        var potion = value.type.value();
        String name = I18n.get("item.minecraft.potion.effect." + potion.name());
        var effect = potion.getEffects().getFirst();
        if (effect.getAmplifier() > 0) name += " " + I18n.get("potion.potency." + effect.getAmplifier());
        int seconds = effect.getDuration() / 20;
        return seconds == 0 ? name : name + " (" + seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60 + ")";
    }

    public static RegistrySelection<FontFace> fonts(FontFaceSetting setting) {
        return single(setting, () -> {
            List<FontFace> faces = new ArrayList<>();
            for (var family : Fonts.FONT_FAMILIES) {
                for (var type : FontInfo.Type.values()) {
                    FontFace face = family.get(type);
                    if (face != null) faces.add(face);
                }
            }
            return faces;
        }, FontFace::toString);
    }

    public static RegistrySelection<ResourceKey<Enchantment>> enchantments(EnchantmentListSetting setting) {
        return multiple(setting, () -> {
            var keys = new LinkedHashSet<>(setting.get());
            HolderLookup.Provider lookup = mc.getConnection() == null
                ? VanillaRegistries.createWorldLookup() : mc.getConnection().registryAccess();
            lookup.lookup(Registries.ENCHANTMENT).ifPresent(registry -> registry.listElementIds().forEach(keys::add));
            return keys;
        }, Names::get).id(ResourceKey::identifier).manual(query -> {
            Identifier id = Identifier.tryParse(query);
            return id == null || id.getPath().isEmpty() ? null : ResourceKey.create(Registries.ENCHANTMENT, id);
        });
    }
}
