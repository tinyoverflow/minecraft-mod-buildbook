package me.tinyoverflow.buildbook;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import me.tinyoverflow.bookbinder.api.BookIcon;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.SegmentedBar;
import me.tinyoverflow.bookbinder.api.Skins;
import me.tinyoverflow.bookbinder.api.TextLayout;
import me.tinyoverflow.bookbinder.api.selection.Selection;
import me.tinyoverflow.buildbook.book.Rows;
import me.tinyoverflow.buildbook.compat.Stock;
import me.tinyoverflow.buildbook.core.Amounts;
import me.tinyoverflow.buildbook.core.BuildList;
import me.tinyoverflow.buildbook.core.Material;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.count.BlockItems;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.Sites;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;

/** The list next to the game. It shows what is missing, and at the building site what is not built yet. */
public final class NoteHud {
    private static final int MARGIN = 6;
    private static final int TOP = 70;
    private static final int ROW = 17;
    private static final int HEADER = 20;
    private static final int LEAST = 120;
    private static final int MOST = 170;
    /** Blocks to the site. A bit more to leave it again, so that it does not change all the time. */
    private static final int NEAR = 12;
    private static final int FAR = 20;

    /**
     * One line of the note.
     *
     * @param count what is at the right
     * @param held whether the player builds with it right now
     * @param wrong whether some are placed the wrong way around
     */
    public record Line(String item, ItemStack icon, String name, Amounts amounts, String count, boolean held, boolean wrong) {
        /** With what is missing. */
        public Line(String item, ItemStack icon, String name, Amounts amounts) {
            this(item, icon, name, amounts, Numbers.format(amounts.missing()), false, false);
        }
    }

    /**
     * What is on the note. If everything is done, that is all it says.
     *
     * @param layer the number of the layer that the lines are about, 0 if they are about the whole project
     */
    public record Content(String title, int percent, List<Line> lines, int more, boolean done, int layer) {
        public Content(String title, int percent, List<Line> lines, int more, boolean done) { this(title, percent, lines, more, done, 0); }
    }

    /** They move, so each material needs its own. */
    private static final Map<String, SegmentedBar> BARS = new HashMap<>();

    /** Only made once per tick. Null if there is nothing to show. */
    private static Content current;
    private static boolean fresh;
    private static Project shown;
    private static boolean building;

    private NoteHud() {}

    static void tick() {
        // Stashbook only knows what was taken after a chest is closed. Until then it would count twice.
        var player = Minecraft.getInstance().player;
        if (player != null && (player.containerMenu instanceof ChestMenu || player.containerMenu instanceof ShulkerBoxMenu)) return;
        current = null;
        fresh = false;
    }

    /** Null if the note is not there. */
    public static Content getShown() { return current; }

    /** Whether the note is a list for building instead of collecting. */
    public static boolean isBuilding() { return building; }

    /** Null if everything is built. */
    private static Content of(Project project) {
        var player = Minecraft.getInstance().player;
        building = Config.BUILDING.get() && player != null && Progress.siteOf(project) != null && Sites.isNear(project, player.position(), building && shown == project ? FAR : NEAR);
        if (Progress.isBuilt(project)) return null;
        return building ? toBuild(project, player) : toCollect(project);
    }

    private static Content toBuild(Project project, Player player) {
        var amounts = new LinkedHashMap<String, Amounts>();
        for (Material it : project.getMaterials()) amounts.put(it.getItem(), Progress.right(project, it));
        var open = project.getMaterials().stream().filter(it -> !it.isTicked() && amounts.get(it.getItem()).built() < it.getGoal()).map(Material::getItem).toList();
        if (open.isEmpty()) return null;
        int slots = Inventory.getSelectionSize();
        var others = new ArrayList<>(items(player, IntStream.range(slots, player.getInventory().getContainerSize())));
        // What is in shulker boxes comes last, and an empty bucket can be filled again.
        for (String item : open) if (amounts.get(item).carried() > 0) others.add(item);
        if (!Config.BUILDING_CARRIED.get()) others.addAll(open);
        String held = ItemIds.of(player.getInventory().getSelectedItem().getItem());
        var all = amounts.values().stream().reduce(Amounts.NONE, Amounts::plus);
        int percent = all.goal() == 0 ? 0 : (int) ((all.built() + all.ticked()) * 100 / all.goal());
        String title = Names.of(project).getString();
        var list = BuildList.of(open, items(player, IntStream.range(0, slots)), others, Config.ROWS.get());
        if (list.items().isEmpty()) {
            var next = toGet(project, open, title, percent);
            if (next != null) return next;
            list = BuildList.of(open, List.of(), open, Config.ROWS.get());
        }
        var wrong = project.getMaterials().stream().filter(it -> Progress.wrong(project, it) > 0).map(Material::getItem).toList();
        var lines = new ArrayList<Line>();
        for (String item : list.items()) {
            Amounts known = amounts.get(item);
            lines.add(line(item, known, item.equals(held), wrong.contains(item)));
        }
        return new Content(title, percent, lines, list.more(), false);
    }

    private static Line line(String item, Amounts amounts, boolean held, boolean wrong) {
        String count = Numbers.format(amounts.built() + amounts.ticked()) + " / " + Numbers.format(amounts.goal()) + (wrong ? " !" : "");
        return new Line(item, ItemIds.icon(item), ItemIds.name(item).getString(), amounts, count, held, wrong);
    }

