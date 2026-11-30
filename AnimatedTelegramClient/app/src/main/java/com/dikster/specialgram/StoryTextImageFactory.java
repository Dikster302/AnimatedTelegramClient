package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.File;
import java.io.FileOutputStream;

/** Rasterizes a styled text story into Telegram's portrait story canvas. */
public final class StoryTextImageFactory {
    private static final int WIDTH=1080,HEIGHT=1920;
    private static final int[][] PALETTES={
            {0xFF542B8A,0xFF211044},
            {0xFF1266A8,0xFF102C57},
            {0xFFB63D78,0xFF52204F},
            {0xFF30343B,0xFF090B10}
    };
    private StoryTextImageFactory(){}

    public static File create(Context context,String text,int background,int font)throws Exception{
        String value=text==null?"":text.trim();
        if(value.isEmpty())throw new IllegalArgumentException("Введите текст истории");
        if(value.length()>200)throw new IllegalArgumentException("Текст истории не должен превышать 200 символов");
        int palette=Math.max(0,Math.min(PALETTES.length-1,background));
        int type=Math.max(0,Math.min(2,font));
        Bitmap bitmap=Bitmap.createBitmap(WIDTH,HEIGHT,Bitmap.Config.ARGB_8888);
        try{
            Canvas canvas=new Canvas(bitmap);
            Paint backdrop=new Paint(Paint.ANTI_ALIAS_FLAG);
            backdrop.setShader(new LinearGradient(0,0,WIDTH,HEIGHT,
                    PALETTES[palette][0],PALETTES[palette][1],Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,WIDTH,HEIGHT,backdrop);

            TextPaint textPaint=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
            textPaint.setColor(0xFFFFFFFF);
            textPaint.setTypeface(Typeface.create(type==1?"serif":type==2?"monospace":"sans-serif-medium",
                    Typeface.NORMAL));
            textPaint.setShadowLayer(5f,0f,2f,0x55000000);
            int size=68;
            StaticLayout layout=build(value,textPaint,size);
            while(layout.getHeight()>1180&&size>38){
                size-=2;layout=build(value,textPaint,size);
            }
            float left=(WIDTH-840f)/2f;
            float top=(HEIGHT-layout.getHeight())/2f;
            canvas.save();
            canvas.translate(left,top);
            layout.draw(canvas);
            canvas.restore();

            File output=new File(context.getCacheDir(),"specialgram_story_text_"+System.currentTimeMillis()+".jpg");
            try(FileOutputStream stream=new FileOutputStream(output)){
                if(!bitmap.compress(Bitmap.CompressFormat.JPEG,94,stream))
                    throw new IllegalStateException("Не удалось сохранить текстовую историю");
                stream.flush();
            }
            return output;
        }finally{
            bitmap.recycle();
        }
    }

    private static StaticLayout build(String text,TextPaint paint,int size){
        paint.setTextSize(size);
        return StaticLayout.Builder.obtain(text,0,text.length(),paint,840)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .setLineSpacing(10f,1.05f)
                .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
                .build();
    }
}
