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
import net.minecraft.world.item.Item;

/** How far the projects are, from what is built, carried and stored right now. */
public final class Progress {
    private Progress() {}

    /** Null if there is none, or if it is a schematic and Litematica is not installed anymore. */
    public static Site siteOf(Project project) {
        return project.getSite() instanceof Site.Plan && !Schematics.isAvailable() ? null : project.getSite();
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

    public static Amounts of(Project project, Material material) {
        Site site = siteOf(project);
        Item item = ItemIds.find(material.getItem());
        return Amounts.of(material, built(project, site, material),
            Session.getCarried().getOrDefault(item, 0L), Stock.count(item));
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

    /** What the player still has to put into their inventory. */
    public static Map<Item, Long> toFetch(Project project) {
        var wanted = new HashMap<Item, Long>();
        for (Material material : project.getMaterials()) {
            Amounts amounts = of(project, material);
            Item item = ItemIds.find(material.getItem());
            long rest = material.isTicked() ? 0 : amounts.goal() - amounts.built() - amounts.carried();
            if (rest > 0 && item != net.minecraft.world.item.Items.AIR) wanted.put(item, rest);
        }
        return wanted;
    }
}
