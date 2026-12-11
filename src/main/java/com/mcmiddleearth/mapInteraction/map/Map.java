package com.mcmiddleearth.mapInteraction.map;

import com.mcmiddleearth.mapInteraction.MapsPlugin;
import com.mcmiddleearth.mapInteraction.map.marker.*;
import com.ticxo.modelengine.api.ModelEngineAPI;
import com.ticxo.modelengine.api.model.ActiveModel;
import com.ticxo.modelengine.api.model.ModeledEntity;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.util.RayTraceResult;
import org.jetbrains.annotations.NotNull;

import java.util.*;

public class Map {

    private final String name;
    private final ConfigurationSection mapConfig, worldConfig;
    private final BookContext context;

    private Interaction mapEntity;
    private Interaction activationEntity, activationModelEntity, previousPageEntity, nextPageEntity,
                        previousPageModelEntity, nextPageModelEntity;
    private ModelMarker activationMarker, previousMarker, nextMarker;
    private ModeledEntity mapAnimationEntity, nextAnimationEntity, previousAnimationEntity;
    private ActiveModel mapAnimationModel;

    private final double activationRadius;
    private final Location center;

    private boolean loaded;

    private final Set<PositionMarker> mapMarkerSet = new HashSet<>();

    private List<String> pages;
    private int currentPage = -1;

    private final double xWorldMin;
    private final double xWorldMax;
    private final double zWorldMin;
    private final double zWorldMax;
    private Transformation transformation;
    private final Transformation.Rotation rotation;

    private MapDisplay listener;

    /** Ticks the opening animation takes before the map lies flat and markers can show on it. */
    private static final int UNFOLD_TICKS = 70;
    /** Ticks to wait after a failed load before the next try. */
    private static final int RETRY_TICKS = 1200;

    /** Raised at every page change, close and unload; a task waiting to place markers checks it. */
    private int generation;
    /** The server tick at which the opened map lies flat. */
    private int unfoldedAt;
    /** No new load before this server tick, after a failed one. */
    private int retryAt = Integer.MIN_VALUE;

    public Map(String name, ConfigurationSection mapConfig, ConfigurationSection worldConfig, BookContext context) {
        loaded = false;
        this.name = name;
        this.context = context;
        this.mapConfig = mapConfig;
        this.worldConfig = worldConfig;
        activationRadius = worldConfig.getDouble("activationRange",10);

        ConfigurationSection worldSection = worldConfig.getConfigurationSection("world_coordinates");

        assert worldSection!=null;

        rotation = Transformation.Rotation.valueOf(worldConfig.getString("rotation","NONE"));

        ConfigurationSection worldPos1 = worldSection.getConfigurationSection("pos1");
        ConfigurationSection worldPos2 = worldSection.getConfigurationSection("pos2");

        assert worldPos1 != null;
        assert worldPos2 != null;

        xWorldMin = worldPos1.getDouble("x");
        xWorldMax = worldPos2.getDouble("x");
        zWorldMin = worldPos1.getDouble("z");
        zWorldMax = worldPos2.getDouble("z");

        World world = Bukkit.getWorld(Objects.requireNonNull(worldConfig.getString("world")));
        center = new Location(world, (xWorldMax + xWorldMin) / 2,
                worldSection.getDouble("y"),
                (zWorldMax + zWorldMin) / 2);

        assert world != null;

        ConfigurationSection pagesConfig = mapConfig.getConfigurationSection("pages");
        if(pagesConfig!=null) {
            ArrayList<PageId> ids = new ArrayList<>();
            for (String pageName : pagesConfig.getKeys(false)) {
                ConfigurationSection pageConfig = pagesConfig.getConfigurationSection(pageName);
                if (pageConfig != null) {
                    ids.add(new PageId(pageName, pageConfig.getInt("no", 0)));
                }
            }
            pages = ids.stream().sorted(Comparator.comparingInt(PageId::no)).map(pageId -> pageId.name).toList();
        }
        // add saved location
        // add loadMap and UnloadMap (= remove) methods.
    }

