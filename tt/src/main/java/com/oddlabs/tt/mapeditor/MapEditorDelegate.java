package com.oddlabs.tt.mapeditor;

import com.oddlabs.net.NetworkSelector;
import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.animation.AnimationManager;
import com.oddlabs.tt.camera.Camera;
import com.oddlabs.tt.camera.CameraHost;
import com.oddlabs.tt.camera.CameraState;
import com.oddlabs.tt.camera.FirstPersonCamera;
import com.oddlabs.tt.camera.GameCamera;
import com.oddlabs.tt.camera.MapCamera;
import com.oddlabs.tt.camera.MapCameraOwner;
import com.oddlabs.tt.delegate.CameraDelegate;
import com.oddlabs.tt.event.LocalEventQueue;
import com.oddlabs.tt.form.MessageForm;
import com.oddlabs.tt.form.QuestionForm;
import com.oddlabs.tt.gui.CheckBox;
import com.oddlabs.tt.gui.CursorType;
import com.oddlabs.tt.gui.Form;
import com.oddlabs.tt.gui.GUIObject;
import com.oddlabs.tt.gui.GUIRoot;
import com.oddlabs.tt.gui.Group;
import com.oddlabs.tt.gui.HorizButton;
import com.oddlabs.tt.gui.Label;
import com.oddlabs.tt.gui.MouseButton;
import com.oddlabs.tt.gui.PulldownButton;
import com.oddlabs.tt.gui.PulldownItem;
import com.oddlabs.tt.gui.PulldownMenu;
import com.oddlabs.tt.gui.RadioButton;
import com.oddlabs.tt.gui.RadioButtonGroup;
import com.oddlabs.tt.gui.ScrollablePulldownMenu;
import com.oddlabs.tt.gui.Skin;
import com.oddlabs.tt.input.GameAction;
import com.oddlabs.tt.input.InputEvent;
import com.oddlabs.tt.input.InputPhase;
import com.oddlabs.tt.input.Key;
import com.oddlabs.tt.landscape.HeightMap;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.procedural.Landscape;
import com.oddlabs.tt.render.LandscapeLocation;
import com.oddlabs.tt.render.GUIRenderer;
import com.oddlabs.tt.render.LandscapeRenderer;
import com.oddlabs.tt.render.MatrixStack;
import com.oddlabs.tt.render.Picker;
import com.oddlabs.tt.render.RenderQueues;
import com.oddlabs.tt.render.Renderer;
import com.oddlabs.tt.render.Texture;
import com.oddlabs.tt.render.state.RenderContext;
import com.oddlabs.tt.viewer.Cheat;
import com.oddlabs.util.Color;
import org.joml.Vector4f;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Random;

import static com.oddlabs.tt.gui.Placement.BOTTOM_LEFT;
import static com.oddlabs.tt.gui.Placement.RIGHT_MID;

/**
 * The editor screen: the island seen through the game camera, a toolbar along the top with a dropdown each for
 * terrain and resource brushes, and the mouse painting the terrain.
 *
 * <p>Left button paints with the positive side of a brush and right button with the negative side. Ctrl plus the
 * wheel sizes the brush, Shift plus the wheel sets its intensity, and the plain wheel zooms like in a game. The
 * middle button turns the view, as it does in a game.
 *
 * <p>The map mode key (Space by default) flies up to the game's island overview. Another press of it flies back, and
 * a left click flies down to the clicked spot. Nothing else works while there.
 */
final class MapEditorDelegate extends CameraDelegate<Camera> implements CameraHost, MapCameraOwner {
    private static final float MIN_RADIUS = 4f;
    private static final float MAX_RADIUS = 96f;
    private static final float RADIUS_STEP = 1.15f;
    private static final int MIN_INTENSITY = 0;
    /** Seconds between resource brush dabs while the button is held. */
    private static final float RESOURCE_DAB_INTERVAL = .05f;
    private static final int MAX_INTENSITY = 100;
    private static final int INTENSITY_STEP = 5;
    private static final int LABEL_WIDTH = 150;
    private static final int PULLDOWN_WIDTH = 150;
    private static final int HINT_WIDTH = 760;

    private final @NonNull NetworkSelector network;
    private final @NonNull World world;
    private final @NonNull AnimationManager manager;
    private final @NonNull Picker picker;
    private static final float GROUND_UPDATE_INTERVAL = .1f;

    private final @NonNull TerrainEditor editor;
    private final @Nullable GroundTextures ground;
    private static final float ACCESS_UPDATE_INTERVAL = .25f;
    private final @NonNull AccessMap access_map;
    private final @NonNull AccessOverlay access;
    private final @NonNull Label label_access_legend;
    // Seconds since the playable area last followed a stroke in progress.
    private float access_timer;
    // Seconds since the ground texture last followed a stroke in progress.
    private float ground_timer;
    // An edit finished and the ground texture should settle, possibly rebuilding the whole island.
    private boolean ground_settle;
    private final @NonNull MapSettings settings;
    private final @NonNull ResourceLayer layer;
    // Terrain steps and resource strokes, newest first, so undo takes them back in the order they were made.
    private final Deque<Object> history = new ArrayDeque<>();
    // Steps undone and not yet redone (same kinds as history); any new edit clears it.
    private final Deque<Object> future = new ArrayDeque<>();
    private ResourceLayer.@Nullable Stroke resource_stroke;
    // Resources the latest terrain edit left off the playable area; kept with it in the history until the next edit
    // or an undo, as the playable area catches up with an edit after the stroke ends.
    private ResourceLayer.@Nullable Stroke pruned;
    private float resource_timer;
    // Whether the resources differ from the generated ones, and whether they changed since the last save.
    private boolean resources_edited;
    private boolean resources_modified;
    // Player start positions (2D editor port), the player/team the Start brush places, and whether they changed.
    private final @NonNull StartLayer starts;
    private boolean starts_modified;
    // 2D view: a flat top-down map you paint on, like the old 2D editor (TopDownView below).
    private boolean two_d;
    private boolean top_down_dirty;
    private float top_down_timer;
    private final @NonNull TopDownView top_down = new TopDownView();
    private static final int TOP_DOWN_MAX_PIXELS = 1024; // map image resolution in 2D
    private static final float TOP_DOWN_REFRESH = .2f; // seconds between image updates while editing
    private int start_player;
    private int start_team = -1;
    private static final int MAX_PLAYERS = com.oddlabs.matchmaking.MatchmakingServerInterface.MAX_PLAYERS;
    private static final float START_MARKER_RADIUS = 6f; // meters
    private static final int SMALL_PULLDOWN_WIDTH = 120;
    private final @NonNull BrushRenderer brush_renderer = new BrushRenderer();
    private final @NonNull Animated ticker = this::tick;
    private final @NonNull LandscapeLocation location = new LandscapeLocation();
    private final @NonNull Random random = new Random(LocalEventQueue.getQueue().getHighPrecisionManager().getTick());

