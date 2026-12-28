package dev.aura;

import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.LiteralText;

/** Legacy settings screen: only controls backed by working 1.16.5 code are shown. */
public final class LegacyAuraScreen extends Screen {
    private float scrollPosition;
    private float scrollTarget;
    public LegacyAuraScreen() {
        super(new LiteralText("Aura Client"));
    }

    @Override
    protected void init() {
        int x = this.width / 2 - 214;
        int y = this.height / 2 - 98;
        int right = x + 220;
        this.addButton(toggle("Имя в HUD", () -> AuraClient.config.showName,
                value -> AuraClient.config.showName = value, x, y));
        this.addButton(toggle("Координаты", () -> AuraClient.config.showCoordinates,
                value -> AuraClient.config.showCoordinates = value, x, y + 23));
        this.addButton(toggle("FPS", () -> AuraClient.config.showFps,
                value -> AuraClient.config.showFps = value, x, y + 46));
        this.addButton(toggle("Клавиши", () -> AuraClient.config.showKeys,
                value -> AuraClient.config.showKeys = value, x, y + 69));
        this.addButton(toggle("Карточка цели", () -> AuraClient.config.showTarget,
                value -> AuraClient.config.showTarget = value, x, y + 92));
        this.addButton(toggle("Полная яркость (G)", () -> AuraClient.config.fullBright,
                value -> AuraClient.config.fullBright = value, x, y + 115));
        this.addButton(toggle("Частицы вокруг игрока", () -> AuraClient.config.auraParticles,
                value -> AuraClient.config.auraParticles = value, x, y + 138));
        this.addButton(toggle("Частицы при попадании", () -> AuraClient.config.hitParticles,
                value -> AuraClient.config.hitParticles = value, x, y + 161));
        this.addButton(toggle("Звук при попадании", () -> AuraClient.config.hitSound,
                value -> AuraClient.config.hitSound = value, x, y + 184));

        this.addButton(toggle("AppleSkin", () -> AuraClient.config.appleSkin,
                value -> AuraClient.config.appleSkin = value, right, y));
        this.addButton(toggle("Dynamic Lights", () -> AuraClient.config.dynamicLights,
                value -> AuraClient.config.dynamicLights = value, right, y + 23));
        this.addButton(toggle("Smooth Chat", () -> AuraClient.config.smoothChat,
                value -> AuraClient.config.smoothChat = value, right, y + 46));
        this.addButton(toggle("Smooth Scrolling", () -> AuraClient.config.smoothScrolling,
                value -> AuraClient.config.smoothScrolling = value, right, y + 69));
        this.addButton(toggle("Smooth HUD", () -> AuraClient.config.smoothHud,
                value -> AuraClient.config.smoothHud = value, right, y + 92));
        this.addButton(toggle("Smooth Swapping", () -> AuraClient.config.smoothSwapping,
                value -> AuraClient.config.smoothSwapping = value, right, y + 115));
        this.addButton(toggle("Aura Minimap", () -> AuraClient.config.minimap,
                value -> AuraClient.config.minimap = value, right, y + 138));
        this.addButton(new ButtonWidget(right, y + 161, 208, 20, new LiteralText("Ресурс-паки Aura"),
                button -> client.openScreen(new AuraPacksScreen(this))));
    }

    private ButtonWidget toggle(String name, java.util.function.BooleanSupplier getter,
                                java.util.function.Consumer<Boolean> setter, int x, int y) {
        return new ButtonWidget(x, y, 208, 20, label(name, getter.getAsBoolean()), button -> {
            boolean next = !getter.getAsBoolean();
            setter.accept(next);
            AuraClient.config.save();
            button.setMessage(label(name, next));
        });
    }

    private LiteralText label(String name, boolean enabled) {
        return new LiteralText(name + ": " + (enabled ? "ВКЛ" : "ВЫКЛ"));
    }

    @Override
    public void render(net.minecraft.client.util.math.MatrixStack matrices, int mouseX, int mouseY, float delta) {
        this.renderBackground(matrices);
        DrawableHelper.drawCenteredText(matrices, this.textRenderer, "AURA CLIENT · 1.16.5",
                this.width / 2, this.height / 2 - 122, 0xFFE6C7FF);
        int contentBottom = this.height / 2 + 106;
        int maxScroll = Math.max(0, contentBottom - (this.height - 10));
        scrollTarget = Math.max(0.0F, Math.min((float) maxScroll, scrollTarget));
        if (AuraClient.config.smoothScrolling) {
            scrollPosition += (scrollTarget - scrollPosition) * 0.24F;
            if (Math.abs(scrollTarget - scrollPosition) < 0.05F) scrollPosition = scrollTarget;
        } else {
            scrollPosition = scrollTarget;
        }
        matrices.push();
        matrices.translate(0.0D, -scrollPosition, 0.0D);
        super.render(matrices, mouseX, mouseY + Math.round(scrollPosition), delta);
        matrices.pop();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        int contentBottom = this.height / 2 + 106;
        int maxScroll = Math.max(0, contentBottom - (this.height - 10));
        scrollTarget = Math.max(0.0F, Math.min((float) maxScroll,
                scrollTarget - (float) Math.signum(amount) * 24.0F));
        return maxScroll > 0;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouseX, mouseY + scrollPosition, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
