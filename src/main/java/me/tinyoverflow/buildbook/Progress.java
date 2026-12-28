package me.tinyoverflow.buildbook;

import java.util.HashMap;
import java.util.Map;
import me.tinyoverflow.buildbook.compat.Schematics;
import me.tinyoverflow.buildbook.compat.Stock;
import me.tinyoverflow.buildbook.core.Amounts;
import me.tinyoverflow.buildbook.core.Material;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.count.Aging;
import me.tinyoverflow.buildbook.count.BlockItems;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** How far the projects are, from what is built, carried and stored right now. */
public final class Progress {
    private Progress() {}

    /** Null if there is none, or if it is a schematic of Litematica and that is not installed anymore. */
    public static Site siteOf(Project project) {
        return project.getSite() instanceof Site.Plan plan && plan.getDrawing() == null && !Schematics.isAvailable() ? null : project.getSite();
    }

    /** Whether a schematic decides about its goal. */
    public static boolean isPlanned(Project project, Material material) {
        return material.isPlanned() && siteOf(project) instanceof Site.Plan;
    }

    /** How many are placed the wrong way around. Only a schematic knows that. */
    public static int wrong(Project project, Material material) {
        return isPlanned(project, material) ? Math.min(material.getGoal(), project.getSite().getTally().get(material.getItem()).wrong()) : 0;
    }

    public static int wrong(Project project) {
        return project.getMaterials().stream().mapToInt(it -> wrong(project, it)).sum();
    }

    public static Amounts of(Project project, Material material) { return of(project, material, 0); }

    /** For building: what is placed the wrong way around is still to do. */
    public static Amounts right(Project project, Material material) { return of(project, material, wrong(project, material)); }

    private static Amounts of(Project project, Material material, int wrong) {
        Site site = siteOf(project);
        Item item = ItemIds.find(material.getItem());
        int built = built(project, site, material) - wrong;
        long carried = Session.getCarried().getOrDefault(item, 0L);
        long stored = Stock.count(item);
        if (material.getItem().equals(BlockItems.WATER)) {
            // One bucket is enough for a lake. While building it is empty every now and then.
            if (built > 0) carried += Session.getCarried().getOrDefault(Items.BUCKET, 0L);
            if (carried > 0) carried = material.getGoal();
            if (stored > 0) stored = material.getGoal();
        }
        return Amounts.of(material, built, carried, stored);
    }

    private static int built(Project project, Site site, Material material) {
        return switch (site) {
            case null -> 0;
            // The schematic already knows what every block should be.
            case Site.Plan plan -> plan.getTally().get(material.getItem()).built();
            case Site.Corners corners -> Aging.built(project, material.getItem(), corners.getTally());
        };
    }

    public static Amounts of(Project project) {
        return project.getMaterials().stream().map(it -> of(project, it)).reduce(Amounts.NONE, Amounts::plus);
    }

    /** Whether everything stands at the site, the right way around. What the player has ticked is fine too. */
    public static boolean isBuilt(Project project) {
        return siteOf(project) != null && !project.getMaterials().isEmpty() && wrong(project) == 0
            && project.getMaterials().stream().allMatch(it -> it.isTicked() || of(project, it).built() >= it.getGoal());
    }

    /** What the player still has to put into their inventory. */
    public static Map<Item, Long> toFetch(Project project) {
        var wanted = new HashMap<Item, Long>();
        for (Material material : project.getMaterials()) {
            Amounts amounts = of(project, material);
            Item item = ItemIds.find(material.getItem());
            long rest = material.isTicked() ? 0 : amounts.goal() - amounts.built() - amounts.carried();
            if (material.getItem().equals(BlockItems.WATER)) rest = Math.min(rest, 1);
            if (rest > 0 && item != Items.AIR) wanted.put(item, rest);
        }
        return wanted;
    }
}