    private final @NonNull EditorCamera game_camera;
    private final @NonNull Toolbar toolbar;
    private final @NonNull Label label_radius;
    private final @NonNull Label label_intensity;
    private final @NonNull Label label_hint;

    private @Nullable String map_name;
    // Whether the heights differ from what the settings generate, so saving must keep them.
    private boolean edited;

    private @NonNull Brush brush = Brush.HEIGHT;
    private float radius = 16f;
    private int intensity = 50;

    // The ground under the cursor, in meters.
    private boolean has_cursor;
    private float cursor_x;
    private float cursor_y;

    // The stroke in progress: 0 when none, else 1 for the left button and -1 for the right.
    private int stroke_sign;
    // Ground height where the stroke began: the flatten target, and the level the cursor is held to while painting.
    private float stroke_z;
    private int random_seed;
    private float ramp_x;
    private float ramp_y;

    private boolean map_mode;

    // The middle button view turn in progress. Drags and the release keep arriving here, like in a game.
    private @Nullable LookDelegate look;

    MapEditorDelegate(@NonNull NetworkSelector network, @NonNull GUIRoot gui_root, @NonNull World world,
            @NonNull AnimationManager manager, @NonNull Picker picker, @NonNull Cheat view,
            @NonNull CameraState camera_state, @NonNull TerrainEditor editor, @Nullable GroundTextures ground,
            @NonNull AccessMap access_map, @NonNull AccessOverlay access, @NonNull ResourceLayer layer,
            @NonNull MapSettings settings,
            @Nullable String map_name, boolean edited, boolean resources_edited,
            @Nullable List<int @NonNull []> saved_starts) {
        super(gui_root, null);
        this.network = network;
        this.world = world;
        this.manager = manager;
        this.picker = picker;
        this.editor = editor;
        this.ground = ground;
        this.access_map = access_map;
        this.access = access;
        this.settings = settings;
        this.map_name = map_name;
        this.edited = edited;
        this.layer = layer;
        this.resources_edited = resources_edited;
        this.starts = new StartLayer(editor.getSize(), saved_starts);

        game_camera = new EditorCamera(this, camera_state);
        setCamera(game_camera);
        // Start south of the middle, looking north over the island.
        float center = world.getHeightMap().getMetersPerWorld() / 2f;
        game_camera.reset(center, center * .75f);

        toolbar = new Toolbar();
        // One dropdown of terrain brushes and one of resource brushes, each with a button beside it that picks
        // whichever brush its dropdown shows.
        Landscape.TerrainType terrain = Landscape.TerrainType.values()[settings.terrain()];
        PulldownMenu<Brush> menu_terrain = new PulldownMenu<>();
        PulldownMenu<Brush> menu_resource = new PulldownMenu<>();
        for (Brush b : Brush.values())
            (b.isResourceBrush() || b.isPlacementBrush() ? menu_resource : menu_terrain).addItem(new PulldownItem<>(
                    b.getName(terrain), b));
        RadioButtonGroup tools = new RadioButtonGroup();
        RadioButton radio_terrain = new RadioButton(true, tools, MapEditor.i18n("tool_terrain"));
        RadioButton radio_resource = new RadioButton(false, tools, MapEditor.i18n("tool_resources"));
        PulldownButton<Brush> pulldown_terrain = new PulldownButton<>(gui_root, menu_terrain, 0, PULLDOWN_WIDTH);
        PulldownButton<Brush> pulldown_resource = new PulldownButton<>(gui_root, menu_resource, 0, PULLDOWN_WIDTH);
        radio_terrain.addMouseClickListener((_, _, _, _) -> {
            selectBrush(chosenBrush(menu_terrain));
            setFocus();
        });
        radio_resource.addMouseClickListener((_, _, _, _) -> {
            selectBrush(chosenBrush(menu_resource));
            setFocus();
        });
        // Choosing from a dropdown also switches to it.
        menu_terrain.addItemChosenListener((menu, _) -> {
            tools.mark(radio_terrain);
            selectBrush(chosenBrush(menu));
            setFocus();
        });
        menu_resource.addItemChosenListener((menu, _) -> {
            tools.mark(radio_resource);
            selectBrush(chosenBrush(menu));
            setFocus();
        });
        Group group_terrain = tool(radio_terrain, pulldown_terrain);
        Group group_resource = tool(radio_resource, pulldown_resource);
        toolbar.addChild(group_terrain);
        toolbar.addChild(group_resource);
        group_terrain.place();
        group_resource.place(group_terrain, RIGHT_MID, 20);

        // Second row, ported from the 2D editor: brush shape, the player and team the Start brush places, and
        // Auto-Place Spawns (count players spread like the game's own placement).
        Group row_extra = new Group();
        PulldownMenu<TerrainEditor.Shape> menu_shape = new PulldownMenu<>();
        for (TerrainEditor.Shape shape : TerrainEditor.Shape.values())
            menu_shape.addItem(new PulldownItem<>(MapEditor.i18n("shape_" + shape.name().toLowerCase(
                    java.util.Locale.ROOT)),
                    shape));
        menu_shape.addItemChosenListener((menu, index) -> {
            editor.setShape(Objects.requireNonNull(menu.getItem(index).getAttachment()));
            setFocus();
        });
        ScrollablePulldownMenu<Void> menu_player = new ScrollablePulldownMenu<>(10);
        for (int i = 1; i <= MAX_PLAYERS; i++)
            menu_player.addItem(new PulldownItem<>(MapEditor.i18n("start_player", i)));
        menu_player.addItemChosenListener((_, index) -> {
            start_player = index;
            setFocus();
        });
        ScrollablePulldownMenu<Void> menu_team = new ScrollablePulldownMenu<>(10);
        menu_team.addItem(new PulldownItem<>(MapEditor.i18n("no_team")));
        for (int t = 1; t <= MAX_PLAYERS; t++)
            menu_team.addItem(new PulldownItem<>(MapEditor.i18n("team_n", t)));
        menu_team.addItemChosenListener((_, index) -> {
            start_team = index - 1;
            setFocus();
        });
        ScrollablePulldownMenu<Void> menu_count = new ScrollablePulldownMenu<>(10);
        for (int n = 2; n <= MAX_PLAYERS; n++)
            menu_count.addItem(new PulldownItem<>(MapEditor.i18n("players_n", n)));
        HorizButton button_auto = new HorizButton(MapEditor.i18n("auto_place"), 150);
        button_auto.addMouseClickListener((_, _, _, _) -> {
            starts.autoPlace(menu_count.getChosenItemIndex() + 2);
            starts_modified = true;
            setFocus();
        });
        Label label_shape = new Label(MapEditor.i18n("shape"), Skin.getSkin().getEditFont());
        Label label_start = new Label(MapEditor.i18n("start_label"), Skin.getSkin().getEditFont());
        PulldownButton<TerrainEditor.Shape> pulldown_shape = new PulldownButton<>(gui_root, menu_shape, 0,
                SMALL_PULLDOWN_WIDTH);
        PulldownButton<Void> pulldown_player = new PulldownButton<>(gui_root, menu_player, 0, SMALL_PULLDOWN_WIDTH);
        PulldownButton<Void> pulldown_team = new PulldownButton<>(gui_root, menu_team, 0, SMALL_PULLDOWN_WIDTH);
        PulldownButton<Void> pulldown_count = new PulldownButton<>(gui_root, menu_count, 2, SMALL_PULLDOWN_WIDTH); // 4 players
        row_extra.addChild(label_shape);
        row_extra.addChild(pulldown_shape);
        row_extra.addChild(label_start);
        row_extra.addChild(pulldown_player);
        row_extra.addChild(pulldown_team);
        row_extra.addChild(pulldown_count);
        row_extra.addChild(button_auto);
        label_shape.place();
        pulldown_shape.place(label_shape, RIGHT_MID);
        label_start.place(pulldown_shape, RIGHT_MID, 20);
        pulldown_player.place(label_start, RIGHT_MID);
        pulldown_team.place(pulldown_player, RIGHT_MID);
        pulldown_count.place(pulldown_team, RIGHT_MID, 20);
        button_auto.place(pulldown_count, RIGHT_MID);
        row_extra.compileCanvas();
        toolbar.addChild(row_extra);
        row_extra.place(group_terrain, BOTTOM_LEFT);
        label_radius = new Label("", Skin.getSkin().getEditFont(), LABEL_WIDTH);
        label_intensity = new Label("", Skin.getSkin().getEditFont(), LABEL_WIDTH);
        CheckBox check_trees = new CheckBox(view.draw_trees, MapEditor.i18n("show_trees"));
        check_trees.addCheckBoxListener(marked -> {
            view.draw_trees = marked;
            setFocus();
        });
        label_access_legend = new Label(MapEditor.i18n("access_legend"), Skin.getSkin().getEditFont());
        CheckBox check_access = new CheckBox(false, MapEditor.i18n("show_access"));
        check_access.addCheckBoxListener(marked -> {
            access.setVisible(marked);
            if (marked)
                addChild(label_access_legend);
            else
                label_access_legend.remove();
            placeAccessLegend();
            setFocus();
        });
        CheckBox check_2d = new CheckBox(false, MapEditor.i18n("view_2d"));
        check_2d.addCheckBoxListener(this::setTwoD);
        CheckBox check_wireframe = new CheckBox(view.line_mode, MapEditor.i18n("wireframe"));
        check_wireframe.addCheckBoxListener(marked -> {
            view.line_mode = marked;
            setFocus();
        });
        HorizButton button_undo = new HorizButton(MapEditor.i18n("undo"), 80);
        button_undo.addMouseClickListener((_, _, _, _) -> {
            undo();
            setFocus();
        });
        HorizButton button_redo = new HorizButton(MapEditor.i18n("redo"), 80);
        button_redo.addMouseClickListener((_, _, _, _) -> {
            redo();
            setFocus();
        });
        HorizButton button_menu = new HorizButton(MapEditor.i18n("menu"), 80);
        button_menu.addMouseClickListener((_, _, _, _) -> openMenu());
        label_hint = new Label("", Skin.getSkin().getEditFont(), HINT_WIDTH);
        Label label_controls = new Label(MapEditor.i18n("hint_controls"), Skin.getSkin().getEditFont(),
                HINT_WIDTH);
        toolbar.addChild(label_radius);
        toolbar.addChild(label_intensity);
        toolbar.addChild(check_trees);
        toolbar.addChild(check_wireframe);
        toolbar.addChild(check_access);
        toolbar.addChild(check_2d);
        toolbar.addChild(button_undo);
        toolbar.addChild(button_redo);
        toolbar.addChild(button_menu);
        toolbar.addChild(label_hint);
        toolbar.addChild(label_controls);
        label_radius.place(group_resource, RIGHT_MID, 20);
        label_intensity.place(label_radius, RIGHT_MID);
        check_trees.place(label_intensity, RIGHT_MID);
        check_wireframe.place(check_trees, RIGHT_MID);
        check_access.place(check_wireframe, RIGHT_MID);
        check_2d.place(check_access, RIGHT_MID);
        button_undo.place(check_2d, RIGHT_MID, 20);
        button_redo.place(button_undo, RIGHT_MID);
        button_menu.place(button_redo, RIGHT_MID);
        label_hint.place(row_extra, BOTTOM_LEFT);
        label_controls.place(label_hint, BOTTOM_LEFT);
        toolbar.compileCanvas();
        addChild(toolbar);

        refreshLabels();
    }

