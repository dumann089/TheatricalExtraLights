#version 150

uniform sampler2D Sampler0; // Gobo actual
uniform sampler2D Sampler1; // Scene Depth (SceneDepthCopy)
uniform sampler2D Sampler2; // Siguiente Gobo (WheelTransition)
uniform sampler2D Sampler3; // Animation Wheel
uniform sampler2D Sampler5; // ColorRamp (barras LED)

uniform mat4 InvProjMat;
uniform vec3 BeamOrigin;
uniform vec3 BeamDir;
uniform vec3 AxisU;
uniform vec3 AxisV;

uniform vec3 BeamOriginW;
uniform vec3 BeamDirW;
uniform vec3 AxisUW;
uniform vec3 AxisVW;

uniform float WheelTransition;
uniform vec3 BeamColor;
uniform float ColorWheelEnabled;
uniform float ColorWheelSplit;
uniform vec3 ColorWheelColorA;
uniform vec3 ColorWheelColorB;
uniform vec3 ColorWheelNextColorA;
uniform vec3 ColorWheelNextColorB;
uniform float ColorWheelBlend;
uniform vec2 ColorWheelNormal;
uniform float ColorWheelOffset;
uniform float ColorWheelSeamWidth;
uniform float TanHalfAngle;
uniform float BeamLength;
uniform float BaseRadius;
uniform float WidthScale;
uniform float HeightScale;
uniform float Intensity;
uniform float Density;
uniform float MaxAlpha;
uniform float Brightness;
uniform float Anisotropy;
uniform float FadeLength;
uniform float DustAmount;
uniform float GoboRotation;
uniform float Time;
uniform float Ambient;
uniform vec2 ScreenSize;
uniform float ColorRamp;

// Framing Shutters
uniform float ShutterEnabled;
uniform vec4 BladeA;
uniform vec4 BladeB;
uniform float FrameRotation;

// Animation Wheel
uniform float AnimEnabled;
uniform float AnimAngle;
uniform float AnimOffset;

in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

const float PI = 3.14159265;

vec3 gAxisU;
vec3 gAxisV;
vec3 gAxisDir;
float gGoboCa;
float gGoboSa;
float gAnimCa;
float gAnimSa;
float gFrameCr;
float gFrameSr;

vec3 reconstructViewPos(vec2 uv, float depth) {
    vec4 clip = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = InvProjMat * clip;
    return view.xyz / max(view.w, 1.0e-6);
}

// Matriz Bayer 4x4 determinista: elimina por completo el granulado aleatorio
// manteniendo la ruptura espacial que evita el efecto stretch en gobos de puntos.
float bayer4x4(vec2 px) {
    ivec2 p = ivec2(mod(floor(px), 4.0));
    int index = p.x + p.y * 4;
    const float m[16] = float[16](
         0.0/16.0,  8.0/16.0,  2.0/16.0, 10.0/16.0,
        12.0/16.0,  4.0/16.0, 14.0/16.0,  6.0/16.0,
         3.0/16.0, 11.0/16.0,  1.0/16.0,  9.0/16.0,
        15.0/16.0,  7.0/16.0, 13.0/16.0,  5.0/16.0
    );
    return m[index];
}

float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float vnoise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);

    float n000 = hash13(i);
    float n100 = hash13(i + vec3(1.0, 0.0, 0.0));
    float n010 = hash13(i + vec3(0.0, 1.0, 0.0));
    float n110 = hash13(i + vec3(1.0, 1.0, 0.0));
    float n001 = hash13(i + vec3(0.0, 0.0, 1.0));
    float n101 = hash13(i + vec3(1.0, 0.0, 1.0));
    float n011 = hash13(i + vec3(0.0, 1.0, 1.0));
    float n111 = hash13(i + vec3(1.0, 1.0, 1.0));

    return mix(
        mix(mix(n000, n100, f.x), mix(n010, n110, f.x), f.y),
        mix(mix(n001, n101, f.x), mix(n011, n111, f.x), f.y),
        f.z
    );
}

