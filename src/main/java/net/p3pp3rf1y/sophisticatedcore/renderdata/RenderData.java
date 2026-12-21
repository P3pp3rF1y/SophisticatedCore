
package net.p3pp3rf1y.sophisticatedcore.renderdata;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidStackTemplate;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.upgrades.cooking.CookingUpgradeClientData;
import net.p3pp3rf1y.sophisticatedcore.upgrades.jukebox.JukeboxUpgradeClientData;
import net.p3pp3rf1y.sophisticatedcore.util.StreamCodecHelper;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class RenderData {
	private static final Map<String, UpgradeClientDataType<?>> CLIENT_DATA_TYPES = new LinkedHashMap<>();
	public static final RenderData EMPTY = new RenderData();

	static {
		register(CookingUpgradeClientData.TYPE);
		register(JukeboxUpgradeClientData.TYPE);
	}

	public static <T extends IUpgradeClientData> void register(UpgradeClientDataType<T> type) {
		CLIENT_DATA_TYPES.put(type.getName(), type);
	}

	private static final Codec<Map<UpgradeClientDataType<?>, IUpgradeClientData>> UPGRADE_DATA_CODEC = Codec
			.<UpgradeClientDataType<?>, IUpgradeClientData>dispatchedMap(Codec.STRING.xmap(CLIENT_DATA_TYPES::get, UpgradeClientDataType::getName),
					UpgradeClientDataType::codec)
			.xmap(RenderData::copyUpgradeData, RenderData::copyUpgradeData);

	private static final StreamCodec<RegistryFriendlyByteBuf, Map<UpgradeClientDataType<?>, IUpgradeClientData>> UPGRADE_DATA_STREAM_CODEC = StreamCodecHelper
			.ofMap(ByteBufCodecs.STRING_UTF8.map(CLIENT_DATA_TYPES::get, UpgradeClientDataType::getName),
					(UpgradeClientDataType<?> type) -> new StreamCodec<RegistryFriendlyByteBuf, IUpgradeClientData>() {
						@Override
						public IUpgradeClientData decode(RegistryFriendlyByteBuf buf) {
							// noinspection unchecked
							return ((StreamCodec<? super ByteBuf, ? extends IUpgradeClientData>) type.streamCodec()).decode(buf);
						}

						@Override
						public void encode(RegistryFriendlyByteBuf buf, IUpgradeClientData value) {
							@SuppressWarnings("unchecked")
							UpgradeClientDataType<IUpgradeClientData> typed = (UpgradeClientDataType<IUpgradeClientData>) type;
							IUpgradeClientData casted = typed.cast(value).orElseThrow();
							// noinspection unchecked
							((StreamCodec<? super ByteBuf, IUpgradeClientData>) typed.streamCodec()).encode(buf, casted);
						}
					}, LinkedHashMap::new);
	private static final Codec<List<Optional<ItemStackTemplate>>> UPGRADE_ITEMS_CODEC = ItemStack.OPTIONAL_CODEC.listOf().xmap(RenderData::toItemStackTemplates,
			RenderData::toItemStacks);

	public static final Codec<RenderData> CODEC = RecordCodecBuilder
			.create(inst -> inst.group(UPGRADE_ITEMS_CODEC.fieldOf("upgradeItems").forGetter(renderData -> renderData.upgradeItems),
					UPGRADE_DATA_CODEC.fieldOf("upgradeData").forGetter(RenderData::upgradeData),
					Codec.unboundedMap(TankPosition.CODEC, TankRenderData.CODEC).xmap(RenderData::copyTankData, RenderData::copyTankData).fieldOf("tanks")
							.forGetter(RenderData::tanks),
					BatteryRenderData.CODEC.optionalFieldOf("battery").forGetter(RenderData::battery),
					DisplayData.CODEC.fieldOf("display").forGetter(RenderData::display)).apply(inst, RenderData::newFromUpgradeItemTemplates));

	public static final StreamCodec<RegistryFriendlyByteBuf, RenderData> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.optional(ItemStackTemplate.STREAM_CODEC).apply(ByteBufCodecs.list()), renderData -> renderData.upgradeItems,
			UPGRADE_DATA_STREAM_CODEC, RenderData::upgradeData,
			StreamCodecHelper.ofMap(TankPosition.STREAM_CODEC, TankRenderData.STREAM_CODEC, LinkedHashMap::new), RenderData::tanks,
			ByteBufCodecs.optional(BatteryRenderData.STREAM_CODEC), RenderData::battery, DisplayData.STREAM_CODEC, RenderData::display,
			RenderData::newFromUpgradeItemTemplates);

	private final List<Optional<ItemStackTemplate>> upgradeItems;
	private final Map<UpgradeClientDataType<?>, IUpgradeClientData> upgradeData;
	private final Map<TankPosition, TankRenderData> tanks;
	private final Optional<BatteryRenderData> battery;
	private final DisplayData display;

	public RenderData() {
		this(List.of(), Map.of(), Map.of(), Optional.empty(), DisplayData.EMPTY, true);
	}

	public RenderData(List<ItemStack> upgradeItems, Map<UpgradeClientDataType<?>, IUpgradeClientData> upgradeData, Map<TankPosition, TankRenderData> tanks,
			Optional<BatteryRenderData> battery, DisplayData display) {
		this(toItemStackTemplates(upgradeItems), upgradeData, tanks, battery, display, true);
	}

	private RenderData(List<Optional<ItemStackTemplate>> upgradeItems, Map<UpgradeClientDataType<?>, IUpgradeClientData> upgradeData,
			Map<TankPosition, TankRenderData> tanks, Optional<BatteryRenderData> battery, DisplayData display, boolean ignored) {
		this.upgradeItems = copyItemStackTemplates(upgradeItems);
		this.upgradeData = copyUpgradeData(upgradeData);
		this.tanks = copyTankData(tanks);
		this.battery = battery.map(BatteryRenderData::copy);
		this.display = display.copy();
	}

	private static RenderData newFromUpgradeItemTemplates(List<Optional<ItemStackTemplate>> upgradeItems,
			Map<UpgradeClientDataType<?>, IUpgradeClientData> upgradeData, Map<TankPosition, TankRenderData> tanks, Optional<BatteryRenderData> battery,
			DisplayData display) {
		return new RenderData(upgradeItems, upgradeData, tanks, battery, display, true);
	}

	public RenderData withUpgradeItems(List<ItemStack> upgradeItems) {
		return new RenderData(upgradeItems, upgradeData, tanks, battery, display);
	}

	public <T extends IUpgradeClientData> RenderData withUpgradeClientData(UpgradeClientDataType<T> upgradeClientDataType, T clientData) {
		Map<UpgradeClientDataType<?>, IUpgradeClientData> updated = new LinkedHashMap<>(upgradeData);
		updated.put(upgradeClientDataType, clientData.copy());
		return new RenderData(upgradeItems, updated, tanks, battery, display, true);
	}

	public RenderData withoutUpgradeData(UpgradeClientDataType<?> type) {
		if (!upgradeData.containsKey(type)) {
			return this;
		}
		Map<UpgradeClientDataType<?>, IUpgradeClientData> updated = new LinkedHashMap<>(upgradeData);
		updated.remove(type);
		return new RenderData(upgradeItems, updated, tanks, battery, display, true);
	}

	public RenderData withoutAllUpgradeData() {
		return upgradeData.isEmpty() ? this : new RenderData(upgradeItems, Map.of(), tanks, battery, display, true);
	}

	public RenderData validated(IStorageWrapper storageWrapper, Level level) {
		Map<UpgradeClientDataType<?>, IUpgradeClientData> validated = new LinkedHashMap<>();
		boolean changed = false;
		for (Map.Entry<UpgradeClientDataType<?>, IUpgradeClientData> entry : upgradeData.entrySet()) {
			if (isUpgradeDataValid(storageWrapper, level, entry.getKey(), entry.getValue())) {
				validated.put(entry.getKey(), entry.getValue().copy());
			} else {
				changed = true;
			}
		}
		return changed ? new RenderData(upgradeItems, validated, tanks, battery, display, true) : this;
	}

	private static <T extends IUpgradeClientData> boolean isUpgradeDataValid(IStorageWrapper storageWrapper, Level level, UpgradeClientDataType<?> type,
			IUpgradeClientData data) {
		// noinspection unchecked
		UpgradeClientDataType<T> typed = (UpgradeClientDataType<T>) type;
		return UpgradeRenderDataValidatorRegistry.getValidator(typed).map(validator -> validator.isValid(storageWrapper, level, typed.cast(data).orElseThrow()))
				.orElse(true);
	}

	public RenderData withoutUpgradeRenderInfo() {
		return (tanks.isEmpty() && battery.isEmpty()) ? this : new RenderData(upgradeItems, upgradeData, Map.of(), Optional.empty(), display, true);
	}

	public RenderData withBattery(@Nullable BatteryRenderData data) {
		Optional<BatteryRenderData> updatedBattery = Optional.ofNullable(data).map(BatteryRenderData::copy);
		return Objects.equals(battery, updatedBattery) ? this : new RenderData(upgradeItems, upgradeData, tanks, updatedBattery, display, true);
	}

	public RenderData withTank(TankPosition tankPosition, TankRenderData data) {
		Map<TankPosition, TankRenderData> updated = new LinkedHashMap<>(tanks);
		updated.put(tankPosition, data.copy());
		return new RenderData(upgradeItems, upgradeData, updated, battery, display, true);
	}

	public RenderData withDisplayData(List<DisplayItemData> displayItems, List<Integer> inaccessibleSlots, List<Integer> infiniteSlots,
			List<Integer> slotCounts, List<Float> slotFillRatios) {
		return new RenderData(upgradeItems, upgradeData, tanks, battery,
				new DisplayData(displayItems, inaccessibleSlots, infiniteSlots, slotCounts, slotFillRatios), true);
	}

	public RenderData withDisplayItemsAndInaccessibleSlots(List<DisplayItemData> displayItems, List<Integer> inaccessibleSlots) {
		return new RenderData(upgradeItems, upgradeData, tanks, battery, display.withDisplayItemsAndInaccessibleSlots(displayItems, inaccessibleSlots), true);
	}

	public RenderData withSlotCountsFillRatiosAndInfiniteSlots(List<Integer> slotCounts, List<Float> slotFillRatios, List<Integer> infiniteSlots) {
		return new RenderData(upgradeItems, upgradeData, tanks, battery,
				display.withSlotCountsFillRatiosAndInfiniteSlots(infiniteSlots, slotCounts, slotFillRatios), true);
	}

	public List<ItemStack> getUpgradeItemStacks() {
		return upgradeItems.stream().map(template -> template.map(ItemStackTemplate::create).orElse(ItemStack.EMPTY)).toList();
	}

	public List<Optional<ItemStackTemplate>> getUpgradeItemTemplates() {
		return upgradeItems;
	}

	public Map<UpgradeClientDataType<?>, IUpgradeClientData> upgradeData() {
		return upgradeData;
	}

	public Map<TankPosition, TankRenderData> tanks() {
		return tanks;
	}

	public Optional<BatteryRenderData> battery() {
		return battery;
	}

	public DisplayData display() {
		return display;
	}

	public RenderData copy() {
		return this;
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj) {
			return true;
		}
		if (!(obj instanceof RenderData that)) {
			return false;
		}
		return Objects.equals(upgradeItems, that.upgradeItems) && Objects.equals(upgradeData, that.upgradeData) && Objects.equals(tanks, that.tanks)
				&& Objects.equals(battery, that.battery) && Objects.equals(display, that.display);
	}

	@Override
	public int hashCode() {
		return Objects.hash(upgradeItems, upgradeData, tanks, battery, display);
	}

	@Override
	public String toString() {
		return "RenderData[" + "upgradeItems=" + upgradeItems + ", " + "upgradeData=" + upgradeData + ", " + "tanks=" + tanks + ", " + "battery=" + battery
				+ ", " + "display=" + display + ']';
	}

	private static List<Optional<ItemStackTemplate>> toItemStackTemplates(List<ItemStack> upgradeItems) {
		return List.copyOf(upgradeItems.stream()
				.map(stack -> stack.isEmpty() ? Optional.<ItemStackTemplate>empty() : Optional.of(ItemStackTemplate.fromNonEmptyStack(stack))).toList());
	}

	private static List<ItemStack> toItemStacks(List<Optional<ItemStackTemplate>> upgradeItems) {
		return upgradeItems.stream().map(template -> template.map(ItemStackTemplate::create).orElse(ItemStack.EMPTY)).toList();
	}

	private static List<Optional<ItemStackTemplate>> copyItemStackTemplates(List<Optional<ItemStackTemplate>> upgradeItems) {
		return List.copyOf(upgradeItems);
	}

	private static Map<UpgradeClientDataType<?>, IUpgradeClientData> copyUpgradeData(Map<UpgradeClientDataType<?>, IUpgradeClientData> upgradeData) {
		LinkedHashMap<UpgradeClientDataType<?>, IUpgradeClientData> copied = new LinkedHashMap<>();
		upgradeData.forEach((type, data) -> copied.put(type, data.copy()));
		return Collections.unmodifiableMap(copied);
	}

	private static Map<TankPosition, TankRenderData> copyTankData(Map<TankPosition, TankRenderData> tanks) {
		LinkedHashMap<TankPosition, TankRenderData> copied = new LinkedHashMap<>();
		tanks.forEach((position, data) -> copied.put(position, data.copy()));
		return Collections.unmodifiableMap(copied);
	}

	public record DisplayData(List<DisplayItemData> displayItems, List<Integer> inaccessibleSlots, List<Integer> infiniteSlots, List<Integer> slotCounts,
			List<Float> slotFillRatios) {
		public static final DisplayData EMPTY = new DisplayData(List.of(), List.of(), List.of(), List.of(), List.of());

		public static final Codec<DisplayData> CODEC = RecordCodecBuilder
				.create(inst -> inst.group(DisplayItemData.CODEC.listOf().fieldOf("displayItems").forGetter(DisplayData::displayItems),
						Codec.INT.listOf().fieldOf("inaccessibleSlots").forGetter(DisplayData::inaccessibleSlots),
						Codec.INT.listOf().fieldOf("infiniteSlots").forGetter(DisplayData::infiniteSlots),
						Codec.INT.listOf().fieldOf("slotCounts").forGetter(DisplayData::slotCounts),
						Codec.FLOAT.listOf().fieldOf("slotFillRatios").forGetter(DisplayData::slotFillRatios)).apply(inst, DisplayData::new));

		public static final StreamCodec<RegistryFriendlyByteBuf, DisplayData> STREAM_CODEC = StreamCodec.composite(
				DisplayItemData.STREAM_CODEC.apply(ByteBufCodecs.list()), DisplayData::displayItems, ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()),
				DisplayData::inaccessibleSlots, ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), DisplayData::infiniteSlots,
				ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), DisplayData::slotCounts, ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list()),
				DisplayData::slotFillRatios, DisplayData::new);

		public DisplayData {
			displayItems = List.copyOf(displayItems.stream().map(DisplayItemData::copy).toList());
			inaccessibleSlots = List.copyOf(inaccessibleSlots);
			infiniteSlots = List.copyOf(infiniteSlots);
			slotCounts = List.copyOf(slotCounts);
			slotFillRatios = List.copyOf(slotFillRatios);
		}

		public DisplayData withDisplayItemsAndInaccessibleSlots(List<DisplayItemData> displayItems, List<Integer> inaccessibleSlots) {
			return new DisplayData(displayItems, inaccessibleSlots, infiniteSlots, slotCounts, slotFillRatios);
		}

		public DisplayData withSlotCountsFillRatiosAndInfiniteSlots(List<Integer> infiniteSlots, List<Integer> slotCounts, List<Float> slotFillRatios) {
			return new DisplayData(displayItems, inaccessibleSlots, infiniteSlots, slotCounts, slotFillRatios);
		}

		public DisplayData copy() {
			return this;
		}
	}

	public record TankRenderData(@Nullable FluidStackTemplate fluidStack, float fillRatio) {
		public static final Codec<TankRenderData> CODEC = RecordCodecBuilder.create(inst -> inst
				.group(FluidStackTemplate.CODEC.optionalFieldOf("fluid").forGetter(data -> Optional.ofNullable(data.fluidStack())),
						Codec.FLOAT.fieldOf("fillRatio").forGetter(TankRenderData::fillRatio))
				.apply(inst, (fluid, ratio) -> new TankRenderData(fluid.orElse(null), ratio)));

		public static final StreamCodec<RegistryFriendlyByteBuf, TankRenderData> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.optional(FluidStackTemplate.STREAM_CODEC), data -> Optional.ofNullable(data.fluidStack()), ByteBufCodecs.FLOAT,
				TankRenderData::fillRatio, (fluid, ratio) -> new TankRenderData(fluid.orElse(null), ratio));

		public TankRenderData(FluidStack fluidStack, float fillRatio) {
			this(fluidStack.isEmpty() ? null : FluidStackTemplate.fromNonEmptyStack(fluidStack), fillRatio);
		}

		public TankRenderData {
			fillRatio = Math.max(0f, Math.min(1f, fillRatio));
		}

		public TankRenderData copy() {
			return this;
		}

		public Optional<FluidStack> getFluid() {
			return Optional.ofNullable(fluidStack).map(FluidStackTemplate::create);
		}

		public Optional<FluidStackTemplate> fluidTemplate() {
			return Optional.ofNullable(fluidStack);
		}
	}

	public record BatteryRenderData(float chargeRatio) {
		public static final Codec<BatteryRenderData> CODEC = RecordCodecBuilder
				.create(inst -> inst.group(Codec.FLOAT.fieldOf("chargeRatio").forGetter(BatteryRenderData::chargeRatio)).apply(inst, BatteryRenderData::new));

		public static final StreamCodec<RegistryFriendlyByteBuf, BatteryRenderData> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT,
				BatteryRenderData::chargeRatio, BatteryRenderData::new);

		public BatteryRenderData copy() {
			return this;
		}
	}

	public record DisplayItemData(@Nullable ItemStackTemplate item, int rotation, int slotIndex, DisplaySide displaySide, int zOffset) {
		public static final Codec<DisplayItemData> CODEC = RecordCodecBuilder.create(instance -> instance
				.group(ItemStackTemplate.CODEC.optionalFieldOf("item").forGetter(data -> Optional.ofNullable(data.item())),
						Codec.INT.fieldOf("rotation").forGetter(DisplayItemData::rotation),
						Codec.INT.fieldOf("slotIndex").forGetter(DisplayItemData::slotIndex),
						DisplaySide.CODEC.fieldOf("displaySide").forGetter(DisplayItemData::displaySide),
						Codec.INT.optionalFieldOf("zOffset", 0).forGetter(DisplayItemData::zOffset))
				.apply(instance, (item, rotation, slotIndex, displaySide, zOffset) -> new DisplayItemData(item.orElse(null), rotation, slotIndex, displaySide,
						zOffset)));

		public static final StreamCodec<RegistryFriendlyByteBuf, DisplayItemData> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.optional(ItemStackTemplate.STREAM_CODEC), data -> Optional.ofNullable(data.item()), ByteBufCodecs.VAR_INT,
				DisplayItemData::rotation, ByteBufCodecs.VAR_INT, DisplayItemData::slotIndex, DisplaySide.STREAM_CODEC, DisplayItemData::displaySide,
				ByteBufCodecs.VAR_INT, DisplayItemData::zOffset,
				(item, rotation, slotIndex, displaySide, zOffset) -> new DisplayItemData(item.orElse(null), rotation, slotIndex, displaySide, zOffset));

		public DisplayItemData(ItemStack item, int rotation, int slotIndex, DisplaySide displaySide, int zOffset) {
			this(item.isEmpty() ? null : ItemStackTemplate.fromNonEmptyStack(item), rotation, slotIndex, displaySide, zOffset);
		}

		public DisplayItemData copy() {
			return this;
		}

		public ItemStack createItemStack() {
			return item == null ? ItemStack.EMPTY : item.create();
		}
	}

}
