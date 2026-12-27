package com.oddlabs.tt.gui;

import com.oddlabs.tt.render.Texture;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Node;

/**
 * The Rising Tide's own sea charts (gui/saga_chart_p&lt;page&gt;_s&lt;style&gt;.xml: the map, the islands and their
 * pins, made by gen_saga_chart.py), one per page of the story - the first sea, the far sea, the Elemental Rift - drawn
 * as a tropical, a northern or a Rift chart (the seas follow the tribe: the Vikings sail south first, the Natives
 * north). The faces are those of the player's own tribe from the original campaigns' atlases - chieftain, advisor,
 * warrior, a rival of the same blood, a rival of the other tribe and the golden oracle.
 */
public final class SagaCampaignIcons implements CampaignIcons {
    public static final int NUM_ISLANDS = 56;
    /**
     * The hidden crossings of each page (gen_saga_chart.py's HIDDEN_ROUTES), drawn once both their islands are known.
     */
    private static final int @NonNull [] @NonNull [] @NonNull [] HIDDEN_ROUTES = {{{8, 21}, {7, 21}, {3, 22}, {1, 22}, {4, 23}, {5, 23}, {10, 24}, {12, 24}, {12, 25}, {14, 25}, {20, 26}, {17, 26}, {19, 27}, {6, 27}, {14, 28}, {12, 28}}, {{29, 38}, {31, 38}, {34, 39}, {36, 39}}, {{42, 47}, {44, 47}}};
    private static final Chart[][] charts = new Chart[3][3];
    private static final SagaCampaignIcons[][][] icons = new SagaCampaignIcons[2][3][3];

    private final @NonNull IconQuad @NonNull [] faces;
    private final int page, style;

    /** A chart, loaded once. */
    private static final class Chart {
        final @NonNull IconQuad map;
        final @Nullable MapIslandData @NonNull [] islands = new MapIslandData[NUM_ISLANDS];
        final @NonNull IconQuad @NonNull [] flags = new IconQuad[3];
        final @NonNull IconQuad @NonNull [] boats = new IconQuad[3];
        final @NonNull GUIIcon @NonNull [] routes;

        Chart(int page, int style) {
            Node root = Icons.loadFile("/gui/saga_chart_p" + page + "_s" + style + ".xml", new GUIErrorHandler());
            Texture atlas = Icons.loadTexture(root);
            for (int i = 0; i < 3; i++) {
                flags[i] = Icons.getNamedIconQuad(root, "flag" + i, atlas);
                boats[i] = Icons.getNamedIconQuad(root, "boat" + i, atlas);
            }
            map = Icons.getNamedIconQuad(root, "map", atlas);
            int[][] hidden = HIDDEN_ROUTES[page];
            routes = new GUIIcon[hidden.length];
            for (int i = 0; i < hidden.length; i++) {
                String name = "route" + hidden[i][0] + "_" + hidden[i][1];
                IconQuad quad = Icons.getNamedIconQuad(root, name, atlas);
                Node n = Icons.getNodeByName(name, root);
                routes[i] = new GUIIcon(quad);
                routes[i].setPos(Icons.getInt(n, "x"), atlas.getHeight() - Icons.getInt(n, "y"));
            }
            for (int i = 0; i < NUM_ISLANDS; i++) {
                Node node = find("island" + i, root);
                if (node == null)
                    continue; // (on another page)
                ModeIconQuads quads = Icons.getNamedIconQuads(node, "island", atlas);
                Node n = Icons.getNodeByName("island", node);
                int x = Icons.getInt(n, "x");
                int y = atlas.getHeight() - Icons.getInt(n, "y");
                int pin_index = Icons.getInt(n, "pin_index");
                int pin_x = Icons.getInt(n, "pin_x");
                int pin_y = atlas.getHeight() - Icons.getInt(n, "pin_y");
                islands[i] = new MapIslandData(quads, x, y, flags[pin_index], boats[pin_index], pin_x, pin_y);
            }
        }
    }

    private static @Nullable Node find(@NonNull String name, @NonNull Node n) {
        var nl = n.getChildNodes();
        for (int i = 0; i < nl.getLength(); i++)
            if (nl.item(i).getNodeName().equals(name))
                return nl.item(i);
        return null;
    }

    private @NonNull Chart chart() {
        if (charts[page][style] == null)
            charts[page][style] = new Chart(page, style);
        return charts[page][style];
    }

    /** The icons for the tribe, showing a page of the chart in a style (0 tropical, 1 northern, 2 the Rift). */
    public static @NonNull SagaCampaignIcons get(boolean native_tribe, int page, int style) {
        int t = native_tribe ? 1 : 0;
        if (icons[t][page][style] == null) {
            IconQuad[] faces;
            if (native_tribe) {
                IconQuad[] n = NativeCampaignIcons.getIcons().getFaces();
                IconQuad[] v = VikingCampaignIcons.getIcons().getFaces();
                faces = new IconQuad[]{n[0], n[2], n[4], n[1], n[7], v[8]};
            } else {
                IconQuad[] v = VikingCampaignIcons.getIcons().getFaces();
                faces = new IconQuad[]{v[0], v[1], v[4], v[6], v[7], v[8]};
            }
            icons[t][page][style] = new SagaCampaignIcons(faces, page, style);
        }
        return icons[t][page][style];
    }

    /** (The first page, for code that doesn't know about pages.) */
    public static @NonNull SagaCampaignIcons get(boolean native_tribe) {
        return get(native_tribe, 0, native_tribe ? 1 : 0);
    }

    private SagaCampaignIcons(@NonNull IconQuad @NonNull [] faces, int page, int style) {
        this.faces = faces;
        this.page = page;
        this.style = style;
    }

    public int getNumRoutes() {
        return HIDDEN_ROUTES[page].length;
    }

    /** A pin: 0 black (the tribe's own island), 1 red (enemy / not won yet), 2 green (an allied tribe's). */
    public @NonNull IconQuad getPin(int k) {
        return chart().flags[k];
    }

    /** The two islands a hidden crossing joins. */
    public int @NonNull [] getRouteEnds(int i) {
        return HIDDEN_ROUTES[page][i];
    }

    /** The hidden crossing between two islands, placed on the chart. */
    public @NonNull GUIIcon getRoute(int i) {
        return chart().routes[i];
    }

    @Override
    public @NonNull GUIIcon @NonNull [] getHiddenRoutes() {
        return new GUIIcon[0];
    }

    @Override
    public @NonNull IconQuad @NonNull [] getFaces() {
        return faces;
    }

    @Override
    public @NonNull IconQuad getMap() {
        return chart().map;
    }

    @Override
    public int getNumIslands() {
        return NUM_ISLANDS;
    }

    /** Null for an island on another page. */
    @Override
    public MapIslandData getMapIslandData(int i) {
        return chart().islands[i];
    }
}
