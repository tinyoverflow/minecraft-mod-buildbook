package me.tinyoverflow.buildbook.preview;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import me.tinyoverflow.bookbinder.api.Fade;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.Skins;
import me.tinyoverflow.bookbinder.api.Spring;
import me.tinyoverflow.bookbinder.api.TextLayout;
import me.tinyoverflow.buildbook.count.BlockItems;
import me.tinyoverflow.buildbook.count.Misfit;
import me.tinyoverflow.buildbook.count.Mistake;
import me.tinyoverflow.buildbook.count.Problem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** A small note that floats above a wrong block and says what is wrong with it. */
public final class MarkHud {
    private static final int ROW = 18;
    private static final int HEADER = 19;
    private static final int MOST = 260;

    /** In blocks, per pixel of the note. */
    private static final double SIZE = 1 / 62.0;
    /** It can always be read, also from far away. */
    private static final double SMALLEST = .6;
    private static final double LARGEST = 1.6;
    /** Between the block and the note, in blocks. */
    private static final double GAP = .12;
    /** How large it is when it begins to appear. */
    private static final double START = .3;
    /** Lets it swing further than its size. */
    private static final double PUSH = 34;
    private static final double LEAVING = .7;

    private static final List<String> NAMES = List.of("fis", "g", "gis", "a", "ais", "b", "c", "cis", "d", "dis", "e", "f");
    private static final Map<BlockPos, Note> NOTES = new HashMap<>();
    private static long lastFrame;

    private record Line(String label, ItemStack icon, String text) {}

    private MarkHud() {}

    private static String text(String key) { return Component.translatable("buildbook.mark." + key).getString(); }

    private static Line line(String label, BlockState state, List<String> way) {
        String name = way == null ? state.getBlock().getName().getString() : way.stream().map(MarkHud::explain).collect(Collectors.joining(", "));
        return new Line(text(label), new ItemStack(BlockItems.icon(state)), name);
    }

    /** Blocks of other mods can have more ways than there are words for. */
    private static String explain(String way) { return Component.translatableWithFallback("buildbook.mark.way." + way, way.replace('_', ' ')).getString(); }

    private static List<Line> lines(Problem problem) {
        return switch (problem) {
            case Mistake mistake when mistake.getTuning() != null -> {
                var tuning = mistake.getTuning();
                yield List.of(new Line(text("is"), new ItemStack(BlockItems.icon(mistake.placed())), note(tuning.placed())),
                    new Line(text("wanted"), new ItemStack(BlockItems.icon(mistake.wanted())), note(tuning.wanted())),
                    new Line(text("tune"), ItemStack.EMPTY, tuning.getClicks() == 0 ? text("tuned") : Component.translatable("buildbook.mark.clicks", tuning.getClicks()).getString()));
            }
            case Mistake mistake -> {
                var way = mistake.getWay();
                yield List.of(line("is", mistake.placed(), way == null ? null : way.placed()), line("wanted", mistake.wanted(), way == null ? null : way.wanted()));
            }
            case Misfit misfit -> List.of(line("is", misfit.placed()), line("wanted", misfit.wanted()));
        };
    }

    /** Its number, as the game counts it, and its name. The lowest one is an F sharp. */
    private static String note(int note) {
        return Component.translatable("buildbook.mark.note", note, text("note." + NAMES.get(note % NAMES.size()))).getString();
    }

    private static Line line(String label, Misfit.Side side) { return new Line(text(label), side.icon(), side.text().getString()); }

    private static String title(Problem problem) {
        if (problem instanceof Mistake mistake && mistake.getTuning() != null) return text(mistake.getTuning().getClicks() == 0 ? "intune" : "untuned");
        return text(problem instanceof Misfit misfit ? misfit.title() : problem.turned() ? "turned" : "other");
    }

    /** A note that is there, or that is just coming or going. */
    private static final class Note {
        private Problem problem;
        private Spring shown = new Spring(0);
    }

