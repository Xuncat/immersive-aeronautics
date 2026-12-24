package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler;
import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import blusunrize.immersiveengineering.api.multiblocks.blocks.logic.IMultiblockBE;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.RefineryLogic;
import blusunrize.immersiveengineering.common.blocks.wooden.FluidSorterBlockEntity;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.machine.*;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.List;
import java.util.function.IntConsumer;

import static com.immersiveaeronautics.multiblock.IAMultiblocks.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(IAMultiblocks.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LineTests {
    private static final int DURATION = "1".equals(System.getenv("IA_LINE_SOAK")) ? 36000 : 0;

    private static final net.minecraft.server.level.TicketType<BlockPos> RELOAD =
            net.minecraft.server.level.TicketType.create("ia_line_reload",BlockPos::compareTo,1600);
    private static final String STAGE = System.getenv("IA_LINE_STAGE");
    private static final boolean RESUME = "resume".equals(STAGE);

    private record Snapshot(BlockPos pos,MachineKind kind,int progress) {
        MachineBlockEntity load(GameTestHelper h) {
            var level=h.getLevel();
            level.getChunkAt(pos);
            var m=(MachineBlockEntity)level.getBlockEntity(pos);
            h.assertTrue(m!=null && m.kind()==kind && m.progress()==progress,"disk checkpoint "+this);
            return m;
        }
    }

    private static java.nio.file.Path checkpoint(String id) {
        return java.nio.file.Path.of("ia-flow-"+id+".txt");
    }

    private static List<Snapshot> snapshots(String id) {
        try {
            return java.nio.file.Files.readAllLines(checkpoint(id)).stream().map(row->{
                var fields=row.split(" ");
                return new Snapshot(BlockPos.of(Long.parseLong(fields[0])),
                        MachineKind.valueOf(fields[1]),Integer.parseInt(fields[2]));
            }).toList();
        } catch(java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    // Observe natural eviction without a player or a persistent chunk ticket.
    // The separate resume run then checks that the same batches can finish.
    private static boolean unload(GameTestHelper h,String id) {
        if(!"unload".equals(STAGE)) return false;
        var saved=snapshots(id);
        var old=saved.stream().map(s->s.load(h)).toList();
        h.runAfterDelay(600,()->{
            var source=h.getLevel().getChunkSource();
            for(var m:old) {
                var pos=m.getBlockPos();
                h.assertTrue(source.getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null && m.isRemoved(),
                        "chunk did not unload "+pos);
            }
        });
        h.runAfterDelay(650,()->{
            for(int i=0;i<saved.size();i++)
                h.assertTrue(saved.get(i).load(h)!=old.get(i),"expected fresh block entity");
            System.out.println("IA-UNLOAD "+id+" reloaded="+saved.size());
            h.succeed();
        });
        return true;
    }

    // Only used by the two-process test. Persist coordinates and progress, never the
    // machines themselves: the server must restore those from its own region files.
    private static List<MachineBlockEntity> line(GameTestHelper h,String id,int stopAt,
            java.util.function.Supplier<List<MachineBlockEntity>> build) {
        if(RESUME) {
            var level=h.getLevel();
            var machines=new java.util.ArrayList<MachineBlockEntity>();
            for(var snapshot:snapshots(id)) {
                var pos=snapshot.pos();
                var center=new net.minecraft.world.level.ChunkPos(pos);
                level.getChunkSource().addRegionTicket(RELOAD,center,3,pos);
                machines.add(snapshot.load(h));
            }
            System.out.println("IA-RESUME "+id+" progress="+machines.stream().map(MachineBlockEntity::progress).toList());
            h.runAfterDelay(100,()->{
                for(var m:machines) {
                    h.assertTrue(level.isPositionEntityTicking(m.getBlockPos()),"loaded and ticking "+m.getBlockPos());
                    if(m.kind().industrial()) m.invertRedstone();
                }
            });
            return machines;
        }
        var machines=build.get();
        if("save".equals(STAGE)) h.runAfterDelay(stopAt,()->{
            h.assertTrue(machines.stream().anyMatch(m->m.progress()>0),"checkpoint must include work in progress");
            for(var m:machines) if(m.kind().industrial()) m.invertRedstone();
            var rows=machines.stream().map(m->m.getBlockPos().asLong()+" "+m.kind()+" "+m.progress()).toList();
            try { java.nio.file.Files.write(checkpoint(id),rows); }
            catch(java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
            System.out.println("IA-SAVE "+id+" "+rows);
            h.succeed();
        });
        return machines;
    }

    private static void repeat(GameTestHelper h,String name,int period,int cycle,IntConsumer start,Runnable check) {
        start.accept(cycle);
        h.runAfterDelay(period+(RESUME?100:0),()->{
            check.run();
            int ticks=(cycle+1)*period;
            if(RESUME || ticks>=Math.max(2*period,DURATION)) {
                System.out.println("IA-LINE "+name+" cycles="+(cycle+1)+" ticks="+ticks);
                h.succeed();
            } else repeat(h,name,period,cycle+1,start,check);
        });
    }

    private static void pipe(GameTestHelper h,int x,int y,int z) {
        var block=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:fluid_pipe"));
        h.getLevel().setBlockAndUpdate(h.absolutePos(new BlockPos(x,y,z)),block.defaultBlockState());
    }

    private static void filter(GameTestHelper h,int x,int y,int z,String id) {
        var block=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:fluid_sorter"));
        var pos=h.absolutePos(new BlockPos(x,y,z));
        h.getLevel().setBlockAndUpdate(pos,block.defaultBlockState());
        var sorter=(FluidSorterBlockEntity)h.getLevel().getBlockEntity(pos);
        sorter.filters[Direction.EAST.ordinal()][0]=fluid(id,1000);
        sorter.setChanged();
    }

    private static FluidStack fluid(String id,int amount) {
        return new FluidStack(IAFluids.get(id),amount);
    }

    private static void supply(GameTestHelper h,MachineBlockEntity m,String id,int amount) {
        h.assertTrue(m.fluidPort("input").fill(fluid(id,amount),EXECUTE)==amount,"feed "+id);
    }

    private static void power(GameTestHelper h,MachineBlockEntity m,int amount) {
        for(int n=amount;n>0;n-=8192)
            h.assertTrue(m.energyPort().receiveEnergy(n,false)==Math.min(n,8192),"energy "+m.kind());
    }

    private static FluidStack collect(GameTestHelper h,MachineBlockEntity m,String id,int amount) {
        var stack=m.fluidPort("output").drain(16000,EXECUTE);
        h.assertTrue(stack.getFluid()==IAFluids.get(id) && stack.getAmount()==amount,
                "expected "+amount+" "+id+", got "+stack+" status="+m.status()+" feed="+m.inputTank(0).getFluid());
        return stack;
    }

    private static void pause(GameTestHelper h,MachineBlockEntity m) {
        h.runAfterDelay(6,()->{
            int progress=m.progress();
            h.assertTrue(progress>0,"pause active batch "+m.status());
            m.invertRedstone();
            h.runAfterDelay(8,()->{
                h.assertTrue(m.progress()==progress,"stopped progress");
                var registry=h.getLevel().registryAccess();
                var saved=m.saveWithFullMetadata(registry);
                m.loadWithComponents(saved,registry);
                h.assertTrue(m.progress()==progress,"persist progress");
                m.invertRedstone();
            });
        });
    }

    @GameTest(template="line_lab",batch="ia_flow",timeoutTicks=40000)
    public static void airToCryogenicOxygen(GameTestHelper h) {
        if(unload(h,"air")) return;
        var machines=line(h,"air",20,()->List.of(
                TextileTests.form(h,COMPRESSOR,new BlockPos(1,1,3)),
                TextileTests.form(h,HEAT_EXCHANGER,new BlockPos(6,1,3)),
                TextileTests.form(h,HEAT_EXCHANGER,new BlockPos(13,1,3)),
                TextileTests.form(h,COMPRESSOR,new BlockPos(21,1,3))));
        if(!RESUME) filter(h,20,2,4,"oxygen");
        var air=machines.get(0);
        var liquid=machines.get(1);
        var split=machines.get(2);
        var oxygen=machines.get(3);
        if(!RESUME) for(var m:List.of(air,oxygen))
            h.assertTrue(m.fluidPort("coolant").fill(fluid("compound_refrigerant",300),EXECUTE)==300,"prime");
        repeat(h,"air",120,0,i->{
            if(!RESUME) {
                supply(h,air,"air",1000);
                power(h,air,3840);
                pause(h,air);
                for(var m:List.of(liquid,split)) {
                    power(h,m,5120);
                    var cold=TemperatureTier.apply(fluid("ammonia",100),TemperatureTier.CRYOGENIC);
                    h.assertTrue(m.fluidPort("coolant").fill(cold,EXECUTE)==100,"cold supply");
                }
            }
            h.runAfterDelay(90+(RESUME?100:0),()->{
                collect(h,split,"nitrogen",750);
                var o=oxygen.inputTank(0).getFluid();
                h.assertTrue(o.getAmount()==200 && o.getFluid()==IAFluids.get("oxygen")
                        && TemperatureTier.of(o)==TemperatureTier.AMBIENT,"oxygen feed "+o);
                collect(h,split,"argon",10);
                collect(h,split,"immersivetechnology:carbon_dioxide",40);
                power(h,oxygen,3840);
            });
        },()->{
            h.assertTrue(TemperatureTier.of(collect(h,oxygen,"oxygen",200))==TemperatureTier.CRYOGENIC,"deep cold");
            for(var m:List.of(liquid,split)) {
                var back=m.fluidPort("return").drain(1000,EXECUTE);
                h.assertTrue(back.getAmount()==100 && TemperatureTier.of(back)==TemperatureTier.AMBIENT,"return");
            }
        });
    }

    private static RefineryLogic.State refinery(GameTestHelper h) {
        var t=(TemplateMultiblock)MultiblockHandler.getMultiblocks().stream()
                .filter(m->m.getUniqueName().getNamespace().equals("immersiveengineering")
                        && m.getUniqueName().getPath().endsWith("refinery")).findFirst().orElseThrow();
        var level=h.getLevel();
        var base=h.absolutePos(new BlockPos(2,1,9));
        for(var part:t.getStructure(level)) level.setBlockAndUpdate(base.offset(part.pos()),part.state());
        h.assertTrue(t.createStructure(level,base.offset(t.getTriggerOffset()),Direction.SOUTH,
                h.makeMockPlayer(GameType.SURVIVAL)),"form IE refinery");
        var be=(IMultiblockBE<?>)level.getBlockEntity(base.offset(t.getMasterFromOriginOffset()));
        var state=(RefineryLogic.State)be.getHelper().getState();
        var plate=BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:plate_nickel"));
        h.assertTrue(ItemHandlerHelper.insertItem(state.inventory,new ItemStack(plate),false).isEmpty(),"nickel");
        return state;
    }

    @GameTest(template="line_lab",batch="ia_flow",timeoutTicks=40000)
    public static void ethyleneToFabric(GameTestHelper h) {
        if(unload(h,"pe")) return;
        var refinery=RESUME?null:refinery(h);
        var machines=line(h,"pe",156,()->List.of(
                TextileTests.form(h,SPINNER,new BlockPos(5,1,13)),
                TextileTests.form(h,LOOM,new BlockPos(10,1,12))));
        if(!RESUME) {
            // The formed refinery discharges south from (4,1,11).
            pipe(h,4,1,12);
            pipe(h,4,1,13);
        }
        var spin=machines.get(0);
        var loom=machines.get(1);
        repeat(h,"polyethylene",600,0,i->{
            if(RESUME) return;
            h.assertTrue(refinery.tanks.leftInput().fill(fluid("ethylene",1000),EXECUTE)==1000,"ethylene input");
            refinery.getEnergy().receiveEnergy(32000,false);
            h.runAfterDelay(110,()->{
                var pe=spin.inputTank(0).getFluid();
                h.assertTrue(pe.getAmount()==1000 && pe.getFluid()==IAFluids.get("molten_polyethylene")
                        && refinery.tanks.leftInput().isEmpty(),"refined PE "+pe+" remaining "+refinery.tanks.output().getFluid());
                h.assertTrue(refinery.tanks.output().isEmpty(),"refinery drained");
                for(var item:List.of(IAContent.WIRE_AEROSPACE_ALLOY.get(),IAContent.GLASS_FIBER.get()))
                    h.assertTrue(ItemHandlerHelper.insertItem(loom.itemPort("input"),new ItemStack(item,2),false).isEmpty(),"loom");
                power(h,spin,640);
                h.runAfterDelay(30,()->{
                    h.assertTrue(spin.progress()==10 && spin.inputTank(0).getFluidAmount()==1000,"power cut");
                    power(h,spin,320*64-640);
                });
                power(h,loom,240*96);
            });
        },()->{
            var result=loom.itemPort("output").extractItem(0,64,false);
            h.assertTrue(ItemStack.matches(result,new ItemStack(IAContent.AEROSPACE_FABRIC.get(),4))
                    && !spin.hasReactionFeed() && !loom.hasReactionFeed(),"PE balance "+result);
        });
    }

    @GameTest(template="line_lab",batch="ia_flow",timeoutTicks=40000)
    public static void naphthaToFabric(GameTestHelper h) {
        if(unload(h,"aramid")) return;
        var line=line(h,"aramid",23,()->AramidTests.aramidLine(h));
        int[] costs={61440,10240,81920,76800,64000};
        repeat(h,"aramid",1350,0,i->{
            if(RESUME) return;
            if(i>0) {
                supply(h,line.get(0),"immersivepetroleum:naphtha",2000);
                supply(h,line.get(1),"nitrogen",200);
                supply(h,line.get(2),"immersivetechnology:sulfuric_acid",400);
                for(int j=0;j<costs.length;j++) power(h,line.get(j),costs[j]);
            }
            pause(h,line.getFirst());
        },()->AramidTests.verifyAramid(h,line));
    }

    private static MachineBlockEntity tank(GameTestHelper h,int x) {
        var pos=h.absolutePos(new BlockPos(x,3,4));
        var level=h.getLevel();
        for(int z=4;z<=7;z++) pipe(h,x,2,z);
        level.setBlockAndUpdate(pos,IAContent.machineBlock(MachineKind.TANK).defaultBlockState());
        return (MachineBlockEntity)level.getBlockEntity(pos);
    }

    @GameTest(template="line_lab",batch="ia_flow",timeoutTicks=40000)
    public static void propellantToShip(GameTestHelper h) {
        if(unload(h,"ship")) return;
        var machines=line(h,"ship",22,()->List.of(
                VehicleTemplateTests.buildShip(h),
                TextileTests.form(h,REACTOR_PTFE,new BlockPos(4,2,3)),
                TextileTests.form(h,REACTOR_PTFE,new BlockPos(4,6,3)),
                tank(h,8),tank(h,9)));
        if(!RESUME) {
            filter(h,8,7,4,"udmh");
            for(int y=4;y<=7;y++) pipe(h,9,y,4);
        }
        var ship=machines.get(0);
        var oxidizer=machines.get(1);
        var fuel=machines.get(2);
        var nickel=new ItemStack(IAContent.NICKEL_CATALYST.get());
        if(!RESUME) h.assertTrue(ItemHandlerHelper.insertItem(fuel.itemPort("input"),nickel,false).isEmpty(),"nickel catalyst");
        var tanks=machines.subList(3,5);
        String[] names={"dinitrogen_tetroxide","udmh"};
        repeat(h,"propellant",400,0,i->{
            if(!RESUME) {
                supply(h,oxidizer,"nitrogen_dioxide",2000);
                supply(h,fuel,"nitrosodimethylamine",1000);
                supply(h,fuel,"immersivetechnology:hydrogen",2000);
                power(h,oxidizer,76800);
                power(h,fuel,122880);
                pause(h,oxidizer);
                var blocked=fuel.outputTank(1);
                int capacity=blocked.getCapacity();
                h.assertTrue(blocked.fill(fluid("minecraft:water",capacity),EXECUTE)==capacity,"block water outlet");
                h.runAfterDelay(12,()->{
                    h.assertTrue(fuel.energyPort().getEnergyStored()==122880 &&
                            fuel.inputTank(0).getFluidAmount()==1000,"blocked outlet must not charge or consume");
                    collect(h,fuel,"minecraft:water",capacity);
                });
            }
            h.runAfterDelay(345+(RESUME?100:0),()->{
                h.assertTrue(oxidizer.outputTank(0).isEmpty() && fuel.outputTank(0).isEmpty(),"propellant drained");
                collect(h,fuel,"minecraft:water",1000);
            });
            h.runAfterDelay(360+(RESUME?100:0),()->{
                for(int j=0;j<2;j++) {
                    var port=h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,
                            ship.getBlockPos().subtract(SPACECRAFT.getMasterFromOriginOffset()).offset(2+j,1,2),Direction.NORTH);
                    h.assertTrue(port!=null && port.fill(fluid(names[1-j],1000),EXECUTE)==0,"ship port "+j);
                }
            });
        },()->{
            for(int j=0;j<2;j++) {
                var got=ship.fluidPort(j==0?"oxidizer":"fuel").drain(16000,EXECUTE);
                h.assertTrue(got.getFluid()==IAFluids.get(names[j]) && got.getAmount()==1000 &&
                        tanks.get(j).inputTank(0).isEmpty(),"ship balance "+j+" received "+got+" storage "+tanks.get(j).inputTank(0).getFluid());
            }
        });
    }
}
