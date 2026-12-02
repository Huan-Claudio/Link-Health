package br.edu.pucgoias.app.reminders;
import android.content.*;
public class MealReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent) {
        PendingResult pending=goAsync();
        MealReminders.get(context).alarm(intent.getStringExtra("owner"),intent.getLongExtra("due",0),pending::finish);
    }
}
