package me.tinyoverflow.buildbook.compat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import me.tinyoverflow.buildbook.site.Blueprint;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

/** The schematics that Litematica has placed in this world. Without Litematica there are none. */
public final class Schematics {
    /** @param state another one than before means that it was moved, turned or changed */
    public record Placement(UUID id, String name, Object state) {}

    /** What Litematica does. In a class of its own, because that one can only be loaded with Litematica. */
    interface Source {
        List<Placement> placements();

        /** Null if it is gone. */
        CompletableFuture<Blueprint> read(UUID id);
    }

    private static Source source;

    private Schematics() {}

    public static void find() {
        if (FabricLoader.getInstance().isModLoaded("litematica")) attempt(() -> source = new Litematica());
    }

    /** Another version of Litematica can work differently. Then it is as if it was not there. */
    private static void attempt(Runnable action) {
        try {
            action.run();
        } catch (LinkageError e) {
            LoggerFactory.getLogger("Buildbook").error("This version of Litematica does not fit", e);
            source = null;
        }
    }

    public static boolean isAvailable() {
        return source != null;
    }

    public static List<Placement> getPlacements() {
        var found = new java.util.ArrayList<Placement>();
        if (source != null) attempt(() -> found.addAll(source.placements()));
        return found;
    }

    /** Null if it is not in this world. */
    public static CompletableFuture<Blueprint> read(UUID id) {
        var found = new java.util.ArrayList<CompletableFuture<Blueprint>>();
        if (source != null) attempt(() -> found.add(source.read(id)));
        return found.isEmpty() ? null : found.getFirst();
    }
}
