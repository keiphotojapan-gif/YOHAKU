package io.github.keiphotojapan.yohaku;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

public class MainActivity extends Activity {
    static final int BG=0xff0e0e0f, WHITE=0xfff8f7f5, GREY=0xffaaa9ad, ACCENT=0xffff794d;
    private static final int PICK=41, CREATE=42;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final ArrayDeque<Edit> history=new ArrayDeque<>(), future=new ArrayDeque<>();
    Edit edit=new Edit();
    private Edit previous, saved=new Edit();
    private Uri opening, queuedSave;
    private String fileName;
    Photo photo;
    boolean busy,wide;
    int tab, tool;
    private FrameLayout root;
    private LinearLayout blocker;
    private TextView waitText,dimensions;
    private View undo,redo,reset;
    private PhotoView preview;
    private EditorPanel panel;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT>=30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        root=new FrameLayout(this);
        root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if (Build.VERSION.SDK_INT>=30) {
                Insets i=insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(i.left,i.top,i.right,i.bottom);
            } else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(root);
        build();
        if (state!=null && state.containsKey("source")) {
            tab=state.getInt("tab");
            tool=state.getInt("tool");group=state.getInt("group");
            edit=(Edit)state.getSerializable("edits");
            saved=(Edit)state.getSerializable("saved");
            fileName=state.getString("name");
            load(Uri.parse(state.getString("source")));
        }
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        Uri src=photo!=null ? photo.uri : opening;
        if (src!=null) {
            state.putString("source",src.toString());
            state.putInt("tab",tab);
            state.putInt("tool",tool);state.putInt("group",group);
            state.putSerializable("edits",edit);
            state.putSerializable("saved",saved);
            state.putString("name",fileName);
        }
    }
    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (previous!=null) commit();
        build();
        root.requestApplyInsets();
    }
    @Override protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }
    @Override public void onBackPressed() {
        if (busy) return;
        if (photo==null) super.onBackPressed(); else closePhoto();
    }
    void closePhoto() {
        if (busy) return;
        if (edit.same(saved)) { goHome();return; }
        new AlertDialog.Builder(this)
            .setMessage("保存していない変更を破棄しますか？")
            .setNegativeButton("編集を続ける",null)
            .setPositiveButton("破棄する",(d,i)->goHome()).show();
    }
    private void goHome() {
        photo=null;
        history.clear();
        future.clear();
        previous=null;
        saved=new Edit();
        edit=new Edit();
        tab=tool=group=lookGroup=borderGroup=0;
        preview=null;
        panel=null;
        build();
    }
    int dp(float value) {return Math.round(value*getResources().getDisplayMetrics().density);}
    LinearLayout row(boolean vertical) {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER);
        return l;
    }
    TextView label(String value,float size,int color,boolean bold) {
        TextView t=new TextView(this);
        t.setText(value);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP,size);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setHorizontallyScrolling(false);
        t.setAutoSizeTextTypeUniformWithConfiguration(Math.round(size*.82f),Math.round(size),1,TypedValue.COMPLEX_UNIT_SP);
        return t;
    }
    GradientDrawable round(int color,float radius) {
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }
    void button(View v,String content,int bg,float radius,Runnable f) {
        v.setContentDescription(content);
        v.setFocusable(true);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(bg==WHITE ? 0x25000000 : 0x28ffffff),
                round(bg,radius),round(Color.WHITE,radius)));
        v.setOnClickListener(view->{if(!busy){Iris.pulse(view);f.run();}});
    }
    Glyph icon(int shape,String description,int size,Runnable f) {
        Glyph g=new Glyph(this,shape,WHITE,dp(size));
        button(g,description,0,24,f);
        return g;
    }
    void space(LinearLayout l,int w,int h) {l.addView(new View(this),dp(w),dp(h));}
    void flex(LinearLayout l, View child,float weight) {
        boolean vertical=l.getOrientation()==LinearLayout.VERTICAL;
        l.addView(child,new LinearLayout.LayoutParams(vertical?MATCH_PARENT:0,vertical?0:MATCH_PARENT,weight));
    }
    void addCenter(LinearLayout parent,View child,int width,int height) {
        FrameLayout wrap=new FrameLayout(this);
        wrap.addView(child,new FrameLayout.LayoutParams(width,MATCH_PARENT,Gravity.CENTER));
        parent.addView(wrap,MATCH_PARENT,height);
    }

    private void build() {
        Configuration config=getResources().getConfiguration();
        wide=config.screenWidthDp>config.screenHeightDp*1.18f;
        String waiting=waitText==null?"":waitText.getText().toString();
        root.removeAllViews();
        if (photo==null) home(); else editor();
        blocker=row(true);
        blocker.setClickable(true);
        blocker.setBackgroundColor(0xa00e0e0f);
        blocker.addView(new ProgressBar(this),dp(32),dp(32));
        waitText=label(waiting,13,WHITE,false);
        blocker.addView(waitText,MATCH_PARENT,dp(48));
        blocker.setVisibility(busy?View.VISIBLE:View.GONE);
        root.addView(blocker,MATCH_PARENT,MATCH_PARENT);
    }
    int group,lookGroup,borderGroup;
    void histogramDialog(){
        android.graphics.Bitmap source=preview.processed.result;
        if(source==null){
            source=Engine.allocate(240,240);
            photo.drawInner(new android.graphics.Canvas(source),new android.graphics.RectF(0,0,240,240),edit,false);
        }
        int[][] hist=new int[3][128];int max=1;
        int step=Math.max(1,Math.max(source.getWidth(),source.getHeight())/200);
        for(int y=0;y<source.getHeight();y+=step)for(int x=0;x<source.getWidth();x+=step){
            int rgb=source.getPixel(x,y);
            for(int i=0;i<3;i++)max=Math.max(max,++hist[i][(rgb>>(17-i*8))&127]);
        }
        int peak=max;
        View graph=new View(this){
            protected void onDraw(android.graphics.Canvas c){
                android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                int[] colors={0xadff6d50,0xad68dc96,0xad75aaff};
                float dx=(getWidth()-dp(32))/128f;
                for(int i=0;i<3;i++){
                    p.setColor(colors[i]);
                    for(int j=0;j<128;j++)c.drawRect(dp(16)+j*dx,getHeight()-dp(8)-(getHeight()-dp(16))*(float)Math.sqrt(hist[i][j]/(float)peak),dp(16)+(j+1)*dx,getHeight()-dp(8),p);
                }
            }
        };
        LinearLayout box=row(true);
        box.addView(graph,MATCH_PARENT,dp(162));
        new AlertDialog.Builder(this).setTitle("RGB ヒストグラム").setView(box).setPositiveButton("閉じる",null).show();
    }
    private boolean launched;
    private void home() {
        LinearLayout body=row(!wide);
        body.setPadding(dp(24),dp(12),dp(24),dp(18));
        root.addView(body,MATCH_PARENT,MATCH_PARENT);
        LinearLayout intro=row(true);
        Iris iris=new Iris(this);
        flex(intro,iris,1);
        TextView word=label("YOHAKU",28,WHITE,true);
        word.setLetterSpacing(.25f);
        word.setPadding(dp(7),0,0,0);
        intro.addView(word,MATCH_PARENT,dp(48));
        TextView sub=label("P H O T O    S T U D I O",10,GREY,false);
        sub.setLetterSpacing(.1f);
        intro.addView(sub,MATCH_PARENT,dp(26));
        LinearLayout actions=row(true);
        flex(body,intro,1);
        if (wide) {space(body,18,0);flex(body,actions,1);}
        else {space(body,0,Math.min(dp(76),getResources().getDisplayMetrics().heightPixels/12));
            addCenter(body,actions,Math.min(dp(400),dp(getResources().getConfiguration().screenWidthDp-48)),dp(149));}
        LinearLayout select=row(false);
        select.addView(new Glyph(this,Glyph.PICTURE,BG,dp(22)),dp(25),MATCH_PARENT);
        space(select,10,0);
        select.addView(label("写真を選ぶ",16,BG,true),WRAP_CONTENT,MATCH_PARENT);
        button(select,"写真を選ぶ",WHITE,30,this::pick);
        actions.addView(select,MATCH_PARENT,dp(56));
        space(actions,0,10);
        LinearLayout raw=row(false);
        TextView badge=label("RAW",12,ACCENT,true);
        badge.setTypeface(Typeface.MONOSPACE);
        raw.addView(badge,dp(38),MATCH_PARENT);
        raw.addView(label("を開く",14,WHITE,false),WRAP_CONTENT,MATCH_PARENT);
        button(raw,"RAWを開く",0xff222224,28,this::pickRaw);
        actions.addView(raw,MATCH_PARENT,dp(50));
        TextView help=label("ARW   /   DNG   /   NEF   /   CR2   /   CR3   /   RAF",10,GREY,false);
        actions.addView(help,MATCH_PARENT,dp(32));
        if(!launched){iris.reveal();Iris.enter(word,dp(10),120);Iris.enter(sub,dp(8),185);Iris.enter(actions,dp(16),180);launched=true;}
    }
    private void pickRaw(){
        try{
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),PICK);
        } catch(ActivityNotFoundException ex){toast("ファイルを開けませんでした");}
    }
    void sign(){
        EditText text=new EditText(this);
        text.setSingleLine();text.setHint("空欄ならカメラ名を表示");text.setText(edit.signature);
        text.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(48)});
        new AlertDialog.Builder(this).setTitle("縁に入れる署名").setView(text)
            .setNegativeButton("キャンセル",null).setPositiveButton("適用",(d,i)->{
                change(()->{edit.signature=text.getText().toString().trim();if(edit.border<=10)edit.border=46;});
                panel.rebuild();refresh();
            }).show();
    }
    void autoTone(){
        int[] hist=histogram();
        int n=0;long sum=0;
        for(int i=0;i<256;i++){n+=hist[i];sum+=i*hist[i];}
        int lo=0,hi=255;
        for(int count=0;lo<254 && count<n*.025;lo++)count+=hist[lo];
        for(int count=0;hi>0 && count<n*.025;hi--)count+=hist[hi];
        int mid=(int)(sum/Math.max(1,n));
        final int left=lo,right=hi;
        change(()->{
            edit.values[0]=(int)Edit.bound((117-mid)*.59f,-36,36);
            edit.values[1]=(int)Edit.bound((215-right+left)*.4f,-18,32);
            edit.values[6]=right>230?-24:8;edit.values[7]=left<28?21:-6;
            edit.values[8]=(int)Edit.bound((238-right)*.44f,-18,25);
            edit.values[9]=(int)Edit.bound((12-left)*.62f,-30,9);
            edit.values[10]=12;
        });
    }
    private int[] histogram(){
        int[] h=new int[256];
        android.graphics.Bitmap b=photo.preview;
        int step=Math.max(1,Math.max(b.getWidth(),b.getHeight())/120);
        for(int y=0;y<b.getHeight();y+=step)for(int x=0;x<b.getWidth();x+=step){
            int rgb=b.getPixel(x,y); h[((rgb>>16&255)*54+(rgb>>8&255)*183+(rgb&255)*19)>>8]++;
        }
        return h;
    }
    private void editor() {
        LinearLayout page=row(true);
        root.addView(page,MATCH_PARENT,MATCH_PARENT);
        LinearLayout top=row(false);
        page.addView(top,MATCH_PARENT,dp(56));
        top.setPadding(dp(6),0,dp(12),0);
        top.addView(icon(Glyph.CLOSE,"編集を閉じる",22,this::closePhoto),dp(46),dp(46));
        flex(top,new View(this),1);
        undo=icon(Glyph.UNDO,"元に戻す",22,()->step(history,future));
        redo=icon(Glyph.REDO,"やり直す",22,()->step(future,history));
        reset=icon(Glyph.RESET,"すべてリセット",20,()->change(()->edit=new Edit()));
        top.addView(undo,dp(44),dp(44));
        top.addView(redo,dp(44),dp(44));
        top.addView(reset,dp(44),dp(44));
        flex(top,new View(this),1);
        TextView save=label("保存",14,BG,true);
        button(save,"コピーを保存",WHITE,24,this::requestSave);
        top.addView(save,dp(68),dp(36));
        LinearLayout lower=row(!wide);
        flex(page,lower,1);
        LinearLayout work=row(true);
        flex(lower,work,1);
        preview=new PhotoView(this);
        flex(work,preview,1);
        LinearLayout info=row(false);
        info.setPadding(dp(14),0,dp(10),0);
        dimensions=label("",10,GREY,false);
        dimensions.setTypeface(Typeface.MONOSPACE);
        dimensions.setGravity(Gravity.CENTER_VERTICAL);
        flex(info,dimensions,1);
        LinearLayout comparison=row(false);
        comparison.addView(new Glyph(this,Glyph.COMPARE,GREY,dp(16)),dp(18),MATCH_PARENT);
        space(comparison,4,0);
        comparison.addView(label("長押しで比較",11,GREY,false),WRAP_CONTENT,MATCH_PARENT);
        comparison.setContentDescription("長押しで色調整前を表示");
        comparison.setClickable(true);
        comparison.setOnTouchListener((v,ev)->{
            int a=ev.getActionMasked();
            if(a==MotionEvent.ACTION_DOWN) preview.compare(true);
            if(a==MotionEvent.ACTION_UP || a==MotionEvent.ACTION_CANCEL) preview.compare(false);
            return true;
        });
        info.addView(comparison,dp(104),MATCH_PARENT);
        work.addView(info,MATCH_PARENT,dp(38));
        panel=new EditorPanel(this);
        if (wide) {
            LinearLayout side=row(true);
            side.setBackgroundColor(EditorPanel.SURFACE);
            side.addView(panel,MATCH_PARENT,WRAP_CONTENT);
            lower.addView(side,dp(Math.min(420,Math.round(getResources().getConfiguration().screenWidthDp*.46f))),MATCH_PARENT);
        } else lower.addView(panel,MATCH_PARENT,WRAP_CONTENT);
        preview.setCropMode(tab==2);
        refresh();
    }
    void changeTab(int index) {
        if (index==tab) return;
        tab=index;
        preview.setCropMode(index==2);
        panel.rebuild();
        Iris.enter(panel,dp(8),0);refresh();
    }
    void refresh() {
        if (preview==null || photo==null) return;
        preview.processed.request();preview.invalidate();
        int[] size=photo.outputSize(edit);
        dimensions.setText((photo.raw?"RAW   ":"")+size[0]+" × "+size[1]);
        enable(undo,!history.isEmpty());
        enable(redo,!future.isEmpty());
        enable(reset,!edit.same(new Edit()));
        panel.update();
    }
    private void enable(View view,boolean on) {
        view.setEnabled(on);
        view.setAlpha(on?1:.28f);
    }
    void begin() { if(previous==null) previous=new Edit(edit); }
    void commit() {
        if(previous!=null && !previous.same(edit)) {
            history.push(previous);
            if(history.size()>80) history.removeLast();
            future.clear();
        }
        previous=null;
        refresh();
    }
    void change(Runnable action) {
        begin();
        action.run();
        edit.constrain(photo.width(edit),photo.height(edit));
        commit();
    }
    void step(ArrayDeque<Edit> source,ArrayDeque<Edit> destination) {
        if(source.isEmpty())return;
        destination.push(edit);
        edit=source.pop();
        refresh();
    }
    private void pick() {
        if(Build.VERSION.SDK_INT>=33) {
            try {
                startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"),PICK);
                return;
            } catch (ActivityNotFoundException ignored) {}
        }
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),PICK);
        } catch (ActivityNotFoundException e) { toast("写真を選べるアプリがありません"); }
    }
    private void requestSave() {
        fileName="YOHAKU_"+new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.ROOT).format(new Date())+".jpg";
        if (Build.VERSION.SDK_INT>=29) save(null);
        else {
            try {
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("image/jpeg")
                        .putExtra(Intent.EXTRA_TITLE,fileName),CREATE);
            } catch(ActivityNotFoundException e) { toast("保存先を選べませんでした"); }
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK || data==null || data.getData()==null) return;
        Uri selected=data.getData();
        if (!"content".equals(selected.getScheme())) {toast("開けない形式です");return;}
        if(request==PICK) load(selected);
        if(request==CREATE) {
            if(photo==null && opening!=null) queuedSave=selected;
            else if(photo!=null) save(selected);
        }
    }
    private void loading(String message) {
        busy=message!=null;
        if(busy) waitText.setText(message);
        blocker.setVisibility(busy?View.VISIBLE:View.GONE);
    }
    private void load(Uri source) {
        if(busy)return;
        opening=source;
        loading("写真を読み込んでいます");
        worker.execute(()->{
            try {
                Photo loaded=Photo.read(getContentResolver(),source,getCacheDir());
                runOnUiThread(()->{
                    if (isFinishing() || isDestroyed()) return;
                    photo=loaded;
                    opening=null;
                    loading(null);
                    build();
                    Iris.enter(preview,dp(7),0);Iris.enter(panel,dp(18),50);
                    if(queuedSave!=null) {Uri u=queuedSave;queuedSave=null;save(u);}
                });
            } catch (Exception | OutOfMemoryError error) {
                runOnUiThread(()->{
                    if(isDestroyed())return;
                    opening=queuedSave=null;
                    loading(null);
                    goHome();
                    toast("読み込めませんでした。画像形式やRAWの圧縮方式を確認してください");
                });
            }
        });
    }
    private void save(Uri destination) {
        if(busy || photo==null)return;
        Edit export=new Edit(edit);
        Photo src=photo;
        loading("コピーを保存しています");
        worker.execute(()->{
            try {
                src.save(getContentResolver(),export,destination,fileName,percent->
                    runOnUiThread(()->{
                        if (busy && !isDestroyed()) waitText.setText(percent>=100
                            ? "JPEGを書き出しています" : "写真を処理しています  "+percent+"%");
                    }));
                runOnUiThread(()->{
                    if(isDestroyed())return;
                    saved=export;
                    loading(null);
                    preview.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                    toast(destination==null?"Pictures/YOHAKU に保存しました":"コピーを保存しました");
                });
            } catch (Exception | OutOfMemoryError error) {
                runOnUiThread(()->{
                    if(isDestroyed())return;
                    loading(null);
                    toast("保存できませんでした。空き容量や写真のサイズを確認してください");
                });
            }
        });
    }
    private void toast(String text) {Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
}
