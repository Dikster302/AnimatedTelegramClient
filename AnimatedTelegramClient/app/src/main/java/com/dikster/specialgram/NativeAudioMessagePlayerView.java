package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.media.MediaPlayer;
import android.view.Gravity;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Native Java audio player used inside message bubbles. */
public final class NativeAudioMessagePlayerView extends LinearLayout {
    private final TextView playButton;
    private final TextView titleView;
    private final TextView detailView;
    private final WaveformView waveformView;
    private GestureDetector waveformGestureDetector;
    private String path = "";
    private String title = "";
    private int duration;
    private int textColor = Color.WHITE;
    private int mutedColor = Color.LTGRAY;
    private int accentColor = Color.CYAN;
    private MediaPlayer player;
    private boolean prepared;
    private boolean playing;
    private boolean pendingPlay;
    private boolean failed;
    private byte[] waveformData=new byte[0];
    private int lastProgressSecond=-1;
    private final boolean voiceNote;

    public NativeAudioMessagePlayerView(Context context, String path, String title, int duration,
                                         int textColor, int mutedColor, int accentColor) {
        this(context,path,title,duration,textColor,mutedColor,accentColor,null);
    }

    public NativeAudioMessagePlayerView(Context context, String path, String title, int duration,
                                         int textColor, int mutedColor, int accentColor, byte[] waveform) {
        this(context,path,title,duration,textColor,mutedColor,accentColor,waveform,false);
    }

