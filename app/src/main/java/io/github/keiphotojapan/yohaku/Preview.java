package io.github.keiphotojapan.yohaku;

import android.graphics.*;
import android.view.View;

/** Coalesce intermediate slider positions, processing only the most recent pending edit. */
final class Preview {
    private final MainActivity host;
    private final View view;
    Bitmap result;
    private Edit pending,current;
    private boolean running;
    Preview(MainActivity host,View view){this.host=host;this.view=view;}
    void request(){
        if(!host.edit.extended()){
            current=pending=null;result=null;return;
        }
        if(current!=null&&current.same(host.edit))return;
        pending=current=new Edit(host.edit);
        pump();
    }
    private void pump(){
        if(running||pending==null||host.photo==null||host.isDestroyed())return;
        running=true;
        final Photo source=host.photo;
        final Edit job=pending;
        pending=null;
        host.worker.execute(()->{
            Bitmap b=null;
            try{
                int[] s=source.outputSize(job);
                float k=Math.min(1,1000f/Math.max(s[0],s[1]));
                int w=Math.max(1,Math.round(s[0]*k)), h=Math.max(1,Math.round(s[1]*k));
                b=Engine.allocate(w,h);
                Canvas c=new Canvas(b);
                c.drawColor(Borders.color(job));
                Rect area=Borders.area(w,h,job);
                source.drawInner(c,new RectF(area),job,false);
                Engine.finish(b,job,area);
                Borders.draw(c,w,h,job,source.meta);
            }catch(RuntimeException|OutOfMemoryError ignored){b=null;}
            final Bitmap prepared=b;
            host.runOnUiThread(()->{
                running=false;
                if(!view.isAttachedToWindow() || host.photo!=source)return;
                if(current!=null){result=prepared;view.invalidate();}
                pump();
            });
        });
    }
}
