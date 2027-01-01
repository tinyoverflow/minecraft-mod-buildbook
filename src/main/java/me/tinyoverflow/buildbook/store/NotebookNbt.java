package me.tinyoverflow.buildbook.store;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.UUID;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Placement;
import me.tinyoverflow.buildbook.core.Contents;
import me.tinyoverflow.buildbook.core.Material;
import me.tinyoverflow.buildbook.core.Notebook;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.core.Section;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.core.Tally;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

/** How projects are written to a file. */
public final class NotebookNbt {
    static final int SCHEMA = 1;

    /** The file is from a newer version of the mod. */
    public static final class NewerVersion extends RuntimeException {
        private NewerVersion(int schema) {
            super("Schema " + schema + " is newer than " + SCHEMA);
        }
    }

    private NotebookNbt() {}

    public static CompoundTag write(Notebook notebook) {
        var tag = new CompoundTag();
        tag.putInt("schema", SCHEMA);
        tag.putString("active", notebook.getActive().getId().toString());
        if (!notebook.isPinned()) tag.putBoolean("off", true);
        var projects = new ListTag();
        notebook.getProjects().forEach(it -> projects.add(write(it)));
        tag.put("projects", projects);
        return tag;
    }

    /** Throws an exception if something is missing. */
    public static Notebook read(CompoundTag tag) {
        int schema = tag.getInt("schema").orElseThrow();
        if (schema > SCHEMA) throw new NewerVersion(schema);
        var notebook = new Notebook(tags(tag, "projects").stream().map(NotebookNbt::readProject).toList(), UUID.fromString(tag.getString("active").orElseThrow()));
        notebook.setPinned(!tag.getBooleanOr("off", false));
        return notebook;
    }

    private static List<CompoundTag> tags(CompoundTag tag, String key) {
        var tags = new ArrayList<CompoundTag>();
        tag.getListOrEmpty(key).forEach(it -> tags.add(it.asCompound().orElseThrow()));
        return tags;
    }

    private static CompoundTag write(Project project) {
        var tag = new CompoundTag();
        tag.putString("id", project.getId().toString());
        tag.putString("name", project.getName());
        if (project.getChosenIcon() != null) tag.putString("icon", project.getChosenIcon());
        if (project.isArchived()) tag.putBoolean("archived", true);
        tag.put("materials", write(project.getMaterials()));
        if (!project.getExcluded().isEmpty()) tag.put("excluded", write(project.getExcluded()));
        switch (project.getSite()) {
            case null -> {}
            case Site.Corners corners -> tag.put("corners", write(corners));
            case Site.Plan plan -> tag.put("plan", write(plan));
        }
        return tag;
    }

    private static ListTag write(List<Material> materials) {
        var all = new ListTag();
        for (Material material : materials) {
            var entry = new CompoundTag();
            entry.putString("item", material.getItem());
            entry.putInt("goal", material.getGoal());
            if (material.isTicked()) entry.putBoolean("ticked", true);
            if (material.isPlanned()) entry.putBoolean("planned", true);
            all.add(entry);
        }
        return all;
    }

    private static Material readMaterial(Project project, CompoundTag entry) {
        Material material = project.add(entry.getString("item").orElseThrow(), entry.getInt("goal").orElseThrow());
        material.setTicked(entry.getBooleanOr("ticked", false));
        material.setPlanned(entry.getBooleanOr("planned", false));
        return material;
    }

    private static Project readProject(CompoundTag tag) {
        var id = UUID.fromString(tag.getString("id").orElseThrow());
        String name = tag.getString("name").orElseThrow();
        var project = tag.getBooleanOr("archived", false) ? Project.archived(id, name) : new Project(id, name);
        project.setIcon(tag.getString("icon").orElse(null));
        tag.getCompound("corners").ifPresent(it -> project.setSite(readCorners(it)));
        tag.getCompound("plan").ifPresent(it -> project.setSite(readPlan(it)));
        tags(tag, "materials").forEach(it -> readMaterial(project, it));
        tags(tag, "excluded").forEach(it -> project.exclude(readMaterial(project, it)));
        return project;
    }

    private static void write(CompoundTag tag, Site.Place place) {
        tag.putString("dimension", place.dimension());
        tag.putLong("seed", place.seed());
    }

    private static Site.Place readPlace(CompoundTag tag) {
        return new Site.Place(tag.getString("dimension").orElseThrow(), tag.getLong("seed").orElseThrow());
    }

    private static int[] write(BlockBox box) {
        return new int[] {box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()};
    }

