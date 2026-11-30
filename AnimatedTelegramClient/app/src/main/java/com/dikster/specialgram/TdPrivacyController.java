package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;

/** Java implementation of TDLib privacy settings loading, formatting and updates. */
public final class TdPrivacyController {
    public static final int STATUS = 0;
    public static final int PHONE = 1;
    public static final int PHOTO = 2;
    public static final int BIO = 3;
    public static final int BIRTHDATE = 4;
    public static final int FORWARDED_LINK = 5;
    public static final int CHAT_INVITES = 6;
    public static final int CALLS = 7;
    public static final int PEER_TO_PEER_CALLS = 8;
    public static final int FIND_BY_PHONE = 9;
    public static final int PRIVATE_VOICE_VIDEO_NOTES = 10;
    public static final int PROFILE_AUDIO = 11;

    public interface Callback {
        void onResult(TdApi.Object result);
        void onError(TdApi.Error error);
    }
    public interface Requester {
        void request(TdApi.Function<?> function, Callback callback);
    }
    public interface Listener {
        void onValue(int type, String value);
        default void onError(int type, String message) { }
    }

    private final Requester requester;
    private final Listener listener;

    public TdPrivacyController(Requester requester, Listener listener) {
        if (requester == null) throw new IllegalArgumentException("requester == null");
        if (listener == null) throw new IllegalArgumentException("listener == null");
        this.requester = requester;
        this.listener = listener;
    }

    public void loadAll(){loadNext(STATUS);}

    private void loadNext(int type){
        if(type>PROFILE_AUDIO)return;
        safeRequest(new TdApi.GetUserPrivacySettingRules(setting(type)),new Callback(){
            @Override public void onResult(TdApi.Object result){
                if(result instanceof TdApi.UserPrivacySettingRules)
                    listener.onValue(type,label((TdApi.UserPrivacySettingRules)result));
                else listener.onError(type,"Telegram вернул неожиданный ответ при загрузке настроек");
                loadNext(type+1);
            }
            @Override public void onError(TdApi.Error error){
                listener.onError(type,errorMessage(error));
                loadNext(type+1);
            }
        },type);
    }

    public void set(int type, String value) {
        final TdApi.UserPrivacySetting privacySetting;
        try {
            privacySetting = setting(type);
        } catch (IllegalArgumentException error) {
            listener.onError(type, "Неизвестный параметр конфиденциальности");
            return;
        }
        TdApi.UserPrivacySettingRule rule = rule(type,value);
        if (rule == null) {
            listener.onError(type, "Неподдерживаемый вариант конфиденциальности");
            return;
        }
        // Read the current rules first so changing the general audience does not
        // silently erase Telegram's per-user and per-chat exceptions.
        safeRequest(new TdApi.GetUserPrivacySettingRules(privacySetting), new Callback() {
            @Override public void onResult(TdApi.Object result) {
                if (!(result instanceof TdApi.UserPrivacySettingRules)) {
                    listener.onError(type, "Не удалось загрузить текущие исключения конфиденциальности");
                    return;
                }
                TdApi.UserPrivacySettingRules current = (TdApi.UserPrivacySettingRules) result;
                java.util.ArrayList<TdApi.UserPrivacySettingRule> preserved = new java.util.ArrayList<>();
                if (current.rules != null) {
                    for (TdApi.UserPrivacySettingRule existing : current.rules) {
                        if (existing == null || isGeneralRule(existing)) continue;
                        preserved.add(existing);
                    }
                }
                preserved.add(rule);
                TdApi.UserPrivacySettingRule[] updated =
                        preserved.toArray(new TdApi.UserPrivacySettingRule[0]);
                TdApi.UserPrivacySettingRules updatedRules = new TdApi.UserPrivacySettingRules(updated);
                safeRequest(new TdApi.SetUserPrivacySettingRules(
                        privacySetting, updatedRules), new Callback() {
                    @Override public void onResult(TdApi.Object updateResult) {
                        if (updateResult instanceof TdApi.Ok) listener.onValue(type, label(updatedRules));
                        else listener.onError(type, "Telegram не подтвердил изменение настроек");
                    }
                    @Override public void onError(TdApi.Error error) {
                        listener.onError(type, errorMessage(error));
                    }
                }, type);
            }
            @Override public void onError(TdApi.Error error) {
                listener.onError(type, errorMessage(error));
            }
        }, type);
    }

    /** Routes synchronous TDLib dispatcher failures through the normal error callback. */
    private void safeRequest(TdApi.Function<?> function, Callback callback, int type) {
        try {
            requester.request(function, callback);
        } catch (RuntimeException failure) {
            String message = failure.getMessage();
            callback.onError(new TdApi.Error(500,message==null||message.trim().isEmpty()
                    ?"Не удалось отправить запрос конфиденциальности":message));
        }
    }

