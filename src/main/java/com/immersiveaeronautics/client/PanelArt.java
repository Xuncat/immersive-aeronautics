package com.immersiveaeronautics.client;

import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/** Shared colors, text and fluid rendering, plus the spacecraft console. */
final class PanelArt {
    static final int IN=0xFF80C9ED, OUT=0xFFFFB16C, WHITE=0xFFEAE9DA, GREEN=0xFFA7E9A5,
            GREY=0xFFB9C1BC, RED=0xFFFF8969, GOLD=0xFFFFD47C, WELL=0xFF202324;
    static final ResourceLocation REFINERY=ResourceLocation.fromNamespaceAndPath("immersiveengineering","textures/gui/refinery.png");
    private PanelArt(){}

    static void bevel(GuiGraphics g,int x,int y,int w,int h,int top,int bottom,int color) {
        g.fill(x,y,x+w,y+h,bottom);
        g.fill(x,y,x+w-1,y+h-1,top);
        g.fill(x+1,y+1,x+w-1,y+h-1,color);
    }

    static void well(GuiGraphics g,int x,int y,int w,int h) {
        bevel(g,x,y,w,h,0xFF131518,0xFF898884,WELL);
    }

    static void plate(GuiGraphics g,int w,int h) {
        bevel(g,0,0,w,h,0xFF292B2D,0xFF131517,0xFF424247);
        bevel(g,1,1,w-2,h-2,0xFF858480,0xFF303033,0xFF484848);
        bevel(g,5,5,w-10,h-10,0xFF313131,0xFF757473,0xFF555554);
        g.fillGradient(6,6,w-6,h-6,0xFF5E5C5A,0xFF424346);
        for(int y=10;y<h-8;y+=13) {
            g.fill(3,y,4,y+2,0xFF95918A);
            g.fill(w-4,y,w-3,y+2,0xFF95918A);
        }
        for(int x:new int[]{2,w-6})for(int y:new int[]{2,h-6,h/2-2}) {
            bevel(g,x,y,4,4,0xFF9D9D97,0xFF252527,0xFF686765);
            g.fill(x+1,y+1,x+3,y+2,0xFF393839);
        }
    }

    static void text(GuiGraphics g, Font font,Component label,int x,int y,int width,int color,boolean center) {
        String value=label.getString();
        if (font.width(value)>width) value=font.plainSubstrByWidth(value,width-font.width("…"))+"…";
        g.drawString(font,value,x+(center?(width-font.width(value))/2:0),y,color,false);
    }

    static void lamp(GuiGraphics g,int x,int y,int color) {
        well(g,x,y,7,7);
        g.fill(x+1,y+1,x+6,y+6,color);
        g.fill(x+2,y+1,x+5,y+2,0x88FFFFFF);
        g.fill(x+1,y+5,x+6,y+6,0x55000000);
    }

    static void fluid(GuiGraphics g,int x,int y,int w,int h,FluidStack fluid,int capacity) {
        if(fluid.isEmpty())return;
        var ext=IClientFluidTypeExtensions.of(fluid.getFluid());
        var texture=ext.getStillTexture(fluid);
        int tint=ext.getTintColor(fluid);
        int fill=Math.clamp((long)h*fluid.getAmount()/Math.max(1,capacity),1,h);
        boolean gas=IAFluids.isGas(fluid);
        int top=gas?y:y+h-fill;
        if(texture!=null) {
            var sprite=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
            for(int n=0;n<fill;n+=16) {
                int tile=Math.min(16,fill-n);
                for(int dx=0;dx<w;dx+=16)
                    g.blit(x+dx,gas?top+n:y+h-n-tile,0,Math.min(16,w-dx),tile,sprite,
                            ((tint>>16)&255)/255f,((tint>>8)&255)/255f,(tint&255)/255f,1f);
            }
        } else g.fill(x,top,x+w,top+fill,tint|0xFF000000);
        int edge=gas?top+fill-1:top;
        g.fill(x,edge,x+w,edge+1,0x7BFFFFFF);
    }

