package com.mcmiddleearth.mapInteraction.map;

import com.mcmiddleearth.mapInteraction.MapsPlugin;
import org.bukkit.Chunk;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Set;

public class MapManager {

    private final HashMap<String, Map> maps = new HashMap<>();
    private BukkitTask task;

    public MapManager(ConfigurationSection mapsConfig, BookContext context) {
        createMaps(mapsConfig, context);
        startTask();
    }

    private void startTask() {
        task = new BukkitRunnable() {
            @Override
            public void run() {
                maps.forEach((name, map) -> {
                    if(!map.isLoaded() && map.mayTryLoading() && map.areAllChunksLoaded()) {
                        map.loadMap();
                    }
                });
            }
        }.runTaskTimer(MapsPlugin.getPlugin(),40, 40);
    }

    public void checkUnload(Chunk chunk) {
        maps.forEach((name,map) -> {
            if(map.isLoaded() && map.isInside(chunk)) {
                map.unloadMap();
            }
        });
    }

    private void createMaps(ConfigurationSection mapsConfig, BookContext context) {
        if(mapsConfig != null) {
            for(String mapName : mapsConfig.getKeys(false)) {
                ConfigurationSection mapConfig = mapsConfig.getConfigurationSection(mapName);
                if(mapConfig!=null) {
                    ConfigurationSection worldConfig = mapConfig;
                    String copy = mapConfig.getString("copy of");
                    if(copy != null) {
                        ConfigurationSection copyConfig = mapsConfig.getConfigurationSection(copy);
                        if(copyConfig != null) {
                            mapConfig = copyConfig;
                        }
                    }
                    maps.put(mapName, new Map(mapName, mapConfig, worldConfig, context));
                }
            }
        } else {
            context.error().accept("No maps section in config.yml found. There will be no maps.", null);
        }
    }

    /** Takes down every map and makes them again from the config, which the plugin has reloaded. */
    public void reload(ConfigurationSection mapsConfig, BookContext context) {
        disable();
        maps.clear();
        createMaps(mapsConfig, context);
        startTask();
    }

    /** Every place name on every page of every map, as the places that should have a warp. */
    public static Set<String> placeNames(ConfigurationSection mapsConfig) {
        Set<String> names = new LinkedHashSet<>();
        if (mapsConfig == null) {
            return names;
        }
        for (String mapName : mapsConfig.getKeys(false)) {
            ConfigurationSection pages = mapsConfig.getConfigurationSection(mapName + ".pages");
            if (pages == null) {
                continue;
            }
            for (String page : pages.getKeys(false)) {
                ConfigurationSection warps = pages.getConfigurationSection(page + ".warps");
                if (warps != null) {
                    names.addAll(warps.getKeys(false));
                }
            }
        }
        return names;
    }

    public void disable() {
        maps.forEach((mapName, map) -> map.unloadMap());
        task.cancel();
    }

    public HashMap<String, Map> getMaps() {
        return maps;
    }

}
