package net.p3pp3rf1y.sophisticatedcore.client.gui;

import com.google.common.primitives.Shorts;
import com.google.common.primitives.SignedBytes;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.CommonColors;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.p3pp3rf1y.sophisticatedcore.Config;
import net.p3pp3rf1y.sophisticatedcore.SophisticatedCore;
import net.p3pp3rf1y.sophisticatedcore.api.InventoryLayout;
import net.p3pp3rf1y.sophisticatedcore.client.gui.controls.*;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.Dimension;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.GuiHelper;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.LinkedStorageEndpointRoleRenderer;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.Position;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.TranslationHelper;
import net.p3pp3rf1y.sophisticatedcore.common.gui.*;
import net.p3pp3rf1y.sophisticatedcore.linkedstorage.ILinkedStorageEndpointProvider;
import net.p3pp3rf1y.sophisticatedcore.linkedstorage.LinkedStorageEndpointRole;
import net.p3pp3rf1y.sophisticatedcore.network.TransferFullSlotPayload;
import net.p3pp3rf1y.sophisticatedcore.upgrades.UpgradeItemBase;
import net.p3pp3rf1y.sophisticatedcore.upgrades.UpgradeType;
import net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.ICraftingUIPart;
import net.p3pp3rf1y.sophisticatedcore.util.CountAbbreviator;
import org.joml.Matrix3x2fStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.sdl.SDLScancode;

import java.text.NumberFormat;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import static net.p3pp3rf1y.sophisticatedcore.client.gui.utils.GuiHelper.GUI_CONTROLS;

