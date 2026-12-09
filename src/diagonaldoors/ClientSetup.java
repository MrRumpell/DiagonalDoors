package diagonaldoors;

import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Client only. Only loaded when the game is running with a client, which is why
 * the mod calls it from behind a dist check.
 */
public final class ClientSetup {

    private ClientSetup() {
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(DiagonalDoors.DOOR_ENTITY.get(), DiagonalDoorRenderer::new);
    }
}
