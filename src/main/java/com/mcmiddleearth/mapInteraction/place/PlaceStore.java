package com.mcmiddleearth.mapInteraction.place;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * The places in memory. {@link #refresh} reads the folder in the background and replaces the
 * list in one go; {@link #find} only looks in memory, so the main thread never waits for files.
 */
public final class PlaceStore {

    private final Executor background;
    private final Consumer<String> warn;
    private final Set<String> warned = ConcurrentHashMap.newKeySet();
    private volatile Map<String, Place> places = Map.of();

    /**
     * @param background where the folder is read, such as an async Bukkit task
     * @param warn       where problems are written, such as the plugin's log
     */
    public PlaceStore(Executor background, Consumer<String> warn) {
        this.background = background;
        this.warn = warn;
    }

    /**
     * Reads the folder again. If it is missing, cannot be read or holds no public warps, the
     * places read before stay. Each problem, and each wanted place without a warp, is written
     * once until {@link #forgetWarnings()}.
     *
     * @param wanted the place names in the config
     */
    public void refresh(Path folder, Collection<String> wanted) {
        List<String> names = List.copyOf(wanted);
        background.execute(() -> {
            try {
                PlaceReader.Result result = PlaceReader.read(folder);
                result.problems().forEach(this::warnOnce);
                if (result.places().isEmpty()) {
                    warnOnce("No public warps in " + folder + ": the book keeps the places it had.");
                } else {
                    places = result.places();
                }
            } catch (IOException | RuntimeException e) {
                warnOnce("Cannot read the places folder " + folder + " (" + e.getClass().getSimpleName()
                        + "): the book keeps the places it had.");
            }
            Map<String, Place> current = places;
            if (!current.isEmpty()) {
                names.stream()
                        .filter(name -> !current.containsKey(PlaceName.key(name)))
                        .forEach(name -> warnOnce("No warp found for the place '" + name + "' in " + folder + "."));
            }
        });
    }

    public Optional<Place> find(String name) {
        return Optional.ofNullable(places.get(PlaceName.key(name)));
    }

    /** Lets every problem be written once more, as after a reload. */
    public void forgetWarnings() {
        warned.clear();
    }

    private void warnOnce(String message) {
        if (warned.add(message)) {
            warn.accept(message);
        }
    }
}