    /** A tool's button with its dropdown beside it, kept together so the row stays as tall as the dropdown. */
    private static @NonNull Group tool(@NonNull RadioButton radio, @NonNull PulldownButton<Brush> pulldown) {
        Group group = new Group();
        group.addChild(radio);
        group.addChild(pulldown);
        radio.place();
        pulldown.place(radio, RIGHT_MID);
        group.compileCanvas();
        return group;
    }

    /**
     * The game camera, able to zoom out twice as far as in a game (200 m instead of 100 m) so more of the island
     * fits in view while editing. The unlocked cinematic camera still goes higher.
     */
    private static final class EditorCamera extends GameCamera {
        private static final float EDITOR_MAX_Z = 2 * GameCamera.MAX_Z;

        EditorCamera(@NonNull CameraHost host, @NonNull CameraState state) {
            super(host, state);
        }

        @Override
        protected float getMaxZ() {
            return Math.max(EDITOR_MAX_Z, super.getMaxZ());
        }

        float maxZ() {
            return getMaxZ();
        }
    }

    /**
     * A terrain stroke in the undo history, with the resources it left off the playable area. The terrain editor
     * keeps what it changed in the heights.
     */
    private record TerrainStep(ResourceLayer.@NonNull Stroke pruned) {
    }

    /** The toolbar looks like a window but Escape on it opens the editor menu instead of closing it. */
    private final class Toolbar extends Form {
        @Override
        public void cancel() {
            openMenu();
        }
    }

