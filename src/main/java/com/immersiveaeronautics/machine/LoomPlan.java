package com.immersiveaeronautics.machine;

import com.immersiveaeronautics.recipe.FactoryRecipe;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.Arrays;

/** Three slots supply up to three demands. Reverse edges let an exact ingredient
 * reclaim a stack provisionally allocated to a broader tag. */
public record LoomPlan(int[] take, int[] missing, boolean compatible) {
    public boolean complete() {
        return compatible && Arrays.stream(missing).sum()==0;
    }

    public static LoomPlan allocate(FactoryRecipe recipe,IItemHandler slots) {
        // source 0, slots 1..3, ingredients 4..6, sink 7
        int[][] capacity=new int[8][8];
        int size=recipe.items().size();
        for(int k=0;k<size;k++)capacity[4+k][7]=recipe.items().get(k).count();
        boolean compatible=true;
        for(int i=0;i<3;i++) {
            var stack=slots.getStackInSlot(i);
            if(stack.isEmpty())continue;
            capacity[0][1+i]=stack.getCount();
            boolean fits=false;
            for(int k=0;k<size;k++)if(recipe.items().get(k).accepts(stack)) {
                capacity[1+i][4+k]=stack.getCount();
                fits=true;
            }
            compatible &= fits;
        }
        int[] parent=new int[8], queue=new int[8];
        while(true) {
            Arrays.fill(parent,-1);
            parent[0]=0;
            int end=1;
            queue[0]=0;
            for(int p=0;p<end && parent[7]<0;p++) {
                int u=queue[p];
                for(int v=1;v<8;v++)if(parent[v]<0 && capacity[u][v]>0) {
                    parent[v]=u;
                    queue[end++]=v;
                }
            }
            if(parent[7]<0)break;
            int amount=Integer.MAX_VALUE;
            for(int v=7;v!=0;v=parent[v])amount=Math.min(amount,capacity[parent[v]][v]);
            for(int v=7;v!=0;v=parent[v]) {
                capacity[parent[v]][v]-=amount;
                capacity[v][parent[v]]+=amount;
            }
        }
        int[] take=new int[3],missing=new int[size];
        for(int i=0;i<3;i++)take[i]=capacity[i+1][0];
        for(int k=0;k<size;k++)missing[k]=capacity[4+k][7];
        return new LoomPlan(take,missing,compatible);
    }

    /** Prefer the illustrated slot, but tolerate another recipe having previously
     * placed the shared input elsewhere. Keep a free lane for each missing kind. */
    public static boolean accepts(FactoryRecipe r,IItemHandler slots,int slot,ItemStack stack) {
        if(stack.isEmpty() || r.items().stream().noneMatch(s->s.accepts(stack)))return false;
        for(int i=0;i<3;i++){
            var existing=slots.getStackInSlot(i);
            if(!existing.isEmpty() && r.items().stream().noneMatch(s->s.accepts(existing)))return false;
        }
        var existing=slots.getStackInSlot(slot);
        if(!existing.isEmpty())return ItemStack.isSameItemSameComponents(existing,stack);

        var plan=allocate(r,slots);
        int preferred=-1, free=0, needed=0;
        boolean contributes=false;
        for(int i=0;i<3;i++) {
            var current=slots.getStackInSlot(i);
            if(current.isEmpty())free++;
            else if(ItemStack.isSameItemSameComponents(current,stack)
                    && current.getCount()<Math.min(64,current.getMaxStackSize()))return false;
        }
        for(int k=0;k<plan.missing.length;k++){
            if(plan.missing[k]==0)continue;
            needed++;
            var spec=r.items().get(k);
            if(!spec.accepts(stack))continue;
            contributes=true;
            if(slots.getStackInSlot(k).isEmpty() && (preferred<0 || !spec.item().startsWith("#")))preferred=k;
        }
        if(preferred>=0)return slot==preferred;
        if(!contributes)return false;
        // With all three lanes committed, topping up a tag with another variant
        // must not take the last free lane from an entirely absent ingredient.
        if(free<needed){
            for(int k=0;k<plan.missing.length;k++){
                var spec=r.items().get(k);
                if(plan.missing[k]==spec.count() && spec.accepts(stack))return true;
            }
            return false;
        }
        return true;
    }
}
