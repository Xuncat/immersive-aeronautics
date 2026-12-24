package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.machine.MachineMenu;
import com.immersiveaeronautics.machine.MachineBlock;
import com.immersiveaeronautics.multiblock.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import com.immersiveaeronautics.flight.FlightEntity;
import com.immersiveaeronautics.flight.FlightSequence;
import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.registry.IAFluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(IAMultiblocks.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VehicleSeatTests {
    private static BlockPos origin(GameTestHelper h) { return h.absolutePos(new BlockPos(6, 1, 6)); }
    private static BlockPos at(BlockPos origin, BlockPos local) { return TemplateMultiblock.withSettingsAndOffset(origin, local, Mirror.NONE, Rotation.NONE); }
    private static final BlockPos SEAT = new BlockPos(2, 15, 4);

    @GameTest(template="empty")
    public static void reserveShortensClimb(GameTestHelper h) {
        h.assertTrue(FlightEntity.climbDuration(8000,8000)==132
                && FlightEntity.climbDuration(16000,8000)==120
                && FlightEntity.climbDuration(80000,8000)==110,"travel follows limiting reserve");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void interplanetaryCameraAndDescent(GameTestHelper h) {
        h.assertTrue(!FlightSequence.exterior(false,true,FlightSequence.PAD_SHOT-1,320,false),"start in the cabin");
        h.assertTrue(FlightSequence.exterior(false,true,FlightSequence.PAD_SHOT,320,false),"short ignition shot");
        h.assertTrue(!FlightSequence.exterior(false,true,FlightSequence.LIFTOFF_END,320,false)
                && !FlightSequence.exterior(false,true,800,320,false),"ascent and coast return to the cabin");
        h.assertTrue(FlightSequence.PAD_SHOT<FlightSequence.COUNTDOWN
                && FlightSequence.ascent(.05,.35)<.01 && FlightSequence.ascent(1,.35)==1,
                "the pad shot sees ignition before the staged ascent eases away to its original height");
        h.assertTrue(!FlightSequence.exterior(true,true,0,320,false),"dimension handoff stays in the cabin");
        h.assertTrue(FlightSequence.exterior(true,true,FlightSequence.DIVE,320,false)
                && !FlightSequence.exterior(true,false,FlightSequence.DIVE,320,false),"only Earth gets a brief entry shot");
        h.assertTrue(!FlightSequence.exterior(true,true,FlightSequence.ENTRY_END,320,false)
                && FlightSequence.exterior(true,false,FlightSequence.LANDING_SHOT,320,false),"cabin reentry followed by a short landing shot");
        double previous=1;
        for(int tick=0;tick<=FlightSequence.APPROACH+FlightSequence.LANDING;tick++) {
            h.assertTrue(!FlightSequence.exterior(false,true,tick,320,true) && !FlightSequence.exterior(true,true,tick,320,true),
                    "skip survives both halves");
            double y=FlightSequence.descent(tick);
            h.assertTrue(y>=0 && y<=previous && (tick>FlightSequence.DIVE || y==1),"hold until the dive, then descend");
            previous=y;
        }
        h.assertTrue(previous==0 && FlightSequence.descent(400)==0,"land exactly, including delayed docking");
        int brake=FlightSequence.APPROACH;
        double atBrake=FlightSequence.descent(brake);
        double speedBefore=FlightSequence.descent(brake-1)-atBrake;
        double speedAfter=atBrake-FlightSequence.descent(brake+1);
        h.assertTrue(atBrake<.75 && Math.abs(speedAfter-speedBefore)<.001
                && FlightSequence.descent(brake+20)-FlightSequence.descent(brake+21)<speedAfter,
                "lose altitude in the dive and brake smoothly on approach");
        int cruise=FlightSequence.CRUISE;
        h.assertTrue(cruise>2*FlightSequence.climb(132) && cruise>2*(FlightSequence.APPROACH+FlightSequence.LANDING),
                "the coast occupies most of the trip");
        h.assertTrue(FlightSequence.cameraBank(-1,cruise)==0 && FlightSequence.cameraBank(cruise,cruise)==0
                && FlightSequence.cameraBank(cruise/2f,cruise)>0,"bank gently and level out for arrival");
        for(int tick=0;tick<cruise;tick++) {
            float turn=FlightSequence.cameraBank(tick+1,cruise)-FlightSequence.cameraBank(tick,cruise);
            h.assertTrue(Math.abs(turn)*20<.301,"stay below the cruise roll speed limit");
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void cabinEntryAndLunarBraking(GameTestHelper h) {
        double previous=1;
        for(int tick=0;tick<=FlightSequence.APPROACH+FlightSequence.LANDING;tick++) {
            double moon=FlightSequence.descent(tick,false);
            h.assertTrue(moon>=0 && moon<=previous,"Moon descent never climbs or overshoots");
            previous=moon;
            h.assertTrue(FlightSequence.heat(false,true,tick)==0 && FlightSequence.attitude(false,true,tick)==0
                    && FlightSequence.heat(true,false,tick)==0,"no lunar atmosphere or ascent heating");
            if(tick>=FlightSequence.ENTRY_END && tick<FlightSequence.LEVEL_OUT)
                h.assertTrue(!FlightSequence.exterior(true,true,tick,320,false),"attitude correction is seen from the cabin");
        }
        h.assertTrue(previous==0 && FlightSequence.descent(FlightSequence.DIVE,false)==1,"Moon hold and exact touchdown");
        h.assertTrue(FlightSequence.descent(279,false)<.0001,"Moon reaches the ground with gentle vertical speed");
        h.assertTrue(FlightSequence.attitude(true,true,0)==0 && FlightSequence.attitude(true,true,FlightSequence.DIVE)==180
                && FlightSequence.attitude(true,true,FlightSequence.LEVEL_OUT)==0,"continuous entry, head-down passage and level-out");
        h.assertTrue(FlightSequence.heat(true,true,FlightSequence.ENTRY_END)==0
                && FlightSequence.heat(true,true,FlightSequence.APPROACH)>.9
                && FlightSequence.heat(true,true,FlightSequence.LANDING_SHOT)==0,"heat rises during entry and clears before landing");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void journeyClockSurvivesReload(GameTestHelper h) {
        for(int route:new int[]{FlightEntity.HOME, FlightEntity.MOON}) {
            var entity=new FlightEntity(FlightEntity.TYPE.get(),h.getLevel());
            var saved=entity.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            saved.putInt("Time",420);
            saved.putInt("Route",route);
            saved.putInt("AscentTicks",246);
            saved.putBoolean("Journey",true);
            entity.load(saved);
            var restored=new FlightEntity(FlightEntity.TYPE.get(),h.getLevel());
            restored.load(entity.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            h.assertTrue(restored.clock()==420 && restored.journey()==route &&
                    restored.cruiseStart()==FlightSequence.COUNTDOWN+246,"restore the route and the extended clock");
            h.assertTrue(restored.cruiseDuration()==220,"a flight without a saved cruise duration keeps its old schedule");
            saved.putInt("CruiseDuration",FlightSequence.CRUISE);
            entity.load(saved);
            restored.load(entity.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            h.assertTrue(restored.cruiseDuration()==FlightSequence.CRUISE && restored.clock()==420,
                    "the longer coast survives saving mid-flight");
            saved.remove("Journey");
            saved.putInt("AscentTicks",120);
            restored.load(saved);
            h.assertTrue(restored.journey()==0 && restored.flightTicks()==420,"legacy save retains the original flight path");
        }
        h.succeed();
    }

    @GameTest(template="empty", timeoutTicks=280, batch="flight")
    public static void trialRestoresHullAndSeparatesSide(GameTestHelper h) {
        trialWithPair(h,0);
    }

    @GameTest(template="empty", timeoutTicks=280, batch="legacy_booster")
    public static void trialRecoversLegacyReserve(GameTestHelper h) {
        trialWithPair(h,28000);
    }

    private static void trialWithPair(GameTestHelper h,int legacyReserve) {
        var m=formedHull(h);
        var base=m.getBlockPos();
        var world=h.getLevel();
        var side=IAMultiblocks.BOOSTER;
        var offset=origin(h).offset(-4,0,2);
        // The test harness places invisible boundary blocks across this template's launch column.
        for(var pos:BlockPos.betweenClosed(offset.west(5),offset.offset(18,59,5)))
            if(world.getBlockState(pos).is(Blocks.BARRIER)) world.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
        for(var info:side.getStructure(world)) world.setBlock(offset.offset(info.pos()),info.state(),Block.UPDATE_ALL);
        h.assertTrue(side.createStructure(world,offset.offset(side.getTriggerOffset()),Direction.SOUTH,h.makeMockPlayer(GameType.SURVIVAL)),"side forms");
        var attached=FlightEntity.attached(m);
        h.assertTrue(attached.size()==1,"side mount found");
        var sidePad=attached.getFirst().getBlockPos();
        var pilot=new net.minecraft.server.level.ServerPlayer(world.getServer(),world,new GameProfile(UUID.randomUUID(),"trial"),
                net.minecraft.server.level.ClientInformation.createDefault()){
            @Override public void tick() {}
            String reason;
            @Override public void displayClientMessage(net.minecraft.network.chat.Component text,boolean overlay) {
                reason=text.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents c ? c.getKey():text.getString();
            }
        };
        // NeoForge's FakePlayer disables riding. Use only its inert connection, keeping vanilla mount logic.
        pilot.connection=new FakePlayer(world,new GameProfile(UUID.randomUUID(),"dummy")).connection;
        world.addFreshEntity(pilot);
        pilot.setPos(Vec3.atBottomCenterOf(at(origin(h),SEAT)));
        h.assertTrue(m.createMenu(1,pilot.getInventory(),pilot)==null,"no cockpit before seating");
        h.assertTrue(m.seat(pilot),"seated");
        var cockpit=m.createMenu(2,pilot.getInventory(),pilot);
        h.assertTrue(cockpit!=null && cockpit.slots.isEmpty() && cockpit.stillValid(pilot),"pilot may open controls");
        var other=new FakePlayer(world,new GameProfile(UUID.randomUUID(),"outside"));
        h.assertTrue(m.createMenu(3,other.getInventory(),other)==null && !cockpit.clickMenuButton(other,0),"outside cannot operate controls");
        m.inputTank(0).fill(new FluidStack(IAFluids.get("dinitrogen_tetroxide"),9000),EXECUTE);
        m.inputTank(1).fill(new FluidStack(IAFluids.get("udmh"),9000),EXECUTE);
        pilot.containerMenu=cockpit;
        h.assertTrue(!FlightEntity.depart(m,pilot,FlightEntity.TRIAL) && !FlightEntity.depart(m,pilot,FlightEntity.MOON)
                && ((MachineMenu)cockpit).refusal().equals("side_pair")
                && pilot.reason==null && m.inputTank(1).getFluidAmount()==9000,"missing side only warns in cockpit");
        pilot.containerMenu=pilot.inventoryMenu;
        var right=mount(h,Rotation.NONE,Mirror.NONE,true,0);
        h.assertTrue(right.inputTank(1).isEmpty() && attached.getFirst().inputTank(1).isEmpty(),"dry boosters");
        h.assertTrue(!FlightEntity.depart(m,new FakePlayer(world,new GameProfile(UUID.randomUUID(),"other")),4),"only seated pilot may launch");
        if (legacyReserve>0) attached.getFirst().inputTank(1).fill(new FluidStack(IAFluids.get("udmh"),legacyReserve),EXECUTE);
        var roof=base.above(20); // clear the 32-layer nose
        world.setBlockAndUpdate(roof,Blocks.STONE.defaultBlockState());
        h.assertTrue(!FlightEntity.depart(m,pilot,4)&&m.inputTank(0).getFluidAmount()==9000,"roof blocks without debiting");
        world.setBlockAndUpdate(roof,Blocks.AIR.defaultBlockState());
        h.assertTrue(FlightEntity.depart(m,pilot,4),"trial starts: "+pilot.reason);
        h.assertTrue(world.isEmptyBlock(base) && pilot.getVehicle() instanceof FlightEntity,"moving ship owns pilot and hull");
        pilot.stopRiding();
        h.assertTrue(pilot.isPassenger(),"cannot jump out mid-flight");
        h.runAfterDelay(77,()->{
            var sides=world.getEntitiesOfClass(FlightEntity.class,new net.minecraft.world.phys.AABB(sidePad).inflate(60),FlightEntity::secondary);
            h.assertTrue(sides.size()==2 && sides.stream().allMatch(FlightEntity::descending),
                    "both boosters separate together");
            h.assertTrue(sides.stream().anyMatch(f->f.getX()>right.getBlockPos().getX()+1),"east booster moves outward");
            var separating=sides.stream().filter(f->f.getX()<sidePad.getX()).findFirst().orElseThrow();
            h.assertTrue(separating.descending() && separating.getX()<sidePad.getX()-1,
                    "western booster travels outward before returning to its pad");
            var saved=separating.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            var copy=new FlightEntity(FlightEntity.TYPE.get(),world);
            copy.load(saved);
            h.assertTrue(saved.contains("BoosterSeparation") && saved.getInt("SeparationTicks")>0
                    && copy.saveWithoutId(new net.minecraft.nbt.CompoundTag()).getCompound("BoosterSeparation").equals(saved.getCompound("BoosterSeparation")),
                    "mid-separation save retains the planned return path");
            copy.tick();
            h.assertTrue(copy.getX()<separating.getX(),"a reloaded booster continues outward from its saved position");
        });
        h.runAfterDelay(60,()->{
            h.assertTrue(pilot.getVehicle() instanceof FlightEntity f && f.getY()>base.getY()+8,"main climbed");
            var flight=(FlightEntity)pilot.getVehicle();
            var saved=flight.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            h.assertTrue(saved.getInt("AscentTicks")==129 && saved.getDouble("Slowdown")>.37,"flight stores reserve curve");
        });
        h.runAfterDelay(180,()->{
            for(var info:side.getStructure(world)) h.assertTrue(world.getBlockState(offset.offset(info.pos())).is(info.state().getBlock()),"side restored as materials");
            int recovered=0;
            for (var info:side.getStructure(world))
                if (world.getBlockEntity(offset.offset(info.pos())) instanceof MachineBlockEntity tank)
                    recovered+=tank.inputTank(0).getFluidAmount();
            h.assertTrue(recovered==legacyReserve,"recovered reserve "+recovered);
            world.setBlockAndUpdate(base,Blocks.GLASS.defaultBlockState());
        });
        h.runAfterDelay(207,()->{
            h.assertTrue(pilot.isPassenger() && world.getBlockState(base).is(Blocks.GLASS),"occupied pad is preserved");
            world.setBlockAndUpdate(base,Blocks.AIR.defaultBlockState());
        });
        h.runAfterDelay(220,()->{
            h.assertTrue(!pilot.isPassenger() && world.getBlockEntity(base) instanceof MachineBlockEntity,"safe landing");
            var docked=(MachineBlockEntity)world.getBlockEntity(base);
            h.assertTrue(!docked.hasPassenger() && docked.inputTank(0).getFluidAmount()==1000 && docked.inputTank(1).getFluidAmount()==1000,"single debit");
            pilot.discard();
            h.succeed();
        });
    }

    private static MachineBlockEntity mount(GameTestHelper h, Rotation rotation, Mirror shipMirror, boolean right, int shift) {
        var level=h.getLevel();
        var template=IAMultiblocks.BOOSTER;
        var mirror=right ^ (shipMirror==Mirror.FRONT_BACK) ? Mirror.FRONT_BACK : Mirror.NONE;
        var base=TemplateMultiblock.withSettingsAndOffset(origin(h),new BlockPos(right?9:-4,0,2+shift),shipMirror,rotation);
        for(var info:template.getStructure(level)) {
            var pos=TemplateMultiblock.withSettingsAndOffset(base,info.pos(),mirror,rotation);
            level.setBlock(pos,info.state().mirror(mirror).rotate(rotation),Block.UPDATE_ALL);
        }
        var trigger=TemplateMultiblock.withSettingsAndOffset(base,template.getTriggerOffset(),mirror,rotation);
        h.assertTrue(template.createStructure(level,trigger,rotation.rotate(Direction.SOUTH),h.makeMockPlayer(GameType.SURVIVAL)),"side forms");
        var master=TemplateMultiblock.withSettingsAndOffset(base,template.getMasterFromOriginOffset(),mirror,rotation);
        return (MachineBlockEntity)level.getBlockEntity(master);
    }

    @GameTest(template="empty",batch="paired_locks",timeoutTicks=300)
    public static void pairedLocksAndMainInletsRotateTogether(GameTestHelper h) {
        var level=h.getLevel();
        for (var rotation:Rotation.values()) for(var mirror:new Mirror[]{Mirror.NONE,Mirror.FRONT_BACK}) {
            String view=rotation+" "+mirror;
            for(var local:BlockPos.betweenClosed(-5,0,0,10,11,9))
                level.setBlock(TemplateMultiblock.withSettingsAndOffset(origin(h),local,mirror,rotation),Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
            var main=formedHull(h,rotation,mirror);
            var left=mount(h,rotation,mirror,false,0);
            var right=mount(h,rotation,mirror,true,0);
            var pair=FlightEntity.attached(main);
            h.assertTrue(pair.size()==2 && pair.contains(left) && pair.contains(right),"both sides "+view);
            for(int x:new int[]{-4,2,3,9}) {
                boolean side=x<0 || x>5;
                var local=new BlockPos(x,1,side?4:2);
                var pos=TemplateMultiblock.withSettingsAndOffset(origin(h),local,mirror,rotation);
                var face=rotation.rotate(mirror.mirror(!side?Direction.NORTH:x<0?Direction.WEST:Direction.EAST));
                var handler=level.getCapability(Capabilities.FluidHandler.BLOCK,pos,face);
                h.assertTrue(handler!=null && level.isEmptyBlock(pos.relative(face)),"port exposed "+local+" "+view);
                if (side) {
                    h.assertTrue(handler.fill(new FluidStack(IAFluids.get("udmh"),250),EXECUTE)==0,"no side fill");
                    continue;
                }
                h.assertTrue(handler.fill(new FluidStack(IAFluids.get(x==2?"dinitrogen_tetroxide":"udmh"),250),EXECUTE)==250
                        && main.inputTank(x==2?0:1).getFluidAmount()==250,"correct port tank "+view);
                main.inputTank(x==2?0:1).drain(250,EXECUTE);
            }
            for (int x : new int[]{-3,-2,7,8}) {
                var pos=TemplateMultiblock.withSettingsAndOffset(origin(h),new BlockPos(x,0,2),mirror,rotation);
                var shape=level.getBlockState(pos).getCollisionShape(level,pos).bounds();
                var axis=rotation.rotate(Direction.WEST).getAxis();
                boolean low=(x==-3 || x==7);
                var inward=rotation.rotate(mirror.mirror(low?Direction.EAST:Direction.WEST));
                h.assertTrue(shape.max(axis)-shape.min(axis)<.5 && (inward.getAxisDirection()==Direction.AxisDirection.POSITIVE
                        ? shape.max(axis)==1 : shape.min(axis)==0),"fin halves meet at centre "+view);
            }
            var damaged=TemplateMultiblock.withSettingsAndOffset(origin(h),new BlockPos(-1,8,4),mirror,rotation);
            var saved=IAMultiblocks.snapshot(level,damaged);
            level.setBlock(damaged,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
            h.assertTrue(FlightEntity.attached(main).equals(java.util.List.of(right)),"missing upper half rejects only one side "+view);
            var restore=new net.minecraft.nbt.ListTag();
            restore.add(saved);
            IAMultiblocks.restore(level,restore);
            for (var machine : java.util.List.of(left,right,main)) {
                machine.setRunning(false);
                h.assertTrue(IAMultiblocks.disassemble(level,machine.getBlockPos()),"dismantle "+view);
            }
        }
        h.succeed();
    }

    @GameTest(template="empty",batch="shifted_module")
    public static void oneBlockShiftCannotCatchHalfALock(GameTestHelper h) {
        var main=formedHull(h);
        mount(h,Rotation.NONE,Mirror.NONE,false,1);
        mount(h,Rotation.NONE,Mirror.NONE,true,-1);
        h.assertTrue(FlightEntity.attached(main).isEmpty(),"neither half-plate can latch");
        h.succeed();
    }

    @GameTest(template="empty",batch="dual_mount")
    public static void bothMountsFollowRotatedHullAndSurviveRefit(GameTestHelper h) {
        var level=h.getLevel();
        var rotation=Rotation.CLOCKWISE_90;
        var main=formedHull(h,rotation);
        mount(h,rotation,Mirror.NONE,false,0);
        mount(h,rotation,Mirror.NONE,true,0);
        var sides=FlightEntity.attached(main);
        h.assertTrue(sides.size()==2,"both sides attach to the rotated hull");
        var side=sides.getLast();
        var engineer=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"engineer"));
        var control=BlockPos.of(side.getPersistentData().getCompound("IAFormation").getLong("RedstonePos"));
        var part=(FormedPartBlockEntity)level.getBlockEntity(control);
        h.assertTrue(side.createMenu(1,engineer.getInventory(),engineer)==null,"no booster menu");
        engineer.setShiftKeyDown(true);
        MachineBlock.open(level,side.getBlockPos(),engineer,part.port());
        h.assertTrue(!side.isRunning(),"rotated booster can stop without a menu");
        h.assertTrue(IAMultiblocks.disassemble(level,sides.getLast().getBlockPos()),"empty side can be removed");
        h.assertTrue(FlightEntity.attached(main).equals(java.util.List.of(sides.getFirst())),"raw materials no longer count as a mounted side");
        h.succeed();
    }

    @GameTest(template="empty",batch="flight")
    public static void lunarTerrainCodecAndHeight(GameTestHelper h) {
        // GameTestServer creates a flat preset without custom dimensions. Exercise the real generator codec.
        var level=h.getLevel();
        var file=net.minecraft.resources.ResourceLocation.parse("immersive_aeronautics:dimension/moon.json");
        try(var reader=level.getServer().getResourceManager().openAsReader(file)) {
            var json=com.google.gson.JsonParser.parseReader(reader).getAsJsonObject().get("generator");
            var ops=level.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
            var generator=net.minecraft.world.level.chunk.ChunkGenerator.CODEC.parse(ops,json).getOrThrow();
            var random=level.getChunkSource().randomState();
            var col=generator.getBaseColumn(8,8,level,random);
            int y=generator.getBaseHeight(8,8,net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,level,random);
            h.assertTrue(y>40 && col.getBlock(y).isAir() && col.getBlock(y-1).getFluidState().isEmpty(),"dry ground");
            h.assertTrue(col.getBlock(y-4).is(com.immersiveaeronautics.registry.IAContent.REGOLITH.get()),"regolith under shallow ice");
            h.assertTrue(col.getBlock(0).is(Blocks.BEDROCK),"bedrock");
            h.assertTrue(generator.getBiomeSource().possibleBiomes().size()==2,"two biomes");
            boolean ice = false;
            for (int x = -192; x <= 192 && !ice; x += 8) for (int z = -192; z <= 192; z += 8) {
                int top = generator.getBaseHeight(x,z,net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,level,random);
                var sample = generator.getBaseColumn(x,z,level,random);
                if (sample.getBlock(top-1).is(com.immersiveaeronautics.registry.IAContent.WATER_ICE.get())) {
                    h.assertTrue(sample.getBlock(top-4).is(com.immersiveaeronautics.registry.IAContent.REGOLITH.get())
                            && sample.getBlock(top).isAir(), "ice pockets preserve surface and bedrock profile");
                    ice = true;
                    break;
                }
            }
            h.assertTrue(ice,"generated water ice");
        } catch(java.io.IOException e) { throw new IllegalStateException(e); }
        h.succeed();
    }

    private static MachineBlockEntity formedHull(GameTestHelper h) {
        return formedHull(h,Rotation.NONE);
    }

    private static MachineBlockEntity formedHull(GameTestHelper h, Rotation rotation) {
        return formedHull(h, rotation, Mirror.NONE);
    }

    private static MachineBlockEntity formedHull(GameTestHelper h, Rotation rotation, Mirror mirror) {
        var template = IAMultiblocks.SPACECRAFT;
        BlockPos origin = origin(h);
        for (var local : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(5,27,9)))
            h.getLevel().setBlock(TemplateMultiblock.withSettingsAndOffset(origin, local, mirror, rotation),
                    Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (var info : template.getStructure(h.getLevel())) {
            BlockPos pos = TemplateMultiblock.withSettingsAndOffset(origin,info.pos(),mirror,rotation);
            h.getLevel().setBlock(pos, info.state().mirror(mirror).rotate(rotation), Block.UPDATE_ALL);
            BlockEntity entity = h.getLevel().getBlockEntity(pos);
            if (entity != null && info.nbt() != null) entity.loadWithComponents(info.nbt(), h.getLevel().registryAccess());
        }
        BlockPos trigger=TemplateMultiblock.withSettingsAndOffset(origin,template.getTriggerOffset(),mirror,rotation);
        h.assertTrue(template.createStructure(h.getLevel(),trigger,rotation.rotate(Direction.SOUTH),h.makeMockPlayer(GameType.SURVIVAL)), "spacecraft forms");
        BlockEntity entity = h.getLevel().getBlockEntity(TemplateMultiblock.withSettingsAndOffset(origin,template.getMasterFromOriginOffset(),mirror,rotation));
        h.assertTrue(entity instanceof MachineBlockEntity, "master exists");
        return (MachineBlockEntity) entity;
    }

    @GameTest(template = "empty")
    public static void formedCabinFloorSupportsAllFourCellsWithoutAddingBlocks(GameTestHelper h) {
        var machine = formedHull(h,Rotation.COUNTERCLOCKWISE_90);
        BlockPos first = BlockPos.of(machine.getPersistentData().getLong("CabinMin"));
        BlockPos last = BlockPos.of(machine.getPersistentData().getLong("CabinMax")).atY(first.getY());
        for (BlockPos feet : BlockPos.betweenClosed(first,last)) {
            h.assertTrue(h.getLevel().isEmptyBlock(feet.below()),"deck adds no blocks to the template");
            var bounds = net.minecraft.world.entity.EntityType.PLAYER.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(feet));
            h.assertTrue(h.getLevel().noCollision(bounds),"passenger does not intersect the deck");
            h.assertTrue(!h.getLevel().noCollision(bounds.move(0,-.0784,0)),"deck stops normal gravity under the cabin");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void rotatedExteriorPlateBoardsBesideItsWindow(GameTestHelper h) {
        Rotation rotation=Rotation.CLOCKWISE_180;
        var machine=formedHull(h,rotation);
        BlockPos wall=TemplateMultiblock.withSettingsAndOffset(origin(h),new BlockPos(2,16,2),Mirror.NONE,rotation);
        var pos=BlockPos.of(machine.getPersistentData().getLong("SeatPos"));
        // containsCabin answers "does this cell sit inside the passenger cabin" — CabinSeat hands it a
        // player position, never a wall. The outer plate is one cell outside the recorded box, so the
        // seat must read true and the plate must read false; asserting both directions is what pins the
        // rotation of CabinMin/CabinMax. (2026-12-17: the earlier form asked containsCabin about the
        // plate itself, which no orientation can satisfy — the box spans z=4..5 and the plate sits at
        // the outer shell. Verified against scripts/generate-industrial-templates.mjs, layer rows 2-3.)
        h.assertTrue(machine.containsCabin(pos),"seat sits inside the cabin box after reversing both horizontal axes");
        h.assertTrue(!machine.containsCabin(wall),"outer plate stays outside the cabin box");
        h.assertTrue(machine.getBlockState().getValue(MachineBlock.FACING)==Direction.NORTH,"model follows the template front");
        h.assertTrue(machine.getPersistentData().getString("SeatFacing").equals("south"),"passenger looks out through the rotated window");
        h.assertTrue(pos.above().south(2).equals(wall),"seat sightline passes through the two layers");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void clientGetsHullTransformWithoutRollbackData(GameTestHelper h) {
        var machine=formedHull(h,Rotation.CLOCKWISE_90);
        var registry=h.getLevel().registryAccess();
        var update=machine.getUpdateTag(registry);
        var client=new MachineBlockEntity(machine.getBlockPos(),machine.getBlockState());
        client.loadWithComponents(update,registry);
        h.assertTrue(SpacecraftMultiblock.formedVehicle(client)==IAMultiblocks.SPACECRAFT,"client recognizes hull");
        h.assertTrue(!client.getPersistentData().getCompound("IAFormation").contains("Parts"),"no server rollback snapshots on wire");
        h.assertTrue(client.getPersistentData().getString("SeatFacing").equals("east"),"client seat orientation survives sync");
        machine.setRunning(false);
        h.assertTrue(IAMultiblocks.disassemble(h.getLevel(),machine.getBlockPos()),"sync leaves the server's snapshots intact");
        h.succeed();
    }

    private static net.minecraft.server.level.ServerPlayer seatedTestPlayer(GameTestHelper h) {
        var world=h.getLevel();
        var profile=new GameProfile(UUID.randomUUID(),"seat-test");
        var player=new net.minecraft.server.level.ServerPlayer(world.getServer(),world,profile,
                net.minecraft.server.level.ClientInformation.createDefault());
        player.connection=new FakePlayer(world,profile).connection;
        world.addFreshEntity(player);
        player.setPos(Vec3.atBottomCenterOf(at(origin(h),SEAT).south()));
        return player;
    }

    @GameTest(template = "empty")
    public static void leaveSeatOnCabinFloor(GameTestHelper h) {
        var machine=formedHull(h);
        var player=seatedTestPlayer(h);
        machine.tickServer();
        h.assertTrue(machine.seat(player),"player mounts inside the cabin");
        var seat=(com.immersiveaeronautics.flight.CabinSeat)player.getVehicle();
        player.stopRiding();
        h.assertTrue(!machine.hasPassenger() && !player.isPassenger(),"vanilla dismount clears the seat");
        h.assertTrue(machine.containsCabin(player.blockPosition()) && machine.seatPos().getY()==player.blockPosition().getY(),
                "stand inside the cabin at deck height");
        h.assertTrue(h.getLevel().noCollision(player,player.getBoundingBox()),"stand clear of the deck");
        h.assertTrue(seat.interact(player,net.minecraft.world.InteractionHand.MAIN_HAND).consumesAction(),"click chair to reboard");
        player.discard();
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void formingRecordsTheSeatBesideTheWindow(GameTestHelper h) {
        MachineBlockEntity machine = formedHull(h);
        h.assertTrue(machine.getPersistentData().getLong("SeatPos") == at(origin(h), SEAT).asLong(), "seat sits inside the cabin next to the window row");
        h.assertTrue(machine.getPersistentData().getString("SeatFacing").equals("north"), "seat faces the window it sits beside");
        h.assertTrue(!machine.containsCabin(at(origin(h), new BlockPos(1, 16, 4))), "the wall is outside the cabin interior");
        h.assertTrue(machine.containsCabin(at(origin(h), new BlockPos(2, 16, 4))), "cabin interior is part of the seat area");
        h.assertTrue(!machine.containsCabin(at(origin(h), new BlockPos(2, 26, 4))), "nose cone is outside the seat area");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void chairAndCockpitAreSeparateInteractions(GameTestHelper h) {
        var machine=formedHull(h);
        var player=seatedTestPlayer(h);
        var other=seatedTestPlayer(h);
        var world=h.getLevel();
        var panel=at(origin(h),new BlockPos(3,16,3));
        var wall=at(origin(h),new BlockPos(1,16,4));
        var panelEntity=world.getBlockEntity(panel);
        h.assertTrue(panelEntity instanceof FormedPartBlockEntity part && part.port()!=null
                && part.port().role().equals("cockpit"),"reachable cabin panel is part of the template");
        var wallHit=new net.minecraft.world.phys.BlockHitResult(wall.getCenter(),Direction.EAST,wall,false);
        h.assertTrue(world.getBlockState(wall).useWithoutItem(world,player,wallHit)==net.minecraft.world.InteractionResult.PASS,
                "ordinary cabin wall does nothing");
        h.assertTrue(machine.seat(player) && !machine.seat(other),"one passenger per chair");
        h.assertTrue(FlightEntity.isPilot(machine,player),"chair rider may operate the cockpit");
        player.stopRiding();
        h.assertTrue(machine.seat(other),"the next passenger can mount");
        player.discard();
        other.discard();
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void mirroredPlatformKeepsBothControlsReachable(GameTestHelper h) {
        var rotation = Rotation.COUNTERCLOCKWISE_90;
        var mirror = Mirror.FRONT_BACK;
        var machine = formedHull(h, rotation, mirror);
        var level = h.getLevel();
        h.assertTrue(IAMultiblocks.mirrored(machine), "asymmetric controls retain the mirror transform");
        for (int x=1; x<=4; x++) {
            var deck = TemplateMultiblock.withSettingsAndOffset(origin(h), new BlockPos(x,14,8), mirror,rotation);
            level.setBlockAndUpdate(deck, Blocks.STONE.defaultBlockState());
        }
        for (int x : new int[]{2,3}) {
            var pos = TemplateMultiblock.withSettingsAndOffset(origin(h), new BlockPos(x,17,7), mirror,rotation);
            var port = ((FormedPartBlockEntity)level.getBlockEntity(pos)).port();
            h.assertTrue(port.face()==Direction.EAST && level.isEmptyBlock(pos.east()), "both controls face the platform");
            h.assertTrue(port.type()==(x==2 ? IndustrialPort.Type.PANEL : IndustrialPort.Type.REDSTONE), "control role");
        }
        var tile = TemplateMultiblock.withSettingsAndOffset(origin(h),new BlockPos(2,15,7),mirror,rotation);
        var shut=level.getBlockState(tile).getCollisionShape(level,tile).bounds();
        h.assertTrue(shut.getXsize()<.22 && shut.getZsize()==1,"mirroring keeps the leaf thin along the facing axis");
        h.assertTrue(VehicleHatch.toggle(machine,h.makeMockPlayer(GameType.SURVIVAL)), "open mirrored door");
        h.runAfterDelay(8, () -> {
            h.assertTrue(level.getBlockState(tile).getCollisionShape(level,tile).isEmpty(), "walkable mirrored passage");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void rotatedHatchOpensBothLayersAndPreventsClosingOnPlayers(GameTestHelper h) {
        var rotation = Rotation.CLOCKWISE_90;
        var machine = formedHull(h, rotation);
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var tile = TemplateMultiblock.withSettingsAndOffset(origin(h), new BlockPos(2,15,7), Mirror.NONE, rotation);
        var outside = tile.relative(rotation.rotate(Direction.SOUTH), 2);
        player.setPos(Vec3.atBottomCenterOf(outside));
        h.assertTrue(!VehicleHatch.open(machine) && !level.getBlockState(tile).getCollisionShape(level,tile).isEmpty(),
                "hatch starts closed");
        var leaf=level.getBlockState(tile).getCollisionShape(level,tile).bounds();
        h.assertTrue(leaf.getXsize()<.22 && leaf.getZsize()==1,"closed leaf is a slab along the rotated facing axis");
        var inner=tile.relative(rotation.rotate(Direction.NORTH));
        h.assertTrue(level.getBlockState(inner).getCollisionShape(level,inner).isEmpty(),
                "the recess in front of the leaf is free");
        h.assertTrue(VehicleHatch.toggle(machine,player), "open from outside");
        h.runAfterDelay(4, () -> {
            var sliding=level.getBlockState(tile).getCollisionShape(level,tile).bounds();
            h.assertTrue(sliding.getZsize()>.4 && sliding.getZsize()<.6,"the leaf collision slides with the model");
        });
        h.runAfterDelay(8, () -> {
            for (var local : BlockPos.betweenClosed(2,15,6,3,16,7)) {
                var pos = TemplateMultiblock.withSettingsAndOffset(origin(h),local,Mirror.NONE,rotation);
                var state = level.getBlockState(pos);
                h.assertTrue(state.getCollisionShape(level,pos).isEmpty() && state.getShape(level,pos).isEmpty(),
                        "both layers open for collisions and targeting");
                h.assertTrue(!level.isEmptyBlock(pos), "door materials stay in the multiblock");
            }
            var frame = TemplateMultiblock.withSettingsAndOffset(origin(h),new BlockPos(1,15,7),Mirror.NONE,rotation);
            h.assertTrue(!level.getBlockState(frame).getShape(level,frame).isEmpty(), "frame remains clickable");
            var housing=level.getBlockState(frame).getCollisionShape(level,frame);
            h.assertTrue(housing.toAabbs().stream().noneMatch(box -> box.getXsize()>=1 && box.getZsize()>=1),
                    "the frame and the parked leaf do not occupy the full cell");
            player.setPos(Vec3.atBottomCenterOf(tile));
            h.assertTrue(!VehicleHatch.toggle(machine,player) && VehicleHatch.open(machine), "cannot close on operator");
            player.setPos(Vec3.atBottomCenterOf(outside));
            var item = new net.minecraft.world.entity.item.ItemEntity(level, tile.getX()+.5, tile.getY()+.25, tile.getZ()+.5,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT));
            level.addFreshEntity(item);
            machine.setRunning(false);
            h.assertTrue(!VehicleHatch.toggle(machine,player) && !IAMultiblocks.disassemble(level,tile),
                    "entity in passage blocks closing and dismantling");
            item.discard();
            h.assertTrue(VehicleHatch.toggle(machine,player) && !VehicleHatch.open(machine), "clear passage closes");
            h.runAfterDelay(8, () -> {
                h.assertTrue(!level.getBlockState(tile).getShape(level,tile).isEmpty(), "closed leaf can be targeted");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty")
    public static void openHatchSurvivesReloadAndClientSync(GameTestHelper h) {
        var machine = formedHull(h);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var registry = h.getLevel().registryAccess();
        h.assertTrue(VehicleHatch.toggle(machine,player), "open before saving");
        var saved = machine.saveWithFullMetadata(registry);
        var loaded = (MachineBlockEntity)BlockEntity.loadStatic(machine.getBlockPos(), machine.getBlockState(), saved, registry);
        h.assertTrue(SpacecraftMultiblock.upgraded(loaded) && VehicleHatch.open(loaded), "persisted open state");
        var client = new MachineBlockEntity(machine.getBlockPos(),machine.getBlockState());
        client.loadWithComponents(machine.getUpdateTag(registry),registry);
        h.assertTrue(VehicleHatch.open(client) && SpacecraftMultiblock.upgraded(client), "new client gets open door");
        h.assertTrue(!client.getPersistentData().getCompound("IAFormation").contains("Parts"), "sync omits snapshots");
        h.runAfterDelay(9, () -> {
            h.assertTrue(VehicleHatch.progress(machine,0) == 1, "leaves finish sliding");
            h.assertTrue(VehicleHatch.toggle(machine,player), "close after reload test");
            client.loadWithComponents(machine.getUpdateTag(registry),registry);
            h.assertTrue(!VehicleHatch.open(client), "close state reaches client");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void occupiedHullCannotBeDismantled(GameTestHelper h) {
        MachineBlockEntity machine = formedHull(h);
        var passenger=seatedTestPlayer(h);
        h.assertTrue(machine.seat(passenger), "passenger takes the seat");
        h.assertTrue(!machine.canDisassemble(), "occupied hull cannot be dismantled");
        var miner = IndustrialTemplateTests.miner(h);
        h.assertTrue(!miner.gameMode.destroyBlock(machine.getBlockPos()) && machine.isFormed(),
                "occupied hull rejects a pickaxe before any block is removed");
        passenger.stopRiding();
        passenger.setPos(Vec3.atBottomCenterOf(origin(h).north(5)));
        passenger.discard();
        machine.setRunning(false);
        h.assertTrue(machine.canDisassemble(), "empty stopped hull can be dismantled");
        h.succeed();
    }
}
