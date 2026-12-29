package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.fluid.PortableBucket;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IADataComponents;
import com.immersiveaeronautics.registry.IAFluids;
import com.mojang.math.Transformation;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.SimpleModelState;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Use the game's current bucket sprites, including resource pack replacements. */
@EventBusSubscriber(modid = ImmersiveAeronautics.MOD_ID, value = Dist.CLIENT)
public final class IABucketClient {
    private IABucketClient() {}

    @SubscribeEvent
    public static void bucketModel(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        var empty = sprite(event, "minecraft:item/bucket");
        var full = sprite(event, "minecraft:item/water_bucket");
        var white = sprite(event, "neoforge:white");
        var template = models.get(ModelResourceLocation.vanilla("water_bucket", "inventory"));
        var water = filled(template, empty, full, white, true, false);
        var liquid = filled(template, empty, full, white, false, false);
        var gas = filled(template, empty, full, white, false, true);
        for (var id : List.of(ModelResourceLocation.vanilla("bucket", "inventory"),
                ModelResourceLocation.inventory(IAContent.PLASTIC_BUCKET.getId()),
                ModelResourceLocation.inventory(IAContent.COATED_BUCKET.getId()))) {
            models.computeIfPresent(id, (key, original) -> new BakedModelWrapper<BakedModel>(original) {
                private final ItemOverrides contents = new ItemOverrides() {
                    @Override public BakedModel resolve(BakedModel model, ItemStack stack,
                            net.minecraft.client.multiplayer.ClientLevel level, net.minecraft.world.entity.LivingEntity user, int seed) {
                        var fluid = PortableBucket.contents(stack);
                        if (fluid.isEmpty()) return original.getOverrides().resolve(original, stack, level, user, seed);
                        if (fluid.getFluid() == Fluids.WATER) return water;
                        return IAFluids.isGas(fluid) ? gas : liquid;
                    }
                };
                @Override public ItemOverrides getOverrides() { return contents; }
            });
        }
    }

    private static TextureAtlasSprite sprite(ModelEvent.ModifyBakingResult event, String id) {
        return event.getTextureGetter().apply(ClientHooks.getBlockMaterial(ResourceLocation.parse(id)));
    }

    // The vanilla water bucket is a single sprite. Find its water at bake time, never on a render tick.
    // Layer 0 tints the metal. Other layers carry the brightness of the original water highlights.
    private static int shade(TextureAtlasSprite empty, TextureAtlasSprite full, int x, int y) {
        int pixel = full.getPixelRGBA(0, x, y);
        int base = empty.getPixelRGBA(0, x * empty.contents().width() / full.contents().width(),
                y * empty.contents().height() / full.contents().height());
        int blue = FastColor.ABGR32.blue(pixel);
        if (pixel == base || FastColor.ABGR32.alpha(pixel) == 0 || blue <= FastColor.ABGR32.red(pixel)) return 0;
        return blue;
    }

    private static BakedModel filled(BakedModel template, TextureAtlasSprite empty, TextureAtlasSprite full,
                                     TextureAtlasSprite white, boolean water, boolean flip) {
        // Rotate around X, preserving left/right and mirroring Y on both sides of the item.
        var state = new SimpleModelState(flip
                ? new Transformation(null, new Quaternionf(1, 0, 0, 0), null, null)
                : Transformation.identity());
        var builder = new SimpleBakedModel.Builder(template.useAmbientOcclusion(), template.usesBlockLight(),
                template.isGui3d(), template.getTransforms(), ItemOverrides.EMPTY).particle(full);
        var body = UnbakedGeometryHelper.createUnbakedItemElements(0, full);
        UnbakedGeometryHelper.bakeElements(body, m -> full, state).forEach(builder::addUnculledFace);

        int w = full.contents().width(), h = full.contents().height();
        var surface = new ArrayList<BlockElement>();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; ) {
                int start = x;
                int brightness = shade(empty, full, x++, y);
                if (brightness == 0) continue;
                while (x < w) {
                    int next = shade(empty, full, x, y);
                    if (next == 0 || (!water && next != brightness)) break;
                    x++;
                }
                float left = 16f * start / w, right = 16f * x / w;
                float top = 16f * y / h, bottom = 16f * (y + 1) / h;
                // Slightly above the generated front/back faces to avoid z-fighting.
                int tint = water ? -1 : brightness;
                surface.add(new BlockElement(new Vector3f(left, 16 - bottom, 7.48f),
                        new Vector3f(right, 16 - top, 8.52f), Map.of(
                        Direction.SOUTH, face(tint, left, top, right, bottom),
                        Direction.NORTH, face(tint, right, top, left, bottom)), null, true));
            }
        }
        UnbakedGeometryHelper.bakeElements(surface, m -> water ? full : white, state).forEach(builder::addUnculledFace);
        return builder.build(net.neoforged.neoforge.client.RenderTypeGroup.EMPTY);
    }

    private static BlockElementFace face(int tint, float u, float v, float endU, float endV) {
        return new BlockElementFace(null, tint, "layer1", new BlockFaceUV(new float[]{u, v, endU, endV}, 0));
    }

    private static int bucketColor(ItemStack stack, int layer) {
        if (layer == 0) {
            if (stack.is(IAContent.PLASTIC_BUCKET.get())) return 0xFFFFE6AB;
            if (stack.is(IAContent.COATED_BUCKET.get())) return 0xFF8499AC;
            return -1;
        }
        var contents = stack.get(IADataComponents.BUCKET_CONTENTS.get());
        if (contents == null) return -1;
        // IA fluids use fixed tints. Avoid rebuilding a FluidStack for each highlight.
        var extension = IClientFluidTypeExtensions.of(contents.fluid().value());
        var key = contents.fluid().unwrapKey().orElse(null);
        int color = key != null && key.location().getNamespace().equals(ImmersiveAeronautics.MOD_ID)
                ? extension.getTintColor() : extension.getTintColor(contents.toStack());
        return FastColor.ARGB32.multiply(color, FastColor.ARGB32.color(255, layer, layer, layer));
    }

    @SubscribeEvent
    public static void registerColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> 0xFF978E9D, IAContent.INGOT_NDFEB.get());
        // Reuse the installed IE sprites, including their shading and resource-pack overrides.
        event.register((stack, layer) -> 0xFFCBDFF8, IAContent.INGOT_TITANIUM.get());
        event.register((stack, layer) -> 0xFFA7B3BD, IAContent.INGOT_AEROSPACE_ALLOY.get(), IAContent.PLATE_AEROSPACE_ALLOY.get());
        event.register((stack, layer) -> 0xFFFFCA9C, IAContent.INGOT_HEAT_RESISTANT_ALLOY.get());
        event.register((stack, layer) -> 0xFFFFEBBA, IAContent.PLATE_PLASTIC.get());
        event.register((stack, layer) -> 0xFFE3F8FF, IAContent.PLATE_PTFE.get());
        event.register((stack, layer) -> 0xFF65C9FF, IAContent.DUST_APATITE.get());
        event.register((stack, layer) -> 0xFFB5A1CF, IAContent.RAW_VANADIUM.get(), IAContent.DUST_VANADIUM.get());
        event.register((stack, layer) -> 0xFFC4D6DE, IAContent.DUST_MOLYBDENUM.get());
        event.register(IABucketClient::bucketColor,
                Items.BUCKET, IAContent.PLASTIC_BUCKET.get(), IAContent.COATED_BUCKET.get());
    }
}
