package com.immersiveaeronautics.compat;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.client.RecipeCompatibilityToast;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

public final class RecipeCompatibility {
    private static final DeferredRegister<MapCodec<? extends ICondition>> CONDITIONS =
            DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, ImmersiveAeronautics.MOD_ID);

    // A failed reload never replaces the active recipe manager or its report.
    private static final Map<ICondition.IContext, Set<ResourceLocation>> BY_CONTEXT = new WeakHashMap<>();
    private static final Map<RecipeManager, Set<ResourceLocation>> BY_MANAGER = new WeakHashMap<>();

    private RecipeCompatibility() {}

    public static void register(IEventBus bus) {
        CONDITIONS.register("recipe_requirements", () -> Requirements.CODEC);
        CONDITIONS.register(bus);
        bus.addListener(RecipeCompatibility::registerPayload);
        NeoForge.EVENT_BUS.addListener(RecipeCompatibility::beginReload);
        NeoForge.EVENT_BUS.addListener(RecipeCompatibility::syncWarnings);
    }

    private static synchronized void beginReload(AddReloadListenerEvent event) {
        Set<ResourceLocation> skipped = new LinkedHashSet<>();
        BY_CONTEXT.put(event.getConditionContext(), skipped);
        BY_MANAGER.put(event.getServerResources().getRecipeManager(), skipped);
    }

    private static synchronized void report(ICondition.IContext context, ResourceLocation recipe, List<Material> missing) {
        Set<ResourceLocation> skipped = BY_CONTEXT.get(context);
        if (skipped != null) skipped.add(recipe);
        ImmersiveAeronautics.LOGGER.warn("Recipe {} skipped: missing or empty {}. Installed dependencies: {}",
                recipe, missing.stream().map(Material::description).toList(), RequiredApis.installedVersions());
    }

    private static synchronized int skippedCount(RecipeManager manager) {
        return BY_MANAGER.getOrDefault(manager, Set.of()).size();
    }

    private static void syncWarnings(OnDatapackSyncEvent event) {
        var manager=event.getPlayerList().getServer().getRecipeManager();
        var unavailable=manager.getAllRecipesFor(com.immersiveaeronautics.registry.IARecipes.TYPE.get()).stream()
                .filter(h->switch(h.value().machine()){
                    case "industrial_loom","spinning_machine" -> !h.value().textileAvailable();
                    default -> false;
                }).toList();
        for(var h:unavailable)ImmersiveAeronautics.LOGGER.warn(
                "Textile recipe {} unavailable. Check empty tags, missing ingredients or output stack size: {}",h.id(),h.value());
        int count = skippedCount(manager)+unavailable.size();
        event.getRelevantPlayers().filter(player -> player.connection.hasChannel(Warning.TYPE))
                .forEach(player -> PacketDistributor.sendToPlayer(player, new Warning(count)));
    }

    private static void registerPayload(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Warning.TYPE, Warning.CODEC,
                (message, context) -> RecipeCompatibilityToast.receive(message.count()));
    }

    private record Warning(int count) implements CustomPacketPayload {
        private static final Type<Warning> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "recipe_compatibility"));
        private static final StreamCodec<ByteBuf, Warning> CODEC =
                ByteBufCodecs.VAR_INT.map(Warning::new, Warning::count);

        @Override
        public Type<Warning> type() {
            return TYPE;
        }
    }

    private record Requirements(ResourceLocation recipe, List<Material> materials) implements ICondition {
        private static final MapCodec<Requirements> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("recipe").forGetter(Requirements::recipe),
                Material.CODEC.listOf().fieldOf("materials").forGetter(Requirements::materials)
        ).apply(instance, Requirements::new));

        @Override
        public boolean test(IContext context) {
            List<Material> missing = materials.stream().filter(material -> !material.available(context)).toList();
            if (missing.isEmpty()) return true;
            report(context, recipe, missing);
            return false;
        }

        @Override
        public MapCodec<? extends ICondition> codec() {
            return CODEC;
        }
    }

    private record Material(Kind kind, ResourceLocation id) {
        private static final Codec<Material> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                StringRepresentable.fromEnum(Kind::values).fieldOf("kind").forGetter(Material::kind),
                ResourceLocation.CODEC.fieldOf("value").forGetter(Material::id)
        ).apply(instance, Material::new));

        private boolean available(ICondition.IContext context) {
            return switch (kind) {
                case ITEM -> BuiltInRegistries.ITEM.containsKey(id);
                case FLUID -> BuiltInRegistries.FLUID.containsKey(id);
                case ITEM_TAG -> !context.getTag(TagKey.create(Registries.ITEM, id)).isEmpty();
                case FLUID_TAG -> !context.getTag(TagKey.create(Registries.FLUID, id)).isEmpty();
                case SERIALIZER -> BuiltInRegistries.RECIPE_SERIALIZER.containsKey(id);
            };
        }

        private String description() {
            return kind.getSerializedName() + " " + id;
        }
    }

    private enum Kind implements StringRepresentable {
        ITEM, FLUID, ITEM_TAG, FLUID_TAG, SERIALIZER;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }
}
