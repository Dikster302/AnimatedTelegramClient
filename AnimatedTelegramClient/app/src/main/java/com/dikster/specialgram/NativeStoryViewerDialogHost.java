package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;
import androidx.lifecycle.LifecycleOwner;

/** Native dialog host for the full-screen Telegram-style story viewer. */
public final class NativeStoryViewerDialogHost extends FrameLayout {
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
    private final Dialog dialog;
    private final NativeStoryViewerView viewer;
    private Listener listener;
    private LifecycleOwner lifecycleOwner;
    private LifecycleEventObserver lifecycleObserver;
    private boolean dismissing;

    public NativeStoryViewerDialogHost(Context context,TgStory story,String ownerAvatarPath,
            int position,int count,boolean ownStory,Listener listener){
        super(context);this.listener=listener;setVisibility(INVISIBLE);
        viewer=new NativeStoryViewerView(context,story,ownerAvatarPath,position,count,ownStory,bridge());
        dialog=new Dialog(context,android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.setContentView(viewer);
        if(context instanceof LifecycleOwner){
            lifecycleOwner=(LifecycleOwner)context;
            lifecycleObserver=(source,event)->{
                if(event==Lifecycle.Event.ON_PAUSE)viewer.onHostPause();
                else if(event==Lifecycle.Event.ON_RESUME)viewer.onHostResume();
                else if(event==Lifecycle.Event.ON_DESTROY)dismiss();
            };
            lifecycleOwner.getLifecycle().addObserver(lifecycleObserver);
        }
        dialog.setOnDismissListener(d->{
            removeLifecycleObserver();
            if(this.listener!=null)this.listener.onDismiss();
        });
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(new ColorDrawable(Color.BLACK));
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            WindowManager.LayoutParams params=window.getAttributes();
            params.width=WindowManager.LayoutParams.MATCH_PARENT;
            params.height=WindowManager.LayoutParams.MATCH_PARENT;
            params.gravity=Gravity.FILL;
            window.setAttributes(params);
            android.view.View decor=window.getDecorView();
            decor.setAlpha(0f);decor.setScaleX(.985f);decor.setScaleY(.985f);
            decor.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(190L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).withLayer().start();
        }
    }

    public void update(TgStory story,String ownerAvatarPath,int position,int count,
                       boolean ownStory,Listener callback){
        listener=callback;
        viewer.update(story,ownerAvatarPath,position,count,ownStory,bridge());
    }

    public void dismiss(){
        if(!dialog.isShowing()){removeLifecycleObserver();return;}
        if(dismissing)return;
        dismissing=true;
        Window window=dialog.getWindow();
        android.view.View decor=window==null?null:window.getDecorView();
        if(decor==null){dialog.dismiss();return;}
        decor.animate().cancel();
        decor.animate().alpha(0f).scaleX(.985f).scaleY(.985f).setDuration(135L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .withLayer().withEndAction(dialog::dismiss).start();
    }

    private void removeLifecycleObserver(){
        if(lifecycleOwner!=null&&lifecycleObserver!=null){
            lifecycleOwner.getLifecycle().removeObserver(lifecycleObserver);
            lifecycleObserver=null;
            lifecycleOwner=null;
        }
    }

    private NativeStoryViewerView.Listener bridge(){
        return new NativeStoryViewerView.Listener(){
            @Override public void onDismiss(){dismiss();}
            @Override public void onPrevious(){if(listener!=null)listener.onPrevious();}
            @Override public void onNext(){if(listener!=null)listener.onNext();}
            @Override public void onReact(String emoji){if(listener!=null)listener.onReact(emoji);}
            @Override public void onViewers(){if(listener!=null)listener.onViewers();}
            @Override public void onDelete(){if(listener!=null)listener.onDelete();}
            @Override public void onSetPrivacy(int privacyMode){
                if(listener!=null)listener.onSetPrivacy(privacyMode);
            }
            @Override public void onTogglePostedToProfile(boolean posted){
                if(listener!=null)listener.onTogglePostedToProfile(posted);
            }
            @Override public void onEditCaption(){
                if(listener!=null)listener.onEditCaption();
            }
            @Override public void onManageAlbums(){
                if(listener!=null)listener.onManageAlbums();
            }
            @Override public void onReply(String text){if(listener!=null)listener.onReply(text);}
        };
    }

    @Override protected void onDetachedFromWindow(){
        dismiss();
        super.onDetachedFromWindow();
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
