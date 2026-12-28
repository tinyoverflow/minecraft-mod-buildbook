package me.tinyoverflow.buildbook.settings;

import me.tinyoverflow.bookbinder.api.settings.SettingValue;
import me.tinyoverflow.bookbinder.api.settings.SettingsFile;
import me.tinyoverflow.buildbook.Buildbook;

/** What the player has chosen, stored in {@code config/buildbook.json}. */
public final class Config {
    /** How the list next to the game looks. */
    public enum Note { PAPER, PLAIN, OFF }

    public enum Side { LEFT, RIGHT }

    private static final SettingsFile FILE = SettingsFile.of(Buildbook.ID);
    public static final SettingValue<Note> NOTE = FILE.choice("note", Note.PAPER);
    public static final SettingValue<Side> SIDE = FILE.choice("noteSide", Side.LEFT);
    /** Whether the note shows what is built as soon as the player is at the site. */
    public static final SettingValue<Boolean> BUILDING = FILE.toggle("noteBuilding", true);
    /** Whether corners are chosen with a camera that leaves the player. */
    public static final SettingValue<Boolean> CAMERA = FILE.toggle("freeCamera", true);
    /** Whether what is missing of a schematic can be seen in the world. */
    public static final SettingValue<Boolean> GHOST = FILE.toggle("ghost", true);

    private Config() {}
}
