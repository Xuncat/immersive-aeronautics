package com.immersiveaeronautics.gametest;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.machine.*;
import com.immersiveaeronautics.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MachineMenuTests {
    private static MachineBlockEntity machine(GameTestHelper h,MachineKind kind) {
        var m=new MachineBlockEntity(h.absolutePos(new BlockPos(1,1,1)),IAContent.machineBlock(kind).defaultBlockState());
        m.setLevel(h.getLevel());
        m.setFormed(true,false);
        return m;
    }

    @GameTest(template="empty")
    public static void passiveBlocksAndUnformedMachinesHaveNoContainer(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        for(var kind:MachineKind.values()) {
            var m=machine(h,kind);
            if(kind==MachineKind.TANK || kind==MachineKind.SPACECRAFT)
                h.assertTrue(m.createMenu(1,p.getInventory(),p)==null,"no panel on "+kind);
            m.setFormed(false,false);
            h.assertTrue(m.createMenu(1,p.getInventory(),p)==null,"unformed "+kind);
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void compactPanelsKeepSlotsInsideTheirOwnRows(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        for(var kind:MachineKind.values()) {
            if(!kind.industrial())continue;
            var menu=new MachineMenu(1,p.getInventory(),machine(h,kind));
            int panel=switch(kind) {
                case REACTOR -> 90;
                case HEAT_EXCHANGER -> 94;
                case SETTLER -> 142;
                case BREEDER -> 132;
                default -> 77;
            };
            int width=kind==MachineKind.SETTLER || kind==MachineKind.BREEDER?242:176;
            h.assertTrue(menu.width()==width && menu.height()==panel+89,"panel size "+kind);
            int slots=menu.machineSlots();
            h.assertTrue(menu.slots.size()==slots+36,"player inventory "+kind);
            for(int i=0;i<slots;i++) {
                var slot=menu.getSlot(i);
                h.assertTrue(slot.x>=7 && slot.x+16<(kind==MachineKind.BREEDER?198:155) && slot.y>=8 && slot.y+16<panel,"inside panel "+kind);
                for(int j=0;j<i;j++){
                    var other=menu.getSlot(j);
                    h.assertTrue(Math.abs(slot.x-other.x)>=18 || Math.abs(slot.y-other.y)>=18,"slot overlap "+kind);
                }
            }
            if(kind==MachineKind.LOOM)for(int i=0;i<3;i++)
                h.assertTrue(menu.getSlot(i).x==21 && menu.getSlot(i).y==10+20*i,"loom input branch "+i);
            if(kind.textile())h.assertTrue(menu.getSlot(slots-1).getContainerSlot()==4,"textile product port");
            for(int i=0;i<36;i++) {
                var slot=menu.getSlot(slots+i);
                h.assertTrue(slot.x==(width-176)/2+8+18*(i%9) && slot.y==panel+(i<27?8+18*(i/9):66),"tray cell "+i);
            }
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void controlsOnlyAcceptActionsForTheirOwnMachine(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        for(var kind:new MachineKind[]{MachineKind.COMPRESSOR,MachineKind.HEAT_EXCHANGER,MachineKind.SETTLER}) {
            var m=machine(h,kind);
            p.setPos(m.getBlockPos().getCenter());
            var menu=(MachineMenu)m.createMenu(1,p.getInventory(),p);
            h.assertTrue(menu!=null && menu.machineSlots()==0 && menu.slots.size()==36,"only inventory and hotbar");
            p.getInventory().clearContent();
            p.getInventory().setItem(9,new ItemStack(Items.IRON_INGOT,12));
            h.assertTrue(menu.quickMoveStack(p,0).getCount()==12 && menu.getSlot(0).getItem().isEmpty()
                    && p.getInventory().getItem(0).getCount()==12,"backpack to hotbar");
            h.assertTrue(menu.quickMoveStack(p,27).getCount()==12 && menu.getSlot(27).getItem().isEmpty()
                    && p.getInventory().getItem(9).getCount()==12,"hotbar to backpack");
            for(int i=0;i<m.inventory().getSlots();i++)
                h.assertTrue(m.inventory().getStackInSlot(i).isEmpty(),"no hidden item port");
            h.assertTrue(!menu.clickMenuButton(p,2) && !menu.clickMenuButton(p,3),"unavailable controls");
            h.assertTrue(menu.clickMenuButton(p,MachineMenu.INTAKE)==(kind==MachineKind.COMPRESSOR),"compressor only");
            h.assertTrue(!menu.clickMenuButton(p,MachineMenu.POWER) && m.isRunning(),"no internal power control");
            m.setFormed(false,false);
            h.assertTrue(!menu.clickMenuButton(p,MachineMenu.POWER) && !m.isRunning(),"invalidated panel");
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void reactorAutoMatchAndCatalystTransfer(GameTestHelper h) {
        var m=machine(h,MachineKind.REACTOR);
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        p.setPos(m.getBlockPos().getCenter());
        var menu=(MachineMenu)m.createMenu(1,p.getInventory(),p);
        h.assertTrue(menu.slots.size()==43,"seven item slots plus inventory");
        var recipes=m.reactions();
        h.assertTrue(!recipes.isEmpty() && recipes.stream().noneMatch(r->r.value().lining().equals("ptfe")),"PE selection");
        for (int obsolete : new int[]{0,2,8,9})
            h.assertTrue(!menu.clickMenuButton(p,obsolete),"obsolete reactor control rejected");
        h.assertTrue(m.isRunning() && m.matchedReaction()==null,"automatic, awaiting feed");
        h.assertTrue(!menu.getSlot(3).mayPlace(new ItemStack(Items.IRON_INGOT)),"raw iron is not a prepared catalyst");
        p.getInventory().setItem(9,new ItemStack(IAContent.IRON_CATALYST.get(),4));
        menu.quickMoveStack(p,7);
        h.assertTrue(m.inventory().getStackInSlot(3).getCount()==1 && p.getInventory().getItem(9).getCount()==3
                && m.inventory().getStackInSlot(0).isEmpty(),"one reusable catalyst in dedicated slot");
        h.assertTrue(menu.quickMoveStack(p,3).isEmpty(),"no removal while running");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void blockedOutletIsSyncedAndCleared(GameTestHelper h) {
        var m=machine(h,MachineKind.HEAT_EXCHANGER);
        m.coolantTank().setFluid(TemperatureTier.apply(new FluidStack(IAFluids.get("ammonia"),500),TemperatureTier.CRYOGENIC));
        m.inputTank(0).setFluid(new FluidStack(IAFluids.get("liquid_air"),1000));
        m.outputTank(1).setFluid(new FluidStack(IAFluids.get("oxygen"),7950));
        m.tickServer();
        h.assertTrue(m.getUpdateTag(h.getLevel().registryAccess()).getInt("blockedOutputs")==2,"exact second outlet flagged");
        m.outputTank(1).setFluid(FluidStack.EMPTY);
        m.tickServer();
        h.assertTrue(m.blockedOutputs()==0,"no stale warning");
        h.succeed();
    }
}
