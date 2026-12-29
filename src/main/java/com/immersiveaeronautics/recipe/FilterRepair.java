package com.immersiveaeronautics.recipe;

import com.immersiveaeronautics.excavator.FilterItem;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IARecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

/** The preview is empty of solids. Crafting always returns the actual filter's contents. */
public final class FilterRepair extends CustomRecipe {
    public FilterRepair(CraftingBookCategory category) { super(category); }

    private ItemStack filter(CraftingInput grid) {
        ItemStack broken=ItemStack.EMPTY;
        boolean plate=false;
        for(int i=0;i<grid.size();i++){
            var stack=grid.getItem(i);
            if(stack.isEmpty())continue;
            if(broken.isEmpty() && stack.is(IAContent.BROKEN_FILTER.get()))broken=stack;
            else if(!plate && stack.is(IAContent.PLATE_PTFE.get()))plate=true;
            else return ItemStack.EMPTY;
        }
        return plate?broken:ItemStack.EMPTY;
    }

    @Override public boolean matches(CraftingInput grid, Level level) { return !filter(grid).isEmpty(); }
    @Override public ItemStack assemble(CraftingInput grid, HolderLookup.Provider lookup) {
        var broken=filter(grid);
        return broken.isEmpty()?ItemStack.EMPTY:FilterItem.changeState(broken,false);
    }
    @Override public boolean canCraftInDimensions(int width,int height) { return width*height>=2; }
    @Override public NonNullList<Ingredient> getIngredients() {
        return NonNullList.of(Ingredient.EMPTY,Ingredient.of(IAContent.BROKEN_FILTER.get()),Ingredient.of(IAContent.PLATE_PTFE.get()));
    }
    @Override public ItemStack getResultItem(HolderLookup.Provider lookup) { return new ItemStack(IAContent.FILTER.get()); }
    @Override public RecipeSerializer<?> getSerializer() { return IARecipes.FILTER_REPAIR.get(); }
}
