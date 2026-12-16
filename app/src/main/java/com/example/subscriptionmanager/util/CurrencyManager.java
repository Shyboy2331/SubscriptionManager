package com.example.subscriptionmanager.util;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.subscriptionmanager.model.Subscription;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Currency;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 多币种与实时汇率管理。
 *
 * 设计：
 * 1. 默认显示货币由系统语言/地区自动识别（例如 zh-CN -> CNY、en-US -> USD、ja-JP -> JPY），
 *    用户也可以在设置页主动改为其他货币（手动选择优先于自动识别）。
 * 2. 每条订阅记录保存自己的“官方定价货币”（price + currency），应用统一把官方定价
 *    按实时汇率换算为当前显示货币后再进行月均、年度、预算、排行等统计。
 * 3. 汇率来自公开接口（依次尝试多个来源），成功后缓存到 SharedPreferences；
 *    无网络且无缓存时使用内置参考汇率兜底，并在设置页明确提示“离线参考汇率”。
 * 4. 汇率以人民币（CNY）为基准：rates[X] 表示 1 CNY 可兑换 X。
 */
public final class CurrencyManager {

    private static final String TAG = "CurrencyManager";
    private static final String PREFS = "currency_prefs";
    private static final String KEY_MANUAL = "manual_currency";
    private static final String KEY_RATES = "rates_map";
    private static final String KEY_UPDATED_AT = "rates_updated_at";

    public static final String AUTO = "";
    public static final String BASE_CURRENCY = "CNY";
    public static final String ACTION_CURRENCY_UPDATED =
            "com.example.subscriptionmanager.action.CURRENCY_UPDATED";

    /** 汇率缓存有效期：6 小时；用户也可以手动点击刷新。 */
    private static final long STALE_MILLIS = 6L * 60L * 60L * 1000L;
    private static final int CONNECT_TIMEOUT = 8000;
    private static final int READ_TIMEOUT = 10000;

    /** 顺序即设置页下拉列表顺序。 */
    private static final String[] SUPPORTED_CODES = {
            "CNY", "USD", "EUR", "GBP", "JPY", "HKD", "KRW", "SGD", "AUD", "CAD"
    };

    private static final Map<String, String> CURRENCY_NAMES = new LinkedHashMap<>();
    private static final Map<String, String> CURRENCY_SYMBOLS = new LinkedHashMap<>();

    static {
        CURRENCY_NAMES.put("CNY", "人民币");
        CURRENCY_NAMES.put("USD", "美元");
        CURRENCY_NAMES.put("EUR", "欧元");
        CURRENCY_NAMES.put("GBP", "英镑");
        CURRENCY_NAMES.put("JPY", "日元");
        CURRENCY_NAMES.put("HKD", "港币");
        CURRENCY_NAMES.put("KRW", "韩元");
        CURRENCY_NAMES.put("SGD", "新加坡元");
        CURRENCY_NAMES.put("AUD", "澳大利亚元");
        CURRENCY_NAMES.put("CAD", "加拿大元");

        CURRENCY_SYMBOLS.put("CNY", "¥");
        CURRENCY_SYMBOLS.put("USD", "$");
        CURRENCY_SYMBOLS.put("EUR", "€");
        CURRENCY_SYMBOLS.put("GBP", "£");
        CURRENCY_SYMBOLS.put("JPY", "JP¥");
        CURRENCY_SYMBOLS.put("HKD", "HK$");
        CURRENCY_SYMBOLS.put("KRW", "₩");
        CURRENCY_SYMBOLS.put("SGD", "S$");
        CURRENCY_SYMBOLS.put("AUD", "A$");
        CURRENCY_SYMBOLS.put("CAD", "C$");
    }

    /** 内置兜底参考汇率（1 CNY = X），仅在既无网络又无本地缓存时使用。 */
    private static final Map<String, Double> FALLBACK_RATES = new LinkedHashMap<>();

    static {
        FALLBACK_RATES.put("CNY", 1.0);
        FALLBACK_RATES.put("USD", 0.149091);
        FALLBACK_RATES.put("EUR", 0.138692);
        FALLBACK_RATES.put("GBP", 0.116161);
        FALLBACK_RATES.put("JPY", 24.135091);
        FALLBACK_RATES.put("HKD", 1.167982);
        FALLBACK_RATES.put("KRW", 197.980598);
        FALLBACK_RATES.put("SGD", 0.19372);
        FALLBACK_RATES.put("AUD", 0.231677);
        FALLBACK_RATES.put("CAD", 0.214949);
    }

