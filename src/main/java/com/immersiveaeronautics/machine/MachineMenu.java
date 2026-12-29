package com.immersiveaeronautics.machine;

import com.immersiveaeronautics.flight.FlightEntity;
import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.DataSlot;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

/** Only expose slots backed by the formed machine’s physical ports. */
public final class MachineMenu extends AbstractContainerMenu {
    public static final int INVENTORY_HEIGHT=89;
    public static final int POWER=0, INTAKE=1, RECIPE_LOCK=4;
    public final MachineBlockEntity machine;
    private int machineSlots;
    public int machineSlots(){return machineSlots;}
    public int width(){return machine.settler()!=null || machine.kind()==MachineKind.BREEDER?242:machine.kind()==MachineKind.SPACECRAFT?226:176;}
    public int panelHeight(){
        return switch(machine.kind()){
            case SPACECRAFT -> 144;
            case REACTOR -> 90;
            case SETTLER -> 142;
            case BREEDER -> 132;
            case HEAT_EXCHANGER -> 94;
            default -> 77;
        };
    }
    public int height(){return panelHeight()+(machine.kind().industrial()?INVENTORY_HEIGHT:0);}
    // The action bar sits behind this screen. Keep server rejections visible on the console too.
    private static final List<String> ERRORS=List.of("","pilot","blocked","legacy","close","locked",
            "empty","incomplete","overhead","side_blocked","side_pair","spawn");
    private final DataSlot refusal=DataSlot.standalone();
    private long clearAt;
    public String refusal() {
        int code=refusal.get();
        return code>0 && code<ERRORS.size()?ERRORS.get(code):"";
    }
    public void showRefusal(String reason) {
        if(machine.kind()!=MachineKind.SPACECRAFT)return;
        refusal.set(Math.max(0,ERRORS.indexOf(reason)));
        clearAt=machine.getLevel().getGameTime()+60;
    }
    @Override public void broadcastChanges() {
        if(refusal.get()!=0 && !machine.getLevel().isClientSide && machine.getLevel().getGameTime()>=clearAt)
            refusal.set(0);
        super.broadcastChanges();
    }

    public static boolean accessible(MachineBlockEntity machine, Player player) {
        if (!machine.isFormed() || machine.isRemoved() || player.level()!=machine.getLevel()) return false;
        return switch (machine.kind()) {
            case TANK -> false;
            case SPACECRAFT -> IAMultiblocks.formedTemplate(machine)==IAMultiblocks.SPACECRAFT
                    && player instanceof ServerPlayer pilot && FlightEntity.isPilot(machine,pilot);
            default -> true;
        };
    }

    public MachineMenu(int id,Inventory inventory,BlockPos pos) {
        this(id,inventory,(MachineBlockEntity)inventory.player.level().getBlockEntity(pos));
    }

    public MachineMenu(int id,Inventory inventory,MachineBlockEntity machine) {
        super(IAContent.MACHINE_MENU.get(),id);
        this.machine=machine;
        if(machine.kind()==MachineKind.SPACECRAFT)addDataSlot(refusal);
        if (!machine.kind().industrial()) return;
        if(machine.kind()==MachineKind.BREEDER){
            addMachineSlot(0,14,22);
            addMachineSlot(1,44,22);
            addMachineSlot(2,79,22);
            for(int i=0;i<3;i++)addMachineSlot(4+i,137+i*19,22);
        }else if(machine.kind().textile()){
            if(machine.kind()==MachineKind.LOOM)
                for(int slot=0;slot<3;slot++)addMachineSlot(slot,21,10+20*slot);
            addMachineSlot(4,117,30);
        }else if(machine.kind().hasItemSlots()){
            int[] x={9,27,45,71,97,115,133};
            for(int slot=0;slot<x.length;slot++)addMachineSlot(slot,x[slot],62);
        }
        machineSlots=slots.size();
        int trayLeft=(width()-176)/2+8;
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)
            addSlot(new Slot(inventory,col+row*9+9,trayLeft+col*18,panelHeight()+8+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(inventory,col,trayLeft+col*18,panelHeight()+66));
    }

