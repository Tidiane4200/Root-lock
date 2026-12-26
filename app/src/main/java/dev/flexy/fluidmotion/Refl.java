package dev.flexy.fluidmotion;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class Refl {
    private static final Map<String, Field> FIELDS = new ConcurrentHashMap<>();
    private static final Map<String, Method> METHODS = new ConcurrentHashMap<>();
    private static final Set<String> MISSING = ConcurrentHashMap.newKeySet();

    private Refl() {
    }

    public static Class<?> findClass(String name, ClassLoader cl) {
        try {
            return Class.forName(name, false, cl);
        } catch (Throwable ignored) {
            if (MISSING.add("class:" + name)) {
                XLog.i("class not found: " + name);
            }
            return null;
        }
    }

    public static Class<?> findClassAny(ClassLoader cl, String... names) {
        if (names == null) {
            return null;
        }
        for (String name : names) {
            try {
                return Class.forName(name, false, cl);
            } catch (Throwable ignored) {
            }
        }
        if (names.length > 0 && MISSING.add("class:" + names[0])) {
            XLog.i("class not found (any): " + names[0]);
        }
        return null;
    }

    public static Field field(Class<?> cls, String name) {
        if (cls == null || name == null) {
            return null;
        }
        String key = cls.getName() + "#" + name;
        Field cached = FIELDS.get(key);
        if (cached != null) {
            return cached;
        }
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                FIELDS.put(key, f);
                return f;
            } catch (Throwable ignored) {
            }
        }
        if (MISSING.add("field:" + key)) {
            XLog.i("field not found: " + key);
        }
        return null;
    }

    public static Object get(Object obj, String name) {
        if (obj == null) {
            return null;
        }
        Field f = field(obj.getClass(), name);
        if (f == null) {
            return null;
        }
        try {
            return f.get(obj);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean set(Object obj, String name, Object value) {
        if (obj == null) {
            return false;
        }
        Field f = field(obj.getClass(), name);
        if (f == null) {
            return false;
        }
        try {
            f.set(obj, value);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static int getInt(Object obj, String name, int def) {
        Object v = get(obj, name);
        return v instanceof Integer ? (Integer) v : def;
    }

    public static boolean getBool(Object obj, String name, boolean def) {
        Object v = get(obj, name);
        return v instanceof Boolean ? (Boolean) v : def;
    }

    public static Method method(Class<?> cls, String name, int paramCount) {
        if (cls == null || name == null) {
            return null;
        }
        String key = cls.getName() + "#" + name + "/" + paramCount;
        Method cached = METHODS.get(key);
        if (cached != null) {
            return cached;
        }
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                for (Method cand : c.getDeclaredMethods()) {
                    if (cand.getName().equals(name) && cand.getParameterTypes().length == paramCount) {
                        cand.setAccessible(true);
                        METHODS.put(key, cand);
                        return cand;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (MISSING.add("method:" + key)) {
            XLog.i("method not found: " + key);
        }
        return null;
    }

    public static Method methodSilent(Class<?> cls, String name, int paramCount) {
        if (cls == null || name == null) {
            return null;
        }
        String key = cls.getName() + "#" + name + "/" + paramCount;
        Method cached = METHODS.get(key);
        if (cached != null) {
            return cached;
        }
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                for (Method cand : c.getDeclaredMethods()) {
                    if (cand.getName().equals(name) && cand.getParameterTypes().length == paramCount) {
                        cand.setAccessible(true);
                        METHODS.put(key, cand);
                        return cand;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static Object call(Object obj, String name, Object... args) {
        if (obj == null) {
            return null;
        }
        Method m = method(obj.getClass(), name, args.length);
        if (m == null) {
            return null;
        }
        try {
            return m.invoke(obj, args);
        } catch (Throwable t) {
            XLog.e("call failed: " + name, t);
            return null;
        }
    }

    public static int hookAll(Class<?> cls, String name, XC_MethodHook hook) {
        if (cls == null) {
            return 0;
        }
        int n = 0;
        try {
            for (Method m : cls.getDeclaredMethods()) {
                if (m.getName().equals(name) && !Modifier.isAbstract(m.getModifiers())) {
                    XposedBridge.hookMethod(m, hook);
                    n++;
                }
            }
        } catch (Throwable t) {
            XLog.e("hookAll failed: " + cls.getName() + "#" + name, t);
        }
        if (n == 0) {
            XLog.i("nothing to hook: " + cls.getName() + "#" + name);
        }
        return n;
    }

    public static int hookAll(ClassLoader cl, String className, String name, XC_MethodHook hook) {
        Class<?> cls = findClass(className, cl);
        if (cls == null) {
            return 0;
        }
        return hookAll(cls, name, hook);
    }

    public static int hookConstructors(ClassLoader cl, String className, XC_MethodHook hook) {
        Class<?> cls = findClass(className, cl);
        if (cls == null) {
            return 0;
        }
        try {
            Set<?> set = XposedBridge.hookAllConstructors(cls, hook);
            int n = set != null ? set.size() : 0;
            if (n == 0) {
                XLog.i("no constructors hooked: " + className);
            }
            return n;
        } catch (Throwable t) {
            XLog.e("hookConstructors failed: " + className, t);
            return 0;
        }
    }
}
