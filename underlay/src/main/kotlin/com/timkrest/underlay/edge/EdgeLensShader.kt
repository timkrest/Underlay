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
uniform float refraction;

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
    float2 refracted = position - border.outward * refraction * bend * bend;
    return host.eval(refracted) * smoothstep(0.0, 1.0, bend);
}
"""
