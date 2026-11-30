package br.edu.pucgoias.app.reminders;
import android.app.job.*;
import java.util.concurrent.atomic.AtomicBoolean;
public class MealReminderJobService extends JobService {
    private AtomicBoolean stopped;
    @Override public boolean onStartJob(JobParameters params) {
        AtomicBoolean current=new AtomicBoolean();stopped=current;
        MealReminders.get(this).refresh(false,()->{if(!current.get())jobFinished(params,false);});
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) { if(stopped!=null)stopped.set(true);return true; }
}
