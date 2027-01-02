in vec3 wp;in vec3 nn;in vec2 uv;in vec3 lp;
uniform int Mode;uniform vec3 A,B;uniform float Alpha,T,Pr,Seed,Day;uniform vec4 P;
out vec4 O;
const float TAU=6.2831853;
// alles in premultiplied alpha: alpha 0 = puur licht, alpha 1 = massief
vec4 add(vec3 c){return vec4(c*Alpha,0.);}
vec4 over(vec3 c,float a){a*=Alpha;return vec4(c*a,a);}
float line(float d,float w){return smoothstep(w,0.,abs(d));}
mat2 rot(float a){float c=cos(a),s=sin(a);return mat2(c,-s,s,c);}
float poly(vec2 p,float n,float r){float a=atan(p.x,p.y),s=TAU/n;return cos(floor(.5+a/s)*s-a)*length(p)-r;}
float glyph(vec2 p,float id){ // willekeurig zegelteken uit streepjes
 float d=9.;vec2 g=floor(p*3.);if(any(lessThan(p,vec2(0)))||any(greaterThan(p,vec2(1))))return 9.;
 vec2 f=fract(p*3.)-.5;if(h2(g+id*7.)>.45)d=min(d,abs(f.x)+step(.45,abs(f.y))*0.);if(h2(g+id*13.+3.)>.5)d=min(d,abs(f.y));return d;}
float circle(vec2 p){ // magische cirkel, straal 1
 float r=length(p),a=atan(p.y,p.x),s=0.;
 s+=line(r-.97,.012)+line(r-.90,.006)+line(r-.70,.008)+line(r-.36,.01)*.8;
 float aa=a+T*.006;float k=fract(aa/TAU*28.);float id=floor(aa/TAU*28.);
 s+=smoothstep(.16,.02,glyph(vec2(k*1.25-.12,(r-.73)/.15),id+Seed))*.9*step(.73,r)*step(r,.88);
 s+=line(poly(rot(T*.012)*p,3.,.35),.008)+line(poly(rot(T*.012+3.14159)*p,3.,.35),.008);
 s+=line(poly(rot(-T*.008)*p,5.,.28),.006)*.7;
 s+=step(.5,fract(a/TAU*60.-T*.01))*line(r-.935,.012)*.7;
 for(int i=0;i<10;i++){float q=float(i)*TAU/10.-T*.01;s+=line(length(p-vec2(cos(q),sin(q))*.7)-.055,.008);}
 return s;}
