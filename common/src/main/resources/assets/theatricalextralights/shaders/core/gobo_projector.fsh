#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform mat4 InvProjMat;

uniform vec3 LightPos;
uniform vec3 LightDir;
uniform vec3 AxisU;
uniform vec3 AxisV;

uniform vec3 OcclusionPos;
uniform vec3 OcclusionNormal;

uniform float TanHalfAngle;
uniform float BaseRadius;
uniform float MaxLen;
uniform float MaxGoboDist;
uniform float GoboCos;
uniform float GoboSin;
uniform float WheelTransition;
uniform float Intensity;
uniform float Focus;
uniform float GoboBrightness;
uniform float SurfaceTintStrength;

uniform vec3 LightColor;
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
uniform vec2 ScreenSize;
uniform float OcclusionEnabled;

uniform float ShutterEnabled;
uniform vec4 BladeA;
uniform vec4 BladeB;
uniform float FrameRotation;

uniform sampler2D Sampler3;
uniform float AnimEnabled;
uniform float AnimAngle;
uniform float AnimOffset;

uniform vec3 LightPosW;
uniform vec3 LightDirW;
uniform vec3 AxisUW;
uniform vec3 AxisVW;

uniform sampler2D Sampler4;
uniform sampler2D Sampler5;
uniform float ShadowEnabled;
uniform float ShadowStepLimit;
uniform vec3 VoxelOrigin;
uniform float VoxelCell;
uniform float VoxelSize;
uniform float OccCount;

uniform float SolidAny;
uniform vec3 SolidMin;
uniform vec3 SolidMax;

uniform vec3 OccMin0;
uniform vec3 OccMax0;
uniform vec3 OccMin1;
uniform vec3 OccMax1;
uniform vec3 OccMin2;
uniform vec3 OccMax2;
uniform vec3 OccMin3;
uniform vec3 OccMax3;
uniform vec3 OccMin4;
uniform vec3 OccMax4;
uniform vec3 OccMin5;
uniform vec3 OccMax5;
uniform vec3 OccMin6;
uniform vec3 OccMax6;
uniform vec3 OccMin7;
uniform vec3 OccMax7;

in vec4 VertexColor;
out vec4 fragColor;

// -----------------------------------------------------------------------------
// Utilidades de color
// -----------------------------------------------------------------------------

float luminance(vec3 color) {
    return dot(color, vec3(0.299, 0.587, 0.114));
}

vec3 colorWheelTint(float u, float v, float radius) {
    if (ColorWheelEnabled < 0.5) return vec3(1.0);
    float blendAmount = clamp(ColorWheelBlend, 0.0, 1.0);
    vec3 colorA = mix(max(ColorWheelColorA, vec3(0.0)),
            max(ColorWheelNextColorA, vec3(0.0)), blendAmount);
    if (ColorWheelSplit < 0.5) return colorA;
    vec3 colorB = mix(max(ColorWheelColorB, vec3(0.0)),
            max(ColorWheelNextColorB, vec3(0.0)), blendAmount);
    vec2 normal = ColorWheelNormal;
    float normalLength = length(normal);
    normal = normalLength > 1.0e-5 ? normal / normalLength : vec2(1.0, 0.0);
    vec2 aperturePosition = vec2(u, v) / max(radius, 1.0e-4);
    float signedDistance = dot(aperturePosition, normal) - ColorWheelOffset;
    float antialias = max(fwidth(signedDistance), 1.0e-4);
    float halfSeam = max(ColorWheelSeamWidth * 0.5, antialias);
    float sideBlend = smoothstep(-halfSeam, halfSeam, signedDistance);
    vec3 filteredColor = mix(colorA, colorB, sideBlend);
    float seam = 1.0 - smoothstep(halfSeam, halfSeam + antialias * 1.5,
            abs(signedDistance));
    return filteredColor * (1.0 - seam * 0.12);
}

vec3 sampleSceneColor() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    return max(texture(Sampler5, uv).rgb, vec3(0.0));
}

// SurfaceTintStrength afecta solo a la intensidad, nunca al tono RGB del gobo.
float calculateSurfaceTint(vec3 sceneColor) {
    float strength = clamp(SurfaceTintStrength, 0.0, 1.0);
    float surfaceLuminance = clamp(luminance(sceneColor), 0.0, 1.0);
    float response = mix(0.75, 1.25, surfaceLuminance);
    return mix(1.0, response, strength);
}

// -----------------------------------------------------------------------------
// Muestreo del gobo con alpha premultiplicado
// -----------------------------------------------------------------------------

