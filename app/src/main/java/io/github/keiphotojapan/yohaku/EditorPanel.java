package io.github.keiphotojapan.yohaku;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.Locale;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static io.github.keiphotojapan.yohaku.MainActivity.*;

final class EditorPanel extends LinearLayout {
    static final int SURFACE=0xff19191b;
    private final MainActivity a;
    private final String[] tabs={"調整","フィルター","切り抜き"};
    private Ruler ruler;
    private TextView value;
    private View[] items;
    private Glyph[] icons;
    private TextView[] captions;
    private HorizontalScrollView scroll;
    private boolean dragging;
    private int dp(float v) {return a.dp(v);}
    EditorPanel(MainActivity a) {
        super(a);
        this.a=a;
        setBackgroundColor(SURFACE);
        setOrientation(VERTICAL);
        rebuild();
    }
    void rebuild() {
        removeAllViews();
        ruler=null;
        value=null;
        if (a.tab==2) cropControls(); else slider();
        choices();
        View line=new View(a);
        line.setBackgroundColor(0xff2c2c2e);
        addView(line,MATCH_PARENT,1);
        LinearLayout bottom=a.row(false);
        bottom.setPadding(dp(8),0,dp(8),0);
        for(int i=0;i<tabs.length;i++) {
            final int index=i;
            boolean active=i==a.tab;
            LinearLayout col=a.row(true);
            TextView t=a.label(tabs[i],13,active?WHITE:GREY,active);
            a.flex(col,t,1);
            View mark=new View(a);
            if(active) mark.setBackgroundColor(ACCENT);
            col.addView(mark,dp(24),dp(2));
            col.setSelected(active);
            a.button(col,tabs[i],0,0,()->a.changeTab(index));
            a.flex(bottom,col,1);
        }
        addView(bottom,MATCH_PARENT,dp(50));
    }
    private void slider() {
        value=a.label("",12,WHITE,true);
        a.button(value,"現在の値をリセット",0,16,()->a.change(()->{
            if(a.tab==0) a.edit.values[a.tool]=0; else a.edit.amount=100;
        }));
        a.addCenter(this,value,dp(220),dp(34));
        ruler=new Ruler(a);
        ruler.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar s) {dragging=true; a.begin();}
            @Override public void onStopTrackingTouch(SeekBar s) {dragging=false; a.commit();}
            @Override public void onProgressChanged(SeekBar s,int progress,boolean fromUser) {
                if (!fromUser || a.busy) return;
                if (!dragging) a.begin();
                if (a.tab==0) a.edit.values[a.tool]=progress-(s.getMax()==200?100:0);
                else a.edit.amount=progress;
                if(dragging) a.refresh(); else a.commit();
            }
        });
        LinearLayout line=a.row(false);
        line.setPadding(dp(12),0,dp(12),0);
        line.addView(ruler,MATCH_PARENT,MATCH_PARENT);
        addView(line,MATCH_PARENT,dp(40));
    }
    private void cropControls() {
        LinearLayout actions=a.row(false);
        actions.setPadding(dp(16),0,dp(16),0);
        cropAction(actions,Glyph.ROTATE,"90° 回転",()->a.change(()->a.edit.rotate()));
        cropAction(actions,Glyph.FLIP,"左右反転",()->a.change(()->a.edit.mirror()));
        cropAction(actions,Glyph.RESET,"リセット",()->a.change(()->{
            a.edit.turns=a.edit.ratio=0;
            a.edit.flip=false;
            a.edit.resetFrame();
        }));
        a.space(this,0,5);
        addView(actions,MATCH_PARENT,dp(47));
        addView(a.label("ピンチで拡大・ドラッグで移動",10,GREY,false),MATCH_PARENT,dp(22));
    }
    private void cropAction(LinearLayout actions,int id,String label,Runnable f) {
        LinearLayout v=a.row(false);
        v.addView(new Glyph(a,id,WHITE,dp(19)),dp(22),MATCH_PARENT);
        a.space(v,5,0);
        v.addView(a.label(label,11,WHITE,false),WRAP_CONTENT,MATCH_PARENT);
        a.button(v,label,0,20,f);
        a.flex(actions,v,1);
    }
    private void choices() {
        String[] names=a.tab==0?Edit.TOOLS:a.tab==1?Edit.LOOKS:Edit.RATIOS;
        scroll=new HorizontalScrollView(a);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout strip=a.row(false);
        strip.setPadding(dp(6),dp(3),dp(6),dp(3));
        items=new View[names.length];
        icons=new Glyph[names.length];
        captions=new TextView[names.length];
        for(int i=0;i<names.length;i++) {
            final int index=i;
            LinearLayout choice=a.row(true);
            items[i]=choice;
            if (a.tab==0) {
                icons[i]=new Glyph(a,i,GREY,dp(23));
                choice.addView(icons[i],dp(34),dp(34));
            } else if(a.tab==1) {
                ImageView image=new ImageView(a);
                Bitmap b=Bitmap.createBitmap(dp(38),dp(38),Bitmap.Config.ARGB_8888);
                Edit e=new Edit(a.edit);
                e.ratio=1;
                e.look=i;
                e.amount=100;
                a.photo.draw(new Canvas(b),new RectF(0,0,b.getWidth(),b.getHeight()),e,false);
                image.setImageBitmap(b);
                choice.addView(image,dp(38),dp(38));
            }
            captions[i]=a.label(names[i],a.tab==2?12:11,GREY,false);
            choice.addView(captions[i],MATCH_PARENT,dp(a.tab==2?42:24));
            a.button(choice,names[i],0,14,()->select(index));
            int w=a.tab==0 ? (i==1?70:(i==0||i==2?50:54)) : a.tab==1?62:(i==0?76:53);
            strip.addView(choice,new LayoutParams(dp(w),MATCH_PARENT,1));
        }
        scroll.addView(strip,WRAP_CONTENT,MATCH_PARENT);
        addView(scroll,MATCH_PARENT,dp(78));
    }
    private void select(int i) {
        if (a.tab==0) {a.tool=i; a.refresh();}
        else if(a.tab==1) {
            if(a.edit.look!=i) a.change(()->{a.edit.look=i;a.edit.amount=100;});
        } else {
            if(a.edit.ratio!=i) a.change(()->{a.edit.ratio=i;a.edit.resetFrame();});
        }
        scroll.smoothScrollTo(items[i].getLeft()+items[i].getWidth()/2-scroll.getWidth()/2,0);
    }
    void update() {
        Edit state=a.edit;
        int active=a.tab==0?a.tool:a.tab==1?state.look:state.ratio;
        for(int i=0;i<items.length;i++) {
            int tint=active==i?ACCENT:GREY;
            items[i].setSelected(active==i);
            captions[i].setTextColor(tint);
            if (icons[i]!=null) {
                icons[i].tint=tint;
                icons[i].invalidate();
                String name=Edit.TOOLS[i];
                captions[i].setText(state.values[i]==0 ? name : name+" ·");
            }
        }
        if (ruler==null) return;
        boolean adjust=a.tab==0;
        int n=adjust ? state.values[active] : state.amount;
        boolean bipolar=adjust && active!=Edit.FADE;
        boolean enabled=adjust || state.look!=0;
        String name=adjust ? Edit.TOOLS[active] : Edit.LOOKS[active];
        String number=adjust ? (active==Edit.EXPOSURE ? String.format(Locale.ROOT,"%+.2f",n/50f)
                : (n>0 && bipolar ? "+" : "")+n) : n+"%";
        value.setText(enabled ? name+"    "+number : "フィルターを選択");
        value.setContentDescription(name+" "+number+"　タップでリセット");
        ruler.setContentDescription(adjust ? name : "フィルターの強さ");
        ruler.setMax(bipolar?200:100);
        if (!dragging) ruler.setProgress(enabled ? n+(bipolar?100:0) : 0);
        ruler.setEnabled(enabled);
        value.setEnabled(enabled);
        ruler.setAlpha(enabled?1:.20f);
    }
}
