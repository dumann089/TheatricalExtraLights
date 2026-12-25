package com.github.dumann089.theatricalextralights.client.crowd;

import com.github.dumann089.theatricalextralights.blockentities.CrowdBlockEntity;
import com.github.dumann089.theatricalextralights.crowd.CrowdPersonality;
import com.github.dumann089.theatricalextralights.crowd.CrowdSettings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;

/**
 * Anima e desenha UM membro do público no {@code PoseStack} dado (já na origem do bloco, relativo à câmera).
 * Chamado em lote por {@link CrowdBatch#flush}, ou direto pelo renderer quando o lote não está disponível.
 */
public final class CrowdFigureDrawer {

    private static final float TRANSITION_DELAY_MS = 450f;
    private static final float TRANSITION_MIN_MS = 700f;
    private static final float TRANSITION_VAR_MS = 600f;

    private static final CrowdPose POSE = new CrowdPose();
    private static final CrowdPose OLD_POSE = new CrowdPose();

    private CrowdFigureDrawer() {}

    public static void draw(CrowdBlockEntity be, float partialTick, PoseStack ps, VertexConsumer vc, int light) {
        Level level = be.getLevel();
        if (level == null) {
            return;
        }
        CrowdPose pose = POSE;
        CrowdSettings settings = CrowdClientState.settings();
        CrowdPersonality p = be.getPersonality();
        boolean sit = settings.posture == CrowdSettings.Posture.SITTING;
        long nowMs = Util.getMillis();
        double seconds = (level.getGameTime() + (double) partialTick) / 20.0;

        // ---- pose, com transição suave quando a animação muda (cada um reage em um instante e a uma velocidade)
        CrowdSettings prev = CrowdClientState.previousIfActive(nowMs);
        if (prev == null) {
            CrowdAnimator.compute(p, settings, seconds, pose);
        } else {
            float delay = p.r2 * TRANSITION_DELAY_MS;
            float duration = TRANSITION_MIN_MS + p.r1 * TRANSITION_VAR_MS;
            float t = (nowMs - CrowdClientState.changeMillis() - delay) / duration;
            if (t <= 0f) {
                CrowdAnimator.compute(p, prev, seconds, pose);          // ainda não "ouviu": segue a animação antiga
            } else if (t >= 1f) {
                CrowdAnimator.compute(p, settings, seconds, pose);
            } else {
                CrowdAnimator.compute(p, prev, seconds, OLD_POSE);
                CrowdAnimator.compute(p, settings, seconds, pose);
                pose.blendFrom(OLD_POSE, t * t * (3f - 2f * t));         // smoothstep
            }
        }

        // ---- olhar fixo: gira o corpo inteiro para o alvo e inclina a cabeça
        float facingYaw = be.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot();
        Vec3 target = CrowdClientState.targetEyePos(be, level, partialTick);
        float wantTurn = 0f;
        float wantPitch = 0f;
        if (target != null) {
            double hx = be.getBlockPos().getX() + 0.5;
            double hy = be.getBlockPos().getY() + (sit ? 0.95 : 1.45) + pose.yOffset;
            double hz = be.getBlockPos().getZ() + 0.5;
            double dx = target.x - hx;
            double dy = target.y - hy;
            double dz = target.z - hz;
            double hd = Math.sqrt(dx * dx + dz * dz);
            if (hd > 0.05) {
                float want = (float) Math.toDegrees(Mth.atan2(-dx, dz));
                wantTurn = Mth.wrapDegrees(want - facingYaw);
            }
            wantPitch = Mth.clamp((float) -Mth.atan2(dy, Math.max(hd, 0.01)), -0.9f, 0.9f);
        }

        boolean snap = be.clientLastMillis == 0L;
        float dt = snap ? 0f : Mth.clamp((nowMs - be.clientLastMillis) / 1000f, 0f, 0.1f);
        be.clientLastMillis = nowMs;
        float k = snap ? 1f : 1f - (float) Math.exp(-dt * 5f * p.turnSpeed);
        be.clientBodyTurn += Mth.wrapDegrees(wantTurn - be.clientBodyTurn) * k;
        be.clientHeadPitch += (wantPitch - be.clientHeadPitch) * k;
        be.clientStare += ((target != null ? 1f : 0f) - be.clientStare) * k;
        // encarando: sem olhar para os lados e com a cabeça mais firme (com fade, sem "pulo" ao mudar o alvo)
        pose.headY *= 1f - be.clientStare;
        pose.headX *= 1f - 0.7f * be.clientStare;

        // ---- aplica a pose ao modelo
        CrowdSkinPool.Skin skin = CrowdSkinPool.get(be.getSeed());
        CrowdRig m = skin.rig;
        int layers = skin.layers;

        m.head.xRot = pose.headX + be.clientHeadPitch;
        m.head.yRot = pose.headY;
        m.head.zRot = pose.headZ;
        m.body.xRot = pose.bodyX;
        m.body.yRot = 0f;
        m.body.zRot = pose.bodyZ;
        apply(m.rightArm, pose.rArm);
        apply(m.leftArm, pose.lArm);
        apply(m.rightLeg, pose.rLeg);
        apply(m.leftLeg, pose.lLeg);

        // ---- mesma transformação que o LivingEntityRenderer usa
        ps.pushPose();
        ps.translate(0.5, pose.yOffset, 0.5);
        ps.mulPose(Axis.YP.rotationDegrees(180f - (facingYaw + be.clientBodyTurn)));
        ps.scale(-1f, -1f, 1f);
        ps.scale(0.9375f, 0.9375f, 0.9375f);
        ps.translate(0.0, -1.501, 0.0);

        int ov = OverlayTexture.NO_OVERLAY;
        m.head.render(ps, vc, light, ov);
        m.body.render(ps, vc, light, ov);
        m.rightArm.render(ps, vc, light, ov);
        m.leftArm.render(ps, vc, light, ov);
        m.rightLeg.render(ps, vc, light, ov);
        m.leftLeg.render(ps, vc, light, ov);
        if ((layers & CrowdSkinPool.HAT) != 0) {
            m.hat.copyFrom(m.head);
            m.hat.render(ps, vc, light, ov);
        }
        if ((layers & CrowdSkinPool.JACKET) != 0) {
            m.jacket.copyFrom(m.body);
            m.jacket.render(ps, vc, light, ov);
        }
        if ((layers & CrowdSkinPool.R_SLEEVE) != 0) {
            m.rightSleeve.copyFrom(m.rightArm);
            m.rightSleeve.render(ps, vc, light, ov);
        }
        if ((layers & CrowdSkinPool.L_SLEEVE) != 0) {
            m.leftSleeve.copyFrom(m.leftArm);
            m.leftSleeve.render(ps, vc, light, ov);
        }
        if ((layers & CrowdSkinPool.R_PANTS) != 0) {
            m.rightPants.copyFrom(m.rightLeg);
            m.rightPants.render(ps, vc, light, ov);
        }
        if ((layers & CrowdSkinPool.L_PANTS) != 0) {
            m.leftPants.copyFrom(m.leftLeg);
            m.leftPants.render(ps, vc, light, ov);
        }
        ps.popPose();
    }

    private static void apply(ModelPart part, float[] r) {
        part.xRot = r[0];
        part.yRot = r[1];
        part.zRot = r[2];
    }
}