    public static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
        long now = System.nanoTime();
        double seconds = Math.min((now - lastFrame) / 1e9, .1);
        lastFrame = now;
        var client = Minecraft.getInstance();
        if (client.level == null || client.gui.screen() != null) {
            NOTES.clear();
            return;
        }
        var problem = Marks.getProblem();
        var place = problem == null ? null : Marks.getPlace();
        if (place != null) {
            var note = NOTES.computeIfAbsent(place, it -> new Note());
            note.problem = problem;
            if (note.shown.getTarget() != 1) {
                note.shown = new Spring(note.shown.getValue(), PUSH);
                note.shown.setTarget(1);
            }
        }
        NOTES.forEach((pos, note) -> {
            boolean leaving = !pos.equals(place);
            if (leaving) {
                note.shown.setTarget(0);
                // The last click is the most important one.
                var last = Marks.getLast(pos);
                if (last != null) note.problem = last;
            }
            note.shown.step(leaving ? seconds * LEAVING : seconds);
        });
        NOTES.values().removeIf(it -> it.shown.getTarget() == 0 && it.shown.getValue() < .02);
        if (NOTES.isEmpty()) return;
        var view = View.of(client, g.guiWidth(), g.guiHeight());
        // The one the player looks at is on top.
        NOTES.forEach((pos, note) -> { if (!pos.equals(place)) draw(g, view, pos, note); });
        if (place != null) draw(g, view, place, NOTES.get(place));
    }

    /** It comes out of the sign and floats above the block, as seen from the camera. */
    private static void draw(GuiGraphicsExtractor g, View view, BlockPos pos, Note note) {
        double shown = note.shown.getValue();
        var up = new Vec3(view.camera().orientation.transform(new Vector3f(0, 1, 0)));
        double top = (Math.abs(up.x) + Math.abs(up.y) + Math.abs(up.z)) / 2 + GAP;
        var point = view.find(Vec3.atCenterOf(pos).add(up.scale(top * shown)));
        if (point == null) return;
        var sheet = Sheet.of(note.problem);
        double full = Math.clamp(point.pixels() * SIZE, SMALLEST, LARGEST);
        // It must not leave the screen if the block is very close.
        double x = Math.clamp(point.x(), Math.min(sheet.width * full / 2 + 4, g.guiWidth() / 2.0), Math.max(g.guiWidth() - sheet.width * full / 2 - 4, g.guiWidth() / 2.0));
        double y = Math.max(point.y(), Math.min(sheet.height * full + 4, g.guiHeight()) * Math.min(1, shown));
        g.pose().pushMatrix();
        g.pose().translate((float) x, (float) y).scale((float) (full * (START + (1 - START) * shown))).translate(-sheet.width / 2f, -sheet.height);
        Fade.draw(g, shown, sheet::draw);
        g.pose().popMatrix();
    }

    private record Sheet(String title, List<Line> lines, int labels, int start, int width, int height) {
        static Sheet of(Problem problem) {
            var font = Minecraft.getInstance().font;
            String title = MarkHud.title(problem);
            var lines = MarkHud.lines(problem);
            int labels = lines.stream().mapToInt(it -> font.width(it.label)).max().orElse(0) + 5;
            int start = 7 + labels + 20;
            int width = Math.min(MOST, Math.max(font.width(title) + 14, lines.stream().mapToInt(it -> start + font.width(it.text) + 7).max().orElse(0)));
            return new Sheet(title, lines, labels, start, width, HEADER + lines.size() * ROW + 3);
        }

        void draw(GuiGraphicsExtractor g) {
            var font = Minecraft.getInstance().font;
            var skin = Skins.active();
            var colors = skin.getPage();
            var pen = new Pen(g, font, skin, -9999, -9999);
            skin.note(g, 0, 0, width, height, 1);
            pen.text(TextLayout.fit(title, width - 14, font::width), 7, 6, skin.getNo(), colors.shadow());
            for (int i = 0; i < lines.size(); i++) {
                var line = lines.get(i);
                int top = HEADER + i * ROW;
                int middle = top + 5;
                pen.text(line.label, 7, middle, colors.muted(), colors.shadow());
                g.fakeItem(line.icon, 7 + labels, top);
                int left = line.icon.isEmpty() ? 7 + labels : start;
                pen.text(TextLayout.fit(line.text, width - left - 7, font::width), left, middle, colors.text(), colors.shadow());
            }
        }
    }
}