    public void loadMap() {
        context.refreshPlaces().run();
        ConfigurationSection activationSection = worldConfig.getConfigurationSection("activation_coordinates");
        if (activationSection == null) {
            retryAt = Bukkit.getCurrentTick() + RETRY_TICKS;
            context.error().accept("Invalid map configuration of " + name + ": no activation_coordinates.", null);
            return;
        }
        try {
            double xSize = xWorldMax - xWorldMin;
            double zSize = zWorldMax - zWorldMin;

            World world = center.getWorld();

            mapEntity = (Interaction) world.spawnEntity(center, EntityType.INTERACTION);
            mapEntity.setInteractionHeight((float) 0.1);
            mapEntity.setInteractionWidth((float) Math.max(xSize, zSize));
            mapEntity.setPersistent(false);

            activationEntity = loadControlEntity(activationSection, world, rotation);
            activationModelEntity = loadControlEntity(activationSection, world, rotation);
            nextPageModelEntity = loadControlEntity(activationSection, world, rotation);
            previousPageModelEntity = loadControlEntity(activationSection, world, rotation);

            ConfigurationSection nextSection = worldConfig.getConfigurationSection("next_coordinates");
            ConfigurationSection previousSection = worldConfig.getConfigurationSection("previous_coordinates");

            if(nextSection != null && previousSection!= null) {
                nextPageEntity = loadControlEntity(nextSection, world, rotation);
                previousPageEntity = loadControlEntity(previousSection, world, rotation);
            }

            mapAnimationEntity = ModelEngineAPI.createModeledEntity(activationModelEntity);
            mapAnimationModel = ModelEngineAPI.createActiveModel(ModelEngineAPI.getBlueprint("book_and_map"));
            mapAnimationEntity.addModel(mapAnimationModel, true);
            nextAnimationEntity = ModelEngineAPI.createModeledEntity(nextPageModelEntity);
            ActiveModel nextAnimationModel = ModelEngineAPI.createActiveModel(ModelEngineAPI.getBlueprint("book_page_right"));
            nextAnimationEntity.addModel(nextAnimationModel, true);
            previousAnimationEntity = ModelEngineAPI.createModeledEntity(previousPageModelEntity);
            ActiveModel previousAnimationModel = ModelEngineAPI.createActiveModel(ModelEngineAPI.getBlueprint("book_page_left"));
            previousAnimationEntity.addModel(previousAnimationModel, true);

            activationMarker = new ModelMarker(activationEntity, "book_transparent", rotation, this::open);
            nextMarker = new ModelMarker(nextPageModelEntity, "book_page_right", rotation, this::nextPage);
            previousMarker = new ModelMarker(previousPageModelEntity, "book_page_left", rotation, this::previousPage);

            listener = new MapDisplay(this);
            Bukkit.getPluginManager().registerEvents(listener, MapsPlugin.getInstance());

            // Closing used to run every second and set this pose; now it runs once, so loading sets it.
            showClosed();
            loaded = true;
        } catch (RuntimeException e) {
            // Remove what was placed, instead of trying again every 2 seconds and adding more each time.
            unloadMap();
            retryAt = Bukkit.getCurrentTick() + RETRY_TICKS;
            context.error().accept("Could not load the map " + name + ". What was placed is removed; next try in "
                    + RETRY_TICKS / 20 + " seconds.", e);
        }
    }

    /** False for a while after loading failed, so that a broken model is not tried every 2 seconds. */
    public boolean mayTryLoading() {
        return Bukkit.getCurrentTick() >= retryAt;
    }

    /** Opens the closed book at its first page. The markers show once the map has unfolded. */
    public void open(Player player) {
        if (currentPage >= 0) {
            return;
        }
        unfoldedAt = Bukkit.getCurrentTick() + UNFOLD_TICKS;
        mapAnimationModel.getAnimationHandler().playAnimation("open", 0, 2, 1, true);
        activationMarker.open();
        nextMarker.open();
        previousMarker.open();
        setPage(0);
        BookSound.OPEN.play(getCenter());
        context.info().accept(UsageLog.opened(name, player.getName()));
    }

    /** Turns the open book to a page: the picture and its markers. Does nothing while it is closed. */
    public void showPage(int page, Player player) {
        if (currentPage < 0 || page < 0 || page >= pages.size()) {
            return;
        }
        mapAnimationModel.getAnimationHandler().forceStopAnimation("page" + currentPage);
        setPage(page);
        mapAnimationModel.getAnimationHandler().playAnimation("page" + page, 0, 2, 1, true);
        BookSound.TURN.play(getCenter());
        context.info().accept(UsageLog.page(name, pages.get(page), player.getName()));
    }

