#version 150

#moj_import <light.glsl>
#moj_import <fog.glsl>

// mesma posição em qualquer variante deste shader: o pré-passe de profundidade e o passe com luz precisam coincidir
invariant gl_Position;

// Compatibilidade com o gobo e o Shimmer (ver GoboShaderResourceProvider e CrowdShaderProvider):
//  - o patcher do gobo exige estes textos no shader e reescreve a linha do gl_Position:
//        in vec3 Normal;   in vec4 Color;   (aqui são variáveis locais de main, não atributos do formato)
//  - o provedor do Shimmer troca a linha abaixo pelo shimmer.glsl (se o Shimmer estiver instalado)

// Público animado na GPU. O buffer estático guarda a geometria de repouso e os dados fixos de cada boneco; aqui se
// calcula a pose a cada quadro. É um porte do CrowdAnimator (Java): mesmas fórmulas e constantes.

in vec3 Position;     // posição local da peça, relativa ao pivô (blocos)
in vec2 UV0;
in ivec2 UV2;
in vec4 Inst;         // xyz = origem do boneco na seção, w = direção base (graus)
in vec4 PersA;       // fase, andamento, amplitude, pulo      (0..255)
in vec4 PersB;       // giro, balanço, ritmo da festa, r1     (0..255)
in vec4 PersC;       // r2, estilo tranquilo, estilo calmo, estilo festa
in vec4 Part;        // x = peça da pose, y = face, z = braço fino

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;

uniform vec4 SectionOffset;   // xyz = origem da seção relativa à câmera, w = nível de LOD (0 perto, 1 médio, 2 longe)
uniform vec4 Cur;             // postura, clima, assento, segundos
uniform vec4 Prev;            // postura, clima, assento antigos, idade da transição em ms (<0 = sem transição)
uniform vec4 LookA;           // 1 = há alvo, segundos desde que ligou/desligou
uniform vec4 LookT;           // alvo, relativo à câmera
uniform vec4 Quality;         // x = alcance (blocos) das luzes dinâmicas do Shimmer por vértice

out float vertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;
out vec4 normal;

const float TWO_PI = 6.2831853;

struct Pers {
    float phase, tempo, amp, jump, turn, sway, partyMul, r1, r2;
    int relaxed, calm, party;
};

struct Pose {
    float yOff, bodyX, bodyZ;
    vec3 head, rArm, lArm, rLeg, lLeg;
};

float cyc(float t, float hz) { return fract(t * hz); }
float sn(float c) { return sin(c * TWO_PI); }

Pers decodePers() {
    Pers p;
    p.phase = PersA.x / 255.0 * 64.0;
    p.tempo = 0.88 + PersA.y / 255.0 * 0.26;
    p.amp = 0.8 + PersA.z / 255.0 * 0.4;
    p.jump = 0.55 + PersA.w / 255.0 * 0.45;
    p.turn = 0.6 + PersB.x / 255.0 * 0.8;
    p.sway = 0.8 + PersB.y / 255.0 * 0.4;
    p.partyMul = PersB.z > 127.0 ? 0.5 : 1.0;
    p.r1 = PersB.w / 255.0;
    p.r2 = PersC.x / 255.0;
    p.relaxed = int(PersC.y + 0.5);
    p.calm = int(PersC.z + 0.5);
    p.party = int(PersC.w + 0.5);
    return p;
}

