package io.github.countyclaaw4.carrotcraftsortingpatch.mixin;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Set;

/**
 * Mixin の適用可否を、対象クラスの形で決める。
 *
 * 対象クラスを Class.forName で読み込むと、Mixin の適用前に対象が読み込まれてしまい、
 * 「loaded too early」や再入エラーで起動に失敗する。そのため、対象クラスは読み込まず、
 * クラスファイルのバイト列を ASM で解析して、メソッドの形だけを見る。
 *
 * - 26.4 では TitleScreen.extractRenderState が引数 1 つ（GuiGraphicsExtractor のみ）。26.3 以前は 4 つ。
 * - 26.4 では AbstractContainerScreen.slotClicked の先頭の引数が SlotWidget。26.3 以前は Slot。
 *
 * バイト列が取れない場合（難読化された実行環境など）は、26.3 以前・1.21.11 用の従来の版として扱う。
 */
public final class CarrotMixinPlugin implements IMixinConfigPlugin {
    private static final String TITLE_SCREEN_TOAST = "TitleScreenToastMixin";
    private static final String TITLE_SCREEN_TOAST_264 = "TitleScreenToast264Mixin";
    private static final String CLICK_GUARD = "ClickGuardScreenMixin";
    private static final String CLICK_GUARD_264 = "ClickGuardScreen264Mixin";

    private Boolean titleScreenHasOneArgExtract;
    private Boolean slotClickedTakesSlotWidget;

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith(TITLE_SCREEN_TOAST_264)) {
            return titleScreenHasOneArgExtract(targetClassName);
        }
        if (mixinClassName.endsWith(TITLE_SCREEN_TOAST)) {
            return !titleScreenHasOneArgExtract(targetClassName);
        }
        if (mixinClassName.endsWith(CLICK_GUARD_264)) {
            return slotClickedTakesSlotWidget(targetClassName);
        }
        if (mixinClassName.endsWith(CLICK_GUARD)) {
            return !slotClickedTakesSlotWidget(targetClassName);
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass,
                         String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass,
                          String mixinClassName, IMixinInfo mixinInfo) {
    }

    private boolean titleScreenHasOneArgExtract(String targetClassName) {
        if (titleScreenHasOneArgExtract == null) {
            titleScreenHasOneArgExtract = scanMethods(targetClassName, "extractRenderState", 1, null);
        }
        return titleScreenHasOneArgExtract;
    }

    private boolean slotClickedTakesSlotWidget(String targetClassName) {
        if (slotClickedTakesSlotWidget == null) {
            slotClickedTakesSlotWidget = scanMethods(targetClassName, "slotClicked", 4, "SlotWidget");
        }
        return slotClickedTakesSlotWidget;
    }

    /**
     * 対象クラスのバイト列から、名前・引数の数が一致するメソッドがあるかを調べる。
     * firstArgSimpleName が null でなければ、先頭の引数の型名も一致が必要。
     * クラスを読み込まないので、Mixin の適用前に対象が読み込まれることはない。
     */
    private static boolean scanMethods(String targetClassName, String methodName, int argCount,
                                       String firstArgSimpleName) {
        byte[] bytes = readClassBytes(targetClassName);
        if (bytes == null) {
            return false;
        }
        boolean[] found = new boolean[1];
        ClassReader reader = new ClassReader(bytes);
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor,
                                             String signature, String[] exceptions) {
                if (name.equals(methodName)) {
                    Type[] args = Type.getArgumentTypes(descriptor);
                    if (args.length == argCount && (firstArgSimpleName == null
                            || (args.length > 0 && args[0].getClassName().endsWith("." + firstArgSimpleName)))) {
                        found[0] = true;
                    }
                }
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found[0];
    }

    private static byte[] readClassBytes(String targetClassName) {
        String resource = targetClassName.replace('.', '/') + ".class";
        ClassLoader loader = CarrotMixinPlugin.class.getClassLoader();
        try (InputStream in = loader.getResourceAsStream(resource)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }
}
