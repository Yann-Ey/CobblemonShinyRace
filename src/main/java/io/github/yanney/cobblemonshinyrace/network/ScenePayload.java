package io.github.yanney.cobblemonshinyrace.network;

import io.github.yanney.cobblemonshinyrace.CobblemonShinyRace;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Serveur → client : joue une scène par-dessus le jeu.
 *
 * @param kind     {@link #SIGN} (enseigne), {@link #VERSUS} (duel), {@link #BOSS} (entrée d'un boss) {@link #HALL} (Panthéon)
 *                 ou {@link #COUNT} (une seconde du compte à rebours)
 * @param title    texte de l'enseigne ou titre du Panthéon
 * @param subtitle seconde ligne de l'enseigne
 * @param sides    joueurs : les deux du duel, ou le gagnant puis les autres
 * @param mons     le boss, ou l'équipe du gagnant
 */
public record ScenePayload(int kind, Component title, Component subtitle, List<Side> sides, List<Mon> mons)
        implements CustomPacketPayload {
    public static final int SIGN = 0, VERSUS = 1, BOSS = 2, HALL = 3, COUNT = 4;
    /** Durée de l'écran de duel : le combat ne doit commencer qu'après. */
    public static final int VERSUS_TICKS = 84;

    /** Un joueur : son nom, la taille de son équipe et ses scores. */
    public record Side(String name, int team, int shinies, int flashWon, int duelsWon) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Side> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Side::name,
                ByteBufCodecs.VAR_INT, Side::team,
                ByteBufCodecs.VAR_INT, Side::shinies,
                ByteBufCodecs.VAR_INT, Side::flashWon,
                ByteBufCodecs.VAR_INT, Side::duelsWon,
                Side::new);
    }

    /** Un Pokémon à dessiner ; {@code dex} vaut 0 pour une forme spéciale, qui n'a pas d'image à son numéro. */
    public record Mon(Component name, ResourceLocation species, int dex, List<String> aspects, int level) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Mon> CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC, Mon::name,
                ResourceLocation.STREAM_CODEC, Mon::species,
                ByteBufCodecs.VAR_INT, Mon::dex,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Mon::aspects,
                ByteBufCodecs.VAR_INT, Mon::level,
                Mon::new);

        public boolean shiny() {
            return aspects.contains("shiny");
        }
    }

    public static final Type<ScenePayload> TYPE = new Type<>(CobblemonShinyRace.id("scene"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ScenePayload::kind,
            ComponentSerialization.STREAM_CODEC, ScenePayload::title,
            ComponentSerialization.STREAM_CODEC, ScenePayload::subtitle,
            Side.CODEC.apply(ByteBufCodecs.list()), ScenePayload::sides,
            Mon.CODEC.apply(ByteBufCodecs.list()), ScenePayload::mons,
            ScenePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
