package com.toha.college;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.Files;
import java.util.zip.*;

/** JVM checks of the format readers, no real people or reports required. */
public final class GradeReportImportChecks {
    private static void same(String actual,String expected){if(!expected.equals(actual))throw new AssertionError("Unexpected content");}
    private static void add(ZipOutputStream z,String path,String body)throws IOException{
        z.putNextEntry(new ZipEntry(path));z.write(body.getBytes(StandardCharsets.UTF_8));z.closeEntry();
    }
    private static File fixture(boolean withDtd)throws IOException{
        File file=Files.createTempFile("fictional-report-",".xlsx").toFile();
        try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(file))){
            add(z,"xl/workbook.xml","<workbook xmlns:r='urn:relationships'><sheets><sheet name='Первый' r:id='a'/>"+
                "<sheet name='Скрытый' state='hidden' r:id='b'/><sheet name='Второй' r:id='c'/></sheets></workbook>");
            add(z,"xl/_rels/workbook.xml.rels","<Relationships><Relationship Id='a' Type='urn:fixture/worksheet' Target='worksheets/sheet1.xml'/>"+
                "<Relationship Id='b' Type='urn:fixture/worksheet' Target='worksheets/hidden.xml'/>"+
                "<Relationship Id='c' Type='urn:fixture/worksheet' Target='/xl/worksheets/sheet2.xml'/></Relationships>");
            add(z,"xl/sharedStrings.xml","<sst><si><r><t>Ма</t></r><r><t>тематика</t></r></si></sst>");
            add(z,"xl/worksheets/sheet1.xml",(withDtd?"<!DOCTYPE worksheet>":"")+"<worksheet><sheetData>"+
                "<row><c r='A1' t='s'><v>0</v></c><c r='C1'><f>2+2</f><v>4</v></c></row>"+
                "<row hidden='1'><c r='A2'><v>0</v></c></row>"+
                "<row><c r='B3' t='inlineStr'><is><t>Русский язык</t></is></c><c r='C3'><v>5</v></c></row>"+
                "</sheetData></worksheet>");
            add(z,"xl/worksheets/sheet2.xml","<worksheet><sheetData><row><c t='inlineStr'><is><t>Физика</t></is></c><c><v>5</v></c></row></sheetData></worksheet>");
        }
        return file;
    }
    public static void main(String[] args)throws Exception{
        same(GradeReportImport.plain("Предмет;Оценка\r\n\"Текст; пример\";5".getBytes("windows-1251"),true,false),"Предмет\tОценка\nТекст; пример\t5");
        same(GradeReportImport.plain("A,B\n\"один, два\nтри\",5".getBytes("UTF-8"),true,false),"A\tB\nодин, два три\t5");
        same(GradeReportImport.plain("\ufeff\tФизика\t5\n".getBytes("UTF-8"),false,true),"\tФизика\t5\n");
        same(GradeReportImport.plain("1,5 ; примечание".getBytes("UTF-8"),false,false),"1,5 ; примечание");
        String grid=GradeReportImport.plain(("№;ФИО;Математика;Физика\n"+
            "1;Строка Один;2;3\n2;Строка Два;5;4").getBytes("windows-1251"),true,false);
        same(GradeReportParser.selectStudentRow(grid,"Строка Два"),"Математика: 5\nФизика: 4");
        same(GradeReportParser.selectStudentRow(grid+"\n3\tСтрока Два\t2\t3","Строка Два"),"");
        File f=fixture(false);try{same(GradeReportImport.xlsx(f),"Математика\t\t4\n\tРусский язык\t5\n\nФизика\t5");}finally{f.delete();}
        File d=fixture(true);try{try{GradeReportImport.xlsx(d);throw new AssertionError("unexpected doctype");}catch(IOException ok){}}finally{d.delete();}
        System.out.println("Grade report format checks passed (CSV/TSV/TXT, Windows-1251/UTF-8, XLSX shared/inline/cached/sparse/hidden/DTD).");
    }
}
