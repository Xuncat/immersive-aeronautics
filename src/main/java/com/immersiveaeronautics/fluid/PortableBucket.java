package com.immersiveaeronautics.fluid;

import net.minecraft.core.component.DataComponents;
import com.immersiveaeronautics.registry.IADataComponents;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

/** A single container per material. Vanilla empty buckets retain their normal behaviour and recipes. */
public final class PortableBucket extends Item {
    public PortableBucket(Properties properties) { super(properties.stacksTo(1)); }

    public static ItemStack withContents(ItemStack bucket, FluidStack fluid) {
        ItemStack result = bucket.copyWithCount(1);
        if (result.is(Items.WATER_BUCKET)) result = result.transmuteCopy(Items.BUCKET);
        if (fluid.isEmpty()) {
            result.remove(IADataComponents.BUCKET_CONTENTS.get());
            if (result.is(Items.BUCKET)) {
                result.set(DataComponents.MAX_STACK_SIZE,Items.BUCKET.getDefaultMaxStackSize());
                result.set(DataComponents.ITEM_NAME,Items.BUCKET.getDefaultInstance().get(DataComponents.ITEM_NAME));
            }
        } else {
            if (result.is(Items.BUCKET)
                    && fluid.getFluid() == Fluids.WATER && fluid.getAmount() == BucketRules.CAPACITY
                    && fluid.getComponentsPatch().isEmpty()) {
                result.remove(IADataComponents.BUCKET_CONTENTS.get());
                result.set(DataComponents.ITEM_NAME,Items.WATER_BUCKET.getDefaultInstance().get(DataComponents.ITEM_NAME));
                return result.transmuteCopy(Items.WATER_BUCKET);
            }
            if (result.is(Items.BUCKET)) {
                result.set(DataComponents.MAX_STACK_SIZE,1);
                result.set(DataComponents.ITEM_NAME,Component.translatable("item.immersive_aeronautics.iron_contents",fluid.getHoverName()));
            }
            result.set(IADataComponents.BUCKET_CONTENTS.get(), BucketContents.of(fluid));
        }
        return result;
    }

    public static FluidStack contents(ItemStack bucket) {
        if (bucket.is(Items.WATER_BUCKET)) return new FluidStack(Fluids.WATER, BucketRules.CAPACITY);
        BucketContents data = bucket.get(IADataComponents.BUCKET_CONTENTS.get());
        return data == null ? FluidStack.EMPTY : data.toStack();
    }

    @Override
    public Component getName(ItemStack stack) {
        var fluid = contents(stack);
        return fluid.isEmpty() ? super.getName(stack) : Component.translatable("item.immersive_aeronautics.filled_container",
                fluid.getHoverName(), super.getName(stack));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return useContainer(level,player,hand);
    }

    public static void useFilledIron(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem event) {
        var stack=event.getItemStack();
        if(!stack.is(Items.BUCKET) || !stack.has(IADataComponents.BUCKET_CONTENTS.get()))return;
        var result=useContainer(event.getLevel(),event.getEntity(),event.getHand());
        event.setCanceled(true);
        event.setCancellationResult(result.getResult());
        if(result.getObject()!=stack)event.getEntity().setItemInHand(event.getHand(),result.getObject());
    }

    private static InteractionResultHolder<ItemStack> useContainer(Level level,Player player,InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        boolean pickup = contents(held).isEmpty();
        var hit = getPlayerPOVHitResult(level, player, pickup ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE);
        if (hit.getType() != HitResult.Type.BLOCK) return InteractionResultHolder.pass(held);
        BlockPos pos = hit.getBlockPos();
        BlockPos target = pickup ? pos : pos.relative(hit.getDirection());
        var block = level.getBlockState(pos);
        boolean water = contents(held).getFluid() == Fluids.WATER;
        if (water && block.getBlock() instanceof LiquidBlockContainer container
                && container.canPlaceLiquid(player, level, pos, block, Fluids.WATER)) target = pos;
        if (!level.mayInteract(player, pos) || !level.mayInteract(player, target)
                || !player.mayUseItemAt(target, hit.getDirection(), held)) return InteractionResultHolder.fail(held);
        ItemStack result = exchange(level, target, held, player, hit);
        if (result.isEmpty()) return InteractionResultHolder.fail(held);
        if (!water && !level.isClientSide) {
            level.playSound(null, target, pickup ? SoundEvents.BUCKET_FILL : SoundEvents.BUCKET_EMPTY,
                    SoundSource.BLOCKS, 1, 1);
            level.gameEvent(player, pickup ? GameEvent.FLUID_PICKUP : GameEvent.FLUID_PLACE, target);
        }
        if (player.getAbilities().instabuild) {
            if (pickup && !level.isClientSide) ItemUtils.createFilledResult(held, player, result);
            result = held;
        }
        return InteractionResultHolder.sidedSuccess(result, level.isClientSide);
    }

