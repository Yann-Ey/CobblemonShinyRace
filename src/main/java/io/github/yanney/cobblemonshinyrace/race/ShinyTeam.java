package io.github.yanney.cobblemonshinyrace.race;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.storage.party.PlayerPartyStore;
import com.cobblemon.mod.common.api.storage.pc.PCStore;
import com.cobblemon.mod.common.pokemon.Pokemon;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Les shiny d'un joueur, et l'équipe « shiny uniquement » du combat final. */
public final class ShinyTeam {
    private ShinyTeam() {}

    /** Tous les shiny possédés : équipe d'abord, puis PC. */
    public static List<Pokemon> owned(ServerPlayer p) {
        List<Pokemon> list = party(p);
        for (Pokemon pk : Cobblemon.INSTANCE.getStorage().getPC(p)) if (pk != null) list.add(pk);
        list.removeIf(pk -> !pk.getShiny());
        return list;
    }

    public static List<Pokemon> party(ServerPlayer p) {
        List<Pokemon> list = new ArrayList<>();
        PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(p);
        for (int i = 0; i < 6; i++) if (party.get(i) != null) list.add(party.get(i));
        return list;
    }

    /**
     * Équipe du stade : les Pokémon non shiny partent au PC, les places vides sont remplies par les meilleurs shiny du PC.
     * Sans aucun shiny, le joueur garde seulement son premier Pokémon (son starter, en général).
     */
    public static void build(ServerPlayer p) {
        PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(p);
        PCStore pc = Cobblemon.INSTANCE.getStorage().getPC(p);
        boolean noShiny = owned(p).isEmpty();
        Pokemon kept = noShiny && !party(p).isEmpty() ? party(p).get(0) : null;
        for (Pokemon pk : party(p)) {
            // PC plein : on préfère une équipe mal triée à un Pokémon perdu.
            if (pk.getShiny() || pk == kept || pc.getFirstAvailablePosition() == null) continue;
            party.remove(pk);
            pc.add(pk);
        }
        List<Pokemon> reserve = new ArrayList<>();
        for (Pokemon pk : pc) if (pk != null && pk.getShiny()) reserve.add(pk);
        reserve.sort(Comparator.comparingInt(Pokemon::getLevel).reversed());
        for (Pokemon pk : reserve) {
            if (party.getFirstAvailablePosition() == null) break;
            pc.remove(pk);
            party.add(pk);
        }
    }
}
