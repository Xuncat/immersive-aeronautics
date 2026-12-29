package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.api.crafting.ClocheRecipe;
import blusunrize.immersiveengineering.common.blocks.metal.ClocheBlockEntity;
import com.immersiveaeronautics.genetics.CropHarvest;
import com.immersiveaeronautics.genetics.Genome;
import com.immersiveaeronautics.registry.IADataComponents;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Objects;

@Mixin(value = ClocheBlockEntity.class, remap = false)
abstract class ClocheHarvestMixin {
    @Shadow private float growth;
    @Unique private Genome ia$line;
    @Unique private NonNullList<ItemStack> ia$pending;

    @Unique private ClocheBlockEntity ia$cloche() { return (ClocheBlockEntity)(Object)this; }

    @Inject(method = "tickServer", at = @At("HEAD"))
    private void ia$checkSeed(CallbackInfo ci) {
        var line = CropHarvest.recorded(ia$cloche().getInventory().get(ClocheBlockEntity.SLOT_SEED));
        if (Objects.equals(line, ia$line)) return;
        // Never transfer an almost completed grow or blocked products to a different line.
        growth = 0;
        ia$line = line;
        ia$pending = null;
        ia$cloche().setChanged();
    }

    @ModifyExpressionValue(method = {"tickClient", "tickServer"}, at = @At(value = "FIELD",
            target = "Lblusunrize/immersiveengineering/common/blocks/metal/ClocheBlockEntity;fertilizerMod:F",
            opcode = Opcodes.GETFIELD, ordinal = 0), require = 2)
    private float ia$growth(float base) {
        return CropHarvest.growth(CropHarvest.recorded(ia$cloche().getInventory().get(ClocheBlockEntity.SLOT_SEED)), base);
    }

    @ModifyExpressionValue(method = "tickServer", slice = @Slice(from = @At(value = "FIELD",
            target = "Lblusunrize/immersiveengineering/common/config/IEServerConfig$Machines;cloche_fluid:Lnet/neoforged/neoforge/common/ModConfigSpec$IntValue;")),
            at = @At(value = "INVOKE", target = "Ljava/lang/Integer;intValue()I", ordinal = 0))
    private int ia$water(int amount) {
        return CropHarvest.water(ia$line, amount);
    }

    // Recipes can share stacks. Older saves can also have a recorded seed waiting for output space.
    @Unique private NonNullList<ItemStack> ia$products(Iterable<ItemStack> outputs) {
        var products = NonNullList.<ItemStack>create();
        for (var stack : outputs) {
            var product = stack.copy();
            if (product.has(IADataComponents.GENOME) && Genome.Crop.of(product) == ia$line.crop())
                product.remove(IADataComponents.GENOME);
            products.add(product);
        }
        return products;
    }

    @WrapOperation(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/api/crafting/ClocheRecipe;getOutputs(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/core/NonNullList;"))
    private NonNullList<ItemStack> ia$harvest(ClocheRecipe recipe, ItemStack seed, ItemStack soil,
                                               Operation<NonNullList<ItemStack>> original) {
        if (ia$line == null) return original.call(recipe, seed, soil);
        if (ia$pending == null) {
            var outputs = original.call(recipe, seed, soil);
            ia$pending = ia$products(outputs);
            CropHarvest.applyBonuses(ia$pending, ia$line, ia$cloche().getLevel().random);
            // A custom four-output recipe must not deadlock on a fifth product.
            if (outputs.size() >= 4 && ia$pending.size() > outputs.size()) ia$pending.removeLast();
            ia$cloche().setChanged();
        }
        return ia$pending;
    }

    // IE resets growth here only after its own capacity check and all four output slots are updated.
    @Inject(method = "tickServer", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, ordinal = 0,
            target = "Lblusunrize/immersiveengineering/common/blocks/metal/ClocheBlockEntity;growth:F", shift = At.Shift.AFTER))
    private void ia$delivered(CallbackInfo ci) {
        if (ia$pending == null) return;
        ia$pending = null;
        ia$cloche().setChanged();
    }

    @Inject(method = "writeCustomNBT", at = @At("TAIL"))
    private void ia$write(CompoundTag tag, boolean sync, HolderLookup.Provider lookup, CallbackInfo ci) {
        if (sync || ia$line == null) return;
        tag.put("ia_line", Genome.CODEC.encodeStart(NbtOps.INSTANCE, ia$line).getOrThrow());
        if (ia$pending != null)
            tag.put("ia_harvest", ItemStack.CODEC.listOf().encodeStart(lookup.createSerializationContext(NbtOps.INSTANCE),
                    ia$pending).getOrThrow());
    }

    @Inject(method = "readCustomNBT", at = @At("TAIL"))
    private void ia$read(CompoundTag tag, boolean sync, HolderLookup.Provider lookup, CallbackInfo ci) {
        if (sync) return;
        ia$line = tag.contains("ia_line") ? Genome.CODEC.parse(NbtOps.INSTANCE, tag.get("ia_line")).result().orElse(null) : null;
        ia$pending = null;
        if (ia$line != null && tag.contains("ia_harvest")) {
            var items = ItemStack.CODEC.listOf().parse(lookup.createSerializationContext(NbtOps.INSTANCE),
                    tag.get("ia_harvest")).result().orElse(null);
            if (items != null) ia$pending = ia$products(items);
        }
    }
}