    private void addMachineSlot(int index,int x,int y){
        addSlot(new SlotItemHandler(machine.inventory(),index,x,y) {
            @Override public boolean mayPlace(ItemStack stack) {return (index<4 || machine.kind()==MachineKind.BREEDER) && super.mayPlace(stack);}
            @Override public boolean mayPickup(Player player) {return machine.canTakeItem(index);}
        });
    }

    @Override public void clicked(int slot, int button, net.minecraft.world.inventory.ClickType action, Player player) {
        if (machine.kind() != MachineKind.BREEDER || !(player instanceof ServerPlayer)) {
            super.clicked(slot, button, action, player);
            return;
        }
        var beforeA = BreedingVat.parent(getSlot(0).getItem());
        var beforeB = BreedingVat.parent(getSlot(1).getItem());
        super.clicked(slot, button, action, player);
        if (beforeA != BreedingVat.parent(getSlot(0).getItem()) || beforeB != BreedingVat.parent(getSlot(1).getItem()))
            machine.rememberBreeder(player);
    }

    @Override public boolean stillValid(Player player) {
        return accessible(machine,player) && machine.getBlockPos().closerToCenterThan(player.position(),16);
    }

    @Override public boolean clickMenuButton(Player player,int id) {
        if (player.isSpectator() || player.level().isClientSide || !stillValid(player)) return false;
        if(machine.kind()==MachineKind.SPACECRAFT) {
            refusal.set(0);
            if(id>=FlightEntity.TRIAL && id<=FlightEntity.HOME)
                return FlightEntity.depart(machine,(ServerPlayer)player,id);
            if(id!=POWER || player.level().dimension()==LunarRoutes.MOON) return false;
        }
        if(machine.settler()!=null) return machine.adjustSettler(id);
        if(id==RECIPE_LOCK)return machine.cycleRecipeLock();
        boolean allowed=switch(id) {
            case POWER -> machine.kind()==MachineKind.SPACECRAFT;
            case INTAKE -> machine.kind()==MachineKind.COMPRESSOR;
            default -> false;
        };
        if(allowed) machine.button(id);
        return allowed;
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (index<0 || index>=slots.size()) return ItemStack.EMPTY;
        Slot slot=slots.get(index);
        if(!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack stack=slot.getItem(),copy=stack.copy();
        if(machineSlots==0) {
            if(index<27 ? !moveItemStackTo(stack,27,36,false) : !moveItemStackTo(stack,0,27,false))
                return ItemStack.EMPTY;
        } else if(index<machineSlots) {
            if(!moveItemStackTo(stack,machineSlots,slots.size(),true)) return ItemStack.EMPTY;
        } else if (machine.kind()==MachineKind.SPINNER) {
            return ItemStack.EMPTY;
        } else if(machine.kind()==MachineKind.BREEDER && com.immersiveaeronautics.genetics.GermplasmArchive.isCrate(stack)) {
            if(!moveItemStackTo(stack,3,6,false))return ItemStack.EMPTY;
        } else if(machine.kind()==MachineKind.LOOM || machine.kind()==MachineKind.BREEDER){
            // Vanilla's merge pass skips mayPlace for occupied slots, including old
            // materials left behind when the operator selected a different recipe.
            var remaining=net.neoforged.neoforge.items.ItemHandlerHelper.insertItem(machine.itemPort("input"),stack.copy(),false);
            if(remaining.getCount()==stack.getCount())return ItemStack.EMPTY;
            stack.setCount(remaining.getCount());
        } else if(machine.kind()==MachineKind.REACTOR && stack.is(IAContent.FILTER.get())) {
            int target=machine.inventory().getStackInSlot(FilterBatch.MOUNT).isEmpty()?FilterBatch.MOUNT:FilterBatch.SPARE;
            if(!moveItemStackTo(stack,target,target+1,false))return ItemStack.EMPTY;
        } else if (machine.kind()==MachineKind.REACTOR && machine.isCatalyst(stack)) {
            if(!moveItemStackTo(stack,3,4,false)) return ItemStack.EMPTY;
        } else if(!moveItemStackTo(stack,0,3,false)) return ItemStack.EMPTY;
        if(stack.isEmpty())slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return copy;
    }
}
