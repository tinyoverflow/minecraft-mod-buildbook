package me.tinyoverflow.buildbook;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import me.tinyoverflow.bookbinder.api.BookToast;
import me.tinyoverflow.bookbinder.api.Toasts;
import me.tinyoverflow.buildbook.compat.Stock;
import me.tinyoverflow.buildbook.core.Amounts;
import me.tinyoverflow.buildbook.core.Material;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.settings.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Tells the player when something was collected or a project is built. Only what they did counts, not what they changed in the book. */
public final class Announcer {
    /** Stashbook needs a moment after a container was closed. */
    private static final int REST = 5;

    private record Seen(int goal, boolean ticked, long have, boolean done) {}
    private record Situation(Project project, boolean stock) {}

    private static Situation situation;
    private static Map<String, Seen> seen = Map.of();
    /** Which projects were built the last time. Null if that is not known. */
    private static Map<UUID, Boolean> built;
    private static final Set<String> TOLD = new HashSet<>();
    private static int rest;

    private Announcer() {}

    /** The next change is not worth a message. */
    public static void skip() {
        situation = null;
        built = null;
    }

    static void reset() {
        skip();
        TOLD.clear();
    }

    static void tick(Minecraft client) {
        // Items that move between a chest and the inventory are counted twice for a moment.
        if (client.player.containerMenu != client.player.inventoryMenu || !client.player.containerMenu.getCarried().isEmpty()) rest = REST;
        if (rest-- > 0) return;
        rest = REST;
        lookAtSites();
        // Nobody collects for it at the moment.
        if (!Session.getNotebook().isPinned()) {
            situation = null;
            return;
        }
        Project project = Session.getNotebook().getActive();
        var now = new HashMap<String, Seen>();
        for (Material material : project.getMaterials()) {
            Amounts amounts = Progress.of(project, material);
            now.put(material.getItem(), new Seen(material.getGoal(), material.isTicked(), amounts.collected(), amounts.isDone()));
        }
        var here = new Situation(project, Stock.isReady());
        if (here.equals(situation)) compare(project, now);
        situation = here;
        seen = now;
    }

    /** Of all projects, because one can build without the note too. */
    private static void lookAtSites() {
        var now = new HashMap<UUID, Boolean>();
        for (Project project : Session.getNotebook().getProjects()) {
            boolean done = Progress.isBuilt(project);
            now.put(project.getId(), done);
            if (!done || !Config.BUILT.get() || built == null || built.getOrDefault(project.getId(), true) || !TOLD.add(project.getId() + "built" + Progress.of(project).goal())) continue;
            Toasts.show(BookToast.of(Buildbook.ID, Names.of(project)).text(Component.translatable("buildbook.toast.built")).icon(ItemIds.icon(Names.icon(project))).id("built." + project.getId()));
        }
        built = now;
    }

    private static void compare(Project project, Map<String, Seen> now) {
        boolean finished = false;
        for (Material material : project.getMaterials()) {
            Seen before = seen.get(material.getItem());
            Seen after = now.get(material.getItem());
            if (before == null || before.goal != after.goal || before.ticked != after.ticked || after.have <= before.have) continue;
            if (after.done && !before.done) {
                if (!TOLD.add(project.getId() + material.getItem() + after.goal)) continue;
                finished = true;
                Toasts.close(Buildbook.ID, "progress");
                show(material, Component.translatable("buildbook.toast.done"), Component.translatable("buildbook.toast.done.text", Numbers.format(after.goal), ItemIds.name(material.getItem())), "done." + material.getItem(), -1);
            } else if (Config.NOTE.get() == Config.Note.OFF) {
                show(material, ItemIds.name(material.getItem()), Component.literal(Numbers.format(after.have) + " / " + Numbers.format(after.goal)), "progress", (double) after.have / after.goal);
            }
        }
        if (finished && now.values().stream().allMatch(Seen::done)) {
            Toasts.show(BookToast.of(Buildbook.ID, Names.of(project)).text(Component.translatable("buildbook.toast.all")).icon(ItemIds.icon(Names.icon(project))).id("all"));
        }
    }

    private static void show(Material material, Component title, Component text, String id, double progress) {
        var toast = BookToast.of(Buildbook.ID, title).text(text).icon(ItemIds.icon(material.getItem())).id(id);
        Toasts.show(progress < 0 ? toast : toast.progress(progress));
    }
}
