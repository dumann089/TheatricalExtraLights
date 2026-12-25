package com.github.dumann089.theatricalextralights.crowd;

import dev.architectury.event.events.client.ClientPlayerEvent;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.PlayerEvent;
import dev.architectury.event.events.common.TickEvent;
import dev.architectury.networking.NetworkManager;
import dev.architectury.utils.Env;
import dev.architectury.utils.EnvExecutor;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Rede e persistência do público.
 * C2S UPDATE: configuração nova (validada e com checagem de permissão no servidor).
 * C2S SEQUENCE: controle do gravador (REC / PLAY / STOP / CLEAR / LOOP).
 * S2C SYNC: configuração + estado do gravador, para todos (e para quem entra).
 */
public final class CrowdNet {

    public static final ResourceLocation UPDATE = new ResourceLocation("theatricalextralights", "crowd_update");
    public static final ResourceLocation SEQUENCE = new ResourceLocation("theatricalextralights", "crowd_sequence");
    public static final ResourceLocation SYNC = new ResourceLocation("theatricalextralights", "crowd_sync");
    private static final String DATA_ID = "theatricalextralights_crowd";

    /** Evita consultar o SavedData todo tick quando nada está tocando. */
    private static volatile boolean anyPlaying;

    private CrowdNet() {}

    public static void register() {
        PlayerEvent.PLAYER_JOIN.register(player -> {
            MinecraftServer server = player.getServer();
            if (server != null) {
                send(player, data(server));
            }
        });
        LifecycleEvent.SERVER_STARTED.register(server -> anyPlaying = false);
        TickEvent.SERVER_POST.register(CrowdNet::onServerTick);

        NetworkManager.registerReceiver(NetworkManager.Side.C2S, UPDATE, (buf, context) -> {
            // Ler ANTES de enfileirar (o buffer não vale depois) e sempre com limites: vem do cliente.
            CrowdSettings incoming = CrowdSettings.read(buf);
            context.queue(() -> {
                ServerPlayer player = editor(context.getPlayer());
                if (player == null) {
                    return;
                }
                MinecraftServer server = player.getServer();
                Data d = data(server);
                d.sequence.onManualChange(server.overworld().getGameTime(), incoming);
                d.settings = incoming;
                commit(server, d);
            });
        });

        NetworkManager.registerReceiver(NetworkManager.Side.C2S, SEQUENCE, (buf, context) -> {
            byte action = buf.readByte();
            context.queue(() -> {
                ServerPlayer player = editor(context.getPlayer());
                if (player == null) {
                    return;
                }
                MinecraftServer server = player.getServer();
                Data d = data(server);
                long now = server.overworld().getGameTime();
                switch (action) {
                    case CrowdSequence.RECORD_START -> d.sequence.startRecording(now, d.settings);
                    case CrowdSequence.RECORD_STOP -> d.sequence.stopRecording(now);
                    case CrowdSequence.PLAY -> d.sequence.startPlaying(now, s -> d.settings = s);
                    case CrowdSequence.STOP -> d.sequence.stopPlaying();
                    case CrowdSequence.CLEAR -> d.sequence.clear();
                    case CrowdSequence.TOGGLE_LOOP -> d.sequence.toggleLoop();
                    default -> {
                        return;
                    }
                }
                commit(server, d);
            });
        });

        // S2C só do lado cliente (mesmo padrão do ModNetworking, para não quebrar servidor dedicado).
        EnvExecutor.runInEnv(Env.CLIENT, () -> () -> registerClientReceivers());
    }

