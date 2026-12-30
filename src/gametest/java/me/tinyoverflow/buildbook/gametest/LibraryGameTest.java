package me.tinyoverflow.buildbook.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.Design;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.ContextMenu;
import me.tinyoverflow.bookbinder.api.widget.DataGrid;
import me.tinyoverflow.bookbinder.api.widget.EntryView;
import me.tinyoverflow.bookbinder.api.widget.TextButton;
import me.tinyoverflow.bookbinder.api.widget.TreeView;
import me.tinyoverflow.bookbinder.internal.selection.SelectionTool;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.book.ImportButton;
import me.tinyoverflow.buildbook.book.SchematicTree;
import me.tinyoverflow.buildbook.book.SchematicView;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.settings.Config;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import static me.tinyoverflow.buildbook.gametest.Player.check;


/** Looks at schematics in the book, and puts them in order. */
public final class LibraryGameTest implements FabricClientGameTest {
    private static final String HOUSE = "Dorf/Häuser/Kleines Haus.nbt";

    @Override
    public void runTest(ClientGameTestContext context) {
        var player = new Player(context);
        player.german();
        clear();
        try (var world = context.worldBuilder().create()) {
            player.window(1680, 944, 4);
            player.platform(world);
            nothing(player);
            write();
            look(player);
            others(player);
            place(player);
            arrange(player);
            drag(player);
            choose(player);
            menu(player);
            delete(player);
            drop(player);
        } finally {
            clear();
        }
    }

