#version 150

// Depth of field das câmeras: desfoque por disco (espiral de Vogel) com raio = círculo de confusão de uma lente fina.
// Objetos mais perto que o pixel e fora de foco "vazam" por cima do que está nítido; o fundo nunca suja o primeiro plano.
uniform sampler2D Sampler0;   // cor da cena
uniform sampler2D Sampler1;   // profundidade da cena
uniform vec4 Params;          // x = distância de foco (blocos), y = k do círculo de confusão (px), z = near, w = far
uniform vec4 Screen;          // xy = 1 / tamanho da tela, z = altura / 1080

in vec2 texCoord0;
out vec4 fragColor;

const int SAMPLES = 48;
const float GOLDEN = 2.39996323;
const float MAX_RADIUS = 28.0;     // px a 1080p

float linearDepth(float d) {
    float z = d * 2.0 - 1.0;
    return 2.0 * Params.z * Params.w / (Params.w + Params.z - z * (Params.w - Params.z));
}

// raio (px) do desfoque de um ponto à distância dist
float coc(float dist) {
    return min(Params.y * abs(dist - Params.x) / max(dist, 0.001), MAX_RADIUS * Screen.z);
}

void main() {
    vec3 center = texture(Sampler0, texCoord0).rgb;
    float centerDist = linearDepth(texture(Sampler1, texCoord0).r);
    float c0 = coc(centerDist);

    // Procura, em volta, desfoque de primeiro plano que alcance este pixel.
    float reach = c0;
    for (int i = 0; i < 12; i++) {
        float a = float(i) * GOLDEN;
        float r = (float(i % 4) + 1.0) * 0.25 * MAX_RADIUS * Screen.z;
        vec2 uv = texCoord0 + vec2(cos(a), sin(a)) * r * Screen.xy;
        float sd = linearDepth(texture(Sampler1, uv).r);
        if (sd < centerDist) {
            float sc = coc(sd);
            if (sc >= r) {
                reach = max(reach, sc);
            }
        }
    }
    if (reach < 0.75) {
        fragColor = vec4(center, 1.0);
        return;
    }

    vec3 acc = center;
    float total = 1.0;
    for (int i = 0; i < SAMPLES; i++) {
        float r = sqrt((float(i) + 0.5) / float(SAMPLES)) * reach;
        float a = float(i) * GOLDEN;
        vec2 uv = texCoord0 + vec2(cos(a), sin(a)) * r * Screen.xy;
        float sd = linearDepth(texture(Sampler1, uv).r);
        float sc = coc(sd);
        if (sd > centerDist) {
            sc = min(sc, c0);   // o que está atrás não borra por cima do que está na frente
        }
        float m = smoothstep(r - 0.5, r + 0.5, sc);
        acc += mix(acc / total, texture(Sampler0, uv).rgb, m);
        total += 1.0;
    }
    fragColor = vec4(acc / total, 1.0);
}
