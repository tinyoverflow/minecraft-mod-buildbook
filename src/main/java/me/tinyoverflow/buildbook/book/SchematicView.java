package me.tinyoverflow.buildbook.book;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.Animations;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookIcon;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.TextLayout;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.IconButton;
import me.tinyoverflow.bookbinder.api.widget.Length;
import me.tinyoverflow.buildbook.preview.SchematicModel;
import me.tinyoverflow.buildbook.settings.Config;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/** A schematic in 3D. The mouse turns it, the wheel zooms, and a button in the corner takes both back. Another one switches between day and night. */
public final class SchematicView extends BookWidget {
    private static final int LINE = 10;
    private static final double TILT = 30;
    private static final double PER_PIXEL = 2;
    private static final double ZOOM_STEP = 1.2;
    private static final double SPEED = 18;
    /** It gets dark that much slower than it turns. */
    private static final double DUSK = .4;
    private static final long LONGEST_FRAME = 250;
    /** So much of the area is used. */
    private static final double FILLED = .95;

    private final Supplier<SchematicModel> model;
    private final Supplier<Component> text;
    /** From where a new model is seen first. */
    private final DoubleSupplier first;
    private double start;
    private SchematicModel shown;
    private double turn;
    private double tilt;
    private double zoom;
    private double wantedTurn;
    private double wantedTilt;
    private double wantedZoom;
    private double lastX;
    private double lastY;
    private boolean turning;
    /** 0 is noon, 1 is midnight. */
    private double night = Config.MODEL_NIGHT.get() ? 1 : 0;
    private long lastFrame = -1;

    SchematicView(Supplier<SchematicModel> model, Supplier<Component> text, DoubleSupplier first) {
        super(new Area(0, 0, 120, 60));
        this.model = model;
        this.text = text;
        this.first = first;
        setWidth(Length.FILL);
        jump();
    }

    /** Without a movement. */
    private void jump() {
        turn = wantedTurn = start = first.getAsDouble();
        tilt = wantedTilt = TILT;
        zoom = wantedZoom = 1;
    }

    /** Puts it back to how it was at the beginning. */
    public void reset() {
        // Not all the way back after several turns.
        turn = start + Math.IEEEremainder(turn - start, 360);
        wantedTurn = start;
        wantedTilt = TILT;
        wantedZoom = 1;
    }

    public double getTurn() { return wantedTurn; }
    public double getTilt() { return wantedTilt; }
    public double getZoom() { return wantedZoom; }
    /** Whether all of it can be seen. */
    public boolean isReady() { return shown != null && shown.isReady(); }

    private boolean isChanged() { return wantedTurn != start || wantedTilt != TILT || wantedZoom != 1; }

    /** Only there if there is something to take back. */
    public Area getResetArea() {
        return new Area(getArea().x() + getArea().w() - IconButton.SIZE, getArea().y(), IconButton.SIZE, IconButton.SIZE);
    }

    /** On the other side, so that it always stays where it is. */
    public Area getLightArea() { return new Area(getArea().x(), getArea().y(), IconButton.SIZE, IconButton.SIZE); }

    /** Large buildings can be looked at from as near as small ones. */
    private double nearest() { return shown == null ? 1 : Math.max(3, shown.getRadius() / 4); }

    @Override
    public int getMinHeight(int width) { return 40; }

    @Override
    public boolean click(double x, double y, boolean doubleClick) {
        turning = false;
        if (shown == null) return false;
        if (Config.MODEL_LIGHT.get() && getLightArea().contains(x, y)) {
            Config.MODEL_NIGHT.set(!Config.MODEL_NIGHT.get());
            return true;
        }
        if (isChanged() && (doubleClick || getResetArea().contains(x, y))) {
            reset();
            return true;
        }
        turning = true;
        lastX = x;
        lastY = y;
        return true;
    }

    @Override
    public void drag(double x, double y) {
        if (!turning) return;
        // Sticks to the mouse, only going back is smooth.
        turn = wantedTurn += (x - lastX) * PER_PIXEL;
        tilt = wantedTilt = Math.clamp(wantedTilt + (y - lastY) * PER_PIXEL, -90, 90);
        lastX = x;
        lastY = y;
    }

    @Override
    public void release() { turning = false; }

    @Override
    public boolean scroll(double x, double y, double amount) {
        if (shown == null) return false;
        double before = wantedZoom;
        wantedZoom = Math.clamp(wantedZoom * Math.pow(ZOOM_STEP, amount), 1, nearest());
        return wantedZoom != before;
    }

    private void step() {
        long now = Util.getMillis();
        double share = lastFrame < 0 || !Animations.areEnabled() ? 1 : 1 - Math.exp(-SPEED * Math.clamp(now - lastFrame, 0, LONGEST_FRAME) / 1000.0);
        lastFrame = now;
        turn += (wantedTurn - turn) * share;
        tilt += (wantedTilt - tilt) * share;
        zoom += (wantedZoom - zoom) * share;
        double wantedNight = Config.MODEL_NIGHT.get() ? 1 : 0;
        night += (wantedNight - night) * (share == 1 ? 1 : share * DUSK);
        // Otherwise it would be drawn again and again without a difference.
        if (Math.abs(wantedNight - night) < .002) night = wantedNight;
    }

    @Override
    public void draw(Pen pen, float delta) {
        var now = model.get();
        if (now != shown) {
            shown = now;
            turning = false;
            jump();
        }
        step();
        Area area = getArea();
        if (area.w() <= 0 || area.h() <= 0) return;
        if (now == null) {
            var lines = TextLayout.wrap(text.get().getString(), area.w(), pen::measure);
            int y = area.y() + area.h() / 2 - lines.size() * LINE / 2;
            for (int i = 0; i < lines.size(); i++) pen.textCenter(lines.get(i), area.x() + area.w() / 2, y + i * LINE, pen.getColors().muted());
            return;
        }
        now.draw(pen.getGraphics(), area.x(), area.y(), area.w(), area.h(), turn, tilt, FILLED * zoom * now.fit(area.w(), area.h(), tilt), Config.MODEL_LIGHT.get(), night, Config.MODEL_MOVING.get());
        boolean resets = isChanged() && pen.hovers(getResetArea());
        if (isChanged()) pen.button(getResetArea(), BookIcon.RELOAD, true);
        boolean lights = Config.MODEL_LIGHT.get() && pen.hovers(getLightArea());
        if (Config.MODEL_LIGHT.get()) pen.button(getLightArea(), Config.MODEL_NIGHT.get() ? BookIcon.SUN : BookIcon.MOON, true);
        if (lights) pen.setTooltip(List.of(Component.translatable(Config.MODEL_NIGHT.get() ? "buildbook.schematics.view.day" : "buildbook.schematics.view.night")));
        else if (resets) pen.setTooltip(List.of(Component.translatable("buildbook.schematics.view.reset")));
        else if (pen.hovers(area)) pen.getGraphics().requestCursor(CursorTypes.RESIZE_ALL);
    }
}