    public void showPage(String page, Player player) {
        int index = pages.indexOf(page);
        if (index >= 0) {
            showPage(index, player);
        }
    }

    private void nextPage(Player player) {
        showPage((currentPage + 1) % pages.size(), player);
    }

    private void previousPage(Player player) {
        showPage((currentPage + pages.size() - 1) % pages.size(), player);
    }

    /** Closes the open book. Closing a closed book does nothing. */
    public void close() {
        if (currentPage < 0) {
            return;
        }
        removeMarkers();
        currentPage = -1;
        generation++;
        mapAnimationModel.getAnimationHandler().forceStopAllAnimations();
        showClosed();
        BookSound.CLOSE.play(getCenter());
    }

    private void showClosed() {
        mapAnimationModel.getAnimationHandler().playAnimation("idle", 0, 2, 1, true);
        activationMarker.close();
        nextMarker.close();
        previousMarker.close();
    }

    /**
     * Makes this the current page. Its markers are placed now, or when the map has unfolded; a
     * page change, close or unload in between makes the waiting task place nothing.
     */
    private void setPage(int page) {
        removeMarkers();
        currentPage = page;
        ConfigurationSection pageConfig = Objects.requireNonNull(mapConfig.getConfigurationSection("pages"))
                .getConfigurationSection(pages.get(page));
        assert pageConfig != null;
        transformation = transformationOf(pageConfig);
        int expected = ++generation;
        int wait = unfoldedAt - Bukkit.getCurrentTick();
        if (wait <= 0) {
            placeMarkers(pageConfig);
        } else {
            Bukkit.getScheduler().runTaskLater(MapsPlugin.getPlugin(), () -> {
                if (generation == expected) {
                    placeMarkers(pageConfig);
                }
            }, wait);
        }
    }

    private Transformation transformationOf(ConfigurationSection pageConfig) {
        ConfigurationSection mapSection = pageConfig.getConfigurationSection("map_coordinates");
        assert mapSection != null;
        ConfigurationSection mapPos1 = mapSection.getConfigurationSection("pos1");
        ConfigurationSection mapPos2 = mapSection.getConfigurationSection("pos2");

        assert mapPos1 != null;
        assert mapPos2 != null;
        double xMapMin = mapPos1.getDouble("x");
        double xMapMax = mapPos2.getDouble("x");
        double zMapMin = mapPos1.getDouble("z");
        double zMapMax = mapPos2.getDouble("z");

        double xWorldMin = this.xWorldMin;
        double xWorldMax = this.xWorldMax;
        double zWorldMin = this.zWorldMin;
        double zWorldMax = this.zWorldMax;

        ConfigurationSection paddingSection = pageConfig.getConfigurationSection("padding");
        if (paddingSection != null) {

            xWorldMin = xWorldMin + paddingSection.getDouble("left",0);
            xWorldMax = xWorldMax - paddingSection.getDouble("right",0);
            zWorldMin = zWorldMin + paddingSection.getDouble("top",0);
            zWorldMax = zWorldMax - paddingSection.getDouble("bottom",0);
        }

        return new Transformation(xMapMin, zMapMin, xMapMax, zMapMax,
                xWorldMin, zWorldMin, xWorldMax, zWorldMax, rotation);
    }

    private void placeMarkers(ConfigurationSection pageConfig) {
        ConfigurationSection linkConfig = pageConfig.getConfigurationSection("links");
        if(linkConfig != null) {
            for(String linkTarget : linkConfig.getKeys(false)) {
                ConfigurationSection section = linkConfig.getConfigurationSection(linkTarget);
                if(section != null) {
                    int x = section.getInt("x");
                    int z = section.getInt("z");
                    double radius = getMarkerRadius(section);
                    Position  position = new Position(this).setMapPosition(x, z);
                    TextMarker marker = new PageMarker(this, position, linkTarget);
                    marker.setRadius(radius);
                    mapMarkerSet.add(marker);
                }
            }
        }
        ConfigurationSection warpSection = pageConfig.getConfigurationSection("warps");
        if (warpSection != null) {
            float visualizerRadius = (float) mapConfig.getDouble("warp_visualizer_radius", 0.1);
            for (String placeName : warpSection.getKeys(false)) {
                // Only looks in memory: the places were read in the background when the map loaded.
                context.places().find(placeName).ifPresent(place -> {
                    WarpItemMarker marker = new WarpItemMarker(this, place, context.pinItem().get(),
                                                               visualizerRadius);
                    mapMarkerSet.add(marker);
                    ConfigurationSection section = warpSection.getConfigurationSection(placeName);
                    if (section != null) {
                        marker.setPriority(section.getInt("priority", 0));
                        marker.setRadius(getMarkerRadius(section));
                    }
                });
            }
        }
    }