    /** The folder of the tests, not the one of the player. */
    private static void clear() {
        var folder = SchematicFiles.getFolder();
        if (!Files.isDirectory(folder)) return;
        try (var files = Files.walk(folder)) {
            for (var it : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(it);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Four towers, and walls between them. */
    private static Map<BlockPos, BlockState> castle() {
        var all = new LinkedHashMap<BlockPos, BlockState>();
        for (int x = 0; x < 48; x++) for (int z = 0; z < 48; z++) {
            all.put(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
            int dx = Math.min(Math.abs(x - 6), Math.abs(x - 41));
            int dz = Math.min(Math.abs(z - 6), Math.abs(z - 41));
            double far = Math.hypot(dx, dz);
            boolean wall = (x == 6 || x == 41 || z == 6 || z == 41) && x >= 6 && x <= 41 && z >= 6 && z <= 41;
            int height = far <= 5.5 && far > 4.4 ? 20 : wall ? 10 : 0;
            for (int y = 1; y <= height; y++) all.put(new BlockPos(x, y, z), (y % 7 == 5 ? Blocks.POLISHED_ANDESITE : Blocks.STONE_BRICKS).defaultBlockState());
            for (int y = 0; y < 7; y++) if (far <= 6.5 - y) all.put(new BlockPos(x, 21 + y, z), Blocks.DARK_OAK_PLANKS.defaultBlockState());
        }
        return all;
    }

    private static void write() {
        SchematicGameTest.write(HOUSE, SchematicGameTest.house(), 7, 6, 5);
        SchematicGameTest.write("Dorf/Brunnen.nbt", Map.of(BlockPos.ZERO, Blocks.WATER_CAULDRON.defaultBlockState()), 1, 1, 1);
        SchematicGameTest.write("Burg.nbt", castle(), 48, 28, 48);
        try {
            Files.writeString(SchematicFiles.getFolder().resolve("Kaputt.litematic"), "?");
            Files.createDirectories(SchematicFiles.getFolder().resolve("Schiffe"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void nothing(Player player) {
        player.open();
        player.tab(BuildScreen.SCHEMATICS);
        player.context().takeScreenshot("library-empty");
        player.close();
    }

    @SuppressWarnings("unchecked")
    private static TreeView<SchematicTree.Node> tree(Screen screen) { return ((BuildScreen) screen).schematics.left.find("list", TreeView.class).orElseThrow(); }

    private static List<String> rows(Player player) {
        return player.get(client -> tree(client.gui.screen()).getEntries().stream().map(SchematicTree.Node::getPath).toList());
    }

    private static void rows(Player player, String... expected) {
        var rows = rows(player);
        check(rows.equals(List.of(expected)), "Rows: " + rows);
    }

    private static void click(Player player, String path) {
        int index = rows(player).indexOf(path);
        check(index >= 0, path + " is not in " + rows(player));
        player.click(player.get(client -> {
            var tree = tree(client.gui.screen());
            return tree.getEntryArea(tree.getEntries().get(index));
        }));
        player.away();
    }

    private static SchematicView view(Player player) { return (SchematicView) player.widget(it -> it.schematics.right, "view"); }

    private static void ready(Player player) {
        var view = view(player);
        player.context().waitFor(client -> view.isReady());
        player.context().waitTicks(3);
    }

    private static String selected(Player player) { return player.get(client -> ((BuildScreen) client.gui.screen()).schematics.getSelected().path()); }

    private static void look(Player player) {
        var context = player.context();
        var input = context.getInput();
        player.open();
        player.tab(BuildScreen.SCHEMATICS);
        rows(player, "Dorf", "Schiffe", "Burg.nbt", "Kaputt.litematic");
        ready(player);
        context.takeScreenshot("library-castle");
        click(player, "Dorf");
        rows(player, "Dorf", "Dorf/Häuser", "Dorf/Brunnen.nbt", "Schiffe", "Burg.nbt", "Kaputt.litematic");
        context.takeScreenshot("library-folder");
        click(player, "Dorf/Häuser");
        click(player, HOUSE);
        ready(player);
        context.takeScreenshot("library-house");

        var view = view(player);
        var area = player.area(view);
        double turn = player.get(client -> view.getTurn());
        player.point(area);
        input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
        player.point(area.getCenterX() + 40, area.getCenterY() - 10);
        input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        input.scroll(3);
        context.waitTicks(10);
        player.run(client -> check(Math.abs(view.getTurn() - turn - 80) < 3 && view.getTilt() < 20 && view.getZoom() > 1.5, "Turned: " + view.getTurn() + " " + view.getTilt() + " " + view.getZoom()));
        player.point(player.get(client -> view.getResetArea()));
        context.waitTicks(10);
        context.takeScreenshot("library-turned");
        player.click(player.get(client -> view.getResetArea()));
        player.away();
        player.run(client -> check(view.getTurn() == turn && view.getZoom() == 1, "It is not reset"));

        player.point(player.get(client -> view.getLightArea()));
        context.waitTicks(10);
        context.takeScreenshot("library-day");
        player.click(player.get(client -> view.getLightArea()));
        context.waitTicks(20);
        player.run(client -> check(Config.MODEL_NIGHT.get() && view.getTurn() == turn, "It is not night"));
        player.away();
        context.takeScreenshot("library-night");
        player.run(client -> Config.MODEL_LIGHT.set(false));
        context.waitTicks(3);
        ready(player);
        context.takeScreenshot("library-unlit");
        player.run(client -> {
            Config.MODEL_LIGHT.set(true);
            Config.MODEL_NIGHT.set(false);
        });
        context.waitTicks(20);

        player.sheet(player.widget(it -> it.schematics.right, "all"));
        player.away();
        context.takeScreenshot("library-materials");
        player.press(InputConstants.KEY_ESCAPE);
        context.waitTicks(10);
    }

    private static void others(Player player) {
        var context = player.context();
        click(player, "Kaputt.litematic");
        context.waitTicks(10);
        context.takeScreenshot("library-broken");
        click(player, "Burg.nbt");
        ready(player);
        player.run(client -> me.tinyoverflow.bookbinder.internal.Config.get().setDesign(Design.DARK));
        context.waitTicks(5);
        context.takeScreenshot("library-dark");
        player.run(client -> me.tinyoverflow.bookbinder.internal.Config.get().setDesign(Design.LIGHT));
        player.window(960, 540, 2);
        context.waitTicks(5);
        ready(player);
        context.takeScreenshot("library-small");
        player.window(1680, 944, 4);
        player.run(client -> Config.MODEL.set(false));
        context.waitTicks(3);
        context.takeScreenshot("library-plain");
        player.run(client -> Config.MODEL.set(true));
        player.click(it -> it.schematics.left, "list");
    }

    /** Once without a place, and once with one. */
    private static void place(Player player) {
        var context = player.context();
        click(player, HOUSE);
        ready(player);
        int before = player.get(client -> Session.getNotebook().getProjects().size());
        for (boolean done : new boolean[] {false, true}) {
            player.click(it -> it.schematics.right, "place");
            context.waitFor(client -> SelectionTool.isActive() && client.gui.screen() == null);
            context.waitTicks(10);
            if (done) context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
            else player.press(InputConstants.KEY_ESCAPE);
            context.waitForScreen(BuildScreen.class);
            context.waitTicks(5);
            int now = player.get(client -> Session.getNotebook().getProjects().size());
            check(now == before + (done ? 1 : 0), "Projects: " + now);
            player.run(client -> check((((BuildScreen) client.gui.screen()).getTab().id().equals(BuildScreen.PROJECTS)) == done, "Another tab is open"));
        }
        player.run(client -> check(Session.getNotebook().getProjects().getLast().getName().equals("Kleines Haus"), "Name: " + Session.getNotebook().getProjects().getLast().getName()));
        context.waitTicks(30);
        player.away();
        context.takeScreenshot("library-placed");
        player.tab(BuildScreen.SCHEMATICS);
    }

    private static String planned(Player player) {
        return player.get(client -> ((Site.Plan) Session.getNotebook().getProjects().getLast().getSite()).getDrawing().file());
    }

    private static void type(Player player, String name) {
        var input = player.context().getInput();
        player.click(it -> it.schematics.right, "name");
        input.pressKey(InputConstants.KEY_END);
        for (int i = 0; i < 30; i++) input.pressKey(InputConstants.KEY_BACKSPACE);
        input.typeChars(name);
        player.context().waitTicks(3);
    }

    private static void arrange(Player player) {
        var context = player.context();
        click(player, HOUSE);
        type(player, "Haus am See");
        player.away();
        context.takeScreenshot("library-rename");
        player.press(InputConstants.KEY_RETURN);
        check(selected(player).equals("Dorf/Häuser/Haus am See.nbt") && planned(player).equals(selected(player)), "Renamed: " + selected(player) + " " + planned(player));

        // Somebody else has that name already.
        type(player, "Haus am See");
        click(player, "Burg.nbt");
        type(player, "Kaputt");
        player.click(it -> it.schematics.right, "rename");
        check(selected(player).equals("Kaputt.nbt"), "Another ending is another name: " + selected(player));
        type(player, "Burg");
        player.press(InputConstants.KEY_RETURN);

        var move = player.widget(it -> it.schematics.right, "move");
        var sheet = player.sheet(move);
        player.away();
        context.takeScreenshot("library-move");
        var area = player.get(client -> sheet.getArea());
        // The last one is for the ships.
        player.click(new Area(area.x(), area.y() + area.h() - 14, area.w(), 10));
        context.waitTicks(10);
        check(selected(player).equals("Schiffe/Burg.nbt"), "Moved: " + selected(player));

        click(player, "Dorf");
        click(player, "Dorf");
        player.click(it -> it.schematics.left, "create");
        check(selected(player).equals("Dorf/Neuer Ordner"), "Created: " + selected(player));
        player.away();
        context.takeScreenshot("library-created");
        click(player, "Dorf");
        type(player, "Stadt");
        player.press(InputConstants.KEY_RETURN);
        check(planned(player).equals("Stadt/Häuser/Haus am See.nbt"), "The project does not follow the folder: " + planned(player));
        check(player.get(client -> SchematicFiles.exists(planned())), "The file is not there");
    }

    private static void drag(Player player, String path, String target) {
        var input = player.context().getInput();
        var areas = Stream.of(path, target).map(it -> player.get(client -> {
            var tree = tree(client.gui.screen());
            return tree.getEntryArea(tree.getEntries().stream().filter(node -> node.getPath().equals(it)).findFirst().orElseThrow());
        })).toList();
        player.point(areas.getFirst());
        input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
        player.point(areas.getFirst().getCenterX() + 8, areas.getFirst().getCenterY());
        player.point(areas.getLast());
        player.context().waitTicks(2);
        player.context().takeScreenshot("library-drag");
        input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        player.context().waitTicks(5);
    }

    /** Into another folder and back, the project follows. */
    private static void drag(Player player) {
        open(player, "Stadt", true);
        drag(player, "Stadt/Häuser", "Schiffe");
        check(selected(player).equals("Schiffe/Häuser") && planned(player).equals("Schiffe/Häuser/Haus am See.nbt"), "Dragged: " + selected(player) + " " + planned(player));
        drag(player, "Schiffe/Häuser", "Stadt");
        check(planned(player).equals("Stadt/Häuser/Haus am See.nbt"), "Dragged back: " + planned(player));
        open(player, "Schiffe", true);
        drag(player, "Schiffe/Burg.nbt", "Kaputt.litematic");
        check(selected(player).equals("Burg.nbt"), "Out of the folder: " + selected(player));
        drag(player, "Burg.nbt", "Schiffe");
        open(player, "Stadt", false);
    }

    private static void open(Player player, String folder, boolean open) {
        if (rows(player).stream().anyMatch(it -> it.startsWith(folder + "/")) != open) click(player, folder);
    }

    private static List<BookWidget> all(BookWidget widget) {
        return Stream.concat(Stream.of(widget), widget.getChildren().stream().flatMap(it -> all(it).stream())).toList();
    }

    /** With the note in the book. */
    private static void choose(Player player) {
        var context = player.context();
        var downloads = SchematicFiles.getFolder().resolveSibling("Heruntergeladen");
        try {
            Files.createDirectories(downloads);
            Files.copy(SchematicFiles.getFolder().resolve("Stadt/Häuser/Haus am See.nbt"), downloads.resolve("Landhaus.nbt"), StandardCopyOption.REPLACE_EXISTING);
            Files.copy(SchematicFiles.getFolder().resolve("Schiffe/Burg.nbt"), downloads.resolve("Wasserburg.nbt"), StandardCopyOption.REPLACE_EXISTING);
            Files.writeString(downloads.resolve("Kaputt.schem"), "?");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        player.run(client -> Config.IMPORT_FOLDER.set(downloads.toString()));
        click(player, "Kaputt.litematic");
        player.click(it -> it.schematics.left, "add");
        var picker = ((ImportButton) player.widget(it -> it.schematics.left, "add")).getPicker();
        context.waitFor(client -> picker.getFolder() != null);
        context.waitTicks(20);
        player.away();
        context.takeScreenshot("library-import-empty");
        for (String name : List.of("Kaputt.schem", "Wasserburg.nbt", "Landhaus.nbt")) {
            var area = player.get(client -> {
                var list = (DataGrid<?>) all(picker.getOverlay()).stream().filter(DataGrid.class::isInstance).findFirst().orElseThrow();
                return rowOf(list, name);
            });
            // At the left edge there is the box for choosing several.
            player.click(name.startsWith("K") ? area : new Area(area.x(), area.y(), 14, area.h()));
            context.waitTicks(name.startsWith("W") ? 60 : 30);
            player.away();
            context.takeScreenshot("library-import-" + name.substring(0, name.indexOf('.')).toLowerCase(java.util.Locale.ROOT));
        }
        player.run(client -> check(picker.getChosen().size() == 2, "Chosen: " + picker.getChosen()));
        var buttons = player.get(client -> all(picker.getOverlay()).stream().filter(TextButton.class::isInstance).toList());
        player.click(player.area(buttons.getLast()));
        context.waitTicks(20);
        check(rows(player).containsAll(List.of("Landhaus.nbt", "Wasserburg.nbt")), "Imported: " + rows(player));
        player.away();
        context.takeScreenshot("library-imported");
    }

    private static <T> Area rowOf(DataGrid<T> list, String name) {
        return list.getEntryArea(list.getEntries().stream().filter(it -> it.toString().contains("name=" + name)).findFirst().orElseThrow());
    }

    private static String planned() { return ((Site.Plan) Session.getNotebook().getProjects().getLast().getSite()).getDrawing().file(); }

    private static ContextMenu menu(Player player, String path) {
        var tree = player.get(client -> tree(client.gui.screen()));
        player.rightClick(player.get(client -> {
            if (path != null) return tree.getEntryArea(tree.getEntries().get(rows(player, tree).indexOf(path)));
            // Below all entries.
            var last = tree.getEntryArea(tree.getEntries().getLast());
            return new Area(last.x(), last.y() + last.h() + 2, last.w(), 6);
        }));
        var menu = player.get(client -> (ContextMenu) tree.getOverlay());
        player.context().waitFor(client -> menu.acceptsClick(true));
        player.context().waitTicks(8);
        return menu;
    }

    private static List<String> rows(Player player, TreeView<SchematicTree.Node> tree) { return tree.getEntries().stream().map(SchematicTree.Node::getPath).toList(); }

    private static void choose(Player player, ContextMenu menu, String key) {
        String label = player.get(client -> Component.translatable("buildbook.schematics." + key).getString());
        choose(player, menu, menu.getEntries().stream().map(it -> it.getLabel().getString()).toList().indexOf(label), key);
    }

    private static void choose(Player player, ContextMenu menu, int index, String what) {
        check(index >= 0, "There is no " + what);
        player.click(player.get(client -> menu.getEntryArea(index)));
    }

    private static void menu(Player player) {
        var context = player.context();
        var menu = menu(player, "Landhaus.nbt");
        check(selected(player).equals("Landhaus.nbt") && menu.getEntries().size() == 5, "Selected: " + selected(player) + ", " + menu.getEntries().size());
        context.waitFor(client -> menu.getEntries().getFirst().isEnabled());
        player.point(menu.getEntryArea(1));
        context.takeScreenshot("library-menu");
        choose(player, menu, "move.menu");
        context.waitTicks(3);
        check(!menu.getEntries().get(1).isEnabled(), "It is there already");
        player.point(menu.getEntryArea(2));
        context.takeScreenshot("library-menu-move");
        choose(player, menu, menu.getEntries().stream().map(it -> it.getLabel().getString()).toList().indexOf("Schiffe"), "folder");
        context.waitTicks(20);
        check(Files.exists(SchematicFiles.getFolder().resolve("Schiffe/Landhaus.nbt")), "Not moved");

        // The question is the same as the one of the button.
        choose(player, menu(player, "Wasserburg.nbt"), "delete.menu");
        var question = player.widget(it -> it.schematics.right, "delete").getOverlay();
        context.waitFor(client -> question.acceptsClick(true));
        player.confirm(question);
        check(!Files.exists(SchematicFiles.getFolder().resolve("Wasserburg.nbt")), "Not deleted");

        var folder = menu(player, "Schiffe");
        check(folder.getEntries().size() == 5 && !folder.getEntries().getLast().isEnabled(), "A folder with something in it can be deleted");
        player.away();
        context.takeScreenshot("library-menu-folder");
        player.press(InputConstants.KEY_ESCAPE);
        context.waitTicks(10);
        choose(player, menu(player, "Schiffe"), "rename");
        context.waitTicks(3);
        check(player.get(client -> client.gui.screen().getFocused()) instanceof net.minecraft.client.gui.components.EditBox, "The name cannot be typed");

        var empty = menu(player, null);
        check(empty.getEntries().size() == 3, "Next to all entries: " + empty.getEntries().size());
        player.away();
        context.takeScreenshot("library-menu-empty");
        player.press(InputConstants.KEY_ESCAPE);
        context.waitTicks(10);
    }

    private static void delete(Player player) {
        var context = player.context();
        // It was closed before it got its new name.
        click(player, "Stadt");
        click(player, "Stadt/Häuser/Haus am See.nbt");
        var question = player.sheet(player.widget(it -> it.schematics.right, "delete"));
        player.away();
        context.takeScreenshot("library-delete");
        player.confirm(question);
        check(!Files.exists(SchematicFiles.getFolder().resolve("Stadt/Häuser/Haus am See.nbt")), "It is still there");
        click(player, "Stadt/Neuer Ordner");
        player.confirm(player.sheet(player.widget(it -> it.schematics.right, "delete")));
        check(!rows(player).contains("Stadt/Neuer Ordner"), "The folder is still there");

        // Something from outside of the game.
        SchematicGameTest.write("Neu/Von außen.nbt", SchematicGameTest.house(), 7, 6, 5);
        for (int i = 0; i < 100 && !rows(player).contains("Neu"); i++) context.waitTick();
        check(rows(player).contains("Neu"), "New files are not found");
        player.close();
    }

    /** Like Minecraft does it when the player lets go of files above the window. */
    private static void drop(Player player, Path... files) {
        player.run(client -> client.mouseHandler.onDrop(client.getWindow().handle(), Stream.of(files).map(Path::toString).toList()));
        player.context().waitTicks(20);
    }

    private static void drop(Player player) {
        var context = player.context();
        try {
            var desktop = Files.createTempDirectory("desktop");
            var mill = Files.copy(SchematicFiles.getFolder().resolve("Neu/Von außen.nbt"), desktop.resolve("Windmühle.nbt"));
            Files.createDirectories(desktop.resolve("Sammlung/Alt"));
            Files.copy(mill, desktop.resolve("Sammlung/Alt/Scheune.nbt"));
            Files.copy(mill, desktop.resolve("Sammlung/Hof.nbt"));
            var photo = Files.writeString(desktop.resolve("Foto.png"), "?");

            context.setScreen(() -> new PauseScreen(true));
            drop(player, photo);
            player.run(client -> check(client.gui.screen() instanceof PauseScreen, "It opens for a photo"));
            player.run(client -> Config.DROP.set(false));
            drop(player, mill);
            player.run(client -> check(client.gui.screen() instanceof PauseScreen, "It is turned off"));
            player.run(client -> Config.DROP.set(true));
            drop(player, mill);
            context.waitForScreen(BuildScreen.class);
            check(selected(player).endsWith("Windmühle.nbt"), "Dropped: " + selected(player));
            ready(player);
            context.takeScreenshot("library-dropped");

            player.tab(BuildScreen.PROJECTS);
            drop(player, desktop.resolve("Sammlung"), photo);
            check(selected(player).endsWith("Sammlung") && rows(player).contains(selected(player)), "Dropped: " + selected(player));
            context.takeScreenshot("library-dropped-folder");
            drop(player, photo);
            context.takeScreenshot("library-dropped-nothing");
            player.point(player.area(player.widget(it -> it.schematics.left, "create")));
            context.waitTicks(20);
            context.takeScreenshot("library-buttons");
            player.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
