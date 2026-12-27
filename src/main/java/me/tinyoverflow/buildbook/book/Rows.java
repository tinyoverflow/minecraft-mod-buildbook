package me.tinyoverflow.buildbook.book;

import java.util.List;
import me.tinyoverflow.bookbinder.api.BookColor;
import me.tinyoverflow.bookbinder.api.SegmentedBar.Segment;
import me.tinyoverflow.buildbook.core.Amounts;

/** What all bars have in common. */
public final class Rows {
    /** Dark next to bright, because the bars are too thin to tell similar shades apart. */
    static final BookColor BUILT = BookColor.of(0x2f5db0, 0x3f6cc0);
    static final BookColor CARRIED = BookColor.of(0x8cc84b, 0x9ad45c);
    static final BookColor STORED = BookColor.GOLD;

    private Rows() {}

    public static List<Segment> segments(Amounts amounts) {
        return List.of(new Segment(amounts.share(amounts.built() + amounts.ticked()), BUILT), new Segment(amounts.share(amounts.carried()), CARRIED), new Segment(amounts.share(amounts.stored()), STORED));
    }
}
