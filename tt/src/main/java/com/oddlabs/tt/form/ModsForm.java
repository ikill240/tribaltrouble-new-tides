package com.oddlabs.tt.form;

import com.oddlabs.tt.event.LocalEventQueue;
import com.oddlabs.tt.global.Settings;
import com.oddlabs.tt.gui.FocusDirection;
import com.oddlabs.tt.gui.Form;
import com.oddlabs.tt.gui.GUIObject;
import com.oddlabs.tt.gui.GUIRoot;
import com.oddlabs.tt.gui.Group;
import com.oddlabs.tt.gui.HorizButton;
import com.oddlabs.tt.gui.Label;
import com.oddlabs.tt.gui.ModCard;
import com.oddlabs.tt.gui.ModTile;
import com.oddlabs.tt.gui.RadioButtonGroup;
import com.oddlabs.tt.gui.ScrollableGroup;
import com.oddlabs.tt.gui.Skin;
import com.oddlabs.tt.mods.GameLauncher;
import com.oddlabs.tt.mods.Mod;
import com.oddlabs.tt.mods.ModLibrary;
import com.oddlabs.tt.mods.ModPictures;
import com.oddlabs.tt.render.GUIRenderer;
import com.oddlabs.tt.render.Renderer;
import com.oddlabs.tt.util.Utils;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.oddlabs.tt.gui.Origin.AT_END;
import static com.oddlabs.tt.gui.Placement.BOTTOM_LEFT;
import static com.oddlabs.tt.gui.Placement.LEFT_MID;
import static com.oddlabs.tt.gui.Placement.RIGHT_MID;

/**
 * The Mods page: a square for the original game and for every installed mod. A square that is looked at shows pictures
 * of
 * its game and tells what it is about.
 */
public final class ModsForm extends Form {
    private static final Logger logger = Logger.getLogger(ModsForm.class.getName());
    private static final ResourceBundle bundle = ResourceBundle.getBundle(ModsForm.class.getName());
    private static final int COLUMNS = 3;
    private static final int VISIBLE_ROWS = 2;
    private static final int TILE_SPACING = 10;
    private static final int CARD_DISTANCE = 8;
    private static final int SCREEN_MARGIN = 6;

    private final @NonNull GUIRoot gui_root;
    private final @NonNull Runnable reopen;
    private final List<@NonNull ModTile> tiles = new ArrayList<>();
    private final @NonNull HorizButton play_button;
    private final @NonNull HorizButton install_button;

    private @Nullable ModTile looked_at;
    private @Nullable ModCard card;

    private static @NonNull String i18n(@NonNull String key, @NonNull Object @NonNull... args) {
        return Utils.getBundleString(bundle, key, args);
    }

    /**
     * @param tried    a mod from a file that isn't installed, or null
     * @param reopener opens this page again, with a mod from a file if there is one
     */
    public ModsForm(@NonNull GUIRoot gui_root, @Nullable Mod tried, @NonNull Reopener reopener) {
        this.gui_root = gui_root;
        this.reopen = () -> reopener.open(null);

        Label headline = new Label(i18n("mods_caption"), Skin.getSkin().getHeadlineFont());
        addChild(headline);

        List<Mod> mods = new ArrayList<>(ModLibrary.list());
        Mod current = GameLauncher.getCurrent();
        for (Mod extra : new Mod[]{current, tried})
            if (extra != null && mods.stream().noneMatch(mod -> isSame(mod, extra)))
                mods.add(extra);
        Mod selected = tried != null ? tried : current;

        RadioButtonGroup choice = new RadioButtonGroup();
        for (Mod mod : mods) {
            String badge = GameLauncher.isCurrent(mod) ? i18n("playing") : ModLibrary.isInstalled(mod) ? "" : i18n(
                    "not_installed");
            tiles.add(new ModTile(mod, new ModPictures(mod), badge, selected != null ? isSame(mod,
                    selected) : mod.isOriginal(), choice, this::updateButtons, this::play));
        }
        tiles.add(new ModTile(i18n("test_from_file"), choice, () -> chooseFile(reopener)));
        Group grid = createGrid();
        addChild(grid);

        HorizButton close_button = new HorizButton(i18n("close"), 100);
        close_button.addMouseClickListener((_, _, _, _) -> cancel());
        addChild(close_button);
        HorizButton folder_button = new HorizButton(i18n("open_folder"), 150);
        folder_button.addMouseClickListener((_, _, _, _) -> openFolder());
        addChild(folder_button);
        install_button = new HorizButton(i18n("install"), 100);
        install_button.addMouseClickListener((_, _, _, _) -> install());
        addChild(install_button);
        play_button = new HorizButton(i18n("play"), 120);
        play_button.addMouseClickListener((_, _, _, _) -> play());
        addChild(play_button);

        headline.place();
        grid.place(headline, BOTTOM_LEFT);
        close_button.place(AT_END);
        folder_button.place(close_button, LEFT_MID);
        install_button.place(folder_button, LEFT_MID);
        play_button.place(install_button, LEFT_MID);
        compileCanvas();
        updateButtons();
        addCloseListener(() -> tiles.forEach(tile -> {
            if (tile.getPictures() != null)
                tile.getPictures().close();
        }));
    }