    // ---- CameraHost ----

    @Override
    public @NonNull World getWorld() {
        return world;
    }

    @Override
    public @NonNull Picker getPicker() {
        return picker;
    }

    /** The editor camera's ceiling, so turning the view or jumping from map mode keeps the zoom. */
    @Override
    public float getMaxCameraZ() {
        return game_camera.maxZ();
    }

    // ---- Lifecycle ----

    @Override
    protected void doAdd() {
        super.doAdd();
        LocalEventQueue.getQueue().getHighPrecisionManager().registerAnimation(ticker);
    }

    @Override
    protected void doRemove() {
        super.doRemove();
        LocalEventQueue.getQueue().getHighPrecisionManager().removeAnimation(ticker);
        cancelStroke();
    }

    @Override
    public void displayChangedNotify(int width, int height) {
        super.displayChangedNotify(width, height);
        toolbar.setPos((width - toolbar.getWidth()) / 2, height - toolbar.getHeight());
        placeAccessLegend();
    }

    /** Just below the toolbar, centred. */
    private void placeAccessLegend() {
        label_access_legend.setPos((getWidth() - label_access_legend.getWidth()) / 2,
                toolbar.getY() - label_access_legend.getHeight() - 4);
    }

    @Override
    public boolean canScroll() {
        // Keep edge scrolling in step with the cursor, as the game's camera delegates do.
        var input = Renderer.getLocalInput();
        float scale = getGUIRoot().getGlobalScale();
        game_camera.mouseMoved(Math.round(input.getMouseX() / scale), Math.round(input.getMouseY() / scale));
        return !map_mode && getGUIRoot().getModalDelegate() == null;
    }

    /** Runs every frame: the world's animations, painting while a button is held, and pushing edits to the GPU. */
    private void tick(float t) {
        world.tick(t);
        manager.runAnimations(t);
        if (two_d) {
            if (top_down.getWidth() != getWidth() || top_down.getHeight() != getHeight())
                top_down.setDim(getWidth(), getHeight()); // follows window resizes
            has_cursor = MapEditorDelegate.this.getGUIRoot().getModalDelegate() == null && top_down.updateCursor();
            top_down_timer += t;
            if ((top_down_dirty || stroke_sign != 0) && top_down_timer >= TOP_DOWN_REFRESH)
                top_down.refresh();
        } else {
            has_cursor = !map_mode && pickCursor();
        }
        if (stroke_sign != 0 && has_cursor && !brush.isDragShape())
            paint(t);
        editor.flush();
        updateGround(t);
        updateAccess(t);
    }

    /**
     * Finds the ground under the mouse. While painting, the ground under the brush keeps moving, and picking it
     * would pull the brush along the view ray towards or away from the camera, which then changes the ground again.
     * So during a stroke the mouse ray is followed to the level the stroke began at instead, which only moves when
     * the mouse or the camera does.
     */
    private boolean pickCursor() {
        if (!picker.pickLocation(game_camera.getState(), location))
            return false;
        cursor_x = location.x;
        cursor_y = location.y;
        if (stroke_sign == 0 || brush.isDragShape())
            return true;
        CameraState state = game_camera.getState();
        float eye_x = state.getCurrentX();
        float eye_y = state.getCurrentY();
        float eye_z = state.getCurrentZ();
        // The picked point is on the mouse ray, so the ray runs from the eye through it.
        float dz = editor.getHeight(toGrid(location.x), toGrid(location.y)) - eye_z;
        float t = (stroke_z - eye_z) / dz;
        if (dz < 0f && t > 0f) {
            cursor_x = eye_x + (location.x - eye_x) * t;
            cursor_y = eye_y + (location.y - eye_y) * t;
        }
        return true;
    }

    // ---- Brushes ----

    private static float toGrid(float meters) {
        return meters / HeightMap.METERS_PER_UNIT_GRID;
    }

    private static @NonNull Brush chosenBrush(@NonNull PulldownMenu<Brush> menu) {
        return Objects.requireNonNull(menu.getItem(menu.getChosenItemIndex()).getAttachment());
    }

    private void selectBrush(@NonNull Brush new_brush) {
        cancelStroke();
        brush = new_brush;
        refreshLabels();
    }

    private void refreshLabels() {
        label_radius.clear();
        label_radius.append(MapEditor.i18n("radius", Math.round(radius)));
        label_intensity.clear();
        label_intensity.append(MapEditor.i18n("intensity", intensity));
        label_hint.clear();
        label_hint.append(brush.getHint());
    }

    private void beginStroke(int sign) {
        if (stroke_sign != 0 || !has_cursor)
            return;
        if (brush.isPlacementBrush()) { // a click, not a stroke
            float gx = toGrid(cursor_x);
            float gy = toGrid(cursor_y);
            if (sign > 0) {
                starts.place(start_player, Math.round(gx), Math.round(gy), start_team);
            } else if (!starts.removeNearest(gx, gy, Math.max(4f, toGrid(radius)))) {
                getGUIRoot().getInfoPrinter().print(MapEditor.i18n("no_start_here"));
                return;
            }
            starts_modified = true;
            return;
        }
        stroke_sign = sign;
        if (brush.isDragShape()) {
            ramp_x = cursor_x;
            ramp_y = cursor_y;
            return;
        }
        stroke_z = editor.getHeight(toGrid(cursor_x), toGrid(cursor_y));
        if (brush.isResourceBrush()) {
            resource_stroke = new ResourceLayer.Stroke();
            // The first dab lands at once.
            resource_timer = RESOURCE_DAB_INTERVAL;
            return;
        }
        random_seed = random.nextInt();
        beginTerrainStroke();
    }

    private void remember(@NonNull Object step) {
        future.clear(); // a new edit: nothing left to redo
        editor.clearRedo();
        history.push(step);
        while (history.size() > TerrainEditor.MAX_UNDO_STEPS)
            history.removeLast();
    }

    private void beginTerrainStroke() {
        pruned = new ResourceLayer.Stroke();
        editor.beginStroke();
    }

    /** Ends the terrain editor's stroke and, if it changed anything, records it to undo. */
    private void finishTerrainStroke() {
        ResourceLayer.Stroke stroke = pruned;
        if (editor.endStroke() && stroke != null)
            remember(new TerrainStep(stroke));
        else
            pruned = null;
    }

    private void finishResourceStroke() {
        ResourceLayer.Stroke stroke = resource_stroke;
        resource_stroke = null;
        if (stroke != null && !stroke.isEmpty()) {
            remember(stroke);
            resources_edited = true;
            resources_modified = true;
        }
    }