// ---------------------------------------------------------------- RELAXED
void relaxed(Pers p, float t, bool sit, inout Pose o) {
    float br = sn(cyc(t, 0.23)) * 0.02;
    float sw = sn(cyc(t, 0.09 + 0.03 * p.r1)) * 0.04;
    o.bodyZ = sw * 0.6;
    if (sit) {
        float lean = sn(cyc(t, 0.05 + 0.02 * p.r2)) * 0.05;
        o.bodyX = -0.04 + lean;
        o.rArm = vec3(-0.9 + sn(cyc(t, 0.17)) * 0.05, -0.12, 0.06 + br);
        o.lArm = vec3(-0.9 + sn(cyc(t + 0.7, 0.17)) * 0.05, 0.12, -0.06 - br);
        return;
    }
    if (p.relaxed == 0) {
        o.rArm = vec3(0.03 + sn(cyc(t, 0.17)) * 0.04, 0.0, 0.07 + br);
        o.lArm = vec3(0.03 + sn(cyc(t + 0.7, 0.17)) * 0.04, 0.0, -0.07 - br);
    } else if (p.relaxed == 1) {
        o.rArm = vec3(-0.55 + sw, -0.35, 0.05);
        o.lArm = vec3(-0.55 - sw, 0.35, -0.05);
    } else {
        o.rArm = vec3(0.35, 0.2, 0.08);
        o.lArm = vec3(0.35, -0.2, -0.08);
    }
    float shift = sn(cyc(t, 0.06 + 0.02 * p.r2));
    o.rLeg = vec3(shift * 0.05, 0.0, 0.03 + max(0.0, shift) * 0.04);
    o.lLeg = vec3(-shift * 0.05, 0.0, -0.03 - max(0.0, -shift) * 0.04);
}

// ---------------------------------------------------------------- CALM
void calm(Pers p, float t, bool sit, float energy, inout Pose o) {
    float k = sn(cyc(t, 0.20 * p.sway)) * 0.38 * p.amp * energy;
    float raise = 0.10 * sn(cyc(t, 0.25 * p.sway));
    if (p.calm == 0) {
        o.rArm = vec3(-2.8 + raise, 0.0, -0.30 + k);
        o.lArm = vec3(-2.8 - raise, 0.0, 0.30 + k);
    } else if (p.calm == 1) {
        o.rArm = vec3(-2.75 + raise, 0.0, -0.28 + k);
        o.lArm = vec3(0.03, 0.0, -0.08 - k * 0.1);
    } else {
        o.rArm = vec3(-2.35 + raise * 0.5, 0.0, -0.12 + k * 0.4);
        o.lArm = vec3(-0.3, 0.0, -0.08);
    }
    o.bodyZ = k * 0.12;
    o.head.z = k * 0.10;
    o.head.x = -0.10 + o.head.x * 0.3;
    if (sit) {
        o.bodyX = -0.03 + 0.05 * sn(cyc(t, 0.1 * p.sway));
    } else {
        o.yOff = sn(cyc(t, 0.40 * p.sway)) * 0.008;
        float stp = sn(cyc(t, 0.10 + 0.03 * p.r2));
        o.rLeg = vec3(stp * 0.04, 0.0, 0.04);
        o.lLeg = vec3(-stp * 0.04, 0.0, -0.04);
    }
}

// ---------------------------------------------------------------- PARTY
void party(Pers p, float t, bool sit, float energy, inout Pose o) {
    float hz = 2.05 * p.partyMul;
    float u = cyc(t, hz);
    float par = 4.0 * u * (1.0 - u);
    float jump = p.jump * energy;
    if (!sit) {
        o.yOff = par * 0.24 * jump;
        o.rLeg = vec3(0.12 - 0.50 * par * jump, 0.0, 0.05);
        o.lLeg = vec3(-0.15 * par * jump, 0.0, -0.05);
    } else {
        o.yOff += par * 0.035;
        o.bodyX = -0.04 + 0.10 * sn(cyc(t, hz * 0.5));
        o.bodyZ = 0.06 * sn(cyc(t, hz * 0.5 + 0.25));
    }
    if (p.party == 0) {
        o.rArm = vec3(-2.85 + 0.28 * sn(u), 0.0, -(0.32 + 0.20 * sn(u + 0.25)));
        o.lArm = vec3(-2.85 + 0.28 * sn(u + 0.5), 0.0, 0.32 + 0.20 * sn(u + 0.75));
    } else if (p.party == 1) {
        o.rArm = vec3(-2.80 + 0.40 * sn(u), 0.0, -0.25);
        o.lArm = vec3(0.20 * sn(u), 0.0, -0.15 - 0.10 * par);
    } else if (p.party == 2) {
        float a = sn(cyc(t, hz * 0.5));
        o.rArm = vec3(-1.75 - 1.15 * a, 0.0, -0.20);
        o.lArm = vec3(-1.75 + 1.15 * a, 0.0, 0.20);
    } else {
        float c = 0.5 + 0.5 * sn(cyc(t, hz));
        o.rArm = vec3(-1.30, -0.43 * c, 0.0);
        o.lArm = vec3(-1.30, 0.43 * c, 0.0);
    }
    o.head.x = 0.15 * sn(u) - 0.05;
    o.head.y *= 0.25;
    o.head.z = 0.05 * sn(cyc(t, hz * 0.5));
}

