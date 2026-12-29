package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.IEProperties;
import blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler;
import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import blusunrize.immersiveengineering.api.tool.conveyor.ConveyorHandler;
import com.immersiveaeronautics.fluid.PortableBucket;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveconvergence.api.multiblock.disassembly.DisassemblyMode;
import com.immersiveconvergence.core.config.ICCommonConfig;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import com.immersiveaeronautics.machine.MachineBlock;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.multiblock.*;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(IAMultiblocks.MOD_ID)
@PrefixGameTestTemplate(false)
public final class IndustrialTemplateTests {
    static net.neoforged.neoforge.common.util.FakePlayer miner(GameTestHelper h) {
        var player = new net.neoforged.neoforge.common.util.FakePlayer(h.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "miner"));
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        return player;
    }

    private static BlockPos origin(GameTestHelper h) { return h.absolutePos(new BlockPos(6, 1, 6)); }
    private static BlockPos at(BlockPos origin, BlockPos local, Mirror mirror, Rotation rotation) {
        return TemplateMultiblock.withSettingsAndOffset(origin, local, mirror, rotation);
    }

    private static void build(GameTestHelper h, IndustrialMultiblock template, Mirror mirror, Rotation rotation) {
        BlockPos origin = origin(h);
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) for (int y = 0; y < 5; y++)
            h.getLevel().setBlock(origin.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (var info : template.getStructure(h.getLevel())) {
            BlockPos pos = at(origin, info.pos(), mirror, rotation);
            h.getLevel().setBlock(pos, info.state().mirror(mirror).rotate(rotation), Block.UPDATE_ALL);
            BlockEntity entity = h.getLevel().getBlockEntity(pos);
            if (entity != null && info.nbt() != null) entity.loadWithComponents(info.nbt(), h.getLevel().registryAccess());
        }
    }

    private static boolean form(GameTestHelper h, IndustrialMultiblock template, Mirror mirror, Rotation rotation) {
        return template.createStructure(h.getLevel(), at(origin(h), template.getTriggerOffset(), mirror, rotation),
                rotation.rotate(mirror.mirror(template.ports().get(template.getTriggerOffset()).face())),
                h.makeMockPlayer(GameType.SURVIVAL));
    }

    private static MachineBlockEntity master(GameTestHelper h, IndustrialMultiblock template, Mirror mirror, Rotation rotation) {
        BlockEntity entity = h.getLevel().getBlockEntity(at(origin(h), template.getMasterFromOriginOffset(), mirror, rotation));
        h.assertTrue(entity instanceof MachineBlockEntity, "formed central H must own the master entity");
        return (MachineBlockEntity) entity;
    }

    private static void assertPorts(GameTestHelper h, IndustrialMultiblock template, MachineBlockEntity master) {
        CompoundTag formation = master.getPersistentData().getCompound("IAFormation");
        Mirror mirror = Mirror.valueOf(formation.getString("Mirror"));
        Rotation rotation = Rotation.valueOf(formation.getString("Rotation"));
        BlockPos actualOrigin = BlockPos.of(formation.getLong("Origin"));
        for (var info : template.getStructure(h.getLevel())) {
            if (info.pos().equals(template.getMasterFromOriginOffset())) continue;
            BlockPos pos = at(actualOrigin, info.pos(), mirror, rotation);
            h.assertTrue(h.getLevel().getBlockEntity(pos) instanceof FormedPartBlockEntity, "persistent proxy missing: " + template.getUniqueName() + " rotation=" + rotation + " mirror=" + mirror + " local=" + info.pos() + " actual=" + pos + " state=" + h.getLevel().getBlockState(pos) + " master=" + master.getBlockPos() + " origin=" + actualOrigin);
            var part = (FormedPartBlockEntity) h.getLevel().getBlockEntity(pos);
            h.assertTrue(part.masterPos().equals(master.getBlockPos()), "proxy resolves the unique master");
            IndustrialPort port = template.ports().get(info.pos());
            Direction face = port == null ? null : rotation.rotate(mirror.mirror(port.face()));
            for (Direction side : Direction.values()) {
                boolean fluid = port != null && port.type() == IndustrialPort.Type.FLUID && side == face;
                boolean item = port != null && port.type() == IndustrialPort.Type.ITEM && side == face;
                boolean energy = port != null && port.type() == IndustrialPort.Type.ENERGY && side == face;
                h.assertTrue((h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, side) != null) == fluid,
                        "strict fluid face at " + info.pos() + " / " + side);
                h.assertTrue((h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, side) != null) == item,
                        "strict item face at " + info.pos() + " / " + side);
                h.assertTrue((h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, pos, side) != null) == energy,
                        "strict power face at " + info.pos() + " / " + side);
            }
            h.assertTrue(h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, null) == null, "unsided shell query stays closed");
        }
    }

    @GameTest(template = "empty")
    public static void reactorInletShowsEachCreativePour(GameTestHelper h) {
        var template = IAMultiblocks.REACTOR_PE;
        build(h, template, Mirror.NONE, Rotation.NONE);
        h.assertTrue(form(h, template, Mirror.NONE, Rotation.NONE), "form PE reactor");
        var machine = master(h, template, Mirror.NONE, Rotation.NONE);
        var level = h.getLevel();
        var pos = origin(h).offset(0, 2, 2);
        var part = (FormedPartBlockEntity) level.getBlockEntity(pos);
        var state = level.getBlockState(pos);
        var hit = new BlockHitResult(pos.getCenter(), Direction.WEST, pos, false);
        var player = h.makeMockPlayer(GameType.CREATIVE);
        player.getAbilities().instabuild = true;
        var bucket = PortableBucket.withContents(new ItemStack(IAContent.COATED_BUCKET.get()),
                new FluidStack(IAFluids.get("air"), 1000));
        player.setItemInHand(InteractionHand.MAIN_HAND, bucket);
        h.assertTrue(part.getOverlayText(state, player, hit.withDirection(Direction.SOUTH), false) == null,
                "no reading on a closed face");
        for (int i = 1; i <= 4; i++) {
            state.useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND, hit);
            var lines = part.getOverlayText(state, player, hit, false);
            h.assertTrue(lines != null && lines[0].getString().contains(String.valueOf(i * 1000)),
                    "inlet display after pour " + i);
            h.assertTrue(machine.inputTank(0).getFluidAmount() == i * 1000
                            && PortableBucket.contents(player.getMainHandItem()).getAmount() == 1000,
                    "only the reactor volume should change");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void productionTemplatesAreRegisteredAndSized(GameTestHelper h) {
        for(var template:IAMultiblocks.TEMPLATES) {
            var bounds=template.getSize(null);
            h.assertTrue(bounds.equals(template.getSize(h.getLevel())),"cold projector lookup matches template bounds");
        }
        String[] pages = {"industrial_compressor","industrial_heat_exchanger","spinning_machine",
                "industrial_loom","chemical_reactor_pe","chemical_reactor_ptfe","mixer_settler","breeding_vat"};
        h.assertTrue(IAMultiblocks.TEMPLATES.size()==pages.length+2,"eight industrial and two vehicle projections");
        for (int i=0; i<pages.length; i++) {
            var template=IAMultiblocks.TEMPLATES.get(i);
            String path="/assets/immersive_aeronautics/manual/"+pages[i]+".json";
            try (var stream=IndustrialTemplateTests.class.getResourceAsStream(path)) {
                var page=com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(
                        java.util.Objects.requireNonNull(stream,path), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                String id=page.getAsJsonObject("start").get("name").getAsString();
                h.assertTrue(template.getUniqueName().toString().equals(id),"manual and projection agree for "+pages[i]);
            } catch (java.io.IOException ex) {
                throw new java.io.UncheckedIOException(ex);
            }
            h.assertTrue(MultiblockHandler.getByUniqueName(ResourceLocation.parse("immersive_aeronautics:multiblocks/"+pages[i]))==null,
                    "retired projection "+pages[i]);
        }
        int[] counts = {53, 60, 37, 45, 48, 48, 89, 39, 804, 140};
        for (int i = 0; i < IAMultiblocks.TEMPLATES.size(); i++) {
            IndustrialMultiblock template = IAMultiblocks.TEMPLATES.get(i);
            h.assertTrue(MultiblockHandler.getByUniqueName(template.getUniqueName()) == template, "template registered once under its real ID");
            var structure = template.getStructure(h.getLevel());
            h.assertTrue(structure.size() == counts[i], "documented nonair material count");
            boolean vehicle = template.kind() == MachineKind.SPACECRAFT;
            var center = structure.stream().filter(info -> info.pos().equals(template.getMasterFromOriginOffset())).findFirst().orElseThrow();
            h.assertTrue(BuiltInRegistries.BLOCK.getKey(center.state().getBlock()).equals(ResourceLocation.parse(vehicle ? "immersive_aeronautics:aviation_engineering" : "immersiveengineering:heavy_engineering")), "documented master material");
            var trigger = structure.stream().filter(info -> info.pos().equals(template.getTriggerOffset())).findFirst().orElseThrow();
            h.assertTrue(BuiltInRegistries.BLOCK.getKey(trigger.state().getBlock()).equals(ResourceLocation.parse(vehicle ? "immersive_aeronautics:aviation_rs_engineering" : "immersiveengineering:rs_engineering")), "documented hammer trigger");
            if (template == IAMultiblocks.HEAT_EXCHANGER) {
                h.assertTrue(template.getSize(h.getLevel()).equals(new BlockPos(7,3,3)), "plate-fin exchanger dimensions");
                h.assertTrue(template.ports().get(new BlockPos(2,1,0)).role().equals("coolant")
                        && template.ports().get(new BlockPos(4,1,0)).role().equals("return"),
                        "separate rear connections leave a full block between pipe networks");
            }
            if (template.kind() == MachineKind.REACTOR) {
                Block lining = template.corrosionResistant() ? IAContent.PTFE.get() : IAContent.ENGINEERING_PLASTIC.get();
                h.assertTrue(structure.stream().filter(info -> info.state().is(lining)).count() == 8, "eight identical lining blocks");
                h.assertTrue(template.getSize(h.getLevel()).equals(new BlockPos(4, 4, 3)), "reactor X/Y/Z dimensions");
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void allRotationsMirrorsPortsAndDisassembly(GameTestHelper h) {
        for (IndustrialMultiblock template : IAMultiblocks.TEMPLATES) {
            if (template.kind() == MachineKind.SPACECRAFT) continue; // 28-block-tall hulls are covered by VehicleTemplateTests
            for (Rotation rotation : Rotation.values())
            for (Mirror mirror : new Mirror[]{Mirror.NONE, Mirror.FRONT_BACK}) {
                build(h, template, mirror, rotation);
                Map<BlockPos, BlockState> originals = new LinkedHashMap<>();
                for (var info : template.getStructure(h.getLevel())) {
                    BlockPos pos = at(origin(h), info.pos(), mirror, rotation);
                    originals.put(pos, h.getLevel().getBlockState(pos));
                }
                h.assertTrue(form(h, template, mirror, rotation), "formation " + template.getUniqueName() + " / " + rotation + " / " + mirror);
                MachineBlockEntity machine = master(h, template, mirror, rotation);
                var client = new MachineBlockEntity(machine.getBlockPos(), machine.getBlockState());
                client.loadWithComponents(machine.getUpdateTag(h.getLevel().registryAccess()), h.getLevel().registryAccess());
                h.assertTrue(IAMultiblocks.formedTemplate(client) == template && IAMultiblocks.mirrored(client) == IAMultiblocks.mirrored(machine),
                        "client selects the correct assembly, lining and handedness");
                h.assertTrue(machine.corrosionResistant() == template.corrosionResistant(), "lining tier reaches master");
                h.assertTrue(machine.getBlockState().getValue(MachineBlock.FACING) == rotation.rotate(Direction.SOUTH), "master panel faces the documented front");
                // A fully X-symmetric exchanger has the same physical build for either mirror;
                // IE deterministically picks the first valid state, so inspect its stored choice.
                assertPorts(h, template, machine);
                if (template instanceof WorkshopMultiblock) {
                    BlockPos local = template.getTriggerOffset();
                    var face = rotation.rotate(mirror.mirror(template.ports().get(local).face()));
                    var wire = at(origin(h),local,mirror,rotation).relative(face);
                    h.assertTrue(h.getLevel().isEmptyBlock(wire), "room to wire control "+template.getUniqueName());
                    h.getLevel().setBlockAndUpdate(wire,Blocks.REDSTONE_BLOCK.defaultBlockState());
                    h.assertTrue(machine.powered() && !machine.isRunning(), "stop on control signal");
                    h.getLevel().removeBlock(wire,false);
                    h.assertTrue(!machine.powered() && machine.isRunning(), "resume without signal");
                }
                if (template.kind() == MachineKind.COMPRESSOR) {
                    BlockPos outside = BlockPos.of(machine.getPersistentData().getCompound("IAFormation").getLong("IntakeNeighbor"));
                    h.assertTrue(IAMultiblocks.isIntakeOpen(h.getLevel(), machine.getBlockPos()), "unconnected transformed intake admits ambient air");
                    h.getLevel().setBlock(outside, Blocks.IRON_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
                    h.assertTrue(!IAMultiblocks.isIntakeOpen(h.getLevel(), machine.getBlockPos()), "any connected/blocked intake disables ambient air");
                    h.getLevel().setBlock(outside, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
                machine.invertRedstone();
                h.assertTrue(IAMultiblocks.disassemble(h.getLevel(), machine.getBlockPos()), "empty stopped structure disassembles");
                originals.forEach((pos, state) -> h.assertTrue(h.getLevel().getBlockState(pos).equals(state), "exact rotated block state restored at " + pos));
                h.assertTrue(!IAMultiblocks.disassemble(h.getLevel(), machine.getBlockPos()), "a second dismantle cannot replay restoration");
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void workshopSharedPorts(GameTestHelper h) {
        var level = h.getLevel();
        for (var t : IAMultiblocks.WORKSHOP_TEMPLATES) {
            build(h,t,Mirror.NONE,Rotation.NONE);
            h.assertTrue(form(h,t,Mirror.NONE,Rotation.NONE),"form "+t.modelId());
            var machine = master(h,t,Mirror.NONE,Rotation.NONE);
            var socket = t.ports().entrySet().stream().filter(e -> e.getValue().type()==IndustrialPort.Type.ENERGY)
                    .findFirst().orElseThrow();
            var power = level.getCapability(Capabilities.EnergyStorage.BLOCK,origin(h).offset(socket.getKey()),socket.getValue().face());
            h.assertTrue(power!=null && power.canReceive() && !power.canExtract(),"consumer power panel "+t.modelId());
            var control = (FormedPartBlockEntity)level.getBlockEntity(origin(h).offset(t.getTriggerOffset()));
            h.assertTrue(control.port().type()==IndustrialPort.Type.REDSTONE && control.port().face()==t.ports().get(t.getTriggerOffset()).face(),
                    "control panel "+t.modelId());
            if (t.kind()==MachineKind.HEAT_EXCHANGER)
                h.assertTrue(t.getTriggerOffset().equals(new BlockPos(5,0,2)) && control.port().face()==Direction.SOUTH,
                        "control on the pump-side front foot");
            if (t.kind()==MachineKind.SPINNER)
                h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK,origin(h).offset(0,0,0),Direction.WEST)!=null
                                && level.getCapability(Capabilities.FluidHandler.BLOCK,origin(h).offset(0,1,0),Direction.WEST)==null,
                        "pump receives melt at the lowered back-left port");
            var west = origin(h).offset(0,1,1);
            if (t.kind()==MachineKind.REACTOR) {
                h.assertTrue(t.ports().values().stream().filter(p -> p.type()==IndustrialPort.Type.FLUID).count()==2,
                        "one inlet and one outlet");
                var fluids = level.getCapability(Capabilities.FluidHandler.BLOCK,origin(h).offset(0,2,2),Direction.WEST);
                h.assertTrue(fluids!=null && level.getCapability(Capabilities.FluidHandler.BLOCK,west,Direction.WEST)==null,
                        "reactor intake at the raised shoulder only");
                var ammonia = new FluidStack(IAFluids.get("ammonia"),500);
                h.assertTrue(fluids.fill(ammonia,net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE)==500
                        && machine.inputTank(0).isEmpty(),"simulation does not reserve a lane");
                for (String id : new String[]{"ammonia","argon","ammonia","nitrogen"}) {
                    h.assertTrue(fluids.fill(new FluidStack(IAFluids.get(id),500),EXECUTE)==500,"shared inlet "+id);
                }
                h.assertTrue(machine.inputTank(0).getFluidAmount()==1000 && machine.inputTank(1).getFluid().getFluid()==IAFluids.get("argon")
                        && machine.inputTank(2).getFluid().getFluid()==IAFluids.get("nitrogen")
                        && fluids.fill(new FluidStack(IAFluids.get("air"),500),EXECUTE)==0,"three separated fluids and backpressure");
                var belt = level.getCapability(Capabilities.ItemHandler.BLOCK,west.north(),Direction.WEST);
                var inlet = (FormedPartBlockEntity)level.getBlockEntity(west.north());
                h.assertTrue(belt.insertItem(0,new ItemStack(IAContent.IRON_CATALYST.get()),true).isEmpty()
                        && inlet.transitItem().isEmpty(),"simulation must not draw an incoming item");
                h.assertTrue(!belt.insertItem(3,new ItemStack(Items.DIRT),false).isEmpty()
                        && inlet.transitItem().isEmpty(),"rejected items must not animate");
                h.assertTrue(belt.insertItem(0,new ItemStack(IAContent.IRON_CATALYST.get()),false).isEmpty()
                        && machine.inventory().getStackInSlot(3).is(IAContent.IRON_CATALYST.get()),"catalyst lane");
                h.assertTrue(inlet.transitItem().is(IAContent.IRON_CATALYST.get())
                        && inlet.getUpdateTag(level.registryAccess()).contains("TransitItem")
                        && !inlet.saveWithoutMetadata(level.registryAccess()).contains("TransitItem"),
                        "only send the transfer image to the client");
                var outlet = (FormedPartBlockEntity)level.getBlockEntity(west.north().east(3));
                var output = outlet.items(Direction.EAST);
                machine.inventory().setStackInSlot(4,new ItemStack(Items.IRON_INGOT,3));
                h.assertTrue(output.extractItem(0,2,true).getCount()==2 && outlet.transitItem().isEmpty(),
                        "simulated extraction must not animate");
                h.assertTrue(output.extractItem(0,2,false).getCount()==2 && outlet.transitItem().is(Items.IRON_INGOT)
                        && machine.inventory().getStackInSlot(4).getCount()==1,"real extraction shows one sample");
            } else if (t.kind()==MachineKind.LOOM) {
                var belt = level.getCapability(Capabilities.ItemHandler.BLOCK,west,Direction.WEST);
                for (var item : java.util.List.of(IAContent.WIRE_AEROSPACE_ALLOY,IAContent.GLASS_FIBER,IAContent.POLYETHYLENE_YARN))
                    h.assertTrue(net.neoforged.neoforge.items.ItemHandlerHelper.insertItem(belt,new ItemStack(item.get(),8),false)
                            .isEmpty(),"three textiles via one belt");
                for (int i=0; i<3; i++) h.assertTrue(machine.inventory().getStackInSlot(i).getCount()==8,"separate textile lane");
            } else if (t.kind()==MachineKind.COMPRESSOR) {
                var port = (FormedPartBlockEntity)level.getBlockEntity(west.east().north());
                var service = port.manualFluid(Direction.NORTH);
                h.assertTrue(service.fill(new FluidStack(IAFluids.get("ammonia"),1000),EXECUTE)==1000
                        && service.drain(1000,EXECUTE).isEmpty(),"no maintenance drain while running");
                machine.invertRedstone();
                h.assertTrue(port.fluid(Direction.NORTH).drain(1000,EXECUTE).isEmpty()
                        && service.drain(1000,EXECUTE).getAmount()==1000,"manual recovery at stopped fill port only");
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void hammerSkipsUnmatchedTemplatesSilently(GameTestHelper h) {
        var level = h.getLevel();
        var messages = new java.util.ArrayList<String>();
        var player = new net.neoforged.neoforge.common.util.FakePlayer(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "builder")) {
            @Override public void displayClientMessage(net.minecraft.network.chat.Component text, boolean overlay) {
                messages.add((overlay ? "overlay " : "chat ") + text.getString());
            }
        };
        var hammer = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:hammer")));
        player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        var reactor = IAMultiblocks.REACTOR_PE;
        var trigger = origin(h).offset(reactor.getTriggerOffset());
        player.setPos(trigger.south(2).getCenter());
        var hit = new BlockHitResult(trigger.getCenter(), Direction.SOUTH, trigger, false);
        var use = new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, hit);
        // A lone engineering block may belong to another mod's build. Exercise IE's actual template loop.
        for (var template : java.util.List.of(IAMultiblocks.COMPRESSOR, IAMultiblocks.BOOSTER)) {
            var state = template.getStructure(level).stream().filter(i -> i.pos().equals(template.getTriggerOffset()))
                    .findFirst().orElseThrow().state();
            level.setBlockAndUpdate(trigger, state);
            h.assertTrue(template.isBlockTrigger(state, Direction.SOUTH, level), "valid hammer trigger");
            hammer.getItem().onItemUseFirst(hammer, use);
            h.assertTrue(level.getBlockState(trigger).is(state.getBlock()), "unmatched trigger remains intact");
        }
        build(h, reactor, Mirror.NONE, Rotation.NONE);
        var lining = origin(h).offset(1, 1, 0);
        var original = level.getBlockState(lining);
        level.setBlockAndUpdate(lining, Blocks.AIR.defaultBlockState());
        hammer.getItem().onItemUseFirst(hammer, use);
        h.assertTrue(reactor.isBlockTrigger(level.getBlockState(trigger), Direction.SOUTH, level), "missing lining prevents formation");
        h.assertTrue(messages.isEmpty(), "no unsolicited chat or overlay on template misses: " + messages);

        level.setBlockAndUpdate(lining, original);
        hammer.getItem().onItemUseFirst(hammer, use);
        h.assertTrue(IAMultiblocks.formedTemplate(master(h, reactor, Mirror.NONE, Rotation.NONE)) == reactor,
                "same hammer forms the repaired reactor after earlier templates miss");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void missingMixedLiningAndReversedBeltsAreRejected(GameTestHelper h) {
        var template = IAMultiblocks.REACTOR_PE;
        build(h, template, Mirror.NONE, Rotation.NONE);
        BlockPos lining = origin(h).offset(1, 1, 0);
        h.getLevel().setBlock(lining, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(!form(h, template, Mirror.NONE, Rotation.NONE), "missing lining rejects formation");
        h.getLevel().setBlock(lining, IAContent.PTFE.get().defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(!form(h, template, Mirror.NONE, Rotation.NONE), "PE recipe rejects mixed lining");
        h.assertTrue(!form(h, IAMultiblocks.REACTOR_PTFE, Mirror.NONE, Rotation.NONE), "PTFE recipe rejects mixed lining");
        h.getLevel().setBlock(lining, IAContent.ENGINEERING_PLASTIC.get().defaultBlockState(), Block.UPDATE_ALL);
        BlockPos belt = origin(h).offset(0, 1, 0);
        BlockState correct = h.getLevel().getBlockState(belt);
        h.getLevel().setBlock(belt, correct.setValue(IEProperties.FACING_HORIZONTAL, Direction.WEST), Block.UPDATE_ALL);
        h.assertTrue(!form(h, template, Mirror.NONE, Rotation.NONE), "one reversed conveyor rejects both mirror candidates");
        h.getLevel().setBlock(belt, correct, Block.UPDATE_ALL);
        var conveyor = (ConveyorHandler.IConveyorBlockEntity<?>) h.getLevel().getBlockEntity(belt);
        conveyor.getConveyorInstance().setConveyorDirection(ConveyorHandler.ConveyorDirection.UP);
        h.assertTrue(!form(h, template, Mirror.NONE, Rotation.NONE), "sloping conveyor cannot replace a horizontal belt");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void industrialMachineCanDisassembleWithContents(GameTestHelper h) {
        var template = IAMultiblocks.COMPRESSOR;
        build(h, template, Mirror.NONE, Rotation.NONE);
        h.assertTrue(form(h, template, Mirror.NONE, Rotation.NONE), "compressor forms");
        MachineBlockEntity machine = master(h, template, Mirror.NONE, Rotation.NONE);
        h.assertTrue(IAMultiblocks.disassemble(h.getLevel(), machine.getBlockPos()), "running machine can disassemble");
        h.assertTrue(h.getLevel().getBlockState(machine.getBlockPos()).getBlock() == template.getStructure(h.getLevel()).stream()
                .filter(info -> info.pos().equals(template.getMasterFromOriginOffset())).findFirst().orElseThrow().state().getBlock(),
                "master block is restored immediately");
        build(h, template, Mirror.NONE, Rotation.NONE);
        h.assertTrue(form(h, template, Mirror.NONE, Rotation.NONE), "compressor reforms");
        machine = master(h, template, Mirror.NONE, Rotation.NONE);
        machine.inputTank(0).fill(new FluidStack(IAFluids.get("air"), 100), EXECUTE);
        h.assertTrue(IAMultiblocks.disassemble(h.getLevel(), machine.getBlockPos()), "stored fluid does not prevent dismantling");
        build(h, template, Mirror.NONE, Rotation.NONE);
        h.assertTrue(form(h, template, Mirror.NONE, Rotation.NONE), "compressor reforms for item check");
        machine = master(h, template, Mirror.NONE, Rotation.NONE);
        machine.inventory().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        h.assertTrue(IAMultiblocks.disassemble(h.getLevel(), machine.getBlockPos()), "stored item does not prevent dismantling");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void formationAndOriginalConveyorsSurviveReload(GameTestHelper h) {
        var template = IAMultiblocks.REACTOR_PTFE;
        Mirror mirror = Mirror.FRONT_BACK;
        Rotation rotation = Rotation.CLOCKWISE_90;
        build(h, template, mirror, rotation);
        BlockPos belt = at(origin(h), new BlockPos(0, 1, 0), mirror, rotation);
        var original = (ConveyorHandler.IConveyorBlockEntity<?>) h.getLevel().getBlockEntity(belt);
        original.getConveyorInstance().setCover(Blocks.IRON_BLOCK);
        h.assertTrue(form(h, template, mirror, rotation), "covered belts remain valid building materials");
        MachineBlockEntity machine = master(h, template, mirror, rotation);
        machine.invertRedstone();
        for (var info : template.getStructure(h.getLevel())) {
            BlockPos pos = at(origin(h), info.pos(), mirror, rotation);
            BlockState state = h.getLevel().getBlockState(pos);
            CompoundTag saved = h.getLevel().getBlockEntity(pos).saveWithFullMetadata(h.getLevel().registryAccess());
            h.getLevel().removeBlockEntity(pos);
            BlockEntity loaded = BlockEntity.loadStatic(pos, state, saved, h.getLevel().registryAccess());
            h.assertTrue(loaded != null, "registered master/proxy BE reloads");
            h.getLevel().setBlockEntity(loaded);
            h.getLevel().invalidateCapabilities(pos);
        }
        machine = master(h, template, mirror, rotation);
        h.assertTrue(IAMultiblocks.isFormedMaster(h.getLevel(), machine.getBlockPos()), "master formation persistent data survives reload");
        assertPorts(h, template, machine);
        h.assertTrue(IAMultiblocks.disassemble(h.getLevel(), belt), "reload retains all proxy ownership and restore records");
        var restored = (ConveyorHandler.IConveyorBlockEntity<?>) h.getLevel().getBlockEntity(belt);
        h.assertTrue(restored.getConveyorInstance().getCover() == Blocks.IRON_BLOCK, "original conveyor block entity data is restored exactly");
        h.assertTrue(restored.getConveyorInstance().getFacing() == rotation.rotate(mirror.mirror(Direction.EAST)), "original belt direction survives round trip");
        h.succeed();
    }

    private static MachineBlockEntity buffer(GameTestHelper h, BlockPos pos) {
        h.getLevel().setBlock(pos, IAContent.machineBlock(MachineKind.TANK).defaultBlockState(), Block.UPDATE_ALL);
        return (MachineBlockEntity) h.getLevel().getBlockEntity(pos);
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void fluidPushSkipsBlockedTankAndConservesReturn(GameTestHelper h) {
        var template = IAMultiblocks.HEAT_EXCHANGER;
        build(h, template, Mirror.NONE, Rotation.NONE);
        h.assertTrue(form(h, template, Mirror.NONE, Rotation.NONE), "exchanger forms");
        MachineBlockEntity machine = master(h, template, Mirror.NONE, Rotation.NONE);
        machine.invertRedstone();
        machine.outputTank(0).fill(new FluidStack(Fluids.WATER, 2000), EXECUTE);
        machine.outputTank(1).fill(new FluidStack(Fluids.LAVA, 2000), EXECUTE);
        machine.returnTank().fill(new FluidStack(Fluids.WATER, 2500), EXECUTE);
        MachineBlockEntity output = buffer(h, origin(h).offset(7, 1, 1));
        output.inputTank(0).fill(new FluidStack(Fluids.LAVA, 1), EXECUTE);
        MachineBlockEntity returned = buffer(h, origin(h).offset(4, 1, -1));
        h.runAfterDelay(5, () -> {
            int transferred = output.inputTank(0).getFluidAmount() - 1;
            h.assertTrue(transferred == 1000, "one five-tick interval pushes at most and exactly 1000 mB when space exists");
            h.assertTrue(machine.outputTank(0).getFluidAmount() == 2000, "blocked first fluid does not starve accepted second fluid");
            h.assertTrue(machine.outputTank(1).getFluidAmount() + transferred == 2000, "process fluid transfer is conserved");
            h.assertTrue(returned.inputTank(0).getFluidAmount() == 1000, "return port actively pushes independently");
            h.assertTrue(machine.returnTank().getFluidAmount() + returned.inputTank(0).getFluidAmount() == 2500, "coolant return quantity is conserved");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void exchangerSeparatesColdSupplyAndWarmReturn(GameTestHelper h) {
        var level=h.getLevel();
        var template=IAMultiblocks.HEAT_EXCHANGER;
        build(h,template,Mirror.NONE,Rotation.NONE);
        h.assertTrue(form(h,template,Mirror.NONE,Rotation.NONE),"form horizontal exchanger");
        var m=master(h,template,Mirror.NONE,Rotation.NONE);
        m.invertRedstone();
        var supply=origin(h).offset(2,1,-1);
        var back=origin(h).offset(4,1,-1);
        var receiver=buffer(h,back.north());
        var pipe=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:fluid_pipe"));
        for (var pos : java.util.List.of(supply,back)) {
            level.setBlockAndUpdate(pos,pipe.defaultBlockState());
            level.updateNeighborsAt(pos,pipe);
            level.invalidateCapabilities(pos);
        }
        var ammonia=IAFluids.get("ammonia");
        m.returnTank().fill(TemperatureTier.apply(new FluidStack(ammonia,500),TemperatureTier.AMBIENT),EXECUTE);
        h.runAfterDelay(20,()->{
            var feed=level.getCapability(Capabilities.FluidHandler.BLOCK,supply,Direction.NORTH);
            var cold=TemperatureTier.apply(new FluidStack(ammonia,500),TemperatureTier.CRYOGENIC);
            int sent=feed==null ? 0 : feed.fill(cold,EXECUTE);
            var returned=receiver.inputTank(0).getFluid();
            h.assertTrue(sent>0 && m.coolantTank().getFluidAmount()==sent
                    && TemperatureTier.of(m.coolantTank().getFluid())==TemperatureTier.CRYOGENIC,"cold feed reaches only the coolant tank");
            h.assertTrue(returned.getFluid()==ammonia && returned.getAmount()>0
                    && returned.getAmount()+m.returnTank().getFluidAmount()==500
                    && TemperatureTier.of(returned)==TemperatureTier.AMBIENT,"warm return on separate IE pipe");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void realIEPipeTransfersIntoInsulatedTankWithoutWarming(GameTestHelper h) {
        var template = IAMultiblocks.COMPRESSOR;
        build(h, template, Mirror.NONE, Rotation.NONE);
        h.assertTrue(form(h, template, Mirror.NONE, Rotation.NONE), "compressor forms for a real pipe connection");
        MachineBlockEntity machine = master(h, template, Mirror.NONE, Rotation.NONE);
        machine.invertRedstone();
        machine.outputTank(0).fill(com.immersiveaeronautics.fluid.TemperatureTier.apply(
                new FluidStack(IAFluids.get("air"), 2500), com.immersiveaeronautics.fluid.TemperatureTier.CRYOGENIC), EXECUTE);
        BlockPos pipePos = origin(h).offset(5, 1, 1);
        Block pipe = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:fluid_pipe"));
        h.getLevel().setBlock(pipePos, pipe.defaultBlockState(), Block.UPDATE_ALL);
        MachineBlockEntity tank = buffer(h, origin(h).offset(6, 1, 1));
        h.getLevel().updateNeighborsAt(pipePos, pipe);
        h.getLevel().invalidateCapabilities(pipePos);
        h.assertTrue(h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pipePos, Direction.WEST) != null,
                "actual IE pipe exposes its side capability");
        h.runAfterDelay(20, () -> {
            int received = tank.inputTank(0).getFluidAmount();
            int remaining = machine.outputTank(0).getFluidAmount();
            h.assertTrue(received > 0, "real IE pipe actively routes fluid: received=" + received + " remaining=" + remaining);
            h.assertTrue(received + remaining == 2500, "IE pipe conserves exactly 2500 mB: received=" + received + " remaining=" + remaining);
            h.assertTrue(com.immersiveaeronautics.fluid.TemperatureTier.of(tank.inputTank(0).getFluid())
                    == com.immersiveaeronautics.fluid.TemperatureTier.CRYOGENIC, "IE pipe and insulated storage preserve the temperature data component");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void reactorBeltPortsAcceptAndEmitItems(GameTestHelper h) {
        var template = IAMultiblocks.REACTOR_PE;
        build(h, template, Mirror.NONE, Rotation.NONE);
        h.assertTrue(form(h, template, Mirror.NONE, Rotation.NONE), "reactor forms");
        MachineBlockEntity machine = master(h, template, Mirror.NONE, Rotation.NONE);
        machine.invertRedstone();
        machine.inventory().setStackInSlot(4, new ItemStack(Items.DIAMOND, 10));
        BlockPos outside = origin(h).offset(4, 1, 0);
        Block belt = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:conveyor_basic"));
        h.getLevel().setBlock(outside, belt.defaultBlockState().setValue(IEProperties.FACING_HORIZONTAL, Direction.EAST), Block.UPDATE_ALL);
        BlockPos input = origin(h).offset(0, 1, 0);
        h.getLevel().addFreshEntity(new ItemEntity(h.getLevel(), input.getX() + .5, input.getY() + .25,
                input.getZ() + .5, new ItemStack(Items.COBBLESTONE, 7)));
        h.runAfterDelay(10, () -> {
            int inputCount = 0;
            for (int i = 0; i < 3; i++) if (machine.inventory().getStackInSlot(i).is(Items.COBBLESTONE))
                inputCount += machine.inventory().getStackInSlot(i).getCount();
            h.assertTrue(inputCount == 7, "belt-level noncatalyst input inserts its exact stack once: got=" + inputCount);
            int emitted = 0;
            for (ItemEntity entity : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(origin(h)).inflate(6)))
                if (entity.getItem().is(Items.DIAMOND)) emitted += entity.getItem().getCount();
            int remaining = machine.inventory().getStackInSlot(4).getCount();
            h.assertTrue(remaining == 0 && emitted == 10, "output emits all ten items onto an adjacent IE belt without duplication");
            h.succeed();
        });
    }
    @GameTest(template = "empty")
    public static void controlSupportsLeverAndNormalMining(GameTestHelper h) {
        var level=h.getLevel();
        var t=IAMultiblocks.HEAT_EXCHANGER;
        build(h,t,Mirror.NONE,Rotation.NONE);
        h.assertTrue(form(h,t,Mirror.NONE,Rotation.NONE),"exchanger forms");
        var m=master(h,t,Mirror.NONE,Rotation.NONE);
        var control=BlockPos.of(m.getPersistentData().getCompound("IAFormation").getLong("RedstonePos"));
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        for (var pos : new BlockPos[]{control,m.getBlockPos()}) {
            var state=level.getBlockState(pos);
            for (var tool : new ItemStack[]{ItemStack.EMPTY,new ItemStack(Items.NETHERITE_PICKAXE)}) {
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,tool);
                h.assertTrue(state.getDestroyProgress(player,level,pos)>0,"both tools can break master and casing");
                h.assertTrue(state.canHarvestBlock(level,pos,player)==!tool.isEmpty(),"only the pick harvests this block");
                var attempt=new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(level,pos,state,player);
                h.assertTrue(!net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(attempt).isCanceled(),"break allowed");
            }
        }
        var mount=control.south();
        var lever=Blocks.LEVER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeverBlock.FACING,Direction.SOUTH)
                .setValue(net.minecraft.world.level.block.LeverBlock.FACE,net.minecraft.world.level.block.state.properties.AttachFace.WALL)
                .setValue(net.minecraft.world.level.block.LeverBlock.POWERED,true);
        h.assertTrue(lever.canSurvive(level,mount),"lever mounts on redstone port");
        level.setBlock(mount,lever,Block.UPDATE_ALL);
        h.assertTrue(m.powered() && !m.isRunning(),"side lever stops machine");
        h.assertTrue(miner(h).gameMode.destroyBlock(control) && level.isEmptyBlock(mount),"no floating lever");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void sneakMiningRestoresMirroredReactor(GameTestHelper h) {
        var level = h.getLevel();
        var t = IAMultiblocks.REACTOR_PE;
        var mirror = Mirror.FRONT_BACK;
        var rotation = Rotation.CLOCKWISE_90;
        build(h,t,mirror,rotation);
        var original = new LinkedHashMap<BlockPos,BlockState>();
        for (var info : t.getStructure(level)) {
            var pos = at(origin(h),info.pos(),mirror,rotation);
            original.put(pos,level.getBlockState(pos));
        }
        h.assertTrue(form(h,t,mirror,rotation),"form mirrored reactor");
        var clicked = at(origin(h),t.getTriggerOffset(),mirror,rotation);
        var player = miner(h);
        player.setShiftKeyDown(true);
        h.assertTrue(player.gameMode.destroyBlock(clicked),"sneak mining removes one part");
        var missing = original.remove(clicked);
        h.assertTrue(level.isEmptyBlock(clicked),"leave a hole only at the mined position");
        original.forEach((pos,state)->h.assertTrue(level.getBlockState(pos).equals(state),"restore "+state+" at "+pos));
        var items = level.getEntitiesOfClass(ItemEntity.class,new AABB(clicked).inflate(1));
        h.assertTrue(items.size()==1 && items.getFirst().getItem().is(missing.getBlock().asItem())
                && items.getFirst().getItem().getCount()==1,"drop exactly the mined block");
        level.setBlockAndUpdate(clicked,missing);
        h.assertTrue(form(h,t,mirror,rotation),"restored parts can form again");
        h.runAfterDelay(8,()->{
            h.assertTrue(master(h,t,mirror,rotation).isFormed(),"no old queue touches rebuilt reactor");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "template_blocks")
    public static void convergenceTemplateModeRestoresWithoutSneaking(GameTestHelper h) {
        var level = h.getLevel();
        var t = IAMultiblocks.REACTOR_PTFE;
        build(h,t,Mirror.NONE,Rotation.NONE);
        var belt = origin(h).offset(0,1,0);
        var original = (ConveyorHandler.IConveyorBlockEntity<?>) level.getBlockEntity(belt);
        original.getConveyorInstance().setCover(Blocks.IRON_BLOCK);
        h.assertTrue(form(h,t,Mirror.NONE,Rotation.NONE),"form reactor with covered belt");
        var core = master(h,t,Mirror.NONE,Rotation.NONE);
        var clicked = core.getBlockPos();
        var player = miner(h);
        var saved = ICCommonConfig.disassemblyMode;
        try {
            ICCommonConfig.disassemblyMode = DisassemblyMode.TEMPLATE_BLOCKS;
            h.assertTrue(!player.isShiftKeyDown() && player.gameMode.destroyBlock(clicked),"mine master normally");
        } finally {
            ICCommonConfig.disassemblyMode = saved;
        }
        h.assertTrue(level.isEmptyBlock(clicked),"leave mined master empty");
        var restored = (ConveyorHandler.IConveyorBlockEntity<?>) level.getBlockEntity(belt);
        h.assertTrue(restored != null && restored.getConveyorInstance().getCover() == Blocks.IRON_BLOCK,
                "restore covered conveyor from the original block entity");
        for (var info : t.getStructure(level)) {
            var pos = origin(h).offset(info.pos());
            if (!pos.equals(clicked)) h.assertTrue(level.getBlockState(pos).is(info.state().getBlock()),
                    "configuration restores the whole template except the master");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void controlAndDismantling(GameTestHelper h) {
        var level = h.getLevel();
        var t = IAMultiblocks.COMPRESSOR;
        var rotation = Rotation.CLOCKWISE_90;
        build(h, t, Mirror.NONE, rotation);
        Map<net.minecraft.world.item.Item,Integer> built = new LinkedHashMap<>();
        for (var info : t.getStructure(level))
            built.merge(level.getBlockState(at(origin(h),info.pos(),Mirror.NONE,rotation)).getBlock().asItem(),1,Integer::sum);
        h.assertTrue(form(h, t, Mirror.NONE, rotation),"forms");
        var m = master(h,t,Mirror.NONE,rotation);
        var control = BlockPos.of(m.getPersistentData().getCompound("IAFormation").getLong("RedstonePos"));
        var face = rotation.rotate(t.ports().get(t.getTriggerOffset()).face());
        var outside = control.relative(face);
        var part = (FormedPartBlockEntity)level.getBlockEntity(control);
        h.assertTrue(part.port().face()==face && part.port().type()==IndustrialPort.Type.REDSTONE,"rotated control");
        h.assertTrue(level.getCapability(Capabilities.EnergyStorage.BLOCK,m.getBlockPos(),null)==null,"no hidden energy input");
        h.assertTrue(m.isRunning() && !m.energyPort().canExtract() && m.energyPort().canReceive(),"no signal enables consumer");
        level.setBlock(outside,Blocks.REDSTONE_BLOCK.defaultBlockState(),Block.UPDATE_ALL);
        m.tickServer();
        h.assertTrue(!m.isRunning() && m.getUpdateTag(level.registryAccess()).getBoolean("powered"),"signal stops and syncs");
        m.inputTank(0).fill(new FluidStack(IAFluids.get("air"),500),EXECUTE);
        h.assertTrue(m.fluidPort("input").drain(500,EXECUTE).isEmpty(),"redstone pulses cannot siphon input");
        h.assertTrue(m.manualPort("input").drain(500,EXECUTE).getAmount()==500,"manual maintenance");
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(outside.getCenter());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:hammer"))));
        var hit = new net.minecraft.world.phys.BlockHitResult(control.getCenter(),face,control,false);
        java.util.function.Supplier<Boolean> hammer = () -> net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                        player,net.minecraft.world.InteractionHand.MAIN_HAND,control,hit)).isCanceled();
        hammer.get();
        h.assertTrue(!m.inverted() && !m.isRunning(), "formation hammer does not invert redstone");
        var screwdriver = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:screwdriver")));
        player.setItemInHand(InteractionHand.MAIN_HAND,screwdriver);
        level.getBlockState(control).useItemOn(screwdriver,level,player,InteractionHand.MAIN_HAND,hit);
        h.assertTrue(m.inverted() && m.isRunning(),"IE screwdriver inverts input");
        player.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:hammer"))));
        m.loadWithComponents(m.saveWithFullMetadata(level.registryAccess()),level.registryAccess());
        level.removeBlock(outside,false);
        h.assertTrue(m.inverted() && !m.isRunning(),"polarity survives reload");
        player.setShiftKeyDown(true);
        hammer.get();
        h.assertTrue(IAMultiblocks.isFormedMaster(level,m.getBlockPos()) && m.inverted(),
                "sneak hammer neither dismantles nor changes the redstone mode");
        h.assertTrue(miner(h).gameMode.destroyBlock(control),"pickaxe breaks rotated casing");
        h.assertTrue(level.isEmptyBlock(control) && !level.isEmptyBlock(m.getBlockPos()),"break one part immediately");
        h.assertTrue(!miner(h).gameMode.destroyBlock(m.getBlockPos()),"no second break during removal");
        h.runAfterDelay(2,()->{
            long remaining=t.getStructure(level).stream().filter(info->
                    !level.isEmptyBlock(at(origin(h),info.pos(),Mirror.NONE,rotation))).count();
            h.assertTrue(remaining>0 && remaining<t.getStructure(level).size()-1,"only part of the structure removed after two ticks: "+remaining);
        });
        h.runAfterDelay(8,()->{
            for (var info : t.getStructure(level))
                h.assertTrue(level.isEmptyBlock(at(origin(h),info.pos(),Mirror.NONE,rotation)),"no ghost part");
            Map<net.minecraft.world.item.Item,Integer> dropped = new LinkedHashMap<>();
            for (var e : level.getEntitiesOfClass(ItemEntity.class,new AABB(control).inflate(6)))
                dropped.merge(e.getItem().getItem(),e.getItem().getCount(),Integer::sum);
            h.assertTrue(built.equals(dropped),"exact material return "+dropped);
            h.succeed();
        });
    }
    @GameTest(template = "empty")
    public static void pickaxeReleasesRunningReactorInventoryOnce(GameTestHelper h) {
        var level = h.getLevel();
        var t = IAMultiblocks.REACTOR_PE;
        build(h,t,Mirror.NONE,Rotation.NONE);
        h.assertTrue(form(h,t,Mirror.NONE,Rotation.NONE),"PE reactor forms");
        var machine = master(h,t,Mirror.NONE,Rotation.NONE);
        var acid = BuiltInRegistries.FLUID.get(ResourceLocation.parse("immersivetechnology:sulfuric_acid"));
        machine.inputTank(0).fill(new FluidStack(acid,200),EXECUTE);
        machine.inventory().setStackInSlot(0,new ItemStack(Items.GLOWSTONE_DUST,3));
        machine.inventory().setStackInSlot(3,new ItemStack(IAContent.IRON_CATALYST.get()));
        machine.inventory().setStackInSlot(4,new ItemStack(Items.DIAMOND,2));
        machine.energyPort().receiveEnergy(20000,false);
        machine.tickServer();
        h.assertTrue(machine.activeRecipe()!=null && machine.inventory().getStackInSlot(0).getCount()==3,
                "all glowstone in inventory until completion");
        var pos = at(origin(h), t.getTriggerOffset(), Mirror.NONE, Rotation.NONE);
        var player = miner(h);
        var tool = player.getMainHandItem();
        tool.setDamageValue(tool.getMaxDamage()-1);
        h.assertTrue(player.gameMode.destroyBlock(pos) && level.isEmptyBlock(pos) && player.getMainHandItem().isEmpty(),
                "a pickaxe on its final use still drops everything");
        var items = new LinkedHashMap<net.minecraft.world.item.Item,Integer>();
        for (var e : level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(1)))
            items.merge(e.getItem().getItem(), e.getItem().getCount(), Integer::sum);
        h.assertTrue(items.getOrDefault(Items.GLOWSTONE_DUST,0)==3 && items.getOrDefault(IAContent.IRON_CATALYST.get(),0)==1
                && items.getOrDefault(Items.DIAMOND,0)==2 && machine.takeItemsForRemoval().isEmpty(),
                "feed, catalyst and outputs returned exactly once");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void handMiningReturnsOnlyOtherParts(GameTestHelper h) {
        checkUnharvestableBreak(h, ItemStack.EMPTY, false, false);
    }

    @GameTest(template = "empty")
    public static void wrongToolOnMasterOmitsOnlyThatBlock(GameTestHelper h) {
        checkUnharvestableBreak(h, new ItemStack(Items.IRON_AXE), true, false);
    }

    @GameTest(template = "empty")
    public static void sneakHandMiningRestoresAllButClicked(GameTestHelper h) {
        checkUnharvestableBreak(h, ItemStack.EMPTY, false, true);
    }

    private static void checkUnharvestableBreak(GameTestHelper h, ItemStack tool, boolean hitMaster, boolean sneak) {
        var level=h.getLevel();
        var t=IAMultiblocks.REACTOR_PE;
        build(h,t,Mirror.NONE,Rotation.NONE);
        var target=hitMaster ? t.getMasterFromOriginOffset() : t.getTriggerOffset();
        var clicked=origin(h).offset(target);
        var expected=new LinkedHashMap<net.minecraft.world.item.Item,Integer>();
        var original=new LinkedHashMap<BlockPos,BlockState>();
        for (var block : t.getStructure(level)) {
            var pos=origin(h).offset(block.pos());
            if (pos.equals(clicked)) continue;
            var state=level.getBlockState(pos);
            original.put(pos,state);
            if (!sneak) expected.merge(state.getBlock().asItem(),1,Integer::sum);
        }
        h.assertTrue(form(h,t,Mirror.NONE,Rotation.NONE),"form reactor");
        var m=master(h,t,Mirror.NONE,Rotation.NONE);
        m.inventory().setStackInSlot(4,new ItemStack(Items.DIAMOND,2));
        expected.put(Items.DIAMOND,2);
        var player=miner(h);
        player.setItemInHand(InteractionHand.MAIN_HAND,tool);
        player.setShiftKeyDown(sneak);
        h.assertTrue(!level.getBlockState(clicked).canHarvestBlock(level,clicked,player),"incorrect harvest tool");
        h.assertTrue(player.gameMode.destroyBlock(clicked) && level.isEmptyBlock(clicked),"break even without harvest");
        h.runAfterDelay(10,()->{
            original.forEach((pos,state)->h.assertTrue(sneak ? level.getBlockState(pos).equals(state) : level.isEmptyBlock(pos),
                    "remaining structure at "+pos));
            var actual=new LinkedHashMap<net.minecraft.world.item.Item,Integer>();
            for (var e : level.getEntitiesOfClass(ItemEntity.class,new AABB(clicked).inflate(5)))
                actual.merge(e.getItem().getItem(),e.getItem().getCount(),Integer::sum);
            h.assertTrue(actual.equals(expected),"correct component and inventory drops "+actual);
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void creativeHandRemovalWithoutDrops(GameTestHelper h) {
        checkCreativeMining(h,ItemStack.EMPTY);
    }

    @GameTest(template = "empty")
    public static void creativeMiningRemovesCasingWithoutBuildingDrops(GameTestHelper h) {
        checkCreativeMining(h,new ItemStack(Items.IRON_PICKAXE));
    }

    private static void checkCreativeMining(GameTestHelper h,ItemStack tool) {
        var level = h.getLevel();
        var t = IAMultiblocks.COMPRESSOR;
        build(h,t,Mirror.NONE,Rotation.NONE);
        h.assertTrue(form(h,t,Mirror.NONE,Rotation.NONE),"compressor forms");
        var pos = at(origin(h), t.getTriggerOffset(), Mirror.NONE, Rotation.NONE);
        var player = miner(h);
        player.setGameMode(GameType.CREATIVE);
        player.setItemInHand(InteractionHand.MAIN_HAND,tool);
        h.assertTrue(player.gameMode.destroyBlock(pos),"creative removal");
        h.runAfterDelay(8,()->{
            for (var block : t.getStructure(level))
                h.assertTrue(level.isEmptyBlock(origin(h).offset(block.pos())),"no creative ghost blocks");
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(3)).isEmpty(),
                    "creative does not spawn building materials");
            h.succeed();
        });
    }

    @GameTest(template="empty",batch="reactor_outlet")
    public static void reactorOutletMovesWithHammer(GameTestHelper h) {
        var level=h.getLevel();
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:hammer"))));
        var sample=new FluidStack(IAFluids.get("ammonia"),100);
        for(var t:IAMultiblocks.TEMPLATES.stream().filter(t -> t.kind()==MachineKind.REACTOR).toList())
        for(var mirror:java.util.List.of(Mirror.NONE,Mirror.FRONT_BACK))
        for(var rotation:Rotation.values()){
            build(h,t,mirror,rotation);
            h.assertTrue(form(h,t,mirror,rotation),"form reactor");
            var m=master(h,t,mirror,rotation);
            h.assertTrue(m.inputTank(0).getCapacity()==16000 && m.energyPort().getMaxEnergyStored()==512000,"reactor storage");
            for(var entry:t.ports().entrySet()){
                if(entry.getValue().type()!=IndustrialPort.Type.FLUID)continue;
                var pos=at(origin(h),entry.getKey(),mirror,rotation);
                var part=(FormedPartBlockEntity)level.getBlockEntity(pos);
                var face=rotation.rotate(mirror.mirror(entry.getValue().face()));
                player.setPos(pos.relative(face).getCenter());
                var hit=new net.minecraft.world.phys.BlockHitResult(pos.getCenter(),face,pos,false);
                Runnable click=()->net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                        new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                        player,net.minecraft.world.InteractionHand.MAIN_HAND,pos,hit));
                var previous=part.fluid(face);
                boolean wasInput=part.port().isFluidInput();
                var old=m.reactorOutlet();
                m.inputTank(0).fill(sample,EXECUTE);
                click.run();
                h.assertTrue(m.reactorOutlet()==old,"occupied reactor cannot reroute");
                m.inputTank(0).drain(100,EXECUTE);
                click.run();
                m.loadWithComponents(m.saveWithFullMetadata(level.registryAccess()),level.registryAccess());
                h.assertTrue(m.reactorOutlet()==entry.getValue().face() && part.port().role().equals("output"),"rotated outlet survives reload");
                if(wasInput)h.assertTrue(previous.fill(sample,EXECUTE)==0,"stale input cannot fill");
                m.outputTank(0).fill(sample,EXECUTE);
                h.assertTrue(part.fluid(face).drain(100,EXECUTE).getAmount()==100,"new outlet drains");
                assertPortsAfterChange(h,t,mirror,rotation,sample);
            }
            m.invertRedstone();
            h.assertTrue(IAMultiblocks.disassemble(level,m.getBlockPos()),"disassemble");
        }
        h.succeed();
    }
    private static void assertPortsAfterChange(GameTestHelper h, IndustrialMultiblock t, Mirror mirror,
                                               Rotation rotation, FluidStack sample){
        int inputs=0;
        for(var entry:t.ports().entrySet()){
            if(entry.getValue().type()!=IndustrialPort.Type.FLUID)continue;
            var pos=at(origin(h),entry.getKey(),mirror,rotation);
            var part=(FormedPartBlockEntity)h.getLevel().getBlockEntity(pos);
            if(part.fluid(part.port().face()).fill(sample,net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE)>0) inputs++;
        }
        h.assertTrue(inputs==(t instanceof WorkshopMultiblock ? 1 : 3),"one outlet and all remaining inlets");
    }
}
