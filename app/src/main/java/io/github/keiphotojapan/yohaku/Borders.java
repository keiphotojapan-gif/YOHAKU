package io.github.keiphotojapan.yohaku;

import android.graphics.*;
import java.util.Locale;

/** Ten presentation styles. Five treatments per style, with an adjustable mount. */
final class Borders {
    static final String[] GROUPS={"余白","細線","プリント","ギャラリー","撮影情報","ネガ","スライド","ラボ","ファインダー","作品票"};
    static final String[] NAMES=("なし 純白 墨色 象牙 錫 藍紙 銀線 金線 二重 黒縁 赤線 "+
        "速写 古写真 夜光 パール 珊瑚 展示 台紙 博物館 図録 収蔵 "+
        "標準 黒帯 写植 記録 白帯 35mm 反転 映写 焼付 深夜 "+
        "透過 陽画 雪面 黄昏 暗室 校正 検版 色見本 試し刷り 印画 "+
        "測距 四隅 焦点 目盛 赤点 署名 日付 索引 題名 奥付").split(" ");
    static final int[] PAPERS={0xffffffff,0xff111113,0xfff4ecda,0xffd6d5d1,0xff1b2936};
    static Rect area(int w,int h,Edit e){
        if(e.border==0)return new Rect(0,0,w,h);
        int g=(e.border-1)/5,v=(e.border-1)%5;
        float m=Math.min(w,h)*(.025f+.0011f*e.margin);
        float x=m,y=m,b=m;
        switch(g) {
            case 0: x=y=b=m*(.42f+v*.20f);break;
            case 1: x=y=b=m*(.50f+v*.11f);break;
            case 2: x=y=m*.75f;b=m*(2.4f+v*.22f);break;
            case 3: x=m*(1.4f+v*.2f);y=m*1.6f;b=m*2.5f;break;
            case 4: x=y=v==0||v==1?0:m*.5f;b=m+Math.min(w,h)*.054f;break;
            case 5: x=m*.38f;y=b=m*1.16f;break;
            case 6: x=m*1.33f;y=m;b=m*1.74f;break;
            case 7: x=m*.7f;y=m*.78f;b=m*1.9f;break;
            case 8: x=y=b=m*.55f;break;
            case 9: x=m;y=m;b=m*1.5f+Math.min(w,h)*.045f;break;
        }
        return new Rect(Math.round(x),Math.round(y),w-Math.round(x),h-Math.round(b));
    }
    static int color(Edit e) {
        if(e.border==0)return Color.WHITE;
        int g=(e.border-1)/5,v=(e.border-1)%5;
        if(g==5)return new int[]{0xff151312,0xff35201d,0xff111215,0xffe8decb,0xff081322}[v];
        if(g==6)return new int[]{0xfff4eee5,0xff191a1d,0xfff9f9fa,0xffedd1a5,0xff332d2e}[v];
        if(g==2 && v==4)return 0xffffe3d5;
        if(g==1&&v==0)return 0xff131315;
        return PAPERS[v];
    }
    static String or(String a,String b){return a==null||a.trim().isEmpty()?b:a.trim();}
    static void line(Canvas c,Paint p,String text,float x,float y,float width,float size,Paint.Align align){
        if(text.isEmpty())return;
        p.setStyle(Paint.Style.FILL);p.setTextAlign(align);p.setTextSize(size);
        float tw=p.measureText(text);
        if(tw>width)p.setTextSize(size*width/tw);
        c.drawText(text,x,y-(p.ascent()+p.descent())*.5f,p);
    }
    static void draw(Canvas c,int w,int h,Edit e,String[] meta){
        if(e.border==0)return;
        int g=(e.border-1)/5,v=(e.border-1)%5;
        Rect r=area(w,h,e);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        int bg=color(e),ink=Color.red(bg)>130?0xff222224:0xfff6f4ee;
        float u=Math.min(w,h)/1000f, bottom=h-r.bottom,cy=r.bottom+bottom*.50f;
        float font=Math.min(25*u,bottom*.26f);
        String title=or(e.signature,or(meta[0],"YOHAKU"));
        String info=or(meta[2],or(meta[1],or(meta[3],"")));
        String number=String.format(Locale.ROOT,"%02d",e.border);
        p.setColor(ink);
        if(g==0)return;
        if(g==1||g==3||g==6){
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1,u*(v==3?5:1.8f)));
            p.setColor(g==1?new int[]{0xffb9bec5,0xffc59c5c,ink,0xff101010,0xffff633c}[v]:ink);
            float pad=r.left*(g==3?.14f:.25f);
            c.drawRect(r.left-pad,r.top-pad,r.right+pad,r.bottom+pad,p);
            if(v==2||g==6)c.drawRect(r.left-pad*1.55f,r.top-pad*1.55f,r.right+pad*1.55f,r.bottom+pad*1.55f,p);
            p.setColor(ink);
            if(g==1)return;
        }
        p.setTypeface(v%2==0?Typeface.MONOSPACE:Typeface.SERIF);
        if(g==5){
            float pitch=w/(float)(18+v*2),dx=Math.min(pitch*.52f,r.top*.36f),dy=r.top*.37f;
            for(int i=0;i<18+v*2;i++){
                float x=(i+.5f)*pitch;
                for(float y:new float[]{r.top*.35f,h-r.top*.35f})
                    c.drawRoundRect(x-dx/2,y-dy/2,x+dx/2,y+dy/2,u*4,u*4,p);
            }
            p.setColor(v==3?ink:0xfff69b43);
            line(c,p,title,r.left,r.top*.77f,w*.47f,font*.8f,Paint.Align.LEFT);
            line(c,p,number+"  ▶",r.right,r.top*.77f,w*.2f,font*.8f,Paint.Align.RIGHT);
            line(c,p,info,r.right,h-r.top*.77f,w*.86f,font*.78f,Paint.Align.RIGHT);
        } else if(g==8){
            p.setStrokeWidth(Math.max(1,u*(v==1?4:2)));
            float d=Math.min(r.left*.46f,u*14);
            for(int i=0;i<4;i++){
                int sx=i%2==0?1:-1,sy=i<2?1:-1;
                float x=sx>0?r.left-d:r.right+d,y=sy>0?r.top-d:r.bottom+d;
                c.drawLine(x,y,x+sx*u*(18+v*6),y,p);
                c.drawLine(x,y,x,y+sy*u*(18+v*6),p);
            }
            if(v==3)for(int i=1;i<40;i++){
                float x=w*i/40f;c.drawLine(x,0,x,r.top*(i%5==0?.68f:.33f),p);
            }
            if(v==4||v==2){p.setColor(v==4?0xffff6538:ink);c.drawCircle(w*.5f,h-bottom*.5f,bottom*.16f,p);}
            if(v==0)line(c,p,info,w/2f,cy,w*.7f,bottom*.48f,Paint.Align.CENTER);
        } else if(g==4||g==9){
            float l=Math.max(r.left,28*u);
            if(v==2) {p.setStrokeWidth(2*u);c.drawLine(w*.45f,cy-bottom*.24f,w*.45f,cy+bottom*.24f,p);}
            if(v==3){
                line(c,p,title,w*.5f,cy-bottom*.14f,w*.8f,font,Paint.Align.CENTER);
                line(c,p,info,w*.5f,cy+bottom*.16f,w*.8f,font*.72f,Paint.Align.CENTER);
            }else{
                p.setTypeface(Typeface.create(g==9?"serif":"sans-serif-medium",g==9&&v==0?Typeface.ITALIC:Typeface.NORMAL));
                line(c,p,title,l,cy,(w-2*l)*.39f,font*1.18f,Paint.Align.LEFT);
                p.setTypeface(Typeface.MONOSPACE);
                String right=g==9&&v==1?or(meta[3],info):info;
                boolean two=v==4||v==0;
                line(c,p,right,w-l,cy+(two?font*.54f:0),(w-2*l)*.56f,font*.8f,Paint.Align.RIGHT);
                if(two)line(c,p,or(meta[1],or(meta[3],"")),w-l,cy-font*.54f,(w-2*l)*.56f,font*.72f,Paint.Align.RIGHT);
            }
        }else{
            if(g==7){
                int[] chips={0xff1b1b1b,0xff929292,0xfffafafa,0xffde5e47,0xffdfae54,0xff417f90};
                for(int i=0;i<6;i++){p.setColor(chips[(i+v)%6]);float x=r.right-(6-i)*23*u;
                    c.drawRect(x,cy-10*u,x+20*u,cy+10*u,p);}
                p.setColor(ink);line(c,p,title,r.left,cy,w*.56f,font,Paint.Align.LEFT);
                line(c,p,info,r.left,r.top*.5f,w*.7f,Math.min(font*.72f,r.top*.6f),Paint.Align.LEFT);
            }else{
                p.setTypeface(g==2?Typeface.create("serif",Typeface.ITALIC):g==3?Typeface.SERIF:Typeface.MONOSPACE);
                boolean onRight=v==1||v==4;
                float x=onRight?r.right:w*.5f;
                Paint.Align align=onRight?Paint.Align.RIGHT:Paint.Align.CENTER;
                line(c,p,title,x,cy-font*.35f,r.width()*.9f,font*1.22f,align);
                line(c,p,g==2?or(meta[3],info):info,x,cy+font*.98f,r.width()*.9f,font*.68f,align);
                if(g==6)line(c,p,"FRAME   /   "+number,r.left,r.top*.48f,w*.5f,Math.min(font*.75f,r.top*.55f),Paint.Align.LEFT);
            }
        }
    }
}
