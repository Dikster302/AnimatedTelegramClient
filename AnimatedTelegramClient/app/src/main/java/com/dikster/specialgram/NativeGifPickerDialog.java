package com.dikster.specialgram;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextWatcher;
import android.text.Editable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.drinkless.tdlib.TdApi;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Telegram-style GIF picker backed by TDLib inline animation search. */
public final class NativeGifPickerDialog {
    private static final int SURFACE = 0xFF171B22;
    private static final int CARD = 0xFF222832;
    private static final int TEXT = 0xFFF4F6F8;
    private static final int MUTED = 0xFF9AA5B2;

    private final Activity activity;
    private final TdLibClient td;
    private final long chatId;
    private final int accent;
    private final Runnable importAction;
    private final Runnable emojiAction;
    private final Runnable stickerAction;
    private final Dialog dialog;
    private final LinearLayout root;
    private final GridLayout grid;
    private final ScrollView resultsScroll;
    private final TextView sectionTitle;
    private final EditText search;
    private final LinearLayout tabs;
    private final List<TextView> tabViews = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch;
    private long generation;
    private String activeSearchQuery = "";
    private String nextOffset = "";
    private boolean loadingMore;
    private int selectedCategory = 1;
    private boolean suppressSearchWatcher;

    private NativeGifPickerDialog(Activity activity, TdLibClient td, long chatId,
                                  int accent, Runnable importAction,
                                  Runnable emojiAction, Runnable stickerAction) {
        this.activity = activity;
        this.td = td;
        this.chatId = chatId;
        this.accent = accent;
        this.importAction = importAction;
        this.emojiAction = emojiAction;
        this.stickerAction = stickerAction;
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(10), dp(16), dp(14));
        root.setBackground(round(SURFACE, 24));

