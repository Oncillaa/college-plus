package com.toha.college;
import java.io.*;import java.net.URL;import java.nio.file.*;import java.lang.reflect.*;import java.security.*;import java.util.concurrent.atomic.*;
import android.content.Context;import android.net.Uri;
class VoiceQA {
static int tests;static void ok(boolean b){if(!b)throw new AssertionError("case "+tests);tests++;}
static String hash(byte[] d)throws Exception{StringBuilder s=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(d))s.append(String.format("%02x",b&255));return s.toString();}
static VoiceModels.Model model(byte[] b)throws Exception{Constructor<VoiceModels.Model> c=VoiceModels.Model.class.getDeclaredConstructor(String.class,String.class,String.class,long.class,String.class);c.setAccessible(true);return c.newInstance("test","test","test",b.length,hash(b));}
interface Op{void run()throws Exception;}
static void fail(Op o)throws Exception {try{o.run();}catch(IOException e){ok(true);return;}throw new AssertionError("unexpected pass");}
public static void main(String[] args)throws Exception{
 byte[] good="GGMLvalidfixture".getBytes("UTF-8");VoiceModels.Model m=model(good);Context c=new Context();c.d=Files.createTempDirectory("qa").toFile();Uri uri=new Uri(); AtomicBoolean cancel=new AtomicBoolean(); AtomicLong last=new AtomicLong();
 ok(VoiceModels.options().size()==2&&VoiceModels.options().get(0).bytes==77691713L&&VoiceModels.options().get(1).bytes==147951465L);
 c.resolver.data=good;VoiceModels.importModel(c,m,uri,cancel,(n,t)->last.set(n));ok(last.get()==good.length);ok(VoiceModels.installed(c,m));ok(java.util.Arrays.equals(Files.readAllBytes(VoiceModels.file(c,m).toPath()),good));
 ok(VoiceModels.file(c,m).delete());ok(!VoiceModels.installed(c,m));c.resolver.data="GGMLwrongfixture".getBytes("UTF-8");ok(c.resolver.data.length==good.length);fail(()->VoiceModels.importModel(c,m,uri,cancel,null));ok(!VoiceModels.file(c,m).exists());
 c.resolver.data=new byte[good.length-1];fail(()->VoiceModels.importModel(c,m,uri,cancel,null));c.resolver.data=new byte[good.length+1];fail(()->VoiceModels.importModel(c,m,uri,cancel,null));
 c.resolver.data=good;cancel.set(true);fail(()->VoiceModels.importModel(c,m,uri,cancel,null));cancel.set(false);
 fail(()->VoiceModels.importModel(c,m,uri,cancel,(n,t)->{if(n==0)cancel.set(true);}));cancel.set(false);ok(!new File(VoiceModels.file(c,m).getParentFile(),m.name+".part").exists());
 uri.scheme="file";fail(()->VoiceModels.importModel(c,m,uri,cancel,null));uri.scheme="content";VoiceModels.importModel(c,m,uri,cancel,null);ok(VoiceModels.installed(c,m));
 ok(VoiceModels.trusted(new URL("https://huggingface.co/safe")));ok(VoiceModels.trusted(new URL("https://us.aws.cdn.hf.co/path")));ok(!VoiceModels.trusted(new URL("http://huggingface.co/path")));ok(!VoiceModels.trusted(new URL("https://huggingface.co.evil.example/path")));ok(!VoiceModels.trusted(new URL("https://u@huggingface.co/path")));ok(!VoiceModels.trusted(new URL("https://evil.example:443/a")));ok(!VoiceModels.trusted(new URL("https://hf.co:8443/path")));System.out.println("PASS "+tests+" model checks");
}}
