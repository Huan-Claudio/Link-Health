package br.edu.pucgoias.app.reminders;

import java.time.*;
import java.util.*;

/** Regras de calendario independentes de Android, para manter o mesmo fuso do plano e do diario. */
public final class MealSchedule {
    public static final ZoneId ZONE=ZoneId.of("America/Sao_Paulo");
    public static final long DELIVERY_WINDOW_MILLIS=Duration.ofMinutes(30).toMillis();
    public static final class Meal {
        public final String logicalId,name;
        public final LocalTime time;
        public Meal(String logicalId,String name,LocalTime time) { this.logicalId=logicalId;this.name=name;this.time=time; }
    }
    private MealSchedule() {}
    public static long at(Meal meal,LocalDate date) { return date.atTime(meal.time).atZone(ZONE).toInstant().toEpochMilli(); }
    public static long next(Meal meal,Instant now) {
        LocalDate day=now.atZone(ZONE).toLocalDate();
        long time=at(meal,day);
        return time>now.toEpochMilli()?time:at(meal,day.plusDays(1));
    }
    public static boolean timely(long due,Instant now) {
        long delta=now.toEpochMilli()-due;return delta>=-1000 && delta<=DELIVERY_WINDOW_MILLIS;
    }
    public static List<Meal> due(List<Meal> meals,long due,Instant now) {
        if(!timely(due,now))return Collections.emptyList();
        LocalDate day=Instant.ofEpochMilli(due).atZone(ZONE).toLocalDate();
        List<Meal> found=new ArrayList<>();
        for(Meal meal:meals)if(at(meal,day)==due)found.add(meal);
        return found;
    }
}
