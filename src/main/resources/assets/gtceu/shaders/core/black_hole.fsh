#version 140

uniform vec2 u_resolution;
uniform float u_time;
uniform vec3 eye, target;
uniform sampler2D Sampler0;
out vec4 fragColor;

// Screen-space eclipse and tilted accretion belt; no raymarch or noise tables.
void main() {
    vec2 size = max(u_resolution, vec2(1.0));
    vec2 uv = gl_FragCoord.xy / size;
    vec2 p = (gl_FragCoord.xy - 0.5 * size) / size.y;
    vec3 axis = target - eye;
    float incline = clamp(axis.y / max(length(axis), 0.001), -1.0, 1.0);
    float angle = 0.32 + incline * 0.22;
    p = mat2(cos(angle), sin(angle), -sin(angle), cos(angle)) * p;
    float radial = length(p);
    vec3 sky = texture(Sampler0, clamp(uv + (uv - 0.5) * 0.012 / (0.04 + radial), 0.0, 1.0)).rgb;
    float rim = exp(-95.0 * abs(radial - 0.104));
    vec2 orbit = vec2(p.x, p.y * 4.5);
    float radius = length(orbit);
    float belt = smoothstep(0.10, 0.14, radius) * (1.0 - smoothstep(0.18, 0.32, radius));
    float pulse = 0.78 + 0.22 * sin(radius * 180.0 + orbit.x * 8.0 - u_time * 1.8);
    vec3 color = sky * smoothstep(0.096, 0.104, radial) + rim * vec3(0.88, 0.48, 0.18);
    color += belt * pulse * vec3(1.0, 0.64, 0.30) * smoothstep(-0.01, 0.01, max(radial - 0.10, -p.y));
    fragColor = vec4(color, 1.0);
}