    public NativeAudioMessagePlayerView(Context context, String path, String title, int duration,
                                         int textColor, int mutedColor, int accentColor,
                                         byte[] waveform, boolean voiceNote) {
        super(context);
        this.voiceNote=voiceNote;
        waveformData=waveform==null?new byte[0]:waveform.clone();
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumWidth(dp(voiceNote?176:210));
        setPadding(0, dp(voiceNote?1:3), 0, dp(voiceNote?1:3));

        playButton = new TextView(context);
        playButton.setTextSize(voiceNote?20:22);
        playButton.setGravity(Gravity.CENTER);
        playButton.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        playButton.setIncludeFontPadding(false);
        playButton.setMinWidth(dp(voiceNote?42:48));
        playButton.setMinHeight(dp(voiceNote?42:48));
        playButton.setContentDescription("Воспроизвести аудио");
        playButton.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,Color.TRANSPARENT,24f));
        playButton.setFocusable(true);
        addView(playButton, new LayoutParams(dp(voiceNote?42:48), dp(voiceNote?42:48)));

        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(VERTICAL);
        LayoutParams labelsParams = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        labelsParams.leftMargin = dp(voiceNote?5:6);
        addView(labels, labelsParams);

        titleView = new TextView(context);
        titleView.setTextSize(13);
        titleView.setIncludeFontPadding(false);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (voiceNote) titleView.setVisibility(GONE);
        else labels.addView(titleView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        waveformView=new WaveformView(context);
        LayoutParams waveformParams=new LayoutParams(LayoutParams.MATCH_PARENT,dp(voiceNote?22:25));
        waveformParams.topMargin=dp(3);
        labels.addView(waveformView,waveformParams);
        waveformView.setContentDescription("Шкала воспроизведения аудио");

        detailView = new TextView(context);
        detailView.setTextSize(11);
        detailView.setIncludeFontPadding(false);
        LayoutParams detailParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        detailParams.topMargin = dp(voiceNote?1:2);
        labels.addView(detailView, detailParams);
        waveformGestureDetector=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            @Override public void onLongPress(MotionEvent event){waveformView.performLongClick();}
        });
        waveformView.setOnTouchListener((view,event)->{
            if(waveformGestureDetector!=null&&waveformGestureDetector.onTouchEvent(event))return true;
            if(!prepared||player==null||view.getWidth()<=0)return false;
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN
                    ||event.getActionMasked()==MotionEvent.ACTION_MOVE
                    ||event.getActionMasked()==MotionEvent.ACTION_UP){
                float fraction=Math.max(0f,Math.min(1f,event.getX()/view.getWidth()));
                try{
                    int target=(int)(player.getDuration()*fraction);
                    player.seekTo(target);
                    waveformView.setProgress(fraction);
                    if(playing)scheduleProgress();
                    detailView.setText(MediaPreparation.formatDuration(target/1000)+" / "
                            +MediaPreparation.formatDuration(playbackDurationSeconds()));
                }catch(IllegalStateException ignored){}
                return true;
            }
            return true;
        });

        playButton.setOnClickListener(view -> togglePlayback());
        update(path, title, duration, textColor, mutedColor, accentColor);
    }


    /**
     * Voice bubbles grow with recording duration, while staying inside the
     * normal message column. Short notes keep a compact minimum width.
     */
    public int getPreferredBubbleWidthDp() {
        if (!voiceNote) return 210;
        float density = getResources().getDisplayMetrics().density;
        int screenWidthDp = Math.round(getResources().getDisplayMetrics().widthPixels / density);
        int maxWidthDp = Math.max(176, Math.min(360, Math.round(screenWidthDp * .78f)));
        int durationWidthDp = 176 + (int) Math.ceil(Math.min(240, duration) * .60f);
        int widthDp = Math.max(176, Math.min(maxWidthDp, durationWidthDp));
        return widthDp;
    }

    public void update(String newPath, String newTitle, int newDuration,
                       int newTextColor, int newMutedColor, int newAccentColor) {
        String safePath = newPath == null ? "" : newPath;
        boolean pathChanged = !safePath.equals(path);
        path = safePath;
        title = newTitle == null ? "" : newTitle;
        duration = Math.max(0,newDuration);
        if (voiceNote) setMinimumWidth(dp(getPreferredBubbleWidthDp()));
        textColor = newTextColor;
        mutedColor = newMutedColor;
        accentColor = newAccentColor;
        titleView.setText(title.isEmpty() ? "Аудиосообщение" : title);
        titleView.setTextColor(textColor);
        if (pathChanged) { releasePlayer(); failed = false; }
        if (isAttachedToWindow() && !path.isEmpty() && player == null && !failed) preparePlayer();
        renderState();
    }

    public void setOnMessageLongClickListener(OnLongClickListener listener){
        setLongClickable(true);
        setOnLongClickListener(listener);
        playButton.setLongClickable(true);
        playButton.setOnLongClickListener(listener);
        waveformView.setLongClickable(true);
        waveformView.setOnLongClickListener(listener);
        detailView.setLongClickable(true);
        detailView.setOnLongClickListener(listener);
    }

    private void togglePlayback() {
        if (path.isEmpty()) return;
        if (!prepared) {
            pendingPlay = true;
            renderState();
            return;
        }
        try {
            if (playing) {
                player.pause();
                playing = false;
                removeCallbacks(progressTick);
            } else {
                player.start();
                playing = true;
                scheduleProgress();
            }
        } catch (IllegalStateException ignored) {
            playing = false;
        }
        renderState();
    }

    private void preparePlayer() {
        if (path.isEmpty() || player != null || failed) return;
        MediaPlayer media = new MediaPlayer();
        player = media;
        try {
            media.setDataSource(path);
            media.setOnPreparedListener(preparedPlayer -> {
                if (player != preparedPlayer) return;
                prepared = true;
                if (pendingPlay) {
                    pendingPlay = false;
                    try {
                        preparedPlayer.start();
                        playing = true;
                        scheduleProgress();
                    } catch (IllegalStateException ignored) { playing = false; }
                }
                renderState();
            });
            media.setOnCompletionListener(completed -> {
                if (player != completed) return;
                playing = false;
                removeCallbacks(progressTick);
                try { completed.seekTo(0); } catch (IllegalStateException ignored) { }
                waveformView.setProgress(0f);
                renderState();
            });
            media.setOnErrorListener((failedPlayer, what, extra) -> {
                if (player == failedPlayer) {
                    releasePlayer();
                    failed = true;
                    renderState();
                }
                return true;
            });
            media.prepareAsync();
        } catch (Exception error) {
            releasePlayer();
            failed = true;
        }
        renderState();
    }

    private void renderState() {
        playButton.setText(playing ? "Ⅱ" : "▶");
        playButton.setContentDescription(playing ? "Приостановить аудио" : "Воспроизвести аудио");
        playButton.setTextColor(accentColor);
        playButton.setEnabled(!path.isEmpty());
        String detail;
        if (path.isEmpty()) detail = "Загрузка…";
        else if (prepared) detail = MediaPreparation.formatDuration(playbackDurationSeconds());
        else if (failed) detail = "Не удалось открыть аудио";
        else detail = "Подготовка аудио…";
        if(prepared&&player!=null){
            try{
                int current=player.getCurrentPosition()/1000;
                int total=playbackDurationSeconds();
                detail=MediaPreparation.formatDuration(current)+" / "+MediaPreparation.formatDuration(total);
                waveformView.setProgress(total>0?Math.min(1f,(float)current/total):0f);
            }catch(IllegalStateException ignored){}
        }else waveformView.setProgress(0f);
        detailView.setText(detail);
        detailView.setTextColor(mutedColor);
    }

    /**
     * Prefer the decoder's actual duration once prepared. TDLib metadata can be
     * rounded or stale, which otherwise makes the waveform and time label drift.
     */
    private int playbackDurationSeconds(){
        if(prepared&&player!=null){
            try{
                int actualMs=player.getDuration();
                if(actualMs>0)return (actualMs+999)/1000;
            }catch(IllegalStateException ignored){}
        }
        return duration;
    }

    private void scheduleProgress(){
        removeCallbacks(progressTick);
        postOnAnimation(progressTick);
    }

    private final Runnable progressTick=new Runnable(){
        @Override public void run(){
            if(!playing||player==null)return;
            try{
                int position=player.getCurrentPosition();
                int total=player.getDuration();
                waveformView.setProgress(total>0?(float)position/total:0f);
                int currentSecond=position/1000;
                if(currentSecond!=lastProgressSecond){
                    detailView.setText(MediaPreparation.formatDuration(currentSecond)+" / "
                            +MediaPreparation.formatDuration(playbackDurationSeconds()));
                    lastProgressSecond=currentSecond;
                }
                NativeAudioMessagePlayerView.this.postOnAnimation(this);
            }catch(IllegalStateException ignored){playing=false;}
        }
    };

    private void releasePlayer() {
        pendingPlay = false;
        removeCallbacks(progressTick);
        waveformView.setProgress(0f);
        lastProgressSecond=-1;
        prepared = false;
        playing = false;
        if (player != null) {
            try { player.setOnPreparedListener(null); } catch (RuntimeException ignored) { }
            try { player.setOnCompletionListener(null); } catch (RuntimeException ignored) { }
            try { player.setOnErrorListener(null); } catch (RuntimeException ignored) { }
            try { player.release(); } catch (RuntimeException ignored) { }
            player = null;
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!path.isEmpty() && player == null && !failed) preparePlayer();
    }

    @Override protected void onDetachedFromWindow() {
        releasePlayer();
        super.onDetachedFromWindow();
    }

    private final class WaveformView extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bar=new RectF();
        private float progress;
        WaveformView(Context context){super(context);}
        void setProgress(float value){progress=Math.max(0f,Math.min(1f,value));invalidate();}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            int count=waveformData.length>0?Math.min(64,waveformData.length*8/5):42;
            float gap=dp(2),width=(getWidth()-gap*(count-1))/count;
            float center=getHeight()/2f;
            for(int i=0;i<count;i++){
                float envelope=waveformData.length>0?decodeWaveformSample(waveformData,i,count)
                        :(float)(.28+.72*Math.abs(Math.sin(i*1.73+Math.sin(i*.37)*2.1)));
                float height=Math.max(dp(4),getHeight()*.88f*envelope);
                float left=i*(width+gap);
                bar.set(left,center-height/2f,left+width,center+height/2f);
                boolean played=((float)i/count)<=progress;
                paint.setColor(played?accentColor:mutedColor);
                paint.setAlpha(played?255:145);
                canvas.drawRoundRect(bar,width/2f,width/2f,paint);
            }
        }
    }

    private float decodeWaveformSample(byte[] data,int index,int count){
        if(data==null||data.length==0||count<=0)return .3f;
        int sampleCount=Math.max(1,data.length*8/5);
        int sampleIndex=Math.min(sampleCount-1,(int)((long)index*sampleCount/count));
        int bitOffset=sampleIndex*5;
        int byteIndex=bitOffset/8;
        int shift=bitOffset%8;
        int value=(data[byteIndex]&0xff)>>>shift;
        if(shift>3&&byteIndex+1<data.length)value|=(data[byteIndex+1]&0xff)<<(8-shift);
        value&=31;
        return .12f+.88f*(value/31f);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
