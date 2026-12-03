package com.dikster.specialgram;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Telegram-backed sticker picker with installed/trending sets, search, recents and favorites. */
public final class NativeStickerPickerDialog {
    private static final int SURFACE = 0xFF171B22;
    private static final int CARD = 0xFF222832;
    private static final int TEXT = 0xFFF4F6F8;
    private static final int MUTED = 0xFF9AA5B2;

    private final Activity activity;
    private final TdLibClient td;
    private final long chatId;
    private final int accent;
    private final Dialog dialog;
    private final LinearLayout root;
    private final LinearLayout setStrip;
    private final GridLayout grid;
    private final ScrollView stickerScroll;
    private final List<PendingStickerAnimation> animatedStickerEntries = new ArrayList<>();
    private final TextView sectionTitle;
    private final TextView installButton;
    private final EditText search;
    private final List<TextView> modeTabs = new ArrayList<>();
    private final int stickerColumns;
    private final Runnable importAction;
    private final Runnable emojiAction;
    private final Runnable gifAction;
    private final Set<Integer> favoriteIds = new HashSet<>();
    private final List<TdApi.StickerSetInfo> visibleSets = new ArrayList<>();
    private long activeSetId;
    private boolean activeSetInstalled;
    private String mode = "sets";
    private long viewGeneration;
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch;

    private static final class PendingStickerAnimation {
        final TdApi.Sticker sticker;
        final FrameLayout container;
        final long generation;
        boolean requested;
        View animationView;
        PendingStickerAnimation(TdApi.Sticker sticker, FrameLayout container, long generation) {
            this.sticker = sticker;
            this.container = container;
            this.generation = generation;
        }
    }

