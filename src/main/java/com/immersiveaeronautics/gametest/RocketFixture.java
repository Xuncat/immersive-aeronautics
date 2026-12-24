package com.immersiveaeronautics.gametest;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import com.immersiveaeronautics.flight.FlightEntity;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.multiblock.IndustrialMultiblock;
import com.immersiveaeronautics.registry.IAFluids;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.UUID;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Development-only, opt-in fixture for a separate, disposable server directory. */
@EventBusSubscriber(modid = ImmersiveAeronautics.MOD_ID)
public final class RocketFixture {
    private static final BlockPos ORIGIN = new BlockPos(304, 192, 304);
    private static final int FULL = 80_000;
    private static final String[] FLUIDS = {"dinitrogen_tetroxide", "udmh"};
    private static boolean stop;

    @SubscribeEvent
    public static void start(ServerStartedEvent event) {
        String mode = System.getProperty("ia.rocketFixture", "");
        if (!mode.equals("prepare") && !mode.equals("verify")) return;
        var level = event.getServer().overworld();
        var template = IAMultiblocks.SPACECRAFT;
        var master = ORIGIN.offset(template.getMasterFromOriginOffset());
        if (mode.equals("prepare")) {
            for (var pos : BlockPos.betweenClosed(ORIGIN, ORIGIN.offset(5, 27, 9)))
                require(level.isEmptyBlock(pos), "fixture volume must be empty at " + pos);
            for (var pos : BlockPos.betweenClosed(ORIGIN.offset(-3, -1, -3), ORIGIN.offset(8, -1, 13)))
                level.setBlock(pos, Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (var info : template.getStructure(level)) {
                var pos = ORIGIN.offset(info.pos());
                level.setBlock(pos, info.state(), Block.UPDATE_ALL);
                if (info.nbt() != null && level.getBlockEntity(pos) != null)
                    level.getBlockEntity(pos).loadWithComponents(info.nbt(), level.registryAccess());
            }
            var builder = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "rocket-fixture"));
            require(template.createStructure(level, ORIGIN.offset(template.getTriggerOffset()), Direction.SOUTH, builder), "hull formation");
            for (int slot = 0; slot < FLUIDS.length; slot++) {
                var port = level.getCapability(Capabilities.FluidHandler.BLOCK, ORIGIN.offset(2 + slot, 1, 2), Direction.NORTH);
                require(port != null && port.fill(new FluidStack(IAFluids.get(FLUIDS[slot]), FULL), EXECUTE) == FULL, "fill " + FLUIDS[slot]);
            }
            buildBooster(level, false);
            buildBooster(level, true);
            // Freestanding boarding deck outside the hatch, out of the swept hull path.
            for (var pos : BlockPos.betweenClosed(ORIGIN.offset(1, 14, 8), ORIGIN.offset(4, 14, 12))) {
                require(level.isEmptyBlock(pos), "boarding deck must not overwrite the hull");
                level.setBlock(pos, Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            level.setDefaultSpawnPos(ORIGIN.offset(2, 15, 10), 180);
        }
        verify(level, master);
        ImmersiveAeronautics.LOGGER.info("ROCKET_FIXTURE {}: main tanks both 80000mB, two unfilled boosters; master={}", mode, master);
        stop = true;
    }

    private static MachineBlockEntity buildBooster(ServerLevel level, boolean right) {
        var template = IAMultiblocks.BOOSTER;
        var mirror = right ? Mirror.FRONT_BACK : Mirror.NONE;
        var base = ORIGIN.offset(right ? 9 : -4, 0, 2);
        for (var info : template.getStructure(level)) {
            var pos = TemplateMultiblock.withSettingsAndOffset(base, info.pos(), mirror, Rotation.NONE);
            level.setBlock(pos, info.state().mirror(mirror).rotate(Rotation.NONE), Block.UPDATE_ALL);
            if (info.nbt() != null && level.getBlockEntity(pos) != null)
                level.getBlockEntity(pos).loadWithComponents(info.nbt(), level.registryAccess());
        }
        var trigger = TemplateMultiblock.withSettingsAndOffset(base, template.getTriggerOffset(), mirror, Rotation.NONE);
        var builder = new FakePlayer(level, new GameProfile(UUID.randomUUID(), right ? "rocket-fixture-right" : "rocket-fixture-left"));
        require(template.createStructure(level, trigger, Direction.SOUTH, builder), (right ? "right" : "left") + " booster formation");
        var master = TemplateMultiblock.withSettingsAndOffset(base, template.getMasterFromOriginOffset(), mirror, Rotation.NONE);
        require(level.getBlockEntity(master) instanceof MachineBlockEntity, "booster master");
        var machine = (MachineBlockEntity) level.getBlockEntity(master);
        return machine;
    }

    private static void verify(ServerLevel level, BlockPos master) {
        level.getChunkAt(master);
        if (!(level.getBlockEntity(master) instanceof MachineBlockEntity machine)
                || IAMultiblocks.formedTemplate(machine) != IAMultiblocks.SPACECRAFT)
            throw new IllegalStateException("Fixture missing formed main rocket at " + master);
        require(machine.isRunning(), "main rocket enabled");
        for (int slot = 0; slot < FLUIDS.length; slot++) {
            var tank = machine.inputTank(slot);
            require(tank.getCapacity() == FULL && tank.getFluidAmount() == FULL
                    && tank.getFluid().getFluid() == IAFluids.get(FLUIDS[slot]), "saved " + FLUIDS[slot] + " tank is full");
        }
        var boosters = FlightEntity.attached(machine);
        require(boosters.size() == 2, "both paired side boosters attached");
        for (var booster : boosters)
            require(booster.inputTank(1).isEmpty(), "no independent booster fuel");
    }

    @SubscribeEvent
    public static void stop(ServerTickEvent.Post event) {
        if (!stop) return;
        stop = false;
        event.getServer().saveEverything(false, true, true);
        event.getServer().halt(false);
    }

    private static void require(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException("Rocket fixture: " + detail);
    }
}
