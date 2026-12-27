package me.tinyoverflow.buildbook.core;

/**
 * How much of a goal is there. An item only counts as long as something is missing: first what is built, then what the player carries, then what is stored.
 *
 * @param ticked what counts only because the player says that it is done
 */
public record Amounts(long goal, long built, long ticked, long carried, long stored) {
    public static final Amounts NONE = new Amounts(0, 0, 0, 0, 0);

    public static Amounts of(Material material, long built, long carried, long stored) {
        long rest = material.getGoal();
        long usedBuilt = Math.min(rest, built);
        rest -= usedBuilt;
        long usedCarried = Math.min(rest, carried);
        rest -= usedCarried;
        long usedStored = Math.min(rest, stored);
        rest -= usedStored;
        return new Amounts(material.getGoal(), usedBuilt, material.isTicked() ? rest : 0, usedCarried, usedStored);
    }

    public Amounts plus(Amounts other) {
        return new Amounts(goal + other.goal, built + other.built, ticked + other.ticked, carried + other.carried, stored + other.stored);
    }

    /** Without what the player has only ticked. */
    public long collected() { return built + carried + stored; }
    public long missing() { return goal - collected() - ticked; }
    public boolean isDone() { return goal > 0 && missing() == 0; }

    /** Rounded down, so it only says 100 if everything is there. */
    public int percent() {
        return goal == 0 ? 0 : (int) ((goal - missing()) * 100 / goal);
    }

    public double share(long part) {
        return goal == 0 ? 0 : (double) part / goal;
    }
}