    /**
     * Brings the ground texture after the heights: every so often while painting, and in full once an edit is done.
     */
    private void updateGround(float t) {
        if (ground == null)
            return;
        ground_timer += t;
        if (stroke_sign == 0 && ground_settle) {
            ground_settle = false;
            ground.settle();
        } else if (ground.hasChanges() && ground_timer >= GROUND_UPDATE_INTERVAL) {
            ground_timer = 0f;
            ground.update();
        }
    }

    /**
     * Brings the playable area after the heights, now and then while painting and at once otherwise, takes away the
     * resources an edit left off it, and brings the overlay after it.
     */
    private void updateAccess(float t) {
        access_timer += t;
        if (access_map.isStale() && (stroke_sign == 0 || access_timer >= ACCESS_UPDATE_INTERVAL)) {
            access_timer = 0f;
            access_map.compute();
            access.mapChanged();
            // Units could no longer reach them. Undoing the edit brings them back.
            if (layer.prune(pruned != null ? pruned : new ResourceLayer.Stroke())) {
                resources_edited = true;
                resources_modified = true;
                ground_settle = true;
                top_down_dirty = true;
            }
        }
        access.update(Renderer.getRenderer().getRenderContext());
    }

    private void endStroke() {
        if (stroke_sign == 0)
            return;
        top_down_dirty = true;
        ground_settle = true;
        if (brush.isResourceBrush()) {
            finishResourceStroke();
        } else if (brush.isDragShape()) {
            if (has_cursor) {
                float ax = toGrid(ramp_x);
                float ay = toGrid(ramp_y);
                float bx = toGrid(cursor_x);
                float by = toGrid(cursor_y);
                beginTerrainStroke();
                editor.applyRamp(ax, ay, editor.getHeight(ax, ay), bx, by, editor.getHeight(bx, by), toGrid(radius),
                        intensity / 100f, stroke_sign);
                finishTerrainStroke();
            }
        } else {
            finishTerrainStroke();
        }
        stroke_sign = 0;
    }

    /** Drops a stroke without laying a pending ramp, keeping whatever was already painted as one undo step. */
    private void cancelStroke() {
        if (stroke_sign != 0 && brush.isResourceBrush()) {
            finishResourceStroke();
            ground_settle = true;
        } else if (stroke_sign != 0 && !brush.isDragShape()) {
            finishTerrainStroke();
            ground_settle = true;
        }
        stroke_sign = 0;
    }

    private void paint(float t) {
        if (brush.isResourceBrush()) {
            Resource resource = brush.getResource();
            // Dabs rather than every frame: each fills the brush to its density, so more would only cost time.
            resource_timer += t;
            if (resource_timer < RESOURCE_DAB_INTERVAL || resource_stroke == null)
                return;
            resource_timer = 0f;
            // Right click takes away what the brush paints; the eraser takes away everything with either button.
            if (resource != null && stroke_sign > 0)
                layer.paint(resource, cursor_x, cursor_y, radius, intensity / 100f, resource_stroke);
            else
                layer.erase(resource, cursor_x, cursor_y, radius, resource_stroke);
            return;
        }
        float gx = toGrid(cursor_x);
        float gy = toGrid(cursor_y);
        float r = toGrid(radius);
        float strength = intensity / 100f;
        switch (brush) {
            case HEIGHT -> editor.applyHeight(gx, gy, r, strength, stroke_sign, t);
            case FLATTEN -> editor.applyFlatten(gx, gy, r, strength, stroke_sign, t, stroke_z);
            case SMOOTH -> editor.applySmooth(gx, gy, r, strength, stroke_sign, t);
            case RANDOM -> editor.applyRandom(gx, gy, r, strength, stroke_sign, t, random_seed);
            case CLIFF -> editor.applyCliff(gx, gy, r, strength, stroke_sign, t);
            case PLATEAU -> editor.applyPlateau(gx, gy, r, stroke_z);
            default -> {
            }
        }
    }

    private void undo() {
        cancelStroke();
        top_down_dirty = true;
        ground_settle = true;
        Object step = history.poll();
        pruned = null;
        if (step instanceof ResourceLayer.Stroke stroke) {
            layer.undo(stroke);
            resources_modified = true;
            future.push(step);
        } else if (step instanceof TerrainStep terrain && editor.undo()) {
            future.push(step);
            // Their cells rejoin the playable area with the heights, so they are not pruned again.
            if (!terrain.pruned().isEmpty()) {
                layer.undo(terrain.pruned());
                resources_modified = true;
            }
        } else {
            getGUIRoot().getInfoPrinter().print(MapEditor.i18n("nothing_to_undo"));
        }
    }

    /** Does the last undone step again: terrain (with the resources it pruned) or a resource stroke. */
    private void redo() {
        cancelStroke();
        top_down_dirty = true;
        ground_settle = true;
        Object step = future.poll();
        pruned = null;
        if (step instanceof ResourceLayer.Stroke stroke) {
            layer.redo(stroke);
            resources_modified = true;
            history.push(step);
        } else if (step instanceof TerrainStep terrain && editor.redo()) {
            if (!terrain.pruned().isEmpty()) {
                layer.redo(terrain.pruned());
                resources_modified = true;
            }
            history.push(step);
        } else {
            getGUIRoot().getInfoPrinter().print(MapEditor.i18n("nothing_to_redo"));
        }
    }

    // ---- Mouse and keys ----

    private boolean isOverToolbar(int x, int y) {
        return x >= toolbar.getX() && x < toolbar.getX() + toolbar.getWidth() && y >= toolbar.getY()
                && y < toolbar.getY() + toolbar.getHeight();
    }

    @Override
    public void mousePressed(@NonNull MouseButton button, int x, int y) {
        if (map_mode || isOverToolbar(x, y))
            return;
        switch (button) {
            case LEFT -> beginStroke(1);
            case RIGHT -> beginStroke(-1);
            case MIDDLE -> {
                cancelStroke();
                look = new LookDelegate();
                getGUIRoot().pushDelegate(look);
            }
        }
    }

    @Override
    public void mouseReleased(@NonNull MouseButton button, int x, int y) {
        if (map_mode) {
            // Clicking the overview flies down to that spot, as in a game.
            if (button == MouseButton.LEFT && getCamera() instanceof MapCamera map_camera)
                picker.pickMapGoto(x, y, map_camera);
            return;
        }
        if (button == MouseButton.MIDDLE && look != null) {
            look.pop();
            look = null;
        }
        if ((button == MouseButton.LEFT && stroke_sign > 0) || (button == MouseButton.RIGHT && stroke_sign < 0))
            endStroke();
    }