vec4 toPremultiplied(vec4 color) {
    return vec4(color.rgb * color.a, color.a);
}

vec4 toStraightColor(vec4 color) {
    if (color.a <= 0.00001) {
        return vec4(0.0);
    }
    return vec4(color.rgb / color.a, color.a);
}

vec4 readPremultipliedTexel(sampler2D samp, ivec2 pixel, ivec2 dimensions) {
    ivec2 coord = clamp(pixel, ivec2(0), dimensions - ivec2(1));
    return toPremultiplied(texelFetch(samp, coord, 0));
}

vec4 sampleGoboLinear(sampler2D samp, vec2 uv) {
    ivec2 dimensions = textureSize(samp, 0);
    vec2 pixelPosition = uv * vec2(dimensions) - 0.5;
    ivec2 basePixel = ivec2(floor(pixelPosition));
    vec2 f = fract(pixelPosition);

    vec4 c00 = readPremultipliedTexel(samp, basePixel, dimensions);
    vec4 c10 = readPremultipliedTexel(samp, basePixel + ivec2(1, 0), dimensions);
    vec4 c01 = readPremultipliedTexel(samp, basePixel + ivec2(0, 1), dimensions);
    vec4 c11 = readPremultipliedTexel(samp, basePixel + ivec2(1, 1), dimensions);

    vec4 top = mix(c00, c10, f.x);
    vec4 bottom = mix(c01, c11, f.x);
    return toStraightColor(mix(top, bottom, f.y));
}

void accumulateGoboSample(inout vec4 accumulated, sampler2D samp, vec2 uv, float weight) {
    accumulated += toPremultiplied(sampleGoboLinear(samp, uv)) * weight;
}

// Filtro de 5 taps con alpha premultiplicado: evita halos con muchas menos
// lecturas que el filtro original de 13 taps.
vec4 sampleGoboBlur(sampler2D samp, vec2 uv, float blur) {
    if (blur <= 0.00001) {
        return sampleGoboLinear(samp, uv);
    }

    vec4 accumulated = vec4(0.0);
    accumulateGoboSample(accumulated, samp, uv,                    0.40);
    accumulateGoboSample(accumulated, samp, uv + vec2(blur, 0.0),  0.15);
    accumulateGoboSample(accumulated, samp, uv - vec2(blur, 0.0),  0.15);
    accumulateGoboSample(accumulated, samp, uv + vec2(0.0, blur),  0.15);
    accumulateGoboSample(accumulated, samp, uv - vec2(0.0, blur),  0.15);
    return toStraightColor(accumulated);
}

// -----------------------------------------------------------------------------
// Separación de la máscara y el color del gobo
// -----------------------------------------------------------------------------

float goboMask(vec4 sampleColor) {
    float maxChannel = max(sampleColor.r, max(sampleColor.g, sampleColor.b));
    return clamp(sampleColor.a * maxChannel, 0.0, 1.0);
}

vec3 goboChromaticColor(vec3 color) {
    float maxChannel = max(color.r, max(color.g, color.b));
    if (maxChannel <= 0.00001) {
        return vec3(0.0);
    }
    return color / maxChannel;
}

// -----------------------------------------------------------------------------
// Animación de la rueda de efectos
// -----------------------------------------------------------------------------

float animationMask(float u, float v, float radius) {
    if (AnimEnabled < 0.5) {
        return 1.0;
    }

    float ca = cos(AnimAngle);
    float sa = sin(AnimAngle);
    vec2 p = vec2(u, v) / max(radius, 0.0001);
    vec2 rotated = vec2(p.x * ca - p.y * sa, p.x * sa + p.y * ca);
    vec2 uv = fract(vec2(rotated.x * 0.5 + AnimOffset, rotated.y * 0.5));
    return clamp(luminance(texture(Sampler3, uv).rgb), 0.0, 1.0);
}

// -----------------------------------------------------------------------------
// Intersección de segmentos y cajas
// -----------------------------------------------------------------------------

bool segmentHitsBoxFast(vec3 origin, vec3 inverseDirection, vec3 bmin, vec3 bmax) {
    vec3 t0 = (bmin - origin) * inverseDirection;
    vec3 t1 = (bmax - origin) * inverseDirection;
    vec3 tmin = min(t0, t1);
    vec3 tmax = max(t0, t1);

    float tn = max(max(tmin.x, tmin.y), tmin.z);
    float tf = min(min(tmax.x, tmax.y), tmax.z);
    return tf >= max(tn, 0.0) && tn <= 1.0;
}

// -----------------------------------------------------------------------------
// Consulta de la grilla de bloques
// -----------------------------------------------------------------------------

