package fr.allan.zenclient.late;

import com.google.common.collect.MapMaker;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What the code that the late injector puts into the game calls back into. A mixin handler normally runs merged into
 * its target, so it can use the target's fields and methods (@Shadow) and own extra fields (@Unique); loaded classes
 * cannot get new members, so those go through here instead.
 */
public final class LateRuntime {
    private static final Map<String, Field> FIELDS = new ConcurrentHashMap<>();
    private static final Map<String, Method> METHODS = new ConcurrentHashMap<>();
    private static final Map<String, Site> SITES = new ConcurrentHashMap<>();
    // Extra per-object fields (@Unique), held weakly by identity so they go away with their object
    private static final Map<Object, Map<String, Object>> UNIQUE = new MapMaker().weakKeys().makeMap();

    private LateRuntime() {
    }

    private static final java.util.Set<String> FAILED = ConcurrentHashMap.newKeySet();

    /** An @Inject handler threw: the game goes on without it (see the agent's HandlerRewriter.guard). */
    public static void hookFailed(Throwable t, String handler) {
        if (FAILED.add(handler)) {
            com.mojang.logging.LogUtils.getLogger().error("[ZenClient] hook {} failed and was skipped (logged once)", handler, t);
        }
    }

    // ---- @Shadow fields and methods: the target's own, found by name through its class hierarchy

    private static Field field(Class<?> type, String name) {
        return FIELDS.computeIfAbsent(type.getName() + "#" + name, k -> {
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                try {
                    Field f = c.getDeclaredField(name);
                    f.setAccessible(true);
                    return f;
                } catch (NoSuchFieldException ignored) {
                }
            }

            throw new IllegalStateException("No field " + name + " in " + type.getName());
        });
    }

    public static Object sget(Object self, String name) {
        try {
            return field(self.getClass(), name).get(self);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void sput(Object self, Object value, String name) {
        try {
            field(self.getClass(), name).set(self, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    static String descriptor(Method m) {
        StringBuilder sb = new StringBuilder("(");
        for (Class<?> p : m.getParameterTypes()) {
            sb.append(p.descriptorString());
        }

        return sb.append(')').append(m.getReturnType().descriptorString()).toString();
    }

    static Method method(Class<?> type, String name, String desc) {
        return METHODS.computeIfAbsent(type.getName() + "#" + name + desc, k -> {
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                Method found = declared(c, name, desc);
                if (found != null) {
                    return found;
                }

                for (Class<?> i : c.getInterfaces()) {
                    found = declared(i, name, desc);
                    if (found != null) {
                        return found;
                    }
                }
            }

            throw new IllegalStateException("No method " + name + desc + " in " + type.getName());
        });
    }

    private static Method declared(Class<?> c, String name, String desc) {
        for (Method m : c.getDeclaredMethods()) {
            if (m.getName().equals(name) && descriptor(m).equals(desc)) {
                m.setAccessible(true);
                return m;
            }
        }

        return null;
    }

    public static Object scall(Object self, String name, String desc, Object[] args) {
        try {
            return method(self.getClass(), name, desc).invoke(self, args);
        } catch (InvocationTargetException e) {
            throw sneaky(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- @Unique fields: stored next to the object instead of in it

    public static Object uget(Object self, String name, String desc) {
        Map<String, Object> map = UNIQUE.get(self);
        Object value = map == null ? null : map.get(name);
        if (value != null) {
            return value;
        }

        return switch (desc) {
            case "Z" -> Boolean.FALSE;
            case "B" -> (byte)0;
            case "C" -> (char)0;
            case "S" -> (short)0;
            case "I" -> 0;
            case "J" -> 0L;
            case "F" -> 0.0F;
            case "D" -> 0.0;
            default -> null;
        };
    }

    public static void uput(Object self, Object value, String name) {
        UNIQUE.computeIfAbsent(self, k -> new ConcurrentHashMap<>());
        if (value == null) {
            UNIQUE.get(self).remove(name);
        } else {
            UNIQUE.get(self).put(name, value);
        }
    }

    // ---- @WrapOperation: the handler gets an Operation that runs the call it replaced

    public static Object wrap(String key, Object self, Object[] args, Object[] locals) {
        try {
            return SITES.computeIfAbsent(key, Site::new).run(self, args, locals);
        } catch (Throwable t) {
            throw sneaky(t);
        }
    }

    private static final class Site {
        private final MethodHandle handler;
        private final MethodHandle original;
        private final boolean handlerStatic;

        Site(String key) {
            // mixin | handler name | handler descriptor | opcode | owner | name | desc | S or I
            String[] p = key.split("\\|");
            try {
                ClassLoader loader = LateRuntime.class.getClassLoader();
                Class<?> mixin = Class.forName(p[0].replace('/', '.'), true, loader);
                Method h = null;
                for (Method m : mixin.getDeclaredMethods()) {
                    if (m.getName().equals(p[1]) && descriptor(m).equals(p[2])) {
                        h = m;
                    }
                }

                if (h == null) {
                    throw new IllegalStateException("No handler " + p[1] + p[2] + " in " + p[0]);
                }

                h.setAccessible(true);
                Method o = method(Class.forName(p[4].replace('/', '.'), false, loader), p[5], p[6]);
                MethodHandles.Lookup lookup = MethodHandles.lookup();
                this.handler = spread(lookup.unreflect(h));
                this.original = spread(lookup.unreflect(o));
                this.handlerStatic = p[7].equals("S");
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        // (Object[]) -> Object, whatever the real parameter and return types are
        private static MethodHandle spread(MethodHandle h) {
            h = h.asFixedArity();
            int n = h.type().parameterCount();
            return h.asType(MethodType.genericMethodType(n)).asSpreader(Object[].class, n);
        }

        Object run(Object self, Object[] args, Object[] locals) throws Throwable {
            Operation<Object> op = a -> {
                try {
                    return (Object)this.original.invokeExact((Object[])a);
                } catch (Throwable t) {
                    throw sneaky(t);
                }
            };
            int first = this.handlerStatic ? 0 : 1;
            Object[] call = new Object[first + args.length + 1 + locals.length];
            if (first == 1) {
                call[0] = self;
            }

            System.arraycopy(args, 0, call, first, args.length);
            call[first + args.length] = op;
            System.arraycopy(locals, 0, call, first + args.length + 1, locals.length);
            return (Object)this.handler.invokeExact(call);
        }
    }

    @SuppressWarnings("unchecked")
    static <T extends Throwable> RuntimeException sneaky(Throwable t) throws T {
        throw (T)t;
    }
}
