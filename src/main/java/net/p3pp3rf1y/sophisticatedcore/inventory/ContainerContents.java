package net.p3pp3rf1y.sophisticatedcore.inventory;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.p3pp3rf1y.sophisticatedcore.SophisticatedCore;
import net.p3pp3rf1y.sophisticatedcore.settings.itemdisplay.ItemDisplaySettingsCategory;
import net.p3pp3rf1y.sophisticatedcore.settings.itemdisplay.ItemDisplaySettingsCategoryData;
import net.p3pp3rf1y.sophisticatedcore.settings.main.Context;
import net.p3pp3rf1y.sophisticatedcore.settings.main.MainSettingsCategory;
import net.p3pp3rf1y.sophisticatedcore.settings.main.MainSettingsCategoryData;
import net.p3pp3rf1y.sophisticatedcore.settings.memory.MemorySettingsCategory;
import net.p3pp3rf1y.sophisticatedcore.settings.memory.MemorySettingsCategoryData;
import net.p3pp3rf1y.sophisticatedcore.settings.nosort.NoSortSettingsCategory;
import net.p3pp3rf1y.sophisticatedcore.settings.nosort.NoSortSettingsCategoryData;
import net.p3pp3rf1y.sophisticatedcore.util.CodecHelper;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

public record ContainerContents(InventoryData inventory, PartitionerData partitioner, UpgradeData upgrades, SettingsData settings, TankData tank) {
	public static Codec<ContainerContents> CODEC = RecordCodecBuilder
			.create(instance -> instance.group(InventoryData.CODEC.fieldOf("inventory").forGetter(ContainerContents::inventory),
					PartitionerData.CODEC.fieldOf("partitioner").forGetter(ContainerContents::partitioner),
					UpgradeData.CODEC.fieldOf("upgrades").forGetter(ContainerContents::upgrades),
					SettingsData.CODEC.fieldOf("settings").forGetter(ContainerContents::settings),
					TankData.CODEC.optionalFieldOf("tank", new TankData()).forGetter(ContainerContents::tank)).apply(instance, ContainerContents::new));

	public static final StreamCodec<RegistryFriendlyByteBuf, ContainerContents> STREAM_CODEC = StreamCodec.composite(InventoryData.STREAM_CODEC,
			ContainerContents::inventory, PartitionerData.STREAM_CODEC, ContainerContents::partitioner, UpgradeData.STREAM_CODEC, ContainerContents::upgrades,
			SettingsData.STREAM_CODEC, ContainerContents::settings, TankData.STREAM_CODEC, ContainerContents::tank, ContainerContents::new);

	public ContainerContents(InventoryData inventory, PartitionerData partitioner, UpgradeData upgrades, SettingsData settings) {
		this(inventory, partitioner, upgrades, settings, new TankData());
	}

	public ContainerContents() {
		this(new InventoryData(), new PartitionerData(), new UpgradeData(), new SettingsData());
	}

	public ContainerContents copy() {
		return new ContainerContents(inventory.copy(), partitioner.copy(), upgrades.copy(), settings.copy(), tank.copy());
	}

	public boolean matches(ContainerContents other) {
		return stacksMatch(inventory.stacks(), other.inventory.stacks()) && stacksMatch(upgrades.stacks(), other.upgrades.stacks())
				&& Arrays.equals(partitioner.baseIndexes(), other.partitioner.baseIndexes()) && partitioner.partNames().equals(other.partitioner.partNames())
				&& settings.equals(other.settings) && FluidStack.matches(tank.fluid, other.tank.fluid) && tank.containers.equals(other.tank.containers);
	}

	private static boolean stacksMatch(List<ItemStack> first, List<ItemStack> second) {
		if (first == second) {
			return true;
		}
		if (first.size() != second.size()) {
			return false;
		}
		for (int slot = 0; slot < first.size(); slot++) {
			if (!ItemStack.matches(first.get(slot), second.get(slot))) {
				return false;
			}
		}
		return true;
	}

