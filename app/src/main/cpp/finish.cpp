#include <jni.h>
#include <android/bitmap.h>
#include <algorithm>
#include <cmath>
#include <vector>
#include <cstdint>
#include <cstring>

namespace {
float sat(float x){return std::clamp(x,0.f,1.f);}
float lerp(float a,float b,float t){return a+(b-a)*t;}
struct RGB {
    float r,g,b;
    RGB operator+(RGB v)const{return {r+v.r,g+v.g,b+v.b};}
    RGB operator-(RGB v)const{return {r-v.r,g-v.g,b-v.b};}
    RGB operator*(float s)const{return {r*s,g*s,b*s};}
    float lum()const{return .2126f*r+.7152f*g+.0722f*b;}
};
RGB grey(float v){return {v,v,v};}
RGB read(const uint8_t *p){return RGB{float(p[0]),float(p[1]),float(p[2])}*(1.f/255);}
float curve(const float *a,float t){
    float v[5]={0,a[0],a[1],a[2],0};
    float u=4*sat(t);int i=std::min(3,int(u));float k=u-i;
    return .23f*lerp(v[i],v[i+1],k*k*(3-2*k));
}
float noise(int x,int y){
    uint32_t n=uint32_t(x)*1664525u+uint32_t(y)*1013904223u;
    n^=n>>13;n*=2246822519u;n^=n>>16;
    return (n&65535)/65535.f-.5f;
}
RGB hue(float t){
    t-=std::floor(t);
    return {sat(std::abs(6*t-3)-1),sat(2-std::abs(6*t-2)),sat(2-std::abs(6*t-4))};
}
RGB mix(RGB c,const float *v) {
    float hi=std::max({c.r,c.g,c.b}),lo=std::min({c.r,c.g,c.b}),d=hi-lo;
    if(d<.0001f)return c;
    float h=60*(hi==c.r?(c.g-c.b)/d:hi==c.g?2+(c.b-c.r)/d:4+(c.r-c.g)/d);
    if(h<0)h+=360;
    const float wheel[]={0,30,60,120,180,230,275,320,360};
    int i=0;while(i<7 && h>wheel[i+1])++i;
    float t=(h-wheel[i])/(wheel[i+1]-wheel[i]);
    auto par=[&](int k){return lerp(v[i*3+k],v[((i+1)%8)*3+k],t);};
    RGB translated=grey(lo)+hue(h/360+par(0)/12)*d;
    return grey(c.lum()+d*par(2)*.45f)+(translated-grey(translated.lum()))*(1+par(1));
}

void processImage(uint8_t *data,int stride,int w,int h,const float *a){
    auto any=[&](int lo,int hi){for(int i=lo;i<=hi;i++)if(a[i])return true;return false;};
    bool geom=any(19,23),detail=any(11,12)||any(16,18),mixer=any(33,56),grade=any(27,32),channels=any(57,65);
    std::vector<uint8_t> copy;
    if(geom||detail){
        copy.resize(size_t(w)*h*4);
        for(int y=0;y<h;y++)std::memcpy(copy.data()+size_t(y)*w*4,data+y*stride,w*4);
    }
    auto pixel=[&](int x,int y){
        return read(copy.data()+4*(size_t(std::clamp(y,0,h-1))*w+std::clamp(x,0,w-1)));
    };
    auto sample=[&](float x,float y){
        int i=std::floor(x),j=std::floor(y);float dx=x-i,dy=y-j;
        return (pixel(i,j)*(1-dx)+pixel(i+1,j)*dx)*(1-dy)+(pixel(i,j+1)*(1-dx)+pixel(i+1,j+1)*dx)*dy;
    };
    float theta=-a[21]*.26179939f,cs=cosf(theta),sn=sinf(theta);
    float shrink=1/(cs+fabsf(sn)*std::max(float(w)/h,float(h)/w));
    RGB tones[3];
    for(int i=0;i<3;i++){RGB t=hue(a[27+i*2]);tones[i]=(t-grey(t.lum()))*(.32f*a[28+i*2]);}
    float tone[1024];
    for(int i=0;i<1024;i++){
        float l=i/1023.f,d=1-l;
        tone[i]=.85f*(a[6]*l*l*d+a[7]*l*d*d)+.23f*(a[8]*l*l*l+a[9]*d*d*d)+curve(a+24,l);
    }
    int unit=std::max(1,std::min(w,h)/850);
    int grain=std::max(1,int(unit*(1.6f+1.2f*a[69])));
    for(int y=0;y<h;y++)for(int x=0;x<w;x++){
        auto p=data+y*stride+x*4;
        float u=(2*x+1.f)/w-1,v=(2*y+1.f)/h-1,dx=x+.5f-w*.5f,dy=y+.5f-h*.5f;
        float px=x,py=y;
        RGB c=read(p);
        if(geom){
            float radius=(u*u+v*v)*.5f;
            float z=shrink*(1+.24f*a[19]*(radius-.75f))/(1+.18f*(a[22]*v+a[23]*u)+.18f*(fabsf(a[22])+fabsf(a[23])));
            px=(cs*dx-sn*dy)*z+(w-1)*.5f;
            py=(cs*dy+sn*dx)*z+(h-1)*.5f;
            c=sample(px,py);
            if(a[20]){c.r=sample(px+u*unit*a[20]*2,py+v*unit*a[20]*2).r;c.b=sample(px-u*unit*a[20]*2,py-v*unit*a[20]*2).b;}
        }
        if(detail){
            int ix=roundf(px),iy=roundf(py);
            auto blur=[&](int step){return (pixel(ix-step,iy)+pixel(ix+step,iy)+pixel(ix,iy-step)+pixel(ix,iy+step))*.25f;};
            RGB near=blur(std::max(1,int(unit*(1+.8f*a[66])))),diff=c-near;
            float edge=diff.lum(),mask=sat(1-a[68]*2+fabsf(edge)*20);
            float smooth=sat(1-fabsf(edge)*6);
            c=c+grey(edge*(a[16]*(1.5f+a[67])*mask-a[17]*smooth));
            c=c-(diff-grey(edge))*(a[18]*smooth);
            if(a[11]) c=c+grey((c.lum()-blur(unit*3).lum())*.58f*a[11]);
            if(a[12]) c=c+grey((c.lum()-blur(unit*10).lum())*.60f*a[12]);
        }
        if(mixer)c=mix(c,a+33);
        float l=sat(c.lum());
        float chroma=std::max({c.r,c.g,c.b})-std::min({c.r,c.g,c.b});
        c=c+(c-grey(l))*(a[10]*(1-sat(chroma))+.24f*a[13]);
        c=c+grey(tone[int(l*1023)]+(l-.57f)*a[13]*.46f);
        if(channels)c=c+RGB{curve(a+57,c.r),curve(a+60,c.g),curve(a+63,c.b)};
        if(grade)c=c+tones[0]*sat(1-2*l)+tones[1]*(1-fabsf(2*l-1))+tones[2]*sat(2*l-1);
        if(a[14]){
            float r=u*u*(1+.5f*a[73])+v*v*(1-.5f*a[73]);
            float t=sat((r-.35f-.33f*a[71])/(1+.85f*a[72]));
            c=c*(1+a[14]*t*t*(3-2*t)*.86f);
        }
        if(a[74]||a[75]||a[76]){
            float ax=u-a[77],ay=v-a[78];
            float m=sat((.5f+.45f*a[79]-ax*ax-ay*ay)/(.38f+.35f*a[80]));
            c=c*exp2f(.5f*(a[74]*(1-v)+a[75]*(1+v))+a[76]*m);
        }
        if(a[15])c=c+grey(noise(x/grain,y/grain)*a[15]*(.16f+.06f*a[70])+noise(x,y)*a[15]*.05f);
        p[0]=uint8_t(255*sat(c.r)+.5f);p[1]=uint8_t(255*sat(c.g)+.5f);p[2]=uint8_t(255*sat(c.b)+.5f);
    }
}
}
extern "C" JNIEXPORT jboolean JNICALL
Java_io_github_keiphotojapan_yohaku_Engine_process(JNIEnv*env,jclass,jobject bm,jintArray args,jint x,jint y,jint w,jint h){
    AndroidBitmapInfo info{};void* data=nullptr;
    if(env->GetArrayLength(args)<81||AndroidBitmap_getInfo(env,bm,&info)||info.format!=ANDROID_BITMAP_FORMAT_RGBA_8888||
       x<0||y<0||w<=0||h<=0||x+w>int(info.width)||y+h>int(info.height))return false;
    jint v[81];env->GetIntArrayRegion(args,0,81,v);float a[81];
    for(int i=0;i<81;i++)a[i]=std::clamp(v[i]/100.f,-1.f,1.f);
    if(AndroidBitmap_lockPixels(env,bm,&data))return false;
    bool ok=true;
    try {processImage((uint8_t*)data+y*info.stride+x*4,info.stride,w,h,a);}
    catch(...){ok=false;}
    AndroidBitmap_unlockPixels(env,bm);
    return ok;
}
