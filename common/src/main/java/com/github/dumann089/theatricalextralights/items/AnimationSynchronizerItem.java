package com.github.dumann089.theatricalextralights.items;

import net.minecraft.world.entity.player.Player;

/**
 * Antigo Animation Synchronizer. Agora é o mesmo que o {@link ShowMasterItem}: o id continua registrado só para não
 * quebrar itens que já existem nos mundos, mas não aparece mais na aba criativa.
 */
public class AnimationSynchronizerItem extends ShowMasterItem {

    public AnimationSynchronizerItem(Properties properties) {
        super(properties);
    }

    public static boolean isHolding(Player player) {
        return ShowMasterItem.isHolding(player);
    }
}
