package com.immersiveaeronautics.multiblock;

import blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler;
import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveconvergence.api.multiblock.disassembly.DisassemblyMode;
import com.immersiveconvergence.core.config.ICCommonConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Registration and the transaction boundary for all industrial multiblocks. */
public final class IAMultiblocks {
    public static final String MOD_ID = "immersive_aeronautics";
    static final String FORMATION = "IAFormation";
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD_ID);
    public static final DeferredBlock<FormedPartBlock> FORMED_PART = BLOCKS.register("formed_part", () ->
            new FormedPartBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)
                    .strength(4, 3_600_000).dynamicShape().noOcclusion().noLootTable()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FormedPartBlockEntity>> PART_ENTITY =
            ENTITIES.register("formed_part", () -> BlockEntityType.Builder.of(FormedPartBlockEntity::new, FORMED_PART.get()).build(null));

    public static final WorkshopMultiblock COMPRESSOR = WorkshopMultiblock.production("compressor", MachineKind.COMPRESSOR, 5, 4, false);
    public static final WorkshopMultiblock HEAT_EXCHANGER = WorkshopMultiblock.production("exchanger", MachineKind.HEAT_EXCHANGER, 7, 3, false);
    public static final WorkshopMultiblock SPINNER = WorkshopMultiblock.production("spinner", MachineKind.SPINNER, 5, 3, false);
    public static final WorkshopMultiblock LOOM = WorkshopMultiblock.production("loom", MachineKind.LOOM, 5, 3, false);
    public static final WorkshopMultiblock REACTOR_PE = WorkshopMultiblock.production("reactor_pe", MachineKind.REACTOR, 4, 4, false);
    public static final WorkshopMultiblock REACTOR_PTFE = WorkshopMultiblock.production("reactor_ptfe", MachineKind.REACTOR, 4, 4, true);
    public static final SpacecraftMultiblock SPACECRAFT = SpacecraftMultiblock.spacecraft();
    static final String OLD_TEST_ID = MOD_ID + ":multiblocks/spacecraft_test";
    public static final SpacecraftMultiblock BOOSTER = SpacecraftMultiblock.booster();
    // The original ID is still in saved formation manifests. Never project or register it for new builds.
    public static final WorkshopMultiblock LEGACY_SETTLER = WorkshopMultiblock.production("settler", MachineKind.SETTLER, 5, 3, true);
    public static final WorkshopMultiblock SETTLER = WorkshopMultiblock.production("settler_line", MachineKind.SETTLER, 9, 4, true);
    public static final WorkshopMultiblock BREEDER = WorkshopMultiblock.production("breeder", MachineKind.BREEDER, 5, 3, false);
    public static final List<IndustrialMultiblock> TEMPLATES = List.of(COMPRESSOR, HEAT_EXCHANGER, SPINNER, LOOM, REACTOR_PE, REACTOR_PTFE, SETTLER, BREEDER, SPACECRAFT, BOOSTER);
    public static final List<WorkshopMultiblock> WORKSHOP_TEMPLATES = List.of(COMPRESSOR, HEAT_EXCHANGER, SPINNER, LOOM, REACTOR_PE, REACTOR_PTFE, SETTLER, BREEDER);
    private static final Map<String,IndustrialMultiblock> BY_ID = java.util.stream.Stream.concat(TEMPLATES.stream(), java.util.stream.Stream.of(LEGACY_SETTLER))
            .collect(Collectors.toUnmodifiableMap(t -> t.getUniqueName().toString(), t -> t));
    private static boolean initialized;

    private IAMultiblocks() {}

    /** Standalone machines and unknown structures have no formed mesh. */
    public static IndustrialMultiblock formedTemplate(MachineBlockEntity machine) {
        if (machine == null || !machine.isFormed()) return null;
        String id = machine.getPersistentData().getCompound(FORMATION).getString("Template");
        var template = OLD_TEST_ID.equals(id) ? SPACECRAFT : BY_ID.get(id);
        return template != null && template.kind() == machine.kind() ? template : null;
    }

    public static boolean mirrored(MachineBlockEntity machine) {
        return net.minecraft.world.level.block.Mirror.FRONT_BACK.name().equals(
                machine.getPersistentData().getCompound(FORMATION).getString("Mirror"));
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener(IAMultiblocks::registerCapabilities);
        NeoForge.EVENT_BUS.addListener(IAMultiblocks::onBreak);
        NeoForge.EVENT_BUS.addListener(IAMultiblocks::onLeftClick); // Warn before losing stored fluids.
        NeoForge.EVENT_BUS.addListener(IAMultiblocks::onExplosion);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, IAMultiblocks::onRightClick);
    }

    public static synchronized void init() {
        if (initialized) return;
        for (IndustrialMultiblock template : TEMPLATES) MultiblockHandler.registerMultiblock(template);
        initialized = true;
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, PART_ENTITY.get(), FormedPartBlockEntity::fluid);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, PART_ENTITY.get(), FormedPartBlockEntity::items);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, PART_ENTITY.get(), FormedPartBlockEntity::energy);
    }

    public static boolean isFormedMaster(Level level, BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof MachineBlockEntity machine
                && machine.getPersistentData().contains(FORMATION, Tag.TAG_COMPOUND);
    }

    public static boolean isFormedPart(Level level, BlockPos pos) {
        return level.hasChunkAt(pos) && (level.getBlockEntity(pos) instanceof FormedPartBlockEntity || isFormedMaster(level, pos));
    }

    /** Redstone is sampled at the original R block, not at the concealed master. */
    public static boolean hasRedstoneSignal(Level level, BlockPos master) {
        if (!isFormedMaster(level, master)) return false;
        CompoundTag formation = level.getBlockEntity(master).getPersistentData().getCompound(FORMATION);
        BlockPos control = BlockPos.of(formation.getLong("RedstonePos"));
        return level.hasChunkAt(control) && level.hasNeighborSignal(control);
    }

    /** Ambient collection requires the transformed exterior of the compressor's input port to be air. */
    public static boolean isIntakeOpen(Level level, BlockPos master) {
        if (level.dimension()==LunarRoutes.MOON) return false;
        if (!isFormedMaster(level, master)) return true;
        CompoundTag formation = level.getBlockEntity(master).getPersistentData().getCompound(FORMATION);
        if (!formation.contains("IntakeNeighbor", Tag.TAG_LONG)) return false;
        BlockPos intake = BlockPos.of(formation.getLong("IntakeNeighbor"));
        return level.hasChunkAt(intake) && level.isEmptyBlock(intake);
    }

    /** Returns false without changing any block if material remains or the structure is incomplete/unloaded. */
    public static boolean disassemble(Level level, BlockPos clicked) {
        return dismantle(level, clicked, null, false);
    }

    public static boolean usesPickaxe(Player player) {
        var tool = player.getMainHandItem();
        return tool.is(ItemTags.PICKAXES) || tool.canPerformAction(ItemAbilities.PICKAXE_DIG);
    }

    // Like IE's MultiblockBEHelperCommon, route the broken part to its master exactly once.
    // Use the player removal hook so flight, reassembly and cancelled breaks cannot trigger drops.
    public static boolean mine(Level level, BlockPos clicked, Player player, boolean harvest) {
        if (!(player instanceof ServerPlayer serverPlayer)) return false;
        if (MiningQueue.removing(level, clicked, player)) return level.removeBlock(clicked, false);
        boolean removed = dismantle(level, clicked, serverPlayer, harvest);
        if (!removed && !level.isClientSide) {
            player.displayClientMessage(Component.translatable("message.immersive_aeronautics.mining_blocked"), true);
            var state = level.getBlockState(clicked);
            level.sendBlockUpdated(clicked, state, state, Block.UPDATE_CLIENTS);
        }
        return removed;
    }

    // Internal template restoration never enqueues work and never pays out materials.
    private static boolean dismantle(Level level, BlockPos clicked, @Nullable ServerPlayer miner, boolean harvest) {
        if (!(level instanceof ServerLevel server) || !level.hasChunkAt(clicked)) return false;
        BlockPos masterPos = level.getBlockEntity(clicked) instanceof FormedPartBlockEntity part ? part.masterPos() : clicked;
        if (!isFormedMaster(level, masterPos)) return false;
        MachineBlockEntity machine = (MachineBlockEntity) level.getBlockEntity(masterPos);
        if (machine.hasPassenger() || VehicleHatch.occupied(machine)) return false;
        if (miner == null && !machine.canDisassemble()) return false;
        if (miner != null && !machine.kind().industrial() && !harvest && !miner.isCreative()) return false;
        boolean restoreOthers = miner == null || miner.isShiftKeyDown()
                || ICCommonConfig.disassemblyMode == DisassemblyMode.TEMPLATE_BLOCKS;
        boolean drop = miner != null && !miner.isCreative() && level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS);
        CompoundTag formation = machine.getPersistentData().getCompound(FORMATION).copy();
        ListTag parts = formation.getList("Parts", Tag.TAG_COMPOUND);
        if (parts.isEmpty()) return false;
        var template = formedTemplate(machine);
        if (template == null) return false;
        if (template instanceof SpacecraftMultiblock vehicle) {
            if (!vehicle.matchesManifest(machine, parts.size())) return false;
        } else if (parts.size() != template.getStructure(level).size()) return false;
        var positions = new LinkedHashSet<BlockPos>();
        Map<Item, Integer> materials = new LinkedHashMap<>();
        ItemStack mined = ItemStack.EMPTY;
        int clickedIndex = -1;
        boolean foundMaster = false;
        for (int i = 0; i < parts.size(); i++) {
            BlockPos pos = BlockPos.of(parts.getCompound(i).getLong("Pos"));
            if (!level.hasChunkAt(pos) || !positions.add(pos)) return false;
            if (pos.equals(clicked)) clickedIndex = i;
            // NeoForge reports harvestability before the tool loses its last durability point.
            // Convergence handles the remaining structure independently of the clicked block.
            if (drop && (pos.equals(clicked) ? harvest : !restoreOthers)) {
                var state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), parts.getCompound(i).getCompound("State"));
                Item item = state.getBlock().asItem();
                if (item.getDefaultInstance().isEmpty()) return false;
                if (pos.equals(clicked)) mined = new ItemStack(item);
                else materials.merge(item, 1, Integer::sum);
            }
            if (pos.equals(masterPos)) foundMaster = true;
            else if (!(level.getBlockEntity(pos) instanceof FormedPartBlockEntity part)
                    || !part.masterPos().equals(masterPos)) return false;
        }
        if (!foundMaster || clickedIndex < 0) return false;
        if (template == SPACECRAFT) ReturnPads.remember(server,machine);
        machine.getPersistentData().remove(FORMATION);
        machine.setFormed(false, false);
        if (miner == null) {
            restore(level, parts);
            return true;
        }

        var inventory = machine.takeItemsForRemoval();
        // The clicked block is paid for immediately. Never revisit this coordinate in a later tick.
        positions.remove(clicked);
        parts.remove(clickedIndex);
        level.removeBlock(clicked, false);
        if (restoreOthers) {
            restore(level, parts);
        } else {
            var stacks = new ArrayList<ItemStack>();
            materials.forEach((item, total) -> {
                int limit = item.getDefaultInstance().getMaxStackSize();
                for (int left = total; left > 0; left -= limit)
                    stacks.add(new ItemStack(item, Math.min(limit, left)));
            });
            MiningQueue.enqueue(server, positions, miner, drop, clicked, stacks, masterPos);
        }
        if (!mined.isEmpty()) Block.popResource(level, clicked, mined);
        for (var stack : inventory) Block.popResource(level, clicked, stack);
        return true;
    }

    public static CompoundTag snapshot(Level level, BlockPos pos) {
        CompoundTag entry = new CompoundTag();
        entry.putLong("Pos", pos.asLong());
        entry.put("State", NbtUtils.writeBlockState(level.getBlockState(pos)));
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity != null) entry.put("BlockEntity", entity.saveWithFullMetadata(level.registryAccess()));
        return entry;
    }

    public static void restore(Level level, ListTag parts) {
        // Suppress neighbor callbacks until all states and block entities are restored.
        for (int i = 0; i < parts.size(); i++) {
            CompoundTag entry = parts.getCompound(i);
            BlockPos pos = BlockPos.of(entry.getLong("Pos"));
            level.removeBlockEntity(pos);
            level.setBlock(pos, NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), entry.getCompound("State")),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        for (int i = 0; i < parts.size(); i++) {
            CompoundTag entry = parts.getCompound(i);
            BlockPos pos = BlockPos.of(entry.getLong("Pos"));
            BlockEntity entity = level.getBlockEntity(pos);
            if (entry.contains("BlockEntity", Tag.TAG_COMPOUND) && entity != null) {
                entity.loadWithComponents(entry.getCompound("BlockEntity"), level.registryAccess());
                entity.setChanged();
            }
            level.invalidateCapabilities(pos);
            level.sendBlockUpdated(pos, level.getBlockState(pos), level.getBlockState(pos), Block.UPDATE_CLIENTS);
        }
        for (int i = 0; i < parts.size(); i++) {
            BlockPos pos = BlockPos.of(parts.getCompound(i).getLong("Pos"));
            level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
        }
    }

    private static MachineBlockEntity owner(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof FormedPartBlockEntity part) return part.master();
        return isFormedMaster(level, pos) ? (MachineBlockEntity) level.getBlockEntity(pos) : null;
    }

    private static void onLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        var level = event.getLevel();
        if (!isFormedPart(level, event.getPos())) return;
        var player = event.getEntity();
        var machine = owner(level, event.getPos());
        if ((machine == null || !machine.kind().industrial()) && !usesPickaxe(player)) {
            event.setCanceled(true);
        } else if (!level.isClientSide && event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
            if (machine != null && machine.hasStoredFluids())
                player.displayClientMessage(Component.translatable("message.immersive_aeronautics.mining_fluids"), true);
        }
    }

    private static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (MiningQueue.handleBreak(level, event) || !isFormedPart(level, event.getPos())) return;
        var machine = owner(level, event.getPos());
        if (machine != null && !machine.kind().industrial() && !usesPickaxe(event.getPlayer())) {
            event.setCanceled(true);
            return;
        }
        if (machine == null || machine.hasPassenger() || VehicleHatch.occupied(machine)) {
            event.setCanceled(true);
            event.getPlayer().displayClientMessage(Component.translatable("message.immersive_aeronautics.mining_blocked"), true);
        }
    }

    private static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(pos -> isFormedPart(event.getLevel(), pos));
    }

    private static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        var player = event.getEntity();
        if (player.isSpectator() || !player.mayBuild() || !level.mayInteract(player, event.getPos())) return;
        ResourceLocation item = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        boolean hammer = item.equals(ResourceLocation.fromNamespaceAndPath("immersiveengineering", "hammer"));
        if ((hammer || item.equals(ResourceLocation.fromNamespaceAndPath("immersiveengineering", "voltmeter")))
                && event.getFace() != null && level.getBlockEntity(event.getPos()) instanceof com.immersiveaeronautics.battery.BatteryEntity cell) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
            com.immersiveaeronautics.battery.BatteryBlock.interact(cell, event.getFace(), player, hammer);
            return;
        }
        if (!hammer) return;
        if (level.getBlockEntity(event.getPos()) instanceof com.immersiveaeronautics.habitat.BlowerBlockEntity blower) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
            if (!level.isClientSide) blower.toggle(player);
            return;
        }
        if(level.getBlockEntity(event.getPos()) instanceof MachineBlockEntity tank && tank.kind()==MachineKind.TANK){
            var face=event.getFace();
            if(face!=null && tank.toggleSide(player.isShiftKeyDown()?face.getOpposite():face,player)){
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
            }
            return;
        }
        if (player.isShiftKeyDown()
                || !(level.getBlockEntity(event.getPos()) instanceof FormedPartBlockEntity part)
                || part.port() == null || part.port().face() != event.getFace()) return;
        var control = part.master();
        if (control == null || control.kind() != MachineKind.REACTOR
                || part.port().type() != IndustrialPort.Type.FLUID || formedTemplate(control) == null) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (level.isClientSide) return;
        boolean ok = formedTemplate(control).changeOutlet(level, control, event.getPos());
        player.displayClientMessage(Component.translatable("message.immersive_aeronautics."
                + (ok ? "outlet_set" : "outlet_busy")), true);
    }
}
