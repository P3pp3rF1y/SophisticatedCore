package net.p3pp3rf1y.sophisticatedcore.settings;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import net.minecraft.world.item.DyeColor;
import net.p3pp3rf1y.sophisticatedcore.client.gui.controls.ButtonBase;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.Dimension;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.GuiHelper;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.Position;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.TranslationHelper;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static net.p3pp3rf1y.sophisticatedcore.client.gui.utils.GuiHelper.DEFAULT_BUTTON_BACKGROUND;
import static net.p3pp3rf1y.sophisticatedcore.client.gui.utils.GuiHelper.DEFAULT_BUTTON_HOVERED_BACKGROUND;

public class ColorToggleButton extends ButtonBase {
	private static final DyeColor[] DYE_VALUES = DyeColor.values();
	private static final List<Component> TOOLTIP = new ImmutableList.Builder<Component>()
			.add(Component.translatable(TranslationHelper.INSTANCE.translSettingsButton("toggle_color"))).addAll(TranslationHelper.INSTANCE
					.getTranslatedLines(TranslationHelper.INSTANCE.translSettingsButton("toggle_color_detail"), null, ChatFormatting.GRAY))
			.build();

	private final Supplier<DyeColor> getColor;
	private final Consumer<DyeColor> setColor;

	public ColorToggleButton(Position position, Supplier<DyeColor> getColor, Consumer<DyeColor> setColor) {
		super(position, Dimension.SQUARE_18, b -> {
		});
		this.getColor = getColor;
		this.setColor = setColor;
		setOnClick(this::onClick);
	}

	private void onClick(int button) {
		toggleColor(button);
	}

	private void toggleColor(int button) {
		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			setColor.accept(nextColor(getColor.get()));
		} else if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
			setColor.accept(previousColor(getColor.get()));
		}
	}

	private DyeColor nextColor(DyeColor color) {
		return DYE_VALUES[(color.ordinal() + 1) % DYE_VALUES.length];
	}

	private DyeColor previousColor(DyeColor color) {
		return DYE_VALUES[(color.ordinal() - 1 + DYE_VALUES.length) % DYE_VALUES.length];
	}

	@Override
	protected void extractBg(GuiGraphicsExtractor guiGraphics, Minecraft minecraft, int mouseX, int mouseY) {
		if (isMouseOver(mouseX, mouseY)) {
			GuiHelper.blit(guiGraphics, x, y, DEFAULT_BUTTON_HOVERED_BACKGROUND);
		} else {
			GuiHelper.blit(guiGraphics, x, y, DEFAULT_BUTTON_BACKGROUND);
		}
	}

	@Override
	protected void extractWidget(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTicks) {
		int color = CommonColors.TEXTURE_TINT_COLORS.pick(getColor.get()) | (200 << 24);
		guiGraphics.fillGradient(x + 3, y + 3, x + 15, y + 15, color, color);
	}

	@Override
	public void extractTooltip(Screen screen, GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY) {
		super.extractTooltip(screen, guiGraphics, mouseX, mouseY);
		if (isMouseOver(mouseX, mouseY)) {
			guiGraphics.setTooltipForNextFrame(screen.getFont(), TOOLTIP, Optional.empty(), mouseX, mouseY);
		}
	}

	@Override
	public void updateNarration(NarrationElementOutput narrationElementOutput) {
		// TODO add narration
	}
}
