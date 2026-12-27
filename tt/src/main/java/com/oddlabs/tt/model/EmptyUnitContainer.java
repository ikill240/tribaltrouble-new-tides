package com.oddlabs.tt.model;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/** A building nobody can enter (Extended rules: palisade, shrine). */
public final class EmptyUnitContainer extends UnitContainer {
    public EmptyUnitContainer() {
        super(0);
    }

    @Override
    public void enter(@NonNull Unit unit) {
        throw new IllegalStateException("nobody can enter this building");
    }

    @Override
    public boolean canEnter(@NonNull Unit unit) {
        return false;
    }

    @Override
    public @Nullable Unit exit() {
        return null;
    }
}
