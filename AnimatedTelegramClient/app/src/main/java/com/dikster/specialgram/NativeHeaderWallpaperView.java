package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import java.io.InputStream;

/** Animated native cover art for the Specialgram chat-list brand header. */
public final class NativeHeaderWallpaperView extends View {
    private static final float[][] STARS = {
            {.06f,.20f},{.13f,.64f},{.21f,.31f},{.29f,.12f},{.36f,.72f},{.44f,.27f},
            {.53f,.12f},{.61f,.54f},{.69f,.22f},{.77f,.68f},{.85f,.31f},{.94f,.14f},
            {.18f,.83f},{.39f,.48f},{.73f,.11f},{.91f,.82f},{.57f,.83f},{.04f,.47f}
    };
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect source = new Rect();
    private final RectF destination = new RectF();
    private String uri = "";
    private int panelColor = Color.BLACK;
    private Bitmap bitmap;
    private boolean attached;

    public NativeHeaderWallpaperView(Context context, String uri, int panelColor) {
        super(context);
        update(uri, panelColor);
        setContentDescription("Анимированная обложка верхней панели Specialgram");
        setWillNotDraw(false);
    }

    public void update(String value, int color) {
        String next = value == null ? "" : value;
        boolean changed = !next.equals(uri);
        uri = next;
        panelColor = color;
        if (changed) {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            bitmap = null;
            if (!uri.isEmpty() && !uri.startsWith("preset:")) bitmap = decodeWallpaper(uri);
        }
        invalidate();
    }

