package com.immersiveaeronautics.genetics;

import com.immersiveaeronautics.flight.Milestones;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Only a completed cross earns a discovery. Pipe exports and pickup never select a recipient. */
public final class CropDiscoveries extends SavedData {
    private static final Factory<CropDiscoveries> FACTORY = new Factory<>(CropDiscoveries::new, CropDiscoveries::load);
    private static final String FILE = "immersive_aeronautics_crop_discoveries";
    private final Map<UUID, Set<String>> pending = new HashMap<>();

    public static void earn(MinecraftServer server, UUID operator, Genome.Mineral mineral) {
        if (mineral == Genome.Mineral.NONE) return;
        String id = "crop_" + mineral.getSerializedName();
        var player = server.getPlayerList().getPlayer(operator);
        if (player != null && !player.isSpectator()) {
            Milestones.award(player, id);
            return;
        }
        var data = server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
        if (data.pending.computeIfAbsent(operator, ignored -> new HashSet<>()).add(id)) data.setDirty();
    }

    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        var data = player.server.overworld().getDataStorage().get(FACTORY, FILE);
        if (data == null) return;
        var ids = data.pending.remove(player.getUUID());
        if (ids == null) return;
        data.setDirty();
        for (String id : ids) Milestones.award(player, id);
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        var entries = new ListTag();
        pending.forEach((uuid, ids) -> ids.forEach(id -> {
            var entry = new CompoundTag();
            entry.putUUID("Player", uuid);
            entry.putString("Id", id);
            entries.add(entry);
        }));
        tag.put("Pending", entries);
        return tag;
    }

    private static CropDiscoveries load(CompoundTag tag, HolderLookup.Provider lookup) {
        var data = new CropDiscoveries();
        for (var entry : tag.getList("Pending", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag)entry;
            if (row.hasUUID("Player"))
                data.pending.computeIfAbsent(row.getUUID("Player"), ignored -> new HashSet<>()).add(row.getString("Id"));
        }
        return data;
    }
}
