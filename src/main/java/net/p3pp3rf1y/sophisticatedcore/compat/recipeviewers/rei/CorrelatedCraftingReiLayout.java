package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.rei;

import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.gui.DisplayRenderer;
import me.shedaniel.rei.api.client.gui.widgets.Slot;
import me.shedaniel.rei.api.client.gui.widgets.Widget;
import me.shedaniel.rei.api.client.registry.category.CategoryRegistry;
import me.shedaniel.rei.api.client.registry.display.DisplayCategoryView;
import me.shedaniel.rei.api.common.entry.EntryStack;
import me.shedaniel.rei.api.common.entry.InputIngredient;
import me.shedaniel.rei.plugin.common.BuiltinPlugin;
import me.shedaniel.rei.plugin.common.displays.crafting.CraftingDisplay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;

public final class CorrelatedCraftingReiLayout {
	private CorrelatedCraftingReiLayout() {
	}

	public static void register(CategoryRegistry registry) {
		registry.get(BuiltinPlugin.CRAFTING).registerExtension(
				(display, category, previousView) -> display instanceof CraftingSpecReiDisplay specDisplay && specDisplay.hasCorrelatedVariants()
						? new CorrelatedView(previousView)
						: previousView);
	}

	private record CorrelatedView(DisplayCategoryView<CraftingDisplay> original) implements DisplayCategoryView<CraftingDisplay> {
		@Override
		public DisplayRenderer getDisplayRenderer(CraftingDisplay display) {
			return original.getDisplayRenderer(display);
		}

		@Override
		public List<Widget> setupDisplay(CraftingDisplay display, Rectangle bounds) {
			List<Widget> widgets = new ArrayList<>(original.setupDisplay(display, bounds));
			if (display instanceof CraftingSpecReiDisplay specDisplay) {
				List<Slot> slots = widgets.stream().filter(Slot.class::isInstance).map(Slot.class::cast).toList();
				List<Slot> inputs = slots.stream().filter(slot -> slot.getNoticeMark() == Slot.INPUT).toList();
				slots.stream().filter(slot -> slot.getNoticeMark() == Slot.OUTPUT).findFirst().ifPresent(output -> {
					VariantWidget controller = new VariantWidget(specDisplay, bounds, inputs, output);
					controller.updateSlots();
					widgets.add(1, controller);
				});
			}
			return widgets;
		}
	}

	private static class VariantWidget extends Widget {
		private final CraftingSpecReiDisplay display;
		private final Rectangle bounds;
		private final List<Slot> inputs;
		private final Slot output;
		private long nextCycle = Util.getMillis() + 1000;

		private VariantWidget(CraftingSpecReiDisplay display, Rectangle bounds, List<Slot> inputs, Slot output) {
			this.display = display;
			this.bounds = bounds;
			this.inputs = inputs;
			this.output = output;
		}

		private void updateSlots() {
			for (InputIngredient<EntryStack<?>> ingredient : display.getInputIngredients(3, 3)) {
				inputs.get(ingredient.getIndex()).clearEntries().entries(ingredient.get());
			}
			output.clearEntries().entry(display.getDisplayedOutput());
		}

		@Override
		public void extractRenderState(GuiGraphicsExtractor graphics) {
			extractRenderState(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
		}

		@Override
		public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
			long now = Util.getMillis();
			if (bounds.contains(mouseX, mouseY)) {
				nextCycle = now + 1000;
			} else if (now >= nextCycle) {
				nextCycle = now + 1000;
				display.advanceVariant(1);
				updateSlots();
			}
		}

		@Override
		public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
			if (vertical == 0 || !bounds.contains((int) mouseX, (int) mouseY)) {
				return false;
			}
			display.advanceVariant(vertical < 0 ? 1 : -1);
			updateSlots();
			return true;
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return List.of();
		}
	}
}
