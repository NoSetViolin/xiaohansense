/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.commands.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import meteordevelopment.meteorclient.commands.Command;
import meteordevelopment.meteorclient.commands.arguments.ProfileArgumentType;
import meteordevelopment.meteorclient.systems.profiles.Profile;
import meteordevelopment.meteorclient.systems.profiles.Profiles;
import net.minecraft.commands.suggestions.SuggestionContext;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class ProfilesCommand extends Command {

    public ProfilesCommand() {
        super("profiles", "Loads and saves profiles.");
    }

    @Override
    public void build(LiteralArgumentBuilder<SuggestionContext> builder) {
        builder.then(literal("load").then(argument("profile", ProfileArgumentType.create()).executes(context -> {
            Profile profile = ProfileArgumentType.get(context);

            if (profile != null) {
                Profiles.get().selectAsync(profile).whenComplete((loaded, error) -> mc.execute(() -> {
                    if (error == null && Boolean.TRUE.equals(loaded)) info("Loaded profile (highlight)%s(default).", profile.getName());
                    else error("Could not load profile (highlight)%s(default).", profile.getName());
                }));
            }

            return SINGLE_SUCCESS;
        })));

        builder.then(literal("save").then(argument("profile", ProfileArgumentType.create()).executes(context -> {
            Profile profile = ProfileArgumentType.get(context);

            if (profile != null) {
                Profiles.get().saveProfileAsync(profile).whenComplete((saved, error) -> mc.execute(() -> {
                    if (error == null && Boolean.TRUE.equals(saved)) info("Saved profile (highlight)%s(default).", profile.getName());
                    else error("Could not save profile (highlight)%s(default).", profile.getName());
                }));
            }

            return SINGLE_SUCCESS;
        })));

        builder.then(literal("delete").then(argument("profile", ProfileArgumentType.create()).executes(context -> {
            Profile profile = ProfileArgumentType.get(context);

            if (profile != null) {
                Profiles.get().removeAsync(profile).whenComplete((removed, error) -> mc.execute(() -> {
                    if (error == null && Boolean.TRUE.equals(removed)) info("Deleted profile (highlight)%s(default).", profile.getName());
                    else error("Could not delete profile (highlight)%s(default).", profile.getName());
                }));
            }

            return SINGLE_SUCCESS;
        })));
    }
}
