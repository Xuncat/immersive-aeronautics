package com.immersiveaeronautics.client;

import com.immersiveaeronautics.flight.FlightEntity;
import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.fluid.ThermalFluidTank;
import com.immersiveaeronautics.machine.*;
import com.immersiveaeronautics.excavator.FilterItem;
import com.immersiveaeronautics.multiblock.*;
import blusunrize.immersiveengineering.client.gui.info.EnergyInfoArea;
import blusunrize.immersiveengineering.client.gui.info.FluidInfoArea;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.util.*;
import static com.immersiveaeronautics.client.PanelArt.*;
import static com.immersiveaeronautics.machine.MachineMenu.*;

/** Controls use server menu actions. Indicators read the same synced batch and tanks as the machine. */
public final class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    private final MachineBlockEntity machine;
    private final boolean reactor,compressor,cabin,moon;
    private record Layout(int x,int y,int width,int height,int controlsX,int controlsY,int energyY) {}
    private EnergyInfoArea energy;
    private final Layout layout;
    private final Map<Integer,Button> keys=new LinkedHashMap<>();
    private final List<Component> tips=new ArrayList<>();
    private IndustrialArt.IconButton recipeLock;
    private int mx,my;
    private List<MachineBlockEntity> sides=List.of();
    private Component interlock;

    public MachineScreen(MachineMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        machine=menu.machine;
        cabin=machine.kind()==MachineKind.SPACECRAFT;
        reactor=machine.kind()==MachineKind.REACTOR;
        compressor=machine.kind()==MachineKind.COMPRESSOR;
        moon=machine.getLevel().dimension()==LunarRoutes.MOON;
        layout=switch(machine.kind()) {
            case LOOM -> new Layout(40,12,72,52,115,55,15);
            case SPINNER -> new Layout(50,26,57,25,115,55,15);
            case COMPRESSOR -> new Layout(40,12,72,38,116,55,15);
            case HEAT_EXCHANGER -> new Layout(37,17,51,30,136,64,18);
            case REACTOR -> new Layout(62,39,25,15,154,66,10);
            default -> null;
        };
        imageWidth=menu.width();
        imageHeight=menu.height();
    }

    private static Component label(String key,Object... args) {
        return Component.translatable("gui.immersive_aeronautics."+key,args);
    }
    private static Component flight(String key,Object... args) {
        return Component.translatable("flight.immersive_aeronautics."+key,args);
    }
    private void icon(int id,int x,int y,IndustrialArt.Icon icon,Component name) {
        var button=new IndustrialArt.IconButton(leftPos+x,topPos+y,icon,name,b->sendAction(id));
        keys.put(id,addRenderableWidget(button));
    }

    private void sendAction(int id) {
        if(minecraft!=null && minecraft.gameMode!=null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
    }

    private void key(int id,int x,int y,int w,int color,Component name) {
        var button=new PanelArt.Key(leftPos+x,topPos+y,w,name,color,b->sendAction(id));
        keys.put(id,addRenderableWidget(button));
    }
    @Override protected void init() {
        super.init();
        keys.clear();
        if(cabin && !moon) key(POWER,168,8,49,OUT,label("power"));
        if(cabin) {
            if(moon) key(FlightEntity.HOME,9,118,208,IN,flight("home"));
            else {
                key(FlightEntity.TRIAL,9,118,81,GREEN,flight("trial"));
                key(FlightEntity.MOON,93,118,72,IN,flight("moon"));
            }
        } else {
            if(machine.kind().hasItemSlots())
                recipeLock=addRenderableWidget(new IndustrialArt.IconButton(leftPos+(reactor?67:118),topPos+(reactor?23:10),
                        IndustrialArt.Icon.AUTO,label("auto_recipe"),b->sendAction(RECIPE_LOCK)));
            if(compressor)icon(INTAKE,10,54,IndustrialArt.Icon.INTAKE,label("intake"));
        }
    }

    private Component departureWarning() {
        if(!SpacecraftMultiblock.upgraded(machine))return flight("legacy");
        if(VehicleHatch.open(machine))return flight("close");
        if(moon)return null;
        if(!machine.isRunning())return label("stopped");
        if(IAMultiblocks.hasRedstoneSignal(machine.getLevel(),machine.getBlockPos()))return label("redstone");
        if(sides.size()!=2)return flight("side_pair");
        if(sides.stream().anyMatch(side->!side.isRunning() || IAMultiblocks.hasRedstoneSignal(side.getLevel(),side.getBlockPos())))return label("side_stop");
        return null;
    }

    private void updateKeys() {
        boolean running=machine.isRunning(),busy=machine.duration()>0;
        if(cabin && !moon)keys.get(POWER).setMessage(label(running?"stop":"start"));
        if(cabin) {
            sides=moon?List.of():FlightEntity.attached(machine);
            interlock=departureWarning();
            if(moon)keys.get(FlightEntity.HOME).active=interlock==null && funded("TripCost");
            else {
                boolean ready=interlock==null;
                keys.get(FlightEntity.TRIAL).active=ready && funded("TrialCost");
                keys.get(FlightEntity.MOON).active=ready && funded("TripCost");
            }
            return;
        }
        if(recipeLock!=null) {
            recipeLock.visible=machine.needsRecipeChoice();
            recipeLock.active=recipeLock.visible && !busy;
            recipeLock.icon=switch(machine.status()){
                case "lostlock","unavailable","ambiguous" -> IndustrialArt.Icon.ALERT;
                default -> machine.recipeLock().isEmpty()?IndustrialArt.Icon.AUTO:IndustrialArt.Icon.LOCKED;
            };
            recipeLock.setMessage(label(switch(recipeLock.icon){
                case ALERT -> machine.status().equals("ambiguous")?"pick_recipe":"missing_recipe";
                case LOCKED -> "locked_recipe";
                default -> "auto_recipe";
            }));
        }
        if(compressor) {
            keys.get(INTAKE).active=!moon;
            keys.get(INTAKE).setMessage(label(!moon && machine.ambientIntake()?"ambient_on":"ambient_off"));
        }

    }

    private boolean funded(String key) {
        int cost=machine.getPersistentData().getInt(key);
        return cost>0 && Math.min(machine.inputTank(0).getFluidAmount(),machine.inputTank(1).getFluidAmount())>=cost;
    }

    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial) {
        tips.clear();
        mx=mouseX-leftPos;
        my=mouseY-topPos;
        updateKeys();
        super.render(g,mouseX,mouseY,partial);
        renderTooltip(g,mouseX,mouseY);
        if(!tips.isEmpty() && menu.getCarried().isEmpty())g.renderComponentTooltip(font,tips,mouseX,mouseY);
    }

    @Override protected void renderLabels(GuiGraphics g,int mouseX,int mouseY) {}

    @Override protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        if(cabin) {
            plate(g,imageWidth,menu.panelHeight());
            well(g,9,8,156,17);
            lamp(g,13,13,machine.isRunning()?GREEN:RED);
            text(g,font,title,24,13,139,WHITE,false);
            if(over(9,8,156,17))tips.add(title);
            cockpit(g);
        } else factory(g);
        g.pose().popPose();
    }

    private boolean over(int x,int y,int w,int h) {
        return mx>=x && mx<x+w && my>=y && my<y+h;
    }
    private void center(GuiGraphics g,Component text,int x,int y,int width,int color) {
        text(g,font,text,x,y,width,color,true);
    }
    private void tank(GuiGraphics g,ThermalFluidTank tank,Component name,int x,int y,int height,int color,boolean blocked) {
        gauge(g,x,y,18,height,tank.getFluid(),tank.getCapacity(),color,blocked);
        tankTooltip(g,tank,name,x,y,18,height,blocked);
    }
    private void tankTooltip(GuiGraphics g,ThermalFluidTank tank,Component name,int x,int y,int w,int height,boolean blocked) {
        if(!over(x,y,w,height))return;
        g.renderOutline(x,y,w,height,WHITE);
        tips.add(name.copy().withStyle(ChatFormatting.GOLD));
        var fluid=tank.getFluid();
        tips.add(fluid.isEmpty()?label("empty"):fluid.getHoverName());
        tips.add(Component.literal(fluid.getAmount()+" / "+tank.getCapacity()+" mB"));
        if(!fluid.isEmpty())tips.add(label(TemperatureTier.of(fluid).name().toLowerCase(Locale.ROOT)).copy().withStyle(ChatFormatting.AQUA));
        if(blocked)tips.add(label("obstruction").copy().withStyle(ChatFormatting.RED));
    }
    private void status(GuiGraphics g,Component message,int y,boolean normal) {
        well(g,9,y,208,15);
        lamp(g,13,y+4,normal?GREEN:OUT);
        text(g,font,message,24,y+4,189,normal?GREEN:GOLD,false);
        if(over(9,y,208,15))tips.add(message);
    }
    private void factory(GuiGraphics g) {
        IndustrialArt.background(g,imageWidth,menu.panelHeight(),true);
        int y=layout.energyY;
        well(g,156,y-1,9,48);
        if(energy==null && machine.energyPort()!=null) energy=new EnergyInfoArea(157,y,machine.energyPort());
        if(energy!=null) {
            energy.draw(g);
            energy.fillTooltip(mx,my,tips);
        }

        int progress=machine.progress(), duration=machine.duration();
        if(recipeLock!=null && recipeLock.visible && over(recipeLock.getX()-leftPos,recipeLock.getY()-topPos,14,14)) {
            tips.add(recipeLock.getMessage());
            var recipe=machine.recipeLock().isEmpty()?machine.matchedReaction():machine.lockedRecipe();
            if(recipe!=null && !recipe.results().isEmpty())tips.add(recipe.results().getFirst().stack().getHoverName());
            else if(recipe!=null && !recipe.itemResults().isEmpty())tips.add(recipe.itemResults().getFirst().stack().getHoverName());
            if(reactor && duration==0)tips.addAll(machine.reactionHint());
            tips.add(label(recipeLock.active?"cycle_recipe":"batch_locked"));
            if(minecraft.options.advancedItemTooltips && !machine.recipeLock().isEmpty())
                tips.add(Component.literal(machine.recipeLock()).withStyle(ChatFormatting.DARK_GRAY));
        }
        if(machine.kind().textile()) {
            if(machine.kind()==MachineKind.LOOM) {
                var recipe=machine.matchedReaction();
                int feeds=recipe==null?3:recipe.items().size();
                for(int i=feeds;i<3;i++) if(menu.getSlot(i).hasItem()) feeds=i+1;
                IndustrialArt.loomChannels(g,feeds,progress,duration);
            } else {
                processTank(g,machine.inputTank(0),label("feed"),24,13,20,51,IN);
                IndustrialArt.spinning(g,progress,duration);
            }
        } else if(reactor) {
            for(int i=0;i<3;i++) processTank(g,machine.inputTank(i),label("input",i+1),8+16*i,12,14,42,IN);
            outputs(g,12,42);
            boolean ptfe=machine.corrosionResistant();
            well(g,60,9,28,12);
            center(g,Component.literal(ptfe?"PTFE":"PE"),60,11,28,ptfe?0xFF95D8CE:0xFFE2C795);
            if(over(60,9,28,12)) tips.add(label("reactor",ptfe?"PTFE":"PE"));
            IndustrialArt.arrow(g,62,46,25,progress,duration);
        } else if(compressor) {
            processTank(g,machine.inputTank(0),label("feed"),13,12,20,36,IN);
            processTank(g,machine.outputTank(0),label("output",1),119,12,20,36,OUT);
            IndustrialArt.compression(g,progress,duration);
            boolean ambient=!moon && machine.ambientIntake();
            lamp(g,29,58,ambient?GREEN:0xFF774043);
            if(over(10,54,27,14)) {
                tips.add(label(ambient?"ambient_on":"ambient_off"));
                tips.add(label(moon?"vacuum":!ambient?"pipe":IAMultiblocks.isIntakeOpen(machine.getLevel(),machine.getBlockPos())?"open":"obstructed"));
            }
            processTank(g,machine.coolantTank(),label("charge"),56,55,30,13,GOLD);
            IndustrialArt.snow(g,94,61);
        } else {
            processTank(g,machine.inputTank(0),label("feed"),10,12,20,40,IN);
            outputs(g,12,40);
            IndustrialArt.exchanger(g,progress,duration);
            processTank(g,machine.coolantTank(),label("source"),10,63,38,15,IN);
            processTank(g,machine.returnTank(),label("return"),87,63,35,15,OUT);
            IndustrialArt.snow(g,56,70);
            IndustrialArt.arrow(g,65,70,17,progress,duration);
        }
        if(menu.machineSlots()>0) itemSlots(g);
        if(duration>0 && over(layout.x,layout.y,layout.width,layout.height))
            tips.add(Component.literal((100L*progress/duration)+"%"));
        int x=layout.controlsX,yControl=layout.controlsY;
        boolean filterFault=reactor && machine.status().startsWith("filter_");
        int light=filterFault || !machine.isRunning()?RED:machine.status().equals("working")?GREEN:GOLD;
        if(filterFault && (over(x,yControl-10,13,23)||over(layout.x,layout.y,layout.width,layout.height)))
            tips.add(machine.statusMessage().copy().withStyle(ChatFormatting.RED));
        if(reactor) lamp(g,x+3,yControl-8,light);
        else lamp(g,x-10,yControl+3,light);
        IndustrialArt.redstone(g,x,yControl,machine.powered());
        if(over(x,yControl,13,13)) {
            tips.add(label(machine.inverted()?"enable_high":"enable_low"));
            tips.add(label("rs_hint"));
        }
    }

    private void outputs(GuiGraphics g,int y,int height) {
        for(int i=0;i<4;i++) processTank(g,machine.outputTank(i),label("output",i+1),93+14*i,y,12,height,OUT);
    }

    private void processTank(GuiGraphics g,ThermalFluidTank tank,Component name,int x,int y,int w,int h,int color) {
        IndustrialArt.tank(g,x,y,w,h,tank,color);
        if(!over(x,y,w,h)) return;
        var fluid=tank.getFluid();
        tips.add(name.copy().withStyle(ChatFormatting.GOLD));
        FluidInfoArea.fillTooltip(fluid,tank.getCapacity(),tips::add);
        if(!fluid.isEmpty()) tips.add(label(TemperatureTier.of(fluid).name().toLowerCase(Locale.ROOT)).copy().withStyle(ChatFormatting.AQUA));
    }

    private void itemSlots(GuiGraphics g) {
        for(int i=0;i<menu.machineSlots();i++) {
            var slot=menu.getSlot(i);
            int index=slot.getContainerSlot();
            IndustrialArt.slot(g,slot.x-1,slot.y-1,index==3?GOLD:index>=4?OUT:IN);
            if(index==3 && !slot.hasItem() && over(slot.x,slot.y,16,16))
                tips.add(label(machine.corrosionResistant()?"filter_mount":"catalyst"));
            if(index==2 && !slot.hasItem() && over(slot.x,slot.y,16,16)
                    && menu.getSlot(3).getItem().getItem() instanceof FilterItem)
                tips.add(label("filter_spare"));
        }
    }

    private void cockpit(GuiGraphics g) {
        if(moon) center(g,label("landed"),168,13,49,IN);
        tank(g,machine.inputTank(0),label("oxidizer"),10,31,62,IN,false);
        tank(g,machine.inputTank(1),label("fuel"),198,31,62,OUT,false);
        well(g,33,30,160,64);
        PanelArt.orbit(g,36,33,moon);
        String left=machine.inputTank(0).getFluidAmount()+" mB";
        String right=machine.inputTank(1).getFluidAmount()+" mB";
        center(g,label("oxidizer"),34,68,73,IN);
        center(g,label("fuel"),119,68,73,OUT);
        center(g,Component.literal(left),34,81,73,WHITE);
        center(g,Component.literal(right),119,81,73,WHITE);
        int trial=machine.getPersistentData().getInt("TrialCost");
        int trip=machine.getPersistentData().getInt("TripCost");
        if(over(33,30,160,64)) {
            tips.add(flight("stock",machine.inputTank(0).getFluidAmount(),machine.inputTank(1).getFluidAmount()));
            if(!moon){
                tips.add(label("sides",sides.size()));
            }
        }
        Component warning=menu.refusal().isEmpty()?interlock:flight(menu.refusal());
        if(warning==null && !funded("TripCost") && (moon || !funded("TrialCost")))warning=flight("empty");
        status(g,warning!=null?warning:moon?label("safe",trip):label("costs",trial,trip),98,warning==null);
        if(over(9,118,moon?208:156,17)) {
            int cost=!moon && mx<92?trial:trip;
            tips.add(label("per_tank",cost));
            if(warning!=null)tips.add(warning);
            for(int slot=0;slot<2;slot++){
                int gap=cost-machine.inputTank(slot).getFluidAmount();
                if(gap>0)tips.add(flight("shortfall",label(slot==0?"oxidizer":"fuel"),gap));
            }
            int stock=Math.min(machine.inputTank(0).getFluidAmount(),machine.inputTank(1).getFluidAmount());
            if(cost>0 && stock>=cost) {
                int duration=FlightEntity.climbDuration(stock,cost);
                tips.add(label("climb_ticks",!moon && mx<92?duration:com.immersiveaeronautics.flight.FlightSequence.climb(moon?120:duration)));
            }
            if(!moon)tips.add(label("sides",sides.size()));
        }
    }
}
