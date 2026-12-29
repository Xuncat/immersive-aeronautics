package com.immersiveaeronautics.machine;

import com.immersiveaeronautics.fluid.*;
import com.immersiveaeronautics.genetics.CropDiscoveries;
import com.immersiveaeronautics.genetics.GermplasmArchive;
import com.immersiveaeronautics.genetics.Genome;
import com.immersiveaeronautics.excavator.Separation;
import com.immersiveaeronautics.excavator.FilterItem;
import com.immersiveaeronautics.flight.LunarRoutes;
import blusunrize.immersiveengineering.api.IEEnums.IOSideConfig;
import blusunrize.immersiveengineering.common.blocks.IEBlockInterfaces;
import net.minecraft.world.phys.HitResult;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.recipe.FactoryRecipe;
import com.immersiveaeronautics.recipe.AirProcessing;
import com.immersiveaeronautics.registry.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import com.immersiveaeronautics.flight.CabinSeat;
import com.immersiveaeronautics.flight.FlightEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.*;
import java.util.*;
import net.minecraft.world.item.crafting.RecipeHolder;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

/** The settler has a dedicated return tank for its current lot. Other inputs settle on completion. */
public final class MachineBlockEntity extends BlockEntity implements MenuProvider, IEBlockInterfaces.IBlockOverlayText, IEBlockInterfaces.IConfigurableSides {
    public static final int CAPACITY=8000, BARREL_CAPACITY=12000;
    private static final int COOLANT_PER_BATCH=100;
    private final ThermalFluidTank[] input=tanks(3), output=tanks(4);
    private final ThermalFluidTank coolant=new ThermalFluidTank(CAPACITY,this::markFluidDirty), returned=new ThermalFluidTank(
            kind()==MachineKind.SETTLER ? Separation.LOT : CAPACITY,this::markFluidDirty);
    private final MachineEnergy energy=new MachineEnergy();
    private final MixerSettler settler=kind()==MachineKind.SETTLER?new MixerSettler():null;
    public MixerSettler settler(){return settler;}
    boolean adjustSettler(int id) {
        if (settler==null || progress>0 && isRunning() || !settler.configure(id)) return false;
        progress=0;
        setChanged();
        sync();
        return true;
    }
    private UUID breeder;
    void rememberBreeder(Player player) {
        if (player instanceof ServerPlayer && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer)
                && !player.isSpectator() && !inventory.getStackInSlot(0).isEmpty() && !inventory.getStackInSlot(1).isEmpty()) {
            breeder = player.getUUID();
            setChanged();
        }
    }

    void discovery(Genome child) {
        if (breeder != null && child.expressed() != Genome.Mineral.NONE
                && level instanceof ServerLevel server)
            CropDiscoveries.earn(server.getServer(), breeder, child.expressed());
    }

    private final ItemStackHandler inventory=new ItemStackHandler(7) {
        @Override protected void onContentsChanged(int slot) {
            if (slot<4) feedChanged=true;
            if (kind()==MachineKind.BREEDER && slot<2) { progress=0; breeder=null; }
            setChanged();
        }
        @Override public boolean isItemValid(int slot,ItemStack stack) {
            if (kind()==MachineKind.BREEDER) return BreedingVat.accepts(this,slot,stack);
            if (kind()==MachineKind.SPINNER) return false;
            if (kind()==MachineKind.LOOM) return slot<3 && acceptsThread(slot,stack);
            if(kind()==MachineKind.REACTOR && stack.getItem() instanceof FilterItem){
                if(!corrosionResistant || !stack.is(IAContent.FILTER.get()))return false;
                if(slot!=FilterBatch.MOUNT && !(slot==FilterBatch.SPARE && FilterItem.clean(stack)))return false;
                return recipeLock.isEmpty() || recipeChoices().stream().anyMatch(h->h.value().acceptsCatalyst(stack));
            }
            // Leave room for maintenance even if a dust conveyor runs faster than the reactor.
            if(kind()==MachineKind.REACTOR && slot==FilterBatch.SPARE){
                var locked=lockedRecipe();
                if(getStackInSlot(FilterBatch.MOUNT).getItem() instanceof FilterItem
                        || (locked!=null && locked.usesFilter()))return false;
            }
            if(kind()==MachineKind.REACTOR && !recipeLock.isEmpty())
                return recipeChoices().stream().anyMatch(h->slot==3 ? h.value().acceptsCatalyst(stack)
                        : slot<3 && h.value().items().stream().anyMatch(spec->spec.accepts(stack)));
            return slot<4 && (slot!=3 || isCatalyst(stack));
        }
        @Override public int getSlotLimit(int slot) {
            if (kind()==MachineKind.BREEDER) return slot==2?64:1;
            return slot==3?1:64;
        }
    };
    private final IItemHandler itemInput=new IItemHandler() {
        public int getSlots(){return kind()==MachineKind.LOOM || kind()==MachineKind.BREEDER?3:4;} public ItemStack getStackInSlot(int slot){return enabled()?inventory.getStackInSlot(slot):ItemStack.EMPTY;}
        public int getSlotLimit(int slot){return inventory.getSlotLimit(slot);} public boolean isItemValid(int slot,ItemStack stack){return enabled() && inventory.isItemValid(slot,stack);}
        public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
            if(!enabled())return stack;
            if(kind()==MachineKind.REACTOR && stack.is(IAContent.FILTER.get())){
                int target=inventory.getStackInSlot(FilterBatch.MOUNT).isEmpty()?FilterBatch.MOUNT:FilterBatch.SPARE;
                return inventory.insertItem(target,stack,simulate);
            }
            // A recognized catalyst is routed to its dedicated, nonconsumable slot.
            if(kind()==MachineKind.REACTOR && isCatalyst(stack)) return inventory.insertItem(3,stack,simulate);
            return slot<3?inventory.insertItem(slot,stack,simulate):stack;
        }
        // Only players can withdraw inputs during maintenance.
        public ItemStack extractItem(int slot,int amount,boolean simulate){return ItemStack.EMPTY;}
    };
    private final IItemHandler itemOutput=new IItemHandler() {
        public int getSlots(){return kind().textile()?1:3;} public ItemStack getStackInSlot(int slot){
            if (!enabled()) return ItemStack.EMPTY;
            var stack = inventory.getStackInSlot(slot+4);
            return kind() == MachineKind.BREEDER && GermplasmArchive.isCrate(stack) ? ItemStack.EMPTY : stack;
        }
        public int getSlotLimit(int slot){return inventory.getSlotLimit(slot+4);} public boolean isItemValid(int slot,ItemStack stack){return false;}
        public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){return stack;}
        public ItemStack extractItem(int slot,int amount,boolean simulate){return getStackInSlot(slot).isEmpty()?ItemStack.EMPTY:inventory.extractItem(slot+4,amount,simulate);}
    };
    private boolean formed, corrosionResistant, running=true, ambientIntake;
    private String status="unformed";
    private boolean inverted, powered, migrateStopped;
    private boolean feedChanged;
    private RecipeHolder<FactoryRecipe> activeHolder;
    private FactoryRecipe active;
    private int progress, requiredEnergy;
    private long lastSync;
    private long sampledAt;
    private int driveTicks;
    private boolean lastWorking;
    /** Interpolate only between paid work updates, never through a paused batch. */
    public float driveTicks(float partialTick){
        return driveTicks + workTicks(partialTick) - progress;
    }
    public float workTicks(float partialTick){
        if(level==null || !level.isClientSide || !status.equals("working") || !isRunning())return progress;
        return Math.min(duration(),progress+Math.clamp(level.getGameTime()-sampledAt+partialTick,0f,10f));
    }
    public MachineBlockEntity(BlockPos pos,BlockState state){super(IAContent.MACHINE_ENTITY.get(),pos,state);}
    private ThermalFluidTank[] tanks(int count){
        int capacity=switch(kind()){
            case TANK -> BARREL_CAPACITY;
            case REACTOR -> 16000;
            default -> CAPACITY;
        };
        var result=new ThermalFluidTank[count];
        Arrays.setAll(result,i->new ThermalFluidTank(capacity,this::markFluidDirty));
        return result;
    }
    public MachineKind kind(){return ((MachineBlock)getBlockState().getBlock()).kind();}
    public void setFormed(boolean value,boolean resistant){
        formed=value;
        corrosionResistant=resistant;
        if(value) configureVehicleTanks(getPersistentData());
        setChanged();
        if(level!=null) level.invalidateCapabilities(worldPosition);
    }
    private void configureVehicleTanks(CompoundTag data){
        if(kind()!=MachineKind.SPACECRAFT) return;
        boolean side=data.getCompound("IAFormation").getString("Template").equals(IAMultiblocks.BOOSTER.getUniqueName().toString());
        int capacity=side ? com.immersiveaeronautics.IAConfig.SIDE_CAPACITY : com.immersiveaeronautics.IAConfig.MAIN_CAPACITY;
        for(int i=0;i<2;i++) if(input[i].getCapacity()!=capacity) {
            var tank=new ThermalFluidTank(capacity,this::markFluidDirty);
            tank.setFluid(input[i].getFluid());
            input[i]=tank;
        }
    }
    public boolean isFormed(){return formed;}
    /** Vehicles have an onboard switch. Industrial equipment has only a redstone polarity. */
    public void setRunning(boolean value){
        if(kind().industrial()) return;
        running=value;
        setChanged();
        sync();
    }
    /** Stored in template coordinates so rotations and mirrors use the same model. */
    public Direction reactorOutlet(){
        var face=Direction.byName(getPersistentData().getString("ReactorOutlet"));
        return face!=null && face.getAxis().isHorizontal()?face:Direction.EAST;
    }
    public boolean moveOutlet(Direction face){
        if(kind()!=MachineKind.REACTOR || !formed || !face.getAxis().isHorizontal() || active!=null
                || hasProcessContents() || Arrays.stream(output).anyMatch(t->!t.isEmpty())) return false;
        getPersistentData().putString("ReactorOutlet",face.getName());
        setChanged();
        sync();
        return true;
    }
    public boolean inverted(){return inverted;}
    public boolean powered(){
        return level==null || level.isClientSide ? powered : IAMultiblocks.hasRedstoneSignal(level,worldPosition);
    }
    public boolean isRunning(){
        return kind().industrial() ? formed && !migrateStopped && powered()==inverted : running;
    }
    public void invertRedstone(){
        if(!kind().industrial() || !formed || level==null || level.isClientSide) return;
        powered=powered();
        inverted=migrateStopped ? powered : !inverted;
        migrateStopped=false;
        setChanged();
        updateSignal();
        sync();
    }
    public ItemStackHandler inventory(){return inventory;}
    public boolean canTakeItem(int slot){
        if(kind()==MachineKind.BREEDER && progress==0) return true;
        return slot>=4 || !isRunning() || (slot==FilterBatch.MOUNT
                && inventory.getStackInSlot(slot).is(IAContent.BROKEN_FILTER.get()));
    }
    public ThermalFluidTank inputTank(int i){return input[i];}
    public ThermalFluidTank outputTank(int i){return output[i];}
    public ThermalFluidTank coolantTank(){return coolant;}
    public ThermalFluidTank returnTank(){return returned;}
    public int progress(){return progress;}
    public int duration(){
        if(kind()==MachineKind.BREEDER)return BreedingVat.TICKS;
        if(settler==null)return active==null?0:active.time();
        var plan=settler.preview(settler.charge(this));
        return plan==null?0:plan.ticks() + (returned.isEmpty()?0:progress/Separation.TICKS*Separation.TICKS);
    }
    public String status(){return status;}
    private static Component hint(String key,Object... args) {
        return Component.translatable("status.immersive_aeronautics."+key,args);
    }
    public Component statusMessage(){
        if(status.equals("recipe")){
            var suggestion=reactionHint();
            if(!suggestion.isEmpty())return suggestion.getFirst();
        }
        if(status.equals("prime")){
            int gap=Math.max(0,300-coolant.getFluidAmount());
            if(!coolant.isEmpty())return hint("missing_fluid",coolant.getFluid().getHoverName(),gap);
            return hint(active!=null && active.needsCompound()?"prime_compound":"prime",gap);
        }
        if(status.equals("cold")){
            if(!coolant.isEmpty() && !acceptsExchangerCoolant(coolant.getFluid())) return hint("cold_invalid");
            return hint("cold_missing",Math.max(0,COOLANT_PER_BATCH-coolant.getFluidAmount()));
        }
        if(status.equals("feed") && !input[0].isEmpty() && input[0].getFluid().getFluid()==IAFluids.get("air")
                && input[0].getFluidAmount()<1000)return hint("missing_fluid",input[0].getFluid().getHoverName(),1000-input[0].getFluidAmount());
        if((status.equals("power")||status.equals("outage")) && requiredEnergy>0)
            return hint("energy_gap",Math.max(0,requiredEnergy-energy.getEnergyStored()),requiredEnergy);
        if(status.equals("stock"))return Component.translatable("flight.immersive_aeronautics.stock",
                input[0].getFluidAmount(),input[1].getFluidAmount());
        if(!status.matches("[a-z_]+"))return Component.literal(status);
        return Component.translatable("status.immersive_aeronautics."+status,progress,duration());
    }
    private int lastSignal=-1;
    public int signal(){
        if(kind()==MachineKind.TANK)return fullness(input[0]);
        if(kind()==MachineKind.SPACECRAFT)
            return getPersistentData().contains("SeatPos")?Math.min(fullness(input[0]),fullness(input[1])):fullness(input[1]);
        if(kind()==MachineKind.BREEDER && progress==0)return 0;
        return !isRunning()||duration()==0?0:1+(int)(14L*progress/duration());
    }
    private static int fullness(ThermalFluidTank tank){
        return tank.isEmpty()?0:1+(int)(14L*tank.getFluidAmount()/tank.getCapacity());
    }
    private void updateSignal(){
        int now=signal();
        if(now==lastSignal)return;
        lastSignal=now;
        var tag=getPersistentData().getCompound("IAFormation");
        var pos=tag.contains("RedstonePos")?BlockPos.of(tag.getLong("RedstonePos")):worldPosition;
        level.updateNeighbourForOutputSignal(pos,level.getBlockState(pos).getBlock());
    }
    public boolean ambientIntake(){return ambientIntake;}
    public boolean corrosionResistant(){return corrosionResistant;}
    public Component statusText(){return statusMessage();}
    private SimpleContainer cargo;

    private SimpleContainer cargoHold() {
        if (cargo == null) {
            cargo = new SimpleContainer(54) {
                @Override public boolean stillValid(Player player) {
                    return !isRemoved() && player.level() == level && worldPosition.closerToCenterThan(player.position(), 8)
                            && IAMultiblocks.formedTemplate(MachineBlockEntity.this) == IAMultiblocks.SPACECRAFT;
                }
            };
            cargo.addListener(contents -> setChanged());
        }
        return cargo;
    }

    public void openCargo(Player player) {
        if (IAMultiblocks.formedTemplate(this) != IAMultiblocks.SPACECRAFT || !cargoHold().stillValid(player)) return;
        player.openMenu(new SimpleMenuProvider((id, inv, user) -> ChestMenu.sixRows(id, inv, cargo),
                Component.translatable("container.immersive_aeronautics.cargo")));
    }

    public boolean canDisassemble(){
        // Industrial multiblocks may be dismantled at any time.  This matches the
        // original build behaviour: contents that cannot be recovered are simply
        // lost when the structure is taken apart.
        if (kind().industrial()) return true;
        if (cargo != null && !cargo.isEmpty()) return false;
        if(hasPassenger())return false;
        if(formed && isRunning() && kind()!=MachineKind.TANK || active!=null)return false;
        if(hasStoredFluids())return false;
        for(int i=0;i<7;i++)if(!inventory.getStackInSlot(i).isEmpty())return false;
        return true;
    }
    public boolean hasStoredFluids(){
        for (var group : List.of(input, output))
            for (var tank : group) if (!tank.isEmpty()) return true;
        return !coolant.isEmpty() || !returned.isEmpty();
    }

    /** Drop the visible inventory once, excluding unfinished products. */
    public List<ItemStack> takeItemsForRemoval(){
        var drops = new ArrayList<ItemStack>();
        if (cargo != null) drops.addAll(cargo.removeAllItems());
        clearBatch();
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            var stack = inventory.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            drops.add(stack);
            inventory.setStackInSlot(slot, ItemStack.EMPTY);
        }
        return drops;
    }

    private boolean enabled(){return !isRemoved() && (kind()==MachineKind.TANK||formed);}
    public IFluidHandler fluidPort(String role){return fluidPort(role,false);}
    public IFluidHandler manualPort(String role){return fluidPort(role,true);}
    private IFluidHandler fluidPort(String role,boolean manual){
        return fluidPort(role,manual,()->true);
    }
    public IFluidHandler fluidPort(String role,boolean manual,java.util.function.BooleanSupplier connection){
        java.util.function.BooleanSupplier connected=()->enabled() && connection.getAsBoolean();
        if(!enabled())return null;
        if(settler!=null) return settler.port(this,role,connected,manual);
        if(kind()==MachineKind.BREEDER)
            return role.equals("input") ? new TankPort(new ThermalFluidTank[]{input[0]},connected,
                    ()->connected.getAsBoolean() && manual && !isRunning(),BreedingVat::water) : null;
        if(kind().textile()){
            if(kind()!=MachineKind.SPINNER || !role.equals("input"))return null;
            return new TankPort(new ThermalFluidTank[]{input[0]},connected,
                    ()->connected.getAsBoolean() && manual && !isRunning(),
                    stack->level!=null && recipeChoices().stream().anyMatch(h->h.value().inputs().getFirst().accepts(stack)));
        }
        if(thermalProcessor() && role.equals("input")) {
            // Only tank zero can supply a thermal recipe. Leave excess in the upstream pipe.
            return new TankPort(new ThermalFluidTank[]{input[0]},connected,
                    ()->connected.getAsBoolean() && manual && !isRunning(),
                    stack->(kind()!=MachineKind.COMPRESSOR || IAFluids.isGas(stack))
                            && (!input[0].isEmpty() || input[1].isEmpty() && input[2].isEmpty()));
        }
        return switch(role){
            case "input" -> new TankPort(input,connected,()->connected.getAsBoolean() && (kind()==MachineKind.TANK || manual && !isRunning()),
                    this::acceptsProcessFluid);
            case "output" -> new TankPort(output,()->false,connected,s->true);
            case "coolant" -> new TankPort(new ThermalFluidTank[]{coolant},connected,()->connected.getAsBoolean() && manual && !isRunning(),s->switch(kind()){
                case COMPRESSOR -> acceptsCharge(s);
                case HEAT_EXCHANGER -> acceptsExchangerCoolant(s);
                default -> true;
            });
            case "coolant_recovery" -> new TankPort(new ThermalFluidTank[]{coolant},()->false,()->connected.getAsBoolean() && manual && !isRunning(),s->true);
            case "return" -> new TankPort(new ThermalFluidTank[]{returned},()->false,connected,s->true);
            case "oxidizer" -> new TankPort(new ThermalFluidTank[]{input[0]},connected,connected,s->s.getFluid()==IAFluids.get("dinitrogen_tetroxide"));
            case "fuel" -> new TankPort(new ThermalFluidTank[]{input[1]},
                    ()->connected.getAsBoolean() && IAMultiblocks.formedTemplate(this)!=IAMultiblocks.BOOSTER,connected,s->s.getFluid()==IAFluids.get("udmh"));
            default -> null;
        };
    }
    private boolean acceptsProcessFluid(FluidStack stack){
        if(kind()!=MachineKind.REACTOR)return true;
        if(stack.getFluid()==IAFluids.get("rare_earth_solution")){
            // Never pay for one assay with fragments of two different lots.
            if(!Separation.solution(stack) || stack.has(IADataComponents.EXTRACTION_STAGE))return false;
            for(var tank:input)if(tank.getFluid().getFluid()==stack.getFluid() && !tank.canMerge(stack))return false;
        }
        return recipeLock.isEmpty() || recipeChoices().stream()
                .anyMatch(h->h.value().inputs().stream().anyMatch(spec->spec.accepts(stack)));
    }

    public IItemHandler itemPort(String role){
        if(!enabled() || !kind().hasItemSlots())return null;
        if(role.equals("output"))return itemOutput;
        return role.equals("input") && kind()!=MachineKind.SPINNER ? itemInput : null;
    }

    // Persist the datapack ID, never a position in a view that may change on reload.
    private String recipeLock="";
    public String recipeLock(){return recipeLock;}

    /** Reactors can be pinned before filling. Textiles only need a choice for overlapping recipes. */
    public boolean needsRecipeChoice(){
        if(kind()==MachineKind.REACTOR)return true;
        if(!kind().textile())return false;
        if(!recipeLock.isEmpty())return true;
        if(active!=null || !hasReactionFeed())return false;
        if(isRunning())return status.equals("ambiguous");
        // Redstone replaces the diagnostic status with "stopped". Check the actual feeds, too.
        return reactions().stream().map(RecipeHolder::value).filter(this::textileCompatible).limit(2).count()>1;
    }

    private List<RecipeHolder<FactoryRecipe>> recipeChoices(){
        if(recipeLock.isEmpty())return reactions();
        var id=net.minecraft.resources.ResourceLocation.tryParse(recipeLock);
        if(id==null)return List.of();
        return level.getRecipeManager().byKey(id).stream()
                .filter(h->h.value() instanceof FactoryRecipe r && forThisMachine(r)
                        && (!kind().textile() || r.textileAvailable()) && (corrosionResistant || !r.lining().equals("ptfe")))
                .map(h->new RecipeHolder<>(h.id(),(FactoryRecipe)h.value())).toList();
    }
    public FactoryRecipe lockedRecipe(){
        return recipeLock.isEmpty()?null:recipeChoices().stream().findFirst().map(RecipeHolder::value).orElse(null);
    }
    public boolean cycleRecipeLock(){
        if(level==null || level.isClientSide || kind()==MachineKind.BREEDER || !kind().hasItemSlots() || active!=null || !enabled())return false;
        var choices=reactions();
        String next="";
        if(recipeLock.isEmpty() && !choices.isEmpty())next=choices.getFirst().id().toString();
        else for(int i=0;i+1<choices.size();i++)
            if(choices.get(i).id().toString().equals(recipeLock))next=choices.get(i+1).id().toString();
        recipeLock=next;
        setChanged();
        sync();
        return true;
    }

    private boolean acceptsThread(int slot,ItemStack stack){
        return level!=null && recipeChoices().stream().anyMatch(h->LoomPlan.accepts(h.value(),inventory,slot,stack));
    }

    private boolean textileCompatible(FactoryRecipe recipe){
        if(kind()==MachineKind.SPINNER)
            return input[0].isEmpty() || recipe.inputs().getFirst().accepts(input[0].getFluid());
        for(int i=0;i<3;i++){
            var stack=inventory.getStackInSlot(i);
            if(!stack.isEmpty() && recipe.items().stream().noneMatch(spec->spec.accepts(stack)))return false;
        }
        return true;
    }

    private ReactionSuggestion textileSuggestion(){
        FactoryRecipe best=null;
        List<Component> hints=List.of();
        var choices=recipeChoices();
        if(choices.isEmpty())return new ReactionSuggestion(null,List.of(hint(recipeLock.isEmpty()?"unavailable":"lostlock")));
        for(var holder:choices){
            var recipe=holder.value();
            if(!textileCompatible(recipe))continue;
            var gaps=new ArrayList<Component>();
            matches(recipe,gaps);
            if(best==null || gaps.size()<hints.size()){
                hints=gaps;
                best=recipe;
            }
        }
        return best==null ? new ReactionSuggestion(choices.size()==1?choices.getFirst().value():null,List.of(hint("mixed")))
                :new ReactionSuggestion(best,hints);
    }

    private FactoryRecipe selectTextile(boolean report){
        var choices=recipeChoices();
        if(choices.isEmpty()){
            if(report)status=recipeLock.isEmpty()?"unavailable":"lostlock";
            return null;
        }
        if(!hasReactionFeed()){
            if(report)status="recipe";
            return null;
        }
        FactoryRecipe match=null;
        boolean partial=false;
        for(var holder:choices){
            var recipe=holder.value();
            if(!textileCompatible(recipe))continue;
            if(!matches(recipe,null)){partial=true;continue;}
            if(match!=null){
                if(report)status="ambiguous";
                return null;
            }
            match=recipe;
        }
        // A short recipe must not steal the first delivery of a longer one.
        if(match!=null && partial){
            if(report)status="ambiguous";
            return null;
        }
        if(report && match==null)status="recipe";
        return match;
    }

    public IEnergyStorage energyPort(){return formed && kind().industrial()?energy:null;}
    public IFluidHandler directFluidPort(Direction side){
        if(kind()==MachineKind.TANK){
            // Keep existing side pipes bidirectional. Only end caps can push automatically.
            boolean passive=side==null || side.getAxis().isHorizontal();
            if(!passive && getSideConfig(side)==IOSideConfig.NONE)return null;
            return new TankPort(new ThermalFluidTank[]{input[0]},
                    ()->!isRemoved() && (passive || getSideConfig(side)==IOSideConfig.INPUT),
                    ()->!isRemoved() && (passive || getSideConfig(side)==IOSideConfig.OUTPUT),s->true){
                @Override public int fill(FluidStack stack,FluidAction action){
                    int stored=super.fill(stack,action);
                    if(side==null || stored==stack.getAmount() || !isFluidValid(0,stack)
                            || !input[0].canMerge(stack))return stored;
                    return acceptExcess(stack,action)?stack.getAmount():stored;
                }
            };
        }
        return side==null?fluidPort("input"):null;
    }
    public IItemHandler directItemPort(Direction side){return side==null?itemPort("input"):null;}
    @Override public IOSideConfig getSideConfig(Direction side){
        if(kind()!=MachineKind.TANK || side==null || side.getAxis()!=Direction.Axis.Y)return IOSideConfig.NONE;
        return getBlockState().getValue(InsulatedTankBlock.cap(side)).connection;
    }
    @Override public boolean toggleSide(Direction side,Player player){
        if(kind()!=MachineKind.TANK || side.getAxis()!=Direction.Axis.Y || level==null || !player.mayBuild())return false;
        if(!level.isClientSide){
            level.setBlockAndUpdate(worldPosition,getBlockState().cycle(InsulatedTankBlock.cap(side)));
            level.invalidateCapabilities(worldPosition);
            level.updateNeighborsAt(worldPosition,getBlockState().getBlock());
            player.displayClientMessage(portModes(),true);
        }
        return true;
    }
    private Component mode(Direction face){
        return Component.translatable("gui.immersive_aeronautics.tank_"+getBlockState().getValue(InsulatedTankBlock.cap(face)).getSerializedName());
    }
    private Component portModes(){
        return Component.translatable("gui.immersive_aeronautics.tank_ports",mode(Direction.UP),mode(Direction.DOWN));
    }
    private long nextVentEffect;
    private boolean acceptExcess(FluidStack stack,IFluidHandler.FluidAction action){
        if(level==null || level.hasNeighborSignal(worldPosition))return false;
        for(var face:Direction.Plane.VERTICAL){
            if(getBlockState().getValue(InsulatedTankBlock.cap(face))!=InsulatedTankBlock.Mode.OVERFLOW)continue;
            if(action.execute() && level instanceof ServerLevel server && server.getGameTime()>=nextVentEffect){
                nextVentEffect=server.getGameTime()+5;
                // Block events transmit two unsigned bytes. Keep the fluid identity even on the first fill.
                int id=net.minecraft.core.registries.BuiltInRegistries.FLUID.getId(stack.getFluid());
                if(id>=0 && id<32768)
                    server.blockEvent(worldPosition,getBlockState().getBlock(),(id>>8)|(face==Direction.UP?128:0),id&255);
            }
            return true;
        }
        return false;
    }

    @Override public boolean triggerEvent(int event,int data){
        if(kind()!=MachineKind.TANK)return super.triggerEvent(event,data);
        if(level!=null && level.isClientSide){
            var fluid=net.minecraft.core.registries.BuiltInRegistries.FLUID.byId(((event&127)<<8)|data);
            if(fluid!=null)com.immersiveaeronautics.client.TankVent.emit(level,worldPosition,
                    (event&128)!=0?1:-1,new FluidStack(fluid,1));
        }
        return true;
    }

    private void pushBarrel(){
        if(input[0].isEmpty() || level.hasNeighborSignal(worldPosition))return;
        for(var face:Direction.Plane.VERTICAL){
            if(getSideConfig(face)!=IOSideConfig.OUTPUT || input[0].isEmpty())continue;
            var pos=worldPosition.relative(face);
            if(!level.hasChunkAt(pos))continue;
            var target=level.getCapability(Capabilities.FluidHandler.BLOCK,pos,face.getOpposite());
            if(target==null)continue;
            var offer=input[0].drain(1000,SIMULATE);
            int accepted=target.fill(offer,EXECUTE);
            if(accepted>0)input[0].drain(accepted,EXECUTE);
        }
    }
    public static Component[] fluidLines(IFluidHandler port){
        if(port==null)return null;
        var lines=new ArrayList<Component>();
        for(int i=0;i<port.getTanks();i++){
            var stack=port.getFluidInTank(i);
            if(stack.isEmpty())continue;
            lines.add(Component.translatable("gui.immersive_aeronautics.level",stack.getHoverName(),
                    stack.getAmount(),port.getTankCapacity(i),Component.translatable("gui.immersive_aeronautics."
                            +TemperatureTier.of(stack).getSerializedName())));
        }
        if(lines.isEmpty())lines.add(Component.translatable("gui.immersive_aeronautics.empty"));
        return lines.toArray(Component[]::new);
    }
    public static boolean showsFluidOverlay(Player player){
        var held=player.getMainHandItem();
        return BucketRules.isBucket(held) || held.getCapability(Capabilities.FluidHandler.ITEM)!=null;
    }
    @Override public Component[] getOverlayText(BlockState state,Player player,HitResult hit,boolean hammer){
        if(kind()!=MachineKind.TANK)return null;
        if(hammer)return new Component[]{portModes()};
        if(!showsFluidOverlay(player))return null;
        var lines=fluidLines(directFluidPort(null));
        if(level!=null && level.hasNeighborSignal(worldPosition))
            return new Component[]{lines[0],Component.translatable("gui.immersive_aeronautics.tank_locked")};
        return lines;
    }
    public void fluidChanged(Player player,IFluidHandler port){
        if(level==null || level.isClientSide || port==null)return;
        updateSignal();
        sync();
        // IE already shows the live reading. Keep a fallback for offhand transfers.
        if(showsFluidOverlay(player))return;
        player.displayClientMessage(Component.empty().append(net.minecraft.network.chat.ComponentUtils.formatList(
                Arrays.asList(fluidLines(port)),Component.literal("  |  "))),true);
    }
    private boolean fluidDirty;
    private void markFluidDirty(){
        if(settler!=null && returned.isEmpty() && input[0].isEmpty())progress=0;
        fluidDirty=true;
        feedChanged=true;
        setChanged();
    }

    private boolean thermalProcessor() {
        return kind()==MachineKind.COMPRESSOR || kind()==MachineKind.HEAT_EXCHANGER;
    }

    // Older saves may contain fluid in the two unused slots. Expose it one stack
    // at a time, including while stopped, so buckets can recover incompatible feeds.
    private void restoreThermalFeed() {
        if(!input[0].isEmpty()) return;
        for(int i=1;i<input.length;i++) if(!input[i].isEmpty()) {
            input[0].setFluid(input[i].getFluid());
            input[i].setFluid(FluidStack.EMPTY);
            return;
        }
    }

    private boolean payStep() {
        if(!energy.consume(requiredEnergy)) return false;
        driveTicks=(driveTicks+1)%36000;
        progress++;
        setChanged();
        return true;
    }

    public void tickServer(){
        if(level==null||level.isClientSide)return;
        blockedOutputs=0;
        if(kind()==MachineKind.TANK){
            status="storage";
            pushBarrel();
            if(fluidDirty){updateSignal();sync();}
            return;
        }
        if(kind()==MachineKind.SPACECRAFT){if (seatPos()!=null && level.getGameTime()%10==0) ensureSeat();status="stock";maybeSync();return;}
        if(!formed){status="build";maybeSync();return;}
        if(thermalProcessor()) restoreThermalFeed();
        boolean signal=powered();
        if(migrateStopped || signal!=powered){
            // Convert an old manual stop exactly once, preserving its state at the current signal.
            if(migrateStopped){ inverted=!signal; migrateStopped=false; setChanged(); }
            powered=signal;
            sync();
        }
        if(settler!=null || kind()==MachineKind.BREEDER) {
            if (settler!=null && returned.isEmpty() && input[0].getFluidAmount()<Separation.LOT) progress=0;
            if (powered!=inverted) status="stopped";
            else {
                int cost=settler!=null ? Separation.FE : BreedingVat.FE;
                requiredEnergy=(int)Math.ceil(cost*com.immersiveaeronautics.IAConfig.ENERGY.get());
                status=settler!=null ? settler.work(this,this::payStep) : BreedingVat.work(this,this::payStep);
                if(status.equals("done")) progress=0;
            }
            maybeSync();
            return;
        }
        // Check withdrawals even while stopped. A new charge must not inherit the old work.
        if(active!=null && (!recipeStillAvailable() || feedChanged && allocate(active,null)==null)){
            clearBatch();
            setChanged();
        }
        feedChanged=false;
        if(powered!=inverted){
            status="stopped";
            maybeSync();
            return;
        }
        if(kind()==MachineKind.REACTOR && inventory.getStackInSlot(FilterBatch.MOUNT).is(IAContent.BROKEN_FILTER.get())){
            if(!FilterBatch.replace(inventory)){
                boolean spare=FilterItem.clean(inventory.getStackInSlot(FilterBatch.SPARE));
                if(spare)blockedOutputs=1<<FilterBatch.REJECT;
                status=spare?"filter_blocked":"filter_broken";
                maybeSync();
                return;
            }
        }
        if(kind()==MachineKind.COMPRESSOR){
            if(ambientIntake&&input[0].isEmpty()&&com.immersiveaeronautics.multiblock.IAMultiblocks.isIntakeOpen(level,worldPosition))
                input[0].fill(new FluidStack(IAFluids.get("air"),1000),EXECUTE);
            // A paused batch may have had its working fluid pumped out through the recovery port.
            if(!primed()){status="prime";maybeSync();return;}
        }
        if(kind()==MachineKind.HEAT_EXCHANGER&&!hasColdSupply()){
            status="cold";maybeSync();return;
        }
        if(active==null){
            FactoryRecipe recipe=findRecipe();
            if(recipe==null){maybeSync();return;}
            if(!canOutput(recipe)){status="room";maybeSync();return;}
            requiredEnergy=energyCost(recipe);
            if(energy.getEnergyStored()<requiredEnergy){status="power";maybeSync();return;}
            active=recipe;
            progress=0;
        }
        if(!canOutput(active)){status="paused";maybeSync();return;}
        if(kind()==MachineKind.HEAT_EXCHANGER&&!hasReturnSpace()){status="return";maybeSync();return;}
        // Re-plan from live contents before paying for the last tick. No inventory mutation
        // occurs between this check and settlement on the logical server.
        FeedPlan debit=null;
        if(progress+1>=active.time()){
            debit=allocate(active,null);
            if(debit==null){clearBatch();status="feed";setChanged();maybeSync();return;}
        }
        requiredEnergy=energyCost(active);
        if(energy.consume(requiredEnergy)){
            driveTicks=(driveTicks+1)%36000;
            progress++;status="working";setChanged();
            if(debit!=null)complete(debit);
            else if(kind()==MachineKind.COMPRESSOR && progress%5==0)sync();
        }else status="outage";
        maybeSync();
    }
    private boolean acceptsCharge(FluidStack stack){
        return stack.getFluid()==IAFluids.get("compound_refrigerant")
                || ((active==null||!active.needsCompound()) && stack.getFluid()==IAFluids.get("ammonia"));
    }
    private boolean primed(){
        return coolant.getFluidAmount()>=300 && acceptsCharge(coolant.getFluid());
    }
    /** The internal phase follows paid work, so stopping or reloading cannot advance the cycle. */
    public Component coolantPhase(){
        String phase=!primed()?"unprimed":active==null?"ready":switch(4*progress/active.time()){
            case 0->"condensing";
            case 1->"compressing";
            case 2->"evaporating";
            default->"expanding";
        };
        return Component.translatable("gui.immersive_aeronautics."+phase,coolant.isEmpty()?Component.translatable("gui.immersive_aeronautics.refrigerant"):coolant.getFluid().getHoverName(),coolant.getFluidAmount());
    }
    private boolean hasProcessContents(){for(var t:input)if(!t.getFluid().isEmpty())return true;return false;}
    private static boolean acceptsExchangerCoolant(FluidStack stack){
        return TemperatureTier.of(stack)==TemperatureTier.CRYOGENIC
                && (stack.getFluid()==IAFluids.get("ammonia") || stack.getFluid()==IAFluids.get("compound_refrigerant"));
    }
    private boolean hasColdSupply(){
        return coolant.getFluidAmount()>=COOLANT_PER_BATCH && acceptsExchangerCoolant(coolant.getFluid());
    }
    private boolean hasReturnSpace(){
        FluidStack back=TemperatureTier.apply(coolant.getFluid().copyWithAmount(COOLANT_PER_BATCH),TemperatureTier.AMBIENT);
        return returned.fill(back,SIMULATE)==COOLANT_PER_BATCH;
    }
    public int batchEnergy(FactoryRecipe recipe) {
        return requiredEnergy>0 && active==recipe ? requiredEnergy : energyCost(recipe);
    }
    private static int energyCost(FactoryRecipe recipe) {
        return (int)Math.ceil(recipe.energy()*com.immersiveaeronautics.IAConfig.ENERGY.get());
    }
    /** Thermal recipes are generated from the feed. Datapack recipes can disappear during a batch. */
    private boolean recipeStillAvailable(){
        if(!kind().hasItemSlots())return true;
        if(activeHolder!=null && level.getRecipeManager().byKey(activeHolder.id()).orElse(null)==activeHolder)return true;
        activeHolder=reactions().stream().filter(h->(recipeLock.isEmpty() || h.id().toString().equals(recipeLock))
                && active.equals(h.value())).findFirst().orElse(null);
        return activeHolder!=null;
    }
    private FactoryRecipe findRecipe(){
        if(kind()==MachineKind.COMPRESSOR){
            FluidStack s=input[0].getFluid();if(s.isEmpty()){status="gas";return null;}
            TemperatureTier tier=TemperatureTier.of(s);if(tier==TemperatureTier.CRYOGENIC){status="limit";return null;}
            int amount=Math.min(1000,s.getAmount());String id=BuiltInRegistries.FLUID.getKey(s.getFluid()).toString();
            if(tier==TemperatureTier.AMBIENT && coolant.getFluid().getFluid()==IAFluids.get("compound_refrigerant"))
                return AirProcessing.deepChill(id,amount);
            return AirProcessing.chill(true,id,amount,tier);
        }
        if(kind()==MachineKind.HEAT_EXCHANGER){
            FluidStack s=input[0].getFluid();FactoryRecipe recipe=null;
            if(s.getFluid()==IAFluids.get("air")&&TemperatureTier.of(s)==TemperatureTier.CRYOGENIC&&s.getAmount()>=1000)
                recipe=AirProcessing.LIQUEFY;
            if(s.getFluid()==IAFluids.get("liquid_air")&&s.getAmount()>=1000)
                recipe=AirProcessing.separate(TemperatureTier.of(s));
            if(recipe==null&&!s.isEmpty()&&TemperatureTier.of(s)!=TemperatureTier.CRYOGENIC){
                String id=BuiltInRegistries.FLUID.getKey(s.getFluid()).toString();int amount=Math.min(1000,s.getAmount());
                recipe=AirProcessing.chill(false,id,amount,TemperatureTier.of(s));
            }
            if(recipe==null){status="feed";return null;}
            if(!hasReturnSpace()){status="return";return null;}
            return recipe;
        }
        if(kind().textile())return selectTextile(true);
        var reaction=matchedReaction();
        if(reaction==null) status=!recipeLock.isEmpty() && recipeChoices().isEmpty()?"lostlock":"recipe";
        return reaction;
    }
    private record FeedPlan(int[] fluids,int[] items) {}

    private boolean matches(FactoryRecipe recipe,List<Component> gaps){
        return allocate(recipe,gaps)!=null;
    }

    // One allocation for hints, admission and settlement. Never count a split stack or a
    // repeated ingredient twice. Catalysts must be present but are not debited.
    private FeedPlan allocate(FactoryRecipe r,List<Component> gaps){
        if(kind()==MachineKind.COMPRESSOR || kind()==MachineKind.HEAT_EXCHANGER)
            return hasThermalFeed(r,input[0].getFluid()) ? new FeedPlan(new int[]{r.inputs().getFirst().amount()},new int[0]) : null;
        if(kind()==MachineKind.LOOM){
            var plan=LoomPlan.allocate(r,inventory);
            if(gaps!=null)for(int i=0;i<plan.missing().length;i++){
                int need=plan.missing()[i];
                if(need>0)gaps.add(hint("missing_item",r.items().get(i).stack().getHoverName(),need));
            }
            return plan.complete()?new FeedPlan(new int[0],plan.take()):null;
        }
        if(kind()==MachineKind.SPINNER){
            var spec=r.inputs().getFirst();
            int need=spec.amount()-(spec.accepts(input[0].getFluid())?input[0].getFluidAmount():0);
            if(need>0 && gaps!=null)gaps.add(hint("missing_fluid",spec.stack().getHoverName(),need));
            return need<=0?new FeedPlan(new int[]{spec.amount()},new int[0]):null;
        }
        if(!r.catalyst().isEmpty()&&!r.acceptsCatalyst(inventory.getStackInSlot(3))){
            if(gaps==null)return null;
            var options=r.catalystOptions();
            gaps.add(hint("missing_catalyst",options.isEmpty()?Component.literal(r.catalyst()):options.getFirst().getHoverName()));
        }
        int[] remaining=Arrays.stream(input).mapToInt(t->t.getFluidAmount()).toArray();
        for(var ingredient:r.inputs()){
            var wanted=ingredient.stack();
            if(wanted.isEmpty())return null;
            int need=wanted.getAmount();
            int wrong=-1;
            for(int i=0;i<input.length;i++){
                var supplied=input[i].getFluid();
                if(ingredient.accepts(supplied)){
                    int take=Math.min(need,remaining[i]);
                    need-=take;
                    remaining[i]-=take;
                }else if(gaps!=null && !supplied.isEmpty() && supplied.getFluid()==wanted.getFluid()
                        && r.inputs().stream().noneMatch(f->f.accepts(supplied)))wrong=i;
            }
            if(wrong>=0){
                gaps.add(TemperatureTier.of(input[wrong].getFluid())==TemperatureTier.of(wanted)
                        ?hint("incompatible",wrong+1)
                        :hint("wrong_temp",wrong+1,Component.translatable("gui.immersive_aeronautics."+ingredient.temperature())));
            }
            if(need>0){
                if(gaps==null)return null;
                gaps.add(hint("missing_fluid",wanted.getHoverName(),need));
            }
        }
        int[] counts=new int[3];
        for(int i=0;i<3;i++)counts[i]=inventory.getStackInSlot(i).getCount();
        for(var spec:r.items()){
            var wanted=spec.stack();
            if(wanted.isEmpty())return null;
            int need=wanted.getCount();
            for(int i=0;i<3 && need>0;i++){
                if(!spec.accepts(inventory.getStackInSlot(i)))continue;
                int take=Math.min(need,counts[i]);
                need-=take;
                counts[i]-=take;
            }
            if(need>0){
                if(gaps==null)return null;
                gaps.add(hint("missing_item",wanted.getHoverName(),need));
            }
        }
        if(gaps!=null && !gaps.isEmpty())return null;
        for(int i=0;i<input.length;i++)remaining[i]=input[i].getFluidAmount()-remaining[i];
        for(int i=0;i<3;i++)counts[i]=inventory.getStackInSlot(i).getCount()-counts[i];
        return new FeedPlan(remaining,counts);
    }

    public boolean hasReactionFeed(){
        return hasProcessContents() || !inventory.getStackInSlot(0).isEmpty()
                || !inventory.getStackInSlot(1).isEmpty() || !inventory.getStackInSlot(2).isEmpty();
    }

    private boolean forThisMachine(FactoryRecipe recipe){
        return kind()==MachineKind.REACTOR ? recipe.machine().equals("reactor")
                : kind().textile() && recipe.machine().equals(kind().id());
    }
    public record ReactionSuggestion(FactoryRecipe recipe,List<Component> hints) {}

    public List<Component> reactionHint(){
        return reactionSuggestion().hints();
    }

    /** Use the same candidate for the missing-ingredient tooltip and catalyst preview. */
    public ReactionSuggestion reactionSuggestion(){
        if(level==null || !kind().hasItemSlots() || active!=null || (!kind().textile() && recipeLock.isEmpty() && !hasReactionFeed()))
            return new ReactionSuggestion(null,List.of());
        if(kind().textile())return textileSuggestion();
        if(!recipeLock.isEmpty()){
            var selected=lockedRecipe();
            if(selected==null)return new ReactionSuggestion(null,List.of(hint("lostlock")));
            var gaps=new ArrayList<Component>();
            if(Arrays.stream(input).anyMatch(t->!t.isEmpty() && selected.inputs().stream()
                    .noneMatch(spec->spec.accepts(t.getFluid()))))gaps.add(hint("mixed"));
            matches(selected,gaps);
            return new ReactionSuggestion(selected,gaps);
        }
        List<Component> best=null;
        FactoryRecipe candidate=null;
        outer:for(var holder:level.getRecipeManager().getAllRecipesFor(IARecipes.TYPE.get())){
            var r=holder.value();
            if(!forThisMachine(r))continue;
            for(var tank:input)if(!tank.isEmpty() && r.inputs().stream().noneMatch(f->f.stack().getFluid()==tank.getFluid().getFluid()))continue outer;
            for(int i=0;i<3;i++){
                var item=inventory.getStackInSlot(i);
                if(i==FilterBatch.SPARE && FilterItem.clean(item))continue;
                if(!item.isEmpty() && r.items().stream().noneMatch(f->item.is(f.stack().getItem())))continue outer;
            }
            var gaps=new ArrayList<Component>();
            if(!corrosionResistant && r.lining().equals("ptfe"))gaps.add(hint("needs_ptfe"));
            matches(r,gaps);
            if(gaps.isEmpty())continue;
            if(best==null || gaps.size()<best.size()){
                best=gaps;
                candidate=r;
            }
        }
        if(candidate==null)return new ReactionSuggestion(null,List.of(hint("mixed")));
        if(!candidate.results().isEmpty())best.add(hint("suggestion",candidate.results().getFirst().stack().getHoverName()));
        else if(kind()==MachineKind.REACTOR && !candidate.itemResults().isEmpty())
            best.add(hint("suggestion",candidate.itemResults().getFirst().stack().getHoverName()));
        return new ReactionSuggestion(candidate,best);
    }
    private FilterBatch filtration(FactoryRecipe recipe) {
        if(!recipe.usesFilter())return null;
        boolean leach=!recipe.results().isEmpty();
        if(leach){
            var liquor=resultFor(recipe,0);
            return FilterBatch.plan(inventory,liquor.get(IADataComponents.RARE_EARTHS),true);
        }
        for(var tank:input)if(Separation.solution(tank.getFluid()))
            return FilterBatch.plan(inventory,tank.getFluid().get(IADataComponents.RARE_EARTHS),false);
        return FilterBatch.plan(inventory,null,false);
    }
    private boolean isCoolingRecipe(FactoryRecipe recipe){return kind()!=MachineKind.REACTOR&&recipe.inputs().size()==1&&recipe.results().size()==1&&recipe.inputs().get(0).fluid().equals(recipe.results().get(0).fluid());}
    private FluidStack resultFor(FactoryRecipe recipe,int index){
        if(recipe.results().get(index).fluid().equals("immersive_aeronautics:rare_earth_solution")){
            for(int slot=0;slot<3;slot++){
                var dust=inventory.getStackInSlot(slot);
                if(dust.is(IAContent.KREEP_DUST.get()) && dust.has(IADataComponents.RARE_EARTHS))
                    return Separation.liquor(dust.get(IADataComponents.RARE_EARTHS));
            }
            return FluidStack.EMPTY;
        }
        if(!isCoolingRecipe(recipe))return recipe.results().get(index).stack();
        FluidStack original=input[0].getFluid();
        return TemperatureTier.apply(original.copyWithAmount(recipe.results().get(index).amount()),TemperatureTier.of(recipe.results().get(index).stack()));
    }
    // Bits 0..3 identify the actual blocked fluid outlets, bits 4..6 the item outlets.
    private int blockedOutputs;
    public int blockedOutputs(){return blockedOutputs;}
    public FactoryRecipe activeRecipe(){return active;}
    /** Never let a single-feed recipe consume a subset of a multi-feed batch. */
    public FactoryRecipe matchedReaction(){
        if(active!=null) return active;
        if(!kind().hasItemSlots() || level==null || !hasReactionFeed()) return null;
        if(kind().textile())return selectTextile(false);
        // A shared ingredient alone can also have a recipe. Never consume it from a partial mix.
        for(var holder:recipeChoices()){
            var r=holder.value();
            if(!matches(r,null)) continue;
            boolean mixed=false;
            for(var tank:input) if(!tank.isEmpty() && r.inputs().stream().noneMatch(spec->spec.accepts(tank.getFluid()))) {
                mixed=true;
                break;
            }
            if(!mixed) return r;
        }
        return null;
    }
    public List<net.minecraft.world.item.crafting.RecipeHolder<FactoryRecipe>> reactions() {
        return level.getRecipeManager().getAllRecipesFor(IARecipes.TYPE.get()).stream()
                .filter(h->forThisMachine(h.value()) && (!kind().textile() || h.value().textileAvailable()) && (corrosionResistant||!h.value().lining().equals("ptfe")))
                .sorted(Comparator.<net.minecraft.world.item.crafting.RecipeHolder<FactoryRecipe>>comparingInt(
                        h->h.value().inputs().size()+h.value().items().size()+(h.value().catalyst().isEmpty()?0:1))
                        .reversed().thenComparing(h->h.id().toString())).toList();
    }
    private boolean canOutput(FactoryRecipe r){
        blockedOutputs=0;
        for(int i=0;i<r.results().size();i++){FluidStack result=resultFor(r,i);if(result.isEmpty()||output[i].fill(result,SIMULATE)!=result.getAmount())blockedOutputs|=1<<i;}
        var filter=filtration(r);
        if(filter!=null)blockedOutputs|=filter.blocked();
        else for(int i=0;i<r.itemResults().size();i++){ItemStack result=r.itemResults().get(i).stack(),existing=inventory.getStackInSlot(i+4);if(result.isEmpty()||(!existing.isEmpty()&&!ItemStack.isSameItemSameComponents(existing,result))||existing.getCount()+result.getCount()>result.getMaxStackSize())blockedOutputs|=1<<(i+4);}
        return blockedOutputs==0;
    }
    private static boolean hasThermalFeed(FactoryRecipe recipe,FluidStack available){
        if(recipe.inputs().size()!=1)return false;
        FluidStack needed=recipe.inputs().getFirst().stack();
        return !needed.isEmpty() && available.getAmount()>=needed.getAmount()
                && available.getFluid()==needed.getFluid() && TemperatureTier.of(available)==TemperatureTier.of(needed);
    }
    private void complete(FeedPlan debit){
        // Cooling copies the source stack's custom components before the tank can empty.
        FluidStack[] products=new FluidStack[active.results().size()];
        for(int i=0;i<products.length;i++)products[i]=resultFor(active,i);
        var filter=filtration(active);
        var solids=new ItemStack[filter==null?active.itemResults().size():0];
        for(int i=0;i<solids.length;i++) solids[i]=active.itemResults().get(i).stack();
        for(int i=0;i<debit.fluids.length;i++)if(debit.fluids[i]>0)input[i].drain(debit.fluids[i],EXECUTE);
        for(int i=0;i<debit.items.length;i++)if(debit.items[i]>0)inventory.extractItem(i,debit.items[i],false);
        if(kind()==MachineKind.HEAT_EXCHANGER){FluidStack back=TemperatureTier.apply(coolant.drain(COOLANT_PER_BATCH,EXECUTE),TemperatureTier.AMBIENT);returned.fill(back,EXECUTE);}
        for(int i=0;i<products.length;i++)output[i].fill(products[i],EXECUTE);
        for(int i=0;i<solids.length;i++){
            ItemStack current=inventory.getStackInSlot(i+4);
            inventory.setStackInSlot(i+4,current.isEmpty()?solids[i]:current.copyWithCount(current.getCount()+solids[i].getCount()));
        }
        if(filter!=null)filter.settle(inventory,level.random.nextInt(1000));
        if(kind()==MachineKind.HEAT_EXCHANGER && active.results().size()==4 && level instanceof net.minecraft.server.level.ServerLevel world)
            com.immersiveaeronautics.flight.Milestones.witness(world, worldPosition, "air");
        clearBatch();status="done";setChanged();
    }
    private void clearBatch(){
        active=null;
        activeHolder=null;
        progress=0;
        requiredEnergy=0;
    }
    boolean isCatalyst(ItemStack stack){
        if(active!=null) return active.acceptsCatalyst(stack);
        return level!=null && reactions().stream().anyMatch(h->h.value().acceptsCatalyst(stack));
    }
    public void button(int button){
        if(button==MachineMenu.POWER && kind()==MachineKind.SPACECRAFT) running=!running;
        else if(button==MachineMenu.INTAKE && kind()==MachineKind.COMPRESSOR
                && level.dimension()!=LunarRoutes.MOON) ambientIntake=!ambientIntake;
        else return;
        setChanged();sync();
    }
    public BlockPos seatPos() {
        var data=getPersistentData();
        return formed && data.contains("SeatPos",Tag.TAG_LONG) ? BlockPos.of(data.getLong("SeatPos")) : null;
    }

    public boolean containsCabin(BlockPos pos) {
        var data=getPersistentData();
        return seatPos()!=null && AABB.encapsulatingFullBlocks(BlockPos.of(data.getLong("CabinMin")),
                BlockPos.of(data.getLong("CabinMax"))).contains(pos.getCenter());
    }

    private CabinSeat findSeat() {
        BlockPos seat=seatPos();
        if (seat==null || level==null) return null;
        var seats=level.getEntitiesOfClass(CabinSeat.class,new AABB(seat),
                entity->entity.isAlive() && entity.machine()==this);
        return seats.stream().filter(Entity::isVehicle).findFirst().orElseGet(()->seats.isEmpty()?null:seats.getFirst());
    }

    public boolean hasPassenger() {
        var seat=findSeat();
        return seat!=null && seat.isVehicle();
    }

    private CabinSeat ensureSeat() {
        var seat=findSeat();
        if (seat!=null || seatPos()==null || !(level instanceof ServerLevel server)) return seat;
        seat=new CabinSeat(FlightEntity.CABIN_SEAT.get(),level);
        seat.attach(this,seatPos());
        return server.addFreshEntity(seat)?seat:null;
    }

    public boolean seat(Player player) {
        if (!(player instanceof ServerPlayer) || player.isPassenger() || player.isSpectator()) return false;
        var seat=ensureSeat();
        return seat!=null && !seat.isVehicle() && player.startRiding(seat,true);
    }

    private void maybeSync(){
        updateSignal();
        boolean working=status.equals("working");
        if(fluidDirty || level.getGameTime()-lastSync>=10 || kind().industrial() && working!=lastWorking){
            sync();
            lastSync=level.getGameTime();
            lastWorking=working;
        }
    }
    void sync(){
        if(level==null||level.isClientSide)return;
        fluidDirty=false;
        level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);
    }
    @Override public Component getDisplayName(){return Component.translatable("block.immersive_aeronautics."+kind().id());}
    @Override public AbstractContainerMenu createMenu(int id,Inventory inventory,Player player){return MachineMenu.accessible(this,player)?new MachineMenu(id,inventory,this):null;}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){
        if (cargo != null && !cargo.isEmpty())
            tag.put("Cargo", ContainerHelper.saveAllItems(new CompoundTag(), cargo.getItems(), lookup));
        super.saveAdditional(tag,lookup);tag.putBoolean("formed",formed);tag.putBoolean("resistant",corrosionResistant);tag.putBoolean("running",running);tag.putBoolean("ambient",ambientIntake);
        if(kind().industrial() && !migrateStopped) tag.putBoolean("inverted",inverted);
        if(!recipeLock.isEmpty())tag.putString("recipeLock",recipeLock);
        if (breeder != null) tag.putUUID("Breeder", breeder);
        tag.putInt("driveTicks",driveTicks);
        if(settler!=null)settler.save(tag);
        tag.putString("status",status);tag.putInt("progress",progress);
        tag.put("energy",energy.serializeNBT(lookup));tag.put("inventory",inventory.serializeNBT(lookup));
        saveTanks(tag,"inputs",input,lookup);saveTanks(tag,"outputs",output,lookup);tag.put("coolant",coolant.save(lookup));tag.put("returned",returned.save(lookup));
        if(active!=null)tag.put("active",FactoryRecipe.CODEC.codec().encodeStart(lookup.createSerializationContext(NbtOps.INSTANCE),active).getOrThrow());
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){
        super.loadAdditional(tag,lookup);
        cargo = null;
        if (tag.contains("Cargo", Tag.TAG_COMPOUND))
            ContainerHelper.loadAllItems(tag.getCompound("Cargo"), cargoHold().getItems(), lookup);
        formed=tag.getBoolean("formed");corrosionResistant=tag.getBoolean("resistant");running=tag.getBoolean("running");ambientIntake=tag.getBoolean("ambient");inverted=tag.getBoolean("inverted");
        migrateStopped=kind().industrial() && !tag.contains("inverted") && tag.contains("running") && !running;
        powered=tag.getBoolean("powered");
        configureVehicleTanks(tag.getCompound("NeoForgeData"));
        recipeLock=tag.contains("recipeLock")?tag.getString("recipeLock"):tag.getString("textileLock");
        if(!recipeLock.isEmpty() && net.minecraft.resources.ResourceLocation.tryParse(recipeLock)==null)
            recipeLock="immersive_aeronautics:invalid_lock";
        status=tag.getString("status");progress=tag.getInt("progress");
        driveTicks=tag.getInt("driveTicks");
        if(settler!=null)settler.load(tag);
        sampledAt=tag.getLong("sampledAt");
        blockedOutputs=tag.getInt("blockedOutputs");
        requiredEnergy=tag.getInt("requiredEnergy");
        if(tag.contains("energy"))energy.deserializeNBT(lookup,tag.get("energy"));inventory.deserializeNBT(lookup,tag.getCompound("inventory"));loadTanks(tag,"inputs",input,lookup);loadTanks(tag,"outputs",output,lookup);coolant.load(tag.getCompound("coolant"),lookup);returned.load(tag.getCompound("returned"),lookup);
        breeder = tag.hasUUID("Breeder") ? tag.getUUID("Breeder") : null;
        active=tag.contains("active")?FactoryRecipe.CODEC.codec().parse(lookup.createSerializationContext(NbtOps.INSTANCE),tag.get("active")).getOrThrow():null;
        activeHolder=null;
        feedChanged=true;
    }
    private static void saveTanks(CompoundTag tag,String key,ThermalFluidTank[] tanks,HolderLookup.Provider lookup){ListTag list=new ListTag();for(var tank:tanks)list.add(tank.save(lookup));tag.put(key,list);}
    private static void loadTanks(CompoundTag tag,String key,ThermalFluidTank[] tanks,HolderLookup.Provider lookup){ListTag list=tag.getList(key,Tag.TAG_COMPOUND);for(int i=0;i<tanks.length;i++)tanks[i].load(i<list.size()?list.getCompound(i):new CompoundTag(),lookup);}
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){
        CompoundTag update=saveWithoutMetadata(lookup);
        update.remove("Cargo");
        update.remove("Breeder");
        if(kind().industrial() && level!=null)update.putLong("sampledAt",level.getGameTime());
        update.putInt("blockedOutputs",blockedOutputs);
        update.putInt("requiredEnergy",requiredEnergy);
        if(kind().industrial()) update.putBoolean("powered",powered());
        // The original blocks are server-only rollback data. Retain the template and transform.
        update.getCompound("NeoForgeData").getCompound("IAFormation").remove("Parts");
        if (kind()==MachineKind.SPACECRAFT) {
            var data=update.getCompound("NeoForgeData");
            data.putInt("TrialCost",com.immersiveaeronautics.IAConfig.TEST_COST.get());
            data.putInt("TripCost",com.immersiveaeronautics.IAConfig.MOON_COST.get());
        }
        return update;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    private final class MachineEnergy extends EnergyStorage {
        MachineEnergy(){super(MachineBlockEntity.this.kind()==MachineKind.REACTOR?512000:256000,8192,0);}
        @Override public int receiveEnergy(int amount,boolean simulate){if(!enabled())return 0;int got=super.receiveEnergy(amount,simulate);if(got>0&&!simulate)setChanged();return got;}
        boolean consume(int amount){if(energy<amount)return false;energy-=amount;setChanged();return true;}
    }
}
