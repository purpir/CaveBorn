package ru.purpir.element.reactions;

import ru.purpir.Caveborn;

public final class ModReactions {
    private ModReactions() {
    }

    public static void register() {
        Moonlight.register();
        ReactionManager.register(RootBindingReaction.INSTANCE);
        ReactionManager.register(SteamExplosionReaction.INSTANCE);
        ElementalReaction.register();

        Caveborn.LOGGER.info("Registering CaveBorn element reactions");
    }
}
