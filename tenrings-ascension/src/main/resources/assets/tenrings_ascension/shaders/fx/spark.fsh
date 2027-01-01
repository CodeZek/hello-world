in vec2 uv;in float mixer;in float fade;uniform vec3 A,B;uniform float Alpha;out vec4 O;
void main(){float d=abs(uv.x);float e=exp(-d*d*5.)*smoothstep(1.,.5,abs(uv.y));vec3 c=mix(A,B,mixer);O=vec4((c*e+B*exp(-d*d*30.)*e*.8)*1.7*fade*Alpha,0.);}