    /** Says so if the game is back because a mod failed. */
    public static void showFailure(@NonNull GUIRoot gui_root) {
        String failed = GameLauncher.takeFailed();
        if (failed != null)
            gui_root.addModalForm(new MessageForm(i18n("mod_failed", failed)));
    }

    @FunctionalInterface
    public interface Reopener {
        void open(@Nullable Mod tried);
    }

    private @NonNull Group createGrid() {
        int rows = (tiles.size() + COLUMNS - 1) / COLUMNS;
        int step = ModTile.SIZE + TILE_SPACING;
        Group grid = rows > VISIBLE_ROWS ? new ScrollableGroup(VISIBLE_ROWS * step - TILE_SPACING,
                TILE_SPACING) : new Group();
        for (int i = 0; i < tiles.size(); i++) {
            ModTile tile = tiles.get(i);
            if (i == 0)
                tile.place();
            else if (i % COLUMNS == 0)
                tile.place(tiles.get(i - COLUMNS), BOTTOM_LEFT, TILE_SPACING);
            else
                tile.place(tiles.get(i - 1), RIGHT_MID, TILE_SPACING);
            grid.addChild(tile);
        }
        grid.compileCanvas();
        return grid;
    }

    private static boolean isSame(@NonNull Mod a, @NonNull Mod b) {
        return a.isOriginal() ? b.isOriginal() : a.file().equals(b.file());
    }

    private @NonNull Mod getSelected() {
        for (ModTile tile : tiles)
            if (tile.isMarked() && tile.getMod() != null)
                return tile.getMod();
        throw new IllegalStateException("No game is picked");
    }

    private void updateButtons() {
        Mod mod = getSelected();
        play_button.setDisabled(GameLauncher.isCurrent(mod));
        install_button.setDisabled(ModLibrary.isInstalled(mod));
    }

    private void play() {
        Mod mod = getSelected();
        if (GameLauncher.isCurrent(mod))
            return;
        if (ModLibrary.isInstalled(mod))
            GameLauncher.start(mod);
        else
            ask("confirm_test", mod, () -> GameLauncher.start(mod));
    }

    private void install() {
        Mod mod = getSelected();
        ask("confirm_install", mod, () -> {
            try {
                ModLibrary.install(mod);
                reopen.run();
            } catch (IOException e) {
                logger.log(Level.WARNING, "Can't install " + mod.file(), e);
                gui_root.addModalForm(new MessageForm(i18n("install_failed", String.valueOf(e.getMessage()))));
            }
        });
    }

    /** A mod is a program of its own, so nobody should start one without having been told. */
    private void ask(@NonNull String question, @NonNull Mod mod, @NonNull Runnable yes) {
        gui_root.addModalForm(new QuestionForm(i18n(question, mod.title()), (_, _, _, _) -> yes.run()));
    }

