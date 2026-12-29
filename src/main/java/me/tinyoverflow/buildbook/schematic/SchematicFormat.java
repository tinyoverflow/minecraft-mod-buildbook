package me.tinyoverflow.buildbook.schematic;

/** How a schematic is written. Both can be read by Litematica. */
public enum SchematicFormat {
    /** Described in public, and used by WorldEdit and many others. */
    SCHEM(".schem"),
    /** The own one of Litematica. */
    LITEMATIC(".litematic");

    final String ending;

    SchematicFormat(String ending) {
        this.ending = ending;
    }
}
