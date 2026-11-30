package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

/** Native Java story viewer content hosted inside the platform dialog. */
public final class NativeStoryViewerView extends LinearLayout {
    public interface Listener {
        void onDismiss();
        void onPrevious();
        void onNext();
        void onReact(String emoji);
        void onViewers();
        void onDelete();
        void onSetPrivacy(int privacyMode);
        void onTogglePostedToProfile(boolean posted);
        void onEditCaption();
        void onManageAlbums();
        void onReply(String text);
    }

    private final NativeAvatarView ownerAvatar;
    private final TextView owner;
    private final TextView ownerDate;
    private final Button close;
    private final Button mute;
    private final Button more;
    private boolean muted;
    private boolean ownStory;
    private final LinearLayout progressBars;
    private final FrameLayout mediaFrame;
    private final TextView caption;
    private final Button react;
    private final EditText reply;
    private final Button send;
    private final ProgressBar loading;
    private final ImageView image;
    private final PlayerView videoView;
    private ExoPlayer exoPlayer;
    private TgStory story;
    private int storyPosition;
    private int storyCount;
    private Listener listener;
    private String mediaKey = "";
    private String ownerAvatarPath="";
    private Bitmap bitmap;
    private View currentProgressBar;

    private static final ExecutorService STORY_IMAGE_LOADER=Executors.newFixedThreadPool(2);
    private static final Handler MAIN_HANDLER=new Handler(Looper.getMainLooper());
    private final Handler storyTouchHandler = new Handler(Looper.getMainLooper());
    private boolean storyPaused;
    private boolean hostPausedPlayback;
    private boolean videoFallbackActive;
    private android.view.VelocityTracker storyVelocityTracker;
    private boolean longPressTriggered;
    private float storyTouchStartX, storyTouchStartY;
    private boolean storyGestureMoved, storyMultiTouch;
    private final Runnable pauseStoryRunnable = () -> {
        longPressTriggered = true;
        pausePlayback();
    };

