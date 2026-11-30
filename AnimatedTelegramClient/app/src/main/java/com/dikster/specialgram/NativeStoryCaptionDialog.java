package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.widget.ImageView;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Caption step shown after media preparation and before publishing a story. */
public final class NativeStoryCaptionDialog {
    public static final class Result {
        public final String caption;
        /** 0 = everyone, 1 = contacts, 2 = close friends. */
        public final int privacyMode;
        public final int activePeriod;
        public final long[] selectedUserIds;
        public final long[] excludedUserIds;
        Result(String caption, int privacyMode, int activePeriod, long[] selectedUserIds, long[] excludedUserIds) {
            this.caption = caption == null ? "" : caption;
            this.privacyMode = privacyMode;
            this.activePeriod = activePeriod;
            this.selectedUserIds = selectedUserIds == null ? new long[0] : selectedUserIds.clone();
            this.excludedUserIds = excludedUserIds == null ? new long[0] : excludedUserIds.clone();
        }
    }

    private NativeStoryCaptionDialog() { }

    public static void show(Context context, String title, int panelColor, int textColor,
                            int mutedColor, int accentColor, Runnable onCancel,
                            java.util.function.Consumer<Result> onPublish) {
        show(context, title, panelColor, textColor, mutedColor, accentColor, false, onCancel, onPublish);
    }

    public static void show(Context context, String title, int panelColor, int textColor,
                            int mutedColor, int accentColor, boolean premium, Runnable onCancel,
                            java.util.function.Consumer<Result> onPublish) {
        show(context, title, panelColor, textColor, mutedColor, accentColor, premium,
                null, false, java.util.Collections.emptyList(), onCancel, onPublish);
    }

    public static void show(Context context, String title, int panelColor, int textColor,
                            int mutedColor, int accentColor, boolean premium,
                            String previewPath, boolean videoPreview, Runnable onCancel,
                            java.util.function.Consumer<Result> onPublish) {
        show(context, title, panelColor, textColor, mutedColor, accentColor, premium,
                previewPath, videoPreview, java.util.Collections.emptyList(), onCancel, onPublish);
    }