// ---------------------------------------------------------------- FRENZY
void frenzy(Pers p, float t, bool sit, float energy, inout Pose o) {
    float hz = 2.7;
    float u = cyc(t, hz);
    float par = 4.0 * u * (1.0 - u);
    float jump = (0.78 + 0.22 * p.jump) * (0.88 + 0.12 * energy);
    float land = pow(1.0 - par, 6.0);
    float alt = sn(cyc(t, hz * 0.5));
    if (!sit) {
        o.yOff = par * 0.58 * jump - 0.05 * land;
        o.rLeg = vec3(-0.15 - 0.85 * par * (0.55 + 0.45 * alt), 0.0, 0.12);
        o.lLeg = vec3(-0.15 - 0.85 * par * (0.55 - 0.45 * alt), 0.0, -0.12);
        o.bodyX = 0.14 * sn(u + 0.2);
        o.bodyZ = 0.10 * alt;
    } else {
        o.yOff += par * 0.12 * jump;
        o.rLeg = vec3(-1.4137 + 0.30 * sn(u), 0.3142, 0.0785);
        o.lLeg = vec3(-1.4137 - 0.30 * sn(u), -0.3142, -0.0785);
        o.bodyX = -0.02 + 0.18 * sn(u);
        o.bodyZ = 0.10 * alt;
    }
    if (p.party == 0) {
        o.rArm = vec3(-2.75 + 0.45 * sn(2.0 * u), 0.0, -(0.45 + 0.35 * sn(u + 0.25)));
        o.lArm = vec3(-2.75 + 0.45 * sn(2.0 * u + 0.5), 0.0, 0.45 + 0.35 * sn(u + 0.75));
    } else if (p.party == 1) {
        float a = sn(u);
        o.rArm = vec3(-1.95 - 1.05 * a, 0.0, -0.30);
        o.lArm = vec3(-1.95 + 1.05 * a, 0.0, 0.30);
    } else if (p.party == 2) {
        o.rArm = vec3(-2.2 + 0.95 * sn(u), 0.0, -(0.55 - 0.55 * sn(u + 0.25)));
        o.lArm = vec3(-2.2 + 0.95 * sn(u + 0.5), 0.0, 0.55 - 0.55 * sn(u + 0.75));
    } else {
        o.rArm = vec3(-1.1 + 0.35 * sn(2.0 * u), -0.35, 0.1);
        o.lArm = vec3(-1.35 + 0.25 * sn(2.0 * u + 0.3), 0.5, -0.1);
    }
    o.head.x = 0.55 * sn(u) - 0.05;
    o.head.y *= 0.1;
    o.head.z = 0.18 * alt;
}

