package com.dikster.specialgram;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.graphics.drawable.ColorDrawable;
import android.text.InputFilter;
import android.widget.EditText;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.Locale;

/** Telegram-cloud story album manager. All mutations are sent to TDLib. */
public final class NativeStoryAlbumsDialog {
    private final Context context;
    private final TdLibClient td;
    private final TgStory currentStory;
    private final int panelColor, textColor, mutedColor, accentColor;
    private final Runnable onChanged;
    private final Handler main = new Handler(Looper.getMainLooper());
    private List<TgStoryAlbum> albums = new ArrayList<>();
    private final Set<Integer> locallyAdded = new HashSet<>();
    private final Set<Integer> locallyRemoved = new HashSet<>();
    private NativeStoryViewerDialogHost albumViewer;
    private List<TgStory> albumPlaybackStories = new ArrayList<>();
    private TgStoryAlbum playingAlbum;
    private int albumPlaybackIndex;

    private NativeStoryAlbumsDialog(Context context, TdLibClient td, TgStory story,
                                    int panelColor, int textColor, int mutedColor,
                                    int accentColor, Runnable onChanged) {
        this.context = context;
        this.td = td;
        this.currentStory = story;
        this.panelColor = panelColor;
        this.textColor = textColor;
        this.mutedColor = mutedColor;
        this.accentColor = accentColor;
        this.onChanged = onChanged;
    }

    public static void show(Context context, TdLibClient td, TgStory story,
                            int panelColor, int textColor, int mutedColor,
                            int accentColor, Runnable onChanged) {
        if (context == null || td == null) return;
        new NativeStoryAlbumsDialog(context, td, story, panelColor, textColor,
                mutedColor, accentColor, onChanged).loadAlbums(true);
    }

    private void loadAlbums(boolean showAfterLoad) {
        td.loadMyStoryAlbums(new TdLibClient.StoryAlbumsCallback() {
            @Override public void onResult(List<TgStoryAlbum> values) {
                main.post(() -> {
                    if (!alive()) return;
                    albums = values == null ? new ArrayList<>() : new ArrayList<>(values);
                    if (showAfterLoad) showAlbums();
                });
            }
            @Override public void onError(String message) {
                main.post(() -> {
                    if (!alive()) return;
                    toast(message);
                    if (showAfterLoad) showAlbums();
                });
            }
        });
    }

    private void showAlbums() {
        String[] labels = new String[albums.size()];
        for (int i = 0; i < albums.size(); i++) {
            TgStoryAlbum album = albums.get(i);
            labels[i] = "▣  " + album.getName();
        }
        AlertDialog dialog = builder().setTitle("Альбомы историй")
                .setItems(labels, (d, which) -> {
                    if (which >= 0 && which < albums.size()) showAlbumActions(albums.get(which));
                })
                .setNeutralButton("＋ Создать альбом", (d, which) -> createAlbumPrompt())
                .setNegativeButton("Закрыть", null).create();
        dialog.show();
        style(dialog);
        if (albums.isEmpty()) toast("Пока нет альбомов историй");
    }

    private void showAlbumActions(TgStoryAlbum album) {
        boolean containsCurrent = isCurrentInAlbum(album.getId());
        boolean canAddCurrent = currentStory != null && currentStory.canBeAddedToAlbum() && !containsCurrent;
        List<String> options = new ArrayList<>();
        List<Integer> actions = new ArrayList<>();
        options.add("Смотреть альбом"); actions.add(7);
        options.add("Управлять историями"); actions.add(0);
        if (canAddCurrent) { options.add("Добавить текущую историю"); actions.add(1); }
        if (containsCurrent) { options.add("Убрать текущую историю"); actions.add(2); }
        options.add("Переименовать"); actions.add(3);
        options.add("Удалить альбом"); actions.add(4);
        int index = albums.indexOf(album);
        if (index > 0) { options.add("Переместить выше"); actions.add(5); }
        if (index >= 0 && index < albums.size() - 1) { options.add("Переместить ниже"); actions.add(6); }
        AlertDialog dialog = builder().setTitle(album.getName())
                .setItems(options.toArray(new String[0]), (d, which) -> {
                    if (which < 0 || which >= actions.size()) return;
                    switch (actions.get(which)) {
                        case 0: openAlbum(album); break;
                        case 1: changeStory(album, true); break;
                        case 2: changeStory(album, false); break;
                        case 3: renameAlbumPrompt(album); break;
                        case 4: confirmDeleteAlbum(album); break;
                        case 5: moveAlbum(album, -1); break;
                        case 6: moveAlbum(album, 1); break;
                        case 7: openAlbumForPlayback(album); break;
                    }
                }).setNegativeButton("Назад", (d, w) -> showAlbums()).create();
        dialog.show();
        style(dialog);
    }