    private static BlockBox readBox(CompoundTag tag, String key) {
        int[] box = tag.getIntArray(key).orElseThrow();
        if (box.length != 6) throw new IllegalArgumentException("A box has six numbers, not " + box.length);
        return BlockBox.between(box[0], box[1], box[2], box[3], box[4], box[5]);
    }

    private static CompoundTag write(Site.Corners site) {
        var tag = new CompoundTag();
        write(tag, site.getPlace());
        BlockBox box = site.getBox();
        tag.putIntArray("box", write(box));
        var sections = new ListTag();
        site.getSections().forEach((key, section) -> {
            var entry = new CompoundTag();
            entry.putLong("key", key);
            var palette = new ListTag();
            section.getPalette().forEach(it -> palette.add(StringTag.valueOf(it.toString())));
            entry.put("palette", palette);
            if (section.getBytes() != null) entry.putByteArray("before", section.getBytes());
            entry.put("tally", write(section.getTally()));
            sections.add(entry);
        });
        tag.put("sections", sections);
        return tag;
    }

    private static Site.Corners readCorners(CompoundTag tag) {
        var site = new Site.Corners(readPlace(tag), readBox(tag, "box"));
        for (CompoundTag entry : tags(tag, "sections")) {
            var palette = new ArrayList<Contents>();
            entry.getListOrEmpty("palette").forEach(it -> palette.add(Contents.parse(it.asString().orElseThrow())));
            byte[] bytes = entry.getByteArray("before").orElse(null);
            short[] before = bytes == null ? null : new short[bytes.length / 2];
            if (before != null) for (int i = 0; i < before.length; i++) before[i] = (short) (bytes[2 * i] << 8 | bytes[2 * i + 1] & 0xff);
            site.put(entry.getLong("key").orElseThrow(), new Section(palette, before, readTally(entry.getCompoundOrEmpty("tally"))));
        }
        return site;
    }

    private static CompoundTag write(Site.Plan site) {
        var tag = new CompoundTag();
        write(tag, site.getPlace());
        tag.putString("id", site.getId().toString());
        tag.putString("name", site.getName());
        if (site.getDrawing() != null) {
            var placement = site.getDrawing().placement();
            tag.putString("file", site.getDrawing().file());
            tag.putIntArray("box", write(placement.box()));
            tag.putIntArray("limit", write(placement.limit()));
            tag.putInt("turns", placement.turns());
            if (site.getHeight() != Site.Plan.ALL) tag.putInt("height", site.getHeight());
        }
        var sections = new ListTag();
        site.getSections().forEach((key, tally) -> {
            var entry = new CompoundTag();
            entry.putLong("key", key);
            entry.put("tally", write(tally));
            if (site.getOpen(key) != null) entry.putInt("open", site.getOpen(key));
            sections.add(entry);
        });
        tag.put("sections", sections);
        var fittings = site.getFittings();
        if (!fittings.right().isEmpty()) tag.putByteArray("fittings", fittings.right().toByteArray());
        if (!fittings.tally().getCounts().isEmpty()) tag.put("fitted", write(fittings.tally()));
        return tag;
    }

    private static Site.Plan readPlan(CompoundTag tag) {
        var drawing = tag.getString("file").map(it -> new Site.Drawing(it, new Placement(readBox(tag, "box"), readBox(tag, "limit"), tag.getIntOr("turns", 0)))).orElse(null);
        var site = new Site.Plan(readPlace(tag), UUID.fromString(tag.getString("id").orElseThrow()), tag.getString("name").orElseThrow(), drawing);
        site.setHeight(tag.getIntOr("height", Site.Plan.ALL));
        for (CompoundTag entry : tags(tag, "sections")) site.put(entry.getLong("key").orElseThrow(), readTally(entry.getCompoundOrEmpty("tally")), entry.getInt("open").orElse(null));
        site.setFittings(new Site.Fittings(BitSet.valueOf(tag.getByteArray("fittings").orElse(new byte[0])), readTally(tag.getCompoundOrEmpty("fitted"))));
        return site;
    }

    private static CompoundTag write(Tally tally) {
        var tag = new CompoundTag();
        tally.getCounts().forEach((item, count) -> tag.putIntArray(item, new int[] {count.built(), count.wrong()}));
        return tag;
    }

    private static Tally readTally(CompoundTag tag) {
        var tally = new Tally();
        for (String item : tag.keySet()) {
            int[] count = tag.getIntArray(item).orElseThrow();
            tally.add(item, count[0], count[1]);
        }
        return tally;
    }
}
