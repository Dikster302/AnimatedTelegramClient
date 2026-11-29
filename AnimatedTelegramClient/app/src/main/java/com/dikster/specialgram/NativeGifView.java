package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Movie;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.os.SystemClock;
import java.io.FileInputStream;

/** Lightweight looping GIF renderer tied to the message view lifecycle. */
public final class NativeGifView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private Movie movie;
    private long startedAt;
    private boolean running;
    private long pausedAt;
    private boolean paused;
    private final RectF destination=new RectF();

    public NativeGifView(Context context,String path){
        super(context);
        setLayerType(View.LAYER_TYPE_SOFTWARE,null);
        try(FileInputStream input=new FileInputStream(path)){
            movie=Movie.decodeStream(input);
        }catch(Exception ignored){movie=null;}
        setContentDescription("Анимированное GIF-изображение");
        if(movie==null)setVisibility(INVISIBLE);
    }

    public boolean isPlayable(){return movie!=null;}

    public void stop(){running=false;movie=null;removeCallbacks(invalidateFrame);invalidate();}

    @Override public boolean performClick(){
        if(movie==null)return false;
        super.performClick();
        if(running){
            running=false;
            pausedAt=SystemClock.uptimeMillis();
            paused=true;
            removeCallbacks(invalidateFrame);
        }else{
            if(paused)startedAt+=SystemClock.uptimeMillis()-pausedAt;
            running=true;
            paused=false;
            invalidate();
        }
        return true;
    }

    { setClickable(true); }

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        if(movie!=null){
            if(paused)startedAt+=SystemClock.uptimeMillis()-pausedAt;
            else startedAt=SystemClock.uptimeMillis();
            paused=false;
            running=true;
            postInvalidate();
        }
    }

    @Override protected void onDetachedFromWindow(){
        if(running){
            running=false;
            paused=true;
            pausedAt=SystemClock.uptimeMillis();
        }
        removeCallbacks(invalidateFrame);
        super.onDetachedFromWindow();
    }

    private final Runnable invalidateFrame=()->{if(running&&movie!=null)invalidate();};

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        if(movie==null)return;
        int duration=movie.duration();
        if(duration<=0)duration=1000;
        int frame=(int)((SystemClock.uptimeMillis()-startedAt)%duration);
        movie.setTime(frame);
        float sourceW=Math.max(1,movie.width()),sourceH=Math.max(1,movie.height());
        float scale=Math.min(getWidth()/sourceW,getHeight()/sourceH);
        float width=sourceW*scale,height=sourceH*scale;
        float left=(getWidth()-width)/2f,top=(getHeight()-height)/2f;
        destination.set(left,top,left+width,top+height);
        canvas.save();
        canvas.clipRect(0,0,getWidth(),getHeight());
        canvas.translate(left,top);
        canvas.scale(scale,scale);
        movie.draw(canvas,0,0,paint);
        canvas.restore();
        if(running)postDelayed(invalidateFrame,16L);
    }
}