float voxelSolid(vec3 wp) {
    if (VoxelCell <= 0.00001 || VoxelSize <= 0.0) {
        return 0.0;
    }

    vec3 c = (wp - VoxelOrigin) / VoxelCell;
    if (c.x < 0.0 || c.y < 0.0 || c.z < 0.0 ||
        c.x >= VoxelSize || c.y >= VoxelSize || c.z >= VoxelSize) {
        return 0.0;
    }

    vec3 i = floor(c);
    vec2 uv = vec2(
        (i.x + 0.5) / VoxelSize,
        (i.z * VoxelSize + i.y + 0.5) / (VoxelSize * VoxelSize)
    );
    return texture(Sampler4, uv).r;
}

// -----------------------------------------------------------------------------
// Sombras
// -----------------------------------------------------------------------------

float shadowFactor(vec3 wp, vec3 lightW, float startOffset) {
    if (ShadowEnabled < 0.5) {
        return 1.0;
    }

    vec3 delta = lightW - wp;
    float lenSq = dot(delta, delta);
    if (lenSq < 0.5625) {
        return 1.0;
    }

    // Calcula una sola vez la dirección inversa y reutilízala en todas las AABB.
    // Así evitamos divisiones repetidas por cada volumen de oclusión.
    vec3 safeDelta = vec3(
        abs(delta.x) < 1.0e-6 ? 1.0e-6 : delta.x,
        abs(delta.y) < 1.0e-6 ? 1.0e-6 : delta.y,
        abs(delta.z) < 1.0e-6 ? 1.0e-6 : delta.z
    );
    vec3 invDelta = 1.0 / safeDelta;

    if (OccCount > 0.5 && segmentHitsBoxFast(wp, invDelta, OccMin0, OccMax0)) return 0.0;
    if (OccCount > 1.5 && segmentHitsBoxFast(wp, invDelta, OccMin1, OccMax1)) return 0.0;
    if (OccCount > 2.5 && segmentHitsBoxFast(wp, invDelta, OccMin2, OccMax2)) return 0.0;
    if (OccCount > 3.5 && segmentHitsBoxFast(wp, invDelta, OccMin3, OccMax3)) return 0.0;
    if (OccCount > 4.5 && segmentHitsBoxFast(wp, invDelta, OccMin4, OccMax4)) return 0.0;
    if (OccCount > 5.5 && segmentHitsBoxFast(wp, invDelta, OccMin5, OccMax5)) return 0.0;
    if (OccCount > 6.5 && segmentHitsBoxFast(wp, invDelta, OccMin6, OccMax6)) return 0.0;
    if (OccCount > 7.5 && segmentHitsBoxFast(wp, invDelta, OccMin7, OccMax7)) return 0.0;

    // Con shaderpack, Java limita este valor a 6 para reducir el coste por fragmento.
    float stepLimit = clamp(ShadowStepLimit, 0.0, 12.0);
    if (SolidAny < 0.5 || VoxelCell <= 0.00001 || stepLimit < 1.0) {
        return 1.0;
    }

    float len = sqrt(lenSq);
    vec3 dirL = delta / len;
    float start = min(startOffset, len * 0.5);
    float span = len - start - VoxelCell * 0.75;
    if (span <= 0.0) {
        return 1.0;
    }

    int steps = int(clamp(ceil(span / (VoxelCell * 0.9)), 2.0, stepLimit));
    float ds = span / float(steps);

    // Acota el raymarch al volumen sólido para saltarse pasos fuera de él.
    vec3 safeDir = vec3(
        abs(dirL.x) < 1.0e-6 ? 1.0e-6 : dirL.x,
        abs(dirL.y) < 1.0e-6 ? 1.0e-6 : dirL.y,
        abs(dirL.z) < 1.0e-6 ? 1.0e-6 : dirL.z
    );
    vec3 b0 = (SolidMin - 0.01 - wp) / safeDir;
    vec3 b1 = (SolidMax + 0.01 - wp) / safeDir;
    float sIn = max(max(min(b0.x, b1.x), min(b0.y, b1.y)), min(b0.z, b1.z));
    float sOut = min(min(max(b0.x, b1.x), max(b0.y, b1.y)), max(b0.z, b1.z));
    if (sOut < sIn) {
        return 1.0;
    }

    int i0 = max(0, int(floor((sIn - start) / ds - 0.5)));
    int i1 = min(steps - 1, int(ceil((sOut - start) / ds - 0.5)));

    for (int i = 0; i < 12; i++) {
        if (i >= steps || i + i0 > i1) {
            break;
        }
        vec3 p = wp + dirL * (start + ds * (float(i + i0) + 0.5));
        if (voxelSolid(p) > 0.5) {
            return 0.0;
        }
    }
    return 1.0;
}