    private static void registerClientReceivers() {
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, SYNC, (buf, context) -> {
            CrowdSettings incoming = CrowdSettings.read(buf);
            CrowdSequence.Status status = CrowdSequence.Status.read(buf);
            context.queue(() -> com.github.dumann089.theatricalextralights.client.crowd.CrowdClientState.apply(incoming, status));
        });
        ClientPlayerEvent.CLIENT_PLAYER_QUIT.register(player ->
                com.github.dumann089.theatricalextralights.client.crowd.CrowdClientState.reset());
    }

    /** Cliente -> servidor: mudança de configuração. */
    public static void sendUpdate(CrowdSettings settings) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        settings.write(buf);
        NetworkManager.sendToServer(UPDATE, buf);
    }

    /** Cliente -> servidor: ação do gravador ({@link CrowdSequence#RECORD_START} etc.). */
    public static void sendSequence(byte action) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(action);
        NetworkManager.sendToServer(SEQUENCE, buf);
    }

    // ---------------------------------------------------------------- servidor

    private static void onServerTick(MinecraftServer server) {
        if (!anyPlaying) {
            return;
        }
        Data d = data(server);
        boolean[] applied = {false};
        boolean statusChanged = d.sequence.tickPlayback(server.overworld().getGameTime(), s -> {
            d.settings = s;
            applied[0] = true;
        });
        // só reenvia quando um passo entrou ou o status mudou (loop reiniciou / acabou); senão, nada trafega
        if (applied[0] || statusChanged) {
            commit(server, d);
        }
    }

    /** Salva, atualiza a flag de reprodução e manda o estado novo a todos. */
    private static void commit(MinecraftServer server, Data d) {
        d.setDirty();
        anyPlaying = d.sequence.isPlaying();
        FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());
        d.settings.write(out);
        d.sequence.status().write(out);
        NetworkManager.sendToPlayers(server.getPlayerList().getPlayers(), SYNC, out);
    }

    private static void send(ServerPlayer player, Data d) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        d.settings.write(buf);
        d.sequence.status().write(buf);
        NetworkManager.sendToPlayer(player, SYNC, buf);
    }

    /** Mesma regra de {@link #editor}, mas sem avisar o jogador (para o menu do Show Master). */
    public static boolean canControlSequence(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        return server != null && (player.hasPermissions(2)
                || player.getAbilities().instabuild
                || server.isSingleplayerOwner(player.getGameProfile()));
    }

    /** Estado da sequência gravada do público (passos e se está tocando). */
    public static CrowdSequence.Status sequenceStatus(MinecraftServer server) {
        return data(server).sequence.status();
    }

    /** Quem pode editar: operador (nível 2+), criativo, ou dono do mundo single-player. Avisa quem não pode. */
    private static ServerPlayer editor(net.minecraft.world.entity.player.Player p) {
        if (!(p instanceof ServerPlayer player)) {
            return null;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return null;
        }
        boolean ok = player.hasPermissions(2)
                || player.getAbilities().instabuild
                || server.isSingleplayerOwner(player.getGameProfile());
        if (!ok) {
            player.sendSystemMessage(Component.translatable("tel.crowd.no_permission"));
            return null;
        }
        return player;
    }

    /**
     * Toca (ou para) a sequência gravada do público. Mesma regra de permissão do menu (operador, criativo ou dono do
     * mundo). Devolve true se havia uma sequência gravada para tocar / se algo foi parado.
     */
    public static boolean playSequence(ServerPlayer who, boolean play) {
        ServerPlayer player = editor(who);
        if (player == null) {
            return false;
        }
        MinecraftServer server = player.getServer();
        Data d = data(server);
        boolean had;
        if (play) {
            had = d.sequence.status().steps > 0;
            d.sequence.startPlaying(server.overworld().getGameTime(), s -> d.settings = s);
        } else {
            had = d.sequence.isPlaying();
            d.sequence.stopPlaying();
        }
        commit(server, d);
        return had;
    }

    public static CrowdSettings current(MinecraftServer server) {
        return data(server).settings;
    }

    private static Data data(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Data::load, Data::new, DATA_ID);
    }

    /** Persistência por mundo. */
    public static final class Data extends SavedData {
        public CrowdSettings settings = new CrowdSettings();
        public CrowdSequence sequence = new CrowdSequence();

        public static Data load(CompoundTag tag) {
            Data d = new Data();
            d.settings = CrowdSettings.load(tag);
            d.sequence = CrowdSequence.load(tag.getCompound("Sequence"));
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            settings.save(tag);
            CompoundTag seq = new CompoundTag();
            sequence.save(seq);
            tag.put("Sequence", seq);
            return tag;
        }
    }
}
