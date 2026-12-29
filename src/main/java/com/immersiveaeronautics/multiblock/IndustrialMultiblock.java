package com.immersiveaeronautics.multiblock;

import blusunrize.immersiveengineering.api.IEProperties;
import blusunrize.immersiveengineering.api.multiblocks.BlockMatcher;
import blusunrize.immersiveengineering.api.multiblocks.ClientMultiblocks;
import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import blusunrize.immersiveengineering.api.tool.conveyor.ConveyorHandler;
import blusunrize.immersiveengineering.api.utils.DirectionUtils;
import com.immersiveaeronautics.machine.MachineBlock;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.registry.IAContent;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static com.immersiveaeronautics.multiblock.IndustrialPort.Type.*;

/** Original industrial layouts using IE's public template matching and synchronization API. */
public class IndustrialMultiblock extends TemplateMultiblock {
    private final MachineKind kind;
    private final boolean corrosionResistant;
    private final Map<BlockPos, IndustrialPort> ports;
    protected static final class InvalidAssembly extends IllegalStateException {
        private final Component reason;
        InvalidAssembly(String key,BlockPos pos) {
            reason=Component.translatable("message.immersive_aeronautics."+key,pos.toShortString());
        }
    }

    protected IndustrialMultiblock(String name, MachineKind kind, BlockPos masterFromOrigin, BlockPos triggerFromOrigin,
                                BlockPos size, boolean resistant, Map<BlockPos, IndustrialPort> ports) {
        super(ResourceLocation.fromNamespaceAndPath(IAMultiblocks.MOD_ID, "multiblocks/" + name),
                masterFromOrigin,
                triggerFromOrigin, size,
                List.of(IndustrialMultiblock::matchSpecialBlocks));
        this.kind = kind;
        this.corrosionResistant = resistant;
        Map<BlockPos, IndustrialPort> allPorts = new HashMap<>(ports);
        // Templates with explicit controls also define their own panel layout.
        if (!allPorts.containsKey(triggerFromOrigin)) {
            allPorts.put(triggerFromOrigin, new IndustrialPort(REDSTONE, "redstone", Direction.SOUTH));
            if (kind != MachineKind.SPACECRAFT)
                allPorts.put(triggerFromOrigin.above(), new IndustrialPort(PANEL, "panel", Direction.SOUTH));
        }
        this.ports = Map.copyOf(allPorts);
    }

    // IP's projector requests bounds before the first IE template lookup, using a null level.
    @Override public Vec3i getSize(Level level) {
        return level==null?size:super.getSize(level);
    }

