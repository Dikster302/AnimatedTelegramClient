package com.dikster.specialgram;

import android.content.Context;
import android.os.Build;

import org.drinkless.tdlib.TdApi;

import java.io.File;

/** Builds TDLib runtime parameters on the Java side of the Android client. */
public final class TdAuthorizationController {
    private TdAuthorizationController() { }

    public static TdApi.SetAuthenticationPhoneNumber setPhoneNumber(String phone) {
        return new TdApi.SetAuthenticationPhoneNumber(phone == null ? "" : phone.trim(), null);
    }

    public static TdApi.CheckAuthenticationCode checkCode(String code) {
        return new TdApi.CheckAuthenticationCode(code == null ? "" : code.trim());
    }

    public static TdApi.CheckAuthenticationPassword checkPassword(String password) {
        return new TdApi.CheckAuthenticationPassword(password == null ? "" : password);
    }

    public static TdApi.SetAuthenticationEmailAddress setEmailAddress(String email) {
        return new TdApi.SetAuthenticationEmailAddress(email == null ? "" : email.trim());
    }

    public static TdApi.CheckAuthenticationEmailCode checkEmailCode(String code) {
        return new TdApi.CheckAuthenticationEmailCode(
                new TdApi.EmailAddressAuthenticationCode(code == null ? "" : code.trim()));
    }

    public static TdApi.RegisterUser registerUser(String firstName, String lastName) {
        return new TdApi.RegisterUser(firstName == null ? "" : firstName.trim(),
                lastName == null ? "" : lastName.trim(), false);
    }

    public static TdApi.ResendAuthenticationCode resendAuthenticationCode() {
        return new TdApi.ResendAuthenticationCode(null);
    }

    public static TdApi.RequestQrCodeAuthentication requestQrCodeAuthentication() {
        return new TdApi.RequestQrCodeAuthentication(new long[0]);
    }

    public static TdApi.ProcessPushNotification processPushNotification(String payload) {
        return new TdApi.ProcessPushNotification(payload == null ? "" : payload);
    }

    public static TdApi.SetTdlibParameters createParameters(
            Context context, String apiId, String apiHash) throws Exception {
        Context app = context.getApplicationContext();
        File databaseDirectory = new File(app.getFilesDir(), "tdlib");
        File filesDirectory = new File(app.getFilesDir(), "tdlib-files");
        if (!databaseDirectory.isDirectory() && !databaseDirectory.mkdirs()) {
            throw new java.io.IOException("Unable to create TDLib database directory");
        }
        if (!filesDirectory.isDirectory() && !filesDirectory.mkdirs()) {
            throw new java.io.IOException("Unable to create TDLib files directory");
        }

        TdApi.SetTdlibParameters parameters = new TdApi.SetTdlibParameters();
        parameters.useTestDc = false;
        parameters.databaseDirectory = databaseDirectory.getAbsolutePath();
        parameters.filesDirectory = filesDirectory.getAbsolutePath();
        parameters.databaseEncryptionKey = TdDatabaseKeyStore.getOrCreate(app);
        parameters.useFileDatabase = true;
        parameters.useChatInfoDatabase = true;
        parameters.useMessageDatabase = true;
        parameters.useSecretChats = true;
        String normalizedApiId = apiId == null ? "" : apiId.trim();
        String normalizedApiHash = apiHash == null ? "" : apiHash.trim();
        if (normalizedApiId.isEmpty() || normalizedApiHash.isEmpty()) {
            throw new IllegalStateException("Не заданы TELEGRAM_API_ID и TELEGRAM_API_HASH. "
                    + "Добавьте оба секрета в настройки GitHub Actions и создайте новую сборку.");
        }
        try {
            parameters.apiId = Integer.parseInt(normalizedApiId);
        } catch (NumberFormatException invalidId) {
            throw new IllegalStateException("TELEGRAM_API_ID должен быть положительным числом.");
        }
        if (parameters.apiId <= 0 || normalizedApiHash.length() != 32) {
            throw new IllegalStateException("Некорректные Telegram API credentials: проверьте API ID и API HASH.");
        }
        parameters.apiHash = normalizedApiHash;
        parameters.systemLanguageCode = app.getSharedPreferences("auth_preferences", Context.MODE_PRIVATE)
                .getString("language", "ru");
        parameters.deviceModel = Build.MANUFACTURER + " " + Build.MODEL;
        parameters.systemVersion = Build.VERSION.RELEASE;
        parameters.applicationVersion = BuildConfig.VERSION_NAME;
        return parameters;
    }
}
