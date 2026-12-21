package com.carter.schoolcontrol;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class SchoolWidgetProvider extends AppWidgetProvider {
    public static final String ACTION_REFRESH = "com.carter.schoolcontrol.REFRESH_WIDGET";
    private static final String FILE_NAME = "school_schedule.json";
    private static final String[] DAYS = {
        "sunday", "monday", "tuesday", "wednesday",
        "thursday", "friday", "saturday"
    };

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        refreshAll(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent == null ? null : intent.getAction();
        if (ACTION_REFRESH.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            refreshAll(context);
        }
    }

    private static void refreshAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        ComponentName component = new ComponentName(context, SchoolWidgetProvider.class);
        int[] ids = manager.getAppWidgetIds(component);
        if (ids == null || ids.length == 0) return;

        WidgetState state = calculateState(context);
        for (int id : ids) {
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.school_widget);
            views.setTextViewText(R.id.widget_status, state.status);
            views.setTextViewText(R.id.widget_subject, state.subject);
            views.setTextViewText(R.id.widget_details, state.details);
            views.setTextViewText(R.id.widget_next, state.next);
            if (state.remainingMs > 0) {
                views.setViewVisibility(R.id.widget_timer, android.view.View.VISIBLE);
                views.setChronometer(R.id.widget_timer,
                        SystemClock.elapsedRealtime() + state.remainingMs,
                        null, true);
                views.setChronometerCountDown(R.id.widget_timer, true);
            } else {
                views.setViewVisibility(R.id.widget_timer, android.view.View.GONE);
            }

            Intent launch = context.getPackageManager()
                    .getLaunchIntentForPackage(context.getPackageName());
            if (launch != null) {
                PendingIntent pi = PendingIntent.getActivity(
                        context, 1, launch,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                views.setOnClickPendingIntent(R.id.widget_root, pi);
            }
            manager.updateAppWidget(id, views);
        }
        scheduleNext(context, state.nextBoundaryMs);
    }

    private static WidgetState calculateState(Context context) {
        WidgetState out = new WidgetState();
        long now = System.currentTimeMillis();

        try {
            JSONArray lessons = readTodayLessons(context);
            if (lessons == null || lessons.length() == 0) {
                out.status = "НЕТ УРОКОВ";
                out.subject = "Сегодня занятий нет";
                out.details = "";
                out.next = "";
                return out;
            }

            JSONObject nextLesson = null;
            long nextStart = 0;
            JSONObject currentLesson = null;
            long currentEnd = 0;

            for (int i = 0; i < lessons.length(); i++) {
                JSONObject lesson = lessons.getJSONObject(i);
                long start = timeToday(lesson.getString("start"));
                long end = timeToday(lesson.getString("end"));

                if (now >= start && now < end) {
                    currentLesson = lesson;
                    currentEnd = end;
                    if (i + 1 < lessons.length()) {
                        nextLesson = lessons.getJSONObject(i + 1);
                        nextStart = timeToday(nextLesson.getString("start"));
                    }
                    break;
                }
                if (now < start) {
                    nextLesson = lesson;
                    nextStart = start;
                    break;
                }
            }

            if (currentLesson != null) {
                out.status = "ИДЁТ УРОК";
                out.subject = currentLesson.optString("subject", "Урок");
                out.details = currentLesson.optString("number", "?") + " урок • каб. "
                        + currentLesson.optString("room", "—");
                out.remainingMs = Math.max(0, currentEnd - now);
                out.nextBoundaryMs = currentEnd;
                if (nextLesson != null) {
                    out.next = "Далее: " + nextLesson.optString("subject", "Следующий урок")
                            + " • " + nextLesson.optString("start", "");
                } else {
                    out.next = "Это последний урок";
                }
            } else if (nextLesson != null) {
                out.status = (now < nextStart) ? "ПЕРЕМЕНА / ДО УРОКОВ" : "ПЕРЕМЕНА";
                out.subject = "Следующий урок: " + nextLesson.optString("subject", "—");
                out.details = nextLesson.optString("number", "?") + " урок • каб. "
                        + nextLesson.optString("room", "—") + " • "
                        + nextLesson.optString("start", "");
                out.remainingMs = Math.max(0, nextStart - now);
                out.nextBoundaryMs = nextStart;
                out.next = "Начало следующего урока";
            } else {
                out.status = "УРОКИ ЗАКОНЧИЛИСЬ";
                out.subject = "До завтра!";
                out.details = "";
                out.next = "";
            }
        } catch (Exception e) {
            out.status = "ОТКРОЙТЕ ПРИЛОЖЕНИЕ";
            out.subject = "Не удалось прочитать расписание";
            out.details = "Запустите SCHOOL CONTROL";
            out.next = "";
        }
        return out;
    }

    private static JSONArray readTodayLessons(Context context) throws Exception {
        File file = new File(context.getFilesDir(), FILE_NAME);
        if (!file.exists()) return null;

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        }
        JSONObject root = new JSONObject(output.toString("UTF-8"));
        Calendar calendar = Calendar.getInstance();
        String day = DAYS[calendar.get(Calendar.DAY_OF_WEEK) - 1];
        return root.optJSONArray(day);
    }

    private static long timeToday(String value) throws Exception {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        format.setTimeZone(TimeZone.getDefault());
        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        return format.parse(date + " " + value).getTime();
    }

    private static void scheduleNext(Context context, long boundary) {
        if (boundary <= System.currentTimeMillis()) return;
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(context, SchoolWidgetProvider.class);
        intent.setAction(ACTION_REFRESH);
        PendingIntent pending = PendingIntent.getBroadcast(
                context, 77, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, boundary + 500, pending);
    }

    private static class WidgetState {
        String status = "SCHOOL CONTROL";
        String subject = "Откройте приложение";
        String details = "";
        String next = "";
        long remainingMs = 0;
        long nextBoundaryMs = 0;
    }
}
