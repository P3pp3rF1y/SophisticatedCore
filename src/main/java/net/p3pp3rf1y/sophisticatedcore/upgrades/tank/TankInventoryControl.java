package net.p3pp3rf1y.sophisticatedcore.upgrades.tank;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.fluid.FluidTintSource;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.p3pp3rf1y.sophisticatedcore.client.gui.StorageScreenBase;
import net.p3pp3rf1y.sophisticatedcore.client.gui.UpgradeInventoryControlBase;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.*;
import net.p3pp3rf1y.sophisticatedcore.util.FluidTooltipHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class TankInventoryControl extends UpgradeInventoryControlBase {
	private static final TextureBlitData OVERLAY = new TextureBlitData(GuiHelper.GUI_CONTROLS, Dimension.SQUARE_256, new UV(47, 30), new Dimension(16, 18));
	private static final TextureBlitData GHOST_OVERLAY = new TextureBlitData(GuiHelper.GUI_CONTROLS, new UV(77, 0), Dimension.SQUARE_16);
	private final int upgradeSlot;
	private final TankUpgradeContainer container;
	private final Position pos;
	private final int height;
	private final StorageScreenBase<?> screen;

	public TankInventoryControl(int upgradeSlot, TankUpgradeContainer container, Position pos, int height, StorageScreenBase<?> screen) {
		this.upgradeSlot = upgradeSlot;
		this.container = container;
		this.pos = pos;
		this.height = height;
		this.screen = screen;
	}

	@Override
	public void extract(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
		renderTank(guiGraphics, getTankLeft(), pos.y(), height, container.getContents(), container.getTankCapacity());
	}

	public static void renderTank(GuiGraphicsExtractor guiGraphics, int x, int y, int height, FluidStack contents, int capacity) {
		renderTank(guiGraphics, x, y, height, contents, capacity, SimpleFluidContent.EMPTY);
	}

	public static void renderTank(GuiGraphicsExtractor guiGraphics, int x, int y, int height, FluidStack contents, int capacity,
			SimpleFluidContent remembered) {
		if (contents.isEmpty() && !remembered.isEmpty()) {
			renderTank(guiGraphics, x, y, height, remembered.copy(), 0.5F, true);
		} else {
			FluidStack displayed = capacity > 0 ? contents : FluidStack.EMPTY;
			float fillRatio = displayed.isEmpty() ? 0 : (float) displayed.getAmount() / capacity;
			renderTank(guiGraphics, x, y, height, displayed, fillRatio, false);
		}
	}

	private static void renderTank(GuiGraphicsExtractor guiGraphics, int x, int y, int height, FluidStack contents, float fillRatio, boolean preview) {
		GuiHelper.blit(guiGraphics, x, y, GuiHelper.BAR_BACKGROUND_TOP, 18, height < 36 ? height / 2 : 18);
		int yOffset = 18;
		for (int remaining = height - 36; remaining > 0; remaining -= 18) {
			int sectionHeight = Math.min(18, remaining);
			GuiHelper.blit(guiGraphics, x, y + yOffset, GuiHelper.BAR_BACKGROUND_MIDDLE, 18, sectionHeight);
			yOffset += sectionHeight;
		}
		GuiHelper.blit(guiGraphics, x, y + (height < 36 ? height / 2 : yOffset), GuiHelper.BAR_BACKGROUND_BOTTOM, 18, height < 36 ? height / 2 : 18);

		int fluidX = x + 1;
		int fluidY = y + 1;
		int interiorHeight = height - 2;
		int displayHeight = (int) (interiorHeight * fillRatio);
		boolean hasFluid = !contents.isEmpty();
		if (hasFluid) {
			fluidY += contents.getFluid().builtInRegistryHolder().is(Tags.Fluids.LIGHTER_THAN_AIR) ? 0 : interiorHeight - displayHeight;
			extractFluid(guiGraphics, fluidX, fluidY, displayHeight, contents);
		}

		for (yOffset = 0; yOffset < height; yOffset += 18) {
			GuiHelper.blit(guiGraphics, fluidX, y + yOffset, OVERLAY, OVERLAY.getWidth(), Math.min(18, height - yOffset));
		}

		if (preview && hasFluid) {
			int tileHeight = GHOST_OVERLAY.getHeight();
			for (int offset = 0; offset < displayHeight; offset += tileHeight) {
				GuiHelper.blit(guiGraphics, fluidX, fluidY + offset, GHOST_OVERLAY, GHOST_OVERLAY.getWidth(), Math.min(tileHeight, displayHeight - offset));
			}
		}
	}

	private int getTankLeft() {
		return pos.x() + 9;
	}

	public Rect2i getFluidBounds() {
		return new Rect2i(screen.getGuiLeft() + getTankLeft() + 1, screen.getGuiTop() + pos.y() + 1, 16, height - 2);
	}

	@Override
	public boolean handleMouseReleased(MouseButtonEvent event) {
		if (event.x() < screen.getGuiLeft() + getTankLeft() || event.x() >= screen.getGuiLeft() + getTankLeft() + 18 || event.y() < screen.getGuiTop() + pos.y()
				|| event.y() >= screen.getGuiTop() + pos.y() + height) {
			return false;
		}

		ItemStack cursorStack = screen.getMenu().getCarried();
		if (cursorStack.getCount() > 1) {
			return false;
		}

		ClientPacketDistributor.sendToServer(new TankClickPayload(upgradeSlot));

		return true;
	}

	@Override
	public void extractErrorOverlay(GuiGraphicsExtractor guiGraphics) {
		screen.extractOverlay(guiGraphics, StorageScreenBase.ERROR_SLOT_COLOR, getTankLeft() + 1, pos.y() + 1, 16, height - 2);
	}

	@Override
	public void extractTooltip(StorageScreenBase<?> screen, GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
		FluidStack contents = container.getContents();
		int capacity = container.getTankCapacity();
		if (contents.isEmpty()) {
			contents = FluidStack.EMPTY;
		}

		Rect2i bounds = getFluidBounds();
		if (mouseX >= bounds.getX() && mouseX < bounds.getX() + bounds.getWidth() && mouseY >= bounds.getY() && mouseY < bounds.getY() + bounds.getHeight()) {
			List<Component> tooltip = new ArrayList<>();
			if (!contents.isEmpty()) {
				tooltip.add(contents.getHoverName());
			}
			tooltip.add(FluidTooltipHelper.getContentsTooltip(contents, capacity));
			guiGraphics.setTooltipForNextFrame(screen.getFont(), tooltip, Optional.empty(), mouseX, mouseY);
		}
	}

	private static void extractFluid(GuiGraphicsExtractor guiGraphics, int x, int y, int height, FluidStack contents) {
		FluidState fluidState = contents.getFluid().defaultFluidState();
		FluidModel fluidModel = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluidState);
		TextureAtlasSprite still = fluidModel.stillMaterial().sprite();
		int color = fluidModel.tintSource() instanceof FluidTintSource fluidTintSource
				? fluidTintSource.colorAsStack(contents)
				: fluidModel.tintSource() != null ? fluidModel.tintSource().color(fluidState.createLegacyBlock()) : -1;
		GuiHelper.renderTiledSprite(guiGraphics, still, color, x, y, height);
	}
}