    private static BlockMatcher.Result matchSpecialBlocks(BlockState expected, BlockState found, Level level, BlockPos pos) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(expected.getBlock());
        if (id.getNamespace().equals(IAMultiblocks.MOD_ID)) {
            return expected.is(found.getBlock()) ? BlockMatcher.Result.allow(1000) : BlockMatcher.Result.deny(1000);
        }
        if (id.equals(ResourceLocation.fromNamespaceAndPath("immersiveengineering", "conveyor_basic"))) {
            boolean correct = expected.is(found.getBlock()) && expected.hasProperty(IEProperties.FACING_HORIZONTAL)
                    && found.hasProperty(IEProperties.FACING_HORIZONTAL)
                    && expected.getValue(IEProperties.FACING_HORIZONTAL) == found.getValue(IEProperties.FACING_HORIZONTAL);
            if (level != null && pos != null) {
                correct &= level.getBlockEntity(pos) instanceof ConveyorHandler.IConveyorBlockEntity<?> conveyor
                        && conveyor.getConveyorInstance() != null
                        && conveyor.getConveyorInstance().getConveyorDirection() == ConveyorHandler.ConveyorDirection.HORIZONTAL;
            }
            return correct ? BlockMatcher.Result.allow(1000) : BlockMatcher.Result.deny(1000);
        }
        return BlockMatcher.Result.DEFAULT;
    }

    @Override
    public boolean createStructure(Level level, BlockPos pos, Direction side, Player player) {
        if (level.isClientSide) return false;
        try {
            // IE tries several templates on the same trigger. A miss here is normal.
            if (!super.createStructure(level, pos, side, player)) return false;
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                String id = switch (kind) {
                    case HEAT_EXCHANGER -> "exchanger";
                    case SPACECRAFT -> this == IAMultiblocks.BOOSTER ? "booster" : "hull";
                    default -> kind.name().toLowerCase(java.util.Locale.ROOT);
                };
                com.immersiveaeronautics.flight.Milestones.award(serverPlayer, id);
            }
            return true;
        } catch (InvalidAssembly invalid) {
            if(player!=null)player.displayClientMessage(invalid.reason,false);
            return false;
        } catch (IllegalStateException failure) {
            LogUtils.getLogger().error("Could not form industrial template {}", getUniqueName(), failure);
            if (player != null) player.displayClientMessage(Component.translatable("message.immersive_aeronautics.formation_failed"), true);
            return false;
        }
    }

    @Override
    protected void form(Level level, BlockPos origin, Rotation rotation, Mirror mirror, Direction side) {
        ListTag snapshots = new ListTag();
        for (StructureBlockInfo info : getStructure(level)) {
            BlockPos pos = withSettingsAndOffset(origin, info.pos(), mirror, rotation);
            if (!level.hasChunkAt(pos)) throw new IllegalStateException("Structure crosses an unloaded chunk");
            snapshots.add(IAMultiblocks.snapshot(level, pos));
        }
        BlockPos master = withSettingsAndOffset(origin, masterFromOrigin, mirror, rotation);
        try {
            super.form(level, origin, rotation, mirror, side);
            if (!(level.getBlockEntity(master) instanceof MachineBlockEntity machine))
                throw new IllegalStateException("Machine master was not created");
            CompoundTag formation = new CompoundTag();
            formation.putString("Template", getUniqueName().toString());
            formation.putString("Rotation", rotation.name());
            formation.putString("Mirror", mirror.name());
            formation.putLong("Origin", origin.asLong());
            formation.putLong("RedstonePos", withSettingsAndOffset(origin, triggerFromOrigin, mirror, rotation).asLong());
            if (kind == MachineKind.COMPRESSOR) {
                BlockPos intake = withSettingsAndOffset(origin, new BlockPos(0, 1, 1), mirror, rotation);
                Direction outside = rotation.rotate(mirror.mirror(Direction.WEST));
                formation.putLong("IntakeNeighbor", intake.relative(outside).asLong());
            }
            formation.put("Parts", snapshots);
            machine.getPersistentData().put(IAMultiblocks.FORMATION, formation);
            machine.setFormed(true, corrosionResistant);
            machine.setChanged();
            for (StructureBlockInfo info : getStructure(level)) {
                BlockPos pos = withSettingsAndOffset(origin, info.pos(), mirror, rotation);
                level.invalidateCapabilities(pos);
                level.sendBlockUpdated(pos, level.getBlockState(pos), level.getBlockState(pos), Block.UPDATE_CLIENTS);
                level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
            }
        } catch (RuntimeException failure) {
            IAMultiblocks.restore(level, snapshots);
            throw failure;
        }
    }

    @Override
    protected void replaceStructureBlock(StructureBlockInfo info, Level level, BlockPos pos,
                                         boolean mirrored, Direction side, Vec3i offsetFromMaster) {
        Rotation rotation = DirectionUtils.getRotationBetweenFacings(Direction.NORTH, side.getOpposite());
        if (rotation == null) throw new IllegalStateException("Vertical formation is unsupported");
        Mirror mirror = mirrored ? Mirror.FRONT_BACK : Mirror.NONE;
        BlockState original = level.getBlockState(pos);
        BlockEntity oldEntity = level.getBlockEntity(pos);
        CompoundTag oldData = oldEntity == null ? new CompoundTag() : oldEntity.saveWithFullMetadata(level.registryAccess());
        level.removeBlockEntity(pos);
        if (info.pos().equals(masterFromOrigin)) {
            BlockState master = IAContent.machineBlock(kind).defaultBlockState();
            if (master.hasProperty(MachineBlock.FACING)) master = master.setValue(MachineBlock.FACING,
                    rotation.rotate(mirror.mirror(Direction.SOUTH)));
            if (!level.setBlock(pos, master, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE))
                throw new IllegalStateException("Cannot place machine master at " + pos);
        } else {
            if (!level.setBlock(pos, IAMultiblocks.FORMED_PART.get().defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE))
                throw new IllegalStateException("Cannot place formed shell at " + pos);
            if (!(level.getBlockEntity(pos) instanceof FormedPartBlockEntity part))
                throw new IllegalStateException("Formed part entity missing at " + pos);
            IndustrialPort port = ports.get(info.pos());
            if (port != null) port = new IndustrialPort(port.type(), port.role(), rotation.rotate(mirror.mirror(port.face())));
            part.configure(pos.subtract(offsetFromMaster), original, oldData, port);
        }
    }

    @Override
    public void disassemble(Level level, BlockPos origin, boolean mirrored, Direction direction) {
        IAMultiblocks.disassemble(level, withSettingsAndOffset(origin, masterFromOrigin, mirrored, direction));
    }

    static Direction worldFace(MachineBlockEntity machine, Direction local) {
        var data=machine.getPersistentData().getCompound(IAMultiblocks.FORMATION);
        return Rotation.valueOf(data.getString("Rotation")).rotate(Mirror.valueOf(data.getString("Mirror")).mirror(local));
    }

    IndustrialPort portAt(MachineBlockEntity machine, BlockPos target) {
        var data = machine.getPersistentData().getCompound(IAMultiblocks.FORMATION);
        var origin = BlockPos.of(data.getLong("Origin"));
        var mirror = Mirror.valueOf(data.getString("Mirror"));
        var rotation = Rotation.valueOf(data.getString("Rotation"));
        for (var entry : ports.entrySet()) {
            if (!target.equals(withSettingsAndOffset(origin, entry.getKey(), mirror, rotation))) continue;
            var port = entry.getValue();
            return new IndustrialPort(port.type(), port.role(), rotation.rotate(mirror.mirror(port.face())));
        }
        return null;
    }

    boolean changeOutlet(Level level, MachineBlockEntity machine, BlockPos clicked) {
        if (kind!=MachineKind.REACTOR) return false;
        var data=machine.getPersistentData().getCompound(IAMultiblocks.FORMATION);
        var origin=BlockPos.of(data.getLong("Origin"));
        var mirror=Mirror.valueOf(data.getString("Mirror"));
        var rotation=Rotation.valueOf(data.getString("Rotation"));
        var positions=new java.util.ArrayList<BlockPos>();
        Direction requested=null;
        for (var entry:ports.entrySet()) {
            if(entry.getValue().type()!=FLUID) continue;
            var pos=withSettingsAndOffset(origin,entry.getKey(),mirror,rotation);
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof FormedPartBlockEntity part)
                    || part.master()!=machine || part.port()==null || part.port().type()!=FLUID
                    || part.port().face()!=worldFace(machine,entry.getValue().face())) return false;
            positions.add(pos);
            if(pos.equals(clicked)) requested=entry.getValue().face();
        }
        if(requested==null || !machine.moveOutlet(requested)) return false;
        for(var pos:positions){
            level.invalidateCapabilities(pos);
            level.updateNeighborsAt(pos,level.getBlockState(pos).getBlock());
        }
        return true;
    }

    public Map<BlockPos, IndustrialPort> ports() { return ports; }
    public MachineKind kind() { return kind; }
    public boolean corrosionResistant() { return corrosionResistant; }

    @Override
    public Block getBlock() { return IAContent.machineBlock(kind); }

    @Override
    public float getManualScale() {
        return switch (kind) {
            case HEAT_EXCHANGER -> 10;
            case SETTLER -> 8;
            case REACTOR -> 12;
            default -> 13;
        };
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("multiblock.immersive_aeronautics." + getUniqueName().getPath().replace("multiblocks/", ""));
    }

    @Override
    public void initializeClient(Consumer<ClientMultiblocks.MultiblockManualData> consumer) {
        consumer.accept(new IndustrialManualData(this));
    }
}
