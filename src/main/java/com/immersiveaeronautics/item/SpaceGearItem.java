package com.immersiveaeronautics.item;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.Map;

public final class SpaceGearItem extends ArmorItem {
    public static final DeferredRegister<ArmorMaterial> MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, ImmersiveAeronautics.MOD_ID);
    private static final DeferredHolder<ArmorMaterial, ArmorMaterial> MATERIAL = MATERIALS.register("space_suit",
            () -> new ArmorMaterial(Map.of(Type.HELMET, 2, Type.CHESTPLATE, 5, Type.LEGGINGS, 4, Type.BOOTS, 1),
                    9, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.of(IAContent.INSULATING_LINER.get()),
                    List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(
                            ImmersiveAeronautics.MOD_ID, "space_suit"))), 0, 0));

    private SpaceGearItem(Type type, Properties properties) {
        super(MATERIAL, type, properties.durability(type.getDurability(15)));
    }

    public static DeferredItem<SpaceGearItem> register(String name, Type type) {
        return IAContent.ITEMS.registerItem(name, properties -> new SpaceGearItem(type, properties));
    }

    public static boolean sealed(Player player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(IAContent.SPACE_HELMET.get())
                && player.getItemBySlot(EquipmentSlot.CHEST).is(IAContent.SPACE_SUIT.get())
                && player.getItemBySlot(EquipmentSlot.LEGS).is(IAContent.SPACE_LEGGINGS.get())
                && player.getItemBySlot(EquipmentSlot.FEET).is(IAContent.SPACE_BOOTS.get());
    }

    @Override public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot,
                                                     ArmorMaterial.Layer layer, boolean innerModel) {
        return slot == EquipmentSlot.CHEST ? ResourceLocation.fromNamespaceAndPath(
                ImmersiveAeronautics.MOD_ID, "textures/models/armor/space_suit_pack.png") : null;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        if (stack.is(IAContent.SPACE_SUIT.get())) {
            lines.add(Component.translatable("gui.immersive_aeronautics.oxygen_level",
                    OxygenTankItem.amount(stack), OxygenTankItem.CAPACITY));
            lines.add(Component.translatable("gui.immersive_aeronautics.chest_refill"));
        }
        lines.add(Component.translatable("gui.immersive_aeronautics.suit_hint"));
    }
}
