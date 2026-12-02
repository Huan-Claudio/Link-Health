package br.edu.pucgoias.app.reminders;
import android.content.*;
public class MealReminderLifecycleReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent) {
        String action=intent.getAction();
        if(!java.util.Arrays.asList(Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,
                "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
                "android.app.action.APP_BLOCK_STATE_CHANGED",
                "android.app.action.NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED").contains(action))return;
        MealReminders reminders=MealReminders.get(context);
        reminders.reconcile();
        reminders.refresh(false,null);
    }
}
