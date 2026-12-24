package com.toha.college;

import android.content.Context;
import android.content.SharedPreferences;

/** Appearance only: changing a theme can never overwrite lessons, notes or grades. */
public final class ThemePrefs {
    private ThemePrefs() {}
    public static final String[] NAMES={"Графит","Хвоя","Индиго","Вишня"};
    // Paper, layer, raised layer, accent, ink, soft ink, rule, companion, alert, accent ink.
    private static final int[][] PALETTES={
        {0xff171817,0xff232424,0xff30312f,0xffffba85,0xfff8f2e7,0xffbfbeb1,0xff4a4b45,0xffc7d7a0,0xffffb0a2,0xff30241b},
        {0xff121c19,0xff1a2924,0xff283a32,0xffbadb92,0xffeef3e7,0xffb7c8b7,0xff43594c,0xfff3cf86,0xffffbba5,0xff202d1e},
        {0xff191b2b,0xff24283d,0xff31364e,0xffb4c5ff,0xfff4f2ff,0xffc1c2d7,0xff4a506c,0xffebc591,0xffffb9ad,0xff202943},
        {0xff21191e,0xff30232c,0xff40303b,0xfff3acc4,0xfffff1f3,0xffcfbabe,0xff604957,0xffacd9c3,0xffffc395,0xff35232e}
    };
    /** Keep the 1.6 action APIs. Every theme uses its original high-contrast accent/ink pair.
     *  Never overwrite a palette selection on launch: index 0 itself is the requested Graphite again. */
    public static int primary(int theme){return PALETTES[valid(theme)][3];}
    public static int primaryInk(int theme){return PALETTES[valid(theme)][9];}
    public static final String DEFAULT_GROUP="Демо";
    private static SharedPreferences p(Context c){return c.getSharedPreferences("college.appearance.v1",Context.MODE_PRIVATE);}
    private static int valid(int i){return i>=0&&i<PALETTES.length?i:0;}
    static int[] colors(int theme){return PALETTES[valid(theme)].clone();}
    public static int getTheme(Context c){return valid(p(c).getInt("palette",0));}
    public static void setTheme(Context c,int theme){p(c).edit().putInt("palette",valid(theme)).apply();}
    public static int[] palette(Context c){return colors(getTheme(c));}
    public static boolean motion(Context c){return p(c).getBoolean("motion",true);}
    public static void setMotion(Context c,boolean on){p(c).edit().putBoolean("motion",on).apply();}
    public static boolean pictures(Context c){return p(c).getBoolean("pictures",true);}
    public static void setPictures(Context c,boolean on){p(c).edit().putBoolean("pictures",on).apply();}
    public static boolean compact(Context c){return p(c).getBoolean("compact",false);}
    public static void setCompact(Context c,boolean on){p(c).edit().putBoolean("compact",on).apply();}
    public static boolean shortcuts(Context c){return p(c).getBoolean("shortcuts",true);}
    public static void setShortcuts(Context c,boolean on){p(c).edit().putBoolean("shortcuts",on).apply();}
    public static String group(Context c){return p(c).getString("group",DEFAULT_GROUP);}
    public static void setGroup(Context c,String group){
        String g=group==null?"":group.replaceAll("[\\p{Cntrl}]+"," ").trim();
        if(g.codePointCount(0,g.length())>40)g=g.substring(0,g.offsetByCodePoints(0,40)).trim();
        p(c).edit().putString("group",g.isEmpty()?DEFAULT_GROUP:g).apply();
    }
}
