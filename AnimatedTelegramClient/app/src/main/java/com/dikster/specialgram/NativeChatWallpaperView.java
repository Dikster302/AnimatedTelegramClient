package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Subtle native doodle wallpaper for message history, inspired by Telegram's chat backgrounds. */
public final class NativeChatWallpaperView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private int backgroundColor,accentColor;

    public NativeChatWallpaperView(Context context,int background,int accent){
        super(context);
        setBackgroundColor(Color.TRANSPARENT);
        update(background,accent);
        setContentDescription("Ненавязчивый узор фона переписки");
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void update(int background,int accent){
        backgroundColor=background;
        accentColor=accent;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        canvas.drawColor(backgroundColor);
        boolean light=Color.luminance(backgroundColor)>.5f;
        int neutral=light?0x16000000:0x16FFFFFF;
        int accent=light?withAlpha(accentColor,0.10f):withAlpha(accentColor,0.12f);
        float unit=getResources().getDisplayMetrics().density;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.25f*unit);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        int columns=Math.max(1,(int)(getWidth()/(104f*unit))+2);
        int rows=Math.max(1,(int)(getHeight()/(104f*unit))+2);
        for(int row=-1;row<rows;row++){
            for(int col=-1;col<columns;col++){
                int kind=(row*3+col*5)%4;
                if(kind<0)kind+=4;
                float x=col*104f*unit+(row%2==0?0:52f*unit)+22f*unit;
                float y=row*104f*unit+26f*unit;
                canvas.save();
                canvas.translate(x,y);
                canvas.rotate((row*19+col*13)%34-17);
                paint.setColor((row+col)%3==0?accent:neutral);
                switch(kind){
                    case 0:drawPlane(canvas,unit);break;
                    case 1:drawStar(canvas,unit);break;
                    case 2:drawHeart(canvas,unit);break;
                    default:drawSmile(canvas,unit);break;
                }
                canvas.restore();
            }
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawPlane(Canvas canvas,float d){
        path.reset();
        path.moveTo(-17*d,-8*d);path.lineTo(18*d,-17*d);path.lineTo(5*d,17*d);
        path.lineTo(-1*d,3*d);path.close();
        canvas.drawPath(path,paint);
        canvas.drawLine(-1*d,3*d,18*d,-17*d,paint);
        canvas.drawLine(-1*d,3*d,-8*d,11*d,paint);
    }

    private void drawStar(Canvas canvas,float d){
        path.reset();
        for(int i=0;i<10;i++){
            double angle=-Math.PI/2+i*Math.PI/5;
            float radius=(i%2==0?15f:6.5f)*d;
            float x=(float)Math.cos(angle)*radius,y=(float)Math.sin(angle)*radius;
            if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
        }
        path.close();canvas.drawPath(path,paint);
    }

    private void drawHeart(Canvas canvas,float d){
        path.reset();
        path.moveTo(0,15*d);
        path.cubicTo(-5*d,10*d,-17*d,2*d,-15*d,-7*d);
        path.cubicTo(-13*d,-17*d,-2*d,-18*d,0,-8*d);
        path.cubicTo(3*d,-18*d,14*d,-17*d,16*d,-7*d);
        path.cubicTo(18*d,2*d,6*d,11*d,0,15*d);
        canvas.drawPath(path,paint);
    }

    private void drawSmile(Canvas canvas,float d){
        canvas.drawCircle(0,0,14*d,paint);
        canvas.drawCircle(-5*d,-4*d,1.2f*d,paint);
        canvas.drawCircle(5*d,-4*d,1.2f*d,paint);
        RectF mouth=new RectF(-6*d,-1*d,6*d,8*d);
        canvas.drawArc(mouth,15,150,false,paint);
    }

    private static int withAlpha(int color,float alpha){
        return (color&0x00FFFFFF)|(Math.round(255f*alpha)<<24);
    }
}
