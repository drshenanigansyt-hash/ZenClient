package fr.allan.zenclient.agent;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.SimpleVerifier;

/**
 * Class relationships read from class files, never by loading classes: loading a game class from inside a transformer
 * could start another transformation in the middle of this one.
 */
final class Hierarchy {
    /** found is false for a class whose file could not be read: nothing is known about it. */
    record Info(String name, String superName, String[] interfaces, boolean isInterface, boolean found) {
    }

    private static final Info OBJECT = new Info("java/lang/Object", null, new String[0], false, true);
    private final ClassLoader loader;
    private final Map<String, Info> cache = new ConcurrentHashMap<>();

    Hierarchy(ClassLoader loader) {
        this.loader = loader;
    }

    Info info(String name) {
        Info known = this.cache.get(name);
        if (known != null) {
            return known;
        }

        Info made = name.equals("java/lang/Object") ? OBJECT : this.read(name);
        this.cache.put(name, made);
        return made;
    }

    private Info read(String name) {
        byte[] bytes = this.bytes(name);
        if (bytes == null) {
            return new Info(name, "java/lang/Object", new String[0], false, false);
        }

        ClassReader reader = new ClassReader(bytes);
        return new Info(name, reader.getSuperName(), reader.getInterfaces(), (reader.getAccess() & Opcodes.ACC_INTERFACE) != 0, true);
    }

    private byte[] bytes(String name) {
        String file = name + ".class";
        try {
            InputStream in = null;
            if (name.startsWith("java/") || name.startsWith("javax/") || name.startsWith("jdk/") || name.startsWith("sun/")) {
                in = Object.class.getResourceAsStream("/" + file);
            }

            if (in == null && this.loader != null) {
                // The URL, not getResourceAsStream: the loader's stream would run the class through its transformers
                URL url = this.loader.getResource(file);
                if (url != null) {
                    in = url.openStream();
                }
            }

            if (in == null) {
                in = ClassLoader.getSystemResourceAsStream(file);
            }

            if (in == null) {
                return null;
            }

            try (InputStream stream = in) {
                return stream.readAllBytes();
            }
        } catch (IOException e) {
            return null;
        }
    }

    boolean isInterface(String name) {
        return this.info(name).isInterface();
    }

    /** Whether a value of type {@code from} can be put where {@code to} is expected. */
    boolean isAssignable(String to, String from) {
        if (to.equals(from) || to.equals("java/lang/Object")) {
            return true;
        }

        Info f = this.info(from);
        if (f.superName() != null && this.isAssignable(to, f.superName())) {
            return true;
        }

        for (String i : f.interfaces()) {
            if (this.isAssignable(to, i)) {
                return true;
            }
        }

        return false;
    }

    String common(String a, String b) {
        if (this.isAssignable(a, b)) {
            return a;
        } else if (this.isAssignable(b, a)) {
            return b;
        } else if (this.isInterface(a) || this.isInterface(b)) {
            return "java/lang/Object";
        } else {
            String c = a;

            do {
                c = this.info(c).superName();
                if (c == null) {
                    return "java/lang/Object";
                }
            } while (!this.isAssignable(c, b));

            return c;
        }
    }

    /** A ClassWriter that works out frames with this hierarchy. */
    static final class Writer extends ClassWriter {
        private final Hierarchy hierarchy;

        Writer(int flags, Hierarchy hierarchy) {
            super(flags);
            this.hierarchy = hierarchy;
        }

        @Override
        protected String getCommonSuperClass(String a, String b) {
            return this.hierarchy.common(a, b);
        }
    }

    /** The frame analysis that tells which types the locals hold, without loading classes. */
    static final class Types extends SimpleVerifier {
        private final Hierarchy hierarchy;

        Types(Hierarchy hierarchy) {
            super(Opcodes.ASM9, null, null, null, false);
            this.hierarchy = hierarchy;
        }

        @Override
        protected boolean isInterface(Type type) {
            return type.getSort() == Type.OBJECT && this.hierarchy.isInterface(type.getInternalName());
        }

        @Override
        protected Type getSuperClass(Type type) {
            if (type.getSort() != Type.OBJECT) {
                return Type.getObjectType("java/lang/Object");
            }

            String s = this.hierarchy.info(type.getInternalName()).superName();
            return s == null ? null : Type.getObjectType(s);
        }

        @Override
        protected boolean isAssignableFrom(Type to, Type from) {
            if (to.equals(from)) {
                return true;
            }

            int toSort = to.getSort();
            int fromSort = from.getSort();
            boolean toObject = toSort == Type.OBJECT && to.getInternalName().equals("java/lang/Object");
            if (toObject && (fromSort == Type.OBJECT || fromSort == Type.ARRAY)) {
                return true;
            } else if (toSort == Type.OBJECT && fromSort == Type.OBJECT) {
                return this.hierarchy.isAssignable(to.getInternalName(), from.getInternalName());
            } else if (toSort == Type.ARRAY && fromSort == Type.ARRAY) {
                Type toElement = to.getElementType();
                Type fromElement = from.getElementType();
                if (to.getDimensions() == from.getDimensions()) {
                    return toElement.getSort() == Type.OBJECT && fromElement.getSort() == Type.OBJECT ? this.isAssignableFrom(toElement, fromElement) : toElement.equals(fromElement);
                }

                // X[][] fits Object[]
                return from.getDimensions() > to.getDimensions() && toElement.getSort() == Type.OBJECT && toElement.getInternalName().equals("java/lang/Object");
            } else if (toSort == Type.OBJECT && fromSort == Type.ARRAY) {
                String n = to.getInternalName();
                return n.equals("java/lang/Cloneable") || n.equals("java/io/Serializable");
            }

            return false;
        }

        // The original loads the expected class to see whether it is an interface; this asks the class files instead
        @Override
        protected boolean isSubTypeOf(BasicValue value, BasicValue expected) {
            Type expectedType = expected.getType();
            Type type = value.getType();
            if (expectedType.getSort() != Type.OBJECT && expectedType.getSort() != Type.ARRAY) {
                return super.isSubTypeOf(value, expected);
            } else if (type.getSort() == Type.OBJECT && type.getInternalName().equals("null")) {
                return true;
            } else if (type.getSort() != Type.OBJECT && type.getSort() != Type.ARRAY) {
                return false;
            } else if (this.isAssignableFrom(expectedType, type)) {
                return true;
            } else {
                // Merging two classes can only give a class, so a value that was merged is accepted where an interface is expected
                // (and a type whose class file cannot be read is not judged: the JVM will, when it verifies the result)
                return expectedType.getSort() == Type.OBJECT
                    && (this.hierarchy.isInterface(expectedType.getInternalName()) || !this.hierarchy.info(expectedType.getInternalName()).found());
            }
        }

        @Override
        public BasicValue newValue(Type type) {
            return super.newValue(type);
        }
    }
}
