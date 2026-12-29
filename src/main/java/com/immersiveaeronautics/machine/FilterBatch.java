package com.immersiveaeronautics.machine;

import com.immersiveaeronautics.excavator.FilterItem;
import com.immersiveaeronautics.excavator.RareEarth;
import com.immersiveaeronautics.excavator.RareEarthComposition;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.EnumMap;

import static com.immersiveaeronautics.excavator.FilterItem.*;
import static com.immersiveaeronautics.registry.IADataComponents.*;

/** Simulation uses copies only. Roll once after the last paid tick, never on a capacity probe. */
public record FilterBatch(ItemStack cartridge, ItemStack[] outputs, boolean leaching, int blocked) {
    static final int SPARE=2, MOUNT=3, REJECT=6;

    public static FilterBatch plan(ItemStackHandler inv, RareEarthComposition feed, boolean leaching) {
        var filter=inv.getStackInSlot(MOUNT).copy();
        var out=new ItemStack[]{inv.getStackInSlot(4).copy(),inv.getStackInSlot(5).copy()};
        if(!filter.is(IAContent.FILTER.get()) || feed==null)
            return new FilterBatch(filter,out,leaching,1<<4);
        boolean fits=true;
        if(leaching){
            int residue=filter.getOrDefault(FILTER_RESIDUE,0)+ROCK-feed.totalPpm();
            if(residue>=ROCK)fits=place(out,new ItemStack(IAContent.LEACH_RESIDUE.get()));
            if(residue%ROCK==0)filter.remove(FILTER_RESIDUE);
            else filter.set(FILTER_RESIDUE,residue%ROCK);
        }else{
            var pool=new EnumMap<RareEarth,Integer>(RareEarth.class);
            pool.putAll(feed.ppm());
            var retained=filter.remove(RARE_EARTHS);
            if(retained!=null)retained.ppm().forEach((e,n)->pool.merge(e,n,Integer::sum));
            int total=feed.totalPpm()+(retained==null?0:retained.totalPpm());
            while(total>=CAKE){
                var cake=new ItemStack(IAContent.PRECIPITATE.get());
                cake.set(RARE_EARTHS,withdraw(pool,total));
                if(!place(out,cake)){fits=false;break;}
                total-=CAKE;
            }
            if(fits && total>0)filter.set(RARE_EARTHS,new RareEarthComposition(pool));
        }
        return new FilterBatch(filter,out,leaching,fits?0:0x30);
    }

    // Round cumulative shares. Subtract exactly what the cake received, including trace elements.
    private static RareEarthComposition withdraw(EnumMap<RareEarth,Integer> pool,int total){
        var cake=new EnumMap<RareEarth,Integer>(RareEarth.class);
        long sum=0;
        int taken=0;
        var it=pool.entrySet().iterator();
        while(it.hasNext()){
            var entry=it.next();
            int amount=entry.getValue();
            sum+=amount;
            int end=(int)((sum*CAKE+total/2)/total);
            int part=end-taken;
            if(part>0)cake.put(entry.getKey(),part);
            if(amount==part)it.remove();
            else entry.setValue(amount-part);
            taken=end;
        }
        return new RareEarthComposition(cake);
    }

    private static boolean place(ItemStack[] out,ItemStack unit){
        for(var slot:out)if(ItemStack.isSameItemSameComponents(slot,unit) && slot.getCount()<slot.getMaxStackSize()){
            slot.grow(1);
            return true;
        }
        for(int i=0;i<out.length;i++)if(out[i].isEmpty()){
            out[i]=unit;
            return true;
        }
        return false;
    }

    public void settle(ItemStackHandler inv,int roll){
        if(blocked!=0)throw new IllegalStateException("Filter output blocked");
        for(int i=0;i<outputs.length;i++)inv.setStackInSlot(4+i,outputs[i]);
        boolean failed=roll<(leaching?2:1);
        inv.setStackInSlot(MOUNT,failed?changeState(cartridge,true):cartridge);
        if(failed)replace(inv);
    }

    /** Only transfer solids onto a clean spare, leaving the old housing available for repair. */
    static boolean replace(ItemStackHandler inv){
        var old=inv.getStackInSlot(MOUNT);
        var spare=inv.getStackInSlot(SPARE);
        if(!old.is(IAContent.BROKEN_FILTER.get()) || !FilterItem.clean(spare)
                || !inv.getStackInSlot(REJECT).isEmpty())return false;
        var next=spare.copy();
        if(old.has(RARE_EARTHS))next.set(RARE_EARTHS,old.get(RARE_EARTHS));
        if(old.has(FILTER_RESIDUE))next.set(FILTER_RESIDUE,old.get(FILTER_RESIDUE));
        var shell=old.copy();
        shell.remove(RARE_EARTHS);
        shell.remove(FILTER_RESIDUE);
        inv.setStackInSlot(SPARE,ItemStack.EMPTY);
        inv.setStackInSlot(MOUNT,next);
        inv.setStackInSlot(REJECT,shell);
        return true;
    }
}
