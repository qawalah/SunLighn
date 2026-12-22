package dev.qawalah.sunlighn;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 6.40 (someone liked your guide and you learned it only by opening the bell): twice a day at most, with a network, what is
 * new in People as one quiet notification. Off until you say yes to it (after your first publish, or in Settings).
 */
public final class PeopleCheck extends JobService {
    private static final int JOB = 640;

    static boolean on(Context c) { return Notes.prefs(c).getBoolean("people_notes", false) && Social.signedIn(c); }

    /** Sets the job, or takes it away, as the switch and the account say. */
    static void plan(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        if (!on(c)) {
            js.cancel(JOB);
            return;
        }
        for (JobInfo i : js.getAllPendingJobs()) if (i.getId() == JOB) return;       // set again it would start its 12 hours anew
        js.schedule(new JobInfo.Builder(JOB, new ComponentName(c, PeopleCheck.class))
                .setPeriodic(12 * 3_600_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }

    @Override public boolean onStartJob(JobParameters params) {
        Context app = getApplicationContext();
        new Thread(() -> {
            check(app);
            jobFinished(params, false);
        }).start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) { return false; }

    static void check(Context c) {
        if (!on(c) || !Notes.may(c)) return;
        Object json = Social.fetch(c, Social.ACTIVITY);
        JSONArray items = json instanceof JSONObject ? ((JSONObject) json).optJSONArray("items") : null;
        if (items == null) return;
        long told = Notes.prefs(c).getLong("people_told", 0), newest = told;
        int n = 0;
        JSONObject first = null;
        for (int i = 0; i < items.length(); i++) {
            JSONObject o = items.optJSONObject(i);
            if (o == null || o.optBoolean("seen") || o.optLong("created") <= told || what(o).isEmpty()) continue;
            newest = Math.max(newest, o.optLong("created"));
            if (first == null) first = o;
            n++;
        }
        if (first == null) return;
        Notes.prefs(c).edit().putLong("people_told", newest).apply();
        String said = first.optString("name") + what(first);
        if (n == 1) Notes.show(c, Notes.PEOPLE, said, "In People", "activity", "");
        else Notes.show(c, Notes.PEOPLE, n + " new things in People", said + ", and " + (n - 1) + " more", "activity", "");
    }

    /** What someone did, after their name (the bell's page says it with the same words); "" for a kind not known. */
    static String what(JSONObject a) {
        String title = a.optString("title"), it = title.isEmpty() ? "your guide" : title;
        switch (a.optString("kind")) {
            case "like": return " liked " + it;
            case "comment": return " commented on " + it;
            case "reply": return " replied to you on " + (title.isEmpty() ? "a guide" : title);
            case "result": return " shot your " + (title.isEmpty() ? "guide" : title);
            case "save": return " saved " + it;
            case "follow": return " started following you";
            case "friend_ask": return " asked to be friends";
            case "friend_ok": return " accepted: you are friends";
            default: return "";
        }
    }
}
