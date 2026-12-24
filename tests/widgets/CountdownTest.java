package com.toha.college;
import java.time.*;
import java.util.*;

public final class CountdownTest {
    static int checks;
    static WidgetAgenda.Lesson lesson(int day,String week,String name,String beg,String end){
        return new WidgetAgenda.Lesson(day,week,name,"310",LocalTime.parse(beg),LocalTime.parse(end));}
    static void eq(Object a,Object b){checks++;if(!Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
    static WidgetAgenda.Timer view(List<WidgetAgenda.Lesson> rows,ZonedDateTime z){
        return WidgetAgenda.countdown(WidgetAgenda.lessons(rows,z.toLocalDate(),z.toLocalTime()),z);}
    public static void main(String[] args){
        ZoneId zone=ZoneId.of("Europe/Moscow");LocalDate d=LocalDate.parse("2026-12-22");
        List<WidgetAgenda.Lesson> rows=Arrays.asList(lesson(2,"even","Информатика","09:00","10:30"),lesson(2,"all","Математика","10:40","12:10"),lesson(2,"odd","Музыка","09:00","10:30"));
        for(int s=0;s<24*3600;s++){
            ZonedDateTime z=d.atStartOfDay(zone).plusSeconds(s);WidgetAgenda.Timer t=view(rows,z);
            boolean live=s<12*3600+600;
            eq(t.runs(),live);
            if(live){
                int bound=s<9*3600?9*3600:s<10*3600+1800?10*3600+1800:s<10*3600+2400?10*3600+2400:12*3600+600;
                eq(t.targetEpochMillis-z.toInstant().toEpochMilli(),(long)(bound-s)*1000);
                eq(t.heading,s<9*3600||s>=10*3600+1800&&s<10*3600+2400?"ДО НАЧАЛА ПАРЫ":"ДО КОНЦА ПАРЫ");
                eq(t.subject,s<10*3600+1800?"Информатика":"Математика");
            }else eq(t.subject,"Музыка");
        }
        // At ISO week 53/1 adjacent odd weeks, next even-week class is week 2.
        ZonedDateTime w=LocalDate.parse("2020-12-29").atTime(10,30).atZone(zone);
        WidgetAgenda.Timer t=view(Collections.singletonList(lesson(2,"even","Физика","09:00","10:00")),w);
        eq(t.runs(),false);eq(t.face,"09:00");eq(t.subject,"Физика");
        eq(view(Collections.emptyList(),w).face,"Нет пар");
        // End instant across DST rollback uses current offset when wall time overlaps twice.
        ZoneId ny=ZoneId.of("America/New_York");
        ZonedDateTime overlap=LocalDateTime.parse("2026-11-01T01:15").atZone(ny).withLaterOffsetAtOverlap();
        WidgetAgenda.Timer dst=view(Collections.singletonList(lesson(7,"all","Семинар","01:00","01:30")),overlap);
        eq(dst.targetEpochMillis-overlap.toInstant().toEpochMilli(),900_000L);
        System.out.println("Countdown: "+checks+" checks passed");
    }
}
