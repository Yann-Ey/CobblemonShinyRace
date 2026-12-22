package io.github.yanney.cobblemonshinyrace.game;

import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagTypes;

import java.io.BufferedInputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Lecture économe d'un fichier de structure Minecraft (.nbt). Le stade compte 4,5 millions de blocs : la lecture
 * normale de Minecraft crée plusieurs objets par bloc et remplit plus d'un Go de mémoire, de quoi faire planter une
 * partie juste avant le combat final. Ici chaque bloc tient en deux nombres (position et type), soit environ 35 Mo.
 */
final class StadiumFile {
    /** Tout sauf la liste des blocs : taille, palette, point d'apparition. */
    final CompoundTag header = new CompoundTag();
    /** Position de chaque bloc : x, y et z sur 10 bits chacun. */
    int[] positions = new int[0];
    /** Numéro de chaque bloc dans la palette. */
    int[] states = new int[0];
    /** Données des blocs qui en ont (coffres, panneaux…), par numéro de bloc. */
    final Map<Integer, CompoundTag> data = new HashMap<>();

    private StadiumFile() {}

    static StadiumFile read(Path path) throws IOException {
        StadiumFile file = new StadiumFile();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                new GZIPInputStream(Files.newInputStream(path), 1 << 16), 1 << 16))) {
            if (in.readByte() != Tag.TAG_COMPOUND) throw new IOException("Ce n'est pas un fichier de structure");
            in.readUTF();
            for (byte type = in.readByte(); type != Tag.TAG_END; type = in.readByte()) {
                String name = in.readUTF();
                if (name.equals("blocks") && type == Tag.TAG_LIST) file.readBlocks(in);
                else file.header.put(name, readTag(in, type));
            }
        }
        return file;
    }

    private void readBlocks(DataInput in) throws IOException {
        byte type = in.readByte();
        int count = in.readInt();
        if (count <= 0) return;
        if (type != Tag.TAG_COMPOUND) throw new IOException("Liste de blocs illisible");
        positions = new int[count];
        states = new int[count];
        for (int i = 0; i < count; i++) {
            for (byte t = in.readByte(); t != Tag.TAG_END; t = in.readByte()) {
                switch (in.readUTF()) {
                    case "pos" -> {
                        if (t != Tag.TAG_LIST || in.readByte() != Tag.TAG_INT || in.readInt() != 3) {
                            throw new IOException("Position de bloc illisible");
                        }
                        positions[i] = pack(in.readInt(), in.readInt(), in.readInt());
                    }
                    case "state" -> states[i] = in.readInt();
                    case "nbt" -> data.put(i, (CompoundTag) readTag(in, t));
                    default -> readTag(in, t);
                }
            }
        }
    }

    private static Tag readTag(DataInput in, byte type) throws IOException {
        return TagTypes.getType(type).load(in, NbtAccounter.unlimitedHeap());
    }

    private static int pack(int x, int y, int z) throws IOException {
        if ((x | y | z) < 0 || x > 1023 || y > 1023 || z > 1023) throw new IOException("Structure trop grande");
        return x | y << 10 | z << 20;
    }

    int count() {
        return positions.length;
    }

    int x(int i) {
        return positions[i] & 1023;
    }

    int y(int i) {
        return positions[i] >> 10 & 1023;
    }

    int z(int i) {
        return positions[i] >> 20 & 1023;
    }

    Vec3i size() {
        ListTag size = header.getList("size", Tag.TAG_INT);
        return new Vec3i(size.getInt(0), size.getInt(1), size.getInt(2));
    }

    ListTag palette() {
        return header.contains("palettes", Tag.TAG_LIST)
                ? header.getList("palettes", Tag.TAG_LIST).getList(0)
                : header.getList("palette", Tag.TAG_COMPOUND);
    }
}
