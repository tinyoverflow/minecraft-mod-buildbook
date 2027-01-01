package me.tinyoverflow.buildbook;

import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.book.Parts;
import me.tinyoverflow.buildbook.compat.Schematics;
import me.tinyoverflow.buildbook.compat.Stock;
import me.tinyoverflow.buildbook.preview.MarkHud;
import me.tinyoverflow.buildbook.preview.Preview;
import me.tinyoverflow.buildbook.preview.Tuner;
import me.tinyoverflow.buildbook.preview.SchematicRenderer;
import me.tinyoverflow.buildbook.site.PaintingChooser;
import me.tinyoverflow.buildbook.site.Sites;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Buildbook implements ClientModInitializer {
    public static final String ID = "buildbook";
    public static final Logger LOGGER = LoggerFactory.getLogger("Buildbook");

    /** Set by the network. Minecraft drops waiting tasks when it leaves, so a task would sometimes be lost. */
    private static volatile boolean gone;

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }

    @Override
    public void onInitializeClient() {
        Parts.register();
        Keys.register();
        Sites.register();
        Preview.register();
        PaintingChooser.register();
        Tuner.register();
        PictureInPictureRendererRegistry.register(context -> new SchematicRenderer());
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            // The other mods are ready now.
            Stock.find();
            Schematics.find();
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Session.flush());
        ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> {
            leaveIfGone();
            Session.join(client);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> gone = true);
        ClientTickEvents.END_CLIENT_TICK.register(Buildbook::tick);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id("note"), NoteHud::draw);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id("mark"), MarkHud::draw);
    }

    private static void leaveIfGone() {
        if (!gone) return;
        gone = false;
        Fetching.stop();
        NoteHud.tick();
        Announcer.reset();
        Session.leave();
    }

    private static void tick(Minecraft client) {
        leaveIfGone();
        Session.tick(client);
        NoteHud.tick();
        Keys.tick(client);
        if (Session.getNotebook() == null || client.player == null) {
            Preview.tick();
            return;
        }
        Sites.tick(client);
        Preview.tick();
        Fetching.tick();
        Announcer.tick(client);
    }

    static void openBook(Minecraft client) {
        if (Session.getNotebook() != null && client.player != null) client.gui.setScreen(new BuildScreen());
    }
}
