package me.tinyoverflow.buildbook.book;

import java.util.List;
import me.tinyoverflow.buildbook.ItemIds;
import me.tinyoverflow.buildbook.Numbers;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.core.Amounts;
import me.tinyoverflow.buildbook.core.Material;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.site.Sites;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** A material as the pages show it. */
public record MaterialEntry(Project project, Material material) {
    public Amounts amounts() { return Progress.of(project, material); }
    public int wrong() { return Progress.wrong(project, material); }
    public String name() { return ItemIds.name(material.getItem()).getString(); }
    public ItemStack getIcon() { return ItemIds.icon(material.getItem()); }
    public Component getStacks() { return Numbers.stacks(material.getItem(), material.getGoal()); }
    public String getAmount() { return Numbers.format(material.getGoal()); }
    public int getStackSize() { return ItemIds.stackSize(material.getItem()); }
    public boolean isPlanned() { return Progress.isPlanned(project, material); }

    /** Whether the player has taken it out of the schematic. */
    public boolean isExcluded() { return project.getExcluded().contains(material); }
    /** Instead of the amount in stacks, it says that it is not needed. */
    public Component getDetail() { return isExcluded() ? Component.translatable("buildbook.excluded", getAmount()) : getStacks(); }
    /** What is not needed has none. */
    public String getShownAmount() { return isExcluded() ? "" : getAmount(); }
    /** The player can change it. */
    public boolean isOwn() { return !isPlanned() && !isExcluded(); }

    public int getGoal() { return material.getGoal(); }
    public void setGoal(int goal) {
        if (goal == material.getGoal()) return;
        material.setGoal(goal);
        Session.changed();
    }

    public List<Component> getTooltip() {
        if (isExcluded()) return List.of(Component.translatable("buildbook.excluded.tooltip"));
        return isPlanned() ? List.of(Component.translatable("buildbook.planned")) : List.of();
    }

    /** Takes it out, or brings it back. */
    public void exclude() { Sites.exclude(project, material, !isExcluded()); }

    public Component getRemoveText() { return Component.translatable("buildbook.remove.text", name()); }

    public void remove() {
        project.remove(material);
        Session.changed();
    }
}
