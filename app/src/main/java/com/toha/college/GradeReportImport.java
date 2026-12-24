package com.toha.college;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

import java.io.*;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.parsers.SAXParserFactory;

/** One-shot import. No grade, name, URI, or report content is logged or saved to app data. */
public final class GradeReportImport {
    private GradeReportImport() {}
    private static final int MIB=1024*1024, MAX_FILE=25*MIB, MAX_TEXT=200_000;
    private static final String LIMIT="Ведомость слишком большая. Выбери один лист или выдели строки своей группы.";
    private static final String TYPES="Поддерживаются PDF, XLSX, CSV, TSV, TXT и фото JPEG, PNG или WebP.";
    private static final String EMPTY="Текст не найден. Попробуй более чёткий снимок или экспорт таблицы в XLSX/CSV.";
    private static final String NOT_FOUND="Не удалось уверенно сопоставить твоё имя и оценки. Проверь имя или выбери файл, в котором оставлена только твоя строка.";
    private static final String UNSUPPORTED="Этот формат не поддерживается. "+TYPES;
    private static void interrupted() throws InterruptedIOException {
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Импорт прерван.");
    }
    private static void append(StringBuilder out,String s)throws IOException {
        if(s.length()>MAX_TEXT-out.length())throw new IOException(LIMIT);
        out.append(s);
    }

    /** Call on a worker thread with the URI returned by Android's document picker. */
    public static String read(Context c,Uri uri)throws IOException {return readImpl(c,uri,null);}
    /** For a whole-group report, never falls back to returning names or another student's cells. */
    public static String readForStudent(Context c,Uri uri,String student)throws IOException {
        if(student==null||student.trim().isEmpty()||student.length()>160)throw new IOException("Введи фамилию и имя, как в ведомости.");
        return readImpl(c,uri,student.trim());
    }
    private static String readImpl(Context c,Uri uri,String student)throws IOException {
        if(c==null||uri==null||!ContentResolver.SCHEME_CONTENT.equalsIgnoreCase(uri.getScheme()))
            throw new IOException("Выбери ведомость через системное окно файлов.");
        ContentResolver resolver=c.getContentResolver();
        String name="",mime="";
        try{
            try(Cursor cur=resolver.query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
                if(cur!=null&&cur.moveToFirst()){
                    int col=cur.getColumnIndex(OpenableColumns.DISPLAY_NAME),sz=cur.getColumnIndex(OpenableColumns.SIZE);
                    if(col>=0&&!cur.isNull(col))name=cur.getString(col);
                    if(sz>=0&&!cur.isNull(sz)&&cur.getLong(sz)>MAX_FILE)throw new IOException("Максимальный размер файла: 25 МБ.");
                }
            }
        }catch(RuntimeException ignored){/* Metadata is optional. Actual bytes are always bounded. */}
        try{String m=resolver.getType(uri);if(m!=null)mime=m.toLowerCase(Locale.ROOT);}catch(RuntimeException ignored){}
        String lower=name==null?"":name.toLowerCase(Locale.ROOT);
        File tmp=null;
        try(InputStream source=resolver.openInputStream(uri)){
            if(source==null)throw new IOException("Не удалось открыть выбранный файл.");
            BufferedInputStream in=new BufferedInputStream(source);in.mark(32);
            byte[] head=new byte[16];int n=0,r;
            while(n<head.length&&(r=in.read(head,n,head.length-n))!=-1){if(r==0)break;n+=r;}
            in.reset();
            if(n==0)throw new IOException("Файл пуст.");
            boolean pdf=prefix(head,n,0x25,0x50,0x44,0x46,0x2d);
            boolean zip=prefix(head,n,0x50,0x4b,3,4);
            boolean img=prefix(head,n,0xff,0xd8,0xff)||prefix(head,n,0x89,0x50,0x4e,0x47,13,10,26,10)||
                    (prefix(head,n,0x52,0x49,0x46,0x46)&&n>=12&&head[8]=='W'&&head[9]=='E'&&head[10]=='B'&&head[11]=='P');
            if(lower.endsWith(".xls")||prefix(head,n,0xd0,0xcf,0x11,0xe0))
                throw new IOException("Старый или защищённый файл Excel не читается. Сохрани незашифрованную копию как XLSX или CSV.");
            if(lower.endsWith(".docx")||lower.endsWith(".doc")||mime.contains("wordprocessingml"))
                throw new IOException("Документ Word не поддерживается. Сохрани его как PDF или скопируй таблицу в CSV.");
            String result;
            if(pdf||zip||img){
                // All source bytes go to an anonymous app-private file: remove its directory
                // entry BEFORE copying. Android releases it even if the process is killed.
                File dir=new File(c.getCacheDir(),"grade-import");
                if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Не удалось подготовить временную папку.");
                tmp=File.createTempFile("sheet-",".tmp",dir);
                try(ParcelFileDescriptor keep=ParcelFileDescriptor.open(tmp,ParcelFileDescriptor.MODE_READ_WRITE);
                    OutputStream out=new FileOutputStream(tmp)){
                    if(!tmp.delete())throw new IOException("Не удалось создать приватную временную копию.");
                    copy(in,out,MAX_FILE,"Максимальный размер файла: 25 МБ.");out.flush();
                    File handle=new File("/proc/self/fd/"+keep.getFd());
                    if(pdf)result=pdf(c,handle,student);
                    else if(zip)result=xlsx(handle,student);
                    else {
                        Bitmap b=null;try{b=ScanOcr.load(handle,0);result=student==null?ocr(c,b):matched(c,b,student);}
                        catch(IOException e){if("image".equals(e.getMessage()))throw new IOException("Не удалось прочитать изображение. Попробуй JPEG или PNG.",e);throw e;}
                        finally{if(b!=null&&!b.isRecycled())b.recycle();}
                    }
                }
            }else{
                boolean plain=lower.endsWith(".csv")||lower.endsWith(".tsv")||lower.endsWith(".txt")||mime.startsWith("text/");
                if(!plain&&(!lower.isEmpty()&&lower.lastIndexOf('.')>=0||mime.startsWith("image/")||mime.contains("pdf")||mime.contains("spreadsheet")))throw new IOException(UNSUPPORTED);
                ByteArrayOutputStream data=new ByteArrayOutputStream();copy(in,data,MIB,"Текстовый файл слишком большой. Экспортируй только нужные строки.");
                result=personal(plain(data.toByteArray(),lower.endsWith(".csv")||mime.contains("csv"),lower.endsWith(".tsv")||mime.contains("tab-separated")),student);
            }
            if(result==null)throw new IOException(NOT_FOUND);
            if(result.length()>MAX_TEXT)throw new IOException(LIMIT);
            if(result.trim().isEmpty())throw new IOException(student==null?EMPTY:NOT_FOUND);
            return result;
        }catch(SecurityException e){throw new IOException("Доступ к файлу закрыт. Выбери его заново; защищённый PDF нужно сохранить без пароля.",e);}
        catch(FileNotFoundException e){throw new IOException("Файл больше не доступен. Выбери его заново.",e);}
        catch(OutOfMemoryError e){throw new IOException("Не хватает памяти. Выбери одну страницу или более маленькое изображение.",e);}
        finally{if(tmp!=null&&tmp.exists())tmp.delete();}
    }

