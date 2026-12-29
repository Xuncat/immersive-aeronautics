package com.immersiveaeronautics.recipe;

import com.mojang.serialization.Codec;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.registry.IARecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.List;

/** The recipe describes a whole batch, never an independently payable output. */
public record FactoryRecipe(String machine, List<FluidSpec> inputs, List<FluidSpec> results,
        List<ItemSpec> items, List<ItemSpec> itemResults, String catalyst, String lining, int time, int energy)
        implements Recipe<RecipeInput> {
    // IE-style item/tag objects, plus the original string format for saved batches.
    private static final Codec<String> CATALYST=Codec.either(
            Codec.STRING.fieldOf("item").codec(),Codec.STRING.fieldOf("tag").codec()
    ).xmap(e->e.map(id->id,tag->"#"+tag),
            id->id.startsWith("#")?Either.right(id.substring(1)):Either.left(id));
    private static MapCodec<String> ingredient(String field) {
        return MapCodec.assumeMapUnsafe(Codec.xor(Codec.STRING.fieldOf(field).codec(),Codec.STRING.fieldOf("tag").codec())
                .xmap(e->e.map(id->id,tag->"#"+tag),
                        id->id.startsWith("#")?Either.right(id.substring(1)):Either.left(id)));
    }
    private static ResourceLocation key(String id) {
        return ResourceLocation.parse(id.startsWith("#") ? id.substring(1) : id);
    }
    public static final MapCodec<FactoryRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        Codec.STRING.fieldOf("machine").forGetter(FactoryRecipe::machine),
        FluidSpec.CODEC.listOf().fieldOf("inputs").forGetter(FactoryRecipe::inputs),
        FluidSpec.CODEC.listOf().fieldOf("results").forGetter(FactoryRecipe::results),
        ItemSpec.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(FactoryRecipe::items),
        ItemSpec.CODEC.listOf().optionalFieldOf("item_results", List.of()).forGetter(FactoryRecipe::itemResults),
        Codec.withAlternative(CATALYST,Codec.STRING).optionalFieldOf("catalyst", "").forGetter(FactoryRecipe::catalyst),
        Codec.STRING.optionalFieldOf("lining", "pe").forGetter(FactoryRecipe::lining),
        Codec.intRange(1, 120000).fieldOf("time").forGetter(FactoryRecipe::time),
        Codec.intRange(1, 1000000).fieldOf("energy").forGetter(FactoryRecipe::energy)
    ).apply(i, FactoryRecipe::new));
    public FactoryRecipe {
        inputs = List.copyOf(inputs); results = List.copyOf(results);
        items = List.copyOf(items); itemResults = List.copyOf(itemResults);
        if (!catalyst.isEmpty()) ResourceLocation.parse(catalyst.startsWith("#") ? catalyst.substring(1) : catalyst);
        if (inputs.size() > 3 || results.size() > 4 || items.size() > 3 || itemResults.size() > 3)
            throw new IllegalArgumentException("Factory recipe exceeds machine slot count");
        boolean textile = machine.equals("spinning_machine") || machine.equals("industrial_loom");
        if (results.stream().anyMatch(f->f.fluid.startsWith("#")) || itemResults.stream().anyMatch(i->i.item.startsWith("#"))
                || !textile && (inputs.stream().anyMatch(f->f.fluid.startsWith("#")) || items.stream().anyMatch(i->i.item.startsWith("#"))))
            throw new IllegalArgumentException("Only textile inputs may use ingredient tags");
        // Textile machines have one product slot, no catalyst and no liquid outlet.
        if (textile) {
            boolean spinner = machine.equals("spinning_machine");
            if (!catalyst.isEmpty() || !results.isEmpty() || itemResults.size()!=1 || !lining.equals("pe")
                    || (spinner ? inputs.size()!=1 || inputs.getFirst().amount()>com.immersiveaeronautics.machine.MachineBlockEntity.CAPACITY || !items.isEmpty() : !inputs.isEmpty() || items.isEmpty()))
                throw new IllegalArgumentException("Recipe does not fit " + machine);
        }
        if (time < 1 || energy < 1 || !List.of("pe", "ptfe").contains(lining))
            throw new IllegalArgumentException("Invalid factory recipe settings");
    }
    public boolean usesFilter() {
        return catalyst.equals("immersive_aeronautics:ptfe_filter");
    }
    public boolean needsCompound() {
        return machine.equals("compressor") && inputs.size()==1 && results.size()==1
                && inputs.getFirst().temperature().equals("ambient") && results.getFirst().temperature().equals("cryogenic");
    }

    // Resolve tags on demand so a datapack reload also changes the choices in the viewer.
    private TagKey<Item> catalystTag() {
        return TagKey.create(Registries.ITEM, ResourceLocation.parse(catalyst.substring(1)));
    }
    public boolean acceptsCatalyst(ItemStack stack) {
        if (stack.isEmpty() || catalyst.isEmpty()) return false;
        return catalyst.startsWith("#") ? stack.is(catalystTag())
                : stack.is(BuiltInRegistries.ITEM.get(ResourceLocation.parse(catalyst)));
    }
    public List<ItemStack> catalystOptions() {
        if (catalyst.isEmpty()) return List.of();
        if (catalyst.startsWith("#")) return BuiltInRegistries.ITEM.getTag(catalystTag())
                .stream().flatMap(set->set.stream()).map(item->new ItemStack(item.value())).toList();
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(catalyst)).stream().map(ItemStack::new).toList();
    }

    public record FluidSpec(String fluid, int amount, String temperature) {
        public static final Codec<FluidSpec> CODEC = RecordCodecBuilder.create(i -> i.group(
            ingredient("fluid").forGetter(FluidSpec::fluid),
            Codec.intRange(1, 1000000).fieldOf("amount").forGetter(FluidSpec::amount),
            Codec.STRING.optionalFieldOf("temperature", "ambient").forGetter(FluidSpec::temperature)
        ).apply(i, FluidSpec::new));
        public FluidSpec {
            key(fluid);
            if (!List.of("ambient", "cool", "cryogenic").contains(temperature) || amount < 1)
                throw new IllegalArgumentException("Invalid fluid ingredient");
        }
        public List<FluidStack> options() {
            if (!fluid.startsWith("#")) {
                var value=stack();
                return value.isEmpty()?List.of():List.of(value);
            }
            return BuiltInRegistries.FLUID.getTag(TagKey.create(Registries.FLUID,key(fluid)))
                    .stream().flatMap(set->set.stream()).map(h->make(h.value()))
                    .filter(s->!s.isEmpty()).toList();
        }
        public boolean accepts(FluidStack actual) {
            if (actual.isEmpty()) return false;
            boolean type=fluid.startsWith("#") ? actual.is(TagKey.create(Registries.FLUID,key(fluid)))
                    : actual.getFluid()==BuiltInRegistries.FLUID.get(key(fluid));
            if (fluid.equals("immersive_aeronautics:rare_earth_solution"))
                return type && com.immersiveaeronautics.excavator.Separation.solution(actual)
                        && !actual.has(com.immersiveaeronautics.registry.IADataComponents.EXTRACTION_STAGE);
            return type && FluidStack.isSameFluidSameComponents(
                    TemperatureTier.apply(actual,TemperatureTier.of(actual)),make(actual.getFluid()));
        }
        public FluidStack stack() {
            if (fluid.startsWith("#")) return options().stream().findFirst().orElse(FluidStack.EMPTY);
            ResourceLocation id = key(fluid);
            if (!BuiltInRegistries.FLUID.containsKey(id)) return FluidStack.EMPTY;
            return make(BuiltInRegistries.FLUID.get(id));
        }
        private FluidStack make(net.minecraft.world.level.material.Fluid type) {
            TemperatureTier tier = switch (temperature) {
                case "cool" -> TemperatureTier.COOL; case "cryogenic" -> TemperatureTier.CRYOGENIC;
                default -> TemperatureTier.AMBIENT;
            };
            return TemperatureTier.apply(new FluidStack(type, amount), tier);
        }
    }
    public record ItemSpec(String item, int count) {
        public static final Codec<ItemSpec> CODEC = RecordCodecBuilder.create(i -> i.group(
            ingredient("item").forGetter(ItemSpec::item),
            Codec.intRange(1, 64).fieldOf("count").forGetter(ItemSpec::count)
        ).apply(i, ItemSpec::new));
        public ItemSpec {
            key(item);
            if (count<1 || count>64) throw new IllegalArgumentException("Invalid item count");
        }
        public List<ItemStack> options() {
            if (!item.startsWith("#")) {
                var value=stack();
                return value.isEmpty()?List.of():List.of(value);
            }
            return BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM,key(item)))
                    .stream().flatMap(set->set.stream()).map(h->new ItemStack(h.value(),count))
                    .filter(s->!s.isEmpty()).toList();
        }
        public boolean accepts(ItemStack actual) {
            if(actual.isEmpty())return false;
            if (item.equals("immersive_aeronautics:kreep_dust"))
                return actual.is(stack().getItem()) && actual.has(com.immersiveaeronautics.registry.IADataComponents.RARE_EARTHS);
            return item.startsWith("#") ? actual.is(TagKey.create(Registries.ITEM,key(item)))
                    && ItemStack.isSameItemSameComponents(actual,new ItemStack(actual.getItem()))
                    : ItemStack.isSameItemSameComponents(actual,stack());
        }
        public ItemStack stack() {
            if (item.startsWith("#")) return options().stream().findFirst().orElse(ItemStack.EMPTY);
            ResourceLocation id = ResourceLocation.parse(item);
            return BuiltInRegistries.ITEM.containsKey(id) ? new ItemStack(BuiltInRegistries.ITEM.get(id), count) : ItemStack.EMPTY;
        }
    }
    public boolean textileAvailable() {
        if(!machine.equals("industrial_loom") && !machine.equals("spinning_machine"))return false;
        var product=itemResults.getFirst().stack();
        return !product.isEmpty() && product.getCount()<=product.getMaxStackSize()
                && items.stream().allMatch(i->i.item.startsWith("#")
                    ? BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM,key(i.item))).stream()
                            .anyMatch(set->set.stream().anyMatch(h->h.value()!=net.minecraft.world.item.Items.AIR))
                    : !i.stack().isEmpty())
                && inputs.stream().allMatch(f->f.fluid.startsWith("#")
                    ? BuiltInRegistries.FLUID.getTag(TagKey.create(Registries.FLUID,key(f.fluid))).stream()
                            .anyMatch(set->set.stream().anyMatch(h->h.value()!=net.minecraft.world.level.material.Fluids.EMPTY))
                    : !f.stack().isEmpty());
    }
    @Override public boolean matches(RecipeInput input, Level level) { return false; }
    @Override public ItemStack assemble(RecipeInput input, HolderLookup.Provider lookup) { return ItemStack.EMPTY; }
    @Override public boolean canCraftInDimensions(int width, int height) { return false; }
    @Override public ItemStack getResultItem(HolderLookup.Provider lookup) { return ItemStack.EMPTY; }
    @Override public RecipeSerializer<?> getSerializer() { return IARecipes.SERIALIZER.get(); }
    @Override public RecipeType<?> getType() { return IARecipes.TYPE.get(); }
    @Override public boolean isSpecial() { return true; }
}
