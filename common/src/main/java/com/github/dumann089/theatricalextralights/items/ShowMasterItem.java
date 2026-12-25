package com.github.dumann089.theatricalextralights.items;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Show Master: a ferramenta única das animações (junta o antigo Animation Synchronizer e o Show Master).
 * <ul>
 *   <li><b>Clique</b>: abre o menu, com as câmeras (e a gravação de cada uma), as mesas de corte e o público.
 *       Dali dá para tocar ou parar cada tipo, ou tudo de uma vez, no mesmo tick do servidor.</li>
 *   <li><b>Agachado + clique</b>: para tudo na hora, sem abrir o menu.</li>
 * </ul>
 * O público segue a regra de permissão do menu dele (operador, criativo ou dono do mundo).
 */
public class ShowMasterItem extends Item {

    /** Preenchido pelo cliente: abre o menu (o item fica em código comum, a tela é só do cliente). */
    public static volatile Runnable clientOpenHook;

    public ShowMasterItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            Runnable hook = clientOpenHook;
            if (hook != null && !player.isShiftKeyDown()) {
                hook.run();
            }
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (player.isShiftKeyDown() && player instanceof ServerPlayer sp) {
            ShowControl.Result result = ShowControl.apply(sp, false, ShowControl.ALL, new int[0],
                    ShowControl.ALL, new long[0], true, true);
            sp.displayClientMessage(Component.translatable("tel.showmaster.stop", result.cameras(), result.desks(),
                    Component.translatable(result.crowd() ? "tel.showmaster.yes" : "tel.showmaster.no")), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, false);
    }

    /** O servidor só obedece aos pacotes do Show Master de quem está com ele na mão (qualquer um dos dois itens). */
    public static boolean isHolding(Player player) {
        return player.getMainHandItem().getItem() instanceof ShowMasterItem
                || player.getOffhandItem().getItem() instanceof ShowMasterItem;
    }
}
