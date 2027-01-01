package me.tinyoverflow.buildbook.settings;

import me.tinyoverflow.bookbinder.api.settings.SettingValue;
import me.tinyoverflow.bookbinder.api.settings.SettingsFile;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.schematic.SchematicFormat;

/** What the player has chosen, stored in {@code config/buildbook.json}. */
public final class Config {
    /** How the list next to the game looks. */
    public enum Note { PAPER, PLAIN, OFF }

    public enum Side { LEFT, RIGHT }

    /** Which schematics can be seen: those of all projects, or only the one on the note. */
    public enum Shown { ALL, ACTIVE }

    /** All of a schematic, or only up to the lowest layer that is not finished yet. */
    public enum Layer { ALL, CURRENT }

    /** The signs in wrong blocks. */
    public enum Mark { VISIBLE, THROUGH, OFF }

    private static final SettingsFile FILE = SettingsFile.of(Buildbook.ID);
    public static final SettingValue<Note> NOTE = FILE.choice("note", Note.PAPER);
    public static final SettingValue<Side> SIDE = FILE.choice("noteSide", Side.LEFT);
    /** Whether the note shows what is built as soon as the player is at the site. */
    public static final SettingValue<Boolean> BUILDING = FILE.toggle("noteBuilding", true);
    /** Whether it only shows what the player has with them then. */
    public static final SettingValue<Boolean> BUILDING_CARRIED = FILE.toggle("noteBuildingCarried", true);
    /** How many materials are on the note. */
    public static final SettingValue<Integer> ROWS = FILE.number("noteRows", 6);
    /** Whether the book shows schematics in 3D. */
    public static final SettingValue<Boolean> MODEL = FILE.toggle("schematicModel", true);
    /** Where the player was the last time they have chosen files, not a setting. */
    public static final SettingValue<String> IMPORT_FOLDER = FILE.text("importFolder", "");
    /** Whether files can be dragged into the window. */
    public static final SettingValue<Boolean> DROP = FILE.toggle("dropFiles", true);
    /** Whether it starts at the side with the entrance. */
    public static final SettingValue<Boolean> MODEL_FRONT = FILE.toggle("schematicFront", true);
    /** Whether it has light and shadow. */
    public static final SettingValue<Boolean> MODEL_LIGHT = FILE.toggle("schematicLight", true);
    /** Whether fire and water move. */
    public static final SettingValue<Boolean> MODEL_MOVING = FILE.toggle("schematicMoving", true);
    /** Whether it is seen at night. It is changed at the model, not a setting. */
    public static final SettingValue<Boolean> MODEL_NIGHT = FILE.toggle("schematicNight", false);
    /** Whether there is a message as soon as a project is built. */
    public static final SettingValue<Boolean> BUILT = FILE.toggle("builtMessage", true);
    /** Whether corners are chosen with a camera that leaves the player. */
    public static final SettingValue<Boolean> CAMERA = FILE.toggle("freeCamera", true);
    /** Whether what is missing of a schematic can be seen in the world. */
    public static final SettingValue<Boolean> GHOST = FILE.toggle("ghost", true);
    public static final SettingValue<Shown> GHOSTS = FILE.choice("ghosts", Shown.ALL);
    /** Whether the player sees all schematics completely while they choose a place, no matter what the other options say. */
    public static final SettingValue<Boolean> GHOSTS_PLACING = FILE.toggle("ghostsPlacing", true);
    public static final SettingValue<Layer> GHOST_LAYERS = FILE.choice("ghostLayers", Layer.ALL);
    /** Whether every project has a slider for how much of its schematic can be seen. */
    public static final SettingValue<Boolean> GHOST_HEIGHT = FILE.toggle("ghostHeight", true);
    /** Whether blocks that are placed the wrong way around, or are other ones, are red. */
    public static final SettingValue<Boolean> GHOST_WRONG = FILE.toggle("ghostWrong", true);
    public static final SettingValue<Mark> MARKS = FILE.choice("marks", Mark.VISIBLE);
    /** Whether note blocks with another note than planned are wrong. */
    public static final SettingValue<Boolean> TUNING = FILE.toggle("noteBlocks", true);
    /** Whether fast clicks stop as soon as a note block has the right note. */
    public static final SettingValue<Boolean> TUNING_STOP = FILE.toggle("noteBlocksStop", true);
    /** Whether the last places for the block in the hand are highlighted. */
    public static final SettingValue<Boolean> LAST = FILE.toggle("lastBlocks", true);
    /** From how many on. */
    public static final SettingValue<Integer> LAST_COUNT = FILE.number("lastBlocksCount", 5);
    public static final SettingValue<SchematicFormat> SAVE_FORMAT = FILE.choice("saveFormat", SchematicFormat.SCHEM);
    /** Whether empty space around a building is left out when it is saved as a schematic. */
    public static final SettingValue<Boolean> SAVE_TRIMS = FILE.toggle("saveTrims", true);
    /** Whether frames, paintings, armor stands and texts on signs are saved too. */
    public static final SettingValue<Boolean> SAVE_FITTINGS = FILE.toggle("saveFittings", true);
    /** Whether they belong to schematics that are placed. */
    public static final SettingValue<Boolean> FITTINGS = FILE.toggle("fittings", true);
    /** Whether light and barriers belong to schematics. Only the creative mode has them. */
    public static final SettingValue<Boolean> INVISIBLE = FILE.toggle("invisibleBlocks", false);
    /** Whether texts on signs are compared with those of the schematic. */
    public static final SettingValue<Boolean> SIGNS = FILE.toggle("signTexts", true);
    /** Whether the text is there already when the player writes on a planned sign. */
    public static final SettingValue<Boolean> SIGN_FILL = FILE.toggle("signFill", true);
    /** Whether the planned painting is chosen. Only the creative mode allows that. */
    public static final SettingValue<Boolean> PAINTINGS = FILE.toggle("choosePaintings", true);
    /** Whether the list of projects shows those in the archive too. It is changed there. */
    public static final SettingValue<Boolean> ARCHIVED = FILE.toggle("showArchived", false);

    private Config() {}
}
