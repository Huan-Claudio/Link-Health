package br.edu.pucgoias.app.reminders;
import static org.junit.Assert.*;
import java.time.*;
import java.util.*;
import org.junit.Test;

public class MealScheduleTest {
    private MealSchedule.Meal meal(String id,String time) { return new MealSchedule.Meal(id,"Refeição",LocalTime.parse(time)); }
    @Test public void thirteenHoursMeansSaoPauloInsteadOfUtc() {
        assertEquals(Instant.parse("2026-11-29T16:00:00Z").toEpochMilli(),
                MealSchedule.next(meal("a","13:00:00"),Instant.parse("2026-11-29T15:59:00Z")));
    }
    @Test public void enablingAfterTheMealDoesNotBackfillIt() {
        assertEquals(Instant.parse("2026-11-30T16:00:00Z").toEpochMilli(),
                MealSchedule.next(meal("a","13:00:00"),Instant.parse("2026-11-29T16:00:00Z")));
    }
    @Test public void dayRolloverUsesTheClinicalCalendar() {
        assertEquals(Instant.parse("2026-12-01T03:01:00Z").toEpochMilli(),
                MealSchedule.next(meal("a","00:01:00"),Instant.parse("2026-12-01T02:59:00Z")));
    }
    @Test public void historicalDaylightSavingDoesNotAssumeTwentyFourHours() {
        assertEquals(Instant.parse("2018-11-04T03:30:00Z").toEpochMilli(),
                MealSchedule.next(meal("a","01:30:00"),Instant.parse("2018-11-03T06:00:00Z")));
    }
    @Test public void equalNamesAndTimesRemainSeparateMealsInOneBatch() {
        long due=Instant.parse("2026-11-29T16:00:00Z").toEpochMilli();
        List<MealSchedule.Meal> meals=Arrays.asList(meal("a","13:00:00"),meal("b","13:00:00"),meal("c","14:00:00"));
        assertEquals(2,MealSchedule.due(meals,due,Instant.ofEpochMilli(due+500)).size());
    }
    @Test public void lateOldEventsAndEarlyEventsDoNotProduceReminders() {
        long due=Instant.parse("2026-11-29T16:00:00Z").toEpochMilli();
        assertTrue(MealSchedule.due(Arrays.asList(meal("a","13:00:00")),due,Instant.ofEpochMilli(due+MealSchedule.DELIVERY_WINDOW_MILLIS+1)).isEmpty());
        assertTrue(MealSchedule.due(Arrays.asList(meal("a","13:00:00")),due,Instant.ofEpochMilli(due-60000)).isEmpty());
    }
    @Test public void deletingOrChangingTheTimeInvalidatesAnOldAlarm() {
        long due=Instant.parse("2026-11-29T16:00:00Z").toEpochMilli();
        assertTrue(MealSchedule.due(Collections.emptyList(),due,Instant.ofEpochMilli(due)).isEmpty());
        assertTrue(MealSchedule.due(Arrays.asList(meal("a","14:00:00")),due,Instant.ofEpochMilli(due)).isEmpty());
    }
}
