package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.p3pp3rf1y.sophisticatedcore.crafting.IWrapperRecipe;
import net.p3pp3rf1y.sophisticatedcore.util.RecipeHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Stream;

public class ClientRecipeHelper {
	private static final Ingredient EMPTY_DISPLAY_INGREDIENT = new EmptyDisplayIngredient().toVanilla();

	private ClientRecipeHelper() {
	}

	public static Ingredient emptyDisplayIngredient() {
		return EMPTY_DISPLAY_INGREDIENT;
	}

	public static Optional<RecipeHolder<?>> getRecipe(Identifier recipeId) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null) {
			return Optional.empty();
		}

		return RecipeHelper.getRecipe(level, recipeId);
	}

	public static <I extends RecipeInput, T extends Recipe<I>, U extends Recipe<?>, V> List<V> transformAllRecipesOfType(RecipeType<T> recipeType,
			Class<U> filterRecipeClass, BiFunction<Identifier, U, V> transformRecipe) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null) {
			return Collections.emptyList();
		}
		MinecraftServer server = minecraft.getSingleplayerServer();
		if (server != null) {
			return transformAllRecipesOfType(server.getRecipeManager(), recipeType, filterRecipeClass, transformRecipe);
		}

		return RecipeHelper.getRecipesOfType(recipeType).stream().filter(r -> filterRecipeClass.isInstance(r.value()))
				.map(r -> transformRecipe.apply(r.id().identifier(), filterRecipeClass.cast(r.value()))).toList();
	}

	public static <I extends RecipeInput, T extends Recipe<I>, U extends Recipe<?>, V> List<V> transformAllRecipesOfType(RecipeManager recipeManager,
			RecipeType<T> recipeType, Class<U> filterRecipeClass, BiFunction<Identifier, U, V> transformRecipe) {
		return recipeManager.getRecipes().stream().filter(r -> r.value().getType().equals(recipeType)).filter(r -> filterRecipeClass.isInstance(r.value()))
				.map(r -> transformRecipe.apply(r.id().identifier(), filterRecipeClass.cast(r.value()))).toList();
	}

	public static <I extends RecipeInput, T extends Recipe<I>, U extends Recipe<?>, V> List<V> transformAllRecipeHoldersOfType(RecipeType<T> recipeType,
			Class<U> filterRecipeClass, BiFunction<Identifier, RecipeHolder<U>, V> transformRecipe) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null) {
			return Collections.emptyList();
		}
		MinecraftServer server = minecraft.getSingleplayerServer();
		if (server != null) {
			return transformAllRecipeHoldersOfType(server.getRecipeManager(), recipeType, filterRecipeClass, transformRecipe);
		}

		return RecipeHelper.getRecipesOfType(recipeType).stream().filter(r -> filterRecipeClass.isInstance(r.value()))
				.map(r -> transformRecipe.apply(r.id().identifier(), new RecipeHolder<>(r.id(), filterRecipeClass.cast(r.value())))).toList();
	}

	public static <I extends RecipeInput, T extends Recipe<I>, U extends Recipe<?>, V> List<V> transformAllRecipeHoldersOfType(RecipeManager recipeManager,
			RecipeType<T> recipeType, Class<U> filterRecipeClass, BiFunction<Identifier, RecipeHolder<U>, V> transformRecipe) {
		return recipeManager.getRecipes().stream().filter(r -> r.value().getType().equals(recipeType)).filter(r -> filterRecipeClass.isInstance(r.value()))
				.map(r -> transformRecipe.apply(r.id().identifier(), new RecipeHolder<>(r.id(), filterRecipeClass.cast(r.value())))).toList();
	}

	public static <I extends RecipeInput, T extends Recipe<I>, U extends Recipe<?>, V> List<V> transformAllRecipesOfTypeIntoMultiple(RecipeType<T> recipeType,
			Class<U> filterRecipeClass, Function<U, List<V>> transformRecipe) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null) {
			return Collections.emptyList();
		}
		MinecraftServer server = minecraft.getSingleplayerServer();
		if (server != null) {
			return transformAllRecipesOfTypeIntoMultiple(server.getRecipeManager(), recipeType, filterRecipeClass, transformRecipe);
		}

		return RecipeHelper.getRecipesOfType(recipeType).stream().filter(r -> filterRecipeClass.isInstance(r.value()))
				.map(r -> transformRecipe.apply(filterRecipeClass.cast(r.value()))).collect(ArrayList::new, List::addAll, List::addAll);
	}

	public static <I extends RecipeInput, T extends Recipe<I>, U extends Recipe<?>, V> List<V> transformAllRecipesOfTypeIntoMultiple(
			RecipeManager recipeManager, RecipeType<T> recipeType, Class<U> filterRecipeClass, Function<U, List<V>> transformRecipe) {
		return recipeManager.getRecipes().stream().filter(r -> r.value().getType().equals(recipeType)).filter(r -> filterRecipeClass.isInstance(r.value()))
				.map(r -> transformRecipe.apply(filterRecipeClass.cast(r.value()))).collect(ArrayList::new, List::addAll, List::addAll);
	}

	public static <I extends RecipeInput, T extends Recipe<I>, U extends Recipe<?>, V> List<V> transformAllRecipeHoldersOfTypeIntoMultiple(
			RecipeType<T> recipeType, Class<U> filterRecipeClass, Function<RecipeHolder<U>, List<V>> transformRecipe) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null) {
			return Collections.emptyList();
		}
		MinecraftServer server = minecraft.getSingleplayerServer();
		if (server != null) {
			return transformAllRecipeHoldersOfTypeIntoMultiple(server.getRecipeManager(), recipeType, filterRecipeClass, transformRecipe);
		}

		return RecipeHelper.getRecipesOfType(recipeType).stream().filter(r -> filterRecipeClass.isInstance(r.value()))
				.map(r -> transformRecipe.apply(new RecipeHolder<>(r.id(), filterRecipeClass.cast(r.value()))))
				.collect(ArrayList::new, List::addAll, List::addAll);
	}

	public static <I extends RecipeInput, T extends Recipe<I>, U extends Recipe<?>, V> List<V> transformAllRecipeHoldersOfTypeIntoMultiple(
			RecipeManager recipeManager, RecipeType<T> recipeType, Class<U> filterRecipeClass, Function<RecipeHolder<U>, List<V>> transformRecipe) {
		return recipeManager.getRecipes().stream().filter(r -> r.value().getType().equals(recipeType)).filter(r -> filterRecipeClass.isInstance(r.value()))
				.map(r -> transformRecipe.apply(new RecipeHolder<>(r.id(), filterRecipeClass.cast(r.value()))))
				.collect(ArrayList::new, List::addAll, List::addAll);
	}

	public static <I extends RecipeInput> ItemStack assemble(Recipe<I> recipe, I container) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null) {
			throw new NullPointerException("level must not be null.");
		}
		RegistryAccess registryAccess = level.registryAccess();
		return assemble(recipe, container, registryAccess);
	}

	public static <I extends RecipeInput> ItemStack assemble(Recipe<I> recipe, I container, HolderLookup.Provider registries) {
		return recipe.assemble(container);
	}

	public static <I extends RecipeInput> ItemStack getResultItem(Recipe<I> recipe) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null) {
			throw new NullPointerException("level must not be null.");
		}
		RegistryAccess registryAccess = level.registryAccess();
		return getResultItem(recipe, registryAccess);
	}

	public static <I extends RecipeInput> ItemStack getResultItem(Recipe<I> recipe, HolderLookup.Provider registries) {
		if (recipe instanceof IWrapperRecipe<?> wrapperRecipe) {
			return getResultItem(wrapperRecipe.getCompose(), registries);
		}
		if (recipe instanceof ShapedRecipe shapedRecipe) {
			return shapedRecipe.result.create();
		}
		if (recipe instanceof ShapelessRecipe shapelessRecipe) {
			ItemStackTemplate result = shapelessRecipe.result();
			return result == null ? ItemStack.EMPTY : result.create();
		}
		return ItemStack.EMPTY;
	}

	public static ResourceKey<Recipe<?>> recipeKey(Identifier id) {
		return ResourceKey.create(Registries.RECIPE, id);
	}

	private record EmptyDisplayIngredient() implements ICustomIngredient {
		@Override
		public boolean test(ItemStack stack) {
			return stack.isEmpty();
		}

		@Override
		public Stream<Holder<Item>> items() {
			return Stream.empty();
		}

		@Override
		public boolean isSimple() {
			return true;
		}

		@Override
		public @Nullable IngredientType<?> getType() {
			return null;
		}

		@Override
		public SlotDisplay display() {
			return SlotDisplay.Empty.INSTANCE;
		}
	}
}
