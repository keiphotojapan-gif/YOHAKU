package io.github.keiphotojapan.yohaku;

import android.graphics.Bitmap;
import android.graphics.Rect;

final class Engine {
    static { System.loadLibrary("yohaku"); }
    static Bitmap allocate(int w,int h) {return Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);}
    static native Bitmap develop(String file,boolean preview,int[] size,String[] meta,long limit);
    private static native boolean process(Bitmap b,int[] control,int x,int y,int w,int h);
    static void finish(Bitmap b,Edit state,Rect r) {
        if(state.extended() && !process(b,state.values,r.left,r.top,r.width(),r.height()))
            throw new IllegalStateException("Image processing failed");
    }
}
