package io.github.keiphotojapan.yohaku;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.View;
import android.view.animation.PathInterpolator;

final class Iris extends View {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float progress=1;
    private ValueAnimator anim;
    Iris(MainActivity a){
        super(a);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    private static final PathInterpolator EASE=new PathInterpolator(.19f,.82f,.24f,1);
    static void enter(View v,float offset,int delay){
        if(!ValueAnimator.areAnimatorsEnabled())return;
        v.animate().cancel();
        v.setAlpha(0);
        v.setTranslationY(offset);
        v.animate().alpha(1).translationY(0).setStartDelay(delay).setDuration(320).setInterpolator(EASE).start();
    }
    static void pulse(View v){
        if(!ValueAnimator.areAnimatorsEnabled())return;
        v.animate().cancel();
        v.setScaleX(.92f);v.setScaleY(.92f);
        v.animate().setStartDelay(0).scaleX(1).scaleY(1).setDuration(235).setInterpolator(EASE).start();
    }
    void reveal(){
        if(!ValueAnimator.areAnimatorsEnabled())return;
        if(anim!=null)anim.cancel();
        progress=0;
        anim=ValueAnimator.ofFloat(0,1);
        anim.setDuration(860);
        anim.addUpdateListener(v->{progress=(Float)v.getAnimatedValue();invalidate();});
        anim.start();
    }
    @Override protected void onDetachedFromWindow(){if(anim!=null)anim.cancel();super.onDetachedFromWindow();}
    @Override protected void onDraw(Canvas c){
        float k=Math.min(getWidth(),getHeight())/320f;
        float t=EASE.getInterpolation(progress);
        c.save();c.translate(getWidth()/2f,getHeight()/2f);c.scale(k,k);
        pen.setStyle(Paint.Style.STROKE);
        c.save();c.rotate(65*(1-t));
        for(int i=0;i<120;i++){
            float f=Math.max(0,Math.min(1,progress*4-i/60f));
            pen.setColor(i%10==0?0xff989899:0xff424244);
            pen.setAlpha((int)(f*(i%10==0?210:145)));
            pen.setStrokeWidth(i%10==0?1.3f:.9f);
            c.drawLine(0,-134,0,-134+f*(i%10==0?11:4),pen);
            c.rotate(3);
        }
        c.restore();
        pen.setColor(0xff242426);pen.setStrokeWidth(1);
        c.drawCircle(0,0,109*t,pen);
        c.save();c.rotate(-85*(1-t));
        pen.setColor(0xfff4f2ee);pen.setStrokeWidth(3.6f);
        float r=30+33*t+12*(float)Math.sin(Math.PI*t);
        for(int i=0;i<4;i++){
            c.drawLine(-r,-r,-r+20,-r,pen);c.drawLine(-r,-r-1.8f,-r,-r+20,pen);c.rotate(90);
        }
        c.restore();
        float radius=37*t+15*(float)Math.sin(t*Math.PI);
        c.save();c.rotate(-30-115*(1-t));pen.setStyle(Paint.Style.FILL);
        pen.setColor(0xffff7141);
        c.drawCircle(0,0,radius,pen);
        pen.setColor(MainActivity.BG);float slit=5+20*(1-t);
        c.drawRect(-radius,-slit,radius,slit,pen);c.restore();
        pen.setColor(MainActivity.ACCENT);c.drawCircle(0,-135,3.4f*t,pen);
        c.restore();
    }
}
