package com.mcmiddleearth.mapInteraction;

import com.mcmiddleearth.base.bukkit.AbstractPaperPlugin;
import com.mcmiddleearth.base.core.message.Message;
import com.mcmiddleearth.mapInteraction.map.BookContext;
import com.mcmiddleearth.mapInteraction.map.MapManager;
import com.mcmiddleearth.mapInteraction.map.marker.WarpItemMarker;
import com.mcmiddleearth.mapInteraction.place.PlaceStore;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.ticxo.modelengine.api.events.ModelRegistrationEvent;
import com.ticxo.modelengine.api.generator.ModelGenerator;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.plugin.Plugin;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class MapsPlugin extends AbstractPaperPlugin implements Listener {

    private static MapsPlugin plugin;

    private MapManager mapManager;

    private PlaceStore places;

    private final Set<UUID> showCoordinates = new HashSet<>();

    public static MapsPlugin getInstance() {
        return plugin;
    }

    @SuppressWarnings({"UnstableApiUsage"})
    @Override
    public void enable() {
        plugin = this;
        saveDefaultConfig();
        places = new PlaceStore(task -> Bukkit.getScheduler().runTaskAsynchronously(this, task),
                message -> getMcmeLogger().warn(message));
        refreshPlaces();
        Bukkit.getPluginManager().registerEvents(this, this);
        //Bukkit.getPluginManager().registerEvents(new AnimationListener(), this);
        this.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, commands
             -> commands.registrar().register( Commands.literal("mcmemaps")
                .then(Commands.literal("showcoord")
                        .requires(source -> source.getSender() instanceof Player
                                && source.getSender().hasPermission("mcmemaps.coord")
                                && !isShowCoordinates((Player)source.getSender()))
                        .executes(context -> {
                            setShowCoordinates(((Player)context.getSource().getSender()), true);
                            return 0;
                        }))
                .then(Commands.literal("hidecoord")
                        .requires(source -> source.getSender() instanceof Player
                                && source.getSender().hasPermission("mcmemaps.coord")
                                && isShowCoordinates((Player)source.getSender()))
                        .executes(context -> {
                            setShowCoordinates(((Player)context.getSource().getSender()), false);
                            return 0;
                        }))
                .then(Commands.literal("reload")
                        .requires(source -> source.getSender().hasPermission("mcmemaps.manager"))
                        .executes(context -> {
                            reload();
                            return 0;
                        }))
                .then(Commands.literal("cleanup")
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0,10))
                                .requires(source -> source.getSender() instanceof Player
                                                            && source.getSender().hasPermission("mcmemaps.manager"))
                                .executes(context -> {
                                    Location loc = ((Player)context.getSource().getSender()).getLocation();
                                    loc.getWorld().getNearbyEntitiesByType(Interaction.class,
                                            loc,context.getArgument("radius",Integer.class))
                                            .forEach(Entity::remove);
                                    return 0;
                                })))
                .build()));
    }

    @EventHandler
    public void onModelEngineLoad(ModelRegistrationEvent event) {
        if(event.getPhase().equals(ModelGenerator.Phase.FINISHED)) {
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if(mapManager != null) {
                    this.getMcmeLogger().info("Unloading maps...");
                    mapManager.disable();
                }
                this.getMcmeLogger().info("Loading maps...");
                mapManager = new MapManager(getConfig().getConfigurationSection("maps"), bookContext());
                this.getMcmeLogger().info("Finished map loading.");
            },600);
        }
    }

    private void reload() {
        reloadConfig();
        places.forgetWarnings();
        refreshPlaces();
        if(mapManager != null) {
            mapManager.reload(getConfig().getConfigurationSection("maps"), bookContext());
        }
    }

    private BookContext bookContext() {
        return new BookContext(places, this::refreshPlaces, WarpItemMarker::pinItem, this::isShowCoordinates,
                message -> getMcmeLogger().info(message),
                (message, error) -> {
                    if (error == null) {
                        getMcmeLogger().warn(message);
                    } else {
                        getMcmeLogger().error(message, error);
                    }
                },
                getConfig().getInt("return_message.title_delay", 3),
                getConfig().getInt("return_message.chat_delay", 5));
    }

    /** Reads the places again in the background, from the folder in the config. */
    private void refreshPlaces() {
        places.refresh(placesFolder(), MapManager.placeNames(getConfig().getConfigurationSection("maps")));
    }

    /** {@code places_folder} in the config: absolute, or relative to the plugin's folder. */
    private Path placesFolder() {
        Path configured = Path.of(getConfig().getString("places_folder", "places"));
        return configured.isAbsolute() ? configured : getDataFolder().toPath().resolve(configured);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChunkUnload(ChunkUnloadEvent event) {
        if(mapManager!=null)
            mapManager.checkUnload(event.getChunk());
    }

    @Override
    public void disable() {
        if(mapManager != null) {
            mapManager.disable();
        }
        HandlerList.unregisterAll((Plugin)this);
    }

    @Override
    public Message getMessagePrefix() {
        return  createMessage().add("[MapInteraction] ");
    }

    public static MapsPlugin getPlugin() {
        return plugin;
    }

    public void setShowCoordinates(Player player, boolean show) {
        if(show) {
            showCoordinates.add(player.getUniqueId());
        } else {
            showCoordinates.remove(player.getUniqueId());
        }
    }

    public boolean isShowCoordinates(Player player) {
        return showCoordinates.contains(player.getUniqueId());
    }
}
