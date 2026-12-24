package com.toha.college;

import java.util.ArrayList;

/** JVM test; uses SDK android.jar for signatures only. No student data/fixtures are written. */
public final class GradeReportTest {
    private static int checks=0;
    private static void ok(boolean v,String name){checks++;if(!v)throw new AssertionError(name);}
    private static ArrayList<GradeReports.Row> parse(String text){return GradeReportParser.parse(text);}
    private static void no(String text){ok(parse(text).isEmpty(),"ambiguous input must be empty");}
    public static void main(String[] args) {
        ArrayList<GradeReports.Row> r=parse("Ведомость за декабрь 2026\nПредмет;Оценка\n1. Физика;4\nМатематика:5\nХимия\tнезачёт\nИстория\n1\nАлгебра — зачтено\nФизика:4\nБиология:—\nГеография\t");
        ok(r.size()==5,"recognized, preserved order, skipped blanks and deduplicated");
        ok(r.get(2).grade.equals("незачёт")&&r.get(3).grade.equals("1")&&r.get(4).grade.equals("зачёт"),"canonical results");
        ok(parse("\"Русский язык\",\"4\"").size()==1,"quoted CSV");
        no("ФИО\tФизика\tАлгебра\nДемонстрационный Студент\t4\t5");
        no("Петров Иван:4\nФизика:4");
        no("Математика:5\nМатематика:3\nИстория:5");
        no("Математика\t5\t4");no("Физика 5 4");no("Математика:\n4");no("Информатика 6");
        String header="№\tФ.И.О.\tРусский язык\tЛитература\tИностранный язык\tМатематика\tИнформатика\tИстория\tОбществознание\tГеография\tФизика\tХимия\tБиология\tФизическая культура\tОБЗР\tВведение в специальность";
        String row="4\tТестов Пример Петрович\t5\t\t4\t4\t5\t\t5\t3\t3\t3\t\t\t\t4";
        String other="3\tДругой Пример Петрович\t5\t5\t4\t4\t5\t5\t5\t3\t3\t3\t\t\t\t4";
        String target="Тестов Пример";
        String chosen=GradeReportParser.selectStudentRow(header+"\n"+other+"\n"+row,target);
        r=parse(chosen);ok(r.size()==9,"all and only nine nonempty physical cells");
        ok(!chosen.contains("Тестов")&&!chosen.contains("Другой")&&!chosen.contains("Литература")&&!chosen.contains("История"),"no identities, empty or other-student cells");
        ok(r.get(2).subject.equals("Математика")&&r.get(8).subject.equals("Введение в специальность"),"sparse mapping");
        GradeReports.Report dec=new GradeReports.Report();dec.rows=r;dec.month="2026-12";
        ok(GradeReports.valid(dec)&&"4,00".equals(GradeReports.average(dec)),"sample monthly average");
        ok(GradeReportParser.selectStudentRow(row,target).isEmpty(),"require headings");
        ok(GradeReportParser.selectStudentRow(header+"\n"+row+"\n"+row,target).isEmpty(),"duplicate student forbidden");
        ok(GradeReportParser.selectStudentRow(header+"\n"+row,"Тестов").isEmpty(),"require two exact name components");
        ok(GradeReportParser.selectStudentRow(header+"\n"+row,"Пример Тестов").isEmpty(),"no fuzzy match");
        ok(GradeReportParser.selectStudentRow(header+"\n"+row.replace("Пример","Примеры"),target).isEmpty(),"no prefix match");
        ok(GradeReportParser.selectStudentRow(header.replace("Литература","Биология")+"\n"+row,target).isEmpty(),"duplicate subject headings");
        String reordered="№\tФамилия, имя\tМатематика\tГеография\tФизика\n7\tТестов Пример\t3\t\t4";
        ok(GradeReportParser.selectStudentRow(reordered,target).equals("Математика: 3\nФизика: 4"),"use labels, not absolute positions");
        String merged="№\tФИО\n\t\tИстория\tГеография\n7\tТестов Пример\t4";
        ok(GradeReportParser.selectStudentRow(merged,target).equals("История: 4"),"merged heading and trailing blanks");
        ok(!GradeReports.validMonth("2026-13")&&!GradeReports.validMonth("0000-01")&&GradeReports.validMonth("2026-01"),"month validation");
        GradeReports.Report custom=new GradeReports.Report();custom.rows.add(new GradeReports.Row("Прикладная эпиграфика","зачёт"));
        ok(GradeReports.valid(custom)&&"—".equals(GradeReports.average(custom)),"custom subject allowed, no numeric average");
        custom.kind="semester";ok(GradeReports.valid(custom),"semester valid");custom.kind="year";ok(!GradeReports.valid(custom),"unrecognised kind rejected");
        custom.kind="month";custom.rows.add(new GradeReports.Row("прикладная ЭПИГРАФИКА","1"));ok(!GradeReports.valid(custom),"duplicate subject");
        System.out.println("GradeReportTest: "+checks+" checks passed");
    }
}
