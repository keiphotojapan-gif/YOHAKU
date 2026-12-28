package io.github.keiphotojapan.yohaku;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/** A full-frame working preview. A hold compares color; the crop tool owns pan and pinch. */
final class PhotoView extends View {
    private final MainActivity host;
    final Preview processed;
    private final RectF frame = new RectF();
    private final ScaleGestureDetector scale;
    private float lastX, lastY;
    private boolean multi, compare, cropping;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);

    PhotoView(MainActivity host) {
        super(host);
        this.host = host;
        processed=new Preview(host,this);
        setClickable(true);
        setContentDescription("写真を長押しして色の調整前と比較");
        scale = new ScaleGestureDetector(host, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                if (!cropping || frame.isEmpty()) return false;
                Edit s=host.edit;
                Photo p=host.photo;
                float[] before=p.crop(s);
                float u=Edit.bound((d.getFocusX()-frame.left)/frame.width(),0,1);
                float v=Edit.bound((d.getFocusY()-frame.top)/frame.height(),0,1);
                s.zoom=Edit.bound(s.zoom*d.getScaleFactor(),1,6);
                float[] after=p.crop(s);
                s.x=(before[0]+before[2]*u+after[2]*(.5f-u))/p.width(s);
                s.y=(before[1]+before[3]*v+after[3]*(.5f-v))/p.height(s);
                s.constrain(p.width(s),p.height(s));
                host.refresh();
                return true;
            }
        });
        scale.setQuickScaleEnabled(false);
    }
    void setCropMode(boolean crop) {
        cropping=crop;
        compare=false;
        setContentDescription(crop ? "ドラッグで移動、ピンチで拡大" : "写真を長押しして色の調整前と比較");
        invalidate();
    }
    void compare(boolean value) {
        compare=value;
        invalidate();
    }
    @Override protected void onDraw(Canvas canvas) {
        Photo photo=host.photo;
        if (photo==null) return;
        int[] size=photo.outputSize(host.edit);float[] c={0,0,size[0],size[1]};
        float k=Math.min(getWidth()/c[2],getHeight()/c[3]);
        float w=c[2]*k,h=c[3]*k;
        float left=(getWidth()-w)/2f,top=(getHeight()-h)/2f;
        frame.set(left,top,left+w,top+h);
        canvas.drawColor(0xff0e0e0f);
        canvas.drawRect(frame,white());
        if(!compare&&processed.result!=null)canvas.drawBitmap(processed.result,null,frame,new Paint(Paint.FILTER_BITMAP_FLAG));
        else photo.draw(canvas,frame,host.edit,compare);
        if (cropping && !compare) {
            ink.setColor(0x95ffffff);
            ink.setStrokeWidth(Math.max(1,host.dp(.65f)));
            for (int i=1;i<=2;i++) {
                canvas.drawLine(left+i*w/3,top,left+i*w/3,top+h,ink);
                canvas.drawLine(left,top+i*h/3,left+w,top+i*h/3,ink);
            }
            ink.setStyle(Paint.Style.STROKE);
            canvas.drawRect(frame,ink);
            ink.setColor(Color.WHITE);
            ink.setStrokeWidth(host.dp(2));
            float g=Math.min(host.dp(18),Math.min(w,h)/5);
            for (int i=0;i<4;i++) {
                int dx=i%2==0 ? 1 : -1,dy=i<2 ? 1 : -1;
                float x=dx==1 ? left+1 : left+w-1, y=dy==1 ? top+1 : top+h-1;
                canvas.drawLine(x,y,x+dx*g,y,ink);
                canvas.drawLine(x,y,x,y+dy*g,ink);
            }
        }
        if (compare) {
            ink.setStyle(Paint.Style.FILL);
            ink.setTextAlign(Paint.Align.CENTER);
            ink.setTextSize(host.dp(12));
            ink.setColor(0xbb111111);
            float cx=getWidth()/2f,cy=getHeight()-host.dp(24);
            canvas.drawRoundRect(cx-host.dp(44),cy-host.dp(14),cx+host.dp(44),cy+host.dp(14),host.dp(16),host.dp(16),ink);
            ink.setColor(Color.WHITE);
            canvas.drawText("色調整前",cx,cy+host.dp(4),ink);
        }
    }
    private Paint white(){
        ink.setStyle(Paint.Style.FILL);
        ink.setColor(Color.WHITE);
        return ink;
    }
    @Override public boolean onTouchEvent(MotionEvent ev) {
        if(host.busy || host.photo==null) return false;
        int a=ev.getActionMasked();
        if (!cropping) {
            if (a==MotionEvent.ACTION_DOWN) compare(true);
            if (a==MotionEvent.ACTION_UP || a==MotionEvent.ACTION_CANCEL) compare(false);
            return true;
        }
        if (a==MotionEvent.ACTION_DOWN) {
            host.begin();
            lastX=ev.getX(); lastY=ev.getY();
            multi=false;
        }
        if (ev.getPointerCount()>1) multi=true;
        scale.onTouchEvent(ev);
        if (a==MotionEvent.ACTION_MOVE && !multi && !frame.isEmpty()) {
            Edit s=host.edit;
            Photo p=host.photo;
            float[] c=p.crop(s);
            s.x-=(ev.getX()-lastX)*c[2]/frame.width()/p.width(s);
            s.y-=(ev.getY()-lastY)*c[3]/frame.height()/p.height(s);
            s.constrain(p.width(s),p.height(s));
            lastX=ev.getX(); lastY=ev.getY();
            host.refresh();
        }
        if (a==MotionEvent.ACTION_UP || a==MotionEvent.ACTION_CANCEL) host.commit();
        return true;
    }
}
