#include <jni.h>
#include <android/bitmap.h>
#include <libraw/libraw.h>
#include <algorithm>
#include <cstdint>
#include <cstring>
#include <memory>

// Decode the CFA itself. The embedded JPEG thumbnail is never used as a working image.
extern "C" JNIEXPORT jobject JNICALL
Java_io_github_keiphotojapan_yohaku_Engine_develop(JNIEnv *env, jclass cls, jstring filename,
        jboolean small, jintArray size, jobjectArray meta, jlong limit) {
    try {
        auto ptr=std::make_unique<LibRaw>();
        LibRaw& raw=*ptr;
        auto& data=raw.imgdata;
        data.rawparams.max_raw_memory_mb=600;
        data.params.use_camera_wb=1;
        data.params.output_color=1;
        data.params.output_bps=8;
        data.params.half_size=small;
        data.params.user_qual=small ? 0 : 3;
        const char *file=env->GetStringUTFChars(filename,nullptr);
        if(!file) return nullptr;
        int status=raw.open_file(file);
        env->ReleaseStringUTFChars(filename,file);
        if(status) return nullptr;
        auto& s=data.sizes;
        if(!s.width || !s.height || (uint64_t)s.raw_width*s.raw_height>90000000ULL) return nullptr;
        jint wh[]={s.width,s.height};
        if(s.flip&4) std::swap(wh[0],wh[1]);
        const bool reduced=(uint64_t)s.width*s.height>(uint64_t)limit;
        data.params.half_size=small||reduced;
        if(raw.unpack() || raw.dcraw_process()) return nullptr;
        int w,h,colors,bits;
        raw.get_mem_image_format(&w,&h,&colors,&bits);
        if(w<=0||h<=0||bits!=8||colors!=3||int64_t(w)*h>42000000LL) return nullptr;
        if(reduced || !small){wh[0]=w;wh[1]=h;}
        env->SetIntArrayRegion(size,0,2,wh);
        auto set=[&](int k,const char* str){
            char temp[128]={};
            for(int i=0;i<127&&str[i];i++) temp[i]=(str[i]>=32&&str[i]<=126)?str[i]:' ';
            env->SetObjectArrayElement(meta,k,env->NewStringUTF(temp));
        };
        set(0,data.idata.model);set(1,data.lens.Lens);
        char line[100]={};
        if(data.other.shutter>0 && data.other.aperture>0){
            char speed[24];
            if(data.other.shutter<=.5) snprintf(speed,sizeof(speed),"1/%.0fs",1/data.other.shutter);
            else snprintf(speed,sizeof(speed),"%.2fs",data.other.shutter);
            snprintf(line,sizeof(line),"%.0fmm  f/%.1f  %s  ISO %.0f",data.other.focal_len,data.other.aperture,speed,data.other.iso_speed);
        }
        set(2,line);
        auto alloc=env->GetStaticMethodID(cls,"allocate","(II)Landroid/graphics/Bitmap;");
        if(!alloc) return nullptr;
        auto bm=env->CallStaticObjectMethod(cls,alloc,w,h);
        if(!bm||env->ExceptionCheck()) return nullptr;
        AndroidBitmapInfo info{};
        void* pixels=nullptr;
        if(AndroidBitmap_getInfo(env,bm,&info)||info.format!=ANDROID_BITMAP_FORMAT_RGBA_8888||
           AndroidBitmap_lockPixels(env,bm,&pixels))return nullptr;
        int err=-1;
        try {
            err=raw.copy_mem_image(pixels,info.stride,0);
            if(!err) for(int y=0;y<h;y++){
                uint8_t* row=(uint8_t*)pixels+y*info.stride;
                for(int x=w-1;x>=0;x--){
                    uint8_t r=row[x*3],g=row[x*3+1],b=row[x*3+2];
                    row[4*x]=r;row[4*x+1]=g;row[4*x+2]=b;row[4*x+3]=255;
                }
            }
        } catch(...){err=-1;}
        AndroidBitmap_unlockPixels(env,bm);
        return err ? nullptr:bm;
    } catch(...){return nullptr;}
}
