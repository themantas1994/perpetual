package game.perpetual.app.map

/** The programs for the graphics chip, in GLSL ES 3.00. Places are in tiles, with y going down as on the map. */
internal object Shaders {
    /** One triangle that covers the window. */
    const val GROUND_VERTEX = """#version 300 es
void main() {
    vec2 corner = vec2(gl_VertexID == 1 ? 3.0 : -1.0, gl_VertexID == 2 ? 3.0 : -1.0);
    gl_Position = vec4(corner, 0.0, 1.0);
}
"""

    /** The colour of the tile, then what is on it: pattern, site, flood, fire, crowd, brush. */
    const val GROUND_FRAGMENT = """#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
precision highp usampler2D;
uniform sampler2D uGround;
uniform usampler2D uOverlay;
uniform sampler2D uCrowd;
uniform sampler2D uStroke;
uniform sampler2D uAtlas;
uniform vec2 uCentre;
uniform vec2 uWindow;
uniform float uScale;
uniform int uSide;
uniform int uLevel;
uniform bool uShowCrowd;
uniform bool uShowStroke;
uniform bool uSafe;
out vec4 colour;

vec4 picture(int cell, vec2 inTile) {
    int size = ${AtlasLayout.CELL} >> uLevel;
    ivec2 corner = ivec2(cell % ${AtlasLayout.COLUMNS}, cell / ${AtlasLayout.COLUMNS}) * size;
    return texelFetch(uAtlas, corner + min(ivec2(inTile * float(size)), size - 1), uLevel);
}

// The atlas is stored with its colours already multiplied by their alpha
vec3 over(vec3 below, vec4 above) {
    return above.rgb + below * (1.0 - above.a);
}

void main() {
    vec2 fromMiddle = vec2(gl_FragCoord.x - uWindow.x * 0.5, uWindow.y * 0.5 - gl_FragCoord.y);
    vec2 place = uCentre + fromMiddle / uScale;
    ivec2 tile = ivec2(floor(place));
    if (tile.x < 0 || tile.y < 0 || tile.x >= uSide || tile.y >= uSide) discard;
    vec2 inTile = fract(place);

    // The colours come as 0xAARRGGBB numbers, which are the bytes blue, green, red, alpha
    vec3 c = texelFetch(uGround, tile, 0).bgr;
    // The colour-blind safe palette, as `safeColour` (spec 9.5)
    if (uSafe) c = clamp(c - 0.5 * (c.r - c.g), 0.0, 1.0);
    float near = smoothstep(16.0, 32.0, uScale);
    if (near > 0.0) {
        int cell = ${AtlasLayout.DETAIL};
        ivec2 corner = ivec2(cell % ${AtlasLayout.COLUMNS}, cell / ${AtlasLayout.COLUMNS}) * ${AtlasLayout.CELL};
        ivec2 dot = min(ivec2(inTile * ${AtlasLayout.DETAIL_SIZE}.0), ${AtlasLayout.DETAIL_SIZE - 1});
        c *= mix(1.0, texelFetch(uAtlas, corner + dot, 0).g * (255.0 / 128.0), near);
    }

    uint overlay = texelFetch(uOverlay, tile, 0).r;
    int site = int(overlay & 31u);
    if (site != 0) c = over(c, picture(site, inTile));
    if ((overlay & 32u) != 0u) c = over(c, picture(${AtlasLayout.FLOOD}, inTile));
    if ((overlay & 64u) != 0u) c = over(c, picture(${AtlasLayout.FIRE}, inTile));

    if (uShowCrowd) {
        vec2 crowd = texelFetch(uCrowd, tile, 0).rg * 255.0;
        if (crowd.g > 0.5) c = mix(c, vec3(1.0, 0.95, 0.75), min(0.3 + 0.05 * crowd.g, 0.7));
        if (crowd.r > 0.5) c = mix(c, vec3(0.72, 0.05, 0.45), min(0.5 + 0.05 * crowd.r, 0.95));
    }
    // Stripes, so that the brush shows on white ground too
    if (uShowStroke && texelFetch(uStroke, tile, 0).r > 0.0) {
        float stripe = step(0.5, fract((gl_FragCoord.x + gl_FragCoord.y) / 16.0));
        c = mix(c, vec3(stripe), 0.45);
    }
    colour = vec4(c, 1.0);
}
"""

    /** A square of one tile for each creature, somewhere between its old tile and its new one. */
    const val CROWD_VERTEX = """#version 300 es
precision highp float;
precision highp int;
layout(location = 0) in uvec4 aWay;
layout(location = 1) in uvec4 aLook;
uniform vec2 uCentre;
uniform vec2 uWindow;
uniform float uScale;
uniform float uBlend;
out vec2 vAtlas;
void main() {
    vec2 corner = vec2(gl_VertexID & 1, gl_VertexID >> 1);
    vec2 stand = (vec2(aLook.z & 15u, aLook.z >> 4u) / 15.0 - 0.5) * 0.5;
    vec2 place = mix(vec2(aWay.xy), vec2(aWay.zw), uBlend) + stand + corner;
    vec2 fromMiddle = (place - uCentre) * uScale / (uWindow * 0.5);
    gl_Position = vec4(fromMiddle.x, -fromMiddle.y, 0.0, 1.0);
    // A little inside the cell, so that no edge shows a line of the next picture
    vAtlas = (vec2(aLook.xy) + mix(vec2(0.002), vec2(0.998), corner)) / ${AtlasLayout.COLUMNS}.0;
}
"""

    const val CROWD_FRAGMENT = """#version 300 es
precision highp float;
precision highp sampler2D;
uniform sampler2D uAtlas;
uniform float uLevel;
in vec2 vAtlas;
out vec4 colour;
void main() {
    colour = textureLod(uAtlas, vAtlas, uLevel);
}
"""
}
