package com.immersiveaeronautics.compat;

import blusunrize.immersiveengineering.api.IEEnums.IOSideConfig;
import blusunrize.immersiveengineering.api.IEProperties;
import blusunrize.immersiveengineering.api.multiblocks.BlockMatcher;
import blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler;
import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import blusunrize.immersiveengineering.api.tool.conveyor.ConveyorHandler;
import blusunrize.immersiveengineering.api.tool.conveyor.IConveyorBelt;
import blusunrize.immersiveengineering.api.utils.DirectionUtils;
import blusunrize.immersiveengineering.common.blocks.IEBlockInterfaces;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveconvergence.api.multiblock.disassembly.DisassemblyMode;
import com.immersiveconvergence.api.multiblock.process.QueueProcessor;
import com.immersiveconvergence.core.config.ICCommonConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.HitResult;
import net.neoforged.fml.ModList;

import java.lang.invoke.MethodHandles;
import java.util.List;

import static java.lang.invoke.MethodType.methodType;

public final class RequiredApis {
    private static final MethodHandles.Lookup PUBLIC = MethodHandles.publicLookup();

    private RequiredApis() {}

    public static void verify() {
        try {
            checkEngineering();
        } catch (ReflectiveOperationException | LinkageError error) {
            throw incompatible(describe("immersiveengineering"), error);
        }
        try {
            checkConvergence();
        } catch (ReflectiveOperationException | LinkageError error) {
            throw incompatible(describe("immersiveconvergence"), error);
        }
    }

    private static void checkEngineering() throws ReflectiveOperationException {
        PUBLIC.findStatic(MultiblockHandler.class, "registerMultiblock",
                methodType(void.class, MultiblockHandler.IMultiblock.class));
        PUBLIC.findConstructor(TemplateMultiblock.class, methodType(void.class,
                ResourceLocation.class, BlockPos.class, BlockPos.class, BlockPos.class, List.class));
        PUBLIC.findVirtual(TemplateMultiblock.class, "getStructure", methodType(List.class, Level.class));
        PUBLIC.findVirtual(TemplateMultiblock.class, "getSize", methodType(Vec3i.class, Level.class));
        PUBLIC.findVirtual(TemplateMultiblock.class, "createStructure",
                methodType(boolean.class, Level.class, BlockPos.class, Direction.class, Player.class));
        PUBLIC.findVirtual(IEBlockInterfaces.IBlockOverlayText.class, "getOverlayText",
                methodType(Component[].class, BlockState.class, Player.class, HitResult.class, boolean.class));
        PUBLIC.findVirtual(IEBlockInterfaces.IConfigurableSides.class, "getSideConfig",
                methodType(IOSideConfig.class, Direction.class));
        for (String value : List.of("INPUT", "OUTPUT", "NONE"))
            PUBLIC.findStaticGetter(IOSideConfig.class, value, IOSideConfig.class);
        PUBLIC.findStaticGetter(IEProperties.class, "FACING_HORIZONTAL", DirectionProperty.class);
        PUBLIC.findStatic(BlockMatcher.class, "matches", methodType(BlockMatcher.Result.class,
                BlockState.class, BlockState.class, Level.class, BlockPos.class, List.class));
        PUBLIC.findStatic(DirectionUtils.class, "getRotationBetweenFacings",
                methodType(Rotation.class, Direction.class, Direction.class));
        PUBLIC.findVirtual(ConveyorHandler.IConveyorBlockEntity.class, "getConveyorInstance",
                methodType(IConveyorBelt.class));
        PUBLIC.findVirtual(IConveyorBelt.class, "getFacing", methodType(Direction.class));
        PUBLIC.findVirtual(IConveyorBelt.class, "getConveyorDirection",
                methodType(ConveyorHandler.ConveyorDirection.class));
    }

    private static void checkConvergence() throws ReflectiveOperationException {
        PUBLIC.findConstructor(QueueProcessor.class, methodType(void.class, ServerLevel.class, List.class,
                ServerPlayer.class, boolean.class, BlockPos.class, List.class, BlockPos.class));
        PUBLIC.findVirtual(QueueProcessor.class, "tick", methodType(void.class));
        PUBLIC.findVirtual(QueueProcessor.class, "isEmpty", methodType(boolean.class));
        PUBLIC.findStaticGetter(QueueProcessor.class, "pendingQueues", List.class);
        PUBLIC.findStaticGetter(ICCommonConfig.class, "disassemblyMode", DisassemblyMode.class);
        PUBLIC.findStaticGetter(DisassemblyMode.class, "TEMPLATE_BLOCKS", DisassemblyMode.class);
    }

    public static void link(String phase, Runnable work) {
        try {
            work.run();
        } catch (LinkageError error) {
            throw incompatible(phase + " with " + installedVersions(), error);
        }
    }

    private static IllegalStateException incompatible(String dependency, Throwable cause) {
        String message = "Immersive Aeronautics requires a compatible API: " + dependency + ". "
                + cause.getClass().getSimpleName() + ": " + cause.getMessage();
        ImmersiveAeronautics.LOGGER.error(message, cause);
        return new IllegalStateException(message, cause);
    }

    static String installedVersions() {
        return List.of("immersiveengineering", "immersivepetroleum", "immersivetechnology", "immersiveconvergence")
                .stream().map(RequiredApis::describe).toList().toString();
    }

    private static String describe(String modId) {
        return modId + " " + ModList.get().getModContainerById(modId)
                .map(mod -> mod.getModInfo().getVersion().toString()).orElse("(missing)");
    }
}
