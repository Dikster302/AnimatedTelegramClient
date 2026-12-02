package com.dikster.specialgram;

import android.app.Dialog;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import androidx.exifinterface.media.ExifInterface;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.ClipData;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileOutputStream;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Full-screen native profile and dedicated Telegram-style QR page. */
public final class NativeProfileDialogHost extends FrameLayout {
    public interface SectionCallback { void onResult(List<TgMessage> messages,long nextFromMessageId); }
    public interface Listener {
        void onClose();
        void onToggleMute(TgChat chat, boolean muted);
        void onSetUserBlocked(TgProfile profile, boolean blocked);
        void onOpenGiftCatalog(TgProfile profile);
        void onLoadProfileSection(TgChat chat,String tab,long fromMessageId,SectionCallback callback);
        void onOpenMedia(TgMessage message);
        void onDownloadMedia(TgMessage message);
        void onOpenLink(String url);
        void onCall(long userId);
        void onVideoCall(long userId);
    }
    private final Dialog dialog;
    private Dialog qrDialog;
    private final Listener listener;
    /** Prevents duplicate close animations while the dialog is being dismissed. */
    private boolean dismissing;
    private TgChat currentChat;
    private TgProfile currentProfile;
    private List<TgMessage> currentMessages=Collections.emptyList();
    private final Map<String,List<TgMessage>> sectionCache=new HashMap<>();
    private final Map<String,Long> sectionCursors=new HashMap<>();
    private final Map<String,Boolean> sectionHasMore=new HashMap<>();
    private final Map<String,Long> sectionRequestTokens=new HashMap<>();
    // Monotonic across profile switches so an old response cannot collide
    // with a new request after the per-profile map has been cleared.
    private long nextSectionRequestToken=0L;
    private final Set<String> loadingTabs=new HashSet<>();
    private final Set<String> loadingMoreTabs=new HashSet<>();
    private final Set<String> failedTabs=new HashSet<>();
    private final Set<String> failedMoreTabs=new HashSet<>();
    // Pagination failures keep the last valid page visible and retryable.
    private ScrollView profileScroll;
    private int textColor,mutedColor,accentColor,panelColor;
    private String activeTab="Медиа";
    private FrameLayout photoViewer;
    private ImageView photoViewerImage;
    private TextView photoViewerCounter;
    private List<String> photoViewerPaths=Collections.emptyList();
    private int photoViewerIndex;
    private int photoLoadToken;
    private Bitmap photoViewerBitmap;
    // Retain the profile avatar view and its decoded bitmap across TDLib profile updates.
    private NativeAvatarView profileAvatarView;
    private android.view.VelocityTracker photoViewerVelocity;
    private static final ExecutorService PROFILE_PHOTO_LOADER=Executors.newFixedThreadPool(2);
    private static final Handler MAIN_HANDLER=new Handler(Looper.getMainLooper());

