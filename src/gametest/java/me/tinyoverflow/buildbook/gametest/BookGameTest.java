package me.tinyoverflow.buildbook.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.Design;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.xml.XmlPage;
import me.tinyoverflow.bookbinder.internal.BookHeight;
import me.tinyoverflow.bookbinder.internal.Config;
import me.tinyoverflow.buildbook.NoteHud;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;


/** Writes things down, looks for them and changes them in the book. */
public final class BookGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        var player = new Player(context);
        player.run(client -> Config.get().setBookHeight(BookHeight.COMPACT));
        player.german();
        var builder = context.worldBuilder();
        var world = builder.create();
        try (world) {
            player.window(1680, 944, 4);
            player.platform(world);
            empty(player);
            add(player);
            demo(player);
            note(player, world);
            projects(player);
            designs(player);
            hud(player);
            settings(player);
            remove(player);
        }
        try (var again = world.getWorldSave().open()) {
            again.getConnection().waitForChunksRender();
            player.run(client -> check(Session.getNotebook().getProjects().size() == 2 && active().getName().equals("Haus am See") && active().getMaterials().size() == 8,
                "After joining again: " + Session.getNotebook().getProjects().size() + " " + active().getName() + " " + active().getMaterials().size()));
            removeLast(player);
        }
        player.run(client -> check(Session.getNotebook() == null, "Still there after leaving"));
    }

    private static void empty(Player player) {
        player.press(InputConstants.KEY_J);
        player.context().waitForScreen(BuildScreen.class);
        player.away();
        player.run(client -> check(((BuildScreen) client.gui.screen()).getTab().id().equals(BuildScreen.PROJECTS), "Without a project the book does not open at the projects"));
        player.context().takeScreenshot("book-empty-projects");
        player.tab(BuildScreen.NOTE);
        player.context().takeScreenshot("book-empty");
    }

    private static void add(Player player) {
        var context = player.context();
        var sheet = player.sheet(player.widget(it -> it.note.left, "add"));
        player.away();
        context.takeScreenshot("book-add");
        context.getInput().typeChars("glass pane");
        context.waitTicks(3);
        context.takeScreenshot("book-add-search");
        player.press(InputConstants.KEY_RETURN);
        context.waitFor(client -> !sheet.isShowing());
        context.waitTicks(4);
        player.run(client -> check(active().getMaterials().size() == 1 && active().getMaterials().getFirst().getGoal() == 64, active().getMaterials().size() + " materials"));
        // The number can be typed right away.
        context.getInput().typeChars("150");
        player.press(InputConstants.KEY_RETURN);
        player.run(client -> check(active().getMaterials().getFirst().getGoal() == 150, "Goal " + active().getMaterials().getFirst().getGoal()));
        context.takeScreenshot("book-added");
        player.run(client -> active().getMaterials().forEach(active()::remove));
    }

    private static void demo(Player player) {
        player.run(client -> {
            var house = active();
            house.setName("Haus am See");
            house.add("minecraft:oak_planks", 800);
            house.add("minecraft:stone_bricks", 1280);
            house.add("minecraft:glass_pane", 96);
            house.add("minecraft:oak_stairs", 192);
            house.add("minecraft:lantern", 24);
            house.add("minecraft:waxed_exposed_cut_copper_stairs", 100_000);
            house.add("minecraft:torch", 32);
            house.add("minecraft:door_of_another_mod", 3);
            house.find("minecraft:lantern").orElseThrow().setTicked(true);
            var farm = Session.getNotebook().create();
            farm.setName("Eisenfarm mit einem ziemlich langen Namen");
            farm.add("minecraft:hopper", 40);
            Session.getNotebook().create();
            Session.changed();
        });
    }

    private static void note(Player player, TestSingleplayerContext world) {
        var context = player.context();
        world.getServer().runCommand("give @a minecraft:oak_planks 320");
        world.getServer().runCommand("give @a minecraft:torch 32");
        context.waitTicks(10);
        player.open();
        player.run(client -> check(((BuildScreen) client.gui.screen()).getTab().id().equals(BuildScreen.NOTE), "The book does not open at the note"));
        context.takeScreenshot("note");
        player.click(player.entry(it -> it.note.left, "list", 5));
        player.away();
        context.takeScreenshot("note-long");
        player.point(it -> it.note.right, "goal");
        context.takeScreenshot("note-goal");
        player.click(it -> it.note.right, "tick");
        player.run(client -> check(active().getMaterials().getLast().isTicked(), "Not ticked"));
        player.click(it -> it.note.right, "tick");
        player.run(client -> check(!active().getMaterials().getLast().isTicked(), "Still ticked"));
        context.getInput().typeChars("planks");
        player.away();
        context.takeScreenshot("note-search");
        for (int i = 0; i < 6; i++) context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
        context.waitTicks(3);
    }

    /** The search, the button next to it and the list are at the same place on every page, so nothing jumps. */
    private static void aligned(Player player) {
        var note = areas(player, it -> it.note.left, "add");
        player.tab(BuildScreen.PROJECTS);
        var projects = areas(player, it -> it.projects.left, "create");
        check(projects.equals(note), "The projects are at " + projects + ", but the note is at " + note);
        player.tab(BuildScreen.SCHEMATICS);
        var schematics = areas(player, it -> it.schematics.left, "add");
        check(schematics.get(1).equals(note.get(1)), "The button of the schematics is at " + schematics.get(1) + ", but the note has it at " + note.get(1));
        for (int i = 0; i < 3; i++) check(schematics.get(i).y() == note.get(i).y(), "The schematics are at " + schematics + ", but the note is at " + note);
        for (var it : List.of(note, projects, schematics)) check(it.get(0).y() == it.get(1).y() && it.get(0).h() == it.get(1).h(), "The search and its button differ: " + it);
    }

    private static List<Area> areas(Player player, Function<BuildScreen, XmlPage> page, String button) {
        player.context().waitTicks(3);
        return Stream.of("search", button, "list").map(name -> player.get(client -> page.apply((BuildScreen) client.gui.screen()).find(name, BookWidget.class).orElseThrow().getArea())).toList();
    }

    private static void projects(Player player) {
        var context = player.context();
        aligned(player);
        player.tab(BuildScreen.PROJECTS);
        context.takeScreenshot("projects");
        player.point(player.entry(it -> it.projects.right, "materials", 1));
        context.takeScreenshot("projects-material");
        player.click(player.entry(it -> it.projects.left, "list", 1));
        player.away();
        context.takeScreenshot("projects-other");
        player.click(it -> it.projects.right, "pin");
        player.run(client -> check(active().getName().startsWith("Eisenfarm"), "Active: " + active().getName()));
        player.click(player.entry(it -> it.projects.left, "list", 0));
        player.click(it -> it.projects.right, "pin");
        player.run(client -> check(Session.getNotebook().isPinned(), "Not on the note"));
        player.click(it -> it.projects.right, "pin");
        player.run(client -> check(!Session.getNotebook().isPinned() && active() == Session.getNotebook().getProjects().getFirst(), "Still on the note"));
        player.away();
        context.takeScreenshot("projects-unpinned");
        player.close();
        context.waitTicks(5);
        context.takeScreenshot("note-unpinned");
        player.open();
        player.tab(BuildScreen.PROJECTS);
        player.click(it -> it.projects.right, "pin");
        player.sheet(player.widget(it -> it.projects.right, "icon"));
        player.away();
        context.takeScreenshot("projects-icon");
        player.press(InputConstants.KEY_ESCAPE);
        context.waitTicks(10);
        player.sheet(player.widget(it -> it.projects.right, "site"));
        player.away();
        context.takeScreenshot("projects-site");
        player.press(InputConstants.KEY_ESCAPE);
        context.waitTicks(10);
        player.sheet(player.widget(it -> it.projects.right, "add"));
        player.away();
        context.takeScreenshot("projects-add");
        player.press(InputConstants.KEY_ESCAPE);
        context.waitTicks(10);
    }

    private static void designs(Player player) {
        var context = player.context();
        player.run(client -> Config.get().setDesign(Design.DARK));
        player.away();
        context.takeScreenshot("projects-dark");
        player.tab(BuildScreen.NOTE);
        context.takeScreenshot("note-dark");
        player.run(client -> Config.get().setDesign(Design.LIGHT));
        // The smallest window of Minecraft.
        player.window(1280, 960, 4);
        player.away();
        context.takeScreenshot("note-small");
        player.window(1680, 944, 4);
    }

    private static void hud(Player player) {
        player.run(client -> {
            String done = net.minecraft.network.chat.Component.translatable("buildbook.toast.all").getString();
            int width = NoteHud.width(new NoteHud.Content("", 100, java.util.List.of(), 0, true));
            check(width >= client.font.width(done) + 24, "“" + done + "” does not fit on the note");
        });
        var context = player.context();
        player.close();
        context.waitTicks(20);
        context.takeScreenshot("hud-paper");
        player.run(client -> me.tinyoverflow.buildbook.settings.Config.NOTE.set(me.tinyoverflow.buildbook.settings.Config.Note.PLAIN));
        player.run(client -> me.tinyoverflow.buildbook.settings.Config.SIDE.set(me.tinyoverflow.buildbook.settings.Config.Side.RIGHT));
        context.waitTicks(5);
        context.takeScreenshot("hud-plain");
        player.run(client -> me.tinyoverflow.buildbook.settings.Config.NOTE.set(me.tinyoverflow.buildbook.settings.Config.Note.PAPER));
        player.run(client -> me.tinyoverflow.buildbook.settings.Config.SIDE.set(me.tinyoverflow.buildbook.settings.Config.Side.LEFT));
    }

    private static void settings(Player player) {
        var context = player.context();
        player.open();
        player.click(player.get(client -> ((BuildScreen) client.gui.screen()).getSettingsTabArea()));
        player.away();
        context.takeScreenshot("settings");
        // Every category, in both languages, and nothing may be cut off.
        player.window(1920, 1080, 3);
        var height = player.get(client -> me.tinyoverflow.bookbinder.internal.Config.get().bookHeight());
        player.run(client -> me.tinyoverflow.bookbinder.internal.Config.get().setBookHeight(me.tinyoverflow.bookbinder.internal.BookHeight.AUTOMATIC));
        context.waitTicks(5);
        for (String language : List.of("en_us", "de_de")) {
            player.language(language);
            for (int i = 0; i < 8; i++) {
                // The groups have titles, but the first category has none.
                int titles = i == 0 ? 0 : i < 3 ? 1 : i < 6 ? 2 : 3;
                player.point(60, 59 + 19 * i + 21 * titles);
                context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                player.away();
                context.takeScreenshot("settings-" + language + "-" + i);
            }
        }
        // In this window the book lies between two pixels. The frame of the last entry has to be complete there too.
        player.run(client -> me.tinyoverflow.bookbinder.internal.Config.get().setBookHeight(me.tinyoverflow.bookbinder.internal.BookHeight.COMPACT));
        player.window(1280, 729, 3);
        player.point(100, 120);
        context.getInput().scroll(-50);
        context.waitTicks(20);
        player.point(60, 172);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(10);
        context.takeScreenshot("settings-last");
        context.getInput().scroll(50);
        context.waitTicks(20);
        player.window(1920, 1080, 3);
        player.run(client -> me.tinyoverflow.bookbinder.internal.Config.get().setBookHeight(height));
        context.waitTicks(5);
        player.point(60, 59 + 19 + 21);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        // The style, with the preview on the sheet next to the book. It has to fit in every window.
        for (int[] window : new int[][] {{1680, 944, 3}, {1280, 720, 3}, {1920, 1080, 4}, {1280, 720, 2}}) {
            player.window(window[0], window[1], window[2]);
            for (var style : me.tinyoverflow.buildbook.settings.Config.Note.values()) {
                player.run(client -> me.tinyoverflow.buildbook.settings.Config.NOTE.set(style));
                player.point(294, 43);
                context.waitTicks(15);
                context.takeScreenshot("settings-" + style.name().toLowerCase(java.util.Locale.ROOT) + "-" + window[0] + "-" + window[2]);
            }
        }
        player.run(client -> me.tinyoverflow.buildbook.settings.Config.NOTE.set(me.tinyoverflow.buildbook.settings.Config.Note.PAPER));
        player.window(1680, 944, 4);
        player.close();
    }

    private static void remove(Player player) {
        var context = player.context();
        player.open();
        player.tab(BuildScreen.PROJECTS);
        player.click(player.entry(it -> it.projects.left, "list", 2));
        var question = player.sheet(player.widget(it -> it.projects.right, "delete"));
        player.away();
        context.takeScreenshot("projects-delete");
        player.confirm(question);
        player.run(client -> check(Session.getNotebook().getProjects().size() == 2, "Not deleted"));
        player.tab(BuildScreen.NOTE);
        question = player.sheet(player.widget(it -> it.note.right, "remove"));
        player.away();
        context.takeScreenshot("note-remove");
        player.press(InputConstants.KEY_ESCAPE);
        player.run(client -> check(active().getMaterials().size() == 8, "Removed without a confirmation"));
        player.close();
    }

    /** Everything is ticked, and it is the only project. */
    private static void removeLast(Player player) {
        var context = player.context();
        player.run(client -> {
            Session.getNotebook().remove(Session.getNotebook().getProjects().getLast());
            active().getMaterials().forEach(it -> it.setTicked(true));
            Session.changed();
        });
        player.open();
        player.tab(BuildScreen.PROJECTS);
        context.takeScreenshot("projects-last");
        player.confirm(player.sheet(player.widget(it -> it.projects.right, "delete")));
        context.takeScreenshot("projects-last-deleted");
        player.run(client -> check(Session.getNotebook().getProjects().isEmpty(), "The last project is still there"));
        player.tab(BuildScreen.NOTE);
        context.takeScreenshot("note-last-deleted");
        player.tab(BuildScreen.PROJECTS);
        player.click(it -> it.projects.left, "create");
        context.getInput().typeChars("Turm");
        context.waitTicks(3);
        context.takeScreenshot("projects-first");
        player.run(client -> check(Session.getNotebook().getProjects().size() == 1 && active().getName().equals("Turm"), "No new project: " + active().getName()));
        player.confirm(player.sheet(player.widget(it -> it.projects.right, "delete")));
        player.run(client -> check(Session.getNotebook().getProjects().isEmpty(), "The new project is still there"));
        player.close();
    }
}
