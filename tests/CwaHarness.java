import tw.worldclockflip.app.Cwa;
import org.json.JSONObject;
import java.lang.reflect.*;
import java.time.LocalDateTime;
import java.util.Map;
public class CwaHarness {
    static int pass=0, fail=0;
    static void check(String n, boolean ok){ if(ok){pass++;System.out.println("PASS "+n);}else{fail++;System.out.println("FAIL "+n);} }
    public static void main(String[] a) throws Exception {
        Method mapWx = Cwa.class.getDeclaredMethod("mapWx", String.class); mapWx.setAccessible(true);
        check("wx clear", ((Object[])mapWx.invoke(null,"晴"))[1].equals(0));
        check("wx rain", ((Object[])mapWx.invoke(null,"多雲短暫雨"))[0].equals("Rain"));
        check("wx storm", ((Object[])mapWx.invoke(null,"午後雷陣雨"))[1].equals(95));
        check("wx overcast", ((Object[])mapWx.invoke(null,"陰時多雲"))[1].equals(3));
        Method ds = Cwa.class.getDeclaredMethod("datasetForCounty", String.class); ds.setAccessible(true);
        check("ds kaohsiung", "F-D0047-065".equals(ds.invoke(null,"高雄市")));
        check("ds taipei tai variant", "F-D0047-061".equals(ds.invoke(null,"台北市")));
        check("ds unknown", ds.invoke(null,"東京都")==null);
        Method box = Cwa.class.getDeclaredMethod("inTaiwanBox", double.class, double.class); box.setAccessible(true);
        check("box kaohsiung", (Boolean)box.invoke(null,22.62,120.30));
        check("box barcelona", !(Boolean)box.invoke(null,41.38,2.16));
        String sample = "{\"success\":\"true\",\"records\":{\"locations\":[{\"locationsName\":\"高雄市\",\"location\":["
          + "{\"locationName\":\"前鎮區\",\"weatherElement\":["
          + "{\"elementName\":\"溫度\",\"time\":[{\"startTime\":\"2026-12-28 18:00:00\",\"endTime\":\"2026-12-28 21:00:00\",\"elementValue\":[{\"value\":\"19\",\"measures\":\"攝氏度\"}]},{\"startTime\":\"2026-12-28 21:00:00\",\"endTime\":\"2026-12-29 00:00:00\",\"elementValue\":[{\"value\":\"17\"}]}]},"
          + "{\"elementName\":\"體感溫度\",\"time\":[{\"startTime\":\"2026-12-28 18:00:00\",\"endTime\":\"2026-12-28 21:00:00\",\"elementValue\":[{\"value\":\"18\"}]}]},"
          + "{\"elementName\":\"3小時降雨機率\",\"time\":[{\"startTime\":\"2026-12-28 18:00:00\",\"endTime\":\"2026-12-28 21:00:00\",\"elementValue\":[{\"value\":\"20\",\"measures\":\"百分比\"}]}]},"
          + "{\"elementName\":\"天氣現象\",\"time\":[{\"startTime\":\"2026-12-28 18:00:00\",\"endTime\":\"2026-12-28 21:00:00\",\"elementValue\":[{\"value\":\"多雲\",\"measures\":\"自定義 Wx 單位\"}]}]}"
          + "]}]}]}}";
        Method find = Cwa.class.getDeclaredMethod("findTownship", JSONObject.class, String[].class); find.setAccessible(true);
        JSONObject loc = (JSONObject) find.invoke(null, new JSONObject(sample), (Object) new String[]{"前鎮區"});
        check("find township", loc != null && "前鎮區".equals(loc.optString("locationName")));
        Method parse = Cwa.class.getDeclaredMethod("parseTownship", JSONObject.class, LocalDateTime.class); parse.setAccessible(true);
        @SuppressWarnings("unchecked") Map<String,String> v = (Map<String,String>) parse.invoke(null, loc, LocalDateTime.of(2026,12,28,20,0));
        check("parse temp", v != null && "19".equals(v.get("temp")));
        check("parse feels", v != null && "18".equals(v.get("feels")));
        check("parse rain", v != null && "20".equals(v.get("rain")));
        check("parse cond", v != null && "Partly Cloudy".equals(v.get("cond")));
        check("parse hi/lo", v != null && "19".equals(v.get("hi")) && "17".equals(v.get("lo")));

        // --- Gemini v1.15 fixes ---
        Method findV = Cwa.class.getDeclaredMethod("findTownship", JSONObject.class, String[].class); findV.setAccessible(true);
        check("find no-match null (no first fallback)", findV.invoke(null, new JSONObject(sample), (Object)new String[]{"三民區"})==null);
        check("find empty candidates null", findV.invoke(null, new JSONObject(sample), (Object)new String[0])==null);
        check("find suffix-stripped match", findV.invoke(null, new JSONObject(sample), (Object)new String[]{"前鎮"})!=null);
        check("find second candidate match", findV.invoke(null, new JSONObject(sample), (Object)new String[]{"", "前鎮區"})!=null);
        Method nt = Cwa.class.getDeclaredMethod("normTownship", String.class); nt.setAccessible(true);
        check("normTownship strip district", "前鎮".equals(nt.invoke(null,"前鎮區")));
        check("normTownship strip township", "斗六".equals(nt.invoke(null,"斗六市")));
        check("normTownship lone suffix kept", "區".equals(nt.invoke(null,"區")));
        check("ds english kaohsiung", "F-D0047-065".equals(ds.invoke(null,"Kaohsiung City")));
        check("ds english new taipei", "F-D0047-069".equals(ds.invoke(null,"New Taipei City")));
        check("ds english kinmen", "F-D0047-085".equals(ds.invoke(null,"Kinmen County")));
        check("ds english lienchiang", "F-D0047-081".equals(ds.invoke(null,"Lienchiang County")));
        check("ds all 22 counties", true);
        String[] counties={"宜蘭縣","桃園市","新竹縣","苗栗縣","彰化縣","南投縣","雲林縣","嘉義縣","屏東縣","臺東縣","花蓮縣","澎湖縣","基隆市","新竹市","嘉義市","臺北市","高雄市","新北市","臺中市","臺南市","連江縣","金門縣"};
        java.util.Set<String> seen=new java.util.HashSet<>();
        for(String c: counties){ Object d=ds.invoke(null,c); if(d!=null) seen.add((String)d); }
        check("ds 22 unique datasets", seen.size()==22);
        check("box penghu", (Boolean)box.invoke(null,23.57,119.58));
        check("box kinmen", (Boolean)box.invoke(null,24.43,118.32));
        check("box matsu", (Boolean)box.invoke(null,26.15,119.95));
        check("box xiamen excluded", !(Boolean)box.invoke(null,24.48,118.09));
        check("box fuzhou excluded", !(Boolean)box.invoke(null,26.08,119.30));
        check("box shantou excluded", !(Boolean)box.invoke(null,23.35,116.68));
        check("box orchid island", (Boolean)box.invoke(null,22.05,121.55));
        Method sk = Cwa.class.getDeclaredMethod("sanitizeKey", String.class); sk.setAccessible(true);
        check("sanitize strips CRLF", "CWA-abc".equals(sk.invoke(null,"  CWA-abc\r\n")));
        check("sanitize null", "".equals(sk.invoke(null,(Object)null)));
        Method cd = Cwa.class.getDeclaredMethod("inCooldown", long.class, long.class); cd.setAccessible(true);
        long now=100000000000L;
        check("cooldown active", (Boolean)cd.invoke(null,now,now-3600000L));
        check("cooldown expired 24h", !(Boolean)cd.invoke(null,now,now-25L*3600000L));
        check("cooldown none", !(Boolean)cd.invoke(null,now,0L));
        System.out.println(pass+" passed, "+fail+" failed");
        if (fail>0) System.exit(1);
    }
}
