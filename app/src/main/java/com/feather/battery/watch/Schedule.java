package com.feather.battery.watch;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

import com.feather.battery.core.L;
import com.feather.battery.core.Prefs;

/**
 * 깨어나는 간격. 15분 이상은 시스템 예약 작업(다른 앱 작업과 묶어 처리해 가장 가벼움),
 * 10분은 예약 작업 최소 간격보다 짧아서 절전 중에도 울리는 느슨한 알람으로 깨움.
 */
public final class Schedule {
    public static final int[] CHOICES = {10, 15, 30, 60, 180};
    public static final int DEFAULT = 60;
    private static final int JOB_ID = 7;
    private static final String KEY = "interval";

    private Schedule() {}

    public static int minutes(Context c) {
        int m = (int) new Prefs(c).getLong(KEY, DEFAULT);
        for (int x : CHOICES) if (x == m) return m;
        return DEFAULT;
    }

    public static String label(int m) {
        return m < 60 ? m + "분" : (m / 60) + "시간";
    }

    public static void set(Context c, int m) {
        new Prefs(c).putLong(KEY, m);
        apply(c);
    }

    /** 지금 설정대로 다시 걸기 (앱 시작·재부팅·간격 변경 때) */
    public static void apply(Context c) {
        int m = minutes(c);
        JobScheduler js = c.getSystemService(JobScheduler.class);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (m >= 15) {
            am.cancel(alarmIntent(c));
            long period = m * 60_000L;
            JobInfo cur = js.getPendingJob(JOB_ID);
            if (cur != null && cur.getIntervalMillis() == period) return;
            JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(c, WatchJob.class))
                    .setPeriodic(period, Math.max(5 * 60_000L, period / 4))
                    .setPersisted(true)
                    .build();
            int r = js.schedule(job);
            L.i("schedule job " + m + "m -> " + r);
        } else {
            js.cancel(JOB_ID);
            next(c);
        }
    }

    /** 10분 간격: 다음 알람 걸기 (깨어날 때마다 다음 것을 다시 검) */
    static void next(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        long at = SystemClock.elapsedRealtime() + minutes(c) * 60_000L;
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarmIntent(c));
        L.i("schedule alarm " + minutes(c) + "m");
    }

    private static PendingIntent alarmIntent(Context c) {
        Intent i = new Intent(c, TickReceiver.class).setAction(TickReceiver.TICK);
        return PendingIntent.getBroadcast(c, 3, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
