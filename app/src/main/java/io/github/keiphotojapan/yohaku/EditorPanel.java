package io.github.keiphotojapan.yohaku;

import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.*;
import java.util.Locale;
import static android.view.ViewGroup.LayoutParams.*;
import static io.github.keiphotojapan.yohaku.MainActivity.*;

final class EditorPanel extends LinearLayout {
    static final int SURFACE=0xff171719;
    static final String[] SECTIONS={"ライト","カラー","効果","ディテール","カーブ","ミックス","グレーディング","光学","変形","部分補正"};
    static final int[][] CONTROLS={
        {0,1,6,7,8,9},{3,4,10,2},{11,12,13,14,71,72,73,15,69,70,5},
        {16,66,67,68,17,18},{24,25,26,57,58,59,60,61,62,63,64,65},
        {33,34,35,36,37,38,39,40,41,42,43,44,45,46,47,48,49,50,51,52,53,54,55,56},
        {27,28,29,30,31,32},{19,20},{21,22,23},{74,75,76,77,78,79,80}
    };
    private final MainActivity a;
    private final String[] tabs={"調整","プリセット","切り抜き","縁"};
    private Ruler ruler;
    private TextView value;
    private View[] items;
    private TextView[] captions;
    private HorizontalScrollView scroll,groups;
    private int first;
    private boolean dragging;
    private int dp(float v) {return a.dp(v);}
    private int section(){return a.tab==0?a.group:a.tab==1?a.lookGroup:a.borderGroup;}
    EditorPanel(MainActivity a) {
        super(a);
        this.a=a;
        setBackgroundColor(SURFACE);
        setOrientation(VERTICAL);
        rebuild();
    }
    private HorizontalScrollView rail(LinearLayout strip,int height){
        HorizontalScrollView s=new HorizontalScrollView(a);
        s.setHorizontalScrollBarEnabled(false);
        s.setFillViewport(true);
        s.setOverScrollMode(OVER_SCROLL_NEVER);
        s.addView(strip,WRAP_CONTENT,MATCH_PARENT);
        addView(s,MATCH_PARENT,dp(height));
        return s;
    }
    private void categories(){
        String[] names=a.tab==0?SECTIONS:a.tab==1?Edit.SERIES:Borders.GROUPS;
        LinearLayout strip=a.row(false);
        strip.setPadding(dp(5),0,dp(5),0);
        for(int i=0;i<names.length;i++){
            int index=i;
            boolean chosen=i==section();
            TextView t=a.label(names[i],12,chosen?WHITE:GREY,chosen);
            t.setSelected(chosen);
            a.button(t,names[i],0,16,()->{
                if(index==section())return;
                if(a.tab==0){a.group=index;a.tool=CONTROLS[index][0];}
                else if(a.tab==1)a.lookGroup=index;
                else a.borderGroup=index;
                rebuild();a.refresh();Iris.enter(scroll,dp(6),0);
            });
            strip.addView(t,new LayoutParams(dp(Math.max(57,24+13*names[i].length())),MATCH_PARENT,1));
        }
        groups=rail(strip,dpHeight());
        int selected=section();
        HorizontalScrollView self=groups;
        self.post(()->{View v=strip.getChildAt(selected);if(v!=null)self.scrollTo(v.getLeft()+(v.getWidth()-self.getWidth())/2,0);});
    }
    private int dpHeight(){return a.wide?34:39;}
    void rebuild() {
        removeAllViews();ruler=null;value=null;
        if(a.tab==2) cropControls(); else {categories();slider();}
        choices();
        View line=new View(a);line.setBackgroundColor(0xff303034);addView(line,MATCH_PARENT,1);
        LinearLayout bottom=a.row(false);
        bottom.setPadding(dp(4),0,dp(4),0);
        for(int i=0;i<tabs.length;i++) {
            final int index=i;
            boolean active=i==a.tab;
            LinearLayout col=a.row(true);
            TextView t=a.label(tabs[i],13,active?ACCENT:GREY,active);
            a.flex(col,t,1);
            View mark=new View(a);
            if(active)mark.setBackgroundColor(ACCENT);
            col.addView(mark,dp(26),dp(2));
            col.setSelected(active);
            a.button(col,tabs[i],0,0,()->a.changeTab(index));
            a.flex(bottom,col,1);
        }
        addView(bottom,MATCH_PARENT,dp(a.wide?42:49));
    }
    private void slider() {
        LinearLayout top=a.row(false);
        top.setPadding(dp(12),0,dp(12),0);
        String action=a.tab==0?"自動":a.tab==3?"署名":"解除";
        TextView key=a.label(action,11,ACCENT,true);
        a.button(key,action,0,20,()->{
            if(a.tab==0)a.autoTone();
            else if(a.tab==3)a.sign();
            else select(0);
        });
        top.addView(key,dp(54),MATCH_PARENT);
        value=a.label("",13,WHITE,true);
        a.button(value,"現在の値をリセット",0,16,()->a.change(()->{
            if(a.tab==0)a.edit.values[a.tool]=0;
            else if(a.tab==1)a.edit.amount=100;
            else a.edit.margin=50;
        }));
        a.flex(top,value,1);
        TextView end=a.label(a.tab==0?"分布":"全て",11,GREY,false);
        a.button(end,a.tab==0?"ヒストグラム":"一覧",0,20,()->{if(a.tab==0)a.histogramDialog();else index();});
        top.addView(end,dp(54),MATCH_PARENT);
        addView(top,MATCH_PARENT,dp(34));
        ruler=new Ruler(a);
        ruler.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){dragging=true;a.begin();}
            public void onStopTrackingTouch(SeekBar s){dragging=false;a.commit();}
            public void onProgressChanged(SeekBar s,int progress,boolean fromUser){
                if(!fromUser||a.busy)return;
                if(!dragging)a.begin();
                if(a.tab==0){
                    int next=progress-(s.getMax()==200?100:0);
                    if(next==0 && a.edit.values[a.tool]!=0)s.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                    a.edit.values[a.tool]=next;
                }else if(a.tab==1)a.edit.amount=progress;
                else a.edit.margin=progress;
                if(dragging)a.refresh();else a.commit();
            }
        });
        LinearLayout line=a.row(false);line.setPadding(dp(10),0,dp(10),0);
        line.addView(ruler,MATCH_PARENT,MATCH_PARENT);addView(line,MATCH_PARENT,dp(40));
    }
    private void index(){
        String[] names=a.tab==1?Edit.LOOKS:Borders.NAMES;
        String[] sections=a.tab==1?Edit.SERIES:Borders.GROUPS;
        String[] list=new String[names.length]; list[0]=names[0];
        for(int i=1;i<list.length;i++)list[i]=String.format(Locale.ROOT,"%02d   %s　 /　%s",i,sections[(i-1)/5],names[i]);
        new android.app.AlertDialog.Builder(a).setTitle(a.tab==1?"プリセット":"縁")
                .setSingleChoiceItems(list,a.tab==1?a.edit.look:a.edit.border,(d,i)->{
                    d.dismiss();int cat=Math.max(0,(i-1)/5);
                    if(a.tab==1)a.lookGroup=cat;else a.borderGroup=cat;
                    rebuild();select(i==0?0:1+(i-1)%5);
                }).show();
    }
    private void cropControls(){
        LinearLayout actions=a.row(false);actions.setPadding(dp(12),0,dp(12),0);
        cropAction(actions,Glyph.ROTATE,"90° 回転",()->a.change(()->a.edit.rotate()));
        cropAction(actions,Glyph.FLIP,"左右反転",()->a.change(()->a.edit.mirror()));
        cropAction(actions,Glyph.RESET,"リセット",()->a.change(()->{
            a.edit.turns=a.edit.ratio=0;a.edit.flip=false;a.edit.resetFrame();
            a.edit.values[21]=a.edit.values[22]=a.edit.values[23]=0;
        }));
        a.space(this,0,8);addView(actions,MATCH_PARENT,dp(47));
        addView(a.label("ピンチで拡大・ドラッグで移動",11,GREY,false),MATCH_PARENT,dp(30));
    }
    private void cropAction(LinearLayout actions,int id,String label,Runnable f){
        LinearLayout v=a.row(false);
        v.addView(new Glyph(a,id,WHITE,dp(19)),dp(22),MATCH_PARENT);
        a.space(v,4,0);v.addView(a.label(label,11,WHITE,false),WRAP_CONTENT,MATCH_PARENT);
        a.button(v,label,0,20,f);a.flex(actions,v,1);
    }
    private int code(int i){
        if(a.tab==0)return CONTROLS[a.group][i];
        if(a.tab==2)return i;
        return i==0?0:first+i;
    }
    private void choices(){
        String[] names=a.tab==0?Edit.TOOLS:a.tab==1?Edit.LOOKS:a.tab==2?Edit.RATIOS:Borders.NAMES;
        int count=a.tab==0?CONTROLS[a.group].length:a.tab==2?names.length:6;
        first=section()*5;
        boolean thumb=a.tab==1||a.tab==3;
        LinearLayout strip=a.row(false);strip.setPadding(dp(5),0,dp(5),dp(3));
        items=new View[count];captions=new TextView[count];
        for(int i=0;i<count;i++){
            final int index=i,id=code(i);
            LinearLayout choice=a.row(true);items[i]=choice;
            if(thumb){
                ImageView iv=new ImageView(a);
                int n=dp(41);
                Bitmap b=Engine.allocate(n,n);
                Edit e=new Edit(a.edit);
                e.ratio=1;
                if(a.tab==1){e.look=id;e.amount=100;e.border=0;}
                else e.border=id;
                a.photo.draw(new Canvas(b),new RectF(0,0,n,n),e,false);
                iv.setImageBitmap(b);choice.addView(iv,n,n);
            }
            captions[i]=a.label(names[id],thumb?11:12,GREY,false);
            choice.addView(captions[i],MATCH_PARENT,dp(thumb?23:36));
            a.button(choice,names[id],0,16,()->select(index));
            int w=thumb?55:Math.max(55,names[id].length()*13+21);
            strip.addView(choice,new LayoutParams(dp(w),MATCH_PARENT,1));
        }
        scroll=rail(strip,thumb?73:53);
        if(a.tab==0)for(int i=0;i<count;i++)if(code(i)==a.tool){
            View v=items[i]; HorizontalScrollView s=scroll;
            s.post(()->s.scrollTo(v.getLeft()+(v.getWidth()-s.getWidth())/2,0));
        }
    }
    private void select(int i){
        int id=code(i);
        if(a.tab==0){a.tool=id;a.refresh();}
        else if(a.tab==1)a.change(()->{a.edit.look=id;a.edit.amount=100;});
        else if(a.tab==3)a.change(()->a.edit.border=id);
        else if(a.edit.ratio!=id)a.change(()->{a.edit.ratio=id;a.edit.resetFrame();});
        else a.refresh();
        items[i].performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        scroll.smoothScrollTo(items[i].getLeft()+(items[i].getWidth()-scroll.getWidth())/2,0);
    }
    void update(){
        Edit state=a.edit;
        int active=a.tab==0?a.tool:a.tab==1?state.look:a.tab==2?state.ratio:state.border;
        for(int i=0;i<items.length;i++){
            int id=code(i);boolean on=active==id;
            items[i].setSelected(on);
            captions[i].setTextColor(on?ACCENT:GREY);
            if(a.tab==0){
                String name=Edit.TOOLS[id]+(state.values[id]==0?"":" ·");
                if(!name.contentEquals(captions[i].getText()))captions[i].setText(name);
            }
        }
        if(ruler==null)return;
        boolean adjust=a.tab==0;
        int n=adjust?state.values[active]:a.tab==1?state.amount:state.margin;
        boolean bipolar=adjust&&!Edit.positive(active);
        boolean enabled=adjust||active!=0;
        String name=adjust?Edit.TOOLS[active]:a.tab==1?Edit.LOOKS[active]:Borders.NAMES[active];
        String number=adjust?(active==Edit.EXPOSURE?String.format(Locale.ROOT,"%+.2f",n/50f)
            :active==21?String.format(Locale.ROOT,"%+.1f°",n*.15f)
            :active==27||active==29||active==31?Math.round(n*3.6f)+"°":(n>0&&bipolar?"+":"")+n):n+"%";
        value.setText(enabled?name+"    "+number:a.tab==1?"プリセットを選択":"縁を選択");
        value.setContentDescription(name+" "+number+"　タップでリセット");
        ruler.setContentDescription(adjust?name:a.tab==1?"プリセットの強さ":"余白の幅");
        ruler.setMax(bipolar?200:100);
        if(!dragging)ruler.setProgress(enabled?n+(bipolar?100:0):0);
        ruler.setEnabled(enabled);value.setEnabled(enabled);ruler.setAlpha(enabled?1:.18f);
    }
}
