package me.tinyoverflow.buildbook.book;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookIcon;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.widget.Align;
import me.tinyoverflow.bookbinder.api.widget.BookOverlay;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.Column;
import me.tinyoverflow.bookbinder.api.widget.Composite;
import me.tinyoverflow.bookbinder.api.widget.FilePicker;
import me.tinyoverflow.bookbinder.api.widget.IconButton;
import me.tinyoverflow.bookbinder.api.widget.ItemGrid;
import me.tinyoverflow.bookbinder.api.widget.Length;
import me.tinyoverflow.bookbinder.api.widget.TextLine;
import me.tinyoverflow.bookbinder.api.widget.TextStyle;
import me.tinyoverflow.buildbook.Numbers;
import me.tinyoverflow.buildbook.schematic.SchematicReader;
import me.tinyoverflow.buildbook.settings.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Adds schematics from outside of the game. The player chooses them in the book, or in the window of their system. */
public final class ImportButton extends BookWidget {
    private final SchematicsPage page;
    private final FilePicker picker;

    ImportButton(SchematicsPage page) {
        super(new Area(0, 0, IconButton.SIZE, IconButton.SIZE));
        this.page = page;
        picker = new FilePicker(Component.translatable("buildbook.schematics.add"), it -> add(page, it)).setEndings(Component.translatable("buildbook.schematics"), SchematicReader.ENDINGS).setMany()
            .setFolder(ImportButton::getFolder, it -> Config.IMPORT_FOLDER.set(it.toString()))
            .setConfirm(it -> it > 1 ? Component.translatable("buildbook.schematics.import.many", it) : Component.translatable("buildbook.schematics.import"));
        picker.setPreview(new Preview());
    }

    /** With the window of the system, the player could have closed the book meanwhile, but still wants the files. */
    private static void add(SchematicsPage page, List<Path> files) {
        (Minecraft.getInstance().gui.screen() instanceof BuildScreen open ? open.schematics : page).add(files);
    }

    private static Path getFolder() {
        String folder = Config.IMPORT_FOLDER.get();
        try {
            return folder.isEmpty() ? null : Path.of(folder);
        } catch (InvalidPathException e) {
            return null;
        }
    }

    public FilePicker getPicker() { return picker; }

    @Override
    public void draw(Pen pen, float delta) {
        if (!picker.getOverlay().isShowing()) page.preview(null);
        pen.button(getArea(), BookIcon.IMPORT, true);
        if (pen.hovers(getArea())) pen.setTooltip(List.of(Component.translatable("buildbook.schematics.add")));
    }

    @Override
    public boolean click(double x, double y, boolean doubleClick) {
        picker.open();
        return true;
    }

    @Override
    public BookOverlay getOverlay() { return picker.getOverlay(); }

    /** How the file looks that the player has clicked, how large it is, and what it needs most. */
    private final class Preview extends Composite {
        private static final int COLUMNS = 5;

        private final ItemGrid grid = new ItemGrid(it -> {});
        private OpenSchematic now;
        private List<OpenSchematic.Material> materials = List.of();

        private Preview() {
            grid.setColumns(COLUMNS);
            grid.setVisible(() -> !materials.isEmpty());
            setContent(new Column(4)
                .add(new SchematicView(() -> now == null ? null : now.getModel(), () -> now == null ? Component.translatable("buildbook.schematics.import.none") : now.getText(), () -> now == null ? 0 : now.getTurn()).setHeight(Length.FILL))
                .add(line(() -> now.getInfo().width() + " × " + now.getInfo().height() + " × " + now.getInfo().depth()))
                .add(line(() -> Component.translatable("buildbook.schematics.import.blocks", Numbers.format(now.getInfo().blocks())).getString()))
                .add(grid));
        }

        private TextLine line(Supplier<String> text) {
            var line = new TextLine(() -> now == null || now.getInfo() == null ? Component.empty() : Component.literal(text.get())).setStyle(TextStyle.MUTED).setAlign(Align.CENTER);
            line.setWidth(Length.FILL);
            line.setVisible(() -> now != null && now.getInfo() != null);
            return line;
        }

        @Override
        public void draw(Pen pen, float delta) {
            now = page.preview(picker.getShown());
            var most = now == null ? List.<OpenSchematic.Material>of() : now.getMaterials().subList(0, Math.min(COLUMNS, now.getMaterials().size()));
            if (!most.equals(materials)) {
                materials = most;
                grid.setItems(most.stream().map(it -> ItemGrid.Slot.of(it.getIcon()).withCount(it.getShort())).toList());
            }
            super.draw(pen, delta);
        }
    }
}
