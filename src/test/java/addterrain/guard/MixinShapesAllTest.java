package addterrain.guard;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Every @Inject of every mixin of ours, against its target as the game and plain FTF have it: the target method exists, and the
 * handler's callback fits it (a value-returning target needs CallbackInfoReturnable). The game refuses a hook that doesn't fit,
 * and our soft-fail plugin then leaves the feature quietly off, so this is checked here, not found in game.
 */
class MixinShapesAllTest {
    private static final String CFG = "/additional_terrain.mixins.json";

    @Test
    void everyInjectFitsItsTarget() throws Exception {
        String json = new String(MixinShapesAllTest.class.getResourceAsStream(CFG).readAllBytes());
        com.google.gson.JsonObject cfg = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
        String pkg = cfg.get("package").getAsString();
        List<String> names = new ArrayList<>();
        for (String list : new String[] {"mixins", "client", "server"}) {
            if (cfg.has(list)) {
                cfg.getAsJsonArray(list).forEach(e -> names.add(e.getAsString()));
            }
        }
        List<String> wrong = new ArrayList<>();
        int checked = 0;
        for (String name : names) {
            ClassNode node = read(pkg + "." + name);
            List<String> targets = targets(node);
            for (MethodNode m : node.methods) {
                AnnotationNode inject = annotation(m, "Lorg/spongepowered/asm/mixin/injection/Inject;");
                if (inject == null) {
                    continue;
                }
                for (String spec : strings(inject, "method")) {
                    String target = spec.contains("(") ? spec.substring(0, spec.indexOf('(')) : spec;
                    String desc = spec.contains("(") ? spec.substring(spec.indexOf('(')) : null;
                    for (String owner : targets) {
                        Class<?> c;
                        try {
                            c = Class.forName(owner.replace('/', '.'), false, MixinShapesAllTest.class.getClassLoader());
                        } catch (ClassNotFoundException e) {
                            if (!pseudo(node)) {
                                throw e;
                            }
                            // (a class of a mod that need not be there, as the Still Life bridge: the test server runs with it)
                            continue;
                        }
                        boolean found = false, returns = false, voids = false;
                        for (Method t : all(c)) {
                            if (t.getName().equals(target) || (target.equals("<init>") && false)) {
                                if (desc != null && !Type.getMethodDescriptor(t).equals(desc)) {
                                    continue;
                                }
                                found = true;
                                if (t.getReturnType() == void.class) {
                                    voids = true;
                                } else {
                                    returns = true;
                                }
                            }
                        }
                        if (target.equals("<init>")) {
                            continue;
                        }
                        if (!found) {
                            wrong.add(name + "." + m.name + ": no method " + spec + " in " + owner);
                            continue;
                        }
                        boolean cir = m.desc.contains("Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;");
                        if (returns && !voids && !cir) {
                            wrong.add(name + "." + m.name + ": " + spec + " returns a value, the handler needs CallbackInfoReturnable");
                        }
                        if (voids && !returns && cir) {
                            wrong.add(name + "." + m.name + ": " + spec + " returns nothing, the handler needs CallbackInfo");
                        }
                        checked++;
                    }
                }
            }
        }
        assertTrue(wrong.isEmpty(), String.join("\n", wrong));
        assertTrue(checked > 10, "checked " + checked);
    }

