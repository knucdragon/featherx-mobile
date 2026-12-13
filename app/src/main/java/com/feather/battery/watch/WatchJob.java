package com.feather.battery.watch;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** 정해진 간격마다 잠깐 깨어나 확인하고 바로 끝냄 */
public class WatchJob extends JobService {
    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            try {
                Monitor.tick(getApplicationContext(), false);
            } finally {
                jobFinished(params, false);
            }
        }, "watch").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
