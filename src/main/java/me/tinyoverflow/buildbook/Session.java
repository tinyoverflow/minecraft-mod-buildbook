package me.tinyoverflow.buildbook;

import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import me.tinyoverflow.bookbinder.api.BookToast;
import me.tinyoverflow.bookbinder.api.Toasts;
import me.tinyoverflow.buildbook.core.Notebook;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.count.Carried;
import me.tinyoverflow.buildbook.mixin.BiomeManagerAccessor;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.site.Sites;
import me.tinyoverflow.buildbook.store.MovedFiles;
import me.tinyoverflow.buildbook.store.NotebookNbt;
import me.tinyoverflow.buildbook.store.NotebookStore;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.LevelResource;

/** The projects of the server the player is on, and what they carry. Only for the render thread. */
public final class Session {
    /** Ticks after a change before it is written. */
    private static final int DELAY = 40;

    private static final NotebookStore STORE = new NotebookStore(FabricLoader.getInstance().getGameDir().resolve(Buildbook.ID).resolve("servers"));
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(task -> {
        var thread = new Thread(task, "Buildbook storage");
        thread.setDaemon(true);
        return thread;
    });

    private static String server;
    private static Notebook notebook;
    private static Notebook shown;
    private static Map<Item, Long> carried = Map.of();
    private static int saveIn = -1;
    /** The one that was joined last. Only counts if the server really is a realm. */
    private static long realm;

    private Session() {}

    /** Null outside of a world. */
    public static Notebook getNotebook() { return notebook; }
    /** For the book. Stays after leaving, because the book can still be open then. */
    public static Notebook getShown() { return notebook != null ? notebook : shown; }
    public static Map<Item, Long> getCarried() { return carried; }
    public static void setRealm(long id) { realm = id; }

    /** The world the player is in. */
    public static Site.Place getPlace(ClientLevel level) {
        return new Site.Place(level.dimension().identifier().toString(), ((BiomeManagerAccessor) level.getBiomeManager()).getBiomeZoomSeed());
    }

    static void join(Minecraft client) {
        String now = serverId(client);
        if (notebook != null && now.equals(server)) return;
        leave();
        server = now;
        var loaded = STORE.load(server);
        notebook = loaded.notebook();
        // The player may have renamed files while they were on another server.
        Sites.follow(it -> SchematicFiles.exists(it) ? it : MovedFiles.find(it));
        if (loaded.problem() == null) return;
        warn(switch (loaded.problem()) {
            case BACKUP_USED -> "backup";
            case UNREADABLE -> "unreadable";
            case NEWER_VERSION -> "newer";
        });
    }

    private static void warn(String problem) {
        Toasts.show(BookToast.of(Buildbook.ID, Component.translatable("buildbook.store." + problem)).text(Component.translatable("buildbook.store." + problem + ".text")).id("store"));
    }

    private static String serverId(Minecraft client) {
        var local = client.getSingleplayerServer();
        // A new world often gets the name of one that was deleted.
        if (local != null) return "singleplayer:" + local.getWorldPath(LevelResource.ROOT).normalize().getFileName() + ":" + local.overworld().getSeed();
        var data = client.getCurrentServer();
        if (data == null) return "unknown";
        if (data.isRealm()) return "realm:" + realm;
        // The port changes whenever somebody opens the world.
        return data.isLan() ? "lan:" + data.name : data.ip.trim().toLowerCase(java.util.Locale.ROOT);
    }

    static void leave() {
        flush();
        server = null;
        shown = notebook;
        notebook = null;
        carried = Map.of();
    }

    /** Call it after changing a project. */
    public static void changed() {
        if (notebook != null && saveIn < 0) saveIn = DELAY;
    }

    static void tick(Minecraft client) {
        if (notebook == null || client.player == null) return;
        carried = Carried.of(client.player);
        if (saveIn > 0 && --saveIn == 0) save();
    }

    private static Future<?> save() {
        saveIn = -1;
        String where = server;
        // Copied here, because the projects can change while they are written.
        var tag = NotebookNbt.write(notebook);
        return WRITER.submit(() -> {
            if (!STORE.save(where, tag)) Minecraft.getInstance().execute(() -> warn("failed"));
        });
    }

    /** Writes what is not written yet and waits for it. */
    static void flush() {
        Future<?> last = notebook != null && saveIn >= 0 ? save() : WRITER.submit(() -> {});
        try {
            last.get();
        } catch (InterruptedException | ExecutionException e) {
            Buildbook.LOGGER.error("The projects could not be written", e);
        }
    }
}
