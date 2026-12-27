package com.oddlabs.tt.player;

import com.oddlabs.tt.model.ExtendedCombat;
import org.jspecify.annotations.NonNull;

/**
 * Names for the chieftains nobody named (TT2): the computer tribes' chiefs and every chief trained in a quarters. A
 * chief's name follows from its owner and the order the owner's chiefs were made in, so it is the same on every
 * computer and never touches the simulation.
 */
public final class ChiefNames {
    private static final String[] VIKINGS = {"Ragnar", "Bjorn", "Ivar", "Sigurd", "Harald", "Leif", "Eirik", "Gunnar", "Halfdan", "Ulf", "Torvald", "Rollo", "Sven", "Knut", "Olaf", "Hakon", "Egil", "Thorkel", "Ragnhild", "Astrid", "Freydis", "Sigrid", "Ingrid", "Brynja"};
    private static final String[] NATIVES = {"Kaimana", "Makoa", "Keola", "Akamu", "Ikaika", "Nohea", "Kalani", "Mano", "Koa", "Tane", "Rangi", "Tama", "Kahiau", "Iolana", "Leilani", "Malia", "Moana", "Nalani", "Pua", "Wikolia", "Kekoa", "Hoku", "Alapai", "Kanoa"};

    private ChiefNames() {
    }

    /** The name of the owner's n-th chieftain (counting from 0). */
    public static @NonNull String of(@NonNull Player owner, int n) {
        String[] names = ExtendedCombat.isVikings(owner) ? VIKINGS : NATIVES;
        int index = 0;
        Player[] players = owner.getWorld().getPlayers();
        for (int i = 0; i < players.length; i++)
            if (players[i] == owner)
                index = i;
        return names[Math.floorMod(index * 7 + n * 5 + owner.getWorld().getMapCode().hashCode(), names.length)];
    }
}