    /** What the player has to get for the layer they are at, if they have nothing with them. Null if there are no layers, or nothing of this one is open. */
    private static Content toGet(Project project, List<String> open, String title, int percent) {
        var phase = Progress.siteOf(project) instanceof Site.Plan plan ? Sites.getPhase(plan) : null;
        if (phase == null) return null;
        var lines = new ArrayList<Line>();
        for (String item : open) {
            int goal = phase.needed().getOrDefault(item, 0);
            var count = phase.tally().get(item);
            int rest = goal - count.built() + count.wrong();
            if (rest <= 0) continue;
            long stored = Stock.count(ItemIds.find(item));
            // One bucket is enough for a lake.
            if (item.equals(BlockItems.WATER) && stored > 0) stored = rest;
            lines.add(line(item, new Amounts(goal, goal - rest, 0, 0, Math.min(rest, stored)), false, count.wrong() > 0));
        }
        if (lines.isEmpty()) return null;
        int rows = Math.min(lines.size(), Config.ROWS.get());
        return new Content(title, percent, List.copyOf(lines.subList(0, rows)), lines.size() - rows, false, phase.number());
    }

    /** What is in some slots of the inventory. */
    private static List<String> items(Player player, IntStream slots) {
        return slots.mapToObj(player.getInventory()::getItem).filter(it -> !it.isEmpty()).map(it -> ItemIds.of(it.getItem())).toList();
    }

    private static Content toCollect(Project project) {
        record Open(Material material, Amounts amounts) {}
        var open = project.getMaterials().stream().map(it -> new Open(it, Progress.of(project, it))).filter(it -> !it.amounts.isDone()).toList();
        var lines = open.stream().limit(Config.ROWS.get()).map(it -> new Line(it.material.getItem(), ItemIds.icon(it.material.getItem()), ItemIds.name(it.material.getItem()).getString(), it.amounts)).toList();
        return new Content(Names.of(project).getString(), Progress.of(project).percent(), lines, open.size() - lines.size(), open.isEmpty());
    }

    static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        var notebook = Session.getNotebook();
        if (notebook == null || !notebook.isPinned() || Config.NOTE.get() == Config.Note.OFF || Selection.getActive() != null) return;
        Project project = notebook.getActive();
        if (project.getMaterials().isEmpty()) return;
        // The debug screen has its own texts there.
        if (client.gui.hud.getDebugOverlay().showDebugScreen()) return;
        if (!fresh || shown != project) current = of(project);
        fresh = true;
        shown = project;
        var content = current;
        if (content == null) return;
        int width = width(content);
        int x = Config.SIDE.get() == Config.Side.LEFT ? MARGIN : g.guiWidth() - MARGIN - width;
        draw(g, content, x, Math.max(MARGIN, Math.min(TOP, g.guiHeight() - height(content) - 50)), width, BARS, Config.NOTE.get() == Config.Note.PAPER);
    }

    public static int width(Content content) {
        var font = Minecraft.getInstance().font;
        int widest = font.width(content.title) + font.width(content.percent + " %") + 24;
        for (Line line : content.lines) widest = Math.max(widest, font.width(line.name) + font.width(line.count) + 38);
        if (content.lines.isEmpty()) widest = Math.max(widest, font.width(done()) + 24);
        return Math.clamp(widest, LEAST, MOST);
    }

    private static String done() { return Component.translatable("buildbook.toast.all").getString(); }

    /** Where the lines begin. */
    private static int top(Content content) { return content.layer > 0 ? 28 : 17; }

    public static int height(Content content) {
        return top(content) + 3 + (content.lines.isEmpty() ? 14 : content.lines.size() * ROW + (content.more > 0 ? 10 : 0)) + 2;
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
        if (content.lines.isEmpty()) {
            pen.icon(BookIcon.CHECK, x + 6, y + HEADER + 1, skin.getYes());
            pen.text(done(), x + 18, y + HEADER, text, shadow);
            return;
        }
        if (content.layer > 0) pen.text(TextLayout.fit(Component.translatable("buildbook.build.layer", content.layer).getString(), width - 12, font::width), x + 6, y + 17, muted, shadow);
        bars.keySet().removeIf(it -> content.lines.stream().noneMatch(line -> line.item.equals(it)));
        for (int i = 0; i < content.lines.size(); i++) {
            Line line = content.lines.get(i);
            int top = y + top(content) + i * ROW;
            if (line.held) g.fill(x + 3, top - 1, x + width - 3, top + 15, heading & 0xffffff | 0x30000000);
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(x + 5, top);
            pose.scale(14 / 16f, 14 / 16f);
            g.fakeItem(line.icon, 0, 0);
            pose.popMatrix();
            pen.textRight(line.count, x + width - 6, top + 1, line.wrong ? skin.getNo() : muted, shadow);
            pen.text(TextLayout.fit(line.name, width - 34 - font.width(line.count), font::width), x + 23, top + 1, text, shadow);
            var bar = bars.computeIfAbsent(line.item, it -> new SegmentedBar());
            bar.setSegments(Rows.segments(line.amounts));
            bar.draw(g, x + 23, top + 10, width - 29, 4);
        }
        if (content.more > 0) pen.text(Component.translatable(content.more == 1 ? "buildbook.more.one" : "buildbook.more", content.more).getString(), x + 23, y + top(content) + content.lines.size() * ROW + 1, muted, shadow);
    }
}
