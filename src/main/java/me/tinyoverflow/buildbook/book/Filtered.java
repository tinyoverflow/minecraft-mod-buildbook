package me.tinyoverflow.buildbook.book;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;
import me.tinyoverflow.bookbinder.api.SearchQuery;
import me.tinyoverflow.bookbinder.api.widget.SortOrder;
import net.minecraft.client.Minecraft;

/**
 * What a search field shows of a list. The order stays while the player changes numbers, otherwise entries would run away from the mouse.
 * It only sorts again if there are other entries, or if the player searches or sorts.
 */
final class Filtered<T> {
    static final SortOrder FIRST = new SortOrder(0, false);

    private final Function<T, String[]> texts;
    private final List<Comparator<T>> fields;
    /** These always come first. */
    private final Predicate<T> first;
    private String query = "";
    private SortOrder order = FIRST;
    private List<T> all;
    private List<T> shown = List.of();

    /** @param texts where to search
     *  @param fields null keeps the order in which they were added */
    Filtered(Function<T, String[]> texts, Predicate<T> first, List<Comparator<T>> fields) {
        this.texts = texts;
        this.first = first;
        this.fields = fields;
    }

    static Comparator<Object> names() {
        return Collator.getInstance(Locale.forLanguageTag(Minecraft.getInstance().getLanguageManager().getSelected().replace('_', '-')));
    }

    String getQuery() { return query; }
    void setQuery(String query) {
        if (query.equals(this.query)) return;
        this.query = query;
        reset();
    }

    SortOrder getOrder() { return order; }
    void setOrder(SortOrder order) {
        this.order = order;
        reset();
    }

    void reset() {
        all = null;
    }

    List<T> of(List<T> now) {
        if (now.equals(all)) return shown;
        all = List.copyOf(now);
        var search = SearchQuery.of(query);
        var found = new ArrayList<>(all.stream().filter(it -> search.isEmpty() || search.matches(texts.apply(it))).toList());
        Comparator<T> field = order.field() < fields.size() ? fields.get(order.field()) : null;
        if (field != null) found.sort(order.descending() ? field.reversed() : field);
        else if (order.descending()) Collections.reverse(found);
        found.sort(Comparator.comparing(it -> !first.test(it)));
        return shown = List.copyOf(found);
    }
}
