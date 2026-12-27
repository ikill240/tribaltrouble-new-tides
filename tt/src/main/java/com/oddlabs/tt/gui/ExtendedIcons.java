package com.oddlabs.tt.gui;

import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.render.Texture;
import org.jspecify.annotations.NonNull;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.util.HashMap;
import java.util.Map;

/**
 * Icons for the Extended rules' buttons (palisade, shrine, champion, scout, shaman / skald, slinger, the upgrades,
 * the fourth and fifth chieftain spells, guard / patrol / stand ground), one atlas per race prefix ("natives_",
 * "vikings_") in /gui/icons_extended.xml over /textures/gui/icons_extended.
 */
public final class ExtendedIcons {
    private static ExtendedIcons icons;

    private final @NonNull Map<String, ModeIconQuads> quads = new HashMap<>();
    private final @NonNull Map<String, IconQuad> single = new HashMap<>(); // status icons: one quad

    private ExtendedIcons() {
        Node root = Icons.loadFile("/gui/icons_extended.xml", new GUIErrorHandler());
        Texture texture = Icons.loadTexture(root);
        NodeList nl = root.getChildNodes();
        for (int i = 0; i < nl.getLength(); i++) {
            Node n = nl.item(i);
            if (n instanceof Element) {
                if (n.getNodeName().endsWith("_status_icon"))
                    single.put(n.getNodeName(), Icons.getIconQuad(n, texture));
                else
                    quads.put(n.getNodeName(), Icons.getIconQuads(n, texture));
            }
        }
    }

    public static @NonNull ExtendedIcons getIcons() {
        if (icons == null)
            icons = new ExtendedIcons();
        return icons;
    }

    /** A small status icon (gold_status_icon, crystal_status_icon, herbs_status_icon, coal_status_icon). */
    public @NonNull IconQuad getStatus(@NonNull String name) {
        IconQuad q = single.get(name);
        if (q == null)
            throw new IllegalArgumentException("No extended status icon " + name);
        return q;
    }

    /** A status icon with the race's own look when it has one ("vikings_" / "natives_" + name), else the shared one. */
    public @NonNull IconQuad getStatus(boolean vikings, @NonNull String name) {
        IconQuad q = single.get((vikings ? "vikings_" : "natives_") + name);
        return q != null ? q : getStatus(name);
    }

    /** The status icon of one of the new resources (ExtendedResources.RARE order). */
    public @NonNull IconQuad getRareStatus(int rare_index) {
        return getStatus(RARE_NAMES[rare_index] + "_status_icon");
    }

    public static final String[] RARE_NAMES = {"gold", "crystal", "herbs", "coal", "diamond"};

    /** An icon by its full name (with the race prefix), or null. */
    public @org.jspecify.annotations.Nullable ModeIconQuads find(@NonNull String full_name) {
        return quads.get(full_name);
    }

    /** The race's icon called name (without the race prefix), e.g. "champion_icon". */
    public @NonNull ModeIconQuads get(@NonNull Race race, @NonNull String name) {
        boolean vikings = race.getIcons() == GUIIcons.getIcons().getVikingIcons();
        ModeIconQuads q = quads.get((vikings ? "vikings_" : "natives_") + name);
        if (q == null)
            q = quads.get("natives_" + name);
        if (q == null)
            throw new IllegalArgumentException("No extended icon " + name);
        return q;
    }
}
