package me.tinyoverflow.buildbook.book;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookIcon;
import me.tinyoverflow.bookbinder.api.BookToast;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.Toasts;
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
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.Numbers;
import me.tinyoverflow.buildbook.schematic.SchematicReader;
import me.tinyoverflow.buildbook.settings.Config;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

/** Adds schematics from outside of the game. The player chooses them in the book, or in the window of their system. */
public final class ImportButton extends BookWidget {
    private final SchematicsPage page;
    private final FilePicker picker;

    ImportButton(SchematicsPage page) {
        super(new Area(0, 0, IconButton.SIZE, IconButton.SIZE));
        this.page = page;
        picker = new FilePicker(Component.translatable("buildbook.schematics.add"), page::add).setEndings(SchematicReader.ENDINGS).setMany()
            .setFolder(ImportButton::getFolder, it -> Config.IMPORT_FOLDER.set(it.toString())).setSystem(this::changeToSystem)
            .setConfirm(it -> it > 1 ? Component.translatable("buildbook.schematics.import.many", it) : Component.translatable("buildbook.schematics.import"));
        picker.setPreview(new Preview());
    }

    private static Path getFolder() {
        String folder = Config.IMPORT_FOLDER.get();
        try {
            return folder.isEmpty() ? null : Path.of(folder);
        } catch (InvalidPathException e) {
            return null;
        }
    }

    /** From now on, because the player will miss the same folders the next time. */
    private void changeToSystem() {
        Config.PICKER.set(Config.Picker.SYSTEM);
        Toasts.show(BookToast.of(Buildbook.ID, Component.translatable("buildbook.schematics.system")).text(Component.translatable("buildbook.schematics.system.text")).icon(Items.FILLED_MAP).id("picker"));
        openSystem();
    }

    /** Without such a window, there is still the one in the book. */
    private void openSystem() {
        page.choose(() -> {
            Config.PICKER.set(Config.Picker.GAME);
            picker.open();
        });
    }

    public FilePicker getPicker() { return picker; }

    @Override
    public void draw(Pen pen, float delta) {
        if (!picker.getOverlay().isOpen()) page.preview(null);
        pen.button(getArea(), BookIcon.IMPORT, true);
        if (pen.hovers(getArea())) pen.setTooltip(List.of(Component.translatable("buildbook.schematics.add")));
    }

    @Override
    public boolean click(double x, double y, boolean doubleClick) {
        if (Config.PICKER.get() == Config.Picker.SYSTEM) openSystem();
        else picker.open();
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
