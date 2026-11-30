package com.dikster.specialgram;

import android.content.Context;
import org.drinkless.tdlib.TdApi;

/** Routes TDLib authorization-state transitions without UI or Kotlin dependencies. */
public final class TdAuthorizationStateRouter {
    public interface Listener {
        void onAuthChanged(Auth state);
        void onSend(TdApi.Function<?> function);
        void onAuthorized();
    }

    private final Context app;
    private final String apiId;
    private final String apiHash;
    private final Listener listener;

    public TdAuthorizationStateRouter(Context context, String apiId, String apiHash,
                                      Listener listener) {
        this.app = context.getApplicationContext();
        this.apiId = apiId == null ? "" : apiId;
        this.apiHash = apiHash == null ? "" : apiHash;
        this.listener = listener;
    }

    public void onState(TdApi.AuthorizationState state) {
        if (state instanceof TdApi.AuthorizationStateWaitTdlibParameters) {
            try {
                listener.onSend(TdAuthorizationController.createParameters(app, apiId, apiHash));
            } catch (Exception error) {
                listener.onAuthChanged(new Auth.Error(
                        error.getMessage() == null ? "Не удалось настроить TDLib" : error.getMessage()));
            }
        } else if (state instanceof TdApi.AuthorizationStateWaitPhoneNumber) {
            listener.onAuthChanged(Auth.Phone);
        } else if (state instanceof TdApi.AuthorizationStateWaitCode) {
            listener.onAuthChanged(Auth.Code);
        } else if (state instanceof TdApi.AuthorizationStateWaitPassword) {
            listener.onAuthChanged(Auth.Password);
        } else if (state instanceof TdApi.AuthorizationStateWaitEmailAddress) {
            listener.onAuthChanged(Auth.Email);
        } else if (state instanceof TdApi.AuthorizationStateWaitEmailCode) {
            listener.onAuthChanged(Auth.EmailCode);
        } else if (state instanceof TdApi.AuthorizationStateWaitRegistration) {
            TdApi.TermsOfService terms =
                    ((TdApi.AuthorizationStateWaitRegistration) state).termsOfService;
            String termsText = terms == null || terms.text == null ? "" : terms.text.text;
            int minimumAge = terms == null ? 0 : terms.minUserAge;
            listener.onAuthChanged(new Auth.Registration(termsText, minimumAge));
        } else if (state instanceof TdApi.AuthorizationStateWaitOtherDeviceConfirmation) {
            listener.onAuthChanged(new Auth.DeviceConfirmation(
                    ((TdApi.AuthorizationStateWaitOtherDeviceConfirmation) state).link));
        } else if (state instanceof TdApi.AuthorizationStateWaitPremiumPurchase) {
            listener.onAuthChanged(new Auth.Error(
                    "Telegram требует Premium для подтверждения входа этим способом. Попробуйте позже или войдите другим способом."));
        } else if (state instanceof TdApi.AuthorizationStateLoggingOut
                || state instanceof TdApi.AuthorizationStateClosing) {
            listener.onAuthChanged(Auth.Loading);
        } else if (state instanceof TdApi.AuthorizationStateReady) {
            listener.onAuthChanged(Auth.Ready);
            listener.onAuthorized();
        } else if (state instanceof TdApi.AuthorizationStateClosed) {
            listener.onAuthChanged(new Auth.Error("Соединение с Telegram закрыто. Перезапустите приложение."));
        } else {
            listener.onAuthChanged(new Auth.Error("Неизвестный этап авторизации Telegram: "
                    + state.getClass().getSimpleName()));
        }
    }
}