Pose animate(Pers p, int posture, int mood, int seat, float seconds) {
    Pose o;
    o.yOff = 0.0; o.bodyX = 0.0; o.bodyZ = 0.0;
    o.head = vec3(0.0); o.rArm = vec3(0.0); o.lArm = vec3(0.0); o.rLeg = vec3(0.0); o.lLeg = vec3(0.0);

    float t = seconds * p.tempo + p.phase;
    bool sit = posture == 1;
    float energy = 0.85 + 0.15 * sn(cyc(t, 0.043 + 0.01 * p.r1));
    if (sit) {
        o.rLeg = vec3(-1.4137, 0.3142, 0.0785);
        o.lLeg = vec3(-1.4137, -0.3142, -0.0785);
        o.yOff = -(0.58 + (seat == 1 ? 0.5 : 0.0));
    }
    o.head.y = sn(cyc(t, 0.071)) * 0.35 + sn(cyc(t, 0.029 + 0.01 * p.r2)) * 0.30;
    o.head.x = sn(cyc(t, 0.053)) * 0.10;

    if (mood == 1) calm(p, t, sit, energy, o);
    else if (mood == 2) party(p, t, sit, energy, o);
    else if (mood == 3) frenzy(p, t, sit, energy, o);
    else relaxed(p, t, sit, o);
    return o;
}

Pose blendPose(Pose from, Pose to, float w) {
    Pose o;
    o.yOff = mix(from.yOff, to.yOff, w);
    o.bodyX = mix(from.bodyX, to.bodyX, w);
    o.bodyZ = mix(from.bodyZ, to.bodyZ, w);
    o.head = mix(from.head, to.head, w);
    o.rArm = mix(from.rArm, to.rArm, w);
    o.lArm = mix(from.lArm, to.lArm, w);
    o.rLeg = mix(from.rLeg, to.rLeg, w);
    o.lLeg = mix(from.lLeg, to.lLeg, w);
    return o;
}

// ---------------------------------------------------------------- geometria
// Rz * Ry * Rx aplicado a v (X primeiro), como o ModelPart do vanilla.
vec3 rotZYX(vec3 v, vec3 r) {
    float cx = cos(r.x), sx = sin(r.x);
    float cy = cos(r.y), sy = sin(r.y);
    float cz = cos(r.z), sz = sin(r.z);
    v = vec3(v.x, v.y * cx - v.z * sx, v.y * sx + v.z * cx);
    v = vec3(v.x * cy + v.z * sy, v.y, -v.x * sy + v.z * cy);
    v = vec3(v.x * cz - v.y * sz, v.x * sz + v.y * cz, v.z);
    return v;
}

vec3 pivotOf(int pose, bool slim) {
    float armY = slim ? 2.5 : 2.0;
    if (pose == 2) return vec3(-5.0, armY, 0.0);
    if (pose == 3) return vec3(5.0, armY, 0.0);
    if (pose == 4) return vec3(-1.9, 12.0, 0.0);
    if (pose == 5) return vec3(1.9, 12.0, 0.0);
    return vec3(0.0);
}

vec3 faceNormal(int f) {
    if (f == 0) return vec3(1.0, 0.0, 0.0);
    if (f == 1) return vec3(-1.0, 0.0, 0.0);
    if (f == 2) return vec3(0.0, 1.0, 0.0);
    if (f == 3) return vec3(0.0, -1.0, 0.0);
    if (f == 4) return vec3(0.0, 0.0, 1.0);
    return vec3(0.0, 0.0, -1.0);
}

float wrapDeg(float a) { return mod(a + 180.0, 360.0) - 180.0; }