    private static String personal(String text,String student)throws IOException{
        if(student==null)return text;
        String s=GradeReportParser.selectStudentRow(text,student);
        if(s==null||s.trim().isEmpty())throw new IOException(NOT_FOUND);
        return s;
    }
    private static String matched(Context c,Bitmap b,String student)throws IOException{
        interrupted();
        try{return GradeGridReader.extract(c,b,student);}
        catch(LinkageError|RuntimeException e){throw new IOException("Распознавание таблицы недоступно. Выбери XLSX, CSV или TXT.",e);}
    }
    private static boolean prefix(byte[] b,int length,int... signature){if(length<signature.length)return false;
        for(int i=0;i<signature.length;i++)if((b[i]&255)!=signature[i])return false;return true;}
    private static int copy(InputStream in,OutputStream out,int limit,String msg)throws IOException{
        int count=0,n;byte[] buf=new byte[16384];
        while((n=in.read(buf))!=-1){interrupted();if(n>limit-count)throw new IOException(msg);count+=n;out.write(buf,0,n);}return count;
    }
    private static String ocr(Context c,Bitmap b)throws IOException{
        interrupted();
        try{return ScanOcr.recognize(c,b);}
        catch(IOException e){throw new IOException("Не удалось распознать текст на телефоне. Попробуй экспорт таблицы в CSV.",e);}
        catch(LinkageError|RuntimeException e){throw new IOException("Распознавание изображений недоступно на этом устройстве. Используй XLSX, CSV или TXT.",e);}
    }
    private static String pdf(Context c,File f,String student)throws IOException{
        try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);PdfRenderer doc=new PdfRenderer(fd)){
            if(doc.getPageCount()>6)throw new IOException("В PDF больше 6 страниц. Сохрани нужную страницу или раздели ведомость.");
            StringBuilder result=new StringBuilder();
            for(int i=0;i<doc.getPageCount();i++){interrupted();
                try(PdfRenderer.Page page=doc.openPage(i)){
                    int w=page.getWidth(),h=page.getHeight();if(w<=0||h<=0)throw new IOException("Не удалось определить размер страницы PDF.");
                    double scale=Math.min(3.0,Math.min(2600.0/Math.max(w,h),Math.sqrt(3500000.0/((double)w*h))));
                    int width=Math.max(1,(int)Math.floor(w*scale)),height=Math.max(1,(int)Math.floor(h*scale));
                    Bitmap b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
                    try{b.eraseColor(Color.WHITE);page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        String s=student==null?ocr(c,b):matched(c,b,student);
                        if(s!=null&&!s.trim().isEmpty()){
                            if(student!=null&&result.length()>0)throw new IOException("В PDF несколько подходящих строк. Выбери одну страницу с нужным месяцем.");
                            if(result.length()>0)append(result,"\n\n");append(result,s);
                        }
                    }finally{b.recycle();}
                }
            }
            return result.toString();
        }catch(SecurityException e){throw new IOException("PDF защищён паролем. Нужна незашифрованная копия.",e);}
        catch(IllegalArgumentException|IllegalStateException e){throw new IOException("Не удалось открыть страницы PDF. Попробуй пересохранить файл.",e);}
    }
    private static String decode(byte[] b,int pos,Charset cs)throws CharacterCodingException{
        return cs.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b,pos,b.length-pos)).toString();
    }
    static String plain(byte[] b,boolean csv,boolean tsv)throws IOException{
        String s;
        try{
            if(prefix(b,b.length,0xff,0xfe))s=decode(b,2,StandardCharsets.UTF_16LE);
            else if(prefix(b,b.length,0xfe,0xff))s=decode(b,2,StandardCharsets.UTF_16BE);
            else if(prefix(b,b.length,0xef,0xbb,0xbf))s=decode(b,3,StandardCharsets.UTF_8);
            else try{s=decode(b,0,StandardCharsets.UTF_8);}catch(CharacterCodingException e){s=decode(b,0,Charset.forName("windows-1251"));}
        }catch(CharacterCodingException e){throw new IOException("Кодировка текста не распознана. Сохрани таблицу как CSV в UTF-8.",e);}
        if(s.length()>MAX_TEXT)throw new IOException(LIMIT);
        s=s.replace("\r\n","\n").replace('\r','\n');
        for(int i=0;i<s.length();i++){char ch=s.charAt(i);if((ch<32&&ch!='\t'&&ch!='\n')||ch==127)throw new IOException(UNSUPPORTED);}
        if(!csv&&!tsv)return s;
        char delimiter='\t';
        if(!tsv){
            int semi=0,comma=0,tabs=0,rows=0;boolean quoted=false;
            for(int i=0;i<s.length()&&rows<12;i++){
                char ch=s.charAt(i);if(ch=='"'){if(quoted&&i+1<s.length()&&s.charAt(i+1)=='"'){i++;continue;}quoted=!quoted;}
                else if(!quoted){if(ch==';')semi++;else if(ch==',')comma++;else if(ch=='\t')tabs++;else if(ch=='\n')rows++;}
            }
            delimiter=tabs>semi&&tabs>comma?'\t':semi>0&&semi>=comma?';':',';
        }
        StringBuilder out=new StringBuilder();boolean quoted=false,cellStart=true;
        for(int i=0;i<s.length();i++){
            char ch=s.charAt(i);
            if(quoted){if(ch=='"'){if(i+1<s.length()&&s.charAt(i+1)=='"'){out.append('"');i++;}else quoted=false;}
                else out.append(ch=='\n'||ch=='\t'?' ':ch);}
            else if(cellStart&&ch=='"'){quoted=true;cellStart=false;}
            else if(ch==delimiter){out.append('\t');cellStart=true;}
            else if(ch=='\n'){out.append('\n');cellStart=true;}
            else {out.append(ch=='\t'?' ':ch);cellStart=false;}
        }
        if(quoted)throw new IOException("В CSV не закрыты кавычки. Проверь файл или выбери копию в XLSX.");
        return out.toString();
    }

    private static final String ZIP_ERR="Повреждённая или слишком сложная книга XLSX. Сохрани нужный лист в CSV.";
    private static final String XML_ERR="Некорректная структура листа XLSX. Попробуй пересохранить его в CSV.";
    private static final int XML_MAX=5*MIB, XML_TOTAL=18*MIB;
    private static int u16(byte[] b,int at){return (b[at]&255)|((b[at+1]&255)<<8);}
    // The JDK builds a central-directory index before ZipFile exposes size(). Preflight EOCD.
    private static void preflight(File file)throws IOException{
        try(RandomAccessFile r=new RandomAccessFile(file,"r")){
            int l=(int)Math.min(r.length(),65557);byte[] b=new byte[l];r.seek(r.length()-l);r.readFully(b);
            for(int i=l-22;i>=0;i--)if(b[i]==80&&b[i+1]==75&&b[i+2]==5&&b[i+3]==6&&u16(b,i+20)==l-i-22){
                if(u16(b,i+4)!=0||u16(b,i+6)!=0||u16(b,i+8)!=u16(b,i+10)||u16(b,i+10)>1024)throw new IOException(ZIP_ERR);
                long size=(u16(b,i+12)|(long)u16(b,i+14)<<16),offset=(u16(b,i+16)|(long)u16(b,i+18)<<16);
                if(size>MIB||size+offset!=r.length()-(l-i))throw new IOException(ZIP_ERR);
                return;
            }
        }
        throw new IOException(ZIP_ERR);
    }
    private static void part(ZipFile zip,String path,int[] budget,DefaultHandler handler)throws IOException{
        interrupted();ZipEntry en=zip.getEntry(path);
        if(en==null)throw new IOException(XML_ERR);
        long size=en.getSize(),stored=en.getCompressedSize();
        if(size<0||stored<0||size>XML_MAX||size>budget[0]||(size>MIB&&size>250L*Math.max(stored,1)))throw new IOException(ZIP_ERR);
        byte[] raw;try(InputStream in=zip.getInputStream(en);ByteArrayOutputStream o=new ByteArrayOutputStream((int)Math.min(size,65536))){
            int n=copy(in,o,Math.min(XML_MAX,budget[0]),ZIP_ERR);budget[0]-=n;
            if(size!=n)throw new IOException(ZIP_ERR);raw=o.toByteArray();
        }
        String xml;
        try{
            if(prefix(raw,raw.length,0xff,0xfe))xml=decode(raw,2,StandardCharsets.UTF_16LE);
            else if(prefix(raw,raw.length,0xfe,0xff))xml=decode(raw,2,StandardCharsets.UTF_16BE);
            else xml=decode(raw,prefix(raw,raw.length,0xef,0xbb,0xbf)?3:0,StandardCharsets.UTF_8);
        }catch(CharacterCodingException e){throw new IOException(XML_ERR,e);}
        // Decode into a StringReader first so alternate XML encodings cannot evade this gate.
        // OOXML requires neither DTD nor custom entity declarations; never follow external sources.
        if(xml.indexOf("<!DOCTYPE")>=0||xml.indexOf("<!ENTITY")>=0||xml.indexOf('\0')>=0)throw new IOException(XML_ERR);
        try{
            SAXParserFactory factory=SAXParserFactory.newInstance();factory.setNamespaceAware(true);factory.setValidating(false);
            XMLReader reader=factory.newSAXParser().getXMLReader();
            for(String key:new String[]{"http://xml.org/sax/features/external-general-entities","http://xml.org/sax/features/external-parameter-entities","http://apache.org/xml/features/nonvalidating/load-external-dtd"})
                try{reader.setFeature(key,false);}catch(SAXException ignored){/* DTD is already rejected before parsing. */}
            reader.setEntityResolver((pub,sys)->{throw new SAXException(XML_ERR);});
            reader.setErrorHandler(handler);
            // Bound complexity even in parts not consumed directly (styles, drawing metadata).
            reader.setContentHandler(new DefaultHandler(){
                int depth,count;
                @Override public void startElement(String uri,String local,String q,Attributes a)throws SAXException{
                    if(++depth>64||++count>350000||a.getLength()>128||Thread.currentThread().isInterrupted())throw new SAXException(XML_ERR);
                    handler.startElement(uri,local,q,a);
                }
                @Override public void endElement(String uri,String local,String q)throws SAXException{handler.endElement(uri,local,q);depth--;}
                @Override public void characters(char[] b,int off,int len)throws SAXException{handler.characters(b,off,len);}
            });
            reader.parse(new InputSource(new StringReader(xml)));
        }catch(Exception e){throw new IOException(XML_ERR,e);}
    }
    private static String attr(Attributes a,String k){for(int i=0;i<a.getLength();i++)if(k.equals(a.getLocalName(i)))return a.getValue(i);return "";}
    private static String flat(String s){return s.replace('\t',' ').replace('\r',' ').replace('\n',' ');}
    private static String cleanTarget(String value)throws IOException{
        try{
            URI u=new URI(value);
            if(u.isAbsolute()||u.getAuthority()!=null||u.getQuery()!=null||u.getFragment()!=null||value.indexOf('\\')>=0||value.indexOf('%')>=0)throw new IOException(XML_ERR);
            String abs=new URI("/xl/workbook.xml").resolve(u).normalize().getPath();
            if(abs==null||!abs.startsWith("/xl/worksheets/")||!abs.endsWith(".xml"))throw new IOException(XML_ERR);
            return abs.substring(1);
        }catch(java.net.URISyntaxException e){throw new IOException(XML_ERR,e);}
    }
    // Safe offline extraction, also used by the JVM fixture tests. Never writes archive entries.
    static String xlsx(File f)throws IOException{return xlsx(f,null);}
    private static String xlsx(File f,String student)throws IOException{
        preflight(f);
        try(ZipFile zip=new ZipFile(f)){
            if(zip.size()>1024)throw new IOException(ZIP_ERR);
            if(zip.getEntry("xl/workbook.xml")==null)throw new IOException("Это не книга XLSX. "+TYPES);
            HashSet<String> seen=new HashSet<>();
            Enumeration<? extends ZipEntry> entries=zip.entries();
            while(entries.hasMoreElements()){
                String nm=entries.nextElement().getName();
                if(nm.length()>512||!seen.add(nm))throw new IOException(ZIP_ERR);
            }
            int[] budget={XML_TOTAL};List<String> ids=new ArrayList<>(),strings=new ArrayList<>();
            Map<String,String> sheets=new HashMap<>();
            part(zip,"xl/workbook.xml",budget,new DefaultHandler(){
                @Override public void startElement(String u,String l,String q,Attributes a)throws SAXException{
                    if(!"sheet".equals(l))return;
                    String state=attr(a,"state");if("hidden".equals(state)||"veryHidden".equals(state))return;
                    String id=attr(a,"id");if(id.isEmpty()||ids.size()>=48)throw new SAXException(XML_ERR);ids.add(id);
                }
            });
            part(zip,"xl/_rels/workbook.xml.rels",budget,new DefaultHandler(){
                @Override public void startElement(String u,String l,String q,Attributes a)throws SAXException{
                    if(!"Relationship".equals(l)||!attr(a,"Type").endsWith("/worksheet")||"External".equalsIgnoreCase(attr(a,"TargetMode")))return;
                    try{String key=attr(a,"Id");if(sheets.put(key,cleanTarget(attr(a,"Target")))!=null)throw new SAXException(XML_ERR);}
                    catch(IOException e){throw new SAXException(e);}
                }
            });
            if(zip.getEntry("xl/sharedStrings.xml")!=null)part(zip,"xl/sharedStrings.xml",budget,new DefaultHandler(){
                StringBuilder value;boolean text=false;int phon=0,total=0;
                @Override public void startElement(String u,String l,String q,Attributes a)throws SAXException{
                    if("si".equals(l)){if(value!=null||strings.size()>=60000)throw new SAXException(XML_ERR);value=new StringBuilder();}
                    else if("rPh".equals(l))phon++;
                    else if("t".equals(l)&&value!=null&&phon==0)text=true;
                }
                @Override public void characters(char[] b,int start,int len)throws SAXException{if(text){if(len>32768-value.length()||(total+=len)>MIB)throw new SAXException(XML_ERR);value.append(b,start,len);}}
                @Override public void endElement(String u,String l,String q)throws SAXException{
                    if("t".equals(l))text=false;
                    else if("rPh".equals(l))phon--;
                    else if("si".equals(l)){if(value==null)throw new SAXException(XML_ERR);strings.add(flat(value.toString()));value=null;}
                }
            });
            StringBuilder output=new StringBuilder();int populated=0;
            for(String id:ids){String path=sheets.get(id);if(path==null)continue; // e.g. chart sheet, not a worksheet
                int before=output.length();
                Table table=new Table(strings,output);part(zip,path,budget,table);
                if(output.length()>before&&++populated>1&&student!=null)
                    throw new IOException("В книге несколько заполненных листов. Сохрани нужный лист отдельно, чтобы не перепутать месяцы и заголовки.");
            }
            return personal(output.toString(),student);
        }catch(java.util.zip.ZipException e){throw new IOException(ZIP_ERR,e);}
    }
    private static int column(String ref)throws SAXException{
        int i=0,n=0;for(;i<ref.length();i++){
            char c=ref.charAt(i);if(c<'A'||c>'Z')break;if(n>16384)throw new SAXException(XML_ERR);n=n*26+c-'A'+1;
        }
        if(i==0||i==ref.length())throw new SAXException(XML_ERR);
        return n-1;
    }
    private static final class Table extends DefaultHandler{
        final List<String> shared;final StringBuilder out;
        final TreeMap<Integer,String> fields=new TreeMap<>();
        boolean sheetData=false,row=false,hidden=false,cell=false,inline=false,onText=false,onValue=false,formula=false,firstRow=true;
        int col=-1,cells=0,rows=0,phon=0;String type="";final StringBuilder buf=new StringBuilder();
        Table(List<String>s,StringBuilder o){shared=s;out=o;}
        @Override public void startElement(String u,String l,String q,Attributes a)throws SAXException{
            if("sheetData".equals(l)){sheetData=true;return;}if(!sheetData)return;
            if("row".equals(l)){if(++rows>30000||row)throw new SAXException(XML_ERR);row=true;hidden="1".equals(attr(a,"hidden"))||"true".equals(attr(a,"hidden"));fields.clear();col=-1;}
            else if(row&&!hidden&&"c".equals(l)){
                if(cell||++cells>125000)throw new SAXException(XML_ERR);
                cell=true;String ref=attr(a,"r");col=ref.isEmpty()?col+1:column(ref);
                type=attr(a,"t");buf.setLength(0);inline=false;onText=false;onValue=false;formula=false;phon=0;
            }else if(cell){
                if("f".equals(l))formula=true;
                else if("is".equals(l))inline=true;
                else if("rPh".equals(l))phon++;
                else if("t".equals(l)&&inline&&phon==0)onText=true;
                else if("v".equals(l))onValue=true;
            }
        }
        @Override public void characters(char[] b,int start,int len)throws SAXException{
            if(cell&&(onValue||onText)&&!formula){if(len>32768-buf.length())throw new SAXException(XML_ERR);buf.append(b,start,len);}
        }
        @Override public void endElement(String u,String l,String q)throws SAXException{
            if("sheetData".equals(l)){sheetData=false;return;}if(!sheetData)return;
            if(cell){
                if("f".equals(l))formula=false;else if("v".equals(l))onValue=false;else if("t".equals(l))onText=false;
                else if("rPh".equals(l))phon--;else if("is".equals(l))inline=false;
                else if("c".equals(l)){cell=false;String v=buf.toString();
                    if("s".equals(type)&&!v.trim().isEmpty()){try{int n=Integer.parseInt(v.trim());v=shared.get(n);}catch(RuntimeException e){throw new SAXException(XML_ERR);}}
                    else if("b".equals(type)&&!v.isEmpty())v="1".equals(v)?"ИСТИНА":"ЛОЖЬ";
                    if(!v.trim().isEmpty()){if(col<0||col>=512||fields.put(col,flat(v))!=null)throw new SAXException(XML_ERR);}
                }
            }
            if("row".equals(l)){row=false;if(fields.isEmpty()||hidden)return;
                try{
                    if(out.length()>0)append(out,firstRow?"\n\n":"\n");firstRow=false;
                    int last=fields.lastKey();for(int i=0;i<=last;i++){if(i>0)append(out,"\t");String v=fields.get(i);if(v!=null)append(out,v);}
                }catch(IOException e){throw new SAXException(e);}
            }
        }
    }
}
