package org.drinkless.tdlib;

/** Minimal TDLib test doubles for exercising the story request queue on a host JVM. */
public final class TdApi {
    private TdApi() { }
    public static class Object { }
    public static class Function<T extends Object> extends Object { }
    public static final class Story extends Object { }
    public static final class Error extends Object {
        public final int code;
        public final String message;
        public Error(int code, String message) { this.code = code; this.message = message; }
    }
    public static final class GetStory extends Function<Story> {
        public final long chatId;
        public final int storyId;
        public final boolean onlyLocal;
        public GetStory(long chatId, int storyId, boolean onlyLocal) {
            this.chatId = chatId;
            this.storyId = storyId;
            this.onlyLocal = onlyLocal;
        }
    }
}