// -----------------------------------------------------------------------------
// Shutters
// -----------------------------------------------------------------------------

float bladeMask(vec2 p, vec2 n, float insA, float insB, float soft) {
    if (insA <= 0.0005 && insB <= 0.0005) {
        return 1.0;
    }

    vec2 t = vec2(n.y, -n.x);
    const float R = 1.15;
    vec2 cornerA = n * (R - 2.0 * R * insA) - t * R;
    vec2 cornerB = n * (R - 2.0 * R * insB) + t * R;
    vec2 edge = cornerB - cornerA;
    float edgeLength = length(edge);
    if (edgeLength <= 0.00001) {
        return 1.0;
    }

    vec2 m = normalize(vec2(edge.y, -edge.x));
    if (dot(m, n) < 0.0) {
        m = -m;
    }
    float sd = dot(p - cornerA, m);
    return 1.0 - smoothstep(-soft, soft, sd);
}

float shutterMask(float u, float v, float radius, float soft) {
    if (ShutterEnabled < 0.5) {
        return 1.0;
    }

    vec2 p = vec2(u, v) / max(radius, 0.0001);
    float cr = cos(-FrameRotation);
    float sr = sin(-FrameRotation);
    vec2 q = vec2(p.x * cr - p.y * sr, p.x * sr + p.y * cr);

    float m = 1.0;
    m *= bladeMask(q, vec2(0.0, 1.0), BladeA.x, BladeB.x, soft);
    m *= bladeMask(q, vec2(1.0, 0.0), BladeA.y, BladeB.y, soft);
    m *= bladeMask(q, vec2(0.0, -1.0), BladeA.z, BladeB.z, soft);
    m *= bladeMask(q, vec2(-1.0, 0.0), BladeA.w, BladeB.w, soft);
    return m;
}

// -----------------------------------------------------------------------------
// Reconstrucción de posición desde profundidad
// -----------------------------------------------------------------------------

vec3 reconstructViewPos(vec2 uv, float depth) {
    vec4 clip = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = InvProjMat * clip;
    return view.xyz / max(view.w, 0.000001);
}

// -----------------------------------------------------------------------------
// Atenuación por distancia
// -----------------------------------------------------------------------------

float calculateDistanceFade(float distance, float maxDistance) {
    if (maxDistance <= 0.0001) {
        return 0.0;
    }

    float fadeStart = maxDistance * 0.30;
    float rangeFade = 1.0 - smoothstep(fadeStart, maxDistance, distance);
    float physicalFalloff = 1.0 / (1.0 + distance * distance * 0.0015);
    return clamp(rangeFade * physicalFalloff, 0.0, 1.0);
}

// -----------------------------------------------------------------------------
// Shader principal
// -----------------------------------------------------------------------------

