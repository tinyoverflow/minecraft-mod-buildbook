package me.tinyoverflow.buildbook.compat;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.item.Item;
import org.slf4j.LoggerFactory;

/** What Stashbook knows about the containers of the player. Without Stashbook nothing is stored anywhere. */
public final class Stock {
    /** @param containers how many are highlighted now
     *  @param missing what is not stored in this world */
    public record Fetched(int containers, Map<Item, Long> missing) {}

    /** What Stashbook does. In a class of its own, because that one can only be loaded with Stashbook. */
    interface Source {
        boolean isReady();
        int changes();
        long count(Item item);
        BookWidget containers(Supplier<Item> item);
        Fetched fetch(Map<Item, Long> wanted);
        int highlighted();
        void clear();
    }

    private static Source source;

    private Stock() {}

    public static void find() {
        // Older versions have no interface for other mods.
        if (FabricLoader.getInstance().isModLoaded("stashbook")) attempt(it -> source = new StashbookStock());
    }

    private static void attempt(Consumer<Source> action) {
        try {
            action.accept(source);
        } catch (LinkageError e) {
            LoggerFactory.getLogger("Buildbook").error("This version of Stashbook does not fit", e);
            source = null;
        }
    }

    private static <T> T ask(Function<Source, T> question, T otherwise) {
        if (source == null) return otherwise;
        var answer = new java.util.concurrent.atomic.AtomicReference<>(otherwise);
        attempt(it -> answer.set(question.apply(it)));
        return answer.get();
    }

    public static boolean isAvailable() { return source != null; }
    /** Whether it knows the containers of this server already. */
    public static boolean isReady() { return ask(Source::isReady, false); }
    /** Another number than before means that something has changed. */
    public static int getChanges() { return ask(Source::changes, 0); }
    public static long count(Item item) { return ask(it -> it.count(item), 0L); }
    /** Null without Stashbook. */
    public static BookWidget createContainerList(Supplier<Item> item) { return ask(it -> it.containers(item), null); }
    public static Fetched fetch(Map<Item, Long> wanted) { return ask(it -> it.fetch(wanted), new Fetched(0, wanted)); }
    public static int getHighlighted() { return ask(Source::highlighted, 0); }
    public static void clearHighlights() { if (source != null) attempt(Source::clear); }
}
