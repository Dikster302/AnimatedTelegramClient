package com.dikster.specialgram;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Telegram-style grouping and ordering for story owners and their stories. */
public final class TdStoryListFilter {
    private TdStoryListFilter() { }

    public static List<TgStory> ordered(List<TgStory> stories) {
        Map<Long, List<TgStory>> grouped = new LinkedHashMap<>();
        if (stories != null) {
            List<TgStory> chronological = new ArrayList<>();
            for (TgStory story : stories) if (story != null) chronological.add(story);
            chronological.sort((left, right) -> NativeCore.compareStoryOrder(
                    left.getDate(), left.getStoryId(), right.getDate(), right.getStoryId()));
            for (TgStory story : chronological)
                grouped.computeIfAbsent(story.getChatId(), ignored -> new ArrayList<>()).add(story);
        }

        List<List<TgStory>> groups = new ArrayList<>(grouped.values());
        groups.sort((left, right) -> NativeCore.compareStoryGroupOrder(
                hasUnviewed(left), latestDate(left), left.get(0).getChatId(),
                hasUnviewed(right), latestDate(right), right.get(0).getChatId()));

        List<TgStory> result = new ArrayList<>();
        for (List<TgStory> group : groups) {
            group.sort((left, right) -> NativeCore.compareStoryOrder(
                    left.getDate(), left.getStoryId(), right.getDate(), right.getStoryId()));
            result.addAll(group);
        }
        return result;
    }

    public static List<TgStory> forChat(List<TgStory> stories, long chatId) {
        List<TgStory> result = new ArrayList<>();
        if (stories != null) for (TgStory story : stories)
            if (story != null && story.getChatId() == chatId) result.add(story);
        result.sort((left, right) -> NativeCore.compareStoryOrder(
                left.getDate(), left.getStoryId(), right.getDate(), right.getStoryId()));
        return result;
    }

    public static TgStory firstToView(List<TgStory> stories, long chatId) {
        List<TgStory> group = forChat(stories, chatId);
        for (TgStory story : group) if (!story.isViewed()) return story;
        return group.isEmpty() ? null : group.get(0);
    }

    private static boolean hasUnviewed(List<TgStory> stories) {
        for (TgStory story : stories) if (!story.isViewed()) return true;
        return false;
    }

    private static int latestDate(List<TgStory> stories) {
        int latest = 0;
        for (TgStory story : stories) latest = Math.max(latest, story.getDate());
        return latest;
    }
}
