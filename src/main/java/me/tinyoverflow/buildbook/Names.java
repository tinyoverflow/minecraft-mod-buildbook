package me.tinyoverflow.buildbook;

import me.tinyoverflow.buildbook.core.Project;
import net.minecraft.network.chat.Component;

/** How projects are shown. */
public final class Names {
    private Names() {}

    public static Component of(Project project) {
        return project.getName().isBlank() ? Component.translatable("buildbook.unnamed") : Component.literal(project.getName());
    }

    /** Id of an item, also for a project without materials. */
    public static String icon(Project project) {
        return project.getIcon() == null ? "minecraft:writable_book" : project.getIcon();
    }
}