    public static void show(Context context, String title, int panelColor, int textColor,
                            int mutedColor, int accentColor, boolean premium,
                            String previewPath, boolean videoPreview, List<TgContact> contacts,
                            Runnable onCancel, java.util.function.Consumer<Result> onPublish) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet = new LinearLayout(context);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(context, 20), dp(context, 18), dp(context, 20), dp(context, 16));
        GradientDrawable background = new GradientDrawable();
        background.setColor(panelColor);
        background.setCornerRadius(dp(context, 20));
        sheet.setBackground(background);

        TextView heading = new TextView(context);
        heading.setText(title == null ? "Подпись к истории" : title);
        heading.setTextColor(textColor);
        heading.setTextSize(19);
        heading.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        heading.setIncludeFontPadding(false);
        sheet.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        TextView hint = new TextView(context);
        hint.setText("Добавьте подпись к фото или видео");
        hint.setTextColor(mutedColor);
        hint.setTextSize(13);
        hint.setPadding(0, dp(context, 6), 0, dp(context, 12));
        sheet.addView(hint, new LinearLayout.LayoutParams(-1, -2));

        final Bitmap[] previewBitmap = new Bitmap[1];
        final ImageView[] previewView = new ImageView[1];
        if (previewPath != null && !previewPath.trim().isEmpty()) {
            ImageView preview = new ImageView(context);
            previewView[0] = preview;
            preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            preview.setBackground(round(0xFF17191D, 0x557F8B99, dp(context, 12)));
            preview.setClipToOutline(true);
            Bitmap frame = decodePreview(previewPath, videoPreview);
            if (frame != null && !frame.isRecycled()) {
                previewBitmap[0] = frame;
                preview.setImageBitmap(frame);
                LinearLayout.LayoutParams previewParams =
                        new LinearLayout.LayoutParams(-1, dp(context, 176));
                previewParams.bottomMargin = dp(context, 8);
                sheet.addView(preview, previewParams);
            }
        }

        TextView privacyLabel = new TextView(context);
        privacyLabel.setText("Кто увидит историю");
        privacyLabel.setTextColor(textColor);
        privacyLabel.setTextSize(14);
        privacyLabel.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        privacyLabel.setPadding(0, dp(context, 14), 0, dp(context, 6));
        sheet.addView(privacyLabel, new LinearLayout.LayoutParams(-1, -2));

        Spinner privacy = new Spinner(context);
        String[] privacyOptions = {"Все", "Мои контакты", "Близкие друзья",
                "Выбранные пользователи", "Все, кроме…", "Мои контакты, кроме…"};
        ArrayAdapter<String> privacyAdapter = new ArrayAdapter<String>(context,
                android.R.layout.simple_spinner_item, privacyOptions) {
            private TextView styled(String value, boolean dropdown) {
                TextView text = new TextView(context);
                text.setText(value);
                text.setTextColor(textColor);
                text.setTextSize(14);
                text.setGravity(Gravity.CENTER_VERTICAL);
                text.setPadding(dp(context, 12), dp(context, dropdown ? 10 : 8),
                        dp(context, 12), dp(context, dropdown ? 10 : 8));
                return text;
            }
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                return styled(getItem(position), false);
            }
            @Override public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView item = styled(getItem(position), true);
                item.setBackgroundColor(panelColor);
                return item;
            }
        };
        privacyAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        privacy.setAdapter(privacyAdapter);
        privacy.setSelection(1);
        GradientDrawable privacyBackground = new GradientDrawable();
        privacyBackground.setColor(0x1FFFFFFF);
        privacyBackground.setCornerRadius(dp(context, 10));
        privacyBackground.setStroke(dp(context, 1), 0x557F8B99);
        privacy.setBackground(privacyBackground);
        sheet.addView(privacy, new LinearLayout.LayoutParams(-1, dp(context, 44)));

        List<TgContact> audienceContacts = contacts == null
                ? java.util.Collections.emptyList() : new ArrayList<>(contacts);
        LinkedHashSet<Long> selectedIds = new LinkedHashSet<>();
        LinkedHashSet<Long> excludedIds = new LinkedHashSet<>();
        TextView audienceButton = action(context, "Выбрать пользователей", accentColor);
        LinearLayout.LayoutParams audienceParams = new LinearLayout.LayoutParams(-1, dp(context, 42));
        audienceParams.topMargin = dp(context, 6);
        sheet.addView(audienceButton, audienceParams);
        Runnable updateAudienceLabel = () -> {
            int mode = privacy.getSelectedItemPosition();
            audienceButton.setVisibility(mode >= 3 ? View.VISIBLE : View.GONE);
            LinkedHashSet<Long> active = mode == 3 ? selectedIds : excludedIds;
            audienceButton.setText(mode == 3 ? "Выбрать пользователей (" + active.size() + ")"
                    : "Исключения (" + active.size() + ")");
        };
        privacy.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                                  int position, long id) {
                updateAudienceLabel.run();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        audienceButton.setOnClickListener(v -> {
            if (audienceContacts.isEmpty()) {
                android.widget.Toast.makeText(context, "Список контактов пока пуст или не загружен",
                        android.widget.Toast.LENGTH_LONG).show();
                return;
            }
            int mode = privacy.getSelectedItemPosition();
            LinkedHashSet<Long> target = mode == 3 ? selectedIds : excludedIds;
            LinkedHashSet<Long> pending = new LinkedHashSet<>(target);
            String[] names = new String[audienceContacts.size()];
            boolean[] checked = new boolean[audienceContacts.size()];
            for (int i = 0; i < audienceContacts.size(); i++) {
                TgContact contact = audienceContacts.get(i);
                names[i] = contact.getName().isEmpty() ? contact.getPhone() : contact.getName();
                if (contact.getUsername() != null && !contact.getUsername().isEmpty())
                    names[i] += "  @" + contact.getUsername();
                checked[i] = pending.contains(contact.getId());
            }
            new android.app.AlertDialog.Builder(context)
                    .setTitle(mode == 3 ? "Кто увидит историю" : "Кого исключить")
                    .setMultiChoiceItems(names, checked, (d, which, value) -> {
                        long userId = audienceContacts.get(which).getId();
                        if (value) pending.add(userId); else pending.remove(userId);
                    })
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Готово", (d, which) -> {
                        target.clear();
                        target.addAll(pending);
                        updateAudienceLabel.run();
                    })
                    .show();
        });
        updateAudienceLabel.run();

        Spinner duration = null;
        if (premium) {
            TextView durationLabel = new TextView(context);
            durationLabel.setText("Срок хранения истории");
            durationLabel.setTextColor(textColor);
            durationLabel.setTextSize(14);
            durationLabel.setPadding(0, dp(context, 14), 0, dp(context, 6));
            sheet.addView(durationLabel, new LinearLayout.LayoutParams(-1, -2));
            duration = new Spinner(context);
            String[] durations = {"6 часов", "12 часов", "24 часа", "48 часов"};
            ArrayAdapter<String> durationAdapter = new ArrayAdapter<>(context, android.R.layout.simple_spinner_item, durations);
            durationAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            duration.setAdapter(durationAdapter);
            duration.setSelection(2);
            sheet.addView(duration, new LinearLayout.LayoutParams(-1, dp(context, 44)));
        }
        final Spinner durationSpinner = duration;

        EditText caption = new EditText(context);
        caption.setTextColor(textColor);
        caption.setHintTextColor(mutedColor);
        caption.setHint("Напишите что-нибудь…");
        caption.setTextSize(15);
        caption.setGravity(Gravity.TOP | Gravity.START);
        caption.setMinLines(2);
        caption.setMaxLines(5);
        caption.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        caption.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10));
        GradientDrawable field = new GradientDrawable();
        field.setColor(0x1FFFFFFF);
        field.setCornerRadius(dp(context, 12));
        field.setStroke(dp(context, 1), 0x557F8B99);
        caption.setBackground(field);
        caption.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.LengthFilter(2048)
        });
        sheet.addView(caption, new LinearLayout.LayoutParams(-1, dp(context, 112)));

        TextView captionCounter = new TextView(context);
        captionCounter.setText("0 / 2048");
        captionCounter.setTextColor(mutedColor);
        captionCounter.setTextSize(11);
        captionCounter.setGravity(Gravity.END);
        captionCounter.setPadding(0, dp(context, 4), 0, 0);
        sheet.addView(captionCounter, new LinearLayout.LayoutParams(-1, -2));
        caption.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                captionCounter.setText(s.length() + " / 2048");
            }
            @Override public void afterTextChanged(android.text.Editable editable) { }
        });

        LinearLayout actions = new LinearLayout(context);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(-1, dp(context, 48));
        actionsParams.topMargin = dp(context, 12);
        sheet.addView(actions, actionsParams);

        TextView cancel = action(context, "Отмена", mutedColor);
        TextView publish = action(context, "Опубликовать", accentColor);
        actions.addView(cancel, new LinearLayout.LayoutParams(-2, -1));
        actions.addView(publish, new LinearLayout.LayoutParams(-2, -1));
        cancel.setOnClickListener(v -> {
            dialog.dismiss();
            if (onCancel != null) onCancel.run();
        });
        publish.setOnClickListener(v -> {
            String value = caption.getText() == null ? "" : caption.getText().toString().trim();
            int privacyMode = privacy.getSelectedItemPosition();
            if (privacyMode == 3 && selectedIds.isEmpty()) {
                android.widget.Toast.makeText(context, "Выбери хотя бы одного пользователя",
                        android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            if ((privacyMode == 4 || privacyMode == 5) && excludedIds.isEmpty()) {
                android.widget.Toast.makeText(context, "Выбери хотя бы одного пользователя для исключения",
                        android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            dialog.dismiss();
            int[] periods = {21600, 43200, 86400, 172800};
            int activePeriod = durationSpinner == null ? 86400
                    : periods[Math.max(0, Math.min(periods.length - 1, durationSpinner.getSelectedItemPosition()))];
            long[] selected = selectedIds.stream().mapToLong(Long::longValue).toArray();
            long[] excluded = excludedIds.stream().mapToLong(Long::longValue).toArray();
            if (onPublish != null) onPublish.accept(new Result(value, privacyMode, activePeriod, selected, excluded));
        });

        dialog.setContentView(sheet);
        dialog.setOnDismissListener(ignored -> {
            if (previewView[0] != null) previewView[0].setImageDrawable(null);
            if (previewBitmap[0] != null && !previewBitmap[0].isRecycled()) {
                previewBitmap[0].recycle();
                previewBitmap[0] = null;
            }
        });
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnCancelListener(ignored -> { if (onCancel != null) onCancel.run(); });
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = WindowManager.LayoutParams.MATCH_PARENT;
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity = Gravity.CENTER;
            params.dimAmount = .48f;
            window.setAttributes(params);
        }
        dialog.show();
        if (window != null) window.setLayout(
                Math.min(context.getResources().getDisplayMetrics().widthPixels - dp(context, 32),
                        dp(context, 420)), WindowManager.LayoutParams.WRAP_CONTENT);
    }

    private static Bitmap decodePreview(String path, boolean video) {
        if (video) {
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            Bitmap frame = null;
            try {
                retriever.setDataSource(path);
                frame = retriever.getFrameAtTime(0L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            } catch (RuntimeException ignored) {
                frame = null;
            } finally {
                try { retriever.release(); } catch (java.io.IOException | RuntimeException ignored) { }
            }
            if (frame == null || frame.isRecycled()) return null;
            int width = frame.getWidth(), height = frame.getHeight();
            float scale = Math.min(1f, Math.min(720f / Math.max(1, width),
                    480f / Math.max(1, height)));
            if (scale >= 1f) return frame;
            Bitmap scaled = Bitmap.createScaledBitmap(frame,
                    Math.max(1, Math.round(width * scale)),
                    Math.max(1, Math.round(height * scale)), true);
            if (scaled != frame) frame.recycle();
            return scaled;
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        int sample = 1;
        while (bounds.outWidth / (sample * 2) >= 720
                && bounds.outHeight / (sample * 2) >= 480) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        return BitmapFactory.decodeFile(path, options);
    }

    private static GradientDrawable round(int fill, int stroke, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(radius);
        drawable.setStroke(dpStatic(radius), stroke);
        return drawable;
    }

    private static int dpStatic(int value) {
        return Math.max(1, value / 12);
    }

    private static TextView action(Context context, String value, int color) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(14);
        view.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(context, 12), 0, dp(context, 12), 0);
        view.setClickable(true);
        view.setFocusable(true);
        view.setBackground(SpecialgramUi.ripple(context, 0x2233B5E5, Color.TRANSPARENT, dp(context, 10)));
        return view;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