    private double getMarkerRadius(ConfigurationSection section) {
        return section.getDouble("radius", mapConfig.getDouble("marker_radius", 0.1));
    }

    private void removeMarkers() {
        mapMarkerSet.forEach(marker -> {
            if(marker.getEntity() != null) {
                marker.getEntity().remove();
            }
        });
        mapMarkerSet.clear();
    }

    public void unloadMap() {
        loaded = false;
        generation++;
        removeMarkers();
        currentPage = -1;
        if(mapEntity != null) {
            mapEntity.remove();
        }
        mapMarkerSet.clear();
        if(listener != null) {
            listener.clear();
            HandlerList.unregisterAll(listener);
        }
        if(mapAnimationEntity != null) {
            mapAnimationEntity.markRemoved();
        }
        if(nextAnimationEntity != null) {
            nextAnimationEntity.markRemoved();
        }
        if(previousAnimationEntity != null) {
            previousAnimationEntity.markRemoved();
        }
        if(activationEntity != null) {
            activationEntity.remove();
        }
        if(activationModelEntity != null) {
            activationModelEntity.remove();
        }
        if(nextPageEntity != null) {
            nextPageEntity.remove();
        }
        if(previousPageEntity != null) {
            previousPageEntity.remove();
        }
        if(nextPageModelEntity != null) {
            nextPageModelEntity.remove();
        }
        if(previousPageModelEntity != null) {
            previousPageModelEntity.remove();
        }
        if(nextMarker!= null) {
            nextMarker.remove();
        }
        if(previousMarker != null) {
            previousMarker.remove();
        }
        if(activationMarker != null) {
            activationMarker.remove();
        }
        // Forget what was removed, so a failed load and the next try start clean.
        mapEntity = activationEntity = activationModelEntity = previousPageEntity = nextPageEntity = null;
        previousPageModelEntity = nextPageModelEntity = null;
        activationMarker = previousMarker = nextMarker = null;
        mapAnimationEntity = nextAnimationEntity = previousAnimationEntity = null;
        mapAnimationModel = null;
        listener = null;
    }

    public String getName() {
        return name;
    }

    public BookContext getContext() {
        return context;
    }

    public Transformation getTransformation() {
        return transformation;
    }

    public @NotNull Entity getMapEntity() {
        return mapEntity;
    }

    public @NotNull Entity getActivationEntity() {
        return activationEntity;
    }

    public Entity getPreviousPageEntity() {
        return previousPageEntity;
    }

    public Entity getNextPageEntity() {
        return nextPageEntity;
    }

    public @NotNull ActiveModel getMapAnimationModel() {
        return mapAnimationModel;
    }

    public Location getCenter() {
        return mapEntity.getLocation();
    }

    public @NotNull RayTraceTarget getRayTraceTarget(Player player) {
        RayTraceResult result = player.getWorld()
                .rayTraceEntities(player.getEyeLocation(), player.getEyeLocation().getDirection(),5,
                        entity -> (getCurrentPage()<0 && (entity.equals(getActivationEntity())))
                                || (getCurrentPage()>=0 && (entity.equals(getMapEntity())
                                || entity.equals(getPreviousPageEntity())
                                || entity.equals(getNextPageEntity()))));
        Position position = null;
        Marker marker = null;
        if(result != null && result.getHitEntity() != null) {
            if(result.getHitEntity().equals(mapEntity)) {
                position = new Position(this).setWorldPosition(result.getHitPosition().getX(),
                        result.getHitPosition().getZ());
                marker = getMarker(position);
            } else {
                if(result.getHitEntity().equals(activationEntity)) {
                    marker = activationMarker;
                } else if(result.getHitEntity().equals(nextPageEntity)) {
                    marker = nextMarker;
                } else if(result.getHitEntity().equals(previousPageEntity)) {
                    marker = previousMarker;
                }
            }
        }
        return new RayTraceTarget(marker, position);
    }

