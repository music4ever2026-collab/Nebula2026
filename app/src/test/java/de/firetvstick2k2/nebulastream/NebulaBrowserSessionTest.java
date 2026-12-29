package de.firetvstick2k2.nebulastream;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class NebulaBrowserSessionTest {
    private static final class Preferences {
        final Map<String,Object> data=new HashMap<>();
        int writes;
        SharedPreferences prefs=(SharedPreferences)Proxy.newProxyInstance(
            SharedPreferences.class.getClassLoader(),new Class<?>[]{SharedPreferences.class},(p,m,a)->{
                switch(m.getName()){
                    case "getString":return cast(a,String.class);
                    case "getBoolean":return cast(a,Boolean.class);
                    case "edit":return editor();
                    default:throw new AssertionError(m.getName());
                }
            });
        Object cast(Object[] a,Class<?> type){
            return data.containsKey(a[0])?type.cast(data.get(a[0])):a[1];
        }
        SharedPreferences.Editor editor(){
            final Map<String,Object> pending=new HashMap<>();
            return (SharedPreferences.Editor)Proxy.newProxyInstance(
                SharedPreferences.Editor.class.getClassLoader(),new Class<?>[]{SharedPreferences.Editor.class},(p,m,a)->{
                    switch(m.getName()){
                        case "putString":case "putBoolean":pending.put((String)a[0],a[1]);return p;
                        case "remove":pending.put((String)a[0],null);return p;
                        case "apply":
                            for(Map.Entry<String,Object> e:pending.entrySet()){
                                if(e.getValue()==null)data.remove(e.getKey());else data.put(e.getKey(),e.getValue());
                            }
                            writes++;return null;
                        default:throw new AssertionError(m.getName());
                    }
                });
        }
    }

    @Test public void initialStartAndHomeAndLastPagePriority(){
        Preferences p=new Preferences();NebulaBrowserSession s=new NebulaBrowserSession(p.prefs);
        assertTrue(s.restoreEnabled());assertEquals("",s.startupUrl(false));
        s.setHomeUrl("https://example.org/home");
        assertEquals("https://example.org/home",s.startupUrl(false));
        s.recordLast("http://example.org/last#section");
        NebulaBrowserSession reopened=new NebulaBrowserSession(p.prefs);
        assertEquals("http://example.org/last#section",reopened.startupUrl(false));
        assertEquals("https://example.org/home",reopened.homeUrl());
    }
    @Test public void disablingClearsLastButKeepsHomeAndOtherSettings(){
        Preferences p=new Preferences();NebulaBrowserSession s=new NebulaBrowserSession(p.prefs);
        p.data.put("ignore_ssl_errors",false);s.setHomeUrl("https://example.org/home");
        s.recordLast("https://example.org/last");s.setRestoreEnabled(false);
        assertEquals("",s.lastUrl());assertEquals("https://example.org/home",s.startupUrl(false));
        assertEquals(false,p.data.get("ignore_ssl_errors"));
        int writes=p.writes;s.recordLast("https://example.org/ignored");assertEquals(writes,p.writes);
        s.setRestoreEnabled(true);s.recordLast("https://example.org/new");assertEquals("https://example.org/new",s.startupUrl(false));
    }
    @Test public void noAutomaticStartupWhileExistingSslOverrideEnabled(){
        Preferences p=new Preferences();NebulaBrowserSession s=new NebulaBrowserSession(p.prefs);
        s.setHomeUrl("https://example.org/home");s.recordLast("https://example.org/last");
        assertEquals("",s.startupUrl(true));assertEquals("https://example.org/last",s.startupUrl(false));
        s.setRestoreEnabled(false);assertEquals("",s.startupUrl(true));assertEquals("https://example.org/home",s.startupUrl(false));
    }
    @Test public void validatesUrlsAndRejectsInternalOrCredentialLinks(){
        assertEquals("https://example.org",NebulaBrowserSession.homeInput(" example.org "));
        assertEquals("http://example.org:8080/a",NebulaBrowserSession.homeInput("http://example.org:8080/a"));
        for(String invalid:new String[]{null,"","nebula://private","about:blank","javascript:alert(1)","file:///tmp/x","https://u:p@example.org","https://example.org:0","https://example.org:99999","https://example.org/"+"x".repeat(9000)})assertEquals("",NebulaBrowserSession.validUrl(invalid));
        assertEquals("",NebulaBrowserSession.homeInput("a b"));assertEquals("",NebulaBrowserSession.homeInput("nebula://private"));
    }
    @Test public void clearingBrowserDataInvalidatesLastOnlyAndInvalidNavigationCannotReplaceIt(){
        Preferences p=new Preferences();NebulaBrowserSession s=new NebulaBrowserSession(p.prefs);
        s.setHomeUrl("https://example.org/home");s.recordLast("https://example.org/last");
        int writes=p.writes;
        s.recordLast("about:blank");s.recordLast("https://example.org/last");
        assertEquals(writes,p.writes);assertEquals("https://example.org/last",s.lastUrl());
        s.clearLast();assertEquals("https://example.org/home",s.startupUrl(false));
        p.data.put("home_url","file:///tmp/x");p.data.put("last_url",42);
        assertEquals("",s.startupUrl(false));
    }
}