    static void gauge(GuiGraphics g,int x,int y,int w,int h,FluidStack fluid,int capacity,int accent,boolean blocked) {
        well(g,x,y,w,h);
        int inner=h-4;
        fluid(g,x+2,y+2,w-4,inner,fluid,capacity);
        g.fill(x+3,y+2,x+5,y+h-2,0x22FFFFFF);
        g.fill(x+w-5,y+2,x+w-2,y+h-2,0x32000000);
        for(int n=1;n<8;n++) {
            int ty=y+2+inner*n/8;
            int len=n%2==0?5:3;
            g.fill(x+1,ty,x+1+len,ty+1,0xAD151819);
            g.fill(x+1,ty-1,x+1+len,ty,0x88FFFFFF);
        }
        g.fill(x+w/2-3,y,x+w/2+3,y+2,accent);
        if(blocked)g.renderOutline(x-1,y-1,w+2,h+2,RED);
    }

    /** Embossed keys keep vanilla focus, input handling and narration. */
    static final class Key extends Button {
        private final int edge;
        Key(int x,int y,int width,Component name,int edge,OnPress action) {
            super(x,y,width,17,name,action,DEFAULT_NARRATION);
            this.edge=edge;
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float tick) {
            int x=getX(),y=getY(),w=getWidth();
            boolean over=isHoveredOrFocused()&&active;
            g.fill(x,y,x+w,y+17,over?edge:0xFF171719);
            bevel(g,x+1,y+1,w-2,15,active?0xFF9A9991:0xFF535453,0xFF2A2929,
                    !active?0xFF414142:over?0xFF68645B:0xFF555454);
            g.fill(x+3,y+13,x+w-3,y+14,active?edge:0xFF5C5C5C);
            text(g,Minecraft.getInstance().font,getMessage(),x+2,y+4,w-4,active?WHITE:0xFF969998,true);
        }
    }

    static void orbit(GuiGraphics g,int x,int y,boolean moon) {
        g.fill(x,y,x+154,y+32,0xFF14252B);
        for(int i=0;i<154;i+=11)g.fill(x+i,y,x+i+1,y+32,0xFF203237);
        for(int i=0;i<32;i+=8)g.fill(x,y+i,x+154,y+i+1,0xFF203237);
        for(int i=0;i<30;i++) {
            int u=x+(17*i+3)%154,v=y+(13*i*i+11)%31;
            g.fill(u,v,u+1,v+1,0xFF627A7D);
        }
        for(int i=0;i<=24;i++) {
            int px=x+28+i*4,py=y+17-(i*(24-i)*11)/144;
            g.fill(px,py,px+2,py+1,GOLD);
        }
        // Cross sections of the two bodies are drawn on the navigation grid.
        for(int i=-9;i<=9;i++) {
            int w=(int)Math.sqrt(90-i*i);
            g.fill(x+16-w,y+17+i,x+17+w,y+18+i,i>5?0xFF315A75:0xFF4888AC);
            if(Math.abs(i)<=7) {
                w=(int)Math.sqrt(56-i*i);
                g.fill(x+136-w,y+17+i,x+137+w,y+18+i,i>3?0xFF898985:0xFFC1C1B5);
            }
        }
        g.fill(x+12,y+10,x+21,y+13,0xFF83B47B);
        g.fill(x+15,y+13,x+20,y+19,0xFF83B47B);
        g.fill(x+18,y+18,x+22,y+21,0xFF67976A);
        g.fill(x+9,y+13,x+13,y+16,0xFF83B47B);
        g.fill(x+12,y+8,x+21,y+9,0xFFA6D8EC);
        g.fill(x+132,y+14,x+135,y+17,0xFF92938C);
        g.fill(x+137,y+20,x+141,y+22,0xFF787A78);
        g.fill(x+138,y+12,x+140,y+14,0xFF959689);
        int origin=x+(moon?136:16);
        for(int dx:new int[]{-1,1})for(int dy:new int[]{-1,1}) {
            int xx=origin+dx*12,yy=y+17+dy*12;
            g.fill(xx-(dx==1?3:0),yy,xx+(dx==1?1:4),yy+1,GREEN);
            g.fill(xx,yy-(dy==1?3:0),xx+1,yy+(dy==1?1:4),GREEN);
        }
        for(int i=0;i<=4;i++) {
            int px=x+76+(moon?-i:i);
            g.fill(px,y+2+i,px+1,y+11-i,GOLD);
        }
    }
}
