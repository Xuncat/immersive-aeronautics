package com.immersiveaeronautics.fluid;

import com.immersiveaeronautics.registry.IADataComponents;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;
import net.neoforged.neoforge.fluids.FluidStack;

/** Recipe temperature, independent of the fluid's identity. */
public enum TemperatureTier implements StringRepresentable {
	AMBIENT,
	COOL,
	CRYOGENIC;

	public static final Codec<TemperatureTier> CODEC = StringRepresentable.fromEnum(TemperatureTier::values);
	public static final StreamCodec<ByteBuf, TemperatureTier> STREAM_CODEC =
			ByteBufCodecs.STRING_UTF8.map(TemperatureTier::fromName, TemperatureTier::getSerializedName);

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}

	private static TemperatureTier fromName(String name) {
		return valueOf(name.toUpperCase(Locale.ROOT));
	}

	public TemperatureTier colder() {
		return switch (this) {
			case AMBIENT -> COOL;
			case COOL, CRYOGENIC -> CRYOGENIC;
		};
	}

	public static TemperatureTier of(FluidStack stack) {
		return stack.getOrDefault(IADataComponents.TEMPERATURE_TIER.get(), AMBIENT);
	}

	/** Always returns a copy; the default tier has no stored component. */
	public static FluidStack apply(FluidStack stack, TemperatureTier tier) {
		Objects.requireNonNull(tier, "tier");
		if (stack.isEmpty())
			return FluidStack.EMPTY;
		FluidStack result = stack.copy();
		if (tier == AMBIENT)
			result.remove(IADataComponents.TEMPERATURE_TIER.get());
		else
			result.set(IADataComponents.TEMPERATURE_TIER.get(), tier);
		return result;
	}
}
