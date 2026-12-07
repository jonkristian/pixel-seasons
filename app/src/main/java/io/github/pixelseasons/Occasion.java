package io.github.pixelseasons;

import java.time.LocalDateTime;
import java.time.Month;

/** The season and the special days, from the local date. Pure, so the tests can walk the calendar. */
final class Occasion {
    enum Season { WINTER, SPRING, SUMMER, AUTUMN }

    private Occasion() {}

    static Season season(LocalDateTime t) {
        switch (t.getMonth()) {
            case DECEMBER: case JANUARY: case FEBRUARY: case MARCH: return Season.WINTER;
            case APRIL: case MAY: return Season.SPRING;
            case JUNE: case JULY: case AUGUST: return Season.SUMMER;
            case NOVEMBER: return t.getDayOfMonth() >= 15 ? Season.WINTER : Season.AUTUMN;
            default: return Season.AUTUMN;
        }
    }

    /** Snow lies on the ground from mid-November to the end of March, or whenever it is snowing. */
    static boolean snowOnGround(LocalDateTime t, Weather w) {
        return season(t) == Season.WINTER || (w != null && w.kind == Weather.Kind.SNOW);
    }

    /** Lights on the house and the tree: 1 December to 6 January. */
    static boolean christmasLights(LocalDateTime t) {
        return t.getMonth() == Month.DECEMBER || (t.getMonth() == Month.JANUARY && t.getDayOfMonth() <= 6);
    }

    /** Santa's sleigh: 1 to 26 December. */
    static boolean christmas(LocalDateTime t) {
        return t.getMonth() == Month.DECEMBER && t.getDayOfMonth() <= 26;
    }

    /** Fireworks: New Year's Eve from six in the evening to two at night. */
    static boolean newYear(LocalDateTime t) {
        return (t.getMonth() == Month.DECEMBER && t.getDayOfMonth() == 31 && t.getHour() >= 18)
                || (t.getMonth() == Month.JANUARY && t.getDayOfMonth() == 1 && t.getHour() < 2);
    }

    /** Pumpkins and bats: 15 to 31 October. */
    static boolean halloween(LocalDateTime t) {
        return t.getMonth() == Month.OCTOBER && t.getDayOfMonth() >= 15;
    }

    /** The flag goes up on 17 May and Christmas Day, from eight in the morning until sunset or nine at night. */
    static boolean flagDay(LocalDateTime t) {
        boolean day = (t.getMonth() == Month.MAY && t.getDayOfMonth() == 17)
                || (t.getMonth() == Month.DECEMBER && t.getDayOfMonth() == 25);
        return day && t.getHour() >= 8 && t.getHour() < 21;
    }
}
