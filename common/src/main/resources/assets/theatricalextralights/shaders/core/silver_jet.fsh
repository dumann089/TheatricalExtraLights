#version 150

in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

const float TAU = 6.28318530718;

float hash(float n, float seed) {
    return fract(
        sin(n * 127.1 + seed * 311.7) * 43758.5453
    );
}

void main() {
    // The random seed is encoded in the integer part of U.
    // Vertex alpha is no longer used for random data.
    float seedIndex = floor(texCoord0.x * 0.5);
    float seed = seedIndex / 255.0;

    float localU = texCoord0.x - seedIndex * 2.0;

    vec2 p = vec2(
        localU,
        texCoord0.y
    ) * 2.0 - 1.0;

    float radius = length(p);

    float primaryRays = 0.0;
    float secondaryRays = 0.0;

    for (int i = 0; i < 20; i++) {
        float fi = float(i);

        float directionRandom = hash(
            fi * 13.1 + 1.0,
            seed
        );

        float lengthRandom = hash(
            fi * 7.7 + 2.4,
            seed
        );

        float strengthRandom = hash(
            fi * 9.3 + 4.1,
            seed
        );

        float widthRandom = hash(
            fi * 5.9 + 8.2,
            seed
        );

        float angle =
            TAU * (fi / 20.0)
            + (directionRandom - 0.5) * 0.32;

        bool majorRay = (i % 5) == 0;

        float rayLength = majorRay
            ? mix(0.72, 1.35, pow(lengthRandom, 0.62))
            : mix(0.34, 1.15, pow(lengthRandom, 0.68));

        float rayStrength = majorRay
            ? mix(0.78, 1.0, strengthRandom)
            : mix(0.48, 0.85, strengthRandom);

        float rayWidth = majorRay
            ? mix(0.010, 0.017, widthRandom)
            : mix(0.007, 0.013, widthRandom);

        vec2 direction = vec2(
            cos(angle),
            sin(angle)
        );

        float along = dot(p, direction);

        float side = abs(
            p.x * direction.y
            - p.y * direction.x
        );

        float aa = max(fwidth(side), 0.002);

        float line = 1.0 - smoothstep(
            rayWidth - aa,
            rayWidth + aa,
            side
        );

        float startMask = smoothstep(
            0.008,
            0.055,
            along
        );

        float endMask = 1.0 - smoothstep(
            rayLength - 0.045,
            rayLength + 0.025,
            along
        );

        float ray = line
            * startMask
            * endMask
            * rayStrength;

        primaryRays = max(primaryRays, ray);
    }

    for (int i = 0; i < 12; i++) {
        float fi = float(i);

        float angle = TAU * hash(
            fi * 17.3 + 21.0,
            seed
        );

        float rayLength = mix(
            0.25,
            0.95,
            hash(fi * 6.7 + 32.0, seed)
        );

        float rayWidth = mix(
            0.0045,
            0.008,
            hash(fi * 8.1 + 43.0, seed)
        );

        float rayStrength = mix(
            0.20,
            0.60,
            hash(fi * 11.7 + 54.0, seed)
        );

        vec2 direction = vec2(
            cos(angle),
            sin(angle)
        );

        float along = dot(p, direction);

        float side = abs(
            p.x * direction.y
            - p.y * direction.x
        );

        float aa = max(fwidth(side), 0.0018);

        float line = 1.0 - smoothstep(
            rayWidth - aa,
            rayWidth + aa,
            side
        );

        float startMask = smoothstep(
            0.025,
            0.075,
            along
        );

        float endMask = 1.0 - smoothstep(
            rayLength - 0.035,
            rayLength + 0.025,
            along
        );

        float ray = line
            * startMask
            * endMask
            * rayStrength;

        secondaryRays = max(
            secondaryRays,
            ray
        );
    }

    // The nucleus is independent of the random ray pattern.
    float radialAA = max(fwidth(radius), 0.003);

    float nucleus = 1.0 - smoothstep(
        0.055 - radialAA,
        0.055 + radialAA,
        radius
    );

    float centerGlow = exp(-radius * 35.0) * 0.13;
    float outerGlow = exp(-radius * 5.5) * 0.025;

    float rays = max(
        primaryRays,
        secondaryRays * 0.85
    );

    // Always use the actual shape alpha, never vertexColor.a.
    float alpha = clamp(
        max(
            nucleus,
            max(
                rays,
                max(centerGlow, outerGlow)
            )
        ),
        0.0,
        1.0
    );

    if (alpha < 0.002) {
        discard;
    }

    vec3 sparkColor = mix(
        vertexColor.rgb,
        vec3(1.0),
        clamp(nucleus + rays * 0.65, 0.0, 1.0)
    );

    float brightness =
        1.0
        + primaryRays * 0.65
        + secondaryRays * 0.40
        + nucleus * 3.5
        + centerGlow;

    fragColor = vec4(
        sparkColor * brightness,
        alpha
    );
}
