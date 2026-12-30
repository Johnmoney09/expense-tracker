package com.my.expense;

import android.app.Activity;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    static class Tx {
        String bank;
        long time;
        double in;
        double out;
        boolean moved;
    }

    static final Pattern MONEY_AMOUNT = Pattern.compile(
        "(?:ETB|Birr|ብር)\\s*[-+]?\\s*([\\d,]+(?:\\.\\d+)?)|([\\d,]+(?:\\.\\d+)?)\\s*(?:ETB|Birr|ብር)",
        Pattern.CASE_INSENSITIVE
    );
    static final Pattern TOTAL = Pattern.compile(
        "(?:total\\s+of|total)\\s*(?:ETB|Birr|ብር)?\\s*([\\d,]+(?:\\.\\d+)?)",
        Pattern.CASE_INSENSITIVE
    );
    static final Pattern FEE = Pattern.compile(
        "(?:service\\s+fee(?:\\s+is)?|fee(?:\\s+is)?|charge(?:\\s+is)?)\\s*(?:ETB|Birr|ብር)?\\s*([\\d,]+(?:\\.\\d+)?)",
        Pattern.CASE_INSENSITIVE
    );
    static final Pattern TX_KEYWORDS = Pattern.compile(
        "\\b(debited|credited|transferred|transfer|paid|received|withdrawn|withdraw|deposit|deposited|sent|purchased|payment|balance)\\b|ተቀብለዋል|ተከፍሏል|ተላልፏል|ወጪ|ገቢ|ቀሪ",
        Pattern.CASE_INSENSITIVE
    );
    static final Pattern OTP_NOISE = Pattern.compile(
        "\\b(otp|verification\\s*code|one[-\\s]*time\\s*password|reset\\s*pin)\\b",
        Pattern.CASE_INSENSITIVE
    );
    static final Pattern CREDIT_WORDS = Pattern.compile(
        "\\b(credited|received|deposited|deposit|incoming)\\b|ተቀብለዋል|ገቢ",
        Pattern.CASE_INSENSITIVE
    );
    static final Pattern NAME_PATTERN = Pattern.compile(
        "(?:Dear|Hello|Hi)\\s+([A-Za-z][A-Za-z\\s]{2,25}?)[,!\\n\\r.]",
        Pattern.CASE_INSENSITIVE
    );
    static final Pattern BALANCE_PATTERN = Pattern.compile(
        "(?:current|available|new|remaining)?\\s*(?:balance|bal)\\s*(?:is|:)?\\s*(?:ETB|Birr|ብር)?\\s*([\\d,]+(?:\\.\\d+)?)",
        Pattern.CASE_INSENSITIVE
    );

    LinearLayout contentArea;
    TextView navHomeBtn, navReportBtn;
    String ownerName = "ተጠቃሚ";
    Double latestBalance = null;
    boolean showingHome = true;
    List<Tx> cachedList = new ArrayList<>();

    final int BG_COLOR = Color.parseColor("#F5F7FB");
    final int CARD_COLOR = Color.WHITE;
    final int PRIMARY = Color.parseColor("#254EDB");
    final int TEXT_DARK = Color.parseColor("#111827");
    final int TEXT_MUTED = Color.parseColor("#6B7280");
    final int GREEN = Color.parseColor("#10B981");
    final int RED = Color.parseColor("#EF4444");
    final int GREEN_BG = Color.parseColor("#ECFDF5");
    final int RED_BG = Color.parseColor("#FEF2F2");

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        buildShell();
        if (checkSelfPermission("android.permission.READ_SMS") == 0) {
            loadDataAndRender();
        } else {
            requestPermissions(new String[]{"android.permission.READ_SMS"}, 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (r.length > 0 && r[0] == 0) {
            loadDataAndRender();
        } else {
            showMessage("SMS ፈቃድ ያስፈልጋል።");
        }
    }

    private void buildShell() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG_COLOR);
        root.setFitsSystemWindows(true);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        );
        root.addView(scroll, scrollLp);

        contentArea = new LinearLayout(this);
        contentArea.setOrientation(LinearLayout.VERTICAL);
        contentArea.setPadding(dp(16), dp(16), dp(16), dp(24));
        scroll.addView(contentArea);

        LinearLayout bottomNav = new LinearLayout(this);
        bottomNav.setOrientation(LinearLayout.HORIZONTAL);
        bottomNav.setBackgroundColor(Color.WHITE);
        bottomNav.setPadding(dp(12), dp(10), dp(12), dp(12));
        bottomNav.setElevation(dp(8));

        navHomeBtn = createNavButton("🏠  መነሻ", true);
        navHomeBtn.setOnClickListener(v -> {
            showingHome = true;
            updateNavStyle();
            renderHome();
        });

        navReportBtn = createNavButton("📊  ሪፖርት", false);
        navReportBtn.setOnClickListener(v -> {
            showingHome = false;
            updateNavStyle();
            renderReport();
        });

        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        btnLp.setMargins(dp(6), 0, dp(6), 0);
        bottomNav.addView(navHomeBtn, btnLp);
        bottomNav.addView(navReportBtn, btnLp);

        root.addView(bottomNav, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        setContentView(root);
    }

    private TextView createNavButton(String text, boolean active) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(15);
        tv.setTypeface(null, Typeface.BOLD);
        styleNavButton(tv, active);
        return tv;
    }

    private void styleNavButton(TextView tv, boolean active) {
        tv.setTextColor(active ? PRIMARY : TEXT_MUTED);
        tv.setBackground(roundedBg(active ? Color.parseColor("#E0E7FF") : Color.TRANSPARENT, dp(14)));
    }

    private void updateNavStyle() {
        styleNavButton(navHomeBtn, showingHome);
        styleNavButton(navReportBtn, !showingHome);
    }

    private void showMessage(String msg) {
        contentArea.removeAllViews();
        TextView tv = new TextView(this);
        tv.setText(msg);
        tv.setTextSize(16);
        tv.setTextColor(TEXT_DARK);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(20), dp(60), dp(20), dp(20));
        contentArea.addView(tv);
    }

    private void loadDataAndRender() {
        cachedList = read();
        pair(cachedList);
        if (showingHome) renderHome();
        else renderReport();
    }

    private void renderHome() {
        contentArea.removeAllViews();

        long todayStart = startOfDay(0);
        double todayIn = 0, todayOut = 0;
        double totalIn = 0, totalOut = 0;
        List<Tx> todayList = new ArrayList<>();

        for (Tx t : cachedList) {
            totalIn += t.in;
            totalOut += t.out;
            if (t.time >= todayStart) {
                todayIn += t.in;
                todayOut += t.out;
                todayList.add(t);
            }
        }

        double displayBalance = (latestBalance != null) ? latestBalance : (totalIn - totalOut);

        LinearLayout headerCard = new LinearLayout(this);
        headerCard.setOrientation(LinearLayout.HORIZONTAL);
        headerCard.setGravity(Gravity.CENTER_VERTICAL);
        headerCard.setBackground(roundedBg(CARD_COLOR, dp(20)));
        headerCard.setPadding(dp(16), dp(18), dp(16), dp(18));

        LinearLayout leftHeader = new LinearLayout(this);
        leftHeader.setOrientation(LinearLayout.HORIZONTAL);
        leftHeader.setGravity(Gravity.CENTER_VERTICAL);

        TextView avatar = new TextView(this);
        avatar.setText(ownerName.substring(0, 1).toUpperCase());
        avatar.setGravity(Gravity.CENTER);
        avatar.setTextColor(Color.WHITE);
        avatar.setTextSize(18);
        avatar.setTypeface(null, Typeface.BOLD);
        avatar.setBackground(roundedBg(PRIMARY, dp(24)));
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        avLp.setMarginEnd(dp(12));
        leftHeader.addView(avatar, avLp);

        LinearLayout nameCol = new LinearLayout(this);
        nameCol.setOrientation(LinearLayout.VERTICAL);

        TextView greet = new TextView(this);
        greet.setText("እንኳን በደህና ተመለሱ");
        greet.setTextSize(12);
        greet.setTextColor(TEXT_MUTED);
        nameCol.addView(greet);

        TextView nameTv = new TextView(this);
        nameTv.setText(ownerName);
        nameTv.setTextSize(17);
        nameTv.setTextColor(TEXT_DARK);
        nameTv.setTypeface(null, Typeface.BOLD);
        nameCol.addView(nameTv);

        leftHeader.addView(nameCol);
        headerCard.addView(leftHeader, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout rightHeader = new LinearLayout(this);
        rightHeader.setOrientation(LinearLayout.VERTICAL);
        rightHeader.setGravity(Gravity.END);

        TextView balLabel = new TextView(this);
        balLabel.setText("ETB  ቀሪ ሂሳብ");
        balLabel.setTextSize(11);
        balLabel.setTextColor(TEXT_MUTED);
        rightHeader.addView(balLabel);

        TextView balVal = new TextView(this);
        balVal.setText(String.format(Locale.US, "%,.2f", displayBalance));
        balVal.setTextSize(19);
        balVal.setTextColor(TEXT_DARK);
        balVal.setTypeface(null, Typeface.BOLD);
        rightHeader.addView(balVal);

        headerCard.addView(rightHeader);
        addWithBottomMargin(headerCard, dp(16));

        TextView secTodaySummary = sectionTitle("የዛሬ ማጠቃለያ");
        addWithBottomMargin(secTodaySummary, dp(8));

        LinearLayout summaryRow = new LinearLayout(this);
        summaryRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout inCard = buildStatMiniCard("↓  ገቢ", todayIn, GREEN, GREEN_BG);
        LinearLayout outCard = buildStatMiniCard("↑  ወጪ", todayOut, RED, RED_BG);

        LinearLayout.LayoutParams cLp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp1.setMarginEnd(dp(6));
        LinearLayout.LayoutParams cLp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp2.setMarginStart(dp(6));

        summaryRow.addView(inCard, cLp1);
        summaryRow.addView(outCard, cLp2);
        addWithBottomMargin(summaryRow, dp(20));

        TextView secTx = sectionTitle("የዛሬ ግብይቶች (" + todayList.size() + ")");
        addWithBottomMargin(secTx, dp(8));

        if (todayList.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("ዛሬ የተመዘገበ ግብይት የለም።");
            empty.setTextSize(14);
            empty.setTextColor(TEXT_MUTED);
            empty.setGravity(Gravity.CENTER);
            empty.setBackground(roundedBg(CARD_COLOR, dp(16)));
            empty.setPadding(dp(16), dp(28), dp(16), dp(28));
            addWithBottomMargin(empty, dp(12));
        } else {
            SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.US);
            for (int i = todayList.size() - 1; i >= 0; i--) {
                Tx t = todayList.get(i);
                addWithBottomMargin(buildTxCard(t, timeFmt.format(t.time)), dp(10));
            }
        }
    }

    private void renderReport() {
        contentArea.removeAllViews();

        TextView title = new TextView(this);
        title.setText("የገንዘብ ሪፖርት");
        title.setTextSize(22);
        title.setTextColor(TEXT_DARK);
        title.setTypeface(null, Typeface.BOLD);
        addWithBottomMargin(title, dp(14));

        long todayStart = startOfDay(0);
        long yesterdayStart = startOfDay(-1);

        Calendar weekCal = Calendar.getInstance();
        weekCal.setTimeInMillis(todayStart);
        weekCal.add(Calendar.DATE, -((weekCal.get(Calendar.DAY_OF_WEEK) + 5) % 7));
        long weekStart = weekCal.getTimeInMillis();

        Calendar monthCal = Calendar.getInstance();
        monthCal.setTimeInMillis(todayStart);
        monthCal.set(Calendar.DAY_OF_MONTH, 1);
        long monthStart = monthCal.getTimeInMillis();

        Calendar yearCal = Calendar.getInstance();
        yearCal.setTimeInMillis(todayStart);
        yearCal.set(Calendar.DAY_OF_YEAR, 1);
        long yearStart = yearCal.getTimeInMillis();

        addWithBottomMargin(buildReportCard("የትናንት", yesterdayStart, todayStart), dp(12));
        addWithBottomMargin(buildReportCard("የዛሬ", todayStart, Long.MAX_VALUE), dp(12));
        addWithBottomMargin(buildReportCard("የዚህ ሳምንት", weekStart, Long.MAX_VALUE), dp(12));
        addWithBottomMargin(buildReportCard("የዚህ ወር", monthStart, Long.MAX_VALUE), dp(12));
        addWithBottomMargin(buildReportCard("የዚህ ዓመት", yearStart, Long.MAX_VALUE), dp(12));
        addWithBottomMargin(buildReportCard("ጠቅላላ", 0L, Long.MAX_VALUE), dp(12));
    }

    private LinearLayout buildReportCard(String label, long start, long end) {
        double inSum = 0, outSum = 0;
        for (Tx t : cachedList) {
            if (t.time >= start && t.time < end) {
                inSum += t.in;
                outSum += t.out;
            }
        }
        double net = inSum - outSum;

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundedBg(CARD_COLOR, dp(18)));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextSize(16);
        lbl.setTextColor(TEXT_DARK);
        lbl.setTypeface(null, Typeface.BOLD);
        topRow.addView(lbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView netTv = new TextView(this);
        netTv.setText(String.format(Locale.US, "%s%,.2f ETB", net >= 0 ? "+" : "", net));
        netTv.setTextSize(13);
        netTv.setTextColor(net >= 0 ? GREEN : RED);
        netTv.setTypeface(null, Typeface.BOLD);
        topRow.addView(netTv);

        card.addView(topRow);

        LinearLayout vals = new LinearLayout(this);
        vals.setOrientation(LinearLayout.HORIZONTAL);
        vals.setPadding(0, dp(12), 0, 0);

        vals.addView(buildReportSide("ገቢ", inSum, GREEN), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        vals.addView(buildReportSide("ወጪ", outSum, RED), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.addView(vals);
        return card;
    }

    private LinearLayout buildReportSide(String title, double amount, int color) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(12);
        t.setTextColor(TEXT_MUTED);
        col.addView(t);

        TextView v = new TextView(this);
        v.setText(String.format(Locale.US, "%,.2f", amount));
        v.setTextSize(17);
        v.setTextColor(color);
        v.setTypeface(null, Typeface.BOLD);
        col.addView(v);

        return col;
    }

    private LinearLayout buildStatMiniCard(String label, double amount, int color, int bgColor) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundedBg(CARD_COLOR, dp(18)));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));

        TextView badge = new TextView(this);
        badge.setText(label);
        badge.setTextSize(13);
        badge.setTextColor(color);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setBackground(roundedBg(bgColor, dp(10)));
        badge.setPadding(dp(10), dp(4), dp(10), dp(4));
        card.addView(badge, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        TextView val = new TextView(this);
        val.setText(String.format(Locale.US, "%,.2f", amount));
        val.setTextSize(18);
        val.setTextColor(TEXT_DARK);
        val.setTypeface(null, Typeface.BOLD);
        val.setPadding(0, dp(10), 0, 0);
        card.addView(val);

        return card;
    }

    private LinearLayout buildTxCard(Tx t, String timeStr) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(roundedBg(CARD_COLOR, dp(16)));
        card.setPadding(dp(14), dp(12), dp(14), dp(12));

        boolean isIncome = t.in > 0 && t.out == 0;
        int iconColor = isIncome ? GREEN : (t.moved ? PRIMARY : RED);
        int iconBg = isIncome ? GREEN_BG : (t.moved ? Color.parseColor("#E0E7FF") : RED_BG);

        String initial = (t.bank != null && !t.bank.isEmpty()) ? t.bank.substring(0, 1).toUpperCase() : "?";
        TextView icon = new TextView(this);
        icon.setText(initial);
        icon.setGravity(Gravity.CENTER);
        icon.setTextColor(iconColor);
        icon.setTextSize(16);
        icon.setTypeface(null, Typeface.BOLD);
        icon.setBackground(roundedBg(iconBg, dp(20)));
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        iLp.setMarginEnd(dp(12));
        card.addView(icon, iLp);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);

        TextView bankTv = new TextView(this);
        bankTv.setText(t.bank + (t.moved ? " (ዝውውር)" : ""));
        bankTv.setTextSize(15);
        bankTv.setTextColor(TEXT_DARK);
        bankTv.setTypeface(null, Typeface.BOLD);
        mid.addView(bankTv);

        TextView timeTv = new TextView(this);
        timeTv.setText(timeStr);
        timeTv.setTextSize(12);
        timeTv.setTextColor(TEXT_MUTED);
        mid.addView(timeTv);

        card.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView amtTv = new TextView(this);
        if (isIncome) {
            amtTv.setText(String.format(Locale.US, "+%,.2f", t.in));
            amtTv.setTextColor(GREEN);
        } else {
            amtTv.setText(String.format(Locale.US, "-%,.2f", t.out));
            amtTv.setTextColor(RED);
        }
        amtTv.setTextSize(15);
        amtTv.setTypeface(null, Typeface.BOLD);
        card.addView(amtTv);

        return card;
    }

    private TextView sectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(15);
        tv.setTextColor(TEXT_DARK);
        tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    private void addWithBottomMargin(View v, int bottomPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = bottomPx;
        contentArea.addView(v, lp);
    }

    private GradientDrawable roundedBg(int color, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private long startOfDay(int offsetDays) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DATE, offsetDays);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    static double num(String s) {
        return Double.parseDouble(s.replace(",", ""));
    }

    private String detectSenderLabel(String rawAddress, String body) {
        String addr = rawAddress == null ? "" : rawAddress.trim().toUpperCase(Locale.ROOT);
        String upperBody = body == null ? "" : body.toUpperCase(Locale.ROOT);

        if (addr.contains("CBE") || upperBody.contains("CBE BIRR") || upperBody.contains("COMMERCIAL BANK OF ETHIOPIA")) return "CBE";
        if (addr.contains("DASHEN") || upperBody.contains("DASHEN")) return "Dashen";
        if (addr.contains("NIB") || upperBody.contains("NIB INTERNATIONAL BANK")) return "NIB";
        if (addr.contains("AWASH") || upperBody.contains("AWASH BANK")) return "Awash";
        if (addr.contains("ABYSSINIA") || upperBody.contains("BANK OF ABYSSINIA")) return "Abyssinia";
        if (addr.contains("BOA") || upperBody.contains("BOA")) return "BOA";
        if (addr.contains("TELEBIRR") || addr.equals("127") || upperBody.contains("TELEBIRR")) return "Telebirr";
        if (addr.contains("MPESA") || upperBody.contains("M-PESA")) return "M-Pesa";

        if (!addr.isEmpty() && !addr.equals("NULL")) {
            return rawAddress.trim();
        }
        return "SMS";
    }

    private Double extractFirstAmount(String body) {
        Matcher m = MONEY_AMOUNT.matcher(body);
        if (!m.find()) return null;
        String raw = m.group(1) != null ? m.group(1) : m.group(2);
        if (raw == null) return null;
        try {
            return num(raw);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    List<Tx> read() {
        List<Tx> list = new ArrayList<>();
        Cursor c = getContentResolver().query(
            Uri.parse("content://sms/inbox"),
            new String[]{"address", "body", "date"},
            null, null, "date ASC"
        );
        if (c == null) return list;

        while (c.moveToNext()) {
            String rawAddr = c.getString(0);
            String body = c.getString(1);
            if (body == null || body.trim().isEmpty()) continue;

            if (OTP_NOISE.matcher(body).find()) continue;

            Double amt = extractFirstAmount(body);
            boolean hasKeyword = TX_KEYWORDS.matcher(body).find();
            if (amt == null || !hasKeyword) continue;

            Matcher nameMatcher = NAME_PATTERN.matcher(body);
            if (nameMatcher.find()) {
                String candidate = nameMatcher.group(1).trim();
                if (!candidate.equalsIgnoreCase("Customer") && candidate.length() >= 2) {
                    ownerName = candidate;
                }
            }

            Matcher balMatcher = BALANCE_PATTERN.matcher(body);
            if (balMatcher.find()) {
                try {
                    latestBalance = num(balMatcher.group(1));
                } catch (NumberFormatException ignored) {
                }
            }

            Tx t = new Tx();
            t.bank = detectSenderLabel(rawAddr, body);
            t.time = c.getLong(2);

            if (CREDIT_WORDS.matcher(body).find()) {
                t.in = amt;
            } else {
                Matcher total = TOTAL.matcher(body);
                t.out = total.find() ? num(total.group(1)) : amt;
                Matcher fee = FEE.matcher(body);
                if (fee.find()) t.out += num(fee.group(1));
            }
            list.add(t);
        }
        c.close();
        return list;
    }

    void pair(List<Tx> list) {
        for (Tx in : list) {
            if (in.in == 0) continue;
            for (Tx out : list) {
                double fee = out.out - in.in;
                if (!out.moved && !out.bank.equals(in.bank)
                    && Math.abs(in.time - out.time) <= 600000
                    && fee >= 0 && fee <= 30) {
                    out.out = fee;
                    out.moved = true;
                    in.moved = true;
                    in.in = 0;
                    break;
                }
            }
        }
    }
}