    @Override
    public void mouseMoved(int x, int y) {
        game_camera.mouseMoved(x, y);
    }

    @Override
    public void mouseDragged(@NonNull MouseButton button, int x, int y, int relative_x, int relative_y,
            int absolute_x, int absolute_y) {
        if (button == MouseButton.MIDDLE && look != null) {
            look.getCamera().mouseMoved(x, y);
            return;
        }
        game_camera.mouseMoved(x, y);
    }

    @Override
    public void mouseScrolled(int amount) {
        if (map_mode)
            return;
        // The per key state, since on some platforms the modifier flags stay set after the key is let go.
        var input = Renderer.getLocalInput();
        int steps = Integer.signum(amount);
        if (input.isKeyDown(Key.LCONTROL) || input.isKeyDown(Key.RCONTROL)) {
            radius = Math.clamp(steps > 0 ? radius * RADIUS_STEP : radius / RADIUS_STEP, MIN_RADIUS, MAX_RADIUS);
            refreshLabels();
        } else if (input.isKeyDown(Key.LSHIFT) || input.isKeyDown(Key.RSHIFT)) {
            intensity = Math.clamp(intensity + steps * INTENSITY_STEP, MIN_INTENSITY, MAX_INTENSITY);
            refreshLabels();
        } else {
            game_camera.mouseScrolled(amount);
        }
    }

    @Override
    public void handleInput(@NonNull InputEvent event) {
        // Space is also the activate key, which would otherwise click the editor like a left button.
        event.consumeAction(GameAction.UI_ACTIVATE);
        if (event.hasAction(GameAction.CAMERA_MAP_MODE)) {
            // Only a fresh press toggles map mode; holding the key must not flip it back and forth.
            if (event.getPhase() == InputPhase.PRESSED && !map_mode) {
                event.consumeAction(GameAction.CAMERA_MAP_MODE);
                if (!two_d)
                    enterMapMode();
                event.consume();
                return;
            }
            if (event.getPhase() != InputPhase.PRESSED) {
                event.consumeAction(GameAction.CAMERA_MAP_MODE);
                event.consume();
                return;
            }
            // A press while in map mode is the map camera's to handle: it flies back.
        }
        if (event.getPhase() == InputPhase.PRESSED && !map_mode) {
            if (event.isControlDown() && (event.getKeyCode() == Key.Y
                    || (event.isShiftDown() && event.getKeyCode() == Key.Z))) {
                redo();
                event.consume();
                return;
            }
            if (event.isControlDown() && event.getKeyCode() == Key.Z) {
                undo();
                event.consume();
                return;
            }
            if (event.consumeAction(GameAction.GLOBAL_MENU) || event.consumeAction(GameAction.UI_CANCEL)) {
                openMenu();
                event.consume();
                return;
            }
        }
        super.handleInput(event);
    }

    // ---- Brush outline ----

    @Override
    public void render3D(@NonNull LandscapeRenderer renderer, @NonNull RenderQueues render_queues,
            @NonNull CameraState state, @NonNull MatrixStack model_view, @NonNull MatrixStack projection) {
        access.render(Renderer.getRenderer().getRenderContext(), renderer, state);
        if (map_mode || getGUIRoot().getModalDelegate() != null)
            return;
        // The water reflection is drawn from a camera mirrored below the sea; the brush has no place in it.
        if (state.getCurrentZ() < world.getHeightMap().getSeaLevelMeters())
            return;
        try (BrushRenderer.Batch batch = brush_renderer.begin(renderer, model_view, projection)) {
            drawStarts(batch); // shown whether or not the cursor is on the ground
            if (!has_cursor)
                return;
            float r = stroke_sign < 0 ? 1f : .4f;
            float g = stroke_sign < 0 ? .4f : 1f;
            float b = stroke_sign == 0 ? 1f : .4f;
            if (brush.isPlacementBrush())
                batch.circle(cursor_x, cursor_y, START_MARKER_RADIUS, r, g, b, .9f);
            else if (brush.isResourceBrush() || brush.isDragShape())
                batch.circle(cursor_x, cursor_y, radius, r, g, b, .9f);
            else
                outline(batch, cursor_x, cursor_y, radius, r, g, b);
            batch.dot(cursor_x, cursor_y, r, g, b, .9f);
            if (brush.isDragShape() && stroke_sign != 0) {
                batch.circle(ramp_x, ramp_y, radius, r, g, b, .9f);
                batch.line(ramp_x, ramp_y, cursor_x, cursor_y, r, g, b, .9f);
            }
        }
    }

    // The terrain brush's outline in its shape.
    private void outline(BrushRenderer.@NonNull Batch batch, float cx, float cy, float radius, float r, float g,
            float b) {
        switch (editor.getShape()) {
            case CIRCLE -> batch.circle(cx, cy, radius, r, g, b, .9f);
            case SQUARE -> {
                batch.line(cx - radius, cy - radius, cx + radius, cy - radius, r, g, b, .9f);
                batch.line(cx + radius, cy - radius, cx + radius, cy + radius, r, g, b, .9f);
                batch.line(cx + radius, cy + radius, cx - radius, cy + radius, r, g, b, .9f);
                batch.line(cx - radius, cy + radius, cx - radius, cy - radius, r, g, b, .9f);
            }
            case DIAMOND -> {
                batch.line(cx, cy - radius, cx + radius, cy, r, g, b, .9f);
                batch.line(cx + radius, cy, cx, cy + radius, r, g, b, .9f);
                batch.line(cx, cy + radius, cx - radius, cy, r, g, b, .9f);
                batch.line(cx - radius, cy, cx, cy - radius, r, g, b, .9f);
            }
        }
    }

    // Each start position as two rings and a dot in its player's colour.
    private void drawStarts(BrushRenderer.@NonNull Batch batch) {
        org.joml.Vector4f[] colours = com.oddlabs.tt.global.Settings.getSettings().team_colours;
        for (StartLayer.Start start : starts.all()) {
            org.joml.Vector4f c = colours[start.player() % colours.length];
            float x = start.x() * HeightMap.METERS_PER_UNIT_GRID;
            float y = start.y() * HeightMap.METERS_PER_UNIT_GRID;
            batch.circle(x, y, START_MARKER_RADIUS, c.x, c.y, c.z, 1f);
            batch.circle(x, y, START_MARKER_RADIUS * .5f, c.x, c.y, c.z, 1f);
            batch.dot(x, y, c.x, c.y, c.z, 1f);
        }
    }

