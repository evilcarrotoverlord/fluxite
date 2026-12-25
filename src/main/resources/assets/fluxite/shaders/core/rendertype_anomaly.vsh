#version 150

in vec3 Position;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 surface;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    // rgb carries the object-space direction, so the pattern sticks to the mass; a picks the layer.
    surface = Color;
}
