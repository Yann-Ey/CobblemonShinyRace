package io.github.yanney.cobblemonshinyrace.gametest;

import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.battles.ShowdownActionRequest;
import com.cobblemon.mod.common.battles.ai.RandomBattleAI;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Joueurs simulés des tests : connexion factice, et coups au hasard en combat. */
final class FakePlayers {
    private FakePlayers() {}

    static ServerPlayer join(GameTestHelper helper, String name, int index) {
        MinecraftServer server = helper.getLevel().getServer();
        // Le serveur de test ne simule que le chunk du joueur : un Pokémon envoyé juste à côté y resterait figé, et le combat avec lui.
        server.getPlayerList().setViewDistance(5);
        server.getPlayerList().setSimulationDistance(5);
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), profile, ClientInformation.createDefault());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
        Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1 + index * 3, 1, 2)));
        player.teleportTo(helper.getLevel(), at.x, at.y, at.z, 0f, 0f);
        player.setInvulnerable(true);
        return player;
    }

    static void leave(ServerPlayer... players) {
        for (ServerPlayer p : players) p.getServer().getPlayerList().remove(p);
    }

    static Pokemon pokemon(String description) {
        return PokemonProperties.Companion.parse(description).create(null);
    }

    static void floor(GameTestHelper helper) {
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) helper.setBlock(x, 0, z, Blocks.STONE);
    }

    /** À appeler à chaque tick : garde la zone du joueur active et joue un coup au hasard quand Cobblemon en attend un. */
    static void play(ServerPlayer player) {
        // Un vrai client confirme ses téléportations : sans ça, les chunks autour du joueur ne tournent pas.
        player.serverLevel().getChunkSource().move(player);
        PokemonBattle battle = BattleRegistry.INSTANCE.getBattleByParticipatingPlayer(player);
        if (battle == null || battle.getEnded()) return;
        BattleActor actor = battle.getActor(player);
        if (actor == null || !actor.getMustChoose()) return;
        ShowdownActionRequest request = actor.getRequest();
        if (request == null || request.getWait()) return;
        RandomBattleAI ai = new RandomBattleAI();
        // Cette IA marque les Pokémon qu'elle envoie, et Cobblemon n'efface ces marques que pour ses PNJ. Sans ça, un Pokémon
        // rappelé ne peut plus être renvoyé : l'IA passe son tour et le combat se bloque.
        actor.getPokemonList().forEach(p -> p.setWillBeSwitchedIn(false));
        actor.setActionResponses(request.iterate(actor.getActivePokemon(),
                (active, moves, force) -> ai.choose(active, battle, actor.getSide(), moves, force)));
    }
}