    private static final String[] RATE_URLS = {
            "https://open.er-api.com/v6/latest/CNY",
            "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/cny.json",
            "https://api.frankfurter.app/latest?from=CNY"
    };

    public interface RatesCallback {
        /** 在主线程回调。 */
        void onComplete(boolean success, String message);
    }

    private static volatile CurrencyManager instance;

    private final Context appContext;
    private final SharedPreferences prefs;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Map<String, Double> cachedRates = new LinkedHashMap<>();

    private boolean refreshing;
    private RatesCallback pendingCallback;

    private CurrencyManager(Context context) {
        this.appContext = context.getApplicationContext();
        this.prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        loadCachedRates();
    }

    public static CurrencyManager getInstance(Context context) {
        if (instance == null) {
            synchronized (CurrencyManager.class) {
                if (instance == null) {
                    instance = new CurrencyManager(context);
                }
            }
        }
        return instance;
    }

    // ------------------------------------------------------------------
    // 货币列表 / 系统语言识别
    // ------------------------------------------------------------------

    public static List<String> supportedCodes() {
        return new ArrayList<>(Arrays.asList(SUPPORTED_CODES));
    }

    public static boolean isSupported(String code) {
        return code != null && CURRENCY_NAMES.containsKey(code.toUpperCase(Locale.ROOT));
    }

    public static String normalizeCode(String code) {
        return code == null ? BASE_CURRENCY : code.trim().toUpperCase(Locale.ROOT);
    }

    public static String currencyName(String code) {
        String name = CURRENCY_NAMES.get(normalizeCode(code));
        return name == null ? normalizeCode(code) : name;
    }

    public static String currencySymbol(String code) {
        String symbol = CURRENCY_SYMBOLS.get(normalizeCode(code));
        return symbol == null ? normalizeCode(code) + " " : symbol;
    }

    /** 例如 "CNY 人民币（¥）"。 */
    public static String currencyDisplayLabel(String code) {
        String c = normalizeCode(code);
        return c + " " + currencyName(c) + "（" + currencySymbol(c) + "）";
    }

    /** 根据系统语言与国家/地区自动推断默认显示货币。 */
    public String detectSystemCurrency() {
        Locale locale = Locale.getDefault();
        String language = locale.getLanguage();
        // 先按系统语言判断主要币种（如 zh-Hans-US 仍视为中文环境 -> CNY）
        if ("zh".equals(language)) {
            return "CNY";
        }
        if ("ja".equals(language)) {
            return "JPY";
        }
        if ("ko".equals(language)) {
            return "KRW";
        }
        String country = locale.getCountry();
        if (!country.isEmpty()) {
            try {
                Currency currency = Currency.getInstance(locale);
                if (currency != null && isSupported(currency.getCurrencyCode())) {
                    return currency.getCurrencyCode();
                }
            } catch (IllegalArgumentException ignored) {
                // 某些地区没有对应 ISO 货币，继续按语言兜底
            }
        }
        if ("de".equals(language) || "fr".equals(language) || "es".equals(language)
                || "it".equals(language) || "pt".equals(language) || "nl".equals(language)) {
            return "EUR";
        }
        if ("en".equals(language)) {
            return "USD";
        }
        return "USD";
    }

    /** 设置页展示用：系统语言信息。 */
    public String getSystemLocaleText() {
        Locale locale = Locale.getDefault();
        return locale.getDisplayName(Locale.CHINA) + "（" + locale.toLanguageTag() + "）";
    }

    // ------------------------------------------------------------------
    // 当前显示货币
    // ------------------------------------------------------------------

    public boolean isAutoCurrency() {
        return prefs.getString(KEY_MANUAL, AUTO).isEmpty();
    }

    /** 手动选择的货币；未手动设置时返回按系统语言自动识别的结果。 */
    public String getDisplayCurrency() {
        String manual = normalizeCode(prefs.getString(KEY_MANUAL, AUTO));
        if (isSupported(manual)) {
            return manual;
        }
        return detectSystemCurrency();
    }

    /** 传入空字符串表示恢复“跟随系统语言”。 */
    public void setDisplayCurrency(String code) {
        SharedPreferences.Editor editor = prefs.edit();
        if (code == null || code.trim().isEmpty() || !isSupported(code)) {
            editor.remove(KEY_MANUAL);
        } else {
            editor.putString(KEY_MANUAL, code.trim().toUpperCase(Locale.ROOT));
        }
        editor.apply();
        broadcastCurrencyUpdated();
    }

