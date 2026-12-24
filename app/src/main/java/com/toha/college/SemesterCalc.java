package com.toha.college;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** A what-if calculation, not official grades and never persisted. */
final class SemesterCalc {
    private SemesterCalc() {}
    /** Sep–Dec and Jan–Aug. Real dates can vary; user may edit the explicit marks. */
    static LocalDate[] range(LocalDate today, boolean previous) {
        LocalDate start=today.getMonthValue()>=9? LocalDate.of(today.getYear(),9,1):LocalDate.of(today.getYear(),1,1);
        if(previous)return range(start.minusDays(1),false);
        LocalDate end=start.getMonthValue()==9?LocalDate.of(start.getYear(),12,31):LocalDate.of(start.getYear(),8,31);
        return new LocalDate[]{start,end};
    }
    static boolean within(String iso,LocalDate[] limits) {
        if(limits==null)return true;
        try { LocalDate date=LocalDate.parse(iso);return !date.isBefore(limits[0])&&!date.isAfter(limits[1]); }
        catch(RuntimeException invalid) {return false;}
    }
    static List<Integer> marks(String text) {
        List<Integer> out=new ArrayList<>();String s=text.trim();
        if(s.isEmpty())return out;
        for(String p:s.split("[,;\\s]+",-1)) {
            if(p.isEmpty())continue;
            if(p.length()!=1||p.charAt(0)<'1'||p.charAt(0)>'5')throw new IllegalArgumentException("Оценки: целые числа от 1 до 5 через пробел.");
            out.add(p.charAt(0)-'0');
        }
        if(out.isEmpty())throw new IllegalArgumentException("Введи оценки от 1 до 5.");
        return out;
    }
    static final class Result {
        final int count,total,remain,goal,requiredSum,lowMark,highMark;
        final boolean possible;
        Result(int count,int total,int remain,int goal) {
            this.count=count;this.total=total;this.remain=remain;this.goal=goal;
            int n=count+remain;
            int minimumTotal=((2*goal-1)*n+1)/2;
            requiredSum=Math.max(remain,minimumTotal-total);
            possible=n>0&&requiredSum<=5*remain;
            lowMark=n==0?0:rounded(total+remain,n);highMark=n==0?0:rounded(total+5*remain,n);
        }
    }
    static int rounded(int total,int count){return (2*total+count)/(2*count);}
    static Result forecast(List<Integer> marks,int remain,int target) {
        if(marks.size()>5000||remain<0||remain>100||target<1||target>5)throw new IllegalArgumentException("Проверь количество оценок и цель.");
        int sum=0;for(int g:marks){if(g<1||g>5)throw new IllegalArgumentException("Оценки от 1 до 5.");sum+=g;}
        return new Result(marks.size(),sum,remain,target);
    }
}
