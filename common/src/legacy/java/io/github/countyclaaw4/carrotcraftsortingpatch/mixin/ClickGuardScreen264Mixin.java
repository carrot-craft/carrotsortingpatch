package io.github.countyclaaw4.carrotcraftsortingpatch.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 1.21.11（legacy）では使わない。mixins.json の一覧に載せるためだけの空の Mixin。
 * 版の判定は CarrotMixinPlugin が行い、このクラスは適用されない。
 */
@Mixin(AbstractContainerScreen.class)
public abstract class ClickGuardScreen264Mixin {
}
