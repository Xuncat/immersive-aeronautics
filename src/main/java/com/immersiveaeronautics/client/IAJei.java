package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.excavator.Separation;
import com.immersiveaeronautics.genetics.Genome;
import com.immersiveaeronautics.machine.BreedingVat;
import com.immersiveaeronautics.recipe.FilterRepair;
import mezz.jei.api.constants.RecipeTypes;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.Item;
import com.immersiveaeronautics.recipe.AirProcessing;
import com.immersiveaeronautics.recipe.FactoryRecipe;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IARecipes;
import com.immersiveaeronautics.registry.IAFluids;
import com.immersiveaeronautics.registry.IADataComponents;
import com.immersiveaeronautics.item.OxygenTankItem;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

import static mezz.jei.api.recipe.RecipeIngredientRole.*;

@JeiPlugin
public final class IAJei implements IModPlugin {
    private record Process(String name, ResourceLocation component, RecipeType<FactoryRecipe> type) {
        Process(String name, String component) {
            this(name,ResourceLocation.parse(component),RecipeType.create(ImmersiveAeronautics.MOD_ID,name,FactoryRecipe.class));
        }
        Item icon() { return BuiltInRegistries.ITEM.get(component); }
    }
    private static final Process COMPRESS=new Process("compression","immersiveengineering:heavy_engineering");
    private static final Process AIR=new Process("air_separation","immersiveengineering:radiator");
    private static final Process REACT=new Process("reaction","immersive_aeronautics:engineering_plastic");
    private static final Process SPIN=new Process("spinning_machine","immersive_aeronautics:polyethylene_yarn");
    private static final Process WEAVE=new Process("industrial_loom","immersive_aeronautics:aerospace_fabric");
    private static final List<Process> ALL=List.of(COMPRESS,AIR,REACT,SPIN,WEAVE);
    private static final RecipeType<Genome.Crop> BREEDING = RecipeType.create(ImmersiveAeronautics.MOD_ID,"breeding_vat",Genome.Crop.class);
    private enum Extraction { BATCH }
    private static final RecipeType<Extraction> EXTRACTION = RecipeType.create(ImmersiveAeronautics.MOD_ID,"mixer_settler",Extraction.class);

    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID,"processing");
    }
    @Override public void registerItemSubtypes(ISubtypeRegistration registration) {
        var contents=new ISubtypeInterpreter<ItemStack>() {
            @Override public String getSubtypeData(ItemStack stack, UidContext context) {
                if(stack.is(IAContent.OXYGEN_TANK.get())) {
                    int amount=OxygenTankItem.amount(stack);
                    return amount==0?null:"oxygen/"+amount;
                }
                var bucket=stack.get(IADataComponents.BUCKET_CONTENTS);
                if(bucket==null)return null;
                var fluid=bucket.toStack();
                return BuiltInRegistries.FLUID.getKey(fluid.getFluid())+"/"+TemperatureTier.of(fluid).name()+"/"+bucket.amount();
            }
            @Override public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
                String key=getSubtypeData(stack,context);
                return key==null?"":key;
            }
        };
        registration.registerSubtypeInterpreter(IAContent.COATED_BUCKET.get(),contents);
        registration.registerSubtypeInterpreter(IAContent.OXYGEN_TANK.get(),contents);
    }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui=registration.getJeiHelpers().getGuiHelper();
        for(var p:ALL)registration.addRecipeCategories(new Category(p,gui));
        registration.addRecipeCategories(new BreedingCategory(gui),new ExtractionCategory(gui));
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for(var p:List.of(COMPRESS,AIR,REACT))registration.addRecipeCatalysts(p.type,p.icon());
        registration.addRecipeCatalysts(REACT.type,IAContent.PTFE.get());
    }
    private static List<FactoryRecipe> cooling(boolean compressor) {
        return List.of(AirProcessing.chill(compressor,"immersive_aeronautics:air",1000,TemperatureTier.AMBIENT),
                AirProcessing.chill(compressor,"immersive_aeronautics:air",1000,TemperatureTier.COOL));
    }
    @Override public void registerRecipes(IRecipeRegistration registration) {
        registration.addIngredientInfo(IAContent.APATITE.get(), label("apatite_source"));
        registration.addIngredientInfo(IAContent.WATER_ICE.get().asItem(), label("water_ice_source"));
        registration.addIngredientInfo(IAContent.KREEP_ORE.get(), label("kreep_source"));
        registration.addIngredientInfo(IAContent.KREEP_DUST.get(), label("separation"));
        registration.addIngredientInfo(IAContent.FILTER.get(),label("filter"));
        registration.addIngredientInfo(IAContent.BROKEN_FILTER.get(),label("filter"));
        registration.addIngredientInfo(IAContent.LEACH_RESIDUE.get(),label("residue"));
        registration.addIngredientInfo(IAContent.PRECIPITATE.get(),label("cake"));
        registration.addIngredientInfo(IAContent.RARE_EARTH_METAL.get(), label("separation"), label("magnet"));
        registration.addIngredientInfo(IAContent.MAGNET_GENERATOR.get().asItem(), label("generator"));
        registration.addIngredientInfo(IAContent.BORAX.get(), label("borax_source"));
        registration.addIngredientInfo(IAContent.NDFEB_MAGNET.get(), label("magnet"));
        registration.addIngredientInfo(IAContent.RAW_VANADIUM.get(), label("vanadium_source"));
        registration.addIngredientInfo(IAContent.DUST_VANADIUM.get(), label("vanadium_source"));
        registration.addIngredientInfo(IAContent.SPACE_SUIT.get(), label("chest_assembly"));
        registration.addIngredientInfo(IAContent.BLOWER.get().asItem(), label("blower_assembly"));
        registration.addIngredientInfo(IAContent.AIRLOCK_DOOR.get().asItem(), label("airlock_door"));
        registration.addIngredientInfo(IAContent.GENE_ANALYZER.get().asItem(),label("sampling"));
        registration.addIngredientInfo(IAContent.GERMPLASM_CRATE.get().asItem(),label("storage"));
        var level=Minecraft.getInstance().level;
        if(level==null)return;
        registration.addRecipes(BREEDING,List.of(Genome.Crop.values()));
        registration.addRecipes(EXTRACTION,List.of(Extraction.BATCH));
        // JEI skips special crafting recipes. Keep the server recipe and its component-preserving assembly.
        for(var holder:level.getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING))
            if(holder.value() instanceof FilterRepair repair) {
                var display=new ShapelessRecipe("",repair.category(),repair.getResultItem(level.registryAccess()),repair.getIngredients());
                registration.addRecipes(RecipeTypes.CRAFTING,List.of(new RecipeHolder<>(holder.id(),display)));
            }
        var recipes=level.getRecipeManager().getAllRecipesFor(IARecipes.TYPE.get()).stream()
                .map(h->h.value()).toList();
        for(var p:List.of(SPIN,WEAVE))
            registration.addRecipes(p.type,recipes.stream().filter(r->r.machine().equals(p.name) && r.textileAvailable()).toList());
        var reactions=recipes.stream().filter(r->r.machine().equals("reactor")).toList();
        registration.addRecipes(REACT.type,reactions);
        var compression=new java.util.ArrayList<>(cooling(true));
        compression.add(AirProcessing.deepChill("immersive_aeronautics:air",1000));
        registration.addRecipes(COMPRESS.type,compression);
        var air=new java.util.ArrayList<FactoryRecipe>();
        air.add(AirProcessing.separate(TemperatureTier.CRYOGENIC));
        air.add(AirProcessing.LIQUEFY);
        air.addAll(cooling(false));
        registration.addRecipes(AIR.type,air);
        ImmersiveAeronautics.LOGGER.info("JEI registered 3 compression, {} heat exchange and {} reaction recipes, {} textile recipes",air.size(),reactions.size(),recipes.size()-reactions.size());
    }

    private static Component label(String key,Object... values) {
        return Component.translatable("jei.immersive_aeronautics."+key,values);
    }
    // These machines have variable products. Display one cycle without inventing a fixed genome or assay.
    private abstract static class Guide<T> implements IRecipeCategory<T> {
        private final RecipeType<T> type;
        private final IDrawable icon;
        Guide(IGuiHelper gui, RecipeType<T> type, Item icon) {
            this.type=type;
            this.icon=gui.createDrawableItemStack(new ItemStack(icon));
        }
        @Override public RecipeType<T> getRecipeType() { return type; }
        @Override public Component getTitle() { return Component.translatable("block.immersive_aeronautics."+type.getUid().getPath()); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 156; }
        @Override public int getHeight() { return 70; }
        @Override public boolean needsRecipeBorder() { return false; }

        void panel(GuiGraphics g,int start,int length,Component summary,Component detail) {
            IndustrialArt.background(g,getWidth(),getHeight(),false);
            IndustrialArt.arrow(g,start,18,length,(int)((System.currentTimeMillis()/50)%36),28);
            Category.center(g,summary.getString(),78,39,PanelArt.WHITE);
            Category.center(g,detail.getString(),78,51,0xFF96DFD1);
        }
    }

    private static final class BreedingCategory extends Guide<Genome.Crop> {
        BreedingCategory(IGuiHelper gui) { super(gui,BREEDING,IAContent.GENE_ANALYZER.get().asItem()); }

        @Override public void setRecipe(IRecipeLayoutBuilder b, Genome.Crop crop, IFocusGroup focus) {
            var plant=crop.seedItem();
            for(int x:new int[]{9,31})
                Category.slot(b,INPUT,x,9,"").addItemStack(new ItemStack(plant))
                        .addRichTooltipCallback((slot,tip)->tip.add(label("parents")));
            Category.slot(b,INPUT,53,9,"").addItemStack(new ItemStack(BuiltInRegistries.ITEM.get(BreedingVat.FERTILIZER)));
            Category.slot(b,INPUT,75,9,"").addFluidStack(Fluids.WATER,BreedingVat.WATER)
                    .setFluidRenderer(BreedingVat.WATER,false,16,16);
            Category.slot(b,OUTPUT,129,9,"").addItemStack(new ItemStack(plant))
                    .addRichTooltipCallback((slot,tip)->tip.add(label("offspring")));
        }
        @Override public void draw(Genome.Crop crop,IRecipeSlotsView slots,GuiGraphics g,double x,double y) {
            panel(g,97,28,label("parents_short"),Component.literal(BreedingVat.WATER+" mB   "+BreedingVat.FE+" FE/t   "+BreedingVat.TICKS+" t"));
        }
    }

    private static final class ExtractionCategory extends Guide<Extraction> {
        ExtractionCategory(IGuiHelper gui) { super(gui,EXTRACTION,IAContent.KREEP_DUST.get()); }

        @Override public void setRecipe(IRecipeLayoutBuilder b, Extraction batch, IFocusGroup focus) {
            var liquor=IAFluids.get("rare_earth_solution");
            Category.slot(b,INPUT,9,9,"").addFluidStack(liquor,Separation.LOT)
                    .addRichTooltipCallback((slot,tip)->tip.add(label("feed")));
            Category.slot(b,INPUT,31,9,"").addFluidStack(IAFluids.get("extractant"),Separation.SOLVENT)
                    .setFluidRenderer(Separation.SOLVENT,false,16,16)
                    .addRichTooltipCallback((slot,tip)->tip.add(label("per_stage",Separation.SOLVENT)));
            Category.slot(b,INPUT,53,9,"").addFluidStack(Fluids.WATER,Separation.LOT)
                    .addRichTooltipCallback((slot,tip)->tip.add(label("decant")));
            Category.slot(b,OUTPUT,107,9,label("light").getString()).addFluidStack(liquor,Separation.LOT)
                    .addRichTooltipCallback((slot,tip)->tip.add(label("light_out")));
            Category.slot(b,OUTPUT,129,9,label("heavy").getString()).addFluidStack(liquor,Separation.LOT)
                    .addRichTooltipCallback((slot,tip)->tip.add(label("heavy_out")));
        }
        @Override public void draw(Extraction batch,IRecipeSlotsView slots,GuiGraphics g,double x,double y) {
            panel(g,75,28,label("per_stage",Separation.SOLVENT),label("stage_cost",Separation.FE,Separation.TICKS));
        }
    }

    private static final class Category implements IRecipeCategory<FactoryRecipe> {
        private final Process process;
        private final IDrawable icon;
        Category(Process process,IGuiHelper gui) {
            this.process=process;
            icon=gui.createDrawableItemStack(new ItemStack(process.icon()));
        }
        @Override public RecipeType<FactoryRecipe> getRecipeType() { return process.type; }
        @Override public Component getTitle() { return label(process.name); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 156; }
        @Override public int getHeight() { return process==WEAVE?42:process==SPIN?48:62; }
        @Override public boolean needsRecipeBorder() {return false;}

        private record Frame(int color,String amount) implements IDrawable {
            public int getWidth(){return 18;}
            public int getHeight(){return 18;}
            public void draw(GuiGraphics g,int x,int y) {
                IndustrialArt.slot(g,x,y,color);
                if(!amount.isEmpty())center(g,amount,x+9,y+(color==PanelArt.GOLD?19:20),PanelArt.WHITE);
            }
        }

        // All coordinates describe the outside of the IE frame. JEI owns the 16x16 ingredient inside.
        private static IRecipeSlotBuilder slot(IRecipeLayoutBuilder b,RecipeIngredientRole role,int x,int y,String amount) {
            int color=role==INPUT?PanelArt.IN:role==OUTPUT?PanelArt.OUT:PanelArt.GOLD;
            return b.addSlot(role,x+1,y+1).setBackground(new Frame(color,amount),-1,-1);
        }

        private static void fluid(IRecipeLayoutBuilder b,RecipeIngredientRole role,FactoryRecipe.FluidSpec spec,int x,int y,String amount) {
            var stacks=spec.options();
            if(stacks.isEmpty())return;
            var target=slot(b,role,x,y,amount).setFluidRenderer(spec.amount(),false,16,16);
            for(var stack:stacks)target.addFluidStack(stack.getFluid(),spec.amount(),stack.getComponentsPatch());
            target.addRichTooltipCallback((s,tip)->tip.add(temperature(spec)));
        }

        private static Component temperature(FactoryRecipe.FluidSpec spec) {
            return Component.translatable("gui.immersive_aeronautics."+spec.temperature());
        }

        private static void items(IRecipeLayoutBuilder b,RecipeIngredientRole role,List<FactoryRecipe.ItemSpec> items,int x,int y,int step) {
            for(int i=0;i<items.size();i++){
                var target=slot(b,role,x+i*step,y,"").addItemStacks(items.get(i).options());
                if(role==OUTPUT && items.get(i).item().equals("immersive_aeronautics:rare_earth_precipitate"))
                    target.addRichTooltipCallback((s,tip)->tip.add(label("cake")));
                if(role==OUTPUT && items.get(i).item().equals("immersive_aeronautics:leach_residue"))
                    target.addRichTooltipCallback((s,tip)->tip.add(label("residue")));
            }
        }

        @Override public void setRecipe(IRecipeLayoutBuilder b,FactoryRecipe r,IFocusGroup focus) {
            if(process==WEAVE) {
                items(b,INPUT,r.items(),12,12,21);
                items(b,OUTPUT,r.itemResults(),126,12,21);
            } else if(process==SPIN) {
                var melt=r.inputs().getFirst();
                fluid(b,INPUT,melt,23,9,melt.amount()+" mB");
                items(b,OUTPUT,r.itemResults(),115,11,21);
            } else if(process==REACT) {
                reaction(b,r);
            } else {
                boolean split=r.results().size()==4;
                var feed=r.inputs().getFirst();
                fluid(b,INPUT,feed,split?10:14,10,String.valueOf(feed.amount()));
                for(int i=0;i<r.results().size();i++) {
                    var result=r.results().get(i);
                    fluid(b,OUTPUT,result,split?64+22*i:124,10,String.valueOf(result.amount()));
                }
                if(process==COMPRESS) {
                    var charge=slot(b,CATALYST,69,29,"300").setFluidRenderer(300,false,16,16);
                    if(!r.needsCompound())charge.addFluidStack(IAFluids.get("ammonia"),300);
                    if(r.needsCompound() || feed.temperature().equals("cool"))
                        charge.addFluidStack(IAFluids.get("compound_refrigerant"),300);
                    charge.addRichTooltipCallback((s,tip)->tip.add(label("sealed")));
                }
            }
        }

        // Most reactions fit on one line. Data packs can fill three item slots in addition to the tanks.
        private static boolean twoRows(FactoryRecipe r) {
            return r.inputs().size()+r.items().size()>3 || r.results().size()+r.itemResults().size()>3;
        }

        private static void reaction(IRecipeLayoutBuilder b,FactoryRecipe r) {
            boolean rows=twoRows(r);
            for(var role:List.of(INPUT,OUTPUT)) {
                boolean input=role==INPUT;
                var fluids=input?r.inputs():r.results();
                var solids=input?r.items():r.itemResults();
                int count=fluids.size()+(rows?0:solids.size());
                int step=rows?18:count>=3?21:25;
                int start=rows?(input?7:131-(count-1)*step):input?11:124-(count-1)*step;
                for(int i=0;i<fluids.size();i++) {
                    var spec=fluids.get(i);
                    String amount=String.valueOf(spec.amount());
                    if(rows || Minecraft.getInstance().font.width(amount)>step)amount="";
                    fluid(b,role,spec,start+i*step,rows?10:11,amount);
                }
                if(rows)items(b,role,solids,input?7:131-(solids.size()-1)*step,34,step);
                else items(b,role,solids,start+fluids.size()*step,11,step);
            }
            var choices=r.catalystOptions();
            if(!choices.isEmpty())slot(b,CATALYST,catalystX(r),34,"").addItemStacks(choices)
                    .addRichTooltipCallback((s,tip)->tip.add(label(r.usesFilter()?"filter_slot":"catalyst")));
        }

        private static void center(GuiGraphics g,String value,int x,int y,int color) {
            var font=Minecraft.getInstance().font;
            g.drawString(font,value,x-font.width(value)/2,y,color);
        }

        private static void temperatureIcon(GuiGraphics g,int x,int y,FactoryRecipe.FluidSpec spec) {
            if(spec.temperature().equals("cryogenic")) {
                IndustrialArt.snow(g,x,y);
                return;
            }
            int ink=spec.temperature().equals("cool")?0xFF86CCEF:0xFFEDA069;
            g.fill(x-1,y-4,x+2,y+4,0xFF29252A);
            g.fill(x-2,y+1,x+3,y+5,0xFF29252A);
            g.fill(x,y-3,x+1,y+4,ink);
            g.fill(x-1,y+2,x+2,y+4,ink);
        }

        private static int catalystX(FactoryRecipe r) {
            return twoRows(r) || r.results().size()+r.itemResults().size()>=2?69:80;
        }

        private record Arrow(int x,int y,int length) {
            boolean contains(double mx,double my) {
                return mx>=x && mx<x+length && Math.abs(my-y)<=10;
            }
        }

        private Arrow arrow(FactoryRecipe r) {
            if(process==WEAVE)return new Arrow(83,21,30);
            if(process==SPIN)return new Arrow(60,20,36);
            if(process==COMPRESS)return new Arrow(57,16,40);
            if(process==AIR)return r.results().size()==4?new Arrow(35,19,22):new Arrow(57,19,40);
            if(twoRows(r))return new Arrow(62,20,14);
            int left=r.inputs().size()+r.items().size(),right=r.results().size()+r.itemResults().size();
            if(left>=3 && right>=3)return new Arrow(94,46,25);
            int start=left>=3?74:60;
            int end=right>=3?79:right==2?95:107;
            if(end<=start)end=start+25;
            return new Arrow(start,20,end-start);
        }

        @Override public void draw(FactoryRecipe r,IRecipeSlotsView slots,GuiGraphics g,double x,double y) {
            IndustrialArt.background(g,getWidth(),getHeight(),false);
            var arrow=arrow(r);
            int tick=(int)((System.currentTimeMillis()/50)%36);
            IndustrialArt.arrow(g,arrow.x,arrow.y,arrow.length,tick,28);
            if(process==REACT && !twoRows(r)) {
                boolean ptfe=r.lining().equals("ptfe");
                if(ptfe && r.catalyst().isEmpty() && arrow.y==20 && r.inputs().size()+r.items().size()<3
                        && r.results().size()+r.itemResults().size()==1) {
                    PanelArt.well(g,70,34,36,14);
                    center(g,"PTFE",88,37,0xFF96DFD1);
                } else center(g,ptfe?"PTFE":"PE / PTFE",36,46,ptfe?0xFF96DFD1:0xFFEEE1C5);
            } else if(process==COMPRESS || process==AIR) {
                if(r.results().size()==1) {
                    temperatureIcon(g,23,47,r.inputs().getFirst());
                    temperatureIcon(g,133,47,r.results().getFirst());
                }
                if(process==AIR) {
                    int snowX=r.results().size()==4?14:62;
                    IndustrialArt.snow(g,snowX,48);
                    center(g,"100 mB",snowX+25,44,PanelArt.WHITE);
                }
            }
        }

        @Override public void getTooltip(ITooltipBuilder tip,FactoryRecipe r,IRecipeSlotsView slots,double x,double y) {
            boolean condition=(process==REACT || process==AIR || process==COMPRESS) && y>=37 && y<57 && x>=7 && x<149;
            if(!condition && !arrow(r).contains(x,y))return;
            tip.add(label("base",r.energy(),r.time()));
            if(process==REACT)tip.add(label(r.lining()));
            else if(process==WEAVE || process==SPIN){
                if(r.items().stream().anyMatch(i->i.item().equals("immersive_aeronautics:wire_aerospace_alloy")))tip.add(label("wire_mold"));
                if(process==SPIN)switch(r.inputs().getFirst().fluid()){
                    case "immersive_aeronautics:molten_polyethylene" -> tip.add(label("winding"));
                    case "immersive_aeronautics:aramid_spinning_dope" -> tip.add(label("wet_spinning"));
                }
            }
            else {
                if(r.results().size()==1)
                    tip.add(temperature(r.inputs().getFirst()).copy().append(" → ").append(temperature(r.results().getFirst())));
                tip.add(label(process==AIR?"coolant":r.needsCompound()?"compound":
                        r.inputs().getFirst().temperature().equals("cool")?"either":"ammonia"));
            }
        }
    }
}
