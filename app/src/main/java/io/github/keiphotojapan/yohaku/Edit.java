package io.github.keiphotojapan.yohaku;

import java.util.Arrays;

/** Independent of the Android view hierarchy. Positions are in the upright, rotated photo. */
final class Edit implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    static final int EXPOSURE = 0, CONTRAST = 1, SATURATION = 2, WARMTH = 3, TINT = 4, FADE = 5;
    static final String[] TOOLS = {
        "露光量","コントラスト","彩度","色温度","色かぶり","フェード",
        "ハイライト","シャドウ","白レベル","黒レベル","自然な彩度","テクスチャ","明瞭度","かすみの除去",
        "周辺光量","粒子","シャープ","ノイズ軽減","カラーノイズ","歪曲補正","色収差","傾き","垂直","水平",
        "暗部","中間調","明部","暗部の色相","暗部の彩度","中間の色相","中間の彩度","明部の色相","明部の彩度",
        "赤・色相","赤・彩度","赤・輝度","橙・色相","橙・彩度","橙・輝度","黄・色相","黄・彩度","黄・輝度",
        "緑・色相","緑・彩度","緑・輝度","水・色相","水・彩度","水・輝度","青・色相","青・彩度","青・輝度",
        "紫・色相","紫・彩度","紫・輝度","桃・色相","桃・彩度","桃・輝度",
        "赤・暗部","赤・中間","赤・明部","緑・暗部","緑・中間","緑・明部","青・暗部","青・中間","青・明部",
        "半径","細部","マスキング","粒径","粗さ","中心点","ぼかし","真円度",
        "上から","下から","円形","中心 X","中心 Y","範囲","ぼかし幅"
    };
    static boolean positive(int i) {return i==5 || (i>=15&&i<=18) || (i>=27&&i<=32) || i==68;}
    static final String[] SERIES={"銀塩","淡光","琥珀","寒色","花霞","深緑","夜景","鮮彩","空気","退色"};
    static final String[] LOOKS=("標準 薄墨 鉛筆 銀粒 黒曜 暗室 白絹 曇天 朝露 羽衣 粉雪 麦秋 夕凪 蜂蜜 灯火 茜雲 氷河 青磁 水面 群青 蒼月 桜貝 藤色 紅茶 紅梅 薔薇 苔雨 若葉 木陰 竹林 翠玉 薄暮 残照 宵闇 夜汽車 深夜 杏色 珊瑚 真夏 火花 極彩 雲海 海風 白昼 水平線 晴天 古紙 記憶 乾板 遠景 残像").split(" ");
    static final int[][] PRESETS=Palette.RECIPES;
    int border=0, margin=50;
    String signature="";
    boolean extended() {
        for(int i=6;i<values.length;i++) if(values[i]!=0) return true;
        return false;
    }
    static final String[] RATIOS = {"元の比率", "1:1", "4:5", "3:2", "16:9", "9:16"};
    private static final float[] AR = {0, 1, 4f/5f, 1.5f, 16f/9f, 9f/16f};

    final int[] values = new int[TOOLS.length];
    int look, amount = 100, turns, ratio;
    boolean flip;
    float zoom = 1, x = .5f, y = .5f;

    Edit() {}
    Edit(Edit source) {
        System.arraycopy(source.values, 0, values, 0, values.length);
        border=source.border; margin=source.margin; signature=source.signature;
        look = source.look;
        amount = source.amount;
        turns = source.turns;
        ratio = source.ratio;
        flip = source.flip;
        zoom = source.zoom;
        x = source.x;
        y = source.y;
    }
    boolean same(Edit e) {
        return border==e.border && signature.equals(e.signature) && margin==e.margin && Arrays.equals(values, e.values) && look == e.look && amount == e.amount
            && turns == e.turns && flip == e.flip && ratio == e.ratio
            && x == e.x && y == e.y && zoom == e.zoom;
    }
    void resetFrame() {
        zoom = 1;
        x = y = .5f;
    }
    void rotate() {
        turns = (turns + (flip ? 3 : 1)) % 4;
        float old = x;
        x = 1 - y;
        y = old;
    }
    void mirror() {
        flip = !flip;
        x = 1 - x;
    }
    static float bound(float value, float low, float high) {
        return Math.max(low, Math.min(high, value));
    }

    /** Exact crop in upright image pixels, before resampling. */
    float[] crop(int w, int h) {
        float r = ratio == 0 ? (float) w / h : AR[ratio];
        float cw = Math.min(w, h * r) / zoom;
        float ch = Math.min(h, w / r) / zoom;
        float left = bound(w * x - cw / 2, 0, w - cw);
        float top = bound(h * y - ch / 2, 0, h - ch);
        return new float[]{left, top, cw, ch};
    }
    void constrain(int w, int h) {
        float[] r = crop(w, h);
        x = (r[0] + r[2] * .5f) / w;
        y = (r[1] + r[3] * .5f) / h;
    }

    boolean hasColorChanges() {
        if (look!=0 && amount>0) return true;
        for (int value : values) if (value!=0) return true;
        return false;
    }

    /** One 4x5 transform, shared by the live GPU preview and full-size software export. */
    float[] matrix() {
        float[] a = new float[6];
        for (int i=0; i<a.length; i++) a[i]=(values[i] + PRESETS[look][i] * (amount / 100f)) / 100f;
        float sat = Math.max(0, 1 + a[SATURATION]);
        float contrast = 1 + .72f * a[CONTRAST];
        float gain = (float) Math.pow(2, a[EXPOSURE]);
        float lift = .28f * a[FADE];
        float[] gains = {1 + .21f * a[WARMTH] + .08f * a[TINT], 1 - .16f * a[TINT],
                         1 - .22f * a[WARMTH] + .08f * a[TINT]};
        float[] luma = {.2126f, .7152f, .0722f};
        float[] out = new float[20];
        for (int i=0; i<3; i++) {
            float slope = gain * contrast * gains[i] * (1 - lift);
            for (int j=0; j<3; j++) out[i*5+j] = slope * (luma[j]*(1-sat) + (i==j ? sat : 0));
            out[i*5+4] = 118 * (1-contrast) * (1-lift) + 255 * lift;
        }
        out[18] = 1;
        return out;
    }
}
