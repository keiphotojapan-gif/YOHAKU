package io.github.keiphotojapan.yohaku;

import java.util.Arrays;

/** Independent of the Android view hierarchy. Positions are in the upright, rotated photo. */
final class Edit implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    static final int EXPOSURE = 0, CONTRAST = 1, SATURATION = 2, WARMTH = 3, TINT = 4, FADE = 5;
    static final String[] TOOLS = {"露出", "コントラスト", "彩度", "色温度", "色かぶり", "フェード"};
    static final String[] LOOKS = {"標準", "淡色", "琥珀", "青藍", "白黒"};
    private static final int[][] PRESETS = {
        {0, 0, 0, 0, 0, 0}, {12,-12,-20,6,4,20}, {4,15,-10,38,5,10},
        {-3,12,-18,-34,-9,15}, {3,26,-100,0,0,8}
    };
    static final String[] RATIOS = {"元の比率", "1:1", "4:5", "3:2", "16:9", "9:16"};
    private static final float[] AR = {0, 1, 4f/5f, 1.5f, 16f/9f, 9f/16f};

    final int[] values = new int[TOOLS.length];
    int look, amount = 100, turns, ratio;
    boolean flip;
    float zoom = 1, x = .5f, y = .5f;

    Edit() {}
    Edit(Edit source) {
        System.arraycopy(source.values, 0, values, 0, values.length);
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
        return Arrays.equals(values, e.values) && look == e.look && amount == e.amount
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
        float[] a = new float[values.length];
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