float sampleAmbientHaze(vec3 wpos) {
    vec3 wind = vec3(Time * 0.015, Time * 0.008, Time * 0.012);
    vec3 hp = wpos * 0.55 + wind;
    float warp = vnoise(hp * 1.6 - wind * 1.4);
    hp += (warp - 0.5) * 0.85;
    float base = vnoise(hp);
    float detail = vnoise(hp * 2.15 + vec3(7.3, 4.1, 9.2));
    float h = base * (0.65 + 0.55 * detail);
    h = h * h * 1.75;
    return mix(1.0, 0.30 + h, clamp(DustAmount, 0.0, 1.0));
}

float henyeyGreenstein(float cosTheta, float g) {
    float g2 = g * g;
    float denom = max(1.0e-4, 1.0 + g2 - 2.0 * g * cosTheta);
    return (1.0 - g2) / (4.0 * PI * (denom * sqrt(denom)));
}


vec3 colorWheelTint(float u, float v, float radius) {
    if (ColorWheelEnabled < 0.5) {
        return vec3(1.0);
    }

    float blendAmount = clamp(ColorWheelBlend, 0.0, 1.0);
    vec3 colorA = mix(
            max(ColorWheelColorA, vec3(0.0)),
            max(ColorWheelNextColorA, vec3(0.0)),
            blendAmount
    );

    if (ColorWheelSplit < 0.5) {
        return colorA;
    }

    vec3 colorB = mix(
            max(ColorWheelColorB, vec3(0.0)),
            max(ColorWheelNextColorB, vec3(0.0)),
            blendAmount
    );

    vec2 normal = ColorWheelNormal;
    float normalLength = length(normal);
    normal = normalLength > 1.0e-5
            ? normal / normalLength
            : vec2(1.0, 0.0);

    vec2 wheelPosition = vec2(u, v) / max(radius, 1.0e-4);
    float signedDistance = dot(wheelPosition, normal) - ColorWheelOffset;

    float antialias = max(fwidth(signedDistance), 1.0e-4);
    float halfSeam = max(ColorWheelSeamWidth * 0.5, antialias);
    float sideBlend = smoothstep(-halfSeam, halfSeam, signedDistance);
    vec3 filteredColor = mix(colorA, colorB, sideBlend);

    float seam = 1.0 - smoothstep(
            halfSeam,
            halfSeam + antialias * 1.5,
            abs(signedDistance)
    );

    return filteredColor * (1.0 - seam * 0.12);
}

float animationMask(float u, float v, float radius) {
    if (AnimEnabled < 0.5) return 1.0;
    vec2 p = vec2(u, v) / max(radius, 0.0001);
    vec2 r = vec2(p.x * gAnimCa - p.y * gAnimSa, p.x * gAnimSa + p.y * gAnimCa);
    vec2 uv = fract(vec2(r.x * 0.5 + AnimOffset, r.y * 0.5));
    float a = dot(texture(Sampler3, uv).rgb, vec3(0.299, 0.587, 0.114));
    return clamp(a, 0.0, 1.0);
}

float bladeMask(vec2 p, vec2 n, float insA, float insB, float soft) {
    if (insA <= 0.0005 && insB <= 0.0005) return 1.0;
    vec2 t = vec2(n.y, -n.x);
    const float R = 1.15;
    vec2 cornerA = n * (R - 2.0 * R * insA) - t * R;
    vec2 cornerB = n * (R - 2.0 * R * insB) + t * R;
    vec2 edge = cornerB - cornerA;
    vec2 m = normalize(vec2(edge.y, -edge.x));
    if (dot(m, n) < 0.0) m = -m;
    float sd = dot(p - cornerA, m);
    return 1.0 - smoothstep(-soft, soft, sd);
}

