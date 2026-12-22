package io.github.yanney.cobblemonshinyrace.network;

import io.github.yanney.cobblemonshinyrace.CobblemonShinyRace;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Serveur → client : tire un bouquet de feux d'artifice à cet endroit (passage de palier).
 * Dessinés par le client : de vraies fusées blesseraient les joueurs et les Pokémon à côté.
 */
public record CelebratePayload(double x, double y, double z) implements CustomPacketPayload {
    public static final Type<CelebratePayload> TYPE = new Type<>(CobblemonShinyRace.id("celebrate"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CelebratePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, CelebratePayload::x,
            ByteBufCodecs.DOUBLE, CelebratePayload::y,
            ByteBufCodecs.DOUBLE, CelebratePayload::z,
            CelebratePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
