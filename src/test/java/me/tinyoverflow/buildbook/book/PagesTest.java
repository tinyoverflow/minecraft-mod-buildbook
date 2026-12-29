package me.tinyoverflow.buildbook.book;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeSet;
import me.tinyoverflow.bookbinder.api.xml.XmlPage;
import me.tinyoverflow.buildbook.Buildbook;
import org.junit.jupiter.api.Test;

/** Finds typos in the pages without starting the game. */
class PagesTest {
    private static final Map<String, Class<?>> PAGES = Map.of("note", NotePage.class, "item", NotePage.class, "projects", ProjectsPage.class, "project", ProjectsPage.class,
        "schematics", SchematicsPage.class, "schematic", SchematicsPage.class);

    @Test
    void everyPageFitsItsModel() {
        Parts.register();
        PAGES.forEach((name, model) -> XmlPage.check(Buildbook.id(name), model));
    }

    @Test
    void noPageIsMissingHere() {
        var files = new File("src/main/resources/assets/buildbook/bookbinder").list();
        assertEquals(new TreeSet<>(PAGES.keySet()), new TreeSet<>(Arrays.stream(files).map(it -> it.replace(".xml", "")).toList()));
    }
}
