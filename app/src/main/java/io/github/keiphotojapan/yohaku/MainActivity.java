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
import android.widget.ImageView;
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
            tool=state.getInt("tool");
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
            state.putInt("tool",tool);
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
        tab=tool=0;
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
        v.setOnClickListener(view->{if(!busy)f.run();});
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
    private void home() {
        LinearLayout body=row(!wide);
        body.setPadding(dp(22),dp(6),dp(22),dp(6));
        root.addView(body,MATCH_PARENT,MATCH_PARENT);
        LinearLayout actions=wide ? row(true) : body;
        LinearLayout brand=row(false);
        ImageView logo=new ImageView(this);
        logo.setImageResource(R.drawable.icon);
        brand.addView(logo,dp(40),dp(40));
        space(brand,7,0);
        TextView word=label("YOHAKU",20,WHITE,true);
        word.setLetterSpacing(.24f);
        brand.addView(word,WRAP_CONTENT,MATCH_PARENT);
        actions.addView(brand,MATCH_PARENT,dp(wide?72:78));
        Uri sample=Uri.parse("android.resource://"+getPackageName()+"/"+R.drawable.coast);
        ImageView art=new ImageView(this);
        art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        art.setImageResource(R.drawable.coast);
        art.setContentDescription("海沿いの列車のサンプル写真を編集");
        art.setOnClickListener(v->{if(!busy)load(sample);});
        flex(body,art,1);
        if (wide) {
            space(body,20,0);
            flex(body,actions,1);
        }
        space(actions,0,wide?14:24);
        LinearLayout select=row(false);
        select.addView(new Glyph(this,Glyph.PICTURE,BG,dp(21)),dp(24),MATCH_PARENT);
        space(select,9,0);
        select.addView(label("写真を選ぶ",16,BG,true),WRAP_CONTENT,MATCH_PARENT);
        button(select,"写真を選ぶ",WHITE,28,this::pick);
        int maxWidth=Math.min(dp(390),dp(getResources().getConfiguration().screenWidthDp-44));
        addCenter(actions,select,wide?MATCH_PARENT:maxWidth,dp(52));
        LinearLayout sampleButton=row(false);
        sampleButton.addView(label("サンプルで試す",13,GREY,false),WRAP_CONTENT,MATCH_PARENT);
        space(sampleButton,5,0);
        sampleButton.addView(new Glyph(this,Glyph.ARROW,GREY,dp(16)),dp(18),MATCH_PARENT);
        button(sampleButton,"サンプルで試す",0,26,()->load(sample));
        actions.addView(sampleButton,dp(190),dp(54));
        space(actions,0,wide?0:8);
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
        refresh();
    }
    void refresh() {
        if (preview==null || photo==null) return;
        preview.invalidate();
        int[] size=photo.outputSize(edit);
        dimensions.setText(size[0]+" × "+size[1]);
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
        loading("写真を開いています");
        worker.execute(()->{
            try {
                Photo loaded=Photo.read(getContentResolver(),source);
                runOnUiThread(()->{
                    if (isFinishing() || isDestroyed()) return;
                    photo=loaded;
                    opening=null;
                    loading(null);
                    build();
                    if(queuedSave!=null) {Uri u=queuedSave;queuedSave=null;save(u);}
                });
            } catch (Exception | OutOfMemoryError error) {
                runOnUiThread(()->{
                    if(isDestroyed())return;
                    opening=queuedSave=null;
                    loading(null);
                    goHome();
                    toast("この写真を開けませんでした。別の写真を選んでください");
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
