package com.toha.college;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Extracts suggestions from ONE person's two-column extract, never chooses a student in a group table.
 * Unknown/ambiguous layouts intentionally return nothing. No file IO, persistence or network access.
 * The caller must display editable suggestions and obtain an explicit Save. */
public final class GradeReportParser {
    private GradeReportParser() {}
    private static final Map<String,String> SUBJECTS=new LinkedHashMap<>();
    private static void subject(String label,String... aliases){
        SUBJECTS.put(GradeReports.key(label),label);for(String s:aliases)SUBJECTS.put(GradeReports.key(s),label);
    }
    static {
        subject("Математика","матем.","матем");subject("Физика");subject("Информатика","информ.");
        subject("Введение в специальность","введ. в спец.","введ.в спец.","введение в спец.");
        subject("Единый классный час","классный час");subject("ОБЗР","основы безопасности и защиты родины");
        subject("ОБЖ","основы безопасности жизнедеятельности");subject("Химия");subject("История");
        subject("История России");subject("Всеобщая история");subject("Обществознание","обществозн.");
        subject("Биология");subject("Физкультура","физическая культура","физра","физ-ра");subject("География");
        subject("Русский язык","рус. яз.","русск. яз.","русск.яз.");subject("Литература");
        subject("Английский язык","англ. яз.","англ. язык");subject("Иностранный язык");
        subject("Алгебра");subject("Геометрия");subject("Экономика");subject("Право");subject("Психология");
        subject("Философия");subject("Основы философии");subject("Основы финансовой грамотности");
        subject("Финансовая грамотность");subject("Техническая механика");subject("Инженерная графика");
        subject("Электротехника");subject("Материаловедение");subject("Безопасность жизнедеятельности","бжд");
        subject("Программирование");subject("Основы программирования");subject("Базы данных");
        subject("Операционные системы");subject("Компьютерные сети");subject("Охрана труда");
        subject("Индивидуальный проект");subject("Учебная практика");subject("Производственная практика");
        subject("Дискретная математика");subject("Теория вероятностей");subject("Математический анализ");
        subject("Немецкий язык");subject("Французский язык");subject("Экология");subject("Астрономия");
    }
    private static final Pattern IDENTITY=Pattern.compile("(?iu)(?:\\bф\\s*\\.?\\s*и\\s*\\.?\\s*о(?:\\b|\\.)|фамили|имя студента|обучающ|список студ|список групп|табельный номер|личный номер|студбилет|student\\s*name|student\\s*id|surname)");
    private static final Pattern TITLE=Pattern.compile("(?iu)(?:(?:моя|личная|ежемесячная|сводная|месячная|экзаменационная) )?(?:ведомость(?: успеваемости)?|табель успеваемости|оценки)(?: (?:за )?(?:[а-яё]+[.]? [0-9]{4}|[0-9]{4}-[0-9]{2}|[0-9]{2}[./-][0-9]{4}))?");
    private static String stripped(String s){
        String t=s.replace('\u00a0',' ').replace('\u202f',' ').trim();
        if(t.length()>=2&&t.charAt(0)=='"'&&t.charAt(t.length()-1)=='"')t=t.substring(1,t.length()-1).replace("\"\"","\"").trim();
        return t;
    }
    private static String subjectName(String s){
        String t=GradeReports.key(stripped(s)).replaceFirst("^[0-9]{1,2}[.)]\\s+","");
        return SUBJECTS.get(t);
    }
    private static boolean subjectHeading(String s){
        String k=GradeReports.key(stripped(s));return k.equals("предмет")||k.equals("дисциплина")||k.equals("учебный предмет")||k.equals("учебная дисциплина")||k.equals("название предмета");
    }
    private static boolean gradeHeading(String s){
        String k=GradeReports.key(stripped(s));return k.equals("оценка")||k.equals("отметка")||k.equals("итог")||k.equals("итоговая оценка")||k.equals("результат");
    }
    // A real CSV/TSV cell splitter. Quotes are honoured; a third column disqualifies the whole statement.
    private static ArrayList<String> cells(String s){
        ArrayList<String> a=new ArrayList<>();StringBuilder b=new StringBuilder();boolean quoted=false,closed=false;
        for(int i=0;i<s.length();i++){
            char ch=s.charAt(i);
            if(ch=='"'){
                if(quoted && i+1<s.length()&&s.charAt(i+1)=='"'){b.append('"');i++;continue;}
                if(quoted){quoted=false;closed=true;continue;}
                if(closed||b.toString().trim().length()>0)return null;quoted=true;continue;
            }
            if(!quoted&&(ch=='\t'||ch==','||ch==';'||ch==':'||ch=='|')){
                a.add(b.toString().trim());if(a.size()>1)return null;b.setLength(0);closed=false;continue;
            }
            if(closed && !Character.isWhitespace(ch))return null;
            b.append(ch);
        }
        if(quoted)return null;a.add(b.toString().trim());return a;
    }
    private static GradeReports.Row inline(String line){
        String k=GradeReports.key(line).replaceFirst("^[0-9]{1,2}[.)]\\s+","");
        for(Map.Entry<String,String> e:SUBJECTS.entrySet()){
            String name=e.getKey();if(!k.startsWith(name)||k.length()<=name.length())continue;
            char ch=k.charAt(name.length());if(!Character.isWhitespace(ch)&&ch!='–'&&ch!='—'&&ch!='-')continue;
            String val=k.substring(name.length()).trim().replaceFirst("^[-–—]\\s*","");
            String g=GradeReports.normalizeGrade(val);
            if(!g.isEmpty())return new GradeReports.Row(e.getValue(),g);
        }
        return null;
    }
    private static String identity(String s){
        return GradeReports.key(stripped(s)).replaceAll("\\s+"," ").replace('‑','-');
    }
    private static boolean nameMatches(String wanted,String candidate){
        String n=identity(candidate);
        if(!n.matches("[\\p{L}]+(?:[-'][\\p{L}]+)*(?: [\\p{L}]+(?:[-'][\\p{L}]+)*){1,2}"))return false;
        String[] parts=wanted.split(" ");return wanted.equals(n)||(parts.length==2&&n.startsWith(wanted+" "));
    }
    private static String columnLabel(String s){
        String k=GradeReports.key(stripped(s)).replaceAll("\\s+"," ")
                .replaceFirst("^(?:оуп|од|бд|пд|оп|уд|сг|дп|ен)[. -]*[0-9]{1,2}[. :–-]*","").trim();
        if(k.equals("введ.в спец")||k.equals("введ. в спец")||k.equals("введ.в специальность"))return "Введение в специальность";
        if(k.equals("ин.яз.")||k.equals("иностр. язык")||k.equals("иностр.яз."))return "Иностранный язык";
        return subjectName(k);
    }
    // Require subject column headings. Even a 16-cell headerless row might be from another template.
    // Missing trailing cells are blanks, but no intervening empty cell is dropped or shifted.
    public static String selectStudentRow(String tsv,String name){
        if(tsv==null||name==null||tsv.length()>240000||name.length()>140)return "";
        String wanted=identity(name);
        if(!wanted.matches("[\\p{L}]+(?:[-'][\\p{L}]+)*(?: [\\p{L}]+(?:[-'][\\p{L}]+)*){1,2}"))return "";
        String[] lines=tsv.replace("\r\n","\n").replace('\r','\n').replace("\uFEFF","").split("\n",-1);
        if(lines.length>5000)return "";
        String[] cols=null,result=null,resultCols=null;
        boolean anyHead=false; int matches=0;
        for(String line:lines){
            if(line.length()>6000)return "";String[] fields=line.split("\t",-1);
            int n=fields.length;while(n>0&&fields[n-1].trim().isEmpty())n--;
            if(n<2)continue;
            String h=identity(fields[1]).replace(".","").replace(" ","");
            boolean namedHeader=h.startsWith("фио")||h.startsWith("фамилияимя")||h.startsWith("фамилия,имя");
            // Merged header may put № and ФИО on the line above the subject headings.
            boolean lowerHeader=fields[0].trim().isEmpty()&&fields[1].trim().isEmpty();
            if(namedHeader||lowerHeader){
                // Only use worksheets where column 2 is explicitly the person's name.
                if(namedHeader){anyHead=true;cols=null;}
                if(!anyHead||n<3)continue;
                String[] headers=new String[n];java.util.HashSet<String> seen=new java.util.HashSet<>();
                boolean good=true;
                for(int i=2;i<n;i++){String v=columnLabel(fields[i]);if(v==null||!seen.add(v)){good=false;break;}headers[i]=v;}
                if(good)cols=headers;else if(namedHeader)cols=null;
                continue;
            }
            if(nameMatches(wanted,fields[1])){
                matches++;if(matches!=1||cols==null||!fields[0].trim().matches("[0-9]{1,4}[.]?")||n>cols.length)return "";
                result=fields;resultCols=cols;
            }
        }
        if(matches!=1||result==null||resultCols==null)return "";
        StringBuilder safe=new StringBuilder();
        for(int i=2;i<resultCols.length;i++){
            String val=i<result.length?stripped(result[i]):"";
            String nk=GradeReports.key(val);
            if(nk.isEmpty()||nk.equals("-")||nk.equals("—")||nk.equals("–")||nk.equals("н/а")||nk.equals("нет оценки"))continue;
            String g=GradeReports.normalizeGrade(val);if(g.isEmpty())return "";
            if(safe.length()>0)safe.append('\n');safe.append(resultCols[i]).append(": ").append(g);
        }
        return safe.toString();
    }
    public static ArrayList<GradeReports.Row> parse(String text){
        ArrayList<GradeReports.Row> none=new ArrayList<>();
        if(text==null||text.length()>65536||IDENTITY.matcher(text).find())return none;
        String[] lines=text.replace("\r\n","\n").replace('\r','\n').replace("\uFEFF","").split("\n",-1);
        if(lines.length>512)return none;
        Map<String,GradeReports.Row> accepted=new LinkedHashMap<>();String pending=null;
        for(String raw:lines){
            String line=raw.replace('\u00a0',' ').replace('\u202f',' ').replaceAll("^ +| +$","");if(line.trim().isEmpty())continue;
            if(line.length()>600)return none;
            String sub=null,g="";
            ArrayList<String> a=cells(line);if(a==null)return none;
            if(a.size()==2){
                if(pending!=null)return none;
                if(subjectHeading(a.get(0))&&gradeHeading(a.get(1)))continue;
                sub=subjectName(a.get(0));
                if(sub==null)return none; // Do not mistake surnames or numbered group rows for disciplines.
                g=GradeReports.normalizeGrade(a.get(1));
                if(g.isEmpty()){
                    // A missing result or ungraded subject is not a grade. Multiple marks cannot identify a student.
                    String ignored=GradeReports.key(a.get(1));
                    if(ignored.isEmpty()||ignored.equals("-")||ignored.equals("—")||ignored.equals("н/а")||ignored.equals("нет оценки"))continue;
                    return none;
                }
            }else if(pending!=null){
                g=GradeReports.normalizeGrade(a.get(0));if(g.isEmpty())return none;sub=pending;pending=null;
            }else{
                String t=a.get(0), k=GradeReports.key(t);
                if(TITLE.matcher(k).matches()||(k.matches("(?:предмет|дисциплина) (?:оценка|отметка|итог)")))continue;
                if(subjectHeading(t)||gradeHeading(t))continue;
                pending=subjectName(t);
                if(pending!=null)continue;
                GradeReports.Row pair=inline(t);if(pair==null)return none;
                sub=pair.subject;g=pair.grade;
            }
            GradeReports.Row prior=accepted.get(sub);
            if(prior!=null&&!prior.grade.equals(g))return none; // Could be two students' excerpts; never pick a winner.
            accepted.put(sub,new GradeReports.Row(sub,g));
            if(accepted.size()>GradeReports.MAX_ROWS)return none;
        }
        if(pending!=null)return none;
        return new ArrayList<>(accepted.values());
    }
}
