package me.tinyoverflow.buildbook.site;

import me.tinyoverflow.bookbinder.api.BookToast;
import me.tinyoverflow.bookbinder.api.Toasts;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Selection;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.schematic.Capture;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.settings.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Makes a schematic of something in the world: the player marks it out, and then gives it a name in the book. */
public final class BuildSaver {
    private BuildSaver() {}

    /** @param fromBook whether the player returns to the book if they do not want it anymore */
    public static void start(boolean fromBook) {
        Selection.of(Component.translatable("buildbook.save"))
            .flying(Config.CAMERA.get())
            .allow(box -> Sites.countSections(box) <= Sites.MAX_SECTIONS)
            .whileTrue(() -> Session.getNotebook() != null)
            .onCancel(() -> {
                if (fromBook) Minecraft.getInstance().gui.setScreen(BuildScreen.atSchematics());
            })
            .onDone(BuildSaver::capture).start();
    }

    private static void capture(BlockBox box) {
        var client = Minecraft.getInstance();
        var capture = Capture.of(client.level, box, Config.SAVE_FITTINGS.get());
        if (capture == null) tell(Component.translatable("buildbook.save.far"), Component.translatable("buildbook.save.far.text"));
        else if (capture.isEmpty()) tell(Component.translatable("buildbook.save.nothing"), Component.translatable("buildbook.save.nothing.text"));
        else client.gui.setScreen(BuildScreen.saving(capture));
    }

    public static void save(String name, Capture capture) {
        SchematicFiles.save(name, capture, Config.SAVE_TRIMS.get(), Config.SAVE_FORMAT.get()).whenCompleteAsync((file, error) -> {
            if (error == null) {
                if (Minecraft.getInstance().gui.screen() instanceof BuildScreen book) book.schematics.show(file);
                tell(Component.translatable("buildbook.save.done"), Component.literal(SchematicFiles.nameOf(file)));
                return;
            }
            Buildbook.LOGGER.error("The schematic could not be written", error);
            tell(Component.translatable("buildbook.save.failed"), Component.translatable("buildbook.save.failed.text"));
        }, Minecraft.getInstance());
    }

    private static void tell(Component title, Component text) {
        Toasts.show(BookToast.of(Buildbook.ID, title).text(text).id("schematic"));
    }
}
