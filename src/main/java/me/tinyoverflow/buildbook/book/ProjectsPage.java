package me.tinyoverflow.buildbook.book;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import me.tinyoverflow.bookbinder.api.widget.EntryView;
import me.tinyoverflow.bookbinder.api.widget.SortOrder;
import me.tinyoverflow.bookbinder.api.widget.TextInput;
import me.tinyoverflow.bookbinder.api.xml.XmlPage;
import me.tinyoverflow.buildbook.Announcer;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.ItemIds;
import me.tinyoverflow.buildbook.Names;
import me.tinyoverflow.buildbook.Numbers;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.Sites;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

/** All projects of this server, and everything that can be changed in one of them. */
public final class ProjectsPage {
    public final XmlPage left = XmlPage.left(Buildbook.id("projects"), this);
    public final XmlPage right = XmlPage.right(Buildbook.id("project"), this);
    private final BuildScreen book;
    private final Filtered<Project> projects = new Filtered<>(it -> new String[] {Names.of(it).getString()}, it -> !it.isArchived(), Arrays.asList(
        null, Comparator.comparing(it -> Names.of(it).getString(), Filtered.names()), Comparator.comparingInt(it -> Progress.of(it).percent())));
    private final Filtered<MaterialEntry> materials = new Filtered<>(NotePage::texts, it -> !it.isExcluded(), Arrays.asList(
        null, Comparator.comparing(MaterialEntry::name, Filtered.names()), Comparator.comparingInt(MaterialEntry::getGoal)));
    private Project selected;

    ProjectsPage(BuildScreen book) {
        this.book = book;
    }

    public String getQuery() { return projects.getQuery(); }
    public void setQuery(String query) { projects.setQuery(query); }
    public SortOrder getOrder() { return projects.getOrder(); }
    public void setOrder(SortOrder order) { projects.setOrder(order); }
    public List<Project> getProjects() { return projects.of(visible()); }

    /** Without those in the archive, unless the player wants to see them. */
    private static List<Project> visible() { return Config.ARCHIVED.get() ? Session.getShown().getProjects() : Session.getShown().getOpen(); }
    /** Whether there is something in the archive. */
    public boolean isArchiveUsed() { return Session.getShown().getProjects().stream().anyMatch(Project::isArchived); }
    public boolean isArchiveShown() { return Config.ARCHIVED.get(); }
    public void setArchiveShown(boolean shown) { Config.ARCHIVED.set(shown); }

    public boolean isPresent() { return !visible().isEmpty(); }
    public Component getNoneTitle() {
        if (isPresent()) return Component.translatable("bookbinder.search.none");
        return Component.translatable(isArchiveUsed() ? "buildbook.projects.archived" : "buildbook.projects.empty");
    }
    public Component getNoneText() { return Component.translatable(isPresent() ? "bookbinder.search.other" : "buildbook.empty.text"); }

    public Project getSelected() {
        if (selected == null || !visible().contains(selected)) {
            var all = visible();
            // While all of them are in the archive, the active one is not in the list.
            selected = all.isEmpty() || all.contains(Session.getShown().getActive()) ? Session.getShown().getActive() : all.getFirst();
        }
        return selected;
    }

    public void setSelected(Project project) {
        if (project == null || project == selected) return;
        selected = project;
        materials.setQuery("");
    }

    public void create() {
        projects.setQuery("");
        setSelected(Session.getShown().create());
        Session.changed();
        left.find("list", EntryView.class).ifPresent(list -> book.reveal(list, selected));
        right.find("name", TextInput.class).ifPresent(book::focus);
    }

    public String getName() { return getSelected().getName(); }
    public void setName(String name) {
        if (name.equals(getSelected().getName())) return;
        getSelected().setName(name);
        Session.changed();
    }

    public String getMaterialQuery() { return materials.getQuery(); }
    public void setMaterialQuery(String query) { materials.setQuery(query); }
    public SortOrder getMaterialOrder() { return materials.getOrder(); }
    public void setMaterialOrder(SortOrder order) { materials.setOrder(order); }
    /** What was taken out of the schematic is at the end. */
    public List<MaterialEntry> getMaterials() {
        var all = new ArrayList<>(NotePage.entries(getSelected()));
        getSelected().getExcluded().forEach(it -> all.add(new MaterialEntry(getSelected(), it)));
        return materials.of(all);
    }
    private boolean isEmpty() { return getSelected().getMaterials().isEmpty() && getSelected().getExcluded().isEmpty(); }
    public Component getEmptyTitle() { return Component.translatable(isEmpty() ? "buildbook.materials.empty" : "bookbinder.search.none"); }
    public Component getEmptyText() { return Component.translatable(isEmpty() ? "buildbook.empty.text" : "bookbinder.search.other"); }

    public void add(Item item) {
        var entry = new MaterialEntry(getSelected(), getSelected().add(ItemIds.of(item), NotePage.GOAL));
        Session.changed();
        materials.setQuery("");
        materials.reset();
        right.find("materials", EntryView.class).ifPresent(list -> book.edit(list, entry));
    }

    private boolean isPinned() { return isPresent() && Session.getShown().isPinned() && getSelected() == Session.getShown().getActive(); }
    public Component getPinLabel() { return Component.translatable(isPinned() ? "buildbook.unpin" : "buildbook.pin"); }
    /** Puts it on the note, or takes it off again. */
    public void pin() {
        boolean off = isPinned();
        Session.getShown().setActive(getSelected());
        Session.getShown().setPinned(!off);
        Announcer.skip();
        Session.changed();
    }

    public boolean isArchived() { return getSelected().isArchived(); }

    /** Nothing of it is counted or shown anymore, until it comes back. */
    public void archive() {
        Session.getShown().archive(getSelected());
        projects.reset();
        Announcer.skip();
        Session.changed();
    }

    public void restore() {
        Session.getShown().restore(getSelected());
        projects.reset();
        Sites.comeBack(getSelected());
    }

    public Component getDeleteText() {
        int count = getSelected().getMaterials().size();
        Component name = Names.of(getSelected());
        return switch (count) {
            case 0 -> Component.translatable("buildbook.delete.none", name);
            case 1 -> Component.translatable("buildbook.delete.one", name);
            default -> Component.translatable("buildbook.delete.text", name, Numbers.format(count));
        };
    }

    public void delete() {
        Session.getShown().remove(getSelected());
        Announcer.skip();
        Session.changed();
    }
}
