package com.immersiveaeronautics.fluid;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluids;
import java.util.Set;
import java.util.EnumSet;
import java.util.Map;

/** Container compatibility. Plain metal means the vanilla bucket; nothing here infers compatibility from temperature. */
public final class BucketRules {
    public static final int CAPACITY = 1000;

    private static final Map<ResourceLocation, EnumSet<BucketMaterial>> UNSTABLE = Map.ofEntries(
            Map.entry(ia("battery_electrolyte"), EnumSet.of(BucketMaterial.PLASTIC, BucketMaterial.COATED_METAL)),
            Map.entry(ia("dinitrogen_tetroxide"), EnumSet.of(BucketMaterial.COATED_METAL)),
            Map.entry(ia("aramid_spinning_dope"), EnumSet.of(BucketMaterial.COATED_METAL)),
            Map.entry(external("immersivetechnology", "sulfuric_acid"), EnumSet.of(BucketMaterial.COATED_METAL)),
            Map.entry(external("immersivetechnology", "nitric_acid"), EnumSet.of(BucketMaterial.COATED_METAL)),
            Map.entry(external("immersivetechnology", "chlorine"), EnumSet.of(BucketMaterial.COATED_METAL)),
            Map.entry(ia("nitrogen_dioxide"), EnumSet.of(BucketMaterial.COATED_METAL)),
            Map.entry(ia("udmh"), EnumSet.of(BucketMaterial.PLASTIC, BucketMaterial.COATED_METAL)),
            Map.entry(ia("nitrosodimethylamine"), EnumSet.of(BucketMaterial.PLASTIC, BucketMaterial.COATED_METAL)),
            Map.entry(ia("hydrofluoric_acid"), EnumSet.of(BucketMaterial.PLASTIC, BucketMaterial.COATED_METAL)),
            Map.entry(ia("tetrafluoroethylene"), EnumSet.of(BucketMaterial.PLASTIC, BucketMaterial.COATED_METAL)));

    private BucketRules() {}

    private static ResourceLocation ia(String path) { return ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, path); }
    private static ResourceLocation external(String namespace, String path) { return ResourceLocation.fromNamespaceAndPath(namespace, path); }

    public static boolean isBucket(ItemStack stack) {
        return stack.is(Items.BUCKET) || stack.is(Items.WATER_BUCKET) || stack.getItem() instanceof PortableBucket;
    }

    public static BucketMaterial materialOf(ItemStack stack) {
        if (stack.is(IAContent.PLASTIC_BUCKET.get())) return BucketMaterial.PLASTIC;
        if (stack.is(IAContent.COATED_BUCKET.get())) return BucketMaterial.COATED_METAL;
        return BucketMaterial.METAL;
    }

    // Only listed melts have a heat limitation. Cooling tiers never change the bucket rules.
    private static final Set<ResourceLocation> MELTS = Set.of(
            external("minecraft", "lava"), ia("molten_polyethylene"), ia("molten_ptfe"));

    private static ResourceLocation sourceId(Fluid fluid) {
        return BuiltInRegistries.FLUID.getKey(fluid instanceof FlowingFluid flowing ? flowing.getSource() : fluid);
    }

    public static boolean isUnstable(Fluid fluid) {
        var id = sourceId(fluid);
        return id != null && UNSTABLE.containsKey(id);
    }

    public static boolean allows(Fluid fluid, BucketMaterial material) {
        if (fluid == Fluids.EMPTY) return false;
        ResourceLocation id = sourceId(fluid);
        if (id == null) return false;
        var allowed = UNSTABLE.get(id);
        if (allowed != null) return allowed.contains(material);
        return material != BucketMaterial.PLASTIC || !MELTS.contains(id);
    }
}
