package me.tinyoverflow.buildbook.book;

import java.util.List;
import me.tinyoverflow.bookbinder.api.BookColor;
import me.tinyoverflow.bookbinder.api.SegmentedBar.Segment;
import me.tinyoverflow.buildbook.core.Amounts;

/** What all bars have in common. */
public final class Rows {
    static final BookColor BUILT = BookColor.BLUE;
    static final BookColor CARRIED = BookColor.GREEN;
    static final BookColor STORED = BookColor.GOLD;

    private Rows() {}

    public static List<Segment> segments(Amounts amounts) {
        return List.of(new Segment(amounts.share(amounts.built() + amounts.ticked()), BUILT), new Segment(amounts.share(amounts.carried()), CARRIED), new Segment(amounts.share(amounts.stored()), STORED));
    }
}
