package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.flight.FlightEntity;
import com.immersiveaeronautics.flight.FlightSequence;
import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.generator.MagnetGeneratorBlock;
import com.immersiveaeronautics.generator.MagnetGeneratorEntity;
import com.immersiveaeronautics.habitat.BlowerBlockEntity;
import com.immersiveaeronautics.habitat.RoomBreathing;
import com.immersiveaeronautics.item.OxygenTankItem;
import com.immersiveaeronautics.item.SpaceGearItem;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.registry.IASounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import static com.immersiveaeronautics.registry.IASounds.*;

@EventBusSubscriber(modid = ImmersiveAeronautics.MOD_ID, value = Dist.CLIENT)
public final class IndustrialSounds {
    private IndustrialSounds() {}
    private static final Map<Object, Loop> loops = new HashMap<>();
    private static ClientLevel world;
    private static int ticks;

    private record Source(Object key, IASounds sound, Vec3 pos, float gain) {}

    private static IASounds running(BlockEntity entity) {
        if (entity instanceof BlowerBlockEntity blower && blower.running()) return BLOWER;
        if (entity instanceof MagnetGeneratorEntity && entity.getBlockState().getValue(MagnetGeneratorBlock.RUNNING))
            return GENERATOR;
        if (!(entity instanceof MachineBlockEntity machine) || !machine.isFormed()
                || !machine.status().equals("working")) return null;
        return switch (machine.kind()) {
            case COMPRESSOR -> COMPRESSOR;
            case HEAT_EXCHANGER -> EXCHANGER;
            case REACTOR -> REACTOR;
            case SPINNER -> SPINNER;
            case LOOM -> LOOM;
            case SETTLER -> SETTLER;
            case BREEDER -> BREEDER;
            default -> null;
        };
    }

    // Only inspect loaded chunks in earshot. A bank of identical machines shares two voices.
    private static void machines(Vec3 ear) {
        var positions = new ArrayList<Source>();
        BlockPos center = BlockPos.containing(ear);
        for (int x = (center.getX()-16)>>4; x <= (center.getX()+16)>>4; x++)
            for (int z = (center.getZ()-16)>>4; z <= (center.getZ()+16)>>4; z++) {
                var chunk = world.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (var be : chunk.getBlockEntities().values()) {
                    var pos = be.getBlockPos();
                    if (be.isRemoved() || !pos.closerToCenterThan(ear, 16)) continue;
                    var sound = running(be);
                    if (sound != null) positions.add(new Source(pos, sound, pos.getCenter(),
                            sound == EXCHANGER || sound == SPINNER ? .16f : .27f));
                }
            }
        positions.sort(Comparator.comparingDouble(s -> s.pos.distanceToSqr(ear)));
        var counts = new EnumMap<IASounds, Integer>(IASounds.class);
        int total = 0;
        for (var source : positions) {
            if (counts.merge(source.sound, 1, Integer::sum) > 2) continue;
            play(source);
            if (++total == 8) break;
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (world != mc.level || player == null) {
            loops.values().forEach(loop -> mc.getSoundManager().stop(loop));
            loops.clear();
            world = mc.level;
            ticks = 0;
        }
        if (world == null || player == null || mc.isPaused() || ticks++ % 4 != 0) return;
        loops.values().removeIf(loop -> loop.isStopped() || !mc.getSoundManager().isActive(loop));
        loops.values().forEach(loop -> loop.target = 0);
        var gravity = player.getAttribute(Attributes.GRAVITY);
        boolean vacuum = world.dimension() == LunarRoutes.MOON && gravity != null
                && gravity.hasModifier(LunarRoutes.MOON.location()) && !RoomBreathing.supplied(player);
        if (!vacuum) machines(player.position());
        else if (player.isAlive() && !player.isSpectator() && !player.isCreative()
                && SpaceGearItem.sealed(player) && OxygenTankItem.reserve(player) > 0)
            play(new Source(BREATH, BREATH, Vec3.ZERO, .095f));
        for (var ship : world.getEntitiesOfClass(FlightEntity.class, player.getBoundingBox().inflate(24))) {
            if (ship.secondary() || ship.isRemoved()) continue;
            boolean aboard = player.getVehicle() == ship;
            if (!aboard && vacuum) continue;
            int clock = ship.clock();
            if (ship.journey() != 0 && !ship.descending() && clock < FlightSequence.COUNTDOWN) continue;
            boolean cruise = !ship.descending() && ship.journey() != 0 && clock >= ship.cruiseStart();
            if (!cruise || aboard) play(new Source(ship, THRUST, ship.position(), cruise ? .11f : aboard ? .46f : .78f));
        }
    }

    private static void play(Source source) {
        var mc = Minecraft.getInstance();
        var loop = loops.get(source.key);
        if (loop == null || loop.sound != source.sound) {
            if (loop != null) mc.getSoundManager().stop(loop);
            loop = new Loop(source);
            if (mc.options.getSoundSourceVolume(loop.getSource()) == 0
                    || mc.options.getSoundSourceVolume(SoundSource.MASTER) == 0) return;
            loops.put(source.key, loop);
            mc.getSoundManager().play(loop);
        }
        loop.target = source.gain;
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        final IASounds sound;
        final FlightEntity ship;
        float target;

        Loop(Source source) {
            super(source.sound.event, source.sound == BREATH || source.sound == THRUST
                    ? SoundSource.PLAYERS : SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
            sound = source.sound;
            ship = source.key instanceof FlightEntity flight ? flight : null;
            looping = true;
            // The flight camera can be far outside the audible radius of the launch pad.
            relative = sound == BREATH || ship != null && Minecraft.getInstance().player.getVehicle() == ship;
            if (relative) attenuation = Attenuation.NONE;
            volume = .01f;
            target = source.gain;
            if (!relative) {
                x = source.pos.x;
                y = source.pos.y;
                z = source.pos.z;
            }
            if (source.key instanceof BlockPos pos) pitch = .97f + Math.floorMod(pos.hashCode(), 7) * .01f;
        }

        @Override public void tick() {
            if (ship != null) {
                if (ship.isRemoved()) target = 0;
                else {
                    if (!relative) {
                        x = ship.getX();
                        y = ship.getY();
                        z = ship.getZ();
                    }
                    pitch = target < .2f ? .64f : ship.descending() ? .85f : 1;
                }
            }
            volume += Math.clamp(target - volume, -.054f, .035f);
            if (target == 0 && volume <= .001f) stop();
        }
    }
}
