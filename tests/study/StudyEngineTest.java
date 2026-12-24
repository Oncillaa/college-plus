package com.toha.college;
import java.util.*;
public class StudyEngineTest{
 static int n=0;static void check(boolean b){if(!b)throw new AssertionError("case "+n);n++;}
 static StudyEngine.Card card(String id,String d,String q,String a,boolean k){return new StudyEngine.Card(id,d,q,a,k);}
 public static void main(String[] args){
  List<StudyEngine.Card> l=new ArrayList<>(Arrays.asList(card("1","a","Столица","Москва",false),card("2","a","СТОЛИЦА","Москва-город",true),
   card("3","a","Река","Волга",false),card("4","a","Река","ВОЛГА",false),card("5","b","Чужой","Париж",false),card("1","a","Дубликат id","",false)));
  check(StudyEngine.ids(l,"a",false,false,new Random(1)).equals(Arrays.asList("1","2","3","4")));
  check(StudyEngine.ids(l,"a",true,false,new Random(1)).equals(Arrays.asList("1","3","4")));
  check(StudyEngine.ids(l,"b",false,false,new Random(3)).equals(Arrays.asList("5")));
  check(StudyEngine.ids(l,"empty",false,true,new Random(1)).isEmpty());
  check(StudyEngine.correct("  ТрЁх\t слОв  ","трех  слов"));check(!StudyEngine.correct(" ",""));
  check(StudyEngine.acceptedTyped(l.get(0),l,"Москва-ГОРОД"));check(!StudyEngine.acceptedTyped(l.get(0),l,"Париж"));
  check(StudyEngine.options(l.get(4),l,new Random()).isEmpty());
  for(int seed=0;seed<200;seed++){
   List<String> o=StudyEngine.options(l.get(0),l,new Random(seed));check(o.size()==2);check(o.contains("Москва"));check(o.contains("ВОЛГА"));check(!o.contains("Москва-город"));check(!o.contains("Париж"));
  }
  for(int i=6;i<110;i++)l.add(card(""+i,"a","Вопрос "+i,"Ответ "+i,i%2==0));
  for(int seed=0;seed<150;seed++){
   List<String> ids=StudyEngine.ids(l,"a",true,true,new Random(seed));check(ids.size()==20);check(new HashSet<>(ids).size()==20);check(!ids.contains("5"));check(!ids.contains("2"));
   List<String> opts=StudyEngine.options(l.get(0),l,new Random(seed));check(opts.size()==4);check(opts.contains("Москва"));for(String x:opts)check(!x.equals("Москва-город"));
  }
  System.out.println("PASS "+n+" checks");
 }
}
