package com.dikster.specialgram;

import java.util.Comparator;

/** Stable chronological ordering for TDLib and optimistic local messages. */
public final class TgMessageOrder {
    public static final Comparator<TgMessage> CHRONOLOGICAL = TgMessageOrder::compare;
    private TgMessageOrder() { }

    public static int compare(TgMessage first, TgMessage second) {
        if (first == second) return 0;
        if (first == null) return 1;
        if (second == null) return -1;
        int byDate = Integer.compare(first.getDate(), second.getDate());
        if (byDate != 0) return byDate;

        // TDLib message IDs increase with message order. Use them to break
        // same-second ties; keep stable insertion order for synthetic local IDs.
        long firstId = first.getId();
        long secondId = second.getId();
        if (firstId > 0L && secondId > 0L) return Long.compare(firstId, secondId);
        if (firstId > 0L) return -1;
        if (secondId > 0L) return 1;
        return 0;
    }
}
