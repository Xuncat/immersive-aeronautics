package com.immersiveaeronautics.machine;

import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.multiblock.IndustrialBody;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.multiblock.IndustrialPort;
import net.minecraft.network.chat.Component;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class MachineBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    private final MachineKind kind;
    public MachineBlock(MachineKind kind,Properties properties) {
        super(properties); this.kind=kind; registerDefaultState(stateDefinition.any().setValue(FACING,net.minecraft.core.Direction.NORTH));
    }
    public MachineKind kind() { return kind; }
    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState state,Level level,BlockPos pos) {
        return level.getBlockEntity(pos) instanceof MachineBlockEntity m ? m.signal():0;
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(p->new MachineBlock(kind,p)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) { builder.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite()); }
    @Override protected RenderShape getRenderShape(BlockState state) {
        return kind.industrial() ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        if (kind.industrial() && world.getBlockEntity(pos) instanceof MachineBlockEntity machine) {
            var shape=IndustrialBody.shape(machine,pos);
            if (shape!=null) return shape;
        }
        return super.getShape(state,world,pos,context);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new MachineBlockEntity(pos,state); }
    @Nullable @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        return (world,pos,current,be)->{ if(be instanceof MachineBlockEntity machine) machine.tickServer(); };
    }
    private static net.minecraft.network.chat.MutableComponent readout(String key,Object... args) {
        return Component.translatable("gui.immersive_aeronautics."+key,args);
    }

    private static void inspect(MachineBlockEntity machine,Player player,IndustrialPort port) {
        if (machine.kind()==MachineKind.TANK) {
            var tank=machine.inputTank(0);
            var fluid=tank.getFluid();
            Component name=fluid.isEmpty()?readout("empty"):fluid.getHoverName();
            Component temperature=fluid.isEmpty()?Component.empty():readout(TemperatureTier.of(fluid).name().toLowerCase(java.util.Locale.ROOT));
            player.displayClientMessage(readout("level",name,tank.getFluidAmount(),tank.getCapacity(),temperature),true);
        } else if(machine.kind()==MachineKind.SPACECRAFT && machine.isFormed()) {
            boolean control=port!=null && port.type()==IndustrialPort.Type.REDSTONE;
            if (control && player.isShiftKeyDown() && player.getMainHandItem().isEmpty()
                    && !player.isSpectator() && !machine.hasPassenger()) machine.setRunning(!machine.isRunning());
            var stock=IAMultiblocks.formedTemplate(machine)==IAMultiblocks.BOOSTER
                    ?readout("booster",machine.inputTank(1).getFluidAmount(),machine.inputTank(1).getCapacity())
                    :Component.translatable("flight.immersive_aeronautics.stock",
                            machine.inputTank(0).getFluidAmount(),machine.inputTank(1).getFluidAmount());
            var state=readout(!machine.isRunning()?"idle":IAMultiblocks.hasRedstoneSignal(machine.getLevel(),machine.getBlockPos())?"redstone":"enabled");
            if (control && !machine.hasPassenger()) state.append("  ").append(readout("toggle_hint"));
            if(port!=null && port.type()==IndustrialPort.Type.FLUID) {
                int slot=port.role().equals("oxidizer")?0:1;
                var tank=machine.inputTank(slot);
                stock=readout("level",Component.translatable("port.immersive_aeronautics."+port.role()),
                        tank.getFluidAmount(),tank.getCapacity(),Component.empty());
            }
            player.displayClientMessage(stock.copy().append("  ").append(state),true);
        } else player.displayClientMessage(Component.translatable("status.immersive_aeronautics.build"),true);
    }

    public static InteractionResult open(Level level,BlockPos pos,Player player) {
        return open(level,pos,player,null);
    }
    public static InteractionResult open(Level level,BlockPos pos,Player player,@Nullable IndustrialPort port) {
        if (!(level.getBlockEntity(pos) instanceof MachineBlockEntity machine)) return InteractionResult.PASS;
        if (player instanceof net.minecraft.server.level.ServerPlayer server) {
            if (!MachineMenu.accessible(machine,server)) {
                inspect(machine,server,port);
                return InteractionResult.CONSUME;
            }
            // Menus can open on the formation tick, before the pending chunk updates are flushed.
            server.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(level,pos));
            server.connection.send(machine.getUpdatePacket());
            server.openMenu(machine,buf->buf.writeBlockPos(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack,BlockState state,Level level,BlockPos pos,Player player,net.minecraft.world.InteractionHand hand,BlockHitResult hit) {
        if(level.getBlockEntity(pos) instanceof MachineBlockEntity machine) {
            var handler=machine.directFluidPort(kind==MachineKind.TANK?null:hit.getDirection());
            var filled=com.immersiveaeronautics.fluid.BucketInteraction.interact(level,player,hand,stack,handler);
            if(filled!=null) {
                if(filled==net.minecraft.world.ItemInteractionResult.SUCCESS)machine.fluidChanged(player,handler);
                return filled;
            }
            if(machine.kind()==MachineKind.TANK){
                if(!level.isClientSide && net.neoforged.neoforge.fluids.FluidUtil.interactWithFluidHandler(player,hand,machine.directFluidPort(null))){
                    machine.fluidChanged(player,handler);
                    return net.minecraft.world.ItemInteractionResult.CONSUME;
                }
                if(stack.getItem() instanceof net.minecraft.world.item.BlockItem)
                    return net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
                return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
        }
        if(net.neoforged.neoforge.fluids.FluidUtil.interactWithFluidHandler(player,hand,level,pos,hit.getDirection()))return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        open(level,pos,player);return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        return open(level,pos,player);
    }
    @Override public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                                  boolean harvest, net.minecraft.world.level.material.FluidState fluid) {
        if (!level.isClientSide && IAMultiblocks.isFormedMaster(level, pos))
            return IAMultiblocks.mine(level, pos, player, harvest);
        return super.onDestroyedByPlayer(state, level, pos, player, harvest, fluid);
    }

    @Override protected float getDestroyProgress(BlockState state,Player player,net.minecraft.world.level.BlockGetter level,BlockPos pos) {
        if(kind==MachineKind.TANK || kind.industrial())return super.getDestroyProgress(state,player,level,pos);
        if(level instanceof Level world && IAMultiblocks.isFormedMaster(world,pos))
            return IAMultiblocks.usesPickaxe(player) ? super.getDestroyProgress(state,player,level,pos) : 0;
        if(level.getBlockEntity(pos) instanceof MachineBlockEntity machine && !machine.canDisassemble()) return 0;
        return super.getDestroyProgress(state,player,level,pos);
    }
}
