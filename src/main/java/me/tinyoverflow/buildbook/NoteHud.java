package me.tinyoverflow.buildbook;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import me.tinyoverflow.bookbinder.api.BookIcon;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.SegmentedBar;
import me.tinyoverflow.bookbinder.api.Skins;
import me.tinyoverflow.bookbinder.api.TextLayout;
import me.tinyoverflow.buildbook.book.Rows;
import me.tinyoverflow.buildbook.core.Amounts;
import me.tinyoverflow.buildbook.core.Material;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.CornerPicker;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;

/** The list next to the game. It only shows what is missing. */
public final class NoteHud {
    private static final int MARGIN = 6;
    private static final int TOP = 70;
    private static final int ROWS = 6;
    private static final int ROW = 17;
    private static final int HEADER = 20;
    private static final int LEAST = 120;
    private static final int MOST = 170;

    /** One line of the note. */
    public record Line(String item, ItemStack icon, String name, Amounts amounts) {}

    /** What is on the note. */
    public record Content(String title, int percent, List<Line> lines, int more, boolean done) {}

    /** They move, so each material needs its own. */
    private static final Map<String, SegmentedBar> BARS = new HashMap<>();

    /** Only made once per tick. */
    private static Content current;
    private static Project shown;

    private NoteHud() {}

    static void tick() {
        // Stashbook only knows what was taken after a chest is closed. Until then it would count twice.
        var player = Minecraft.getInstance().player;
        if (player != null && (player.containerMenu instanceof ChestMenu || player.containerMenu instanceof ShulkerBoxMenu)) return;
        current = null;
    }

    /** Null if the note is not there. */
    public static Content getShown() { return current; }

    public static Content of(Project project) {
        record Open(Material material, Amounts amounts) {}
        var open = project.getMaterials().stream().map(it -> new Open(it, Progress.of(project, it))).filter(it -> !it.amounts.isDone()).toList();
        var lines = open.stream().limit(ROWS).map(it -> new Line(it.material.getItem(), ItemIds.icon(it.material.getItem()), ItemIds.name(it.material.getItem()).getString(), it.amounts)).toList();
        return new Content(Names.of(project).getString(), Progress.of(project).percent(), lines, open.size() - lines.size(), open.isEmpty());
    }

    static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
        CornerPicker.drawHint(g);
        Minecraft client = Minecraft.getInstance();
        var notebook = Session.getNotebook();
        if (notebook == null || !notebook.isPinned() || Config.NOTE.get() == Config.Note.OFF || CornerPicker.isActive()) return;
        Project project = notebook.getActive();
        if (project.getMaterials().isEmpty()) return;
        // The debug screen has its own texts there.
        if (client.gui.hud.getDebugOverlay().showDebugScreen()) return;
        if (current == null || shown != project) current = of(project);
        shown = project;
        var content = current;
        int width = width(content);
        int x = Config.SIDE.get() == Config.Side.LEFT ? MARGIN : g.guiWidth() - MARGIN - width;
        draw(g, content, x, Math.max(MARGIN, Math.min(TOP, g.guiHeight() - height(content) - 50)), width, BARS, Config.NOTE.get() == Config.Note.PAPER);
    }

    public static int width(Content content) {
        var font = Minecraft.getInstance().font;
        int widest = font.width(content.title) + font.width(content.percent + " %") + 24;
        for (Line line : content.lines) widest = Math.max(widest, font.width(line.name) + font.width(Numbers.format(line.amounts.missing())) + 38);
        if (content.done) widest = Math.max(widest, font.width(done()) + 24);
        return Math.clamp(widest, LEAST, MOST);
    }

    private static String done() { return Component.translatable("buildbook.toast.all").getString(); }

    public static int height(Content content) {
        return HEADER + (content.done ? 14 : content.lines.size() * ROW + (content.more > 0 ? 10 : 0)) + 2;
    }

    /** @param bars one for each material. They move, so every place that shows a note needs its own */
    public static void draw(GuiGraphicsExtractor g, Content content, int x, int y, int width, Map<String, SegmentedBar> bars, boolean paper) {
        var font = Minecraft.getInstance().font;
        var skin = Skins.active();
        var pen = new Pen(g, font, skin, -9999, -9999);
        var colors = skin.getPage();
        int heading = paper ? colors.heading() : 0xffffd98a;
        int text = paper ? colors.text() : 0xffffffff;
        int muted = paper ? colors.muted() : 0xffbdbdbd;
        boolean shadow = !paper || colors.shadow();
        if (paper) skin.note(g, x, y, width, height(content), 1);
        else g.fill(x, y, x + width, y + height(content), 0x6b000000);
        String percent = content.percent + " %";
        pen.textRight(percent, x + width - 6, y + 6, muted, shadow);
        pen.text(TextLayout.fit(content.title, width - 18 - font.width(percent), font::width), x + 6, y + 6, heading, shadow);
        if (content.done) {
            pen.icon(BookIcon.CHECK, x + 6, y + HEADER + 1, skin.getYes());
            pen.text(done(), x + 18, y + HEADER, text, shadow);
            return;
        }
        bars.keySet().removeIf(it -> content.lines.stream().noneMatch(line -> line.item.equals(it)));
        for (int i = 0; i < content.lines.size(); i++) {
            Line line = content.lines.get(i);
            int top = y + 17 + i * ROW;
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(x + 5, top);
            pose.scale(14 / 16f, 14 / 16f);
            g.fakeItem(line.icon, 0, 0);
            pose.popMatrix();
            String missing = Numbers.format(line.amounts.missing());
            pen.textRight(missing, x + width - 6, top + 1, muted, shadow);
            pen.text(TextLayout.fit(line.name, width - 34 - font.width(missing), font::width), x + 23, top + 1, text, shadow);
            var bar = bars.computeIfAbsent(line.item, it -> new SegmentedBar());
            bar.setSegments(Rows.segments(line.amounts));
            bar.draw(g, x + 23, top + 10, width - 29, 4);
        }
        if (content.more > 0) pen.text(Component.translatable(content.more == 1 ? "buildbook.more.one" : "buildbook.more", content.more).getString(), x + 23, y + 17 + content.lines.size() * ROW + 1, muted, shadow);
    }
}
