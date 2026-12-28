package me.tinyoverflow.buildbook.core;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** All projects on a server. One of those that are not in the archive is the active one, its materials are on the note, unless it was taken off. */
public final class Notebook {
    private final List<Project> projects = new ArrayList<>();
    private Project active;
    private boolean pinned = true;

    /** @param active null for the first one */
    public Notebook(List<Project> projects, UUID active) {
        // Older versions always kept an empty one.
        if (projects.size() > 1 || projects.stream().anyMatch(it -> !it.isBlank())) this.projects.addAll(projects);
        this.active = this.projects.stream().filter(it -> it.getId().equals(active) && !it.isArchived()).findFirst().orElseGet(this::first);
    }

    private Project first() { return projects.stream().filter(it -> !it.isArchived()).findFirst().orElseGet(() -> Project.create("")); }

    public List<Project> getProjects() {
        // Something was written on the note although there was no project.
        if (!projects.contains(active) && !active.isBlank()) projects.add(active);
        return List.copyOf(projects);
    }

    /** Without those in the archive. */
    public List<Project> getOpen() { return getProjects().stream().filter(it -> !it.isArchived()).toList(); }

    /** Never null. Without a project it is an empty one that is not in the list until there is something in it. */
    public Project getActive() { return active; }

    public void setActive(Project project) {
        if (projects.contains(project) && !project.isArchived()) active = project;
    }

    /** If the active project is on the note at the edge of the screen. */
    public boolean isPinned() { return pinned; }
    public void setPinned(boolean pinned) { this.pinned = pinned; }

    public Project create() {
        Project project = getProjects().contains(active) ? Project.create("") : active;
        projects.add(project);
        return project;
    }

    public void remove(Project project) {
        if (projects.remove(project)) leave(project);
    }

    public void archive(Project project) {
        if (!projects.contains(project)) return;
        project.setArchived(true);
        leave(project);
    }

    /** Takes it out of the archive. */
    public void restore(Project project) {
        project.setArchived(false);
        if (!getProjects().contains(active)) active = project;
    }

    private void leave(Project project) {
        if (active == project) active = first();
        // Who starts anew wants to see it.
        if (getOpen().isEmpty()) pinned = true;
    }
}
