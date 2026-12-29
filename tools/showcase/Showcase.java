package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.IEApiDataComponents;
import blusunrize.immersiveengineering.api.IEEnums.IOSideConfig;
import blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler;
import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import blusunrize.immersiveengineering.api.multiblocks.blocks.logic.IMultiblockBE;
import blusunrize.immersiveengineering.common.blocks.metal.CapacitorBlockEntity;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.AssemblerLogic;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.MetalPressLogic;
import blusunrize.immersiveengineering.common.blocks.wooden.FluidSorterBlockEntity;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.fluid.PortableBucket;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.habitat.BlowerBlock;
import com.immersiveaeronautics.habitat.HabitatAir;
import com.immersiveaeronautics.item.OxygenTankItem;
import com.immersiveaeronautics.machine.*;
import com.immersiveaeronautics.multiblock.*;
import com.immersiveaeronautics.registry.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

import static com.immersiveaeronautics.multiblock.IAMultiblocks.*;
import static com.immersiveaeronautics.multiblock.IAMultiblocks.LOOM;
import static com.immersiveaeronautics.registry.IAContent.*;
import static net.minecraft.core.Direction.*;
import static net.minecraft.world.level.block.Blocks.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Generates a standalone save. Only lab.gradle adds this source directory. */
@EventBusSubscriber(modid = ImmersiveAeronautics.MOD_ID)
public final class Showcase {
    private static final boolean LUNAR = Boolean.getBoolean("ia.lunarLab");
    private static final int EARTH = -59, MOON = 69;
    private static final boolean PREVIEW = Boolean.getBoolean("ia.workshopPreview");
    private static final boolean WORKSHOP = PREVIEW || Boolean.getBoolean("ia.workshop");
    private static final String START = "execute as @p[distance=..6] in ";
    static final String HOME = START + "minecraft:overworld run tp @s 0.5 -59 9.5 180 8";
    static final String LUNA = START + "immersive_aeronautics:moon run tp @s 0.5 69 -2.5 180 6";
    private static Path world;
    private static int ticks;
    private static CompoundTag visitor;
    private static boolean verified;
    static ServerLevel level;
    private static int y;
    static FakePlayer builder;
    private static BlockPos ice;
    private static final List<MachineBlockEntity> ready = new ArrayList<>();

    static void require(boolean ok, Object what) {
        if (!ok) throw new IllegalStateException("IA lab: " + what);
    }

    @SubscribeEvent
    public static void start(ServerStartedEvent event) {
        var server = event.getServer();
        String root = System.getProperty("ia.lab");
        if (root == null || !server.isDedicatedServer()) return;
        world = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        require(world.equals(Path.of(root, LUNAR ? "IA-03" : "IA-02")) && server.overworld().getGameTime() < 100, world);
        var rules = server.getGameRules();
        for (var rule : List.of(GameRules.RULE_DAYLIGHT, GameRules.RULE_WEATHER_CYCLE,
                GameRules.RULE_DOMOBSPAWNING, GameRules.RULE_DOFIRETICK, GameRules.RULE_COMMANDBLOCKOUTPUT))
            rules.getRule(rule).set(false, server);
        rules.getRule(GameRules.RULE_KEEPINVENTORY).set(true, server);
        rules.getRule(GameRules.RULE_SPAWN_RADIUS).set(0, server);
        select(server.overworld(), EARTH);
        level.setDayTime(5500);
        level.setDefaultSpawnPos(pos(0, 9), 180);
        if (LUNAR) {
            require(!WORKSHOP, "choose only one lab");
            server.getWorldData().overworldData().setGameTime(168000);
            floor(25, -23, 14);
            LunarLab.earth();
            prepareVisitor();
            select(Objects.requireNonNull(server.getLevel(LunarRoutes.MOON)), MOON);
            habitat();
            LunarLab.moon();
            return;
        }
        if (WORKSHOP) {
            workshop();
            prepareVisitor();
            return;
        }
        floor(30, -23, 14);
        textiles();
        pressing();
        chemistry();
        depot();
        prepareVisitor();
        select(Objects.requireNonNull(server.getLevel(LunarRoutes.MOON)), MOON);
        habitat();
    }

    // Singleplayer reads this entry before playerdata. Generate it from scratch, without a profile.
    private static void prepareVisitor() {
        builder.moveTo(.5, EARTH, 9.5, 180, 7);
        builder.getInventory().clearContent();
        if (!WORKSHOP) {
            builder.setItemSlot(EquipmentSlot.HEAD, item("space_helmet"));
            builder.setItemSlot(EquipmentSlot.CHEST, suit(1000));
            builder.setItemSlot(EquipmentSlot.LEGS, item("space_leggings"));
            builder.setItemSlot(EquipmentSlot.FEET, item("space_boots"));
        }
        var kit = WORKSHOP ? List.of(item("ie:hammer"), item("ie:manual"), item("ie:fluid_pipe*32"),
                item("ie:conveyor_basic*16"), item("ie:voltmeter"), item("reinforced_coated_bucket"),
                item("mc:lever*8"), item("ie:capacitor_creative")) :
                List.of(item("ie:hammer"), item("ie:manual"), item("mc:diamond_pickaxe"),
                item("mc:bucket*4"), item("reinforced_coated_bucket"), item("reinforced_aviation_glass*8"),
                OxygenTankItem.full(), item("mc:cooked_beef*16"));
        for (int i = 0; i < kit.size(); i++) builder.getInventory().setItem(i + 1, kit.get(i));
        visitor = builder.saveWithoutId(new CompoundTag());
        visitor.remove("UUID");
        visitor.putInt("playerGameType", net.minecraft.world.level.GameType.CREATIVE.getId());
    }

