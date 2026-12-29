package com.immersiveaeronautics.gametest;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.genetics.CropDiscoveries;
import com.immersiveaeronautics.genetics.Genome;
import com.immersiveaeronautics.genetics.GermplasmArchive;
import com.immersiveaeronautics.genetics.GermplasmMenu;
import com.immersiveaeronautics.machine.BreedingVat;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.machine.MachineMenu;
import com.immersiveaeronautics.multiblock.FormedPartBlockEntity;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.registry.IAContent;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static com.immersiveaeronautics.genetics.Genome.Mineral.*;
import static com.immersiveaeronautics.registry.IADataComponents.GENOME;
import static com.immersiveaeronautics.registry.IADataComponents.GERMPLASM;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BreedingVatTests {
    private static ItemStack ie(String name, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:" + name)), count);
    }

    private static ItemStack parent(boolean cane, int score) {
        var stack = cane ? new ItemStack(Items.SUGAR_CANE) : ie("seed", 1);
        var mineral = cane ? QUARTZ : VANADIUM;
        stack.set(GENOME, new Genome(cane ? Genome.Crop.CANE : Genome.Crop.HEMP, score,
                Collections.nCopies(7, new Genome.Pair(score, score)), mineral, mineral));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("parent"));
        return stack;
    }

    private static MachineBlockEntity machine(GameTestHelper h) {
        var m = new MachineBlockEntity(h.absolutePos(new BlockPos(1, 1, 1)),
                IAContent.machineBlock(MachineKind.BREEDER).defaultBlockState());
        m.setLevel(h.getLevel());
        m.setFormed(true, false);
        return m;
    }

    @GameTest(template="empty")
    public static void vatHourlyThroughput(GameTestHelper h) {
        var m = machine(h);
        var in = m.itemPort("input");
        var out = m.itemPort("output");
        var power = m.energyPort();
        var water = m.fluidPort("input");
        in.insertItem(0, parent(true, 1), false);
        in.insertItem(1, parent(true, 5), false);
        int children = 0, energy = 0, filled = 0, fertilizer = 0;
        for (int t = 0; t < 72_000; t++) {
            if (t % 200 == 0) {
                energy += power.receiveEnergy(8192, false);
                energy += power.receiveEnergy(8192, false);
                filled += water.fill(new FluidStack(Fluids.WATER, 250), EXECUTE);
                fertilizer += 1 - in.insertItem(2, ie("fertilizer", 1), false).getCount();
            }
            m.tickServer();
            if ((t + 1) % 200 == 0) {
                var child = out.extractItem(0, 1, false);
                h.assertTrue(child.has(GENOME) && child.get(GENOME).generation() == 6, "Missing offspring at " + t);
                children++;
            }
        }
        h.assertTrue(children == 360 && energy - power.getEnergyStored() == 4_608_000
                && filled - m.inputTank(0).getFluidAmount() == 90_000 && fertilizer == 360
                && in.getStackInSlot(2).isEmpty(), "Hourly breeding cost");
        h.succeed();
    }

    // Server-side menus remain usable in the fixture while neither profile is on the online list.
    private static ServerPlayer profile(GameTestHelper h, String name) {
        var level = h.getLevel();
        return new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), name),
                ClientInformation.createDefault());
    }

    @GameTest(template="empty")
    public static void vatPersonalDiscovery(GameTestHelper h) {
        var first = profile(h, "GrowerA");
        var second = profile(h, "GrowerB");
        var m = machine(h);
        var a = new MachineMenu(1, first.getInventory(), m);
        var b = new MachineMenu(2, second.getInventory(), m);
        first.getInventory().setItem(9, parent(true, 1));
        second.getInventory().setItem(9, parent(true, 5));
        a.clicked(6, 0, ClickType.QUICK_MOVE, first);
        b.clicked(6, 0, ClickType.QUICK_MOVE, second);
        first.getInventory().setItem(9, ie("fertilizer", 1));
        a.clicked(6, 0, ClickType.QUICK_MOVE, first);
        m.fluidPort("input").fill(new FluidStack(Fluids.WATER, 250), EXECUTE);
        for (int i = 0; i < 8; i++) m.energyPort().receiveEnergy(8192, false);
        for (int t = 0; t < BreedingVat.TICKS; t++) m.tickServer();
        h.assertTrue(m.inventory().getStackInSlot(4).has(GENOME), "Missing quartz child");
        a.clicked(3, 0, ClickType.QUICK_MOVE, first);
        var id = ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "crop_quartz");
        var adv = h.getLevel().getServer().getAdvancements().get(id);
        h.assertTrue(!second.getAdvancements().getOrStartProgress(adv).isDone(), "Offline progress delivered early");
        CropDiscoveries.login(new PlayerEvent.PlayerLoggedInEvent(first));
        CropDiscoveries.login(new PlayerEvent.PlayerLoggedInEvent(second));
        h.assertTrue(m.inventory().getStackInSlot(4).isEmpty()
                        && !first.getAdvancements().getOrStartProgress(adv).isDone()
                        && second.getAdvancements().getOrStartProgress(adv).isDone(),
                "Only the player completing the pair should earn credit");
        h.succeed();
    }

    private static ItemStack fullCrate(GameTestHelper h) {
        var crate = new ItemStack(IAContent.GERMPLASM_CRATE.get());
        var seeds = parent(true, 3).copyWithCount(64);
        seeds.remove(DataComponents.CUSTOM_NAME);
        h.assertTrue(GermplasmArchive.insert(h.getLevel(), crate, seeds, false).isEmpty(), "Fill one genotype");
        return crate;
    }

    @GameTest(template="empty")
    public static void vatCratePriority(GameTestHelper h) {
        var m = machine(h);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var menu = new MachineMenu(1, player.getInventory(), m);
        var slots = m.inventory();
        slots.setStackInSlot(0, parent(true, 3));
        slots.setStackInSlot(1, parent(true, 3));
        slots.setStackInSlot(2, ie("fertilizer", 4));
        m.inputTank(0).fill(new FluidStack(Fluids.WATER, 1000), EXECUTE);
        for (int i = 0; i < 12; i++) m.energyPort().receiveEnergy(8192, false);
        player.getInventory().setItem(9, fullCrate(h));
        menu.clicked(6, 0, ClickType.QUICK_MOVE, player);
        menu.setCarried(new ItemStack(IAContent.GERMPLASM_CRATE.get()));
        menu.clicked(5, 0, ClickType.PICKUP, player);
        h.assertTrue(menu.getCarried().isEmpty() && slots.getStackInSlot(4).has(GERMPLASM)
                && GermplasmArchive.isCrate(slots.getStackInSlot(6)), "Both crate insertion methods");
        for (int t = 0; t < 200; t++) m.tickServer();
        var ref = slots.getStackInSlot(6).get(GERMPLASM);
        h.assertTrue(ref != null && ref.samples() == 1 && slots.getStackInSlot(5).isEmpty(),
                "Skip capped line, prefer another crate over empty cup");
        var out = m.itemPort("output");
        h.assertTrue(out.extractItem(0, 1, true).isEmpty() && out.extractItem(2, 1, false).isEmpty(),
                "Automation removed a mounted crate");
        slots.setStackInSlot(6, fullCrate(h));
        for (int t = 0; t < 200; t++) m.tickServer();
        h.assertTrue(slots.getStackInSlot(5).has(GENOME), "Fall back to open cup");
        for (int t = 0; t < 201; t++) m.tickServer();
        var pending = slots.getStackInSlot(3).copy();
        h.assertTrue(pending.has(GENOME) && m.status().equals("cups_full"), "Paid overflow retained");
        var copy = machine(h);
        copy.loadWithComponents(m.saveWithoutMetadata(h.getLevel().registryAccess()), h.getLevel().registryAccess());
        var energy = copy.energyPort().getEnergyStored();
        copy.tickServer();
        copy.inventory().extractItem(5, 1, false);
        copy.tickServer();
        h.assertTrue(ItemStack.matches(pending, copy.inventory().getStackInSlot(5))
                && copy.inventory().getStackInSlot(3).isEmpty() && copy.energyPort().getEnergyStored() == energy
                && copy.inputTank(0).getFluidAmount() == 250 && copy.inventory().getStackInSlot(2).getCount() == 1,
                "Blocked child changed or paid twice");
        h.assertTrue(m.takeItemsForRemoval().stream().filter(s -> ItemStack.matches(s, pending)).count() == 2,
                "Dismantle must release both visible and pending offspring");
        h.succeed();
    }

    private static ItemStack specimen(int generation, int low, int high) {
        var seed = new ItemStack(Items.SUGAR_CANE);
        seed.set(GENOME, new Genome(Genome.Crop.CANE, generation,
                Collections.nCopies(7, new Genome.Pair(low, high)), NONE, QUARTZ));
        return seed;
    }

    @GameTest(template="empty")
    public static void archiveTransport(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        var block = IAContent.GERMPLASM_CRATE.get();
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var storage = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP);
        var first = specimen(90001, 1, 4).copyWithCount(63);
        var extra = specimen(6, 1, 4).copyWithCount(5);
        var plain = new ItemStack(Items.SUGAR_CANE);
        h.assertTrue(storage != null && storage.insertItem(0, plain, false) == plain
                && storage.insertItem(0, parent(true, 1), false).has(DataComponents.CUSTOM_NAME),
                "Reject unrecorded plants and extra metadata");
        h.assertTrue(storage.insertItem(0, first, true).isEmpty()
                && !level.getBlockEntity(pos).components().has(GERMPLASM.get()), "Simulation mutated crate");
        h.assertTrue(storage.insertItem(0, first, false).isEmpty()
                && storage.insertItem(0, extra, true).getCount() == 4
                && storage.insertItem(0, extra, false).getCount() == 4
                && storage.insertItem(0, first, false).getCount() == 63, "64 across generations");
        var hemp = parent(false, 1);
        hemp.remove(DataComponents.CUSTOM_NAME);
        h.assertTrue(storage.insertItem(0, hemp, false) == hemp && storage.extractItem(0, 1, false).isEmpty(),
                "Mixed crops or automated withdrawal");
        var drops = Block.getDrops(level.getBlockState(pos), level, pos, level.getBlockEntity(pos));
        h.assertTrue(drops.size() == 1 && drops.getFirst().has(GERMPLASM)
                && drops.getFirst().get(GERMPLASM).samples() == 64, "Crate loot missing reference");
        level.removeBlock(pos, false);
        h.assertTrue(storage.insertItem(0, specimen(1, 2, 2), false).getCount() == 1, "Stale input");
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        level.getBlockEntity(pos).applyComponentsFromItemStack(drops.getFirst());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(pos.getCenter());
        var menu = new GermplasmMenu(2, player.getInventory(), pos);
        h.assertTrue(menu.lines() == 1 && menu.total() == 64 && menu.generation(0) == 6, "Placed archive");
        for (int i = 0; i < 64; i++) {
            h.assertTrue(menu.clickMenuButton(player, menu.takeButton(0, false))
                    && ItemStack.matches(menu.getCarried(), specimen(i == 0 ? 6 : 90001, 1, 4)), "Generation " + i);
            menu.setCarried(ItemStack.EMPTY);
            menu.broadcastChanges();
        }
        storage = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.NORTH);
        h.assertTrue(menu.crop() == null && storage.insertItem(0, hemp, false).isEmpty(), "Empty crate rebind");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void archiveFiltersAndReaders(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, IAContent.GERMPLASM_CRATE.get().defaultBlockState());
        var storage = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        for (int i = -5; i <= 5; i++) storage.insertItem(0, specimen(i + 5, i, 5), false);
        var a = h.makeMockPlayer(GameType.SURVIVAL);
        var b = h.makeMockPlayer(GameType.SURVIVAL);
        a.setPos(pos.getCenter());
        b.setPos(pos.getCenter());
        var m = new GermplasmMenu(1, a.getInventory(), pos);
        var other = new GermplasmMenu(2, b.getInventory(), pos);
        h.assertTrue(m.hits() == 11 && m.pages() == 3 && m.pair(0, 0).low() == -5, "Page size and order");
        m.clickMenuButton(a, GermplasmMenu.INCREASE);
        h.assertTrue(m.hits() == 11, "Mean >=0");
        m.clickMenuButton(a, GermplasmMenu.MODE);
        h.assertTrue(m.hits() == 6, "Minimum >=0");
        m.clickMenuButton(a, GermplasmMenu.MODE);
        h.assertTrue(m.hits() == 11, "Maximum >=0");
        m.clickMenuButton(a, GermplasmMenu.NONNEGATIVE);
        h.assertTrue(m.hits() == 6, "Discard negative alleles");
        m.clickMenuButton(a, GermplasmMenu.MINERAL);
        m.clickMenuButton(a, GermplasmMenu.MINERAL);
        h.assertTrue(m.special() == QUARTZ.ordinal() && m.hits() == 6, "Quartz carriers");
        m.clickMenuButton(a, GermplasmMenu.MATCH);
        h.assertTrue(m.hits() == 0, "Quartz not expressed");
        m.clickMenuButton(a, GermplasmMenu.RESET);
        m.clickMenuButton(a, GermplasmMenu.NEXT);
        h.assertTrue(m.page() == 1 && m.generation(0) == 5 && other.page() == 0, "Independent readers");
        m.clickMenuButton(a, GermplasmMenu.PREV);
        int stale = other.takeButton(0, false);
        h.assertTrue(m.clickMenuButton(a, m.takeButton(0, false)) && m.getCarried().has(GENOME)
                && !other.clickMenuButton(b, stale) && other.getCarried().isEmpty()
                && other.total() == 10, "Stale page took a different sample");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void archiveLargePage(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, IAContent.GERMPLASM_CRATE.get().defaultBlockState());
        var storage = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.DOWN);
        var rng = net.minecraft.util.RandomSource.create(554);
        for (int n = 0; n < 4096; n++) {
            var seed = new ItemStack(Items.GLOW_BERRIES, 32);
            var traits = Genome.founder(Genome.Crop.GLOW_BERRIES, rng).traits();
            seed.set(GENOME, new Genome(Genome.Crop.GLOW_BERRIES, n, traits,
                    GLOWSTONE, n % 2 == 0 ? APATITE : GLOWSTONE));
            h.assertTrue(storage.insertItem(0, seed, false).isEmpty(), "Unexpected archive limit");
        }
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(pos.getCenter());
        var menu = new GermplasmMenu(3, player.getInventory(), pos);
        h.assertTrue(menu.total() == 131072 && menu.lines() > 4000 && menu.pages() > 800,
                "High volume inventory truncated");
        h.assertTrue(menu.mineral(0, 1) == GermplasmMenu.HIDDEN, "Hidden allele sent to viewer");
        menu.clickMenuButton(player, GermplasmMenu.UNKNOWN);
        h.assertTrue(menu.hits() > 2000 && menu.hits() <= 2048, "Unknown allele search");
        menu.clickMenuButton(player, GermplasmMenu.BACK);
        h.assertTrue(menu.special() == GLOWSTONE.ordinal(), "Secret appeared in filter choices");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void archiveAssembly(GameTestHelper h) {
        var level = h.getLevel();
        var manager = level.getRecipeManager();
        var blank = ItemStack.EMPTY;
        var plate = ie("plate_steel", 1);
        var circuit = ie("component_electronic", 1);
        var input = CraftingInput.of(3, 2, List.of(plate, ie("electron_tube", 1), plate, circuit, blank, circuit));
        var index = manager.getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow().value()
                .assemble(input, level.registryAccess());
        h.assertTrue(index.is(IAContent.GERMPLASM_INDEX.get()), "Indexer recipe");
        var crate = ie("reinforced_crate", 1);
        var board = ie("treated_wood_horizontal", 1);
        var grid = CraftingInput.of(3, 3, List.of(blank, index, blank, blank, crate, blank,
                board, ie("light_engineering", 1), board));
        var recipe = manager.getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow().value();
        h.assertTrue(GermplasmArchive.isCrate(recipe.assemble(grid, level.registryAccess())), "Crate assembly");
        crate.set(DataComponents.CUSTOM_NAME, Component.literal("Keep this crate"));
        h.assertTrue(!recipe.matches(grid, level), "Do not consume a crate carrying data");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void vatPaymentAndHeredity(GameTestHelper h) {
        var m = machine(h);
        var in = m.itemPort("input");
        var out = m.itemPort("output");
        var water = m.fluidPort("input");
        h.assertTrue(!in.insertItem(0, new ItemStack(Items.SUGAR_CANE), false).isEmpty(), "Ordinary cane rejected");
        h.assertTrue(in.insertItem(0, parent(true, 1), true).isEmpty() && in.getStackInSlot(0).isEmpty(), "Simulate");
        h.assertTrue(in.insertItem(0, parent(true, 1).copyWithCount(3), false).getCount() == 2, "Single parent");
        h.assertTrue(!in.insertItem(1, parent(false, 2), false).isEmpty(), "Cannot mix species");
        h.assertTrue(in.insertItem(1, parent(true, 5), false).isEmpty(), "Second parent");
        h.assertTrue(in.extractItem(0, 1, false).isEmpty() && !out.insertItem(0, parent(true, 1), false).isEmpty(),
                "One-way item ports");
        m.tickServer();
        h.assertTrue(m.status().equals("fertilizer"), "Missing feed");
        h.assertTrue(ItemHandlerHelper.insertItem(in, ie("fertilizer", 4), false).isEmpty(), "Fertilizer lane");
        m.tickServer();
        h.assertTrue(m.status().equals("irrigation"), "Missing water");
        h.assertTrue(water.fill(new FluidStack(Fluids.LAVA, 1000), EXECUTE) == 0, "Only water");
        h.assertTrue(water.fill(new FluidStack(Fluids.WATER, 1000), EXECUTE) == 1000, "Water supply");
        m.tickServer();
        h.assertTrue(m.status().equals("power") && m.progress() == 0, "No free progress");
        var power = m.energyPort();
        for (int i = 0; i < 8; ++i) power.receiveEnergy(8192, false);
        int start = power.getEnergyStored();
        for (int i = 1; i < BreedingVat.TICKS; i++) m.tickServer();
        h.assertTrue(out.getStackInSlot(0).isEmpty() && in.getStackInSlot(2).getCount() == 4
                && m.inputTank(0).getFluidAmount() == 1000 && !m.canTakeItem(0), "No early products or debit");
        m.invertRedstone();
        m.tickServer();
        var saved = m.saveWithoutMetadata(h.getLevel().registryAccess());
        var copy = machine(h);
        copy.loadWithComponents(saved, h.getLevel().registryAccess());
        copy.tickServer();
        h.assertTrue(copy.progress() == BreedingVat.TICKS - 1 && copy.canTakeItem(0), "Stopped progress survives save");
        copy.inventory().extractItem(0, 1, false);
        h.assertTrue(copy.progress() == 0, "Parent swap clears work");
        m.invertRedstone();
        m.tickServer();
        var child = out.getStackInSlot(0);
        var genes = child.get(GENOME);
        h.assertTrue(child.is(Items.SUGAR_CANE) && !child.has(DataComponents.CUSTOM_NAME)
                && genes.generation() == 6 && genes.expressed() == QUARTZ
                && genes.traits().stream().allMatch(p -> p.equals(new Genome.Pair(1, 5))), "Inherited child");
        h.assertTrue(power.getEnergyStored() == start - BreedingVat.FE * BreedingVat.TICKS
                && m.inputTank(0).getFluidAmount() == 750 && in.getStackInSlot(2).getCount() == 3, "Exact cost");
        for (int i = 0; i < 2 * BreedingVat.TICKS; ++i) m.tickServer();
        int left = power.getEnergyStored();
        m.tickServer();
        h.assertTrue(m.status().equals("cups_full") && power.getEnergyStored() == left && m.progress() == 0
                && in.getStackInSlot(2).getCount() == 1 && m.inputTank(0).getFluidAmount() == 250, "Backpressure");
        h.assertTrue(out.extractItem(0, 1, false).has(GENOME), "Extract recorded child");
        m.tickServer();
        h.assertTrue(m.progress() == 1 && in.getStackInSlot(0).has(GENOME) && in.getStackInSlot(1).has(GENOME),
                "Resumes with same parents");
        h.succeed();
    }

    private static BlockPos form(GameTestHelper h, Player player) {
        var w = h.getLevel();
        var origin = h.absolutePos(new BlockPos(2, 1, 2));
        var t = IAMultiblocks.BREEDER;
        for (var cell : t.getStructure(w)) w.setBlockAndUpdate(origin.offset(cell.pos()), cell.state());
        player.setPos(origin.getCenter().add(1, 1, 3));
        h.assertTrue(t.createStructure(w, origin.offset(t.getTriggerOffset()), Direction.SOUTH, player), "Formation");
        return origin;
    }

    @GameTest(template="empty", timeoutTicks=300)
    public static void vatExportsToArchive(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var origin = form(h, player);
        var pos = origin.offset(5, 1, 1);
        level.setBlockAndUpdate(pos, IAContent.GERMPLASM_CRATE.get().defaultBlockState());
        var m = (MachineBlockEntity)level.getBlockEntity(origin.offset(2, 1, 1));
        m.inventory().setStackInSlot(0, parent(true, 3));
        m.inventory().setStackInSlot(1, parent(true, 3));
        m.inventory().setStackInSlot(2, ie("fertilizer", 1));
        m.inventory().setStackInSlot(4, fullCrate(h));
        m.inputTank(0).fill(new FluidStack(Fluids.WATER, 250), EXECUTE);
        for (int i = 0; i < 4; i++) m.energyPort().receiveEnergy(8192, false);
        h.runAfterDelay(BreedingVat.TICKS + 30, () -> {
            var ref = level.getBlockEntity(pos).components().get(GERMPLASM.get());
            h.assertTrue(ref != null && ref.samples() == 1 && ref.lines() == 1
                    && m.inventory().getStackInSlot(4).get(GERMPLASM).samples() == 64
                    && m.inventory().getStackInSlot(5).isEmpty(), "Vat must export only overflow to adjacent archive");
            h.succeed();
        });
    }

    @GameTest(template="empty", timeoutTicks=300)
    public static void vatIrrigationAndCollection(GameTestHelper h) {
        var w = h.getLevel();
        var origin = form(h, h.makeMockPlayer(GameType.SURVIVAL));
        var pos = origin.offset(1, 0, -1);
        var pipe = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:fluid_pipe"));
        w.setBlockAndUpdate(pos, pipe.defaultBlockState());
        w.updateNeighborsAt(pos, pipe);
        w.invalidateCapabilities(pos);
        var barrel = origin.offset(5, 1, 1);
        w.setBlockAndUpdate(barrel, Blocks.BARREL.defaultBlockState());
        var belt = w.getCapability(Capabilities.ItemHandler.BLOCK, origin.offset(0, 1, 1), Direction.WEST);
        var power = w.getCapability(Capabilities.EnergyStorage.BLOCK, origin.offset(3, 0, 0), Direction.NORTH);
        h.assertTrue(ItemHandlerHelper.insertItem(belt, parent(true, 3).copyWithCount(2), false).isEmpty()
                && ItemHandlerHelper.insertItem(belt, ie("fertilizer", 1), false).isEmpty(), "Automatic loading");
        for (int i = 0; i < 3; ++i) power.receiveEnergy(8192, false);
        for (int tick = 5; tick < 15; ++tick) h.runAfterDelay(tick, () -> {
            var input = w.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.NORTH);
            h.assertTrue(input != null && input.fill(new FluidStack(Fluids.WATER, 250), EXECUTE) > 0, "IE pipe feeds vat");
        });
        h.runAfterDelay(BreedingVat.TICKS + 30, () -> {
            var storage = w.getCapability(Capabilities.ItemHandler.BLOCK, barrel, Direction.WEST);
            var child = storage.getStackInSlot(0);
            h.assertTrue(child.is(Items.SUGAR_CANE) && child.getCount() == 1 && child.has(GENOME)
                    && child.get(GENOME).generation() == 4, "Vat exports recorded child into barrel");
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void savedVatMovesBothServicesToPlinth(GameTestHelper h) {
        var w = h.getLevel();
        var origin = form(h, h.makeMockPlayer(GameType.SURVIVAL));
        for (int column : new int[]{1, 3}) {
            var pos = origin.offset(column, 0, 0);
            var lower = (FormedPartBlockEntity) w.getBlockEntity(pos);
            var upper = (FormedPartBlockEntity) w.getBlockEntity(pos.above());
            var base = lower.saveWithoutMetadata(w.registryAccess());
            var old = upper.saveWithoutMetadata(w.registryAccess());
            for (String key : new String[]{"PortType", "PortFace", "PortRole"}) {
                old.putString(key, base.getString(key));
                base.remove(key);
            }
            lower.loadWithComponents(base, w.registryAccess());
            upper.loadWithComponents(old, w.registryAccess());
            h.assertTrue(lower.port() == null && upper.port() != null, "Loaded previous vat layout");
        }
        h.runAfterDelay(3, () -> {
            var water = origin.offset(1, 0, 0);
            var power = origin.offset(3, 0, 0);
            h.assertTrue(w.getCapability(Capabilities.FluidHandler.BLOCK, water, Direction.NORTH) != null
                    && w.getCapability(Capabilities.EnergyStorage.BLOCK, power, Direction.NORTH) != null
                    && w.getCapability(Capabilities.FluidHandler.BLOCK, water.above(), Direction.NORTH) == null
                    && w.getCapability(Capabilities.EnergyStorage.BLOCK, power.above(), Direction.NORTH) == null,
                    "Only bottom ports active after loading");
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void vatsFeedThroughRealPorts(GameTestHelper h) {
        var w = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var origin = form(h, player);
        var m = (MachineBlockEntity)w.getBlockEntity(origin.offset(2, 1, 1));
        var belt = w.getCapability(Capabilities.ItemHandler.BLOCK, origin.offset(0, 1, 1), Direction.WEST);
        var out = w.getCapability(Capabilities.ItemHandler.BLOCK, origin.offset(4, 1, 1), Direction.EAST);
        var water = w.getCapability(Capabilities.FluidHandler.BLOCK, origin.offset(1, 0, 0), Direction.NORTH);
        var power = w.getCapability(Capabilities.EnergyStorage.BLOCK, origin.offset(3, 0, 0), Direction.NORTH);
        h.assertTrue(water != null && power != null, "Rear services on bottom layer");
        h.assertTrue(w.getCapability(Capabilities.FluidHandler.BLOCK, origin.offset(1, 1, 0), Direction.NORTH) == null
                && w.getCapability(Capabilities.EnergyStorage.BLOCK, origin.offset(3, 1, 0), Direction.NORTH) == null,
                "No duplicate services on upper layer");
        var menu = new MachineMenu(1, player.getInventory(), m);
        player.getInventory().setItem(9, parent(false, 3).copyWithCount(2));
        menu.quickMoveStack(player, 6);
        h.assertTrue(menu.machineSlots() == 6 && menu.getSlot(0).hasItem() && menu.getSlot(1).hasItem()
                && !menu.clickMenuButton(player, MachineMenu.RECIPE_LOCK), "Shift-click and controls");
        h.assertTrue(ItemHandlerHelper.insertItem(belt, ie("fertilizer", 3), false).isEmpty(), "Feed conveyor");
        water.fill(new FluidStack(Fluids.WATER, 2000), EXECUTE);
        power.receiveEnergy(64, false);
        m.tickServer();
        m.tickServer();
        h.assertTrue(m.progress() == 1 && m.status().equals("power"), "Power outage holds progress");
        for (int i = 0; i < 3; ++i) power.receiveEnergy(8192, false);
        for (int i = 1; i < BreedingVat.TICKS; ++i) m.tickServer();
        var seed = out.extractItem(0, 1, false);
        h.assertTrue(seed.is(ie("seed", 1).getItem()) && seed.get(GENOME).expressed() == VANADIUM
                && seed.get(GENOME).generation() == 4, "Fixed hemp line via real conveyor");
        h.assertTrue(IAMultiblocks.disassemble(w, m.getBlockPos()), "Dismantle");
        h.assertTrue(!menu.stillValid(player) && !belt.insertItem(2, ie("fertilizer", 1), false).isEmpty()
                && water.fill(new FluidStack(Fluids.WATER, 1000), EXECUTE) == 0
                && power.receiveEnergy(64, false) == 0, "Stale menu and ports");
        h.succeed();
    }
}
