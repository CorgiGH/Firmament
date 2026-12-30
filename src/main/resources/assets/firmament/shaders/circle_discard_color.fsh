#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) in float innerCutoutRadius;

layout(location = 0) out vec4 fragColor;

void main() {
	vec4 color = vertexColor;
	if (color.a == 0.0) {
		discard;
	}
	float d = length(texCoord0 - vec2(0.5));
	if (d > 0.5 || d < innerCutoutRadius)
	{
		discard;
	}
	fragColor = color;
}