        View handle = new View(activity);
        handle.setBackground(round(0x667F8A98, 4));
        LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(dp(38), dp(5));
        handleParams.gravity = Gravity.CENTER_HORIZONTAL;
        handleParams.bottomMargin = dp(10);
        root.addView(handle, handleParams);

        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label("GIF", TEXT, 18, true);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(40), 1f));

        TextView local = label("С телефона", accent, 13, true);
        local.setGravity(Gravity.CENTER);
        local.setPadding(dp(9), 0, dp(9), 0);
        local.setBackground(ripple(CARD, 14));
        local.setContentDescription("Выбрать GIF с устройства");
        local.setOnClickListener(v -> {
            dialog.dismiss();
            if (this.importAction != null) this.importAction.run();
        });
        header.addView(local, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)));

        TextView close = label("×", MUTED, 25, false);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Закрыть панель GIF");
        close.setOnClickListener(v -> dialog.dismiss());
        header.addView(close, new LinearLayout.LayoutParams(dp(38), dp(40)));
        root.addView(header);

        LinearLayout mediaNavigation = new LinearLayout(activity);
        mediaNavigation.setGravity(Gravity.CENTER);
        mediaNavigation.setPadding(0, dp(2), 0, dp(6));
        addMediaNavigationTab(mediaNavigation, "Эмодзи", false, this.emojiAction);
        addMediaNavigationTab(mediaNavigation, "Стикеры", false, this.stickerAction);
        addMediaNavigationTab(mediaNavigation, "GIF", true, null);
        root.addView(mediaNavigation, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));

        search = new EditText(activity);
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(TEXT);
        search.setHintTextColor(MUTED);
        search.setHint("Поиск GIF");
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setPadding(dp(14), 0, dp(14), 0);
        search.setBackground(round(CARD, 14));
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        searchParams.topMargin = dp(8);
        searchParams.bottomMargin = dp(8);
        root.addView(search, searchParams);

        HorizontalScrollView tabsScroll = new HorizontalScrollView(activity);
        tabsScroll.setFillViewport(false);
        tabsScroll.setHorizontalScrollBarEnabled(false);
        tabs = new LinearLayout(activity);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        tabsScroll.addView(tabs, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
        root.addView(tabsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));
        addTab("Сохранённые", 0);
        addTab("Популярные", 1);
        addTab("😂", 2);
        addTab("❤️", 3);
        addTab("👍", 4);
        addTab("🔥", 5);
        addTab("🎉", 6);
        addTab("😎", 7);
        addTab("🐱", 8);
        addTab("🍕", 9);
        addTab("⚽", 10);
        addTab("🚗", 11);
        addTab("🎮", 12);
        addTab("🌍", 13);
        addTab("🌸", 14);
        updateTabs();

        LinearLayout section = new LinearLayout(activity);
        section.setGravity(Gravity.CENTER_VERTICAL);
        sectionTitle = label("Популярные GIF", MUTED, 12, true);
        section.addView(sectionTitle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));
        root.addView(section);

        grid = new GridLayout(activity);
        grid.setColumnCount(2);
        grid.setUseDefaultMargins(false);
        resultsScroll = new ScrollView(activity);
        resultsScroll.setFillViewport(true);
        resultsScroll.setVerticalScrollBarEnabled(false);
        resultsScroll.addView(grid, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams gridParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(resultsScroll, gridParams);
        resultsScroll.setOnScrollChangeListener((View view, int scrollX, int scrollY,
                                                  int oldScrollX, int oldScrollY) -> {
            View content = resultsScroll.getChildAt(0);
            if (content != null && scrollY + resultsScroll.getHeight()
                    >= content.getHeight() - dp(180)) loadMore();
        });

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (suppressSearchWatcher) return;
                selectedCategory = -1;
                updateTabs();
                scheduleSearch(s.toString());
            }
            @Override public void afterTextChanged(Editable editable) { }
        });
        search.setOnEditorActionListener((v, actionId, event) -> {
            cancelPendingSearch();
            runSearch(search.getText() == null ? "" : search.getText().toString());
            return true;
        });

        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            WindowManager.LayoutParams params = window.getAttributes();
            params.dimAmount = .30f;
            params.width = WindowManager.LayoutParams.MATCH_PARENT;
            params.height = Math.min(dp(560), (int) (activity.getResources()
                    .getDisplayMetrics().heightPixels * .82f));
            params.gravity = Gravity.BOTTOM;
            window.setAttributes(params);
        }
        dialog.setOnDismissListener(ignored -> cancelPendingSearch());
    }

    public static void show(Activity activity, TdLibClient td, long chatId, int accent,
                            Runnable importAction, Runnable emojiAction, Runnable stickerAction) {
        if (activity == null || td == null || chatId <= 0L
                || activity.isFinishing() || activity.isDestroyed()) return;
        NativeGifPickerDialog picker = new NativeGifPickerDialog(
                activity, td, chatId, accent, importAction, emojiAction, stickerAction);
        picker.dialog.show();
        Window window = picker.dialog.getWindow();
        if (window != null) {
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    Math.min(picker.dp(560), (int) (activity.getResources()
                            .getDisplayMetrics().heightPixels * .82f)));
        }
        picker.selectCategory(1);
    }

    private void addMediaNavigationTab(LinearLayout parent, String title,
                                         boolean selected, Runnable action) {
        TextView tab = label(title, selected ? accent : TEXT, 13, true);
        tab.setGravity(Gravity.CENTER);
        tab.setFocusable(true);
        tab.setClickable(true);
        tab.setBackground(round(selected ? withAlpha(accent, 0x3D) : CARD, 14));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(34), 1f);
        params.setMargins(dp(3), 0, dp(3), 0);
        parent.addView(tab, params);
        if (action != null) {
            tab.setOnClickListener(v -> {
                dialog.dismiss();
                action.run();
            });
        }
    }

    private void addTab(String title, int index) {
        TextView tab = label(title, MUTED, 13, true);
        tab.setGravity(Gravity.CENTER);
        tab.setPadding(dp(12), 0, dp(12), 0);
        tab.setBackground(ripple(CARD, 14));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        params.rightMargin = dp(6);
        tabs.addView(tab, params);
        tabViews.add(tab);
        tab.setOnClickListener(v -> selectCategory(index));
    }

    private void selectCategory(int index) {
        selectedCategory = index;
        updateTabs();
        suppressSearchWatcher = true;
        search.setText("");
        suppressSearchWatcher = false;
        if (index == 0) loadSaved();
        else if (index == 1) runSearch("");
        else runSearch(categoryQuery(index));
    }

    private String categoryQuery(int index) {
        switch (index) {
            case 2: return "😂";
            case 3: return "❤️";
            case 4: return "👍";
            case 5: return "🔥";
            case 6: return "🎉";
            case 7: return "😎";
            case 8: return "🐱";
            case 9: return "🍕";
            case 10: return "⚽";
            case 11: return "🚗";
            case 12: return "🎮";
            case 13: return "🌍";
            case 14: return "🌸";
            default: return "";
        }
    }

    private void updateTabs() {
        for (int i = 0; i < tabViews.size(); i++) {
            boolean selected = i == selectedCategory;
            TextView tab = tabViews.get(i);
            tab.setTextColor(selected ? accent : MUTED);
            tab.setBackground(round(selected ? withAlpha(accent, 0x3D) : CARD, 14));
        }
    }

    private void scheduleSearch(String query) {
        cancelPendingSearch();
        pendingSearch = () -> {
            pendingSearch = null;
            runSearch(query);
        };
        handler.postDelayed(pendingSearch, 420L);
    }

    private void cancelPendingSearch() {
        if (pendingSearch != null) handler.removeCallbacks(pendingSearch);
        pendingSearch = null;
    }

    private void runSearch(String query) {
        cancelPendingSearch();
        long requestGeneration = ++generation;
        activeSearchQuery = query == null ? "" : query.trim();
        nextOffset = "";
        loadingMore = false;
        sectionTitle.setText(activeSearchQuery.isEmpty()
                ? "Популярные GIF" : "Результаты поиска");
        showMessage("Загружаем GIF…");
        resultsScroll.scrollTo(0, 0);
        td.searchInlineAnimations(chatId, activeSearchQuery, "",
                callback(result -> {
                    if (requestGeneration != generation || !dialog.isShowing()) return;
                    if (!(result instanceof TdApi.InlineQueryResults)) {
                        showMessage("Telegram не вернул результаты GIF");
                        return;
                    }
                    showInlineResults((TdApi.InlineQueryResults) result);
                }, message -> {
                    if (requestGeneration == generation && dialog.isShowing())
                        showMessage("Каталог GIF недоступен. Выберите GIF с устройства.");
                }));
    }

    private void loadMore() {
        if (loadingMore || nextOffset == null || nextOffset.isEmpty()
                || selectedCategory == 0 || !dialog.isShowing()) return;
        loadingMore = true;
        long requestGeneration = generation;
        String requestedOffset = nextOffset;
        td.searchInlineAnimations(chatId, activeSearchQuery, requestedOffset,
                callback(result -> {
                    if (requestGeneration != generation || !dialog.isShowing()) return;
                    loadingMore = false;
                    if (!(result instanceof TdApi.InlineQueryResults)) return;
                    TdApi.InlineQueryResults response = (TdApi.InlineQueryResults) result;
                    String returnedOffset = response.nextOffset == null ? "" : response.nextOffset;
                    nextOffset = returnedOffset.equals(requestedOffset) ? "" : returnedOffset;
                    appendInlineResults(response);
                }, message -> {
                    if (requestGeneration == generation) loadingMore = false;
                }));
    }

    private void loadSaved() {
        cancelPendingSearch();
        long requestGeneration = ++generation;
        nextOffset = "";
        loadingMore = false;
        sectionTitle.setText("Сохранённые GIF");
        showMessage("Загружаем сохранённые GIF…");
        td.loadSavedAnimations(callback(result -> {
            if (requestGeneration != generation || !dialog.isShowing()) return;
            if (!(result instanceof TdApi.Animations)) {
                showMessage("Сохранённые GIF пока недоступны");
                return;
            }
            TdApi.Animation[] items = ((TdApi.Animations) result).animations;
            showSaved(items);
        }, message -> {
            if (requestGeneration == generation && dialog.isShowing())
                showMessage("Не удалось загрузить сохранённые GIF");
        }));
    }

    private void showInlineResults(TdApi.InlineQueryResults response) {
        grid.removeAllViews();
        nextOffset = response.nextOffset == null ? "" : response.nextOffset;
        appendInlineResults(response);
    }

    private void appendInlineResults(TdApi.InlineQueryResults response) {
        if (grid.getChildCount() == 1 && grid.getChildAt(0) instanceof TextView) {
            grid.removeAllViews();
        }
        int added = 0;
        if (response.results != null) {
            for (TdApi.InlineQueryResult result : response.results) {
                if (!(result instanceof TdApi.InlineQueryResultAnimation)) continue;
                TdApi.InlineQueryResultAnimation item =
                        (TdApi.InlineQueryResultAnimation) result;
                if (item.animation == null || item.animation.animation == null
                        || item.id == null || item.id.isEmpty()) continue;
                addAnimationCell(item.animation, item.title, item.id,
                        response.inlineQueryId, true, grid.getChildCount());
                added++;
                if (grid.getChildCount() >= 120) {
                    nextOffset = "";
                    break;
                }
            }
        }
        if (grid.getChildCount() == 0 && added == 0)
            showMessage("GIF не найдены. Попробуйте другой запрос.");
    }

    private void showSaved(TdApi.Animation[] animations) {
        grid.removeAllViews();
        if (animations == null || animations.length == 0) {
            showMessage("Сохранённые GIF появятся здесь");
            return;
        }
        int count = 0;
        for (TdApi.Animation animation : animations) {
            if (animation == null || animation.animation == null) continue;
            addAnimationCell(animation, animation.fileName, null, 0L, false, count++);
            if (count >= 60) break;
        }
        if (count == 0) showMessage("Сохранённые GIF появятся здесь");
    }

    private void addAnimationCell(TdApi.Animation animation, String title, String resultId,
                                  long queryId, boolean inline, int index) {
        LinearLayout cell = new LinearLayout(activity);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setPadding(dp(4), dp(4), dp(4), dp(4));
        cell.setBackground(round(CARD, 14));
        cell.setClickable(true);
        cell.setFocusable(true);

        ImageView preview = new ImageView(activity);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        preview.setBackground(round(0xFF11161D, 10));
        cell.addView(preview, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(112)));

        String caption = title == null || title.trim().isEmpty() ? "GIF" : title.trim();
        if (caption.length() > 32) caption = caption.substring(0, 29) + "…";
        TextView label = label(caption, TEXT, 11, false);
        label.setGravity(Gravity.CENTER_VERTICAL);
        label.setSingleLine(true);
        label.setPadding(dp(4), 0, dp(4), 0);
        cell.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(24)));

        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = 0;
        params.height = dp(144);
        params.columnSpec = GridLayout.spec(index % 2, 1f);
        params.rowSpec = GridLayout.spec(index / 2);
        params.setMargins(dp(3), dp(3), dp(3), dp(3));
        grid.addView(cell, params);

        long requestGeneration = generation;
        loadPreview(animation, preview, requestGeneration);
        cell.setContentDescription("GIF " + caption
                + ". Нажмите, чтобы отправить; удерживайте, чтобы сохранить или удалить из сохранённых");
        cell.setOnClickListener(v -> {
            cell.setEnabled(false);
            if (inline) {
                td.sendInlineAnimation(chatId, queryId, resultId, callback(result -> {
                    if (dialog.isShowing()) dialog.dismiss();
                }, message -> {
                    cell.setEnabled(true);
                    Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
                }));
            } else {
                sendSavedAnimation(animation, cell);
            }
        });
        cell.setOnLongClickListener(v -> {
            int fileId = animation.animation == null ? 0 : animation.animation.id;
            if (fileId <= 0) return false;
            if (inline) {
                td.saveAnimation(fileId, callback(result -> {
                    Toast.makeText(activity, "GIF добавлен в сохранённые",
                            Toast.LENGTH_SHORT).show();
                }, message -> Toast.makeText(activity, message, Toast.LENGTH_LONG).show()));
            } else {
                td.removeSavedAnimation(fileId, callback(result -> {
                    Toast.makeText(activity, "GIF удалён из сохранённых",
                            Toast.LENGTH_SHORT).show();
                    if (selectedCategory == 0 && dialog.isShowing()) loadSaved();
                }, message -> Toast.makeText(activity, message, Toast.LENGTH_LONG).show()));
            }
            return true;
        });
    }

    private void loadPreview(TdApi.Animation animation, ImageView target, long requestGeneration) {
        TdApi.File file = animation.thumbnail == null ? null : animation.thumbnail.file;
        if (file == null || file.id <= 0) return;
        if (file.local != null && file.local.path != null
                && new File(file.local.path).isFile()) {
            setBitmap(target, file.local.path, requestGeneration);
            return;
        }
        td.downloadAnimationFile(file.id, callback(result -> {
            if (requestGeneration != generation || !dialog.isShowing()
                    || !(result instanceof TdApi.File)) return;
            TdApi.File downloaded = (TdApi.File) result;
            if (downloaded.local != null && downloaded.local.path != null)
                setBitmap(target, downloaded.local.path, requestGeneration);
        }, ignored -> { }));
    }

    private void setBitmap(ImageView target, String path, long requestGeneration) {
        if (path == null || path.isEmpty() || requestGeneration != generation) return;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return;
        int sample = 1;
        while (Math.max(bounds.outWidth / (sample * 2), bounds.outHeight / (sample * 2)) > dp(240))
            sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        Bitmap bitmap = BitmapFactory.decodeFile(path, options);
        if (bitmap == null) return;
        activity.runOnUiThread(() -> {
            if (!dialog.isShowing() || requestGeneration != generation
                    || target.getParent() == null) {
                bitmap.recycle();
                return;
            }
            target.setImageBitmap(bitmap);
        });
    }

    private void sendSavedAnimation(TdApi.Animation animation, View cell) {
        TdApi.File file = animation.animation;
        if (file.local != null && file.local.path != null
                && new File(file.local.path).isFile()) {
            td.sendAnimation(chatId, file.local.path, "");
            dialog.dismiss();
            return;
        }
        td.downloadAnimationFile(file.id, callback(result -> {
            if (!(result instanceof TdApi.File)) {
                cell.setEnabled(true);
                Toast.makeText(activity, "Не удалось загрузить GIF", Toast.LENGTH_LONG).show();
                return;
            }
            TdApi.File downloaded = (TdApi.File) result;
            String path = downloaded.local == null ? "" : downloaded.local.path;
            if (path.isEmpty() || !new File(path).isFile()) {
                cell.setEnabled(true);
                Toast.makeText(activity, "Файл GIF ещё не готов", Toast.LENGTH_LONG).show();
                return;
            }
            td.sendAnimation(chatId, path, "");
            dialog.dismiss();
        }, message -> {
            cell.setEnabled(true);
            Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
        }));
    }

    private void showMessage(String message) {
        grid.removeAllViews();
        TextView empty = label(message, MUTED, 13, false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(12), dp(18), dp(12), dp(18));
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = ViewGroup.LayoutParams.MATCH_PARENT;
        params.height = dp(128);
        params.columnSpec = GridLayout.spec(0, 2);
        grid.addView(empty, params);
    }

    private interface ResultAction { void run(TdApi.Object result); }
    private interface ErrorAction { void run(String message); }

    private TdStickerController.Callback callback(ResultAction success, ErrorAction error) {
        return new TdStickerController.Callback() {
            @Override public void onResult(TdApi.Object result) {
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed()
                            && success != null) success.run(result);
                });
            }
            @Override public void onError(TdApi.Error value) {
                String message = value == null || value.message == null
                        ? "Ошибка Telegram" : value.message;
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed()
                            && error != null) error.run(message);
                });
            }
        };
    }

    private TextView label(String value, int color, int size, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        if (bold) view.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        return view;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private android.graphics.drawable.Drawable ripple(int color, int radius) {
        return SpecialgramUi.ripple(activity, 0x2233B5E5, color, radius);
    }

    private int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private int dp(float value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
