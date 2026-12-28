package com.oddlabs.tt.delegate;

import com.oddlabs.tt.camera.CameraState;
import com.oddlabs.tt.camera.GameCamera;
import com.oddlabs.tt.gui.MouseButton;
import com.oddlabs.tt.input.GameAction;
import com.oddlabs.tt.input.InputEvent;
import com.oddlabs.tt.input.InputPhase;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.BuildingTemplate;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.Shipyard;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.render.BuildingGhostRenderer;
import com.oddlabs.tt.render.LandscapeLocation;
import com.oddlabs.tt.render.LandscapeRenderer;
import com.oddlabs.tt.render.MatrixStack;
import com.oddlabs.tt.render.RenderQueues;
import com.oddlabs.tt.render.Renderer;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

public final class PlacingDelegate extends ControllableCameraDelegate {
    private static final Logger logger = Logger.getLogger(PlacingDelegate.class.getName());
    private static final LandscapeLocation landscape_hit = new LandscapeLocation();

    private final BuildingGhostRenderer ghost = new BuildingGhostRenderer();
    private final int building_index;
    // Tracks whether a building has already been placed by THIS delegate instance - the delegate stays
    // alive across repeat placements while shift is held (see placeObject() below), so this is true from
    // the second placement onward in the same shift-held streak. Used to decide whether to take over
    // the builder(s) immediately (first placement) or queue behind whatever they're already doing
    // (every placement after that), so buildings get worked on in click order instead of each new
    // placement abandoning the previous one.
    private boolean has_placed_once = false;

    // Extended rules: palisades go down as walls, Age of Empires style - press where the wall starts, drag to where
    // it ends and release; a line of posts edge to edge, queued for the selected peons in order.
    private static final int MAX_WALL_POSTS = 60;
    private static final int MAX_SHAPE_POSTS = 160; // a rectangle or a ring of wall
    private boolean wall_dragging;
    private int wall_x0;
    private int wall_y0;

    public PlacingDelegate(@NonNull WorldViewer viewer, @NonNull CameraState old_camera, int building_index) {
        super(viewer, new GameCamera(viewer, old_camera));
        this.building_index = building_index;
    }

    @Override
    public int getPlacingBuildingIndex() {
        return building_index;
    }

    private @NonNull BuildingTemplate getTemplate() {
        return getViewer().getLocalPlayer().getRace().getBuildingTemplate(building_index);
    }

    /** Palisades are placed as walls (a drag from one end to the other). */
    public boolean isWall() {
        return building_index == Race.BUILDING_PALISADE || isBridge(); // a bridge is dragged the same way
    }

    /** A bridge: spans dragged from one shore to the other. */
    public boolean isBridge() {
        return building_index == Race.BUILDING_BRIDGE;
    }