    // ---- Menu, saving and leaving ----

    // ---- 2D view ----

    private void setTwoD(boolean on) {
        if (on == two_d)
            return;
        cancelStroke();
        two_d = on;
        has_cursor = false;
        if (on) {
            // Under the toolbar: the toolbar is re-added after the view so it stays on top and clickable.
            toolbar.remove();
            top_down.setDim(getWidth(), getHeight());
            addChild(top_down);
            addChild(toolbar);
            top_down.refresh();
        } else {
            top_down.remove();
        }
        setFocus();
    }

    /**
     * The 2D view: the map drawn flat from above (water, land shading, trees and supplies, like the map previews)
     * with start positions and the brush outline on top. The mouse position on it becomes the editing cursor, so
     * every brush, start placement, undo and redo works exactly as in 3D. North is up, as in the 3D view's start.
     */
    private final class TopDownView extends GUIObject {
        private static final float MARGIN = 10f;
        private final org.joml.Vector4fc background = new Vector4f(.05f, .05f, .08f, 1f);
        private @Nullable MapPreview image;
        private @Nullable Texture texture;
        private int mouse_x;
        private int mouse_y;
        private boolean mouse_inside;

        /** Draws the map image again from the current heights and resources. */
        void refresh() {
            @SuppressWarnings("unchecked") List<int[]>[] positions = new List[Resource.values().length];
            for (Resource kind : Resource.values())
                positions[kind.ordinal()] = layer.positions(kind);
            image = MapPreview.render(editor.peekHeights(), settings, new MapFile.Resources(positions),
                    TOP_DOWN_MAX_PIXELS);
            closeTexture();
            if (getParentGUIRoot() != null)
                upload();
            top_down_dirty = false;
            top_down_timer = 0f;
        }

        // The map's square on the screen, below the toolbar: left, bottom and side, in GUI pixels.
        private float side() {
            return Math.max(1f, Math.min(getWidth(), toolbar.getY()) - 2 * MARGIN);
        }

        private float left() {
            return (getWidth() - side()) / 2f;
        }

        private float bottom() {
            return (toolbar.getY() - side()) / 2f;
        }

        /** Sets the editing cursor (meters) from the mouse; false when the mouse isn't over the map. */
        boolean updateCursor() {
            float side = side();
            float fx = (mouse_x - left()) / side;
            float fy = (mouse_y - bottom()) / side;
            if (!mouse_inside || fx < 0f || fy < 0f || fx >= 1f || fy >= 1f)
                return false;
            float meters = world.getHeightMap().getMetersPerWorld();
            cursor_x = fx * meters;
            cursor_y = fy * meters;
            return true;
        }

        @Override
        protected void mouseMoved(int x, int y) {
            mouse_x = x;
            mouse_y = y;
            mouse_inside = true;
        }

        @Override
        protected void mouseDragged(@NonNull MouseButton button, int x, int y, int relative_x, int relative_y,
                int absolute_x, int absolute_y) {
            mouseMoved(x, y);
        }

        @Override
        protected void mouseExited() {
            mouse_inside = false;
        }

        @Override
        protected void mousePressed(@NonNull MouseButton button, int x, int y) {
            mouseMoved(x, y);
            has_cursor = updateCursor();
            if (button == MouseButton.LEFT)
                beginStroke(1);
            else if (button == MouseButton.RIGHT)
                beginStroke(-1);
            MapEditorDelegate.this.setFocus(); // keeps the editor's keyboard shortcuts working
        }

        @Override
        protected void mouseReleased(@NonNull MouseButton button, int x, int y) {
            if ((button == MouseButton.LEFT && stroke_sign > 0) || (button == MouseButton.RIGHT && stroke_sign < 0))
                endStroke();
        }

        @Override
        protected void mouseScrolled(int amount) {
            // Ctrl/Shift + wheel size the brush and set its strength, as in 3D; there's no camera to zoom here.
            var input = Renderer.getLocalInput();
            int steps = Integer.signum(amount);
            if (input.isKeyDown(Key.LCONTROL) || input.isKeyDown(Key.RCONTROL)) {
                radius = Math.clamp(steps > 0 ? radius * RADIUS_STEP : radius / RADIUS_STEP, MIN_RADIUS, MAX_RADIUS);
                refreshLabels();
            } else if (input.isKeyDown(Key.LSHIFT) || input.isKeyDown(Key.RSHIFT)) {
                intensity = Math.clamp(intensity + steps * INTENSITY_STEP, MIN_INTENSITY, MAX_INTENSITY);
                refreshLabels();
            }
        }

        @Override
        protected void renderGeometry(@NonNull GUIRenderer renderer) {
            renderer.drawColoredQuad(0, 0, getWidth(), getHeight(), background);
            float side = side();
            float x0 = left();
            float y0 = bottom();
            if (texture != null)
                renderer.drawTexture(texture, x0, y0, side, side, 0f, 0f, 1f, 1f, Color.WHITE);
            float pixels_per_meter = side / world.getHeightMap().getMetersPerWorld();
            org.joml.Vector4f[] colours = com.oddlabs.tt.global.Settings.getSettings().team_colours;
            for (StartLayer.Start start : starts.all()) {
                Vector4f c = colours[start.player() % colours.length];
                Vector4f colour = new Vector4f(c.x, c.y, c.z, 1f);
                float sx = x0 + start.x() * HeightMap.METERS_PER_UNIT_GRID * pixels_per_meter;
                float sy = y0 + start.y() * HeightMap.METERS_PER_UNIT_GRID * pixels_per_meter;
                ring(renderer, sx, sy, 8f, colour);
                ring(renderer, sx, sy, 4f, colour);
                dot(renderer, sx, sy, 3f, colour);
            }
            if (!has_cursor)
                return;
            Vector4f colour = new Vector4f(stroke_sign < 0 ? 1f : .4f, stroke_sign < 0 ? .4f : 1f,
                    stroke_sign == 0 ? 1f : .4f, .9f);
            float cx = x0 + cursor_x * pixels_per_meter;
            float cy = y0 + cursor_y * pixels_per_meter;
            float r = radius * pixels_per_meter;
            if (brush.isPlacementBrush()) {
                ring(renderer, cx, cy, 8f, colour);
            } else if (brush.isResourceBrush() || brush.isDragShape()
                    || editor.getShape() == TerrainEditor.Shape.CIRCLE) {
                        ring(renderer, cx, cy, r, colour);
                    } else if (editor.getShape() == TerrainEditor.Shape.SQUARE) {
                        line(renderer, cx - r, cy - r, cx + r, cy - r, colour);
                        line(renderer, cx + r, cy - r, cx + r, cy + r, colour);
                        line(renderer, cx + r, cy + r, cx - r, cy + r, colour);
                        line(renderer, cx - r, cy + r, cx - r, cy - r, colour);
                    } else {
                        line(renderer, cx, cy - r, cx + r, cy, colour);
                        line(renderer, cx + r, cy, cx, cy + r, colour);
                        line(renderer, cx, cy + r, cx - r, cy, colour);
                        line(renderer, cx - r, cy, cx, cy - r, colour);
                    }
            dot(renderer, cx, cy, 3f, colour);
            if (brush.isDragShape() && stroke_sign != 0) {
                float rx = x0 + ramp_x * pixels_per_meter;
                float ry = y0 + ramp_y * pixels_per_meter;
                ring(renderer, rx, ry, r, colour);
                line(renderer, rx, ry, cx, cy, colour);
            }
        }

