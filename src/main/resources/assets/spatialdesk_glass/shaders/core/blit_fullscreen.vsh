#version 450
layout(location = 0) in vec3 Position;
layout(location = 0) out vec2 texCoord;
void main() {
    texCoord = Position.xy;
    vec2 ndc = Position.xy * 2.0 - 1.0;
    gl_Position = vec4(ndc, 0.0, 1.0);
}