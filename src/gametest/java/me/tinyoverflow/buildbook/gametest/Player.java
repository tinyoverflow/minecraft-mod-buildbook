package me.tinyoverflow.buildbook.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookbinderScreen;
import me.tinyoverflow.bookbinder.api.widget.BookOverlay;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.EntryView;
import me.tinyoverflow.bookbinder.api.xml.XmlPage;
import me.tinyoverflow.bookbinder.internal.ToastOverlay;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.core.Project;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

/** What a player does in the tests. Positions inside the book are the ones of the book. */
record Player(ClientGameTestContext context) {
    /** The player stands on it at 0/0. */
    static final int FLOOR = 100;

    static void check(boolean right, Object message) {
        if (!right) throw new AssertionError(message);
    }

    void run(Consumer<Minecraft> action) { context.<RuntimeException>runOnClient(action::accept); }
    <T> T get(Function<Minecraft, T> question) { return context.<T, RuntimeException>computeOnClient(question::apply); }
    void press(int key) { context.getInput().pressKey(key); context.waitTicks(2); }

    static Project active() { return Session.getNotebook().getActive(); }

    void german() { language("de_de"); }

    void language(String code) {
        var reload = get(client -> {
            client.options.languageCode = code;
            client.getLanguageManager().setSelected(code);
            return client.reloadResourcePacks();
        });
        context.waitFor(client -> reload.isDone() && client.gui.overlay() == null, 1200);
    }

    void window(int width, int height, int scale) {
        context.getInput().resizeWindow(width, height);
        run(client -> {
            client.options.guiScale().set(scale);
            client.resizeGui();
        });
        context.waitTick();
    }

    void platform(TestSingleplayerContext game) {
        var server = game.getServer();
        server.runCommand("forceload add -16 -16 16 16");
        server.runCommand("fill -12 " + (FLOOR - 1) + " -12 12 " + (FLOOR - 1) + " 12 minecraft:smooth_stone");
        server.runCommand("fill -12 " + FLOOR + " -12 12 " + (FLOOR + 12) + " 12 minecraft:air");
        server.runCommand("gamemode survival @a");
        server.runCommand("time set noon");
        server.runCommand("tp @a 0.5 " + FLOOR + " 0.5 0 0");
        context.waitFor(client -> client.player.blockPosition().equals(new BlockPos(0, FLOOR, 0)));
        context.waitTicks(10);
    }

    void open() {
        context.setScreen(BuildScreen::new);
        context.waitTicks(2);
        away();
    }

    void close() {
        // Also tells the server if it was a chest.
        run(client -> {
            if (client.player.containerMenu != client.player.inventoryMenu) client.player.closeContainer();
            else client.gui.setScreen(null);
        });
        context.waitTick();
    }

    /** Otherwise there would be tooltips on the pictures. */
    void away() {
        context.getInput().setCursorPos(1, 1);
        context.waitTicks(8);
    }

    void point(double x, double y) {
        var at = get(client -> {
            var book = (BookbinderScreen) client.gui.screen();
            double scale = client.getWindow().getGuiScale();
            return new double[] {book.screenX(x) * scale, book.screenY(y) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.waitTicks(2);
    }

    void point(Area area) { point(area.getCenterX(), area.getCenterY()); }

    void click(Area area) {
        point(area);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(2);
    }

    void rightClick(Area area) {
        point(area);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitTicks(2);
    }

    BookWidget widget(Function<BuildScreen, XmlPage> page, String name) {
        return get(client -> page.apply((BuildScreen) client.gui.screen()).find(name, BookWidget.class).orElseThrow(() -> new AssertionError("There is no " + name)));
    }

    Area area(BookWidget widget) { return get(client -> widget.getArea()); }
    void click(Function<BuildScreen, XmlPage> page, String name) { click(area(widget(page, name))); }
    void point(Function<BuildScreen, XmlPage> page, String name) { point(area(widget(page, name))); }

    /** Where an entry of a list is. */
    @SuppressWarnings("unchecked")
    Area entry(Function<BuildScreen, XmlPage> page, String name, int index) {
        var list = (EntryView<Object>) widget(page, name);
        return get(client -> {
            var area = list.getEntryArea(list.getEntries().get(index));
            check(area != null, "Entry " + index + " is not visible");
            return area;
        });
    }

    void tab(Identifier id) {
        click(get(client -> ((BookbinderScreen) client.gui.screen()).getTabArea(id)));
        away();
    }

    /** Clicks something that opens a sheet, and waits until it is there. */
    BookOverlay sheet(BookWidget widget) {
        click(area(widget));
        var sheet = get(client -> widget.getOverlay());
        check(sheet != null, "Nothing opens");
        context.waitFor(client -> sheet.acceptsClick(true));
        return sheet;
    }

    static List<BookWidget> tree(List<? extends BookWidget> widgets) {
        var all = new ArrayList<BookWidget>();
        for (BookWidget it : widgets) {
            all.add(it);
            all.addAll(tree(it.getChildren()));
        }
        return all;
    }

    /** The last button confirms. */
    void confirm(BookOverlay question) {
        click(get(client -> tree(question.getChildren()).stream().filter(it -> it.getChildren().isEmpty()).toList().getLast().getArea()));
        context.waitFor(client -> !question.isShowing());
        away();
    }

    private static String shown(String id) {
        return ToastOverlay.get().visible().stream().map(it -> it.content().toast()).filter(it -> it.getId().equals(id))
            .map(it -> it.getTitle().getString() + ": " + it.getText().getString()).findFirst().orElse(null);
    }

    void toast(String id, String expected) {
        // Only three are shown at the same time, the others wait.
        for (int i = 0; i < 200 && !expected.equals(get(client -> shown(id))); i++) context.waitTick();
        run(client -> check(expected.equals(shown(id)), "Toast " + id + ": " + shown(id) + " instead of " + expected
            + ", there is " + ToastOverlay.get().visible().stream().map(it -> it.content().toast().getId()).toList()));
        context.waitTicks(8);
    }
}
