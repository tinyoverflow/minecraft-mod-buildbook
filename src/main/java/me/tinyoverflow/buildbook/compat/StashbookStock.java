package me.tinyoverflow.buildbook.compat;

import java.util.Map;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.stashbook.api.Stashbook;
import net.minecraft.world.item.Item;

final class StashbookStock implements Stock.Source {
    StashbookStock() {
        // Fails right away if the interface is missing.
        Stashbook.getChanges();
    }

    @Override public boolean isReady() { return Stashbook.isReady(); }
    @Override public int changes() { return Stashbook.getChanges(); }
    @Override public long count(Item item) { return Stashbook.getCount(item); }
    @Override public BookWidget containers(Supplier<Item> item) { return Stashbook.createContainerList(item); }
    @Override public int highlighted() { return Stashbook.getHighlighted(); }
    @Override public void clear() { Stashbook.clearHighlights(); }

    @Override
    public Stock.Fetched fetch(Map<Item, Long> wanted) {
        var fetched = Stashbook.fetch(wanted);
        return new Stock.Fetched(fetched.containers(), fetched.missing());
    }
}
