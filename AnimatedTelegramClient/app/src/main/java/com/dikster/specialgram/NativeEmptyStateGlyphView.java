package com.dikster.specialgram;

import android.content.Context;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Crisp, font-independent line icons for empty, loading and search states. */
public final class NativeEmptyStateGlyphView extends View {
    public static final int LOADING=0, SEARCH=1, CLOUD=2, MESSAGE=3;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final RectF bounds=new RectF();
    private int state;
    private int color;
    private float loadingAngle;
    private boolean attached;
    private ValueAnimator loadingAnimator;

    public NativeEmptyStateGlyphView(Context context,int state,int color){
        super(context);
        this.state=state;this.color=color;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void update(int nextState,int nextColor){
        boolean stateChanged=state!=nextState;
        state=nextState;color=nextColor;
        if(stateChanged)syncLoadingAnimation();
        invalidate();
    }

    private void syncLoadingAnimation(){
        boolean systemAnimationsEnabled=android.os.Build.VERSION.SDK_INT<26||ValueAnimator.areAnimatorsEnabled();
        if(attached&&state==LOADING&&systemAnimationsEnabled){
            if(loadingAnimator==null){
                loadingAnimator=ValueAnimator.ofFloat(0f,360f);
                loadingAnimator.setDuration(900L);
                loadingAnimator.setRepeatCount(ValueAnimator.INFINITE);
                loadingAnimator.setInterpolator(new android.view.animation.LinearInterpolator());
                loadingAnimator.addUpdateListener(value->{
                    loadingAngle=(Float)value.getAnimatedValue();
                    invalidate();
                });
            }
            if(!loadingAnimator.isStarted())loadingAnimator.start();
        }else if(loadingAnimator!=null){
            loadingAnimator.cancel();
            loadingAnimator=null;
            loadingAngle=0f;
        }
    }

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        attached=true;
        syncLoadingAnimation();
    }

    @Override protected void onDetachedFromWindow(){
        attached=false;
        syncLoadingAnimation();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float d=getResources().getDisplayMetrics().density;
        float cx=getWidth()/2f,cy=getHeight()/2f;
        paint.setColor(color);paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f*d);paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        switch(state){
            case LOADING:
                bounds.set(cx-13*d,cy-13*d,cx+13*d,cy+13*d);
                canvas.drawArc(bounds,loadingAngle,275,false,paint);
                break;
            case SEARCH:
                canvas.drawCircle(cx-2*d,cy-2*d,8*d,paint);
                canvas.drawLine(cx+4*d,cy+4*d,cx+11*d,cy+11*d,paint);
                break;
            case CLOUD:
                path.reset();
                path.moveTo(cx-12*d,cy+7*d);
                path.cubicTo(cx-17*d,cy+7*d,cx-18*d,cy-1*d,cx-12*d,cy-4*d);
                path.cubicTo(cx-11*d,cy-12*d,cx-1*d,cy-15*d,cx+4*d,cy-8*d);
                path.cubicTo(cx+12*d,cy-11*d,cx+18*d,cy-4*d,cx+16*d,cy+3*d);
                path.cubicTo(cx+16*d,cy+7*d,cx+12*d,cy+8*d,cx+8*d,cy+8*d);
                path.lineTo(cx-12*d,cy+8*d);
                path.close();
                canvas.drawPath(path,paint);
                break;
            case MESSAGE:
                bounds.set(cx-13*d,cy-9*d,cx+13*d,cy+9*d);
                canvas.drawRoundRect(bounds,3*d,3*d,paint);
                path.reset();
                path.moveTo(cx-12*d,cy-7*d);
                path.lineTo(cx,cy+2*d);
                path.lineTo(cx+12*d,cy-7*d);
                canvas.drawPath(path,paint);
                break;
            default:
                break;
        }
    }

    private float dp(float value){return value*getResources().getDisplayMetrics().density;}
}
