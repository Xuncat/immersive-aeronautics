package com.immersiveaeronautics.gametest;

import com.immersiveaeronautics.multiblock.*;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import java.util.List;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(IAMultiblocks.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ConstructionTests {
    @GameTest(template="empty")
    public static void compressorClearance(GameTestHelper h) {
        fittedBody(h, IAMultiblocks.COMPRESSOR, Rotation.NONE, Mirror.NONE);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void compressorClearanceTurned(GameTestHelper h) {
        fittedBody(h, IAMultiblocks.COMPRESSOR, Rotation.CLOCKWISE_90, Mirror.FRONT_BACK);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void exchangerClearance(GameTestHelper h) {
        fittedBody(h, IAMultiblocks.HEAT_EXCHANGER, Rotation.NONE, Mirror.NONE);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void exchangerClearanceTurned(GameTestHelper h) {
        fittedBody(h, IAMultiblocks.HEAT_EXCHANGER, Rotation.CLOCKWISE_90, Mirror.FRONT_BACK);
        h.succeed();
    }

    private static void fittedBody(GameTestHelper h, IndustrialMultiblock t, Rotation rotation, Mirror mirror) {
        var level=h.getLevel();
        var origin=h.absolutePos(mirror==Mirror.NONE ? new BlockPos(2,1,2) : new BlockPos(6,1,8));
        java.util.function.UnaryOperator<BlockPos> at=offset ->
                blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock.withSettingsAndOffset(origin,offset,mirror,rotation);
        for(var part:t.getStructure(level))
            level.setBlockAndUpdate(at.apply(part.pos()),part.state().mirror(mirror).rotate(rotation));
        h.assertTrue(t.createStructure(level,at.apply(t.getTriggerOffset()),rotation.rotate(Direction.SOUTH),
                h.makeMockPlayer(GameType.SURVIVAL)),t.kind()+" formed");
        t.ports().forEach((pos,port)->{
            var face=rotation.rotate(mirror.mirror(port.face()));
            var cell=at.apply(pos);
            checkFace(h,cell,face,7,16,"flush connector");
            if(port.type()==IndustrialPort.Type.FLUID) checkFace(h,cell,face,13,15,"recessed pipe casing",face.getClockWise(),6.5);
            else checkFace(h,cell,face,13,16,"panel edge",face.getClockWise(),6.5);
            h.assertTrue(level.isEmptyBlock(cell.relative(face)),"external connection clearance "+pos);
        });
        checkEnvelope(h,t,at);
    }

    @GameTest(template="empty")
    public static void industrialClearanceAllOrientations(GameTestHelper h) {
        var level=h.getLevel();
        for(var t:IAMultiblocks.TEMPLATES) if(t.kind().industrial())
            for(var rotation:Rotation.values()) for(var mirror:List.of(Mirror.NONE,Mirror.FRONT_BACK)) {
                var origin=h.absolutePos(new BlockPos(5,2,5)).subtract(
                        blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock.withSettingsAndOffset(
                                BlockPos.ZERO,t.getMasterFromOriginOffset(),mirror,rotation));
                java.util.function.UnaryOperator<BlockPos> at=local ->
                        blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock.withSettingsAndOffset(origin,local,mirror,rotation);
                for(var info:t.getStructure(level))
                    level.setBlockAndUpdate(at.apply(info.pos()),info.state().mirror(mirror).rotate(rotation));
                h.assertTrue(t.createStructure(level,at.apply(t.getTriggerOffset()),rotation.rotate(Direction.SOUTH),
                        h.makeMockPlayer(GameType.SURVIVAL)),t.getUniqueName()+" "+rotation+" "+mirror);
                checkEnvelope(h,t,at);
                for(var e:t.ports().entrySet()) {
                    var face=rotation.rotate(mirror.mirror(e.getValue().face()));
                    var pos=at.apply(e.getKey());
                    switch(e.getValue().type()) {
                        case FLUID -> {
                            checkFace(h,pos,face,7,16,"workshop pipe mating plane");
                            checkFace(h,pos,face,14,16,"workshop flow marker");
                        }
                        case ENERGY, REDSTONE -> {
                            checkFace(h,pos,face,7,16,"workshop control or power face");
                            checkFace(h,pos,face,13,16,"full panel",face.getClockWise(),6.5);
                        }
                        case ITEM -> checkFace(h,pos,face,0,16,"belt lip");
                    }
                }
                for(var e:t.ports().entrySet()) if(e.getValue().type()==IndustrialPort.Type.ITEM) {
                    var p=at.apply(e.getKey());
                    var state=level.getBlockState(p);
                    var through=Block.box(6,2,6,10,9,10);
                    h.assertTrue(!net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(through,state.getCollisionShape(level,p),
                            net.minecraft.world.phys.shapes.BooleanOp.AND),"open conveyor throat "+p);
                    var center=Vec3.atCenterOf(p);
                    var hit=state.getCollisionShape(level,p).clip(center,center.add(0,.5,0),p);
                    h.assertTrue(hit!=null && hit.getDirection()==Direction.DOWN &&
                            Math.abs(hit.getLocation().y-p.getY()-10/16.)<1e-7,"conveyor hood underside "+p);
                }
                var machine=(com.immersiveaeronautics.machine.MachineBlockEntity)level.getBlockEntity(at.apply(t.getMasterFromOriginOffset()));
                if(machine.isRunning()) machine.invertRedstone();
                h.assertTrue(IAMultiblocks.disassemble(level,at.apply(t.getTriggerOffset())),"restore "+t.getUniqueName());
                for(var info:t.getStructure(level)) level.removeBlock(at.apply(info.pos()),false);
            }
        h.succeed();
    }

    private static void checkEnvelope(GameTestHelper h,IndustrialMultiblock t,java.util.function.UnaryOperator<BlockPos> at) {
        var level=h.getLevel();
        var cells=t.getStructure(level).stream().map(part->part.pos()).collect(java.util.stream.Collectors.toSet());
        for(var box:IndustrialBody.model(t).boxes())
            for(var cell:BlockPos.betweenClosed(box.x()/16,box.y()/16,box.z()/16,
                    (box.x1()-1)/16,(box.y1()-1)/16,(box.z1()-1)/16))
                h.assertTrue(cells.contains(cell),"solid inside template for selection and collision: "+box+" at "+cell);
        var master=(com.immersiveaeronautics.machine.MachineBlockEntity)level.getBlockEntity(at.apply(t.getMasterFromOriginOffset()));
        var size=t.getSize(level);
        for(var d:IndustrialBody.model(t).drums()) {
            double r=d.radius()*Math.cos(Math.PI/8);
            int along=d.horizontal()?size.getX():size.getY(), across=d.horizontal()?size.getY():size.getX();
            h.assertTrue(d.start()>=0 && d.end()<=16*along && d.a()>=r && d.a()+r<=16*across &&
                    d.depth()>=r && d.depth()+r<=16*size.getZ(),"drum inside template "+d);
        }
        for(var cell:BlockPos.betweenClosed(0,0,0,size.getX()-1,size.getY()-1,size.getZ()-1)) {
            var p=at.apply(cell);
            var expected=IndustrialBody.shape(master,p);
            String label=t.getUniqueName()+" at "+cell;
            h.assertTrue(cells.contains(cell)!=expected.isEmpty(),"template matches solid "+label);
            if(!cells.contains(cell)) continue;
            var state=level.getBlockState(p);
            for(var actual:List.of(state.getShape(level,p),state.getCollisionShape(level,p)))
                h.assertTrue(!net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(expected,actual,
                        net.minecraft.world.phys.shapes.BooleanOp.NOT_SAME),"selection and collision "+label);
        }
    }

    // Ray through the middle of a pixel row, measuring outward from the back of this cell.
    private static void checkFace(GameTestHelper h, BlockPos pos, Direction face, int row, int depth, String part) {
        checkFace(h,pos,face,row,depth,part,face.getClockWise(),0);
    }

    private static void checkFace(GameTestHelper h, BlockPos pos, Direction face, int row, double depth, String part,
                                  Direction right, double lateral) {
        var level=h.getLevel();
        var state=level.getBlockState(pos);
        var dir=Vec3.atLowerCornerOf(face.getNormal());
        var across=Vec3.atLowerCornerOf(right.getNormal());
        var alongRow=face==Direction.UP ? Vec3.atLowerCornerOf(right.getClockWise().getNormal()) : new Vec3(0,1,0);
        var center=Vec3.atCenterOf(pos).add(alongRow.scale((row-7.5)/16)).add(across.scale(lateral/16));
        Vec3 start=center.add(dir), end=center.subtract(dir);
        for (var surface : List.of(state.getShape(level,pos),state.getCollisionShape(level,pos))) {
            var hit=surface.clip(start,end,pos);
            h.assertTrue(hit!=null && hit.getDirection()==face &&
                    hit.getLocation().distanceToSqr(center.add(dir.scale((depth-8)/16.)))<1e-10,
                    part+" depth "+depth+" at "+pos+" facing "+face+", hit "+(hit==null?"air":hit.getLocation()));
        }
    }

    @GameTest(template="empty")
    public static void alloyFenceCraftingAndDrops(GameTestHelper h) {
        var ingot=new ItemStack(IAContent.INGOT_AEROSPACE_ALLOY.get());
        var plate=new ItemStack(IAContent.PLATE_AEROSPACE_ALLOY.get());
        var input=CraftingInput.of(3,2,List.of(ingot,plate,ingot,ingot,plate,ingot));
        var level=h.getLevel();
        var recipe=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow();
        var output=recipe.value().assemble(input,level.registryAccess());
        var fence=IAContent.AEROSPACE_FENCE.get();
        h.assertTrue(output.getCount()==6 && output.is(fence.asItem()),"alloy fence recipe and count");
        var state=fence.defaultBlockState();
        h.assertTrue(state.is(BlockTags.MINEABLE_WITH_PICKAXE) && state.is(BlockTags.FENCES),"tool and connection tags");
        var drops=Block.getDrops(state,level,h.absolutePos(new BlockPos(3,1,3)),null,null,new ItemStack(Items.IRON_PICKAXE));
        h.assertTrue(drops.size()==1 && drops.getFirst().is(fence.asItem()),"mine and recover the fence");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void alloyFenceConnectsAndDetaches(GameTestHelper h) {
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(6,2,6));
        var fence=IAContent.AEROSPACE_FENCE.get().defaultBlockState();
        level.setBlockAndUpdate(pos,fence);
        level.setBlockAndUpdate(pos.east(),fence);
        level.setBlockAndUpdate(pos.north(),IAContent.SHEETMETAL_AEROSPACE_ALLOY.get().defaultBlockState());
        var state=level.getBlockState(pos);
        h.assertTrue(state.getValue(FenceBlock.EAST)&&state.getValue(FenceBlock.NORTH),"fence connects to fence and plating");
        level.setBlockAndUpdate(pos.east(),Blocks.AIR.defaultBlockState());
        h.assertTrue(!level.getBlockState(pos).getValue(FenceBlock.EAST),"fence arm disappears on removal");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void onlyActualInletsGetTheBlueMarker(GameTestHelper h) {
        int marked=0;
        for(var template:IAMultiblocks.TEMPLATES)for(var pair:template.ports().entrySet()){
            var port=pair.getValue();
            if(!port.isFluidInput())continue;
            h.assertTrue(port.type()==IndustrialPort.Type.FLUID && port.face().getAxis().isHorizontal(),"fluid input on a side");
            h.assertTrue(template.getStructure(h.getLevel()).stream().anyMatch(s->s.pos().equals(pair.getKey())),"marked cell exists");
            h.assertTrue(template.getStructure(h.getLevel()).stream().noneMatch(s->s.pos().equals(pair.getKey().relative(port.face()))),"pipe has room");
            marked++;
        }
        h.assertTrue(marked==14,"eleven industrial and three vehicle inlets");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void realIEPipeReachesMarkedInput(GameTestHelper h) {
        var level=h.getLevel();var origin=h.absolutePos(new BlockPos(6,1,6));
        var machine=IAMultiblocks.HEAT_EXCHANGER;
        for(var info:machine.getStructure(level))level.setBlockAndUpdate(origin.offset(info.pos()),info.state());
        h.assertTrue(machine.createStructure(level,origin.offset(machine.getTriggerOffset()),Direction.SOUTH,
                h.makeMockPlayer(GameType.SURVIVAL)),"form heat exchanger");
        var inlet=origin.offset(0,1,1);
        var part=(FormedPartBlockEntity)level.getBlockEntity(inlet);
        h.assertTrue(part.port().isFluidInput()&&part.port().face()==Direction.WEST,"blue marker faces the pipe");
        Block pipe=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:fluid_pipe"));
        var pos=inlet.west();
        level.setBlockAndUpdate(pos,pipe.defaultBlockState());
        level.updateNeighborsAt(pos,pipe);
        level.invalidateCapabilities(pos);
        h.runAfterDelay(5,()->{
            var handler=level.getCapability(Capabilities.FluidHandler.BLOCK,pos,Direction.WEST);
            var fluid=new FluidStack(IAFluids.get("methanol"),1000);
            h.assertTrue(handler!=null && handler.fill(fluid,EXECUTE)>0,"real IE pipe delivers fluid");
            h.assertTrue(part.master().inputTank(0).getFluidAmount()>0,"fluid reached the marked tank");
            h.succeed();
        });
    }
}
