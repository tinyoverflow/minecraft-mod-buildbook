package me.tinyoverflow.buildbook.book;

import com.mojang.blaze3d.Blaze3D;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookIcon;
import me.tinyoverflow.bookbinder.api.BookToast;
import me.tinyoverflow.bookbinder.api.FileChooser;
import me.tinyoverflow.bookbinder.api.Toasts;
import me.tinyoverflow.bookbinder.api.widget.Align;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.ChoiceSheet;
import me.tinyoverflow.bookbinder.api.widget.IconButton;
import me.tinyoverflow.bookbinder.api.widget.SortOrder;
import me.tinyoverflow.bookbinder.api.widget.TextInput;
import me.tinyoverflow.bookbinder.api.widget.TreeView;
import me.tinyoverflow.bookbinder.api.xml.XmlPage;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.ItemIds;
import me.tinyoverflow.buildbook.Numbers;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.SchematicTree.Node;
import me.tinyoverflow.buildbook.preview.SchematicModel;
import me.tinyoverflow.buildbook.schematic.Schematic;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.schematic.SchematicFiles.Entry;
import me.tinyoverflow.buildbook.schematic.SchematicInfo;
import me.tinyoverflow.buildbook.schematic.SchematicReader;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.SitePicker;
import me.tinyoverflow.buildbook.site.Sites;
import me.tinyoverflow.buildbook.store.MovedFiles;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** All files with a schematic and their folders, and what is in one of them. */
public final class SchematicsPage {
    /** Milliseconds between two looks into the folder, because the player can also change it outside of the game. */
    private static final long INTERVAL = 2000;
    /** Exactly from a corner. */
    private static final double TURN = 45;
    /** A little from the side, otherwise it would look flat. */
    private static final double TURN_FRONT = 30;
    /** In one row of slots. */
    private static final int SLOTS = 8;

    /** One line about the file. */
    public record Fact(Component name, String value) {}

    public record Material(String item, int count) {
        public ItemStack getIcon() { return ItemIds.icon(item); }
        public Component getName() { return ItemIds.name(item); }
        public String getShort() { return Numbers.compact(count); }
        public String getAmount() { return Numbers.format(count); }
    }

    private record Read(Schematic schematic, SchematicInfo info) {}

    // The player finds the page as they have left it.
    private static final Set<Node> OPEN = new HashSet<>();
    private static String selected;

    public final XmlPage left = XmlPage.left(Buildbook.id("schematics"), this);
    public final XmlPage right = XmlPage.right(Buildbook.id("schematic"), this);
    private final BuildScreen book;
    /** Null until the page is needed. */
    private List<Entry> files;
    private long looked;
    /** Null if nobody looks into the folder right now. */
    private CompletableFuture<List<Entry>> looking;
    private String query = "";
    private SortOrder order = Filtered.FIRST;
    private List<Node> roots;
    /** What the player has typed. */
    private String name = "";
    private Entry named;

    /** The file that was read last, or is read right now. */
    private Entry read;
    private CompletableFuture<Read> reading;
    private SchematicModel model;
    private List<Material> materials = List.of();

    SchematicsPage(BuildScreen book) {
        this.book = book;
    }

    private List<Entry> getFiles() {
        if (files == null) {
            files = SchematicFiles.entries();
            looked = Util.getMillis();
        }
        return files;
    }

    /** After the player has changed something here. */
    private void lookAgain() {
        looking = null;
        files = null;
        roots = null;
    }

    private void look() {
        if (looking != null && looking.isDone()) {
            var now = looking.isCompletedExceptionally() ? files : looking.join();
            looking = null;
            if (!now.equals(files)) roots = null;
            files = now;
        }
        if (looking != null || files == null || Util.getMillis() - looked < INTERVAL) return;
        looked = Util.getMillis();
        looking = CompletableFuture.supplyAsync(SchematicFiles::entries, Util.backgroundExecutor());
    }

    public String getQuery() { return query; }
    public void setQuery(String query) {
        if (query.equals(this.query)) return;
        this.query = query;
        roots = null;
    }
    public SortOrder getOrder() { return order; }
    public void setOrder(SortOrder order) {
        this.order = order;
        roots = null;
    }