	public void reloadFrom(ContainerContents contents) {
		inventory.reloadFrom(contents.inventory);
		partitioner.reloadFrom(contents.partitioner);
		upgrades.reloadFrom(contents.upgrades);
		settings.reloadFrom(contents.settings);
		tank.reloadFrom(contents.tank);
	}

	public static final class TankData {
		public static final Codec<TankData> CODEC = RecordCodecBuilder.create(instance -> instance
				.group(SimpleFluidContent.CODEC.optionalFieldOf("tankFluid", SimpleFluidContent.EMPTY).forGetter(data -> SimpleFluidContent.copyOf(data.fluid)),
						ItemContainerContents.CODEC.optionalFieldOf("fluidContainers", ItemContainerContents.EMPTY).forGetter(TankData::containers))
				.apply(instance, (fluid, containers) -> new TankData(fluid.copy(), containers)));
		public static final StreamCodec<RegistryFriendlyByteBuf, TankData> STREAM_CODEC = StreamCodec.composite(SimpleFluidContent.STREAM_CODEC,
				data -> SimpleFluidContent.copyOf(data.fluid), ItemContainerContents.STREAM_CODEC, TankData::containers,
				(fluid, containers) -> new TankData(fluid.copy(), containers));
		private FluidStack fluid;
		private ItemContainerContents containers;

		public TankData() {
			this(FluidStack.EMPTY, ItemContainerContents.EMPTY);
		}

		public TankData(FluidStack fluid, ItemContainerContents containers) {
			this.fluid = fluid.copy();
			this.containers = containers;
		}

		public FluidStack fluid() {
			return fluid.copy();
		}

		public void setFluid(FluidStack fluid) {
			this.fluid = fluid.copy();
		}

		public ItemContainerContents containers() {
			return containers;
		}

		public void setContainers(ItemContainerContents containers) {
			this.containers = containers;
		}

		public TankData copy() {
			return new TankData(fluid, containers);
		}

		public void reloadFrom(TankData data) {
			setFluid(data.fluid);
			containers = data.containers;
		}
	}

	public static class InventoryData {
		private static final Codec<NonNullList<ItemStack>> LENIENT_STACKS_CODEC = new Codec<>() {
			@Override
			public <T> DataResult<T> encode(NonNullList<ItemStack> input, DynamicOps<T> ops, T prefix) {
				var builder = ops.listBuilder();
				for (ItemStack stack : input) {
					builder.add(CodecHelper.OPTIONAL_OVERSIZED_ITEM_STACK_CODEC.encodeStart(ops, stack));
				}
				return builder.build(prefix);
			}

			@Override
			public <T> DataResult<Pair<NonNullList<ItemStack>, T>> decode(DynamicOps<T> ops, T input) {
				return ops.getList(input).flatMap(stream -> {
					NonNullList<ItemStack> stacks = NonNullList.create();
					stream.accept(value -> stacks.add(decodeStack(value, ops, stacks.size())));
					return DataResult.success(Pair.of(stacks, ops.empty()));
				});
			}

			private <T> ItemStack decodeStack(T value, DynamicOps<T> ops, int slot) {
				try {
					return CodecHelper.OPTIONAL_OVERSIZED_ITEM_STACK_CODEC.decode(ops, value)
							.resultOrPartial(errorMessage -> SophisticatedCore.LOGGER
									.error("Failed to deserialize stored item in slot {} - {}. Raw item data: {}", slot, errorMessage, value))
							.map(Pair::getFirst).orElse(ItemStack.EMPTY);
				} catch (Exception e) {
					SophisticatedCore.LOGGER.error("Error deserializing stored item in slot {}. Raw item data: {}", slot, value, e);
					return ItemStack.EMPTY;
				}
			}
		};