    private static void select(ServerLevel l, int height) {
        level = l;
        y = height;
        builder = new FakePlayer(l, new GameProfile(UUID.randomUUID(), "IA-lab"));
        for (int x = -2; x <= 1; ++x)
            for (int z = -2; z <= 0; ++z)
                l.setChunkForced(x, z, true);
    }

    static BlockPos pos(int x, int z) { return new BlockPos(x, y, z); }
    static void put(BlockPos p, Block b) { level.setBlockAndUpdate(p, b.defaultBlockState()); }
    static Block ie(String name) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("immersiveengineering:" + name)).orElseThrow();
    }

    private static void floor(int w, int north, int south) {
        for (int x = -w; x <= w; x++) for (int z = north; z <= south; z++) {
            var p = pos(x, z);
            if (y == MOON) {
                for (int i = 0; i <= 6; i++) if (!level.isEmptyBlock(p.above(i))) put(p.above(i), AIR);
                for (int i = 2; i <= 8 && level.isEmptyBlock(p.below(i)); i++) put(p.below(i), REGOLITH.get());
            }
            boolean edge = Math.abs(x) == w || z == north || z == south;
            boolean path = Math.abs(x) <= 1 || z == 3 || z == 4 || z == -10;
            Block tile = path ? POLISHED_ANDESITE : SMOOTH_STONE;
            if (edge) tile = GRAY_CONCRETE;
            else if (y == EARTH && (Math.abs(x) == 10 || z == -11 || z == 2))
                tile = z == 2 && Math.abs(x) < 10 ? YELLOW_CONCRETE : CYAN_CONCRETE;
            if (x % 5 == 0 && z % 5 == 0) tile = SEA_LANTERN;
            put(p.below(), tile);
            if (edge && (y == EARTH || z != south)) {
                put(p, AEROSPACE_FENCE.get());
                if ((x + z) % 7 == 0) {
                    put(p.above(), AEROSPACE_FENCE.get());
                    put(p.above(2), SEA_LANTERN);
                }
            }
        }
    }

    // Two-sided, waxed station cards. Keep lines short for the Chinese game font.
    static void label(BlockPos p, String... lines) {
        put(p, DARK_OAK_SIGN);
        var sign = (SignBlockEntity) level.getBlockEntity(p);
        var text = new SignText().setHasGlowingText(true).setColor(DyeColor.WHITE);
        for (int i = 0; i < lines.length; i++) text = text.setMessage(i, Component.literal(lines[i]));
        sign.setText(text, true);
        sign.setText(text, false);
        sign.setWaxed(true);
        sign.setChanged();
    }

    static void title(int x, double h, int z, String color, String text) {
        var server = level.getServer();
        var source = server.createCommandSourceStack().withLevel(level).withSuppressedOutput();
        String tag = "{billboard:\"center\",alignment:\"center\",line_width:320,shadow:1b,view_range:0.36f,background: -1440863731,"
                + "text:'{\"text\":\"  " + text + "  \",\"color\":\"" + color + "\",\"bold\":true}'}";
        server.getCommands().performPrefixedCommand(source,
                "summon minecraft:text_display " + (x + .5) + " " + (y + h) + " " + (z + .5) + " " + tag);
    }

    static void button(int x, int z, Block color, String command, String... lines) {
        var p = pos(x, z);
        put(p.below(), COMMAND_BLOCK);
        var block = (CommandBlockEntity) level.getBlockEntity(p.below());
        block.getCommandBlock().setCommand(command);
        block.getCommandBlock().setTrackOutput(false);
        block.setChanged();
        put(p, color);
        level.setBlockAndUpdate(p.above(), STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.FLOOR));
        put(p.north(), GRAY_CONCRETE);
        label(p.north().above(), lines);
    }

    static ItemStack item(String name) {
        int split = name.indexOf('*');
        int count = split < 0 ? 1 : Integer.parseInt(name.substring(split + 1));
        String key = split < 0 ? name : name.substring(0, split);
        if (!key.contains(":")) key = "immersive_aeronautics:" + key;
        key = key.replace("ie:", "immersiveengineering:").replace("it:", "immersivetechnology:")
                .replace("ip:", "immersivepetroleum:").replace("mc:", "minecraft:");
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(key)).orElseThrow(), count);
    }

    static void bin(int x, int z, String name, Object... goods) {
        var p = pos(x, z);
        put(p, BARREL);
        var barrel = (BarrelBlockEntity) level.getBlockEntity(p);
        int slot = 0;
        for (Object entry : goods) {
            if (entry instanceof String list) {
                for (var id : list.split(" ")) barrel.setItem(slot++, item(id));
            } else barrel.setItem(slot++, ((ItemStack) entry).copy());
        }
        require(slot <= 27, name);
        label(p.above(), name.split("[|]"));
    }

    private static FluidStack fluid(String name, int amount) { return new FluidStack(IAFluids.get(name), amount); }
    static ItemStack bucket(String name) {
        return PortableBucket.withContents(item("reinforced_coated_bucket"), fluid(name, 1000));
    }

    static void power(BlockPos p, Direction face) {
        var at = p.relative(face);
        require(level.isEmptyBlock(at), "occupied FE " + at);
        var port = level.getCapability(Capabilities.EnergyStorage.BLOCK, p, face);
        require(port != null, "no FE " + p);
        put(at, ie("capacitor_creative"));
        var cap = (CapacitorBlockEntity) level.getBlockEntity(at);
        cap.sideConfig.put(face.getOpposite(), IOSideConfig.OUTPUT);
        cap.setChanged();
        level.invalidateCapabilities(at);
    }

    private static BlockEntity form(TemplateMultiblock t, BlockPos base) {
        for (var part : t.getStructure(level)) {
            var p = base.offset(part.pos());
            level.setBlockAndUpdate(p, part.state());
            if (part.nbt() != null && level.getBlockEntity(p) != null)
                level.getBlockEntity(p).loadWithComponents(part.nbt(), level.registryAccess());
        }
        require(t.createStructure(level, base.offset(t.getTriggerOffset()), SOUTH, builder), t.getUniqueName());
        return Objects.requireNonNull(level.getBlockEntity(base.offset(t.getMasterFromOriginOffset())));
    }

    static MachineBlockEntity ia(IndustrialMultiblock t, int x, int z, boolean lifted, boolean lever) {
        var base = pos(x, z);
        if (lifted) {
            for (int i = 0; i < t.getSize(level).getX(); ++i)
                for (int k = 0; k < 3; ++k) put(base.offset(i, 0, k), POLISHED_ANDESITE);
            base = base.above();
        }
        var machine = (MachineBlockEntity) form(t, base);
        for (var entry : t.ports().entrySet())
            if (entry.getValue().type() == IndustrialPort.Type.ENERGY)
                power(base.offset(entry.getKey()), entry.getValue().face());
        if (lever) {
            var face = t.ports().get(t.getTriggerOffset()).face();
            var p = base.offset(t.getTriggerOffset()).relative(face);
            var state = LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR);
            if (t instanceof WorkshopMultiblock) {
                state = state.setValue(LeverBlock.FACE, AttachFace.WALL).setValue(LeverBlock.FACING, face);
                var marker = p.atY(base.getY()-1);
                put(marker, YELLOW_CONCRETE);
            } else put(p.below(), YELLOW_CONCRETE);
            require(level.isEmptyBlock(p) && state.canSurvive(level,p), "lever "+p);
            level.setBlockAndUpdate(p, state);
            machine.invertRedstone();
            require(!machine.isRunning(), p);
            ready.add(machine);
        }
        return machine;
    }

    private static Object engineering(String name, int x, int z) {
        var t = (TemplateMultiblock) MultiblockHandler.getMultiblocks().stream()
                .filter(m -> m.getUniqueName().toString().equals("immersiveengineering:multiblocks/" + name))
                .findFirst().orElseThrow(() -> new IllegalStateException(name));
        var base = pos(x, z);
        var master = (IMultiblockBE<?>) form(t, base);
        if (!name.equals("alloy_smelter")) {
            var port = t.getStructure(level).stream().map(s -> base.offset(s.pos()))
                    .filter(p -> level.getCapability(Capabilities.EnergyStorage.BLOCK, p, UP) != null)
                    .findFirst().orElseThrow(() -> new IllegalStateException("FE " + name));
            power(port, UP);
        }
        return master.getHelper().getState();
    }

    static void fill(MachineBlockEntity m, String name, int amount) {
        require(m.fluidPort("input").fill(fluid(name, amount), EXECUTE) == amount, name);
    }

    // Keep the sides and port faces accessible for walking, targeting and trying connections.
    private static MachineBlockEntity station(IndustrialMultiblock t, int x, int z, String name, String product,
                                              Object... spares) {
        var layout = PREVIEW ? WORKSHOP_TEMPLATES.stream().filter(w -> w.kind()==t.kind()
                && w.corrosionResistant()==t.corrosionResistant()).findFirst().orElseThrow() : t;
        int half = layout.getSize(level).getX() / 2;
        var m = ia(layout, x - half, z, false, true);
        title(x, 5, z + 1, z == -2 ? "aqua" : "gold", name);
        bin(x - half - 1, z + 4, name + "|" + product + (PREVIEW ? "|机身拉杆开停" : "|黄色拉杆开停") + "|桶内有备料", spares);
        return m;
    }

    private static void workshop() {
        floor(17, -20, 12);
        var compressor = station(COMPRESSOR, -10, -2, "01 工业压缩机", "空气与常温氨",
                bucket("air"), bucket("ammonia"), "ie:fluid_pipe*16");
        fill(compressor, "air", 8000);
        require(compressor.coolantTank().fill(fluid("ammonia", 4000), EXECUTE) == 4000, "compressor charge");

        var loom = station(LOOM, 0, -2, "02 工业编织机", "航空复合布",
                "polyethylene_yarn*32 glass_fiber*16 wire_aerospace_alloy*16 ie:wire_steel*32 ie:conveyor_basic*8");
        loom.inventory().setStackInSlot(0, item("polyethylene_yarn*32"));
        loom.inventory().setStackInSlot(1, item("glass_fiber*16"));
        loom.inventory().setStackInSlot(2, item("wire_aerospace_alloy*16"));

        var exchanger = station(HEAT_EXCHANGER, 10, -2, "03 热交换机", "氮与深冷氨",
                bucket("nitrogen"), "ie:fluid_pipe*16 reinforced_coated_bucket");
        fill(exchanger, "nitrogen", 8000);
        require(exchanger.coolantTank().fill(TemperatureTier.apply(fluid("ammonia", 8000),
                TemperatureTier.CRYOGENIC), EXECUTE) == 8000, "exchanger charge");

        var pe = station(REACTOR_PE, -10, -14, "04 PE 反应釜", "复合制冷剂",
                bucket("ammonia"), bucket("argon"), "ie:fluid_pipe*16");
        fill(pe, "ammonia", 6500);
        fill(pe, "argon", 1300);
        var spinner = station(SPINNER, 0, -14, "05 纺丝机", "聚乙烯长丝卷",
                bucket("molten_polyethylene"), "ie:conveyor_basic*8");
        fill(spinner, "molten_polyethylene", 8000);
        var ptfe = station(REACTOR_PTFE, 10, -14, "06 PTFE 反应釜", "四氧化二氮",
                bucket("nitrogen_dioxide"), "ie:fluid_pipe*16");
        fill(ptfe, "nitrogen_dioxide", 8000);
    }

    private static void textiles() {
        // Upper pipe branches north for hydrogen. The ammonia reactor discharges south.
        var reform = ia(REACTOR_PE, -7, -5, false, true);
        var ammonia = ia(REACTOR_PE, -3, -9, false, false);
        var dope = ia(REACTOR_PTFE, -3, -5, false, false);
        ia(SPINNER, 0, -5, true, false);
        ia(LOOM, 3, -5, true, false);
        require(ammonia.moveOutlet(SOUTH), "ammonia outlet");
        var split = pos(-4, -4).above(2);
        put(split, ie("fluid_sorter"));
        var router = (FluidSorterBlockEntity) level.getBlockEntity(split);
        router.filters[NORTH.ordinal()][0] = fluid("immersivetechnology:hydrogen", 1000);
        router.filters[EAST.ordinal()][0] = fluid("mixed_aromatics", 1000);
        router.setChanged();
        for (int i = 1; i <= 4; i++) put(split.north(i), ie("fluid_pipe"));
        put(split.offset(2, 0, -2), ie("fluid_pipe"));
        reform.inventory().setStackInSlot(3, item("chromium_catalyst"));
        ammonia.inventory().setStackInSlot(3, item("iron_catalyst"));
        fill(reform, "immersivepetroleum:naphtha", 4000);
        fill(ammonia, "nitrogen", 400);
        fill(dope, "immersivetechnology:sulfuric_acid", 800);
        title(0, 4.9, -4, "gold", "01   芳纶试产线   /   左侧拉杆启动");
        label(pos(-7, -2), "①  石脑油", "拉右侧拉杆", "氢气向后分流", "混合芳烃向右");
        label(pos(-2, -2), "②  PTFE 釜", "背后送入氨", "已预装硫酸", "原液向右送");
        label(pos(1, -2), "③  湿法纺丝", "每 250 mB", "产两束纤维", "自动送入右侧");
        label(pos(5, -2), "④  工业编织", "两束织一匹", "本轮共 16 匹", "取出槽在右");
        bin(8, -2, "芳纶线补料|原液用涂层桶", bucket("immersivepetroleum:naphtha"),
                bucket("nitrogen"), bucket("immersivetechnology:sulfuric_acid"), bucket("mixed_aromatics"),
                bucket("aramid_spinning_dope"), "aramid_fiber*16 aramid_fabric*8 reinforced_coated_bucket");

        var pe = ia(SPINNER, -9, -17, false, true);
        var composite = ia(LOOM, -6, -17, false, false);
        fill(pe, "molten_polyethylene", 2000);
        composite.inventory().setStackInSlot(0, item("glass_fiber*4"));
        composite.inventory().setStackInSlot(1, item("wire_aerospace_alloy*4"));
        bin(-6, -14, "② 聚乙烯线|纱线加玻纤|加合金细丝|织航空复合布",
                bucket("molten_polyethylene"), "glass_fiber*16 wire_aerospace_alloy*16 polyethylene_yarn*32 aerospace_fabric*8");
        var hemp = ia(LOOM, 1, -17, false, true);
        hemp.inventory().setStackInSlot(0, item("ie:hemp_fiber*36"));
        var assembler = (AssemblerLogic.State) engineering("assembler", 6, -19);
        var sail = assembler.patterns[0];
        for (int slot : new int[]{1, 2, 3, 4, 5, 7}) sail.inv.set(slot, item("ie:hemp_fabric"));
        sail.recalculateOutput(level);
        require(sail.inv.get(9).is(item("ie:windmill_sail").getItem()), "sail");
        for (int i = 0; i < 2; i++)
            level.setBlockAndUpdate(pos(6 + i, -16).above(), HOPPER.defaultBlockState()
                    .setValue(HopperBlock.FACING, i == 0 ? EAST : NORTH));
        bin(5, -14, "③ 大麻织布|漏斗送装配机|六布成一帆|右后方取帆", "ie:hemp_fiber*36 ie:hemp_fabric*6 ie:windmill_sail");
        var steel = ia(LOOM, 12, -17, false, true);
        steel.inventory().setStackInSlot(0, item("ie:wire_steel*16"));
        bin(12, -14, "④ 钢丝编织|按原料自动选|完工才扣料|网做梯和风口",
                "ie:wire_steel*32 ie:metal_ladder_none*16 steel_mesh*8 gasket*16 glass_fiber*16 ie:hemp_fiber*36");
        put(pos(16, -14), CRAFTING_TABLE);
        title(0, 4.9, -17, "aqua", "02   复合布    /    坚韧布与帆    /    钢丝网");
        ia(SPINNER, 19, -17, false, true);
        ia(LOOM, 22, -17, false, true);
        label(pos(22, -14), "空机试配方", "默认自动", "放原料试织", "红石开停");
    }

    private static void pressing() {
        for (int i = 0; i < 2; i++) {
            int x = -27 + 7 * i;
            var state = (MetalPressLogic.State) engineering("metal_press", x, -4);
            state.mold = item(i == 0 ? "mold_seal" : "ie:mold_wire");
            put(pos(x + 3, -4).above(), BARREL);
            label(pos(x + 1, -2), i == 0 ? "密封环模具" : "线缆模具", i == 0 ? "投入塑料板" : "钢或合金锭",
                    "左端丢物品", "右端木桶收");
        }
        var forge = (AssemblerLogic.State) engineering("assembler", -17, -8);
        var pattern = forge.patterns[0];
        pattern.inv.set(0, item("ie:hammer"));
        pattern.inv.set(1, item("ingot_aerospace_alloy"));
        pattern.recalculateOutput(level);
        require(pattern.inv.get(9).is(PLATE_AEROSPACE_ALLOY.get()), "hammer recipe");
        var bench = pos(-26, -8);
        builder.moveTo(-25.5, EARTH, -9.5, 0, 20);
        builder.setItemInHand(InteractionHand.MAIN_HAND, item("ie:workbench"));
        builder.getMainHandItem().useOn(new UseOnContext(builder, InteractionHand.MAIN_HAND,
                new BlockHitResult(bench.getBottomCenter(), UP, bench.below(), false)));
        require(level.getBlockEntity(bench) instanceof blusunrize.immersiveengineering.common.blocks.wooden.ModWorkbenchBlockEntity table
                && table.master() == table && level.getBlockState(bench.west()).is(ie("workbench")), "engineer workbench");
        label(bench.south(), "模具蓝图", "放入工程师台");
        var blueprint = item("ie:blueprint");
        blueprint.set(IEApiDataComponents.BLUEPRINT_TYPE, "molds");
        bin(-27, 0, "模具蓝图|后方工程师台|三钢板加剪钳", blueprint,
                "ie:workbench ie:wirecutter ie:plate_steel*24 mold_seal ie:mold_wire ie:mold_plate ie:hammer");
        bin(-23, 0, "两种密封件|每板压三件|手工四板八件",
                "plate_engineering_plastic*32 plate_ptfe*32 gasket*8 chemical_resistant_seal*8");
        bin(-19, 0, "线材与板材|锤加航空锭|右后装配机|已设好样板",
                "ingot_aerospace_alloy*32 ie:ingot_steel*32 ie:hammer ie:hammer ie:wire_steel*8 wire_aerospace_alloy*8");
        put(pos(-21, 0), CRAFTING_TABLE);
        put(pos(-17, 0), CRAFTING_TABLE);
        title(-21, 4.5, -4, "aqua", "03   冲压   /   拉丝   /   锤板");
    }

    private static void chemistry() {
        String[] metal = {"iron", "copper", "nickel", "chromium"};
        String[] label = {"铁 · 合氨", "铜 · 甲醇", "镍 · 加氢", "铬 · 氧化"};
        String hydrogen = "immersivetechnology:hydrogen";
        for (int i = 0; i < 4; ++i) {
            int x = 11 + 5 * i;
            var m = ia(i < 2 ? REACTOR_PE : REACTOR_PTFE, x, -6, false, true);
            m.inventory().setStackInSlot(3, item(metal[i] + "_catalyst"));
            fill(m, new String[]{"nitrogen", "carbon_monoxide", "nitrosodimethylamine", "ammonia"}[i], i == 3 ? 1600 : 400);
            fill(m, i == 3 ? "oxygen" : hydrogen, i == 3 ? 2000 : i == 0 ? 1200 : 800);
            label(pos(x, -3), label[i], "右侧开机", "已装催化剂", "四批原料");
        }
        var prep = ia(REACTOR_PE, 11, 5, false, true);
        fill(prep, "minecraft:water", 4000);
        prep.inventory().setStackInSlot(0, item("ie:dust_iron*4"));
        prep.inventory().setStackInSlot(1, item("mc:clay_ball*4"));
        engineering("alloy_smelter", 16, 6);
        bin(14, 8, "前驱体制备|粉末加黏土球|镍配铝粉|每份水250",
                "ie:dust_iron*8 ie:dust_copper*8 ie:dust_nickel*8 ie:dust_aluminum*8 it:dust_chromium*8 mc:clay_ball*24 mc:water_bucket");
        bin(19, 8, "合金窑活化|前驱体加砖|上方四釜试用",
                "mc:brick*32 mc:coal*32 iron_catalyst_precursor*4 copper_catalyst_precursor*4 nickel_catalyst_precursor*4 chromium_catalyst_precursor*4",
                "iron_catalyst copper_catalyst nickel_catalyst chromium_catalyst");
        title(19, 4.9, -6, "yellow", "04   铁   /   铜   /   镍   /   铬");
        compressor(-28, -17);
        var exchanger = ia(HEAT_EXCHANGER, -22, -17, false, true);
        exchanger.inputTank(0).fill(TemperatureTier.apply(fluid("air", 2000), TemperatureTier.CRYOGENIC), EXECUTE);
        exchanger.coolantTank().fill(TemperatureTier.apply(fluid("ammonia", 1000), TemperatureTier.CRYOGENIC), EXECUTE);
        label(pos(-23, -14), "主世界进气", "左边压缩机", "右边换热器", "已装深冷气");
        pool(-13, -16);
        label(pos(-13, -13), "主世界水池", "对角两桶水", "试连续取水", "和月面对照");
        title(-20, 4.7, -17, "aqua", "05   进气与水源对照");
    }

    private static void compressor(int x, int z) {
        var m = ia(COMPRESSOR, x, z, false, true);
        require(m.coolantTank().fill(fluid("compound_refrigerant", 1000), EXECUTE) == 1000, "refrigerant");
        m.button(MachineMenu.INTAKE);
        require(m.ambientIntake() == (y == EARTH), "intake");
    }

    private static void pool(int x, int z) {
        var p = pos(x, z);
        for (int dx = -1; dx <= 2; dx++) for (int dz = -1; dz <= 2; dz++)
            if (dx == -1 || dx == 2 || dz == -1 || dz == 2) put(p.offset(dx, 0, dz), GLASS);
        put(p, WATER);
        put(p.south().east(), WATER);
    }

    private static ItemStack suit(int amount) {
        var stack = item("space_suit");
        require(new OxygenTankItem.Handler(stack).fill(fluid("oxygen", amount), EXECUTE) == amount, "chestplate");
        return stack;
    }

    static void supplies(int x, int z) {
        bin(x, z, "航天服四件|胸甲满氧|另有低氧胸甲|空瓶用于合成",
                "space_helmet", suit(1000), "space_leggings space_boots", OxygenTankItem.full(),
                suit(120), "space_suit oxygen_tank", OxygenTankItem.full(), "ie:hammer mc:diamond_pickaxe mc:bucket*8 mc:cooked_beef*32");
    }

    private static void depot() {
        title(0, 3.2, 5, "white", "IA    /    0.2    月面与工业试验场");
        button(0, 6, LIGHT_BLUE_CONCRETE, LUNA, "按下方按钮", "直达月球舱内", "舱内切生存", "舱外可返回");
        bin(-2, 6, "起点  α1–7|前方芳纶线|左冲压右催化|后排织布对照",
                "ie:manual ie:hammer mc:diamond_pickaxe mc:bucket*8 reinforced_coated_bucket ie:wirecutter ie:voltmeter");
        supplies(2, 6);
        label(pos(-4, 6), "黄色底座", "拉杆开机", "右击开面板", "JEI 按 R 或 U");
        label(pos(4, 6), "右方部件箱", "手持胸甲充氧", "穿着时空双手", "潜行点氧罐");
        oxygen(pos(5, 6));
        bin(7, 6, "部件装配|框架和气闸|风机和储罐", "ie:sheetmetal_steel*32 ie:component_steel*24 ie:coil_lv*8 mc:redstone*32",
                "sheetmetal_aerospace_alloy*32 ingot_aerospace_alloy*32 reinforced_aviation_glass*16 glass_fiber*32 gasket*32",
                "steel_mesh*16 steel_impeller*8 sealed_vent*8 tank_shell*8 aviation_frame*16");
        bin(9, 6, "衣料两种|内衬护板面罩|用原始空瓶", "ip:bitumen*16 glass_fiber*32 plate_ptfe*32 chemical_resistant_seal*32",
                "ingot_titanium*16 plate_aerospace_alloy*32 reinforced_aviation_glass*8 aramid_fabric*8 aerospace_fabric*8",
                "insulating_liner*16 suit_liner*8 composite_plating*12 sealed_visor*2 oxygen_tank oxygen_tank");
        bin(7, 10, "芳纶传送带|红石加铁锭|也可用皮革", "aramid_fabric*16 mc:iron_ingot*32 mc:redstone*32 mc:leather*32");
        for (int x : new int[]{6, 8}) put(pos(x, 6), CRAFTING_TABLE);
        var all = IAContent.ITEMS.getEntries().stream().sorted(Comparator.comparing(e -> e.getId().getPath()))
                .map(e -> new ItemStack(e.get(), Math.min(16, e.get().getDefaultMaxStackSize()))).toList();
        for (int i = 0; i < all.size(); i += 24)
            bin(-6 - i / 24 * 2, 6, "全物品样本|" + (i + 1) + " 至 " + Math.min(i + 24, all.size()),
                    all.subList(i, Math.min(i + 24, all.size())).toArray());
        bin(-12, 6, "全流体样本|强化涂层桶|含水对照", filledBuckets().toArray());
        bin(-14, 6, "放置与收集|两种新液体|前方凹槽试放",
                "mc:bucket*8 plastic_bucket reinforced_coated_bucket", bucket("mixed_aromatics"), bucket("aramid_spinning_dope"));
        for (int x : new int[]{-17, -20}) {
            put(pos(x, 6).below(2), WHITE_CONCRETE);
            put(pos(x, 6).below(), AIR);
        }
        label(pos(-17, 7), "混合芳烃", "三种桶均可");
        label(pos(-20, 7), "芳纶原液", "用强化涂层桶");
        ImmersiveAeronautics.LOGGER.info("IA_LAB samples={} buckets={}", all.size(), filledBuckets().size());
    }

    private static void oxygen(BlockPos p) {
        put(p, machineBlock(MachineKind.TANK));
        var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, p, EAST);
        require(tank != null && tank.fill(fluid("oxygen", 12000), EXECUTE) == 12000, "oxygen tank");
    }

    private static void habitat() {
        if (LUNAR) floor(25, -18, 14);
        else floor(15, -14, 11);
        for (int x = -4; x <= 4; ++x) for (int z = -8; z <= 0; ++z) for (int h = -1; h <= 3; h++) {
            boolean wall = Math.abs(x) == 4 || z == -8 || z == 0;
            if (!wall && h > -1 && h < 3) continue;
            boolean window = h == 3 && Math.abs(x) < 3 && z < -1 && z > -7
                    || h == 1 && (Math.abs(x) == 4 && z < -1 && z > -7 || z == 0 && Math.abs(x) == 2);
            put(pos(x, z).above(h), window ? REINFORCED_AVIATION_GLASS.get() : CABIN_WALL.get());
        }
        for (int x : new int[]{-3, 3}) {
            for (int z : new int[]{-2, -7}) {
                put(pos(x, z).below(), REINFORCED_AVIATION_GLASS.get());
                put(pos(x, z).below(2), SEA_LANTERN);
            }
            put(pos(x, 1), SHEETMETAL_AEROSPACE_ALLOY.get());
            put(pos(x, 1).above(), CYAN_CONCRETE);
            put(pos(x, 1).above(2), SEA_LANTERN);
        }
        for (int x = -2; x <= 2; ++x) put(pos(x, 1).above(2), SHEETMETAL_AEROSPACE_ALLOY.get());
        var fan = pos(-1, -8);
        var state = BLOWER.get().defaultBlockState().setValue(BlowerBlock.FACING, SOUTH);
        level.setBlockAndUpdate(fan, state);
        BLOWER.get().setPlacedBy(level, fan, state, builder, item("blower"));
        oxygen(fan.north());
        put(fan.below(), AIR);
        power(fan, DOWN);
        var door = pos(0, 0);
        var lower = AIRLOCK_DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, SOUTH);
        level.setBlockAndUpdate(door, lower);
        AIRLOCK_DOOR.get().setPlacedBy(level, door, lower, builder, item("airlock_door"));
        level.setBlockAndUpdate(door.south(), LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
        supplies(-3, -6);
        bin(3, -6, "风机试验|空手读数|工程锤换向|拆窗测漏气",
                "ie:hammer blower airlock_door reinforced_aviation_glass*16 cabin_wall*32 insulated_tank ie:fluid_pipe*8 ie:capacitor_creative",
                bucket("oxygen"), bucket("oxygen"));
        oxygen(pos(3, -4));
        button(-2, -4, LIME_CONCRETE, "gamemode survival @p[distance=..6]", "生存模式", "看供氧提示", "穿齐再出舱", "物品保留");
        button(1, -4, ORANGE_CONCRETE, "gamemode creative @p[distance=..6]", "创造模式", "免耗氧", "右方罐充氧");
        title(0, 4.3, 0, "aqua", "06   月面站   /   气闸开门仍密封");
        button(0, 7, LIGHT_BLUE_CONCRETE, HOME, "返回主世界", "工业区起点");
        button(-4, 7, ORANGE_CONCRETE, "gamemode creative @p[distance=..6]", "恢复创造", "免耗氧");
        bin(3, 7, "舱外备件|拆窗或拆门|可恢复密封", "airlock_door blower cabin_wall*32 reinforced_aviation_glass*16 ie:hammer",
                OxygenTankItem.full(), "mc:diamond_pickaxe mc:bucket*8");
        if (LUNAR) return;
        compressor(-13, -7);
        bin(-11, -2, "月面压缩机|环境进气禁用|左接口补气", bucket("air"), bucket("air"), bucket("air"));
        engineering("squeezer", 8, -7);
        bin(9, -2, "压榨机取水|每块一桶|或冰加空桶", "water_ice*16 mc:bucket*8 mc:diamond_pickaxe");
        put(pos(10, -2), CRAFTING_TABLE);
        pool(8, 4);
        label(pos(8, 7), "月面水池", "对角两桶水", "禁止再生", "生存拿桶试");
        for (int x = -12; x < -8; ++x) for (int z = 4; z < 7; ++z) put(pos(x, z), WATER_ICE.get());
        label(pos(-10, 7), "水冰样品", "用镐采集", "右边找原生矿");
        // Locate a real deposit outside the platform using generator height queries.
        var source = level.getChunkSource();
        outer: for (int z = 15; z < 150; z += 2) for (int x = -45; x <= 45; x += 2) {
            var column = source.getGenerator().getBaseColumn(x, z, level, source.randomState());
            int h = source.getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, source.randomState());
            if (!column.getBlock(h - 2).is(WATER_ICE.get())) continue;
            ice = new BlockPos(x, h - 1, z);
            if (level.getBlockState(ice).is(WATER_ICE.get())) break outer;
        }
        require(ice != null && level.getBlockState(ice).is(WATER_ICE.get()), "natural ice");
        button(-7, 7, CYAN_CONCRETE, "tp @p[distance=..6] " + (ice.getX() + .5) + " " + (ice.getY() + 1)
                + " " + (ice.getZ() + .5) + " 180 38", "原生水冰矿", "穿好航天服", "矿点可回舱");
        var back = ice.north(3);
        put(back, SMOOTH_STONE);
        put(back.north(), SMOOTH_STONE);
        int oldY = y;
        y = back.getY() + 1;
        button(back.getX(), back.getZ(), LIGHT_BLUE_CONCRETE, LUNA, "返回气密舱");
        y = oldY;
    }

    @SubscribeEvent
    public static void check(ServerTickEvent.Post event) {
        if (world == null || ++ticks != 260) return;
        var server = event.getServer();
        var moon = server.getLevel(LunarRoutes.MOON);
        var earth = server.overworld();
        if (LUNAR) {
            require(ready.size() == 10, "eight vats, settler and reactor");
            require(HabitatAir.get(moon).oxygenAt(pos(0, -3).above()) > 0, "no air");
            LunarLab.verify(earth, moon);
        } else if (WORKSHOP) {
            require(ready.size() == 6, "six stations");
        } else {
            require(earth.getBlockState(new BlockPos(-26, EARTH, -8)).is(ie("workbench")), "bench");
            int gas = HabitatAir.get(moon).oxygenAt(pos(0, -3).above());
            ImmersiveAeronautics.LOGGER.info("IA_LAB gas={} ice={} staged={}", gas, ice, ready.size());
            require(gas > 0, "no air");
            require(moon.getBlockState(pos(0, 0).above()).is(AIRLOCK_DOOR.get()), "upper door");
            require(!moon.getFluidState(pos(9, 4)).isSource(), "lunar pool");
            require(earth.getFluidState(new BlockPos(-12, EARTH, -16)).isSource(), "earth pool");
        }
        for (var m : ready) {
            require(m.isFormed() && !m.isRunning() && m.energyPort().getEnergyStored() > 0, m.getBlockPos());
        }
        for (var l : WORKSHOP ? List.of(earth) : List.of(moon, earth))
            for (long id : l.getForcedChunks().toLongArray()) {
                var chunk = new net.minecraft.world.level.ChunkPos(id);
                l.setChunkForced(chunk.x, chunk.z, false);
            }
        server.saveEverything(false, true, true);
        verified = true;
        server.halt(false);
    }

    @SubscribeEvent
    public static void finish(ServerStoppedEvent event) throws IOException {
        if (!verified) return;
        var file = world.resolve("level.dat");
        var root = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        var data = root.getCompound("Data");
        data.putString("LevelName", LUNAR ? "沉浸航空 0.3  |  地月联合试验场" : PREVIEW ? "沉浸航空  |  六机改良版 · 供料与控制" :
                WORKSHOP ? "沉浸航空  |  六机试验场  α8" : "沉浸航空 0.2  |  月面与工业试验场  α1–8");
        data.putBoolean("allowCommands", true);
        if (LUNAR) visitor.putFloat("Health", 20F);
        data.put("Player", visitor);
        NbtIo.writeCompressed(root, file);
        ImmersiveAeronautics.LOGGER.info("IA_LAB_READY {}", world);
    }
}