    /** Everything that is not in a folder. */
    public List<Node> getRoots() {
        look();
        if (roots == null) {
            var names = Filtered.names();
            Comparator<Entry> field = order.field() == 0 ? Comparator.comparing(SchematicTree::nameOf, names) : Comparator.comparingLong(Entry::modified);
            roots = SchematicTree.of(getFiles(), order.descending() ? field.reversed() : field, names);
        }
        return roots;
    }

    public Set<Node> getOpen() { return OPEN; }

    public boolean isPresent() { return !getFiles().isEmpty(); }
    public Component getNoneTitle() { return Component.translatable(isPresent() ? "bookbinder.search.none" : "buildbook.schematics.empty"); }
    public Component getNoneText() { return Component.translatable(isPresent() ? "bookbinder.search.other" : Config.DROP.get() ? "buildbook.schematics.empty.text" : "buildbook.schematics.empty.choose"); }

    /** Null only without any files. */
    public Entry getSelected() {
        var all = getFiles();
        var found = all.stream().filter(it -> it.path().equals(selected)).findFirst();
        if (found.isEmpty()) {
            // The one at the top, if there is a file that is not in a folder.
            var first = getRoots().stream().filter(it -> !it.isFolder()).map(Node::getEntry).findFirst();
            found = first.or(() -> all.stream().findFirst());
        }
        selected = found.map(Entry::path).orElse(null);
        return found.orElse(null);
    }

    public Node getNode() { return getSelected() == null ? null : Node.at(selected); }
    public void setNode(Node node) { selected = node.getPath(); }

    /** Selects a file or a folder that is new, or somewhere else now. */
    public void show(String path) {
        lookAgain();
        query = "";
        selected = path;
        left.find("list", TreeView.class).ifPresent(list -> list.reveal(Node.at(path)));
    }

    /** Where new things go: into the folder that is selected, or next to the file. */
    private String getInside() {
        var entry = getSelected();
        return entry == null ? "" : entry.folder() ? entry.path() : SchematicFiles.folderOf(entry.path());
    }

    public void choose() {
        FileChooser.of(files -> {
            // The player could have closed the book meanwhile, but still wants the files.
            if (Minecraft.getInstance().gui.screen() instanceof BuildScreen open) open.schematics.add(files);
            else add(files);
        }).withEndings(Component.translatable("buildbook.schematics"), SchematicReader.ENDINGS).withMany().onFailed(this::openFolder).show();
    }

    /** Copies files and folders from outside of the game. */
    public void add(List<Path> given) {
        SchematicFiles.add(given, getInside()).whenCompleteAsync((added, e) -> {
            if (e != null) change(() -> { throw e.getCause() instanceof UncheckedIOException it ? it.getCause() : new IOException(e); });
            else show(added);
        }, Minecraft.getInstance());
    }

    private void show(SchematicFiles.Added added) {
        if (!added.paths().isEmpty()) show(added.paths().getFirst());
        // One file can be seen right away.
        if (added.count() == 1 && added.skipped() == 0) return;
        String key = "buildbook.schematics.added";
        var title = added.count() == 0 ? Component.translatable(key + ".none") : added.count() == 1 ? Component.translatable(key + ".one") : Component.translatable(key, Numbers.format(added.count()));
        var toast = BookToast.of(Buildbook.ID, title).icon(Items.FILLED_MAP).id("schematic");
        if (added.skipped() > 0) toast = toast.text(Component.translatable(key + ".skipped"));
        Toasts.show(toast);
    }

    public void createFolder() {
        String inside = getInside();
        change(() -> {
            show(SchematicFiles.createFolder(inside, Component.translatable("buildbook.schematics.folder.new").getString()));
            right.find("name", TextInput.class).ifPresent(book::focus);
        });
    }

    public void openFolder() {
        change(() -> Blaze3D.openPath(Files.createDirectories(SchematicFiles.getFolder())));
    }

    private interface Change {
        void run() throws IOException;
    }

