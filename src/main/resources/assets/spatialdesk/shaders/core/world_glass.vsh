#version 450
layout(location=0) in vec3 Position;
layout(location=1) in vec2 UV0;
layout(std140) uniform WorldInfo {
    mat4 ViewProjection;
    vec4 Screen;
    vec4 PanelInfo;
};
layout(location=0) out vec2 panelUV;
void main() {
    gl_Position=ViewProjection*vec4(Position,1.0);
    panelUV=UV0;
}
