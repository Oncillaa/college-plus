package com.toha.college;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/** Pure Java selection/scoring used by StudyActivity. */
final class StudyEngine {
    static final int LIMIT = 20;
    static final class Card {
        final String id, deck, question, answer;
        final boolean known;
        Card(String i, String d, String q, String a, boolean k) {
            id=i; deck=d; question=q; answer=a; known=k;
        }
    }
    static String norm(String text) {
        if(text==null) return "";
        return Normalizer.normalize(text, Normalizer.Form.NFKC).trim()
                .toLowerCase(Locale.ROOT).replace('ё','е')
                .replaceAll("[\\s\\p{Z}]+"," ").trim();
    }
    static boolean correct(String input,String answer) {
        String a=norm(answer);
        return !a.isEmpty() && a.equals(norm(input));
    }
    static ArrayList<String> ids(List<Card> cards,String deck,boolean unknownOnly,boolean shuffle,Random rng) {
        ArrayList<String> out=new ArrayList<>(); Set<String> seen=new HashSet<>();
        for(Card c:cards) if(c.deck.equals(deck)&&!(unknownOnly&&c.known)&&!norm(c.question).isEmpty()
            &&!norm(c.answer).isEmpty()&&seen.add(c.id))out.add(c.id);
        if(shuffle) Collections.shuffle(out,rng);
        return new ArrayList<>(out.subList(0, Math.min(LIMIT,out.size())));
    }
    /** Don't turn another correct answer to the same question into a distractor. */
    static ArrayList<String> options(Card target, List<Card> cards, Random rng) {
        Set<String> forbidden=new HashSet<>(); String question=norm(target.question);
        for(Card c:cards)if(c.deck.equals(target.deck)&&norm(c.question).equals(question))forbidden.add(norm(c.answer));
        forbidden.add(norm(target.answer));
        LinkedHashMap<String,String> distinct=new LinkedHashMap<>();
        for(Card c:cards)if(c.deck.equals(target.deck)) {
            String key=norm(c.answer);
            if(!key.isEmpty()&&!forbidden.contains(key)) distinct.put(key,c.answer);
        }
        ArrayList<String> candidates=new ArrayList<>(distinct.values()); Collections.shuffle(candidates,rng);
        ArrayList<String> choices=new ArrayList<>(candidates.subList(0,Math.min(3,candidates.size())));
        if(choices.isEmpty())return choices;
        choices.add(target.answer);Collections.shuffle(choices,rng);return choices;
    }
    static boolean acceptedTyped(Card target,List<Card> all,String input){
        for(Card c:all)if(c.deck.equals(target.deck)&&norm(c.question).equals(norm(target.question))&&correct(input,c.answer))return true;
        return false;
    }
}
