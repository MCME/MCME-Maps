package com.ticxo.modelengine.api;

import com.ticxo.modelengine.api.animation.handler.AnimationHandler;
import com.ticxo.modelengine.api.generator.blueprint.ModelBlueprint;
import com.ticxo.modelengine.api.model.ActiveModel;
import com.ticxo.modelengine.api.model.ModeledEntity;
import org.bukkit.entity.Entity;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Stand-in for ModelEngine in unit tests. The test classes come before the real ModelEngine on
 * the test classpath, so the plugin gets these do-nothing models instead of the real ones.
 * Only the methods the plugin calls are here. It notes every animation that is played, and can
 * be told to fail on some models, as ModelEngine does for a model that is missing.
 */
public final class ModelEngineAPI {

    /** Animations played, as "model:animation", in order. */
    public static final List<String> PLAYED = new ArrayList<>();

    /** Names of models that fail to load; "*" for all of them. */
    public static final Set<String> BROKEN = new HashSet<>();

    private ModelEngineAPI() {
    }

    public static void reset() {
        PLAYED.clear();
        BROKEN.clear();
    }

    public static ModeledEntity createModeledEntity(Entity entity) {
        return stub(ModeledEntity.class);
    }

    public static ActiveModel createActiveModel(ModelBlueprint blueprint) {
        String name = blueprint.getName();
        if (BROKEN.contains("*") || BROKEN.contains(name)) {
            throw new IllegalStateException("The model " + name + " could not be loaded");
        }
        AnimationHandler animations = proxy(AnimationHandler.class, (method, args) -> {
            if (method.equals("playAnimation") && args[0] instanceof String animation) {
                PLAYED.add(name + ":" + animation);
            }
        });
        return proxy(ActiveModel.class, (method, args) -> { }, animations);
    }

    public static ModelBlueprint getBlueprint(String name) {
        ModelBlueprint blueprint = new ModelBlueprint();
        blueprint.setName(name);
        return blueprint;
    }

    private interface Calls {
        void call(String method, Object[] args);
    }

    private static <T> T stub(Class<T> type) {
        return proxy(type, (method, args) -> { });
    }

    /**
     * A model object that does nothing but tell {@code calls}. Methods that return another
     * ModelEngine interface return {@code answer} if it fits, otherwise a new stub.
     */
    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Calls calls, Object... answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Object[] arguments = args == null ? new Object[0] : args;
            switch (method.getName()) {
                case "equals":
                    return proxy == arguments[0];
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "toString":
                    return "stub " + type.getSimpleName();
                default:
                    calls.call(method.getName(), arguments);
                    Class<?> result = method.getReturnType();
                    if (result == boolean.class) return false;
                    if (result == int.class) return 0;
                    if (result == long.class) return 0L;
                    if (result == float.class) return 0f;
                    if (result == double.class) return 0d;
                    for (Object answer : answers) {
                        if (result.isInstance(answer)) return answer;
                    }
                    return result.isInterface() && result.getName().startsWith("com.ticxo") ? stub(result) : null;
            }
        });
    }
}
