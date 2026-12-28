package io.github.keiphotojapan.yohaku;
import android.content.ContentResolver;
import android.database.Cursor;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.Locale;

final class Metadata {
    static boolean raw(ContentResolver r,Uri uri){
        String name=uri.getLastPathSegment();
        try(Cursor c=r.query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst())name=c.getString(0);
        }catch(RuntimeException ignored){}
        String type=r.getType(uri);
        return String.valueOf(name).toLowerCase(Locale.ROOT).matches(".*[.](arw|sr2|cr2|cr3|crw|dng|nef|nrw|raf|rw2|orf|pef|srw|raw|3fr|iiq|rwl|x3f)")||
                (type!=null && type.matches("image/.*(dng|raw|arw|cr2|cr3|nef|raf|orf|rw2).*"));
    }
    static int read(ContentResolver r,Uri uri,String[] m){
        try(InputStream in=r.openInputStream(uri)){
            ExifInterface ex=new ExifInterface(in);
            m[0]=ex.getAttribute("Model");m[1]=ex.getAttribute("LensModel");
            double mm=ex.getAttributeDouble("FocalLength",0),f=ex.getAttributeDouble("FNumber",0),
                    t=ex.getAttributeDouble("ExposureTime",0);
            int iso=ex.getAttributeInt("ISOSpeedRatings",ex.getAttributeInt("PhotographicSensitivity",0));
            m[2]=((mm>0?String.format(Locale.ROOT,"%.0fmm  ",mm):"")+(f>0?String.format(Locale.ROOT,"f/%.1f  ",f):"")
                    +(t<=0?"":t<.5?"1/"+Math.round(1/t)+"s  ":String.format(Locale.ROOT,"%.2fs  ",t))
                    +(iso>0?"ISO "+iso:"")).trim();
            String d=ex.getAttribute("DateTimeOriginal");
            if(d!=null && d.length()>=10)m[3]=d.substring(0,10).replace(':','.');
            return ex.getAttributeInt(ExifInterface.TAG_ORIENTATION,1);
        }catch(Exception ignored){return 1;}
    }
    static File spool(ContentResolver resolver,Uri uri,File dir) throws IOException{
        File f=File.createTempFile("raw-",".tmp",dir);
        try(InputStream in=resolver.openInputStream(uri);OutputStream out=new FileOutputStream(f)){
            if(in==null)throw new IOException();
            byte[] buffer=new byte[131072]; int n;long sum=0;
            while((n=in.read(buffer))!=-1){
                if((sum+=n)>512L*1024*1024)throw new IOException("Large RAW");
                out.write(buffer,0,n);
            }
            return f;
        }catch(IOException|RuntimeException err){f.delete();throw err;}
    }
}
