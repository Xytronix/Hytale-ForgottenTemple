package com.xytronix.forgottentemple;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.constantpool.ClassEntry;
import java.lang.classfile.constantpool.FieldRefEntry;
import java.lang.classfile.constantpool.InterfaceMethodRefEntry;
import java.lang.classfile.constantpool.MemberRefEntry;
import java.lang.classfile.constantpool.MethodRefEntry;
import java.lang.classfile.constantpool.PoolEntry;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * Resolves every Hytale class, method and field the mod's compiled classes reference against the server jar on the
 * test classpath. The build runs it once against 0.8.0-pre.7 and once against 0.7.7, so a call that exists on only one
 * line fails the build even when no other test executes it. The only allowed gap is the pre-release
 * {@code IWorldGen.generate} shape, which is never called on 0.7.7.
 */
class ServerLinkageTest {

    private static final String RELEASE = "0.7.7";
    private static final Set<String> ONLY_ON_PRE_RELEASE = Set.of(
            "com/hypixel/hytale/server/core/work/WorkItem", "com/hypixel/hytale/server/core/work/WorkItem.completed");

    @Test
    void everyHytaleReferenceLinksOnTheTestServer() throws Exception {
        boolean release = RELEASE.equals(System.getProperty("hytale.test.server.version"));
        ClassLoader loader = getClass().getClassLoader();
        Set<String> missing = new TreeSet<>();
        List<Path> classes;
        try (var walk = Files.walk(Path.of("target/classes"))) {
            classes = walk.filter(p -> p.toString().endsWith(".class")).toList();
        }
        for (Path file : classes) {
            ClassModel model = ClassFile.of().parse(Files.readAllBytes(file));
            for (PoolEntry entry : model.constantPool()) {
                String problem = check(entry, loader);
                if (problem != null && !(release && allowedOnRelease(problem, model))) {
                    missing.add(model.thisClass().asInternalName() + " -> " + problem);
                }
            }
        }
        assertEquals(
                new TreeSet<String>(),
                missing,
                "references missing on server " + System.getProperty("hytale.test.server.version"));
    }

    private static boolean allowedOnRelease(String problem, ClassModel model) {
        String owner = model.thisClass().asInternalName();
        if (!owner.equals("com/xytronix/forgottentemple/worldgen/ForgottenTempleWorldGen")) {
            return false;
        }
        String key = problem.contains(" ") ? problem.substring(0, problem.indexOf(' ')) : problem;
        return ONLY_ON_PRE_RELEASE.contains(key)
                || key.startsWith("com/hypixel/hytale/server/core/universe/world/worldgen/IWorldGen.generate");
    }

    private static String check(PoolEntry entry, ClassLoader loader) {
        if (entry instanceof ClassEntry classEntry) {
            String name = classEntry.asInternalName();
            if (name.startsWith("[")) {
                name = name.replaceFirst("^\\[+L?", "").replace(";", "");
            }
            if (!name.startsWith("com/hypixel/")) {
                return null;
            }
            return load(name, loader) == null ? name : null;
        }
        if (entry instanceof MemberRefEntry ref) {
            String owner = ref.owner().asInternalName();
            if (!owner.startsWith("com/hypixel/")) {
                return null;
            }
            Class<?> type = load(owner, loader);
            if (type == null) {
                return owner;
            }
            String name = ref.name().stringValue();
            String descriptor = ref.type().stringValue();
            boolean found = switch (ref) {
                case FieldRefEntry ignored -> findField(type, name, descriptor);
                case MethodRefEntry ignored -> findMethod(type, name, descriptor, loader);
                case InterfaceMethodRefEntry ignored -> findMethod(type, name, descriptor, loader);
                default -> true;
            };
            return found ? null : owner + "." + name + " " + descriptor;
        }
        return null;
    }

    private static Class<?> load(String internalName, ClassLoader loader) {
        try {
            return Class.forName(internalName.replace('/', '.'), false, loader);
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    private static boolean findField(Class<?> type, String name, String descriptor) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (field.getName().equals(name)
                        && descriptorOf(field.getType()).equals(descriptor)) {
                    return true;
                }
            }
            for (Class<?> i : c.getInterfaces()) {
                if (findField(i, name, descriptor)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean findMethod(Class<?> type, String name, String descriptor, ClassLoader loader) {
        List<Class<?>> todo = new ArrayList<>(List.of(type));
        while (!todo.isEmpty()) {
            Class<?> c = todo.removeFirst();
            Executable[] members;
            try {
                members = name.equals("<init>") ? c.getDeclaredConstructors() : c.getDeclaredMethods();
            } catch (LinkageError e) {
                return false;
            }
            for (Executable member : members) {
                if ((name.equals("<init>") || member.getName().equals(name))
                        && descriptorOf(member).equals(descriptor)) {
                    return true;
                }
            }
            if (name.equals("<init>")) {
                return false;
            }
            if (c.getSuperclass() != null) {
                todo.add(c.getSuperclass());
            }
            todo.addAll(Arrays.asList(c.getInterfaces()));
            if (c.isInterface()) {
                todo.add(Object.class);
            }
        }
        return false;
    }

    private static String descriptorOf(Executable member) {
        Class<?> returnType = member instanceof Method method ? method.getReturnType() : void.class;
        ClassDesc[] parameters = Arrays.stream(member.getParameterTypes())
                .map(ServerLinkageTest::classDesc)
                .toArray(ClassDesc[]::new);
        return MethodTypeDesc.of(classDesc(returnType), parameters).descriptorString();
    }

    private static String descriptorOf(Class<?> type) {
        return classDesc(type).descriptorString();
    }

    private static ClassDesc classDesc(Class<?> type) {
        return type.describeConstable().orElseThrow();
    }
}
