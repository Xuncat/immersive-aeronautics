package com.immersiveaeronautics.machine;

import com.immersiveaeronautics.excavator.Separation;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.registry.IADataComponents;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.function.BooleanSupplier;
import static com.immersiveaeronautics.excavator.Separation.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

/** The internal emulsion never shares the intake or either of the two product outlets. */
public final class MixerSettler {
    private int cut=7, limit=12, target=3, mode;
    private boolean cascade;
    private FluidStack last=FluidStack.EMPTY;
    private Separation.Plan preview;
    public int cut(){return cut;}
    public int limit(){return limit;}
    public int target(){return TARGETS.get(target);}
    public int mode(){return mode;}
    public boolean cascade(){return cascade;}

    public Plan preview(FluidStack feed) {
        if (feed.isEmpty()) return null;
        if (!FluidStack.isSameFluidSameComponents(last,feed)) {
            last=feed.copy();
            preview=plan(feed,cut,target(),limit,mode,cascade);
        }
        return preview;
    }

    public static final int CUT=10, LOWER=30, HIGHER=31, LESS=32, MORE=33, SIDE=34, CASCADE=35;
    boolean configure(int id){
        if (id>CUT && id<CUT+15) cut=id-CUT;
        else switch (id) {
            case LOWER -> target=Math.max(0,target-1);
            case HIGHER -> target=Math.min(TARGETS.size()-1,target+1);
            case LESS -> limit=Math.max(1,limit-1);
            case MORE -> limit=Math.min(12,limit+1);
            case SIDE -> mode=(mode+1)%3;
            case CASCADE -> cascade=!cascade;
            default -> {return false;}
        }
        last=FluidStack.EMPTY;
        return true;
    }

    void save(CompoundTag tag) {
        tag.putInt("Cut",cut);
        tag.putInt("MaxStages",limit);
        tag.putInt("Target",target);
        tag.putInt("Side",mode);
        tag.putBoolean("Cascade",cascade);
    }
    void load(CompoundTag tag) {
        if(!tag.contains("Cut")) return;
        cut=Math.clamp(tag.getInt("Cut"),1,14);
        limit=Math.clamp(tag.getInt("MaxStages"),1,12);
        target=Math.clamp(tag.getInt("Target"),0,TARGETS.size()-1);
        mode=Math.clamp(tag.getInt("Side"),0,2);
        cascade=tag.getBoolean("Cascade");
        last=FluidStack.EMPTY;
    }

    IFluidHandler port(MachineBlockEntity m,String role,BooleanSupplier connected,boolean manual){
        boolean out=role.equals("output") || role.equals("return");
        int index=switch(role) {
            case "input","output" -> 0;
            case "coolant","return" -> 1;
            case "water" -> 2;
            default -> -1;
        };
        if(index<0) return null;
        var tank=out?m.outputTank(index):m.inputTank(index);
        return new TankPort(new com.immersiveaeronautics.fluid.ThermalFluidTank[]{tank},
                ()->!out && connected.getAsBoolean(),
                ()->connected.getAsBoolean() && (out || manual && !m.isRunning()),
                s->TemperatureTier.of(s)==TemperatureTier.AMBIENT && switch(index){
                    case 0 -> solution(s);
                    case 1 -> s.getFluid()==IAFluids.get("extractant");
                    default -> s.getFluid()==Fluids.WATER;
                });
    }

    public FluidStack charge(MachineBlockEntity m) {
        return (m.returnTank().isEmpty() ? m.inputTank(0) : m.returnTank()).getFluid();
    }

    String work(MachineBlockEntity m, BooleanSupplier pay) {
        var loop=m.returnTank();
        var feed=charge(m);
        if (feed.getAmount()<LOT) return "feed";
        var plan=preview(feed);
        if (plan==null) return "oneside";
        // Legacy saves can still have several paid stages in the intake, without an emulsion marker.
        boolean legacy=loop.isEmpty() && m.progress()>=TICKS;
        int solvent=legacy ? plan.cost() : Math.min(plan.cost(),SOLVENT);
        if (m.inputTank(1).getFluidAmount()<solvent) return "solvent";
        if (!plan.forward() && m.inputTank(2).getFluidAmount()<LOT) return "dilution";
        var left=plan.product(cut,feed.get(IADataComponents.RARE_EARTHS));
        var right=plan.forward()?FluidStack.EMPTY:liquor(plan.result().heavy());
        if (m.outputTank(0).fill(left,SIMULATE)!=LOT ||
                !right.isEmpty() && m.outputTank(1).fill(right,SIMULATE)!=LOT) return "room";
        if (plan.step()>plan.prior()) {
            if (!pay.getAsBoolean()) return "power";
            if (legacy) {
                if (m.progress()<plan.ticks()) return "working";
            } else {
                if (!cascade && loop.isEmpty()) {
                    // Fill first so the intake change callback cannot cancel paid work.
                    loop.setFluid(feed.copyWithAmount(LOT));
                    m.inputTank(0).drain(LOT,EXECUTE);
                }
                if (m.progress()%TICKS!=0) return "working";
                if (plan.prior()+1<plan.step()) {
                    var emulsion=loop.getFluid();
                    emulsion.set(IADataComponents.EXTRACTION_STAGE,cut*16+plan.prior()+1);
                    loop.setFluid(emulsion);
                    m.inputTank(1).drain(solvent,EXECUTE);
                    return "working";
                }
            }
        }
        (loop.isEmpty()?m.inputTank(0):loop).drain(LOT,EXECUTE);
        m.inputTank(1).drain(solvent,EXECUTE);
        if (!plan.forward()) m.inputTank(2).drain(LOT,EXECUTE);
        m.outputTank(0).fill(left,EXECUTE);
        if (!right.isEmpty()) {
            m.outputTank(1).fill(right,EXECUTE);
            if (m.getLevel() instanceof net.minecraft.server.level.ServerLevel server)
                com.immersiveaeronautics.flight.Milestones.witness(server, m.getBlockPos(), "split");
        }
        return "done";
    }
}