    /** A world cell has no storage for the temperature or other stack components. Never discard them. */
    public static ItemStack exchange(Level level, BlockPos pos, ItemStack bucket) {
        return exchange(level, pos, bucket, null, null);
    }

    private static ItemStack exchange(Level level, BlockPos pos, ItemStack bucket, Player player, BlockHitResult hit) {
        if (bucket.getCount()!=1 || !BucketRules.isBucket(bucket) || !level.isInWorldBounds(pos)
                || !level.getWorldBorder().isWithinBounds(pos)) return ItemStack.EMPTY;
        FluidStack fluid = contents(bucket);
        var material = BucketRules.materialOf(bucket);
        var state = level.getBlockState(pos);
        if (fluid.isEmpty()) {
            var source = state.getFluidState();
            if (!(state.getBlock() instanceof WorldLiquid || state.is(Blocks.WATER)) || !source.isSource()
                    || !BucketRules.allows(source.getType(), material)) return ItemStack.EMPTY;
            if (!level.isClientSide && !level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL))
                return ItemStack.EMPTY;
            return withContents(bucket, new FluidStack(source.getType(), BucketRules.CAPACITY));
        }
        if (fluid.getAmount()!=BucketRules.CAPACITY || !fluid.getComponentsPatch().isEmpty()
                || !BucketRules.allows(fluid.getFluid(), material)) return ItemStack.EMPTY;
        if (fluid.getFluid() == Fluids.WATER) {
            // Delegate waterlogging, vaporization and sound to the vanilla water bucket.
            if (!((BucketItem) Items.WATER_BUCKET).emptyContents(player, level, pos, hit)) return ItemStack.EMPTY;
            return withContents(bucket, FluidStack.EMPTY);
        }
        // A world fluid block cannot carry an assay or an unfinished extraction stage.
        if (fluid.has(com.immersiveaeronautics.registry.IADataComponents.RARE_EARTHS)) return ItemStack.EMPTY;
        if (!state.isAir() || !IAFluids.placeable(fluid.getFluid())) return ItemStack.EMPTY;
        if (!level.isClientSide && !level.setBlock(pos, fluid.getFluid().defaultFluidState().createLegacyBlock(), Block.UPDATE_ALL))
            return ItemStack.EMPTY;
        return withContents(bucket, FluidStack.EMPTY);
    }

    /** NeoForge capability used by IE tanks, pipes and the bottling machine. */
    public static final class Handler implements IFluidHandlerItem {
        private ItemStack container;
        public Handler(ItemStack stack) { container = stack; }
        public ItemStack getContainer() { return container; }
        public int getTanks() { return 1; }
        public FluidStack getFluidInTank(int tank) { return tank == 0 ? contents(container) : FluidStack.EMPTY; }
        public int getTankCapacity(int tank) { return tank == 0 ? BucketRules.CAPACITY : 0; }
        public boolean isFluidValid(int tank, FluidStack resource) {
            return tank == 0 && !resource.isEmpty() && BucketRules.allows(resource.getFluid(), BucketRules.materialOf(container));
        }
        public int fill(FluidStack resource, FluidAction action) {
            if (container.getCount()!=1 || !isFluidValid(0,resource)) return 0;
            var current = contents(container);
            if (!current.isEmpty() && !FluidStack.isSameFluidSameComponents(current,resource)) return 0;
            int amount = Math.min(resource.getAmount(), BucketRules.CAPACITY - current.getAmount());
            if (amount <= 0) return 0;
            if (action.execute()) container = withContents(container, resource.copyWithAmount(current.getAmount()+amount));
            return amount;
        }
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || !FluidStack.isSameFluidSameComponents(contents(container),resource)) return FluidStack.EMPTY;
            return drain(resource.getAmount(),action);
        }
        public FluidStack drain(int max, FluidAction action) {
            var current = contents(container);
            if (container.getCount()!=1 || max<=0 || current.isEmpty()) return FluidStack.EMPTY;
            int amount = Math.min(current.getAmount(),max);
            if (action.execute()) container = withContents(container,current.copyWithAmount(current.getAmount()-amount));
            return current.copyWithAmount(amount);
        }
    }
}