		public static final Codec<InventoryData> CODEC = RecordCodecBuilder.create(
				instance -> instance.group(LENIENT_STACKS_CODEC.fieldOf("stacks").forGetter(InventoryData::stacks)).apply(instance, InventoryData::new));
		public static final StreamCodec<RegistryFriendlyByteBuf, InventoryData> STREAM_CODEC = StreamCodec.composite(
				ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list()).map(CodecHelper::toMutableNonnullItemStackList, Function.identity()),
				InventoryData::stacks, InventoryData::new);

		private NonNullList<ItemStack> stacks;

		public InventoryData() {
			this.stacks = NonNullList.create();
		}

		public InventoryData(NonNullList<ItemStack> stacks) {
			this.stacks = stacks;
		}

		public NonNullList<ItemStack> stacks() {
			return stacks;
		}

		public InventoryData copy() {
			return new InventoryData(stacks.stream().map(ItemStack::copy).collect(Collectors.toCollection(NonNullList::create)));
		}

		public void reloadFrom(InventoryData inventory) {
			stacks = inventory.stacks.stream().map(ItemStack::copy).collect(Collectors.toCollection(NonNullList::create));
		}

		public void resize(int newSize) {
			NonNullList<ItemStack> newStacks = NonNullList.withSize(newSize, ItemStack.EMPTY);
			for (int i = 0; i < Math.min(stacks.size(), newSize); i++) {
				newStacks.set(i, stacks.get(i));
			}
			stacks = newStacks;
		}
	}

	public boolean hasValidPreviewPartitions(int inventorySlots) {
		int[] indexes = partitioner.baseIndexes();
		if (indexes.length == 0 || indexes.length != partitioner.partNames().size() || indexes[0] != 0) {
			return false;
		}
		for (int index = 0; index < indexes.length; index++) {
			if (indexes[index] < 0 || indexes[index] >= inventorySlots || (index > 0 && indexes[index] <= indexes[index - 1])
					|| partitioner.partNames().get(index).isBlank()) {
				return false;
			}
		}
		return true;
	}

	public static final class PartitionerData {
		private static final Codec<PartitionerData> CODEC = RecordCodecBuilder.create(instance -> instance
				.group(Codec.INT.listOf().fieldOf("baseIndexes").forGetter(data -> Arrays.stream(data.baseIndexes).boxed().toList()),
						Codec.STRING.listOf().fieldOf("partNames").forGetter(data -> data.partNames))
				.apply(instance,
						(baseIndexesList, partNames) -> new PartitionerData(baseIndexesList.stream().mapToInt(Integer::intValue).toArray(), partNames)));
		private static final StreamCodec<RegistryFriendlyByteBuf, PartitionerData> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()).map(list -> list.stream().mapToInt(Integer::intValue).toArray(),
						arr -> Arrays.stream(arr).boxed().toList()),
				PartitionerData::baseIndexes, ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), PartitionerData::partNames, PartitionerData::new);

		private int[] baseIndexes;
		private List<String> partNames;

		public PartitionerData() {
			this.baseIndexes = new int[]{0};
			this.partNames = List.of(IInventoryPartHandler.Default.NAME);
		}

		public PartitionerData(int[] baseIndexes, List<String> partNames) {
			this.baseIndexes = baseIndexes;
			this.partNames = partNames;
		}

		public int[] baseIndexes() {
			return baseIndexes;
		}

		public List<String> partNames() {
			return partNames;
		}

		public PartitionerData copy() {
			return new PartitionerData(Arrays.copyOf(baseIndexes, baseIndexes.length), List.copyOf(partNames));
		}

		public void reloadFrom(PartitionerData partitioner) {
			baseIndexes = partitioner.baseIndexes;
			partNames = partitioner.partNames;
		}

		public void setPartBaseIndexesAndNames(int[] baseIndexes, List<String> partNames) {
			this.baseIndexes = baseIndexes;
			this.partNames = partNames;
		}
	}

	public static class UpgradeData {
		public static final Codec<UpgradeData> CODEC = RecordCodecBuilder
				.create(instance -> instance.group(ItemStack.OPTIONAL_CODEC.listOf().xmap(CodecHelper::toMutableNonnullItemStackList, Function.identity())
						.fieldOf("stacks").forGetter(UpgradeData::stacks)).apply(instance, UpgradeData::new));
		public static final StreamCodec<RegistryFriendlyByteBuf, UpgradeData> STREAM_CODEC = StreamCodec.composite(
				ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list()).map(CodecHelper::toMutableNonnullItemStackList, Function.identity()),
				UpgradeData::stacks, UpgradeData::new);

		private NonNullList<ItemStack> stacks;

		public UpgradeData() {
			this.stacks = NonNullList.create();
		}

		public UpgradeData(NonNullList<ItemStack> stacks) {
			this.stacks = stacks;
		}

		public NonNullList<ItemStack> stacks() {
			return stacks;
		}

		public UpgradeData copy() {
			return new UpgradeData(stacks.stream().map(ItemStack::copy).collect(Collectors.toCollection(NonNullList::create)));
		}

		public void reloadFrom(UpgradeData upgrades) {
			stacks = upgrades.stacks.stream().map(ItemStack::copy).collect(Collectors.toCollection(NonNullList::create));
		}

		public void setStacks(NonNullList<ItemStack> stacks) {
			this.stacks = stacks;
		}
	}

	public static class SettingsData {
		public static final Codec<SettingsData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.dispatchedMap(Codec.STRING, SettingsCategoryDataRegistry::<ISettingsCategoryData<?>>getCodecOrThrow)
						.xmap(CodecHelper::toMutable, Function.identity()).fieldOf("categories").forGetter(SettingsData::categories),
				Context.CODEC.fieldOf("mainSettingsContext").forGetter(SettingsData::mainSettingsContext),
				Codec.STRING.fieldOf("searchPhrase").forGetter(data -> data.searchPhrase)).apply(instance, SettingsData::new));

		public static final StreamCodec<RegistryFriendlyByteBuf, SettingsData> STREAM_CODEC = StreamCodec.composite(StreamCodec.of((buf, categories) -> {
			buf.writeVarInt(categories.size());
			for (Map.Entry<String, ISettingsCategoryData<?>> entry : categories.entrySet()) {
				buf.writeUtf(entry.getKey());
				SettingsCategoryDataRegistry.getStreamCodecOrThrow(entry.getKey()).encode(buf, entry.getValue());
			}
		}, buf -> {
			int size = buf.readVarInt();
			Map<String, ISettingsCategoryData<?>> categories = new HashMap<>();
			for (int i = 0; i < size; i++) {
				String id = buf.readUtf();
				categories.put(id, SettingsCategoryDataRegistry.getStreamCodecOrThrow(id).decode(buf));
			}
			return categories;
		}), SettingsData::categories, Context.STREAM_CODEC, SettingsData::mainSettingsContext, ByteBufCodecs.STRING_UTF8, SettingsData::searchPhrase,
				SettingsData::new);

		private final Map<String, ISettingsCategoryData<?>> categories;
		private Context mainSettingsContext = Context.PLAYER;
		private String searchPhrase = "";

		public SettingsData(Map<String, ISettingsCategoryData<?>> categories, Context mainSettingsContext, String searchPhrase) {
			this.categories = categories;
			this.mainSettingsContext = mainSettingsContext;
			this.searchPhrase = searchPhrase;
		}

		public SettingsData() {
			this.categories = new HashMap<>();
		}

		public Map<String, ISettingsCategoryData<?>> categories() {
			return categories;
		}

		public <D extends ISettingsCategoryData<D>> D getCategoryData(String id) {
			// noinspection unchecked
			return (D) categories.get(id);
		}

		public Context mainSettingsContext() {
			return mainSettingsContext;
		}

		public void setMainSettingsContext(Context context) {
			mainSettingsContext = context;
		}

		public String searchPhrase() {
			return searchPhrase;
		}

		public void setSearchPhrase(String searchPhrase) {
			this.searchPhrase = searchPhrase;
		}

		public SettingsData copy() {
			Map<String, ISettingsCategoryData<?>> copiedCategories = new HashMap<>();
			categories.forEach((key, value) -> copiedCategories.put(key, value.copy()));
			return new SettingsData(copiedCategories, mainSettingsContext, searchPhrase);
		}

		public void reloadFrom(SettingsData settings) {
			categories.keySet().retainAll(settings.categories.keySet());
			settings.categories.forEach((name, sourceData) -> {
				ISettingsCategoryData<?> categoryData = categories.get(name);
				if (categoryData == null || categoryData.getClass() != sourceData.getClass()) {
					categories.put(name, sourceData.copy());
				} else if (categoryData != sourceData) {
					categoryData.reloadFromAny(sourceData);
				}
			});
			mainSettingsContext = settings.mainSettingsContext;
			searchPhrase = settings.searchPhrase;
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) {
				return true;
			}
			if (obj == null || getClass() != obj.getClass()) {
				return false;
			}
			SettingsData that = (SettingsData) obj;
			return Objects.equals(categories, that.categories) && mainSettingsContext == that.mainSettingsContext
					&& Objects.equals(searchPhrase, that.searchPhrase);
		}

		@Override
		public int hashCode() {
			return Objects.hash(categories, mainSettingsContext, searchPhrase);
		}
	}

	public interface ISettingsCategoryData<T extends ISettingsCategoryData<T>> {
		String id();

		T copy();

		void reloadFrom(T other);

		@SuppressWarnings("unchecked")
		default void reloadFromAny(ISettingsCategoryData<?> src) {
			if (getClass().isInstance(src)) {
				reloadFrom((T) src);
			}
		}
	}

	public static class SettingsCategoryDataRegistry {
		private static final Map<String, Codec<? extends ISettingsCategoryData<?>>> CODECS = new HashMap<>();
		private static final Map<String, StreamCodec<RegistryFriendlyByteBuf, ? extends ISettingsCategoryData<?>>> STREAM_CODECS = new HashMap<>();

		static {
			register(MainSettingsCategoryData.CODEC, MainSettingsCategoryData.STREAM_CODEC, MainSettingsCategory.NAME);
			register(NoSortSettingsCategoryData.CODEC, NoSortSettingsCategoryData.STREAM_CODEC, NoSortSettingsCategory.NAME);
			register(MemorySettingsCategoryData.CODEC, MemorySettingsCategoryData.STREAM_CODEC, MemorySettingsCategory.NAME);
			register(ItemDisplaySettingsCategoryData.CODEC, ItemDisplaySettingsCategoryData.STREAM_CODEC, ItemDisplaySettingsCategory.NAME);
		}

		private SettingsCategoryDataRegistry() {
		}

		public static void register(Codec<? extends ISettingsCategoryData<?>> codec,
				StreamCodec<RegistryFriendlyByteBuf, ? extends ISettingsCategoryData<?>> streamCodec, String id) {
			CODECS.put(id, codec);
			STREAM_CODECS.put(id, streamCodec);
		}

		public static <T extends ISettingsCategoryData<?>> Codec<T> getCodecOrThrow(String id) {
			if (!CODECS.containsKey(id)) {
				throw new IllegalArgumentException("SettingsCategoryData codec not found for id: " + id);
			}

			// noinspection unchecked
			return (Codec<T>) CODECS.get(id);
		}

		public static <T extends ISettingsCategoryData<?>> StreamCodec<RegistryFriendlyByteBuf, T> getStreamCodecOrThrow(String id) {
			if (!STREAM_CODECS.containsKey(id)) {
				throw new IllegalArgumentException("SettingsCategoryData stream codec not found for id: " + id);
			}
			// noinspection unchecked
			return (StreamCodec<RegistryFriendlyByteBuf, T>) STREAM_CODECS.get(id);
		}
	}

}
