package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Random;

/** Мини-игры: тренировка прицела, кликер и змейка. */
public class GamesScreen extends Screen {
    static final int AIM = 0;
    static final int CPS = 1;
    static final int SNAKE = 2;
    private static final int COLS = 20;
    private static final int ROWS = 14;

    private final Screen parent;
    private final int mode;
    private final Random random = new Random();
    private final ArrayDeque<int[]> snake = new ArrayDeque<>();
    private int dirX;
    private int dirY;
    private int nextX;
    private int nextY;
    private int appleX;
    private int appleY;
    private long stepAt;
    private boolean over;

    private long startedAt;
    private int score;
    private int targetX;
    private int targetY;
    private boolean wasDown = true;

    public GamesScreen(Screen parent, int mode) {
        super(Text.literal("Мини-игра"));
        this.parent = parent;
        this.mode = mode;
        restart();
    }

    private void restart() {
        score = 0;
        startedAt = 0;
        over = false;
        targetX = 0;
        snake.clear();
        for (int i = 0; i < 3; i++) snake.addLast(new int[]{8 - i, ROWS / 2});
        dirX = 1;
        dirY = 0;
        nextX = 1;
        nextY = 0;
        apple();
        stepAt = System.currentTimeMillis();
    }

    @Override
    protected void init() {
        addDrawableChild(ButtonWidget.builder(Text.literal("Заново"), button -> restart())
                .dimensions(width / 2 - 124, height - 28, 120, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), button -> close())
                .dimensions(width / 2 + 4, height - 28, 120, 20).build());
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    private boolean key(int code) {
        return GLFW.glfwGetKey(client.getWindow().getHandle(), code) == GLFW.GLFW_PRESS;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        boolean down = GLFW.glfwGetMouseButton(client.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean click = down && !wasDown && mouseY < height - 32;
        wasDown = down;
        if (mode == AIM) aim(context, mouseX, mouseY, click);
        else if (mode == CPS) cps(context, click);
        else snakeGame(context);
    }

    private void title(DrawContext context, String text) {
        context.drawCenteredTextWithShadow(textRenderer, text, width / 2, 12, 0xFFE6D0FF);
    }

    private void moveTarget() {
        targetX = 40 + random.nextInt(Math.max(1, width - 80));
        targetY = 40 + random.nextInt(Math.max(1, height - 100));
    }

    private void aim(DrawContext context, int mouseX, int mouseY, boolean click) {
        if (targetX == 0) moveTarget();
        long now = System.currentTimeMillis();
        long left = startedAt == 0 ? 30000 : 30000 - (now - startedAt);
        if (click && left > 0 && Math.hypot(mouseX - targetX, mouseY - targetY) <= 10) {
            if (startedAt == 0) startedAt = now;
            score++;
            moveTarget();
        }
        if (left <= 0) {
            title(context, "Время вышло! Попаданий: " + score);
            return;
        }
        title(context, "Кликай по кругам. Попаданий: " + score + "   Осталось: " + (left + 999) / 1000 + " с");
        circle(context, targetX, targetY, 10, 0xFF9B4DFF);
        circle(context, targetX, targetY, 6, 0xFFFFFFFF);
        circle(context, targetX, targetY, 3, 0xFFFF4060);
    }

    private static void circle(DrawContext context, int x, int y, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.sqrt(r * r - dy * dy);
            context.fill(x - half, y + dy, x + half + 1, y + dy + 1, color);
        }
    }

    private void cps(DrawContext context, boolean click) {
        long now = System.currentTimeMillis();
        long passed = startedAt == 0 ? 0 : now - startedAt;
        if (click && passed < 10000) {
            if (startedAt == 0) startedAt = now;
            score++;
        }
        if (passed >= 10000) {
            title(context, "Готово! " + score + " кликов, " + score / 10.0 + " в секунду");
        } else {
            title(context, "Кликай мышкой 10 секунд. Кликов: " + score + "   Время: " + passed / 1000 + " с");
        }
        circle(context, width / 2, height / 2, 30 + (int) Math.min(40, score / 2), 0xFF7A5CFF);
    }

    private void apple() {
        for (int tries = 0; tries < 500; tries++) {
            appleX = random.nextInt(COLS);
            appleY = random.nextInt(ROWS);
            if (!onSnake(appleX, appleY)) return;
        }
    }

    private boolean onSnake(int x, int y) {
        for (int[] part : snake) {
            if (part[0] == x && part[1] == y) return true;
        }
        return false;
    }

    private void snakeGame(DrawContext context) {
        if ((key(GLFW.GLFW_KEY_W) || key(GLFW.GLFW_KEY_UP)) && dirY == 0) {
            nextX = 0;
            nextY = -1;
        } else if ((key(GLFW.GLFW_KEY_S) || key(GLFW.GLFW_KEY_DOWN)) && dirY == 0) {
            nextX = 0;
            nextY = 1;
        } else if ((key(GLFW.GLFW_KEY_A) || key(GLFW.GLFW_KEY_LEFT)) && dirX == 0) {
            nextX = -1;
            nextY = 0;
        } else if ((key(GLFW.GLFW_KEY_D) || key(GLFW.GLFW_KEY_RIGHT)) && dirX == 0) {
            nextX = 1;
            nextY = 0;
        }
        long now = System.currentTimeMillis();
        if (!over && now - stepAt >= 130) {
            stepAt = now;
            dirX = nextX;
            dirY = nextY;
            int x = snake.peekFirst()[0] + dirX;
            int y = snake.peekFirst()[1] + dirY;
            if (x < 0 || y < 0 || x >= COLS || y >= ROWS || onSnake(x, y)) {
                over = true;
            } else {
                snake.addFirst(new int[]{x, y});
                if (x == appleX && y == appleY) {
                    score++;
                    apple();
                } else {
                    snake.removeLast();
                }
            }
        }
        int cell = Math.max(5, Math.min((width - 40) / COLS, (height - 70) / ROWS));
        int left = width / 2 - COLS * cell / 2;
        int top = 28;
        context.fill(left - 2, top - 2, left + COLS * cell + 2, top + ROWS * cell + 2, 0xFF7A5CFF);
        context.fill(left, top, left + COLS * cell, top + ROWS * cell, 0xFF100820);
        block(context, left, top, cell, appleX, appleY, 0xFFFF4060);
        boolean head = true;
        for (int[] part : snake) {
            block(context, left, top, cell, part[0], part[1], head ? 0xFFD8B8FF : 0xFF9B4DFF);
            head = false;
        }
        title(context, over ? "Конец игры. Яблок: " + score : "Змейка: WASD или стрелки. Яблок: " + score);
    }

    private static void block(DrawContext context, int left, int top, int cell, int x, int y, int color) {
        context.fill(left + x * cell + 1, top + y * cell + 1, left + (x + 1) * cell - 1, top + (y + 1) * cell - 1, color);
    }
}
