package io.github.keiphotojapan.yohaku;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ColorSpace;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import java.io.File;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.function.IntConsumer;

/** Reads only the chosen content URI. No directory scans or persistent input copies. */
final class Photo {
    final Uri uri;
    final String[] meta=new String[4];
    boolean raw;
    File cacheDir;
    private static long rawLimit(){return Math.min(36000000,Runtime.getRuntime().maxMemory()/7);}

    final int rawWidth, rawHeight;
    final Bitmap preview;
    private final int exifTurns;
    private final boolean exifMirror;

    private Photo(Uri uri, int w, int h, int orientation, Bitmap preview) {
        this.uri = uri;
        rawWidth = w;
        rawHeight = h;
        this.preview = preview;
        switch (orientation) {
            case 5: case 6: exifTurns=1; break;
            case 3: case 4: exifTurns=2; break;
            case 7: case 8: exifTurns=3; break;
            default: exifTurns=0;
        }
        exifMirror = orientation==2 || orientation==4 || orientation==5 || orientation==7;
    }

    private static InputStream open(ContentResolver resolver, Uri uri) throws IOException {
        InputStream in = resolver.openInputStream(uri);
        if (in == null) throw new IOException("Input unavailable");
        return in;
    }

    private static BitmapFactory.Options options(int sample) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        o.inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB);
        return o;
    }
    static Photo read(ContentResolver resolver, Uri uri, File cacheDir) throws IOException {
        String[] meta=new String[4];
        int orientation=Metadata.read(resolver,uri,meta);
        if(Metadata.raw(resolver,uri)){
            File f=Metadata.spool(resolver,uri,cacheDir);
            try{
                int[] size=new int[2];
                Bitmap b=Engine.develop(f.getPath(),true,size,meta,rawLimit());
                if(b==null)throw new IOException("Unsupported RAW");
                if(Math.max(b.getWidth(),b.getHeight())>2200){
                    float scale=2100f/Math.max(b.getWidth(),b.getHeight());
                    Bitmap reduced=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*scale)),Math.max(1,Math.round(b.getHeight()*scale)),true);
                    if(reduced!=b)b.recycle();
                    b=reduced;
                }
                Photo p=new Photo(uri,size[0],size[1],1,b);
                p.raw=true;p.cacheDir=cacheDir;
                System.arraycopy(meta,0,p.meta,0,4);
                return p;
            }finally{f.delete();}
        }
        BitmapFactory.Options info = new BitmapFactory.Options();
        info.inJustDecodeBounds = true;
        try (InputStream in = open(resolver,uri)) {
            BitmapFactory.decodeStream(in, null, info);
        }
        int w=info.outWidth, h=info.outHeight;
        if (w < 1 || h < 1 || w > 100000 || h > 100000) throw new IOException("Invalid photo");
        int sample=1;
        while (Math.max(w,h)/sample > 2560 || (long)w*h/sample/sample > 4000000) sample*=2;
        try (InputStream in=open(resolver,uri)) {
            Bitmap b = BitmapFactory.decodeStream(in, null, options(sample));
            if (b==null) throw new IOException("Decode failed");
            Photo p=new Photo(uri,w,h,orientation,b);System.arraycopy(meta,0,p.meta,0,4);return p;
        }
    }

    int width(Edit e) { return (exifTurns+e.turns)%2==0 ? rawWidth : rawHeight; }
    int height(Edit e) { return (exifTurns+e.turns)%2==0 ? rawHeight : rawWidth; }
    float[] crop(Edit e) { return e.crop(width(e), height(e)); }

    int[] outputSize(Edit e) {
        float[] c = crop(e);
        if(e.border>0){
            Rect area=Borders.area(1000,1000,e);
            float base=Math.min(c[2]/area.width(),c[3]/area.height());
            c[2]+=base*(1000-area.width());
            c[3]+=base*(1000-area.height());
        }
        // Reserve headroom for the preview, encoder and source tile on lower-memory devices.
        long pixels = Math.min(36000000L, Runtime.getRuntime().maxMemory()/(e.extended()?10:6));
        double scale = Math.min(1, Math.sqrt(pixels / ((double)c[2]*c[3])));
        scale = Math.min(scale, 32760d/Math.max(c[2], c[3]));
        return new int[]{Math.max(1,(int)Math.round(c[2]*scale)), Math.max(1,(int)Math.round(c[3]*scale))};
    }

    /** Map physical file coordinates to an arbitrary target, with EXIF applied exactly once. */
    Matrix transform(Edit e, RectF dst) {
        float[] c=crop(e);
        Matrix m=new Matrix();
        m.setTranslate(-rawWidth/2f, -rawHeight/2f);
        m.postRotate(90 * ((exifTurns+(exifMirror ? -e.turns : e.turns)+4)%4));
        if (exifMirror != e.flip) m.postScale(-1, 1);
        m.postTranslate(width(e)/2f-c[0], height(e)/2f-c[1]);
        m.postScale(dst.width()/c[2], dst.height()/c[3]);
        m.postTranslate(dst.left, dst.top);
        return m;
    }

    void draw(Canvas canvas, RectF frame, Edit e, boolean original) {
        canvas.save();
        canvas.clipRect(frame);
        int w=Math.max(1,Math.round(frame.width())),h=Math.max(1,Math.round(frame.height()));
        canvas.translate(frame.left,frame.top);
        canvas.drawColor(Borders.color(e));
        Rect area=Borders.area(w,h,e);
        drawInner(canvas,new RectF(area),e,original);
        Borders.draw(canvas,w,h,e,meta);
        canvas.restore();
    }
    void drawInner(Canvas canvas, RectF frame,Edit e,boolean original){
        Paint p = paint(e, original);
        canvas.save();
        canvas.clipRect(frame);
        canvas.concat(transform(e,frame));
        canvas.drawBitmap(preview,null,new RectF(0,0,rawWidth,rawHeight),p);
        canvas.restore();
    }

    private static Paint paint(Edit e, boolean original) {
        Paint p=new Paint(Paint.FILTER_BITMAP_FLAG);
        if (!original && e.hasColorChanges()) p.setColorFilter(new ColorMatrixColorFilter(e.matrix()));
        return p;
    }

    private void render(ContentResolver resolver, Bitmap output, Edit e, IntConsumer progress) throws IOException {
        Canvas canvas = new Canvas(output);
        canvas.drawColor(Borders.color(e));
        Rect inside=Borders.area(output.getWidth(),output.getHeight(),e);
        canvas.save();
        canvas.clipRect(inside);
        canvas.drawColor(Color.WHITE);
        drawOutput(resolver,canvas,inside,e,progress);
        canvas.restore();
        Engine.finish(output,e,inside);
        Borders.draw(canvas,output.getWidth(),output.getHeight(),e,meta);
    }
    private void drawOutput(ContentResolver resolver,Canvas canvas,Rect inside,Edit e,IntConsumer progress) throws IOException{
        Paint p=paint(e,false);
        RectF frame = new RectF(inside);
        Matrix forward = transform(e,frame), inverse = new Matrix();
        if (!forward.invert(inverse)) throw new IOException("Invalid crop");
        RectF visible = new RectF();
        inverse.mapRect(visible, frame);
        canvas.concat(forward);
        int sample=1;
        while (Math.max(visible.width(),visible.height())/sample >= 2*Math.max(frame.width(),frame.height())) sample*=2;
        // Integer pixel copies and quarter turns do not need bilinear sampling.
        if (sample==1 && Math.abs(visible.width()-Math.round(visible.width()))<.001f
                && Math.abs(visible.height()-Math.round(visible.height()))<.001f
                && Math.abs(visible.left-Math.round(visible.left))<.001f
                && Math.abs(visible.top-Math.round(visible.top))<.001f
                && Math.max(visible.width(),visible.height())==Math.max(frame.width(),frame.height())) {
            p.setFilterBitmap(false);
        }
        if(raw){
            File f=Metadata.spool(resolver,uri,cacheDir);
            try{
                Bitmap b=Engine.develop(f.getPath(),false,new int[2],new String[4],rawLimit());
                if(b==null)throw new IOException("RAW export");
                progress.accept(70);
                canvas.drawBitmap(b,null,new RectF(0,0,rawWidth,rawHeight),p);
                b.recycle();
            }finally{f.delete();}
            return;
        }
        BitmapRegionDecoder decoder = null;
        if ((long)rawWidth*rawHeight > 6000000) {
            try (InputStream in=open(resolver,uri)) {
                decoder = BitmapRegionDecoder.newInstance(in, false);
            } catch (IOException | IllegalArgumentException ignored) {
                // Some system codecs only support a full decode.
            }
        }
        if (decoder == null) {
            try (InputStream in=open(resolver,uri)) {
                while ((long)rawWidth*rawHeight/sample/sample > Runtime.getRuntime().maxMemory()/10) sample*=2;
                if(sample>1) p.setFilterBitmap(true);
                Bitmap b = BitmapFactory.decodeStream(in,null,options(sample));
                if (b == null) throw new IOException("Cannot decode photo");
                canvas.drawBitmap(b, null, new RectF(0,0,rawWidth,rawHeight),p);
                b.recycle();
            }
            return;
        }
        // Decode only the intersection of the crop with the source. Overlap for bilinear filtering.
        try {
            final int step=1536*sample;
            int firstX=Math.max(0,(int)visible.left/step*step);
            int firstY=Math.max(0,(int)visible.top/step*step);
            int cols=(int)Math.ceil((Math.min(rawWidth,visible.right)-firstX)/step);
            int rows=(int)Math.ceil((Math.min(rawHeight,visible.bottom)-firstY)/step);
            int completed=0;
            for (int y=firstY;y<Math.min(rawHeight,visible.bottom);y+=step) {
                for (int x=firstX;x<Math.min(rawWidth,visible.right);x+=step) {
                    Rect area=new Rect(Math.max(0,x-sample),Math.max(0,y-sample),
                            Math.min(rawWidth,x+step+sample),Math.min(rawHeight,y+step+sample));
                    Bitmap tile=decoder.decodeRegion(area,options(sample));
                    if (tile==null) throw new IOException("Cannot decode tile");
                    canvas.save();
                    canvas.clipRect(x,y,x+step,y+step);
                    canvas.drawBitmap(tile,null,area,p);
                    canvas.restore();
                    tile.recycle();
                    progress.accept(++completed*91/Math.max(1,cols*rows));
                }
            }
        } finally {
            decoder.recycle();
        }
    }

    /** Android 10+ publishes a completed, new MediaStore entry. Older devices use Create Document. */
    void save(ContentResolver resolver, Edit e, Uri destination, String name, IntConsumer progress) throws IOException {
        int[] size = outputSize(e);
        Bitmap out=Bitmap.createBitmap(size[0],size[1], Bitmap.Config.ARGB_8888);
        Uri target = destination;
        boolean gallery = destination == null;
        boolean complete = false;
        try {
            render(resolver,out,e,progress);
            progress.accept(100);
            ContentValues values=new ContentValues();
            if (gallery && Build.VERSION.SDK_INT>=29) {
                values.put(MediaStore.Images.Media.DISPLAY_NAME,name);
                values.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
                values.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/YOHAKU");
                values.put(MediaStore.Images.Media.IS_PENDING,1);
                target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
            }
            if (target==null || target.equals(uri)) throw new IOException("No safe destination");
            try (OutputStream stream=resolver.openOutputStream(target,"w")) {
                if (stream==null || !out.compress(Bitmap.CompressFormat.JPEG,96,stream))
                    throw new IOException("Cannot write JPEG");
            }
            if (gallery && Build.VERSION.SDK_INT>=29) {
                values.clear();
                values.put(MediaStore.Images.Media.IS_PENDING,0);
                if (resolver.update(target,values,null,null)!=1) throw new IOException("Cannot publish");
            }
            complete=true;
        } finally {
            out.recycle();
            if (gallery && !complete && target!=null && !target.equals(uri)) {
                try { resolver.delete(target,null,null); } catch (RuntimeException ignored) {}
            }
        }
    }
}
