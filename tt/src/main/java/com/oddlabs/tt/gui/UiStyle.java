package com.oddlabs.tt.gui;

/**
 * Which look the GUI uses, set by the host before the GUI starts: the original skin, or the modern one (slate glass
 * forms, panels behind the in-game buttons). Its own class, so setting it doesn't load the skin first.
 */
public final class UiStyle {
    public static boolean modern;
    /** Modern UI: the dark panels behind the HUD's button groups (off: the buttons float over the world). */
    public static boolean panels = false;

    private UiStyle() {
    }
}
