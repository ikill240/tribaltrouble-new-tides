package com.oddlabs.tt.delegate;

import com.oddlabs.net.NetworkSelector;
import com.oddlabs.tt.camera.Camera;
import com.oddlabs.tt.form.CampaignForm;
import com.oddlabs.tt.form.LoginForm;
import com.oddlabs.tt.form.MatchmakingConnectingForm;
import com.oddlabs.tt.form.ModsForm;
import com.oddlabs.tt.form.SelectGameMenu;
import com.oddlabs.tt.form.TerrainMenuForm;
import com.oddlabs.tt.form.TutorialForm;
import com.oddlabs.tt.global.Settings;
import com.oddlabs.tt.gui.GUIRoot;
import com.oddlabs.tt.gui.MenuButton;
import com.oddlabs.tt.mods.GameLauncher;
import com.oddlabs.tt.mods.Mod;
import com.oddlabs.tt.net.Network;
import com.oddlabs.tt.steam.SteamManager;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;


/**
 * The game main menu
 */
public final class MainMenu extends Menu {
    public MainMenu(@NonNull NetworkSelector network, @NonNull GUIRoot gui_root, @NonNull Camera camera) {
        super(network, gui_root, camera);
        reload();
        SteamManager.clearRichPresence();
        SteamManager.setInActiveWorld(false);
    }

    private void addGameTypeButtons() {
        MenuButton tutorial = new MenuButton(Menu.i18n("tutorial"), COLOR_NORMAL, COLOR_ACTIVE);
        tutorial.addMouseClickListener((_, _, _, _) -> setMenu(new TutorialForm(getNetwork(), getGUIRoot())));
        addChild(tutorial);

        MenuButton campaign_menu = new MenuButton(Menu.i18n("campaign"), COLOR_NORMAL, COLOR_ACTIVE);
        campaign_menu.addMouseClickListener((_, _, _, _) -> setMenu(new CampaignForm(getNetwork(), getGUIRoot(),
                MainMenu.this)));
        addChild(campaign_menu);

        MenuButton single_player = new MenuButton(Menu.i18n("skirmish"), COLOR_NORMAL, COLOR_ACTIVE);
        single_player.addMouseClickListener((_, _, _, _) -> setMenu(new TerrainMenuForm(getNetwork(), getGUIRoot(),
                MainMenu.this)));
        addChild(single_player);

        if (!Settings.getSettings().hide_multiplayer) {
            MenuButton multi_player = new MenuButton(Menu.i18n("multiplayer"), COLOR_NORMAL, COLOR_ACTIVE);
            multi_player.addMouseClickListener((_, _, _, _) -> {
                if (Network.getMatchmakingClient().isConnected()) {
                    new SelectGameMenu(getNetwork(), getGUIRoot(), MainMenu.this);
                } else {
                    Network.getMatchmakingClient().close();
                    if (Settings.getSettings().isOfficialServer() && SteamManager.isAvailable()
                            && SteamManager.getInstance().getAppID() != 480) { // Steam's test app (480) can't sign in there
                        new MatchmakingConnectingForm(getNetwork(), getGUIRoot(), null, MainMenu.this, true);
                    } else {
                        new LoginForm(getNetwork(), getGUIRoot(), MainMenu.this);
                    }
                }
            });
            addChild(multi_player);
        }

        // Local tool, unrelated to multiplayer connectivity - deliberately outside the hide_multiplayer check above,
        // so it stays available even on builds/settings that hide the multiplayer button. Opens the 3D map editor
        // (which also has a 2D view).
        MenuButton map_editor = new MenuButton(com.oddlabs.tt.mapeditor.MapEditor.i18n("map_editor"), COLOR_NORMAL,
                COLOR_ACTIVE);
        map_editor.addMouseClickListener((_, _, _, _) -> setMenu(new com.oddlabs.tt.mapeditor.MapEditorForm(
                getNetwork(),
                getGUIRoot())));
        addChild(map_editor);

        // The old Swing 2D editor's "Create Custom Map" button was here; its 2D editing now lives in the 3D map
        // editor's 2D view (the "2D view" checkbox in its toolbar).
    }

    private void addModsButton() {
        if (!GameLauncher.isGame())
            return;
        MenuButton mods = new MenuButton(Menu.i18n("mods"), COLOR_NORMAL, COLOR_ACTIVE);
        mods.addMouseClickListener((_, _, _, _) -> openMods(null));
        addChild(mods);
    }

    private void openMods(@Nullable Mod tried) {
        setMenuCentered(new ModsForm(getGUIRoot(), tried, this::openMods));
    }

    @Override
    protected void addButtons() {
        addGameTypeButtons();

        addModsButton();

        addDefaultOptionsButton();

        addExitButton();

        if (Network.getMatchmakingClient().isConnected()) {
            new SelectGameMenu(getNetwork(), getGUIRoot(), this);
        }
    }
}
