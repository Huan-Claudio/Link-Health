package br.edu.pucgoias.app.reminders;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import br.edu.pucgoias.app.R;
import br.edu.pucgoias.app.ui.paciente.PlanoAlimentarActivity;
import java.time.*;
import java.time.format.DateTimeFormatter;

final class MealReminderScheduler {
    static final String CHANNEL="meal_reminders";
    static final String ACCEPTANCE_CHANNEL="invitation_acceptances";
    private static final int ALARM_ID=7401;
    private final Context context;
    private final AlarmManager alarms;
    private final NotificationManager notifications;
    MealReminderScheduler(Context context) {
        this.context=context;alarms=context.getSystemService(AlarmManager.class);notifications=context.getSystemService(NotificationManager.class);
    }
    void channel() {
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Lembretes de refeições",NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("Avisos dos horários das refeições do seu plano alimentar.");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        notifications.createNotificationChannel(channel);
    }
    boolean permitted() {
        return permitted(CHANNEL);
    }
    boolean acceptancePermitted() { return permitted(ACCEPTANCE_CHANNEL); }
    private boolean permitted(String id) {
        if(!notifications.areNotificationsEnabled())return false;
        NotificationChannel channel=notifications.getNotificationChannel(id);
        return channel==null || channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    boolean exact() { return Build.VERSION.SDK_INT<31 || alarms.canScheduleExactAlarms(); }
    private PendingIntent pending(String owner,long due,int flags) {
        Intent intent=new Intent(context,MealReminderReceiver.class).setAction("br.edu.pucgoias.app.MEAL_REMINDER")
                .setData(Uri.parse("linkhealth://meal-reminders/next")).putExtra("owner",owner).putExtra("due",due);
        return PendingIntent.getBroadcast(context,ALARM_ID,intent,flags|PendingIntent.FLAG_IMMUTABLE);
    }
    void schedule(String owner,long due) {
        PendingIntent intent=pending(owner,due,PendingIntent.FLAG_UPDATE_CURRENT);
        try {
            if(exact()){alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,due,intent);return;}
        } catch(SecurityException revoked) { /* Recalcula com a permissao disponivel. */ }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,due,intent);
    }
    void cancelAlarm() {
        PendingIntent intent=pending("",0,PendingIntent.FLAG_NO_CREATE);
        if(intent!=null){alarms.cancel(intent);intent.cancel();}
    }
    void clearNotifications() {
        clear(CHANNEL);clear(ACCEPTANCE_CHANNEL);
    }
    void clearMeals() { clear(CHANNEL); }
    private void clear(String channel) {
        for(android.service.notification.StatusBarNotification notification:notifications.getActiveNotifications())
            if(channel.equals(notification.getNotification().getChannelId()))notifications.cancel(notification.getTag(),notification.getId());
    }
    void acceptanceChannel() {
        NotificationChannel channel=new NotificationChannel(ACCEPTANCE_CHANNEL,"Aceites de convites",NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("Avisos quando um paciente aceita seu convite de acompanhamento.");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);notifications.createNotificationChannel(channel);
    }
    void postAcceptance(String owner,String id,String patientName,long acceptedAt) {
        Intent open=new Intent(context,br.edu.pucgoias.app.ui.nutricionista.HomeNutricionistaActivity.class)
                .setData(Uri.parse("linkhealth://invitation-acceptances/"+owner+"/"+id))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap=PendingIntent.getActivity(context,7403,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification notification=new Notification.Builder(context,ACCEPTANCE_CHANNEL)
                .setSmallIcon(R.drawable.ic_notifications).setContentTitle("Convite aceito")
                .setContentText(patientName+" aceitou seu convite de acompanhamento.")
                .setCategory(Notification.CATEGORY_SOCIAL).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(tap).setAutoCancel(true).setOnlyAlertOnce(true).setWhen(acceptedAt).setShowWhen(true).build();
        notifications.notify("acceptance:"+owner+":"+id,2,notification);
    }
    void post(String owner,MealSchedule.Meal meal,LocalDate date,long due) {
        Intent open=new Intent(context,PlanoAlimentarActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap=PendingIntent.getActivity(context,ALARM_ID,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification notification=new Notification.Builder(context,CHANNEL)
                .setSmallIcon(R.drawable.ic_notifications).setContentTitle("Hora da sua refeição")
                .setContentText(meal.name+" · "+meal.time.format(DateTimeFormatter.ofPattern("HH:mm")))
                .setCategory(Notification.CATEGORY_REMINDER).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(tap).setAutoCancel(true).setWhen(due).setShowWhen(true).build();
        notifications.notify("meal:"+owner+":"+date+":"+meal.logicalId,1,notification);
    }
}
