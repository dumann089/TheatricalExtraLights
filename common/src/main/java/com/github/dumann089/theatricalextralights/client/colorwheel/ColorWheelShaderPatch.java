package com.github.dumann089.theatricalextralights.client.colorwheel;

public final class ColorWheelShaderPatch {

    private static final String MARKER =
            "vec3 lightSpectrum = max(p4.rgb, vec3(0.0)) * max(goboColor, vec3(0.0));";

    private static final String REPLACEMENT = """
            vec4 colorWheel0 = texelFetch(GoboData, ivec2(13, projectorIndex), 0);
            vec4 colorWheel1 = texelFetch(GoboData, ivec2(14, projectorIndex), 0);
            vec4 colorWheel2 = texelFetch(GoboData, ivec2(15, projectorIndex), 0);

            vec3 colorWheelTint = vec3(1.0);

            if (colorWheel2.z > 0.5) {
                vec3 colorA = colorWheel0.rgb;
                vec3 colorB = vec3(colorWheel0.a, colorWheel1.r, colorWheel1.g);

                if (colorWheel2.w > 0.5) {
                    vec2 normalizedPosition = vec2(u, v) * inverseRadius;

                    float splitPosition = dot(
                            normalizedPosition,
                            colorWheel1.ba
                    ) - colorWheel2.x;

                    colorWheelTint = mix(
                            colorA,
                            colorB,
                            step(0.0, splitPosition)
                    );

                    float antiAlias = max(fwidth(splitPosition), 0.0001);

                    float seam = 1.0 - smoothstep(
                            colorWheel2.y,
                            colorWheel2.y + antiAlias,
                            abs(splitPosition)
                    );

                    // A thin dark line marks the physical separation between the filters.
                    colorWheelTint = mix(
                            colorWheelTint,
                            vec3(0.0),
                            seam
                    );
                } else {
                    colorWheelTint = colorA;
                }
            }

            vec3 lightSpectrum = max(p4.rgb, vec3(0.0))
                    * max(goboColor, vec3(0.0))
                    * colorWheelTint;
            """;

    private ColorWheelShaderPatch() {
    }

    public static String patchDirect(String source) {
        if (source == null || source.contains("colorWheelTint")) {
            return source;
        }

        if (!source.contains(MARKER)) {
            return source;
        }

        return source.replace(MARKER, REPLACEMENT);
    }
}