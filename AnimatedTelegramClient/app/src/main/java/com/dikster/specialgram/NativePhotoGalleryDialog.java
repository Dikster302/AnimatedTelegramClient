package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.graphics.BitmapFactory;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import androidx.exifinterface.media.ExifInterface;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Color;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Full-screen, swipeable Telegram-style profile photo gallery. */
public final class NativePhotoGalleryDialog {
    private static final ExecutorService IMAGE_LOADER=Executors.newFixedThreadPool(2);
    private static final Handler MAIN_HANDLER=new Handler(Looper.getMainLooper());
    // Optional callback is supplied only by the owner's profile gallery.
    public interface OnMakeMainListener { void onMakeMain(String path); }
    private NativePhotoGalleryDialog(){ }

    public static void show(Context context,List<String> source,int initialIndex){
        show(context,source,initialIndex,null);
    }

    public static void show(Context context,List<String> source,int initialIndex,OnMakeMainListener makeMainListener){
        List<String> paths=new ArrayList<>();
        if(source!=null)for(String path:source)
            if(path!=null&&!path.trim().isEmpty()&&new File(path).isFile())paths.add(path);
        if(paths.isEmpty())return;
        Dialog dialog=new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout root=new FrameLayout(context);
        root.setBackgroundColor(Color.BLACK);
        ImageView image=new ImageView(context);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(image,new FrameLayout.LayoutParams(-1,-1));
        final int[] index={Math.max(0,Math.min(initialIndex,paths.size()-1))};
        final Runnable[] render=new Runnable[1];
        LinearLayout top=new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(context,12),dp(context,28),dp(context,12),dp(context,8));
        TextView back=new TextView(context);back.setText("‹");back.setTextSize(34);back.setContentDescription("Закрыть галерею");back.setBackground(SpecialgramUi.ripple(context,0x33FFFFFF,Color.TRANSPARENT,24f));
        back.setTextColor(Color.WHITE);back.setGravity(Gravity.CENTER);
        top.addView(back,new LinearLayout.LayoutParams(dp(context,48),dp(context,48)));
        TextView counter=new TextView(context);counter.setTextColor(Color.WHITE);
        counter.setTextSize(15);counter.setGravity(Gravity.CENTER);
        top.addView(counter,new LinearLayout.LayoutParams(0,dp(context,48),1f));
        TextView makeMain=new TextView(context);
        makeMain.setText("Сделать основной");makeMain.setTextColor(Color.WHITE);
        makeMain.setTextSize(12);makeMain.setGravity(Gravity.CENTER);
        makeMain.setContentDescription("Установить эту фотографию основной");
        makeMain.setVisibility(makeMainListener==null?View.GONE:View.VISIBLE);
        makeMain.setPadding(dp(context,8),0,dp(context,8),0);
        makeMain.setBackground(SpecialgramUi.ripple(context,0x33FFFFFF,0x2233B5E5,18f));
        top.addView(makeMain,new LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT,dp(context,48)));
        makeMain.setOnClickListener(v->{
            if(makeMainListener!=null&&index[0]>=0&&index[0]<paths.size()){
                makeMainListener.onMakeMain(paths.get(index[0]));
                dialog.dismiss();
            }
        });
        root.addView(top,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        // Explicit edge controls complement the swipe and edge-tap gestures.
        TextView previous=new TextView(context);
        previous.setText("‹");previous.setTextColor(Color.WHITE);previous.setTextSize(38);
        previous.setGravity(Gravity.CENTER);previous.setContentDescription("Предыдущая фотография");
        previous.setVisibility(paths.size()>1?View.VISIBLE:View.GONE);
        previous.setBackground(SpecialgramUi.ripple(context,0x33FFFFFF,0x44000000,28f));
        FrameLayout.LayoutParams previousParams=new FrameLayout.LayoutParams(
                dp(context,48),dp(context,68),Gravity.CENTER_VERTICAL|Gravity.LEFT);
        previousParams.leftMargin=dp(context,8);root.addView(previous,previousParams);
        TextView nextButton=new TextView(context);
        nextButton.setText("›");nextButton.setTextColor(Color.WHITE);nextButton.setTextSize(38);
        nextButton.setGravity(Gravity.CENTER);nextButton.setContentDescription("Следующая фотография");
        nextButton.setVisibility(paths.size()>1?View.VISIBLE:View.GONE);
        nextButton.setBackground(SpecialgramUi.ripple(context,0x33FFFFFF,0x44000000,28f));
        FrameLayout.LayoutParams nextParams=new FrameLayout.LayoutParams(
                dp(context,48),dp(context,68),Gravity.CENTER_VERTICAL|Gravity.RIGHT);
        nextParams.rightMargin=dp(context,8);root.addView(nextButton,nextParams);
        previous.setOnClickListener(v->{
            if(index[0]<=0||render[0]==null)return;
            index[0]--;
            image.animate().alpha(.25f).setDuration(75L).withEndAction(render[0]).start();
        });
        nextButton.setOnClickListener(v->{
            if(index[0]>=paths.size()-1||render[0]==null)return;
            index[0]++;
            image.animate().alpha(.25f).setDuration(75L).withEndAction(render[0]).start();
        });
        dialog.setContentView(root);
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawableResource(android.R.color.black);
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.setStatusBarColor(Color.BLACK);window.setNavigationBarColor(Color.BLACK);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
        }
        final int[] renderedIndex={-1};
        final int[] requestToken={0};
        final Bitmap[] displayedBitmap={null};
        final android.view.VelocityTracker[] gestureVelocity={null};
        render[0]=()->{
            renderedIndex[0]=index[0];
            String path=paths.get(index[0]);
            int token=++requestToken[0];
            counter.setText((index[0]+1)+"/"+paths.size());
            image.setImageDrawable(null);
            if(displayedBitmap[0]!=null&&!displayedBitmap[0].isRecycled())
                displayedBitmap[0].recycle();
            displayedBitmap[0]=null;
            int maxDimension=Math.max(context.getResources().getDisplayMetrics().widthPixels,
                    context.getResources().getDisplayMetrics().heightPixels)*2;
            IMAGE_LOADER.execute(()->{
                Bitmap decoded=null;
                try{decoded=decodeGalleryImage(path,maxDimension);}
                catch(RuntimeException ignored){decoded=null;}
                final Bitmap result=decoded;
                MAIN_HANDLER.post(()->{
                    if(token==requestToken[0]&&dialog.isShowing()){
                        if(result!=null&&!result.isRecycled()){
                            displayedBitmap[0]=result;
                            image.setImageBitmap(result);
                        }else image.setContentDescription("Не удалось загрузить фотографию");
                        image.setAlpha(1f);
                    }else if(result!=null&&!result.isRecycled())result.recycle();
                });
            });
        };
        dialog.setOnDismissListener(ignored->{
            if(gestureVelocity[0]!=null){gestureVelocity[0].recycle();gestureVelocity[0]=null;}
            requestToken[0]++;
            image.setImageDrawable(null);
            if(displayedBitmap[0]!=null&&!displayedBitmap[0].isRecycled())
                displayedBitmap[0].recycle();
            displayedBitmap[0]=null;
        });
        final boolean[] closing={false};
        Runnable closeGallery=()->{
            if(closing[0])return;
            closing[0]=true;
            root.animate().alpha(.22f).translationY(dp(context,110)).setDuration(145L)
                    .withLayer().withEndAction(dialog::dismiss).start();
        };
        back.setOnClickListener(v->closeGallery.run());
        float[] start={0f,0f};
        root.setOnTouchListener((v,event)->{
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                if(gestureVelocity[0]!=null)gestureVelocity[0].recycle();
                gestureVelocity[0]=android.view.VelocityTracker.obtain();
                gestureVelocity[0].addMovement(event);
                start[0]=event.getX();start[1]=event.getY();
                image.animate().cancel();
                if(renderedIndex[0]!=index[0])render[0].run();
                image.setTranslationX(0f);image.setTranslationY(0f);image.setAlpha(1f);
                return true;
            }
            if(gestureVelocity[0]!=null&&action!=MotionEvent.ACTION_DOWN)gestureVelocity[0].addMovement(event);
            if(action==MotionEvent.ACTION_MOVE){
                float dx=event.getX()-start[0],dy=event.getY()-start[1];
                if(dy>dp(context,10)&&dy>Math.abs(dx)*1.15f){
                    image.setTranslationY(Math.min(dp(context,170),dy*.62f));
                    image.setAlpha(Math.max(.52f,1f-dy/Math.max(1f,root.getHeight()*1.7f)));
                }else if(Math.abs(dx)>dp(context,12)&&Math.abs(dx)>Math.abs(dy)){
                    float width=Math.max(1f,root.getWidth());
                    image.setTranslationX(Math.max(-width*.88f,Math.min(width*.88f,dx)));
                    image.setAlpha(Math.max(.66f,1f-Math.abs(dx)/width*.34f));
                }
                return true;
            }
            if(action==MotionEvent.ACTION_CANCEL){
                if(gestureVelocity[0]!=null){gestureVelocity[0].recycle();gestureVelocity[0]=null;}
                image.animate().translationX(0f).translationY(0f).alpha(1f).setDuration(170L).withLayer().start();
                return true;
            }
            if(action==MotionEvent.ACTION_UP){
                float velocityX=0f,velocityY=0f;
                if(gestureVelocity[0]!=null){
                    gestureVelocity[0].computeCurrentVelocity(1000);
                    velocityX=gestureVelocity[0].getXVelocity();velocityY=gestureVelocity[0].getYVelocity();
                    gestureVelocity[0].recycle();gestureVelocity[0]=null;
                }
                float dx=event.getX()-start[0],dy=event.getY()-start[1];
                if((dy>dp(context,80)||(dy>dp(context,42)&&velocityY>=850f))&&dy>Math.abs(dx)*1.15f){
                    closeGallery.run();
                    return true;
                }
                float galleryWidth=Math.max(1f,root.getWidth());
                boolean horizontalSwipe=Math.abs(dx)>Math.abs(dy)
                        &&(Math.abs(dx)>=galleryWidth*.22f
                        ||(Math.abs(dx)>=galleryWidth*.14f
                        &&((dx<0&&velocityX<=-850f)||(dx>0&&velocityX>=850f))));
                if(horizontalSwipe){
                    int next=index[0]+(dx<0?1:-1);
                    float width=galleryWidth;
                    if(next<0||next>=paths.size()){
                        image.animate().translationX(0f).translationY(0f).alpha(1f).setDuration(180L)
                                .setInterpolator(new android.view.animation.PathInterpolator(.22f,.72f,.18f,1f)).withLayer().start();
                        return true;
                    }
                    final int targetIndex=next;
                    index[0]=targetIndex;
                    image.animate().translationX(dx<0?-width:width).alpha(.55f)
                            .setDuration(125L).withLayer().withEndAction(()->{
                                index[0]=targetIndex;render[0].run();
                                image.setTranslationX(dx<0?width:-width);
                                image.setTranslationY(0f);
                                image.animate().translationX(0f).translationY(0f).alpha(1f).setDuration(190L)
                                        .setInterpolator(new android.view.animation.PathInterpolator(.22f,.72f,.18f,1f)).withLayer().start();
                            }).start();
                    return true;
                }
                if(Math.abs(dx)<dp(context,24)&&Math.abs(dy)<dp(context,24)){
                    int next=index[0];
                    if(start[0]<root.getWidth()*.28f)next--;
                    else if(start[0]>root.getWidth()*.72f)next++;
                    else return true;
                    if(next<0||next>=paths.size())return true;
                    index[0]=next;render[0].run();
                    image.setTranslationX(0f);image.setTranslationY(0f);image.setAlpha(1f);
                    return true;
                }
                image.animate().translationX(0f).translationY(0f).alpha(1f).setDuration(170L).withLayer().start();
                return true;
            }
            return true;
        });
        dialog.show();
        if(window!=null)window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
        render[0].run();
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(root);
    }

    private static android.graphics.Bitmap decodeGalleryImage(String path,int displayMax){
        BitmapFactory.Options bounds=new BitmapFactory.Options();
        bounds.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(path,bounds);
        if(bounds.outWidth<=0||bounds.outHeight<=0)return null;
        int sample=1;
        while(Math.max(bounds.outWidth/sample,bounds.outHeight/sample)>displayMax
                &&sample<=1<<29)sample*=2;
        Bitmap decoded=null;
        // Very large camera photos can still exceed the available heap even
        // after the display-size estimate; retry with progressively smaller
        // decodes instead of crashing the gallery.
        while(decoded==null){
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inSampleSize=sample;
            try{
                decoded=BitmapFactory.decodeFile(path,options);
                if(decoded==null)return null;
            }catch(OutOfMemoryError exhausted){
                if(sample>=1<<29)return null;
                sample*=2;
            }
        }
        int orientation=ExifInterface.ORIENTATION_NORMAL;
        try{
            ExifInterface exif=new ExifInterface(path);
            orientation=exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
        }catch(Exception ignored){}
        Matrix transform=new Matrix();
        switch(orientation){
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                transform.setScale(-1f,1f);break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                transform.setRotate(180f);break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                transform.setScale(1f,-1f);break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                transform.setRotate(90f);transform.postScale(-1f,1f);break;
            case ExifInterface.ORIENTATION_ROTATE_90:
                transform.setRotate(90f);break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                transform.setRotate(270f);transform.postScale(-1f,1f);break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                transform.setRotate(270f);break;
            default:return decoded;
        }
        try{
            Bitmap oriented=Bitmap.createBitmap(decoded,0,0,decoded.getWidth(),
                    decoded.getHeight(),transform,true);
            if(oriented!=decoded&&!decoded.isRecycled())decoded.recycle();
            return oriented;
        }catch(RuntimeException|OutOfMemoryError failure){return decoded;}
    }

    private static int dp(Context context,int value){
        return Math.round(value*context.getResources().getDisplayMetrics().density);
    }
}
