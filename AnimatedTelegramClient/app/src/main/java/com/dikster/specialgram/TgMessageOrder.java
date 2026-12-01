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
        return NativeCore.compareMessageOrder(
                first.getDate(), first.getId(), second.getDate(), second.getId());
    }
}