    private static void change(Change change) {
        try {
            change.run();
        } catch (IOException e) {
            Buildbook.LOGGER.warn("The folder with the schematics could not be changed", e);
            Component text = switch (e) {
                case FileAlreadyExistsException it when it.getFile() != null -> Component.translatable("buildbook.schematics.failed.exists", it.getFile().substring(Math.max(it.getFile().lastIndexOf('/'), it.getFile().lastIndexOf('\\')) + 1));
                case DirectoryNotEmptyException it -> Component.translatable("buildbook.schematics.failed.full");
                default -> Component.translatable("buildbook.schematics.failed.text");
            };
            Toasts.show(BookToast.of(Buildbook.ID, Component.translatable("buildbook.schematics.failed")).text(text).id("schematic"));
        }
    }

    public Component getTitle() { return Component.translatable(isFile() ? "buildbook.schematics.schematic" : "buildbook.schematics.folder"); }
    public boolean isFile() { return getSelected() != null && !getSelected().folder(); }

    public String getName() {
        var entry = getSelected();
        if (entry != null && (named == null || !named.path().equals(entry.path()))) name = SchematicTree.nameOf(entry);
        named = entry;
        return name;
    }
    public void setName(String name) { this.name = name; }
    /** Whether the player has typed another name. */
    public boolean isRenamed() { return getSelected() != null && !getName().isBlank() && !getName().strip().equals(SchematicTree.nameOf(getSelected())); }

    public void rename() {
        if (isRenamed()) change(() -> follow(getSelected(), SchematicFiles.rename(getSelected().path(), getName().strip())));
    }

    /** Something has a new path, so everything that knows the old one has to follow. */
    private void follow(Entry entry, String now) {
        if (now.equals(entry.path())) return;
        MovedFiles.add(entry.path(), now);
        Sites.follow(it -> MovedFiles.follow(it, entry.path(), now));
        for (Node it : List.copyOf(OPEN)) {
            OPEN.remove(it);
            OPEN.add(Node.at(MovedFiles.follow(it.getPath(), entry.path(), now)));
        }
        // The same blocks, so it is not read again.
        if (read != null) read = new Entry(MovedFiles.follow(read.path(), entry.path(), now), false, read.size(), read.modified());
        show(now);
    }

    private List<String> getTargets() {
        var entry = getSelected();
        var targets = new ArrayList<>(List.of(""));
        for (Entry it : getFiles()) if (it.folder() && (entry == null || !it.path().equals(entry.path()) && !SchematicTree.isInside(it.path(), entry.path()))) targets.add(it.path());
        return targets;
    }

    static BookWidget moveButton(SchematicsPage page) {
        var self = new IconButton[1];
        var sheet = ChoiceSheet.of(() -> {
            Area area = self[0].getArea();
            return new Area(area.x() + area.w() - 140, area.y() + area.h() + 1, 140, 0);
        }, Align.START, page::getTargets, it -> it.isEmpty() ? Component.translatable("buildbook.schematics.outside") : Component.literal(it.replace("/", " / ")), null,
            it -> page.getSelected() != null && it.equals(SchematicFiles.folderOf(page.getSelected().path())), page::move);
        return self[0] = new IconButton(BookIcon.FOLDER, () -> Component.translatable("buildbook.schematics.move"), sheet);
    }

    private void move(String target) { move(getSelected(), target); }

    /** What the player has dragged into another folder. */
    public void drag(TreeView.Move<Node> move) {
        var entry = getFiles().stream().filter(it -> it.path().equals(move.value().getPath())).findFirst().orElse(null);
        move(entry, move.target() == null ? "" : move.target().getPath());
    }

    private void move(Entry entry, String target) {
        if (entry != null && !target.equals(SchematicFiles.folderOf(entry.path()))) change(() -> follow(entry, SchematicFiles.move(entry.path(), target)));
    }

    /** Reads the selected file if it is another one, or was changed. */
    private void read() {
        var entry = getSelected();
        if (entry == null || entry.folder()) entry = null;
        if (entry == null ? read == null : entry.equals(read)) return;
        close();
        read = entry;
        materials = List.of();
        reading = entry == null ? null : SchematicFiles.read(entry.path()).thenApplyAsync(it -> new Read(it, SchematicInfo.of(it)), Util.backgroundExecutor());
    }

    /** Null while it is read, and if it cannot be read. */
    private Read getRead() {
        read();
        if (reading == null || !reading.isDone() || reading.isCompletedExceptionally()) return null;
        var now = reading.join();
        if (materials.isEmpty()) materials = now.info.materials().stream().map(it -> new Material(it.item(), it.count())).toList();
        return now;
    }

