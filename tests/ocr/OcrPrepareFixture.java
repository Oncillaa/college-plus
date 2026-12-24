package com.toha.college;
import java.io.*;
import java.nio.file.*;

final class OcrPrepareFixture {
    static void pgm(OcrPage p,String path)throws IOException{
        try(OutputStream o=Files.newOutputStream(Paths.get(path))){
            o.write(("P5\n"+p.w+" "+p.h+"\n255\n").getBytes("US-ASCII"));o.write(p.a);
        }
    }
    public static void main(String[] args)throws Exception{
        int w=Integer.parseInt(args[1]),h=Integer.parseInt(args[2]);
        OcrPage p=new OcrPage(w,h,Files.readAllBytes(Paths.get(args[0])));
        OcrPage enhanced=p.uplift(0).enhance();double tilt=enhanced.skew();
        enhanced=enhanced.deskew(tilt);pgm(p,args[3]);pgm(enhanced,args[4]);pgm(enhanced.binary(),args[5]);
        System.out.printf(java.util.Locale.ROOT,"%.2f",tilt);
    }
}
