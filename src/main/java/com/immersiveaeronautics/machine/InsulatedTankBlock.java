package com.immersiveaeronautics.machine;

import blusunrize.immersiveengineering.api.IEEnums.IOSideConfig;
import com.immersiveaeronautics.fluid.BucketInteraction;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IADataComponents;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import java.util.List;

/** Barrel-style connections. The two end caps are configurable and lateral pipes remain passive. */
public final class InsulatedTankBlock extends MachineBlock {
    enum Mode implements net.minecraft.util.StringRepresentable {
        INPUT(IOSideConfig.INPUT), OUTPUT(IOSideConfig.OUTPUT), OVERFLOW(IOSideConfig.NONE), NONE(IOSideConfig.NONE);

        final IOSideConfig connection;
        Mode(IOSideConfig connection){this.connection=connection;}
        @Override public String getSerializedName(){return name().toLowerCase(java.util.Locale.ROOT);}
    }

    static final EnumProperty<Mode> TOP=EnumProperty.create("top",Mode.class);
    static final EnumProperty<Mode> BOTTOM=EnumProperty.create("bottom",Mode.class);
    public InsulatedTankBlock(Properties properties){
        super(MachineKind.TANK,properties);
        registerDefaultState(defaultBlockState().setValue(TOP,Mode.INPUT).setValue(BOTTOM,Mode.OUTPUT));
    }
    @Override protected MapCodec<InsulatedTankBlock> codec(){return simpleCodec(InsulatedTankBlock::new);}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){
        super.createBlockStateDefinition(builder);
        builder.add(TOP,BOTTOM);
    }
    static EnumProperty<Mode> cap(Direction side){return side==Direction.UP?TOP:BOTTOM;}

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                          Player player, BlockHitResult hit) {
        var chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (player.isShiftKeyDown() && player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty()
                && chest.is(IAContent.SPACE_SUIT.get())
                && level.getBlockEntity(pos) instanceof MachineBlockEntity tank) {
            // The tank syncs dirty fluid on its next tick. Keep the chest readout on screen.
            BucketInteraction.refillOxygen(level, player, chest, tank.directFluidPort(null));
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useWithoutItem(state, level, pos, player, hit);
    }

    @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder params){
        var drops=super.getDrops(state,params);
        if(params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MachineBlockEntity m && !m.inputTank(0).isEmpty()){
            for(var stack:drops)if(stack.is(asItem())){
                stack.set(IADataComponents.TANK_CONTENTS.get(),SimpleFluidContent.copyOf(m.inputTank(0).getFluid()));
                break;
            }
        }
        return drops;
    }
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack){
        super.setPlacedBy(level,pos,state,placer,stack);
        var stored=stack.get(IADataComponents.TANK_CONTENTS.get());
        if(!level.isClientSide && stored!=null && level.getBlockEntity(pos) instanceof MachineBlockEntity m){
            m.inputTank(0).setFluid(stored.copy());
            m.sync();
        }
    }
}
