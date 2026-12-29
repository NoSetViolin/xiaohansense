/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.widgets.input;

import meteordevelopment.meteorclient.gui.screens.settings.base.SortingHelper;
import meteordevelopment.meteorclient.settings.Setting;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.*;

/** Data and behavior for a searchable selector. Read settings lazily because reset can replace the collection. */
public final class RegistrySelection<T> {
    private final Supplier<? extends Iterable<T>> source;
    final Function<T, String> name;
    private Function<T, String[]> aliases;
    Predicate<T> include = _ -> true;
    Function<T, ItemStack> icon;
    Function<T, String> group = _ -> "";
    private List<String> groupOrder = List.of();
    private Function<T, T> paired;
    Function<String, T> manual;
    Setting<T> single;
    Setting<? extends Collection<T>> multiple;
    ToIntFunction<T> level;
    ObjIntConsumer<T> setLevel;

    private RegistrySelection(Supplier<? extends Iterable<T>> source, Function<T, String> name) {
        this.source = source;
        this.name = name;
    }

    public static <T> RegistrySelection<T> single(Setting<T> setting, Supplier<? extends Iterable<T>> source, Function<T, String> name) {
        var model = new RegistrySelection<T>(source, name);
        model.single = setting;
        return model;
    }

    public static <T> RegistrySelection<T> multiple(Setting<? extends Collection<T>> setting, Supplier<? extends Iterable<T>> source, Function<T, String> name) {
        var model = new RegistrySelection<T>(source, name);
        model.multiple = setting;
        return model;
    }

    static <T> RegistrySelection<T> levels(Supplier<? extends Iterable<T>> source, Function<T, String> name,
                                           ToIntFunction<T> level, ObjIntConsumer<T> setLevel) {
        var model = new RegistrySelection<T>(source, name);
        model.level = level;
        model.setLevel = setLevel;
        return model;
    }

    public RegistrySelection<T> filter(Predicate<T> include) {
        if (include != null) this.include = include;
        return this;
    }

    public RegistrySelection<T> icon(Function<T, ItemStack> icon) {
        this.icon = icon;
        return this;
    }

    public RegistrySelection<T> aliases(Function<T, String[]> aliases) {
        this.aliases = aliases;
        return this;
    }

    public RegistrySelection<T> id(Function<T, Identifier> id) {
        return aliases(value -> new String[] { id.apply(value).toString() });
    }

    RegistrySelection<T> group(Function<T, String> group, List<String> order) {
        this.group = group;
        groupOrder = order;
        return this;
    }

    RegistrySelection<T> paired(Function<T, T> paired) {
        this.paired = paired;
        return this;
    }

    RegistrySelection<T> manual(Function<String, T> manual) {
        this.manual = manual;
        return this;
    }

    boolean showInSummary(T value) {
        // Avoid running world-dependent filters every frame. Paired wall banners share a single row.
        return paired == null || include.test(value);
    }

    private String[] searchNames(T value) {
        if (aliases == null) return new String[] { name.apply(value) };
        String[] extra = aliases.apply(value);
        String[] names = Arrays.copyOf(extra, extra.length + 1);
        names[extra.length] = name.apply(value);
        return names;
    }

    List<T> matches(Iterable<T> choices, String query) {
        List<T> result = new ArrayList<>();
        SortingHelper.sort(choices, include, this::searchNames, query).forEach(result::add);
        if (query.isBlank() && !groupOrder.isEmpty()) result.sort(Comparator.comparingInt(value -> groupOrder.indexOf(group.apply(value))));
        return result;
    }

    Iterable<T> choices() {
        return source.get();
    }

    void transfer(List<T> values, boolean select) {
        var current = multiple.get();
        var changed = new LinkedHashSet<T>();
        for (T value : values) {
            changed.add(value);
            T companion = paired == null ? null : paired.apply(value);
            if (companion != null) changed.add(companion);
        }
        if (select) {
            changed.removeAll(current);
            if (changed.isEmpty()) return;
            current.addAll(changed);
        } else if (!current.removeAll(changed)) return;
        multiple.onChanged();
    }
}
