package fr.allan.zenclient.late;

import com.google.common.collect.MapMaker;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Use of the mixin accessor and invoker interfaces ({@code mixin/*Accessor}, {@code *Invoker}) that works with or
 * without the mixins applied. With them applied the object already is the interface; injected late it is not (a loaded
 * class cannot get an interface), so this returns a proxy that reads the field or calls the method by reflection, with
 * the names written in the interface's own annotations.
 */
public final class Access {
    private static final Map<Object, Map<Class<?>, Object>> PROXIES = new MapMaker().weakKeys().makeMap();
    private static final Map<Method, Binding> BINDINGS = new ConcurrentHashMap<>();

    private Access() {
    }

    public static <T> T of(Class<T> iface, Object target) {
        if (iface.isInstance(target)) {
            return iface.cast(target);
        }

        Object proxy = PROXIES.computeIfAbsent(target, k -> new ConcurrentHashMap<>())
            .computeIfAbsent(iface, i -> Proxy.newProxyInstance(i.getClassLoader(), new Class<?>[]{i}, new Handler(target)));
        return iface.cast(proxy);
    }

    private record Binding(Field field, Method method) {
    }

    private static final class Handler implements InvocationHandler {
        private final Object target;

        Handler(Object target) {
            this.target = target;
        }

        @Override
        public Object invoke(Object proxy, Method m, Object[] args) throws Throwable {
            if (m.getDeclaringClass() == Object.class) {
                return switch (m.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> "Access to " + this.target;
                };
            }

            Binding b = BINDINGS.computeIfAbsent(m, k -> bind(k, this.target.getClass()));
            try {
                if (b.field() != null) {
                    if (args == null || args.length == 0) {
                        return b.field().get(this.target);
                    }

                    b.field().set(this.target, args[0]);
                    return null;
                }

                return b.method().invoke(this.target, args);
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }

    private static Binding bind(Method m, Class<?> type) {
        Accessor accessor = m.getAnnotation(Accessor.class);
        Invoker invoker = m.getAnnotation(Invoker.class);
        if (accessor != null) {
            Field f = LateRuntime_field(type, accessor.value());
            return new Binding(f, null);
        } else if (invoker != null) {
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                for (Method candidate : c.getDeclaredMethods()) {
                    if (candidate.getName().equals(invoker.value()) && java.util.Arrays.equals(candidate.getParameterTypes(), m.getParameterTypes())) {
                        candidate.setAccessible(true);
                        return new Binding(null, candidate);
                    }
                }
            }

            throw new IllegalStateException("No method " + invoker.value() + " in " + type.getName());
        }

        throw new IllegalStateException(m + " is not an accessor or invoker");
    }

    private static Field LateRuntime_field(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }

        throw new IllegalStateException("No field " + name + " in " + type.getName());
    }
}
