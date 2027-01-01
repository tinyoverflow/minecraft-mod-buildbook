package me.tinyoverflow.buildbook.book;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import me.tinyoverflow.bookbinder.api.widget.NumberField;
import me.tinyoverflow.bookbinder.api.widget.SortOrder;
import me.tinyoverflow.bookbinder.api.xml.XmlPage;
import me.tinyoverflow.buildbook.Announcer;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.ItemIds;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.compat.Stock;
import me.tinyoverflow.buildbook.core.Material;
import me.tinyoverflow.buildbook.core.Project;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The list of the active project, and what is known about one of its materials. */
public final class NotePage {
    static final int GOAL = 64;

    public final XmlPage left = XmlPage.left(Buildbook.id("note"), this);
    public final XmlPage right = XmlPage.right(Buildbook.id("item"), this);
    private final BuildScreen book;
    private final Filtered<MaterialEntry> filtered = new Filtered<>(NotePage::texts, it -> !it.amounts().isDone(), Arrays.asList(
        null, Comparator.comparing(MaterialEntry::name, Filtered.names()), Comparator.comparingDouble(it -> it.amounts().share(it.amounts().goal() - it.amounts().missing())), Comparator.comparingLong(it -> it.amounts().missing())));
    private MaterialEntry selected;

    NotePage(BuildScreen book) {
        this.book = book;
    }

    /** Ids are English, so English names are found too. */
    static String[] texts(MaterialEntry entry) {
        return new String[] {entry.name(), entry.material().getItem().substring(entry.material().getItem().indexOf(':') + 1)};
    }

    static List<MaterialEntry> entries(Project project) {
        return project.getMaterials().stream().map(it -> new MaterialEntry(project, it)).toList();
    }

    public Project getProject() { return Session.getShown().getActive(); }
    public String getQuery() { return filtered.getQuery(); }
    public void setQuery(String query) { filtered.setQuery(query); }
    public SortOrder getOrder() { return filtered.getOrder(); }
    public void setOrder(SortOrder order) { filtered.setOrder(order); }
    public List<MaterialEntry> getMaterials() { return filtered.of(entries(getProject())); }

    public Component getEmptyTitle() { return Component.translatable(getProject().getMaterials().isEmpty() ? "buildbook.empty" : "bookbinder.search.none"); }
    public Component getEmptyText() { return Component.translatable(getProject().getMaterials().isEmpty() ? "buildbook.empty.text" : "bookbinder.search.other"); }

    /** The first one, if the last one is gone or belongs to another project. Null if there is none. */
    public MaterialEntry getSelected() {
        if (selected != null && selected.project() == getProject() && getProject().getMaterials().contains(selected.material())) return selected;
        var shown = getMaterials();
        if (shown.isEmpty()) shown = entries(getProject());
        return selected = shown.isEmpty() ? null : shown.getFirst();
    }

    public void setSelected(MaterialEntry entry) { selected = entry; }

    public void add(Item item) {
        Project project = getProject();
        String id = ItemIds.of(item);
        selected = new MaterialEntry(project, project.add(id, GOAL));
        Session.changed();
        filtered.setQuery("");
        filtered.reset();
        left.find("list", me.tinyoverflow.bookbinder.api.widget.EntryView.class).ifPresent(list -> book.reveal(list, selected));
        right.find("goal", NumberField.class).ifPresent(book::focus);
    }

    /** Between adding and drawing there can be a moment without a selection. */
    private Material material() {
        MaterialEntry entry = getSelected();
        return entry == null ? new Material("minecraft:air", 1) : entry.material();
    }

    public boolean isPresent() { return getSelected() != null; }
    public Component getName() { return ItemIds.name(material().getItem()); }
    public ItemStack getIcon() { return ItemIds.icon(material().getItem()); }
    public Item getItem() { return ItemIds.find(material().getItem()); }
    public Component getStacks() { return isPresent() ? getSelected().getStacks() : Component.empty(); }
    public String getAmount() { return isPresent() ? getSelected().getAmount() : ""; }
    public int getStackSize() { return ItemIds.stackSize(material().getItem()); }
    public boolean isPlanned() { return isPresent() && getSelected().isPlanned(); }
    public int getGoal() { return material().getGoal(); }
    public void setGoal(int goal) { if (isPresent()) getSelected().setGoal(goal); }

    /** Without Stashbook nobody knows what is in the containers. */
    public boolean isStocked() { return Stock.isAvailable() && getItem() != Items.AIR; }
    public boolean isStashbookMissing() { return !Stock.isAvailable(); }

    public Component getTickLabel() { return Component.translatable(material().isTicked() ? "buildbook.open" : "buildbook.tick"); }
    /** What is there already needs no check mark. */
    public boolean isTickable() { return isPresent() && (material().isTicked() || !getSelected().amounts().isDone()); }

    public void tick() {
        Material material = material();
        material.setTicked(!material.isTicked());
        Announcer.skip();
        Session.changed();
        filtered.reset();
    }

    public Component getRemoveText() { return Component.translatable("buildbook.remove.text", getName()); }
    /** Nothing of it is needed anymore. In the list of the project it can be brought back. */
    public void exclude() {
        if (isPlanned()) getSelected().exclude();
    }
    public void remove() {
        if (isPresent()) getSelected().remove();
    }
}