    private static boolean isGeneralRule(TdApi.UserPrivacySettingRule rule) {
        return rule instanceof TdApi.UserPrivacySettingRuleAllowAll
                || rule instanceof TdApi.UserPrivacySettingRuleAllowContacts
                || rule instanceof TdApi.UserPrivacySettingRuleRestrictAll;
    }

    public static int typeOf(TdApi.UserPrivacySetting setting){
        if(setting instanceof TdApi.UserPrivacySettingShowStatus)return STATUS;
        if(setting instanceof TdApi.UserPrivacySettingShowPhoneNumber)return PHONE;
        if(setting instanceof TdApi.UserPrivacySettingShowProfilePhoto)return PHOTO;
        if(setting instanceof TdApi.UserPrivacySettingShowBio)return BIO;
        if(setting instanceof TdApi.UserPrivacySettingShowBirthdate)return BIRTHDATE;
        if(setting instanceof TdApi.UserPrivacySettingShowLinkInForwardedMessages)return FORWARDED_LINK;
        if(setting instanceof TdApi.UserPrivacySettingAllowChatInvites)return CHAT_INVITES;
        if(setting instanceof TdApi.UserPrivacySettingAllowCalls)return CALLS;
        if(setting instanceof TdApi.UserPrivacySettingAllowPeerToPeerCalls)return PEER_TO_PEER_CALLS;
        if(setting instanceof TdApi.UserPrivacySettingAllowFindingByPhoneNumber)return FIND_BY_PHONE;
        if(setting instanceof TdApi.UserPrivacySettingAllowPrivateVoiceAndVideoNoteMessages)return PRIVATE_VOICE_VIDEO_NOTES;
        if(setting instanceof TdApi.UserPrivacySettingShowProfileAudio)return PROFILE_AUDIO;
        return -1;
    }

    private static TdApi.UserPrivacySetting setting(int type) {
        switch (type) {
            case STATUS: return new TdApi.UserPrivacySettingShowStatus();
            case PHONE: return new TdApi.UserPrivacySettingShowPhoneNumber();
            case PHOTO: return new TdApi.UserPrivacySettingShowProfilePhoto();
            case BIO: return new TdApi.UserPrivacySettingShowBio();
            case BIRTHDATE: return new TdApi.UserPrivacySettingShowBirthdate();
            case FORWARDED_LINK: return new TdApi.UserPrivacySettingShowLinkInForwardedMessages();
            case CHAT_INVITES: return new TdApi.UserPrivacySettingAllowChatInvites();
            case CALLS: return new TdApi.UserPrivacySettingAllowCalls();
            case PEER_TO_PEER_CALLS: return new TdApi.UserPrivacySettingAllowPeerToPeerCalls();
            case FIND_BY_PHONE: return new TdApi.UserPrivacySettingAllowFindingByPhoneNumber();
            case PRIVATE_VOICE_VIDEO_NOTES: return new TdApi.UserPrivacySettingAllowPrivateVoiceAndVideoNoteMessages();
            case PROFILE_AUDIO: return new TdApi.UserPrivacySettingShowProfileAudio();
            default: throw new IllegalArgumentException("Unknown privacy setting");
        }
    }

    private static TdApi.UserPrivacySettingRule rule(int type,String value) {
        if("Все".equals(value))return new TdApi.UserPrivacySettingRuleAllowAll();
        if("Мои контакты".equals(value))return new TdApi.UserPrivacySettingRuleAllowContacts();
        if("Никто".equals(value)&&type!=FIND_BY_PHONE)
            return new TdApi.UserPrivacySettingRuleRestrictAll();
        return null;
    }

    public static String label(TdApi.UserPrivacySettingRules rules) {
        if (rules == null || rules.rules == null || rules.rules.length != 1) return "Особые настройки";
        TdApi.UserPrivacySettingRule rule = rules.rules[0];
        if (rule instanceof TdApi.UserPrivacySettingRuleAllowAll) return "Все";
        if (rule instanceof TdApi.UserPrivacySettingRuleAllowContacts) return "Мои контакты";
        if (rule instanceof TdApi.UserPrivacySettingRuleRestrictAll) return "Никто";
        return "Особые настройки";
    }
    private static String errorMessage(TdApi.Error error) {
        return error == null || error.message == null || error.message.trim().isEmpty()
                ? "Не удалось изменить настройки конфиденциальности"
                : error.message;
    }
}
