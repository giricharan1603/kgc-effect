package com.kgceffect.glass

/**
 * Original KGC Effect AGSL shader (written from scratch, no third-party glass library).
 *
 * Pipeline per pixel inside a rounded panel:
 *  1. Signed-distance field of the rounded rectangle gives depth-from-rim and a rim normal.
 *  2. Near the rim ("lens band") the sampling position is bent inward along the normal,
 *     so the wallpaper appears to curve like the edge of a thick glass slab.
 *  3. Optional chromatic dispersion samples R/G/B at slightly different bend strengths.
 *  4. Sharp and pre-blurred wallpaper are mixed by [blurMix], then tinted, then a
 *     readability scrim (from the contrast engine) is applied.
 *  5. Hairline rim highlight + soft directional specular glow.
 *
 * The backdrop is the wallpaper only (not other UI), sampled in "world pixels":
 * world = panelLocal + origin, where origin already includes wallpaper parallax.
 * Output is premultiplied alpha; the rounded edge is anti-aliased through the SDF.
 */
internal object GlassShaderSource {

    const val DISPERSION_GAIN = 0.12f

    val AGSL: String = """
uniform shader sharpTex;
uniform shader blurTex;
uniform float2 panelSize;
uniform float2 origin;
uniform float2 texScale;
uniform float radius;
uniform float lensWidth;
uniform float refraction;
uniform float dispersion;
uniform float blurMix;
uniform float4 tint;
uniform float4 scrim;
uniform float2 lightDir;
uniform float highlight;

float roundRectSdf(float2 p, float2 hs, float r) {
    float2 q = abs(p) - hs + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - r;
}

float3 backdropAt(float2 worldPos) {
    float3 sharpC = sharpTex.eval(worldPos * texScale.x).rgb;
    float3 blurC = blurTex.eval(worldPos * texScale.y).rgb;
    return mix(sharpC, blurC, blurMix);
}

half4 main(float2 fragCoord) {
    float2 hs = panelSize * 0.5;
    float2 p = fragCoord - hs;
    float d = roundRectSdf(p, hs, radius);
    float aa = clamp(0.5 - d, 0.0, 1.0);
    if (aa <= 0.0) {
        return half4(0.0);
    }

    float depth = max(-d, 0.0);

    float2 g = float2(
        roundRectSdf(p + float2(1.0, 0.0), hs, radius) - roundRectSdf(p - float2(1.0, 0.0), hs, radius),
        roundRectSdf(p + float2(0.0, 1.0), hs, radius) - roundRectSdf(p - float2(0.0, 1.0), hs, radius));
    float2 n = g / max(length(g), 0.0001);

    float t = clamp(1.0 - depth / lensWidth, 0.0, 1.0);
    float bend = t * t;
    float disp = bend * refraction * lensWidth * 0.9;

    float2 world = origin + fragCoord;
    float2 off = -n * disp;

    float3 col;
    if (dispersion > 0.0) {
        float k = dispersion * ${DISPERSION_GAIN};
        float cr = backdropAt(world + off * (1.0 - k)).r;
        float cg = backdropAt(world + off).g;
        float cb = backdropAt(world + off * (1.0 + k)).b;
        col = float3(cr, cg, cb);
    } else {
        col = backdropAt(world + off);
    }

    col = mix(col, tint.rgb, tint.a);
    col = mix(col, scrim.rgb, scrim.a);

    float2 L = normalize(lightDir);
    float facing = max(dot(n, L), 0.0);
    float opposite = max(dot(n, -L), 0.0);
    float hair = 1.0 - smoothstep(0.0, 1.6, depth);
    float glow = exp(-depth / max(lensWidth * 0.5, 1.0));
    float light = hair * (0.18 + 0.55 * facing + 0.12 * opposite) + glow * facing * 0.14;
    col += float3(light * highlight);

    col = clamp(col, 0.0, 1.0);
    return half4(half3(col * aa), half(aa));
}
""".trimIndent()
}