float shutterMask(float u, float v, float radius, float soft) {
    if (ShutterEnabled < 0.5) return 1.0;
    vec2 p = vec2(u, v) / max(radius, 1.0e-4);
    vec2 q = vec2(p.x * gFrameCr - p.y * gFrameSr, p.x * gFrameSr + p.y * gFrameCr);

    float m = 1.0;
    m *= bladeMask(q, vec2(0.0, 1.0),  BladeA.x, BladeB.x, soft);
    m *= bladeMask(q, vec2(1.0, 0.0),  BladeA.y, BladeB.y, soft);
    m *= bladeMask(q, vec2(0.0, -1.0), BladeA.z, BladeB.z, soft);
    m *= bladeMask(q, vec2(-1.0, 0.0), BladeA.w, BladeB.w, soft);
    return m;
}

// 1 sola lectura de textura por muestra (igual de rapido que la V8)
float sampleGoboFast(float u, float v, float radius) {
    float slotDistance = radius * 2.0;

    float localU_A = u + WheelTransition * slotDistance;
    float ruA = localU_A * gGoboCa - v * gGoboSa;
    float rvA = localU_A * gGoboSa + v * gGoboCa;
    vec2 uvA = vec2(ruA / radius * 0.5 + 0.5, 1.0 - (rvA / radius * 0.5 + 0.5));

    float valA = 0.0;
    if (uvA.x >= 0.0 && uvA.x <= 1.0 && uvA.y >= 0.0 && uvA.y <= 1.0) {
        valA = dot(texture(Sampler0, uvA).rgb, vec3(0.299, 0.587, 0.114));
    }

    float valB = 0.0;
    if (WheelTransition > 0.001) {
        float localU_B = u - (1.0 - WheelTransition) * slotDistance;
        float ruB = localU_B * gGoboCa - v * gGoboSa;
        float rvB = localU_B * gGoboSa + v * gGoboCa;
        vec2 uvB = vec2(ruB / radius * 0.5 + 0.5, 1.0 - (rvB / radius * 0.5 + 0.5));
        if (uvB.x >= 0.0 && uvB.x <= 1.0 && uvB.y >= 0.0 && uvB.y <= 1.0) {
            valB = dot(texture(Sampler2, uvB).rgb, vec3(0.299, 0.587, 0.114));
        }
    }

    return clamp(valA + valB, 0.0, 1.0) * animationMask(u, v, radius);
}

