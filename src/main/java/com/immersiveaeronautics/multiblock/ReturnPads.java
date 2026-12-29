package com.immersiveaeronautics.multiblock;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/** A dismantled lander leaves one exact return address at its pad, local to this dimension. */
final class ReturnPads extends SavedData {
    private static final Factory<ReturnPads> FACTORY=new Factory<>(ReturnPads::new,ReturnPads::load);
    private static final String KEY=ImmersiveAeronautics.MOD_ID+"_return_pads";
    private final Map<Long,Long> pads=new HashMap<>();

    static void remember(ServerLevel level,MachineBlockEntity ship) {
        if(!ship.getPersistentData().contains("EarthHome",Tag.TAG_LONG))return;
        var data=level.getDataStorage().computeIfAbsent(FACTORY,KEY);
        data.pads.put(ship.getBlockPos().asLong(),ship.getPersistentData().getLong("EarthHome"));
        data.setDirty();
    }

    static void restore(ServerLevel level,MachineBlockEntity ship) {
        var data=level.getDataStorage().get(FACTORY,KEY);
        if(data==null)return;
        var home=data.pads.remove(ship.getBlockPos().asLong());
        if(home==null)return;
        ship.getPersistentData().putLong("EarthHome",home);
        ship.setChanged();
        data.setDirty();
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries) {
        var entries=new net.minecraft.nbt.ListTag();
        pads.forEach((pad,home)->{
            var pair=new CompoundTag();
            pair.putLong("Pad",pad);
            pair.putLong("Home",home);
            entries.add(pair);
        });
        tag.put("Pads",entries);
        return tag;
    }

    private static ReturnPads load(CompoundTag tag,HolderLookup.Provider registries) {
        var data=new ReturnPads();
        for(var entry:tag.getList("Pads",Tag.TAG_COMPOUND)){
            var pair=(CompoundTag)entry;
            if(pair.contains("Pad",Tag.TAG_LONG) && pair.contains("Home",Tag.TAG_LONG))
                data.pads.put(pair.getLong("Pad"),pair.getLong("Home"));
        }
        return data;
    }
}
