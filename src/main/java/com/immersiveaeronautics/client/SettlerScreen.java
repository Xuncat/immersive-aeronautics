package com.immersiveaeronautics.client;

import com.immersiveaeronautics.excavator.KreepOreItem;
import com.immersiveaeronautics.excavator.Separation;
import com.immersiveaeronautics.fluid.ThermalFluidTank;
import com.immersiveaeronautics.machine.MachineMenu;
import com.immersiveaeronautics.registry.IADataComponents;
import blusunrize.immersiveengineering.client.gui.info.EnergyInfoArea;
import blusunrize.immersiveengineering.client.gui.info.FluidInfoArea;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.immersiveaeronautics.client.PanelArt.*;
import static com.immersiveaeronautics.excavator.Separation.SPECTRUM;
import static com.immersiveaeronautics.machine.MixerSettler.*;

final class SettlerScreen extends AbstractContainerScreen<MachineMenu> {
    private record Key(int x,int width,int action) {}
    private static final int LEFT=9, PITCH=15;
    private static final List<Key> KEYS=List.of(new Key(43,12,LOWER),new Key(85,12,HIGHER),
            new Key(124,12,LESS),new Key(154,12,MORE),new Key(168,32,SIDE),new Key(202,32,CASCADE));
    private EnergyInfoArea energy;
    private final List<Component> tips=new ArrayList<>();
    private int dragging;
    private int mx,my;

    SettlerScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu,inventory,title);
        imageWidth=menu.width();
        imageHeight=menu.height();
    }

    private static Component tr(String key,Object... args){
        return Component.translatable("gui.immersive_aeronautics.sx."+key,args);
    }
    private static String pct(int permille) {
        return (permille%10==0?String.valueOf(permille/10):String.format(Locale.ROOT,"%.1f",permille/10.0))+"%";
    }
    private boolean locked(){return menu.machine.isRunning() && menu.machine.progress()>0;}
    private boolean hover(int x,int y,int w,int h){return mx>=x && mx<x+w && my>=y && my<y+h;}
    private static int cutAt(double x){return Math.clamp(Math.round((x-LEFT)/PITCH),1,14);}
    private void send(int id){
        if(!locked() && minecraft.gameMode!=null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
    }

    @Override public boolean mouseClicked(double x,double y,int button){
        double u=x-leftPos,v=y-topPos;
        if (button==0 && !locked()){
            if(u>=LEFT && u<LEFT+SPECTRUM.size()*PITCH && v>=63 && v<96){dragging=cutAt(u);return true;}
            for(var key:KEYS) if (u>=key.x && u<key.x+key.width && v>=100 && v<114){
                send(key.action);
                return true;
            }
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){
        if(dragging>0){dragging=cutAt(x-leftPos);return true;}
        return super.mouseDragged(x,y,b,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int button){
        if(dragging>0){
            if(dragging!=menu.machine.settler().cut())send(CUT+dragging);
            dragging=0;
            return true;
        }
        return super.mouseReleased(x,y,button);
    }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial){
        tips.clear();
        mx=mouseX-leftPos;
        my=mouseY-topPos;
        super.render(g,mouseX,mouseY,partial);
        renderTooltip(g,mouseX,mouseY);
        if(!tips.isEmpty() && menu.getCarried().isEmpty())g.renderComponentTooltip(font,tips,mouseX,mouseY);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y) {}

    private void gauge(GuiGraphics g,ThermalFluidTank tank,int x,String key,int tint){
        IndustrialArt.tank(g,x,12,18,36,tank,tint);
        if(!hover(x,10,18,39))return;
        var fluid=tank.getFluid();
        tips.add(tr(key).copy().withStyle(ChatFormatting.GOLD));
        FluidInfoArea.fillTooltip(fluid,tank.getCapacity(),tips::add);
        KreepOreItem.describeLiquid(fluid,tips);
    }

    private void flow(GuiGraphics g,Separation.Plan plan,float partial){
        var m=menu.machine;
        gauge(g,m.inputTank(0),10,"feedname",IN);
        gauge(g,m.inputTank(1),35,"reagent",IN);
        gauge(g,m.inputTank(2),60,"water",IN);
        gauge(g,m.outputTank(0),157,plan!=null && plan.forward()?"next":"light",OUT);
        gauge(g,m.outputTank(1),182,"heavy",OUT);
        if(!m.returnTank().isEmpty()){
            // Return run under the impeller. Keep fresh stock and the circulating batch inspectable.
            g.fill(94,42,147,44,0xff211e1c);
            g.fill(145,37,147,42,0xff211e1c);
            g.fill(95,42,146,43,GOLD);
            g.fill(145,37,146,43,GOLD);
            g.fill(95,40,96,45,GOLD);
            g.fill(94,41,95,44,GOLD);
            g.fill(93,42,94,43,GOLD);
        }
        well(g,220,10,9,48);
        if(energy==null && m.energyPort()!=null)energy=new EnergyInfoArea(221,11,m.energyPort());
        if(energy!=null){
            energy.draw(g);
            energy.fillTooltip(mx,my,tips);
        }

        // Engraved feed channel, driven paddle and discharge arrow.
        int x=97,y=32;
        well(g,84,y-2,22,6);
        for(int row=-9;row<=9;row++){
            int half=(int)Math.sqrt(90-row*row);
            g.fill(x-half,y+row,x+half+1,y+row+1,row>0?0xff9b958e:0xff201e1c);
            if(half>1)g.fill(x-half+1,y+row,x+half,y+row+1,0xff302f2e);
        }
        for(int blade=0;blade<3;blade++){
            double angle=blade*Math.TAU/3+m.driveTicks(partial)*Math.TAU/40;
            for(int i=2;i<7;i++){
                int px=x+(int)Math.round(Math.cos(angle)*i);
                int py=y+(int)Math.round(Math.sin(angle)*i);
                g.fill(px-1,py-1,px+1,py+1,0xffae7447);
                g.fill(px,py-1,px+1,py,0xffdfb578);
            }
        }
        bevel(g,x-2,y-2,4,4,0xffbdb5a5,0xff201d1a,0xff77726a);
        IndustrialArt.arrow(g,108,y,43,m.progress(),m.duration());
        well(g,83,9,69,12);
        String counter=plan==null?"— / —":plan.prior()+"→"+plan.step()+" / "+plan.needed();
        text(g,font,Component.literal(counter),84,11,67,GOLD,true);
        if(hover(82,8,71,37)){
            tips.add(title);
            if(!m.returnTank().isEmpty()){
                tips.add(tr("returning").copy().withStyle(ChatFormatting.GOLD));
                KreepOreItem.describeLiquid(m.returnTank().getFluid(),tips);
            }
            if(plan!=null){
                tips.add(tr("steps",plan.prior(),plan.step(),plan.needed()));
                tips.add(tr("estimate",plan.cost()));
            }
        }
    }

    private void spectrum(GuiGraphics g,Separation.Plan plan,int cut){
        var mix=menu.machine.settler().charge(menu.machine).get(IADataComponents.RARE_EARTHS);
        if(plan!=null){
            var split=plan.result();
            text(g,font,tr("light").copy().append(" "+pct(split.leftPurity())),10,52,72,IN,false);
            text(g,font,tr("heavy").copy().append(" "+pct(split.rightPurity())),143,52,72,OUT,true);
            text(g,font,plan.forward()?tr("forward").copy().append(" →"):Component.literal(plan.cost()+" mB"),82,52,61,WHITE,true);
            if(hover(9,49,73,13))KreepOreItem.describeLot(split.light(),tips);
            if(hover(143,49,72,13))KreepOreItem.describeLot(split.heavy(),tips);
            if(hover(82,49,61,13))tips.add(plan.forward()?tr("next"):tr("estimate",plan.cost()));
        }else text(g,font,tr(mix==null?"drag":"oneside"),10,52,204,WHITE,true);

        well(g,7,64,228,31);
        int peak=mix==null?1:mix.ppm().values().stream().mapToInt(Integer::intValue).max().orElse(1);
        for(int i=0;i<SPECTRUM.size();i++){
            var element=SPECTRUM.get(i);
            int x=LEFT+i*PITCH;
            int amount=mix==null?0:mix.ppm().getOrDefault(element,0);
            int color=i<cut?IN:OUT;
            boolean active=hover(x,64,PITCH,31);
            if(active)g.fill(x,65,x+PITCH,94,0xff47413a);
            text(g,font,Component.literal(element.symbol),x,68,PITCH,amount==0?0xff78756f:WHITE,true);
            // Tick marks below the symbols stay visible even when an element is missing.
            g.fill(x+7,88,x+8,91,0xff847d72);
            if(amount>0){
                int height=Math.max(1,Math.round(12f*amount/peak));
                g.fill(x+4,90-height,x+11,90,i<cut?0xff417294:0xffad6436);
                g.fill(x+4,90-height,x+11,91-height,color);
            }
            g.fill(x,92,x+PITCH,93,i<cut?0xff6096b5:0xffc28048);
            if(active){
                tips.add(Component.translatable("rare_earth.immersive_aeronautics."+element.getSerializedName(),element.symbol));
                tips.add(tr("clarity",Separation.clarity(i),String.format(Locale.ROOT,"%.2f",mix==null?0:100.0*amount/mix.totalPpm())));
                tips.add(tr(locked()?"locked":"drag"));
            }
        }
        int bar=LEFT+cut*PITCH;
        g.fill(bar-1,65,bar+1,94,GOLD);
        for(int d=0;d<4;d++){
            g.fill(bar-4+d,63+d,bar+4-d,64+d,GOLD);
            g.fill(bar-4+d,95-d,bar+4-d,96-d,GOLD);
        }
        g.fill(bar-3,63,bar+3,64,WHITE);
    }

    private void controls(GuiGraphics g) {
        var s=menu.machine.settler();
        text(g,font,tr("target"),8,103,34,WHITE,true);
        well(g,56,100,28,14);
        text(g,font,Component.literal(pct(s.target())),57,103,26,GOLD,true);
        text(g,font,tr("limit"),98,103,25,WHITE,true);
        well(g,137,100,16,14);
        text(g,font,Component.literal(""+s.limit()),138,103,14,WHITE,true);
        if(hover(56,100,28,14))tips.add(tr("target"));
        if(hover(137,100,16,14))tips.add(tr("limit"));
        boolean disabled=locked();
        for(var key:KEYS) {
            boolean over=hover(key.x,100,key.width,14);
            boolean hot=over&&!disabled;
            bevel(g,key.x,100,key.width,14,hot?GOLD:0xff222121,0xff98948f,0xff222121);
            bevel(g,key.x+1,101,key.width-2,12,disabled?0xff6a6866:0xffa29e93,0xff343232,
                    hot?0xff746956:disabled?0xff474545:0xff575350);
            Component label=switch(key.action){
                case LESS,LOWER -> Component.literal("-");
                case HIGHER,MORE -> Component.literal("+");
                case SIDE -> tr("mode"+s.mode());
                default -> tr(s.cascade()?"forward":"loop");
            };
            text(g,font,label,key.x+1,103,key.width-2,disabled?0xffa09d96:WHITE,true);
            if(over){
                switch(key.action){
                    case SIDE -> tips.add(tr("sideHint"));
                    case CASCADE -> tips.add(tr("cascadeHint"));
                    case HIGHER,LOWER -> tips.add(tr("target").copy().append(" "+label.getString()));
                    default -> tips.add(tr("limit").copy().append(" "+label.getString()));
                }
                if(disabled)tips.add(tr("locked"));
            }
        }
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY) {
        var machine=menu.machine;
        var s=machine.settler();
        var fluid=s.charge(machine);
        int cut=dragging==0?s.cut():dragging;
        var plan=dragging==0?s.preview(fluid):Separation.plan(fluid,cut,s.target(),s.limit(),s.mode(),s.cascade());
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        IndustrialArt.background(g,imageWidth,menu.panelHeight(),true);
        flow(g,plan,partial);
        spectrum(g,plan,cut);
        controls(g);
        var msg=switch(machine.status()){
            case "feed","oneside","solvent","dilution" -> tr(machine.status());
            case "working" -> Component.translatable("status.immersive_aeronautics.working",machine.progress(),machine.duration());
            default -> machine.statusMessage();
        };
        text(g,font,msg,10,122,193,WHITE,false);
        if(hover(10,119,193,14))tips.add(msg);
        lamp(g,207,123,!machine.isRunning()?RED:machine.status().equals("working")?GREEN:GOLD);
        IndustrialArt.redstone(g,218,120,machine.powered());
        if(hover(218,120,13,13)){
            tips.add(Component.translatable("gui.immersive_aeronautics."+(machine.inverted()?"enable_high":"enable_low")));
            tips.add(Component.translatable("gui.immersive_aeronautics.rs_hint"));
        }
        g.pose().popPose();
    }
}