    public PositionMarker getMarker(Position position) {
        return mapMarkerSet.stream().filter(marker -> {
            Location markerLocation = new Location(getCenter().getWorld(), marker.getPosition().getWorldX(),
                                                         0, marker.getPosition().getWorldZ());
            return markerLocation.distance(new Location(markerLocation.getWorld(),
                                                    position.getWorldX(),0,
                                                    position.getWorldZ())) < marker.getRadius();
        }).min(Comparator.comparingInt(marker -> -((PositionMarker) marker).getPriority())
                .thenComparing(marker -> ((PositionMarker) marker).getRadius())).orElse(null);
    }

    public int getCurrentPage() {
        return currentPage;
    }

    public double getActivationRadius() {
        return activationRadius;
    }

    public List<String> getPages() {
        return pages;
    }

    public Interaction loadControlEntity(ConfigurationSection section, World world, Transformation.Rotation rotation) {
        assert section != null;
        ConfigurationSection pos1 = section.getConfigurationSection("pos1");
        ConfigurationSection pos2 = section.getConfigurationSection("pos2");

        assert pos1 != null;
        assert pos2 != null;

        double xMin = pos1.getDouble("x");
        double xMax = pos2.getDouble("x");
        double yMin= pos1.getDouble("y");
        double yMax = pos2.getDouble("y");
        double zMin= pos1.getDouble("z");
        double zMax = pos2.getDouble("z");

        Location center = new Location(world, (xMin + xMax) / 2,
                (yMin + yMax) / 2,
                (zMin + zMax) / 2);
        float width = (float) Math.max(zMax-zMin,xMax-xMin);
        float height = (float) (yMax - yMin);

        Interaction entity = (Interaction) world.spawnEntity(center, EntityType.INTERACTION);
        entity.setInteractionHeight(height);
        entity.setInteractionWidth(width);
        entity.setPersistent(false);
        switch(rotation) {
            case LEFT_90 -> entity.setRotation(-90,0);
            case RIGHT_90 -> entity.setRotation(90,0);
            case TURN_180 -> entity.setRotation(180,0);
        }
        return entity;
    }

    public boolean isLoaded() {
        return loaded;
    }

    public boolean isInside(Chunk chunk) {
        return chunk.getWorld().equals(center.getWorld())
                && getChunkKeys().contains(chunk.getChunkKey());
    }

    /**
     * Only looks, never loads: Location.getChunk() would load the chunk on the main thread,
     * and this runs every 40 ticks while the map is unloaded.
     */
    public boolean areAllChunksLoaded() {
        World world = center.getWorld();
        int minX = Location.locToBlock(Math.min(xWorldMin, xWorldMax)) >> 4;
        int maxX = Location.locToBlock(Math.max(xWorldMin, xWorldMax)) >> 4;
        int minZ = Location.locToBlock(Math.min(zWorldMin, zWorldMax)) >> 4;
        int maxZ = Location.locToBlock(Math.max(zWorldMin, zWorldMax)) >> 4;
        for(int x = minX - 1; x <= maxX + 1; x++) {
            for(int z = minZ - 1; z <= maxZ + 1; z++) {
                if(!world.isChunkLoaded(x, z)) {
                    return false;
                }
            }
        }
        return true;
    }

    private Set<Long> getChunkKeys() {
        Set<Long> result = new HashSet<>();
        result.add(Chunk.getChunkKey(center));
        if(activationEntity != null) result.add(Chunk.getChunkKey(activationEntity.getLocation()));
        if(nextPageEntity != null) result.add(Chunk.getChunkKey(nextPageEntity.getLocation()));
        if(previousPageEntity != null) result.add(Chunk.getChunkKey(previousPageEntity.getLocation()));
        return result;
    }

    private record PageId(String name, int no){}

    public record RayTraceTarget(Marker marker, Position position) {}
}
