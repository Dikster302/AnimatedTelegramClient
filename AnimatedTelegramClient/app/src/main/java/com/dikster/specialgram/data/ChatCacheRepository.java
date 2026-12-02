package com.dikster.specialgram.data;

import android.content.Context;

import androidx.room.Room;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.dikster.specialgram.TgChat;
import com.dikster.specialgram.TgMessage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Кэш чатов и истории сообщений. Все операции БД выполняются в одном фоновом потоке. */
public final class ChatCacheRepository implements AutoCloseable {
    public interface LoadCallback { void onLoaded(List<TgChat> chats); }
    public interface MessagesCallback { void onLoaded(List<TgMessage> messages); }

    // Кэшируем разумный хвост истории каждого чата и ограничиваем общий объём базы.
    private static final int MAX_MESSAGES_PER_CHAT = 500;
    private static final int MAX_MESSAGES_TOTAL = 20000;

    private static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override public void migrate(SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS cached_messages ("
                    + "chatId INTEGER NOT NULL, messageId INTEGER NOT NULL, text TEXT, "
                    + "outgoing INTEGER NOT NULL, date INTEGER NOT NULL, read INTEGER NOT NULL, "
                    + "videoShape TEXT, videoPath TEXT, replyToMessageId INTEGER NOT NULL, "
                    + "replyToText TEXT, reactionsJson TEXT, photoPath TEXT, mediaKind TEXT, "
                    + "mediaPath TEXT, mediaName TEXT, mediaMimeType TEXT, mediaDuration INTEGER NOT NULL, "
                    + "mediaSize INTEGER NOT NULL, pinned INTEGER NOT NULL, "
                    + "PRIMARY KEY(chatId, messageId))");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_cached_messages_chatId_date "
                    + "ON cached_messages (chatId, date)");
        }
    };

    private static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override public void migrate(SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE cached_messages ADD COLUMN senderId INTEGER NOT NULL DEFAULT 0");
        }
    };

    private static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override public void migrate(SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE cached_messages ADD COLUMN mediaWaveform BLOB");
        }
    };

    private final SpecialgramDatabase database;
    private final ExecutorService io = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "specialgram-chat-cache");
        thread.setDaemon(true);
        return thread;
    });
    // Full replacement and incremental updates stay distinct: replacement deletes
    // stale rows only after a complete Main+Archive chat-list load has finished.
    private final AtomicReference<List<TgChat>> pendingSnapshot = new AtomicReference<>();
    // setChats() is called for frequent title/typing/read/story updates. Retain only
    // the latest immutable model snapshot and convert it once on the cache thread.
    private final AtomicReference<List<TgChat>> pendingChatUpsert = new AtomicReference<>();
    private final AtomicBoolean writeScheduled = new AtomicBoolean(false);
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final Object lifecycleLock = new Object();

    public ChatCacheRepository(Context context) {
        database = Room.databaseBuilder(context.getApplicationContext(),
                SpecialgramDatabase.class, "specialgram-cache.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build();
    }

    public void load(LoadCallback callback) {
        if (callback == null || closed.get()) return;
        execute(() -> {
            List<ChatEntity> rows = database.chatDao().getAll();
            List<TgChat> result = new ArrayList<>(rows.size());
            for (ChatEntity row : rows) result.add(row.toModel());
            callback.onLoaded(Collections.unmodifiableList(result));
        });
    }

    public void loadMessages(long chatId, MessagesCallback callback) {
        if (callback == null || closed.get()) return;
        execute(() -> {
            List<MessageEntity> rows = database.chatDao().getMessages(chatId);
            List<TgMessage> result = new ArrayList<>(rows.size());
            for (MessageEntity row : rows) result.add(row.toModel());
            callback.onLoaded(Collections.unmodifiableList(result));
        });
    }

    /** Сохраняет/обновляет только переданные сообщения, не затрагивая старые страницы. */
    public void upsertMessages(long chatId, List<TgMessage> messages) {
        if (closed.get() || messages == null || messages.isEmpty()) return;
        // Keep only model references on the caller (often the main thread). Entity
        // conversion includes waveform copies and reaction JSON and belongs on the
        // dedicated cache thread, not in TDLib/UI update callbacks.
        List<TgMessage> snapshot = new ArrayList<>(messages.size());
        for (TgMessage message : messages) if (message != null) snapshot.add(message);
        if (snapshot.isEmpty()) return;
        execute(() -> {
            List<MessageEntity> rows = new ArrayList<>(snapshot.size());
            for (TgMessage message : snapshot) rows.add(MessageEntity.from(chatId, message));
            database.chatDao().upsertMessages(rows);
            pruneMessageCache(chatId);
        });
    }

    public void deleteMessages(long chatId, List<Long> messageIds) {
        if (closed.get() || messageIds == null || messageIds.isEmpty()) return;
        List<Long> ids = new ArrayList<>(messageIds);
        execute(() -> database.chatDao().deleteMessages(chatId, ids));
    }

    /** Атомарно заменяет временный ID отправки на подтверждённый TDLib ID. */
    public void replaceMessageId(long chatId, long oldMessageId, TgMessage confirmedMessage) {
        if (closed.get() || confirmedMessage == null) return;
        execute(() -> {
            MessageEntity row = MessageEntity.from(chatId, confirmedMessage);
            database.runInTransaction(() -> {
                database.chatDao().deleteMessages(chatId, Collections.singletonList(oldMessageId));
                database.chatDao().upsertMessages(Collections.singletonList(row));
                pruneMessageCache(chatId);
            });
        });
    }

    private void pruneMessageCache(long chatId) {
        database.chatDao().pruneMessagesForChat(chatId, MAX_MESSAGES_PER_CHAT);
        // Запускаем глобальную очистку только при заметном превышении лимита.
        if (database.chatDao().getCachedMessageCount() > MAX_MESSAGES_TOTAL + 1000)
            database.chatDao().pruneMessagesGlobally(MAX_MESSAGES_TOTAL);
    }

    /** Синхронизирует отметки прочтения исходящих сообщений для любого чата. */
    public void markOutgoingMessagesRead(long chatId, long lastReadMessageId) {
        if (closed.get()) return;
        execute(() -> database.chatDao().markOutgoingMessagesRead(chatId, lastReadMessageId));
    }

    public void clearMessages(long chatId) {
        if (closed.get()) return;
        execute(() -> database.chatDao().clearMessages(chatId));
    }

    /** Сохраняет частичные TDLib-обновления, не удаляя ещё не загруженные чаты. */
    public void upsertChats(List<TgChat> chats) {
        if (closed.get() || chats == null || chats.isEmpty()) return;
        // TgChat is immutable, so a shallow list snapshot is safe and much cheaper
        // than allocating a ChatEntity for every row on every TDLib update.
        List<TgChat> snapshot = Collections.unmodifiableList(new ArrayList<>(chats));
        synchronized (lifecycleLock) {
            if (closed.get()) return;
            pendingChatUpsert.set(snapshot);
            scheduleWriteLocked();
        }
    }

    /** Заменяет полный снимок списка чатов; быстрые обновления объединяются. */
    public void replaceAll(List<TgChat> chats) {
        List<TgChat> snapshot = chats == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(chats));
        synchronized (lifecycleLock) {
            if (closed.get()) return;
            // A complete replacement snapshot supersedes older pending incremental
            // snapshots. Later upserts will be applied after this replacement.
            pendingChatUpsert.set(null);
            pendingSnapshot.set(snapshot);
            scheduleWriteLocked();
        }
    }

    private void execute(Runnable task) {
        if (task == null) return;
        synchronized (lifecycleLock) {
            if (closed.get()) return;
            try { io.execute(task); }
            catch (RuntimeException ignored) { }
        }
    }

    private void scheduleWrite() {
        synchronized (lifecycleLock) {
            if (!closed.get()) scheduleWriteLocked();
        }
    }

    /** Must be called while holding lifecycleLock so close() is queued after this writer. */
    private void scheduleWriteLocked() {
        if (!writeScheduled.compareAndSet(false, true)) return;
        try {
            io.execute(this::drainPendingSnapshots);
        } catch (RuntimeException rejected) {
            writeScheduled.set(false);
        }
    }

    private void drainPendingSnapshots() {
        final List<TgChat> replacement;
        final List<TgChat> updates;
        synchronized (lifecycleLock) {
            replacement = pendingSnapshot.getAndSet(null);
            updates = pendingChatUpsert.getAndSet(null);
            // Release the slot before doing disk work. A burst can then enqueue one
            // follow-up drain behind already queued DB operations instead of keeping
            // this worker in an endless loop while TDLib continues to publish updates.
            writeScheduled.set(false);
        }

        if (replacement != null) {
            try {
                List<ChatEntity> rows = new ArrayList<>(replacement.size());
                for (TgChat chat : replacement)
                    if (chat != null) rows.add(ChatEntity.from(chat));
                database.runInTransaction(() -> {
                    database.chatDao().deleteAll();
                    if (!rows.isEmpty()) database.chatDao().insertAll(rows);
                });
            } catch (RuntimeException ignored) { }
        }

        if (updates != null && !updates.isEmpty()) {
            try {
                List<ChatEntity> rows = new ArrayList<>(updates.size());
                for (TgChat chat : updates)
                    if (chat != null) rows.add(ChatEntity.from(chat));
                if (!rows.isEmpty()) database.chatDao().upsertChats(rows);
            } catch (RuntimeException ignored) { }
        }

        synchronized (lifecycleLock) {
            if (!closed.get() && (pendingSnapshot.get() != null
                    || pendingChatUpsert.get() != null)) scheduleWriteLocked();
        }
    }

    @Override public void close() {
        synchronized (lifecycleLock) {
            if (!closed.compareAndSet(false, true)) return;
            // All previously submitted writes are ahead of this task on the single-thread
            // executor. Flush the last coalesced snapshot before closing Room.
            try {
                io.execute(() -> {
                    List<TgChat> snapshot = pendingSnapshot.getAndSet(null);
                    List<TgChat> updates = pendingChatUpsert.getAndSet(null);
                    try {
                        if (snapshot != null) {
                            List<ChatEntity> rows = new ArrayList<>(snapshot.size());
                            for (TgChat chat : snapshot)
                                if (chat != null) rows.add(ChatEntity.from(chat));
                            database.runInTransaction(() -> {
                                database.chatDao().deleteAll();
                                if (!rows.isEmpty()) database.chatDao().insertAll(rows);
                            });
                        }
                        if (updates != null && !updates.isEmpty()) {
                            List<ChatEntity> rows = new ArrayList<>(updates.size());
                            for (TgChat chat : updates)
                                if (chat != null) rows.add(ChatEntity.from(chat));
                            if (!rows.isEmpty()) database.chatDao().upsertChats(rows);
                        }
                    } catch (RuntimeException ignored) {
                    } finally {
                        try { database.close(); } catch (RuntimeException ignored) { }
                    }
                });
                io.shutdown();
            } catch (RuntimeException rejected) {
                try { database.close(); } catch (RuntimeException ignored) { }
                io.shutdownNow();
            }
        }
    }
}
