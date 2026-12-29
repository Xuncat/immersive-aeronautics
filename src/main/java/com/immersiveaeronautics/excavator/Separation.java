package com.immersiveaeronautics.excavator;

import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.registry.IADataComponents;
import com.immersiveaeronautics.registry.IAFluids;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.EnumMap;
import java.util.List;
import static com.immersiveaeronautics.excavator.RareEarth.*;

/** A bucket is one lot. Each entry counts millionths of the original rock per bucket.
 * Pipes may split a lot by volume without changing its concentration. */
public final class Separation {
    private Separation() {}
    public static final List<RareEarth> SPECTRUM = List.of(LA, CE, PR, ND, SM, EU, GD, TB, DY, Y, HO, ER, TM, YB, LU);
    private static final int[] CLARITY = {4,5,10,10,6,3,7,8,9,6,10,8,12,9,12};
    // Per mille of separation completed at tenths of the required residence time.
    private static final int[] CURVE = {0,400,650,760,850,910,950,975,990,996,1000};
    public static final List<Integer> TARGETS = List.of(600,750,900,950,980,990,995,999,1000);
    public static final int TICKS = 40, FE = 256, SOLVENT = 10, LOT = 1000;

    public static int clarity(int index) { return CLARITY[index]; }

    public static boolean solution(FluidStack stack) {
        return stack.getFluid()==IAFluids.get("rare_earth_solution") && stack.has(IADataComponents.RARE_EARTHS)
                && TemperatureTier.of(stack)==TemperatureTier.AMBIENT;
    }

    public static FluidStack liquor(RareEarthComposition mix) {
        var stack = new FluidStack(IAFluids.get("rare_earth_solution"), LOT);
        stack.set(IADataComponents.RARE_EARTHS, mix);
        return stack;
    }

    /** Each element sees only the nearest occupied position across the cut. */
    public static int required(RareEarthComposition mix, int cut) {
        int stages = 0;
        for (int i=0; i<cut; i++) if (mix.ppm().containsKey(SPECTRUM.get(i)))
            for (int j=cut; j<SPECTRUM.size(); j++) if (mix.ppm().containsKey(SPECTRUM.get(j)))
                stages = Math.max(stages, Math.ceilDiv(Math.max(clarity(i),clarity(j)), j-i));
        return stages;
    }

    public record Split(RareEarthComposition light, RareEarthComposition heavy, int leftPurity, int rightPurity) {
        int purity(int mode) {
            return mode==1 ? leftPurity : mode==2 ? rightPurity : Math.min(leftPurity,rightPurity);
        }
    }

    public static Split split(RareEarthComposition mix, int cut, int step, int needed) {
        int x = step * 10;
        int index = x / needed;
        int completion = step>=needed ? 1000 : CURVE[index]+
                (CURVE[index+1]-CURVE[index]) * (x%needed) / needed;
        var left = new EnumMap<RareEarth,Integer>(RareEarth.class);
        var right = new EnumMap<RareEarth,Integer>(RareEarth.class);
        int goodLeft=0, goodRight=0;
        for (var entry : mix.ppm().entrySet()) {
            int amount=entry.getValue();
            // Symmetric entrainment. Assign the exact remainder to the other phase, never round twice.
            int loss=(int)(((long)amount*(1000-completion)+1000)/2000);
            boolean light=SPECTRUM.indexOf(entry.getKey())<cut;
            int toLeft=light ? amount-loss : loss;
            if (toLeft>0) left.put(entry.getKey(),toLeft);
            if (toLeft<amount) right.put(entry.getKey(),amount-toLeft);
            if (light) goodLeft+=toLeft;
            else goodRight+=amount-toLeft;
        }
        var a=new RareEarthComposition(left);
        var b=new RareEarthComposition(right);
        return new Split(a,b,1000*goodLeft/a.totalPpm(),1000*goodRight/b.totalPpm());
    }

    public record Plan(int prior, int step, int needed, Split result, boolean forward) {
        public int cost() { return (step-prior)*SOLVENT; }
        public int ticks() { return Math.max(1,(step-prior)*TICKS); }
        public FluidStack product(int cut, RareEarthComposition feed) {
            if (!forward) return liquor(result.light());
            var stack=liquor(feed);
            stack.set(IADataComponents.EXTRACTION_STAGE,cut*16+step);
            return stack;
        }
    }

    /** Cascade mode passes the intact emulsion down the light pipe until the terminal stage.
     * Only the terminal stage draws dilution water and actually splits the two streams. */
    public static Plan plan(FluidStack feed,int cut,int target,int limit,int mode,boolean cascade) {
        if (!solution(feed)) return null;
        var mix=feed.get(IADataComponents.RARE_EARTHS);
        int needed=required(mix,cut);
        if (needed==0) return null;
        int marker=feed.getOrDefault(IADataComponents.EXTRACTION_STAGE,0);
        int prior=marker/16==cut ? marker%16 : 0;
        if (prior>=needed) prior=0;
        int end=Math.min(needed,limit);
        // A downstream machine may use a less demanding target. Decant the paid stages as-is.
        if (prior>0) {
            var arrived=split(mix,cut,prior,needed);
            if (prior>=end || arrived.purity(mode)>=target)
                return new Plan(prior,prior,needed,arrived,false);
        }
        int step=prior;
        Split result;
        do {
            result=split(mix,cut,++step,needed);
        } while (!cascade && step<end && result.purity(mode)<target);
        return new Plan(prior,step,needed,result,cascade && step<end && result.purity(mode)<target);
    }
}
