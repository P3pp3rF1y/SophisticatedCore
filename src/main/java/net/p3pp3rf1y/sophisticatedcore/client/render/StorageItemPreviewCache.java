package net.p3pp3rf1y.sophisticatedcore.client.render;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

public class StorageItemPreviewCache<T extends IStorageWrapper> {
	private static final int MAX_CACHED_PREVIEWS = 1024;
	private WeakReference<Object> context = new WeakReference<>(null);
	@Nullable
	private Object dataOwner;
	private final Map<Key, Preview<T>> previews = new LinkedHashMap<>(MAX_CACHED_PREVIEWS, 0.75F, true);

	public T get(@Nullable Object currentContext, Object currentDataOwner, ItemStack stack, long revision, Supplier<T> factory) {
		return get(currentContext, currentDataOwner, stack, revision, 0, factory);
	}

	public T get(@Nullable Object currentContext, Object currentDataOwner, ItemStack stack, long revision, long layoutRevision, Supplier<T> factory) {
		if (currentContext == null) {
			clear();
			return factory.get();
		}
		if (context.get() != currentContext || dataOwner != currentDataOwner) {
			clear();
			context = new WeakReference<>(currentContext);
			dataOwner = currentDataOwner;
		}
		Key key = new Key(ItemResource.of(stack), stack.getCount());
		Preview<T> cached = previews.get(key);
		if (cached != null && cached.revision == revision && cached.layoutRevision == layoutRevision) {
			return cached.wrapper;
		}
		T wrapper = factory.get();
		if (!previews.containsKey(key) && previews.size() >= MAX_CACHED_PREVIEWS) {
			previews.remove(previews.keySet().iterator().next());
		}
		previews.put(key, new Preview<>(revision, layoutRevision, wrapper));
		return wrapper;
	}

	public void clear() {
		previews.clear();
		context.clear();
		dataOwner = null;
	}

	private record Key(ItemResource resource, int count) {
	}

	private record Preview<T>(long revision, long layoutRevision, T wrapper) {
	}
}
