package com.immersiveaeronautics.multiblock;

import blusunrize.immersiveengineering.api.tool.conveyor.ConveyorHandler;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

/** Pushes into IE pipes/inventories and bridges the reactor's original belt positions. */
final class IndustrialAutomation {
    private IndustrialAutomation() {}

    static void tick(FormedPartBlockEntity part) {
        Level level = part.getLevel();
        IndustrialPort port = part.port();
        if (level == null || level.isClientSide || port == null
                || Math.floorMod(level.getGameTime() + part.getBlockPos().asLong(), 5) != 0) return;
        MachineBlockEntity master = part.master();
        if (master == null) return;
        BlockPos neighbor = part.getBlockPos().relative(port.face());
        if (!level.hasChunkAt(neighbor)) return;
        if (port.type() == IndustrialPort.Type.FLUID && (port.role().equals("output")
                || port.role().equals("return"))) {
            IFluidHandler source = master.fluidPort(port.role());
            IFluidHandler target = level.getCapability(Capabilities.FluidHandler.BLOCK, neighbor, port.face().getOpposite());
            if (source != null && target != null) pushFluid(source, target, part);
        } else if (port.type() == IndustrialPort.Type.ITEM && port.role().equals("output")) {
            IItemHandler source = part.items(port.face());
            if (source == null || source.getSlots() == 0) return;
            IItemHandler target = level.getCapability(Capabilities.ItemHandler.BLOCK, neighbor, port.face().getOpposite());
            boolean belt = level.getBlockEntity(neighbor) instanceof ConveyorHandler.IConveyorBlockEntity<?> conveyor
                    && conveyor.getConveyorInstance() != null && conveyor.getConveyorInstance().getFacing() == port.face();
            pushItems(source, target, belt, level, neighbor, port.face(), part);
        }
    }

    private static void pushFluid(IFluidHandler source, IFluidHandler target, FormedPartBlockEntity part) {
        int tanks = source.getTanks();
        if (tanks == 0) return;
        int start = Math.floorMod(part.transferCursor++, tanks);
        for (int offset = 0; offset < tanks; offset++) {
            FluidStack stack = source.getFluidInTank((start + offset) % tanks);
            if (stack.isEmpty()) continue;
            FluidStack available = source.drain(stack.copyWithAmount(Math.min(1000, stack.getAmount())), SIMULATE);
            if (available.isEmpty()) continue;
            int accepted = target.fill(available, SIMULATE);
            if (accepted <= 0) continue;
            FluidStack drained = source.drain(available.copyWithAmount(Math.min(accepted, available.getAmount())), EXECUTE);
            if (!drained.isEmpty()) target.fill(drained, EXECUTE);
            part.setChanged();
            return;
        }
    }

    private static void pushItems(IItemHandler source, IItemHandler target, boolean belt, Level level,
                                  BlockPos neighbor, Direction face, FormedPartBlockEntity part) {
        int slots = source.getSlots(), start = Math.floorMod(part.transferCursor++, slots);
        for (int offset = 0; offset < slots; offset++) {
            int slot = (start + offset) % slots;
            ItemStack offered = source.extractItem(slot, 16, true);
            if (offered.isEmpty()) continue;
            if (target != null) {
                ItemStack remainder = ItemHandlerHelper.insertItem(target, offered, true);
                int accepted = offered.getCount() - remainder.getCount();
                if (accepted <= 0) continue;
                ItemStack extracted = source.extractItem(slot, accepted, false);
                if (!extracted.isEmpty()) ItemHandlerHelper.insertItem(target, extracted, false);
            } else if (belt && level.getEntitiesOfClass(ItemEntity.class, new AABB(neighbor)).size() < 4) {
                ItemEntity entity = new ItemEntity(level, neighbor.getX() + .5, neighbor.getY() + .25,
                        neighbor.getZ() + .5, offered.copy());
                entity.setDeltaMovement(face.getStepX() * .1, 0, face.getStepZ() * .1);
                entity.setDefaultPickUpDelay();
                if (!level.addFreshEntity(entity)) return;
                ItemStack extracted = source.extractItem(slot, offered.getCount(), false);
                if (extracted.isEmpty()) entity.discard();
                else entity.setItem(extracted);
            } else continue;
            part.setChanged();
            return;
        }
    }

    static void receiveItem(FormedPartBlockEntity part, ItemEntity entity) {
        if (part.getLevel() == null || part.getLevel().isClientSide || !entity.isAlive() || part.port() == null
                || part.port().type() != IndustrialPort.Type.ITEM || !part.port().role().equals("input")) return;
        IItemHandler target = part.items(part.port().face());
        if (target == null) return;
        ItemStack remaining = ItemHandlerHelper.insertItem(target, entity.getItem(), false);
        if (remaining.isEmpty()) entity.discard();
        else entity.setItem(remaining);
    }
}
