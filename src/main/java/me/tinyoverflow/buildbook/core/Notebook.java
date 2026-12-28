package me.tinyoverflow.buildbook.core;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** All projects on a server, at least one. One of them is the active one, its materials are on the note. */
public final class Notebook {
    private final List<Project> projects = new ArrayList<>();
    private Project active;

    /** @param active null for the first one */
    public Notebook(List<Project> projects, UUID active) {
        this.projects.addAll(projects);
        if (projects.isEmpty()) this.projects.add(Project.create(""));
        this.active = this.projects.stream().filter(it -> it.getId().equals(active)).findFirst().orElse(this.projects.getFirst());
    }

    public List<Project> getProjects() { return List.copyOf(projects); }
    public Project getActive() { return active; }

    public void setActive(Project project) {
        if (projects.contains(project)) active = project;
    }

    public Project create() {
        Project project = Project.create("");
        projects.add(project);
        return project;
    }

    /** Whether there is nothing in it yet. */
    public boolean isBlank() { return projects.stream().allMatch(Project::isBlank); }

    /** An empty one takes the place of the last one. */
    public void remove(Project project) {
        if (!projects.remove(project)) return;
        if (projects.isEmpty()) create();
        if (active == project) active = projects.getFirst();
    }
}
