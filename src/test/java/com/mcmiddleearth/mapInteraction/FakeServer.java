package com.mcmiddleearth.mapInteraction;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import com.ticxo.modelengine.api.ModelEngineAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.logging.Logger;

/**
 * A server made of dynamic proxies, just enough to load, open and unload a book in a unit test.
 * It counts every chunk load that a call forces, keeps every entity that is spawned, and runs
 * scheduled tasks only when the test calls {@link #tick(int)}. Calls it does not know answer
 * null, zero or false, like a server with nothing in it.
 */
public final class FakeServer {

    /** An entity that was spawned. */
    public static final class FakeEntity {
        private final String type;
        private final UUID id = UUID.randomUUID();
        private final Map<String, Object> properties = new HashMap<>();
        private Entity proxy;
        private Location location;
        private boolean persistent = true;
        private boolean removed;

        private FakeEntity(String type, Location location) {
            this.type = type;
            this.location = location.clone();
        }

        public String type() {
            return type;
        }

        public boolean persistent() {
            return persistent;
        }

        /** The text of a text display, as plain text; empty for other entities. */
        public String text() {
            return properties.get("Text") instanceof Component text
                    ? PlainTextComponentSerializer.plainText().serialize(text) : "";
        }
    }

    private static final class Task {
        private final int id;
        private final long period;
        private Runnable body;
        private long due;
        private boolean cancelled;

        private Task(int id, long due, long period) {
            this.id = id;
            this.due = due;
            this.period = period;
        }
    }

    private final List<FakeEntity> spawned = new ArrayList<>();
    private final Set<Long> loadedChunks = new HashSet<>();
    private final List<Task> tasks = new ArrayList<>();
    private final Map<Player, List<byte[]>> pluginMessages = new HashMap<>();
    private final Map<Player, List<String>> chat = new HashMap<>();
    private final Map<Player, Location> eyes = new HashMap<>();
    private final List<Player> near = new ArrayList<>();
    private final List<Object> listeners = new ArrayList<>();
    private final Map<Player, List<String>> actionBars = new HashMap<>();
    private final List<String> sounds = new ArrayList<>();
    private final World world;
    private final BukkitScheduler scheduler;
    private int forcedChunkLoads;
    private int currentTick;
    private int nextTaskId = 1;

    private FakeServer() {
        world = proxy(World.class, this::world);
        scheduler = proxy(BukkitScheduler.class, this::scheduler);
    }

    /** Makes a new, empty fake server the one {@link Bukkit} answers with. */
    public static FakeServer install() {
        FakeServer fake = new FakeServer();
        ModelEngineAPI.reset();
        Server server = proxy(Server.class, fake::server);
        try {
            Field field = Bukkit.class.getDeclaredField("server");
            field.setAccessible(true);
            field.set(null, server);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot install the fake server", e);
        }
        return fake;
    }

    public World world() {
        return world;
    }

