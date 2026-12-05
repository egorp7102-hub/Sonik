package dev.aura;

/** Добавляет в состояние отрисовки предмета признак «лежит на земле». */
public interface FlatItem {
    void aura$setOnGround(boolean value);

    boolean aura$isOnGround();
}
