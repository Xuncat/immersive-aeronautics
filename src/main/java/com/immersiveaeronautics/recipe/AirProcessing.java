package com.immersiveaeronautics.recipe;

import com.immersiveaeronautics.fluid.TemperatureTier;

import java.util.List;
import java.util.Locale;

import static com.immersiveaeronautics.fluid.TemperatureTier.*;

/** Shared by the processor and the recipe viewer, including temperature components. */
public final class AirProcessing {
    private AirProcessing() {}
    private static FactoryRecipe.FluidSpec spec(String id,int amount,TemperatureTier tier) {
        return new FactoryRecipe.FluidSpec(id,amount,tier.name().toLowerCase(Locale.ROOT));
    }
    public static FactoryRecipe chill(boolean compressor,String fluid,int amount,TemperatureTier tier) {
        return new FactoryRecipe(compressor?"compressor":"heat_exchanger",List.of(spec(fluid,amount,tier)),
                List.of(spec(fluid,amount,tier.colder())),List.of(),List.of(),"","pe",20,compressor?128:256);
    }
    public static FactoryRecipe deepChill(String fluid,int amount) {
        return new FactoryRecipe("compressor",List.of(spec(fluid,amount,AMBIENT)),
                List.of(spec(fluid,amount,CRYOGENIC)),List.of(),List.of(),"","pe",20,192);
    }
    public static final FactoryRecipe LIQUEFY=new FactoryRecipe("heat_exchanger",
            List.of(spec("immersive_aeronautics:air",1000,CRYOGENIC)),
            List.of(spec("immersive_aeronautics:liquid_air",1000,CRYOGENIC)),List.of(),List.of(),"","pe",20,256);
    public static FactoryRecipe separate(TemperatureTier tier) {
        return new FactoryRecipe("heat_exchanger",List.of(spec("immersive_aeronautics:liquid_air",1000,tier)),
                List.of(spec("immersive_aeronautics:nitrogen",750,AMBIENT),spec("immersive_aeronautics:oxygen",200,AMBIENT),
                        spec("immersive_aeronautics:argon",10,AMBIENT),spec("immersivetechnology:carbon_dioxide",40,AMBIENT)),
                List.of(),List.of(),"","pe",20,256);
    }
}