    // ------------------------------------------------------------------
    // 汇率读取 / 换算 / 格式化
    // ------------------------------------------------------------------

    public Map<String, Double> getEffectiveRates() {
        Map<String, Double> map = new LinkedHashMap<>(FALLBACK_RATES);
        synchronized (cachedRates) {
            map.putAll(cachedRates);
        }
        map.put(BASE_CURRENCY, 1.0);
        return map;
    }

    /** 1 CNY 可兑换多少 code。 */
    public double rateOf(String code) {
        String c = normalizeCode(code);
        if (BASE_CURRENCY.equals(c)) {
            return 1.0;
        }
        synchronized (cachedRates) {
            Double cached = cachedRates.get(c);
            if (cached != null && cached > 0) {
                return cached;
            }
        }
        Double fallback = FALLBACK_RATES.get(c);
        return fallback == null ? 1.0 : fallback;
    }

    public double convert(double amount, String fromCode, String toCode) {
        String from = normalizeCode(fromCode);
        String to = normalizeCode(toCode);
        if (from.equals(to) || amount == 0) {
            return amount;
        }
        return amount / rateOf(from) * rateOf(to);
    }

    public double convertToDisplay(double amount, String fromCode) {
        return convert(amount, fromCode, getDisplayCurrency());
    }

    /** 按当前显示货币格式化（参数本身已经是显示货币金额）。 */
    public String money(double displayAmount) {
        return formatAmount(displayAmount, getDisplayCurrency());
    }

    /** 把某货币金额换算成显示货币后格式化。 */
    public String moneyFrom(double amount, String fromCode) {
        return money(convertToDisplay(amount, fromCode));
    }

    /** 以原始货币符号展示官方定价，例如 "$20.00"。 */
    public String moneyNative(double amount, String currencyCode) {
        return formatAmount(amount, normalizeCode(currencyCode));
    }

    public static String formatAmount(double amount, String currencyCode) {
        String code = normalizeCode(currencyCode);
        String symbol = currencySymbol(code);
        String sign = amount < 0 ? "-" : "";
        return String.format(Locale.CHINA, "%s%s%.2f", sign, symbol, Math.abs(amount));
    }

    /** 订阅月均费用（换算为当前显示货币，自定义周期按天数折算）。 */
    public double monthlyCostOf(Subscription s) {
        if (s == null) {
            return 0;
        }
        return monthlyCostOf(s.getPrice(), s.getCurrency(), s.getCycleType(), s.getCycleValue());
    }

    public double monthlyCostOf(double price, String priceCurrency, String cycleType, int cycleValue) {
        double converted = convertToDisplay(price, priceCurrency);
        return SubscriptionCalculator.monthlyCost(cycleType, cycleValue, converted);
    }

    /** 历史累计支出（换算为当前显示货币）。 */
    public double historicalSpendOf(Subscription s) {
        if (s == null) {
            return 0;
        }
        return convertToDisplay(SubscriptionCalculator.historicalSpend(s), s.getCurrency());
    }

    // ------------------------------------------------------------------
    // 汇率缓存与联网刷新
    // ------------------------------------------------------------------