    /**
     * The wall posts {grid x, grid y, 1 if the post may go there} from where the drag started (or the cursor, before
     * the press) to the cursor.
     */
    public int @NonNull [] @NonNull [] getWallPosts() {
        if (!getViewer().getPicker().pickLocation(getCamera().getState(), landscape_hit))
            return new int[0][];
        int gx = UnitGrid.toGridCoordinate(landscape_hit.x);
        int gy = UnitGrid.toGridCoordinate(landscape_hit.y);
        if (isBridge())
            return bridgeSpans(wall_dragging ? wall_x0 : gx, wall_dragging ? wall_y0 : gy, gx, gy);
        if (!wall_dragging)
            return wallPosts(gx, gy, gx, gy);
        List<int[]> posts = new ArrayList<>();
        if (Renderer.getLocalInput().isControlDownCurrently()) { // Ctrl - a ring round where the drag started
            int step = wallStep();
            float r = (float) Math.sqrt((gx - wall_x0) * (gx - wall_x0) + (gy - wall_y0) * (gy - wall_y0));
            int n = Math.max(6, Math.min(MAX_SHAPE_POSTS, Math.round((float) (2 * Math.PI * r / step))));
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n;
                addPost(posts, Math.round(wall_x0 + r * (float) Math.cos(a)), Math.round(wall_y0 + r * (float) Math.sin(
                        a)));
            }
        } else if (Renderer.getLocalInput().isShiftDownCurrently()) { // Shift - a rectangle, the drag its diagonal
            line(posts, wall_x0, wall_y0, gx, wall_y0);
            line(posts, gx, wall_y0, gx, gy);
            line(posts, gx, gy, wall_x0, gy);
            line(posts, wall_x0, gy, wall_x0, wall_y0);
        } else
            line(posts, wall_x0, wall_y0, gx, gy);
        return posts.toArray(new int[0][]);
    }

    /**
     * A bridge's spans from (x0, y0) to (x1, y1): 3 x 3 squares edge to edge along the line, over the water only. Good
     * (1) only when the drag starts and ends on the shore and every span between may go where it is - a bridge goes
     * from land to land.
     */
    private int @NonNull [] @NonNull [] bridgeSpans(int x0, int y0, int x1, int y1) {
        return com.oddlabs.tt.model.BridgeSpan.layout(getViewer().getWorld().getUnitGrid(), x0, y0, x1, y1);
    }

    private int wallStep() {
        return Math.max(1, 2 * getTemplate().getPlacingSize() - 1); // the footprint's width: posts touch
    }

    /** A post where none touches it yet, marked whether it may go there. */
    private void addPost(@NonNull List<int[]> posts, int gx, int gy) {
        int step = wallStep();
        for (int[] p : posts)
            if (Math.abs(p[0] - gx) < step && Math.abs(p[1] - gy) < step)
                return;
        if (posts.size() >= MAX_SHAPE_POSTS)
            return;
        posts.add(new int[]{gx, gy, getTemplate().isPlacingLegal(getViewer().getLocalPlayer(), gx, gy) ? 1 : 0});
    }

    private void line(@NonNull List<int[]> posts, int x0, int y0, int x1, int y1) {
        int step = wallStep();
        int dx = x1 - x0;
        int dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        int n = Math.min(MAX_WALL_POSTS, (int) Math.floor(len / step) + 1);
        for (int i = 0; i < n; i++) {
            float t = n == 1 ? 0f : i * step / len;
            addPost(posts, Math.round(x0 + dx * t), Math.round(y0 + dy * t));
        }
        if (n > 1) // the far end too, so the corners of a rectangle close
            addPost(posts, x1, y1);
    }

    private int @NonNull [] @NonNull [] wallPosts(int x0, int y0, int x1, int y1) {
        List<int[]> posts = new ArrayList<>();
        line(posts, x0, y0, x1, y1);
        return posts.toArray(new int[0][]);
    }

    private void placeWall() {
        int[][] posts = getWallPosts();
        wall_dragging = false;
        var peons = getViewer().getSelection().getCurrentSelection().filter(Abilities.BUILD);
        if (peons.length == 0) {
            logger.info("placeWall: No peons selected");
            return;
        }
        boolean placed = false;
        for (int[] p : posts) {
            if (p[2] == 0)
                continue;
            getViewer().getPeerHub().getPlayerInterface().placeBuilding(peons, building_index, p[0], p[1],
                    has_placed_once);
            has_placed_once = true;
            placed = true;
        }
        if (placed && !Renderer.getLocalInput().isShiftDownCurrently())
            pop();
    }

    public void placeObject() {
        if (!getViewer().getPicker().pickLocation(getCamera().getState(), landscape_hit)) {
            logger.info("placeObject: Pick failed (off map?)");
            return;
        }
        int placing_grid_x = UnitGrid.toGridCoordinate(landscape_hit.x);
        int placing_grid_y = UnitGrid.toGridCoordinate(landscape_hit.y);
        int[] shore = Shipyard.snap(getViewer().getWorld().getUnitGrid(), getTemplate(), placing_grid_x,
                placing_grid_y);
        boolean snapped = shore != null && (shore[0] != placing_grid_x || shore[1] != placing_grid_y);
        if (snapped) { // a dock goes to the nearest piece of shore
            placing_grid_x = shore[0];
            placing_grid_y = shore[1];
        }
        if (getTemplate().isPlacingLegal(getViewer().getLocalPlayer(), placing_grid_x, placing_grid_y)) {
            var peons = getViewer().getSelection().getCurrentSelection().filter(Abilities.BUILD);
            if (peons.length > 0) {
                logger.info("placeObject: Placing building at " + placing_grid_x + "," + placing_grid_y);
                // queue=has_placed_once: the first placement in a shift-held streak takes over the
                // builder(s) immediately (matching normal, non-repeat placement); every placement after
                // that in the same streak queues instead, so the buildings actually get built in the
                // order they were clicked rather than each new click abandoning the previous site.
                if (getViewer().getWorld().isFreeForm() && !snapped) { // exactly where the cursor is, not the cell's centre
                    int offset_x = Math.round((landscape_hit.x - UnitGrid.coordinateFromGrid(placing_grid_x)) * 100f);
                    int offset_y = Math.round((landscape_hit.y - UnitGrid.coordinateFromGrid(placing_grid_y)) * 100f);
                    getViewer().getPeerHub().getPlayerInterface().placeBuildingFree(peons, building_index,
                            placing_grid_x, placing_grid_y, offset_x, offset_y, has_placed_once);
                } else
                    getViewer().getPeerHub().getPlayerInterface().placeBuilding(peons, building_index, placing_grid_x,
                            placing_grid_y, has_placed_once);
                has_placed_once = true;
                getViewer().getPicker().forgetLastOrder();
            } else {
                logger.info("placeObject: No peons selected");
            }
            // Age of Empires 2-style repeat placement: holding Shift at the moment of a successful
            // placement keeps this delegate active (skipping pop()) instead of exiting placement mode,
            // so the same building type can be placed again immediately without reopening the menu.
            // Checked here (rather than only in handleInput's UI_ACTIVATE branch) so it also covers the
            // direct mousePressed(LEFT) path below.
            if (Renderer.getLocalInput().isShiftDownCurrently()) {
                logger.info("placeObject: Shift held, staying in placement mode");
            } else {
                logger.info("placeObject: Popping delegate");
                pop();
            }
        } else {
            logger.info("placeObject: Placement illegal");
        }
    }

    @Override
    public void handleInput(@NonNull InputEvent event) {
        if (event.consumeAction(GameAction.UI_ACTIVATE)) {
            if (event.getPhase() == InputPhase.RELEASED) {
                if (isWall())
                    placeWall();
                else
                    placeObject();
            }
            event.consume();
            return;
        }

        if (event.getPhase() == InputPhase.PRESSED || event.getPhase() == InputPhase.REPEAT) {
            if (event.consumeAction(GameAction.UI_CANCEL)) {
                pop();
                event.consume();
                return;
            }
        }

        super.handleInput(event);
    }

    @Override
    public void mousePressed(@NonNull MouseButton button, int x, int y) {
        if (isWall() && button == MouseButton.LEFT) { // the wall starts here
            if (getViewer().getPicker().pickLocation(getCamera().getState(), landscape_hit)) {
                wall_x0 = UnitGrid.toGridCoordinate(landscape_hit.x);
                wall_y0 = UnitGrid.toGridCoordinate(landscape_hit.y);
                wall_dragging = true;
            }
            return;
        }
        if (isWall() && button == MouseButton.RIGHT && wall_dragging) { // drop the drag, keep placing
            wall_dragging = false;
            return;
        }
        switch (button) {
            case LEFT -> placeObject();
            case RIGHT -> pop();
            default -> super.mousePressed(button, x, y);
        }
    }

    @Override
    public void mouseReleased(@NonNull MouseButton button, int x, int y) { // the wall ends here
        if (isWall() && button == MouseButton.LEFT && wall_dragging) {
            placeWall();
            return;
        }
        super.mouseReleased(button, x, y);
    }

    @Override
    public void render3D(@NonNull LandscapeRenderer renderer, @NonNull RenderQueues queues, @NonNull CameraState state,
            @NonNull MatrixStack modelViewStack, @NonNull MatrixStack projectionStack) {
        if (!getViewer().getPicker().pickLocation(getCamera().getState(), landscape_hit)) return;
        int grid_x = UnitGrid.toGridCoordinate(landscape_hit.x);
        int grid_y = UnitGrid.toGridCoordinate(landscape_hit.y);
        int[] shore = Shipyard.snap(getViewer().getWorld().getUnitGrid(), getTemplate(), grid_x, grid_y);
        ghost.render(getViewer().getWorld(), getViewer().getLocalPlayer(), getTemplate(),
                shore != null ? shore[0] : grid_x, shore != null ? shore[1] : grid_y,
                isWall() ? getWallPosts() : null, renderer, queues, modelViewStack, projectionStack);
    }
}