    /** Loads every chunk from x1 to x2 and z1 to z2, both ends included. */
    public void loadChunks(int x1, int x2, int z1, int z2) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                loadedChunks.add(Chunk.getChunkKey(x, z));
            }
        }
    }

    public void unloadChunk(int x, int z) {
        loadedChunks.remove(Chunk.getChunkKey(x, z));
    }

    /** How many chunk loads a call has forced, as Location.getChunk() does. */
    public int forcedChunkLoads() {
        return forcedChunkLoads;
    }

    /** Entities that were spawned and not removed. */
    public List<FakeEntity> left() {
        return spawned.stream().filter(entity -> !entity.removed).toList();
    }

    /** A player standing just behind the book of the hub, as players do to read it. */
    public Player player(String name) {
        UUID id = UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Location standing = new Location(world, 868.6, -29, 532.5, 90, 20);
        Location eye = standing.clone().add(0, 1.62, 0);
        List<byte[]> messages = new ArrayList<>();
        List<String> said = new ArrayList<>();
        List<String> bars = new ArrayList<>();
        Player player = proxy(Player.class, (p, m, a) -> switch (m.getName()) {
            case "getName" -> name;
            case "getUniqueId" -> id;
            case "getWorld" -> world;
            case "getLocation" -> standing.clone();
            case "getEyeLocation" -> eye.clone();
            case "isOnline" -> true;
            case "sendPluginMessage" -> {
                messages.add((byte[]) a[2]);
                yield null;
            }
            case "sendActionBar" -> {
                bars.add(a[0] instanceof Component component
                        ? PlainTextComponentSerializer.plainText().serialize(component) : String.valueOf(a[0]));
                yield null;
            }
            case "sendMessage" -> {
                said.add(a[0] instanceof net.kyori.adventure.text.Component component
                        ? net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(component)
                        : String.valueOf(a[0]));
                yield null;
            }
            default -> null;
        });
        pluginMessages.put(player, messages);
        chat.put(player, said);
        actionBars.put(player, bars);
        eyes.put(player, eye);
        return player;
    }

    /** What the action bar of this player showed, as plain text, in order. */
    public List<String> actionBars(Player player) {
        return actionBars.get(player);
    }

    /** The sounds played in the world, by name, in order. */
    public List<String> sounds() {
        return List.copyOf(sounds);
    }

    /** Turns the player's eyes to this point. */
    public void look(Player player, double x, double y, double z) {
        Location eye = eyes.get(player);
        eye.setDirection(new Vector(x, y, z).subtract(eye.toVector()));
    }

    /** The players that are near the book from now on; nobody if none are given. */
    public void setNear(Player... players) {
        near.clear();
        near.addAll(List.of(players));
    }

    /** The player leaves the server: the quit event goes to every listener that was registered. */
    public void quit(Player player) {
        near.remove(player);
        fire(new PlayerQuitEvent(player, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED));
    }

    /** Animations played by the models, as "model:animation", in order. */
    public List<String> animations() {
        return List.copyOf(ModelEngineAPI.PLAYED);
    }

    /** From now on, every model fails to load, as when ModelEngine has not got them; or none does. */
    public void breakModels(boolean broken) {
        ModelEngineAPI.BROKEN.clear();
        if (broken) {
            ModelEngineAPI.BROKEN.add("*");
        }
    }

    /** From now on, this one model fails to load. */
    public void breakModel(String name) {
        ModelEngineAPI.BROKEN.add(name);
    }

    private void fire(Event event) {
        for (Object listener : List.copyOf(listeners)) {
            for (Method method : listener.getClass().getMethods()) {
                if (method.isAnnotationPresent(EventHandler.class) && method.getParameterCount() == 1
                        && method.getParameterTypes()[0].isInstance(event)) {
                    try {
                        method.invoke(listener, event);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e.getCause());
                    }
                }
            }
        }
    }

    /** Chat messages the plugin sent straight to this player, as plain text. */
    public List<String> chat(Player player) {
        return chat.get(player);
    }

    /** What the plugin sent through this player to the proxy, such as MCME-Connect's teleports. */
    public List<byte[]> pluginMessages(Player player) {
        return pluginMessages.get(player);
    }

    /** Runs the server for this many ticks: every scheduled task that becomes due runs. */
    public void tick(int ticks) {
        for (int i = 0; i < ticks; i++) {
            currentTick++;
            for (Task task : List.copyOf(tasks)) {
                if (!task.cancelled && task.due == currentTick) {
                    if (task.period > 0) {
                        task.due += task.period;
                    } else {
                        task.cancelled = true;
                    }
                    task.body.run();
                }
            }
            tasks.removeIf(task -> task.cancelled);
        }
    }

    private Object server(Object proxy, Method method, Object[] args) {
        return switch (method.getName()) {
            case "getWorld" -> world;
            case "getWorlds" -> List.of(world);
            case "getScheduler" -> scheduler;
            case "getPluginManager" -> proxy(PluginManager.class, (p, m, a) -> {
                if (m.getName().equals("registerEvents")) listeners.add(a[0]);
                return null;
            });
            case "getCurrentTick" -> currentTick;
            case "getLogger" -> Logger.getLogger("FakeServer");
            case "getName", "getVersion", "getBukkitVersion", "getMinecraftVersion" -> "fake";
            default -> null;
        };
    }

    @SuppressWarnings("unchecked")
    private Object world(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "getName":
                return "newplayer";
            case "isChunkLoaded":
                if (args.length == 2 && args[0] instanceof Integer x && args[1] instanceof Integer z) {
                    return loadedChunks.contains(Chunk.getChunkKey(x, z));
                }
                return null;
            case "getChunkAt":
                if (args[0] instanceof Location location) {
                    return forceLoad(location);
                }
                if (args[0] instanceof Integer x && args[1] instanceof Integer z) {
                    forcedChunkLoads++;
                    return chunk(x, z);
                }
                return null;
            case "loadChunk":
                forcedChunkLoads++;
                return true;
            case "playSound":
                if (args.length > 1 && args[1] instanceof String sound) sounds.add(sound);
                return null;
            case "getNearbyEntitiesByType":
                Class<?> wanted = (Class<?>) args[0];
                return near.stream().filter(wanted::isInstance).toList();
            case "rayTraceEntities":
                Predicate<Entity> filter = null;
                for (Object arg : args) {
                    if (arg instanceof Predicate<?> predicate) filter = (Predicate<Entity>) predicate;
                }
                return rayTrace((Location) args[0], (Vector) args[1], ((Number) args[2]).doubleValue(), filter);
            case "spawnEntity":
                return spawn(((EntityType) args[1]).getEntityClass(), (Location) args[0], null);
            case "spawn":
                Consumer<Entity> setup = null;
                Class<? extends Entity> type = null;
                for (Object arg : args) {
                    if (arg instanceof Consumer<?> consumer) setup = (Consumer<Entity>) consumer;
                    if (arg instanceof Class<?> c) type = (Class<? extends Entity>) c;
                }
                return spawn(type, (Location) args[0], setup);
            default:
                return null;
        }
    }

    private Entity spawn(Class<? extends Entity> type, Location location, Consumer<Entity> setup) {
        FakeEntity fake = new FakeEntity(type.getSimpleName(), location);
        spawned.add(fake);
        Entity entity = fake.proxy = proxy(type, (p, m, a) -> switch (m.getName()) {
            case "setPersistent" -> {
                fake.persistent = (Boolean) a[0];
                yield null;
            }
            case "isPersistent" -> fake.persistent;
            case "remove" -> {
                fake.removed = true;
                yield null;
            }
            case "isValid" -> !fake.removed;
            case "isDead" -> fake.removed;
            case "getUniqueId" -> fake.id;
            case "getLocation" -> fake.location.clone();
            case "getWorld" -> world;
            case "getChunk" -> forceLoad(fake.location);
            case "teleport" -> {
                if (a[0] instanceof Location to) fake.location = to.clone();
                yield true;
            }
            default -> property(fake.properties, m.getName(), a);
        });
        if (setup != null) {
            setup.accept(entity);
        }
        return entity;
    }

    /** The nearest interaction box on the ray that passes the filter, as the server would find it. */
    private RayTraceResult rayTrace(Location start, Vector direction, double distance, Predicate<Entity> filter) {
        RayTraceResult nearest = null;
        double best = Double.MAX_VALUE;
        for (FakeEntity fake : spawned) {
            if (fake.removed || !fake.type.equals("Interaction") || (filter != null && !filter.test(fake.proxy))) {
                continue;
            }
            double width = fake.properties.get("InteractionWidth") instanceof Number n ? n.doubleValue() : 0;
            double height = fake.properties.get("InteractionHeight") instanceof Number n ? n.doubleValue() : 0;
            Location at = fake.location;
            BoundingBox box = new BoundingBox(at.getX() - width / 2, at.getY(), at.getZ() - width / 2,
                    at.getX() + width / 2, at.getY() + height, at.getZ() + width / 2);
            RayTraceResult hit = box.rayTrace(start.toVector(), direction, distance);
            if (hit != null && hit.getHitPosition().distanceSquared(start.toVector()) < best) {
                best = hit.getHitPosition().distanceSquared(start.toVector());
                nearest = new RayTraceResult(hit.getHitPosition(), fake.proxy, hit.getHitBlockFace());
            }
        }
        return nearest;
    }

    /** Setters store a value that the matching getter then returns, as on a real entity. */
    private static Object property(Map<String, Object> properties, String method, Object[] args) {
        if (method.equals("text")) {
            method = args.length == 1 ? "setText" : "getText";
        }
        if (method.startsWith("set") && args.length == 1) {
            properties.put(method.substring(3), args[0]);
            return null;
        }
        if (method.startsWith("get") && args.length == 0) {
            return properties.get(method.substring(3));
        }
        if (method.startsWith("is") && args.length == 0) {
            return properties.get(method.substring(2));
        }
        return null;
    }

    private Chunk forceLoad(Location location) {
        forcedChunkLoads++;
        return chunk(location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }

    private Chunk chunk(int x, int z) {
        return proxy(Chunk.class, (p, m, a) -> switch (m.getName()) {
            case "getX" -> x;
            case "getZ" -> z;
            case "getWorld" -> world;
            case "getChunkKey" -> Chunk.getChunkKey(x, z);
            case "isLoaded" -> loadedChunks.contains(Chunk.getChunkKey(x, z));
            default -> null;
        });
    }

    @SuppressWarnings("unchecked")
    private Object scheduler(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "runTask":
                return schedule(args[1], 1, 0);
            case "runTaskLater":
                return schedule(args[1], (Long) args[2], 0);
            case "runTaskTimer":
                return schedule(args[1], (Long) args[2], (Long) args[3]);
            case "cancelTask":
                tasks.stream().filter(task -> task.id == (Integer) args[0]).forEach(task -> task.cancelled = true);
                return null;
            default:
                throw new UnsupportedOperationException("FakeServer has no scheduler method " + method.getName());
        }
    }

    @SuppressWarnings("unchecked")
    private BukkitTask schedule(Object body, long delay, long period) {
        Task task = new Task(nextTaskId++, currentTick + Math.max(1, delay), period);
        BukkitTask handle = proxy(BukkitTask.class, (p, m, a) -> switch (m.getName()) {
            case "getTaskId" -> task.id;
            case "isCancelled" -> task.cancelled;
            case "isSync" -> true;
            case "cancel" -> {
                task.cancelled = true;
                yield null;
            }
            default -> null;
        });
        task.body = body instanceof Runnable runnable ? runnable : () -> ((Consumer<BukkitTask>) body).accept(handle);
        tasks.add(task);
        return handle;
    }

    @SuppressWarnings("unchecked")
    static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(FakeServer.class.getClassLoader(), new Class<?>[]{type}, (p, m, a) -> {
            Object[] args = a == null ? new Object[0] : a;
            switch (m.getName()) {
                case "equals":
                    return p == args[0];
                case "hashCode":
                    return System.identityHashCode(p);
                case "toString":
                    return "fake " + type.getSimpleName();
                default:
                    Object result = handler.invoke(p, m, args);
                    return result != null ? result : nothing(m.getReturnType());
            }
        });
    }

    private static Object nothing(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0f;
        if (type == double.class) return 0d;
        if (type == short.class) return (short) 0;
        if (type == byte.class) return (byte) 0;
        return null;
    }
}
