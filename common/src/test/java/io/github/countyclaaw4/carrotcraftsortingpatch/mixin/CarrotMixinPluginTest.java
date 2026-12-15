package io.github.countyclaaw4.carrotcraftsortingpatch.mixin;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * CarrotMixinPlugin の判定が、実際の Minecraft のクラスの形と一致することを確かめる。
 * 期待値は reflection（テストの中だけ）で求める。プラグイン本体は reflection を使わない。
 */
class CarrotMixinPluginTest {
    private static final String TITLE_SCREEN = "net.minecraft.client.gui.screens.TitleScreen";
    private static final String CONTAINER_SCREEN = "net.minecraft.client.gui.screens.inventory.AbstractContainerScreen";
    private static final String MIXIN_PACKAGE = "io.github.countyclaaw4.carrotcraftsortingpatch.mixin.";

    @Test
    void titleScreenToastFollowsRenderSignature() throws Exception {
        Class<?> target = Class.forName(TITLE_SCREEN, false, getClass().getClassLoader());
        boolean oneArg = Arrays.stream(target.getDeclaredMethods())
                .anyMatch(m -> m.getName().equals("extractRenderState") && m.getParameterCount() == 1);

        CarrotMixinPlugin plugin = new CarrotMixinPlugin();
        assertEquals(oneArg, plugin.shouldApplyMixin(TITLE_SCREEN, MIXIN_PACKAGE + "TitleScreenToast264Mixin"));
        assertEquals(!oneArg, plugin.shouldApplyMixin(TITLE_SCREEN, MIXIN_PACKAGE + "TitleScreenToastMixin"));
    }

    @Test
    void clickGuardFollowsSlotClickedSignature() throws Exception {
        Class<?> target = Class.forName(CONTAINER_SCREEN, false, getClass().getClassLoader());
        boolean slotWidget = Arrays.stream(target.getDeclaredMethods())
                .filter(m -> m.getName().equals("slotClicked") && m.getParameterCount() == 4)
                .map(Method::getParameterTypes)
                .anyMatch(types -> types[0].getSimpleName().equals("SlotWidget"));

        CarrotMixinPlugin plugin = new CarrotMixinPlugin();
        assertEquals(slotWidget, plugin.shouldApplyMixin(CONTAINER_SCREEN, MIXIN_PACKAGE + "ClickGuardScreen264Mixin"));
        assertEquals(!slotWidget, plugin.shouldApplyMixin(CONTAINER_SCREEN, MIXIN_PACKAGE + "ClickGuardScreenMixin"));
    }
}