public abstract class StorageScreenBase<S extends StorageContainerMenuBase<?>> extends AbstractContainerScreen<S>
		implements
			InventoryScrollPanel.IInventoryScreen {
	private static final Identifier SLOT_HIGHLIGHT_BACK_SPRITE = Identifier.withDefaultNamespace("container/slot_highlight_back");
	private static final Identifier SLOT_HIGHLIGHT_FRONT_SPRITE = Identifier.withDefaultNamespace("container/slot_highlight_front");
	private static final int UPGRADE_TOP_HEIGHT = 7;
	private static final int UPGRADE_SLOT_HEIGHT = 16;
	private static final int UPGRADE_BOTTOM_HEIGHT = 6;
	private static final int UPGRADE_BACKGROUND_WIDTH = 26;
	private static final int TITLE_CONTROL_PADDING = 2;
	public static final int UPGRADE_INVENTORY_OFFSET = 21;
	public static final int DISABLED_SLOT_X_POS = -2000;
	protected static final int SLOTS_Y_OFFSET = 17;
	protected static final int SLOTS_X_OFFSET = 7;
	public static final int ERROR_SLOT_COLOR = (CommonColors.TEXTURE_TINT_COLORS.pick(DyeColor.RED) & 0x00_FFFFFF) | 0xAA000000;
	private static final int DISABLED_FILTER_SLOT_COLOR = 0x80_000000;
	private static final int ERROR_TEXT_COLOR = CommonColors.TEXTURE_TINT_COLORS.pick(DyeColor.RED);
	public static final int HEIGHT_WITHOUT_STORAGE_SLOTS = 114;

	private UpgradeSettingsTabControl settingsTabControl;
	private final int numberOfUpgradeSlots;
	@Nullable
	private Button sortButton = null;
	@Nullable
	private ToggleButton<SortBy> sortByButton = null;

	private InventoryScrollPanel inventoryScrollPanel = null;
	private final Set<ToggleButton<Boolean>> upgradeSwitches = new HashSet<>();

	private final Map<Integer, UpgradeInventoryControlBase> inventoryControls = new LinkedHashMap<>();
	private final Map<UpgradeType<?>, UpgradeInventoryControlBase> storageInventoryControls = new LinkedHashMap<>();

	private static Function<StorageScreenBase<?>, ICraftingUIPart> craftingUIPartFactory = screen -> ICraftingUIPart.NOOP;
	private final ICraftingUIPart craftingUIPart;
	private final Consumer<StorageContainerMenuBase<?>> upgradeChangeListener = menu -> rebuildUpgradeControls();
	private boolean craftingTweakButtonsReady;
	private static ISlotDecorationRenderer slotDecorationRenderer = (guiGraphics, slot) -> {
	};

	protected StorageBackgroundProperties storageBackgroundProperties;
	@Nullable
	private Button transferToStorageButton;
	@Nullable
	private Button transferToInventoryButton;
	private int transferButtonsShiftX = 0;
	private int transferButtonsShiftY = 0;
	private SearchBox searchBox;
	private Label noResultsLabel;
	@Nullable
	private WidgetBase modalOverlay;
	private final Map<Slot, SlotWidget> slotWidgets = new IdentityHashMap<>();
	@Nullable
	private Slot hoveredSlot;
	private Predicate<ItemStack> stackFilter = stack -> searchBox == null || searchBox.getValue().isEmpty()
			|| (!stack.isEmpty() && stack.getHoverName().getString().toLowerCase().contains(searchBox.getValue().toLowerCase()));
	private int visibleSlotsCount;
	private boolean initializing = true;
	private int linkedStorageEndpointRoleIconX = -1;
	private int linkedStorageEndpointRoleIconY = -1;
	@Nullable
	private LinkedStorageEndpointRole linkedStorageEndpointRole;

	public static void setCraftingUIPartFactory(Function<StorageScreenBase<?>, ICraftingUIPart> factory) {
		craftingUIPartFactory = factory;
	}

	public static void setSlotDecorationRenderer(ISlotDecorationRenderer renderer) {
		slotDecorationRenderer = renderer;
	}

	protected StorageScreenBase(S menu, Inventory playerInventory, Component title) {
		super(menu, playerInventory, title, 176, 166);
		numberOfUpgradeSlots = getMenu().getNumberOfUpgradeSlots();
		visibleSlotsCount = getMenu().getNumberOfStorageInventorySlots();
		craftingUIPart = craftingUIPartFactory.apply(this);
		settingsTabControl = new UpgradeSettingsTabControl(new Position(0, 0), this, "");
		updateDimensionsAndSlotPositions(Minecraft.getInstance().getWindow().getGuiScaledHeight());
	}

	public ICraftingUIPart getCraftingUIAddition() {
		return craftingUIPart;
	}

	public boolean areCraftingTweakButtonsReady() {
		return craftingTweakButtonsReady;
	}

	public void addCraftingTweakButton(AbstractWidget button) {
		addRenderableWidget(button);
	}

	public void removeCraftingTweakButton(AbstractWidget button) {
		removeWidget(button);
	}

	@Override
	protected void rebuildWidgets() {
		craftingTweakButtonsReady = false;
		craftingUIPart.onCraftingSlotsHidden();
		super.rebuildWidgets();
	}

	@Override
	public void removed() {
		craftingTweakButtonsReady = false;
		craftingUIPart.onCraftingSlotsHidden();
		getMenu().clearUpgradeChangeListener(upgradeChangeListener);
		super.removed();
	}

	@Override
	public void resize(int width, int height) {
		updateDimensionsAndSlotPositions(height);
		super.resize(width, height);
		centerModalOverlay();
	}

	private void updateDimensionsAndSlotPositions(int height) {
		int displayableNumberOfRows = Math.min((height - HEIGHT_WITHOUT_STORAGE_SLOTS) / 18, getMenu().getNumberOfRows());
		int newImageHeight = HEIGHT_WITHOUT_STORAGE_SLOTS + getStorageInventoryHeight(displayableNumberOfRows);
		int baseSlots = getMenu().getNumberOfStorageInventorySlots() + getMenu().getColumnsTaken() * getMenu().getNumberOfRows();
		storageBackgroundProperties = InventoryLayout.getBaseColumns(baseSlots) == StorageBackgroundProperties.REGULAR_9_SLOT.getSlotsOnLine()
				? StorageBackgroundProperties.REGULAR_9_SLOT
				: StorageBackgroundProperties.REGULAR_12_SLOT;

		imageWidth = storageBackgroundProperties.getSlotsOnLine() * 18 + 14;
		updateStorageSlotsPositions();
		updateNoResultsLabel();
		if (displayableNumberOfRows < getMenu().getNumberOfRows()) {
			storageBackgroundProperties = storageBackgroundProperties == StorageBackgroundProperties.REGULAR_9_SLOT
					? StorageBackgroundProperties.WIDER_9_SLOT
					: StorageBackgroundProperties.WIDER_12_SLOT;
			imageWidth += 6;
		}
		imageHeight = newImageHeight;
		inventoryLabelY = imageHeight - 94;
		inventoryLabelX = 8 + storageBackgroundProperties.getPlayerInventoryXOffset();
		if (width > 0 && height > 0) {
			leftPos = (width - imageWidth) / 2;
			topPos = (height - imageHeight) / 2;
		}
		updatePlayerSlotsPositions();
		updateExtraSlotsPositions();
		updateUpgradeSlotsPositions();
		updateTransferButtonsPositions();
	}

	public int getInventoryLabelX() {
		return inventoryLabelX;
	}

	protected void updateExtraSlotsPositions() {
		// noop by default
	}

	protected int getStorageInventoryHeight(int displayableNumberOfRows) {
		return displayableNumberOfRows * 18;
	}

	@Override
	public Slot getSlot(int slotIndex) {
		return getMenu().getSlot(slotIndex);
	}

	protected void updateUpgradeSlotsPositions() {
		int yPosition = 6;
		for (int slotIndex = 0; slotIndex < numberOfUpgradeSlots; slotIndex++) {
			Slot slot = getMenu().getSlot(getMenu().getFirstUpgradeSlot() + slotIndex);
			slot.y = yPosition;
			yPosition += UPGRADE_SLOT_HEIGHT;
		}
	}

	private void updateNoResultsLabel() {
		if (noResultsLabel != null) {
			if (visibleSlotsCount == 0) {
				if (!renderables.contains(noResultsLabel)) {
					addRenderableWidget(noResultsLabel);
				}
			} else {
				removeWidget(noResultsLabel);
			}
		}
	}

	@Override
	public int getVisibleSlotsCount() {
		return visibleSlotsCount;
	}

	@Override
	public void setVisibleSlotsCount(int visibleSlotsCount) {
		this.visibleSlotsCount = visibleSlotsCount;
	}

	protected void updateStorageSlotsPositions() {
		int yPosition = 18;

		visibleSlotsCount = 0;
		int slotIndex = 0;
		while (slotIndex < getMenu().getNumberOfStorageInventorySlots()) {
			Slot slot = getMenu().getSlot(slotIndex);
			int lineIndex = visibleSlotsCount % getSlotsOnLine();
			slotIndex++;

			if (stackFilter.test(slot.getItem())) {
				slot.x = 8 + lineIndex * 18;
				slot.y = yPosition;
				visibleSlotsCount++;
				if (visibleSlotsCount % getSlotsOnLine() == 0) {
					yPosition += 18;
				}
			} else {
				slot.x = DISABLED_SLOT_X_POS;
			}
		}
	}

	@Override
	public Predicate<ItemStack> getStackFilter() {
		return stackFilter;
	}

	protected void updatePlayerSlotsPositions() {
		int playerInventoryXOffset = storageBackgroundProperties.getPlayerInventoryXOffset();

		int yPosition = inventoryLabelY + 12;

		for (int i = 0; i < 3; ++i) {
			for (int j = 0; j < 9; ++j) {
				int slotIndex = j + i * 9;
				int xPosition = playerInventoryXOffset + 8 + j * 18;
				Slot slot = getMenu().getSlot(getMenu().getNumberOfStorageInventorySlots() + slotIndex);
				slot.x = xPosition;
				slot.y = yPosition;
			}
			yPosition += 18;
		}

		yPosition += 4;

		for (int slotIndex = 0; slotIndex < 9; ++slotIndex) {
			int xPosition = playerInventoryXOffset + 8 + slotIndex * 18;
			Slot slot = getMenu().getSlot(getMenu().getNumberOfStorageInventorySlots() + 3 * 9 + slotIndex);
			slot.x = xPosition;
			slot.y = yPosition;
		}
	}

	@Override
	protected void init() {
		super.init();
		updateDimensionsAndSlotPositions(height);
		updateInventoryScrollPanel();
		craftingTweakButtonsReady = true;
		initUpgradeSettingsControl();
		initUpgradeInventoryControls();
		addUpgradeSwitches();
		getMenu().setUpgradeChangeListener(upgradeChangeListener);
		if (getMenu().getStorageWrapper().supportsItemContents() && shouldShowSortButtons()) {
			addSortButtons();
		}

		if (getMenu().getStorageWrapper().supportsItemContents()) {
			addTransferButtons();
			addSearchBox();
		}

		initializing = false;
	}

	private void rebuildUpgradeControls() {
		updateDimensionsAndSlotPositions(height);
		updateInventoryScrollPanel();
		updateNoResultsLabel();
		children().remove(settingsTabControl);
		craftingUIPart.onCraftingSlotsHidden();
		initUpgradeSettingsControl();
		initUpgradeInventoryControls();
		addUpgradeSwitches();
	}

	protected void addSearchBox() {
		int x = 7;
		int xEnd = getTitleLineEndBeforeSortButtons();
		int width = xEnd - x;

		searchBox = new SearchBox(new Position(leftPos + x, topPos + 5), new Dimension(width, 10), this);
		searchBox.setResponder(this::onSearchPhraseChange);
		if (getMenu().shouldKeepSearchPhrase()) {
			searchBox.setValue(getMenu().getSearchPhrase());
		}
		addWidget(searchBox);

		if (noResultsLabel != null) {
			removeWidget(noResultsLabel);
		}
		noResultsLabel = new Label(new Position(leftPos + 7, topPos + 18),
				Component.translatable(TranslationHelper.INSTANCE.translGui("label.no_search_results")));
		if (visibleSlotsCount == 0) {
			addRenderableWidget(noResultsLabel);
		}
	}

	private void onSearchPhraseChange(String searchPhrase) {
		if (!initializing) {
			getMenu().setSearchPhrase(searchPhrase);
		}
		updateSearchFilter(searchPhrase);
		if (inventoryScrollPanel != null) {
			inventoryScrollPanel.resetScrollDistance();
			inventoryScrollPanel.updateSlotsPosition();
		} else {
			updateStorageSlotsPositions();
		}
		updateNoResultsLabel();
	}

	private void updateSearchFilter(String searchPhrase) {
		if (searchPhrase.trim().isEmpty()) {
			stackFilter = stack -> true;
			return;
		}

		String[] searchTerms = searchPhrase.trim().split(" ");

		List<Predicate<ItemStack>> filters = new ArrayList<>();

		for (String searchTerm : searchTerms) {
			if (searchTerm.startsWith("@")) {
				String modName = searchTerm.substring(1).toLowerCase();
				filters.add(stack -> modName.isEmpty() || BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().contains(modName));
			} else if (searchTerm.startsWith("#")) {
				String tooltipKeyword = searchTerm.substring(1).toLowerCase();
				filters.add(stack -> getTooltipFromItem(minecraft, stack).stream().anyMatch(line -> line.getString().toLowerCase().contains(tooltipKeyword)));
			} else {
				filters.add(stack -> stack.getHoverName().getString().toLowerCase().contains(searchTerm.toLowerCase()));
			}
		}

		stackFilter = stack -> !stack.isEmpty() && filters.stream().allMatch(f -> f.test(stack));
	}

	private void addTransferButtons() {
		transferToStorageButton = new TransferButton(filterByContents -> getMenu().transferItemsToStorage(filterByContents),
				ButtonDefinitions.TRANSFER_TO_STORAGE, ButtonDefinitions.TRANSFER_TO_STORAGE_FILTERED);
		addRenderableWidget(transferToStorageButton);

		transferToInventoryButton = new TransferButton(filterByContents -> getMenu().transferItemsToPlayerInventory(filterByContents),
				ButtonDefinitions.TRANSFER_TO_INVENTORY, ButtonDefinitions.TRANSFER_TO_INVENTORY_FILTERED);
		addRenderableWidget(transferToInventoryButton);
		updateTransferButtonsPositions();
	}

	protected boolean shouldShowSortButtons() {
		return true;
	}

	private void updateInventoryScrollPanel() {
		if (inventoryScrollPanel != null) {
			removeWidget(inventoryScrollPanel);
		}

		int numberOfVisibleRows = getNumberOfVisibleRows();
		if (numberOfVisibleRows < getMenu().getNumberOfRows()) {
			inventoryScrollPanel = new InventoryScrollPanel(Minecraft.getInstance(), this, 0, getMenu().getNumberOfStorageInventorySlots(), getSlotsOnLine(),
					numberOfVisibleRows * 18, getGuiTop() + 17, getGuiLeft() + 7);
			addRenderableWidget(inventoryScrollPanel);
			inventoryScrollPanel.updateSlotsPosition();
		} else {
			inventoryScrollPanel = null;
		}
	}

	private void updateTransferButtonsPositions() {
		if (transferToStorageButton == null || transferToInventoryButton == null) {
			return;
		}
		transferToStorageButton
				.setPosition(new Position(leftPos + inventoryLabelX + 137 + transferButtonsShiftX, topPos + inventoryLabelY - 2 + transferButtonsShiftY));
		transferToInventoryButton
				.setPosition(new Position(leftPos + inventoryLabelX + 149 + transferButtonsShiftX, topPos + inventoryLabelY - 2 + transferButtonsShiftY));
	}

	public Optional<Position> getTransferToInventoryButtonPosition() {
		if (transferToInventoryButton == null) {
			return Optional.empty();
		}
		return Optional.of(new Position(transferToInventoryButton.getX(), transferToInventoryButton.getY()));
	}

	public void setTransferButtonsShift(int shiftX) {
		setTransferButtonsOffset(shiftX, 0);
	}

	public void setTransferButtonsOffset(int shiftX, int shiftY) {
		if (transferButtonsShiftX == shiftX && transferButtonsShiftY == shiftY) {
			return;
		}

		transferButtonsShiftX = shiftX;
		transferButtonsShiftY = shiftY;
		updateTransferButtonsPositions();
	}

	public void setExternalSearchPhrase(String searchPhrase) {
		String phrase = searchPhrase == null ? "" : searchPhrase;
		if (searchBox != null) {
			searchBox.setValue(phrase);
		} else {
			getMenu().setSearchPhrase(phrase);
			updateSearchFilter(phrase);
		}
	}

	public void setModalOverlay(@Nullable WidgetBase modalOverlay) {
		this.modalOverlay = modalOverlay;
		centerModalOverlay();
		setFocused(modalOverlay);
	}

	private void centerModalOverlay() {
		if (modalOverlay != null) {
			modalOverlay.setPosition(new Position((width - modalOverlay.getWidth()) / 2, (height - modalOverlay.getHeight()) / 2));
		}
	}

	private int getNumberOfVisibleRows() {
		return Math.min((imageHeight - HEIGHT_WITHOUT_STORAGE_SLOTS) / 18, getMenu().getNumberOfRows());
	}

	public int getSlotsOnLine() {
		return storageBackgroundProperties.getSlotsOnLine() - getMenu().getColumnsTaken();
	}

	private void initUpgradeInventoryControls() {
		inventoryControls.clear();
		storageInventoryControls.clear();
		if (!getMenu().isUpgradeColumnCountSynced()) {
			return;
		}
		storageInventoryControls.putAll(UpgradeGuiManager.getStorageUpgradeInventoryControls(this));
		if (getMenu().getColumnsTaken() == 0) {
			return;
		}

		int numberOfVisibleRows = getNumberOfVisibleRows();
		int scrollBarOffset = numberOfVisibleRows < getMenu().getNumberOfRows() ? 6 : 0;
		AtomicReference<Position> pos = new AtomicReference<>(new Position(SLOTS_X_OFFSET + getSlotsOnLine() * 18 + scrollBarOffset, SLOTS_Y_OFFSET));
		int height = numberOfVisibleRows * 18;
		for (Map.Entry<Integer, UpgradeContainerBase<?, ?>> entry : getMenu().getUpgradeContainers().entrySet()) {
			UpgradeContainerBase<?, ?> container = entry.getValue();
			UpgradeGuiManager.getInventoryControl(entry.getKey(), container, pos.get(), height, this).ifPresent(control -> {
				inventoryControls.put(entry.getKey(), control);
				pos.set(new Position(pos.get().x() + 36, pos.get().y()));
			});
		}
	}

	private void addUpgradeSwitches() {
		upgradeSwitches.forEach(this::removeWidget);
		children().removeAll(upgradeSwitches);
		upgradeSwitches.clear();
		int switchTop = topPos + 8;
		for (int slot = 0; slot < numberOfUpgradeSlots; slot++) {
			if (menu.canDisableUpgrade(slot)) {
				int finalSlot = slot;
				ToggleButton<Boolean> upgradeSwitch = new ToggleButton<>(new Position(leftPos - 22, switchTop), ButtonDefinitions.UPGRADE_SWITCH,
						button -> getMenu().setUpgradeEnabled(finalSlot, !getMenu().getUpgradeEnabled(finalSlot)),
						() -> getMenu().getUpgradeEnabled(finalSlot)) {
					@Override
					protected void extractWidget(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTicks) {
						if (menu.isUpgradeRunnable(finalSlot)) {
							super.extractWidget(guiGraphics, mouseX, mouseY, partialTicks);
						} else {
							GuiHelper.blit(guiGraphics, x, y, ButtonDefinitions.UPGRADE_SWITCH_INACTIVE.getForegroundTexture());
						}
					}

					@Override
					public void extractTooltip(Screen screen, GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
						if (menu.isUpgradeRunnable(finalSlot)) {
							super.extractTooltip(screen, guiGraphics, mouseX, mouseY);
						} else {
							if (isMouseOver(mouseX, mouseY)) {
								GuiHelper.extractTooltip(screen, guiGraphics, ButtonDefinitions.UPGRADE_SWITCH_INACTIVE.getTooltip(), mouseX, mouseY);
							}
						}
					}

					@Override
					protected void renderHoveredBackground(GuiGraphicsExtractor guiGraphics) {
						if (menu.isUpgradeRunnable(finalSlot)) {
							super.renderHoveredBackground(guiGraphics);
						} else {
							GuiHelper.blit(guiGraphics, x, y, ButtonDefinitions.UPGRADE_SWITCH_INACTIVE.getBackgroundTexture());
						}
					}
				};
				addRenderableWidget(upgradeSwitch);
				upgradeSwitches.add(upgradeSwitch);
			}
			switchTop += UPGRADE_SLOT_HEIGHT;
		}
	}

	private void addSortButtons() {
		SortButtonsPosition sortButtonsPosition = Config.CLIENT.sortButtonsPosition.get();
		if (sortButtonsPosition == SortButtonsPosition.HIDDEN) {
			return;
		}

		Position pos = getSortButtonsPosition(sortButtonsPosition);

		sortButton = new Button(new Position(pos.x(), pos.y()), ButtonDefinitions.SORT, button -> {
			if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				getMenu().sort();
				// noinspection ConstantConditions - by this point player can't be null
				Minecraft.getInstance().player.sendOverlayMessage(Component.literal("Sorted"));
			}
		});
		addRenderableWidget(sortButton);
		sortByButton = new ToggleButton<>(new Position(pos.x() + 12, pos.y()), ButtonDefinitions.SORT_BY, button -> {
			if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				getMenu().setSortBy(getMenu().getSortBy().next());
			}
		}, () -> getMenu().getSortBy());
		addRenderableWidget(sortByButton);
	}

	private Position getSortButtonsPosition(SortButtonsPosition sortButtonsPosition) {
		return switch (sortButtonsPosition) {
			case BELOW_UPGRADES -> new Position(leftPos - UPGRADE_INVENTORY_OFFSET - 2, topPos + getUpgradeHeightWithoutBottom() + UPGRADE_BOTTOM_HEIGHT + 2);
			case BELOW_UPGRADE_TABS -> new Position(settingsTabControl.getX() + 2, settingsTabControl.getY() + Math.max(0, settingsTabControl.getHeight() + 2));
			default -> new Position(leftPos + imageWidth - 31, topPos + 4);
		};
	}

	private void initUpgradeSettingsControl() {
		settingsTabControl = new UpgradeSettingsTabControl(new Position(leftPos + imageWidth, topPos + 4), this, getStorageSettingsTabTooltip());
		addWidget(settingsTabControl);
	}

	protected abstract String getStorageSettingsTabTooltip();

	public int getUpgradeHeight() {
		return getUpgradeHeightWithoutBottom() + UPGRADE_TOP_HEIGHT;
	}

	protected int getUpgradeHeightWithoutBottom() {
		return UPGRADE_BOTTOM_HEIGHT + numberOfUpgradeSlots * UPGRADE_SLOT_HEIGHT;
	}

	public Optional<Rect2i> getSortButtonsRectangle() {
		if (sortButton == null || sortByButton == null) {
			return Optional.empty();
		}
		return GuiHelper.getPositiveRectangle(sortButton.getX(), sortButton.getY(), sortByButton.getX() + sortByButton.getWidth() - sortButton.getX(),
				sortByButton.getY() + sortByButton.getHeight() - sortButton.getY());
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor guiGraphics) {
		int mouseX = guiGraphics.mouseX();
		int mouseY = guiGraphics.mouseY();
		float partialTicks = guiGraphics.partialTicks();
		if (menu.detectSettingsChangeAndReload()) {
			updateStorageSlotsPositions();
			updatePlayerSlotsPositions();
			updateExtraSlotsPositions();
			updateUpgradeSlotsPositions();
			updateInventoryScrollPanel();
			updateNoResultsLabel();
			children().remove(settingsTabControl);
			craftingUIPart.onCraftingSlotsHidden();
			initUpgradeSettingsControl();
			initUpgradeInventoryControls();
			addUpgradeSwitches();
			updateTransferButtonsPositions();
		}
		super.extractBackground(guiGraphics);
		settingsTabControl.extractRenderState(guiGraphics, mouseX, mouseY, partialTicks);
		extractBg(guiGraphics, partialTicks, mouseX, mouseY);
	}

	@Override
	public void extractContents(GuiGraphicsExtractor guiGraphics) {
		updateSlotWidgets(false);
		int mouseX = guiGraphics.mouseX();
		int mouseY = guiGraphics.mouseY();
		float partialTicks = guiGraphics.partialTicks();
		for (Renderable widget : renderables) {
			widget.extractRenderState(guiGraphics);
		}

		Matrix3x2fStack pose = guiGraphics.pose();
		pose.pushMatrix();
		pose.translate(leftPos, topPos);

		extractLabels(guiGraphics);

		pose.popMatrix();

		if (searchBox != null) {
			searchBox.extractRenderState(guiGraphics, mouseX, mouseY, partialTicks);
		}

		settingsTabControl.extractForeground(guiGraphics, mouseX, mouseY, partialTicks);
		extractTooltip(guiGraphics, mouseX, mouseY);
		extractErrorOverlay(guiGraphics);
		if (modalOverlay != null) {
			extractModalOverlay(guiGraphics, mouseX, mouseY, partialTicks);
		}
		renderDebugExclusionAreas(guiGraphics);
	}

	protected void renderDebugExclusionAreas(GuiGraphicsExtractor guiGraphics) {
		if (!GuiHelper.DEBUG_RENDER_EXCLUSION_AREAS) {
			return;
		}
		GuiHelper.renderDebugExclusionArea(guiGraphics, new Rect2i(leftPos, topPos, imageWidth, imageHeight), 0xFFFFFFFF);
		getUpgradeSlotsRectangle().ifPresent(area -> GuiHelper.renderDebugExclusionArea(guiGraphics, area, 0xFFFF4040));
		getUpgradeSettingsControl().getTabRectangles().forEach(area -> GuiHelper.renderDebugExclusionArea(guiGraphics, area, 0xFFFFFF00));
		getSortButtonsRectangle().ifPresent(area -> GuiHelper.renderDebugExclusionArea(guiGraphics, area, 0xFF40FF40));
	}

	private void extractModalOverlay(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTicks) {
		guiGraphics.fill(0, 0, width, height, 0x99000000);
		modalOverlay.extractRenderStateInLatePass(guiGraphics, mouseX, mouseY, partialTicks);
		modalOverlay.extractTooltip(this, guiGraphics, mouseX, mouseY);
	}

	@Nullable
	@Override
	protected SlotWidget getHoveredSlot() {
		double mouseX = minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
		double mouseY = minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
		return slotWidget(getHoveredSlot(mouseX, mouseY));
	}

	@Override
	protected void updateSlotWidgets() {
		updateSlotWidgets(true);
	}

	private void updateSlotWidgets(boolean force) {
		Set<Slot> allSlots = Collections.newSetFromMap(new IdentityHashMap<>());
		allSlots.addAll(menu.slots);
		allSlots.addAll(menu.upgradeSlots);
		boolean changed = slotWidgets.keySet().retainAll(allSlots) || force;
		List<SlotWidget> widgets = new ArrayList<>(allSlots.size());
		for (Slot slot : menu.upgradeSlots) {
			changed |= updateSlotWidget(widgets, slot);
		}
		for (Slot slot : menu.slots) {
			changed |= updateSlotWidget(widgets, slot);
		}
		if (changed) {
			quickCraftSlots.removeIf(widget -> !allSlots.contains(widget.slot()));
			setSlotWidgets(widgets);
		}
	}

	private boolean updateSlotWidget(List<SlotWidget> widgets, Slot slot) {
		SlotWidget widget = slotWidgets.get(slot);
		boolean changed = false;
		if (widget == null) {
			widget = new SlotWidget(slot, minecraft, imageWidth, leftPos, topPos, SlotWidget.defaultTooltip(minecraft));
			slotWidgets.put(slot, widget);
			changed = true;
		}
		int y = topPos + slot.y - 1;
		if (widget.getX() != leftPos + slot.x - 1 || widget.getY() != y) {
			widget.updateX(leftPos);
			widget.setY(y);
			changed = true;
		}
		widgets.add(widget);
		return changed;
	}

	@Nullable
	private SlotWidget slotWidget(@Nullable Slot slot) {
		if (slot != null && !slotWidgets.containsKey(slot)) {
			updateSlotWidgets(false);
		}
		return slotWidgets.get(slot);
	}

	@Nullable
	public Slot getHoveredSlot(double mouseX, double mouseY) {
		for (int i = 0; i < menu.upgradeSlots.size(); ++i) {
			Slot slot = menu.upgradeSlots.get(i);
			if (isHovering(slot, mouseX, mouseY) && slot.isActive()) {
				return slot;
			}
		}

		if (inventoryScrollPanel != null) {
			Optional<Slot> result = inventoryScrollPanel.getHoveredSlot(mouseX, mouseY);
			if (result.isPresent()) {
				Slot slot = result.get();
				return menu.isStorageInventorySlot(slot.index) && menu.isInaccessibleSlot(slot.index) ? null : slot;
			}
			for (Slot slot : menu.slots) {
				if (!menu.isStorageInventorySlot(slot) && isHovering(slot, mouseX, mouseY) && slot.isActive()) {
					return slot;
				}
			}
			return null;
		} else {
			for (Slot slot : menu.slots) {
				if (isHovering(slot, mouseX, mouseY) && slot.isActive()) {
					if (menu.isStorageInventorySlot(slot.index) && menu.isInaccessibleSlot(slot.index)) {
						return null;
					}
					return slot;
				}
			}
			return null;
		}
	}

	@Nullable
	public Slot findSlot(double mouseX, double mouseY) {
		return getHoveredSlot(mouseX, mouseY);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor guiGraphics) {
		int mouseX = guiGraphics.mouseX();
		int mouseY = guiGraphics.mouseY();
		extractStorageTitle(guiGraphics);
		guiGraphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, ARGB.opaque(4210752), false);
		extractUpgradeInventoryParts(guiGraphics, mouseX, mouseY);
		extractUpgradeSlots(guiGraphics, mouseX, mouseY);
		if (inventoryScrollPanel == null) {
			extractStorageInventorySlots(guiGraphics, mouseX, mouseY);
		}
		extractPlayerInventorySlots(guiGraphics, mouseX, mouseY);
	}

	private void extractStorageTitle(GuiGraphicsExtractor guiGraphics) {
		int titleMaxWidth = getTitleMaxWidth();
		int titleX = titleLabelX + getStorageTitleDecorationWidth();
		if (titleMaxWidth > 0 && Label.isTextTruncated(font, title, titleMaxWidth)) {
			guiGraphics.text(font, Label.getTruncatedText(font, title, titleMaxWidth), titleX, titleLabelY, ARGB.opaque(4210752), false);
		} else {
			guiGraphics.text(font, title, titleX, titleLabelY, ARGB.opaque(4210752), false);
		}
		extractStorageTitleDecoration(guiGraphics, titleLabelX, titleLabelY);
	}

	protected int getStorageTitleDecorationWidth() {
		return getLinkedStorageEndpointRole().isPresent() ? 14 : 0;
	}

	protected void extractStorageTitleDecoration(GuiGraphicsExtractor guiGraphics, int x, int y) {
		linkedStorageEndpointRole = getLinkedStorageEndpointRole().orElse(null);
		linkedStorageEndpointRoleIconX = x - 2;
		linkedStorageEndpointRoleIconY = y + (font.lineHeight - 16) / 2 - 1;
		if (linkedStorageEndpointRole != null) {
			LinkedStorageEndpointRoleRenderer.renderIcon(guiGraphics, linkedStorageEndpointRoleIconX, linkedStorageEndpointRoleIconY,
					linkedStorageEndpointRole);
		}
	}

	protected Optional<LinkedStorageEndpointRole> getLinkedStorageEndpointRole() {
		if (getMenu().getStorageWrapper() instanceof ILinkedStorageEndpointProvider endpointProvider) {
			return endpointProvider.getLinkedStorageEndpointRole();
		}
		return Optional.empty();
	}

	private int getTitleMaxWidth() {
		int titleLineEnd;
		if (searchBox != null) {
			titleLineEnd = searchBox.getX() + searchBox.getWidth() - leftPos - SearchBox.MIN_WIDTH - TITLE_CONTROL_PADDING;
		} else if (hasTitleLineSortButtons()) {
			titleLineEnd = sortButton.getX() - leftPos - 1 - TITLE_CONTROL_PADDING;
		} else {
			titleLineEnd = imageWidth - 7;
		}
		return Math.max(0, titleLineEnd - titleLabelX - getStorageTitleDecorationWidth());
	}

	private int getTitleLineEndBeforeSortButtons() {
		return hasTitleLineSortButtons() ? sortButton.getX() - leftPos - 1 : imageWidth - 7;
	}

	private boolean hasTitleLineSortButtons() {
		return Config.CLIENT.sortButtonsPosition.get() == SortButtonsPosition.TITLE_LINE_RIGHT && sortButton != null;
	}

	private void extractUpgradeInventoryParts(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
		inventoryControls.values().forEach(control -> control.extract(guiGraphics, mouseX, mouseY));
	}

	public Optional<UpgradeInventoryControlBase> getUpgradeInventoryControl(int upgradeSlot) {
		return Optional.ofNullable(inventoryControls.get(upgradeSlot));
	}

	private void extractStorageInventorySlots(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
		extractStorageInventorySlots(guiGraphics, mouseX, mouseY, true);
	}

	private boolean isStorageSlotRenderReplaced(int slotId) {
		return getAllInventoryControls().stream().anyMatch(control -> control.replacesSlotRender(slotId));
	}

	private List<UpgradeInventoryControlBase> getAllInventoryControls() {
		List<UpgradeInventoryControlBase> controls = new ArrayList<>(inventoryControls.values());
		controls.addAll(storageInventoryControls.values());
		return controls;
	}

	@Override
	public void extractStorageInventorySlots(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, boolean canShowHover) {
		extractSlotsList(guiGraphics, mouseX, mouseY, menu.slots, slot -> !isStorageSlotRenderReplaced(slot.index), canShowHover, 0,
				menu.getNumberOfStorageInventorySlots());
		storageInventoryControls.values().forEach(control -> control.extract(guiGraphics, mouseX, mouseY));
	}

	private void extractPlayerInventorySlots(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
		extractSlotsList(guiGraphics, mouseX, mouseY, menu.slots, slot -> true, true, menu.getNumberOfStorageInventorySlots(), menu.slots.size());
	}

	private void extractSlotsList(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, List<Slot> slots, Predicate<Slot> canShow, boolean canShowHover) {
		extractSlotsList(guiGraphics, mouseX, mouseY, slots, canShow, canShowHover, 0, slots.size());
	}

	private void extractSlotsList(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, List<Slot> slots, Predicate<Slot> canShow, boolean canShowHover,
			int startIndex, int endIndex) {
		Slot hoveredSlotBefore = hoveredSlot;
		hoveredSlot = getHoveredSlot(mouseX, mouseY);

		for (int i = startIndex; i < endIndex; i++) {
			Slot slot = slots.get(i);
			if (!canShow.test(slot)) {
				continue;
			}
			if (canShowHover && slot == hoveredSlot) {
				extractSlotHighlightBack(guiGraphics, slot);
			}
			extractSlot(guiGraphics, slot, mouseX, mouseY);
			if (canShowHover && slot == hoveredSlot) {
				extractSlotHighlightFront(guiGraphics, slot);
			}
		}

		if (hoveredSlotBefore != null && hoveredSlotBefore != hoveredSlot) {
			SlotWidget oldWidget = slotWidgets.get(hoveredSlotBefore);
			if (oldWidget != null) {
				oldWidget.onStopHovering();
			}
		}
	}

	private void extractUpgradeSlots(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
		extractSlotsList(guiGraphics, mouseX, mouseY, menu.upgradeSlots, slot -> slot.x != DISABLED_SLOT_X_POS, true);
	}

	protected void extractSlot(GuiGraphicsExtractor guiGraphics, Slot slot, int mouseX, int mouseY) {
		int i = slot.x;
		int j = slot.y;
		ItemStack stackToRender = slot.getItem();
		boolean flag = false;
		ItemStack carriedStack = getMenu().getCarried();
		String stackCountText = null;
		if (getMenu().isInfiniteSlot(slot.index)) {
			stackCountText = "∞";
		}

		SlotWidget widget = slotWidgets.get(slot);
		if (isQuickCrafting() && quickCraftSlots.contains(widget) && !carriedStack.isEmpty()) {
			if (quickCraftSlots.size() == 1) {
				return;
			}

			if (StorageContainerMenuBase.canItemQuickReplace(slot, carriedStack) && menu.canDragTo(slot)) {
				flag = true;
				int slotStackCount = stackToRender.isEmpty() ? 0 : stackToRender.getCount();
				int renderCount = StorageContainerMenuBase.getQuickCraftPlaceCount(slot, quickCraftSlots.size(), quickCraftingType, carriedStack)
						+ slotStackCount;
				int slotLimit = stackToRender.isEmpty() ? 64 : slot.getMaxStackSize(stackToRender);
				if (renderCount > slotLimit) {
					stackCountText = ChatFormatting.YELLOW + CountAbbreviator.abbreviate(slotLimit);
				}
				stackToRender = carriedStack.copyWithCount(renderCount);
			} else {
				quickCraftSlots.remove(widget);
				recalculateQuickCraftRemaining();
			}
		}
		if (stackToRender.isEmpty() && slot.isActive()) {
			renderSlotBackground(guiGraphics, slot, i, j);
		} else {
			extractStack(guiGraphics, i, j, stackToRender, flag, stackCountText);
			slotDecorationRenderer.renderDecoration(guiGraphics, slot);
		}

		if (slot instanceof IFilterSlot && !slot.isActive()) {
			extractSlotOverlay(guiGraphics, slot, DISABLED_FILTER_SLOT_COLOR);
		}
	}

	private void extractStack(GuiGraphicsExtractor guiGraphics, int x, int y, ItemStack itemstack, boolean flag, @Nullable String stackCountText) {
		if (flag) {
			guiGraphics.fill(x, y, x + 16, y + 16, -2130706433);
		}

		guiGraphics.item(itemstack, x, y);
		if (shouldUseSpecialCountRender(itemstack)) {
			guiGraphics.itemDecorations(font, itemstack, x, y, "");
			if (stackCountText == null) {
				stackCountText = CountAbbreviator.abbreviate(itemstack.getCount());
			}
			extractStackCount(guiGraphics, stackCountText, x, y);
		} else {
			guiGraphics.itemDecorations(font, itemstack, x, y, stackCountText);
		}
	}

	private void renderSlotBackground(GuiGraphicsExtractor guiGraphics, Slot slot, int i, int j) {
		Optional<ItemStack> memorizedStack = getMenu().getMemorizedStackInSlot(slot.index);
		if (getMenu().isStorageInventorySlot(slot)) {
			if (memorizedStack.isPresent()) {
				guiGraphics.item(memorizedStack.get(), i, j);
				drawStackOverlay(guiGraphics, i, j);
				return;
			} else if (!getMenu().getSlotFilterItem(slot.index).isEmpty()) {
				guiGraphics.item(getMenu().getSlotFilterItem(slot.index), i, j);
				drawStackOverlay(guiGraphics, i, j);
				return;
			}
		}
		Identifier icon = slot.getNoItemIcon();
		if (icon != null) {
			guiGraphics.blitSprite(GuiPipeline.TEXTURED, icon, i, j, 16, 16);
		}
	}

	private void drawStackOverlay(GuiGraphicsExtractor guiGraphics, int x, int y) {
		guiGraphics.blit(GuiPipeline.TEXTURED, GUI_CONTROLS, x, y, 77, 0, 16, 16, 256, 256);
	}

	private boolean shouldUseSpecialCountRender(ItemStack itemstack) {
		return itemstack.getCount() > 99;
	}

	private void extractSlotOverlay(GuiGraphicsExtractor guiGraphics, Slot slot, int slotColor) {
		extractSlotOverlay(guiGraphics, slot, slotColor, 0, 16);
	}

	private void extractSlotOverlay(GuiGraphicsExtractor guiGraphics, Slot slot, int slotColor, int yOffset, int height) {
		extractOverlay(guiGraphics, slotColor, slot.x, slot.y + yOffset, 16, height);
	}

	public void extractOverlay(GuiGraphicsExtractor guiGraphics, int slotColor, int xPos, int yPos, int width, int height) {
		guiGraphics.fillGradient(xPos, yPos, xPos + width, yPos + height, slotColor, slotColor);
	}

	protected void extractBg(GuiGraphicsExtractor guiGraphics, float partialTicks, int mouseX, int mouseY) {
		int x = (width - imageWidth) / 2;
		int y = (height - imageHeight) / 2;
		drawInventoryBg(guiGraphics, x, y, storageBackgroundProperties.getTextureName());
		if (inventoryScrollPanel == null) {
			drawSlotBg(guiGraphics, visibleSlotsCount);
		}
		drawUpgradeBackground(guiGraphics);
	}

	protected void drawSlotBg(GuiGraphicsExtractor guiGraphics, int x, int y, int visibleSlotsCount) {
		int slotsOnLine = getSlotsOnLine();
		int slotRows = visibleSlotsCount / slotsOnLine;
		int remainingSlots = visibleSlotsCount % slotsOnLine;
		GuiHelper.renderSlotsBackground(guiGraphics, x + SLOTS_X_OFFSET, y + SLOTS_Y_OFFSET, slotsOnLine, slotRows, remainingSlots);
	}

	private void drawSlotOverlays(GuiGraphicsExtractor guiGraphics) {
		Matrix3x2fStack pose = guiGraphics.pose();
		pose.pushMatrix();
		pose.translate(getGuiLeft(), getGuiTop());
		for (int slotNumber = 0; slotNumber < menu.getNumberOfStorageInventorySlots(); slotNumber++) {
			List<Integer> colors = menu.getSlotOverlayColors(slotNumber);
			if (!colors.isEmpty()) {
				int stripeHeight = 16 / colors.size();
				int i = 0;
				for (int slotColor : colors) {
					int yOffset = i * stripeHeight;
					extractSlotOverlay(guiGraphics, menu.getSlot(slotNumber), slotColor & 0x00_FFFFFF | 0x50_000000, yOffset,
							i == colors.size() - 1 ? 16 - yOffset : stripeHeight);
					i++;
				}
			}
		}
		pose.popMatrix();
	}

	protected void extractTooltip(GuiGraphicsExtractor guiGraphics, int x, int y) {
		getAllInventoryControls().forEach(control -> control.extractTooltip(this, guiGraphics, x, y));
		extractStorageTitleDecorationTooltip(guiGraphics, x, y);
		extractStorageTitleTooltip(guiGraphics, x, y);
		if (getMenu().getCarried().isEmpty() && hoveredSlot != null) {
			if (hoveredSlot.hasItem()) {
				ItemStack stack = hoveredSlot.getItem();
				guiGraphics.setTooltipForNextFrame(font, getTooltipFromContainerItem(stack), stack.getTooltipImage(), stack, x, y,
						stack.get(DataComponents.TOOLTIP_STYLE), 1);
			} else if (hoveredSlot instanceof INameableEmptySlot emptySlot && emptySlot.hasEmptyTooltip()) {
				guiGraphics.setComponentTooltipForNextFrame(font, Collections.singletonList(emptySlot.getEmptyTooltip()), x, y);
			}
		}
		if (getMenu().getCarried().isEmpty()) {
			settingsTabControl.extractTooltip(this, guiGraphics, x, y);
		}
		if (sortButton != null) {
			sortButton.extractTooltip(this, guiGraphics, x, y);
		}
		if (sortByButton != null) {
			sortByButton.extractTooltip(this, guiGraphics, x, y);
		}
		if (transferToStorageButton != null) {
			transferToStorageButton.extractTooltip(this, guiGraphics, x, y);
		}
		if (transferToInventoryButton != null) {
			transferToInventoryButton.extractTooltip(this, guiGraphics, x, y);
		}
		if (searchBox != null) {
			searchBox.extractTooltip(this, guiGraphics, x, y);
		}
		upgradeSwitches.forEach(us -> us.extractTooltip(this, guiGraphics, x, y));
	}

	protected void extractStorageTitleDecorationTooltip(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
		int iconX = leftPos + linkedStorageEndpointRoleIconX;
		int iconY = topPos + linkedStorageEndpointRoleIconY;
		if (linkedStorageEndpointRole != null && mouseX >= iconX && mouseX < iconX + 16 && mouseY >= iconY && mouseY < iconY + 16) {
			guiGraphics.setTooltipForNextFrame(font, List.of(LinkedStorageEndpointRoleRenderer.getDescription(linkedStorageEndpointRole)), Optional.empty(),
					mouseX, mouseY);
		}
	}

	private void extractStorageTitleTooltip(GuiGraphicsExtractor guiGraphics, int x, int y) {
		if (searchBox != null && searchBox.isExpandedOrFocused()) {
			return;
		}

		int titleMaxWidth = getTitleMaxWidth();
		int titleX = leftPos + titleLabelX + getStorageTitleDecorationWidth();
		int titleY = topPos + titleLabelY;
		if (Label.isTextTruncated(font, title, titleMaxWidth) && x >= titleX && x < titleX + titleMaxWidth && y >= titleY && y < titleY + font.lineHeight) {
			guiGraphics.setTooltipForNextFrame(font, List.of(title), Optional.empty(), x, y);
		}
	}

	protected List<Component> getTooltipFromContainerItem(ItemStack itemStack) {
		List<Component> ret = new ArrayList<>(getTooltipFromItem(minecraft, itemStack));
		if (hoveredSlot != null && hoveredSlot instanceof StorageInventorySlot && hoveredSlot.getMaxStackSize() != itemStack.getMaxStackSize()) {
			ret.add(Component.translatable(TranslationHelper.INSTANCE.translGuiTooltip("stack_count"), Component
					.literal(NumberFormat.getNumberInstance().format(itemStack.getCount())).withStyle(ChatFormatting.DARK_AQUA)
					.append(Component.literal(" / ").withStyle(ChatFormatting.GRAY)).append(Component
							.literal(NumberFormat.getNumberInstance().format(hoveredSlot.getMaxStackSize(itemStack))).withStyle(ChatFormatting.DARK_AQUA)))
					.withStyle(ChatFormatting.GRAY));
		}
		return ret;
	}

	public void drawInventoryBg(GuiGraphicsExtractor guiGraphics, int x, int y, Identifier textureName) {
		StorageGuiHelper.renderStorageBackground(new Position(x, y), guiGraphics, textureName, imageWidth, imageHeight - HEIGHT_WITHOUT_STORAGE_SLOTS);
	}

	private void drawUpgradeBackground(GuiGraphicsExtractor guiGraphics) {
		if (numberOfUpgradeSlots == 0) {
			return;
		}

		int heightWithoutBottom = getUpgradeHeightWithoutBottom();

		guiGraphics.blit(GuiPipeline.TEXTURED, GUI_CONTROLS, leftPos - UPGRADE_INVENTORY_OFFSET, topPos, 0, 0, UPGRADE_BACKGROUND_WIDTH, 4, 256, 256);
		guiGraphics.blit(GuiPipeline.TEXTURED, GUI_CONTROLS, leftPos - UPGRADE_INVENTORY_OFFSET, topPos + 4, 0, 4, UPGRADE_BACKGROUND_WIDTH - 1,
				heightWithoutBottom - 4, 256, 256);
		guiGraphics.blit(GuiPipeline.TEXTURED, GUI_CONTROLS, leftPos - UPGRADE_INVENTORY_OFFSET, topPos + heightWithoutBottom, 0, 198,
				UPGRADE_BACKGROUND_WIDTH - 1, UPGRADE_BOTTOM_HEIGHT, 256, 256);

		boolean previousHasSwitch = false;
		for (int slot = 0; slot < numberOfUpgradeSlots; slot++) {
			if (menu.canDisableUpgrade(slot)) {
				int y = topPos + 5 + slot * UPGRADE_SLOT_HEIGHT + (previousHasSwitch ? 1 : 0);

				guiGraphics.blit(GuiPipeline.TEXTURED, GUI_CONTROLS, leftPos - UPGRADE_INVENTORY_OFFSET - 4, y, 0, 204 + (previousHasSwitch ? 1 : 0), 7,
						18 - (previousHasSwitch ? 1 : 0), 256, 256);
				previousHasSwitch = true;
			} else {
				previousHasSwitch = false;
			}
		}
	}

	public UpgradeSettingsTabControl getUpgradeSettingsControl() {
		return settingsTabControl;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (modalOverlay != null) {
			modalOverlay.mouseReleased(event);
			return true;
		}

		for (UpgradeInventoryControlBase inventoryControl : getAllInventoryControls()) {
			if (inventoryControl.handleMouseReleased(event)) {
				return true;
			}
		}

		handleQuickMoveAll(event.x(), event.y(), event.button());

		return super.mouseReleased(event);
	}

	private void handleQuickMoveAll(double mouseX, double mouseY, int button) {
		Slot slot = getHoveredSlot(mouseX, mouseY);
		if (doubleclick && !getMenu().getCarried().isEmpty() && slot != null && button == InputConstants.MOUSE_BUTTON_LEFT
				&& menu.canTakeItemForPickAll(ItemStack.EMPTY, slot) && Minecraft.getInstance().hasShiftDown() && !lastQuickMoved.isEmpty()) {
			for (Slot slot2 : menu.slots) {
				tryQuickMoveSlot(button, slot, slot2);
			}
		}
	}

	private void tryQuickMoveSlot(int button, Slot slot, Slot slot2) {
		// noinspection ConstantConditions - by this point minecraft isn't null
		if (slot2.mayPickup(minecraft.player) && slot2.hasItem() && slot2.isSameInventory(slot)) {
			ItemStack slotItem = slot2.getItem();
			if (ItemStack.isSameItemSameComponents(lastQuickMoved, slotItem)) {
				if (menu.isStorageInventorySlot(slot2.index) && slotItem.getCount() > slotItem.getMaxStackSize()) {
					ClientPacketDistributor.sendToServer(new TransferFullSlotPayload(slot2.index));
				} else {
					slotClicked(slot2, slot2.index, getContainerClickButton(button), ContainerInput.QUICK_MOVE);
				}
			}
		}
	}

	@Override
	protected void slotClicked(@Nullable SlotWidget widget, int slotNumber, int mouseButton, ContainerInput type) {
		slotClicked(widget == null ? null : widget.slot(), slotNumber, mouseButton, type);
	}

	protected void slotClicked(@Nullable Slot slot, int slotNumber, int mouseButton, ContainerInput type) {
		if (type == ContainerInput.PICKUP_ALL && !menu.getSlotUpgradeContainer(slot).map(c -> c.allowsPickupAll(slot)).orElse(true)) {
			type = ContainerInput.PICKUP;
		}

		handleInventoryMouseClick(slotNumber, mouseButton, type);
	}

	private void handleInventoryMouseClick(int slotNumber, int mouseButton, ContainerInput type) {
		StorageContainerMenuBase<?> menu = getMenu();
		List<ItemStack> inventoryItems = new ArrayList<>(menu.slots.size());
		menu.slots.forEach(slot -> inventoryItems.add(slot.getItem().copy()));
		List<ItemStack> upgradeItems = new ArrayList<>(menu.upgradeSlots.size());
		menu.upgradeSlots.forEach(slot -> upgradeItems.add(slot.getItem().copy()));

		// noinspection ConstantConditions - by this point minecraft isn't null
		menu.clicked(slotNumber, mouseButton, type, minecraft.player);

		int inventorySlotsToCheck = Math.min(inventoryItems.size(), menu.getInventorySlotsSize());

		Int2ObjectMap<HashedStack> changedSlotStacks = new Int2ObjectOpenHashMap<>();

		for (int slotIndex = 0; slotIndex < inventorySlotsToCheck; slotIndex++) {
			ItemStack itemstack = inventoryItems.get(slotIndex);
			ItemStack slotStack = menu.getSlot(slotIndex).getItem();
			if (!ItemStack.matches(itemstack, slotStack)) {
				changedSlotStacks.put(slotIndex, HashedStack.create(slotStack, minecraft.getConnection().decoratedHashOpsGenenerator()));
			}
		}

		int lastChecked = 0;
		int upgradeSlotsToCheck = Math.min(menu.getUpgradeSlotsSize(), upgradeItems.size());

		for (; lastChecked < upgradeSlotsToCheck; lastChecked++) {
			ItemStack itemstack = upgradeItems.get(lastChecked);
			ItemStack slotStack = menu.getSlot(menu.getInventorySlotsSize() + lastChecked).getItem();
			if (!ItemStack.matches(itemstack, slotStack)) {
				break;
			}
		}

		for (int i = upgradeSlotsToCheck - 1; i >= lastChecked; i--) {
			ItemStack itemstack = upgradeItems.get(i);
			int slotIndex = menu.getInventorySlotsSize() + i;
			ItemStack slotStack = menu.getSlot(slotIndex).getItem();
			if (!ItemStack.matches(itemstack, slotStack)) {
				changedSlotStacks.put(slotIndex, HashedStack.create(slotStack, minecraft.getConnection().decoratedHashOpsGenenerator()));
			}
		}

		HashedStack hashedCarried = HashedStack.create(menu.getCarried(), minecraft.getConnection().decoratedHashOpsGenenerator());
		minecraft.player.connection.send(new ServerboundContainerClickPacket(menu.containerId, menu.getStateId(), Shorts.checkedCast(slotNumber),
				SignedBytes.checkedCast(mouseButton), type, changedSlotStacks, hashedCarried));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClicked) {
		double mouseX = event.x();
		double mouseY = event.y();
		if (modalOverlay != null) {
			if (modalOverlay.mouseClicked(event, doubleClicked)) {
				return true;
			}
			if (!modalOverlay.isMouseOver(mouseX, mouseY)) {
				setModalOverlay(null);
			}
			return true;
		}

		Slot slot = getHoveredSlot(mouseX, mouseY);
		for (UpgradeInventoryControlBase control : getAllInventoryControls()) {
			if (control.mouseClicked(mouseX, mouseY, event.button())) {
				return true;
			}
		}
		if (event.hasShiftDown() && event.hasControlDown() && slot != null && menu.isStorageInventorySlot(slot.index)
				&& event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			ClientPacketDistributor.sendToServer(new TransferFullSlotPayload(slot.index));
			return true;
		}
		GuiEventListener focused = getFocused();
		if (focused != null && !focused.isMouseOver(mouseX, mouseY) && (focused instanceof WidgetBase widgetBase)) {
			widgetBase.setFocused(false);
		}

		return superMouseClicked(event, doubleClicked);
	}

	// The only modification here is calling of the containerEventHandlerMouseClicked method
	private boolean superMouseClicked(MouseButtonEvent event, boolean doubleClicked) {
		if (containerEventHandlerMouseClicked(event, doubleClicked)) {
			return true;
		} else {
			InputConstants.Key mouseKey = InputConstants.Type.MOUSE.getOrCreate(event.button());
			boolean flag = this.minecraft.options.keyPickItem.isActiveAndMatches(mouseKey);
			Slot slot = this.getHoveredSlot(event.x(), event.y());
			SlotWidget widget = slotWidget(slot);
			this.doubleclick = this.lastClickSlotWidget == widget && doubleClicked;
			this.skipNextRelease = false;
			if (event.button() != InputConstants.MOUSE_BUTTON_LEFT && event.button() != InputConstants.MOUSE_BUTTON_RIGHT && !flag) {
				this.checkHotbarSwap(keyMapping -> keyMapping.matchesMouse(event));
			} else {
				boolean flag1 = this.hasClickedOutside(event.x(), event.y());
				if (slot != null) {
					flag1 = false;
				}

				int k = -1;
				if (slot != null) {
					k = slot.index;
				}

				if (flag1) {
					k = -999;
				}

				if (k != -1 && !this.isQuickCrafting()) {
					if (this.menu.getCarried().isEmpty()) {
						if (this.minecraft.options.keyPickItem.isActiveAndMatches(mouseKey)) {
							this.slotClicked(slot, k, getContainerClickButton(event.button()), ContainerInput.CLONE);
						} else {
							boolean flag2 = k != -999 && event.hasShiftDown();
							ContainerInput clicktype = ContainerInput.PICKUP;
							if (flag2) {
								this.lastQuickMoved = slot != null && slot.hasItem() ? slot.getItem().copy() : ItemStack.EMPTY;
								clicktype = ContainerInput.QUICK_MOVE;
							} else if (k == -999) {
								clicktype = ContainerInput.THROW;
							}

							this.slotClicked(slot, k, getContainerClickButton(event.button()), clicktype);
						}

						this.skipNextRelease = true;
					} else {
						this.setQuickCrafting(true);
						this.quickCraftingButton = getContainerClickButton(event.button());
						this.quickCraftSlots.clear();
						if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
							this.quickCraftingType = 0;
						} else if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
							this.quickCraftingType = 1;
						} else if (this.minecraft.options.keyPickItem.isActiveAndMatches(mouseKey)) {
							this.quickCraftingType = 2;
						}
					}
				}
			}

			this.lastClickSlotWidget = widget;
			return true;
		}
	}

	private static int getContainerClickButton(int button) {
		return switch (button) {
			case InputConstants.MOUSE_BUTTON_LEFT -> 0;
			case InputConstants.MOUSE_BUTTON_RIGHT -> 1;
			default -> button;
		};
	}

	private boolean containerEventHandlerMouseClicked(MouseButtonEvent event, boolean doubleClicked) {
		return getPointerControlAt(event.x(), event.y()).map(child -> {
			if (child.mouseClicked(event, doubleClicked)) {
				setFocused(child);
				if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
					setDragging(true);
				}
				return true;
			}
			return false;
		}).orElse(false);
	}

	private Optional<GuiEventListener> getPointerControlAt(double mouseX, double mouseY) {
		for (GuiEventListener child : children()) {
			if (!(child instanceof SlotGroup) && child.isMouseOver(mouseX, mouseY)) {
				return Optional.of(child);
			}
		}
		return Optional.empty();
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		double mouseX = event.x();
		double mouseY = event.y();
		if (modalOverlay != null) {
			modalOverlay.mouseDragged(event, dragX, dragY);
			return true;
		}

		for (GuiEventListener child : children()) {
			if (!(child instanceof SlotGroup) && child.isMouseOver(mouseX, mouseY) && child.mouseDragged(event, dragX, dragY)) {
				return true;
			}
		}
		Slot slot = getHoveredSlot(mouseX, mouseY);
		ItemStack itemstack = getMenu().getCarried();
		if (isQuickCrafting()) {
			SlotWidget widget = slotWidget(slot);
			if (slot != null && !itemstack.isEmpty() && (itemstack.getCount() > quickCraftSlots.size() || quickCraftingType == 2)
					&& StorageContainerMenuBase.canItemQuickReplace(slot, itemstack) && slot.mayPlace(itemstack) && menu.canDragTo(slot) && widget != null
					&& isAllowedSlotCombination(widget, itemstack)) {
				quickCraftSlots.add(widget);
				recalculateQuickCraftRemaining();
			}
			return true;
		}

		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (modalOverlay != null) {
			modalOverlay.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
			return true;
		}
		if (getPointerControlAt(mouseX, mouseY).filter(child -> child.mouseScrolled(mouseX, mouseY, scrollX, scrollY)).isPresent()) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (modalOverlay != null) {
			if (event.key() == SDLScancode.SDL_SCANCODE_ESCAPE) {
				setModalOverlay(null);
				return true;
			}
			modalOverlay.keyPressed(event);
			return true;
		}
		if (event.key() == SDLScancode.SDL_SCANCODE_ESCAPE && getFocused() instanceof TextBox && clearFocusedWidget()) {
			return true;
		}
		if (event.key() == SDLScancode.SDL_SCANCODE_ESCAPE && getFocused() instanceof WidgetBase) {
			clearFocusedWidget();
		}
		return super.keyPressed(event);
	}

	protected boolean isTextBoxFocused() {
		return getFocused() instanceof TextBox;
	}

	protected boolean clearFocusedWidget() {
		GuiEventListener focused = getFocused();
		if (focused instanceof WidgetBase widgetBase) {
			widgetBase.setFocused(false);
			setFocused(null);
			return true;
		}
		return false;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (modalOverlay != null) {
			modalOverlay.charTyped(event);
			return true;
		}
		return super.charTyped(event);
	}

	private boolean isAllowedSlotCombination(SlotWidget widget, ItemStack carried) {
		if (quickCraftSlots.isEmpty() || !(carried.getItem() instanceof UpgradeItemBase<?> upgradeItem) || upgradeItem.getInventoryColumnsTaken() == 0) {
			return true;
		}
		return quickCraftSlots.contains(widget) || (!(quickCraftSlots.iterator().next().slot() instanceof StorageContainerMenuBase.StorageUpgradeSlot)
				&& !(widget.slot() instanceof StorageContainerMenuBase.StorageUpgradeSlot));
	}

	@Override
	protected boolean hasClickedOutside(double mouseX, double mouseY) {
		return super.hasClickedOutside(mouseX, mouseY) && hasClickedOutsideOfUpgradeSlots(mouseX, mouseY) && hasClickedOutsideOfUpgradeSettings(mouseX, mouseY);
	}

	private boolean hasClickedOutsideOfUpgradeSettings(double mouseX, double mouseY) {
		return settingsTabControl.getTabRectangles().stream().noneMatch(r -> r.contains((int) mouseX, (int) mouseY));
	}

	private boolean hasClickedOutsideOfUpgradeSlots(double mouseX, double mouseY) {
		return !getUpgradeSlotsRectangle().map(r -> r.contains((int) mouseX, (int) mouseY)).orElse(false);
	}

	public Optional<Rect2i> getUpgradeSlotsRectangle() {
		if (numberOfUpgradeSlots == 0) {
			return Optional.empty();
		}
		int switchWidth = upgradeSwitches.isEmpty() ? 0 : 4;
		return GuiHelper.getPositiveRectangle(leftPos - UPGRADE_INVENTORY_OFFSET - switchWidth, topPos, UPGRADE_INVENTORY_OFFSET + switchWidth,
				getUpgradeHeightWithoutBottom() + UPGRADE_BOTTOM_HEIGHT);
	}

	private void extractStackCount(GuiGraphicsExtractor guiGraphics, String count, int x, int y) {
		Matrix3x2fStack pose = guiGraphics.pose();
		pose.pushMatrix();
		float scale = Math.min(1f, (float) 16 / font.width(count));
		if (scale < 1f) {
			pose.scale(scale, scale);
		}
		guiGraphics.text(font, count, (int) ((x + 19 - 2 - (font.width(count) * scale)) / scale), (int) ((y + 6 + 3 + (1 / (scale * scale) - 1)) / scale),
				ARGB.opaque(16777215), true);
		pose.popMatrix();
	}

	@Override
	protected void recalculateQuickCraftRemaining() {
		ItemStack carriedStack = getMenu().getCarried();
		if (!carriedStack.isEmpty() && isQuickCrafting()) {
			if (quickCraftingType == 2) {
				quickCraftingRemainder = carriedStack.getMaxStackSize();
			} else {
				quickCraftingRemainder = carriedStack.getCount();

				for (SlotWidget widget : quickCraftSlots) {
					Slot slot = widget.slot();
					ItemStack slotStack = slot.getItem();
					int slotStackCount = slotStack.isEmpty() ? 0 : slotStack.getCount();
					int maxStackSize = slot.getMaxStackSize(carriedStack);
					int quickCraftPlaceCount = Math.min(
							StorageContainerMenuBase.getQuickCraftPlaceCount(slot, quickCraftSlots.size(), quickCraftingType, carriedStack) + slotStackCount,
							maxStackSize);
					quickCraftingRemainder -= quickCraftPlaceCount - slotStackCount;
				}
			}
		}
	}

	private void extractErrorOverlay(GuiGraphicsExtractor guiGraphics) {
		menu.getErrorUpgradeSlotChangeResult().ifPresent(upgradeSlotChangeResult -> upgradeSlotChangeResult.getErrorMessage().ifPresent(overlayErrorMessage -> {
			Matrix3x2fStack pose = guiGraphics.pose();
			pose.pushMatrix();
			pose.translate(getGuiLeft(), getGuiTop());
			upgradeSlotChangeResult.errorUpgradeSlots().forEach(slotIndex -> {
				Slot upgradeSlot = menu.getSlot(menu.getFirstUpgradeSlot() + slotIndex);
				extractSlotOverlay(guiGraphics, upgradeSlot, ERROR_SLOT_COLOR);
			});
			Set<Integer> inventorySlotsHandledByControls = new HashSet<>();
			getAllInventoryControls().forEach(control -> {
				Set<Integer> controlErrorSlots = new HashSet<>();
				upgradeSlotChangeResult.errorInventorySlots().forEach(slotIndex -> {
					if (control.replacesSlotRender(slotIndex)) {
						controlErrorSlots.add(slotIndex);
					}
				});
				if (!controlErrorSlots.isEmpty()) {
					control.extractErrorOverlay(guiGraphics, controlErrorSlots);
					inventorySlotsHandledByControls.addAll(controlErrorSlots);
				}
			});
			upgradeSlotChangeResult.errorInventorySlots().stream().filter(slotIndex -> !inventorySlotsHandledByControls.contains(slotIndex))
					.forEach(slotIndex -> {
						Slot slot = menu.getSlot(slotIndex);
						// noinspection ConstantConditions
						if (slot != null) {
							extractSlotOverlay(guiGraphics, slot, ERROR_SLOT_COLOR);
						}
					});
			upgradeSlotChangeResult.errorInventoryParts().forEach(partIndex -> {
				UpgradeInventoryControlBase inventoryControl = inventoryControls.get(partIndex);
				if (inventoryControl != null) {
					inventoryControl.extractErrorOverlay(guiGraphics);
				}
			});
			pose.popMatrix();

			extractErrorMessage(guiGraphics, pose, overlayErrorMessage);
		}));
	}

	private void extractErrorMessage(GuiGraphicsExtractor guiGraphics, Matrix3x2fStack pose, Component overlayErrorMessage) {
		pose.pushMatrix();
		pose.translate((float) width / 2, (float) topPos + inventoryLabelY + 4);
		Font fontrenderer = Minecraft.getInstance().font;

		int tooltipWidth = font.width(overlayErrorMessage);

		List<FormattedCharSequence> wrappedTextLines = new ArrayList<>();
		int maxLineWidth = 260;
		if (tooltipWidth > maxLineWidth) {
			int wrappedTooltipWidth = 0;
			List<FormattedCharSequence> wrappedLine = font.split(overlayErrorMessage, maxLineWidth);

			for (FormattedCharSequence line : wrappedLine) {
				int lineWidth = font.width(line);
				if (lineWidth > wrappedTooltipWidth) {
					wrappedTooltipWidth = lineWidth;
				}
				wrappedTextLines.add(line);
			}
			tooltipWidth = wrappedTooltipWidth;
		} else {
			wrappedTextLines.add(overlayErrorMessage.getVisualOrderText());
		}

		int tooltipHeight = 8;
		if (wrappedTextLines.size() > 1) {
			tooltipHeight += 2 + (wrappedTextLines.size() - 1) * 10;
		}

		int leftX = -tooltipWidth / 2;

		TooltipRenderUtil.extractTooltipBackground(guiGraphics, leftX, 0, tooltipWidth, tooltipHeight, SophisticatedCore.getIdentifier("error"));
		GuiHelper.writeTooltipLines(guiGraphics, wrappedTextLines, fontrenderer, leftX, 0, ERROR_TEXT_COLOR);
		pose.popMatrix();
	}

	private void extractSlotHighlightBack(GuiGraphicsExtractor guiGraphics, Slot slot) {
		if (slot.isHighlightable()) {
			guiGraphics.blitSprite(GuiPipeline.TEXTURED, SLOT_HIGHLIGHT_BACK_SPRITE, slot.x - 4, slot.y - 4, 24, 24);
		}
	}

	private void extractSlotHighlightFront(GuiGraphicsExtractor guiGraphics, Slot slot) {
		if (slot.isHighlightable()) {
			guiGraphics.blitSprite(GuiPipeline.TEXTURED, SLOT_HIGHLIGHT_FRONT_SPRITE, slot.x - 4, slot.y - 4, 24, 24);
		}
	}

	@Override
	public boolean isMouseOverSlot(Slot slot, double mouseX, double mouseY) {
		return isHovering(slot, mouseX, mouseY);
	}

	protected boolean isHovering(Slot slot, double mouseX, double mouseY) {
		if (modalOverlay != null) {
			return false;
		}
		return super.isHovering(slot.x, slot.y, 16, 16, mouseX, mouseY) && getUpgradeSettingsControl().slotIsNotCoveredAt(slot, mouseX, mouseY);
	}

	@Override
	public int getTopY() {
		return getTopPos();
	}

	public int getGuiTop() {
		return getTopPos();
	}

	public int getGuiLeft() {
		return getLeftPos();
	}

	@Override
	public void drawSlotBg(GuiGraphicsExtractor guiGraphics, int visibleSlotsCount) {
		drawSlotBg(guiGraphics, (width - imageWidth) / 2, (height - imageHeight) / 2, visibleSlotsCount);
		drawSlotOverlays(guiGraphics);
		getMenu().getExtraSlots().forEach(slot -> GuiHelper.renderSlotsBackground(guiGraphics, slot.x + leftPos - 1, slot.y + topPos - 1, 1, 1));
	}

	@Override
	public int getLeftX() {
		return getGuiLeft();
	}

	@Override
	protected void containerTick() {
		super.containerTick();
		settingsTabControl.tick();
	}

	private class TransferButton extends Button {
		private final ButtonDefinition shiftDefinition;
		private final ButtonDefinition definition;

		public TransferButton(Consumer<Boolean> transferItems, ButtonDefinition shiftDefinition, ButtonDefinition definition) {
			super(new Position(leftPos, topPos), definition, button -> {
				if (button == InputConstants.MOUSE_BUTTON_LEFT) {
					transferItems.accept(!Minecraft.getInstance().hasShiftDown());
				}
			});
			this.shiftDefinition = shiftDefinition;
			this.definition = definition;
		}

		@Override
		protected void extractWidget(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTicks) {
			if (Minecraft.getInstance().hasShiftDown()) {
				if (shiftDefinition.getForegroundTexture() != null) {
					GuiHelper.blit(guiGraphics, x, y, shiftDefinition.getForegroundTexture());
				}
			} else {
				if (definition.getForegroundTexture() != null) {
					GuiHelper.blit(guiGraphics, x, y, definition.getForegroundTexture());
				}
			}
		}

		@Override
		protected List<Component> getTooltip() {
			if (Minecraft.getInstance().hasShiftDown()) {
				return shiftDefinition.getTooltip();
			} else {
				return definition.getTooltip();
			}
		}
	}
}