    private void createAlbumPrompt() {
        EditText input = edit("Название альбома");
        AlertDialog dialog = builder().setTitle("Новый альбом")
                .setView(input)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Создать", (d, w) -> {
                    String name = input.getText().toString().trim();
                    int[] ids = currentStory != null && currentStory.canBeAddedToAlbum()
                            ? new int[]{currentStory.getStoryId()} : new int[0];
                    td.createStoryAlbumWithResult(name, ids, new TdLibClient.StoryAlbumCreatedCallback() {
                        @Override public void onCreated(TgStoryAlbum album) {
                            main.post(() -> {
                                if (!alive()) return;
                                if (currentStory != null && ids.length > 0 && album != null)
                                    locallyAdded.add(album.getId());
                                toast("Альбом создан");
                                if (onChanged != null) onChanged.run();
                                loadAlbums(true);
                            });
                        }
                        @Override public void onError(String message) {
                            main.post(() -> { if (alive()) toast(message); });
                        }
                    });
                }).create();
        dialog.show();
        style(dialog);
    }

    private void renameAlbumPrompt(TgStoryAlbum album) {
        EditText input = edit("Название альбома");
        input.setText(album.getName());
        input.setSelection(input.length());
        AlertDialog dialog = builder().setTitle("Переименовать альбом")
                .setView(input)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Сохранить", (d, w) -> td.renameStoryAlbum(
                        album.getId(), input.getText().toString(), actionCallback("Название изменено")))
                .create();
        dialog.show();
        style(dialog);
    }

    private void confirmDeleteAlbum(TgStoryAlbum album) {
        AlertDialog dialog = builder().setTitle("Удалить альбом?")
                .setMessage("Истории не удалятся из Telegram — будет удалена только их группировка.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Удалить", (d, w) ->
                        td.deleteStoryAlbum(album.getId(), actionCallback("Альбом удалён")))
                .create();
        dialog.show();
        style(dialog);
    }

    private void changeStory(TgStoryAlbum album, boolean add) {
        if (currentStory == null) return;
        int[] ids = {currentStory.getStoryId()};
        TdLibClient.StoryAlbumActionCallback callback = new TdLibClient.StoryAlbumActionCallback() {
            @Override public void onComplete() {
                main.post(() -> {
                    if (!alive()) return;
                    if (add) { locallyAdded.add(album.getId()); locallyRemoved.remove(album.getId()); }
                    else { locallyRemoved.add(album.getId()); locallyAdded.remove(album.getId()); }
                    toast(add ? "История добавлена в альбом" : "История убрана из альбома");
                    if (onChanged != null) onChanged.run();
                    loadAlbums(true);
                });
            }
            @Override public void onError(String message) { actionCallback("").onError(message); }
        };
        if (add) td.addStoriesToAlbum(album.getId(), ids, callback);
        else td.removeStoriesFromAlbum(album.getId(), ids, callback);
    }

    private void openAlbum(TgStoryAlbum album) {
        td.loadStoryAlbumStories(album.getId(), new TdLibClient.StoryAlbumStoriesCallback() {
            @Override public void onResult(List<TgStory> stories) {
                main.post(() -> {
                    if (!alive()) return;
                    showAlbumStories(album, stories == null ? new ArrayList<>() : stories);
                });
            }
            @Override public void onError(String message) {
                main.post(() -> { if (alive()) toast(message); });
            }
        });
    }

    private void openAlbumForPlayback(TgStoryAlbum album) {
        td.loadStoryAlbumStories(album.getId(), new TdLibClient.StoryAlbumStoriesCallback() {
            @Override public void onResult(List<TgStory> stories) {
                main.post(() -> {
                    if (!alive()) return;
                    List<TgStory> values = stories == null ? new ArrayList<>() : new ArrayList<>(stories);
                    if (values.isEmpty()) {
                        toast("В этом альбоме пока нет историй");
                        return;
                    }
                    playAlbum(album, values, 0);
                });
            }
            @Override public void onError(String message) {
                main.post(() -> { if (alive()) toast(message); });
            }
        });
    }

    private void playAlbum(TgStoryAlbum album, List<TgStory> stories, int startIndex) {
        if (!alive() || stories == null || stories.isEmpty()) return;
        if (albumViewer != null) {
            albumViewer.dismiss();
            albumViewer = null;
        }
        playingAlbum = album;
        albumPlaybackStories = new ArrayList<>(stories);
        albumPlaybackIndex = Math.max(0, Math.min(startIndex, albumPlaybackStories.size() - 1));
        showAlbumPlaybackStory();
    }

    private void showAlbumPlaybackStory() {
        if (!alive() || albumPlaybackStories.isEmpty()) return;
        TgStory story = albumPlaybackStories.get(albumPlaybackIndex);
        int position = albumPlaybackIndex + 1;
        if (albumViewer == null) {
            albumViewer = new NativeStoryViewerDialogHost(context, story, albumOwnerAvatarPath(),
                    position, albumPlaybackStories.size(), false, albumPlaybackListener());
        } else {
            albumViewer.update(story, albumOwnerAvatarPath(), position, albumPlaybackStories.size(),
                    false, albumPlaybackListener());
        }
    }

    private String albumOwnerAvatarPath() {
        TgAccount account = td.getAccount().getValue();
        return account == null ? "" : account.getAvatarPath();
    }

    private NativeStoryViewerDialogHost.Listener albumPlaybackListener() {
        return new NativeStoryViewerDialogHost.Listener() {
            @Override public void onDismiss() {
                albumViewer = null;
                if (alive() && playingAlbum != null)
                    showAlbumStories(playingAlbum, new ArrayList<>(albumPlaybackStories));
                playingAlbum = null;
                albumPlaybackStories.clear();
            }
            @Override public void onPrevious() {
                if (albumPlaybackIndex > 0) {
                    albumPlaybackIndex--;
                    showAlbumPlaybackStory();
                }
            }
            @Override public void onNext() {
                if (albumPlaybackIndex + 1 < albumPlaybackStories.size()) {
                    albumPlaybackIndex++;
                    showAlbumPlaybackStory();
                } else if (albumViewer != null) {
                    albumViewer.dismiss();
                }
            }
            @Override public void onReact(String emoji) {
                TgStory story = currentPlaybackStory();
                if (story != null) td.reactToStory(story.getChatId(), story.getStoryId(), emoji);
            }
            @Override public void onReply(String text) {
                TgStory story = currentPlaybackStory();
                if (story != null) td.replyToStory(story.getChatId(), story.getStoryId(), text);
            }
            @Override public void onViewers() { }
            @Override public void onDelete() { }
            @Override public void onSetPrivacy(int privacyMode) { }
            @Override public void onTogglePostedToProfile(boolean posted) { }
            @Override public void onEditCaption() { }
            @Override public void onManageAlbums() { }
        };
    }

    private TgStory currentPlaybackStory() {
        return albumPlaybackIndex >= 0 && albumPlaybackIndex < albumPlaybackStories.size()
                ? albumPlaybackStories.get(albumPlaybackIndex) : null;
    }

    private void showAlbumStories(TgStoryAlbum album, List<TgStory> stories) {
        String[] labels = new String[stories.size()];
        for (int i = 0; i < stories.size(); i++) {
            TgStory story = stories.get(i);
            String caption = story.getCaption().trim();
            if (caption.isEmpty()) caption = story.isVideo() ? "Видеоистория" : "Фотография";
            String date = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
                    .format(new Date(story.getDate() * 1000L));
            labels[i] = (story.isVideo() ? "▶  " : "▧  ") + caption + "  ·  " + date;
        }
        AlertDialog dialog = builder().setTitle(album.getName() + " · " + stories.size())
                .setItems(labels, (d, which) -> {
                    if (which >= 0 && which < stories.size())
                        showStoryActions(album, stories, which);
                })
                .setNegativeButton("Назад", (d, w) -> showAlbumActions(album)).create();
        dialog.show();
        style(dialog);
        if (stories.isEmpty()) toast("В этом альбоме пока нет историй");
    }

    private void showStoryActions(TgStoryAlbum album, List<TgStory> stories, int selectedIndex) {
        TgStory selected = stories.get(selectedIndex);
        AlertDialog dialog = builder().setTitle(selected.getCaption().isEmpty()
                        ? "История" : selected.getCaption())
                .setItems(new String[]{"Открыть просмотр отсюда", "Убрать из альбома", "Переместить в начало"}, (d, which) -> {
                    if (which == 0) {
                        playAlbum(album, stories, selectedIndex);
                    } else if (which == 1) {
                        TdLibClient.StoryAlbumActionCallback callback = new TdLibClient.StoryAlbumActionCallback() {
                            @Override public void onComplete() {
                                main.post(() -> {
                                    if (!alive()) return;
                                    if (currentStory != null && currentStory.getStoryId() == selected.getStoryId()) {
                                        locallyRemoved.add(album.getId());
                                        locallyAdded.remove(album.getId());
                                    }
                                    toast("История убрана");
                                    if (onChanged != null) onChanged.run();
                                    loadAlbums(true);
                                });
                            }
                            @Override public void onError(String message) { actionCallback("").onError(message); }
                        };
                        td.removeStoriesFromAlbum(album.getId(), new int[]{selected.getStoryId()}, callback);
                    } else if (which == 2) {
                        int[] order = new int[stories.size()];
                        order[0] = selected.getStoryId();
                        int out = 1;
                        for (int i = 0; i < stories.size(); i++)
                            if (i != selectedIndex) order[out++] = stories.get(i).getStoryId();
                        td.reorderStoryAlbumStories(album.getId(), order,
                                actionCallback("Порядок историй изменён"));
                    }
                }).setNegativeButton("Назад", (d, w) -> showAlbumStories(album, stories)).create();
        dialog.show();
        style(dialog);
    }

    private void moveAlbum(TgStoryAlbum album, int direction) {
        int index = albums.indexOf(album);
        int target = index + direction;
        if (index < 0 || target < 0 || target >= albums.size()) return;
        List<TgStoryAlbum> reordered = new ArrayList<>(albums);
        TgStoryAlbum swap = reordered.get(index);
        reordered.set(index, reordered.get(target));
        reordered.set(target, swap);
        int[] ids = new int[reordered.size()];
        for (int i = 0; i < reordered.size(); i++) ids[i] = reordered.get(i).getId();
        td.reorderStoryAlbums(ids, actionCallback("Порядок альбомов изменён"));
    }

    private TdLibClient.StoryAlbumActionCallback actionCallback(String success) {
        return new TdLibClient.StoryAlbumActionCallback() {
            @Override public void onComplete() {
                main.post(() -> {
                    if (!alive()) return;
                    toast(success);
                    if (onChanged != null) onChanged.run();
                    loadAlbums(true);
                });
            }
            @Override public void onError(String message) {
                main.post(() -> { if (alive()) toast(message); });
            }
        };
    }

    private EditText edit(String hint) {
        EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setHint(hint);
        input.setTextColor(textColor);
        input.setHintTextColor(mutedColor);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        input.setPadding(dp(18), dp(10), dp(18), dp(10));
        return input;
    }

    private AlertDialog.Builder builder() {
        return new AlertDialog.Builder(context, android.R.style.Theme_Material_Dialog_Alert);
    }

    private void style(AlertDialog dialog) {
        if (dialog.getWindow() != null)
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(panelColor));
        if (dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(accentColor);
        if (dialog.getButton(AlertDialog.BUTTON_NEGATIVE) != null)
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(mutedColor);
        if (dialog.getButton(AlertDialog.BUTTON_NEUTRAL) != null)
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(accentColor);
        if (dialog.getListView() != null) {
            dialog.getListView().setDividerHeight(dp(1));
            dialog.getListView().setBackgroundColor(panelColor);
        }
        if (dialog.getWindow() != null)
            com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(
                    dialog.getWindow().getDecorView());
    }

    private boolean isCurrentInAlbum(int albumId) {
        if (locallyAdded.contains(albumId)) return true;
        if (locallyRemoved.contains(albumId)) return false;
        return currentStory != null && currentStory.isInAlbum(albumId);
    }

    private boolean alive() {
        return !(context instanceof Activity)
                || (!((Activity) context).isFinishing() && !((Activity) context).isDestroyed());
    }

    private void toast(String message) {
        if (message != null && !message.trim().isEmpty())
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
