package com.immersiveaeronautics.registry;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.fluid.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.FlowingFluid;
import net.neoforged.neoforge.registries.DeferredBlock;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** One process ID per material. Only liquids have world blocks and distinct flowing states. */
public final class IAFluids {
	private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ImmersiveAeronautics.MOD_ID);
	private static final DeferredRegister<FluidType> TYPES =
			DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, ImmersiveAeronautics.MOD_ID);
	private static final DeferredRegister<Fluid> FLUIDS =
			DeferredRegister.create(Registries.FLUID, ImmersiveAeronautics.MOD_ID);
	private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();
	private static final Set<ResourceLocation> EXTERNAL_GASES = Set.of(
			ResourceLocation.fromNamespaceAndPath("immersivetechnology", "hydrogen"),
			ResourceLocation.fromNamespaceAndPath("immersivetechnology", "carbon_dioxide"),
			ResourceLocation.fromNamespaceAndPath("immersivetechnology", "chlorine"),
			ResourceLocation.fromNamespaceAndPath("immersivepetroleum", "petroleum_gas"));

	static {
		add("air", true, 0xFFD1E8EF);
		add("liquid_air", false, 0xFF9BD9F0);
		add("nitrogen", true, 0xFFC6BFE8);
		add("oxygen", true, 0xFFA1CFF5);
		add("argon", true, 0xFFD6B0E8);
		add("carbon_monoxide", true, 0xFFB6B8AC);
		add("methanol", false, 0xFFDFEFE8);
        add("battery_electrolyte", false, 0xFFBBC7AF);
        add("phosphoric_acid", false, 0xFFE1D5AA);
        add("extractant", false, 0xFFE9983E);
        add("rare_earth_solution", false, 0xFF63BBB0);
		add("ammonia", true, 0xFFD7E7A0);
		add("compound_refrigerant", true, 0xFF67DED5);
		add("dimethylamine", true, 0xFFE6D7A9);
		add("dinitrogen_tetroxide", false, 0xFFB47543);
		add("udmh", false, 0xFFE3C784);
		add("nitrosodimethylamine", false, 0xFFD2CD55);
		add("biogas", true, 0xFFA2B883);
		add("hydrofluoric_acid", false, 0xFFB9E6CD);
		add("tetrafluoroethylene", true, 0xFFBFDBD1);
		add("ethylene", true, 0xFFE1DBB2);
		add("mixed_aromatics", false, 0xFFDFA860);
		add("aramid_spinning_dope", false, 0xFFC49329);
		add("molten_polyethylene", false, 0xFFF2D9B6);
		add("molten_ptfe", false, 0xFFF1EEE6);
		add("nitrogen_monoxide", true, 0xFFB2C6CE);
		add("nitrogen_dioxide", true, 0xFFA45D38);
	}

	private IAFluids() {}

	private static void add(String path, boolean gas, int color) {
		int temperature = path.startsWith("molten_") ? 600 : path.equals("liquid_air") ? 80 : 300;
		DeferredHolder<FluidType, FluidType> type = TYPES.register(path, () -> new FluidType(
				FluidType.Properties.create()
						.descriptionId("fluid." + ImmersiveAeronautics.MOD_ID + "." + path)
						.density(gas ? -1 : 1000).temperature(temperature)) {
			@Override
			public ItemStack getBucket(FluidStack stack) {
				if (!BucketRules.allows(stack.getFluid(), BucketMaterial.METAL)) return ItemStack.EMPTY;
				return PortableBucket.withContents(new ItemStack(Items.BUCKET), stack.copyWithAmount(BucketRules.CAPACITY));
			}
		});
		DeferredBlock<WorldLiquid> block = gas ? null : BLOCKS.register(path,
				() -> new WorldLiquid((FlowingFluid)get(path)));
		var properties = new BaseFlowingFluid.Properties(type, () -> get(path),
				() -> gas ? get(path) : ENTRIES.get(path).flowing().get());
		if (!gas) properties.block(block).tickRate(path.startsWith("molten_") ? 20 : 5)
				.levelDecreasePerBlock(path.startsWith("molten_") ? 2 : 1);
		DeferredHolder<Fluid, BaseFlowingFluid.Source> source = FLUIDS.register(path,
				() -> new BaseFlowingFluid.Source(properties));
		var flowing = gas ? null : FLUIDS.register("flowing_"+path, () -> new BaseFlowingFluid.Flowing(properties));
		ENTRIES.put(path, new Entry(path, gas, color, type, source, flowing));
	}

	public static boolean placeable(Fluid fluid) {
		ResourceLocation id = BuiltInRegistries.FLUID.getKey(fluid);
		return id != null && id.getNamespace().equals(ImmersiveAeronautics.MOD_ID)
				&& ENTRIES.containsKey(id.getPath()) && !ENTRIES.get(id.getPath()).gas();
	}

	public static void register(IEventBus bus) {
		TYPES.register(bus);
		FLUIDS.register(bus);
		BLOCKS.register(bus);
	}

	/** Looks up an IA path, or a fully qualified external fluid ID. Unknown IDs are errors. */
	public static Fluid get(String path) {
		ResourceLocation id = ResourceLocation.parse(path.contains(":") ? path : ImmersiveAeronautics.MOD_ID + ":" + path);
		if (id.getNamespace().equals(ImmersiveAeronautics.MOD_ID)) {
			Entry entry = ENTRIES.get(id.getPath());
			if (entry != null)
				return entry.source().get();
		}
		if (!BuiltInRegistries.FLUID.containsKey(id))
			throw new IllegalArgumentException("Unknown fluid: " + id);
		return BuiltInRegistries.FLUID.get(id);
	}

	/** Material classification, never inferred from the temperature component or heat level. */
	public static boolean isGas(FluidStack stack) {
		if (stack.isEmpty())
			return false;
		ResourceLocation id = BuiltInRegistries.FLUID.getKey(stack.getFluid());
		if (id == null)
			return false;
		if (id.getNamespace().equals(ImmersiveAeronautics.MOD_ID)) {
			Entry entry = ENTRIES.get(id.getPath());
			return entry != null && entry.gas();
		}
		return EXTERNAL_GASES.contains(id);
	}

	public static Collection<Entry> entries() {
		return Collections.unmodifiableCollection(ENTRIES.values());
	}

	public record Entry(String path, boolean gas, int color,
			DeferredHolder<FluidType, FluidType> type,
			DeferredHolder<Fluid, BaseFlowingFluid.Source> source,
			DeferredHolder<Fluid, BaseFlowingFluid.Flowing> flowing) {}
}
