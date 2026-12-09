package diagonaldoors;

/**
 * What a door is made of.
 *
 * WOOD: clickable, wooden sounds, easy to break.
 * IRON: redstone only - clicking does nothing, metal sounds, needs a pickaxe.
 */
public enum DoorMaterial {
    WOOD(true),
    IRON(false);

    /** whether a player can open it with a click */
    public final boolean handOperable;

    DoorMaterial(boolean handOperable) {
        this.handOperable = handOperable;
    }
}
