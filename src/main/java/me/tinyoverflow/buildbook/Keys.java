package me.tinyoverflow.buildbook;

import com.mojang.blaze3d.platform.InputConstants;
import me.tinyoverflow.bookbinder.api.BookToast;
import me.tinyoverflow.bookbinder.api.Toasts;
import me.tinyoverflow.bookbinder.api.selection.Selection;
import me.tinyoverflow.buildbook.core.Material;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.BuildSaver;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;

public final class Keys {
    public static final KeyMapping OPEN = new KeyMapping("key.buildbook.open", InputConstants.KEY_J, KeyMapping.Category.INVENTORY);
    public static final KeyMapping FETCH = new KeyMapping("key.buildbook.fetch", InputConstants.KEY_H, KeyMapping.Category.INVENTORY);
    /** Those have no key at first, because they are only for schematics. */
    public static final KeyMapping GHOST = new KeyMapping("key.buildbook.ghost", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.INVENTORY);
    public static final KeyMapping LAYERS = new KeyMapping("key.buildbook.layers", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.INVENTORY);
    public static final KeyMapping LAST = new KeyMapping("key.buildbook.last", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.INVENTORY);
    public static final KeyMapping SAVE = new KeyMapping("key.buildbook.save", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.INVENTORY);

    private Keys() {}

    static void register() {
        KeyMappingHelper.registerKeyMapping(OPEN);
        KeyMappingHelper.registerKeyMapping(FETCH);
        KeyMappingHelper.registerKeyMapping(GHOST);
        KeyMappingHelper.registerKeyMapping(LAYERS);
        KeyMappingHelper.registerKeyMapping(LAST);
        KeyMappingHelper.registerKeyMapping(SAVE);
    }

    private static boolean pressed(KeyMapping key) {
        boolean pressed = false;
        while (key.consumeClick()) pressed = true;
        return pressed;
    }

    static void tick(Minecraft client) {
        boolean open = pressed(OPEN);
        boolean fetch = pressed(FETCH);
        boolean ghost = pressed(GHOST);
        boolean layers = pressed(LAYERS);
        boolean last = pressed(LAST);
        boolean save = pressed(SAVE);
        if (Session.getNotebook() == null || client.player == null || client.gui.screen() != null) return;
        if (open) Buildbook.openBook(client);
        else if (fetch) Fetching.toggle();
        else if (ghost) Config.GHOST.set(!Config.GHOST.get());
        else if (layers) Config.GHOST_LAYERS.set(Config.GHOST_LAYERS.get() == Config.Layer.ALL ? Config.Layer.CURRENT : Config.Layer.ALL);
        else if (last) Config.LAST.set(!Config.LAST.get());
        else if (save && Selection.getActive() == null) BuildSaver.start(false);
    }

    /** The key for the book writes down the item below the mouse. True if it was used. */
    public static boolean pressedOver(Slot slot, KeyEvent event) {
        if (!OPEN.matches(event) || slot == null || !slot.hasItem() || Session.getNotebook() == null) return false;
        Project project = Session.getNotebook().getActive();
        String item = ItemIds.of(slot.getItem().getItem());
        int stack = ItemIds.stackSize(item);
        Material material = project.find(item).orElse(null);
        if (material == null) material = project.add(item, stack);
        else if (!Progress.isPlanned(project, material)) material.setGoal(material.getGoal() + stack);
        Session.changed();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
        Toasts.show(BookToast.of(Buildbook.ID, ItemIds.name(item)).text(Component.translatable("buildbook.toast.noted", Numbers.format(material.getGoal()))).icon(ItemIds.icon(item)).id("noted"));
        return true;
    }
}
