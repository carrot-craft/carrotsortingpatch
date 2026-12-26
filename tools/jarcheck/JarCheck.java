import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 1 つの mod jar が、指定した版の Minecraft の jar と整合するかを確かめる（コンパイルはしない）。
 *
 * 確かめる内容:
 *  1. jar のコードが参照する net/minecraft のクラス・メソッド・フィールドが、その版に存在するか。
 *  2. Mixin の対象（@Mixin）と、@Inject などの method 指定が、その版に存在するか。
 *     その版で適用されない Mixin（CarrotMixinPlugin の規則）は確かめない。
 *
 * 使い方:
 *   java -cp asm-9.11.jar JarCheck.java <mod.jar> <minecraft-client.jar> <版>
 * 問題があれば NG を表示して終了コード 1 で終わる。
 */
public final class JarCheck {
    private static final String MC_PREFIX = "net/minecraft/";
    private static final String MIXIN_ANNOTATION = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final Set<String> METHOD_TARGET_ANNOTATIONS = Set.of(
            "Lorg/spongepowered/asm/mixin/injection/Inject;",
            "Lorg/spongepowered/asm/mixin/injection/Redirect;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyArg;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyReturnValue;",
            "Lorg/spongepowered/asm/mixin/Overwrite;");

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("使い方: java -cp asm.jar JarCheck.java <mod.jar> <minecraft-client.jar> <版>");
            System.exit(2);
        }
        Path modJar = Path.of(args[0]);
        Path mcJar = Path.of(args[1]);
        String version = args[2];

        Report report = new Report(version);
        try (ZipFile mc = new ZipFile(mcJar.toFile());
             ZipFile mod = new ZipFile(modJar.toFile())) {
            Minecraft minecraft = new Minecraft(mc);
            for (ModClass modClass : scanMod(mod)) {
                check(modClass, minecraft, report);
            }
        }
        report.print();
        System.exit(report.problems.isEmpty() ? 0 : 1);
    }

    // ---------------------------------------------------------------- 照合

    private static void check(ModClass modClass, Minecraft mc, Report report) {
        boolean applicable = true;
        for (String target : modClass.mixinTargets) {
            if (!target.startsWith(MC_PREFIX)) {
                continue;
            }
            ClassInfo info = mc.find(target);
            if (info == null) {
                report.fail("Mixin の対象クラスがありません: " + target + "（" + modClass.name + "）");
                applicable = false;
                continue;
            }
            if (!Mixins.applies(simpleName(modClass.name), info)) {
                applicable = false;
                report.skippedMixins++;
                continue;
            }
            for (String spec : modClass.methodSpecs) {
                checkMethodSpec(info, spec, modClass.name, report);
            }
        }
        if (!applicable) {
            return;
        }
        for (Ref ref : modClass.refs) {
            report.refsChecked++;
            switch (ref.kind) {
                case CLASS -> {
                    if (mc.find(ref.owner) == null) {
                        report.fail("クラスがありません: " + ref.owner + "（" + ref.from + "）");
                    }
                }
                case METHOD -> {
                    if (!mc.resolveMember(ref.owner, ref.name, ref.desc, true)) {
                        report.fail("メソッドがありません: " + ref.owner + "." + ref.name + ref.desc + "（" + ref.from + "）");
                    }
                }
                case FIELD -> {
                    if (!mc.resolveMember(ref.owner, ref.name, ref.desc, false)) {
                        report.fail("フィールドがありません: " + ref.owner + "." + ref.name + " " + ref.desc + "（" + ref.from + "）");
                    }
                }
            }
        }
    }

    /** @Inject(method = "name(desc)") の指定を、対象クラスの宣言されたメソッドと照合する。 */
    private static void checkMethodSpec(ClassInfo target, String spec, String from, Report report) {
        int paren = spec.indexOf('(');
        String name = paren < 0 ? spec : spec.substring(0, paren);
        String desc = paren < 0 ? null : spec.substring(paren);
        boolean found = false;
        for (MethodInfo method : target.methods) {
            if (method.name.equals(name) && (desc == null || method.desc.equals(desc))) {
                found = true;
                break;
            }
        }
        if (!found) {
            report.fail("Mixin の指定がありません: " + target.name + "." + spec + "（" + from + "）");
        }
    }

    // ---------------------------------------------------------------- mod jar の読み取り

    private static List<ModClass> scanMod(ZipFile mod) throws IOException {
        List<ModClass> classes = new ArrayList<>();
        var entries = mod.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String name = entry.getName();
            if (!name.endsWith(".class") || name.endsWith("module-info.class")) {
                continue;
            }
            try (InputStream in = mod.getInputStream(entry)) {
                ClassReader reader = new ClassReader(in.readAllBytes());
                ModScanner scanner = new ModScanner();
                reader.accept(scanner, ClassReader.SKIP_FRAMES);
                classes.add(scanner.result);
            }
        }
        return classes;
    }

    /** mod のクラスから、net/minecraft への参照と Mixin の情報を集める。 */
    private static final class ModScanner extends ClassVisitor {
        final ModClass result = new ModClass();

        ModScanner() {
            super(Opcodes.ASM9);
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
            result.name = name;
        }

        @Override
        public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            if (!MIXIN_ANNOTATION.equals(descriptor)) {
                return null;
            }
            return new AnnotationVisitor(Opcodes.ASM9) {
                @Override
                public void visit(String name, Object value) {
                    addMixinTarget(value);
                }

                @Override
                public AnnotationVisitor visitArray(String name) {
                    return new AnnotationVisitor(Opcodes.ASM9) {
                        @Override
                        public void visit(String n, Object value) {
                            addMixinTarget(value);
                        }
                    };
                }
            };
        }

        private void addMixinTarget(Object value) {
            if (value instanceof Type type) {
                result.mixinTargets.add(type.getInternalName());
            } else if (value instanceof String text) {
                result.mixinTargets.add(text.replace('.', '/'));
            }
        }

        @Override
        public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
            addDescriptorClasses(descriptor);
            return null;
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
            addDescriptorClasses(descriptor);
            return new ModMethodScanner(name + descriptor);
        }

        private void addDescriptorClasses(String descriptor) {
            Type type = Type.getType(descriptor);
            if (type.getSort() == Type.METHOD) {
                for (Type arg : type.getArgumentTypes()) {
                    addClass(arg, "宣言");
                }
                addClass(type.getReturnType(), "宣言");
            } else {
                addClass(type, "宣言");
            }
        }

        private void addClass(Type type, String where) {
            if (type.getSort() == Type.ARRAY) {
                type = type.getElementType();
            }
            if (type.getSort() == Type.OBJECT && type.getInternalName().startsWith(MC_PREFIX)) {
                result.refs.add(new Ref(Ref.Kind.CLASS, type.getInternalName(), null, null, result.name + " の" + where));
            }
        }

        private final class ModMethodScanner extends MethodVisitor {
            private final String from;

            ModMethodScanner(String method) {
                super(Opcodes.ASM9);
                this.from = result.name + "." + method;
            }

            @Override
            public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                if (owner.startsWith(MC_PREFIX)) {
                    result.refs.add(new Ref(Ref.Kind.METHOD, owner, name, descriptor, from));
                }
                addDescriptorClasses(descriptor);
            }

            @Override
            public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                if (owner.startsWith(MC_PREFIX)) {
                    result.refs.add(new Ref(Ref.Kind.FIELD, owner, name, descriptor, from));
                }
            }

            @Override
            public void visitTypeInsn(int opcode, String type) {
                if (type.startsWith(MC_PREFIX)) {
                    result.refs.add(new Ref(Ref.Kind.CLASS, type, null, null, from));
                }
            }

            @Override
            public void visitLdcInsn(Object value) {
                if (value instanceof Type type && type.getSort() == Type.OBJECT
                        && type.getInternalName().startsWith(MC_PREFIX)) {
                    result.refs.add(new Ref(Ref.Kind.CLASS, type.getInternalName(), null, null, from));
                }
            }

            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                if (!METHOD_TARGET_ANNOTATIONS.contains(descriptor)) {
                    return null;
                }
                return new AnnotationVisitor(Opcodes.ASM9) {
                    @Override
                    public void visit(String name, Object value) {
                        addMethodSpec(value);
                    }

                    @Override
                    public AnnotationVisitor visitArray(String name) {
                        return new AnnotationVisitor(Opcodes.ASM9) {
                            @Override
                            public void visit(String n, Object value) {
                                addMethodSpec(value);
                            }
                        };
                    }
                };
            }

            private void addMethodSpec(Object value) {
                if (value instanceof String spec) {
                    result.methodSpecs.add(spec);
                }
            }
        }
    }

    // ---------------------------------------------------------------- 版の Minecraft の jar

    /** Minecraft の jar のクラスを、必要になったときだけ読む。 */
    private static final class Minecraft {
        private final ZipFile zip;
        private final Map<String, ClassInfo> cache = new HashMap<>();

        Minecraft(ZipFile zip) {
            this.zip = zip;
        }

        /** 名前（例: net/minecraft/client/Minecraft）のクラス。無ければ null。 */
        ClassInfo find(String internalName) {
            if (cache.containsKey(internalName)) {
                return cache.get(internalName);
            }
            ClassInfo info = null;
            ZipEntry entry = zip.getEntry(internalName + ".class");
            if (entry != null) {
                try (InputStream in = zip.getInputStream(entry)) {
                    ClassInfoReader reader = new ClassInfoReader();
                    new ClassReader(in.readAllBytes()).accept(reader, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    info = reader.info;
                } catch (IOException e) {
                    throw new IllegalStateException("読めませんでした: " + internalName, e);
                }
            }
            cache.put(internalName, info);
            return info;
        }

        /**
         * メンバーを、クラスと親（スーパークラス・インターフェース）をたどって探す。
         * 途中で Minecraft 以外のクラスに当たった場合は確かめられないので、存在するものとして扱う。
         * 参照先のクラス自体が無い場合は、クラスの問題として別に報告されるので true にする。
         */
        boolean resolveMember(String owner, String name, String desc, boolean method) {
            if (find(owner) == null) {
                return true;
            }
            Deque<String> queue = new ArrayDeque<>();
            Set<String> visited = new HashSet<>();
            queue.add(owner);
            while (!queue.isEmpty()) {
                String current = queue.poll();
                if (!visited.add(current)) {
                    continue;
                }
                ClassInfo info = find(current);
                if (info == null) {
                    if (current.startsWith(MC_PREFIX)) {
                        continue;
                    }
                    return true;
                }
                if (method) {
                    for (MethodInfo m : info.methods) {
                        if (m.name.equals(name) && m.desc.equals(desc)) {
                            return true;
                        }
                    }
                } else {
                    for (FieldInfo f : info.fields) {
                        if (f.name.equals(name) && f.desc.equals(desc)) {
                            return true;
                        }
                    }
                }
                if (info.superName != null) {
                    queue.add(info.superName);
                }
                queue.addAll(info.interfaces);
            }
            return false;
        }
    }

    private static final class ClassInfoReader extends ClassVisitor {
        ClassInfo info;

        ClassInfoReader() {
            super(Opcodes.ASM9);
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
            info = new ClassInfo(name, superName, interfaces == null ? List.of() : List.of(interfaces));
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
            info.methods.add(new MethodInfo(name, descriptor));
            return null;
        }

        @Override
        public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
            info.fields.add(new FieldInfo(name, descriptor));
            return null;
        }
    }

    // ---------------------------------------------------------------- Mixin の適用規則

    /**
     * CarrotMixinPlugin と同じ規則で、その版で Mixin を適用するかを決める。
     * ここを変えるときは CarrotMixinPlugin も同じように直すこと。
     */
    private static final class Mixins {
        static boolean applies(String mixinSimpleName, ClassInfo target) {
            if (mixinSimpleName.endsWith("TitleScreenToast264Mixin")) {
                return hasOneArgExtractRenderState(target);
            }
            if (mixinSimpleName.endsWith("TitleScreenToastMixin")) {
                return !hasOneArgExtractRenderState(target);
            }
            if (mixinSimpleName.endsWith("ClickGuardScreen264Mixin")) {
                return slotClickedTakesSlotWidget(target);
            }
            if (mixinSimpleName.endsWith("ClickGuardScreenMixin")) {
                return !slotClickedTakesSlotWidget(target);
            }
            return true;
        }

        private static boolean hasOneArgExtractRenderState(ClassInfo target) {
            for (MethodInfo m : target.methods) {
                if (m.name.equals("extractRenderState") && Type.getArgumentTypes(m.desc).length == 1) {
                    return true;
                }
            }
            return false;
        }

        private static boolean slotClickedTakesSlotWidget(ClassInfo target) {
            for (MethodInfo m : target.methods) {
                if (!m.name.equals("slotClicked")) {
                    continue;
                }
                Type[] args = Type.getArgumentTypes(m.desc);
                if (args.length == 4 && args[0].getClassName().endsWith(".SlotWidget")) {
                    return true;
                }
            }
            return false;
        }
    }

    // ---------------------------------------------------------------- データ

    private static String simpleName(String internalName) {
        return internalName.substring(internalName.lastIndexOf('/') + 1);
    }

    private static final class ModClass {
        String name;
        final List<String> mixinTargets = new ArrayList<>();
        final List<String> methodSpecs = new ArrayList<>();
        final List<Ref> refs = new ArrayList<>();
    }

    private record Ref(Kind kind, String owner, String name, String desc, String from) {
        enum Kind { CLASS, METHOD, FIELD }
    }

    private static final class ClassInfo {
        final String name;
        final String superName;
        final List<String> interfaces;
        final List<MethodInfo> methods = new ArrayList<>();
        final List<FieldInfo> fields = new ArrayList<>();

        ClassInfo(String name, String superName, List<String> interfaces) {
            this.name = name;
            this.superName = superName;
            this.interfaces = interfaces;
        }
    }

    private record MethodInfo(String name, String desc) {
    }

    private record FieldInfo(String name, String desc) {
    }

    private static final class Report {
        final String version;
        final List<String> problems = new ArrayList<>();
        int refsChecked;
        int skippedMixins;

        Report(String version) {
            this.version = version;
        }

        void fail(String message) {
            problems.add(message);
        }

        void print() {
            for (String problem : problems) {
                System.out.println("NG: " + problem);
            }
            System.out.println("結果 (Minecraft " + version + "): 確認した参照 " + refsChecked
                    + " 件 / 適用しなかった Mixin " + skippedMixins + " 件 / 問題 " + problems.size() + " 件");
        }
    }
}
