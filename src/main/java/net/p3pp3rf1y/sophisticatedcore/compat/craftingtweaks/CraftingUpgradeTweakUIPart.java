package net.p3pp3rf1y.sophisticatedcore.compat.craftingtweaks;

import net.blay09.mods.craftingtweaks.CraftingTweaksProviderManager;
import net.blay09.mods.craftingtweaks.api.CraftingTweaksClientAPI;
import net.minecraft.client.gui.components.Button;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.p3pp3rf1y.sophisticatedcore.client.gui.StorageScreenBase;
import net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.ICraftingUIPart;

import java.util.ArrayList;
import java.util.List;

@OnlyIn(Dist.CLIENT)
public class CraftingUpgradeTweakUIPart implements ICraftingUIPart {
	private final StorageScreenBase<?> storageScreen;
	private final List<Button> buttons = new ArrayList<>();

	private CraftingUpgradeTweakUIPart(StorageScreenBase<?> storageScreen) {
		this.storageScreen = storageScreen;
	}

	public static void register() {
		StorageScreenBase.setCraftingUIPartFactory(CraftingUpgradeTweakUIPart::new);
	}

	private void addButton(Button button) {
		buttons.add(button);
		storageScreen.addCraftingTweakButton(button);
	}

	@Override
	public void onCraftingSlotsHidden() {
		buttons.forEach(storageScreen::removeCraftingTweakButton);
		buttons.clear();
	}

	@Override
	public int getWidth() {
		return 18;
	}

	@Override
	public void onCraftingSlotsDisplayed(List<Slot> slots) {
		onCraftingSlotsHidden();
		if (storageScreen.getMinecraft() == null || slots.isEmpty()) {
			return;
		}
		Slot firstSlot = slots.get(0);
		CraftingTweaksProviderManager.getDefaultCraftingGrid(storageScreen.getMenu()).ifPresent(craftingGrid -> {
			addButton(CraftingTweaksClientAPI.createRotateButtonRelative(craftingGrid, storageScreen, getButtonX(firstSlot), getButtonY(firstSlot, 0)));
			addButton(CraftingTweaksClientAPI.createBalanceButtonRelative(craftingGrid, storageScreen, getButtonX(firstSlot), getButtonY(firstSlot, 1)));
			addButton(CraftingTweaksClientAPI.createClearButtonRelative(craftingGrid, storageScreen, getButtonX(firstSlot), getButtonY(firstSlot, 2)));
		});
	}

	private int getButtonX(Slot firstSlot) {
		return firstSlot.x - 19;
	}

	private int getButtonY(Slot firstSlot, int index) {
		return firstSlot.y + 18 * index;
	}
}
