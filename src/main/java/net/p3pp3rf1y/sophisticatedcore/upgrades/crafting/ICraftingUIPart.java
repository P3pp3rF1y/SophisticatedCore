package net.p3pp3rf1y.sophisticatedcore.upgrades.crafting;

import net.minecraft.world.inventory.Slot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.List;

@OnlyIn(Dist.CLIENT)
public interface ICraftingUIPart {
	void onCraftingSlotsDisplayed(List<Slot> slots);

	void onCraftingSlotsHidden();

	int getWidth();

	ICraftingUIPart NOOP = new ICraftingUIPart() {
		@Override
		public void onCraftingSlotsDisplayed(List<Slot> slots) {
			// noop
		}

		@Override
		public void onCraftingSlotsHidden() {
			// noop
		}

		@Override
		public int getWidth() {
			return 0;
		}
	};
}
