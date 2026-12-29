package com.immersiveaeronautics.flight;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.item.OxygenTankItem;
import com.immersiveaeronautics.item.SpaceGearItem;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IADataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class Milestones {
    private static final String NIGHT = "IA_LastMoonNightTick";
    private Milestones() {}

    public static void award(ServerPlayer player, String id) {
        award(player, id, "done");
    }

    private static void award(ServerPlayer player, String id, String criterion) {
        if (player.isSpectator() || player instanceof FakePlayer) return;
        var target = player.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, id));
        if (target == null) return;
        var progress = player.getAdvancements().getOrStartProgress(target).getCriterion(criterion);
        if (progress != null && !progress.isDone()) player.getAdvancements().award(target, criterion);
    }

    public static void witness(ServerLevel level, BlockPos pos, String id) {
        for (var player : level.players())
            if (pos.closerToCenterThan(player.position(), 16)) award(player, id);
    }

    /** Track every lunar tick from sunset through sunrise, across ordinary world saves. */
    public static boolean survivedNight(CompoundTag data, long now, boolean eligible) {
        if (!eligible) {
            if (data.contains(NIGHT)) data.remove(NIGHT);
            return false;
        }
        int phase = Math.floorMod(now, LunarSun.PERIOD);
        if (phase == LunarSun.HALF_CYCLE) {
            data.putLong(NIGHT, now);
        } else if (data.contains(NIGHT)) {
            boolean continuous = data.getLong(NIGHT) == now - 1;
            if (!continuous || phase == 0) data.remove(NIGHT);
            else data.putLong(NIGHT, now);
            return continuous && phase == 0;
        }
        return false;
    }

    static void tick(ServerPlayer player) {
        if (player instanceof FakePlayer) return;
        boolean eligible = player.level().dimension() == LunarRoutes.MOON
                && player.isAlive() && !player.isSpectator() && !player.isCreative();
        if (survivedNight(player.getPersistentData(), player.level().getGameTime(), eligible))
            award(player, "night");
        if (player.isSpectator() || !player.isAlive() || player.tickCount % 20 != 0) return;
        if (SpaceGearItem.sealed(player) && OxygenTankItem.reserve(player) > 0) award(player, "suit");
        for (var stack : player.getInventory().items) {
            if (!stack.is(IAContent.RARE_EARTH_METAL.get())) continue;
            var composition = stack.get(IADataComponents.RARE_EARTHS);
            if (composition != null)
                for (var element : composition.ppm().keySet()) award(player, "collection", element.getSerializedName());
        }
    }

    static void outside(ServerPlayer player, boolean supplied) {
        if (player.tickCount % 10 != 0) return;
        if (supplied && player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) award(player, "habitat");
        if (!player.onGround() || player.isPassenger()) return;
        var ground = player.getBlockStateOn();
        if (ground.is(IAContent.REGOLITH.get()) || ground.is(IAContent.LUNAR_DUST.get())
                || ground.is(IAContent.MARE_BASALT.get()) || ground.is(IAContent.ANORTHOSITE.get())
                || ground.is(IAContent.WATER_ICE.get())) award(player, "footprint");
    }
}
