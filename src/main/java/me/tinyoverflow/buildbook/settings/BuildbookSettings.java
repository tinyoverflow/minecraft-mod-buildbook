package me.tinyoverflow.buildbook.settings;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookInfo;
import me.tinyoverflow.bookbinder.api.BookbinderMod;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.SegmentedBar;
import me.tinyoverflow.bookbinder.api.UpdateSource;
import me.tinyoverflow.bookbinder.api.settings.Setting;
import me.tinyoverflow.bookbinder.api.settings.SettingValue;
import me.tinyoverflow.bookbinder.api.settings.SettingsChapter;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.Length;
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
        return Setting.choice(text(key), List.of(value.getDefault().getDeclaringClass().getEnumConstants()), it -> text(key + "." + it.name().toLowerCase(Locale.ROOT)), value);
    }

    @Override
    public SettingsChapter createSettings() {
        var chapter = new SettingsChapter();
        chapter.addCategory("note", text("note.category")).setDescription(text("note.category.description"))
            .add(choice("note", Config.NOTE).setDescription(it -> text("note." + it.name().toLowerCase(Locale.ROOT) + ".description")).setPreview(Preview::new),
                choice("side", Config.SIDE).setDescription(text("side.description")).setVisible(() -> Config.NOTE.get() != Config.Note.OFF),
                Setting.toggle(text("building"), Config.BUILDING).setDescription(text("building.description")).setVisible(() -> Config.NOTE.get() != Config.Note.OFF));
        chapter.addCategory("site", text("site")).setDescription(text("site.description"))
            .add(Setting.toggle(text("camera"), Config.CAMERA).setDescription(text("camera.description")),
                Setting.toggle(text("ghost"), Config.GHOST).setDescription(text("ghost.description")),
                choice("ghosts", Config.GHOSTS).setDescription(it -> text("ghosts." + it.name().toLowerCase(Locale.ROOT) + ".description")).setVisible(Config.GHOST::get),
                choice("layers", Config.GHOST_LAYERS).setDescription(it -> text("layers." + it.name().toLowerCase(Locale.ROOT) + ".description")).setVisible(Config.GHOST::get),
                Setting.toggle(text("wrong"), Config.GHOST_WRONG).setDescription(text("wrong.description")).setVisible(Config.GHOST::get),
                choice("marks", Config.MARKS).setDescription(it -> text("marks." + it.name().toLowerCase(Locale.ROOT) + ".description")).setVisible(Config.GHOST::get),
                Setting.toggle(text("ghosts.placing"), Config.GHOSTS_PLACING).setDescription(text("ghosts.placing.description")),
                Setting.toggle(text("fittings"), Config.FITTINGS).setDescription(text("fittings.description")),
                Setting.toggle(text("signs"), Config.SIGNS).setDescription(text("signs.description")).setVisible(Config.FITTINGS::get),
                Setting.toggle(text("signFill"), Config.SIGN_FILL).setDescription(text("signFill.description")).setVisible(Config.FITTINGS::get),
                Setting.toggle(text("paintings"), Config.PAINTINGS).setDescription(text("paintings.description")).setVisible(Config.FITTINGS::get),
                choice("picker", Config.PICKER).setDescription(it -> text("picker." + it.name().toLowerCase(Locale.ROOT) + ".description")),
                Setting.toggle(text("drop"), Config.DROP).setDescription(text("drop.description")),
                choice("format", Config.SAVE_FORMAT).setDescription(it -> text("format." + it.name().toLowerCase(Locale.ROOT) + ".description")),
                Setting.toggle(text("trims"), Config.SAVE_TRIMS).setDescription(text("trims.description")),
                Setting.toggle(text("saveFittings"), Config.SAVE_FITTINGS).setDescription(text("saveFittings.description")),
                Setting.toggle(text("model"), Config.MODEL).setDescription(text("model.description")),
                Setting.toggle(text("front"), Config.MODEL_FRONT).setDescription(text("front.description")).setVisible(Config.MODEL::get),
                Setting.toggle(text("built"), Config.BUILT).setDescription(text("built.description")));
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
