package com.immersiveaeronautics.multiblock;

import com.immersiveaeronautics.machine.MachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/** Persistent, inventory-free proxy. All storage remains in the single master. */
public final class FormedPartBlockEntity extends BlockEntity implements blusunrize.immersiveengineering.common.blocks.IEBlockInterfaces.IBlockOverlayText {
    @Override public net.minecraft.network.chat.Component[] getOverlayText(BlockState state,
            net.minecraft.world.entity.player.Player player,net.minecraft.world.phys.HitResult hit,boolean hammer){
        if(!(hit instanceof net.minecraft.world.phys.BlockHitResult block) || port==null)return null;
        if(hammer && (block.getDirection()==port.face() || port.type()==IndustrialPort.Type.ITEM && block.getDirection()==Direction.UP)
                && IAMultiblocks.formedTemplate(master()) instanceof WorkshopMultiblock) {
            var label = switch(port.type()) {
                case ITEM -> "item_"+port.role();
                case ENERGY -> "energy_input";
                case REDSTONE -> "redstone";
                default -> null;
            };
            if(label!=null)return new Component[]{Component.translatable("port.immersive_aeronautics."+label)};
        }
        if(!exposes(IndustrialPort.Type.FLUID,block.getDirection()))return null;
        if(!MachineBlockEntity.showsFluidOverlay(player))return null;
        return MachineBlockEntity.fluidLines(manualFluid(block.getDirection()));
    }
    private BlockPos masterPos = BlockPos.ZERO;
    private BlockState originalState = Blocks.AIR.defaultBlockState();
    private CompoundTag originalBlockEntity = new CompoundTag();
    private IndustrialPort port;
    int transferCursor;
    public static final int TRANSIT_TICKS = 7;
    private ItemStack inTransit = ItemStack.EMPTY;
    private long transferTime = -TRANSIT_TICKS;

    public void tickServer() { IndustrialAutomation.tick(this); }

    public FormedPartBlockEntity(BlockPos pos, BlockState state) {
        super(IAMultiblocks.PART_ENTITY.get(), pos, state);
    }

    public void configure(BlockPos master, BlockState original, CompoundTag originalEntity, IndustrialPort port) {
        this.masterPos = master.immutable();
        this.originalState = original;
        this.originalBlockEntity = originalEntity.copy();
        this.port = port;
        setChanged();
    }

    public BlockPos masterPos() { return masterPos; }
    public BlockState originalState() { return originalState; }
    public IndustrialPort port() {
        return port!=null && port.type()==IndustrialPort.Type.FLUID ? resolvedPort(master()) : port;
    }
    private IndustrialPort resolvedPort(MachineBlockEntity master) {
        if(master==null || master.kind()!=com.immersiveaeronautics.machine.MachineKind.REACTOR) return port;
        String role=port.face()==IndustrialMultiblock.worldFace(master,master.reactorOutlet())?"output":"input";
        return port.role().equals(role)?port:new IndustrialPort(port.type(),role,port.face());
    }

    public MachineBlockEntity master() {
        if (level == null || !level.hasChunkAt(masterPos)) return null;
        return level.getBlockEntity(masterPos) instanceof MachineBlockEntity machine
                && IAMultiblocks.isFormedMaster(level, masterPos) ? machine : null;
    }

    private boolean exposes(IndustrialPort.Type type, Direction face) {
        return port != null && port.type() == type && face == port.face();
    }

    public IFluidHandler manualFluid(Direction face) {
        MachineBlockEntity master = master();
        return master != null && exposes(IndustrialPort.Type.FLUID, face) ? master.manualPort(resolvedPort(master).role()) : null;
    }

    public IFluidHandler fluid(Direction face) {
        MachineBlockEntity master = master();
        if(master==null || !exposes(IndustrialPort.Type.FLUID,face)) return null;
        var role=resolvedPort(master).role();
        // A pipe can retain an old handler until its next neighbor update.
        return master.fluidPort(role,false,()->!isRemoved() && master()==master && resolvedPort(master).role().equals(role));
    }

    public IItemHandler items(Direction face) {
        if (!exposes(IndustrialPort.Type.ITEM, face)) return null;
        MachineBlockEntity master = master();
        if (master == null) return null;
        var handler = master.itemPort(port.role());
        return handler != null && IAMultiblocks.formedTemplate(master) instanceof WorkshopMultiblock
                ? new Belt(handler) : handler;
    }

    // Observe the real capability, including pipes that pull instead of receiving a push.
    private final class Belt implements IItemHandler {
        private final IItemHandler storage;
        Belt(IItemHandler storage) { this.storage = storage; }
        @Override public int getSlots() { return storage.getSlots(); }
        @Override public int getSlotLimit(int slot) { return storage.getSlotLimit(slot); }
        @Override public ItemStack getStackInSlot(int slot) { return storage.getStackInSlot(slot); }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return storage.isItemValid(slot,stack); }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            var remainder = storage.insertItem(slot,stack,simulate);
            if (!simulate && remainder.getCount()<stack.getCount()) showTransfer(stack);
            return remainder;
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            var result = storage.extractItem(slot,amount,simulate);
            if (!simulate && !result.isEmpty()) showTransfer(result);
            return result;
        }
    }

    private void showTransfer(ItemStack stack) {
        if (level==null || level.isClientSide || !transitItem().isEmpty()) return;
        transferTime = level.getGameTime();
        inTransit = stack.copyWithCount(1);
        level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }

    public ItemStack transitItem() {
        if (level==null) return ItemStack.EMPTY;
        long age = level.getGameTime()-transferTime;
        return age>=0 && age<TRANSIT_TICKS ? inTransit : ItemStack.EMPTY;
    }

    public float transitProgress(float partialTick) {
        return level==null ? 0 : Math.clamp((level.getGameTime()-transferTime+partialTick)/TRANSIT_TICKS,0,1);
    }

    public IEnergyStorage energy(Direction face) {
        MachineBlockEntity master = master();
        return master != null && exposes(IndustrialPort.Type.ENERGY, face) ? master.energyPort() : null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("Master", masterPos.asLong());
        tag.putInt("TransferCursor", transferCursor);
        tag.put("OriginalState", NbtUtils.writeBlockState(originalState));
        tag.put("OriginalBlockEntity", originalBlockEntity.copy());
        if (port != null) {
            tag.putString("PortType", port.type().name());
            tag.putString("PortRole", port.role());
            tag.putString("PortFace", port.face().getName());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        masterPos = BlockPos.of(tag.getLong("Master"));
        transferCursor = tag.getInt("TransferCursor");
        inTransit = ItemStack.parseOptional(registries,tag.getCompound("TransitItem"));
        transferTime = tag.getLong("TransitTime");
        originalState = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag.getCompound("OriginalState"));
        originalBlockEntity = tag.getCompound("OriginalBlockEntity").copy();
        port = null;
        if (tag.contains("PortType")) {
            try {
                Direction face = Direction.byName(tag.getString("PortFace"));
                if (face != null) port = new IndustrialPort(IndustrialPort.Type.valueOf(tag.getString("PortType")),
                        tag.getString("PortRole"), face);
            } catch (IllegalArgumentException ignored) {
                // Unknown future port kinds stay closed rather than exposing arbitrary storage.
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        // Visual feedback only. Never persist a second copy in the chunk or dismantling snapshot.
        var tag = saveWithoutMetadata(registries);
        if (!transitItem().isEmpty()) {
            tag.put("TransitItem",inTransit.save(registries));
            tag.putLong("TransitTime",transferTime);
        }
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
