package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.item.OxygenTankItem;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** The pack follows the chest pose, including while crouched or seated. */
@EventBusSubscriber(modid = ImmersiveAeronautics.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class SpaceSuitPack implements IClientItemExtensions {
    private HumanoidArmorModel<LivingEntity> model;

    @SubscribeEvent
    public static void register(RegisterClientExtensionsEvent event) {
        event.registerItem(new SpaceSuitPack(), IAContent.SPACE_SUIT.get());
    }

    @Override public HumanoidModel<?> getHumanoidArmorModel(LivingEntity wearer, ItemStack stack,
                                                           EquipmentSlot slot, HumanoidModel<?> original) {
        if (slot != EquipmentSlot.CHEST) return original;
        if (model == null) model = createModel();
        int oxygen = OxygenTankItem.amount(stack);
        model.body.getChild("ready").visible = oxygen > OxygenTankItem.LOW;
        model.body.getChild("low").visible = oxygen > 0 && oxygen <= OxygenTankItem.LOW;
        model.body.getChild("empty").visible = oxygen == 0;
        return model;
    }

    private static HumanoidArmorModel<LivingEntity> createModel() {
        var mesh = HumanoidArmorModel.createBodyLayer(new CubeDeformation(1));
        var body = mesh.getRoot().getChild("body");
        var pack = CubeListBuilder.create()
                .texOffs(0,32).addBox(-4,0,2.9f,8,11,1)
                .texOffs(26,46).addBox(-3,0,4.65f,6,1,1)
                .texOffs(46,32).addBox(-.5f,.75f,4,1,10,1);
        for (int side : new int[]{-1, 1}) {
            float x = side * 2;
            pack.texOffs(20,32).addBox(x-1.5f,1.5f,3.8f,3,8,3)
                .texOffs(34,32).addBox(x-1,.5f,4.3f,2,10,2)
                .texOffs(42,46).addBox(x-.5f,-.5f,4.75f,1,2,1)
                .texOffs(28,51).addBox(side*3.6f-.5f,-.55f,.4f,1,1,5);
        }
        for (int y : new int[]{3, 8})
            pack.texOffs(0,46).addBox(-4,y,3.15f,8,1,4,new CubeDeformation(.04f));
        body.addOrReplaceChild("pack", pack, PartPose.ZERO);
        int v = 46;
        for (String lamp : new String[]{"ready", "low", "empty"}) {
            body.addOrReplaceChild(lamp, CubeListBuilder.create().texOffs(50,v)
                    .addBox(-.5f,3,6.3f,1,1,1), PartPose.ZERO);
            v += 4;
        }
        return new HumanoidArmorModel<>(LayerDefinition.create(mesh,64,64).bakeRoot());
    }
}
