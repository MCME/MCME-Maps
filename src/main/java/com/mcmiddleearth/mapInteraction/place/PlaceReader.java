package com.mcmiddleearth.mapInteraction.place;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Reads the public warps of MCME-Warps from one folder: one {@code .yml} file per warp, as in
 * {@code warps/<server>/<world>/} on the proxy. Runs in the background, never on the main thread.
 */
public final class PlaceReader {

    /**
     * @param places   the places found, by {@link PlaceName#key(String)}
     * @param problems one line for each file that was skipped, naming the file
     */
    public record Result(Map<String, Place> places, List<String> problems) {
    }

    private PlaceReader() {
    }

    /**
     * Reads every {@code .yml} file directly in the folder, in order of file name. Only warps of
     * type PUBLIC are used; private warps are passed over without a word. A file that cannot be
     * used is skipped and named in the problems. When two warps have the same key, the first file
     * wins.
     *
     * @throws IOException if the folder is missing or cannot be listed
     */
    public static Result read(Path folder) throws IOException {
        List<Path> files;
        try (Stream<Path> list = Files.list(folder)) {
            files = list.filter(file -> file.getFileName().toString().endsWith(".yml"))
                    .filter(Files::isRegularFile)
                    .sorted(Comparator.comparing(file -> file.getFileName().toString()))
                    .toList();
        } catch (UncheckedIOException e) {
            // The listing is read lazily; a failure halfway is a folder that cannot be read.
            throw e.getCause();
        }
        Map<String, Place> places = new HashMap<>();
        Map<String, String> fileOfKey = new HashMap<>();
        List<String> problems = new ArrayList<>();
        for (Path file : files) {
            String fileName = file.getFileName().toString();
            try {
                Place place = readFile(file);
                if (place == null) {
                    continue;
                }
                String key = PlaceName.key(place.name());
                String first = fileOfKey.putIfAbsent(key, fileName);
                if (first != null) {
                    problems.add(fileName + ": '" + place.name() + "' has the same name as '"
                            + places.get(key).name() + "' in " + first + ", skipped");
                } else {
                    places.put(key, place);
                }
            } catch (IOException | InvalidConfigurationException | RuntimeException e) {
                // RuntimeException too: the YAML reader throws unchecked exceptions for some files,
                // such as one with a YAML tag. One bad file must not cost the book all its places.
                problems.add(fileName + ": skipped, " + firstLine(e.getMessage()));
            }
        }
        return new Result(Map.copyOf(places), List.copyOf(problems));
    }

    /** @return the place, or null for a warp that is not public */
    private static Place readFile(Path file) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file.toFile());
        if (!"PUBLIC".equalsIgnoreCase(yaml.getString("type"))) {
            return null;
        }
        String name = text(yaml, "name");
        String server = text(yaml, "server");
        ConfigurationSection location = yaml.getConfigurationSection("location");
        if (location == null) {
            throw new IllegalArgumentException("it has no location");
        }
        return new Place(name, server, text(location, "world"),
                number(location, "x", null), number(location, "y", null), number(location, "z", null),
                (float) number(location, "yaw", 0.0), (float) number(location, "pitch", 0.0));
    }

    private static String text(ConfigurationSection section, String key) {
        String value = section.getString(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("it has no " + key);
        }
        return value;
    }

    private static double number(ConfigurationSection section, String key, Double absent) {
        Object value = section.get(key);
        if (value == null && absent != null) {
            return absent;
        }
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        throw new IllegalArgumentException(key + " is not a number: " + value);
    }

    private static String firstLine(String message) {
        if (message == null) {
            return "unreadable";
        }
        int end = message.indexOf('\n');
        return (end < 0 ? message : message.substring(0, end)).strip();
    }
}
