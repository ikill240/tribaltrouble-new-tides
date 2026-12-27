package com.oddlabs.tt.gui;

import com.oddlabs.tt.input.GameAction;
import com.oddlabs.tt.render.GUIRenderer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

/** a click-able button represented by an icon */
public class IconButton extends ButtonObject {
    private @NonNull ModeIconQuads icon;
    private @Nullable IconDisabler icon_disabler;

    public IconButton(@NonNull ModeIconQuads icon, @Nullable Supplier<@NonNull String> tool_tip) {
        this(icon, null, tool_tip);
    }

    public IconButton(@NonNull ModeIconQuads icon, @Nullable GameAction action,
            @Nullable Supplier<@NonNull String> tool_tip) {
        super(Skin.getSkin().getEditFont(), action, tool_tip);
        this.icon = icon;
        var normal = icon.quad(ModeIconQuads.Mode.NORMAL);
        setDim(normal.getWidth(), normal.getHeight());
    }

    public final void setIconDisabler(@Nullable IconDisabler icon_disabler) {
        this.icon_disabler = icon_disabler;
    }

    private @Nullable IconDisabler hider;

    /** Hides the button while the condition holds (something the tribe hasn't learned yet). */
    public final void setHider(@Nullable IconDisabler hider) {
        this.hider = hider;
    }

    @Override
    protected boolean isHidden() {
        return hider != null && hider.isDisabled();
    }

    // Lets a button's icon be swapped after construction - needed for a magic button whose icon
    // should reflect whichever race the currently-selected chieftain is ACTUALLY casting with
    // (see Unit.getMagicRaceOverride()), rather than being permanently fixed to whichever race the
    // button happened to be built for. Re-applies setDim() too, in case the new icon has different
    // dimensions than the one it's replacing.
    public final void setIcon(@NonNull ModeIconQuads icon) {
        this.icon = icon;
        var normal = icon.quad(ModeIconQuads.Mode.NORMAL);
        setDim(normal.getWidth(), normal.getHeight());
    }

    public final void doUpdate() {
        setDisabled(icon_disabler != null && icon_disabler.isDisabled());
    }

    protected @NonNull ModeIconQuads getIcon() {
        return icon;
    }

    @Override
    protected void renderGeometry(@NonNull GUIRenderer renderer) {
        ModeIconQuads.Mode skinMode = isDisabled() ? ModeIconQuads.Mode.DISABLED : isHovered()
                || isActive() ? ModeIconQuads.Mode.ACTIVE : ModeIconQuads.Mode.NORMAL;

        renderer.drawModeIcon(icon, skinMode, 0, 0);
    }
}
