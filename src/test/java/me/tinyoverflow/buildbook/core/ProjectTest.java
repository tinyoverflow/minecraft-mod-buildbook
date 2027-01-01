package me.tinyoverflow.buildbook.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProjectTest {
    @Test
    void amountsAreUsedInOrderAndNeverMoreThanNeeded() {
        var amounts = Amounts.of(new Material("quartz", 100), 40, 50, 30);
        assertEquals(new Amounts(100, 40, 0, 50, 10), amounts);
        assertTrue(amounts.isDone());
        assertEquals(100, amounts.percent());
    }

    @Test
    void tickedCountsAsDone() {
        var material = new Material("glass", 10);
        material.setTicked(true);
        var amounts = Amounts.of(material, 0, 3, 0);
        assertEquals(7, amounts.ticked());
        assertEquals(3, amounts.collected());
        assertTrue(amounts.isDone());
    }

    @Test
    void almostEverythingIsNotEverything() {
        assertEquals(99, Amounts.of(new Material("glass", 1000), 0, 999, 0).percent());
        assertEquals(0, Amounts.NONE.percent());
        assertFalse(Amounts.NONE.isDone());
    }

    @Test
    void aPlanDecidesOnlyAboutItsOwnMaterials() {
        var project = Project.create("Tower");
        project.add("torch", 5);
        project.add("quartz", 1);
        project.setSite(new Site.Plan(new Site.Place("minecraft:overworld", 7), UUID.randomUUID(), "Tower", null));
        project.plan(Map.of("quartz", 800, "glass", 96));
        assertEquals(List.of("torch", "quartz", "glass"), project.getMaterials().stream().map(Material::getItem).toList());
        assertEquals(800, project.find("quartz").orElseThrow().getGoal());
        project.plan(Map.of("glass", 90));
        assertEquals(List.of("torch", "glass"), project.getMaterials().stream().map(Material::getItem).toList());
        project.setSite(null);
        assertFalse(project.find("glass").orElseThrow().isPlanned());
        assertEquals(90, project.find("glass").orElseThrow().getGoal());
    }

    @Test
    void whatIsExcludedStaysOutUntilItComesBack() {
        var project = Project.create("Tower");
        project.setSite(new Site.Plan(new Site.Place("minecraft:overworld", 7), UUID.randomUUID(), "Tower", null));
        var needed = Map.of("quartz", 800, "grass", 300, "glass", 96);
        project.plan(needed);
        project.exclude(project.find("grass").orElseThrow());
        assertEquals(List.of("quartz", "glass"), items(project));
        assertEquals(java.util.Set.of("grass"), project.getUnwanted());
        project.plan(Map.of("quartz", 800, "grass", 310, "glass", 96));
        assertEquals(List.of("quartz", "glass"), items(project));
        assertEquals(310, project.getExcluded().getFirst().getGoal());
        project.include(project.getExcluded().getFirst());
        assertEquals(List.of("quartz", "grass", "glass"), items(project));
        assertTrue(project.getUnwanted().isEmpty());
        // The same as with the button for adding.
        project.exclude(project.find("glass").orElseThrow());
        assertEquals(96, project.add("glass", 1).getGoal());
        // What the player has written down themselves is removed instead.
        project.exclude(project.add("torch", 5));
        assertTrue(project.getExcluded().isEmpty());
        // Another schematic does not have it, and without one there is nothing to exclude.
        project.exclude(project.find("grass").orElseThrow());
        project.plan(Map.of("quartz", 1));
        assertTrue(project.getUnwanted().isEmpty());
        project.exclude(project.find("quartz").orElseThrow());
        project.setSite(null);
        assertTrue(project.getUnwanted().isEmpty());
    }

    private static List<String> items(Project project) { return project.getMaterials().stream().map(Material::getItem).toList(); }

    @Test
    void theIconIsTheFirstMaterialUntilOneIsChosen() {
        var project = Project.create("");
        assertNull(project.getIcon());
        project.add("glass", 1);
        assertEquals("glass", project.getIcon());
        project.setIcon("torch");
        assertEquals("torch", project.getIcon());
    }

    @Test
    void anotherProjectIsActiveIfTheActiveOneIsGone() {
        var notebook = new Notebook(List.of(), null);
        Project first = notebook.create();
        assertSame(first, notebook.getActive());
        Project second = notebook.create();
        notebook.setActive(second);
        notebook.remove(second);
        assertSame(first, notebook.getActive());
    }

    @Test
    void theNoteComesBackWithTheFirstNewProject() {
        var notebook = new Notebook(List.of(Project.create("Tower"), Project.create("Wall")), null);
        assertTrue(notebook.isPinned());
        notebook.setPinned(false);
        notebook.remove(notebook.getActive());
        assertFalse(notebook.isPinned());
        notebook.remove(notebook.getActive());
        assertTrue(notebook.isPinned());
    }

    @Test
    void theLastProjectCanBeDeleted() {
        var tower = Project.create("Tower");
        var notebook = new Notebook(List.of(tower), null);
        notebook.remove(tower);
        assertEquals(List.of(), notebook.getProjects());
        assertNotSame(tower, notebook.getActive());
        assertTrue(notebook.getActive().isBlank());
        // Also a new one without a name.
        notebook.remove(notebook.create());
        assertEquals(List.of(), notebook.getProjects());
    }

    @Test
    void writingOnTheNoteStartsAProject() {
        var notebook = new Notebook(List.of(Project.create("")), null);
        assertEquals(List.of(), notebook.getProjects());
        notebook.getActive().add("glass", 1);
        assertEquals(List.of(notebook.getActive()), notebook.getProjects());
    }

    @Test
    void nobodyWorksOnWhatIsInTheArchive() {
        var tower = Project.create("Tower");
        var wall = Project.create("Wall");
        var notebook = new Notebook(List.of(tower, wall), null);
        notebook.setPinned(false);
        notebook.archive(tower);
        assertSame(wall, notebook.getActive());
        assertEquals(List.of(wall), notebook.getOpen());
        assertEquals(List.of(tower, wall), notebook.getProjects());
        notebook.setActive(tower);
        assertSame(wall, notebook.getActive());
        assertFalse(notebook.isPinned());
        // Without any other there is an empty one, as if there were no projects.
        notebook.archive(wall);
        assertTrue(notebook.getActive().isBlank());
        assertTrue(notebook.isPinned());
        assertEquals(List.of(tower, wall), notebook.getProjects());
        notebook.restore(wall);
        assertSame(wall, notebook.getActive());
        notebook.restore(tower);
        assertSame(wall, notebook.getActive());
    }

    @Test
    void aNewProjectNextToTheArchiveIsActive() {
        var tower = Project.create("Tower");
        var notebook = new Notebook(List.of(tower), null);
        notebook.archive(tower);
        Project now = notebook.create();
        assertSame(now, notebook.getActive());
        assertEquals(List.of(tower, now), notebook.getProjects());
    }
}
