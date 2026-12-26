package io.github.countyclaaw4.carrotcraftsortingpatch.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.lang.invoke.MethodHandles;
import java.util.List;

/**
 * 手動ダウンロードの前に出す確認画面。表示から 5 秒間は「更新する」を押せない。
 */
public class DownloadConfirmScreen extends Screen {
    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();
    private static final long WAIT_MILLIS = 5_000L;
    private static final int PANEL_WIDTH = 300;
    private static final int BUTTON_WIDTH = 120;
    private static final int BUTTON_HEIGHT = 20;

    private static final Component TITLE =
            Component.translatable("screen.carrotsortingpatch.download_confirm.title");
    private static final Component WARNING =
            Component.translatable("screen.carrotsortingpatch.download_confirm.warning");
    private static final Component CONFIRM =
            Component.translatable("screen.carrotsortingpatch.download_confirm.confirm");
    private static final String CONFIRM_WAIT_KEY = "screen.carrotsortingpatch.download_confirm.confirm_wait";

    private final Screen parent;
    private final Runnable onConfirm;
    private final long openedAt = System.currentTimeMillis();

    private List<FormattedCharSequence> warningLines = List.of();
    private Button confirmButton;
    private int panelLeft;
    private int panelTop;
    private int panelHeight;

    public DownloadConfirmScreen(Screen parent, Runnable onConfirm) {
        super(TITLE);
        this.parent = parent;
        this.onConfirm = onConfirm;
    }

    @Override
    protected void init() {
        super.init();
        int width = Math.min(PANEL_WIDTH, this.width - 40);
        this.warningLines = this.font.split(WARNING, width - 20);
        this.panelLeft = (this.width - width) / 2;
        int contentHeight = warningLines.size() * this.font.lineHeight;
        this.panelHeight = 30 + contentHeight + 12 + BUTTON_HEIGHT + 10;
        this.panelTop = (this.height - panelHeight) / 2;
        int buttonY = panelTop + panelHeight - 10 - BUTTON_HEIGHT;
        int centerX = this.width / 2;

        this.confirmButton = Button.builder(CONFIRM, button -> confirm())
                .bounds(centerX - BUTTON_WIDTH - 4, buttonY, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build();
        this.addRenderableWidget(confirmButton);

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                .bounds(centerX + 4, buttonY, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build());
    }

    @Override
    public void tick() {
        super.tick();
        if (confirmButton == null) {
            return;
        }
        long remaining = remainingMillis();
        confirmButton.active = remaining <= 0;
        confirmButton.setMessage(remaining <= 0
                ? CONFIRM
                : Component.translatable(CONFIRM_WAIT_KEY, (remaining + 999) / 1000));
    }

    public void extractRenderState(GuiGraphicsExtractor graphics) {
        drawScreen(graphics);
        ScreenRenderCompat.superExtract(LOOKUP, this, graphics, 0, 0, 0.0F);
    }

    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawScreen(graphics);
        ScreenRenderCompat.superExtract(LOOKUP, this, graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent);
        }
    }

    private void confirm() {
        if (remainingMillis() > 0) {
            return;
        }
        onConfirm.run();
        onClose();
    }

    private long remainingMillis() {
        return Math.max(0L, WAIT_MILLIS - (System.currentTimeMillis() - openedAt));
    }

    private void drawScreen(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, this.width, this.height, 0xA0000000);
        graphics.fill(panelLeft, panelTop, panelLeft + PANEL_WIDTH, panelTop + panelHeight, 0xC0000000);
        graphics.outline(panelLeft, panelTop, PANEL_WIDTH, panelHeight, 0xFFFFAA00);
        graphics.centeredText(this.font, this.title, this.width / 2, panelTop + 10, 0xFFFFAA00);
        for (int i = 0; i < warningLines.size(); i++) {
            graphics.text(this.font, warningLines.get(i), panelLeft + 10,
                    panelTop + 30 + i * this.font.lineHeight, 0xFFFFFFFF);
        }
    }
}
