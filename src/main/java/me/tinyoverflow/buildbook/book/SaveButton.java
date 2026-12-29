package me.tinyoverflow.buildbook.book;

import java.util.List;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookIcon;
import me.tinyoverflow.bookbinder.api.ButtonStyle;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.widget.Align;
import me.tinyoverflow.bookbinder.api.widget.BookOverlay;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.Column;
import me.tinyoverflow.bookbinder.api.widget.IconButton;
import me.tinyoverflow.bookbinder.api.widget.Length;
import me.tinyoverflow.bookbinder.api.widget.Popover;
import me.tinyoverflow.bookbinder.api.widget.Row;
import me.tinyoverflow.bookbinder.api.widget.TextButton;
import me.tinyoverflow.bookbinder.api.widget.TextInput;
import me.tinyoverflow.bookbinder.api.widget.TextLine;
import me.tinyoverflow.bookbinder.api.widget.TextStyle;
import me.tinyoverflow.buildbook.schematic.Capture;
import me.tinyoverflow.buildbook.site.BuildSaver;
import net.minecraft.network.chat.Component;

/** Lets the player mark out a building, and asks for the name of its schematic afterwards. */
public final class SaveButton extends BookWidget {
    private static final int LONGEST = 60;

    private final Popover question;
    private Capture capture;
    private String name = "";

    SaveButton() {
        super(new Area(0, 0, IconButton.SIZE, IconButton.SIZE));
        var self = new Popover[1];
        question = self[0] = new Popover(new Column(8)
            .add(new TextLine(() -> Component.translatable("buildbook.save")).setStyle(TextStyle.HEADING).setAlign(Align.CENTER).setWidth(Length.FILL))
            .add(new TextLine(this::size).setStyle(TextStyle.MUTED).setAlign(Align.CENTER).setWidth(Length.FILL))
            .add(new TextInput(Component.translatable("buildbook.name"), () -> name, it -> name = it).setMaxLength(LONGEST).setHome().setEnter(this::save))
            .add(new Row(6)
                .add(new TextButton(Component.translatable("gui.cancel"), ButtonStyle.NORMAL, () -> self[0].close()).setWidth(Length.FILL))
                .add(new TextButton(Component.translatable("buildbook.save.confirm"), ButtonStyle.PRIMARY, this::save).setEnabled(this::isNamed).setWidth(Length.FILL)))
            .setWidth(Length.fixed(190))).setCentered().setPadding(10);
    }

    private Component size() {
        if (capture == null) return Component.empty();
        var box = capture.getBox();
        return Component.translatable("buildbook.site.size", box.width(), box.height(), box.depth());
    }

    private boolean isNamed() { return !name.isBlank(); }

    private void save() {
        if (!isNamed() || capture == null) return;
        question.close();
        BuildSaver.save(name.strip(), capture);
        capture = null;
    }

    /** Asks for the name of what the player has just marked out. */
    void ask(Capture capture) {
        this.capture = capture;
        name = "";
        question.open();
    }

    @Override
    public void draw(Pen pen, float delta) {
        pen.button(getArea(), BookIcon.SAVE, true);
        if (pen.hovers(getArea())) pen.setTooltip(List.of(Component.translatable("buildbook.save"), Component.translatable("buildbook.save.text").withStyle(net.minecraft.ChatFormatting.GRAY)));
    }

    @Override
    public boolean click(double x, double y, boolean doubleClick) {
        BuildSaver.start(true);
        return true;
    }

    @Override
    public BookOverlay getOverlay() { return question; }
}