    public boolean isLoaded() { return getRead() != null && !materials.isEmpty(); }
    private boolean isBroken() {
        read();
        return reading != null && reading.isCompletedExceptionally();
    }

    public List<Fact> getFacts() {
        var entry = getSelected();
        if (entry == null) return List.of();
        if (entry.folder()) return List.of(fact("inside", Numbers.format(SchematicTree.countFiles(getFiles(), entry.path()))));
        var facts = new ArrayList<Fact>();
        var now = getRead();
        if (now != null) {
            facts.add(fact("size", now.info.width() + " × " + now.info.height() + " × " + now.info.depth()));
            facts.add(fact("blocks", Numbers.format(now.info.blocks())));
            facts.add(fact("materials", Numbers.format(now.info.materials().size())));
        }
        facts.add(fact("file", entry.path().substring(entry.path().lastIndexOf('.') + 1) + ", " + Numbers.size(entry.size())));
        facts.add(fact("date", Numbers.date(entry.modified())));
        return facts;
    }

    private static Fact fact(String name, String value) { return new Fact(Component.translatable("buildbook.schematics.fact." + name), value); }

    public List<Material> getMaterials() { return materials; }
    public List<Material> getMost() { return materials.subList(0, Math.min(SLOTS, materials.size())); }

    /** Also for the text that says why there is nothing to see. */
    public boolean isViewShown() { return isFile() && (Config.MODEL.get() || isBroken()); }

    /** Null if there is nothing to show. */
    public SchematicModel getModel() {
        var now = Config.MODEL.get() ? getRead() : null;
        if (model == null && now != null && SchematicModel.fits(now.schematic)) model = SchematicModel.of(now.schematic);
        return model;
    }

    /** From where the model is seen first, in degrees. */
    public double getViewTurn() {
        var now = Config.MODEL_FRONT.get() ? getRead() : null;
        return now == null || now.info.front() == null ? TURN : now.info.front().toYRot() + TURN_FRONT;
    }

    public Component getViewText() {
        if (isBroken()) return Component.translatable("buildbook.schematics.unreadable");
        var now = getRead();
        if (now == null) return Component.translatable("buildbook.schematics.reading");
        return SchematicModel.fits(now.schematic) ? Component.empty() : Component.translatable("buildbook.schematics.large");
    }

    public boolean isPlaceable() { return Session.getNotebook() != null && getRead() != null; }
    public void place() {
        var now = getRead();
        if (now != null) SitePicker.placeNew(read.path(), now.schematic);
    }

    /** Only folders without anything in them. */
    public boolean isDeletable() {
        var entry = getSelected();
        return entry != null && (!entry.folder() || getFiles().stream().noneMatch(it -> SchematicTree.isInside(it.path(), entry.path())));
    }
    public Component getDeleteLabel() { return Component.translatable("buildbook.schematics.delete" + (isFile() ? "" : isDeletable() ? ".folder" : ".folder.full")); }
    public Component getDeleteQuestion() { return Component.translatable("buildbook.schematics.delete" + (isFile() ? "" : ".folder") + ".question"); }
    public Component getDeleteText() {
        var entry = getSelected();
        if (entry == null) return Component.empty();
        String name = SchematicTree.nameOf(entry);
        if (entry.folder()) return Component.translatable("buildbook.schematics.delete.folder.text", name);
        int uses = Sites.countUses(entry.path());
        return switch (uses) {
            case 0 -> Component.translatable("buildbook.schematics.delete.text", name);
            case 1 -> Component.translatable("buildbook.schematics.delete.one", name);
            default -> Component.translatable("buildbook.schematics.delete.used", name, Numbers.format(uses));
        };
    }

    public void delete() {
        var entry = getSelected();
        if (entry == null) return;
        change(() -> {
            SchematicFiles.delete(entry.path());
            OPEN.remove(Node.at(entry.path()));
            lookAgain();
        });
    }

    /** Frees the memory of the graphics card. The model is made again as soon as it is needed. */
    void close() {
        if (model != null) model.close();
        model = null;
    }
}
