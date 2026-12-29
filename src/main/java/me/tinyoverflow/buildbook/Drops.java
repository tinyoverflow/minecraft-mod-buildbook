package me.tinyoverflow.buildbook;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import me.tinyoverflow.bookbinder.api.selection.Selection;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.settings.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;

/** Schematics that the player drags into the window. Minecraft only tells the open screen about them, and it pauses as soon as another window is in front. */
public final class Drops {
    private Drops() {}

    public static void drop(List<Path> files) {
        Minecraft client = Minecraft.getInstance();
        if (!Config.DROP.get() || files.isEmpty()) return;
        var screen = client.gui.screen();
        if (screen instanceof BuildScreen book) {
            book.drop(files);
            return;
        }
        // Another screen may want them itself, for example the one for resource packs.
        if (screen != null && !(screen instanceof PauseScreen) || Selection.getActive() != null) return;
        if (client.player == null || Session.getNotebook() == null) return;
        if (files.stream().noneMatch(it -> SchematicFiles.canBeRead(it) || Files.isDirectory(it))) return;
        var book = BuildScreen.atSchematics();
        client.gui.setScreen(book);
        book.drop(files);
    }
}
