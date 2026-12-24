package com.immersiveaeronautics.registry;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.machine.*;
import com.immersiveaeronautics.habitat.AirlockDoorBlock;
import com.immersiveaeronautics.habitat.BlowerBlock;
import com.immersiveaeronautics.habitat.BlowerBlockEntity;
import com.immersiveaeronautics.habitat.HabitatAir;
import com.immersiveaeronautics.habitat.RoomBreathing;
import com.immersiveaeronautics.item.OxygenTankItem;
import com.immersiveaeronautics.item.SpaceGearItem;
import com.immersiveaeronautics.fluid.PortableBucket;
import com.immersiveaeronautics.fluid.BucketRules;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.*;
import java.util.EnumMap;
import java.util.function.Supplier;

public final class IAContent {
    public static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(ImmersiveAeronautics.MOD_ID);
    public static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(ImmersiveAeronautics.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,ImmersiveAeronautics.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,ImmersiveAeronautics.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ImmersiveAeronautics.MOD_ID);
    private static final EnumMap<MachineKind,DeferredBlock<MachineBlock>> MACHINES=new EnumMap<>(MachineKind.class);
    static { for(MachineKind kind:MachineKind.values()) {
        // The formed masters keep their block IDs for saves and templates. Only the tank is a build item.
        var block=BLOCKS.register(kind.id(),()->{
            var properties=BlockBehaviour.Properties.of().strength(4,3600000).noOcclusion();
            if (kind.industrial()) properties.dynamicShape();
            return kind==MachineKind.TANK?new InsulatedTankBlock(properties):new MachineBlock(kind,properties.requiresCorrectToolForDrops().noLootTable());
        });
        MACHINES.put(kind,block);
        if(kind==MachineKind.TANK) ITEMS.registerSimpleBlockItem(kind.id(),block);
    } }
    public static final DeferredBlock<Block> REGOLITH=lunar("regolith",Blocks.TUFF);
    public static final DeferredBlock<Block> ANORTHOSITE=lunar("anorthosite",Blocks.CALCITE);
    public static final DeferredBlock<Block> MARE_BASALT=lunar("mare_basalt",Blocks.BASALT);
    public static final DeferredBlock<Block> LUNAR_DUST=BLOCKS.register("lunar_dust",
            ()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.GRAVEL).strength(.45f)){
                @Override public void stepOn(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
                        net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.entity.Entity entity) {
                    if (level.isClientSide && entity.getDeltaMovement().horizontalDistanceSqr()>.001 && level.random.nextInt(3)==0)
                        level.addParticle(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK,state),
                                entity.getX(),entity.getY()+.05,entity.getZ(),0,.12,0);
                    super.stepOn(level,pos,state,entity);
                }
            });
    static { ITEMS.registerSimpleBlockItem("lunar_dust",LUNAR_DUST); }
    public static final DeferredBlock<Block> WATER_ICE = BLOCKS.registerSimpleBlock("water_ice",
            BlockBehaviour.Properties.ofFullCopy(Blocks.PACKED_ICE).strength(.8f).requiresCorrectToolForDrops());
    static { ITEMS.registerSimpleBlockItem("water_ice", WATER_ICE); }
    private static DeferredBlock<Block> lunar(String id,Block base) {
        var block=BLOCKS.registerSimpleBlock(id,BlockBehaviour.Properties.ofFullCopy(base));
        ITEMS.registerSimpleBlockItem(id,block);
        return block;
    }
    public static final DeferredBlock<Block> ENGINEERING_PLASTIC=material("engineering_plastic");
    public static final DeferredBlock<Block> PTFE=material("ptfe");
    public static final DeferredBlock<Block> ILMENITE_ORE=ore("ilmenite_ore");
    public static final DeferredBlock<Block> DEEPSLATE_ILMENITE_ORE=ore("deepslate_ilmenite_ore");
    public static final DeferredItem<Item> PLATE_PLASTIC=ITEMS.registerSimpleItem("plate_engineering_plastic");
    public static final DeferredItem<Item> PLATE_PTFE=ITEMS.registerSimpleItem("plate_ptfe");
    public static final DeferredItem<Item> INGOT_TITANIUM=ITEMS.registerSimpleItem("ingot_titanium");
    public static final DeferredItem<Item> DUST_VANADIUM=ITEMS.registerSimpleItem("dust_vanadium");
    public static final DeferredItem<Item> DUST_MOLYBDENUM=ITEMS.registerSimpleItem("dust_molybdenum");
    public static final DeferredItem<Item> IRON_CATALYST_PRECURSOR=ITEMS.registerSimpleItem("iron_catalyst_precursor");
    public static final DeferredItem<Item> IRON_CATALYST=ITEMS.registerSimpleItem("iron_catalyst");
    public static final DeferredItem<Item> COPPER_CATALYST_PRECURSOR=ITEMS.registerSimpleItem("copper_catalyst_precursor");
    public static final DeferredItem<Item> COPPER_CATALYST=ITEMS.registerSimpleItem("copper_catalyst");
    public static final DeferredItem<Item> NICKEL_CATALYST_PRECURSOR=ITEMS.registerSimpleItem("nickel_catalyst_precursor");
    public static final DeferredItem<Item> NICKEL_CATALYST=ITEMS.registerSimpleItem("nickel_catalyst");
    public static final DeferredItem<Item> CHROMIUM_CATALYST_PRECURSOR=ITEMS.registerSimpleItem("chromium_catalyst_precursor");
    public static final DeferredItem<Item> CHROMIUM_CATALYST=ITEMS.registerSimpleItem("chromium_catalyst");
    public static final DeferredItem<Item> INGOT_AEROSPACE_ALLOY=ITEMS.registerSimpleItem("ingot_aerospace_alloy");
    public static final DeferredItem<Item> PLATE_AEROSPACE_ALLOY=ITEMS.registerSimpleItem("plate_aerospace_alloy");
    public static final DeferredItem<Item> INGOT_HEAT_RESISTANT_ALLOY=ITEMS.registerSimpleItem("ingot_heat_resistant_alloy");
    public static final DeferredBlock<Block> SHEETMETAL_AEROSPACE_ALLOY=material("sheetmetal_aerospace_alloy");
    public static final DeferredBlock<FenceBlock> AEROSPACE_FENCE=BLOCKS.register("aerospace_alloy_fence",
            ()->new FenceBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BARS).strength(3,6).noOcclusion()));
    public static final DeferredItem<BlockItem> AEROSPACE_FENCE_ITEM=ITEMS.registerSimpleBlockItem("aerospace_alloy_fence",AEROSPACE_FENCE);
    public static final DeferredBlock<Block> CABIN_WALL=material("cabin_wall");
    public static final DeferredBlock<AirlockDoorBlock> AIRLOCK_DOOR=BLOCKS.register("airlock_door",
            () -> new AirlockDoorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_DOOR)));
    static { ITEMS.registerItem("airlock_door", props -> new DoubleHighBlockItem(AIRLOCK_DOOR.get(), props)); }
    public static final DeferredBlock<Block> REINFORCED_AVIATION_GLASS=glass("reinforced_aviation_glass");
    public static final DeferredBlock<Block> AVIATION_ENGINEERING=material("aviation_engineering");
    public static final DeferredBlock<Block> AVIATION_RS_ENGINEERING=material("aviation_rs_engineering");
    public static final DeferredItem<Item> SEAL_MOLD=ITEMS.registerSimpleItem("mold_seal");
    public static final DeferredItem<Item> STEEL_MESH=ITEMS.registerSimpleItem("steel_mesh");
    public static final DeferredItem<Item> GASKET=ITEMS.registerSimpleItem("gasket");
    public static final DeferredItem<Item> CHEMICAL_RESISTANT_SEAL=ITEMS.registerSimpleItem("chemical_resistant_seal");
    public static final DeferredItem<Item> POLYETHYLENE_YARN=ITEMS.registerSimpleItem("polyethylene_yarn");
    public static final DeferredItem<Item> WIRE_AEROSPACE_ALLOY=ITEMS.registerSimpleItem("wire_aerospace_alloy");
    public static final DeferredItem<Item> AEROSPACE_FABRIC=ITEMS.registerSimpleItem("aerospace_fabric");
    public static final DeferredItem<Item> ARAMID_FIBER=ITEMS.registerSimpleItem("aramid_fiber");
    public static final DeferredItem<Item> ARAMID_FABRIC=ITEMS.registerSimpleItem("aramid_fabric");
    public static final DeferredItem<Item> GLASS_FIBER=ITEMS.registerSimpleItem("glass_fiber");
    public static final DeferredItem<Item> INSULATING_LINER=ITEMS.registerSimpleItem("insulating_liner");
    public static final DeferredItem<Item> SUIT_LINER=ITEMS.registerSimpleItem("suit_liner");
    public static final DeferredItem<Item> COMPOSITE_PLATING=ITEMS.registerSimpleItem("composite_plating");
    public static final DeferredItem<Item> SEALED_VISOR=ITEMS.registerSimpleItem("sealed_visor");
    public static final DeferredItem<Item> STEEL_IMPELLER=ITEMS.registerSimpleItem("steel_impeller");
    public static final DeferredItem<Item> SEALED_VENT=ITEMS.registerSimpleItem("sealed_vent");
    public static final DeferredItem<Item> TANK_SHELL=ITEMS.registerSimpleItem("tank_shell");
    public static final DeferredItem<Item> AVIATION_FRAME=ITEMS.registerSimpleItem("aviation_frame");
    public static final DeferredItem<SpaceGearItem> SPACE_HELMET = SpaceGearItem.register("space_helmet",ArmorItem.Type.HELMET);
    public static final DeferredItem<SpaceGearItem> SPACE_SUIT = SpaceGearItem.register("space_suit",ArmorItem.Type.CHESTPLATE);
    public static final DeferredItem<SpaceGearItem> SPACE_LEGGINGS = SpaceGearItem.register("space_leggings",ArmorItem.Type.LEGGINGS);
    public static final DeferredItem<SpaceGearItem> SPACE_BOOTS = SpaceGearItem.register("space_boots",ArmorItem.Type.BOOTS);
    public static final DeferredItem<OxygenTankItem> OXYGEN_TANK = ITEMS.registerItem("oxygen_tank",OxygenTankItem::new);
    public static final DeferredItem<PortableBucket> PLASTIC_BUCKET=ITEMS.registerItem("plastic_bucket",PortableBucket::new);
    public static final DeferredItem<PortableBucket> COATED_BUCKET=ITEMS.registerItem("reinforced_coated_bucket",PortableBucket::new);
    public static final DeferredBlock<Block> ENGINE_BLOCK=material("engine_block");
    public static final DeferredBlock<Block> GAS_NOZZLE=material("gas_nozzle");
    public static final DeferredBlock<BlowerBlock> BLOWER=BLOCKS.register("blower", () -> new BlowerBlock(
            BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).strength(3.5f, 6).noOcclusion()
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));
    static { ITEMS.registerSimpleBlockItem("blower", BLOWER); }
    public static final Supplier<BlockEntityType<BlowerBlockEntity>> BLOWER_ENTITY=ENTITIES.register("blower",
            () -> BlockEntityType.Builder.of(BlowerBlockEntity::new, BLOWER.get()).build(null));
    public static final Supplier<BlockEntityType<MachineBlockEntity>> MACHINE_ENTITY=ENTITIES.register("machine",()->BlockEntityType.Builder.of(MachineBlockEntity::new,MACHINES.values().stream().map(Supplier::get).toArray(Block[]::new)).build(null));
    public static final Supplier<MenuType<MachineMenu>> MACHINE_MENU=MENUS.register("machine",()->IMenuTypeExtension.create((id,inventory,buf)->new MachineMenu(id,inventory,buf.readBlockPos())));
    static { TABS.register("factory",()->CreativeModeTab.builder().title(net.minecraft.network.chat.Component.translatable("itemGroup.immersive_aeronautics.factory"))
        .icon(()->new ItemStack(AVIATION_ENGINEERING.get())).displayItems((parameters,output)->{
            ITEMS.getEntries().forEach(item->output.accept(item.get()));
            filledBuckets().forEach(output::accept);
            output.accept(OxygenTankItem.full());
        }).build()); }

    public static java.util.List<ItemStack> filledBuckets() {
        var buckets = new java.util.ArrayList<ItemStack>();
        var empty=new ItemStack(COATED_BUCKET.get());
        buckets.add(PortableBucket.withContents(empty,new FluidStack(Fluids.WATER,BucketRules.CAPACITY)));
        for(var entry:IAFluids.entries())
            buckets.add(PortableBucket.withContents(empty,new FluidStack(entry.source().get(),BucketRules.CAPACITY)));
        return buckets;
    }
    private static DeferredBlock<Block> material(String id) {
        var block=BLOCKS.registerSimpleBlock(id,BlockBehaviour.Properties.of().strength(3)); ITEMS.registerSimpleBlockItem(id,block); return block;
    }
    private static DeferredBlock<Block> ore(String id) {
        var block=BLOCKS.registerSimpleBlock(id,BlockBehaviour.Properties.of().strength(4,4).requiresCorrectToolForDrops()); ITEMS.registerSimpleBlockItem(id,block); return block;
    }
    private static DeferredBlock<Block> glass(String id) {
        var block=BLOCKS.registerSimpleBlock(id,BlockBehaviour.Properties.of().strength(1,2).noOcclusion()); ITEMS.registerSimpleBlockItem(id,block); return block;
    }
    public static Block machineBlock(MachineKind kind) { return MACHINES.get(kind).get(); }
    public static void register(IEventBus bus) {
        HabitatAir.register();
        bus.addListener(RoomBreathing::register);
        ITEMS.addAlias(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID,"filled_metal_bucket"),
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("bucket"));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(PortableBucket::useFilledIron);
        SpaceGearItem.MATERIALS.register(bus);
        BLOCKS.register(bus); ITEMS.register(bus); ENTITIES.register(bus); MENUS.register(bus); TABS.register(bus);
        bus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,IAContent::capabilities);
    }
    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, BLOWER_ENTITY.get(), BlowerBlockEntity::gasPort);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, BLOWER_ENTITY.get(), BlowerBlockEntity::energyPort);
        event.registerItem(Capabilities.FluidHandler.ITEM,(stack,context)->new OxygenTankItem.Handler(stack),
                OXYGEN_TANK.get(), SPACE_SUIT.get());
        event.registerItem(Capabilities.FluidHandler.ITEM,(stack,context)->new PortableBucket.Handler(stack),
                PLASTIC_BUCKET.get(),COATED_BUCKET.get());
        // Unmodified buckets continue through NeoForge's vanilla provider.
        event.registerItem(Capabilities.FluidHandler.ITEM,(stack,context)->stack.has(IADataComponents.BUCKET_CONTENTS.get())
                ?new PortableBucket.Handler(stack):null, Items.BUCKET);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,MACHINE_ENTITY.get(),(be,side)->be.directFluidPort(side));
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,MACHINE_ENTITY.get(),(be,side)->be.directItemPort(side));
    }
    private IAContent() {}
}
