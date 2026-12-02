package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.util.LruCache;

/** Canvas-rendered avatar with Telegram-style story ring and online indicator. */
public final class NativeAvatarView extends View {
    private static final int[] STORY_COLORS = {
            Color.rgb(124, 77, 255), Color.rgb(51, 144, 236),
            Color.rgb(124, 77, 255)
    };
    private static final ExecutorService AVATAR_LOADER=Executors.newFixedThreadPool(2);
    private static final Handler MAIN_HANDLER=new Handler(Looper.getMainLooper());
    // Shared decoded-photo cache keeps chat rows, story rings and profile avatars stable
    // when their View instances are rebound or recreated.
    private static final LruCache<String,Bitmap> BITMAP_CACHE=new LruCache<String,Bitmap>(8*1024*1024){
        @Override protected int sizeOf(String key,Bitmap value){return value==null?0:value.getByteCount();}
    };
    private static String cacheKey(String path){
        try{java.io.File file=new java.io.File(path);return path+"|"+file.length()+"|"+file.lastModified();}
        catch(RuntimeException ignored){return path;}
    }
    private static final int[] AVATAR_COLORS = {
            Color.rgb(91, 141, 239), Color.rgb(142, 106, 200),
            Color.rgb(38, 166, 154), Color.rgb(226, 139, 85),
            Color.rgb(204, 102, 136)
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path clipPath = new Path();
    private final Rect source = new Rect();
    private final RectF destination = new RectF();
    private String photoPath = "";
    private String loadingPath = "";
    private String loadedPath = "";
    // Invalidates decodes started for an older path when the profile/avatar changes quickly.
    private long loadGeneration;
    private String fallback = "";
    private long identity;
    private int requestedSize;
    private int panelColor;
    private boolean online;
    private boolean hasStory;
    private boolean storyViewed;
    private Bitmap bitmap;

    public NativeAvatarView(Context context, String path, String fallback, long id, int size,
                            boolean online, boolean hasStory, boolean storyViewed, int panelColor) {
        super(context);
        update(path, fallback, id, size, online, hasStory, storyViewed, panelColor);
    }

    public void update(String path, String fallback, long id, int size,
                       boolean online, boolean hasStory, boolean storyViewed, int panelColor) {
        String safePath = path == null ? "" : path;
        boolean sameIdentity = id != 0L && this.identity == id;
        this.requestedSize = Math.max(1, size);
        if (!sameIdentity) {
            // A recycled row must never show the previous peer's photo.
            loadGeneration++;
            photoPath = "";
            loadedPath = "";
            loadingPath = "";
            bitmap = null;
        }
        this.identity = id;
        // TDLib can publish a profile/chat update before its photo path is present.
        // Keep the last decoded frame for this same peer until a replacement arrives.
        if (!safePath.isEmpty() && !safePath.equals(photoPath)) {
            photoPath = safePath;
            loadGeneration++;
            loadingPath = "";
        }
        // Decode off the UI thread: chat lists can bind several avatars in one frame.
        if (!photoPath.isEmpty() && !photoPath.equals(loadingPath)
                && !photoPath.equals(loadedPath)) {
            Bitmap cached=BITMAP_CACHE.get(cacheKey(photoPath));
            if(cached!=null&&!cached.isRecycled()){
                bitmap=cached;
                loadedPath=photoPath;
            }else{
            final String requestedPath=photoPath;
            final long requestedGeneration=loadGeneration;
            final int target=Math.max(1,dp(requestedSize)*2);
            loadingPath=requestedPath;
            AVATAR_LOADER.execute(()->{
                Bitmap decoded=null;
                try {
                    java.io.File photo=new java.io.File(requestedPath);
                    if(photo.isFile()&&photo.length()>0L){
                        BitmapFactory.Options bounds=new BitmapFactory.Options();
                        bounds.inJustDecodeBounds=true;
                        BitmapFactory.decodeFile(requestedPath,bounds);
                        if(bounds.outWidth>0&&bounds.outHeight>0){
                            // Keep enough pixels on the shorter side for the square center-crop.
                            int sourceShortSide=Math.min(bounds.outWidth,bounds.outHeight);
                            int sample=1;
                            while(sourceShortSide/(sample*2)>=target)sample*=2;
                            BitmapFactory.Options options=new BitmapFactory.Options();
                            options.inSampleSize=sample;
                            decoded=BitmapFactory.decodeFile(requestedPath,options);
                        }
                    }
                }catch(RuntimeException ignored){decoded=null;}
                final Bitmap result=decoded;
                MAIN_HANDLER.post(()->{
                    // A stale decode must never clear the current request or replace
                    // a newer avatar after rapid profile/chat switching.
                    if(requestedGeneration!=loadGeneration){
                        // A stale result is not cached; it may still be referenced by no view.
                        if(result!=null&&!result.isRecycled())result.recycle();
                        return;
                    }
                    if(requestedPath.equals(loadingPath))loadingPath="";
                    if(requestedPath.equals(photoPath)&&result!=null&&!result.isRecycled()){
                        BITMAP_CACHE.put(cacheKey(requestedPath),result);
                        bitmap=result;
                        loadedPath=requestedPath;
                        invalidate();
                    }else if(result!=null&&!result.isRecycled())result.recycle();
                });
            });
            }
        }
        this.fallback = fallback == null ? "" : fallback;
        this.online = online;
        this.hasStory = hasStory;
        this.storyViewed = storyViewed;
        this.panelColor = panelColor;
        int pixels = dp(this.requestedSize);
        if (getLayoutParams() == null) {
            setLayoutParams(new android.view.ViewGroup.LayoutParams(pixels, pixels));
        } else if (getLayoutParams().width != pixels || getLayoutParams().height != pixels) {
            getLayoutParams().width = pixels;
            getLayoutParams().height = pixels;
            requestLayout();
        }
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth();
        float height = getHeight();
        float size = Math.min(width, height);
        float centerX = width / 2f;
        float centerY = height / 2f;
        float ringWidth = dp(3f);
        float inset = hasStory ? dp(3.5f) : 0f;
        float radius = size / 2f - (hasStory ? ringWidth + inset : 0f);
        if (radius <= 0f) return;

        canvas.save();
        clipPath.reset();
        clipPath.addCircle(centerX, centerY, radius, Path.Direction.CW);
        canvas.clipPath(clipPath);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(AVATAR_COLORS[(int) Math.abs(identity % AVATAR_COLORS.length)]);
        canvas.drawCircle(centerX, centerY, radius, paint);

        if (bitmap != null && !bitmap.isRecycled()) {
            // Center-crop profile photos instead of stretching portrait/landscape images.
            int bitmapWidth = bitmap.getWidth();
            int bitmapHeight = bitmap.getHeight();
            if (bitmapWidth > bitmapHeight) {
                int cropLeft = (bitmapWidth - bitmapHeight) / 2;
                source.set(cropLeft, 0, cropLeft + bitmapHeight, bitmapHeight);
            } else {
                int cropTop = (bitmapHeight - bitmapWidth) / 2;
                source.set(0, cropTop, bitmapWidth, cropTop + bitmapWidth);
            }
            destination.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius);
            paint.setColor(Color.WHITE);
            canvas.drawBitmap(bitmap, source, destination, paint);
        } else if (!fallback.isEmpty()) {
            paint.setShader(null);
            paint.setColor(Color.WHITE);
            paint.setTypeface(android.graphics.Typeface.create(
                    android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(dp(requestedSize / 3f));
            Paint.FontMetrics metrics = paint.getFontMetrics();
            canvas.drawText(fallback, centerX,
                    centerY - (metrics.ascent + metrics.descent) / 2f, paint);
        }
        canvas.restore();

        if (hasStory) {
            paint.setShader(ShaderSweep(centerX, centerY,
                    storyViewed ? new int[]{Color.rgb(120, 130, 141), Color.rgb(120, 130, 141)}
                            : STORY_COLORS));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(ringWidth);
            canvas.drawCircle(centerX, centerY, size / 2f - ringWidth / 2f, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
        }

        if (online) {
            float outer = dp(requestedSize / 8f);
            float x = centerX + size / 2f - outer;
            float y = centerY + size / 2f - outer;
            paint.setColor(Color.rgb(53, 199, 89));
            canvas.drawCircle(x, y, outer, paint);
            paint.setColor(panelColor);
            canvas.drawCircle(x, y, Math.max(0f, outer - dp(2f)), paint);
            paint.setColor(Color.rgb(53, 199, 89));
            canvas.drawCircle(x, y, Math.max(0f, outer - dp(4f)), paint);
        }
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
    }

    private static Shader ShaderSweep(float x, float y, int[] colors) {
        return new android.graphics.SweepGradient(x, y, colors, null);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

}