        private static void dot(@NonNull GUIRenderer renderer, float x, float y, float size, @NonNull Vector4f colour) {
            renderer.drawColoredQuad(x - size / 2f, y - size / 2f, size, size, colour);
        }

        private static void ring(@NonNull GUIRenderer renderer, float cx, float cy, float r, @NonNull Vector4f colour) {
            int count = Math.clamp((int) (2 * Math.PI * r / 4f), 12, 360);
            for (int i = 0; i < count; i++) {
                double angle = 2 * Math.PI * i / count;
                dot(renderer, cx + r * (float) Math.cos(angle), cy + r * (float) Math.sin(angle), 2f, colour);
            }
        }

        private static void line(@NonNull GUIRenderer renderer, float x0, float y0, float x1, float y1,
                @NonNull Vector4f colour) {
            float length = (float) Math.hypot(x1 - x0, y1 - y0);
            int count = Math.clamp((int) (length / 4f), 1, 720);
            for (int i = 0; i <= count; i++) {
                float t = i / (float) count;
                dot(renderer, x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, 2f, colour);
            }
        }

        // Same texture handling as MapPreviewView: made while on the screen, let go when taken off.
        private void upload() {
            MapPreview shown = image;
            if (shown == null || texture != null)
                return;
            int size = shown.size();
            ByteBuffer pixels = org.lwjgl.BufferUtils.createByteBuffer(size * size * 4);
            byte[] rgb = shown.rgb();
            for (int i = 0; i < size * size; i++)
                pixels.put(rgb[3 * i]).put(rgb[3 * i + 1]).put(rgb[3 * i + 2]).put((byte) 0xff);
            pixels.flip();
            RenderContext context = Renderer.getRenderer().getRenderContext();
            context.setTexture(0, 0);
            Texture made = new Texture(size, size, org.lwjgl.opengl.GL11.GL_RGBA8, org.lwjgl.opengl.GL11.GL_LINEAR,
                    org.lwjgl.opengl.GL11.GL_LINEAR, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
            context.setTexture(0, made);
            org.lwjgl.opengl.GL11.glPixelStorei(org.lwjgl.opengl.GL11.GL_UNPACK_ALIGNMENT, 4);
            org.lwjgl.opengl.GL11.glTexSubImage2D(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, 0, 0, size, size,
                    org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, pixels);
            texture = made;
        }

        private void closeTexture() {
            if (texture != null) {
                texture.close();
                texture = null;
            }
        }

        @Override
        protected void doAdd() {
            super.doAdd();
            upload();
        }

        @Override
        protected void doRemove() {
            super.doRemove();
            closeTexture();
        }
    }

    // ---- Map mode ----

    private void enterMapMode() {
        cancelStroke();
        map_mode = true;
        has_cursor = false;
        toolbar.remove();
        setFocus();
        game_camera.disable();
        setCamera(new MapCamera(this, game_camera));
        getCamera().enable();
    }

    @Override
    public void exitMapMode() {
        map_mode = false;
        getCamera().disable();
        // Land exactly where map mode started instead of easing in from the overview.
        game_camera.getState().snapToTarget();
        setCamera(game_camera);
        game_camera.enable();
        addChild(toolbar);
    }

    private void openMenu() {
        cancelStroke();
        // Keep the keyboard on the editor once the menu closes, not on a toolbar button.
        setFocus();
        if (getGUIRoot().getModalDelegate() == null)
            getGUIRoot().addModalForm(new EditorMenu(this::save, this::exit));
    }

    private void save() {
        Path dir = MapEditor.getMapsDir();
        if (dir == null) {
            getGUIRoot().addModalForm(new MessageForm(MapEditor.i18n("no_maps_dir")));
            return;
        }
        getGUIRoot().addModalForm(new SaveMapDialog(getGUIRoot(), dir, map_name != null ? map_name : "", name -> {
            boolean keep_heights = edited || editor.isModified();
            @SuppressWarnings("unchecked") List<int[]>[] positions = new List[Resource.values().length];
            for (Resource kind : Resource.values())
                positions[kind.ordinal()] = layer.positions(kind);
            MapFile.Resources current = new MapFile.Resources(positions);
            float[][] heights = editor.copyHeights();
            // The preview shows the map as it is, even what is generated again from the settings.
            MapPreview preview = MapPreview.render(heights, settings, current);
            try {
                new MapFile(name, settings, keep_heights ? heights : null, resources_edited ? current : null,
                        preview, starts.toSaved()).save(dir);
            } catch (IOException e) {
                getGUIRoot().addModalForm(new MessageForm(MapEditor.i18n("save_failed", e.getMessage())));
                return;
            }
            map_name = name;
            edited = keep_heights;
            editor.markSaved();
            resources_modified = false;
            starts_modified = false;
            getGUIRoot().getInfoPrinter().print(MapEditor.i18n("saved", name));
        }));
    }

    private void exit() {
        if (editor.isModified() || resources_modified || starts_modified) {
            getGUIRoot().addModalForm(new QuestionForm(MapEditor.i18n("exit_confirm"), (_, _, _, _) -> leave()));
        } else {
            leave();
        }
    }

    private void leave() {
        if (ground != null)
            ground.close();
        access.close();
        Renderer.startMenu(network, getGUIRoot().getGUI());
    }

    /** Turns the view with the game's first person camera while the middle button is held. */
    private final class LookDelegate extends CameraDelegate<FirstPersonCamera> {
        LookDelegate() {
            super(MapEditorDelegate.this.getGUIRoot(), new FirstPersonCamera(MapEditorDelegate.this,
                    world.getHeightMap(), game_camera.getState()));
        }

        @Override
        protected @NonNull CursorType getCursorType() {
            return CursorType.NULL;
        }
    }
}
