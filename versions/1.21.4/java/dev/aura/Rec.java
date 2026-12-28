package dev.aura;

import java.awt.Robot;
import java.awt.event.KeyEvent;

/** Запись экрана через Xbox Game Bar: нажимает Win+Alt+R. Работает на Windows, если Game Bar включён. */
public final class Rec {
    private Rec() {
    }

    public static void toggle() {
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        Thread t = new Thread(() -> {
            try {
                Robot robot = new Robot();
                robot.keyPress(KeyEvent.VK_WINDOWS);
                robot.keyPress(KeyEvent.VK_ALT);
                robot.keyPress(KeyEvent.VK_R);
                robot.delay(80);
                robot.keyRelease(KeyEvent.VK_R);
                robot.keyRelease(KeyEvent.VK_ALT);
                robot.keyRelease(KeyEvent.VK_WINDOWS);
            } catch (Throwable e) {
                System.err.println("Aura: не удалось запустить запись: " + e);
            }
        }, "aura-rec");
        t.setDaemon(true);
        t.start();
    }
}
