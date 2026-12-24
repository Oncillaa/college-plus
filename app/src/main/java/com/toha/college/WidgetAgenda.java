package com.toha.college;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Pure projections shared by all widget instances. ISO weeks, phone local time. */
final class WidgetAgenda {
    private WidgetAgenda() {}
    static final Locale RU = new Locale("ru");
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM", RU);
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    static final class Lesson {
        final int day; final String week, subject, room; final LocalTime start,end;
        Lesson(int day,String week,String subject,String room,LocalTime start,LocalTime end) {
            this.day=day;this.week=week;this.subject=subject;this.room=room;this.start=start;this.end=end;
        }
    }
    static final class Task {
        final String title,subject; final LocalDate due;
        Task(String title,String subject,LocalDate due) {this.title=title;this.subject=subject;this.due=due;}
    }
    static final class Slot {
        final Lesson lesson; final LocalDate date;
        Slot(Lesson lesson,LocalDate date){this.lesson=lesson;this.date=date;}
    }
    static final class Card {
        String tag="",title="",meta="",more="";
        Slot first; boolean live; // canonical projection for the live timer and schedule card
        int until=-1; // local minute of next visible transition today; midnight handled separately
    }
    static LocalTime time(String input){
        try{return LocalTime.parse(input);}catch(DateTimeParseException|NullPointerException e){return null;}
    }
    static LocalDate date(String input){
        try{return LocalDate.parse(input);}catch(DateTimeParseException|NullPointerException e){return null;}
    }
    static String when(LocalDate d,LocalDate now){
        if(now.equals(d))return "Сегодня";
        if(now.plusDays(1).equals(d))return "Завтра";
        if(now.minusDays(1).equals(d))return "Вчера";
        return DATE.format(d);
    }
    static String room(String s) {
        String t=s.trim();if(t.isEmpty())return "";
        return t.matches("(?iu)^(ауд|каб|зал|корп|онлайн|лаборатория|мастерская).*$")?t:"ауд. "+t;
    }
    static boolean match(Lesson l,LocalDate d){
        return l.day==d.getDayOfWeek().getValue() && ("all".equals(l.week)
              || ((d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)%2==0)?"even":"odd").equals(l.week));
    }
    static int minute(LocalTime t){return t.getHour()*60+t.getMinute();}
    static Card lessons(List<Lesson> input,LocalDate now,LocalTime clock){
        Card c=new Card(); List<Slot> next=new ArrayList<>();LocalTime t=clock.withSecond(0).withNano(0);
        // Includes ISO week 53 followed by week 1 (both odd); do not assume strict alternation.
        for(int i=0;i<=28;i++){
            LocalDate d=now.plusDays(i); List<Slot> daily=new ArrayList<>();
            for(Lesson l:input){
                if(l.subject.isEmpty()||l.start==null||l.end==null||!l.start.isBefore(l.end)||!match(l,d))continue;
                if(i==0&&!l.end.isAfter(t))continue;
                if(i==0){
                    for(LocalTime b:new LocalTime[]{l.start,l.end})
                        if(b.isAfter(t)&&(c.until<0||minute(b)<c.until))c.until=minute(b);
                }
                daily.add(new Slot(l,d));
            }
            Collections.sort(daily,new Comparator<Slot>(){public int compare(Slot a,Slot b){
                int s=a.lesson.start.compareTo(b.lesson.start);if(s!=0)return s;
                return a.lesson.subject.compareToIgnoreCase(b.lesson.subject);
            }});
            for(Slot slot:daily)if(next.size()<2)next.add(slot);
            if(next.size()>=2)break;
        }
        if(next.isEmpty()){
            c.tag="ПАРЫ";c.title="Расписание пусто";c.meta="Коснись, чтобы добавить пару";return c;
        }
        Slot s=next.get(0);Lesson l=s.lesson;
        boolean active=s.date.equals(now)&&!t.isBefore(l.start);
        c.first=s;c.live=active;
        c.tag=active?"СЕЙЧАС":when(s.date,now).toUpperCase(RU);
        c.title=l.subject;
        c.meta=TIME.format(l.start)+"–"+TIME.format(l.end)+(l.room.trim().isEmpty()?"":"   ·   "+room(l.room));
        if(next.size()>1){
            Slot n=next.get(1);
            c.more="Дальше: "+(n.date.equals(s.date)?"":when(n.date,now).toLowerCase(RU)+" ")+TIME.format(n.lesson.start)+"  ·  "+n.lesson.subject;
        }
        return c;
    }
    static final class Timer {
        String heading,face,subject,detail; long targetEpochMillis;
        boolean runs(){return targetEpochMillis>0;}
    }
    /** Only count in seconds on the day of a lesson; a multi-day break gets a legible date instead. */
    static Timer countdown(Card card, java.time.ZonedDateTime now) {
        Timer t=new Timer();
        if(card.first==null){
            t.heading="ТАЙМЕР ПАРЫ";t.face="Нет пар";t.subject="Расписание ещё пусто";t.detail="Нажми сюда, чтобы его заполнить";return t;
        }
        Slot s=card.first;Lesson l=s.lesson;t.subject=l.subject;
        if(!s.date.equals(now.toLocalDate())){
            t.heading="СЕГОДНЯ ПАР БОЛЬШЕ НЕТ";
            t.face=TIME.format(l.start);
            t.detail=when(s.date,now.toLocalDate())+(l.room.isEmpty()?"":"  ·  "+room(l.room));return t;
        }
        LocalTime target=card.live?l.end:l.start;
        java.time.ZonedDateTime targetZ=java.time.ZonedDateTime.ofLocal(s.date.atTime(target),now.getZone(),now.getOffset());
        t.heading=card.live?"ДО КОНЦА ПАРЫ":"ДО НАЧАЛА ПАРЫ";
        t.face=TIME.format(target);
        t.detail=(card.live?"Конец в ":"Начало в ")+t.face+(l.room.isEmpty()?"":"  ·  "+room(l.room));
        long epoch=targetZ.toInstant().toEpochMilli();
        if(epoch>now.toInstant().toEpochMilli())t.targetEpochMillis=epoch;
        return t;
    }
    static Card tasks(List<Task> pending,LocalDate now) {
        Card c=new Card();if(pending.isEmpty()){
            c.tag="0";c.title="Нет открытых заданий";c.meta="Коснись, чтобы добавить задание";return c;
        }
        List<Task> sorted=new ArrayList<>(pending);
        Collections.sort(sorted,new Comparator<Task>(){public int compare(Task a,Task b){
            if(a.due!=b.due&&(a.due==null||b.due==null))return a.due==null?1:-1;
            if(a.due!=null){int v=a.due.compareTo(b.due);if(v!=0)return v;}
            return a.title.compareToIgnoreCase(b.title);
        }});
        Task v=sorted.get(0);
        String label=v.due==null?"Без срока":(v.due.isBefore(now)?"Просрочено: "+DATE.format(v.due):when(v.due,now));
        c.tag="ОСТАЛОСЬ: "+sorted.size();c.title=v.title;c.meta=label+(v.subject.isEmpty()?"":"   ·   "+v.subject);
        if(sorted.size()>1){Task n=sorted.get(1);c.more="Дальше: "+(n.due==null?"":when(n.due,now)+"  ·  ")+n.title;}
        return c;
    }
}
