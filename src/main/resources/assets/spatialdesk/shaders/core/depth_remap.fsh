#version 450
layout(std140) uniform DepthMap { vec4 ScaleOffset; };
uniform sampler2D DepthSource;
layout(location=0) in vec2 texCoord;
void main(){
    vec2 halfPixel=0.5/vec2(textureSize(DepthSource,0));
    vec2 uv=clamp(texCoord*ScaleOffset.xy+ScaleOffset.zw,halfPixel,max(halfPixel,ScaleOffset.xy-halfPixel));
    gl_FragDepth=textureLod(DepthSource,uv,0.0).r;
}