    public NativeProfileDialogHost(Context context,TgChat chat,TgProfile profile,List<TgMessage> messages,
            int text,int muted,int accent,int panel,Listener listener){
        super(context);
        this.listener=listener;
        dialog=new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(this);
        dialog.setOnDismissListener(d->{
            // Close the nested QR page together with its owning profile.
            Dialog activeQr=qrDialog;
            qrDialog=null;
            if(activeQr!=null&&activeQr.isShowing())activeQr.dismiss();
            // A dismissed profile must not retain decoded full-screen photos or accept
            // late image-loader callbacks into a dead dialog hierarchy.
            photoLoadToken++;
            if(photoViewerVelocity!=null){photoViewerVelocity.recycle();photoViewerVelocity=null;}
            if(photoViewerImage!=null)photoViewerImage.setImageDrawable(null);
            if(photoViewerBitmap!=null&&!photoViewerBitmap.isRecycled())photoViewerBitmap.recycle();
            photoViewerBitmap=null;
            photoViewer=null;photoViewerImage=null;photoViewerCounter=null;
            profileAvatarView=null;
            removeAllViews();
            if(this.listener!=null)this.listener.onClose();
        });
        update(chat,profile,messages,text,muted,accent,panel);
        Window w=dialog.getWindow();
        if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND|WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(Color.TRANSPARENT);w.setNavigationBarColor(panelLayer(panelColor,0xE8));
            WindowManager.LayoutParams windowParams=w.getAttributes();windowParams.dimAmount=0.18f;w.setAttributes(windowParams);
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}
        dialog.show();
        if(w!=null)w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
        setAlpha(0f);setTranslationY(dp(18));setScaleX(.985f);setScaleY(.985f);
        animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(230L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f))
                .withLayer().start();
        requestSection(activeTab);
    }

    public void update(TgChat chat,TgProfile profile,List<TgMessage> messages,int text,int muted,int accent,int panel){
        List<TgMessage> nextMessages=messages==null?Collections.emptyList():new ArrayList<>(messages);
        boolean chatChanged=currentChat==null||currentChat.getId()!=chat.getId();
        if(chatChanged){
            // Never reuse the previous person's decoded avatar while the new
            // profile photo is loading; keep reuse only for updates to this chat.
            profileAvatarView=null;
            if(qrDialog!=null){
                Dialog previousQr=qrDialog;
                qrDialog=null;
                if(previousQr.isShowing())previousQr.dismiss();
            }
            sectionCache.clear();sectionCursors.clear();sectionHasMore.clear();
            sectionRequestTokens.clear();loadingTabs.clear();loadingMoreTabs.clear();failedTabs.clear();failedMoreTabs.clear();
        }
        boolean profileChanged=currentChat==null||!currentChat.equals(chat)
                ||!sameProfileContent(currentProfile,profile)
                ||textColor!=text||mutedColor!=muted||accentColor!=accent||panelColor!=panel;
        boolean messagesChanged=!currentMessages.equals(nextMessages);
        currentChat=chat;currentProfile=profile;currentMessages=nextMessages;textColor=text;mutedColor=muted;
        accentColor=accent;panelColor=panel;
        mergeCurrentMessagesIntoSectionCache(nextMessages);
        if(profileChanged){
            if(chatChanged){
                // Never leave the previous person's profile or photo viewer
                // underneath a newly selected profile target.
                if(photoViewer!=null)closePhotoViewer();
                render();
                requestSection(activeTab);
            }else if(photoViewer==null){
                render();
            }else{
                photoViewerPaths=availableProfilePhotos();
                if(photoViewerPaths.isEmpty())closePhotoViewer();
                else{
                    photoViewerIndex=Math.min(photoViewerIndex,photoViewerPaths.size()-1);
                    showPhotoAt(photoViewerIndex,1);
                }
            }
        }else if(messagesChanged&&"Медиа".equals(activeTab)&&photoViewer==null){
            // The profile header and avatar do not depend on every incoming message.
            // Rebuild only the media section when it is actually visible.
            render();
        }
    }


    private void mergeCurrentMessagesIntoSectionCache(List<TgMessage> latestMessages){
        if(sectionCache.isEmpty()||latestMessages==null||latestMessages.isEmpty())return;
        Map<Long,TgMessage> latestById=new HashMap<>();
        for(TgMessage message:latestMessages)if(message!=null)latestById.put(message.getId(),message);
        for(Map.Entry<String,List<TgMessage>> entry:sectionCache.entrySet()){
            List<TgMessage> cached=entry.getValue();
            if(cached==null||cached.isEmpty())continue;
            List<TgMessage> merged=null;
            for(int i=0;i<cached.size();i++){
                TgMessage previous=cached.get(i);
                TgMessage latest=previous==null?null:latestById.get(previous.getId());
                if(latest!=null&&!latest.equals(previous)){
                    if(merged==null)merged=new ArrayList<>(cached);
                    merged.set(i,latest);
                }
            }
            if(merged!=null)entry.setValue(merged);
        }
    }

    private boolean sameProfileContent(TgProfile first,TgProfile second){
        // Photo-path updates are real profile changes: the gallery must refresh
        // when TDLib finishes downloading an additional profile photo. The avatar
        // view itself is retained across render(), so comparing paths away is
        // unnecessary and leaves the visible photo list stale.
        return first==null||second==null?first==second:first.equals(second);
    }

    private void render(){
        int previousScrollY=profileScroll==null?0:profileScroll.getScrollY();
        int previousTabsScrollX=0;
        if(profileScroll!=null){
            View previousTabs=profileScroll.findViewWithTag("profile_section_tabs");
            if(previousTabs instanceof HorizontalScrollView)
                previousTabsScrollX=previousTabs.getScrollX();
        }
        removeAllViews();
        setBackgroundColor(panelColor | 0xFF000000);
        LinearLayout page=new LinearLayout(getContext());
        page.setOrientation(LinearLayout.VERTICAL);
        addView(page,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout top=new LinearLayout(getContext());
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(14),dp(8)+statusBarHeight(),dp(14),dp(8));
        TextView back=label("‹",textColor,32,true);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription("Закрыть профиль");
        back.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,22f));
        top.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        back.setOnClickListener(v->dismiss());
        TextView title=label("Профиль",textColor,18,true);
        top.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
        FrameLayout qr=new FrameLayout(getContext());
        NativeActionGlyphView qrGlyph=new NativeActionGlyphView(getContext(),NativeActionGlyphView.QR,accentColor);
        qr.addView(qrGlyph,new FrameLayout.LayoutParams(dp(25),dp(25),Gravity.CENTER));
        qr.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,panelLayer(accentColor,0x20),14f));
        qr.setFocusable(true);qr.setClickable(true);
        top.addView(qr,new LinearLayout.LayoutParams(dp(44),dp(48)));
        qr.setContentDescription("Показать QR-код");
        qr.setOnClickListener(v->showQr());
        page.addView(top);

        ScrollView scroll=new ScrollView(getContext());
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        profileScroll=scroll;
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=new LinearLayout(getContext());
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18),dp(10),dp(18),dp(26));
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        scroll.addView(body);

        String name=profileName();
        String avatarPath=currentProfile!=null&&!empty(currentProfile.getAvatarPath())
                ?currentProfile.getAvatarPath():currentChat.getAvatarPath();
        if(profileAvatarView==null){
            profileAvatarView=new NativeAvatarView(getContext(),avatarPath,first(name),
                    currentChat.getId(),100,currentProfile!=null&&currentProfile.isOnline(),false,false,panelColor);
        }else{
            profileAvatarView.update(avatarPath,first(name),currentChat.getId(),100,
                    currentProfile!=null&&currentProfile.isOnline(),false,false,panelColor);
        }
        NativeAvatarView avatar=profileAvatarView;
        if(avatar.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup)avatar.getParent()).removeView(avatar);
        avatar.setContentDescription("Открыть фотографии профиля. Нажмите или потяните вниз, чтобы открыть первое фото");
        avatar.setFocusable(true);
        avatar.setClickable(true);
        avatar.setOnClickListener(v->showPhotoViewer());
        avatar.setOnTouchListener(new View.OnTouchListener(){
            float downX,downY;
            boolean pulling;
            @Override public boolean onTouch(View view,android.view.MotionEvent event){
                switch(event.getActionMasked()){
                    case android.view.MotionEvent.ACTION_DOWN:
                        downX=event.getX();downY=event.getY();pulling=false;
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE:{
                        float dx=event.getX()-downX,dy=event.getY()-downY;
                        if(dy>dp(8)&&dy>Math.abs(dx)*1.15f)pulling=true;
                        if(pulling){
                            view.setTranslationY(Math.min(dp(30),Math.max(0f,dy*.28f)));
                            return true;
                        }
                        return true;
                    }
                    case android.view.MotionEvent.ACTION_UP:{
                        float dx=event.getX()-downX,dy=event.getY()-downY;
                        boolean open=pulling&&dy>=dp(28)&&dy>Math.abs(dx);
                        view.animate().translationY(0f).setDuration(150L).start();
                        pulling=false;
                        if(open)showPhotoViewer();
                        else if(Math.abs(dx)<dp(12)&&Math.abs(dy)<dp(12))view.performClick();
                        return true;
                    }
                    case android.view.MotionEvent.ACTION_CANCEL:
                        pulling=false;
                        view.animate().translationY(0f).setDuration(150L).start();
                        return true;
                    default:return true;
                }
            }
        });
        body.addView(avatar,new LinearLayout.LayoutParams(dp(100),dp(100)));
        TextView nameView=label(name,textColor,18,true);
        nameView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams np=wrap();np.topMargin=dp(10);body.addView(nameView,np);

        String status=currentProfile==null?"Загружаем информацию…":currentProfile.getStatus();
        TextView statusView=label(status,currentProfile!=null&&currentProfile.isOnline()?0xFF35C759:mutedColor,14,true);
        statusView.setGravity(Gravity.CENTER);
        body.addView(statusView,wrap());

        if(currentProfile!=null&&currentProfile.isPremium())
            body.addView(centerLabel("✦ Telegram Premium",0xFFB58CFF,13,true,8));
        if(currentProfile!=null&&currentProfile.isVerified())
            body.addView(centerLabel("✓ Подтверждённый аккаунт",accentColor,13,true,4));

        LinearLayout actions=new LinearLayout(getContext());
        actions.setGravity(Gravity.CENTER);
        actions.setPadding(0,dp(20),0,dp(18));
        String[] actionNames={"Чат",currentChat.isMuted()?"Включить звук":"Отключить звук",
                "Звонок","Видеозвонок","Подарок"};
        String[] glyphs={"▤","♫","☎","▣","🎁"};
        for(int i=0;i<actionNames.length;i++){
            final int index=i;
            LinearLayout action=new LinearLayout(getContext());
            action.setOrientation(LinearLayout.VERTICAL);
            action.setGravity(Gravity.CENTER);
            action.setFocusable(true);
            action.setClickable(true);
            action.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,14f));
            action.setContentDescription(actionNames[i]);
            LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(0,LayoutParams.WRAP_CONTENT,1);
            ap.leftMargin=dp(3);ap.rightMargin=dp(3);
            boolean canCall=index==2&&currentProfile!=null&&currentProfile.canBeCalled()
                    &&currentProfile.getUserId()>0L;
            boolean canVideoCall=index==3&&currentProfile!=null&&currentProfile.canBeCalled()
                    &&currentProfile.supportsVideoCalls()&&currentProfile.getUserId()>0L;
            if((index==2&&!canCall)||(index==3&&!canVideoCall)){
                action.setAlpha(0.48f);action.setClickable(false);
                action.setFocusable(false);
                action.setContentDescription(index==3?"Видеозвонки недоступны для этого пользователя":
                        "Звонки недоступны для этого пользователя");
            }
            actions.addView(action,ap);
            TextView icon=label(glyphs[i],accentColor,22,true);
            icon.setGravity(Gravity.CENTER);
            icon.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,panelLayer(accentColor,0x22),17f));
            action.addView(icon,new LinearLayout.LayoutParams(dp(54),dp(54)));
            boolean unavailable=(index==2&&!canCall)||(index==3&&!canVideoCall);
            TextView caption=label(unavailable?"Недоступно":actionNames[i],
                    unavailable?mutedColor:textColor,12,true);
            caption.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams cp=wrap();cp.topMargin=dp(6);action.addView(caption,cp);
            action.setOnClickListener(v->{
                if(index==0)dismiss();
                else if(index==1){if(listener!=null)listener.onToggleMute(currentChat,!currentChat.isMuted());}
                else if(index==2){
                    if(listener!=null&&canCall)listener.onCall(currentProfile.getUserId());
                }else if(index==3){
                    if(listener!=null&&canVideoCall)listener.onVideoCall(currentProfile.getUserId());
                }else if(index==4){if(listener!=null)listener.onOpenGiftCatalog(currentProfile);}
            });
            if((index==2&&!canCall)||(index==3&&!canVideoCall))action.setEnabled(false);
        }
        body.addView(actions);

        if(currentProfile!=null&&currentProfile.getUserId()>0L){
            boolean blocked=currentProfile.isBlocked();
            TextView blockUser=label(blocked?"Разблокировать пользователя":"Заблокировать пользователя",
                    blocked?accentColor:0xFFFF6B6B,14,true);
            blockUser.setGravity(Gravity.CENTER);
            blockUser.setPadding(dp(16),dp(14),dp(16),dp(14));
            blockUser.setBackground(SpecialgramUi.ripple(getContext(),0x22FF6B6B,0x101A1A1A,12f));
            blockUser.setFocusable(true);
            blockUser.setClickable(true);
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,LayoutParams.WRAP_CONTENT);
            bp.leftMargin=dp(4);bp.rightMargin=dp(4);bp.bottomMargin=dp(14);
            body.addView(blockUser,bp);
            blockUser.setOnClickListener(v->{
                boolean nextBlocked=!currentProfile.isBlocked();
                String action=nextBlocked?"Заблокировать":"Разблокировать";
                String message=nextBlocked
                        ?"Пользователь не сможет отправлять вам сообщения и звонить."
                        :"Пользователь снова сможет отправлять вам сообщения.";
                new AlertDialog.Builder(getContext())
                        .setTitle(action+" пользователя?")
                        .setMessage(message)
                        .setNegativeButton("Отмена",null)
                        .setPositiveButton(action,(dialog,which)->{
                            if(listener!=null)listener.onSetUserBlocked(currentProfile,nextBlocked);
                        }).show();
            });
        }

        LinearLayout info=cardColumn();
        if(currentProfile!=null&&!empty(currentProfile.getPhone()))
            addInfo(info,"Телефон",formatPhone(currentProfile.getPhone()));
        if(currentProfile!=null&&!empty(currentProfile.getUsername()))
            addInfo(info,"Имя пользователя","@"+currentProfile.getUsername());
        if(currentProfile!=null&&!empty(currentProfile.getBio()))
            addInfo(info,"О себе",currentProfile.getBio());
        if(currentProfile!=null&&!empty(currentProfile.getBirthdate())){
            addInfo(info,"День рождения",currentProfile.getBirthdate());
            String age=calculateAge(currentProfile.getBirthdate());
            if(!age.isEmpty())addInfo(info,"Возраст",age);
        }
        if(currentProfile!=null&&currentProfile.getCommonGroups()>0)
            addInfo(info,"Общие группы",String.valueOf(currentProfile.getCommonGroups()));
        long profileId=currentProfile!=null&&currentProfile.getUserId()>0L?currentProfile.getUserId():currentChat.getId();
        addInfo(info,"ID",String.valueOf(profileId));
        body.addView(info,wrap());

        TextView tabsTitle=label("Материалы",textColor,17,true);
        LinearLayout.LayoutParams tp=wrap();tp.topMargin=dp(22);tp.bottomMargin=dp(10);body.addView(tabsTitle,tp);
        HorizontalScrollView tabsScroll=new HorizontalScrollView(getContext());
        tabsScroll.setTag("profile_section_tabs");
        tabsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs=new LinearLayout(getContext());tabs.setGravity(Gravity.CENTER_VERTICAL);
        tabsScroll.addView(tabs);
        String[] names={"Подарки","Медиа","Файлы","Ссылки","Музыка","Голосовые","Видеокружки","GIF","Закреплённые"};
        for(String tab:names){
            boolean selected=tab.equals(activeTab);
            TextView chip=label(tab,selected?Color.WHITE:textColor,13,true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(14),dp(10),dp(14),dp(10));
            chip.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,selected?accentColor:(isLightColor(textColor)?0x10000000:0x22FFFFFF),18f));
            chip.setFocusable(true);chip.setClickable(true);
            chip.setContentDescription("Раздел профиля: "+tab+(selected?", выбран":""));
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,dp(48));
            cp.rightMargin=dp(7);tabs.addView(chip,cp);
            chip.setOnClickListener(v->{
                com.dikster.specialgram.anim.SpecialgramAnimations.animateTabSelection(chip);
                activeTab=tab;
                render();
                // Bring the selected section into view instead of preserving an
                // unrelated scroll offset from the previous profile section.
                if(profileScroll!=null){
                    profileScroll.post(()->{
                        View selectedContent=findViewWithTag("profile_section_content");
                        if(selectedContent!=null&&profileScroll!=null)
                            profileScroll.smoothScrollTo(0,Math.max(0,selectedContent.getTop()-dp(18)));
                    });
                }
                requestSection(tab);
            });
        }
        body.addView(tabsScroll,new LinearLayout.LayoutParams(-1,dp(48)));
        LinearLayout contentCard=cardColumn();
        contentCard.setTag("profile_section_content");
        List<TgMessage> sectionMessages=messagesForTab(activeTab);
        if(loadingTabs.contains(activeTab)){
            TextView loading=label("Загружаем материалы…",mutedColor,13,false);
            loading.setGravity(Gravity.CENTER);loading.setPadding(dp(12),dp(22),dp(12),dp(22));
            contentCard.addView(loading,wrap());
        }else if(failedTabs.contains(activeTab)){
            TextView error=label("Не удалось загрузить этот раздел",mutedColor,13,false);
            error.setGravity(Gravity.CENTER);error.setPadding(dp(12),dp(18),dp(12),dp(8));
            contentCard.addView(error,wrap());
            TextView retry=label("Повторить",accentColor,14,true);
            retry.setGravity(Gravity.CENTER);retry.setPadding(dp(18),dp(10),dp(18),dp(10));
            retry.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,panelLayer(accentColor,0x20),18f));
            retry.setFocusable(true);retry.setClickable(true);
            retry.setOnClickListener(v->{
                String retryTab=activeTab;
                failedTabs.remove(retryTab);failedMoreTabs.remove(retryTab);sectionCache.remove(retryTab);
                sectionCursors.remove(retryTab);sectionHasMore.remove(retryTab);
                requestSection(retryTab);
            });
            contentCard.addView(retry,wrap());
        }else if("Подарки".equals(activeTab)&&currentProfile!=null&&!currentProfile.getGifts().isEmpty()){
            TextView hint=label("Подарки в профиле · "+currentProfile.getGiftCount(),mutedColor,11,false);
            LinearLayout.LayoutParams hintParams=wrap();hintParams.leftMargin=dp(14);hintParams.topMargin=dp(10);
            contentCard.addView(hint,hintParams);
            for(int i=0;i<currentProfile.getGifts().size();i++){
                TextView item=label(currentProfile.getGifts().get(i),textColor,14,false);
                item.setMaxLines(4);item.setPadding(dp(14),dp(12),dp(14),dp(12));
                contentCard.addView(item,wrap());
                if(i<currentProfile.getGifts().size()-1){View divider=new View(getContext());divider.setBackgroundColor(profileDividerColor());
                    contentCard.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));}
            }
        }else if("Подарки".equals(activeTab)&&currentProfile!=null&&currentProfile.getGiftCount()>0){
            TextView emptyText=label("В профиле указано подарков: "+currentProfile.getGiftCount()+". Список пока недоступен.",mutedColor,13,false);
            emptyText.setGravity(Gravity.CENTER);emptyText.setPadding(dp(12),dp(16),dp(12),dp(16));
            contentCard.addView(emptyText,wrap());
        }else if(sectionMessages.isEmpty()){
            TextView emptyText=label(emptyTextFor(activeTab),mutedColor,13,false);
            emptyText.setGravity(Gravity.CENTER);
            emptyText.setPadding(dp(16),dp(22),dp(16),dp(22));
            contentCard.addView(emptyText,wrap());
        }else{
            TextView hint=label("Материалы из переписки · "+sectionMessages.size(),mutedColor,11,false);
            LinearLayout.LayoutParams hintParams=wrap();hintParams.leftMargin=dp(14);hintParams.topMargin=dp(10);
            contentCard.addView(hint,hintParams);
            List<String> sectionPhotoPaths=new ArrayList<>();
            Map<Long,Integer> sectionPhotoIndices=new HashMap<>();
            for(TgMessage candidate:sectionMessages){
                if(candidate==null||!candidate.getMediaKind().toLowerCase(java.util.Locale.ROOT).contains("photo"))continue;
                String candidatePath=!empty(candidate.getPhotoPath())?candidate.getPhotoPath():candidate.getMediaPath();
                if(!empty(candidatePath)&&new File(candidatePath).isFile()){
                    sectionPhotoIndices.put(candidate.getId(),sectionPhotoPaths.size());
                    sectionPhotoPaths.add(candidatePath);
                }
            }
            int count=sectionMessages.size();
            for(int i=0;i<count;i++){
                TgMessage message=sectionMessages.get(i);
                String preview=!empty(message.getMediaName())?message.getMediaName():
                        !empty(message.getText())?message.getText():mediaLabel(message.getMediaKind());
                String photoPath="Медиа".equals(activeTab)&&message.getMediaKind().toLowerCase(java.util.Locale.ROOT).contains("photo")
                        ?(!empty(message.getPhotoPath())?message.getPhotoPath():message.getMediaPath()):"";
                LinearLayout itemRow=new LinearLayout(getContext());
                itemRow.setGravity(Gravity.CENTER_VERTICAL);
                itemRow.setPadding(dp(12),dp(9),dp(12),dp(9));
                if(!empty(photoPath)&&new File(photoPath).isFile()){
                    ImageView thumb=new ImageView(getContext());
                    thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    thumb.setBackground(round(profileDividerColor(),10));
                    itemRow.addView(thumb,new LinearLayout.LayoutParams(dp(58),dp(58)));
                    loadProfileThumbnail(thumb,photoPath);
                    itemRow.setFocusable(true);itemRow.setClickable(true);
                    itemRow.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,10f));
                    itemRow.setContentDescription("Открыть фотографию из переписки");
                    int photoIndex=sectionPhotoIndices.getOrDefault(message.getId(),0);
                    itemRow.setOnClickListener(v->showPhotoViewer(sectionPhotoPaths,photoIndex));
                }else{
                    TextView icon=label(mediaLabel(message.getMediaKind()),accentColor,12,true);
                    icon.setGravity(Gravity.CENTER);
                    icon.setBackground(round(profileDividerColor(),10));
                    itemRow.addView(icon,new LinearLayout.LayoutParams(dp(58),dp(58)));
                }
                TextView item=label(preview,textColor,14,false);
                item.setMaxLines(2);
                LinearLayout.LayoutParams textParams=new LinearLayout.LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
                textParams.leftMargin=dp(12);
                itemRow.addView(item,textParams);
                String localMediaPath=message.getMediaPath();
                if(empty(localMediaPath)&&("videonote".equalsIgnoreCase(message.getMediaKind())
                        ||"video_note".equalsIgnoreCase(message.getMediaKind())))
                    localMediaPath=message.getVideoPath();
                File localFile=empty(localMediaPath)?null:new File(localMediaPath);
                boolean localReady=localFile!=null&&localFile.isFile()&&localFile.length()>0L;
                String mediaKind=message.getMediaKind();
                boolean hasMedia=!empty(mediaKind)&&!"text".equalsIgnoreCase(mediaKind)
                        &&!"none".equalsIgnoreCase(mediaKind);
                if(empty(photoPath)&&localReady){
                    itemRow.setFocusable(true);itemRow.setClickable(true);
                    itemRow.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,10f));
                    itemRow.setContentDescription("Открыть файл: "+preview);
                    itemRow.setOnClickListener(v->{
                        if(listener!=null)listener.onOpenMedia(message);
                    });
                }else if("Ссылки".equals(activeTab)){
                    String linkUrl=extractProfileUrl(message.getText());
                    if(!empty(linkUrl)){
                        itemRow.setFocusable(true);itemRow.setClickable(true);
                        itemRow.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,10f));
                        itemRow.setContentDescription("Открыть ссылку: "+linkUrl);
                        itemRow.setOnClickListener(v->{if(listener!=null)listener.onOpenLink(linkUrl);});
                    }
                }else if(hasMedia){
                    // Every media type must remain actionable, not just deferred videos.
                    // TDLib can provide a remote file first and a local path only after download.
                    TextView download=label("↓",accentColor,17,true);
                    download.setGravity(Gravity.CENTER);
                    download.setContentDescription("Загрузить: "+preview);
                    itemRow.addView(download,new LinearLayout.LayoutParams(dp(42),dp(42)));
                    itemRow.setFocusable(true);itemRow.setClickable(true);
                    itemRow.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,10f));
                    itemRow.setContentDescription("Загрузить файл: "+preview);
                    itemRow.setOnClickListener(v->{
                        if(listener!=null)listener.onDownloadMedia(message);
                    });
                }
                contentCard.addView(itemRow,wrap());
                if(i<count-1){View divider=new View(getContext());divider.setBackgroundColor(profileDividerColor());
                    contentCard.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));}
            }
        }
        if(sectionHasMore.getOrDefault(activeTab,false)){
            TextView more=label(loadingMoreTabs.contains(activeTab)?"Загружаем…":
                    failedMoreTabs.contains(activeTab)?"Повторить загрузку":"Загрузить ещё",
                    accentColor,13,true);
            more.setGravity(Gravity.CENTER);
            more.setPadding(dp(14),dp(12),dp(14),dp(12));
            if(!loadingMoreTabs.contains(activeTab)){
                more.setFocusable(true);more.setClickable(true);
                more.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,12f));
                more.setOnClickListener(v->{
                    String retryTab=activeTab;
                    failedMoreTabs.remove(retryTab);
                    loadMoreSection(retryTab);
                });
            }
            contentCard.addView(more,wrap());
        }
        LinearLayout.LayoutParams emptyParams=wrap();emptyParams.topMargin=dp(10);
        body.addView(contentCard,emptyParams);
        final int restoreScrollY=previousScrollY;
        final int restoreTabsScrollX=previousTabsScrollX;
        scroll.post(()->{
            scroll.scrollTo(0,restoreScrollY);
            View restoredTabs=scroll.findViewWithTag("profile_section_tabs");
            if(restoredTabs instanceof HorizontalScrollView)
                restoredTabs.scrollTo(restoreTabsScrollX,0);
        });
    }

    private void loadProfileThumbnail(ImageView target,String path){
        // A row may be rebound while decoding is in progress; only the matching path may win.
        target.setTag(path);
        PROFILE_PHOTO_LOADER.execute(()->{
            Bitmap bitmap=null;
            try{
                BitmapFactory.Options bounds=new BitmapFactory.Options();
                bounds.inJustDecodeBounds=true;
                BitmapFactory.decodeFile(path,bounds);
                if(bounds.outWidth>0&&bounds.outHeight>0){
                    BitmapFactory.Options options=new BitmapFactory.Options();
                    int sample=1;
                    int targetSize=dp(116);
                    while(bounds.outWidth/(sample*2)>=targetSize
                            ||bounds.outHeight/(sample*2)>=targetSize)sample*=2;
                    options.inSampleSize=sample;
                    bitmap=BitmapFactory.decodeFile(path,options);
                }
            }catch(OutOfMemoryError memoryError){
                if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();
                bitmap=null;
            }catch(RuntimeException ignored){
                if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();
                bitmap=null;
            }
            final Bitmap result=bitmap;
            MAIN_HANDLER.post(()->{
                if(target.isAttachedToWindow()&&path.equals(target.getTag())
                        &&result!=null&&!result.isRecycled())target.setImageBitmap(result);
                else if(result!=null&&!result.isRecycled())result.recycle();
            });
        });
    }

    private List<String> availableProfilePhotos(){
        List<String> result=new ArrayList<>();
        // The currently displayed Telegram avatar is always photo 1 in the viewer.
        String primary=currentProfile!=null?currentProfile.getAvatarPath()
                :currentChat==null?"":currentChat.getAvatarPath();
        appendUniquePhoto(result,primary);
        if(currentProfile!=null){
            for(String path:currentProfile.getPhotoPaths())appendUniquePhoto(result,path);
        }
        if(result.isEmpty()&&currentChat!=null)appendUniquePhoto(result,currentChat.getAvatarPath());
        return result;
    }

    private void appendUniquePhoto(List<String> destination,String path){
        if(destination==null||empty(path)||!new File(path).isFile())return;
        try{
            String canonical=new File(path).getCanonicalPath();
            for(String existing:destination){
                if(existing!=null&&canonical.equals(new File(existing).getCanonicalPath()))return;
            }
        }catch(Exception ignored){if(destination.contains(path))return;}
        destination.add(path);
    }

    private void showPhotoViewer(){
        showPhotoViewer(availableProfilePhotos(),0);
    }

    private void showPhotoViewer(List<String> paths,int initialIndex){
        if(photoViewer!=null)return;
        photoViewerPaths=paths==null?Collections.emptyList():new ArrayList<>(paths);
        if(photoViewerPaths.isEmpty()){
            Toast.makeText(getContext(),"Фотографии профиля ещё загружаются",Toast.LENGTH_SHORT).show();
            return;
        }
        photoViewerIndex=Math.max(0,Math.min(initialIndex,photoViewerPaths.size()-1));
        photoViewer=new FrameLayout(getContext());
        photoViewer.setBackgroundColor(Color.BLACK);
        ImageView image=new ImageView(getContext());
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        photoViewerImage=image;
        photoViewer.addView(image,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout top=new LinearLayout(getContext());
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(12),statusBarHeight()+dp(8),dp(12),dp(8));
        TextView back=label("‹",Color.WHITE,32,true);back.setGravity(Gravity.CENTER);
        top.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        back.setContentDescription("Вернуться к профилю");
        back.setBackground(SpecialgramUi.ripple(getContext(),0x33FFFFFF,Color.TRANSPARENT,22f));
        back.setOnClickListener(v->closePhotoViewer());
        photoViewerCounter=label("",Color.WHITE,15,true);
        photoViewerCounter.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams counterParams=new LinearLayout.LayoutParams(0,dp(42),1f);
        top.addView(photoViewerCounter,counterParams);
        photoViewer.addView(top,new FrameLayout.LayoutParams(-1,LayoutParams.WRAP_CONTENT,Gravity.TOP));
        // Keep explicit controls available for accessibility in addition to swipe navigation.
        if(photoViewerPaths.size()>1){
            TextView previous=label("‹",Color.WHITE,38,true);
            previous.setGravity(Gravity.CENTER);
            previous.setContentDescription("Предыдущее фото профиля");
            previous.setBackground(SpecialgramUi.ripple(getContext(),0x33FFFFFF,0x44202A35,28f));
            previous.setFocusable(true);previous.setClickable(true);
            FrameLayout.LayoutParams previousParams=new FrameLayout.LayoutParams(dp(46),dp(58),
                    Gravity.LEFT|Gravity.CENTER_VERTICAL);
            previousParams.leftMargin=dp(10);
            photoViewer.addView(previous,previousParams);
            previous.setOnClickListener(v->showPhotoAt(photoViewerIndex-1,-1));

            TextView next=label("›",Color.WHITE,38,true);
            next.setGravity(Gravity.CENTER);
            next.setContentDescription("Следующее фото профиля");
            next.setBackground(SpecialgramUi.ripple(getContext(),0x33FFFFFF,0x44202A35,28f));
            next.setFocusable(true);next.setClickable(true);
            FrameLayout.LayoutParams nextParams=new FrameLayout.LayoutParams(dp(46),dp(58),
                    Gravity.RIGHT|Gravity.CENTER_VERTICAL);
            nextParams.rightMargin=dp(10);
            photoViewer.addView(next,nextParams);
            next.setOnClickListener(v->showPhotoAt(photoViewerIndex+1,1));
        }
        photoViewer.setOnTouchListener(new View.OnTouchListener(){
            float startX,startY;
            boolean draggingDown,draggingHorizontal;
            @Override public boolean onTouch(View view,android.view.MotionEvent event){
                int action=event.getActionMasked();
                if(action==android.view.MotionEvent.ACTION_DOWN){
                    if(photoViewerVelocity!=null)photoViewerVelocity.recycle();
                    photoViewerVelocity=android.view.VelocityTracker.obtain();photoViewerVelocity.addMovement(event);
                    startX=event.getX();startY=event.getY();draggingDown=false;draggingHorizontal=false;
                    if(photoViewerImage!=null){photoViewerImage.animate().cancel();photoViewerImage.setTranslationX(0f);photoViewerImage.setTranslationY(0f);photoViewerImage.setAlpha(1f);}
                    return true;
                }
                if(photoViewerVelocity!=null&&action!=android.view.MotionEvent.ACTION_DOWN)photoViewerVelocity.addMovement(event);
                if(action==android.view.MotionEvent.ACTION_MOVE){
                    float dx=event.getX()-startX,dy=event.getY()-startY;
                    if(dy>dp(8)&&dy>Math.abs(dx)*1.1f)draggingDown=true;
                    else if(Math.abs(dx)>dp(8)&&Math.abs(dx)>Math.abs(dy)*1.1f)draggingHorizontal=true;
                    if(photoViewerImage!=null&&draggingDown){
                        float offset=Math.max(0f,dy);
                        photoViewerImage.setTranslationY(offset*.62f);
                        photoViewerImage.setAlpha(Math.max(.58f,1f-offset/Math.max(1f,getHeight()*1.5f)));
                    }else if(photoViewerImage!=null&&draggingHorizontal){
                        float width=Math.max(1f,photoViewer.getWidth());
                        photoViewerImage.setTranslationX(Math.max(-width*.88f,Math.min(width*.88f,dx)));
                        photoViewerImage.setAlpha(Math.max(.66f,1f-Math.abs(dx)/width*.34f));
                    }
                    return true;
                }
                if(action==android.view.MotionEvent.ACTION_UP){
                    float velocityX=0f,velocityY=0f;
                    if(photoViewerVelocity!=null){
                        photoViewerVelocity.computeCurrentVelocity(1000);velocityX=photoViewerVelocity.getXVelocity();velocityY=photoViewerVelocity.getYVelocity();
                        photoViewerVelocity.recycle();photoViewerVelocity=null;
                    }
                    float dx=event.getX()-startX,dy=event.getY()-startY;
                    if(draggingDown){
                        if(dy>dp(100)||(dy>dp(48)&&velocityY>=850f))closePhotoViewer();
                        else if(photoViewerImage!=null)photoViewerImage.animate().translationY(0f).alpha(1f)
                                .setDuration(190L).setInterpolator(new android.view.animation.PathInterpolator(.22f,.72f,.18f,1f)).withLayer().start();
                        draggingDown=false;draggingHorizontal=false;return true;
                    }
                    if(draggingHorizontal){
                        float width=Math.max(1f,photoViewer.getWidth());
                        int direction=dx<0?1:-1;
                        int target=photoViewerIndex+direction;
                        boolean fling=(dx<0&&velocityX<=-850f)||(dx>0&&velocityX>=850f);
                        if((Math.abs(dx)>=width*.22f||(Math.abs(dx)>=width*.14f&&fling))
                                &&target>=0&&target<photoViewerPaths.size()){
                            if(photoViewerImage!=null){photoViewerImage.setTranslationX(0f);photoViewerImage.setAlpha(1f);}
                            showPhotoAt(target,direction);
                        }else if(photoViewerImage!=null){
                            photoViewerImage.animate().translationX(0f).alpha(1f).setDuration(180L)
                                    .setInterpolator(new android.view.animation.PathInterpolator(.22f,.72f,.18f,1f)).withLayer().start();
                        }
                        draggingHorizontal=false;return true;
                    }
                    if(Math.abs(dx)>dp(42)&&Math.abs(dx)>Math.abs(dy))showPhotoAt(photoViewerIndex+(dx<0?1:-1),dx<0?1:-1);
                    else if(Math.abs(dx)<dp(24)&&Math.abs(dy)<dp(24)&&startX<getWidth()*.28f)showPhotoAt(photoViewerIndex-1,-1);
                    else if(Math.abs(dx)<dp(24)&&Math.abs(dy)<dp(24)&&startX>getWidth()*.72f)showPhotoAt(photoViewerIndex+1,1);
                    return true;
                }
                if(action==android.view.MotionEvent.ACTION_CANCEL){
                    if(photoViewerVelocity!=null){photoViewerVelocity.recycle();photoViewerVelocity=null;}
                    if(photoViewerImage!=null)photoViewerImage.animate().translationX(0f).translationY(0f).alpha(1f)
                            .setDuration(170L).setInterpolator(new android.view.animation.PathInterpolator(.22f,.72f,.18f,1f)).withLayer().start();
                    draggingDown=false;draggingHorizontal=false;return true;
                }
                return true;
            }
        });
        addView(photoViewer,new FrameLayout.LayoutParams(-1,-1));
        showPhotoAt(photoViewerIndex,1);
        photoViewer.setAlpha(0f);photoViewer.animate().alpha(1f).setDuration(180L).withLayer().start();
    }

    private void showPhotoAt(int next,int direction){
        if(photoViewer==null||photoViewerPaths.isEmpty())return;
        int count=photoViewerPaths.size();
        if(next<0||next>=count)return;
        int target=next;
        if(photoViewerImage==null)return;
        // Advance the logical index immediately so rapid consecutive swipes do not
        // calculate from the previous photo while the 90 ms transition is running.
        photoViewerIndex=target;
        // Invalidate an in-flight decode as soon as navigation starts, not after
        // the outgoing-image animation. Otherwise a stale photo can flash in
        // during the 90 ms transition when the user swipes quickly.
        int token=++photoLoadToken;
        photoViewerImage.animate().cancel();
        photoViewerImage.animate().translationX(direction*dp(24)).alpha(.35f).setDuration(90L).withLayer()
                .withEndAction(()->{
                    if(photoViewer==null||token!=photoLoadToken)return;
                    photoViewerIndex=target;
                    String path=photoViewerPaths.get(target);
                    photoViewerImage.setImageDrawable(null);
                    if(photoViewerBitmap!=null&&!photoViewerBitmap.isRecycled())photoViewerBitmap.recycle();
                    photoViewerBitmap=null;
                    photoViewerCounter.setText((target+1)+"/"+count);
                    int targetWidth=Math.max(1,getResources().getDisplayMetrics().widthPixels);
                    int targetHeight=Math.max(1,getResources().getDisplayMetrics().heightPixels);
                    PROFILE_PHOTO_LOADER.execute(()->{
                        Bitmap decoded=null;
                        try{
                            BitmapFactory.Options bounds=new BitmapFactory.Options();
                            bounds.inJustDecodeBounds=true;
                            BitmapFactory.decodeFile(path,bounds);
                            if(bounds.outWidth>0&&bounds.outHeight>0){
                                int sample=1;
                                // Downsample when either dimension exceeds the
                                // viewport. Requiring both dimensions to be large leaves
                                // panoramic or very tall photos needlessly full-sized.
                                while(bounds.outWidth/(sample*2)>=targetWidth
                                        ||bounds.outHeight/(sample*2)>=targetHeight)sample*=2;
                                BitmapFactory.Options options=new BitmapFactory.Options();
                                options.inSampleSize=sample;
                                decoded=BitmapFactory.decodeFile(path,options);
                                if(decoded!=null){
                                    int orientation=ExifInterface.ORIENTATION_NORMAL;
                                    try{
                                        orientation=new ExifInterface(path).getAttributeInt(
                                                ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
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
                                            transform.setRotate(-90f);transform.postScale(-1f,1f);break;
                                        case ExifInterface.ORIENTATION_ROTATE_270:
                                            transform.setRotate(270f);break;
                                        default:break;
                                    }
                                    if(!transform.isIdentity()){
                                        Bitmap oriented=Bitmap.createBitmap(decoded,0,0,
                                                decoded.getWidth(),decoded.getHeight(),transform,true);
                                        if(oriented!=decoded)decoded.recycle();
                                        decoded=oriented;
                                    }
                                }
                            }
                        }catch(OutOfMemoryError memoryError){
                            if(decoded!=null&&!decoded.isRecycled())decoded.recycle();
                            decoded=null;
                        }catch(Exception ignored){
                            if(decoded!=null&&!decoded.isRecycled())decoded.recycle();
                            decoded=null;
                        }
                        final Bitmap result=decoded;
                        MAIN_HANDLER.post(()->{
                            if(token==photoLoadToken&&photoViewer!=null&&photoViewerImage!=null){
                                if(result!=null&&!result.isRecycled()){
                                    photoViewerBitmap=result;
                                    photoViewerImage.setImageBitmap(result);
                                }else{
                                    photoViewerImage.setContentDescription("Не удалось загрузить фотографию");
                                }
                                photoViewerImage.setTranslationX(-direction*dp(24));
                                photoViewerImage.animate().translationX(0f).alpha(1f).setDuration(190L)
                                        .setInterpolator(new android.view.animation.DecelerateInterpolator()).withLayer().start();
                            }else if(result!=null&&!result.isRecycled())result.recycle();
                        });
                    });
                }).start();
    }

    private void closePhotoViewer(){
        if(photoViewer==null)return;
        FrameLayout closing=photoViewer;
        ImageView closingImage=photoViewerImage;
        photoViewer=null;photoViewerImage=null;photoViewerCounter=null;
        photoLoadToken++;
        // Detach the bitmap from ImageView before recycling it; the closing
        // overlay remains on screen for its fade-out animation.
        if(closingImage!=null)closingImage.setImageDrawable(null);
        if(photoViewerBitmap!=null&&!photoViewerBitmap.isRecycled())photoViewerBitmap.recycle();
        photoViewerBitmap=null;
        closing.animate().alpha(0f).setDuration(150L).withLayer().withEndAction(()->{
            if(closing.getParent()==NativeProfileDialogHost.this)removeView(closing);
        }).start();
    }

    private void showQr(){
        if(qrDialog!=null&&qrDialog.isShowing())return;
        String username=currentProfile==null?"":currentProfile.getUsername();
        String address=!empty(username)?"https://t.me/"+username:
                currentProfile!=null&&currentProfile.getUserId()>0
                        ?"tg://user?id="+currentProfile.getUserId()
                        :"tg://openmessage?chat_id="+currentChat.getId();
        Bitmap bitmap=makeQr(address);
        if(bitmap==null){Toast.makeText(getContext(),"Не удалось создать QR-код",Toast.LENGTH_SHORT).show();return;}
        Dialog activeQrDialog=new Dialog(getContext());
        qrDialog=activeQrDialog;
        ImageView qrImage=new ImageView(getContext());
        activeQrDialog.setOnDismissListener(d->{
            if(qrDialog==activeQrDialog)qrDialog=null;
            qrImage.setImageDrawable(null);
            if(!bitmap.isRecycled())bitmap.recycle();
        });
        LinearLayout page=new LinearLayout(getContext());page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18),dp(14)+statusBarHeight(),dp(18),dp(18));
        page.setBackground(round(panelLayer(isLightColor(panelColor)?0xFFF4F6F8:0xFF171C22,0xE8),dp(0)));
        activeQrDialog.setContentView(page);
        LinearLayout top=new LinearLayout(getContext());top.setGravity(Gravity.CENTER_VERTICAL);
        TextView qrTitle=label("QR-код профиля",mutedColor,14,true);
        qrTitle.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        top.addView(qrTitle,new LinearLayout.LayoutParams(0,dp(48),1));
        TextView close=label("×",textColor,28,false);close.setGravity(Gravity.CENTER);
        top.addView(close,new LinearLayout.LayoutParams(dp(42),dp(48)));
        close.setContentDescription("Закрыть QR-код");
        close.setBackground(SpecialgramUi.ripple(getContext(),isLightColor(textColor)?0x18000000:0x33FFFFFF,Color.TRANSPARENT,22f));
        close.setOnClickListener(v->activeQrDialog.dismiss());page.addView(top);

        page.addView(new View(getContext()),new LinearLayout.LayoutParams(-1,0,1f));
        ImageView image=qrImage;image.setImageBitmap(bitmap);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setPadding(dp(20),dp(20),dp(20),dp(20));image.setBackground(round(Color.WHITE,dp(22)));
        LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,dp(280));
        ip.topMargin=dp(12);page.addView(image,ip);
        TextView handle=label(empty(username)?"ID · "+currentChat.getId():"@"+username,Color.BLACK,25,true);
        handle.setGravity(Gravity.CENTER);
        handle.setPadding(dp(12),dp(20),dp(12),dp(20));
        handle.setBackground(round(Color.WHITE,dp(22)));
        LinearLayout.LayoutParams hp=wrap();hp.topMargin=dp(12);page.addView(handle,hp);

        page.addView(new View(getContext()),new LinearLayout.LayoutParams(1,0,1f));
        LinearLayout bottom=new LinearLayout(getContext());bottom.setGravity(Gravity.CENTER_VERTICAL);
        TextView scan=label("Сканировать",textColor,13,true);
        TextView share=label("Поделиться",textColor,13,true);
        TextView save=label("Скачать",textColor,13,true);
        TextView[] qrActions={scan,share,save};
        for(TextView action:qrActions){
            LinearLayout.LayoutParams actionParams=new LinearLayout.LayoutParams(0,dp(54),1f);
            actionParams.leftMargin=dp(3);actionParams.rightMargin=dp(3);
            bottom.addView(action,actionParams);
            action.setGravity(Gravity.CENTER);
            action.setFocusable(true);action.setClickable(true);
            action.setBackground(SpecialgramUi.ripple(getContext(),
                    isLightColor(textColor)?0x18000000:0x33FFFFFF,
                    isLightColor(textColor)?0xFFE9EEF4:0xFF202832,12f));
        }
        page.addView(bottom);
        scan.setOnClickListener(v->NativeQrCodeDialog.scan(getContext()));
        share.setOnClickListener(v->shareQr(bitmap,address));
        save.setOnClickListener(v->saveQr(bitmap));
        Window w=qrDialog.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(Color.TRANSPARENT);w.setNavigationBarColor(panelLayer(isLightColor(panelColor)?0xFFF4F6F8:0xFF171C22,0xE8));
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);}
        activeQrDialog.show();
        if(w!=null)w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(page);
    }

    private Bitmap makeQr(String value){
        try{
            BitMatrix matrix=new MultiFormatWriter().encode(value,BarcodeFormat.QR_CODE,640,640);
            Bitmap bitmap=Bitmap.createBitmap(640,640,Bitmap.Config.ARGB_8888);
            for(int y=0;y<640;y++)for(int x=0;x<640;x++)
                bitmap.setPixel(x,y,matrix.get(x,y)?Color.BLACK:Color.WHITE);
            return bitmap;
        }catch(OutOfMemoryError memoryError){return null;}
        catch(Exception e){return null;}
    }

    private void shareQr(Bitmap bitmap,String profileAddress){
        File directory=new File(getContext().getCacheDir(),"outgoing_media");
        if(!directory.exists()&&!directory.mkdirs()){
            Toast.makeText(getContext(),"Не удалось подготовить QR-код",Toast.LENGTH_SHORT).show();return;
        }
        File file=new File(directory,"specialgram_profile_"+currentChat.getId()+".png");
        try(FileOutputStream out=new FileOutputStream(file)){
            if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))throw new IllegalStateException("PNG encode failed");
            Uri uri=FileProvider.getUriForFile(getContext(),getContext().getPackageName()+".fileprovider",file);
            Intent send=new Intent(Intent.ACTION_SEND);send.setType("image/png");
            send.putExtra(Intent.EXTRA_STREAM,uri);send.putExtra(Intent.EXTRA_TEXT,profileAddress);
            send.setClipData(ClipData.newUri(getContext().getContentResolver(),"QR-код профиля",uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getContext().startActivity(Intent.createChooser(send,"Поделиться QR-кодом"));
        }catch(Exception e){
            Toast.makeText(getContext(),"Не удалось поделиться QR-кодом",Toast.LENGTH_SHORT).show();
        }
    }
    private int profileDividerColor(){
        return isLightColor(textColor)?0x22000000:0x22FFFFFF;
    }
    private boolean isLightColor(int color){
        double r=Color.red(color)/255.0,g=Color.green(color)/255.0,b=Color.blue(color)/255.0;
        return (0.2126*r+0.7152*g+0.0722*b)>0.58;
    }
    private int panelLayer(int color,int opacity){
        int sourceAlpha=Color.alpha(panelColor);
        int alpha=(sourceAlpha*(opacity&0xFF))/255;
        return (color&0x00FFFFFF)|(alpha<<24);
    }
    private void saveQr(Bitmap bitmap){
        if(Build.VERSION.SDK_INT<29){
            Toast.makeText(getContext(),"Сохранение в галерею доступно на Android 10 и новее",Toast.LENGTH_LONG).show();
            return;
        }
        Uri savedUri=null;
        try{
            ContentValues values=new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME,
                    "specialgram_qr_"+currentChat.getId()+"_"+System.currentTimeMillis()+".png");
            values.put(MediaStore.Images.Media.MIME_TYPE,"image/png");
            values.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/Specialgram");
            values.put(MediaStore.Images.Media.IS_PENDING,1);
            savedUri=getContext().getContentResolver().insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
            if(savedUri==null)throw new IllegalStateException("MediaStore unavailable");
            try(OutputStream out=getContext().getContentResolver().openOutputStream(savedUri,"w")){
                if(out==null)throw new IllegalStateException("Output unavailable");
                if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))
                    throw new IllegalStateException("PNG encode failed");
                out.flush();
            }
            ContentValues publish=new ContentValues();
            publish.put(MediaStore.Images.Media.IS_PENDING,0);
            if(getContext().getContentResolver().update(savedUri,publish,null,null)<=0)
                throw new IllegalStateException("Could not publish QR image");
            Toast.makeText(getContext(),"QR-код сохранён в галерею",Toast.LENGTH_SHORT).show();
        }catch(Exception error){
            if(savedUri!=null){
                try{getContext().getContentResolver().delete(savedUri,null,null);}
                catch(RuntimeException ignored){}
            }
            Toast.makeText(getContext(),"Не удалось сохранить QR-код",Toast.LENGTH_SHORT).show();
        }
    }


    private static String extractProfileUrl(String value){
        if(value==null||value.trim().isEmpty())return "";
        java.util.regex.Matcher matcher=android.util.Patterns.WEB_URL.matcher(value);
        if(!matcher.find())return "";
        String candidate=matcher.group();
        while(!candidate.isEmpty()&&".,;:!?)]}".indexOf(candidate.charAt(candidate.length()-1))>=0)
            candidate=candidate.substring(0,candidate.length()-1);
        if(candidate.isEmpty())return "";
        if(!candidate.matches("(?i)^https?://.*"))candidate="https://"+candidate;
        try{
            android.net.Uri uri=android.net.Uri.parse(candidate);
            String scheme=uri.getScheme();
            return ("http".equalsIgnoreCase(scheme)||"https".equalsIgnoreCase(scheme))
                    &&uri.getHost()!=null&&!uri.getHost().trim().isEmpty()?uri.toString():"";
        }catch(RuntimeException invalid){return "";}
    }

    private void requestSection(String tab){
        if("Подарки".equals(tab)||listener==null||currentChat==null)return;
        if(sectionCache.containsKey(tab)||loadingTabs.contains(tab))return;
        final long requestedChatId=currentChat.getId();
        final long requestToken=++nextSectionRequestToken;
        sectionRequestTokens.put(tab,requestToken);
        loadingTabs.add(tab);render();
        try {
            listener.onLoadProfileSection(currentChat,tab,0L,(values,nextFromMessageId)->MAIN_HANDLER.post(()->{
                if(!dialog.isShowing()||currentChat==null
                        ||currentChat.getId()!=requestedChatId
                        ||!java.util.Objects.equals(sectionRequestTokens.get(tab),requestToken))return;
                boolean failed=values==null;
                List<TgMessage> page=failed?Collections.emptyList():new ArrayList<>(values);
                sectionCache.put(tab,page);
                if(failed){failedTabs.add(tab);failedMoreTabs.remove(tab);}
                else{failedTabs.remove(tab);failedMoreTabs.remove(tab);}
                updateSectionCursor(tab,page,0L,nextFromMessageId);
                loadingTabs.remove(tab);
                if(tab.equals(activeTab))render();
            }));
        } catch (RuntimeException requestFailure) {
            if(dialog.isShowing()&&currentChat!=null
                    &&currentChat.getId()==requestedChatId
                    &&java.util.Objects.equals(sectionRequestTokens.get(tab),requestToken)){
                loadingTabs.remove(tab);
                sectionHasMore.put(tab,false);
                failedTabs.add(tab);
                if(tab.equals(activeTab))render();
            }
        }
    }

    private void loadMoreSection(String tab){
        if(listener==null||currentChat==null||loadingMoreTabs.contains(tab)
                ||!sectionHasMore.getOrDefault(tab,false))return;
        long fromMessageId=sectionCursors.getOrDefault(tab,0L);
        if(fromMessageId<=0L){sectionHasMore.put(tab,false);render();return;}
        final long requestedChatId=currentChat.getId();
        final long previousCursor=fromMessageId;
        final long requestToken=++nextSectionRequestToken;
        sectionRequestTokens.put(tab,requestToken);
        loadingMoreTabs.add(tab);render();
        try{
            listener.onLoadProfileSection(currentChat,tab,fromMessageId,(values,nextFromMessageId)->MAIN_HANDLER.post(()->{
                if(!dialog.isShowing()||currentChat==null
                        ||currentChat.getId()!=requestedChatId
                        ||!java.util.Objects.equals(sectionRequestTokens.get(tab),requestToken))return;
                if(values==null){
                    loadingMoreTabs.remove(tab);
                    failedMoreTabs.add(tab);
                    if(tab.equals(activeTab))render();
                    return;
                }
                failedMoreTabs.remove(tab);
                List<TgMessage> page=new ArrayList<>(values);
                List<TgMessage> merged=new ArrayList<>(sectionCache.getOrDefault(tab,Collections.emptyList()));
                Set<Long> knownIds=new HashSet<>();
                for(TgMessage item:merged)if(item!=null)knownIds.add(item.getId());
                for(TgMessage item:page)if(item!=null&&knownIds.add(item.getId()))merged.add(item);
                merged.sort((first,second)->Integer.compare(second.getDate(),first.getDate()));
                sectionCache.put(tab,merged);
                updateSectionCursor(tab,page,previousCursor,nextFromMessageId);
                loadingMoreTabs.remove(tab);
                if(tab.equals(activeTab))render();
            }));
        }catch(RuntimeException requestFailure){
            if(dialog.isShowing()&&currentChat!=null
                    &&currentChat.getId()==requestedChatId
                    &&java.util.Objects.equals(sectionRequestTokens.get(tab),requestToken)){
                loadingMoreTabs.remove(tab);
                failedMoreTabs.add(tab);
                if(tab.equals(activeTab))render();
            }
        }
    }

    private void updateSectionCursor(String tab,List<TgMessage> page,long previousCursor,
                                     long nextFromMessageId){
        // TDLib can return an empty page while a stale/invalid cursor still
        // advertises more history. Stop here instead of allowing endless
        // empty-page pagination when the user reaches the end of a section.
        // compile-only validation trigger: keep this guard covered by javac.
        long next=page!=null&&!page.isEmpty()&&nextFromMessageId>0L
                &&nextFromMessageId!=previousCursor?nextFromMessageId:0L;
        sectionCursors.put(tab,next);
        sectionHasMore.put(tab,next>0L);
    }
    private List<TgMessage> messagesForTab(String tab){
        if(sectionCache.containsKey(tab))return sectionCache.get(tab);
        List<TgMessage> result=new ArrayList<>();
        for(int i=currentMessages.size()-1;i>=0;i--){
            TgMessage message=currentMessages.get(i);
            String kind=message.getMediaKind().toLowerCase(java.util.Locale.ROOT);
            String text=message.getText().toLowerCase(java.util.Locale.ROOT);
            boolean match=false;
            switch(tab){
                case "Медиа": match=kind.contains("photo")||kind.contains("video");break;
                case "Файлы": match=kind.contains("document")||kind.contains("file");break;
                case "Ссылки": match=text.contains("https://")||text.contains("http://")||text.contains("t.me/");break;
                case "Музыка": match=kind.contains("audio")&&!kind.contains("voice");break;
                case "Голосовые": match=kind.contains("voice");break;
                case "Видеокружки": match=kind.contains("videonote")||kind.contains("video_note");break;
                case "GIF": match=kind.contains("animation")||kind.contains("gif");break;
                default: break;
            }
            if(match)result.add(message);
        }
        return result;
    }
    private String mediaLabel(String kind){
        if(kind==null||kind.trim().isEmpty())return "Сообщение";
        String normalized=kind.trim().toLowerCase(java.util.Locale.ROOT);
        if(normalized.contains("photo"))return "Фото";
        if(normalized.contains("videonote")||normalized.contains("video_note"))return "Видеосообщение";
        if(normalized.contains("video"))return "Видео";
        if(normalized.contains("voice"))return "Голосовое сообщение";
        if(normalized.contains("audio"))return "Аудио";
        if(normalized.contains("document")||normalized.contains("file"))return "Файл";
        if(normalized.contains("animation")||normalized.contains("gif"))return "GIF";
        return kind.trim();
    }
    private void addInfo(LinearLayout parent,String label,String value){
        LinearLayout row=new LinearLayout(getContext());row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(14),dp(11),dp(14),dp(11));
        TextView l=label(label,mutedColor,12,false),v=label(value,textColor,15,false);
        row.addView(l);LinearLayout.LayoutParams vp=wrap();vp.topMargin=dp(3);row.addView(v,vp);
        row.setFocusable(true);
        row.setClickable(true);
        row.setContentDescription(label+" · "+value+" · Нажмите, чтобы скопировать");
        row.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,10f));
        row.setOnClickListener(view->{
            android.content.ClipboardManager clipboard=(android.content.ClipboardManager)
                    getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if(clipboard!=null){
                clipboard.setPrimaryClip(ClipData.newPlainText(label,value));
                android.widget.Toast.makeText(getContext(),"Скопировано: "+label,android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
        View line=new View(getContext());line.setBackgroundColor(profileDividerColor());
        parent.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
    }
    private LinearLayout cardColumn(){
        LinearLayout card=new LinearLayout(getContext());card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(panelLayer(isLightColor(panelColor)?0xFFF4F6F8:0xFF20262E,0xE8),dp(18)));
        return card;
    }
    private TextView centerLabel(String value,int color,int size,boolean bold,int top){
        TextView v=label(value,color,size,bold);v.setGravity(Gravity.CENTER);
        v.setPadding(0,dp(top),0,0);return v;
    }
    private String emptyTextFor(String tab){
        switch(tab){case "Подарки":return "Подарков пока нет";case "Медиа":return "Здесь будут фото и видео";
            case "Файлы":return "Файлов пока нет";
            case "Ссылки":return "Ссылок пока нет";case "Музыка":return "Музыки пока нет";case "Голосовые":return "Голосовых сообщений пока нет";case "Видеокружки":return "Видеосообщений пока нет";
            case "Закреплённые":return "Закреплённых сообщений пока нет";default:return "GIF пока нет";}
    }
    private String profileName(){return currentProfile!=null&&!empty(currentProfile.getName())?currentProfile.getName():currentChat.getTitle();}
    private String formatPhone(String phone){
        String digits=phone==null?"":phone.replaceAll("\\D","");
        if(digits.length()==11&&digits.startsWith("8"))digits="7"+digits.substring(1);
        if(digits.length()==11&&digits.startsWith("7"))return "+7 ("+digits.substring(1,4)+") "+digits.substring(4,7)+"-"+digits.substring(7,9)+"-"+digits.substring(9,11);
        return phone;
    }
    private String calculateAge(String birthday){
        try{
            String[] parts=birthday.split("\\.");
            if(parts.length!=3)return "";
            int day=Integer.parseInt(parts[0]),month=Integer.parseInt(parts[1]),year=Integer.parseInt(parts[2]);
            java.util.Calendar birth=new java.util.GregorianCalendar();
            birth.clear();
            birth.setLenient(false);
            birth.set(year,month-1,day,0,0,0);
            birth.getTime(); // Reject impossible dates instead of normalizing them.
            java.util.Calendar now=java.util.Calendar.getInstance();
            if(birth.after(now))return "";
            int age=now.get(java.util.Calendar.YEAR)-year;
            int currentMonth=now.get(java.util.Calendar.MONTH),birthMonth=birth.get(java.util.Calendar.MONTH);
            if(currentMonth<birthMonth||(currentMonth==birthMonth
                    &&now.get(java.util.Calendar.DAY_OF_MONTH)<day))age--;
            return age>=0?String.valueOf(age):"";
        }catch(Exception ignored){return "";}
    }
    private TextView label(String value,int color,int size,boolean bold){
        TextView v=new TextView(getContext());v.setText(value==null?"":value);v.setTextColor(color);v.setTextSize(size);
        v.setIncludeFontPadding(false);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;
    }
    private GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(Math.max(0,radius));
        return d;
    }
    private LinearLayout.LayoutParams wrap(){return new LinearLayout.LayoutParams(-1,-2);}
    private String first(String value){
        if(value==null||value.isEmpty())return "?";
        int codePoint=value.codePointAt(0);
        return new String(Character.toChars(codePoint)).toUpperCase(java.util.Locale.ROOT);
    }
    private boolean empty(String value){return value==null||value.trim().isEmpty();}
    private int statusBarHeight(){
        int id=getResources().getIdentifier("status_bar_height","dimen","android");
        return id>0?getResources().getDimensionPixelSize(id):dp(24);
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    public void dismiss(){
        if(!dialog.isShowing())return;
        if(dismissing)return;
        dismissing=true;
        Window window=dialog.getWindow();
        View decor=window==null?null:window.getDecorView();
        if(decor==null){dialog.dismiss();return;}
        decor.animate().cancel();
        decor.animate().alpha(0f).translationY(dp(12)).scaleX(.99f).scaleY(.99f)
                .setDuration(145L).setInterpolator(new android.view.animation.DecelerateInterpolator())
                .withLayer().withEndAction(dialog::dismiss).start();
    }

    @Override protected void onDetachedFromWindow(){
        dismiss();
        super.onDetachedFromWindow();
    }
}