    private Bitmap decodeWallpaper(String value) {
        try (InputStream boundsStream=getContext().getContentResolver()
                .openInputStream(Uri.parse(value))) {
            if(boundsStream==null)return null;
            BitmapFactory.Options bounds=new BitmapFactory.Options();
            bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeStream(boundsStream,null,bounds);
            if(bounds.outWidth<=0||bounds.outHeight<=0)return null;
            int sample=1;
            int maxEdge=1600;
            while(Math.max(bounds.outWidth/sample,bounds.outHeight/sample)>maxEdge)sample*=2;
            try (InputStream imageStream=getContext().getContentResolver()
                    .openInputStream(Uri.parse(value))) {
                if(imageStream==null)return null;
                BitmapFactory.Options options=new BitmapFactory.Options();
                options.inSampleSize=sample;
                return BitmapFactory.decodeStream(imageStream,null,options);
            }
        } catch(Exception ignored) {
            return null;
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w=getWidth(),h=getHeight();
        if(w<=0f||h<=0f)return;
        long now=SystemClock.uptimeMillis();
        if("preset:wolf".equals(uri))drawWolf(canvas,w,h,now);
        else if("preset:aurora".equals(uri))drawAurora(canvas,w,h,now);
        else if("preset:nebula".equals(uri))drawNebula(canvas,w,h,now);
        else if("preset:meteor".equals(uri))drawMeteor(canvas,w,h,now);
        else if("preset:cosmic".equals(uri))drawCosmic(canvas,w,h,now);
        else if(bitmap!=null&&!bitmap.isRecycled()&&bitmap.getWidth()>0&&bitmap.getHeight()>0){
            float scale=Math.max(w/bitmap.getWidth(),h/bitmap.getHeight());
            float dw=bitmap.getWidth()*scale,dh=bitmap.getHeight()*scale;
            source.set(0,0,bitmap.getWidth(),bitmap.getHeight());
            destination.set((w-dw)/2f,(h-dh)/2f,(w+dw)/2f,(h+dh)/2f);
            paint.setColor(Color.WHITE);canvas.drawBitmap(bitmap,source,destination,paint);
            paint.setShader(new LinearGradient(0,0,0,h,0x22000000,0xAA050914,Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,w,h,paint);paint.setShader(null);
        }else{
            paint.setShader(new LinearGradient(0,0,w,h,new int[]{0xFF171A2C,0xFF242044,0xFF101722},null,Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,w,h,paint);paint.setShader(null);
            drawStars(canvas,w,h,now,0xFFD8D0FF);
        }
        if(attached&&isAnimatedPreset())postInvalidateDelayed(42L);
    }

    private boolean isAnimatedPreset(){
        return uri.startsWith("preset:")&&!"preset:static".equals(uri);
    }

    private void drawCosmic(Canvas c,float w,float h,long now){
        paint.setShader(new LinearGradient(0,0,w,h,new int[]{0xFF070B1B,0xFF30205A,0xFF111A38},null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,paint);paint.setShader(null);
        drawGlow(c,w*.72f,h*.18f,w*.34f,0x885B55FF);
        drawStars(c,w,h,now,0xFFE0D9FF);
        drawMountain(c,w,h,.70f,0xFF10182E);
        drawMountain(c,w,h,.82f,0xFF080F20);
        drawBottomShade(c,w,h);
    }

    private void drawWolf(Canvas c,float w,float h,long now){
        paint.setShader(new LinearGradient(0,0,w,h*.9f,
                new int[]{0xFF05091A,0xFF111C43,0xFF39265F,0xFF11172B},null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,paint);paint.setShader(null);
        drawGlow(c,w*.79f,h*.23f,w*.32f,0x665B76FF);
        float moonX=w*.78f,moonY=h*.28f,moonR=Math.min(w,h)*.18f;
        paint.setShader(new RadialGradient(moonX,moonY,moonR*1.65f,
                new int[]{0x55D7E5FF,0x22B7C7FF,0x005B6BFF},null,Shader.TileMode.CLAMP));
        c.drawCircle(moonX,moonY,moonR*1.65f,paint);paint.setShader(null);
        paint.setColor(0xFFE5E9FF);c.drawCircle(moonX,moonY,moonR,paint);
        paint.setColor(0xFFB7C5E8);c.drawCircle(moonX+moonR*.28f,moonY-moonR*.18f,moonR*.82f,paint);
        drawStars(c,w,h,now,0xFFE9EDFF);
        drawMountain(c,w,h,.73f,0xFF111B39);
        drawMountain(c,w,h,.86f,0xFF080F22);
        drawWolfSilhouette(c,w,h);
        drawBottomShade(c,w,h);
    }

    private void drawWolfSilhouette(Canvas c,float w,float h){
        float base=h*.88f,x=w*.29f;
        paint.setColor(0xFF050914);
        Path ridge=new Path();ridge.moveTo(0,base+dp(4));
        ridge.cubicTo(w*.16f,base-dp(8),w*.34f,base+dp(5),w*.53f,base-dp(4));
        ridge.cubicTo(w*.70f,base-dp(13),w*.84f,base+dp(2),w,base-dp(7));
        ridge.lineTo(w,h);ridge.lineTo(0,h);ridge.close();c.drawPath(ridge,paint);

        // Seated wolf in profile: haunch, raised chest, pointed ears and muzzle.
        RectF torso=new RectF(x-w*.075f,base-h*.29f,x+w*.075f,base-h*.105f);
        c.drawOval(torso,paint);
        Path chest=new Path();chest.moveTo(x+w*.015f,base-h*.30f);
        chest.cubicTo(x+w*.055f,base-h*.38f,x+w*.045f,base-h*.50f,x+w*.065f,base-h*.56f);
        chest.lineTo(x+w*.025f,base-h*.52f);
        chest.cubicTo(x-w*.005f,base-h*.43f,x-w*.01f,base-h*.35f,x-w*.025f,base-h*.29f);
        chest.close();c.drawPath(chest,paint);

        Path head=new Path();
        head.moveTo(x+w*.025f,base-h*.55f);
        head.lineTo(x+w*.015f,base-h*.70f);
        head.lineTo(x+w*.055f,base-h*.63f);
        head.lineTo(x+w*.085f,base-h*.68f);
        head.lineTo(x+w*.091f,base-h*.59f);
        head.lineTo(x+w*.135f,base-h*.55f);
        head.lineTo(x+w*.119f,base-h*.515f);
        head.lineTo(x+w*.078f,base-h*.505f);
        head.lineTo(x+w*.045f,base-h*.515f);
        head.close();c.drawPath(head,paint);
        // Slightly open jaw and nose make the howling silhouette read clearly.
        Path jaw=new Path();jaw.moveTo(x+w*.085f,base-h*.515f);
        jaw.lineTo(x+w*.135f,base-h*.55f);
        jaw.lineTo(x+w*.123f,base-h*.49f);
        jaw.lineTo(x+w*.075f,base-h*.49f);jaw.close();c.drawPath(jaw,paint);

        Path legs=new Path();
        legs.moveTo(x-w*.052f,base-h*.20f);
        legs.cubicTo(x-w*.075f,base-h*.13f,x-w*.055f,base-h*.045f,x-w*.018f,base-h*.025f);
        legs.lineTo(x+w*.002f,base-h*.025f);
        legs.lineTo(x-w*.002f,base-h*.17f);
        legs.lineTo(x+w*.030f,base-h*.19f);
        legs.cubicTo(x+w*.055f,base-h*.12f,x+w*.055f,base-h*.045f,x+w*.085f,base-h*.025f);
        legs.lineTo(x+w*.105f,base-h*.025f);
        legs.lineTo(x+w*.085f,base-h*.20f);
        legs.cubicTo(x+w*.065f,base-h*.26f,x-w*.005f,base-h*.27f,x-w*.052f,base-h*.20f);
        legs.close();c.drawPath(legs,paint);

        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(4));paint.setStrokeCap(Paint.Cap.ROUND);
        Path tail=new Path();tail.moveTo(x-w*.055f,base-h*.24f);
        tail.cubicTo(x-w*.13f,base-h*.31f,x-w*.15f,base-h*.19f,x-w*.10f,base-h*.16f);
        c.drawPath(tail,paint);paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFB7CFFF);c.drawCircle(x+w*.105f,base-h*.565f,dp(1.05f),paint);
    }

    private void drawAurora(Canvas c,float w,float h,long now){
        paint.setShader(new LinearGradient(0,0,w,h,new int[]{0xFF061523,0xFF0B2A3A,0xFF151D3B},null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,paint);paint.setShader(null);
        float phase=(now%9000L)/9000f;
        for(int i=0;i<4;i++){
            float y=h*(.12f+i*.095f);
            Path aurora=new Path();aurora.moveTo(-w*.1f,y+h*.08f);
            aurora.cubicTo(w*(.18f+phase*.15f),y-h*.30f,w*(.48f+phase*.12f),y+h*.27f,w*1.1f,y-h*.13f);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(h*(.16f-i*.022f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setShader(new LinearGradient(0,y,w,y+h*.12f,
                    new int[]{0x0038F6C4,0x8838E9C0,0x663B8EFF,0x0038F6C4},null,Shader.TileMode.CLAMP));
            c.drawPath(aurora,paint);paint.setShader(null);
        }
        paint.setStyle(Paint.Style.FILL);
        drawStars(c,w,h,now,0xFFD9FFF2);
        drawMountain(c,w,h,.78f,0xFF0A2030);drawMountain(c,w,h,.89f,0xFF07131F);
        drawBottomShade(c,w,h);
    }

    private void drawNebula(Canvas c,float w,float h,long now){
        paint.setShader(new LinearGradient(0,0,w,h,new int[]{0xFF09091F,0xFF321A58,0xFF102C55},null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,paint);paint.setShader(null);
        float t=(now%12000L)/12000f;
        drawGlow(c,w*(.28f+.04f*(float)Math.sin(t*6.28)),h*.42f,w*.42f,0x995F35FF);
        drawGlow(c,w*(.70f+.035f*(float)Math.cos(t*6.28)),h*.56f,w*.34f,0x7752C9FF);
        drawStars(c,w,h,now,0xFFEADFFF);
        for(int i=0;i<7;i++){
            float x=w*((i*.173f+.09f)%1f),y=h*(.18f+(i%3)*.22f);
            paint.setColor(i%2==0?0x5577B9FF:0x55D38BFF);
            c.drawCircle(x,y,dp(2+i%3),paint);
        }
        drawBottomShade(c,w,h);
    }

    private void drawMeteor(Canvas c,float w,float h,long now){
        paint.setShader(new LinearGradient(0,0,w,h,new int[]{0xFF080D21,0xFF192449,0xFF321C4A},null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,paint);paint.setShader(null);
        drawStars(c,w,h,now,0xFFE4E9FF);
        float cycle=(now%5200L)/5200f;
        float x=w*(.12f+cycle*.70f),y=h*(.10f+cycle*.38f);
        paint.setShader(new LinearGradient(x-w*.20f,y-h*.12f,x,y,
                new int[]{0x00A7D8FF,0xBBD8E9FF,0xFFFFFFFF},null,Shader.TileMode.CLAMP));
        paint.setStrokeWidth(dp(2.2f));paint.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(x-w*.20f,y-h*.12f,x,y,paint);paint.setShader(null);
        paint.setColor(Color.WHITE);c.drawCircle(x,y,dp(2.4f),paint);
        drawMountain(c,w,h,.82f,0xFF121A34);drawMountain(c,w,h,.91f,0xFF090F20);
        drawBottomShade(c,w,h);
    }

    private void drawStars(Canvas c,float w,float h,long now,int color){
        for(int i=0;i<STARS.length;i++){
            float phase=(now/370L+i*71L)%100L/100f;
            float twinkle=.48f+.52f*(float)Math.sin(phase*Math.PI);
            int alpha=Math.max(45,Math.min(255,(int)(Color.alpha(color)*twinkle)));
            paint.setColor((color&0x00FFFFFF)|(alpha<<24));
            float radius=(i%5==0?2.0f:i%3==0?1.35f:.85f)*getResources().getDisplayMetrics().density;
            float x=w*STARS[i][0],y=h*STARS[i][1];
            c.drawCircle(x,y,radius,paint);
            if(i%5==0){
                paint.setAlpha(alpha/2);paint.setStrokeWidth(dp(1f));
                c.drawLine(x-dp(3),y,x+dp(3),y,paint);c.drawLine(x,y-dp(3),x,y+dp(3),paint);
            }
        }
    }

    private void drawMountain(Canvas c,float w,float h,float top,int color){
        Path mountain=new Path();mountain.moveTo(0,h*top);
        mountain.lineTo(w*.15f,h*(top-.18f));mountain.lineTo(w*.28f,h*(top-.08f));
        mountain.lineTo(w*.49f,h*(top-.25f));mountain.lineTo(w*.66f,h*(top-.10f));
        mountain.lineTo(w*.82f,h*(top-.20f));mountain.lineTo(w,h*(top-.04f));
        mountain.lineTo(w,h);mountain.lineTo(0,h);mountain.close();
        paint.setColor(color);c.drawPath(mountain,paint);
    }

    private void drawGlow(Canvas c,float x,float y,float radius,int color){
        paint.setShader(new RadialGradient(x,y,radius,new int[]{color,color&0x00FFFFFF},null,Shader.TileMode.CLAMP));
        c.drawCircle(x,y,radius,paint);paint.setShader(null);
    }

    private void drawBottomShade(Canvas c,float w,float h){
        paint.setShader(new LinearGradient(0,h*.38f,0,h,
                new int[]{0x00050A18,0x33050A18,0xAA050914},null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,paint);paint.setShader(null);
    }

    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();attached=true;
        if(bitmap==null&&!uri.isEmpty()&&!uri.startsWith("preset:")){
            String current=uri;uri="";update(current,panelColor);
        }
        invalidate();
    }

    @Override protected void onDetachedFromWindow(){
        attached=false;
        if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();
        bitmap=null;
        super.onDetachedFromWindow();
    }
}
