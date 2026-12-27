package me.tinyoverflow.buildbook.book;

import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.Composite;
import me.tinyoverflow.bookbinder.api.widget.Spacer;
import me.tinyoverflow.buildbook.compat.Stock;
import net.minecraft.world.item.Item;

/** The list that Stashbook makes. */
final class Containers extends Composite {
    Containers(Supplier<Item> item) {
        BookWidget list = Stock.createContainerList(item);
        setContent(list == null ? new Spacer() : list);
    }
}
