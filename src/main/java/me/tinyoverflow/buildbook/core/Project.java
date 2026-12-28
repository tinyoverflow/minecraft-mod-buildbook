package me.tinyoverflow.buildbook.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Something the player builds, with a list of what is needed for it. */
public final class Project {
    private final UUID id;
    private String name;
    private String icon;
    private Site site;
    private boolean archived;
    private final List<Material> materials = new ArrayList<>();

    public Project(UUID id, String name) {
        this.id = id;
        this.name = name;
    }

    /** One that is in the archive already. */
    public static Project archived(UUID id, String name) {
        var project = new Project(id, name);
        project.archived = true;
        return project;
    }

    public static Project create(String name) {
        return new Project(UUID.randomUUID(), name);
    }

    public UUID getId() { return id; }
    /** Can be empty. */
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    /** Id of an item. Without a choice it is the first material, null if there is none either. */
    public String getIcon() {
        return icon != null ? icon : materials.isEmpty() ? null : materials.getFirst().getItem();
    }

    /** Null if the player has not chosen one. */
    public String getChosenIcon() { return icon; }
    public void setIcon(String icon) { this.icon = icon; }

    /** Nobody works on it anymore, so nothing of it is counted or shown in the world. */
    public boolean isArchived() { return archived; }
    void setArchived(boolean archived) { this.archived = archived; }

    /** Null without one. */
    public Site getSite() { return site; }

    /** Materials that only came from a schematic stay, but the player can change them then. */
    public void setSite(Site site) {
        this.site = site;
        if (!(site instanceof Site.Plan)) materials.forEach(it -> it.setPlanned(false));
    }

    /** Like a new one. */
    public boolean isBlank() { return name.isBlank() && icon == null && site == null && materials.isEmpty(); }

    public List<Material> getMaterials() { return List.copyOf(materials); }

    public Optional<Material> find(String item) {
        return materials.stream().filter(it -> it.getItem().equals(item)).findFirst();
    }

    /** The one that is there already, or a new one at the end. */
    public Material add(String item, int goal) {
        return find(item).orElseGet(() -> {
            var material = new Material(item, goal);
            materials.add(material);
            return material;
        });
    }

    public void remove(Material material) {
        materials.remove(material);
    }

    /** Takes over what a schematic needs. What it does not need anymore goes, what the player has added stays. */
    public void plan(Map<String, Integer> needed) {
        materials.removeIf(it -> it.isPlanned() && !needed.containsKey(it.getItem()));
        needed.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey())).forEach(entry -> {
            Material material = add(entry.getKey(), entry.getValue());
            material.setGoal(entry.getValue());
            material.setPlanned(true);
        });
    }
}