void shade(){
 vec3 V=normalize(-wp),n=normalize(nn);float fr=pow(1.-abs(dot(n,V)),2.);vec3 C=vec3(0);
 if(Mode==0){ // gesmeed metaal met gloeiende gravure; P.y = gloed
  if(dot(n,V)<0.)n=-n;vec3 R=reflect(-V,n);
  float sky=smoothstep(-.3,.9,R.y),spec=pow(max(0.,dot(R,normalize(vec3(.45,.8,.3)))),24.);
  float bands=.5+.5*sin(R.y*9.+R.x*5.);
  vec3 base=mix(vec3(.62,.40,.14),A*(.5+.5*B),A.b>A.g&&A.r>.2?.6:.22);
  C=base*(.18+.62*sky+.2*bands)*(.35+.65*Day)+spec*vec3(1.,.9,.7)*1.3;
  float u=uv.x*36.;float g=smoothstep(.16,.03,glyph(vec2(fract(u),fract(uv.y*2.)*1.4-.2),floor(u)+Seed));
  float run=.55+.45*sin(uv.x*TAU*3.-T*.25+Seed);
  C+=mix(A,B,run*.5)*(g*(.4+1.0*run)+fr*.5)*P.y;
  O=vec4(C*Alpha,Alpha);return;}
 if(Mode==1){ // energiestraal; P.x taps, P.y ruis, P.z snelheid
  float f=abs(dot(n,V));float s=fbm(vec3(lp.xz*2.2,uv.y*P.y-T*P.z));float s2=ridge(vec3(lp.x*3.,uv.y*P.y*1.7-T*P.z*1.6,lp.z*3.));
  float core=pow(f,1.6);float e=smoothstep(0.,.05,uv.y)*smoothstep(1.,.86,uv.y);
  C=A*(.35+1.3*s)*pow(f,.7)+mix(A,B,.8)*core*(1.+1.6*pow(s2,6.))+B*pow(f,7.)*2.2;O=add(C*e);return;}
 if(Mode==2){ // schokgolf op een schijf: uv.y = straal, Pr = front
  float r=uv.y;float n1=fbm(vec3(cos(uv.x*TAU)*3.,sin(uv.x*TAU)*3.,r*5.-T*.08+Seed));
  float d=r-Pr*(.94+.06*n1);float front=exp(-abs(d)*34.)*1.9;float tail=smoothstep(-.42,0.,d)*step(d,0.)*pow(n1,2.)*1.1;
  O=add((mix(A,B,front*.6)*front+A*tail)*(1.-Pr*.75)*smoothstep(1.,.93,r));return;}
 if(Mode==3){ // energieschild met zeshoeken
  vec2 q=uv*vec2(40.,20.);q.x+=step(1.,mod(q.y,2.))*.5;vec2 f=abs(fract(q)-.5);float hx=smoothstep(.40,.49,max(f.x,f.y));
  float w=ridge(lp*2.5+T*.02);O=add(A*(fr*1.5+.05)+mix(A,B,.5)*(hx*.28+pow(w,9.)*.7)*(.25+fr));return;}
 if(Mode==4){ // vuur
  vec3 q=vec3(lp.x*2.,lp.y*2.-T*.11,lp.z*2.)*(1.+P.x);float f=fbm(q+fbm(q*1.7+Seed)*1.1);
  float edge=abs(dot(n,V));float k=f*.9+edge*.65-P.y-Pr*1.1;float a=smoothstep(.25,.6,k);
  C=mix(vec3(.35,.03,.0),A,smoothstep(.3,.7,k));C=mix(C,B*1.5,smoothstep(.65,1.05,k));
  O=vec4(C*a*1.55*Alpha,a*.45*Alpha);return;}
 if(Mode==5){ // ijs/kristal: vlakken, kern en breuklijnen
  vec3 fn=normalize(cross(dFdx(wp),dFdy(wp)));float l=.5+.5*dot(fn,normalize(vec3(.4,.8,.3)));float f=pow(1.-abs(dot(fn,V)),2.5);
  float cr=pow(ridge(lp*3.+Seed),14.);l=l*l;C=mix(A*A*.16+vec3(.01,.03,.08),A*.85,l)*(.5+.5*Day)+B*(f*.75+cr*.55+pow(l,7.)*.7);
  float a=clamp(.72+f*.3,0.,1.);O=vec4(C*a*Alpha,a*Alpha);return;}
 if(Mode==6){ // rots met gloeiende aders (P.y)
  vec3 fn=normalize(cross(dFdx(wp),dFdy(wp)));float l=max(0.,dot(fn,normalize(vec3(.4,.8,.3))));
  float g=fbm(lp*3.5+Seed);vec3 base=mix(vec3(.20,.18,.17),vec3(.50,.45,.40),g)*mix(vec3(1.),A*1.3,.12);
  C=base*(1.+P.x)*(.24+.85*l)*(.3+.7*Day);float cr=pow(ridge(lp*1.9+Seed*3.),11.);C+=mix(A,B,cr)*cr*P.y*2.4;O=vec4(C*Alpha,Alpha);return;}
 if(Mode==7){ // lint of bliksem: uv.y dwars, uv.x lengte
  float d=abs(uv.y*2.-1.);float c=exp(-d*d*26.)*2.8,g=exp(-d*d*4.)*.55-.01;float w=.72+.55*fbm(vec3(uv.x*P.y,d*2.,T*P.z));
  O=add((B*c+A*max(g,0.))*w);return;}
 if(Mode==8){ // gloedpunt met zachte stralen
  vec2 q=uv*2.-1.;float r=length(q),a=atan(q.y,q.x);float g=max(0.,exp(-r*r*5.5)-.004);float ray=pow(.5+.5*sin(a*7.+Seed+T*.01)*sin(a*11.-T*.017),3.)*exp(-r*4.)*P.y;
  O=add((A*g+B*exp(-r*r*42.)*1.7+mix(A,B,.5)*ray)*smoothstep(1.,.7,r));return;}
 if(Mode==9){ // zwarte kern met fotonenring
  float f=abs(dot(n,V));float rim=smoothstep(.34,.0,f);O=vec4((mix(A,B,rim)*pow(rim,3.)*3.)*Alpha,Alpha);return;}
 if(Mode==10){ // accretieschijf
  float r=uv.y;float sw=uv.x*TAU+5./(r+.18)-T*.10/(r+.25);float s=fbm(vec3(cos(sw)*2.4,sin(sw)*2.4,r*9.));float st=fbm(vec3(cos(sw)*6.,sin(sw)*6.,r*26.+4.));
  float a=smoothstep(P.x,P.x+.07,r)*smoothstep(1.,.55,r);vec3 c=mix(A,B,smoothstep(.75,.25,r));
  O=vec4(c*a*(pow(s,1.5)*2.+pow(st,3.)*3.4)*(.9+.6*sin(uv.x*TAU+1.))*Alpha*(1.3-r),a*.45*Alpha);return;}
 if(Mode==11){ // magische cirkel, tekent zichzelf met Pr
  vec2 q=vec2(cos(uv.x*TAU),sin(uv.x*TAU))*uv.y;float s=circle(q);float sweep=smoothstep(0.,.08,Pr*1.1-fract(uv.x+.25)*.6-(1.-uv.y)*.4);
  O=add((mix(A,B,.35)*s*1.5+A*.07*smoothstep(1.,.4,uv.y))*sweep);return;}
 if(Mode==12){ // rook/wolk
  vec2 q=uv*2.-1.;float r=length(q);float f=fbm(vec3(q*1.7+Seed*3.1,T*.012+Seed));float a=smoothstep(.95,.15,r+(.5-f)*1.1)*(1.-Pr);
  float l=fbm(vec3(q*1.7+Seed*3.1+vec2(.12,-.18),T*.012+Seed));C=mix(A,B,clamp((f-l)*2.4+.35,0.,1.))*(.35+.65*Day);O=over(C,a*.8);return;}
 if(Mode==13){ // water
  float f=fbm(vec3(lp.x*5.,uv.y*6.-T*.11,Seed));float foam=smoothstep(.90,1.10,uv.y+f*.34-.10)+pow(ridge(vec3(lp.x*6.,uv.y*6.-T*.14,2.)),16.)*.55*uv.y;
  float fr2=pow(1.-abs(dot(n,V)),3.);C=mix(A*A*.10+vec3(0.,.02,.06),A*.62,uv.y*uv.y*.55+f*.35-.05)*(.45+.55*Day)+B*(foam*.85+fr2*.22);
  float a=clamp(.80+foam,0.,1.)*smoothstep(1.,.86,abs(lp.x))*smoothstep(0.,.06,uv.y);O=vec4(C*a*Alpha,a*Alpha);return;}
 if(Mode==14){ // schaduwkoepel van binnen en buiten
  float f=fbm(lp*2.2+vec3(0.,-T*.02,0.));float e=pow(ridge(lp*2.8+vec3(T*.012)),10.);float cut=smoothstep(Pr-.1,Pr,f);
  C=A*.035+A*e*1.4+B*smoothstep(.12,.0,abs(f-Pr))*step(.02,Pr)*2.;float a=.93*cut;O=vec4(C*max(a,smoothstep(.12,0.,abs(f-Pr))*step(.02,Pr))*Alpha,a*Alpha);return;}
 if(Mode==15){ // windsluier (trechter)
  float s=fbm(vec3(cos(uv.x*TAU+uv.y*7.-T*.22)*2.2,sin(uv.x*TAU+uv.y*7.-T*.22)*2.2,uv.y*4.-T*.05));
  float st=pow(ridge(vec3(cos(uv.x*TAU+uv.y*5.-T*.3)*3.,sin(uv.x*TAU+uv.y*5.-T*.3)*3.,uv.y*9.)),7.);
  float e=smoothstep(0.,.08,uv.y)*smoothstep(1.,.75,uv.y);float a=smoothstep(.42,.8,s)*.34*e;
  O=vec4((mix(A,B,.55)*a*(.5+.5*Day)+mix(A,B,.6)*st*e*.75+A*fr*.10*e)*Alpha,a*Alpha);return;}
 if(Mode==16){ // snede: halvemaan
  float d=abs(uv.y*2.-1.);float taper=sin(clamp(uv.x,0.,1.)*3.14159);float c=smoothstep(taper,taper*.2,d);float vis=smoothstep(0.,.25,Pr*1.3-uv.x)*smoothstep(-.9,0.,uv.x+.35-Pr*1.5+1.);
  O=vec4((mix(A,B,c)*c*2.6)*vis*Alpha,0.);return;}
 if(Mode==17){ // drakenhuid: schubben met vuur ertussen
  if(dot(n,V)<0.)n=-n;vec2 q=vec2(uv.x*16.,uv.y*9.);q.x+=step(1.,mod(q.y,2.))*.5;vec2 f=fract(q)-vec2(.5,.15);float d=length(f*vec2(1.,.85));
  float gap=smoothstep(.40,.60,d);float l=.5+.5*dot(n,normalize(vec3(.4,.8,.3)));float pulse=.65+.35*sin(T*.22+Seed*.9);
  vec3 lo=mix(vec3(.10,.02,.015),A*A*.10+.008,P.x),hi=mix(vec3(.50,.09,.03),A*.62+B*.05,P.x);
  vec3 sc=mix(lo,hi,l*l)*(1.25-d)+mix(vec3(1.,.55,.25),B,P.x)*pow(max(0.,dot(reflect(-V,n),normalize(vec3(.4,.8,.3)))),12.)*.5;
  C=mix(sc,mix(A,B,.45)*1.5,gap*pulse)+A*fr*.9;O=vec4(C*Alpha,Alpha);return;}
 if(Mode==18){ // poollicht: gordijnen van verticale stralen
  float a=uv.x*TAU;vec2 c=vec2(cos(a),sin(a));float w=fbm(vec3(c*2.2,T*.006+Seed));float ray=fbm(vec3(c*15.+w*3.,T*.016+Seed));
  float fold=pow(ridge(vec3(c*1.7+w*.5,T*.004+Seed*2.)),3.);float y=uv.y;float e=smoothstep(0.,.05+.10*ray,y-.10*w)*pow(1.-y,1.7);
  O=add(mix(A,B,smoothstep(.05,.75,y))*e*(.10+1.5*fold)*(.25+1.7*ray*ray));return;}
 if(Mode==19){ // corona rond een verduisterde zon; rand van de maan op straal .3
  vec2 q=uv*2.-1.;float r=length(q),a=atan(q.y,q.x);vec2 c=q/max(r,1e-3);float n1=fbm(vec3(c*2.6,r*1.3-T*.010)),n2=ridge(vec3(c*6.,r*1.6-T*.014+4.));
  float d=max(0.,r-.285);float long_=.55+1.1*pow(abs(cos(a*1.5+.6)),3.);
  float s=exp(-d*26.)*2.6+exp(-d*(9.-4.5*long_))*(.25+1.1*pow(n1,2.)+.9*pow(n2,6.))*long_;
  O=add(mix(B,A,smoothstep(0.,.35,d))*s*Pr*smoothstep(1.,.55,r)*smoothstep(.25,.285,r));return;}
 if(Mode==20){ // vuurtrechter: spiralende vlammen met donkere gaten; P.y = openheid
  float w=uv.x*TAU;float s=fbm(vec3(cos(w+uv.y*8.-T*.20)*2.3,sin(w+uv.y*8.-T*.20)*2.3,uv.y*9.-T*.09+Seed));
  float st=ridge(vec3(cos(w+uv.y*6.-T*.28)*2.6,sin(w+uv.y*6.-T*.28)*2.6,uv.y*11.-T*.05+Seed));
  float k=s*.95+pow(st,3.)*.55-P.y-Pr*1.1;float e=smoothstep(0.,.03,uv.y)*smoothstep(1.,.80,uv.y+s*.1);float a=smoothstep(.34,.56,k)*e;
  C=mix(vec3(.22,.012,.0),A*.85,smoothstep(.40,.66,k));C=mix(C,B*1.25,smoothstep(.74,1.02,k));
  O=vec4(C*a*.9*Alpha,a*.62*Alpha);return;}
 O=add(A);}
void main(){shade();if(any(isnan(O))||any(isinf(O)))O=vec4(0);O=vec4(min(O.rgb,vec3(6.)),clamp(O.a,0.,1.));}
