// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.edge

import org.intellij.lang.annotations.Language

@Language("AGSL")
internal const val EDGE_LENS_SHADER = """
uniform shader host;
uniform float2 size;
uniform float4 radii;
uniform float edgeWidth;
uniform float3 refraction;

struct Border {
    float depth;
    float2 outward;
};

Border nearer(Border one, Border other) {
    if (one.depth < other.depth) return one;
    return other;
}

Border nearerArc(Border border, float2 fromCorner, float2 outward, float radius) {
    float2 toCenter = radius - fromCorner;
    if (min(toCenter.x, toCenter.y) <= 0.0) return border;

    float distance = length(toCenter);
    return nearer(border, Border(radius - distance, outward * toCenter / distance));
}

Border borderNearestTo(float2 position) {
    float2 fromEnd = size - position;
    Border border = Border(position.x, float2(-1.0, 0.0));
    border = nearer(border, Border(position.y, float2(0.0, -1.0)));
    border = nearer(border, Border(fromEnd.x, float2(1.0, 0.0)));
    border = nearer(border, Border(fromEnd.y, float2(0.0, 1.0)));
    border = nearerArc(border, position, float2(-1.0, -1.0), radii.x);
    border = nearerArc(border, float2(fromEnd.x, position.y), float2(1.0, -1.0), radii.y);
    border = nearerArc(border, fromEnd, float2(1.0, 1.0), radii.z);
    return nearerArc(border, float2(position.x, fromEnd.y), float2(-1.0, 1.0), radii.w);
}

half4 main(float2 position) {
    Border border = borderNearestTo(position);
    float bend = 1.0 - clamp(border.depth / edgeWidth, 0.0, 1.0);
    if (bend <= 0.0) return half4(0.0);

    float2 inward = -border.outward * bend * bend;
    half4 refracted = host.eval(position + inward * refraction.g);
    if (refraction.r < refraction.b) {
        half4 red = host.eval(position + inward * refraction.r);
        half4 blue = host.eval(position + inward * refraction.b);
        refracted = half4(red.r, refracted.g, blue.b, max(refracted.a, max(red.a, blue.a)));
    }
    return refracted * smoothstep(0.0, 1.0, bend);
}
"""
