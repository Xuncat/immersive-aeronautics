package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.common.blocks.metal.ClocheBlockEntity;
import com.immersiveaeronautics.battery.BatteryEntity;
import com.immersiveaeronautics.excavator.RareEarthComposition;
import com.immersiveaeronautics.excavator.Separation;
import com.immersiveaeronautics.generator.MagnetGeneratorBlock;
import com.immersiveaeronautics.genetics.Genome;
import com.immersiveaeronautics.genetics.Genome.Crop;
import com.immersiveaeronautics.genetics.Genome.Mineral;
import com.immersiveaeronautics.genetics.GermplasmCrate;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.machine.MachineMenu;
import com.immersiveaeronautics.machine.MixerSettler;
import com.immersiveaeronautics.registry.IAFluids;
import mctmods.immersivetechnology.common.multiblocks.metal.SolarCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.Collections;
import java.util.Map;

import static com.immersiveaeronautics.excavator.RareEarth.*;
import static com.immersiveaeronautics.gametest.Showcase.*;
import static com.immersiveaeronautics.genetics.Genome.Mineral.*;
import static com.immersiveaeronautics.multiblock.IAMultiblocks.*;
import static com.immersiveaeronautics.registry.IAContent.*;
import static com.immersiveaeronautics.registry.IADataComponents.*;
import static net.minecraft.core.Direction.*;
import static net.minecraft.world.level.block.Blocks.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Opt-in fixture for 0.3. All setup is baked into the save. No tick hooks are needed to play it. */
final class LunarLab {
    private static final int[] X = {-15, -5, 5, 15};
    private static final String[] NAMES = {"甘蔗", "工业大麻", "橡木树苗", "发光浆果"};
    private static final String[] ITEMS = {"mc:sugar_cane", "ie:seed", "mc:oak_sapling", "mc:glow_berries"};
    private static final Mineral[][] LINES = {{QUARTZ}, {COPPER, NICKEL, VANADIUM},
            {GOLDEN_APPLE, ENCHANTED_APPLE, TOTEM}, {Mineral.GLOWSTONE, Mineral.APATITE}};
    private static final Mineral[] BASE = {NONE, NICKEL, GOLDEN_APPLE, Mineral.GLOWSTONE};
    private static final Mineral[] SPECIAL = {QUARTZ, VANADIUM, TOTEM, Mineral.APATITE};

    private static ItemStack seed(int crop, Mineral a, Mineral b, int score, int generation) {
        var sample = item(ITEMS[crop]);
        var g = new Genome(Crop.of(sample), generation,
                Collections.nCopies(7, new Genome.Pair(score, 5)), a, b);
        sample.set(GENOME, g);
        return sample;
    }

