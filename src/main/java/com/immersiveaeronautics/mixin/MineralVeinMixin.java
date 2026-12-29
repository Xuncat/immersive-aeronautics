package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.api.excavator.MineralVein;
import com.immersiveaeronautics.excavator.VeinRules;
import com.immersiveaeronautics.excavator.Kreep;
import com.immersiveaeronautics.excavator.RareEarthComposition;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MineralVein.class, remap = false)
abstract class MineralVeinMixin implements VeinRules.Sized, Kreep.Assayed {
    @Unique private static final String IA_COMPOSITION = "immersive_aeronautics:rare_earths";
    @Unique private RareEarthComposition ia$composition;

    @Override public RareEarthComposition ia$composition() { return ia$composition; }
    @Override public void ia$setComposition(RareEarthComposition composition) { ia$composition = composition; }

    @Unique private VeinRules.Size ia$size;
    @Unique private static final String IA_SIZE = "immersive_aeronautics:size";

    @Override public VeinRules.Size ia$size() {
        if (ia$size == null) ia$size = VeinRules.roll((MineralVein)(Object)this);
        return ia$size;
    }

    @Override public void ia$restoreSize(VeinRules.Size size) { ia$size = size; }

    @Inject(method = "isDepleted", at = @At("HEAD"), cancellable = true)
    private void ia$useCapacity(CallbackInfoReturnable<Boolean> result) {
        if (VeinRules.enabled())
            result.setReturnValue(VeinRules.remaining((MineralVein)(Object)this) == 0);
    }

    @Inject(method = "writeToNBT", at = @At("RETURN"))
    private void ia$saveVeinData(CallbackInfoReturnable<CompoundTag> result) {
        if (ia$composition != null)
            result.getReturnValue().put(IA_COMPOSITION, RareEarthComposition.CODEC.encodeStart(NbtOps.INSTANCE, ia$composition).getOrThrow());
        if (ia$size != null || VeinRules.enabled())
            result.getReturnValue().putInt(IA_SIZE, ia$size().ordinal());
    }

    @Inject(method = "readFromNBT", at = @At("RETURN"))
    private static void ia$loadVeinData(CompoundTag tag, CallbackInfoReturnable<MineralVein> result) {
        if (tag.contains(IA_COMPOSITION, Tag.TAG_COMPOUND))
            RareEarthComposition.CODEC.parse(NbtOps.INSTANCE, tag.get(IA_COMPOSITION)).result()
                    .ifPresent(((Kreep.Assayed)result.getReturnValue())::ia$setComposition);
        if (tag.contains(IA_SIZE, Tag.TAG_INT))
            ((VeinRules.Sized)result.getReturnValue()).ia$restoreSize(VeinRules.fromIndex(tag.getInt(IA_SIZE)));
    }
}
