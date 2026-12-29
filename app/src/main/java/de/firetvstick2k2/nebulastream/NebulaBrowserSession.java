package de.firetvstick2k2.nebulastream;

import android.content.SharedPreferences;
import java.net.URI;

/** Single-page local browser preferences; never saves WebView state, cookies or credentials. */
public final class NebulaBrowserSession {
    private static final String HOME="home_url", LAST="last_url", RESTORE="remember_last_page";
    private static final int MAX_URL=8192;
    private final SharedPreferences prefs;
    public NebulaBrowserSession(SharedPreferences prefs){this.prefs=prefs;}
    public static String validUrl(String value){
        if(value==null||value.isEmpty()||value.length()>MAX_URL)return "";
        for(int i=0;i<value.length();i++){char c=value.charAt(i);if(c<33||c==127||c=='\\')return "";}
        try{
            URI uri=new URI(value);String scheme=uri.getScheme();
            if(scheme==null||(!"http".equalsIgnoreCase(scheme)&&!"https".equalsIgnoreCase(scheme))||
                uri.getHost()==null||uri.getRawUserInfo()!=null||uri.getPort()==0||uri.getPort()>65535)return "";
            return value;
        }catch(Exception e){return "";}
    }
    public static String homeInput(String text){
        if(text==null)return "";String value=text.trim();
        String direct=validUrl(value);if(!direct.isEmpty())return direct;
        if(value.isEmpty()||value.contains("://")||value.startsWith("//"))return "";
        return validUrl("https://"+value);
    }
    private String readUrl(String key){
        try{return validUrl(prefs.getString(key,""));}catch(ClassCastException e){return "";}
    }
    public String homeUrl(){return readUrl(HOME);}
    public String lastUrl(){return readUrl(LAST);}
    public boolean restoreEnabled(){
        try{return prefs.getBoolean(RESTORE,true);}catch(ClassCastException e){return false;}
    }
    public void setHomeUrl(String value){prefs.edit().putString(HOME,validUrl(value)).apply();}
    public void setRestoreEnabled(boolean enabled){
        SharedPreferences.Editor e=prefs.edit().putBoolean(RESTORE,enabled);
        if(!enabled)e.remove(LAST);
        e.apply();
    }
    public void clearLast(){prefs.edit().remove(LAST).apply();}
    public void recordLast(String value){
        String url=validUrl(value);
        if(restoreEnabled()&&!url.isEmpty()&&!url.equals(lastUrl()))prefs.edit().putString(LAST,url).apply();
    }
    /** Do not automatically navigate while an existing permissive SSL setting is active. */
    public String startupUrl(boolean ignoreSslErrors){
        if(ignoreSslErrors)return "";
        String last=restoreEnabled()?lastUrl():"";
        return last.isEmpty()?homeUrl():last;
    }
}
