package com.my.expense;

import android.app.Activity;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;

public class MainActivity extends Activity {
    static class Tx {
        String bank; long time; double in, out; boolean moved;
    }
    static final Pattern AMOUNT = Pattern.compile(
        "(debited|credited|transferred|paid|received)(?:\\s+with)?\\s+ETB\\s*-?\\s*([\\d,]+(?:\\.\\d+)?)",
        Pattern.CASE_INSENSITIVE);
    static final Pattern TOTAL = Pattern.compile(
        "total of\\s+ETB\\s*([\\d,]+(?:\\.\\d+)?)", Pattern.CASE_INSENSITIVE);
    TextView view;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        view = new TextView(this);
        view.setTextSize(16);
        view.setPadding(32, 32, 32, 32);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(view);
        setContentView(scroll);
        if (checkSelfPermission("android.permission.READ_SMS") == 0) show();
        else requestPermissions(new String[]{"android.permission.READ_SMS"}, 1);
    }

    @Override
    public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (r.length > 0 && r[0] == 0) show();
        else view.setText("SMS ፈቃድ ያስፈልጋል።");
    }

    static double num(String s) {
        return Double.parseDouble(s.replace(",", ""));
    }

    List<Tx> read() {
        List<Tx> list = new ArrayList<>();
        Cursor c = getContentResolver().query(Uri.parse("content://sms/inbox"),
            new String[]{"address", "body", "date"}, null, null, "date ASC");
        if (c == null) return list;
        while (c.moveToNext()) {
            String from = String.valueOf(c.getString(0)).toUpperCase();
            String bank = from.equals("CBE") ? "CBE"
                : from.contains("DASHEN") ? "Dashen"
                : from.equals("NIB") ? "NIB"
                : from.equals("127") ? "telebirr" : null;
            String body = c.getString(1);
            if (bank == null || body == null) continue;
            Matcher m = AMOUNT.matcher(body);
            if (!m.find()) continue;
            Tx t = new Tx();
            t.bank = bank;
            t.time = c.getLong(2);
            String type = m.group(1).toLowerCase();
            if (type.equals("credited") || type.equals("received")) {
                t.in = num(m.group(2));
            } else {
                Matcher total = TOTAL.matcher(body);
                t.out = num(total.find() ? total.group(1) : m.group(2));
                Matcher fee = Pattern.compile("service fee is\\s+ETB\\s*(\\d+(?:\\.\\d+)?)").matcher(body);
                if (fee.find()) t.out += num(fee.group(1));
            }
        }
        c.close();
        return list;
    }

    // በራስ ባንኮች መካከል ዝውውር፦ ክፍያው ብቻ ወጪ ይሆናል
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

    String sum(List<Tx> list, String title, long start) {
        double in = 0, out = 0;
        for (Tx t : list)
            if (t.time >= start) { in += t.in; out += t.out; }
        return String.format(Locale.US,
            "%s\n  ገቢ: %,.2f\n  ወጪ: %,.2f\n\n", title, in, out);
    }

    void show() {
        List<Tx> list = read();
        pair(list);
        Calendar day = Calendar.getInstance();
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);
        Calendar week = (Calendar) day.clone();
        week.add(Calendar.DATE, -((week.get(Calendar.DAY_OF_WEEK) + 5) % 7));
        Calendar month = (Calendar) day.clone();
        month.set(Calendar.DAY_OF_MONTH, 1);
        Calendar year = (Calendar) day.clone();
        year.set(Calendar.DAY_OF_YEAR, 1);

        StringBuilder s = new StringBuilder();
        s.append(sum(list, "ዛሬ", day.getTimeInMillis()));
        s.append(sum(list, "በዚህ ሳምንት", week.getTimeInMillis()));
        s.append(sum(list, "በዚህ ወር", month.getTimeInMillis()));
        s.append(sum(list, "በዚህ አመት", year.getTimeInMillis()));
        s.append("የቅርብ ጊዜ\n");
        SimpleDateFormat f = new SimpleDateFormat("dd/MM HH:mm", Locale.US);
        for (int i = list.size() - 1; i >= 0 && i >= list.size() - 30; i--) {
            Tx t = list.get(i);
            s.append(String.format(Locale.US, "%s %s  +%,.2f  -%,.2f%s\n",
                f.format(new Date(t.time)), t.bank, t.in, t.out,
                t.moved ? " (ዝውውር)" : ""));
        }
        view.setText(s.toString());
    }
}
