package me.tinyoverflow.buildbook.count;

/** Something at a site that is not as it was planned. */
public sealed interface Problem permits Mistake, Misfit {
    /** Whether it is the right thing, but the wrong way around. */
    boolean turned();
}
