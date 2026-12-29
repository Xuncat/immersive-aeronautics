package com.immersiveaeronautics.genetics;

import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IADataComponents;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.TreeMap;
import java.util.UUID;

/** One overworld data file per used crate. Carried items and block updates only contain a reference. */
public final class GermplasmArchive extends SavedData {
    public record Ref(UUID id, String crop, int lines, int samples) {
        public static final Codec<Ref> CODEC = RecordCodecBuilder.create(b -> b.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Ref::id),
                Codec.STRING.fieldOf("crop").forGetter(Ref::crop),
                Codec.INT.fieldOf("lines").forGetter(Ref::lines),
                Codec.INT.fieldOf("samples").forGetter(Ref::samples)
        ).apply(b, Ref::new));
    }

    static final class Lot {
        final Genome key;
        final TreeMap<Integer, Integer> generations = new TreeMap<>();
        int count;
        Lot(Genome key) { this.key = key; }
        Genome next() { return withGeneration(key, generations.firstKey()); }
    }

    private static final Factory<GermplasmArchive> FACTORY = new Factory<>(GermplasmArchive::new, GermplasmArchive::load);
    private final LinkedHashMap<Genome, Lot> lines = new LinkedHashMap<>();
    private int samples, revision;

    static GermplasmArchive find(ServerLevel level, Ref ref) {
        return ref == null ? null : level.getServer().overworld().getDataStorage().get(FACTORY, file(ref.id));
    }

    private static String file(UUID id) { return "immersive_aeronautics_germplasm_" + id; }
    static Genome withGeneration(Genome g, int generation) {
        return new Genome(g.crop(), generation, g.traits(), g.expressed(), g.other());
    }

    Collection<Lot> lots() { return lines.values(); }
    int revision() { return revision; }
    int samples() { return samples; }
    Genome.Crop crop() { return lines.isEmpty() ? null : lines.firstEntry().getKey().crop(); }

    static boolean accepts(ItemStack sample) {
        var g = CropHarvest.recorded(sample);
        if (g == null) return false;
        // Converting to a genotype would destroy custom names, inventories or other payloads.
        var plain = g.crop().sample(g);
        return ItemStack.isSameItemSameComponents(plain, sample);
    }

    public static boolean isCrate(ItemStack stack) { return stack.is(IAContent.GERMPLASM_CRATE.get().asItem()); }

    public static boolean compatible(ServerLevel level, ItemStack stack, Genome.Crop crop) {
        if (!isCrate(stack)) return false;
        var ref = stack.get(IADataComponents.GERMPLASM);
        if (ref == null) return true;
        var archive = find(level, ref);
        return archive != null && (archive.crop() == null || archive.crop() == crop);
    }

    Ref summary(UUID id) {
        return new Ref(id, crop() == null ? "" : crop().getSerializedName(), lines.size(), samples);
    }

    /** Mutate only the caller's private crate copy on commit. Never allocate an ID during simulation. */
    public static ItemStack insert(ServerLevel level, ItemStack crate, ItemStack sample, boolean simulate) {
        if (!isCrate(crate) || crate.getCount() != 1 || !accepts(sample)) return sample;
        var ref = crate.get(IADataComponents.GERMPLASM);
        var archive = ref == null ? new GermplasmArchive() : find(level, ref);
        if (archive == null) return sample;
        int added = archive.store(sample.get(IADataComponents.GENOME), sample.getCount(), simulate);
        if (added == 0) return sample;
        if (!simulate) {
            var id = ref == null ? UUID.randomUUID() : ref.id;
            if (ref == null) level.getServer().overworld().getDataStorage().set(file(id), archive);
            crate.set(IADataComponents.GERMPLASM, archive.summary(id));
        }
        return sample.copyWithCount(sample.getCount() - added);
    }

    private int store(Genome g, int amount, boolean simulate) {
        if (crop() != null && crop() != g.crop()) return 0;
        var key = withGeneration(g, 0);
        var lot = lines.get(key);
        int added = Math.min(amount, 64 - (lot == null ? 0 : lot.count));
        if (simulate || added <= 0) return added;
        if (lot == null) {
            lot = new Lot(key);
            lines.put(key, lot);
        }
        lot.generations.merge(g.generation(), added, Integer::sum);
        lot.count += added;
        samples += added;
        revision++;
        setDirty();
        return added;
    }

    ItemStack take(Lot lot) {
        if (lines.get(lot.key) != lot) return ItemStack.EMPTY;
        var g = lot.next();
        lot.generations.compute(g.generation(), (k, v) -> v == 1 ? null : v - 1);
        if (--lot.count == 0) lines.remove(lot.key);
        samples--;
        revision++;
        setDirty();
        return g.crop().sample(g);
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        var rows = new ListTag();
        for (var lot : lines.values()) {
            var entry = (CompoundTag)Genome.CODEC.encodeStart(NbtOps.INSTANCE, lot.key).getOrThrow();
            int[] counts = new int[lot.generations.size() * 2];
            int index = 0;
            for (var e : lot.generations.entrySet()) {
                counts[index++] = e.getKey();
                counts[index++] = e.getValue();
            }
            entry.putIntArray("Counts", counts);
            rows.add(entry);
        }
        tag.put("Lines", rows);
        return tag;
    }

    static GermplasmArchive load(CompoundTag tag, HolderLookup.Provider lookup) {
        var archive = new GermplasmArchive();
        for (var row : tag.getList("Lines", Tag.TAG_COMPOUND)) {
            var key = Genome.CODEC.parse(NbtOps.INSTANCE, row).getOrThrow();
            int[] counts = ((CompoundTag)row).getIntArray("Counts");
            for (int i = 0; i < counts.length; i += 2) {
                int amount = counts[i + 1];
                if (amount < 1 || archive.store(withGeneration(key, counts[i]), amount, false) != amount)
                    throw new IllegalStateException("Invalid germplasm lot");
            }
        }
        archive.setDirty(false);
        return archive;
    }
}