bool intersectBounds(vec3 ro, vec3 rd, out float tEnter, out float tExit) {
    float k = max(TanHalfAngle, 1.0e-4) * 1.05;
    float wS = max(WidthScale, 0.05);
    float hS = max(HeightScale, 0.05);

    float z0 = max(BaseRadius, 1.0e-3) / k;
    vec3 apex = BeamOrigin - gAxisDir * z0;
    float zMax = z0 + BeamLength;

    vec3 o = ro - apex;
    float ou = dot(o, gAxisU) / wS;
    float ov = dot(o, gAxisV) / hS;
    float ozc = dot(o, gAxisDir);

    float du = dot(rd, gAxisU) / wS;
    float dv = dot(rd, gAxisV) / hS;
    float dzc = dot(rd, gAxisDir);

    float ts0, ts1;
    if (abs(dzc) < 1.0e-6) {
        if (ozc < 0.0 || ozc > zMax) return false;
        ts0 = 0.0;
        ts1 = 1.0e6;
    } else {
        ts0 = -ozc / dzc;
        ts1 = (zMax - ozc) / dzc;
        if (ts0 > ts1) { float tmp = ts0; ts0 = ts1; ts1 = tmp; }
    }

    ts0 = max(ts0, 0.0);
    if (ts1 <= ts0) return false;

    if (ColorRamp > 0.5) {
        float R = max(BaseRadius, 1.0e-3);
        float q0 = ts0, q1 = ts1;
        if (abs(du) > 1.0e-7) {
            float a0 = (-R - ou) / du;
            float a1 = (R - ou) / du;
            q0 = max(q0, min(a0, a1));
            q1 = min(q1, max(a0, a1));
        } else if (abs(ou) > R) return false;

        if (abs(dv) > 1.0e-7) {
            float b0 = (-R - ov) / dv;
            float b1 = (R - ov) / dv;
            q0 = max(q0, min(b0, b1));
            q1 = min(q1, max(b0, b1));
        } else if (abs(ov) > R) return false;

        if (q1 <= q0) return false;
        tEnter = q0;
        tExit = q1;
        return true;
    }

    float a = du * du + dv * dv - k * k * dzc * dzc;
    float b = 2.0 * (ou * du + ov * dv - k * k * ozc * dzc);
    float c = ou * ou + ov * ov - k * k * ozc * ozc;

    float q0 = ts0, q1 = ts1;
    if (abs(a) > 1.0e-7) {
        float disc = b * b - 4.0 * a * c;
        if (disc < 0.0) {
            if (a > 0.0) return false;
        } else {
            float s = sqrt(disc);
            float r0 = (-b - s) / (2.0 * a);
            float r1 = (-b + s) / (2.0 * a);
            if (r0 > r1) { float tmp = r0; r0 = r1; r1 = tmp; }
            if (a > 0.0) {
                q0 = max(ts0, r0);
                q1 = min(ts1, r1);
            } else {
                float l1 = min(ts1, r0);
                float u0 = max(ts0, r1);
                if (l1 > ts0 && (!(ts1 > u0) || ts0 <= u0)) { q0 = ts0; q1 = l1; }
                else if (ts1 > u0) { q0 = u0; q1 = ts1; }
                else return false;
            }
        }
    } else if (abs(b) > 1.0e-7) {
        float r = -c / b;
        if (b > 0.0) q1 = min(ts1, r);
        else q0 = max(ts0, r);
    } else if (c > 0.0) return false;

    if (q1 <= q0) return false;
    tEnter = q0;
    tExit = q1;
    return true;
}

