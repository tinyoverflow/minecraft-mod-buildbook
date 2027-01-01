package me.tinyoverflow.buildbook.settings;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookInfo;
import me.tinyoverflow.bookbinder.api.BookbinderMod;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.SegmentedBar;
import me.tinyoverflow.bookbinder.api.UpdateSource;
import me.tinyoverflow.bookbinder.api.settings.Setting;
import me.tinyoverflow.bookbinder.api.settings.SettingValue;
import me.tinyoverflow.bookbinder.api.settings.SettingsCategory;
import me.tinyoverflow.bookbinder.api.settings.SettingsChapter;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.Length;
import me.tinyoverflow.bookbinder.api.widget.NumberRange;
import me.tinyoverflow.buildbook.ItemIds;
import me.tinyoverflow.buildbook.NoteHud;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.core.Amounts;
import net.minecraft.network.chat.Component;

/** The chapter in the book with all settings. */
public final class BuildbookSettings implements BookbinderMod {
    private static Component text(String key) {
        return Component.translatable("buildbook.settings." + key);
    }

    private static <E extends Enum<E>> Setting<E> choice(String key, SettingValue<E> value) {
        return Setting.choice(text(key), List.of(value.getDefault().getDeclaringClass().getEnumConstants()), it -> text(key + "." + lower(it)), value)
            .setDescription(it -> text(key + "." + lower(it) + ".description"));
    }

    private static Setting<Boolean> toggle(String key, SettingValue<Boolean> value) {
        return Setting.toggle(text(key), value).setDescription(text(key + ".description"));
    }

    private static Setting<Integer> number(String key, NumberRange range, SettingValue<Integer> value) {
        return Setting.number(text(key), range, it -> Component.literal(Integer.toString(it)), value).setDescription(text(key + ".description"));
    }

    private static String lower(Enum<?> value) { return value.name().toLowerCase(Locale.ROOT); }

    private static SettingsCategory category(SettingsChapter chapter, String group, String key) {
        return chapter.addCategory(key, text(key)).setGroup(text("group." + group)).setDescription(text(key + ".description"));
    }

    /** In the same order as in Pulseline: what matters most, how things look, what happens in the world, and then files. */
    @Override
    public SettingsChapter createSettings() {
        BooleanSupplier note = () -> Config.NOTE.get() != Config.Note.OFF;
        var chapter = new SettingsChapter();
        chapter.addCategory("general", text("general")).setDescription(text("general.description")).add(
            toggle("camera", Config.CAMERA),
            toggle("built", Config.BUILT));

        category(chapter, "look", "list").setPreview(() -> new Preview(Config.NOTE::get)).add(
            choice("note", Config.NOTE).setPreview(Preview::new),
            choice("side", Config.SIDE).setDescription(text("side.description")).setVisible(note),
            number("rows", new NumberRange(3, 12, 1), Config.ROWS).setVisible(note),
            toggle("building", Config.BUILDING).setVisible(note),
            toggle("carried", Config.BUILDING_CARRIED).setVisible(() -> note.getAsBoolean() && Config.BUILDING.get()));
        category(chapter, "look", "book").add(
            toggle("model", Config.MODEL),
            toggle("front", Config.MODEL_FRONT).setVisible(Config.MODEL::get),
            toggle("light", Config.MODEL_LIGHT).setVisible(Config.MODEL::get),
            toggle("moving", Config.MODEL_MOVING).setVisible(Config.MODEL::get));

        category(chapter, "world", "schematics").add(
            toggle("ghost", Config.GHOST),
            choice("ghosts", Config.GHOSTS).setVisible(Config.GHOST::get),
            choice("layers", Config.GHOST_LAYERS).setVisible(Config.GHOST::get),
            toggle("height", Config.GHOST_HEIGHT).setVisible(Config.GHOST::get),
            toggle("placing", Config.GHOSTS_PLACING),
            toggle("invisible", Config.INVISIBLE));
        category(chapter, "world", "last").add(
            toggle("highlight", Config.LAST),
            number("lastCount", new NumberRange(1, 64, 1), Config.LAST_COUNT).setVisible(Config.LAST::get));
        category(chapter, "world", "mistakes").add(
            toggle("wrong", Config.GHOST_WRONG).setVisible(Config.GHOST::get),
            choice("marks", Config.MARKS).setVisible(Config.GHOST::get),
            toggle("tuning", Config.TUNING),
            toggle("tuningStop", Config.TUNING_STOP).setVisible(Config.TUNING::get));
        category(chapter, "world", "decoration").add(
            toggle("fittings", Config.FITTINGS),
            toggle("signs", Config.SIGNS).setVisible(Config.FITTINGS::get),
            toggle("signFill", Config.SIGN_FILL).setVisible(Config.FITTINGS::get),
            toggle("paintings", Config.PAINTINGS).setVisible(Config.FITTINGS::get));

        category(chapter, "files", "import").add(
            toggle("drop", Config.DROP));
        category(chapter, "files", "save").add(
            choice("format", Config.SAVE_FORMAT),
            toggle("trims", Config.SAVE_TRIMS),
            toggle("saveFittings", Config.SAVE_FITTINGS));
        return chapter;
    }

    @Override
    public UpdateSource getUpdates() {
        return UpdateSource.github("tinyoverflow/minecraft-mod-buildbook").withModrinth("JgGgI9fs");
    }

    @Override
    public List<BookInfo> getBooks() {
        return List.of(BookInfo.of(BuildScreen.ID, Component.translatable("buildbook.title"))
            .withTab(BuildScreen.NOTE, Component.translatable("buildbook.note")).withTab(BuildScreen.PROJECTS, Component.translatable("buildbook.projects"))
            .withTab(BuildScreen.SCHEMATICS, Component.translatable("buildbook.schematics")));
    }

    /** The note with two materials. The sheet next to the book is narrower than a real note, so title and names are short. */
    private static final class Preview extends BookWidget {
        private static final List<NoteHud.Line> LINES = List.of(line("minecraft:stone", new Amounts(192, 96, 0, 32, 20)), line("minecraft:glass", new Amounts(64, 10, 0, 8, 0)));
        private final Map<String, SegmentedBar> bars = new HashMap<>();
        private final Supplier<Config.Note> style;

        Preview(Supplier<Config.Note> style) {
            super(new Area(0, 0, 120, 60));
            this.style = style;
            setWidth(Length.FILL);
            setVisible(() -> style.get() != Config.Note.OFF);
        }

        private static NoteHud.Line line(String item, Amounts amounts) {
            return new NoteHud.Line(item, null, null, amounts);
        }

        @Override
        public void draw(Pen pen, float delta) {
            // In the main menu there are no items yet, so they are only looked up here.
            var lines = LINES.stream().map(it -> new NoteHud.Line(it.item(), ItemIds.icon(it.item()), ItemIds.name(it.item()).getString(), it.amounts())).toList();
            var content = new NoteHud.Content(text("preview").getString(), 64, lines, 0, false);
            int width = Math.min(getArea().w(), NoteHud.width(content));
            NoteHud.draw(pen.getGraphics(), content, getArea().x() + (getArea().w() - width) / 2, getArea().y() + 2, width, bars, style.get() == Config.Note.PAPER);
        }
    }
}