    private void chooseFile(@NonNull Reopener reopener) {
        String path = askForFile();
        if (path == null)
            return;
        try {
            Path file = Path.of(path).toAbsolutePath();
            // A mod that is still being made may be a folder, which is picked by the file that describes it
            reopener.open(Mod.read(file.endsWith(Mod.DESCRIPTION) ? file.getParent() : file));
        } catch (IOException | InvalidPathException e) {
            logger.log(Level.WARNING, "Not a mod: " + path, e);
            String name = path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1);
            gui_root.addModalForm(new MessageForm(i18n("not_a_mod", name)));
        }
    }

    private static @Nullable String askForFile() {
        boolean fullscreen = Settings.getSettings().fullscreen;
        if (fullscreen)
            Renderer.getRenderer().toggleFullscreen();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer patterns = stack.mallocPointer(3);
            patterns.put(stack.UTF8("*.zip")).put(stack.UTF8("*.jar")).put(stack.UTF8(Mod.DESCRIPTION)).flip();
            return TinyFileDialogs.tinyfd_openFileDialog(i18n("choose_file"), "", patterns, i18n("mod_files"), false);
        } finally {
            Renderer.resetInput();
            if (fullscreen)
                Renderer.getRenderer().toggleFullscreen();
        }
    }

    private void openFolder() {
        try {
            Desktop.getDesktop().open(ModLibrary.getFolder().toFile());
        } catch (IOException | RuntimeException e) {
            logger.log(Level.WARNING, "Can't open the folder with the mods", e);
            gui_root.addModalForm(new MessageForm(i18n("folder_failed", ModLibrary.describeFolder())));
        }
    }

    @Override
    public void setFocus(@NonNull FocusDirection direction) {
        if (direction == FocusDirection.BACKWARD)
            super.setFocus(direction);
        else
            setFocus();
    }

    @Override
    public void setFocus() {
        for (ModTile tile : tiles)
            if (tile.isMarked())
                tile.setFocusQuietly();
    }

    @Override
    protected void postRender(@NonNull GUIRenderer renderer) {
        ModTile tile = findLookedAt();
        if (tile != looked_at) {
            looked_at = tile;
            card = tile == null ? null : createCard(tile);
        }
        if (card == null)
            return;
        // Beside the square, on the side with more room
        int tile_x = getX(tile);
        int left = getX() + tile_x - CARD_DISTANCE - card.getWidth();
        int right = getX() + tile_x + tile.getWidth() + CARD_DISTANCE;
        int screen_width = gui_root.getWidth();
        int x = right + card.getWidth() <= screen_width - SCREEN_MARGIN
                || left < screen_width - right - card.getWidth() ? right : left;
        x = Math.clamp(x, SCREEN_MARGIN, Math.max(SCREEN_MARGIN, screen_width - SCREEN_MARGIN - card.getWidth()));
        int y = getY() + getY(tile) + tile.getHeight() - card.getHeight();
        y = Math.clamp(y, SCREEN_MARGIN, Math.max(SCREEN_MARGIN,
                gui_root.getHeight() - SCREEN_MARGIN - card.getHeight()));
        card.setPos(x - getX(), y - getY());
        card.render(renderer);
    }

    private @Nullable ModTile findLookedAt() {
        for (ModTile tile : tiles)
            if (tile.isHovered())
                return tile.getMod() == null ? null : tile;
        for (ModTile tile : tiles)
            if (tile.isLookedAt() && tile.getMod() != null)
                return tile;
        return null;
    }

    private static @NonNull ModCard createCard(@NonNull ModTile tile) {
        Mod mod = tile.getMod();
        String origin = Stream.of(mod.version().isEmpty() ? "" : i18n("version", mod.version()),
                mod.author().isEmpty() ? "" : i18n("author", mod.author())).filter(text -> !text.isEmpty()).collect(
                        Collectors.joining(
                                "  -  "));
        return new ModCard(mod, tile.getPictures(), origin, LocalEventQueue.getQueue().getTime());
    }

    /** {@return where something on this form is from its left edge} */
    private int getX(@NonNull GUIObject object) {
        int x = 0;
        for (GUIObject at = object; at != null && at != this; at = at.getParent())
            x += at.getX();
        return x;
    }

    /** {@return where something on this form is from its bottom edge} */
    private int getY(@NonNull GUIObject object) {
        int y = 0;
        for (GUIObject at = object; at != null && at != this; at = at.getParent())
            y += at.getY();
        return y;
    }
}