    private static void bench(int x, int z, int crop, boolean moon) {
        var m = ia(BREEDER, x - 2, z, false, true);
        var parent = moon ? seed(crop, NONE, NONE, 5, 0) : seed(crop, BASE[crop], SPECIAL[crop], 4, 2);
        var slots = m.inventory();
        slots.setStackInSlot(0, parent.copy());
        slots.setStackInSlot(1, parent.copy());
        slots.setStackInSlot(2, item("ie:fertilizer*64"));
        slots.setStackInSlot(4, item("germplasm_crate"));
        require(m.inputTank(0).fill(new FluidStack(Fluids.WATER, 8000), EXECUTE) == 8000, "vat water");
        title(x, 3.55, z+1, moon ? "gold" : "aqua", (moon ? "M" : "G") + (crop+1) + "   " + NAMES[crop]);
        int row = z+5;
        level.setBlockAndUpdate(pos(x-2,row), GENE_ANALYZER.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING,SOUTH));
        var at = pos(x+2,row);
        level.setBlockAndUpdate(at, GERMPLASM_CRATE.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING,SOUTH));
        var cabinet = (GermplasmCrate.Cabinet)level.getBlockEntity(at);
        for (int i = -5; i <= 5; i++) {
            var sample = seed(crop, BASE[crop], i % 2 == 0 ? SPECIAL[crop] : BASE[crop], i, i+5);
            require(cabinet.insertItem(0, sample.copyWithCount(2), false).isEmpty(), "archive");
        }
        var stock = new java.util.ArrayList<Object>();
        stock.add(ITEMS[crop]+"*16 mc:paper*64 ie:fertilizer*64 germplasm_crate germplasm_crate");
        stock.add(seed(crop, NONE, NONE, 5, 0).copyWithCount(4));
        for (var special : LINES[crop]) {
            var first = special == VANADIUM ? NICKEL : special == Mineral.APATITE ? Mineral.GLOWSTONE :
                    special == TOTEM || special == ENCHANTED_APPLE ? GOLDEN_APPLE : NONE;
            stock.add(seed(crop, first, special, 5, 3).copyWithCount(4));
            stock.add(seed(crop, special, special, 5, 4).copyWithCount(4));
        }
        stock.add("mc:water_bucket mc:water_bucket ie:conveyor_basic*8");
        bin(x-3,row,NAMES[crop]+"|普通与满性状|亲本及肥料|右侧分析仪",stock.toArray());
        label(at.above(),"种质档案","预存十一型","点列头筛选","点行取一份");
    }

    private static void cloche(int x, int z, int i, boolean improved) {
        var p = pos(x,z);
        var stack = item("ie:cloche");
        builder.moveTo(x+.5,p.getY(),z+2.5,180,0);
        var ctx = new BlockPlaceContext(builder, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(p.below().getCenter(), UP, p.below(), false));
        var block = ie("cloche");
        var state = block.getStateForPlacement(ctx);
        require(state != null && level.setBlockAndUpdate(p, state), "cloche base");
        block.setPlacedBy(level,p,state,builder,stack);
        var c = (ClocheBlockEntity)level.getBlockEntity(p);
        c.placeDummies(ctx, state);
        require(level.getBlockEntity(p.above(2)) instanceof ClocheBlockEntity top && top.dummy==2, "cloche top");
        c.getInventory().set(0, item(i==0 ? "mc:sand" : i==3 ? "mc:moss_block" : "mc:dirt"));
        c.getInventory().set(1, improved ? seed(i, SPECIAL[i], SPECIAL[i],5,5) : item(ITEMS[i]));
        c.getInventory().set(2, item("ie:fertilizer*16"));
        c.tank.fill(new FluidStack(Fluids.WATER,4000),EXECUTE);
        c.setChanged();
        power(p.above(2), UP);
    }

    private static void battery(int x, int z) {
        var origin = pos(x,z);
        for (var p : BlockPos.betweenClosed(origin,origin.offset(3,2,2)))
            level.setBlockAndUpdate(p.immutable(),Block.updateFromNeighbourShapes(BATTERY.get().defaultBlockState(),level,p.immutable()));
        var front = origin.south(2).above();
        builder.setItemInHand(InteractionHand.MAIN_HAND,item("ie:hammer"));
        for (int col=0; col<4; col++) {
            var p = front.east(col);
            var hit = new BlockHitResult(p.getCenter(), SOUTH, p, false);
            int strikes = col==0 ? 2 : col+1;
            for (int n=0;n<strikes;n++) NeoForge.EVENT_BUS.post(
                    new PlayerInteractEvent.RightClickBlock(builder,InteractionHand.MAIN_HAND,p,hit));
            require(((BatteryEntity)level.getBlockEntity(p)).mode(SOUTH)==col+1, "battery port "+col);
        }
        builder.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        var acid = ((BatteryEntity)level.getBlockEntity(front.east(2))).fluidPort(SOUTH);
        require(acid.fill(new FluidStack(IAFluids.get("battery_electrolyte"),36000), EXECUTE)==36000,"electrolyte");
        var input = ((BatteryEntity)level.getBlockEntity(front)).energyPort(SOUTH);
        require(input.receiveEnergy(4096,false)>0,"charge");
        title(x+1,3.7,z+1,"gold","铅酸电池   /   36 单元");
        bin(x+5,z+2,"正面从左到右|电入  电出|液入  液出|工程锤切换",
                "lead_acid_cell*12 ie:hammer ie:capacitor_creative ie:voltmeter ie:fluid_pipe*8",bucket("battery_electrolyte"));
    }

    private static void generator(int x,int z) {
        var p = pos(x,z);
        level.setBlockAndUpdate(p,MAGNET_GENERATOR.get().defaultBlockState().setValue(MagnetGeneratorBlock.FACING,SOUTH));
        var port=level.getCapability(Capabilities.FluidHandler.BLOCK,p,UP);
        require(port.fill(new FluidStack(IAFluids.get("immersiveengineering:plantoil"),8000),EXECUTE)==8000,"generator");
    }

    private static ItemStack batch(String id, RareEarthComposition mix) {
        var stack = item(id);
        stack.set(RARE_EARTHS,mix);
        return stack;
    }

    private static void processing() {
        var mix = new RareEarthComposition(Map.of(PR,40000,ND,40000));
        var rich = new RareEarthComposition(Map.of(PR,95500,ND,4500));
        var settler = ia(SETTLER,-21,-16,false,true);
        builder.setPos(settler.getBlockPos().getCenter());
        require(new MachineMenu(1,builder.getInventory(),settler).clickMenuButton(builder,MixerSettler.CUT+3),"cut");
        require(settler.fluidPort("input").fill(Separation.liquor(mix), EXECUTE)==1000,"liquor");
        require(settler.fluidPort("water").fill(new FluidStack(Fluids.WATER,1000), EXECUTE)==1000,"water");
        require(settler.fluidPort("coolant").fill(new FluidStack(IAFluids.get("extractant"),200), EXECUTE)==200,"extractant");
        title(-17,4.35,-15,"gold","R1   镨钕分离");
        var kettle = ia(REACTOR_PTFE,-9,-16,false,true);
        var filter = item("ptfe_filter");
        filter.set(RARE_EARTHS,new RareEarthComposition(Map.of(PR,57300,ND,2700)));
        require(kettle.itemPort("input").insertItem(3,filter,false).isEmpty(),"filter");
        require(kettle.fluidPort("input").fill(Separation.liquor(new RareEarthComposition(Map.of(PR,38200,ND,1800))),EXECUTE)==1000,"precipitation");
        fill(kettle,"ammonia",100);
        title(-8,4.35,-15,"gold","R2   滤芯沉淀");
        bin(-21,-10,"原矿与金属|已配好萃取液|拉杆启动|轻重相分离",
                batch("kreep_ore*16",mix),batch("kreep_dust*16",mix),batch("rare_earth_metal*8",rich),
                "apatite*16 borax*16 ie:fluid_pipe*16",bucket("extractant"));
        bin(-8,-10,"沉淀与永磁|滤芯已有六成|拉杆启动|桶内有样品",
                "ptfe_filter ptfe_filter broken_ptfe_filter",batch("rare_earth_precipitate*4",rich),
                "ingot_ndfeb*12 mold_magnet ndfeb_magnet*8 high_performance_motor*4 magnet_generator");
    }

    static void earth() {
        for (int i=0;i<4;i++) bench(X[i],-2,i,false);
        processing();
        battery(1,-16);
        generator(2,-10);
        label(pos(3,-10),"永磁便携机","顶面进油","背面直连线","无需接线器");
        for (int i=0;i<4;i++) {
            int x=10+3*i;
            cloche(x,-16,i,false);
            cloche(x+1,-16,i,true);
            label(pos(x,-13),NAMES[i],"左普通","右满性状","对比出货");
        }
        title(15,4.6,-15,"aqua","C   玻璃罩对照");
        button(0,4,LIGHT_BLUE_CONCRETE,LUNA,"去月球","蓝钮传送","进舱后向南","出门看两侧");
        button(-3,8,LIME_CONCRETE,"gamemode survival @p[distance=..6]","切生存","保留物品");
        button(3,8,ORANGE_CONCRETE,"gamemode creative @p[distance=..6]","切创造","自由搭建");
        bin(-9,8,"工具与补给","ie:hammer ie:screwdriver ie:manual ie:wirecoil_copper*8 ie:connector_lv*4 ie:capacitor_creative ie:fluid_pipe*16 ie:voltmeter mc:bucket*8 mc:water_bucket mc:water_bucket");
        bin(9,8,"育种工具","gene_analyzer germplasm_index germplasm_crate germplasm_crate mc:paper*64 ie:fertilizer*64 ie:cloche*4 ie:capacitor_creative*4");
        label(pos(-2,5),"主世界遗传","先取放亲本","再开机身拉杆","十秒一份");
        label(pos(2,5),"后排沿路走","左稀土与滤芯","中电池与电机","右玻璃罩");
        // Field propagation plots. Leave the nearest row free for the visitor's own samples.
        for (int x : X) for (int i=-2;i<=2;i++) for (int z=9;z<=11;z++) {
            var p=pos(x+i,z);
            if (x==-15) put(p.below(),z==10?WATER:SAND);
            if (x==-5) {
                if (z==10) put(p.below(),WATER);
                else level.setBlockAndUpdate(p.below(),FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7));
            }
            if (x==5) put(p.below(),DIRT);
            if (x==15 && z==10) put(p.above(4),MOSS_BLOCK);
        }
        for (int x : new int[]{12,18}) for(int h=0;h<=4;h++)put(pos(x,10).above(h),POLISHED_ANDESITE);
        for (int i=0;i<4;i++) label(pos(X[i],12),"留种地",NAMES[i],i==3?"挂在苔藓下":"用带基因样本","田间保留基因");
    }

    static void moon() {
        int[] centers={-20,-10,10,20};
        for(int i=0;i<4;i++) bench(centers[i],0,i,true);
        generator(-3,-3);
        generator(-6,1);
        label(pos(-6,2),"真空对照","与舱内同燃料","舱外不发电");
        label(pos(-3,-2),"有氧对照","右击看读数");
        button(2,-2,LIGHT_BLUE_CONCRETE,HOME,"返回主世界","不必出舱");
        label(pos(2,4),"月球诱变","满级普通亲本","先取放再启动","高级亲本见桶");
        for(int x=8;x<13;x++)for(int z=9;z<12;z++)put(pos(x,z),WATER_ICE.get());
        bin(7,11,"水冰试采","water_ice*16 mc:bucket*8 mc:diamond_pickaxe ie:sample_drill ie:capacitor_creative");
        for(int x=-14;x<-10;x++)for(int z=9;z<12;z++)put(pos(x,z),REGOLITH.get());
        bin(-10,11,"月面勘探","ie:sample_drill ie:capacitor_creative ie:hammer water_ice*16 regolith*16");
        var t = SolarCollector.INSTANCE;
        var base = pos(9,-13);
        for(var cell:t.getStructure(level))level.setBlockAndUpdate(base.offset(cell.pos()),cell.state());
        require(t.createStructure(level,base.offset(t.getTriggerOffset()),SOUTH,builder),"solar collector");
        title(11,4.5,-11,"gold","月面集热   /   正午起步");
        bin(10,-7,"太阳能设备|月昼发电|月夜停机","ie:voltmeter ie:hammer ie:wirecoil_copper*8");
        battery(-18,-12);
        supplies(6,10);
    }

    static void verify(ServerLevel earth, ServerLevel moon) {
        for (int i=0;i<4;i++) {
            for (int dx=0;dx<=1;dx++) {
                var c = (ClocheBlockEntity)earth.getBlockEntity(new BlockPos(10+3*i+dx,-59,-16));
                require(c.energyStorage.getEnergyStored()>0 && c.tank.getFluidAmount()<4000,"cloche "+i+" "+dx);
            }
            var cabinet = earth.getBlockEntity(new BlockPos(X[i]+2,-59,3));
            require(cabinet.components().get(GERMPLASM.get()).samples()==22,"archive stock");
        }
        require(moon.getBlockState(new BlockPos(-6,69,1)).is(MAGNET_GENERATOR.get()),"generator");
        require(earth.getBlockState(new BlockPos(0,-60,4)).is(COMMAND_BLOCK),"transfer");
    }
}
