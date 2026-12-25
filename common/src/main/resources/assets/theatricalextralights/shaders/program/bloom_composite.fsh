#version 150

// Composição do bloom do Shimmer (mesma conta do unreal_composite), mas os níveis de baixa resolução (1/2 a 1/16)
// sobem com um filtro de 3x3 amostras bilineares em vez de uma só. Um upsample bilinear simples deixa o brilho
// "quadriculado" (blocos do tamanho de um texel do nível); este filtro em tenda o esconde.
uniform sampler2D DiffuseSampler;
uniform sampler2D HighLight;
uniform sampler2D BlurTexture1;
uniform sampler2D BlurTexture2;
uniform sampler2D BlurTexture3;
uniform sampler2D BlurTexture4;
uniform float BloomRadius;
uniform float BloomIntensive;

in vec2 texCoord;
out vec4 fragColor;

// Força geral do bloom: aumente ou diminua aqui.
const float BLOOM_STRENGTH = 2.2;

vec3 jodieReinhardTonemap(vec3 c) {
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    vec3 tc = c / (c + 1.0);
    return mix(c / (l + 1.0), tc, tc);
}

// tenda 3x3 (1 2 1 / 2 4 2 / 1 2 1) sobre amostras bilineares espaçadas de 1,5 texel do nível
vec4 smoothSample(sampler2D tex, vec2 uv) {
    vec2 t = 1.5 / vec2(textureSize(tex, 0));
    vec4 sum = texture(tex, uv) * 4.0;
    sum += (texture(tex, uv + vec2(t.x, 0.0)) + texture(tex, uv - vec2(t.x, 0.0))
          + texture(tex, uv + vec2(0.0, t.y)) + texture(tex, uv - vec2(0.0, t.y))) * 2.0;
    sum += texture(tex, uv + t) + texture(tex, uv - t)
         + texture(tex, uv + vec2(t.x, -t.y)) + texture(tex, uv + vec2(-t.x, t.y));
    return sum / 16.0;
}

// A fonte do brilho (HighLight) é colada por cima da cena em resolução cheia, com a borda dura e em degraus.
// Aqui ela passa por uma tenda 5x5 (taps a 2 px) ponderada pelo alfa, o que a deixa com a borda macia.
vec4 softHighlight(vec2 uv) {
    vec2 px = 2.0 / vec2(textureSize(HighLight, 0));
    vec3 rgb = vec3(0.0);
    float alphaSum = 0.0;
    float weightSum = 0.0;
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            float w = (3.0 - abs(float(x))) * (3.0 - abs(float(y)));
            vec4 h = texture(HighLight, uv + vec2(float(x), float(y)) * px);
            rgb += h.rgb * h.a * w;
            alphaSum += h.a * w;
            weightSum += w;
        }
    }
    return vec4(rgb / max(alphaSum, 1.0e-4), alphaSum / weightSum);
}

void main() {
    // Os níveis mais fechados pesam mais, para o brilho continuar visível junto da fonte.
    // BloomRadius precisa continuar em uso: a cadeia bloom_unreal_smooth.json define esse uniform, e se o
    // compilador o descartar o bloom inteiro deixa de carregar.
    vec4 bloom = BLOOM_STRENGTH * BloomIntensive * (mix(1.0, 0.9, BloomRadius) * smoothSample(BlurTexture1, texCoord)
            + mix(0.8, 0.75, BloomRadius) * smoothSample(BlurTexture2, texCoord)
            + mix(0.6, 0.65, BloomRadius) * smoothSample(BlurTexture3, texCoord)
            + mix(0.4, 0.7, BloomRadius) * smoothSample(BlurTexture4, texCoord));

    vec4 background = texture(DiffuseSampler, texCoord);
    vec4 highLight = softHighlight(texCoord);
    background.rgb = background.rgb * (1.0 - highLight.a) + highLight.a * highLight.rgb;
    fragColor = vec4(background.rgb + jodieReinhardTonemap(bloom.rgb), 1.0);
}
