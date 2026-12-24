package com.toha.college;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.UUID;

/** An external camera can write only the single random JPEG for which it has an Android URI grant. */
public final class ScanPhotoProvider extends ContentProvider {
    static File dir(Context c){ return new File(c.getCacheDir(),"scan-captures"); }
    static Uri create(Context c)throws IOException{
        File d=dir(c);if(!d.isDirectory()&&!d.mkdirs())throw new IOException();
        File[] old=d.listFiles();if(old!=null)for(File f:old)if(f.lastModified()<System.currentTimeMillis()-86400000L) f.delete();
        String name=UUID.randomUUID()+".jpg";File f=new File(d,name);
        if(!f.createNewFile())throw new IOException();
        return new Uri.Builder().scheme("content").authority(c.getPackageName()+".scanphoto").appendPath("capture").appendPath(name).build();
    }
    static File file(Context c,Uri uri)throws FileNotFoundException{
        if(uri==null||!c.getPackageName().concat(".scanphoto").equals(uri.getAuthority())||uri.getPathSegments().size()!=2
                ||!"capture".equals(uri.getPathSegments().get(0)))throw new FileNotFoundException();
        String name=uri.getLastPathSegment();
        if(name==null||!name.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg"))throw new FileNotFoundException();
        File f=new File(dir(c),name);if(!f.isFile())throw new FileNotFoundException();return f;
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){return "image/jpeg";}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!("r".equals(mode)||"w".equals(mode)||"rw".equals(mode)||"wt".equals(mode)||"rwt".equals(mode)))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(getContext(),uri),ParcelFileDescriptor.parseMode(mode));
    }
    @Override public Cursor query(Uri uri,String[] cols,String sel,String[] args,String order){
        if(cols==null)cols=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor out=new MatrixCursor(cols);try{File f=file(getContext(),uri);Object[] row=new Object[cols.length];for(int i=0;i<cols.length;i++){if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))row[i]="Снимок.jpg";else if(OpenableColumns.SIZE.equals(cols[i]))row[i]=f.length();}out.addRow(row);}catch(FileNotFoundException ignored){}return out;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String sel,String[] args){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String sel,String[] args){throw new UnsupportedOperationException();}
}
