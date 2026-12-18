package ru.purpir.element;

/** Duration rules in ticks. A capped hit must never shorten a longer spell. */
enum ElementDuration {
    REFRESH, SWORD_HIT, ADD;

    int combine(int remaining, int ticks) {
        return switch (this) {
            case REFRESH -> Math.max(remaining, ticks);
            case SWORD_HIT -> remaining >= 45 * 20 ? remaining : Math.min(45 * 20, remaining + ticks);
            case ADD -> (int) Math.min(Integer.MAX_VALUE, (long) remaining + ticks);
        };
    }
}
