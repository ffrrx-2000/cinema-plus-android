package com.cinemaplus.app;

import android.content.Context;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;
import java.util.regex.*;

// يقرأ أفلام وأقسام الموقع لواجهة الهاتف
final class Catalog {
    static final String SITE = "https://ffrrx-2000.github.io/cinema-plas-bot/";
    static final String KEY = "06f120992cfacd7c118f6e7086d23544";

    static final class Item {
        String id, title, poster, mux;
        boolean series;
        boolean soon; // رابط go: أي بلا رابط تشغيل
        String words = "";
        String date = "", language = ""; // من TMDB
        String year = "", rating = "";
    }

    final List<Item> all = new ArrayList<>();
    final Map<String, List<Item>> sections = new LinkedHashMap<>();

    static String fetch(String address) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return out.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    static volatile Catalog last;
    private final Map<String, String> more = new HashMap<>();
    private final Map<String, Item> known = new HashMap<>();
    // أقسام الموقع كاملة، بما فيها ما لم يُضف رابطه بعد
    private final Map<String, List<Item>> complete = new HashMap<>();

    static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[أإآ]", "ا").replace('ة', 'ه').replace('ى', 'ي')
                .replaceAll("[\\p{Mn}:'’\\-_.]", "").replaceAll("\\s+", " ").trim();
    }

    // بطاقات discover.html: كل بطاقة تحمل اسمها
    private void cards(String html, List<Item> into) {
        for (String card : html.split("class=\"card-wrapper\"")) {
            int before = into.size();
            read(card, into);
            if (into.size() == before) continue;
            Item item = into.get(before);
            Matcher data = Pattern.compile("data-title=\"([^\"]*)\"").matcher(card);
            Matcher shown = Pattern.compile("card-details-title\">([^<]+)").matcher(card);
            String first = data.find() ? data.group(1) : "";
            String second = shown.find() ? shown.group(1) : "";
            item.title = android.text.Html.fromHtml(first.isEmpty() ? second : first).toString();
            item.words = normalize(item.title + " " + second);
            Matcher year = Pattern.compile("class=\"year\">\\s*(\\d{4})").matcher(card);
            Matcher rating = Pattern.compile("fa-star[^>]*></i>\\s*<span>\\s*([\\d.]+)").matcher(card);
            if (year.find()) item.year = year.group(1);
            if (rating.find()) item.rating = rating.group(1);
        }
    }

    // يحذف البطاقات المكررة (نفس العمل أو نفس الملصق)
    private static void unique(List<Item> list) {
        unique(list, false);
    }

    private static void unique(List<Item> list, boolean keepSoon) {
        Set<String> seen = new HashSet<>();
        Iterator<Item> it = list.iterator();
        while (it.hasNext()) {
            Item item = it.next();
            if (item.soon && !keepSoon) {
                it.remove();
                continue;
            }
            boolean id = seen.add(item.series + item.id);
            boolean image = seen.add(item.poster.substring(item.poster.lastIndexOf('/') + 1));
            if (!id || !image) it.remove();
        }
    }

    // محتوى صفحة "عرض الكل" إن وجدت في الموقع
    List<Item> full(String heading) {
        String key = heading;
        if (!sections.containsKey(key)) {
            // "أضيف حديثاً" هو قسم الجديد في الموقع
            for (Map.Entry<String, List<Item>> entry : sections.entrySet()) {
                if (entry.getValue() == newest()) key = entry.getKey();
            }
        }
        List<Item> section = complete.containsKey(key) ? complete.get(key)
                : sections.containsKey(key) ? sections.get(key) : newest();
        List<Item> list = new ArrayList<>(section);
        String page = more.get(key);
        if (page != null) {
            try {
                read(fetch(new URL(new URL(SITE), page).toString()), list);
            } catch (IOException ignored) {
            }
            unique(list, true);
        }
        return list;
    }

    static Catalog load() throws IOException {
        Catalog catalog = new Catalog();
        catalog.cards(fetch(SITE + "discover.html"), catalog.all);
        unique(catalog.all);

        String home = fetch(SITE + "index.html")
                .replaceAll("(?s)<!--.*?-->|<script.*?</script>|<style.*?</style>", "");
        for (String part : home.split("(?=<section class=\"must-watch|<div class=\"section[ \"])")) {
            if (!part.startsWith("<section class=\"must-watch") && !part.startsWith("<div class=\"section")) continue;
            Matcher h = Pattern.compile("(?s)<h[23][^>]*>(.*?)</h[23]>").matcher(part);
            String heading = h.find() ? android.text.Html.fromHtml(
                    h.group(1).replaceAll("<img[^>]*>", "")).toString().trim() : "";
            if (heading.isEmpty()) heading = "مختارات";
            List<Item> list = new ArrayList<>();
            catalog.read(part, list);
            Matcher link = Pattern.compile("(?s)<a\\s[^>]*?href=\"([^\"#]+\\.html[^\"]*)\"[^>]*>(?:(?!</a>).)*?عرض الكل")
                    .matcher(part);
            if (link.find()) catalog.more.put(heading, link.group(1));
            if (list.isEmpty()) continue;
            if (catalog.sections.containsKey(heading)) catalog.sections.get(heading).addAll(list);
            else catalog.sections.put(heading, list);
        }
        for (Map.Entry<String, List<Item>> entry : catalog.sections.entrySet()) {
            List<Item> everything = new ArrayList<>(entry.getValue());
            unique(everything, true);
            catalog.complete.put(entry.getKey(), everything);
            unique(entry.getValue());
        }
        for (Iterator<List<Item>> it = catalog.sections.values().iterator(); it.hasNext(); ) {
            if (it.next().isEmpty()) it.remove();
        }
        if (catalog.all.isEmpty()) throw new IOException("empty");
        last = catalog;
        return catalog;
    }

    private void read(String html, List<Item> into) {
        Matcher link = Pattern.compile("(?s)<a\\s[^>]*?href=\"(?:movie\\.html\\?tmdb=(\\d+)&(?:amp;)?mux=([A-Za-z0-9_-]+)"
                + "|series/(\\d+)\\.html|go:(\\d+))\"[^>]*>(.*?)</a>").matcher(html);
        while (link.find()) {
            boolean soon = link.group(4) != null;
            String id = soon ? link.group(4) : link.group(3) != null ? link.group(3) : link.group(1);
            boolean series = link.group(3) != null
                    || soon && (html.contains("data-type=\"مسلسلات\"") && html.indexOf("data-type=") == html.lastIndexOf("data-type=")
                    || known.containsKey("true" + id));
            Item item = known.get(series + id);
            if (item == null) {
                Matcher image = Pattern.compile("<img[^>]*?\\s(?:data-)?src=\"\\s*(http[^\"]+)\"").matcher(link.group(5));
                if (!image.find()) continue;
                item = new Item();
                item.id = id;
                item.series = series;
                item.mux = link.group(2);
                item.soon = soon;
                item.poster = image.group(1);
                String around = html.substring(Math.max(0, link.start() - 500),
                        Math.min(html.length(), link.end() + 700));
                Matcher name = Pattern.compile("(?:data-title=\"|card-details-title\">)([^<\"]+)")
                        .matcher(around.substring(Math.min(500, link.start())));
                item.title = name.find() ? android.text.Html.fromHtml(name.group(1)).toString() : "";
                item.words = normalize(item.title);
                known.put(series + id, item);
            }
            // إذا توفر رابط لاحقاً يصبح العمل متاحاً
            if (item.soon && !soon) {
                item.soon = false;
                item.mux = link.group(2);
            }
            if (!into.contains(item)) into.add(item);
        }
    }

    // أحدث الإضافات: قسم الجديد في الموقع، وإلا أول القائمة
    List<Item> newest() {
        for (Map.Entry<String, List<Item>> entry : sections.entrySet()) {
            if (entry.getKey().matches(".*(جديد|حديث|أحدث|احدث|مؤخر).*")) return entry.getValue();
        }
        return all;
    }

    // للسلايدر: أحدث ما يمكن تشغيله فقط
    List<Item> playable() {
        List<Item> list = new ArrayList<>();
        for (Item item : newest()) if (!item.soon) list.add(item);
        if (list.isEmpty()) for (Item item : all) if (!item.soon) list.add(item);
        return list;
    }

    // عمل من TMDB: من مكتبتك إن وجد، وإلا بطاقة "قريباً"
    private Item external(org.json.JSONObject found, boolean series) {
        String id = found.optString("id");
        for (Item item : all) {
            if (item.series == series && item.id.equals(id)) return item;
        }
        Item item = new Item();
        item.id = id;
        item.series = series;
        item.soon = true;
        item.title = found.optString(series ? "name" : "title");
        item.poster = "https://image.tmdb.org/t/p/w500" + found.optString("poster_path");
        String date = found.optString(series ? "first_air_date" : "release_date");
        item.year = date.length() >= 4 ? date.substring(0, 4) : "";
        item.words = normalize(item.title);
        return item;
    }

    private org.json.JSONArray results(String path, int page) throws Exception {
        return new org.json.JSONObject(fetch("https://api.themoviedb.org/3/" + path
                + (path.contains("?") ? "&" : "?") + "api_key=" + KEY + "&page=" + page))
                .getJSONArray("results");
    }

    List<Item> boxOffice() {
        List<Item> list = new ArrayList<>();
        try {
            for (int page = 1; page <= 3; page++) {
                org.json.JSONArray found = results("discover/movie?sort_by=revenue.desc", page);
                for (int i = 0; i < found.length(); i++) list.add(external(found.getJSONObject(i), false));
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    // أفلام أبطال مارفل (MCU) بدون أنيميشن أو وثائقيات، من الأحدث إلى الأقدم
    List<Item> marvel() {
        List<Item> list = new ArrayList<>();
        String today = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        try {
            for (int page = 1; page <= 4; page++) {
                org.json.JSONArray found = results("discover/movie?with_companies=420&with_keywords=180547"
                        + "&without_genres=16,99,10770&with_runtime.gte=70"
                        + "&sort_by=primary_release_date.desc&primary_release_date.lte=" + today, page);
                for (int i = 0; i < found.length(); i++) list.add(external(found.getJSONObject(i), false));
                if (found.length() < 20) break;
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    // تاريخ الإصدار ولغة العمل، تُحفظ بعد أول جلب
    void details(android.content.Context context, List<Item> items) {
        android.content.SharedPreferences saved =
                context.getSharedPreferences("details", android.content.Context.MODE_PRIVATE);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        for (Item item : items) {
            pool.execute(() -> {
                String key = item.series + item.id;
                String known = saved.getString(key, null);
                if (known == null) {
                    try {
                        org.json.JSONObject data = new org.json.JSONObject(fetch("https://api.themoviedb.org/3/"
                                + (item.series ? "tv/" : "movie/") + item.id + "?api_key=" + KEY));
                        known = data.optString(item.series ? "first_air_date" : "release_date")
                                + "|" + data.optString("original_language");
                        saved.edit().putString(key, known).apply();
                    } catch (Exception e) {
                        return;
                    }
                }
                int split = known.indexOf('|');
                item.date = known.substring(0, split);
                item.language = known.substring(split + 1);
            });
        }
        pool.shutdown();
        try {
            pool.awaitTermination(25, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
        }
    }

    // القسم كاملاً، بما فيه غير المتوفر
    List<Item> everything(String key) {
        return complete.containsKey(key) ? complete.get(key) : sections.get(key);
    }

    void replace(String key, List<Item> list) {
        sections.put(key, list);
        complete.put(key, list);
    }

    // قسم "الإضافات الأخيرة" في الموقع، وإلا قسم الجديد
    String latestKey() {
        for (String key : sections.keySet()) {
            if (key.matches(".*(الأخير|الاخير|الإضافات|الاضافات).*")) return key;
        }
        return null;
    }

    // نفس أقسام الهاتف لشاشة التلفزيون، بالمتوفر فقط
    Map<String, List<Item>> tvSections() {
        Map<String, List<Item>> out = new LinkedHashMap<>();
        List<Item> newest = newest();
        put(out, "الأعمال الجديدة", latest);
        for (Map.Entry<String, List<Item>> entry : sections.entrySet()) {
            String name = entry.getKey();
            if (entry.getValue() == newest || name.contains("2025") || name.contains("مميز")
                    || name.contains("الأكثر مشاهدة") || name.contains("ترك")) continue;
            if (name.contains("مختار")) {
                put(out, "مقترحات يومية", daily());
            } else if (name.contains("مسلسل")) {
                List<Item> others = new ArrayList<>(entry.getValue());
                others.removeAll(turkish);
                put(out, name, others);
                put(out, "مسلسلات تركية", turkish);
            } else {
                put(out, name, entry.getValue());
            }
        }
        put(out, "مسلسلات تركية", turkish);
        put(out, "أفضل 10 هذا الأسبوع", top());
        put(out, "أفضل أفلام 2026",
                ranked("discover/movie?sort_by=popularity.desc&primary_release_year=2026", false, 20));
        put(out, "أعلى الإيرادات في تاريخ السينما", boxOffice());
        put(out, "سلسلة أفلام مارفل", marvel());
        return out;
    }

    private static void put(Map<String, List<Item>> out, String name, List<Item> items) {
        List<Item> playable = new ArrayList<>();
        for (Item item : items) if (!item.soon) playable.add(item);
        if (!playable.isEmpty()) out.put(name, playable);
    }

    // ترتيب حسب الإصدار، وقسم المسلسلات التركية
    final List<Item> latest = new ArrayList<>();
    final List<Item> turkish = new ArrayList<>();

    void arrange(android.content.Context context) {
        String key = latestKey();
        latest.addAll(key != null ? sections.get(key) : newest());
        for (Item item : newest()) if (!latest.contains(item)) latest.add(item);
        List<Item> wanted = new ArrayList<>(latest);
        for (Item item : all) {
            if (item.series && !wanted.contains(item)) wanted.add(item);
        }
        details(context, wanted);
        Comparator<Item> newestFirst = (a, b) -> b.date.compareTo(a.date);
        Collections.sort(latest, newestFirst);
        for (Item item : all) {
            if (item.series && item.language.equals("tr")) turkish.add(item);
        }
        Collections.sort(turkish, newestFirst);
    }

    // تتغير كل يوم، وتبقى ثابتة خلال اليوم نفسه
    List<Item> daily() {
        List<Item> list = new ArrayList<>();
        for (Item item : all) if (!item.soon) list.add(item);
        java.util.Calendar day = java.util.Calendar.getInstance();
        Collections.shuffle(list, new Random(day.get(java.util.Calendar.YEAR) * 1000L
                + day.get(java.util.Calendar.DAY_OF_YEAR)));
        return new ArrayList<>(list.subList(0, Math.min(20, list.size())));
    }

    // ترتيب TMDB، ونأخذ منه فقط ما هو متوفر عندك حتى يكتمل العدد
    List<Item> ranked(String path, boolean series, int wanted) {
        Map<String, Item> mine = new HashMap<>();
        for (Item item : all) {
            if (item.series == series) mine.put(item.id, item);
        }
        List<Item> list = new ArrayList<>();
        try {
            for (int page = 1; page <= 8 && list.size() < wanted; page++) {
                org.json.JSONObject answer = new org.json.JSONObject(fetch("https://api.themoviedb.org/3/"
                        + path + (path.contains("?") ? "&" : "?") + "api_key=" + KEY + "&page=" + page));
                org.json.JSONArray results = answer.getJSONArray("results");
                for (int i = 0; i < results.length() && list.size() < wanted; i++) {
                    Item item = mine.get(results.getJSONObject(i).optString("id"));
                    if (item != null && !list.contains(item)) list.add(item);
                }
                if (page >= answer.optInt("total_pages", 1)) break;
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    // أفضل 10 هذا الأسبوع كما هي في TMDB، وغير المتوفر "قريباً"
    List<Item> top() {
        List<Item> top = new ArrayList<>();
        try {
            org.json.JSONArray found = results("trending/all/week", 1);
            for (int i = 0; i < found.length() && top.size() < 10; i++) {
                org.json.JSONObject item = found.getJSONObject(i);
                String type = item.optString("media_type");
                if (type.equals("movie") || type.equals("tv")) {
                    top.add(external(item, type.equals("tv")));
                }
            }
        } catch (Exception ignored) {
        }
        return top;
    }
}
