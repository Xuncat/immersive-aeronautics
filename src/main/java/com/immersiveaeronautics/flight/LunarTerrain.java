package com.immersiveaeronautics.flight;

import com.immersiveaeronautics.IAConfig;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.registry.IAContent;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.placement.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/** Dry terrain. Biome boundaries and surface queries share the same continuous height field. */
public final class LunarTerrain extends ChunkGenerator {
    private static final MapCodec<LunarTerrain> CODEC = BiomeSource.CODEC.fieldOf("biome_source")
            .xmap(LunarTerrain::new, LunarTerrain::getBiomeSource);
    private static final ResourceLocation RELIEF = ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID,"relief");
    private static final PlacementModifierType<OreSwitch> ORE = () -> OreSwitch.CODEC;

    static void register(IEventBus bus) {
        var terrain = DeferredRegister.create(Registries.CHUNK_GENERATOR,ImmersiveAeronautics.MOD_ID);
        terrain.register("moon",() -> CODEC);
        terrain.register(bus);
        var biomes = DeferredRegister.create(Registries.BIOME_SOURCE,ImmersiveAeronautics.MOD_ID);
        biomes.register("moon",() -> Regions.CODEC);
        biomes.register(bus);
        var filters = DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE,ImmersiveAeronautics.MOD_ID);
        filters.register("ilmenite_enabled",() -> ORE);
        filters.register(bus);
    }

    private static final class OreSwitch extends PlacementFilter {
        static final MapCodec<OreSwitch> CODEC = MapCodec.unit(new OreSwitch());
        @Override public PlacementModifierType<?> type() { return ORE; }
        @Override protected boolean shouldPlace(PlacementContext c,RandomSource r,BlockPos p) { return IAConfig.ORES.get(); }
    }

    private static final class Regions extends BiomeSource {
        static final MapCodec<Regions> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Biome.CODEC.fieldOf("mare").forGetter(r -> r.mare),
                Biome.CODEC.fieldOf("highland").forGetter(r -> r.highland)).apply(i,Regions::new));
        final Holder<Biome> mare,highland;
        Regions(Holder<Biome> mare,Holder<Biome> highland) { this.mare=mare; this.highland=highland; }
        @Override protected MapCodec<Regions> codec() { return CODEC; }
        @Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return Stream.of(mare,highland); }
        @Override public Holder<Biome> getNoiseBiome(int x,int y,int z,Climate.Sampler sampler) {
            return uplift(x*4,z*4)>.5 ? highland : mare;
        }
    }

    private LunarTerrain(BiomeSource source) { super(source); }
    @Override protected MapCodec<LunarTerrain> codec() { return CODEC; }
    @Override public int getGenDepth() { return 256; }
    @Override public int getMinY() { return 0; }
    @Override public int getSeaLevel() { return 0; }
    @Override public void spawnOriginalMobs(WorldGenRegion region) {}
    @Override public void applyCarvers(WorldGenRegion l,long seed,RandomState r,BiomeManager b,StructureManager m,ChunkAccess c,GenerationStep.Carving step) {}
    @Override public void buildSurface(WorldGenRegion l, StructureManager m, RandomState r, ChunkAccess c) {}
    @Override public void addDebugScreenInfo(List<String> lines,RandomState state,BlockPos pos) {}

    private static double hash(int x,int z,long seed) {
        long n = x*341873128712L + z*132897987541L + seed;
        n = (n ^ n>>>30)*0xbf58476d1ce4e5b9L;
        n = (n ^ n>>>27)*0x94d049bb133111ebL;
        return ((n ^ n>>>31)>>>11)*0x1.0p-53;
    }
    private static double smooth(double t) { return t*t*(3-2*t); }
    private static double noise(int x,int z,int size,long seed) {
        int a=Math.floorDiv(x,size), b=Math.floorDiv(z,size);
        double u=smooth(Math.floorMod(x,size)/(double)size), v=smooth(Math.floorMod(z,size)/(double)size);
        return (1-v)*((1-u)*hash(a,b,seed)+u*hash(a+1,b,seed))
                + v*((1-u)*hash(a,b+1,seed)+u*hash(a+1,b+1,seed));
    }
    private static double uplift(int x,int z) {
        return smooth(Math.clamp((noise(x,z,224,0)-.32)*3,0.,1.));
    }
    private static double crater(int x,int z,int size,long seed,double hills) {
        int a=Math.floorDiv(x,size), b=Math.floorDiv(z,size);
        if (hash(a,b,seed)>.18+.65*hills) return 0;
        double dx=Math.floorMod(x,size)-size*(.4+.2*hash(a,b,seed+1));
        double dz=Math.floorMod(z,size)-size*(.4+.2*hash(a,b,seed+2));
        double radius=size*(.14+.18*hash(a,b,seed+3));
        double d=Math.sqrt(dx*dx+dz*dz)/radius;
        return radius*(.12*Math.max(0,1-Math.abs(d-1)*5)-.29*Math.max(0,1-d*d));
    }
    private record Column(int height,boolean highland,boolean dust,int iceDepth) {
        BlockState block(int y) {
            if (y==0) return Blocks.BEDROCK.defaultBlockState();
            if (y>=height-iceDepth) return IAContent.WATER_ICE.get().defaultBlockState();
            if (y==height-1 && dust) return IAContent.LUNAR_DUST.get().defaultBlockState();
            if (y>=height-4) return IAContent.REGOLITH.get().defaultBlockState();
            return (highland?IAContent.ANORTHOSITE:IAContent.MARE_BASALT).get().defaultBlockState();
        }
    }
    private static Column sample(int x,int z,RandomState random) {
        long seed=random.getOrCreateRandomFactory(RELIEF).at(0,0,0).nextLong();
        double hills=uplift(x,z);
        double h=64+noise(x,z,48,seed)*4+hills*(12+noise(x,z,72,seed+1)*26+noise(x,z,19,seed+2)*8)
                +crater(x,z,96,seed+11,hills)+crater(x,z,32,seed+21,hills);
        // Vary the depth within lowland deposits without changing the landing surface.
        double frost = noise(x,z,12,seed+41) + .15*noise(x,z,4,seed+42) - hills*.55;
        int iceDepth = frost > .99 ? 3 : frost > .94 ? 2 : frost > .89 ? 1 : 0;
        return new Column((int)Math.round(h),hills>.5,noise(x,z,7,seed+3)>.53,iceDepth);
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender,RandomState random,StructureManager m,ChunkAccess chunk) {
        var pos=new BlockPos.MutableBlockPos();
        var ground=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        var surface=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        for (int i=0;i<16;i++) for (int j=0;j<16;j++) {
            int x=chunk.getPos().getBlockX(i),z=chunk.getPos().getBlockZ(j);
            var c=sample(x,z,random);
            for (int y=0;y<c.height;y++) chunk.setBlockState(pos.set(x,y,z),c.block(y),false);
            ground.update(i,c.height-1,j,c.block(c.height-1));
            surface.update(i,c.height-1,j,c.block(c.height-1));
        }
        return CompletableFuture.completedFuture(chunk);
    }
    @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor level,RandomState random) {
        return sample(x,z,random).height;
    }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor level,RandomState random) {
        var c=sample(x,z,random);
        var states=new BlockState[c.height];
        for(int y=0;y<c.height;y++) states[y]=c.block(y);
        return new NoiseColumn(0,states);
    }
}