    private void loadCachedRates() {
        String raw = prefs.getString(KEY_RATES, "");
        synchronized (cachedRates) {
            cachedRates.clear();
            if (raw == null || raw.isEmpty()) {
                return;
            }
            for (String line : raw.split("\n")) {
                String[] parts = line.split(":");
                if (parts.length == 2) {
                    try {
                        double value = Double.parseDouble(parts[1]);
                        if (value > 0) {
                            cachedRates.put(normalizeCode(parts[0]), value);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
    }

    private void saveRates(Map<String, Double> rates, long fetchedAt) {
        StringBuilder sb = new StringBuilder();
        for (String code : SUPPORTED_CODES) {
            Double v = rates.get(code);
            if (v != null && v > 0) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(code).append(':').append(v);
            }
        }
        prefs.edit()
                .putString(KEY_RATES, sb.toString())
                .putLong(KEY_UPDATED_AT, fetchedAt)
                .apply();
        synchronized (cachedRates) {
            cachedRates.clear();
            for (String code : SUPPORTED_CODES) {
                Double v = rates.get(code);
                if (v != null && v > 0) {
                    cachedRates.put(code, v);
                }
            }
        }
    }

    public long getRatesUpdatedAt() {
        return prefs.getLong(KEY_UPDATED_AT, 0L);
    }

    public boolean isUsingFallbackRates() {
        return getRatesUpdatedAt() <= 0L;
    }

    /** 启动时调用：无缓存或超过 6 小时则后台刷新；结果通过广播通知界面。 */
    public void refreshRatesIfStale() {
        long age = System.currentTimeMillis() - getRatesUpdatedAt();
        if (getRatesUpdatedAt() <= 0L || age > STALE_MILLIS) {
            refreshRates(null);
        }
    }

    public boolean isRefreshing() {
        return refreshing;
    }

    /**
     * 联网刷新实时汇率。依次尝试三个公开接口，全部失败时保留缓存/兜底汇率。
     */
    public void refreshRates(final RatesCallback callback) {
        if (refreshing) {
            if (callback != null) {
                pendingCallback = callback;
            }
            return;
        }
        refreshing = true;
        executor.execute(() -> {
            Map<String, Double> fetched = null;
            String lastError = "网络请求失败";
            for (String url : RATE_URLS) {
                try {
                    fetched = fetchRatesFrom(url);
                    if (fetched != null && fetched.size() >= 2) {
                        break;
                    }
                } catch (Exception e) {
                    lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
                    Log.w(TAG, "汇率接口失败 " + url + " -> " + lastError);
                    fetched = null;
                }
            }
            final boolean success = fetched != null && fetched.size() >= 2;
            if (success) {
                saveRates(fetched, System.currentTimeMillis());
            }
            final String message = success ? "实时汇率已更新" : ("汇率更新失败：" + lastError);
            mainHandler.post(() -> {
                refreshing = false;
                broadcastCurrencyUpdated();
                if (callback != null) {
                    callback.onComplete(success, message);
                }
                if (pendingCallback != null) {
                    RatesCallback pending = pendingCallback;
                    pendingCallback = null;
                    pending.onComplete(success, message);
                }
            });
        });
    }

    private Map<String, Double> fetchRatesFrom(String urlText) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlText).openConnection();
        conn.setConnectTimeout(CONNECT_TIMEOUT);
        conn.setReadTimeout(READ_TIMEOUT);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("User-Agent", "SubscriptionManager/1.1");
        try {
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("HTTP " + code);
            }
            String body = readStream(conn.getInputStream());
            JSONObject root = new JSONObject(body);
            if (root.has("result") && !"success".equalsIgnoreCase(root.optString("result"))) {
                throw new IllegalStateException("接口返回失败");
            }
            JSONObject ratesObj = null;
            if (root.has("rates")) {
                ratesObj = root.optJSONObject("rates");
            } else if (root.has("cny")) {
                // fawazahmed0/currency-api 返回小写币种
                ratesObj = root.optJSONObject("cny");
            }
            if (ratesObj == null) {
                throw new IllegalStateException("响应缺少 rates");
            }
            Map<String, Double> result = new LinkedHashMap<>();
            result.put(BASE_CURRENCY, 1.0);
            for (String supported : SUPPORTED_CODES) {
                double value = ratesObj.optDouble(supported, Double.NaN);
                if (Double.isNaN(value)) {
                    value = ratesObj.optDouble(supported.toLowerCase(Locale.ROOT), Double.NaN);
                }
                if (!Double.isNaN(value) && value > 0) {
                    result.put(supported, value);
                }
            }
            if (result.size() < 2) {
                throw new IllegalStateException("未解析到有效币种汇率");
            }
            return result;
        } finally {
            conn.disconnect();
        }
    }

    private String readStream(InputStream inputStream) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    /** 设置页展示用：汇率摘要。 */
    public String getRateSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.CHINA, "1 USD ≈ %.4f CNY", convert(1.0, "USD", BASE_CURRENCY)));
        sb.append("；");
        sb.append(String.format(Locale.CHINA, "1 CNY ≈ %.4f USD", rateOf("USD")));
        if (isUsingFallbackRates()) {
            sb.append("\n当前使用内置参考汇率（尚未成功联网更新）");
        } else {
            String time = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
                    .format(new Date(getRatesUpdatedAt()));
            sb.append("\n最近更新：").append(time).append("（联网获取）");
        }
        return sb.toString();
    }

    private void broadcastCurrencyUpdated() {
        Intent intent = new Intent(ACTION_CURRENCY_UPDATED);
        intent.setPackage(appContext.getPackageName());
        appContext.sendBroadcast(intent);
    }
}
