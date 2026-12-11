package com.mcmiddleearth.mapInteraction.place;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Writes warp files the way MCME-Warps does (fields and layout copied from a real public warp). */
public final class WarpFiles {

    private WarpFiles() {
    }

    public static Path warp(Path folder, String file, String name, String type, String location) throws IOException {
        return warp(folder, file, name, type, "world", location);
    }

    public static Path warp(Path folder, String file, String name, String type, String server, String location)
            throws IOException {
        Files.createDirectories(folder);
        return Files.writeString(folder.resolve(file), """
                creator-id: 00000000-0000-0000-0000-000000000001
                creator-name: SomeBuilder
                server: %s
                type: %s
                members: []
                visits: 143334
                created-at: '2017-02-04T06:03:33Z'
                name: %s
                location: {%s}
                icon: DEFAULT
                layer: major
                """.formatted(server, type, name, location));
    }

    public static Path publicWarp(Path folder, String file, String name) throws IOException {
        return warp(folder, file, name, "PUBLIC",
                "world: world, x: 3509.1458610806085, y: 66.0, z: -4298.087500512402, yaw: -170.0, pitch: 36.0");
    }
}
