package iq.jafari.mathana;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** يستقبل المنبّه ويشغّل خدمة الصوت في المقدمة */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        Intent s = new Intent(c, PlayerService.class).setAction(PlayerService.ACTION_FIRE);
        try {
            c.startForegroundService(s);
        } catch (Exception e) {
            e.printStackTrace();
            Scheduler.scheduleNext(c);
        }
    }
}
