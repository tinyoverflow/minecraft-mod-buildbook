package me.tinyoverflow.buildbook.book;

import java.util.List;
import me.tinyoverflow.buildbook.ItemIds;
import me.tinyoverflow.buildbook.Numbers;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.core.Amounts;
import me.tinyoverflow.buildbook.core.Material;
import me.tinyoverflow.buildbook.core.Project;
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

    public int getGoal() { return material.getGoal(); }
    public void setGoal(int goal) {
        if (goal == material.getGoal()) return;
        material.setGoal(goal);
        Session.changed();
    }

    public List<Component> getTooltip() {
        return isPlanned() ? List.of(Component.translatable("buildbook.planned")) : List.of();
    }

    public Component getRemoveText() { return Component.translatable("buildbook.remove.text", name()); }

    public void remove() {
        project.remove(material);
        Session.changed();
    }
}
