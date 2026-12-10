package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.rei;

import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.display.DisplayRegistry;
import me.shedaniel.rei.forge.REIPluginClient;
import me.shedaniel.rei.plugin.common.displays.crafting.CraftingDisplay;
import me.shedaniel.rei.plugin.common.displays.crafting.DefaultCraftingDisplay;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CoreRecipeViewerDisplays;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.RecipeViewerDisplayCatalog;

@SuppressWarnings("unused")
@REIPluginClient
public class CoreReiClientPlugin implements REIClientPlugin {
	@Override
	public void registerDisplays(DisplayRegistry registry) {
		RecipeViewerDisplayCatalog catalog = new RecipeViewerDisplayCatalog();
		CoreRecipeViewerDisplays.register(catalog);
		catalog.getCraftingRecipes().forEach(recipe -> {
			CraftingDisplay display = DefaultCraftingDisplay.of(recipe);
			if (display != null) {
				registry.add(display, recipe);
			}
		});
	}
}
