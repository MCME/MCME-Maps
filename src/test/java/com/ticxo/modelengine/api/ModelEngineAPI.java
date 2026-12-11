package com.ticxo.modelengine.api;

import com.ticxo.modelengine.api.generator.blueprint.ModelBlueprint;
import com.ticxo.modelengine.api.model.ActiveModel;
import com.ticxo.modelengine.api.model.ModeledEntity;
import org.bukkit.entity.Entity;

import java.lang.reflect.Proxy;

/**
 * Stand-in for ModelEngine in unit tests. The test classes come before the real ModelEngine on
 * the test classpath, so the plugin gets these do-nothing models instead of the real ones.
 * Only the methods the plugin calls are here.
 */
public final class ModelEngineAPI {

    private ModelEngineAPI() {
    }

    public static ModeledEntity createModeledEntity(Entity entity) {
        return stub(ModeledEntity.class);
    }

    public static ActiveModel createActiveModel(ModelBlueprint blueprint) {
        return stub(ActiveModel.class);
    }

    public static ModelBlueprint getBlueprint(String name) {
        return null;
    }

    /** A model object that does nothing; methods that return another ModelEngine interface return a stub too. */
    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) ->
                switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "stub " + type.getSimpleName();
                    default -> {
                        Class<?> result = method.getReturnType();
                        if (result == boolean.class) yield false;
                        if (result == int.class) yield 0;
                        if (result == long.class) yield 0L;
                        if (result == float.class) yield 0f;
                        if (result == double.class) yield 0d;
                        yield result.isInterface() && result.getName().startsWith("com.ticxo") ? stub(result) : null;
                    }
                });
    }
}
