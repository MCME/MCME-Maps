package com.mcmiddleearth.mapInteraction;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;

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

    /** A player standing at the book of the hub. */
    public Player player(String name) {
        UUID id = UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Location standing = new Location(world, 869.5, -29, 532.5, 90, 20);
        List<byte[]> messages = new ArrayList<>();
        List<String> said = new ArrayList<>();
        Player player = proxy(Player.class, (p, m, a) -> switch (m.getName()) {
            case "getName" -> name;
            case "getUniqueId" -> id;
            case "getWorld" -> world;
            case "getLocation" -> standing.clone();
            case "getEyeLocation" -> standing.clone().add(0, 1.62, 0);
            case "isOnline" -> true;
            case "sendPluginMessage" -> {
                messages.add((byte[]) a[2]);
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
        return player;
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
            case "getPluginManager" -> proxy(PluginManager.class, (p, m, a) -> null);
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
        Entity entity = proxy(type, (p, m, a) -> switch (m.getName()) {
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