//EXTRALIGHTS_SHIMMER_GLSL
void main() {
    // LOD: longe, as camadas de overlay (cabelo volumoso, jaqueta, mangas, calças) saem antes de qualquer cálculo
    int lod = int(SectionOffset.w + 0.5);
    if (lod >= 1 && Part.w > 0.5) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        vertexDistance = 0.0;
        vertexColor = vec4(0.0);
        texCoord0 = vec2(0.0);
        normal = vec4(0.0);
        return;
    }
    Pers p = decodePers();
    int posture = int(Cur.x + 0.5);
    int mood = int(Cur.y + 0.5);
    int seat = int(Cur.z + 0.5);
    float seconds = Cur.w;

    // pose, com transição suave (cada um reage em um instante e a uma velocidade, como no Java)
    Pose pose = animate(p, posture, mood, seat, seconds);
    if (Prev.w >= 0.0) {
        float delay = p.r2 * 450.0;
        float duration = 700.0 + p.r1 * 600.0;
        float tt = (Prev.w - delay) / duration;
        Pose old = animate(p, int(Prev.x + 0.5), int(Prev.y + 0.5), int(Prev.z + 0.5), seconds);
        if (tt <= 0.0) {
            pose = old;
        } else if (tt < 1.0) {
            pose = blendPose(old, pose, tt * tt * (3.0 - 2.0 * tt));
        }
    }

    // olhar fixo
    float age = LookA.y;
    float e = clamp((age - p.r2 * 0.45) / (0.7 + p.r1 * 0.6), 0.0, 1.0);
    e = e * e * (3.0 - 2.0 * e);
    float stare = LookA.x > 0.5 ? e : 1.0 - e;
    float facing = Inst.w;
    float turnDeg = 0.0;
    float pitch = 0.0;
    if (stare > 0.0) {
        bool sitNow = posture == 1;
        vec3 headPos = SectionOffset.xyz + Inst.xyz + vec3(0.5, (sitNow ? 0.95 : 1.45) + pose.yOff, 0.5);
        vec3 d = LookT.xyz - headPos;
        float hd = length(d.xz);
        if (hd > 0.05) {
            turnDeg = wrapDeg(degrees(atan(-d.x, d.z)) - facing) * stare;
        }
        pitch = clamp(-atan(d.y, max(hd, 0.01)), -0.9, 0.9) * stare;
    }
    pose.head.y *= 1.0 - stare;
    pose.head.x = pose.head.x * (1.0 - 0.7 * stare) + pitch;

    int partPose = int(Part.x + 0.5);
    int face = int(Part.y + 0.5);
    bool slim = Part.z > 0.5;

    vec3 rot = vec3(0.0);
    if (partPose == 0) rot = pose.head;
    else if (partPose == 1) rot = vec3(pose.bodyX, 0.0, pose.bodyZ);
    else if (partPose == 2) rot = pose.rArm;
    else if (partPose == 3) rot = pose.lArm;
    else if (partPose == 4) rot = pose.rLeg;
    else rot = pose.lLeg;

    // espaço do modelo -> mundo (mesma cadeia do LivingEntityRenderer)
    vec3 m = pivotOf(partPose, slim) / 16.0 + rotZYX(Position, rot);
    vec3 q = m + vec3(0.0, -1.501, 0.0);
    q = vec3(-0.9375 * q.x, -0.9375 * q.y, 0.9375 * q.z);
    float th = radians(180.0 - (facing + turnDeg));
    float c = cos(th), s = sin(th);
    q = vec3(c * q.x + s * q.z, q.y, -s * q.x + c * q.z);
    vec3 pos = SectionOffset.xyz + Inst.xyz + vec3(0.5, pose.yOff, 0.5) + q;

    vec3 n = rotZYX(faceNormal(face), rot);
    n = vec3(-n.x, -n.y, n.z);
    n = vec3(c * n.x + s * n.z, n.y, -s * n.x + c * n.z);
    float shade = 0.6 * abs(n.x) + 0.8 * abs(n.z) + (n.y > 0.0 ? 1.0 : 0.5) * abs(n.y);

    // atributos "virtuais" que o patcher do gobo espera (normal e cor do vértice, no espaço do mundo relativo à câmera)
    vec3 Normal = n;
    vec4 Color = vec4(1.0);
    normal = ProjMat * ModelViewMat * vec4(Normal, 0.0);

    // luz do mapa de luz + (se houver) luzes dinâmicas do Shimmer, na posição do mundo relativa à câmera
    vec4 lightMapColor = minecraft_sample_lightmap(Sampler2, UV2);
#ifdef EXTRALIGHTS_SHIMMER
    if (lod == 0 && length(pos) < Quality.x) {
        lightMapColor = color_light(pos, lightMapColor);
    }
#endif

    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    vertexDistance = fog_distance(ModelViewMat, pos, FogShape);
    vertexColor = vec4(vec3(shade), 1.0) * lightMapColor;
    texCoord0 = UV0;
}
