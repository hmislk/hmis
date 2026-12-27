package com.divudi.core.entity;

import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.persistence.Basic;
import javax.persistence.Embeddable;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.MappedSuperclass;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** All simple fields of an entity load with the entity. The rule is in developer_docs/rules/code.md. */
class EntityFieldsLoadedAtOnceTest {

    private static final Path CLASSES = Paths.get("target", "classes");

    /** Large documents, read on demand. */
    private static final Set<String> LISTED_EXCEPTIONS
            = new TreeSet<>(Arrays.asList("FinalBillPdfSnapshot.pdfBytes", "Upload.baImage"));

    @Test
    void onlyTheListedFieldsAreLazy() throws Exception {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(CLASSES)) {
            files = walk.filter(f -> f.toString().endsWith(".class")).collect(Collectors.toList());
        }
        ClassLoader loader = EntityFieldsLoadedAtOnceTest.class.getClassLoader();
        Set<String> lazy = new TreeSet<>();
        int types = 0;
        for (Path file : files) {
            String relative = CLASSES.relativize(file).toString().replace('\\', '/');
            String name = relative.substring(0, relative.length() - ".class".length()).replace('/', '.');
            if (!name.startsWith("com.divudi.")) {
                continue;
            }
            Class<?> type = Class.forName(name, false, loader);
            if (!type.isAnnotationPresent(Entity.class) && !type.isAnnotationPresent(MappedSuperclass.class)
                    && !type.isAnnotationPresent(Embeddable.class)) {
                continue;
            }
            types++;
            for (Field field : type.getDeclaredFields()) {
                if (isLazy(field)) {
                    lazy.add(type.getSimpleName() + "." + field.getName());
                }
            }
            for (Method method : type.getDeclaredMethods()) {
                if (isLazy(method)) {
                    lazy.add(type.getSimpleName() + "." + method.getName());
                }
            }
        }
        assertTrue(types > 100, "the entities were not found");
        assertEquals(LISTED_EXCEPTIONS, lazy);
    }

    private static boolean isLazy(AnnotatedElement element) {
        Basic basic = element.getAnnotation(Basic.class);
        return basic != null && basic.fetch() == FetchType.LAZY;
    }
}
