package com.immersiveaeronautics.multiblock;

import blusunrize.immersiveengineering.api.IETags;
import com.immersiveaeronautics.machine.MachineBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Mining any shell dismantles the structure through its master. */
public final class FormedPartBlock extends BaseEntityBlock {
    public static final MapCodec<FormedPartBlock> CODEC = simpleCodec(FormedPartBlock::new);
    private static final VoxelShape DECK_NORTH = box(0, 0, -16, 16, 16, 16);
    private static final VoxelShape DECK_SOUTH = box(0, 0, 0, 16, 16, 32);

    public FormedPartBlock(Properties properties) { super(properties); }
    @Override public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                                  boolean harvest, net.minecraft.world.level.material.FluidState fluid) {
        if (!level.isClientSide) return IAMultiblocks.mine(level, pos, player, harvest);
        return super.onDestroyedByPlayer(state, level, pos, player, harvest, fluid);
    }

    @Override protected float getDestroyProgress(BlockState state, Player player,
                                                  net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        if (!IAMultiblocks.usesPickaxe(player)) {
            var master = level.getBlockEntity(pos) instanceof FormedPartBlockEntity part ? part.master() : null;
            if (master == null || !master.kind().industrial()) return 0;
        }
        return super.getDestroyProgress(state, player, level, pos);
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState state,Level level,BlockPos pos) {
        if(level.getBlockEntity(pos) instanceof FormedPartBlockEntity part && part.port()!=null
                && part.port().type()==IndustrialPort.Type.REDSTONE && part.master()!=null) return part.master().signal();
        return 0;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new FormedPartBlockEntity(pos, state); }

    @Override
    protected RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, IAMultiblocks.PART_ENTITY.get(),
                (world, pos, current, part) -> part.tickServer());
    }

    @Override
    protected VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos,
                                  net.minecraft.world.phys.shapes.CollisionContext context) {
        if (level.getBlockEntity(pos) instanceof FormedPartBlockEntity part) {
            var body=IndustrialBody.shape(part);
            if (body!=null) return body;
            var hatch=VehicleHatch.shape(part);
            if (hatch!=null) return hatch;
            var fin = finShape(part,pos);
            if (fin!=null) return fin;
        }
        return super.getShape(state, level, pos, context);
    }

    // The two build columns fold into one centred blade. The top pair tapers toward the body.
    private static VoxelShape finShape(FormedPartBlockEntity part, BlockPos pos) {
        BlockPos pivot=part.masterPos();
        int row=pos.getY()-pivot.getY()+IAMultiblocks.BOOSTER.getMasterFromOriginOffset().getY();
        if (row<0 || row>2) return null;
        var machine=part.master();
        if (IAMultiblocks.formedTemplate(machine)!=IAMultiblocks.BOOSTER
                || SpacecraftMultiblock.layout(machine)!=SpacecraftMultiblock.Layout.PAIRED) return null;
        var front=machine.getBlockState().getValue(MachineBlock.FACING);
        int depth=(pos.getX()-pivot.getX())*front.getStepX()+(pos.getZ()-pivot.getZ())*front.getStepZ();
        if (depth!=-3 && depth!=2) return null;
        var left=IAMultiblocks.mirrored(machine) ? front.getCounterClockWise() : front.getClockWise();
        boolean first=left.getAxis()==Direction.Axis.X ? pos.getX()!=pivot.getX() : pos.getZ()!=pivot.getZ();
        var inward=first ? left.getOpposite() : left;
        var root=depth<0 ? front : front.getOpposite();
        int x=inward.getStepX(), z=inward.getStepZ();
        int trim=row==0 ? 0 : row==1 ? 3 : 10;
        return box(x>0 ? 9 : Math.max(0,root.getStepX())*trim,0,z>0 ? 9 : Math.max(0,root.getStepZ())*trim,
                x<0 ? 7 : 16+Math.min(0,root.getStepX())*trim,row==2 ? 9 : 16,z<0 ? 7 : 16+Math.min(0,root.getStepZ())*trim);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state,
            net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
        if (level.getBlockEntity(pos) instanceof FormedPartBlockEntity part) {
            var body=IndustrialBody.shape(part);
            if (body!=null) return body;
            var hatch=VehicleHatch.shape(part);
            if (hatch!=null) return hatch;
            var fin=finShape(part,pos);
            if (fin!=null) return fin;
            if (part.port() != null && part.port().type() == IndustrialPort.Type.ITEM) return box(0, 0, 0, 16, 2, 16);
            // Extend each inner sill one cell inwards. The 2x2 deck needs no additional build material.
            if (pos.getY() == part.masterPos().getY()+1) {
                var master = part.master();
                if (SpacecraftMultiblock.formedVehicle(master) == IAMultiblocks.SPACECRAFT) {
                    var data = master.getPersistentData();
                    BlockPos a = BlockPos.of(data.getLong("CabinMin")), b = BlockPos.of(data.getLong("CabinMax"));
                    if (pos.getX() >= Math.min(a.getX(),b.getX()) && pos.getX() <= Math.max(a.getX(),b.getX())) {
                        if (pos.getZ() == Math.min(a.getZ(),b.getZ())-1) return DECK_SOUTH;
                        if (pos.getZ() == Math.max(a.getZ(),b.getZ())+1) return DECK_NORTH;
                    }
                }
            }
        }
        return super.getCollisionShape(state, level, pos, context);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.Entity entity) {
        if (entity instanceof net.minecraft.world.entity.item.ItemEntity item
                && level.getBlockEntity(pos) instanceof FormedPartBlockEntity part) IndustrialAutomation.receiveItem(part, item);
        super.entityInside(state, level, pos, entity);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof FormedPartBlockEntity part)) return InteractionResult.PASS;
        if (part.port() != null && part.port().type() == IndustrialPort.Type.HATCH) {
            if (!level.isClientSide) VehicleHatch.toggle(part.master(), player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return interact(level, pos, player);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                               Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.getBlockEntity(pos) instanceof FormedPartBlockEntity part) {
            if (stack.is(IETags.screwdrivers) && part.port() != null && part.port().type() == IndustrialPort.Type.REDSTONE) {
                var master = part.master();
                if (master != null && master.kind().industrial() && player.mayBuild()
                        && !player.isSpectator() && level.mayInteract(player, pos)) {
                    if (!level.isClientSide) {
                        master.invertRedstone();
                        player.displayClientMessage(Component.translatable("chat.immersiveengineering.info.rsControl."
                                + (master.inverted() ? "invertedOn" : "invertedOff")), true);
                    }
                    return ItemInteractionResult.sidedSuccess(level.isClientSide);
                }
            }
            if (stack.getItem() instanceof BlockItem && part.port() != null && part.port().face() == hit.getDirection()
                    && (part.port().type() == IndustrialPort.Type.ENERGY || part.port().type() == IndustrialPort.Type.REDSTONE
                    || IAMultiblocks.formedTemplate(part.master()) instanceof WorkshopMultiblock))
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            var handler=part.manualFluid(hit.getDirection());
            var filled=com.immersiveaeronautics.fluid.BucketInteraction.interact(level,player,hand,stack,handler);
            if(filled!=null){
                var master=part.master();
                if(master!=null && filled==ItemInteractionResult.SUCCESS) master.fluidChanged(player,handler);
                return filled;
            }
        }
        if (!level.isClientSide && net.neoforged.neoforge.fluids.FluidUtil.interactWithFluidHandler(
                player, hand, level, pos, hit.getDirection())) {
            if(level.getBlockEntity(pos) instanceof FormedPartBlockEntity part && part.master()!=null)
                part.master().fluidChanged(player,part.manualFluid(hit.getDirection()));
            return ItemInteractionResult.CONSUME;
        }
        return interact(level, pos, player)==InteractionResult.PASS
                ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
                : ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    private InteractionResult interact(Level level, BlockPos pos, Player player) {
        if (!(level.getBlockEntity(pos) instanceof FormedPartBlockEntity part)) return InteractionResult.PASS;
        var vehicle = SpacecraftMultiblock.formedVehicle(part.master());
        if (vehicle == IAMultiblocks.SPACECRAFT && SpacecraftMultiblock.isCargoCrate(part.originalState())) {
            if (!level.isClientSide) part.master().openCargo(player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (vehicle != null && vehicle.hasCabin() && part.port()==null)
            return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        return MachineBlock.open(level,part.masterPos(),player,part.port());
    }
}
