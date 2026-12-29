package me.tinyoverflow.buildbook.book;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookPage;
import me.tinyoverflow.bookbinder.api.BookTab;
import me.tinyoverflow.bookbinder.api.BookbinderScreen;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.EntryView;
import me.tinyoverflow.bookbinder.api.widget.NumberField;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.schematic.Capture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The open book. The pages are described in {@code assets/buildbook/bookbinder}, the classes next to this one give them their data. */
public final class BuildScreen extends BookbinderScreen {
    public static final Identifier ID = Buildbook.id("book");
    public static final Identifier NOTE = Buildbook.id("note");
    public static final Identifier PROJECTS = Buildbook.id("projects");
    public static final Identifier SCHEMATICS = Buildbook.id("schematics");

    public final NotePage note = new NotePage(this);
    public final ProjectsPage projects = new ProjectsPage(this);
    public final SchematicsPage schematics = new SchematicsPage(this);
    /** Needs an entry that is only there after the next frame. Null if there is nothing to do, true when it is done. */
    private BooleanSupplier waiting;

    public BuildScreen() {
        super(Component.translatable("buildbook.title"));
        // Without a project there is nothing to see on the note.
        if (!projects.isPresent()) openTab(tabs().get(1));
    }

    /** Opened with all schematics. */
    public static BuildScreen atSchematics() {
        var book = new BuildScreen();
        book.openTab(book.tabs().get(2));
        return book;
    }

    /** What the player has dragged into the window. The tab with the schematics opens for it. */
    public void drop(List<Path> files) {
        if (!getTab().id().equals(SCHEMATICS)) openTab(tabs().get(2));
        schematics.add(files);
    }

    /** Asks for the name of the building that the player has just marked out. */
    public static BuildScreen saving(Capture capture) {
        var book = atSchematics();
        book.waiting = () -> {
            book.schematics.left.find("save", SaveButton.class).ifPresent(it -> it.ask(capture));
            return true;
        };
        return book;
    }

    /** Opened where the player has just chosen a site. */
    public static BuildScreen at(Project project, boolean asks) {
        var book = new BuildScreen();
        book.projects.setSelected(project);
        book.openTab(book.tabs().get(1));
        if (asks) book.waiting = () -> {
            var button = book.projects.right.find("site", SiteButton.class);
            button.ifPresent(SiteButton::ask);
            return true;
        };
        return book;
    }

    @Override
    protected List<BookTab> tabs() {
        return List.of(
            new BookTab(NOTE, Component.translatable("buildbook.note"), () -> new ItemStack(Items.WRITABLE_BOOK), note.left, onlyIf(note::isPresent, note.right)),
            new BookTab(PROJECTS, Component.translatable("buildbook.projects"), () -> new ItemStack(Items.BRICKS), projects.left, onlyIf(projects::isPresent, projects.right)),
            new BookTab(SCHEMATICS, Component.translatable("buildbook.schematics"), () -> new ItemStack(Items.FILLED_MAP), schematics.left, onlyIf(schematics::isPresent, schematics.right)));
    }

    /** Without something to show, the page stays empty. */
    private static BookPage onlyIf(BooleanSupplier present, BookPage page) {
        return new BookPage() {
            @Override
            public void draw(Pen pen, float delta) {
                if (present.getAsBoolean()) page.draw(pen, delta);
            }

            @Override
            public List<BookWidget> widgets() {
                return present.getAsBoolean() ? page.widgets() : List.of();
            }
        };
    }

    @Override
    protected Identifier getBookId() { return ID; }

    @Override
    protected void closed() { schematics.close(); }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (waiting == null) return;
        BooleanSupplier now = waiting;
        waiting = null;
        if (!now.getAsBoolean() && waiting == null) waiting = now;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Area scrollTo(EntryView list, Object entry) {
        Area area = list.getEntryArea(entry);
        if (area != null) list.getScroll().reveal(area.y() - list.getArea().y() + list.getScroll().getOffset(), area.h());
        return area;
    }

    /** Scrolls to an entry that was just added. */
    void reveal(EntryView<?> list, Object entry) {
        waiting = () -> scrollTo(list, entry) != null;
    }

    /** The same, and the player can type a number right away. */
    void edit(EntryView<?> list, Object entry) {
        waiting = () -> {
            Area area = scrollTo(list, entry);
            if (area == null) return false;
            for (BookWidget row : list.getChildren()) if (area.contains(row.getArea().x(), row.getArea().y())) {
                NumberField field = numberIn(row);
                if (field == null) return true;
                focus(field);
                return true;
            }
            return false;
        };
    }

    private static NumberField numberIn(BookWidget widget) {
        if (!widget.isVisible()) return null;
        if (widget instanceof NumberField field) return field;
        for (BookWidget child : widget.getChildren()) {
            NumberField found = numberIn(child);
            if (found != null) return found;
        }
        return null;
    }
}