void main() {
    gAxisDir = normalize(BeamDir);
    gAxisU = normalize(AxisU);
    gAxisV = normalize(AxisV);

    float goboAngle = radians(GoboRotation);
    gGoboCa = cos(goboAngle);
    gGoboSa = sin(goboAngle);
    gAnimCa = cos(AnimAngle);
    gAnimSa = sin(AnimAngle);
    gFrameCr = cos(-FrameRotation);
    gFrameSr = sin(-FrameRotation);

    vec2 screenUV = gl_FragCoord.xy / ScreenSize;
    float sceneDepthSample = texture(Sampler1, screenUV).r;
    float sceneT = length(reconstructViewPos(screenUV, sceneDepthSample));
    vec3 rayDir = normalize(reconstructViewPos(screenUV, 1.0));

    float tEnter, tExit;
    if (!intersectBounds(vec3(0.0), rayDir, tEnter, tExit)) {
        discard;
    }

    tExit = min(tExit, sceneT - 0.02);
    if (tExit <= tEnter) {
        discard;
    }

    float marchLen = tExit - tEnter;
    float wScale = max(WidthScale, 0.05);
    float hScale = max(HeightScale, 0.05);
    float k = max(TanHalfAngle, 1.0e-5);
    float dRef = max(BeamLength * 0.35, 1.0);
    float g = clamp(Anisotropy, -0.9, 0.9);
    vec3 tint = (ColorWheelEnabled > 0.5 ? vec3(1.0) : BeamColor) * vertexColor.rgb;

    // Pre-cálculo lineal fuera del bucle (igual de ligero que V8)
    vec3 origRel = -BeamOrigin;
    float zBase = dot(origRel, gAxisDir);
    float zStep = dot(rayDir, gAxisDir);

    float uBase = dot(origRel, gAxisU) / wScale;
    float uStep = dot(rayDir, gAxisU) / wScale;

    float vBase = dot(origRel, gAxisV) / hScale;
    float vStep = dot(rayDir, gAxisV) / hScale;

    // 4 muestras estratificadas con Bayer 4x4 (0 ruido aleatorio, 0 stretch, 4 lecturas de textura total)
    const int SAMPLES = 4;
    float dt = marchLen / float(SAMPLES);
    float jitter = bayer4x4(gl_FragCoord.xy);

    vec3 scattered = vec3(0.0);

    for (int i = 0; i < SAMPLES; i++) {
        float t = tEnter + dt * (float(i) + jitter);
        float zDist = zBase + zStep * t;

        if (zDist < 0.0 || zDist > BeamLength) continue;

        float radius = max(BaseRadius, zDist * k);
        float u = uBase + uStep * t;
        float v = vBase + vStep * t;

        float radial01 = length(vec2(u, v)) / radius;
        float edgeU = 1.0;
        vec3 rampTint = vec3(1.0);

        if (ColorRamp > 0.5) {
            float u01 = abs(u) / radius;
            if (u01 > 1.0) continue;
            edgeU = 1.0 - smoothstep(0.96, 1.0, u01);
            radial01 = abs(v) / radius;
            rampTint = texture(Sampler5, vec2(clamp(0.5 + 0.5 * u / radius, 0.0, 1.0), 0.5)).rgb;
        }

        if (radial01 > 1.0) continue;

        float gobo = ColorRamp > 0.5 ? 1.0 : sampleGoboFast(u, v, radius);
        gobo *= shutterMask(u, v, radius, 0.035);
        if (gobo < 0.01) continue;

        float profile = exp(-radial01 * radial01 * 2.5) * (1.0 - smoothstep(0.75, 1.0, radial01));
        float dn = zDist / dRef;
        float falloff = 1.0 / (1.0 + dn * dn);
        float endFade = FadeLength > 0.0 ? (1.0 - smoothstep(BeamLength - FadeLength, BeamLength, zDist)) : 1.0;

        float depthFade = clamp((sceneT - t) * 2.0, 0.0, 1.0);
        float camFade = smoothstep(0.0, 0.8, t);

        vec3 pos = rayDir * t;
        vec3 dl = BeamOrigin - pos;
        vec3 toLight = dl / max(length(dl), 1.0e-4);
        float cosTheta = dot(-rayDir, toLight);
        float phase = 0.3 + henyeyGreenstein(cosTheta, g);

        vec3 wheelTint = colorWheelTint(u, v, radius);
        scattered += (profile * gobo * falloff * endFade * phase * depthFade * camFade)
                * (tint * rampTint * wheelTint * edgeU);
    }

    if (dot(scattered, vec3(1.0)) < 0.0005) {
        discard;
    }

    // Haze ambiental evaluado 1 sola vez en el centro del segmento (identico a V8)
    float haze = 1.0;
    if (DustAmount > 0.0) {
        float tMid = 0.5 * (tEnter + tExit);
        float zMid = clamp(zBase + zStep * tMid, 0.0, BeamLength);
        float uMid = uBase + uStep * tMid;
        float vMid = vBase + vStep * tMid;
        vec3 wpos = BeamOriginW + zMid * BeamDirW + (uMid * wScale) * AxisUW + (vMid * hScale) * AxisVW;
        haze = sampleAmbientHaze(wpos);
    }

    vec3 accum = scattered * (dt * Density * 2.5 * haze * Intensity * Brightness * MaxAlpha * 80.0);
    accum *= mix(1.0, 0.55, clamp(Ambient, 0.0, 1.0));

    float lum = max(accum.r, max(accum.g, accum.b));
    if (lum < 0.002) {
        discard;
    }

    vec3 mapped = accum * ((1.0 - exp(-lum * 1.4)) / lum);
    fragColor = vec4(max(mapped, 0.0), 1.0);
}