    public NativeStoryViewerView(Context context, TgStory story, String ownerAvatarPath,
                                 int storyPosition, int storyCount, boolean ownStory, Listener listener) {
        super(context);
        setOrientation(VERTICAL);
        this.ownerAvatarPath=ownerAvatarPath==null?"":ownerAvatarPath;
        this.ownStory=ownStory;
        setPadding(dp(14), dp(10), dp(14), dp(12));
        setBackgroundColor(Color.BLACK);

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ownerAvatar = new NativeAvatarView(context,ownerAvatarPath,first(story.getOwnerName()),
                story.getChatId(),36,false,false,false,Color.BLACK);
        header.addView(ownerAvatar,new LayoutParams(dp(36),dp(36)));
        LinearLayout ownerLabels=new LinearLayout(context);
        ownerLabels.setOrientation(VERTICAL);
        LayoutParams ownerLabelsParams=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
        ownerLabelsParams.leftMargin=dp(9);
        header.addView(ownerLabels,ownerLabelsParams);
        owner = new TextView(context);
        owner.setTextColor(Color.WHITE);
        owner.setTextSize(15);
        owner.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        owner.setIncludeFontPadding(false);
        owner.setSingleLine(true);
        ownerLabels.addView(owner);
        ownerDate=new TextView(context);
        ownerDate.setTextColor(0xBFFFFFFF);
        ownerDate.setTextSize(11);
        ownerDate.setIncludeFontPadding(false);
        ownerLabels.addView(ownerDate);
        ownerDate.setContentDescription("Открыть список просмотров истории");
        ownerDate.setOnClickListener(view->{
            if(this.ownStory&&this.story!=null&&this.listener!=null)this.listener.onViewers();
        });
        mute = button(context, "🔊");
        mute.setTextSize(17);
        mute.setContentDescription("Выключить звук видеоистории");
        mute.setVisibility(GONE);
        header.addView(mute);
        mute.setOnClickListener(view -> {
            muted = !muted;
            mute.setText(muted ? "🔇" : "🔊");
            mute.setContentDescription(muted ? "Включить звук видеоистории"
                    : "Выключить звук видеоистории");
            if (exoPlayer != null) exoPlayer.setVolume(muted ? 0f : 1f);
        });
        more = button(context, "⋮");
        more.setTextSize(21);
        more.setContentDescription("Действия с историей");
        more.setVisibility(ownStory ? VISIBLE : GONE);
        header.addView(more);
        more.setOnClickListener(view -> {
            android.widget.PopupMenu menu = new android.widget.PopupMenu(getContext(), more);
            menu.getMenu().add(0, 1, 0, "Изменить аудиторию");
            menu.getMenu().add(0, 2, 3, "Удалить историю");
            menu.getMenu().add(0, 5, 2, "Альбомы историй");
            if (this.story != null && this.story.canEdit()) menu.getMenu().add(0, 4, 0, "Изменить подпись");
            if (this.story != null && this.story.canTogglePostedToProfile()) {
                menu.getMenu().add(0, 3, 1, this.story.isPostedToProfile()
                        ? "Убрать из профиля" : "Сохранить в профиле");
            }
            menu.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == 1) {
                    String[] options = {"Все", "Мои контакты", "Близкие друзья"};
                    new android.app.AlertDialog.Builder(getContext(),
                            android.R.style.Theme_Material_Dialog_Alert)
                            .setTitle("Кто может видеть историю")
                            .setSingleChoiceItems(options, this.story.getPrivacyMode() < 0 ? -1
                                    : Math.min(options.length - 1, this.story.getPrivacyMode()), (dialog, which) -> {
                                dialog.dismiss();
                                if (listener != null) listener.onSetPrivacy(which);
                            })
                            .setNegativeButton("Отмена", null)
                            .show();
                } else if (item.getItemId() == 4 && listener != null) {
                    listener.onEditCaption();
                } else if (item.getItemId() == 3 && listener != null && story != null) {
                    listener.onTogglePostedToProfile(!story.isPostedToProfile());
                } else if (item.getItemId() == 5 && listener != null) {
                    listener.onManageAlbums();
                } else if (item.getItemId() == 2 && listener != null) {
                    listener.onDelete();
                }
                return true;
            });
            menu.show();
        });
        close = button(context, "×");
        close.setTextSize(26);
        close.setContentDescription("Закрыть просмотр историй");
        header.addView(close);
        close.setOnClickListener(view -> { if (this.listener != null) this.listener.onDismiss(); });

        progressBars = new LinearLayout(context);
        progressBars.setOrientation(HORIZONTAL);
        LayoutParams barsParams = new LayoutParams(LayoutParams.MATCH_PARENT, dp(3));
        barsParams.topMargin = dp(7);
        addView(progressBars, barsParams);
        LayoutParams headerParams=new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        headerParams.topMargin=dp(7);
        addView(header,headerParams);

        mediaFrame = new FrameLayout(context);
        mediaFrame.setBackgroundColor(0xFF080B10);
        mediaFrame.setClipToPadding(true);
        LayoutParams mediaParams = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
        mediaParams.topMargin = dp(8);
        mediaParams.bottomMargin = dp(4);
        addView(mediaFrame, mediaParams);
        image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mediaFrame.addView(image, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        videoView = new PlayerView(context);
        videoView.setUseController(false);
        videoView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
        videoView.setShutterBackgroundColor(Color.BLACK);
        loading = new ProgressBar(context);
        FrameLayout.LayoutParams loadingParams = new FrameLayout.LayoutParams(dp(42), dp(42), Gravity.CENTER);
        mediaFrame.addView(loading, loadingParams);

        TextView unsupported = new TextView(context);
        unsupported.setText("Этот тип истории пока не поддерживается");
        unsupported.setTextColor(Color.WHITE);
        unsupported.setTextSize(14);
        unsupported.setIncludeFontPadding(false);
        unsupported.setGravity(Gravity.CENTER);
        unsupported.setTag("unsupported");
        FrameLayout.LayoutParams unsupportedParams = new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        mediaFrame.addView(unsupported, unsupportedParams);
        unsupported.setVisibility(GONE);

        android.view.View.OnTouchListener storyTouchListener = (view, event) -> {
            int action = event.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_DOWN) {
                if(storyVelocityTracker!=null)storyVelocityTracker.recycle();
                storyVelocityTracker=android.view.VelocityTracker.obtain();
                storyVelocityTracker.addMovement(event);
                storyTouchStartX = event.getX();
                storyTouchStartY = event.getY();
                storyGestureMoved = false;
                storyMultiTouch = false;
                longPressTriggered = false;
                storyTouchHandler.removeCallbacks(pauseStoryRunnable);
                // Telegram-style hold-to-pause should not trigger on an ordinary tap.
                storyTouchHandler.postDelayed(pauseStoryRunnable, 500L);
                return true;
            }
            if(storyVelocityTracker!=null&&action!=android.view.MotionEvent.ACTION_DOWN)
                storyVelocityTracker.addMovement(event);
            if (action == android.view.MotionEvent.ACTION_POINTER_DOWN) {
                storyMultiTouch = true;
                storyTouchHandler.removeCallbacks(pauseStoryRunnable);
                return true;
            }
            if (action == android.view.MotionEvent.ACTION_MOVE) {
                float dx = event.getX() - storyTouchStartX;
                float dy = event.getY() - storyTouchStartY;
                if (Math.abs(dx) > dp(18) || Math.abs(dy) > dp(18)) {
                    storyGestureMoved = true;
                    storyTouchHandler.removeCallbacks(pauseStoryRunnable);
                }
                if (dy > dp(12) && dy > Math.abs(dx) * 1.25f) {
                    mediaFrame.setTranslationY(Math.min(dp(150),dy*.48f));
                    mediaFrame.setAlpha(Math.max(.62f,1f-dy/Math.max(1f,mediaFrame.getHeight()*1.8f)));
                } else if (Math.abs(dx) > dp(18) && Math.abs(dx) > Math.abs(dy)) {
                    // Follow the finger instead of merely applying a small visual nudge.
                    float width=Math.max(1f,mediaFrame.getWidth());
                    mediaFrame.setTranslationX(Math.max(-width*.88f,Math.min(width*.88f,dx)));
                    mediaFrame.setAlpha(Math.max(.68f,1f-Math.abs(dx)/width*.32f));
                }
                return true;
            }
            if (action == android.view.MotionEvent.ACTION_CANCEL) {
                storyTouchHandler.removeCallbacks(pauseStoryRunnable);
                if (longPressTriggered) resumePlayback();
                if(storyVelocityTracker!=null){storyVelocityTracker.recycle();storyVelocityTracker=null;}
                mediaFrame.animate().translationX(0f).translationY(0f).alpha(1f).setDuration(160L).withLayer().start();
                longPressTriggered = false;
                storyGestureMoved = false;
                storyMultiTouch = false;
                return true;
            }
            if (action == android.view.MotionEvent.ACTION_UP) {
                storyTouchHandler.removeCallbacks(pauseStoryRunnable);
                if (longPressTriggered) {
                    resumePlayback();
                    longPressTriggered = false;
                    if(storyVelocityTracker!=null){storyVelocityTracker.recycle();storyVelocityTracker=null;}
                    return true;
                }
                float velocityX=0f,velocityY=0f;
                if(storyVelocityTracker!=null){
                    storyVelocityTracker.computeCurrentVelocity(1000);
                    velocityX=storyVelocityTracker.getXVelocity();velocityY=storyVelocityTracker.getYVelocity();
                    storyVelocityTracker.recycle();storyVelocityTracker=null;
                }
                if (this.listener != null && !storyMultiTouch) {
                    float dx = event.getX() - storyTouchStartX;
                    float dy = event.getY() - storyTouchStartY;
                    boolean dismissGesture=(dy > dp(90)||(dy>dp(48)&&velocityY>=850f))
                            && Math.abs(dy) > Math.abs(dx) * 1.25f;
                    boolean pageChangeGesture=false;
                    if (dismissGesture) {
                        mediaFrame.animate().translationY(Math.max(mediaFrame.getHeight(),dp(220)))
                                .alpha(.35f).setDuration(180L)
                                .setInterpolator(new android.view.animation.PathInterpolator(.22f,.72f,.18f,1f))
                                .withLayer().withEndAction(this.listener::onDismiss).start();
                    } else if (Math.abs(dx) > dp(18) && Math.abs(dx) > Math.abs(dy)) {
                        float width=Math.max(1f,mediaFrame.getWidth());
                        boolean fling=(dx<0&&velocityX<=-850f)||(dx>0&&velocityX>=850f);
                        if(Math.abs(dx)>=width*.22f||(Math.abs(dx)>=width*.14f&&fling)){
                            pageChangeGesture=true;
                            mediaFrame.animate().translationX(dx<0?-width:width).alpha(.55f)
                                    .setDuration(125L).withLayer().withEndAction(()->{
                                        mediaFrame.setTranslationX(0f);mediaFrame.setTranslationY(0f);mediaFrame.setAlpha(1f);
                                        if(dx<0)this.listener.onNext();else this.listener.onPrevious();
                                    }).start();
                        }else{
                            mediaFrame.animate().translationX(0f).translationY(0f).alpha(1f)
                                    .setDuration(180L).setInterpolator(new android.view.animation.PathInterpolator(.22f,.72f,.18f,1f)).withLayer().start();
                        }
                    } else if (!storyGestureMoved
                            && Math.abs(dx) < dp(24) && Math.abs(dy) < dp(24)) {
                        if (event.getX() < view.getWidth() / 2f) this.listener.onPrevious();
                        else this.listener.onNext();
                    }
                    if (!dismissGesture&&!pageChangeGesture)
                        mediaFrame.animate().translationX(0f).translationY(0f).alpha(1f)
                                .setDuration(170L).withLayer().start();
                }
                storyGestureMoved = false;
                storyMultiTouch = false;
                return true;
            }
            return true;
        };
        mediaFrame.setOnTouchListener(storyTouchListener);
        videoView.setOnTouchListener(storyTouchListener);

        caption = new TextView(context);
        caption.setTextColor(Color.WHITE);
        caption.setTextSize(14);
        caption.setPadding(dp(10), dp(8), dp(10), dp(8));
        caption.setLineSpacing(dp(2), 1f);
        caption.setIncludeFontPadding(false);
        caption.setMaxLines(4);
        GradientDrawable captionBackground=new GradientDrawable();
        captionBackground.setColor(0x66000000);
        captionBackground.setCornerRadius(dp(12));
        caption.setBackground(captionBackground);
        FrameLayout.LayoutParams captionParams=new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT,Gravity.BOTTOM);
        captionParams.setMargins(dp(10),0,dp(10),dp(10));
        mediaFrame.addView(caption,captionParams);

        react = button(context, "❤️");
        react.setContentDescription("Поставить реакцию на историю");
        react.setTextSize(20);
        react.setBackground(SpecialgramUi.ripple(context,0x33FFFFFF,0xFF27313D,24f));
        react.setOnClickListener(view -> {
            android.widget.PopupMenu menu=new android.widget.PopupMenu(getContext(),react);
            String[] reactions={"❤️","👍","😂","😮","😢","🔥","🎉"};
            for(int i=0;i<reactions.length;i++)menu.getMenu().add(0,i,i,reactions[i]);
            menu.setOnMenuItemClickListener(item->{
                if(this.listener!=null)this.listener.onReact(item.getTitle().toString());
                return true;
            });
            menu.show();
        });

        LinearLayout replyRow = new LinearLayout(context);
        replyRow.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams replyParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        replyParams.topMargin = dp(5);
        addView(replyRow, replyParams);
        reply = new EditText(context);
        reply.setSingleLine(true);
        reply.setTextSize(14);
        reply.setTextColor(Color.WHITE);
        reply.setHintTextColor(0xFFB0B0B0);
        reply.setHint("Ответить на историю…");
        reply.setImeOptions(EditorInfo.IME_ACTION_SEND);
        GradientDrawable inputBackground = new GradientDrawable();
        inputBackground.setColor(Color.TRANSPARENT);
        inputBackground.setCornerRadius(dp(24));
        inputBackground.setStroke(dp(1), 0x59FFFFFF);
        reply.setBackground(inputBackground);
        reply.setMinHeight(dp(48));
        reply.setIncludeFontPadding(false);
        reply.setPadding(dp(14), dp(8), dp(14), dp(8));
        replyRow.addView(reply, new LayoutParams(0, dp(48), 1f));
        LayoutParams reactParams=new LayoutParams(dp(44),dp(48));
        reactParams.leftMargin=dp(4);
        replyRow.addView(react,reactParams);
        send = button(context, "➤");
        send.setTextSize(19);
        send.setBackground(SpecialgramUi.ripple(context, 0x44FFFFFF, 0xFF3390EC, 24f));
        send.setContentDescription("Отправить ответ на историю");
        send.setTextColor(Color.WHITE);
        replyRow.addView(send, new LayoutParams(dp(48), dp(48)));
        send.setVisibility(GONE);
        send.setOnClickListener(view -> submitReply());
        reply.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                boolean hasText=value!=null&&!value.toString().trim().isEmpty();
                send.setEnabled(hasText);
                send.setVisibility(hasText?VISIBLE:GONE);
                react.setVisibility(hasText?GONE:VISIBLE);
                send.setAlpha(hasText?1f:0.48f);
            }
            @Override public void afterTextChanged(android.text.Editable value) { }
        });
        reply.setOnEditorActionListener((textView, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                submitReply();
                return true;
            }
            return false;
        });
        update(story,ownerAvatarPath,storyPosition,storyCount,ownStory,listener);
    }

    public void update(TgStory value,String avatarPath,int positionValue,int countValue,
                       boolean ownStory,Listener listener) {
        ownerAvatarPath=avatarPath==null?"":avatarPath;
        this.ownStory=ownStory;
        more.setVisibility(ownStory ? VISIBLE : GONE);
        boolean newStory = story == null || story.getChatId() != value.getChatId()
                || story.getStoryId() != value.getStoryId();
        int nextCount = Math.max(1, countValue);
        boolean progressChanged = newStory || storyPosition != positionValue || storyCount != nextCount;
        this.story = value;
        this.storyPosition = positionValue;
        this.storyCount = nextCount;
        this.listener = listener;
        if (newStory) {
            // A story can change while the previous swipe animation or long-press is
            // still settling. Never let that gesture transform the next story.
            storyTouchHandler.removeCallbacks(pauseStoryRunnable);
            if (storyVelocityTracker != null) {
                storyVelocityTracker.recycle();
                storyVelocityTracker = null;
            }
            longPressTriggered = false;
            storyGestureMoved = false;
            storyMultiTouch = false;
            mediaFrame.animate().cancel();
            mediaFrame.setTranslationX(0f);
            mediaFrame.setTranslationY(0f);
            mediaFrame.setAlpha(1f);
            reply.setText("");
        }
        owner.setText(value.getOwnerName());
        ownerAvatar.update(ownerAvatarPath,first(value.getOwnerName()),value.getChatId(),36,false,false,false,Color.BLACK);
        String dateLabel=formatStoryDate(value.getDate());
        if(ownStory&&value.getViewCount()>0)
            dateLabel+="  ·  👁 "+value.getViewCount();
        ownerDate.setText(dateLabel);
        caption.setText(value.getCaption());
        caption.setVisibility(value.getCaption().isEmpty() ? GONE : VISIBLE);
        if (progressChanged) updateProgressBars();
        String nextMediaKey=value.getChatId()+":"+value.getStoryId()+":"+value.getPath()+":"+value.isVideo();
        boolean sameMedia=nextMediaKey.equals(mediaKey);
        updateMedia(value);
        if (sameMedia && progressChanged && !value.getPath().isEmpty()
                && !"unsupported".equals(value.getPath())) {
            if (value.isVideo()) {
                long remaining=5000L;
                try {
                    if (exoPlayer != null && exoPlayer.getDuration() > 0L)
                        remaining=Math.max(250L,exoPlayer.getDuration()-exoPlayer.getCurrentPosition());
                } catch (RuntimeException ignored) { }
                startProgress(remaining,false);
            } else {
                startProgress(5000L,true);
            }
        }
        boolean hasReplyText=!reply.getText().toString().trim().isEmpty();
        send.setEnabled(hasReplyText);
        send.setVisibility(hasReplyText?VISIBLE:GONE);
        react.setVisibility(hasReplyText?GONE:VISIBLE);
        send.setAlpha(hasReplyText?1f:0.48f);
        reply.setOnEditorActionListener((textView, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                submitReply();
                return true;
            }
            return false;
        });
    }

    private void updateProgressBars() {
        if (currentProgressBar != null) {
            currentProgressBar.animate().cancel();
            currentProgressBar = null;
        }
        progressBars.removeAllViews();
        int count = Math.max(1, storyCount);
        for (int i = 0; i < count; i++) {
            View bar = new View(getContext());
            GradientDrawable progressShape=new GradientDrawable();
            progressShape.setColor(i<storyPosition?Color.WHITE:0x38FFFFFF);
            progressShape.setCornerRadius(dp(3));
            bar.setBackground(progressShape);
            LayoutParams params = new LayoutParams(0, dp(3), 1f);
            if (i > 0) params.leftMargin = dp(3);
            progressBars.addView(bar, params);
            if (i == storyPosition - 1) currentProgressBar = bar;
        }
        if (currentProgressBar != null) {
            currentProgressBar.setPivotX(0f);
            currentProgressBar.setScaleX(0f);
        }
    }

    private void startProgress(long duration, boolean advanceWhenComplete) {
        if (currentProgressBar == null || storyPaused) return;
        View active = currentProgressBar;
        active.animate().cancel();
        active.setPivotX(0f);
        float remaining = Math.max(0f, 1f - active.getScaleX());
        active.post(() -> {
            if (active != currentProgressBar || listener == null || storyPaused) return;
            active.animate().scaleX(1f).setDuration(Math.max(250L, (long)(duration * remaining)))
                    .setInterpolator(new android.view.animation.LinearInterpolator()).withLayer()
                    .withEndAction(() -> {
                        if (advanceWhenComplete && active == currentProgressBar && listener != null)
                            listener.onNext();
                    }).start();
        });
    }

    private void updateMedia(TgStory value) {
        String key = value.getChatId() + ":" + value.getStoryId() + ":" + value.getPath() + ":" + value.isVideo();
        if (key.equals(mediaKey)) return;
        mediaKey = key;
        videoFallbackActive=false;
        storyTouchHandler.removeCallbacks(pauseStoryRunnable);
        // Keep playback paused when the host (for example, the app lifecycle) is paused.
        storyPaused = hostPausedPlayback;
        stopVideo();
        image.setVisibility(GONE);
        loading.setVisibility(GONE);
        View unsupported = mediaFrame.findViewWithTag("unsupported");
        if (unsupported != null) unsupported.setVisibility(GONE);
        image.setImageDrawable(null);
        if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        bitmap = null;
        mute.setVisibility(GONE);
        if (value.getPath().isEmpty()) {
            loading.setVisibility(VISIBLE);
        } else if ("unsupported".equals(value.getPath())) {
            videoFallbackActive=value.isVideo();
            if (unsupported != null) unsupported.setVisibility(VISIBLE);
            startProgress(5000L, true);
        } else if (value.isVideo()) {
            mute.setVisibility(VISIBLE);
            releaseVideo();
            final String requestedKey=key;
            final ExoPlayer player=new ExoPlayer.Builder(getContext()).build();
            exoPlayer=player;
            player.setVolume(muted ? 0f : 1f);
            videoView.setPlayer(player);
            player.addListener(new Player.Listener() {
                private boolean advanced;
                private boolean isCurrentPlayer(){
                    return exoPlayer==player&&requestedKey.equals(mediaKey);
                }
                @Override public void onPlaybackStateChanged(int playbackState) {
                    if(!isCurrentPlayer())return;
                    if (playbackState == Player.STATE_READY) {
                        videoFallbackActive=false;
                        loading.setVisibility(GONE);
                        startProgress(Math.max(1000L, player.getDuration()), false);
                        if (!storyPaused && !hostPausedPlayback) player.play();
                        else player.pause();
                    } else if (playbackState == Player.STATE_ENDED) {
                        if (!advanced && !storyPaused && !hostPausedPlayback && listener != null) {
                            advanced=true;
                            listener.onNext();
                        }
                    }
                }
                @Override public void onPlayerError(PlaybackException error) {
                    if(!isCurrentPlayer())return;
                    videoFallbackActive=true;
                    loading.setVisibility(GONE);
                    View fallback = mediaFrame.findViewWithTag("unsupported");
                    if (fallback != null) fallback.setVisibility(VISIBLE);
                    startProgress(5000L, true);
                }
            });
            player.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(
                    new java.io.File(value.getPath()))));
            player.prepare();
            player.setPlayWhenReady(!storyPaused);
            loading.setVisibility(VISIBLE);
            videoView.setVisibility(VISIBLE);
            mediaFrame.addView(videoView, 0, new FrameLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        } else {
            mute.setVisibility(GONE);
            loading.setVisibility(VISIBLE);
            final String requestedKey=key;
            final String path=value.getPath();
            final int targetWidth=Math.max(1,getResources().getDisplayMetrics().widthPixels);
            final int targetHeight=Math.max(1,getResources().getDisplayMetrics().heightPixels);
            STORY_IMAGE_LOADER.execute(()->{
                Bitmap decoded=null;
                try {
                    BitmapFactory.Options bounds=new BitmapFactory.Options();
                    bounds.inJustDecodeBounds=true;
                    BitmapFactory.decodeFile(path,bounds);
                    if(bounds.outWidth>0&&bounds.outHeight>0){
                        int sample=1;
                        while(bounds.outWidth/(sample*2)>=targetWidth
                                ||bounds.outHeight/(sample*2)>=targetHeight){
                            if(sample>=(1<<29))break;
                            sample*=2;
                        }
                        while(sample>0){
                            BitmapFactory.Options options=new BitmapFactory.Options();
                            options.inSampleSize=sample;
                            try{
                                decoded=BitmapFactory.decodeFile(path,options);
                                break;
                            }catch(OutOfMemoryError exhausted){
                                if(sample>=(1<<29))break;
                                sample*=2;
                            }
                        }
                    }
                }catch(RuntimeException|OutOfMemoryError ignored){decoded=null;}
                final Bitmap result=decoded;
                MAIN_HANDLER.post(()->{
                    if(requestedKey.equals(mediaKey)){
                        loading.setVisibility(GONE);
                        if(result!=null&&!result.isRecycled()){
                            bitmap=result;
                            image.setImageBitmap(result);
                            image.setVisibility(VISIBLE);
                            startProgress(5000L,true);
                        }else{
                            View fallback=mediaFrame.findViewWithTag("unsupported");
                            if(fallback!=null)fallback.setVisibility(VISIBLE);
                            startProgress(5000L,true);
                        }
                    }else if(result!=null&&!result.isRecycled())result.recycle();
                });
            });
        }
        mediaFrame.animate().cancel();
        mediaFrame.setAlpha(0f);
        mediaFrame.animate().alpha(1f).setDuration(180L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f)).withLayer().start();
    }

    private void submitReply() {
        String value = reply.getText().toString().trim();
        if (value.isEmpty() || listener == null) return;
        listener.onReply(value);
        reply.setText("");
    }

    public void onHostPause() {
        // Host lifecycle pause is independent from a finger-held story pause.
        hostPausedPlayback = true;
        pausePlayback();
    }

    public void onHostResume() {
        if (!hostPausedPlayback) return;
        hostPausedPlayback = false;
        // Do not resume a story while the user is still holding the screen.
        if (!longPressTriggered) resumePlayback();
    }

    private void pausePlayback() {
        if (storyPaused) return;
        storyPaused = true;
        if (currentProgressBar != null) currentProgressBar.animate().cancel();
        try {
            if (exoPlayer != null) exoPlayer.pause();
        } catch (RuntimeException ignored) { }
    }

    private void resumePlayback() {
        // A touch release/cancel must not resume media while the host is backgrounded.
        if (hostPausedPlayback || !storyPaused) return;
        storyPaused = false;
        try {
            if (story != null && story.isVideo() && exoPlayer != null)
                exoPlayer.play();
        } catch (RuntimeException ignored) { }
        if (currentProgressBar != null) {
            long fullDuration = 5000L;
            if (story != null && story.isVideo()) {
                try {
                    if (exoPlayer != null && exoPlayer.getDuration() > 0L)
                        fullDuration = Math.max(1000L, exoPlayer.getDuration());
                } catch (RuntimeException ignored) { }
            }
            startProgress(fullDuration, videoFallbackActive || !story.isVideo());
        }
    }

    private void stopVideo() {
        releaseVideo();
        videoView.setVisibility(GONE);
        mediaFrame.removeView(videoView);
    }

    private void releaseVideo() {
        if (exoPlayer != null) {
            try {
                exoPlayer.stop();
                exoPlayer.clearMediaItems();
                exoPlayer.release();
            } catch (RuntimeException ignored) { }
            exoPlayer = null;
        }
        videoView.setPlayer(null);
    }

    private final class StorySendButton extends Button {
        private final Paint planePaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path planePath=new Path();
        StorySendButton(Context context){super(context);}
        @Override protected void onDraw(Canvas canvas){
            float cx=getWidth()/2f,cy=getHeight()/2f,d=getResources().getDisplayMetrics().density;
            planePaint.setColor(getCurrentTextColor());
            planePaint.setStyle(Paint.Style.FILL);
            planePath.reset();
            planePath.moveTo(cx-9*d,cy-1*d);
            planePath.lineTo(cx+9*d,cy-8*d);
            planePath.cubicTo(cx+10*d,cy-8.5f*d,cx+10.5f*d,cy-8*d,cx+10*d,cy-6.5f*d);
            planePath.lineTo(cx+3*d,cy+9*d);
            planePath.cubicTo(cx+2.5f*d,cy+10*d,cx+1.5f*d,cy+9.5f*d,cx+1*d,cy+8*d);
            planePath.lineTo(cx-1*d,cy+2*d);
            planePath.lineTo(cx-6*d,cy+2*d);
            planePath.cubicTo(cx-9*d,cy+2*d,cx-10*d,cy+0.5f*d,cx-9*d,cy-1*d);
            planePath.close();
            canvas.drawPath(planePath,planePaint);
            planePaint.setStyle(Paint.Style.STROKE);
            planePaint.setStrokeWidth(1.35f*d);
            planePaint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(cx-1*d,cy+2*d,cx+5*d,cy-4*d,planePaint);
        }
    }

    private Button button(Context context, String text) {
        Button button = "➤".equals(text)?new StorySendButton(context):new Button(context);
        button.setText("➤".equals(text)?"":text);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setTextSize("❤️".equals(text) ? 18 : 22);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setGravity(Gravity.CENTER);
        button.setIncludeFontPadding(false);
        button.setMinWidth(dp(46));
        button.setMinHeight(dp(46));
        button.setPadding(dp(10), dp(8), dp(10), dp(8));
        button.setBackground(SpecialgramUi.ripple(context, 0x44FFFFFF,
                "➤".equals(text) ? 0xFF267FCF : 0xFF263442, 24f));
        if ("➤".equals(text)) button.setTextColor(Color.WHITE);
        button.setElevation(dp(1));
        SpecialgramUi.ensureTouchTarget(button, 48);
        return button;
    }

    private String first(String value){
        return value==null||value.trim().isEmpty()?"?":value.trim().substring(0,1).toUpperCase(java.util.Locale.ROOT);
    }

    private String formatStoryDate(int timestamp){
        if(timestamp<=0)return "";
        long seconds=Math.max(0L,System.currentTimeMillis()/1000L-timestamp);
        if(seconds<60)return "только что";
        if(seconds<3600)return (seconds/60)+" мин. назад";
        if(seconds<86400)return (seconds/3600)+" ч. назад";
        if(seconds<604800)return (seconds/86400)+" дн. назад";
        return new java.text.SimpleDateFormat("d MMM",new java.util.Locale("ru")).format(
                new java.util.Date(timestamp*1000L));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (story != null) updateMedia(story);
    }

    @Override protected void onDetachedFromWindow() {
        stopVideo();
        if(storyVelocityTracker!=null){storyVelocityTracker.recycle();storyVelocityTracker=null;}
        longPressTriggered=false;storyPaused=false;
        mediaFrame.animate().cancel();mediaFrame.setTranslationX(0f);mediaFrame.setTranslationY(0f);mediaFrame.setAlpha(1f);
        image.setImageDrawable(null);
        if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        bitmap = null;
        if (currentProgressBar != null) currentProgressBar.animate().cancel();
        storyTouchHandler.removeCallbacks(pauseStoryRunnable);
        currentProgressBar = null;
        mediaKey = "";
        super.onDetachedFromWindow();
    }
}
