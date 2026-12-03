package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.view.Surface;
import android.view.TextureView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.animation.ValueAnimator;
import android.graphics.drawable.GradientDrawable;
import java.io.IOException;

/** Looping video surface clipped to Specialgram's custom message shapes. */
public final class NativeShapeVideoView extends FrameLayout {
    private final TextureView texture;
    private final ImageView poster;
    private final TextView muteIndicator;
    private static final ExecutorService POSTER_LOADER=Executors.newFixedThreadPool(2);
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private final String path;
    private final String shape;
    private SurfaceTexture availableTexture;
    private TextView actionButton;
    private TextView optionsButton;
    private Runnable optionsClick;
    private Runnable downloadClick;
    private boolean downloading;
    private final Paint progressPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint loadingPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF progressBounds=new RectF();
    private boolean loading,failed;
    private MediaPlayer player;
    private Surface surface;
    private volatile int sourceWidth;
    private volatile int sourceHeight;
    private volatile float sourceAspect=16f/9f;
    private boolean muted;
    private boolean paused;
    private float pauseOverlayAlpha;
    private ValueAnimator pauseAnimator;
    private volatile int posterLoadGeneration;
    private boolean posterLoading;
    private Bitmap posterBitmap;

    public NativeShapeVideoView(Context context,String path,String shape){
        super(context);this.path=path==null?"":path;this.shape=shape==null?"circle":shape;
        loading=false;
        poster=new ImageView(context);
        poster.setScaleType("rect".equals(this.shape)?ImageView.ScaleType.FIT_CENTER:ImageView.ScaleType.CENTER_CROP);
        poster.setBackgroundColor(0xFF151A20);
        addView(poster,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
        loadPoster();
        texture=new TextureView(context);texture.setOpaque(false);texture.setAlpha(0f);
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            @Override public void onSurfaceTextureAvailable(SurfaceTexture value,int width,int height){availableTexture=value;updateVideoTransform();}
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture value,int width,int height){updateVideoTransform();}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture value){release();return true;}
            @Override public void onSurfaceTextureUpdated(SurfaceTexture value){}
        });
        addView(texture,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
        muteIndicator=new TextView(context);
        muteIndicator.setText("🔊");muteIndicator.setTextSize(13);
        muteIndicator.setGravity(Gravity.CENTER);
        muteIndicator.setPadding(Math.round(dp(6)),Math.round(dp(4)),Math.round(dp(6)),Math.round(dp(4)));
        GradientDrawable muteBg=new GradientDrawable();
        muteBg.setColor(0xAA111820);muteBg.setShape(GradientDrawable.OVAL);
        muteIndicator.setBackground(muteBg);
        muteIndicator.setVisibility(GONE);
        muteIndicator.setClickable(true);
        muteIndicator.setFocusable(true);
        muteIndicator.setContentDescription("Выключить звук видеокружка");
        muteIndicator.setBackground(SpecialgramUi.ripple(context,0x33FFFFFF,0xAA111820,20f));
        muteIndicator.setOnClickListener(v->toggleMute());
        LayoutParams muteLp=new LayoutParams(LayoutParams.WRAP_CONTENT,Math.round(dp(30)),Gravity.TOP|Gravity.END);
        muteLp.setMargins(0,Math.round(dp(28)),Math.round(dp(28)),0);
        addView(muteIndicator,muteLp);
        actionButton=new TextView(context);
        actionButton.setText(isDownloaded()?"▶":"↓");
        actionButton.setTextColor(Color.WHITE);
        actionButton.setTextSize(25);
        actionButton.setGravity(Gravity.CENTER);
        actionButton.setIncludeFontPadding(false);
        actionButton.setBackground(SpecialgramUi.ripple(context,0x33FFFFFF,0xAA111820,28f));
        actionButton.setClickable(true);actionButton.setFocusable(true);
        actionButton.setContentDescription(isDownloaded()?"Воспроизвести видео":"Загрузить видео");
        actionButton.setOnClickListener(v->performDownloadClick());
        actionButton.setOnLongClickListener(v->{performLongClick();return true;});
        addView(actionButton,new LayoutParams(Math.round(dp(54)),Math.round(dp(54)),Gravity.CENTER));
        optionsButton=new TextView(context);
        optionsButton.setText("⋮");
        optionsButton.setTextColor(Color.WHITE);
        optionsButton.setTextSize(23);
        optionsButton.setGravity(Gravity.CENTER);
        optionsButton.setIncludeFontPadding(false);
        optionsButton.setBackground(SpecialgramUi.ripple(context,0x44FFFFFF,0xB9000000,24f));
        optionsButton.setClickable(true);
        optionsButton.setFocusable(true);
        optionsButton.setVisibility(GONE);
        optionsButton.setContentDescription("Действия с видео");
        optionsButton.setOnClickListener(v->{if(optionsClick!=null)optionsClick.run();});
        LayoutParams optionsLp=new LayoutParams(Math.round(dp(36)),Math.round(dp(36)),Gravity.TOP|Gravity.END);
        optionsLp.setMargins(0,Math.round(dp(8)),Math.round(dp(8)),0);
        addView(optionsButton,optionsLp);
        loadingPaint.setStyle(Paint.Style.STROKE);
        loadingPaint.setStrokeWidth(dp(3));
        loadingPaint.setStrokeCap(Paint.Cap.ROUND);
        loadingPaint.setColor(0xEEFFFFFF);
        setWillNotDraw(false);
    }

    private void loadPoster(){
        if(path.isEmpty()||posterLoading||posterBitmap!=null)return;
        posterLoading=true;
        final int generation=++posterLoadGeneration;
        POSTER_LOADER.execute(()->{
            Bitmap frame=null;
            MediaMetadataRetriever retriever=new MediaMetadataRetriever();
            try{
                retriever.setDataSource(path);
                frame=retriever.getFrameAtTime(0L,MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                int width=parseMetadata(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                int height=parseMetadata(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                int rotation=parseMetadata(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION));
                if(rotation==90||rotation==270){int swap=width;width=height;height=swap;}
                if(width>0&&height>0){
                    sourceWidth=width;sourceHeight=height;sourceAspect=(float)width/(float)height;
                    MAIN.post(()->{
                        if(generation==posterLoadGeneration){
                            requestLayout();
                            updateVideoTransform();
                        }
                    });
                }
            }catch(RuntimeException|OutOfMemoryError ignored){
                if(frame!=null&&!frame.isRecycled())frame.recycle();
                frame=null;
            }finally{
                try{retriever.release();}catch(Exception ignored){}
            }
            final Bitmap result=frame;
            MAIN.post(()->{
                if(generation!=posterLoadGeneration){
                    if(result!=null&&!result.isRecycled())result.recycle();
                    return;
                }
                posterLoading=false;
                if(result!=null&&!result.isRecycled()){
                    posterBitmap=result;
                    poster.setImageBitmap(result);
                }
            });
        });
    }

    private static int parseMetadata(String value){try{return value==null?0:Integer.parseInt(value);}catch(NumberFormatException ignored){return 0;}}

    private void updateVideoTransform(){
        if(!"rect".equals(shape)||sourceWidth<=0||sourceHeight<=0||getWidth()<=0||getHeight()<=0)return;
        float viewAspect=(float)getWidth()/(float)getHeight();
        float scaleX=1f,scaleY=1f;
        if(sourceAspect>viewAspect)scaleY=viewAspect/sourceAspect;
        else scaleX=sourceAspect/viewAspect;
        Matrix matrix=new Matrix();
        matrix.setScale(scaleX,scaleY,getWidth()/2f,getHeight()/2f);
        texture.setTransform(matrix);
    }

    @Override protected void onMeasure(int widthMeasureSpec,int heightMeasureSpec){
        if("rect".equals(shape)&&sourceWidth>0&&sourceHeight>0){
            int widthMode=MeasureSpec.getMode(widthMeasureSpec);
            int availableWidth=widthMode==MeasureSpec.UNSPECIFIED
                    ?Math.round(520f*getResources().getDisplayMetrics().density)
                    :MeasureSpec.getSize(widthMeasureSpec);
            int maxWidth=Math.min(availableWidth,Math.round(520f*getResources().getDisplayMetrics().density));
            int width=Math.max(1,maxWidth);
            int height=Math.max(1,Math.round(width/sourceAspect));
            int maxHeight=Math.round(420f*getResources().getDisplayMetrics().density);
            if(height>maxHeight){height=maxHeight;width=Math.max(1,Math.round(height*sourceAspect));}
            int heightMode=MeasureSpec.getMode(heightMeasureSpec);
            if(heightMode==MeasureSpec.AT_MOST&&height>MeasureSpec.getSize(heightMeasureSpec)){
                height=MeasureSpec.getSize(heightMeasureSpec);
                width=Math.max(1,Math.round(height*sourceAspect));
            }else if(heightMode==MeasureSpec.EXACTLY)height=MeasureSpec.getSize(heightMeasureSpec);
            setMeasuredDimension(width,height);
            return;
        }
        super.onMeasure(widthMeasureSpec,heightMeasureSpec);
    }

    public boolean isDownloaded(){return !path.isEmpty()&&new java.io.File(path).isFile();}
    public void setDownloading(boolean value){
        downloading=value;
        if(actionButton!=null){actionButton.setText("↓");actionButton.setContentDescription(value?"Загрузка видео":"Загрузить видео");}
        invalidate();
    }
    /** Routes long-presses on the video surface and its child controls to message selection. */
    public void setOnMessageLongClickListener(android.view.View.OnLongClickListener listener){
        setLongClickable(true);
        setOnLongClickListener(listener);
        if(actionButton!=null){actionButton.setLongClickable(true);actionButton.setOnLongClickListener(listener);}
        if(optionsButton!=null){optionsButton.setLongClickable(true);optionsButton.setOnLongClickListener(listener);}
        if(muteIndicator!=null){muteIndicator.setLongClickable(true);muteIndicator.setOnLongClickListener(listener);}
    }

    public void setOnDownloadClickListener(Runnable callback){downloadClick=callback;}
    public void setOnOptionsClickListener(Runnable callback){
        optionsClick=callback;
        if(optionsButton!=null)optionsButton.setVisibility(callback==null?GONE:VISIBLE);
    }
    public void performDownloadClick(){
        if(!isDownloaded()){
            if(!downloading&&downloadClick!=null)downloadClick.run();
            return;
        }
        togglePlayback();
    }

    private void start(SurfaceTexture textureSurface){
        loading=true;
        release();
        loading=path.isEmpty()||new java.io.File(path).isFile();
        failed=false;
        if(path.isEmpty()){invalidate();return;}
        try{
            player=new MediaPlayer();
            surface=new Surface(textureSurface);
            player.setSurface(surface);
            player.setDataSource(path);
            player.setLooping(true);
            player.setOnPreparedListener(value->{
                // Ignore delayed callbacks from a player that has already been released
                // after a chat row was recycled or its surface was replaced.
                if(player!=value||!isAttachedToWindow())return;
                try{
                    value.setVolume(muted?0f:1f,muted?0f:1f);
                    paused=false;pauseOverlayAlpha=0f;loading=false;failed=false;
                    if(actionButton!=null)actionButton.setText("Ⅱ");
                    muteIndicator.setVisibility(VISIBLE);
                    setContentDescription(muted
                            ?"Видеокружок со звуком. Нажмите, чтобы приостановить"
                            :"Видеокружок. Нажмите, чтобы приостановить");
                    value.start();
                    texture.animate().alpha(1f).setDuration(180L).start();
                    invalidate();
                }catch(RuntimeException playbackFailure){
                    if(player==value)release();
                    loading=false;failed=true;invalidate();
                }
            });
            player.setOnErrorListener((value,what,extra)->{
                if(player==value){
                    release();loading=false;failed=true;invalidate();
                }
                return true;
            });
            player.prepareAsync();
        }catch(IOException|RuntimeException error){loading=false;failed=true;release();invalidate();}
    }

    public void stop(){release();}
    public void togglePlayback(){
        if(player==null){
            if(isDownloaded()&&availableTexture!=null)start(availableTexture);
            return;
        }
        try{
            if(player.isPlaying()){
                player.pause();paused=true;animatePauseOverlay(true);
                if(actionButton!=null)actionButton.setText("▶");
                setContentDescription("Видеокружок приостановлен. Нажмите, чтобы продолжить");
            }else if(paused){
                player.start();paused=false;animatePauseOverlay(false);
                if(actionButton!=null)actionButton.setText("Ⅱ");
                setContentDescription(muted?"Видеокружок без звука":"Видеокружок воспроизводится");
            }
            performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            invalidate();
        }catch(IllegalStateException ignored){}
    }
    private void animatePauseOverlay(boolean show){
        if(pauseAnimator!=null)pauseAnimator.cancel();
        pauseAnimator=ValueAnimator.ofFloat(pauseOverlayAlpha,show?1f:0f);
        pauseAnimator.setDuration(150L);
        pauseAnimator.addUpdateListener(value->{
            pauseOverlayAlpha=(Float)value.getAnimatedValue();
            invalidate();
        });
        pauseAnimator.start();
    }

    public void toggleMute(){
        muted=!muted;
        if(player!=null)try{player.setVolume(muted?0f:1f,muted?0f:1f);}catch(IllegalStateException ignored){}
        muteIndicator.setVisibility(VISIBLE);
        muteIndicator.setText(muted?"🔇":"🔊");
        muteIndicator.setContentDescription(muted?"Включить звук видеокружка":"Выключить звук видеокружка");
        muteIndicator.setAlpha(1f);
        setContentDescription(muted?"Видеокружок без звука":"Видеокружок со звуком");
        performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
    }

    private void release(){
        if(texture!=null){
            texture.animate().cancel();
            texture.setAlpha(0f);
        }
        if(player!=null){try{player.stop();}catch(RuntimeException ignored){}try{player.release();}catch(RuntimeException ignored){}player=null;paused=false;}
        if(surface!=null){try{surface.release();}catch(RuntimeException ignored){}surface=null;}
    }

    @Override protected void dispatchDraw(Canvas canvas){
        int save=canvas.save();
        Path clip=createPath(getWidth(),getHeight());
        canvas.clipPath(clip);
        if(loading||failed)canvas.drawColor(0xFF202A35);
        super.dispatchDraw(canvas);
        float inset=dp(5f);
        progressBounds.set(inset,inset,getWidth()-inset,getHeight()-inset);
        progressPaint.setStyle(Paint.Style.STROKE);
        progressPaint.setStrokeWidth(dp(2f));
        progressPaint.setStrokeCap(Paint.Cap.ROUND);
        progressPaint.setColor(0x55FFFFFF);
        canvas.drawArc(progressBounds,-90f,360f,false,progressPaint);
        if(downloading){
            float ring=dp(12),cx=getWidth()*.76f,cy=getHeight()*.24f;
            progressBounds.set(cx-ring,cy-ring,cx+ring,cy+ring);
            float angle=(android.os.SystemClock.uptimeMillis()%1000L)*.36f;
            canvas.drawArc(progressBounds,angle,105f,false,loadingPaint);
            postInvalidateOnAnimation();
        }
        if(loading){
            float cx=getWidth()/2f,cy=getHeight()/2f;
            float radius=Math.min(getWidth(),getHeight())*.49f;
            progressPaint.setStyle(Paint.Style.FILL);
            progressPaint.setColor(0xFF202A35);
            canvas.drawCircle(cx,cy,radius,progressPaint);
            progressPaint.setStyle(Paint.Style.STROKE);
            float spinnerRadius=dp(18);
            progressBounds.set(cx-spinnerRadius,cy-spinnerRadius,cx+spinnerRadius,cy+spinnerRadius);
            float angle=(android.os.SystemClock.uptimeMillis()%1000L)*.36f;
            canvas.drawArc(progressBounds,angle,105f,false,loadingPaint);
            postInvalidateOnAnimation();
        }else if(failed){
            progressPaint.setStyle(Paint.Style.FILL);
            progressPaint.setColor(0xDD202A35);
            canvas.drawCircle(getWidth()/2f,getHeight()/2f,dp(22),progressPaint);
            progressPaint.setColor(Color.WHITE);
            progressPaint.setTextSize(dp(20));
            progressPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("!",getWidth()/2f,getHeight()/2f+dp(7),progressPaint);
        }
        if(player!=null&&!loading&&!failed){
            try{
                int duration=player.getDuration(),position=player.getCurrentPosition();
                if(duration>0){
                    progressPaint.setColor(0xEEFFFFFF);
                    canvas.drawArc(progressBounds,-90f,360f*position/duration,false,progressPaint);
                }
                if(player.isPlaying())postInvalidateOnAnimation();
            }catch(IllegalStateException ignored){}
        }
        if(pauseOverlayAlpha>0f){
            progressPaint.setStyle(Paint.Style.FILL);
            progressPaint.setColor(Color.BLACK);
            progressPaint.setAlpha(Math.round(153f*pauseOverlayAlpha));
            canvas.drawCircle(getWidth()/2f,getHeight()/2f,dp(25f),progressPaint);
            Path play=new Path();
            play.moveTo(getWidth()/2f-dp(6f),getHeight()/2f-dp(10f));
            play.lineTo(getWidth()/2f+dp(10f),getHeight()/2f);
            play.lineTo(getWidth()/2f-dp(6f),getHeight()/2f+dp(10f));
            play.close();
            progressPaint.setColor(Color.WHITE);
            progressPaint.setAlpha(Math.round(255f*pauseOverlayAlpha));
            canvas.drawPath(play,progressPaint);
            progressPaint.setAlpha(255);
        }
        canvas.restoreToCount(save);
    }

    private Path createPath(float width,float height){
        Path path=new Path();
        float w=width,h=height,min=Math.min(w,h);
        float left=(w-min)/2f,top=(h-min)/2f,right=left+min,bottom=top+min;
        float cx=w/2f,cy=h/2f;
        switch(shape){
            case "rect":
                path.addRect(0,0,w,h,Path.Direction.CW);break;
            case "square":
                path.addRect(left,top,right,bottom,Path.Direction.CW);break;
            case "rounded":
                path.addRoundRect(left,top,right,bottom,dp(22),dp(22),Path.Direction.CW);break;
            case "heart":
                path.moveTo(cx,bottom-min*.08f);
                path.cubicTo(left+min*.08f,top+min*.62f,left-min*.04f,top+min*.30f,left+min*.22f,top+min*.16f);
                path.cubicTo(left+min*.38f,top+min*.06f,cx,top+min*.22f,cx,top+min*.29f);
                path.cubicTo(cx,top+min*.22f,right-min*.38f,top+min*.06f,right-min*.22f,top+min*.16f);
                path.cubicTo(right+min*.04f,top+min*.30f,right-min*.08f,top+min*.62f,cx,bottom-min*.08f);
                path.close();break;
            case "star":
                for(int i=0;i<10;i++){
                    double angle=-Math.PI/2.0+Math.PI/5.0*i;
                    float radius=min*(i%2==0?.49f:.22f);
                    float x=cx+(float)Math.cos(angle)*radius;
                    float y=cy+(float)Math.sin(angle)*radius;
                    if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
                }
                path.close();break;
            case "hexagon":
                for(int i=0;i<6;i++){
                    double angle=-Math.PI/2.0+Math.PI/3.0*i;
                    float x=cx+(float)Math.cos(angle)*min*.49f;
                    float y=cy+(float)Math.sin(angle)*min*.49f;
                    if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
                }
                path.close();break;
            default:
                path.addCircle(cx,cy,min*.49f,Path.Direction.CW);
        }
        return path;
    }

    private float dp(float value){return value*getResources().getDisplayMetrics().density;}

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        loadPoster();
    }

    @Override protected void onDetachedFromWindow(){
        posterLoadGeneration++;
        posterLoading=false;
        if(pauseAnimator!=null){pauseAnimator.cancel();pauseAnimator=null;}
        release();
        poster.setImageDrawable(null);
        if(posterBitmap!=null&&!posterBitmap.isRecycled())posterBitmap.recycle();
        posterBitmap=null;
        super.onDetachedFromWindow();
    }
}