    /** A shadowed field or method must be the target's own: one it only inherits makes the game refuse the whole mixin (the coast measure's, 2027-01-02). */
    @Test
    void everyShadowIsTheTargetsOwn() throws Exception {
        com.google.gson.JsonObject cfg = com.google.gson.JsonParser.parseString(new String(MixinShapesAllTest.class.getResourceAsStream(CFG).readAllBytes())).getAsJsonObject();
        List<String> wrong = new ArrayList<>();
        int checked = 0;
        for (String list : new String[] {"mixins", "client", "server"}) {
            if (!cfg.has(list)) {
                continue;
            }
            for (com.google.gson.JsonElement e : cfg.getAsJsonArray(list)) {
                ClassNode node = read(cfg.get("package").getAsString() + "." + e.getAsString());
                for (String owner : targets(node)) {
                    ClassNode target;
                    try (InputStream in = MixinShapesAllTest.class.getResourceAsStream("/" + owner.replace('.', '/') + ".class")) {
                        if (in == null) {
                            continue;
                        }
                        target = new ClassNode();
                        new ClassReader(in).accept(target, ClassReader.SKIP_CODE);
                    }
                    for (org.objectweb.asm.tree.FieldNode f : node.fields) {
                        if (shadow(f.visibleAnnotations) || shadow(f.invisibleAnnotations)) {
                            checked++;
                            if (target.fields.stream().noneMatch(t -> t.name.equals(f.name) && t.desc.equals(f.desc))) {
                                wrong.add(e.getAsString() + ": no field " + f.name + " in " + owner);
                            }
                        }
                    }
                    for (MethodNode m : node.methods) {
                        if (shadow(m.visibleAnnotations) || shadow(m.invisibleAnnotations)) {
                            checked++;
                            if (target.methods.stream().noneMatch(t -> t.name.equals(m.name) && t.desc.equals(m.desc))) {
                                wrong.add(e.getAsString() + ": no method " + m.name + " in " + owner);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(wrong.isEmpty(), String.join("\n", wrong));
        assertTrue(checked > 5, "checked " + checked);
    }

    /** A hook on what a method returns gets its arguments as they stand at the end: where the method writes over them they are no longer what it was asked with (the coast measure's seam did nothing in the game so). */
    @Test
    void noArgumentWrittenOverIsTaken() throws Exception {
        com.google.gson.JsonObject cfg = com.google.gson.JsonParser.parseString(new String(MixinShapesAllTest.class.getResourceAsStream(CFG).readAllBytes())).getAsJsonObject();
        List<String> wrong = new ArrayList<>();
        for (String list : new String[] {"mixins", "client", "server"}) {
            if (!cfg.has(list)) {
                continue;
            }
            for (com.google.gson.JsonElement e : cfg.getAsJsonArray(list)) {
                ClassNode node = read(cfg.get("package").getAsString() + "." + e.getAsString());
                for (MethodNode m : node.methods) {
                    AnnotationNode hook = annotation(m, "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;");
                    int taken = Type.getArgumentTypes(m.desc).length - 1;
                    if (hook == null || taken == 0) {
                        continue;
                    }
                    for (String owner : targets(node)) {
                        ClassNode target = new ClassNode();
                        try (InputStream in = MixinShapesAllTest.class.getResourceAsStream("/" + owner.replace('.', '/') + ".class")) {
                            if (in == null) {
                                continue;
                            }
                            new ClassReader(in).accept(target, 0);
                        }
                        for (String spec : strings(hook, "method")) {
                            for (MethodNode t : target.methods) {
                                if (!t.name.equals(spec.contains("(") ? spec.substring(0, spec.indexOf('(')) : spec) || spec.contains("(") && !spec.endsWith(t.desc)) {
                                    continue;
                                }
                                int first = (t.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0 ? 0 : 1, end = first;
                                Type[] args = Type.getArgumentTypes(t.desc);
                                for (int i = 0; i < Math.min(taken, args.length); i++) {
                                    end += args[i].getSize();
                                }
                                for (org.objectweb.asm.tree.AbstractInsnNode n : t.instructions) {
                                    if (n instanceof org.objectweb.asm.tree.VarInsnNode v && v.getOpcode() >= org.objectweb.asm.Opcodes.ISTORE && v.var >= first && v.var < end) {
                                        wrong.add(e.getAsString() + "." + m.name + ": " + t.name + " writes over an argument the hook takes");
                                        break;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        assertTrue(wrong.isEmpty(), String.join("\n", wrong));
    }

    /**
     * The call or field a hook sits on is still in the method it names. Where FreeTerraForged moved it to another method the hook did nothing,
     * without a word (1.0.0106: FallPlan.plan went from generateRivers to rivermap, and no stream fell off a sea cliff any more).
     */
    @Test
    void everyHookedCallIsThere() throws Exception {
        com.google.gson.JsonObject cfg = com.google.gson.JsonParser.parseString(new String(MixinShapesAllTest.class.getResourceAsStream(CFG).readAllBytes())).getAsJsonObject();
        List<String> wrong = new ArrayList<>();
        int checked = 0;
        for (String list : new String[] {"mixins", "client", "server"}) {
            if (!cfg.has(list)) {
                continue;
            }
            for (com.google.gson.JsonElement e : cfg.getAsJsonArray(list)) {
                ClassNode node = read(cfg.get("package").getAsString() + "." + e.getAsString());
                for (String owner : targets(node)) {
                    ClassNode target = new ClassNode();
                    try (InputStream in = MixinShapesAllTest.class.getResourceAsStream("/" + owner.replace('.', '/') + ".class")) {
                        if (in == null) {
                            continue;
                        }
                        new ClassReader(in).accept(target, 0);
                    }
                    for (MethodNode m : node.methods) {
                        for (AnnotationNode hook : hooks(m)) {
                            // (a name without its arguments is the first method so called, no other: carveReach since 1.0.0106)
                            List<MethodNode> in = strings(hook, "method").stream().flatMap(spec -> target.methods.stream().filter(t -> names(spec, t)).limit(spec.contains("*") ? 99 : 1)).toList();
                            for (AnnotationNode at : ats(hook)) {
                                String what = String.valueOf(value(at, "target")), kind = String.valueOf(value(at, "value"));
                                if (!(kind.startsWith("INVOKE") || kind.equals("FIELD") || kind.equals("NEW")) || what.equals("null")) {
                                    continue;
                                }
                                int nth = value(at, "ordinal") instanceof Integer i ? Math.max(0, i) : 0;
                                checked++;
                                if (in.stream().noneMatch(t -> uses(t, what) > nth)) {
                                    wrong.add(e.getAsString() + "." + m.name + ": " + (in.isEmpty() ? "no method " : "not in ") + strings(hook, "method") + " of " + owner + ": " + what);
                                }
                            }
                        }
                    }
                }
            }
        }
        assertTrue(wrong.isEmpty(), String.join("\n", wrong));
        assertTrue(checked > 10, "checked " + checked);
    }

    /** Wherever FreeTerraForged's land carves its rivers, cell by cell or (since 1.0.0106) many at once, they run on through our beaches: else a beach dams them up. */
    @Test
    void riversReachTheSeaHoweverTheyAreCarved() throws Exception {
        ClassNode land = new ClassNode();
        try (InputStream in = MixinShapesAllTest.class.getResourceAsStream("/etcodehome/freeterraforged/world/worldgen/cell/heightmap/Heightmap.class")) {
            new ClassReader(in).accept(land, 0);
        }
        List<String> hooked = new ArrayList<>();
        for (MethodNode m : read("addterrain.mixin.SeaArches_HeightmapMixin").methods) {
            hooks(m).forEach(h -> hooked.addAll(strings(h, "method")));
        }
        int carving = 0;
        for (MethodNode m : land.methods) {
            String map = "Letcodehome/freeterraforged/world/worldgen/cell/rivermap/Rivermap;";
            if (uses(m, map + "apply") + uses(m, map + "applyBatch") > 0) {
                carving++;
                assertTrue(hooked.stream().anyMatch(spec -> names(spec, m)), "rivers carved in " + m.name + " without our river mouths");
            }
        }
        assertTrue(carving > 0);
    }

    /** Every annotation of a method that names target methods and places in them. */
    private static List<AnnotationNode> hooks(MethodNode m) {
        List<AnnotationNode> out = new ArrayList<>();
        for (List<AnnotationNode> l : new List[] {m.visibleAnnotations, m.invisibleAnnotations}) {
            if (l != null) {
                l.stream().filter(a -> value(a, "method") != null && value(a, "at") != null).forEach(out::add);
            }
        }
        return out;
    }

    private static List<AnnotationNode> ats(AnnotationNode hook) {
        List<AnnotationNode> out = new ArrayList<>();
        if (value(hook, "at") instanceof List<?> l) {
            l.forEach(a -> out.add((AnnotationNode) a));
        } else {
            out.add((AnnotationNode) value(hook, "at"));
        }
        return out;
    }

    private static Object value(AnnotationNode a, String key) {
        for (int i = 0; a.values != null && i < a.values.size(); i += 2) {
            if (key.equals(a.values.get(i))) {
                return a.values.get(i + 1);
            }
        }
        return null;
    }

    private static boolean names(String spec, MethodNode t) {
        int open = spec.indexOf('(');
        String name = open < 0 ? spec : spec.substring(0, open);
        return (name.endsWith("*") ? t.name.startsWith(name.substring(0, name.length() - 1)) : t.name.equals(name)) && (open < 0 || spec.endsWith(t.desc));
    }

    /** How often a method calls or reads what an @At names: Lowner;name(args)result, Lowner;name:type, or less of it. */
    private static int uses(MethodNode t, String what) {
        int n = 0;
        for (org.objectweb.asm.tree.AbstractInsnNode i : t.instructions) {
            String full = i instanceof org.objectweb.asm.tree.MethodInsnNode c ? "L" + c.owner + ";" + c.name + c.desc
                : i instanceof org.objectweb.asm.tree.FieldInsnNode f ? "L" + f.owner + ";" + f.name + ":" + f.desc : null;
            if (full != null && (full.equals(what) || full.contains(";<init>(") && full.equals(what.substring(what.indexOf(')') + 1) + "<init>" + what.substring(0, what.indexOf(')') + 1) + "V") || full.startsWith(what + "(") || full.startsWith(what + ":") || full.endsWith(";" + what))) {
                n++;
            }
        }
        return n;
    }

    private static boolean shadow(List<AnnotationNode> l) {
        return l != null && l.stream().anyMatch(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Shadow;"));
    }

    private static boolean pseudo(ClassNode node) {
        for (List<AnnotationNode> l : new List[] {node.visibleAnnotations, node.invisibleAnnotations}) {
            if (l != null && l.stream().anyMatch(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Pseudo;"))) {
                return true;
            }
        }
        return false;
    }

    private static List<Method> all(Class<?> c) {
        List<Method> out = new ArrayList<>();
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            out.addAll(List.of(k.getDeclaredMethods()));
        }
        return out;
    }

    private static ClassNode read(String cls) throws Exception {
        try (InputStream in = MixinShapesAllTest.class.getResourceAsStream("/" + cls.replace('.', '/') + ".class")) {
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
            return node;
        }
    }

    private static List<String> targets(ClassNode node) {
        List<String> out = new ArrayList<>();
        AnnotationNode mixin = null;
        for (List<AnnotationNode> l : new List[] {node.visibleAnnotations, node.invisibleAnnotations}) {
            if (l != null) {
                for (AnnotationNode a : l) {
                    if (a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")) {
                        mixin = a;
                    }
                }
            }
        }
        if (mixin != null && mixin.values != null) {
            for (int i = 0; i < mixin.values.size(); i += 2) {
                Object v = mixin.values.get(i + 1);
                if ("value".equals(mixin.values.get(i))) {
                    for (Object t : (List<?>) v) {
                        out.add(((Type) t).getInternalName());
                    }
                } else if ("targets".equals(mixin.values.get(i))) {
                    for (Object t : (List<?>) v) {
                        out.add(((String) t).replace('.', '/'));
                    }
                }
            }
        }
        return out;
    }

    private static AnnotationNode annotation(MethodNode m, String desc) {
        for (List<AnnotationNode> l : new List[] {m.visibleAnnotations, m.invisibleAnnotations}) {
            if (l != null) {
                for (AnnotationNode a : l) {
                    if (a.desc.equals(desc)) {
                        return a;
                    }
                }
            }
        }
        return null;
    }

    private static List<String> strings(AnnotationNode a, String key) {
        List<String> out = new ArrayList<>();
        if (a.values != null) {
            for (int i = 0; i < a.values.size(); i += 2) {
                if (key.equals(a.values.get(i))) {
                    for (Object v : (List<?>) a.values.get(i + 1)) {
                        out.add((String) v);
                    }
                }
            }
        }
        return out;
    }
}
