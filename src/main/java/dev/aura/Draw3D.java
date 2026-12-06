package dev.aura;

import net.minecraft.client.render.DrawStyle;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;

/**
 * Рисует объёмные фигуры прямо в мире: кубики с тенью на гранях, кольца и линии.
 * Фигура строится в своих координатах: x вправо, y вверх, z вперёд. Размеры кубов и сдвиги в пикселях (16 = блок).
 * Кольца и линии в блоках. База (x, y, z) хранится в double, чтобы вдали от центра мира ничего не дрожало.
 */
public final class Draw3D {
    private final double bx;
    private final double by;
    private final double bz;
    private final Matrix4f m = new Matrix4f();
    private final ArrayDeque<Matrix4f> stack = new ArrayDeque<>();
    private final Vector3f tmp = new Vector3f();
    private float alpha = 1f;

    /** yaw в градусах как у Minecraft: 0 смотрит на юг (+z). */
    public Draw3D(double x, double y, double z, float yaw) {
        bx = x;
        by = y;
        bz = z;
        m.rotateY((float) Math.toRadians(-yaw));
    }

    public Draw3D alpha(float value) {
        alpha = Math.max(0f, Math.min(1f, value));
        return this;
    }

    public void push() {
        stack.push(new Matrix4f(m));
    }

    public void pop() {
        m.set(stack.pop());
    }

    public Draw3D move(float x, float y, float z) {
        m.translate(x / 16f, y / 16f, z / 16f);
        return this;
    }

    public Draw3D rotX(float degrees) {
        m.rotateX((float) Math.toRadians(degrees));
        return this;
    }

    public Draw3D rotY(float degrees) {
        m.rotateY((float) Math.toRadians(degrees));
        return this;
    }

    public Draw3D rotZ(float degrees) {
        m.rotateZ((float) Math.toRadians(degrees));
        return this;
    }

    public Draw3D scale(float x, float y, float z) {
        m.scale(x, y, z);
        return this;
    }

    /** Точка в локальных координатах (пиксели) -> мир. */
    public Vec3d at(float x, float y, float z) {
        tmp.set(x / 16f, y / 16f, z / 16f);
        m.transformPosition(tmp);
        return new Vec3d(bx + tmp.x, by + tmp.y, bz + tmp.z);
    }

    /** Куб из двух углов. Цвет ARGB: прозрачность берётся из цвета и из alpha(). */
    public void cube(float x1, float y1, float z1, float x2, float y2, float z2, int color) {
        float[] xs = {x1, x2};
        float[] ys = {y1, y2};
        float[] zs = {z1, z2};
        Vec3d[] p = new Vec3d[8];
        for (int i = 0; i < 8; i++) {
            p[i] = at(xs[i & 1], ys[(i >> 1) & 1], zs[(i >> 2) & 1]);
        }
        face(p[0], p[1], p[3], p[2], color, 0.8f);
        face(p[4], p[5], p[7], p[6], color, 0.82f);
        face(p[0], p[2], p[6], p[4], color, 0.68f);
        face(p[1], p[3], p[7], p[5], color, 0.7f);
        face(p[0], p[1], p[5], p[4], color, 0.5f);
        face(p[2], p[3], p[7], p[6], color, 1f);
    }

    /** Плоский четырёхугольник, видимый с обеих сторон. */
    public void face(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int color, float shade) {
        int argb = shaded(color, shade);
        if ((argb >>> 24) == 0) return;
        DrawStyle style = DrawStyle.filled(argb);
        GizmoDrawing.quad(a, b, c, d, style);
        GizmoDrawing.quad(d, c, b, a, style);
    }

    /** Плоское кольцо в плоскости XZ. Радиусы и высота в блоках. */
    public void ring(float inner, float outer, float y, int segments, int color) {
        for (int i = 0; i < segments; i++) {
            double a = i * Math.PI * 2 / segments;
            double b = (i + 1) * Math.PI * 2 / segments;
            Vec3d p1 = local(Math.cos(a) * inner, y, Math.sin(a) * inner);
            Vec3d p2 = local(Math.cos(a) * outer, y, Math.sin(a) * outer);
            Vec3d p3 = local(Math.cos(b) * outer, y, Math.sin(b) * outer);
            Vec3d p4 = local(Math.cos(b) * inner, y, Math.sin(b) * inner);
            face(p1, p2, p3, p4, color, 1f);
        }
    }

    /** Линия между двумя точками в блоках. */
    public void line(double x1, double y1, double z1, double x2, double y2, double z2, int color, float width) {
        int argb = shaded(color, 1f);
        if ((argb >>> 24) == 0) return;
        GizmoDrawing.line(local(x1, y1, z1), local(x2, y2, z2), argb, width);
    }

    private Vec3d local(double x, double y, double z) {
        tmp.set((float) x, (float) y, (float) z);
        m.transformPosition(tmp);
        return new Vec3d(bx + tmp.x, by + tmp.y, bz + tmp.z);
    }

    private int shaded(int color, float shade) {
        int a = Math.round((color >>> 24) * alpha);
        int r = Math.min(255, Math.round(((color >> 16) & 255) * shade));
        int g = Math.min(255, Math.round(((color >> 8) & 255) * shade));
        int b = Math.min(255, Math.round((color & 255) * shade));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** Цвет с заданной прозрачностью 0..1. */
    public static int argb(int rgb, float alpha) {
        return (Math.round(Math.max(0f, Math.min(1f, alpha)) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    /** Смешивает два цвета. */
    public static int mix(int from, int to, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = Math.round(((from >> 16) & 255) * (1 - t) + ((to >> 16) & 255) * t);
        int g = Math.round(((from >> 8) & 255) * (1 - t) + ((to >> 8) & 255) * t);
        int b = Math.round((from & 255) * (1 - t) + (to & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
