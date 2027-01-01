package me.tinyoverflow.buildbook.store;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.UUID;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Placement;
import me.tinyoverflow.buildbook.core.*;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NotebookStoreTest {
    @TempDir Path folder;

    private static Notebook example() {
        var tower = Project.create("Leuchtturm");
        tower.setIcon("minecraft:lantern");
        Contents[] now = new Contents[Section.SIZE];
        Arrays.fill(now, Contents.NOTHING);
        now[0] = Contents.of("minecraft:stone", 1);
        now[4095] = Contents.of("minecraft:stone_slab", 2);
        var site = new Site.Corners(new Site.Place("minecraft:overworld", -5L), BlockBox.between(5, 0, 5, -5, 9, 0));
        var section = new Section(now);
        now[1] = Contents.of("minecraft:glass", 1);
        section.update(now, (old, here) -> false);
        site.put(-7L, section);
        tower.setSite(site);
        tower.add("minecraft:glass", 96).setTicked(true);
        var wall = Project.create("");
        var plan = new Site.Plan(new Site.Place("minecraft:overworld", 7), UUID.randomUUID(), "Mauer",
            new Site.Drawing("walls/north.litematic", new Placement(new BlockBox(1, 0, 0, 3, 4, 5), new BlockBox(0, 0, 0, 3, 4, 9), 3)));
        plan.put(3L, new Tally().add("minecraft:lantern", 5, 2), 71);
        plan.setHeight(3);
        var right = new BitSet();
        right.set(11);
        plan.setFittings(new Site.Fittings(right, new Tally().add("minecraft:painting", 2, 1)));
        wall.setSite(plan);
        wall.add("minecraft:lantern", 48).setPlanned(true);
        var notebook = new Notebook(List.of(tower, wall), null);
        notebook.setActive(wall);
        return notebook;
    }

    @Test
    void whatWasTakenOffTheNoteStaysOff() {
        var before = example();
        assertTrue(NotebookNbt.read(NotebookNbt.write(before)).isPinned());
        before.setPinned(false);
        assertFalse(NotebookNbt.read(NotebookNbt.write(before)).isPinned());
    }

    @Test
    void theArchiveStaysTheArchive() {
        var before = example();
        var wall = before.getActive();
        before.archive(wall);
        var after = NotebookNbt.read(NotebookNbt.write(before));
        assertEquals(List.of(false, true), after.getProjects().stream().map(Project::isArchived).toList());
        assertEquals("Leuchtturm", after.getActive().getName());
    }

    @Test
    void everythingComesBack() {
        Notebook before = example();
        var grass = before.getActive().add("minecraft:short_grass", 40);
        grass.setPlanned(true);
        before.getActive().exclude(grass);
        assertTrue(new NotebookStore(folder).save("play.example.org", before));
        var loaded = new NotebookStore(folder).load("play.example.org");
        assertNull(loaded.problem());
        assertEquals(NotebookNbt.write(before), NotebookNbt.write(loaded.notebook()));
        var tower = loaded.notebook().getProjects().getFirst();
        assertEquals("Leuchtturm", tower.getName());
        assertEquals("minecraft:lantern", tower.getIcon());
        assertTrue(tower.getMaterials().getFirst().isTicked());
        assertEquals(1, tower.getSite().getTally().get("minecraft:glass").built());
        var section = ((Site.Corners) tower.getSite()).getSection(-7L);
        assertEquals(2, section.getPalette().get(section.getBytes()[2 * 4095 + 1]).count("minecraft:stone_slab"));
        var wall = loaded.notebook().getActive();
        assertTrue(wall.getMaterials().getFirst().isPlanned());
        assertEquals(java.util.Set.of("minecraft:short_grass"), wall.getUnwanted());
        assertEquals(40, wall.getExcluded().getFirst().getGoal());
        assertEquals(((Site.Plan) before.getActive().getSite()).getDrawing(), ((Site.Plan) wall.getSite()).getDrawing());
        assertEquals(3, ((Site.Plan) wall.getSite()).getHeight());
        assertEquals(71, ((Site.Plan) wall.getSite()).getOpen(3L));
        assertTrue(((Site.Plan) wall.getSite()).getFittings().right().get(11));
        assertEquals(new Tally.Count(2, 1), wall.getSite().getTally().get("minecraft:painting"));
        assertEquals(new Tally.Count(5, 2), wall.getSite().getTally().get("minecraft:lantern"));
    }

    @Test
    void serversAreSeparate() {
        var store = new NotebookStore(folder);
        store.save("a", example());
        assertEquals(0, store.load("b").notebook().getProjects().size());
        assertNotEquals(store.file("a b"), store.file("a_b"));
    }

    @Test
    void theBackupHelpsWhenTheFileIsBroken() throws Exception {
        var store = new NotebookStore(folder);
        store.save("a", example());
        store.save("a", example());
        Files.writeString(store.file("a"), "broken");
        var loaded = store.load("a");
        assertEquals(NotebookStore.Problem.BACKUP_USED, loaded.problem());
        assertEquals(2, loaded.notebook().getProjects().size());
        try (var files = Files.list(folder)) {
            assertTrue(files.anyMatch(it -> it.getFileName().toString().contains(".broken-")));
        }
    }

    @Test
    void newerFilesStayAsTheyAre() throws Exception {
        var store = new NotebookStore(folder);
        store.save("a", example());
        var tag = NbtIo.readCompressed(store.file("a"), NbtAccounter.unlimitedHeap());
        tag.putInt("schema", 99);
        NbtIo.writeCompressed(tag, store.file("a"));
        byte[] before = Files.readAllBytes(store.file("a"));
        assertEquals(NotebookStore.Problem.NEWER_VERSION, store.load("a").problem());
        store.save("a", example());
        assertArrayEquals(before, Files.readAllBytes(store.file("a")));
    }
}
