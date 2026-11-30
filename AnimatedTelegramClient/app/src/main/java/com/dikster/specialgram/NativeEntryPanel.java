package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ArrayAdapter;
import android.app.AlertDialog;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.function.Consumer;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;

/** Telegram-inspired native authorization screen with explicit submit and error feedback. */
public final class NativeEntryPanel extends LinearLayout {
    private final TextView titleView;
    private final TextView subtitleView;
    private final TextView errorView;
    private final EditText input;
    private final ImageView qrView;
    private Bitmap qrBitmap;
    private final Button submit;
    private final TextView footer;
    private final TextView countryPicker;
    private final TextView languagePicker;
    private String selectedRegion = "RU";
    private String selectedCallingCode = "7";
    private boolean english;
    private String currentTitle = "";
    private String currentSubtitle = "";
    private final PhoneNumberUtil phoneUtil = PhoneNumberUtil.getInstance();
    private Consumer<String> valueListener;
    private Runnable submitListener;
    private boolean changingText;
    private boolean submitting;
    private String buttonLabel = "";
    private final String modeTitle;

    public NativeEntryPanel(Context context, String title, String subtitle, String value,
                            String buttonText, boolean secret, int backgroundColor,
                            int textColor, int mutedColor, int accentColor,
                            Consumer<String> onValue, Runnable onSubmit, String error) {
        super(context);
        modeTitle = title == null ? "" : title;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setBackgroundColor(backgroundColor);
        setPadding(dp(26), dp(18), dp(26), dp(22));
        setFocusableInTouchMode(true);

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(0, dp(18), 0, dp(18));
        scroll.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.MATCH_PARENT));

        ImageView logo = new ImageView(context);
        logo.setImageResource(R.drawable.ic_launcher_foreground);
        logo.setContentDescription("Specialgram");
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LayoutParams logoParams = new LayoutParams(dp(76), dp(76));
        logoParams.bottomMargin = dp(20);
        content.addView(logo, logoParams);

        TextView brand = new TextView(context);
        brand.setText("Specialgram");
        brand.setTextColor(textColor);
        brand.setTextSize(17);
        brand.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        brand.setIncludeFontPadding(false);
        brand.setGravity(Gravity.CENTER);
        LayoutParams brandParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        brandParams.bottomMargin = dp(24);
        content.addView(brand, brandParams);

        titleView = new TextView(context);
        titleView.setTextSize(23);
        titleView.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        titleView.setIncludeFontPadding(false);
        titleView.setGravity(Gravity.CENTER);
        content.addView(titleView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        subtitleView = new TextView(context);
        subtitleView.setTextSize(14);
        subtitleView.setGravity(Gravity.CENTER);
        subtitleView.setLineSpacing(dp(3), 1f);
        LayoutParams subtitleParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        subtitleParams.topMargin = dp(10);
        subtitleParams.bottomMargin = dp(26);
        content.addView(subtitleView, subtitleParams);
        LinearLayout options = new LinearLayout(context);
        options.setOrientation(HORIZONTAL);
        options.setGravity(Gravity.CENTER);
        LayoutParams optionsParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        optionsParams.bottomMargin = dp(12);
        content.addView(options, optionsParams);
        countryPicker = new TextView(context);
        countryPicker.setTextSize(15);
        countryPicker.setGravity(Gravity.CENTER);
        countryPicker.setPadding(dp(12), dp(12), dp(12), dp(12));
        countryPicker.setBackground(fieldBackground(textColor, mutedColor));
        countryPicker.setOnClickListener(v -> showCountryPicker(textColor, mutedColor));
        options.addView(countryPicker, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        languagePicker = new TextView(context);
        languagePicker.setTextSize(13);
        languagePicker.setGravity(Gravity.CENTER);
        languagePicker.setPadding(dp(12), dp(12), dp(12), dp(12));
        languagePicker.setOnClickListener(v -> {
            english = !english;
            getContext().getSharedPreferences("auth_preferences", Context.MODE_PRIVATE)
                    .edit().putString("language", english ? "en" : "ru").apply();
            languagePicker.setText(english ? "🇬🇧 English" : "🇷🇺 Русский");
            applyLanguage();
        });
        LayoutParams langParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        langParams.leftMargin = dp(8);
        options.addView(languagePicker, langParams);

        qrView = new ImageView(context);
        qrView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrView.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable qrBackground = new GradientDrawable();
        qrBackground.setColor(Color.WHITE);
        qrBackground.setCornerRadius(dp(18));
        qrView.setBackground(qrBackground);
        qrView.setVisibility(GONE);
        LayoutParams qrParams = new LayoutParams(dp(216), dp(216));
        qrParams.bottomMargin = dp(18);
        content.addView(qrView, qrParams);

        input = new EditText(context);
        input.setSingleLine(true);
        input.setTextSize(17);
        input.setTextColor(textColor);
        input.setHintTextColor(mutedColor);
        input.setPadding(dp(16), 0, dp(16), 0);
        input.setSelectAllOnFocus(false);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setInputType(resolveInputType(title, secret));
        input.setHint(resolveHint(title, secret));
        input.setBackground(fieldBackground(textColor,mutedColor));
        LayoutParams inputParams = new LayoutParams(LayoutParams.MATCH_PARENT, dp(56));
        content.addView(input, inputParams);

        errorView = new TextView(context);
        errorView.setTextColor(0xFFFF6B6B);
        errorView.setTextSize(13);
        errorView.setGravity(Gravity.CENTER);
        errorView.setVisibility(GONE);
        LayoutParams errorParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        errorParams.topMargin = dp(10);
        content.addView(errorView, errorParams);

        submit = new Button(context);
        submit.setAllCaps(false);
        submit.setTextSize(15);
        submit.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        submit.setIncludeFontPadding(false);
        submit.setTextColor(Color.WHITE);
        submit.setPadding(dp(12), 0, dp(12), 0);
        submit.setBackground(buttonBackground(accentColor,textColor));
        submit.setMinHeight(dp(48));
        SpecialgramUi.ensureTouchTarget(submit,48);
        LayoutParams buttonParams = new LayoutParams(LayoutParams.MATCH_PARENT, dp(50));
        buttonParams.topMargin = dp(22);
        content.addView(submit, buttonParams);

        footer = new TextView(context);
        footer.setText("Продолжая, вы подтверждаете, что номер телефона принадлежит вам.");
        footer.setTextColor(mutedColor);
        boolean phoneMode = title != null && title.toLowerCase(Locale.ROOT).contains("номер");
        countryPicker.setVisibility(phoneMode ? VISIBLE : GONE);
        languagePicker.setText(english ? "🇬🇧 English" : "🇷🇺 Русский");
        languagePicker.setTextColor(textColor);
        updateCountryLabel(english);
        footer.setTextSize(12);
        footer.setGravity(Gravity.CENTER);
        footer.setLineSpacing(dp(2), 1f);
        LayoutParams footerParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        footerParams.topMargin = dp(20);
        content.addView(footer, footerParams);

        english = "en".equals(context.getSharedPreferences("auth_preferences", Context.MODE_PRIVATE).getString("language", "ru"));
        valueListener = onValue;
        submitListener = onSubmit;
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!changingText && valueListener != null) valueListener.accept(s.toString());
                if (submitting) submitting = false;
                updateSubmitState();
            }
            @Override public void afterTextChanged(Editable editable) { }
        });

        submit.setOnClickListener(view -> submit());
        input.setOnEditorActionListener((v, actionId, event) -> {
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId == EditorInfo.IME_ACTION_DONE || enter) {
                submit();
                return true;
            }
            return false;
        });

        update(title, subtitle, value, buttonText, secret, backgroundColor,
                textColor, mutedColor, accentColor, onValue, onSubmit, error);
    }

    public void update(String title, String subtitle, String value, String buttonText,
                       boolean secret, int backgroundColor, int textColor, int mutedColor,
                       int accentColor, Consumer<String> onValue, Runnable onSubmit, String error) {
        boolean authorizationStepChanged=!currentTitle.equals(title==null?"":title);
        valueListener = onValue;
        submitListener = onSubmit;
        buttonLabel = buttonText;
        setBackgroundColor(backgroundColor);
        currentTitle = title == null ? "" : title;
        currentSubtitle = subtitle == null ? "" : subtitle;
        titleView.setText(currentTitle);
        titleView.setTextColor(textColor);
        subtitleView.setText(currentSubtitle);
        boolean deviceConfirmation = title != null
                && title.toLowerCase(java.util.Locale.ROOT).contains("подтверждение на другом");
        qrView.setVisibility(deviceConfirmation ? VISIBLE : GONE);
        input.setVisibility(deviceConfirmation ? GONE : VISIBLE);
        footer.setVisibility(deviceConfirmation ? GONE : VISIBLE);
        submit.setVisibility(deviceConfirmation || buttonText == null || buttonText.trim().isEmpty()
                ? GONE : VISIBLE);
        subtitleView.setTextColor(mutedColor);
        input.setTextColor(textColor);
        input.setHintTextColor(mutedColor);
        input.setInputType(resolveInputType(title, secret));
        input.setHint(resolveHint(title, secret));
        input.setBackground(fieldBackground(textColor,mutedColor));
        submit.setBackground(buttonBackground(accentColor,textColor));
        submit.setText(buttonText);
        footer.setTextColor(mutedColor);
        String normalizedTitle = title == null ? "" : title.toLowerCase(java.util.Locale.ROOT);
        boolean codeStep = normalizedTitle.contains("код");
        boolean phoneStep = normalizedTitle.contains("номер");
        footer.setText(codeStep
                ? "Не получили код? Нажмите здесь, чтобы запросить повторно."
                : phoneStep ? "Или войти по QR-коду"
                : "Продолжая, вы подтверждаете, что номер телефона принадлежит вам.");
        footer.setClickable(false);
        footer.setOnClickListener(null);

        String current = input.getText().toString();
        if (!current.equals(value == null ? "" : value)) {
            changingText = true;
            input.setText(value == null ? "" : value);
            input.setSelection(input.getText().length());
            changingText = false;
        }

        if (error != null && !error.trim().isEmpty()) {
            errorView.setText(error);
            errorView.setVisibility(VISIBLE);
        } else {
            errorView.setText("");
            errorView.setVisibility(GONE);
        }
        applyLanguage();
        if (deviceConfirmation) renderAuthorizationQr(value);
        else clearAuthorizationQr();
        submitting = false;
        updateSubmitState();
        if(authorizationStepChanged&&isAttachedToWindow())animateAuthorizationStep();
    }

    private void animateAuthorizationStep(){
        View[] views={titleView,subtitleView,qrView,input,errorView,submit,footer};
        for(View view:views){
            if(view==null||view.getVisibility()!=VISIBLE)continue;
            view.animate().cancel();
            view.setAlpha(0f);
            view.setTranslationY(dp(7));
            view.animate().alpha(1f).translationY(0f).setDuration(185L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f)).start();
        }
    }

    private void clearAuthorizationQr() {
        qrView.setImageDrawable(null);
        if (qrBitmap != null && !qrBitmap.isRecycled()) qrBitmap.recycle();
        qrBitmap = null;
    }

    private void renderAuthorizationQr(String value) {
        clearAuthorizationQr();
        if (value == null || value.trim().isEmpty()) return;
        try {
            int size = dp(196);
            BitMatrix matrix = new MultiFormatWriter().encode(
                    value.trim(), BarcodeFormat.QR_CODE, size, size);
            qrBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    qrBitmap.setPixel(x, y, matrix.get(x, y) ? Color.BLACK : Color.WHITE);
                }
            }
            qrView.setImageBitmap(qrBitmap);
        } catch (Exception error) {
            qrView.setVisibility(GONE);
            errorView.setText("Не удалось сформировать QR-код. Подождите обновления ссылки.");
            errorView.setVisibility(VISIBLE);
        }
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        clearAuthorizationQr();
    }

    public void setFooterAction(Runnable action) {
        if (action == null) {
            footer.setClickable(false);
            footer.setOnClickListener(null);
            return;
        }
        footer.setClickable(true);
        footer.setOnClickListener(view -> action.run());
        footer.setAlpha(.95f);
    }

    private void submit() {
        String value = input.getText() == null ? "" : input.getText().toString().trim();
        if (currentTitle.toLowerCase(Locale.ROOT).contains("номер")) {
            value = normalizePhone(value);
            if (value.isEmpty()) {
                Toast.makeText(getContext(), english ? "Enter a valid phone number" : "Введите корректный номер телефона", Toast.LENGTH_SHORT).show();
                return;
            }
            if (valueListener != null) valueListener.accept(value);
        }
        if (value.isEmpty() || submitting || submitListener == null) return;
        submitting = true;
        updateSubmitState();
        InputMethodManager imm = (InputMethodManager) getContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        submitListener.run();
    }

    private String translatedButtonLabel() {
        if (!english) return buttonLabel;
        if ("Продолжить".equals(buttonLabel)) return "Continue";
        if ("Подтвердить".equals(buttonLabel)) return "Confirm";
        if ("Войти".equals(buttonLabel)) return "Log in";
        if ("Принимаю и создать аккаунт".equals(buttonLabel)) return "Accept and create account";
        return buttonLabel;
    }

    private void updateSubmitState() {
        boolean valid = input.getText() != null && input.getText().toString().trim().length() > 0;
        submit.setEnabled(valid && !submitting);
        submit.setAlpha(valid && !submitting ? 1f : .55f);
        submit.setText(submitting ? (english ? "Sending…" : "Отправляем…") : translatedButtonLabel());
    }

    private int resolveInputType(String title, boolean secret) {
        if (secret) return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        String normalized = title == null ? "" : title.toLowerCase(java.util.Locale.ROOT);
        if (normalized.contains("номер")) return InputType.TYPE_CLASS_PHONE;
        if (normalized.contains("почта") || normalized.contains("электронная"))
            return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                    | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        // Telegram can deliver numeric codes, words or phrases depending on the delivery type.
        // Keep the code field text-capable instead of forcing a decimal-only keyboard.
        if (normalized.contains("код"))
            return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                    | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
    }

    private String resolveHint(String title, boolean secret) {
        if (secret) return "Пароль";
        String normalized = title == null ? "" : title.toLowerCase(java.util.Locale.ROOT);
        if (normalized.contains("номер")) return "700 000 00 00";
        if (normalized.contains("почта") || normalized.contains("электронная")) return "name@example.com";
        if (normalized.contains("код")) return "Код подтверждения";
        if (normalized.contains("создание аккаунта")) return "Имя Фамилия";
        if (normalized.contains("подтверждение на другом")) return "Ссылка Telegram";
        return "Введите данные";
    }

    private void applyLanguage() {
        languagePicker.setText(english ? "🇬🇧 English" : "🇷🇺 Русский");
        String title = currentTitle;
        String subtitle = currentSubtitle;
        String button = buttonLabel;
        if (english) {
            if (title.equals("Ваш номер телефона")) title = "Your phone number";
            else if (title.equals("Код подтверждения")) title = "Verification code";
            else if (title.equals("Облачный пароль")) title = "Cloud password";
            else if (title.equals("Электронная почта")) title = "Email address";
            else if (title.equals("Код из почты")) title = "Email code";
            else if (title.equals("Создание аккаунта")) title = "Create account";
            subtitle = subtitle.replace("Введите номер в международном формате", "Enter your phone number in international format")
                    .replace("Мы отправили код в Telegram или SMS", "We sent a code via Telegram or SMS")
                    .replace("Введите код, отправленный на вашу электронную почту", "Enter the code sent to your email")
                    .replace("Введите пароль двухэтапной проверки", "Enter your two-step verification password")
                    .replace("Введите адрес почты для получения кода входа", "Enter your email address to receive a login code");
            if (button.equals("Продолжить")) button = "Continue";
            else if (button.equals("Подтвердить")) button = "Confirm";
            else if (button.equals("Войти")) button = "Log in";
            else if (button.equals("Принимаю и создать аккаунт")) button = "Accept and create account";
        }
        titleView.setText(title);
        subtitleView.setText(subtitle);
        submit.setText(submitting ? (english ? "Sending…" : "Отправляем…") : button);
        footer.setText(english
                ? (currentTitle.toLowerCase(Locale.ROOT).contains("номер")
                    ? "Or sign in using a QR code" : "By continuing, you confirm that this phone number belongs to you.")
                : (currentTitle.toLowerCase(Locale.ROOT).contains("код")
                    ? "Не получили код? Нажмите здесь, чтобы запросить повторно."
                    : currentTitle.toLowerCase(Locale.ROOT).contains("номер")
                        ? "Или войти по QR-коду"
                        : "Продолжая, вы подтверждаете, что номер телефона принадлежит вам."));
        updateCountryLabel(english);
    }

    private String normalizePhone(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) return "";
        try {
            // Parse against the selected region for national-format input, while
            // respecting an explicit international + prefix when the user enters one.
            com.google.i18n.phonenumbers.Phonenumber.PhoneNumber parsed =
                    phoneUtil.parse(value, value.startsWith("+") ? null : selectedRegion);
            if (!phoneUtil.isValidNumber(parsed)) return "";
            return phoneUtil.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164);
        } catch (com.google.i18n.phonenumbers.NumberParseException invalid) {
            return "";
        }
    }
    private String flag(String region) {
        return new String(Character.toChars(0x1F1E6 + region.charAt(0) - 'A'))
                + new String(Character.toChars(0x1F1E6 + region.charAt(1) - 'A'));
    }
    private void updateCountryLabel(boolean englishMode) {
        Locale locale = englishMode ? Locale.ENGLISH : new Locale("ru");
        countryPicker.setText(flag(selectedRegion) + "  +" + selectedCallingCode + "  "
                + new Locale("", selectedRegion).getDisplayCountry(locale));
    }
    private void showCountryPicker(int textColor, int mutedColor) {
        ArrayList<String> regions = new ArrayList<>(phoneUtil.getSupportedRegions());
        Collections.sort(regions, (a, b) -> new Locale("", a).getDisplayCountry(
                english ? Locale.ENGLISH : new Locale("ru")).compareToIgnoreCase(
                new Locale("", b).getDisplayCountry(english ? Locale.ENGLISH : new Locale("ru"))));
        ArrayList<String> labels = new ArrayList<>();
        for (String region : regions) {
            if (region == null || region.length() != 2 || !region.matches("[A-Z]{2}")) continue;
            labels.add(flag(region) + "  "
                + new Locale("", region).getDisplayCountry(english ? Locale.ENGLISH : new Locale("ru"))
                + "  +" + phoneUtil.getCountryCodeForRegion(region));
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(getContext(), android.R.layout.simple_list_item_1, labels);
        ListView list = new ListView(getContext());
        list.setAdapter(adapter);
        EditText search = new EditText(getContext());
        search.setSingleLine(true);
        search.setHint(english ? "Search country" : "Поиск страны");
        LinearLayout content = new LinearLayout(getContext());
        content.setOrientation(VERTICAL);
        content.setPadding(dp(16), dp(8), dp(16), dp(8));
        content.addView(search, new LayoutParams(LayoutParams.MATCH_PARENT, dp(48)));
        content.addView(list, new LayoutParams(LayoutParams.MATCH_PARENT, dp(400)));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { adapter.getFilter().filter(s); }
            @Override public void afterTextChanged(Editable e) {}
        });
        AlertDialog dialog = new AlertDialog.Builder(getContext()).setTitle(english ? "Select country" : "Выберите страну")
                .setView(content).setNegativeButton(english ? "Cancel" : "Отмена", null).create();
        list.setOnItemClickListener((parent, view, position, id) -> {
            String label = adapter.getItem(position);
            for (String region : regions) {
                if (region == null || region.length() != 2 || !region.matches("[A-Z]{2}")) continue;
                String candidate = flag(region) + "  "
                        + new Locale("", region).getDisplayCountry(english ? Locale.ENGLISH : new Locale("ru"))
                        + "  +" + phoneUtil.getCountryCodeForRegion(region);
                if (candidate.equals(label)) {
                    selectedRegion = region;
                    selectedCallingCode = String.valueOf(phoneUtil.getCountryCodeForRegion(region));
                    updateCountryLabel(english);
                    if (!input.getText().toString().startsWith("+")) input.setText("");
                    break;
                }
            }
            dialog.dismiss();
        });
        dialog.show();
        android.view.Window countryWindow=dialog.getWindow();
        if(countryWindow!=null)
            com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(countryWindow.getDecorView());
    }

    private GradientDrawable fieldBackground(int textColor,int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(Color.luminance(textColor)>.5f?0xFF17212B:Color.WHITE);
        drawable.setCornerRadius(dp(28));
        drawable.setStroke(dp(1), strokeColor);
        return drawable;
    }

    private android.graphics.drawable.Drawable buttonBackground(int color,int textColor) {
        return SpecialgramUi.ripple(getContext(),Color.luminance(textColor)>.5f?0x33FFFFFF:0x22000000,color,12f);
    }

    private static int dp(Context context,int value) {
        return Math.round(value*context.getResources().getDisplayMetrics().density);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    public static View loading(Context context, String title, String subtitle,
                               int backgroundColor, int textColor, int mutedColor, int accentColor) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(context,28), dp(context,28), dp(context,28), dp(context,28));
        root.setBackgroundColor(backgroundColor);
        TextView heading = new TextView(context);
        heading.setText(title);
        heading.setTextColor(textColor);
        heading.setTextSize(19);
        heading.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        heading.setIncludeFontPadding(false);
        heading.setGravity(Gravity.CENTER);
        root.addView(heading, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        TextView detail = new TextView(context);
        detail.setText(subtitle);
        detail.setTextColor(mutedColor);
        detail.setTextSize(13);
        detail.setGravity(Gravity.CENTER);
        LayoutParams detailParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        detailParams.topMargin = dp(context,10);
        root.addView(detail, detailParams);
        return root;
    }
}