void main() {
    vec2 screenUV = gl_FragCoord.xy / ScreenSize;
    float depth = texture(Sampler1, screenUV).r;
    if (depth >= 0.99999) {
        discard;
    }

    vec3 surfacePos = reconstructViewPos(screenUV, depth);
    vec3 toSurface = surfacePos - LightPos;
    vec3 dir = LightDir;
    float zDist = dot(toSurface, dir);
    float maxDist = min(MaxLen, MaxGoboDist);

    if (maxDist <= 0.0001 || zDist <= 0.0 || zDist >= maxDist) {
        discard;
    }

    if (OcclusionEnabled > 0.5) {
        float surfaceDistance = length(toSurface);
        if (surfaceDistance > 0.0001) {
            vec3 surfaceRayDir = toSurface / surfaceDistance;
            float denominator = dot(surfaceRayDir, OcclusionNormal);
            if (abs(denominator) > 0.00001) {
                float hitT = dot(OcclusionPos - LightPos, OcclusionNormal) / denominator;
                float occlusionBias = max(0.08, surfaceDistance * 0.03);
                if (hitT > 0.001 && hitT < surfaceDistance - occlusionBias) {
                    discard;
                }
            }
        }
    }

    vec3 uAxis = AxisU;
    vec3 vAxis = AxisV;
    float u = dot(toSurface, uAxis);
    float v = dot(toSurface, vAxis);

    float ca = GoboCos;
    float sa = GoboSin;
    float radius = max(BaseRadius + zDist * max(TanHalfAngle, 0.0001), 0.0001);
    float slotDistance = radius * 2.0;

    float localU_A = u + WheelTransition * slotDistance;
    float ruA = localU_A * ca - v * sa;
    float rvA = localU_A * sa + v * ca;
    vec2 goboUVA = vec2(ruA / radius * 0.5 + 0.5, 1.0 - (rvA / radius * 0.5 + 0.5));

    float localU_B = u - (1.0 - WheelTransition) * slotDistance;
    float ruB = localU_B * ca - v * sa;
    float rvB = localU_B * sa + v * ca;
    vec2 goboUVB = vec2(ruB / radius * 0.5 + 0.5, 1.0 - (rvB / radius * 0.5 + 0.5));

    float radial = length(vec2(u, v)) / radius;
    if (radial >= 1.0) {
        discard;
    }

    float focusNorm = clamp(Focus, 0.0, 1.0);
    float blurAmount = focusNorm * focusNorm * 0.045;

    float goboAlphaA = 0.0;
    float goboAlphaB = 0.0;
    vec3 goboColorA = vec3(0.0);
    vec3 goboColorB = vec3(0.0);

    // En los extremos de la transición solo uno de los gobos está dentro del haz.
    // Evitar el segundo muestreo ahorra hasta la mitad de las lecturas de gobo en reposo.
    if (WheelTransition < 0.001) {
        if (goboUVA.x >= 0.0 && goboUVA.x <= 1.0 && goboUVA.y >= 0.0 && goboUVA.y <= 1.0) {
            vec4 sampleA = sampleGoboBlur(Sampler0, goboUVA, blurAmount);
            goboAlphaA = goboMask(sampleA);
            goboColorA = goboChromaticColor(sampleA.rgb);
        }
    } else if (WheelTransition > 0.999) {
        if (goboUVB.x >= 0.0 && goboUVB.x <= 1.0 && goboUVB.y >= 0.0 && goboUVB.y <= 1.0) {
            vec4 sampleB = sampleGoboBlur(Sampler2, goboUVB, blurAmount);
            goboAlphaB = goboMask(sampleB);
            goboColorB = goboChromaticColor(sampleB.rgb);
        }
    } else {
        if (goboUVA.x >= 0.0 && goboUVA.x <= 1.0 && goboUVA.y >= 0.0 && goboUVA.y <= 1.0) {
            vec4 sampleA = sampleGoboBlur(Sampler0, goboUVA, blurAmount);
            goboAlphaA = goboMask(sampleA);
            goboColorA = goboChromaticColor(sampleA.rgb);
        }
        if (goboUVB.x >= 0.0 && goboUVB.x <= 1.0 && goboUVB.y >= 0.0 && goboUVB.y <= 1.0) {
            vec4 sampleB = sampleGoboBlur(Sampler2, goboUVB, blurAmount);
            goboAlphaB = goboMask(sampleB);
            goboColorB = goboChromaticColor(sampleB.rgb);
        }
    }

    float goboAlpha = goboAlphaA + goboAlphaB;
    if (goboAlpha <= 0.001) {
        discard;
    }

    vec3 goboColor = (goboColorA * goboAlphaA + goboColorB * goboAlphaB) / goboAlpha;
    float shutterSoft = 0.012 + focusNorm * 0.06;
    goboAlpha *= shutterMask(u, v, radius, shutterSoft);
    goboAlpha *= animationMask(u, v, radius);

    vec3 wposS = LightPosW + zDist * LightDirW + u * AxisUW + v * AxisVW;
    goboAlpha *= shadowFactor(wposS, LightPosW, VoxelCell * 1.05);
    if (goboAlpha <= 0.001) {
        discard;
    }

    float edgeStart = mix(0.88, 0.72, focusNorm);
    float edgeFade = 1.0 - smoothstep(edgeStart, 1.0, radial);
    float distanceFade = calculateDistanceFade(zDist, maxDist);
    if (distanceFade <= 0.001) {
        discard;
    }

    // No se lee Sampler5 si el tintado está desactivado.
    float surfaceFactor = 1.0;
    if (SurfaceTintStrength > 0.001) {
        surfaceFactor = calculateSurfaceTint(sampleSceneColor());
    }

    float finalFactor = clamp(
        goboAlpha * edgeFade * Intensity * GoboBrightness * VertexColor.a *
        distanceFade * surfaceFactor,
        0.0,
        1.0
    );

    if (finalFactor <= 0.001) {
        discard;
    }

    vec3 finalColor = LightColor * goboColor * colorWheelTint(u, v, radius);
    // ADITIVE_TRANSPARENCY usa SRC_ALPHA, ONE; no premultiplicar RGB por alpha.
    fragColor = vec4(finalColor, finalFactor);
}
