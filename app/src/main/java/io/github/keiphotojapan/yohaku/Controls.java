package io.github.keiphotojapan.yohaku;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.widget.SeekBar;

/** Monochrome tool drawings in a common 24 unit grid. */
final class Glyph extends View {
    static final int CLOSE=10, UNDO=11, REDO=12, RESET=13, ROTATE=14, FLIP=15, PICTURE=16, COMPARE=17, ARROW=18;
    final int id;
    int tint;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path = new Path();
    private final int size;

    Glyph(Context c,int id,int color,int size) {
        super(c);
        this.id=id;
        tint=color;
        this.size=size;
    }
    @Override protected void onDraw(Canvas c) {
        float scale = Math.min(size,Math.min(getWidth(),getHeight()))/24f;
        c.save();
        c.translate((getWidth()-24*scale)*.5f,(getHeight()-24*scale)*.5f);
        c.scale(scale,scale);
        p.setColor(tint);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.65f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        path.reset();
        switch (id) {
            case CLOSE:
                c.drawLine(5,5,19,19,p); c.drawLine(5,19,19,5,p); break;
            case UNDO: case REDO:
                if (id==REDO) c.scale(-1,1,12,12);
                path.moveTo(8,4);path.lineTo(3,9);path.lineTo(8,14);
                path.moveTo(3,9);path.lineTo(14,9);path.cubicTo(22,9,22,20,14,20);path.lineTo(10,20);
                c.drawPath(path,p); break;
            case RESET:
                c.drawArc(3,3,21,21,209,305,false,p);
                path.moveTo(4,2);path.lineTo(4,8);path.lineTo(10,8);c.drawPath(path,p);break;
            case ROTATE:
                c.drawRoundRect(4,10,14,21,1,1,p);
                path.moveTo(7,5);path.cubicTo(16,1,23,8,20,16);
                path.moveTo(10,1);path.lineTo(6,5);path.lineTo(11,7);
                c.drawPath(path,p);break;
            case FLIP:
                c.drawLine(12,2,12,22,p);
                path.moveTo(8.5f,5);path.lineTo(2,18);path.lineTo(8.5f,18);path.close();
                c.drawPath(path,p);c.scale(-1,1,12,12);p.setStyle(Paint.Style.FILL);c.drawPath(path,p);break;
            case PICTURE:
                c.drawRoundRect(2.5f,4,21.5f,20,2.5f,2.5f,p);
                c.drawCircle(8,9,1.6f,p);
                path.moveTo(3,17);path.lineTo(8,13);path.lineTo(12,16);path.lineTo(17,10);path.lineTo(21,14);c.drawPath(path,p);break;
            case COMPARE:
                c.drawLine(12,2,12,22,p); c.drawLine(8,6,3,6,p);c.drawLine(3,6,3,18,p);c.drawLine(3,18,8,18,p);
                c.drawLine(16,6,21,6,p);c.drawLine(21,6,21,18,p);c.drawLine(21,18,16,18,p);break;
            case ARROW:
                c.drawLine(3,12,21,12,p);c.drawLine(15,6,21,12,p);c.drawLine(15,18,21,12,p);break;
            case Edit.EXPOSURE:
                c.drawCircle(12,12,5.3f,p);
                for(int i=0;i<8;i++) { c.drawLine(12,1.7f,12,4,p);c.rotate(45,12,12); }
                break;
            case Edit.CONTRAST:
                c.drawCircle(12,12,9,p);p.setStyle(Paint.Style.FILL);c.drawArc(3,3,21,21,90,180,true,p);break;
            case Edit.SATURATION:
                path.moveTo(12,2);path.cubicTo(10,6,5,10,5,14);path.cubicTo(5,24,19,24,19,14);path.cubicTo(19,10,14,6,12,2);path.close();
                c.drawPath(path,p);c.drawArc(8.5f,10,15.5f,17.5f,25,63,false,p);break;
            case Edit.WARMTH:
                path.moveTo(9,12);path.lineTo(9,5);path.cubicTo(9,1,15,1,15,5);path.lineTo(15,12);
                path.cubicTo(19.5f,15,17,22,12,22);path.cubicTo(7,22,4.5f,15,9,12);
                c.drawPath(path,p);c.drawLine(12,8,12,17,p);p.setStyle(Paint.Style.FILL);c.drawCircle(12,16.5f,2.4f,p);break;
            case Edit.TINT:
                c.drawCircle(12,8,5.6f,p);c.drawCircle(8,15.5f,5.6f,p);c.drawCircle(16,15.5f,5.6f,p);break;
            case Edit.FADE:
                c.drawCircle(12,12,9,p);
                c.drawLine(4,8,20,8,p);c.drawLine(3,12,21,12,p);c.drawLine(4,16,20,16,p);break;
        }
        c.restore();
    }
}

/** Native seek semantics with a photographic scale and a visible neutral point. */
final class Ruler extends SeekBar {
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final float density;
    Ruler(Context context) {
        super(context);
        density=getResources().getDisplayMetrics().density;
        setPadding(Math.round(15*density),0,Math.round(15*density),0);
        setMin(0);
        setThumb(null);
        setProgressDrawable(null);
        setBackground(null);
        setKeyProgressIncrement(1);
    }
    @Override protected synchronized void onDraw(Canvas c) {
        float pad=getPaddingLeft(), w=getWidth()-pad*2, y=getHeight()*.50f;
        float x=pad+w*getProgress()/getMax();
        p.setStrokeWidth(density);
        for (int i=0;i<=40;i++) {
            float tx=pad+w*i/40;
            boolean mid=i==20 && getMax()==200;
            float h=density*(mid ? 9 : i%5==0 ? 6 : 3);
            p.setColor(mid ? 0xffdedede : i%5==0 ? 0xff858589 : 0xff4b4b50);
            c.drawLine(tx,y-h,tx,y+h,p);
        }
        float zero=getMax()==200 ? pad+w*.5f : pad;
        p.setColor(MainActivity.ACCENT);
        p.setStrokeWidth(1.5f*density);
        c.drawLine(zero,y,x,y,p);
        p.setColor(Color.WHITE);
        p.setShadowLayer(2*density,0,density,0xa0000000);
        c.drawRoundRect(x-3*density,y-12*density,x+3*density,y+12*density,3*density,3*density,p);
        p.clearShadowLayer();
    }
}
