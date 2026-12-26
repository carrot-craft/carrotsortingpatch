package io.github.countyclaaw4.carrotcraftsortingpatch.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 26.3 と 26.4 の描画・ウィジェット API の差を、リフレクションで吸収する。
 *
 * 26.4 では Screen.extractRenderState(graphics) になり、AbstractWidget.visible は protected になった。
 * 26.3 では extractRenderState(graphics, mouseX, mouseY, partialTick) で、visible は public フィールド。
 * 版ごとに存在しないメソッドを直接呼ぶとコンパイルできないため、呼び出しはすべてここを通す。
 */
final class ScreenRenderCompat {
    private static final boolean ONE_ARG_EXTRACT = hasMethod(
            Screen.class, "extractRenderState", GuiGraphicsExtractor.class);
    private static final Method SET_VISIBLE = findSetVisible();
    private static final Field VISIBLE_FIELD = findVisibleField();

    private ScreenRenderCompat() {
    }

    /**
     * 親クラスの extractRenderState を、サブクラスの override を経由せずに呼ぶ。
     * lookup は呼び出し側のクラス（self の型）で作ったものを渡す必要がある。
     */
    static void superExtract(MethodHandles.Lookup lookup, Screen self, GuiGraphicsExtractor graphics,
                             int mouseX, int mouseY, float partialTick) {
        try {
            if (ONE_ARG_EXTRACT) {
                MethodHandle handle = lookup.findSpecial(
                        Screen.class,
                        "extractRenderState",
                        MethodType.methodType(void.class, GuiGraphicsExtractor.class),
                        lookup.lookupClass());
                handle.invoke(self, graphics);
            } else {
                MethodHandle handle = lookup.findSpecial(
                        Screen.class,
                        "extractRenderState",
                        MethodType.methodType(void.class, GuiGraphicsExtractor.class, int.class, int.class, float.class),
                        lookup.lookupClass());
                handle.invoke(self, graphics, mouseX, mouseY, partialTick);
            }
        } catch (Throwable t) {
            throw new IllegalStateException("親の extractRenderState を呼べませんでした", t);
        }
    }

    /** ボタンなどの表示・非表示を、版に合った方法で切り替える。 */
    static void setWidgetVisible(AbstractWidget widget, boolean visible) {
        try {
            if (SET_VISIBLE != null) {
                SET_VISIBLE.invoke(widget, visible);
            } else {
                VISIBLE_FIELD.setBoolean(widget, visible);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("表示状態を変えられませんでした", e);
        }
    }

    private static boolean hasMethod(Class<?> owner, String name, Class<?>... parameterTypes) {
        try {
            owner.getMethod(name, parameterTypes);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static Method findSetVisible() {
        try {
            return AbstractWidget.class.getMethod("setVisible", boolean.class);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static Field findVisibleField() {
        try {
            Field field = AbstractWidget.class.getDeclaredField("visible");
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException e) {
            if (SET_VISIBLE == null) {
                throw new IllegalStateException("AbstractWidget に visible がありません", e);
            }
            return null;
        }
    }
}
