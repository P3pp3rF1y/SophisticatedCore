package net.p3pp3rf1y.sophisticatedcore.client.render;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.*;
import net.p3pp3rf1y.sophisticatedcore.upgrades.IUpgradeWrapper;
import net.p3pp3rf1y.sophisticatedcore.util.CountAbbreviator;
import net.p3pp3rf1y.sophisticatedcore.util.FluidTooltipHelper;
import net.p3pp3rf1y.sophisticatedcore.util.InventoryHelper;
import org.jspecify.annotations.Nullable;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public abstract class ClientStorageContentsTooltipBase implements ClientTooltipComponent {
	private static final int REFRESH_INTERVAL = 20;
	private static final String STORAGE_ITEM = "storage";
	protected static long lastRequestTime = 0;
	@Nullable
	private static UUID storageUuid = null;
	private static List<IUpgradeWrapper> upgrades = new ArrayList<>();
	private static List<ItemStack> sortedContents = new ArrayList<>();
	private static final List<Component> tooltipLines = new ArrayList<>();
	private static int height = 0;
	private static int width = 0;
	private static boolean shouldRefreshContents = true;
	@Nullable
	private IStorageWrapper tooltipWrapper;

	public static void refreshContents() {
		shouldRefreshContents = true;
	}

	private void initContents(LocalPlayer player, IStorageWrapper wrapper) {
		UUID newUuid = getContentsRequestUuid(wrapper).orElse(null);
		if (!Objects.equals(storageUuid, newUuid)) {
			if (!usesGroupRequestTiming()) {
				setLastRequestTime(0);
			}
			storageUuid = newUuid;
			setShouldRefreshContents(true);
		}
		if (storageUuid != null) {
			requestContents(player, storageUuid);
		}
		refreshContents(wrapper);
	}

	@SuppressWarnings("java:S2696")
	protected void setLastRequestTime(long lastRequestTime) {
		ClientStorageContentsTooltipBase.lastRequestTime = lastRequestTime;
	}

	protected long getLastRequestTime() {
		return lastRequestTime;
	}

	protected Optional<UUID> getContentsRequestUuid(IStorageWrapper wrapper) {
		return wrapper.getContentsUuid();
	}

	private void requestContents(LocalPlayer player, UUID requestUuid) {
		if (shouldRequestContents(requestUuid, player.level().getGameTime())) {
			setLastRequestTime(player.level().getGameTime());
			sendInventorySyncRequest(requestUuid);
		}
	}

	protected boolean shouldRequestContents(UUID requestUuid, long gameTime) {
		return getLastRequestTime() + REFRESH_INTERVAL < gameTime;
	}

	protected boolean usesGroupRequestTiming() {
		return false;
	}

	protected abstract void sendInventorySyncRequest(UUID uuid);

	protected abstract IStorageWrapper getTooltipStorageWrapper();

	protected boolean isTooltipStorageWrapperStale() {
		return false;
	}

	private void prepareContents() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			boolean stale = tooltipWrapper != null && isTooltipStorageWrapperStale();
			if (tooltipWrapper == null || stale) {
				tooltipWrapper = getTooltipStorageWrapper();
				if (stale) {
					setShouldRefreshContents(true);
				}
			}
			initContents(player, tooltipWrapper);
		}
	}

	private void refreshContents(IStorageWrapper wrapper) {
		if (shouldRefreshContents()) {
			setShouldRefreshContents(false);
			sortedContents.clear();
			upgrades.clear();
			tooltipLines.clear();
			if (storageUuid != null) {
				refreshTooltipStorageWrapper(wrapper);
				sortedContents = InventoryHelper.getCompactedStacksSortedByCount(wrapper.getInventoryHandler());
				upgrades = new ArrayList<>(wrapper.getUpgradeHandler().getSlotWrappers().values());
				addMultiplierTooltip(wrapper);
				addFluidTooltip(wrapper);
				addEnergyTooltip(wrapper);
			}
			if (upgrades.isEmpty() && sortedContents.isEmpty()) {
				tooltipLines
						.add(Component.translatable(TranslationHelper.INSTANCE.translItemTooltip(STORAGE_ITEM) + ".empty").withStyle(ChatFormatting.YELLOW));
			}

			calculateHeight();
			calculateWidth();
		}
	}

	@SuppressWarnings("java:S2696")
	protected void setShouldRefreshContents(boolean shouldRefreshContents) {
		ClientStorageContentsTooltipBase.shouldRefreshContents = shouldRefreshContents;
	}

	protected void refreshTooltipStorageWrapper(IStorageWrapper wrapper) {
		wrapper.onContentsUpdated();
	}

	protected boolean shouldRefreshContents() {
		return shouldRefreshContents;
	}

	private void calculateWidth() {
		int upgradesWidth = calculateUpgradesWidth();
		int contentsWidth = calculateContentsWidth();
		int tooltipContentsWidth = calculateTooltipLinesWidth();
		int stacksWidth = Math.max(upgradesWidth, contentsWidth);
		width = Math.max(stacksWidth, tooltipContentsWidth);
	}

	private int calculateTooltipLinesWidth() {
		return tooltipLines.stream().map(this::getTooltipWidth).max(Comparator.naturalOrder()).orElse(0);
	}

	private int calculateUpgradesWidth() {
		int upgradesWidth = 0;
		for (IUpgradeWrapper upgradeWrapper : upgrades) {
			upgradesWidth += (upgradeWrapper.canBeDisabled() ? 4 : 0) + DEFAULT_STACK_WIDTH;
		}
		return upgradesWidth;
	}

	private int calculateContentsWidth() {
		Font fontRenderer = Minecraft.getInstance().font;
		int contentsWidth = 0;
		for (int i = 0; i < sortedContents.size() && i < MAX_STACKS_ON_LINE; i++) {
			int countWidth = getStackCountWidth(fontRenderer, sortedContents.get(i));
			contentsWidth += Math.max(countWidth, DEFAULT_STACK_WIDTH);
		}

		return contentsWidth;
	}

	private int getStackCountWidth(Font fontRenderer, ItemStack stack) {
		return fontRenderer.width(CountAbbreviator.abbreviate(stack.getCount())) + COUNT_PADDING;
	}

	private int getTooltipWidth(Component component) {
		return Minecraft.getInstance().font.width(component.getVisualOrderText());
	}

	private void addMultiplierTooltip(IStorageWrapper wrapper) {
		double multiplier = wrapper.getInventoryHandler().getStackSizeMultiplier();
		if (multiplier > 1) {
			DecimalFormat df = new DecimalFormat("0.###");

			tooltipLines.add(Component.translatable(TranslationHelper.INSTANCE.translItemTooltip(STORAGE_ITEM) + ".stack_multiplier",
					Component.literal(df.format(multiplier)).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GREEN));
		}
	}

	private void addEnergyTooltip(IStorageWrapper wrapper) {
		wrapper.getEnergyHandler()
				.ifPresent(energyStorage -> tooltipLines.add(Component
						.translatable(getEnergyTooltipTranslation(),
								Component.literal(CountAbbreviator.abbreviate(energyStorage.getAmountAsInt())).withStyle(ChatFormatting.WHITE))
						.withStyle(ChatFormatting.RED)));
	}

	protected String getEnergyTooltipTranslation() {
		return TranslationHelper.INSTANCE.translItemTooltip(STORAGE_ITEM) + ".energy";
	}

	private void addFluidTooltip(IStorageWrapper wrapper) {
		wrapper.getFluidHandler().ifPresent(fluidHandler -> {
			for (int tank = 0; tank < fluidHandler.size(); tank++) {
				FluidResource fluid = fluidHandler.getResource(tank);
				if (fluid.isEmpty()) {
					tooltipLines.add(Component.translatable(getEmptyFluidTooltipTranslation()).withStyle(ChatFormatting.BLUE));
				} else {
					tooltipLines.add(FluidTooltipHelper.getFluidTooltip(fluid.toStack(fluidHandler.getAmountAsInt(tank)), getFluidTooltipTranslation()));
				}
			}
		});
	}

	protected String getFluidTooltipTranslation() {
		return TranslationHelper.INSTANCE.translItemTooltip(STORAGE_ITEM) + ".fluid";
	}

	protected String getEmptyFluidTooltipTranslation() {
		return TranslationHelper.INSTANCE.translItemTooltip(STORAGE_ITEM) + ".fluid_empty";
	}

	private void calculateHeight() {
		int upgradesHeight = upgrades.isEmpty() ? 0 : 32;
		int inventoryHeight = sortedContents.isEmpty() ? 0 : 12 + (1 + (sortedContents.size() - 1) / MAX_STACKS_ON_LINE) * 20;
		int totalHeight = upgradesHeight + inventoryHeight + tooltipLines.size() * 10;
		height = totalHeight > 0 ? totalHeight : 12;
	}

	private static final TextureBlitData UPGRADE_ON = new TextureBlitData(GuiHelper.ICONS, Dimension.SQUARE_256, new UV(4, 128), Dimension.RECTANGLE_4_10);
	private static final TextureBlitData UPGRADE_OFF = new TextureBlitData(GuiHelper.ICONS, Dimension.SQUARE_256, new UV(0, 128), Dimension.RECTANGLE_4_10);
	private static final int MAX_STACKS_ON_LINE = 9;
	private static final int DEFAULT_STACK_WIDTH = 18;
	private static final int COUNT_PADDING = 2;

	@Override
	public int getWidth(Font font) {
		prepareContents();
		return width;
	}

	@Override
	public int getHeight(Font font) {
		prepareContents();
		return height;
	}

	protected void extractTooltip(Font font, int leftX, int topY, GuiGraphicsExtractor guiGraphics) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null) {
			return;
		}

		prepareContents();
		renderComponent(font, leftX, topY, guiGraphics, minecraft);
	}

	private void renderComponent(Font font, int leftX, int topY, GuiGraphicsExtractor guiGraphics, Minecraft minecraft) {
		for (Component tooltipLine : tooltipLines) {
			topY = renderTooltipLine(guiGraphics, leftX, topY, font, tooltipLine);
		}
		renderContentsTooltip(minecraft, font, leftX, topY, guiGraphics);
	}

	private void renderContentsTooltip(Minecraft minecraft, Font font, int leftX, int topY, GuiGraphicsExtractor guiGraphics) {
		if (!upgrades.isEmpty()) {
			topY = renderTooltipLine(guiGraphics, leftX, topY, font,
					Component.translatable(TranslationHelper.INSTANCE.translItemTooltip(STORAGE_ITEM) + ".upgrades").withStyle(ChatFormatting.YELLOW));
			topY = renderUpgrades(guiGraphics, leftX, topY);
		}
		if (!sortedContents.isEmpty()) {
			topY = renderTooltipLine(guiGraphics, leftX, topY, font,
					Component.translatable(TranslationHelper.INSTANCE.translItemTooltip(STORAGE_ITEM) + ".inventory").withStyle(ChatFormatting.YELLOW));
			renderContents(minecraft, leftX, topY, guiGraphics, font);
		}
	}

	private int renderTooltipLine(GuiGraphicsExtractor guiGraphics, int leftX, int topY, Font font, Component tooltip) {
		guiGraphics.text(font, tooltip, leftX, topY, ARGB.opaque(0xFFFFFF));
		return topY + 10;
	}

	private int renderUpgrades(GuiGraphicsExtractor guiGraphics, int leftX, int topY) {
		int x = leftX;
		for (IUpgradeWrapper upgradeWrapper : upgrades) {
			if (upgradeWrapper.canBeDisabled()) {
				GuiHelper.blit(guiGraphics, x, topY + 3, upgradeWrapper.isEnabled() ? UPGRADE_ON : UPGRADE_OFF);
				x += 4;
			}
			guiGraphics.item(upgradeWrapper.getUpgradeStack(), x, topY);
			x += DEFAULT_STACK_WIDTH;
		}
		topY += 20;
		return topY;
	}

	private void renderContents(Minecraft minecraft, int leftX, int topY, GuiGraphicsExtractor guiGraphics, Font font) {
		int x = leftX;
		for (int i = 0; i < sortedContents.size(); i++) {
			int y = topY + i / MAX_STACKS_ON_LINE * 20;
			if (i % MAX_STACKS_ON_LINE == 0) {
				x = leftX;
			}
			ItemStack stack = sortedContents.get(i);
			int stackWidth = Math.max(getStackCountWidth(minecraft.font, stack), DEFAULT_STACK_WIDTH);
			int xOffset = stackWidth - DEFAULT_STACK_WIDTH;
			guiGraphics.item(stack, x + xOffset, y);
			guiGraphics.itemDecorations(font, stack, x + xOffset, y, CountAbbreviator.abbreviate(stack.getCount()));
			x += stackWidth;
		}
	}
}
