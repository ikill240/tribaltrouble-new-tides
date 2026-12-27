package com.oddlabs.tt.global;

/**
 * Which game this build is: Tribal Trouble 2: New Tides, with the new rules ticked by default and its own name and data
 * folder, or the original game, without the options for the new rules. In a class of its own, so that setting it loads
 * nothing else.
 */
public final class Edition {
    public static boolean new_tides = true;
    /** New Tides: the Extended rules start ticked in the skirmish form. */
    public static boolean extended_default = true;

    /** Data folder name (Windows/macOS) and portable-mode folder. */
    public static final String GAME_NAME = "TribalTrouble2";
    /** Lower-case folder name for the Linux/XDG and dot directories. */
    public static final String DIR_NAME = "tribaltrouble2";
    /** Window title. */
    public static final String TITLE = "Tribal Trouble 2: New Tides";

    private Edition() {
    }
}