    private NativeStickerPickerDialog(Activity activity, TdLibClient td, long chatId,
                                      int accent, Runnable importAction,
                                      Runnable emojiAction, Runnable gifAction) {
        this.activity = activity;
        this.td = td;
        this.chatId = chatId;
        this.accent = accent;
        this.importAction = importAction;
        this.emojiAction = emojiAction;
        this.gifAction = gifAction;
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackground(round(SURFACE, 22));
        TextView handle = label(" ", MUTED, 10, false);
        GradientDrawable handleBg = round(0xFF566171, 4);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(dp(38), dp(4));
        handleParams.gravity = Gravity.CENTER_HORIZONTAL;
        handleParams.bottomMargin = dp(12);
        root.addView(handle, handleParams);

        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label("Стикеры", TEXT, 19, true);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(42), 1f));
        TextView importButton = label("+", accent, 24, true);
        importButton.setGravity(Gravity.CENTER);
        importButton.setOnClickListener(v -> {
            dialog.dismiss();
            if (this.importAction != null) this.importAction.run();
        });
        header.addView(importButton, new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView close = label("✕", MUTED, 20, true);
        close.setGravity(Gravity.CENTER);
        close.setOnClickListener(v -> dialog.dismiss());
        header.addView(close, new LinearLayout.LayoutParams(dp(38), dp(42)));
        root.addView(header);

        LinearLayout mediaNavigation = new LinearLayout(activity);
        mediaNavigation.setGravity(Gravity.CENTER);
        mediaNavigation.setPadding(0, dp(2), 0, dp(6));
        addMediaNavigationTab(mediaNavigation, "Эмодзи", false, this.emojiAction);
        addMediaNavigationTab(mediaNavigation, "Стикеры", true, null);
        addMediaNavigationTab(mediaNavigation, "GIF", false, this.gifAction);
        root.addView(mediaNavigation, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));

        search = new EditText(activity);
        search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setTextColor(TEXT);
        search.setHintTextColor(MUTED);
        search.setHint("Поиск стикеров и наборов");
        search.setTextSize(14);
        search.setPadding(dp(14), 0, dp(12), 0);
        search.setBackground(round(CARD, 13));
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        searchParams.topMargin = dp(8);
        searchParams.bottomMargin = dp(8);
        root.addView(search, searchParams);

        HorizontalScrollView tabsScroll = new HorizontalScrollView(activity);
        tabsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs = new LinearLayout(activity);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        addTab(tabs, "Наборы", "sets");
        addTab(tabs, "Популярные", "trending");
        addTab(tabs, "Недавние", "recent");
        addTab(tabs, "Избранное", "favorites");
        tabsScroll.addView(tabs);
        root.addView(tabsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));

        LinearLayout setHeader = new LinearLayout(activity);
        setHeader.setGravity(Gravity.CENTER_VERTICAL);
        sectionTitle = label("Установленные наборы", MUTED, 12, true);
        setHeader.addView(sectionTitle, new LinearLayout.LayoutParams(0, dp(38), 1f));
        installButton = label("", accent, 12, true);
        installButton.setGravity(Gravity.CENTER);
        installButton.setPadding(dp(12), 0, dp(12), 0);
        installButton.setBackground(round(CARD, 12));
        installButton.setVisibility(View.GONE);
        installButton.setOnClickListener(v -> changeInstallation());
        setHeader.addView(installButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)));
        root.addView(setHeader);

        HorizontalScrollView setsScroll = new HorizontalScrollView(activity);
        setsScroll.setHorizontalScrollBarEnabled(false);
        setStrip = new LinearLayout(activity);
        setStrip.setOrientation(LinearLayout.HORIZONTAL);
        setsScroll.addView(setStrip);
        root.addView(setsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));

        stickerScroll = new ScrollView(activity);
        stickerScroll.setFillViewport(true);
        stickerScroll.setOnScrollChangeListener((View view, int x, int y, int oldX, int oldY) ->
                updateAnimatedStickerVisibility());
        grid = new GridLayout(activity);
        stickerColumns=4;
        grid.setColumnCount(stickerColumns);
        grid.setAlignmentMode(GridLayout.ALIGN_BOUNDS);
        grid.setUseDefaultMargins(false);
        stickerScroll.addView(grid, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollParams.topMargin = dp(4);
        root.addView(stickerScroll, scrollParams);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable value) {
                if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
                String query = value == null ? "" : value.toString().trim();
                if (query.isEmpty()) {
                    if ("search".equals(mode)) selectMode("sets");
                    return;
                }
                pendingSearch = () -> { pendingSearch = null; runSearch(); };
                searchHandler.postDelayed(pendingSearch, 420L);
            }
        });
        search.setOnEditorActionListener((v, actionId, event) -> {
            if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
            pendingSearch = null;
            runSearch();
            return true;
        });

        dialog.setContentView(root);
        dialog.setCancelable(true);
        dialog.setOnDismissListener(ignored -> {
            viewGeneration++;
            if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
            pendingSearch = null;
            clearStickerGrid();
        });
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params = window.getAttributes();
            params.dimAmount = .48f;
            params.width = WindowManager.LayoutParams.MATCH_PARENT;
            params.height = (int) (activity.getResources().getDisplayMetrics().heightPixels * .82f);
            params.gravity = Gravity.BOTTOM;
            window.setAttributes(params);
        }
    }

    public static void show(Activity activity, TdLibClient td, long chatId, int accent,
                            Runnable importAction, Runnable emojiAction, Runnable gifAction) {
        if (activity == null || td == null || chatId <= 0L
                || activity.isFinishing() || activity.isDestroyed()) return;
        NativeStickerPickerDialog picker = new NativeStickerPickerDialog(
                activity, td, chatId, accent, importAction, emojiAction, gifAction);
        picker.dialog.show();
        Window pickerWindow=picker.dialog.getWindow();
        if(pickerWindow!=null)
            com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(pickerWindow.getDecorView());
        picker.loadFavorites(picker::loadInstalled);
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

    private void addTab(LinearLayout parent, String text, String value) {
        TextView tab = label(text, TEXT, 13, true);
        tab.setGravity(Gravity.CENTER);
        tab.setPadding(dp(13), 0, dp(13), 0);
        tab.setBackground(round(CARD, 12));
        tab.setContentDescription(text);
        modeTabs.add(tab);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        params.rightMargin = dp(7);
        tab.setOnClickListener(v -> selectMode(value));
        parent.addView(tab, params);
    }

    private String modeLabel(String value) {
        if ("sets".equals(value)) return "Наборы";
        if ("trending".equals(value)) return "Популярные";
        if ("recent".equals(value)) return "Недавние";
        if ("favorites".equals(value)) return "Избранное";
        return "";
    }

    private int withAlpha(int color,int alpha) { return (color & 0x00FFFFFF) | (alpha << 24); }

    private void selectMode(String value) {
        if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
        pendingSearch = null;
        final long generation = ++viewGeneration;
        mode = value;
        for (int i=0;i<modeTabs.size();i++) {
            TextView tab=modeTabs.get(i);
            boolean selected=tab.getText().toString().equals(modeLabel(value));
            tab.setTextColor(selected?Color.WHITE:MUTED);
            tab.setBackground(round(selected?withAlpha(accent,0x38):CARD,12));
        }
        activeSetId = 0L;
        installButton.setEnabled(true);
        installButton.setVisibility(View.GONE);
        setStrip.removeAllViews();
        clearStickerGrid();
        if ("sets".equals(value)) {
            sectionTitle.setText("Установленные наборы");
            loadInstalled();
        } else if ("trending".equals(value)) {
            sectionTitle.setText("Популярные наборы");
            loadTrending();
        } else if ("recent".equals(value)) {
            sectionTitle.setText("Недавно использованные");
            td.loadRecentStickers(callback(result -> {
                if (generation == viewGeneration && "recent".equals(mode)) showStickerList(asStickers(result));
            }, "Не удалось загрузить недавние стикеры"));
        } else if ("favorites".equals(value)) {
            sectionTitle.setText("Избранные стикеры");
            td.loadFavoriteStickers(callback(result -> {
                if (generation != viewGeneration || !"favorites".equals(mode)) return;
                favoriteIds.clear();
                TdApi.Sticker[] stickers = asStickers(result);
                if (stickers != null) for (TdApi.Sticker sticker : stickers)
                    if (sticker.sticker != null) favoriteIds.add(sticker.sticker.id);
                showStickerList(stickers);
            }, "Не удалось загрузить избранное"));
        }
    }

    private void loadInstalled() {
        final long generation = viewGeneration;
        td.loadInstalledStickerSets(callback(result -> {
            if (generation != viewGeneration || !"sets".equals(mode)) return;
            visibleSets.clear();
            TdApi.StickerSetInfo[] sets = asSets(result);
            if (sets != null) for (TdApi.StickerSetInfo set : sets) visibleSets.add(set);
            renderSetStrip(visibleSets);
            if (!visibleSets.isEmpty()) openSet(visibleSets.get(0));
            else showMessage("Установленных наборов пока нет");
        }, "Не удалось загрузить наборы стикеров"));
    }

    private void loadTrending() {
        final long generation = viewGeneration;
        td.loadTrendingStickerSets(callback(result -> {
            if (generation != viewGeneration || !"trending".equals(mode)) return;
            visibleSets.clear();
            if (result instanceof TdApi.TrendingStickerSets) {
                TdApi.StickerSetInfo[] sets = ((TdApi.TrendingStickerSets) result).sets;
                if (sets != null) for (TdApi.StickerSetInfo set : sets) visibleSets.add(set);
            }
            renderSetStrip(visibleSets);
            if (visibleSets.isEmpty()) showMessage("Популярные наборы пока недоступны");
        }, "Не удалось загрузить популярные наборы"));
    }

    private void runSearch() {
        final long generation = ++viewGeneration;
        String query = search.getText() == null ? "" : search.getText().toString().trim();
        if (query.isEmpty()) {
            selectMode("sets");
            return;
        }
        mode = "search";
        activeSetId = 0L;
        sectionTitle.setText("Результаты поиска");
        installButton.setVisibility(View.GONE);
        grid.removeAllViews();
        setStrip.removeAllViews();
        String directName = query;
        int linkIndex = directName.toLowerCase(java.util.Locale.ROOT).indexOf("addstickers/");
        boolean directLink = linkIndex >= 0;
        boolean directUsername = directName.startsWith("@");
        if (directLink) directName = directName.substring(linkIndex + "addstickers/".length());
        int queryIndex = directName.indexOf('?');
        if (queryIndex >= 0) directName = directName.substring(0, queryIndex);
        while (directName.endsWith("/")) directName = directName.substring(0, directName.length() - 1);
        if ((directLink || directUsername) && directName.replaceFirst("^@", "")
                .matches("[A-Za-z0-9_]{3,64}")) {
            final String expectedName = directName.replaceFirst("^@", "");
            td.searchStickerSetByName(expectedName, callback(result -> {
                if (generation != viewGeneration || !"search".equals(mode) || activeSetId != 0L) return;
                if (result instanceof TdApi.StickerSet) showFullSet((TdApi.StickerSet) result);
            }, message -> {
                if (generation == viewGeneration && "search".equals(mode))
                    Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
            }));
        }
        final boolean[] setsDone = {false};
        final boolean[] stickersDone = {false};
        final boolean[] setsFound = {false};
        final boolean[] stickersFound = {false};
        td.searchStickerSets(query, callback(result -> {
            if (generation != viewGeneration || !"search".equals(mode) || activeSetId != 0L) return;
            visibleSets.clear();
            TdApi.StickerSetInfo[] sets = asSets(result);
            if (sets != null) for (TdApi.StickerSetInfo set : sets) visibleSets.add(set);
            setsFound[0] = !visibleSets.isEmpty();
            setsDone[0] = true;
            renderSetStrip(visibleSets);
            if (!setsFound[0] && stickersDone[0] && !stickersFound[0])
                showMessage("По запросу ничего не найдено");
            else if (setsFound[0] && stickersDone[0] && !stickersFound[0])
                showMessage("Выберите набор, чтобы просмотреть стикеры");
        }, message -> {
            if (generation == viewGeneration && "search".equals(mode))
                Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
        }));
        td.searchStickers(chatId, query, callback(result -> {
            if (generation != viewGeneration || !"search".equals(mode) || activeSetId != 0L) return;
            TdApi.Sticker[] stickers = asStickers(result);
            stickersFound[0] = stickers != null && stickers.length > 0;
            stickersDone[0] = true;
            if (stickersFound[0]) showStickerList(stickers);
            else if (setsDone[0] && !setsFound[0]) showMessage("По запросу ничего не найдено");
            else if (setsDone[0]) showMessage("Выберите набор, чтобы просмотреть стикеры");
        }, message -> {
            if (generation == viewGeneration && "search".equals(mode))
                Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
        }));
    }

    private void renderSetStrip(List<TdApi.StickerSetInfo> sets) {
        setStrip.removeAllViews();
        for (TdApi.StickerSetInfo set : sets) {
            String name = set.title == null || set.title.isEmpty() ? set.name : set.title;
            TextView chip = label(name, TEXT, 12, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(12), 0, dp(12), 0);
            chip.setBackground(round(CARD, 12));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
            params.rightMargin = dp(7);
            chip.setOnClickListener(v -> openSet(set));
            setStrip.addView(chip, params);
        }
    }

    private void openSet(TdApi.StickerSetInfo info) {
        if (info == null) return;
        final long generation = ++viewGeneration;
        activeSetId = info.id;
        activeSetInstalled = info.isInstalled;
        installButton.setEnabled(true);
        installButton.setVisibility(View.VISIBLE);
        installButton.setText(activeSetInstalled ? "Удалить" : "Добавить");
        sectionTitle.setText(info.title == null ? "Набор стикеров" : info.title);
        grid.removeAllViews();
        showMessage("Загружаем стикеры…");
        td.loadStickerSet(info.id, callback(result -> {
            if (generation != viewGeneration || activeSetId != info.id) return;
            if (!(result instanceof TdApi.StickerSet)) {
                showMessage("Не удалось открыть набор");
                return;
            }
            showFullSet((TdApi.StickerSet) result);
        }, "Не удалось загрузить набор"));
    }

    private void showFullSet(TdApi.StickerSet set) {
        if (set == null) return;
        activeSetId = set.id;
        activeSetInstalled = set.isInstalled;
        installButton.setVisibility(View.VISIBLE);
        installButton.setText(activeSetInstalled ? "Удалить" : "Добавить");
        sectionTitle.setText(set.title == null ? "Набор стикеров" : set.title);
        showStickerList(set.stickers);
    }

    private void changeInstallation() {
        if (activeSetId <= 0L) return;
        final long targetSetId = activeSetId;
        final long generation = viewGeneration;
        boolean next = !activeSetInstalled;
        installButton.setEnabled(false);
        td.installStickerSet(targetSetId, next, callback(result -> {
            if (generation != viewGeneration || targetSetId != activeSetId) return;
            activeSetInstalled = next;
            installButton.setText(next ? "Удалить" : "Добавить");
            installButton.setEnabled(true);
            Toast.makeText(activity, next ? "Набор добавлен" : "Набор удалён",
                    Toast.LENGTH_SHORT).show();
            if ("sets".equals(mode)) loadInstalled();
        }, message -> {
            if (generation != viewGeneration || targetSetId != activeSetId) return;
            installButton.setEnabled(true);
            Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
        }));
    }

    private void loadFavorites(Runnable onLoaded) {
        final long generation = viewGeneration;
        td.loadFavoriteStickers(callback(result -> {
            favoriteIds.clear();
            TdApi.Sticker[] stickers = asStickers(result);
            if (stickers != null) for (TdApi.Sticker sticker : stickers)
                if (sticker.sticker != null) favoriteIds.add(sticker.sticker.id);
            if (generation == viewGeneration && onLoaded != null) onLoaded.run();
        }, message -> {
            if (generation != viewGeneration) return;
            Toast.makeText(activity, message == null ? "Не удалось загрузить избранное" : message,
                    Toast.LENGTH_LONG).show();
            if (onLoaded != null) onLoaded.run();
        }));
    }

    private void showStickerList(TdApi.Sticker[] stickers) {
        grid.removeAllViews();
        if (stickers == null || stickers.length == 0) {
            showMessage("Стикеры не найдены");
            return;
        }
        int count = Math.min(stickers.length, 120);
        for (int i = 0; i < count; i++) addStickerCell(stickers[i], i);
    }

    private void addStickerCell(TdApi.Sticker sticker, int index) {
        if (sticker == null || sticker.sticker == null) return;
        LinearLayout cell = new LinearLayout(activity);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(dp(3), dp(4), dp(3), dp(4));
        cell.setBackgroundColor(Color.TRANSPARENT);
        cell.setFocusable(false);
        cell.setClickable(true);
        cell.setStateListAnimator(null);
        cell.setForeground(null);
        cell.setContentDescription("Стикер " + (sticker.emoji == null ? "" : sticker.emoji)
                + ". Нажмите, чтобы отправить; удерживайте, чтобы изменить избранное");
        FrameLayout stickerFrame = new FrameLayout(activity);
        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        stickerFrame.addView(image, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        cell.addView(stickerFrame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(104)));
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = 0;
        params.height = dp(112);
        params.columnSpec = GridLayout.spec(index % stickerColumns, 1f);
        params.rowSpec = GridLayout.spec(index / stickerColumns);
        params.setMargins(dp(3), dp(3), dp(3), dp(3));
        grid.addView(cell, params);
        if (isAnimatedSticker(sticker)) {
            animatedStickerEntries.add(new PendingStickerAnimation(sticker, stickerFrame, viewGeneration));
            stickerScroll.post(this::updateAnimatedStickerVisibility);
        }

        int fileId = sticker.sticker.id;
        cell.setOnClickListener(v -> {
            cell.setEnabled(false);
            td.sendSticker(chatId, sticker, callback(result -> {
                if (dialog.isShowing()) dialog.dismiss();
            }, message -> {
                cell.setEnabled(true);
                Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
            }));
        });
        cell.setOnLongClickListener(v -> {
            final long generation = viewGeneration;
            boolean next = !favoriteIds.contains(fileId);
            td.setStickerFavorite(fileId, next, callback(result -> {
                if (next) favoriteIds.add(fileId); else favoriteIds.remove(fileId);
                if (generation != viewGeneration) return;
                Toast.makeText(activity, next ? "Добавлено в избранное" : "Удалено из избранного",
                        Toast.LENGTH_SHORT).show();
                if ("favorites".equals(mode) && !next) td.loadFavoriteStickers(callback(
                        value -> {
                            if (generation == viewGeneration && "favorites".equals(mode))
                                showStickerList(asStickers(value));
                        }, "Не удалось обновить избранное"));
            }, message -> Toast.makeText(activity, message, Toast.LENGTH_LONG).show()));
            return true;
        });
        if (favoriteIds.contains(fileId)) {
            TextView favoriteMark = label("♥", accent, 12, true);
            favoriteMark.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams markParams = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP | Gravity.END);
            stickerFrame.addView(favoriteMark, markParams);
        }
        cell.setAlpha(0f);
        cell.setScaleX(.92f);
        cell.setScaleY(.92f);
        cell.post(() -> {
            if (cell.getParent() != null) cell.animate().alpha(1f).scaleX(1f).scaleY(1f)
                    .setStartDelay(Math.min(180L, (index % 12) * 12L)).setDuration(220L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).withLayer().start();
        });
        final long previewGeneration = viewGeneration;
        int previewFileId = sticker.thumbnail != null && sticker.thumbnail.file != null
                && sticker.thumbnail.file.id > 0 ? sticker.thumbnail.file.id : fileId;
        td.downloadSticker(previewFileId, callback(result -> {
            if (previewGeneration != viewGeneration || !dialog.isShowing()
                    || cell.getParent() == null || !(result instanceof TdApi.File)) return;
            TdApi.File file = (TdApi.File) result;
            String localPath = file.local == null ? "" : file.local.path;
            if (localPath.isEmpty() || !new File(localPath).isFile()) return;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(localPath, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return;
            int sample = 1;
            while (Math.max(bounds.outWidth / (sample * 2), bounds.outHeight / (sample * 2)) > dp(144))
                sample *= 2;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            android.graphics.Bitmap bitmap = BitmapFactory.decodeFile(localPath, options);
            if (bitmap != null && !bitmap.isRecycled()
                    && previewGeneration == viewGeneration && dialog.isShowing()
                    && cell.getParent() != null) image.setImageBitmap(bitmap);
            else if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        }, ignored -> { }));
    }

    private void clearStickerGrid() {
        for (PendingStickerAnimation entry : animatedStickerEntries) {
            View animation = entry.animationView;
            if (animation instanceof NativeTgsStickerView)
                ((NativeTgsStickerView) animation).stop();
            else if (animation instanceof NativeWebmStickerView)
                ((NativeWebmStickerView) animation).stop();
        }
        animatedStickerEntries.clear();
        grid.removeAllViews();
    }

    private void updateAnimatedStickerVisibility() {
        if (!dialog.isShowing()) return;
        for (PendingStickerAnimation entry : new ArrayList<>(animatedStickerEntries)) {
            Rect visibleRect = new Rect();
            boolean visible = entry.container.getParent() != null
                    && entry.container.getGlobalVisibleRect(visibleRect);
            if (!entry.requested && visible) {
                entry.requested = true;
                requestAnimatedSticker(entry);
            }
            View animation = entry.animationView;
            if (animation instanceof NativeTgsStickerView)
                ((NativeTgsStickerView) animation).setPlaybackEnabled(visible);
            else if (animation instanceof NativeWebmStickerView)
                ((NativeWebmStickerView) animation).setPlaybackEnabled(visible);
        }
    }

    private boolean isAnimatedSticker(TdApi.Sticker sticker) {
        return sticker != null && (sticker.format instanceof TdApi.StickerFormatTgs
                || sticker.format instanceof TdApi.StickerFormatWebm);
    }

    private void requestAnimatedSticker(PendingStickerAnimation entry) {
        final int fileId = entry.sticker.sticker == null ? 0 : entry.sticker.sticker.id;
        if (fileId <= 0) return;
        td.downloadSticker(fileId, callback(result -> {
            if (entry.generation != viewGeneration || !dialog.isShowing()
                    || entry.container.getParent() == null || !(result instanceof TdApi.File)) return;
            TdApi.File file = (TdApi.File) result;
            String localPath = file.local == null ? "" : file.local.path;
            if (localPath.isEmpty() || !new File(localPath).isFile()) return;
            View animation;
            if (entry.sticker.format instanceof TdApi.StickerFormatTgs) {
                NativeTgsStickerView tgs = new NativeTgsStickerView(activity, localPath);
                tgs.setPlaybackEnabled(false);
                animation = tgs;
            } else if (entry.sticker.format instanceof TdApi.StickerFormatWebm) {
                NativeWebmStickerView webm = new NativeWebmStickerView(activity, localPath);
                webm.setPlaybackEnabled(false);
                animation = webm;
            } else return;
            entry.animationView = animation;
            entry.container.addView(animation, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            updateAnimatedStickerVisibility();
        }, message -> { }));
    }

    private void showMessage(String message) {
        clearStickerGrid();
        TextView empty = label(message, MUTED, 13, false);
        empty.setGravity(Gravity.CENTER);
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = ViewGroup.LayoutParams.MATCH_PARENT;
        params.height = dp(120);
        params.columnSpec = GridLayout.spec(0, grid.getColumnCount());
        grid.addView(empty, params);
    }

    private interface ResultAction { void run(TdApi.Object result); }
    private interface ErrorAction { void run(String message); }

    private TdStickerController.Callback callback(ResultAction success, String errorText) {
        return callback(success, message -> Toast.makeText(activity,
                message == null ? errorText : message, Toast.LENGTH_LONG).show());
    }

    private TdStickerController.Callback callback(ResultAction success, ErrorAction error) {
        return new TdStickerController.Callback() {
            @Override public void onResult(TdApi.Object result) {
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && success != null) success.run(result);
                });
            }
            @Override public void onError(TdApi.Error value) {
                String message = value == null ? "Ошибка Telegram" : value.message;
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && error != null) error.run(message);
                });
            }
        };
    }

    private static TdApi.StickerSetInfo[] asSets(TdApi.Object value) {
        return value instanceof TdApi.StickerSets ? ((TdApi.StickerSets) value).sets : null;
    }
    private static TdApi.Sticker[] asStickers(TdApi.Object value) {
        return value instanceof TdApi.Stickers ? ((TdApi.Stickers) value).stickers : null;
    }
    private TextView label(String value, int color, int size, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }
    private GradientDrawable round(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }
    private int dp(float value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + .5f);
    }
}
