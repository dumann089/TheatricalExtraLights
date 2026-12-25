package com.github.dumann089.theatricalextralights.client.crowd;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * As 12 peças do modelo de jogador (cabeça, corpo, braços, pernas e as 6 camadas de overlay), com as MESMAS
 * medidas e pivôs do modelo vanilla, mas com os UVs já deslocados para o tile da skin dentro do atlas.
 *
 * <p>Isso substitui o antigo "consumidor que remapeia UV": como o vértice já sai com o UV certo, o buffer recebe o
 * {@code ModelPart.render} direto, sem intermediário. Assim o caminho acelerado do Sodium/Embeddium continua
 * valendo e não há uma chamada virtual extra por vértice.
 */
public final class CrowdRig {

    public final ModelPart head;
    public final ModelPart hat;
    public final ModelPart body;
    public final ModelPart jacket;
    public final ModelPart rightArm;
    public final ModelPart leftArm;
    public final ModelPart rightSleeve;
    public final ModelPart leftSleeve;
    public final ModelPart rightLeg;
    public final ModelPart leftLeg;
    public final ModelPart rightPants;
    public final ModelPart leftPants;

    private CrowdRig(ModelPart root) {
        head = root.getChild("head");
        hat = root.getChild("hat");
        body = root.getChild("body");
        jacket = root.getChild("jacket");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightSleeve = root.getChild("right_sleeve");
        leftSleeve = root.getChild("left_sleeve");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        rightPants = root.getChild("right_pants");
        leftPants = root.getChild("left_pants");
    }

    /** (tx, ty) = origem do tile da skin no atlas, em pixels; texW/texH = tamanho do atlas. */
    public static CrowdRig bake(boolean slim, int tx, int ty, int texW, int texH) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeDeformation none = CubeDeformation.NONE;
        CubeDeformation d25 = new CubeDeformation(0.25f);
        CubeDeformation d50 = new CubeDeformation(0.5f);

        root.addOrReplaceChild("head", box(tx, ty, 0, 0, -4, -8, -4, 8, 8, 8, none), PartPose.ZERO);
        root.addOrReplaceChild("hat", box(tx, ty, 32, 0, -4, -8, -4, 8, 8, 8, d50), PartPose.ZERO);
        root.addOrReplaceChild("body", box(tx, ty, 16, 16, -4, 0, -2, 8, 12, 4, none), PartPose.ZERO);
        root.addOrReplaceChild("jacket", box(tx, ty, 16, 32, -4, 0, -2, 8, 12, 4, d25), PartPose.ZERO);

        if (slim) {
            root.addOrReplaceChild("right_arm", box(tx, ty, 40, 16, -2, -2, -2, 3, 12, 4, none), PartPose.offset(-5f, 2.5f, 0f));
            root.addOrReplaceChild("left_arm", box(tx, ty, 32, 48, -1, -2, -2, 3, 12, 4, none), PartPose.offset(5f, 2.5f, 0f));
            root.addOrReplaceChild("right_sleeve", box(tx, ty, 40, 32, -2, -2, -2, 3, 12, 4, d25), PartPose.offset(-5f, 2.5f, 0f));
            root.addOrReplaceChild("left_sleeve", box(tx, ty, 48, 48, -1, -2, -2, 3, 12, 4, d25), PartPose.offset(5f, 2.5f, 0f));
        } else {
            root.addOrReplaceChild("right_arm", box(tx, ty, 40, 16, -3, -2, -2, 4, 12, 4, none), PartPose.offset(-5f, 2f, 0f));
            root.addOrReplaceChild("left_arm", box(tx, ty, 32, 48, -1, -2, -2, 4, 12, 4, none), PartPose.offset(5f, 2f, 0f));
            root.addOrReplaceChild("right_sleeve", box(tx, ty, 40, 32, -3, -2, -2, 4, 12, 4, d25), PartPose.offset(-5f, 2f, 0f));
            root.addOrReplaceChild("left_sleeve", box(tx, ty, 48, 48, -1, -2, -2, 4, 12, 4, d25), PartPose.offset(5f, 2f, 0f));
        }

        root.addOrReplaceChild("right_leg", box(tx, ty, 0, 16, -2, 0, -2, 4, 12, 4, none), PartPose.offset(-1.9f, 12f, 0f));
        root.addOrReplaceChild("left_leg", box(tx, ty, 16, 48, -2, 0, -2, 4, 12, 4, none), PartPose.offset(1.9f, 12f, 0f));
        root.addOrReplaceChild("right_pants", box(tx, ty, 0, 32, -2, 0, -2, 4, 12, 4, d25), PartPose.offset(-1.9f, 12f, 0f));
        root.addOrReplaceChild("left_pants", box(tx, ty, 0, 48, -2, 0, -2, 4, 12, 4, d25), PartPose.offset(1.9f, 12f, 0f));

        return new CrowdRig(LayerDefinition.create(mesh, texW, texH).bakeRoot());
    }

    private static CubeListBuilder box(int tx, int ty, int u, int v, float x, float y, float z, float w, float h, float d,
                                       CubeDeformation deformation) {
        return CubeListBuilder.create().texOffs(tx + u, ty + v).addBox(x, y, z, w, h, d, deformation);
    }
}
