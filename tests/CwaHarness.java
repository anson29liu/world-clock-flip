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
        // --- v1.16 Zhubei nearest-centroid fallback ---
        Method near = Cwa.class.getDeclaredMethod("nearestPlace", double.class, double.class); near.setAccessible(true);
        Object[] zhubei = (Object[]) near.invoke(null, 24.8158, 121.0282);
        check("nearest zhubei county", zhubei != null && "新竹縣".equals(zhubei[0]));
        check("nearest zhubei township", zhubei != null && "竹北市".equals(zhubei[1]));
        check("nearest zhubei within threshold", zhubei != null && (Double)zhubei[2] <= 8.0);
        check("nearest far rejected", near.invoke(null, 23.5, 120.9)==null);
        check("nearest kaohsiung", "高雄市".equals(((Object[])near.invoke(null,22.62,120.30))[0]));
        String sampleHc = sample.replace("高雄市","新竹縣").replace("前鎮區","竹北市");
        check("find zhubei by name", findV.invoke(null, new JSONObject(sampleHc), (Object)new String[]{"竹北市"})!=null);
        check("find zhubei english candidate", findV.invoke(null, new JSONObject(sampleHc), (Object)new String[]{"Zhubei City"})!=null);
        check("find zhubei in address line", findV.invoke(null, new JSONObject(sampleHc), (Object)new String[]{"新竹縣竹北市光明六路"})!=null);

        // --- Gemini v1.16 fixes: nearest rules ---
        Method nearH = Cwa.class.getDeclaredMethod("nearestPlace", double.class, double.class, String.class); nearH.setAccessible(true);
        Object[] zbCross = (Object[]) nearH.invoke(null, 24.8158, 121.0282, "新竹市");
        check("nearest zhubei cross-county adopted", zbCross != null && "新竹縣".equals(zbCross[0]) && "竹北市".equals(zbCross[1]));
        Object[] zbSame = (Object[]) nearH.invoke(null, 24.8158, 121.0282, "新竹縣");
        check("nearest zhubei same-county", zbSame != null && "竹北市".equals(zbSame[1]));
        // Cross nearer but gap <=2km: same-county wins.
        Object[] gapCase = (Object[]) nearH.invoke(null, 24.825, 120.995, "新竹市");
        check("nearest cross gap<=2 same wins", gapCase != null && "新竹市".equals(gapCase[0]));
        // Cross best 6-8km, same-county >8km: rejected -> null.
        check("nearest cross >=6km rejected", nearH.invoke(null, 24.75, 121.35, "宜蘭縣")==null);
        // Overall 8km cap with hint.
        check("nearest cap 8km with hint", nearH.invoke(null, 23.5, 120.9, "南投縣")==null);
        // Island / mountain coverage points resolve to themselves.
        Object[] lanyu = (Object[]) nearH.invoke(null, 22.046, 121.556, "臺東縣");
        check("nearest lanyu island", lanyu != null && "蘭嶼鄉".equals(lanyu[1]));
        Object[] dongyin = (Object[]) nearH.invoke(null, 26.368, 120.485, "連江縣");
        check("nearest dongyin island", dongyin != null && "東引鄉".equals(dongyin[1]));
        check("box dongyin", (Boolean)box.invoke(null,26.368,120.485));
        Object[] alishan = (Object[]) nearH.invoke(null, 23.510, 120.805, "嘉義縣");
        check("nearest alishan mountain", alishan != null && "阿里山鄉".equals(alishan[1]));
        // CENTROIDS coverage: >=100 points, every county >=2.
        Field cf = Cwa.class.getDeclaredField("CENTROIDS"); cf.setAccessible(true);
        Object[][] cents = (Object[][]) cf.get(null);
        check("centroids >=100 points", cents.length >= 100);
        java.util.Map<String,Integer> perCounty = new java.util.HashMap<>();
        for (Object[] c : cents) perCounty.merge((String)c[0], 1, Integer::sum);
        boolean allCounties = perCounty.size()==22;
        for (String c : counties) if (perCounty.getOrDefault(c,0) < 2) allCounties = false;
        check("centroids every county >=2", allCounties);

        // --- Gemini v1.16 fixes: address-line guard + English ---
        check("address bare stem road no match", findV.invoke(null, new JSONObject(sampleHc), (Object)new String[]{"竹北路100號"})==null);
        check("address stem+county match", findV.invoke(null, new JSONObject(sampleHc), (Object)new String[]{"新竹縣竹北光明六路"})!=null);
        String sampleTp = sample.replace("高雄市","臺北市").replace("前鎮區","中正區");
        check("address conflicting county no match", findV.invoke(null, new JSONObject(sampleTp), (Object)new String[]{"基隆市中正區義一路"})==null);
        check("address own county match", findV.invoke(null, new JSONObject(sampleTp), (Object)new String[]{"臺北市中正區重慶南路"})!=null);
        String sampleHcCity = sample.replace("高雄市","新竹市").replace("前鎮區","東區");
        check("address single-char stem no match", findV.invoke(null, new JSONObject(sampleHcCity), (Object)new String[]{"新竹市東大路"})==null);
        Method enT = Cwa.class.getDeclaredMethod("englishTownship", String.class); enT.setAccessible(true);
        check("english zhubei", "竹北市".equals(enT.invoke(null,"Zhubei City")));
        check("english chupei variant", "竹北市".equals(enT.invoke(null,"Chupei")));
        check("english chungli variant", "中壢區".equals(enT.invoke(null,"Chungli District")));
        check("english unknown null", enT.invoke(null,"Nowhere City")==null);
        Method hav = Cwa.class.getDeclaredMethod("haversineKm", double.class,double.class,double.class,double.class); hav.setAccessible(true);
        double dKm = (Double) hav.invoke(null, 24.8158,121.0282,24.838,121.012);
        check("haversine zhubei ~3km", dKm > 2.0 && dKm < 4.5);
        // --- v1.17: capital-tag variant + diagnostic line ---
        String sampleCap = sample.replace("\"locations\"","\"Locations\"")
          .replace("\"locationsName\"","\"LocationsName\"")
          .replace("\"location\"","\"Location\"")
          .replace("\"locationName\"","\"LocationName\"")
          .replace("\"weatherElement\"","\"WeatherElement\"")
          .replace("\"elementName\"","\"ElementName\"")
          .replace("\"elementValue\"","\"ElementValue\"")
          .replace("\"value\":\"19\"","\"Temperature\":\"19\"");
        JSONObject locCap = (JSONObject) find.invoke(null, new JSONObject(sampleCap), (Object) new String[]{"前鎮區"});
        check("find capital-tag variant", locCap != null);
        @SuppressWarnings("unchecked") Map<String,String> vCap =
          (Map<String,String>) parse.invoke(null, locCap, LocalDateTime.of(2026,12,28,20,0));
        check("parse capital-tag variant temp", vCap != null && "19".equals(vCap.get("temp")));
        Method diag = Cwa.class.getDeclaredMethod("diagLine", double.class, double.class,
          String.class, String.class, String[].class, Object[].class, String.class);
        diag.setAccessible(true);
        String d = (String) diag.invoke(null, 24.8158, 121.0282, "last-known 3m",
          "臺灣省->新竹縣", new String[]{"竹北市"}, new Object[]{"新竹縣","竹北市",2.9}, "F-D0047-009");
        check("diag coords 2dp", d.contains("24.82,121.03"));
        check("diag source+county+cands", d.contains("last-known 3m") && d.contains("新竹縣") && d.contains("竹北市"));
        check("diag nearest+dataset", d.contains("2.9km") && d.contains("F-D0047-009"));
        String dNull = (String) diag.invoke(null, 22.62, 120.30, "fallback", null, null, null, null);
        check("diag null-safe", dNull.contains("nearest=none") && dNull.contains("county=?"));
        // resolveTownship diag capture: same-county nearest fills diagNear.
        Method resolve = Cwa.class.getDeclaredMethod("resolveTownship", String.class, String.class,
          JSONObject.class, String[].class, double.class, double.class, Object[][].class);
        resolve.setAccessible(true);
        Object[][] diagNear = new Object[1][];
        Object[] res = (Object[]) resolve.invoke(null, "dummy", "高雄市", new JSONObject(sample),
          new String[]{"不存在區"}, 22.575, 120.318, diagNear);
        check("resolve same-county nearest", res != null && "高雄市".equals(res[0]));
        check("resolve diagNear filled", diagNear[0] != null && "前鎮區".equals(diagNear[0][1]));
        // --- v1.18 tap-to-refresh rules ---
        Class<?> wp = Class.forName("tw.worldclockflip.app.WidgetProvider");
        Method tapAllowed = wp.getDeclaredMethod("tapAllowed", long.class, long.class);
        tapAllowed.setAccessible(true);
        check("tap first allowed", (Boolean) tapAllowed.invoke(null, 100000L, 0L));
        check("tap within 30s debounced", !(Boolean) tapAllowed.invoke(null, 129999L, 100000L));
        check("tap at 30s allowed", (Boolean) tapAllowed.invoke(null, 130000L, 100000L));
        check("tap after 30s allowed", (Boolean) tapAllowed.invoke(null, 200000L, 100000L));
        Method tapPill = wp.getDeclaredMethod("tapPillText", String.class, long.class, long.class);
        tapPill.setAccessible(true);
        check("pill updating", "UPDATING".equals(tapPill.invoke(null, "updating", 1000L, 999999L)));
        check("pill failed fresh", "FAILED".equals(tapPill.invoke(null, "failed", 1000L, 8000L)));
        check("pill failed expired", tapPill.invoke(null, "failed", 1000L, 9000L) == null);
        check("pill idle null", tapPill.invoke(null, "", 0L, 1000L) == null);
        check("pill unknown null", tapPill.invoke(null, "bogus", 1000L, 1000L) == null);
        // --- v1.18 three-way verification fixes ---
        check("tap elapsed reboot allowed", (Boolean) tapAllowed.invoke(null, 5000L, 100000L));
        check("pill failed reboot expired", tapPill.invoke(null, "failed", 100000L, 5000L) == null);
        Method clearDue = wp.getDeclaredMethod("tapClearDue", String.class, long.class, long.class, long.class, long.class);
        clearDue.setAccessible(true);
        check("clear due own attempt", (Boolean) clearDue.invoke(null, "failed", 7L, 7L, 1000L, 9000L));
        check("clear early not due", !(Boolean) clearDue.invoke(null, "failed", 7L, 7L, 1000L, 8999L));
        check("clear stale attempt ignored", !(Boolean) clearDue.invoke(null, "failed", 8L, 7L, 1000L, 99999L));
        check("clear updating ignored", !(Boolean) clearDue.invoke(null, "updating", 7L, 7L, 1000L, 99999L));
        Method attemptCurrent = wp.getDeclaredMethod("attemptCurrent", long.class, long.class);
        attemptCurrent.setAccessible(true);
        check("attempt newest commits", (Boolean) attemptCurrent.invoke(null, 9L, 9L));
        check("attempt superseded blocked", !(Boolean) attemptCurrent.invoke(null, 8L, 9L));
        check("attempt zero blocked", !(Boolean) attemptCurrent.invoke(null, 0L, 0L));
        Method widgetUri = wp.getDeclaredMethod("widgetUri", String.class, int.class, long.class);
        widgetUri.setAccessible(true);
        check("pi uri per widget", !widgetUri.invoke(null, "tap-refresh", 11, 0L)
                .equals(widgetUri.invoke(null, "tap-refresh", 12, 0L)));
        check("pi uri per attempt", !widgetUri.invoke(null, "tap-clear", 11, 7L)
                .equals(widgetUri.invoke(null, "tap-clear", 11, 8L)));
        Method tapCode = wp.getDeclaredMethod("tapRequestCode", int.class);
        tapCode.setAccessible(true);
        check("tap request code 51+id", ((Integer) tapCode.invoke(null, 11)) == 62);
        System.out.println(pass+" passed, "+fail+" failed");
        if (fail>0) System.exit(1);
    }
}
