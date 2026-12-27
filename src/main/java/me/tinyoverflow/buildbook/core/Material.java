package me.tinyoverflow.buildbook.core;

/** An item of a project and how many of it are needed. */
public final class Material {
    public static final int MAX = 999_999;

    private final String item;
    private int goal;
    private boolean ticked;
    private boolean planned;

    public Material(String item, int goal) {
        this.item = item;
        setGoal(goal);
    }

    /** Id of the item. */
    public String getItem() { return item; }

    public int getGoal() { return goal; }
    public void setGoal(int goal) { this.goal = Math.clamp(goal, 1, MAX); }

    /** Whether the player says that it is done, whatever is counted. */
    public boolean isTicked() { return ticked; }
    public void setTicked(boolean ticked) { this.ticked = ticked; }

    /** Whether it comes from a schematic, which then decides about the goal. */
    public boolean isPlanned() { return planned; }
    public void setPlanned(boolean planned) { this.planned = planned; }
}
