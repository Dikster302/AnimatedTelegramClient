package com.dikster.specialgram;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import org.drinkless.tdlib.TdApi;

/** Native Java settings pages; Compose only supplies live account/preferences state. */
public final class NativeSettingsPanelView extends LinearLayout {
    public interface Listener {
        void onSaveMyProfile(String firstName,String lastName,String username,String bio);
        void onPickProfilePhoto();
        void onDismissOperationError();
        void onPrivacyLastSeen(String value);
        void onPrivacyPhone(String value);
        void onPrivacyPhoto(String value);
        default void onPrivacyExtra(int type,String value) { }
        void onTheme(String value);
        void onGlass(float value);
        void onFontScale(float value);
        void onAccent(String value);
        void onBubbleRadius(float value);
        void onWallpaper(String value);
        void onCompactChats(boolean value);
        void onPickHeaderWallpaper();
        void onClearHeaderWallpaper();
        void onSelectCover(String preset);
    }

    private static final String[] THEMES={"Telegram","Светлая","Midnight","Aurora","Rose","Космос",
            "Графит","Изумруд","Розовый шёлк","Лаванда","Градиент · Закат",
            "Градиент · Океан","Градиент · Север","Радуга"};
    private static final String[] ACCENTS={"По теме","Синий","Фиолетовый","Мятный","Розовый"};
    private static final String[] WALLPAPERS={"По теме","Глубокая ночь","Океан","Сумерки"};
    private final LinearLayout root;
    private final LinearLayout body;
    private final ScrollView scroll;
    private final OnBackPressedCallback backCallback;
    private final ComponentActivity hostActivity;
    private boolean backRegistered;
    private Listener listener;
    private TgAccount account;
    private String operationError,privacyLastSeen,privacyPhone,privacyPhoto;
    private java.util.Map<Integer,String> privacyExtra=java.util.Collections.emptyMap();
    private String themeName,accentName,wallpaperName,headerWallpaper;
    private float glass,fontScale,bubbleRadius;
    private boolean compactChats;
    private int backgroundColor,panelColor,textColor,mutedColor,accentColor,panelLightColor;
    private String page="main",renderKey="",lastShownError="",lastAnimatedPage="";
    private Runnable editorCloseAction;

    public NativeSettingsPanelView(Context context,TgAccount account,String operationError,
            String privacyLastSeen,String privacyPhone,String privacyPhoto,java.util.Map<Integer,String> extraPrivacy,String themeName,
            float glass,float fontScale,String accentName,float bubbleRadius,String wallpaperName,
            boolean compactChats,String headerWallpaper,int background,int panel,int text,int muted,
            int accent,int panelLight,Listener listener){
        super(context);this.listener=listener;
        setOrientation(VERTICAL);setBackgroundColor(background);
        root=new LinearLayout(context);root.setOrientation(VERTICAL);
        addView(root,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
        scroll=new ScrollView(context);scroll.setFillViewport(true);
        body=new LinearLayout(context);body.setOrientation(VERTICAL);
        body.setPadding(dp(16),0,dp(16),dp(18));scroll.addView(body);
        backCallback=new OnBackPressedCallback(false){
            @Override public void handleOnBackPressed(){goBack();}
        };
        Activity activity=activity(context);
        hostActivity=activity instanceof ComponentActivity?(ComponentActivity)activity:null;
        update(account,operationError,privacyLastSeen,privacyPhone,privacyPhoto,extraPrivacy,themeName,
                glass,fontScale,accentName,bubbleRadius,wallpaperName,compactChats,
                headerWallpaper,background,panel,text,muted,accent,panelLight,listener);
    }

    public void update(TgAccount account,String error,String lastSeen,String phonePrivacy,
            String photoPrivacy,java.util.Map<Integer,String> extraPrivacy,String theme,float glass,float fontScale,String accentName,
            float radius,String wallpaper,boolean compact,String headerWallpaper,int background,
            int panel,int text,int muted,int accent,int panelLight,Listener callback){
        listener=callback;this.account=account;operationError=error;
        privacyLastSeen=lastSeen;privacyPhone=phonePrivacy;privacyPhoto=photoPrivacy;
        privacyExtra=extraPrivacy==null?java.util.Collections.emptyMap():new java.util.HashMap<>(extraPrivacy);
        themeName=theme;this.glass=glass;this.fontScale=fontScale;this.accentName=accentName;
        bubbleRadius=radius;wallpaperName=wallpaper;compactChats=compact;
        this.headerWallpaper=headerWallpaper;backgroundColor=background;panelColor=panel;
        textColor=text;mutedColor=muted;accentColor=accent;panelLightColor=panelLight;
        setBackgroundColor(backgroundColor);
        String key=page+"|"+account+"|"+error+"|"+lastSeen+"|"+phonePrivacy+"|"+photoPrivacy+"|"+privacyExtra
                +"|"+theme+"|"+glass+"|"+fontScale+"|"+accentName+"|"+radius+"|"+wallpaper
                +"|"+compact+"|"+headerWallpaper+"|"+background+"|"+panel+"|"+text+"|"+muted
                +"|"+accent+"|"+panelLight;
        if(!key.equals(renderKey)){
            int previousScrollY=scroll.getScrollY();
            String previousPage=page;
            renderKey=key;render();
            if(previousPage.equals(page))scroll.post(()->scroll.scrollTo(0,previousScrollY));
        }
        if(error!=null&&!error.isEmpty()&&!error.equals(lastShownError)){
            lastShownError=error;
            NativeOperationErrorDialog.show(getContext(),error,()->{
                if(listener!=null)listener.onDismissOperationError();
            },textColor,mutedColor,accentColor);
        }
        if(error==null||error.isEmpty())lastShownError="";
        backCallback.setEnabled(!"main".equals(page));
    }

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        if(hostActivity!=null&&!backRegistered){
            hostActivity.getOnBackPressedDispatcher().addCallback(hostActivity,backCallback);
            backRegistered=true;
        }
    }

    @Override protected void onDetachedFromWindow(){
        if(backRegistered){backCallback.remove();backRegistered=false;}
        super.onDetachedFromWindow();
    }

    public void setEditorCloseAction(Runnable action){editorCloseAction=action;}

    public void openAccountPage(){
        page="account";
        render();
        backCallback.setEnabled(true);
    }

    public void openAccountEditPage(){
        page="account-edit";
        render();
        backCallback.setEnabled(true);
    }

    private void render(){
        root.removeAllViews();body.removeAllViews();
        if(!"main".equals(page)){
            LinearLayout header=new LinearLayout(getContext());header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dp(14),dp(4),dp(14),dp(4));header.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,panelColor,10f));
            header.setMinimumHeight(dp(52));header.setFocusable(true);header.setClickable(true);
            header.setContentDescription("Назад к предыдущему разделу настроек");
            TextView back=text("‹",accentColor,30,false);back.setGravity(Gravity.CENTER);
            header.addView(back,new LinearLayout.LayoutParams(dp(44),dp(48)));
            TextView title=text(pageTitle(),textColor,18,true);
            LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
            tp.leftMargin=dp(12);header.addView(title,tp);
            if("account".equals(page)){
                TextView editProfile=text("Изм.",accentColor,15,true);
                editProfile.setGravity(Gravity.CENTER);
                editProfile.setPadding(dp(10),dp(8),dp(4),dp(8));
                editProfile.setFocusable(true);
                editProfile.setClickable(true);
                editProfile.setContentDescription("Редактировать профиль");
                editProfile.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,8f));
                editProfile.setOnClickListener(v->{page="account-edit";render();});
                header.addView(editProfile,wrap());
            }
            header.setOnClickListener(v->goBack());root.addView(header);
        }
        root.addView(scroll,new LayoutParams(LayoutParams.MATCH_PARENT,0,1f));
        switch(page){
            case "main":renderMain();break;
            case "appearance":renderAppearance();break;
            case "cover":renderCover();break;
            case "privacy":renderPrivacy();break;
            case "account":renderAccount();break;
            case "account-edit":renderAccountEdit();break;
            case "notifications":renderNotifications();break;
            case "storage":renderStorage();break;
            case "diagnostics":renderDiagnostics();break;
            case "features":renderFeatures();break;
            default:renderAbout();break;
        }
        backCallback.setEnabled(!"main".equals(page));
        if(!page.equals(lastAnimatedPage)){
            lastAnimatedPage=page;
            scroll.setAlpha(0f);scroll.setTranslationX(dp(10));
            scroll.animate().cancel();
            scroll.animate().alpha(1f).translationX(0f).setDuration(170L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f)).withLayer().start();
        }
    }

    private void renderMain(){
        LinearLayout accountRow=new LinearLayout(getContext());accountRow.setGravity(Gravity.CENTER_VERTICAL);
        accountRow.setPadding(0,dp(17),0,dp(17));
        String name=account==null?"Мой аккаунт Telegram":account.getName();
        NativeAvatarView avatar=new NativeAvatarView(getContext(),account==null?"":account.getAvatarPath(),
                first(name),0,60,false,false,false,panelLightColor);
        avatar.setContentDescription("Открыть фотографии профиля");
        avatar.setOnClickListener(v->{
            java.util.ArrayList<String> photos=new java.util.ArrayList<>();
            if(account!=null){
                String primary=account.getAvatarPath();
                if(primary!=null&&!primary.trim().isEmpty())photos.add(primary);
                for(String path:account.getPhotoPaths())
                    if(path!=null&&!path.trim().isEmpty()&&!photos.contains(path))photos.add(path);
            }
            NativePhotoGalleryDialog.show(getContext(),photos,0);
        });
        accountRow.addView(avatar,new LayoutParams(dp(60),dp(60)));
        LinearLayout labels=vertical();LinearLayout.LayoutParams lp=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
        lp.leftMargin=dp(14);accountRow.addView(labels,lp);
        labels.addView(text(name,textColor,18,true));
        String username=account==null?"":account.getUsername();
        String phone=account==null?"":account.getPhone();
        labels.addView(text(!empty(username)?"@"+username:!empty(phone)?phone:"Профиль Telegram",mutedColor,13,false));
        if(account!=null&&account.isPremium())labels.addView(text("✦ Telegram Premium",0xFFB58CFF,12,true));
        accountRow.setFocusable(true);
        accountRow.setClickable(true);
        accountRow.setContentDescription("Открыть мой профиль");
        accountRow.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,12f));
        accountRow.setOnClickListener(v->openAccountPage());
        body.addView(accountRow);divider();
        navigation("Настройки чатов","Обои, ночной режим и анимации","appearance");
        navigation("Конфиденциальность","Последний визит и безопасность","privacy");
        navigation("Уведомления","Звуки и оповещения","notifications");
        navigation("Данные и память","Сеть и хранилище","storage");
        navigation("Диагностика","Журнал технических ошибок TDLib","diagnostics");
        navigation("Уникальные функции Specialgram","Возможности приложения и инструкции","features");
        navigation("О приложении","Specialgram · "+BuildConfig.VERSION_NAME,"about");
    }

    private void renderAppearance(){
        section("SPECIALGRAM · ВНЕШНИЙ ВИД");
        heading("Цветовая тема");chips(THEMES,themeName,value->{if(listener!=null)listener.onTheme(value);});
        heading("Акцентный цвет");chips(ACCENTS,accentName,value->{if(listener!=null)listener.onAccent(value);});
        slider("Эффект стекла","Прозрачность панелей и карточек",glass,0f,1f,"%",v->{if(listener!=null)listener.onGlass(v);});
        preview();
        navigation("Обложка Specialgram","Стандартная, космическая или своя фотография","cover");
        heading("Фон переписки");chips(WALLPAPERS,wallpaperName,value->{if(listener!=null)listener.onWallpaper(value);});
        toggle("Компактный список чатов","Больше диалогов на экране",compactChats,
                value->{if(listener!=null)listener.onCompactChats(value);});
        renderChatSwipeSetting();
        slider("Скругление сообщений","Форма пузырей в переписке",bubbleRadius,8f,28f," dp",
                v->{if(listener!=null)listener.onBubbleRadius(v);});
        slider("Размер текста","Масштаб интерфейса",fontScale,0.85f,1.25f,"%",
                v->{if(listener!=null)listener.onFontScale(v);});
    }

    private void renderChatSwipeSetting(){
        heading("Смахивание влево в списке чатов");
        android.content.SharedPreferences prefs=getContext().getSharedPreferences("appearance",Context.MODE_PRIVATE);
        String selected=prefs.getString("chatSwipeLeftAction","archive");
        LinearLayout card=new LinearLayout(getContext());
        card.setOrientation(HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12),dp(12),dp(12),dp(12));
        GradientDrawable cardBg=new GradientDrawable();
        cardBg.setColor(panelColor);
        cardBg.setCornerRadius(dp(18));
        card.setBackground(cardBg);

        LinearLayout sample=new LinearLayout(getContext());
        sample.setOrientation(HORIZONTAL);
        sample.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams sampleParams=new LinearLayout.LayoutParams(0,dp(92),1f);
        sampleParams.rightMargin=dp(10);
        card.addView(sample,sampleParams);

        View avatar=new View(getContext());
        GradientDrawable avatarBg=new GradientDrawable();
        avatarBg.setShape(GradientDrawable.OVAL);
        avatarBg.setColor(withAlpha(mutedColor,.30f));
        avatar.setBackground(avatarBg);
        sample.addView(avatar,new LayoutParams(dp(36),dp(36)));

        LinearLayout sampleText=vertical();
        LinearLayout.LayoutParams sampleTextParams=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
        sampleTextParams.leftMargin=dp(8);
        sample.addView(sampleText,sampleTextParams);
        TextView sampleTitle=text("Название чата",textColor,14,true);
        sampleText.addView(sampleTitle);
        TextView sampleSubtitle=text("Последнее сообщение",mutedColor,12,false);
        sampleSubtitle.setSingleLine(true);
        sampleSubtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sampleText.addView(sampleSubtitle);
        TextView sampleAction=text("←",accentColor,19,true);
        sampleAction.setGravity(Gravity.CENTER);
        sampleAction.setGravity(Gravity.CENTER);\n        sampleAction.setContentDescription("Предпросмотр выбранного действия: "+swipeActionLabel(selected));\n        sampleAction.setPadding(0,0,0,0);
        GradientDrawable sampleActionBg=new GradientDrawable();
        sampleActionBg.setColor(withAlpha(accentColor,.16f));
        sampleActionBg.setCornerRadius(dp(10));
        sampleAction.setBackground(sampleActionBg);
        sample.addView(sampleAction,new LayoutParams(dp(26),dp(30)));

        LinearLayout choices=new LinearLayout(getContext());
        choices.setOrientation(VERTICAL);
        card.addView(choices,new LayoutParams(dp(126),LayoutParams.WRAP_CONTENT));
        String[] ids={"delete","folder","pin","archive"};
        String[] labels={"Удалить","Сменить папку","Закрепить","В архив"};
        TextView[] optionViews=new TextView[ids.length];
        Runnable refreshSelection=()->{
            String active=prefs.getString("chatSwipeLeftAction","archive");
            sampleAction.setContentDescription("Предпросмотр выбранного действия: "+swipeActionLabel(active));
            for(int i=0;i<optionViews.length;i++){
                boolean checked=ids[i].equals(active);
                GradientDrawable optionBg=new GradientDrawable();
                optionBg.setColor(checked?withAlpha(accentColor,.18f):Color.TRANSPARENT);
                optionBg.setCornerRadius(dp(9));
                if(checked)optionBg.setStroke(dp(1),withAlpha(accentColor,.80f));
                optionViews[i].setBackground(optionBg);
                optionViews[i].setTextColor(checked?accentColor:textColor);
                optionViews[i].setTypeface(Typeface.create("sans-serif-medium",
                        checked?Typeface.NORMAL:Typeface.NORMAL));
            }
        };
        for(int i=0;i<ids.length;i++){
            final String id=ids[i];
            TextView option=text(labels[i],textColor,13,false);
            option.setGravity(Gravity.CENTER);
            option.setMinHeight(dp(34));
            option.setPadding(dp(4),dp(5),dp(4),dp(5));
            option.setFocusable(true);
            option.setClickable(true);
            option.setContentDescription("Действие свайпа влево: "+labels[i]);
            option.setOnClickListener(v->{
                prefs.edit().putString("chatSwipeLeftAction",id).apply();
                refreshSelection.run();
            });
            LinearLayout.LayoutParams optionParams=new LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
            optionParams.bottomMargin=dp(3);
            choices.addView(option,optionParams);
            optionViews[i]=option;
        }
        refreshSelection.run();
        body.addView(card,match());
        paragraph("Выбранное действие будет выполняться при смахивании чата влево.");
    }

    private String swipeActionLabel(String action){
        if("delete".equals(action))return "Удалить";
        if("folder".equals(action))return "Сменить папку";
        if("pin".equals(action))return "Закрепить";
        return "В архив";
    }

    private void renderCover(){
        paragraph("Обложка отображается в верхней панели списка чатов. Фон переписки и остальные экраны остаются без изменений.");
        NativeHeaderWallpaperView coverPreview=new NativeHeaderWallpaperView(getContext(),headerWallpaper,panelColor);
        coverPreview.setContentDescription("Предпросмотр выбранной обложки Specialgram");
        LinearLayout.LayoutParams previewParams=match();
        previewParams.height=dp(132);
        previewParams.bottomMargin=dp(12);
        body.addView(coverPreview,previewParams);
        heading("Анимированные обложки");
        HorizontalScrollView galleryScroll=new HorizontalScrollView(getContext());
        galleryScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout gallery=new LinearLayout(getContext());gallery.setOrientation(HORIZONTAL);
        gallery.addView(coverCard("preset:wolf","Звёзды и волк"));
        gallery.addView(coverCard("preset:cosmic","Космос"));
        gallery.addView(coverCard("preset:aurora","Северное сияние"));
        gallery.addView(coverCard("preset:nebula","Туманность"));
        gallery.addView(coverCard("preset:meteor","Метеоры"));
        galleryScroll.addView(gallery);
        LinearLayout.LayoutParams galleryParams=match();galleryParams.height=dp(112);
        galleryParams.bottomMargin=dp(12);body.addView(galleryScroll,galleryParams);
        cover("Стандартная","Вернуться к обычной шапке",headerWallpaper==null,
                ()->{if(listener!=null)listener.onClearHeaderWallpaper();});
        cover("Моя фотография","Выбрать изображение из галереи",
                headerWallpaper!=null&&!headerWallpaper.startsWith("preset:"),
                ()->{if(listener!=null)listener.onPickHeaderWallpaper();});
    }

    private void renderPrivacy(){
        paragraph("Настройки применяются к аккаунту Telegram и синхронизируются с другими клиентами.");
        body.addView(NativeSettingsRows.privacy(getContext(),
                "Кто видит время последнего посещения и статус «в сети»",privacyLastSeen,
                textColor,mutedColor,value->{if(listener!=null)listener.onPrivacyLastSeen(value);}));
        divider();
        body.addView(NativeSettingsRows.privacy(getContext(),"Кто видит мой номер телефона",
                privacyPhone,textColor,mutedColor,value->{if(listener!=null)listener.onPrivacyPhone(value);}));
        divider();
        body.addView(NativeSettingsRows.privacy(getContext(),"Кто видит мою фотографию профиля",
                privacyPhoto,textColor,mutedColor,value->{if(listener!=null)listener.onPrivacyPhoto(value);}));
        divider();
        addPrivacyExtra(TdPrivacyController.BIO,"Кто видит моё описание",false);
        divider();
        addPrivacyExtra(TdPrivacyController.BIRTHDATE,"Кто видит мой день рождения",false);
        divider();
        addPrivacyExtra(TdPrivacyController.FORWARDED_LINK,"Кто видит ссылку на мой аккаунт в пересланных сообщениях",false);
        divider();
        addPrivacyExtra(TdPrivacyController.CHAT_INVITES,"Кто может добавлять меня в группы и каналы",false);
        divider();
        addPrivacyExtra(TdPrivacyController.CALLS,"Кто может звонить мне",false);
        divider();
        addPrivacyExtra(TdPrivacyController.PEER_TO_PEER_CALLS,"Кому разрешены P2P-соединения во время звонков",false);
        divider();
        addPrivacyExtra(TdPrivacyController.FIND_BY_PHONE,"Кто может найти меня по номеру телефона",true);
        paragraph("Эта настройка действует, только если собеседник ещё не знает ваш номер телефона.");
        divider();
        addPrivacyExtra(TdPrivacyController.PRIVATE_VOICE_VIDEO_NOTES,"Кто может отправлять мне голосовые и видеосообщения",false);
        divider();
        addPrivacyExtra(TdPrivacyController.PROFILE_AUDIO,"Кто видит мою музыку в профиле",false);
        paragraph("Индивидуальные исключения Telegram сохраняются при смене общего правила. Если для отдельных людей заданы особые условия, настройка будет обозначена как «Особые настройки».");
    }


    private void addPrivacyExtra(int type,String title,boolean contactsOnly){
        String current=privacyExtra.getOrDefault(type,"Загружаем…");
        String[] choices=contactsOnly?new String[]{"Все","Мои контакты"}
                :new String[]{"Все","Мои контакты","Никто"};
        body.addView(NativeSettingsRows.privacy(getContext(),title,current,
                textColor,mutedColor,choices,value->{
                    if(listener!=null)listener.onPrivacyExtra(type,value);
                }));
    }


    private void renderAccount(){
        final boolean loaded=account!=null;
        String name=loaded?account.getName():"Загрузка профиля…";
        String username=loaded?account.getUsername():"";
        String phone=loaded?account.getPhone():"";
        String bio=loaded?account.getBio():"";

        LinearLayout identity=vertical();
        identity.setGravity(Gravity.CENTER_HORIZONTAL);
        identity.setPadding(dp(8),dp(22),dp(8),dp(18));
        NativeAvatarView avatar=new NativeAvatarView(getContext(),
                loaded?account.getAvatarPath():"",first(name),0,112,
                false,false,false,panelLightColor);
        avatar.setContentDescription("Фотографии профиля");
        avatar.setFocusable(true);
        avatar.setClickable(true);
        avatar.setOnClickListener(v->{
            java.util.ArrayList<String> photos=new java.util.ArrayList<>();
            if(loaded){
                String primary=account.getAvatarPath();
                if(!empty(primary))photos.add(primary);
                for(String path:account.getPhotoPaths())
                    if(!empty(path)&&!photos.contains(path))photos.add(path);
            }
            if(!photos.isEmpty())NativePhotoGalleryDialog.show(getContext(),photos,0);
        });
        FrameLayout avatarFrame=new FrameLayout(getContext());
        FrameLayout.LayoutParams avatarParams=new FrameLayout.LayoutParams(dp(112),dp(112),Gravity.CENTER);
        avatarFrame.addView(avatar,avatarParams);
        identity.addView(avatarFrame,new LayoutParams(dp(120),dp(120)));

        TextView displayName=text(name,textColor,22,true);
        displayName.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nameParams=wrap();
        nameParams.topMargin=dp(13);
        identity.addView(displayName,nameParams);

        if(!empty(username)){
            TextView handle=text("@"+username,accentColor,14,false);
            handle.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams handleParams=wrap();
            handleParams.topMargin=dp(4);
            identity.addView(handle,handleParams);
        }
        if(loaded&&(account.isPremium()||account.isVerified())){
            LinearLayout badges=new LinearLayout(getContext());
            badges.setGravity(Gravity.CENTER);
            if(account.isPremium()){
                TextView premium=text("✦ Telegram Premium",0xFFFFD477,12,true);
                premium.setPadding(dp(9),dp(5),dp(9),dp(5));
                premium.setBackground(round(withAlpha(0xFFFFC857,0.16f),18));
                badges.addView(premium);
            }
            if(account.isVerified()){
                TextView verified=text("✓ Подтверждён",accentColor,12,true);
                verified.setPadding(dp(9),dp(5),dp(9),dp(5));
                verified.setBackground(round(withAlpha(accentColor,0.16f),18));
                LinearLayout.LayoutParams badgeParams=wrap();
                badgeParams.leftMargin=dp(6);
                badges.addView(verified,badgeParams);
            }
            LinearLayout.LayoutParams badgesParams=wrap();
            badgesParams.topMargin=dp(9);
            identity.addView(badges,badgesParams);
        }
        LinearLayout.LayoutParams identityParams=match();
        identityParams.bottomMargin=dp(7);
        body.addView(identity,identityParams);

        LinearLayout actions=vertical();
        actions.setBackground(round(panelColor,14));
        if(loaded&&(!account.getPhotoPaths().isEmpty()||!empty(account.getAvatarPath()))){
            profileActionRow(actions,"Все фотографии","Открыть фотографии профиля",()->{
                java.util.ArrayList<String> photos=new java.util.ArrayList<>();
                if(!empty(account.getAvatarPath()))photos.add(account.getAvatarPath());
                for(String path:account.getPhotoPaths())
                    if(!empty(path)&&!photos.contains(path))photos.add(path);
                NativePhotoGalleryDialog.show(getContext(),photos,0);
            });
        }
        LinearLayout.LayoutParams actionParams=match();
        actionParams.bottomMargin=dp(12);
        body.addView(actions,actionParams);

        TextView infoHeading=text("ИНФОРМАЦИЯ",mutedColor,11,true);
        infoHeading.setLetterSpacing(0.09f);
        LinearLayout.LayoutParams infoHeadingParams=match();
        infoHeadingParams.leftMargin=dp(4);
        infoHeadingParams.topMargin=dp(4);
        infoHeadingParams.bottomMargin=dp(7);
        body.addView(infoHeading,infoHeadingParams);

        LinearLayout details=vertical();
        details.setPadding(dp(16),dp(2),dp(16),dp(2));
        details.setBackground(round(panelColor,14));
        profileCopyRow(details,"Имя пользователя",empty(username)?"Не задано":"@"+username,
                empty(username)?"":username);
        profileInfoDivider(details);
        profileCopyRow(details,"Номер телефона",empty(phone)?"Не указан":phone,phone);
        profileInfoDivider(details);
        profileInfoRow(details,"О себе",empty(bio)?"Добавьте информацию о себе":bio);
        LinearLayout.LayoutParams detailsParams=match();
        detailsParams.topMargin=dp(2);
        body.addView(details,detailsParams);

    }

    private void renderAccountEdit(){
        final boolean loaded=account!=null;
        if(!loaded){
            paragraph("Загружаем данные аккаунта Telegram…");
            return;
        }
        paragraph("Измените имя, фамилию и информацию «О себе». Изменения сохраняются в вашем аккаунте Telegram.");
        LinearLayout photoHeader=vertical();
        photoHeader.setGravity(Gravity.CENTER_HORIZONTAL);
        photoHeader.setPadding(0,dp(8),0,dp(16));
        NativeAvatarView editAvatar=new NativeAvatarView(getContext(),account.getAvatarPath(),
                first(account.getName()),0,92,false,false,false,panelLightColor);
        editAvatar.setContentDescription("Текущая фотография профиля");
        photoHeader.addView(editAvatar,new LayoutParams(dp(92),dp(92)));
        TextView photoHint=text("Основную фотографию можно изменить в разделе «Мой профиль».",
                mutedColor,12,false);
        photoHint.setGravity(Gravity.CENTER);
        photoHint.setPadding(dp(8),dp(10),dp(8),0);
        photoHeader.addView(photoHint,wrap());
        body.addView(photoHeader,match());

        LinearLayout editCard=vertical();
        editCard.setPadding(dp(16),dp(10),dp(16),dp(14));
        editCard.setBackground(round(panelColor,14));

        EditText first=edit(account.getFirstName(),"Имя",true);
        EditText last=edit(account.getLastName(),"Фамилия",true);
        EditText username=edit(account.getUsername(),"Имя пользователя",true);
        EditText bioInput=edit(account.getBio(),"О себе",false);
        first.setSingleLine(true);
        last.setSingleLine(true);
        username.setSingleLine(true);
        username.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
        bioInput.setSingleLine(false);
        bioInput.setMinLines(2);
        bioInput.setMaxLines(4);
        bioInput.setGravity(Gravity.TOP|Gravity.START);
        first.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
        last.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
        bioInput.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(70)});
        styleProfileInput(first);
        styleProfileInput(last);
        styleProfileInput(username);
        styleProfileInput(bioInput);

        TextView bioCounter=text(account.getBio().length()+"/70",mutedColor,11,false);
        bioCounter.setGravity(Gravity.END);
        bioInput.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence value,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence value,int start,int before,int count){
                bioCounter.setText(value.length()+"/70");
            }
            @Override public void afterTextChanged(android.text.Editable value){}
        });

        LinearLayout.LayoutParams fieldParams=match();
        fieldParams.topMargin=dp(7);
        editCard.addView(first,fieldParams);
        LinearLayout.LayoutParams lastParams=match();
        lastParams.topMargin=dp(6);
        editCard.addView(last,lastParams);
        LinearLayout.LayoutParams usernameParams=match();
        usernameParams.topMargin=dp(6);
        editCard.addView(username,usernameParams);
        LinearLayout.LayoutParams bioParams=match();
        bioParams.topMargin=dp(6);
        editCard.addView(bioInput,bioParams);
        LinearLayout.LayoutParams counterParams=match();
        counterParams.topMargin=dp(4);
        editCard.addView(bioCounter,counterParams);

        Button save=button("Сохранить",()->{
            String firstName=first.getText().toString().trim();
            if(firstName.isEmpty()){
                first.setError("Имя не может быть пустым");
                first.requestFocus();
                return;
            }
            if(listener!=null){
                listener.onSaveMyProfile(firstName,last.getText().toString().trim(),
                        username.getText().toString().trim(),bioInput.getText().toString().replace("\n"," ").trim());
                saveKeyboardDismiss(first);
                if(editorCloseAction!=null)editorCloseAction.run();
                else{page="account";render();}
            }
        });
        save.setEnabled(true);
        LinearLayout.LayoutParams saveParams=match();
        saveParams.topMargin=dp(12);
        editCard.addView(save,saveParams);
        LinearLayout.LayoutParams editParams=match();
        editParams.topMargin=dp(4);
        editParams.bottomMargin=dp(20);
        body.addView(editCard,editParams);
    }

    private void profileActionRow(LinearLayout parent,String title,String subtitle,Runnable action){
        LinearLayout row=vertical();
        row.setPadding(dp(14),dp(12),dp(14),dp(12));
        row.setFocusable(true);
        row.setClickable(true);
        row.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,10f));
        row.setContentDescription(title+". "+subtitle);
        row.addView(text(title,textColor,14,true));
        TextView hint=text(subtitle,mutedColor,12,false);
        LinearLayout.LayoutParams hintParams=match();
        hintParams.topMargin=dp(3);
        row.addView(hint,hintParams);
        row.setOnClickListener(v->action.run());
        parent.addView(row,match());
    }

    private void saveKeyboardDismiss(View view){
        android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)
                getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if(imm!=null)imm.hideSoftInputFromWindow(view.getWindowToken(),0);
        view.clearFocus();
    }

    private LayoutParams wrap(){
        return new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT);
    }

    private void profileInfoRow(LinearLayout parent,String title,String value){
        LinearLayout row=vertical();
        row.setPadding(dp(2),dp(11),dp(2),dp(11));
        TextView caption=text(title,mutedColor,10,true);
        caption.setLetterSpacing(0.08f);
        row.addView(caption);
        TextView content=text(value,textColor,14,false);
        content.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams valueParams=match();
        valueParams.topMargin=dp(4);
        row.addView(content,valueParams);
        parent.addView(row,match());
    }

    private void profileCopyRow(LinearLayout parent,String title,String value,String copyValue){
        LinearLayout row=vertical();
        row.setPadding(dp(2),dp(11),dp(2),dp(11));
        LinearLayout line=new LinearLayout(getContext());
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView caption=text(title,mutedColor,10,true);
        caption.setLetterSpacing(0.08f);
        line.addView(caption,new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f));
        if(!empty(copyValue)){
            TextView copy=text("Копировать",accentColor,11,true);
            copy.setPadding(dp(8),dp(5),dp(2),dp(5));
            copy.setFocusable(true);
            copy.setClickable(true);
            copy.setContentDescription("Скопировать "+title.toLowerCase());
            copy.setOnClickListener(v->{
                android.content.ClipboardManager clipboard=(android.content.ClipboardManager)
                        getContext().getSystemService(Context.CLIPBOARD_SERVICE);
                if(clipboard!=null){
                    clipboard.setPrimaryClip(ClipData.newPlainText(title,copyValue));
                    Toast.makeText(getContext(),"Скопировано",Toast.LENGTH_SHORT).show();
                }
            });
            line.addView(copy,wrap());
        }
        row.addView(line,match());
        TextView content=text(value,textColor,14,false);
        content.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams valueParams=match();
        valueParams.topMargin=dp(4);
        row.addView(content,valueParams);
        parent.addView(row,match());
    }

    private void profileInfoDivider(LinearLayout parent){
        View line=new View(getContext());
        line.setBackgroundColor(withAlpha(mutedColor,0.18f));
        parent.addView(line,new LayoutParams(LayoutParams.MATCH_PARENT,dp(1)));
    }

    private void styleProfileInput(EditText input){
        input.setTextColor(textColor);
        input.setHintTextColor(mutedColor);
        input.setTextSize(15);
        input.setPadding(dp(12),dp(10),dp(12),dp(10));
        input.setBackground(round(panelLightColor,12));
        input.setCompoundDrawablePadding(dp(6));
    }

    private void renderNotifications(){
        heading("Уведомления Specialgram");
        paragraph("Управление разрешением, звуком и отображением уведомлений выполняется Android. Уведомления чатов синхронизируются с Telegram.");
        navigation("Системные настройки уведомлений","Разрешения, звук, экран блокировки",()->{
            try{
                Intent intent;
                if(Build.VERSION.SDK_INT>=26)intent=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE,getContext().getPackageName());
                else intent=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:"+getContext().getPackageName()));
                getContext().startActivity(intent);
            }catch(RuntimeException e){toast("Не удалось открыть настройки Android");}
        });
        paragraph("Если уведомления отключены в Android, включи их для Specialgram. Отдельные настройки чатов остаются на стороне Telegram.");
    }

    private void renderStorage(){
        heading("Использование памяти");
        paragraph("Размер загруженных медиафайлов в кэше Telegram. Очистка удаляет только локальные копии файлов: переписки, сообщения и аккаунт остаются на месте.");
        SpecialgramApp app=(SpecialgramApp)getContext().getApplicationContext();
        TdLibClient client=app==null?null:app.getTd();
        TextView total=text("Загрузка статистики…",textColor,22,true);
        total.setPadding(0,dp(8),0,dp(12));
        body.addView(total,match());
        LinearLayout categories=vertical();
        body.addView(categories,match());
        final Runnable[] refresh=new Runnable[1];
        refresh[0]=()->{
            total.setText("Обновление…");
            categories.removeAllViews();
            if(client==null){total.setText("Хранилище недоступно");return;}
            client.getStorageStatistics(new TdLibClient.StorageStatisticsCallback(){
                @Override public void onResult(TdApi.StorageStatistics statistics){
                    post(()->{
                        if(!isAttachedToWindow())return;
                        total.setText(MediaPreparation.formatFileSize(statistics==null?0:statistics.size));
                        categories.removeAllViews();
                        java.util.LinkedHashMap<String,long[]> totals=new java.util.LinkedHashMap<>();
                        if(statistics!=null&&statistics.byChat!=null){
                            for(TdApi.StorageStatisticsByChat chat:statistics.byChat){
                                if(chat==null||chat.byFileType==null)continue;
                                for(TdApi.StorageStatisticsByFileType item:chat.byFileType){
                                    if(item==null||item.fileType==null)continue;
                                    String label=storageTypeName(item.fileType.getConstructor());
                                    if(label==null)continue;
                                    long[] values=totals.computeIfAbsent(label,k->new long[2]);
                                    values[0]+=Math.max(0L,item.size);values[1]+=Math.max(0,item.count);
                                }
                            }
                        }
                        if(totals.isEmpty()){
                            TextView empty=text("Кэш пуст или статистика пока недоступна.",mutedColor,13,false);
                            categories.addView(empty,match());
                        }else{
                            for(java.util.Map.Entry<String,long[]> entry:totals.entrySet()){
                                categories.addView(NativeSettingsRows.setting(getContext(),entry.getKey(),
                                        MediaPreparation.formatFileSize(entry.getValue()[0]),textColor,mutedColor));
                            }
                        }
                        TextView chatsHeading=text("По чатам",accentColor,14,true);
                        LinearLayout.LayoutParams chatsHeadingParams=match();
                        chatsHeadingParams.topMargin=dp(12);chatsHeadingParams.bottomMargin=dp(4);
                        categories.addView(chatsHeading,chatsHeadingParams);
                        if(statistics!=null&&statistics.byChat!=null){
                            for(TdApi.StorageStatisticsByChat chatStats:statistics.byChat){
                                if(chatStats==null||chatStats.chatId==0L||chatStats.size<=0L)continue;
                                String title="Чат";
                                java.util.List<TgChat> knownChats=client.getChats().getValue();
                                if(knownChats!=null)for(TgChat item:knownChats){
                                    if(item!=null&&item.getId()==chatStats.chatId){title=item.getTitle();break;}
                                }
                                final long targetChatId=chatStats.chatId;
                                final String targetTitle=title;
                                categories.addView(NativeSettingsRows.navigation(getContext(),title,
                                        MediaPreparation.formatFileSize(chatStats.size),textColor,mutedColor,
                                        ()->confirmClearChatCache(client,targetChatId,targetTitle,refresh[0])));
                            }
                        }
                    });
                }
                @Override public void onError(TdApi.Error error){
                    post(()->{if(isAttachedToWindow())total.setText("Не удалось получить статистику");});
                }
            });
        };
        refresh[0].run();
        body.addView(button("Обновить статистику",refresh[0]),match());
        LinearLayout.LayoutParams clearParams=new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        clearParams.topMargin=dp(8);
        body.addView(button("Очистить кэш",()->showStorageClearDialog(client,refresh[0])),clearParams);
        section("Хранить медиа");
        android.content.SharedPreferences storagePrefs=getContext().getSharedPreferences(
                "specialgram_storage",Context.MODE_PRIVATE);
        int keepSeconds=storagePrefs.getInt("keep_media_seconds",7*24*60*60);
        body.addView(button("Удалять неиспользуемые медиа: "+storageRetentionLabel(keepSeconds),
                ()->showStorageRetentionDialog(client,storagePrefs)),match());
        paragraph("Медиа старше выбранного срока автоматически удаляются из локального кэша, если давно не открывались. В сообщениях они остаются и при необходимости загружаются повторно.");
        navigation("Настройки хранилища Android","Размер приложения и системные данные",()->{
            try{getContext().startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:"+getContext().getPackageName())));}
            catch(RuntimeException e){toast("Не удалось открыть настройки Android");}
        });
    }

    private String storageTypeName(int constructor){
        if(constructor==new TdApi.FileTypePhoto().getConstructor())return "Фотографии";
        if(constructor==new TdApi.FileTypeVideo().getConstructor())return "Видео";
        if(constructor==new TdApi.FileTypeDocument().getConstructor())return "Файлы и документы";
        if(constructor==new TdApi.FileTypeAudio().getConstructor())return "Музыка и аудио";
        if(constructor==new TdApi.FileTypeVoiceNote().getConstructor())return "Голосовые сообщения";
        if(constructor==new TdApi.FileTypeVideoNote().getConstructor())return "Видеосообщения";
        if(constructor==new TdApi.FileTypeAnimation().getConstructor())return "GIF и анимации";
        if(constructor==new TdApi.FileTypeSticker().getConstructor())return "Стикеры";
        if(constructor==new TdApi.FileTypePhotoStory().getConstructor()
                ||constructor==new TdApi.FileTypeVideoStory().getConstructor())return "Истории";
        if(constructor==new TdApi.FileTypeProfilePhoto().getConstructor())return "Фотографии профиля";
        if(constructor==new TdApi.FileTypeWallpaper().getConstructor())return "Обои";
        if(constructor==new TdApi.FileTypeThumbnail().getConstructor()
                ||constructor==new TdApi.FileTypeSecretThumbnail().getConstructor())return "Миниатюры";
        if(constructor==new TdApi.FileTypeNotificationSound().getConstructor())return "Звуки уведомлений";
        if(constructor==new TdApi.FileTypeSecret().getConstructor()
                ||constructor==new TdApi.FileTypeSecure().getConstructor()
                ||constructor==new TdApi.FileTypeSelfDestructingPhoto().getConstructor()
                ||constructor==new TdApi.FileTypeSelfDestructingVideo().getConstructor()
                ||constructor==new TdApi.FileTypeSelfDestructingVideoNote().getConstructor()
                ||constructor==new TdApi.FileTypeSelfDestructingVoiceNote().getConstructor())return "Защищённые медиа";
        return "Другие файлы";
    }

    private void showStorageClearDialog(TdLibClient client,Runnable refresh){
        if(client==null){toast("Хранилище недоступно");return;}
        String[] labels={"Фотографии","Видео","Файлы и документы","Музыка и аудио",
                "Голосовые сообщения","Видеосообщения","GIF и анимации","Истории","Стикеры"};
        boolean[] checked={true,true,true,true,true,true,true,true,false};
        android.app.AlertDialog alertDialog=new android.app.AlertDialog.Builder(getContext())
                .setTitle("Очистить кэш")
                .setMultiChoiceItems(labels,checked,(dialog,which,isChecked)->checked[which]=isChecked)
                .setNegativeButton("Отмена",null)
                .setPositiveButton("Удалить",(dialog,which)->{
                    java.util.ArrayList<TdApi.FileType> selected=new java.util.ArrayList<>();
                    if(checked[0])selected.add(new TdApi.FileTypePhoto());
                    if(checked[1])selected.add(new TdApi.FileTypeVideo());
                    if(checked[2])selected.add(new TdApi.FileTypeDocument());
                    if(checked[3])selected.add(new TdApi.FileTypeAudio());
                    if(checked[4])selected.add(new TdApi.FileTypeVoiceNote());
                    if(checked[5])selected.add(new TdApi.FileTypeVideoNote());
                    if(checked[6])selected.add(new TdApi.FileTypeAnimation());
                    if(checked[7]){selected.add(new TdApi.FileTypePhotoStory());selected.add(new TdApi.FileTypeVideoStory());}
                    if(checked[8])selected.add(new TdApi.FileTypeSticker());
                    if(selected.isEmpty()){toast("Выбери хотя бы одну категорию");return;}
                    toast("Очистка кэша…");
                    client.clearStorageCache(selected.toArray(new TdApi.FileType[0]),
                            new TdLibClient.StorageStatisticsCallback(){
                        @Override public void onResult(TdApi.StorageStatistics statistics){
                            post(()->{if(isAttachedToWindow()){toast("Кэш выбранных категорий очищен");refresh.run();}});
                        }
                        @Override public void onError(TdApi.Error error){
                            post(()->{if(isAttachedToWindow())toast(error==null?"Не удалось очистить кэш":error.message);});
                        }
                    });
                }).show();
        if(alertDialog.getWindow()!=null)
            com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(alertDialog.getWindow().getDecorView());
    }

    private void confirmClearChatCache(TdLibClient client,long chatId,String chatTitle,Runnable refresh){
        if(client==null||chatId==0L){toast("Хранилище чата недоступно");return;}
        android.app.AlertDialog alertDialog=new android.app.AlertDialog.Builder(getContext())
                .setTitle("Очистить кэш · "+(empty(chatTitle)?"чат":chatTitle))
                .setMessage("Удалить загруженные фотографии, видео, документы и другие медиа этого чата? Переписка и сами сообщения останутся.")
                .setNegativeButton("Отмена",null)
                .setPositiveButton("Очистить",(dialog,which)->{
                    toast("Очистка кэша чата…");
                    client.clearChatStorageCache(chatId,new TdLibClient.StorageStatisticsCallback(){
                        @Override public void onResult(TdApi.StorageStatistics statistics){
                            post(()->{
                                if(!isAttachedToWindow())return;
                                toast("Кэш чата очищен");
                                if(refresh!=null)refresh.run();
                            });
                        }
                        @Override public void onError(TdApi.Error error){
                            post(()->{
                                if(isAttachedToWindow())
                                    toast(error==null?"Не удалось очистить кэш чата":error.message);
                            });
                        }
                    });
                }).show();
        if(alertDialog.getWindow()!=null)
            com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(alertDialog.getWindow().getDecorView());
    }

    private String storageRetentionLabel(int seconds){
        if(seconds<=0)return "всегда";
        if(seconds==3*24*60*60)return "3 дня";
        if(seconds==7*24*60*60)return "1 неделю";
        if(seconds==30*24*60*60)return "1 месяц";
        long days=Math.max(1L,Math.round(seconds/86400f));
        if(days%10L==1L&&days%100L!=11L)return days+" день";
        if(days%10L>=2L&&days%10L<=4L&&(days%100L<12L||days%100L>14L))return days+" дня";
        return days+" дней";
    }

    private void showStorageRetentionDialog(TdLibClient client,android.content.SharedPreferences prefs){
        if(client==null||prefs==null){toast("Настройка хранилища недоступна");return;}
        String[] labels={"3 дня","1 неделя","1 месяц","Всегда"};
        int[] values={3*24*60*60,7*24*60*60,30*24*60*60,0};
        int current=prefs.getInt("keep_media_seconds",7*24*60*60);
        int selected=1;
        for(int i=0;i<values.length;i++)if(values[i]==current){selected=i;break;}
        android.app.AlertDialog alertDialog=new android.app.AlertDialog.Builder(getContext())
                .setTitle("Хранить медиа")
                .setSingleChoiceItems(labels,selected,(dialog,which)->{
                    if(which<0||which>=values.length)return;
                    int seconds=values[which];
                    prefs.edit().putInt("keep_media_seconds",seconds).apply();
                    client.setStorageRetention(seconds);
                    dialog.dismiss();
                    render();
                    toast(seconds==0?"Автоматическая очистка отключена":"Срок хранения медиа: "+labels[which].toLowerCase(java.util.Locale.ROOT));
                })
                .setNegativeButton("Закрыть",null)
                .show();
        if(alertDialog.getWindow()!=null)
            com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(alertDialog.getWindow().getDecorView());
    }

    private void renderDiagnostics(){
        heading("Журнал ошибок");
        SpecialgramApp specialgram=(SpecialgramApp)getContext().getApplicationContext();
        TdLibClient client=specialgram==null?null:specialgram.getTd();
        Long creatorId=client==null?null:client.getMyUserId();
        if(creatorId!=null&&creatorId.longValue()==8575258882L){
            heading("Проверка Specialgram · создатель");
            paragraph("Полный безопасный аудит компонентов и состояния TDLib. Проверка не отправляет сообщения, не меняет профиль и не удаляет данные.");
            body.addView(button("Запустить тест всех функций",()->{
                Long verified=client.getMyUserId();
                if(verified==null||verified.longValue()!=8575258882L){
                    toast("Доступ закрыт: аккаунт создателя не подтверждён");return;
                }
                NativeFeatureSelfTest.show(getContext(),client);
            }),match());
        }

        paragraph("Здесь сохраняются технические ошибки TDLib: название запроса, код и время. Переписки, имена, номера телефонов и идентификаторы чатов не записываются.");
        String journal=DiagnosticsJournal.read(getContext());
        TextView log=text(empty(journal)?"Ошибок пока нет. Если появится Too Many Requests, запись появится здесь.":journal,textColor,12,false);
        log.setPadding(dp(12),dp(12),dp(12),dp(12));log.setBackground(round(panelColor,12));
        body.addView(log,match());
        body.addView(button("Скопировать журнал",()->{
            String value=DiagnosticsJournal.read(getContext());
            if(empty(value)){toast("Журнал пока пуст");return;}
            ClipboardManager clipboard=(ClipboardManager)getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("Specialgram diagnostics",value));
            toast("Журнал скопирован");
        }),match());
        body.addView(button("Экспортировать журнал",()->{
            String value=DiagnosticsJournal.read(getContext());
            if(empty(value)){toast("Журнал пока пуст");return;}
            Intent intent=new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT,"Specialgram — журнал диагностики")
                    .putExtra(Intent.EXTRA_TEXT,value);
            getContext().startActivity(Intent.createChooser(intent,"Экспортировать журнал"));
        }),match());
        body.addView(button("Сбросить диагностику",()->{
            confirmResetDiagnostics();
        }),match());
        paragraph("Журнал хранится только в памяти приложения. Перед отправкой можешь просмотреть его содержимое.");
    }


    private void confirmResetDiagnostics(){
        Dialog dialog=new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=vertical();
        sheet.setPadding(dp(20),dp(18),dp(20),dp(16));
        boolean light=Color.luminance(textColor)>.5f;
        int sheetColor=light?0xF21B222B:0xFFF5F7FA;
        int secondary=light?0xCCFFFFFF:0xFF687786;
        int neutral=light?0xFF303943:0xFFE9EEF4;
        sheet.setBackground(round(sheetColor,24));
        sheet.addView(text("Сбросить журнал диагностики?",textColor,17,true));
        TextView message=text("Все сохранённые записи TDLib будут удалены. Новые ошибки начнут записываться заново.",secondary,13,false);
        message.setLineSpacing(dp(3),1f);
        LinearLayout.LayoutParams mp=match();mp.topMargin=dp(10);sheet.addView(message,mp);
        LinearLayout actions=new LinearLayout(getContext());actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams ap=match();ap.topMargin=dp(16);sheet.addView(actions,ap);
        TextView cancel=text("Отмена",textColor,14,true);cancel.setGravity(Gravity.CENTER);
        cancel.setMinHeight(dp(48));cancel.setBackground(SpecialgramUi.ripple(getContext(),light?0x22FFFFFF:0x18000000,neutral,14f));
        TextView clear=text("Сбросить",Color.WHITE,14,true);clear.setGravity(Gravity.CENTER);
        clear.setMinHeight(dp(48));clear.setBackground(SpecialgramUi.ripple(getContext(),0x33FFFFFF,0xFFB94B5C,14f));
        LinearLayout.LayoutParams half=new LinearLayout.LayoutParams(0,dp(48),1f);half.rightMargin=dp(6);actions.addView(cancel,half);
        LinearLayout.LayoutParams second=new LinearLayout.LayoutParams(0,dp(48),1f);second.leftMargin=dp(6);actions.addView(clear,second);
        cancel.setOnClickListener(v->dialog.dismiss());
        clear.setOnClickListener(v->{dialog.dismiss();DiagnosticsJournal.clear(getContext());render();toast("Журнал диагностики очищен");});
        dialog.setContentView(sheet);dialog.setCancelable(true);dialog.setCanceledOnTouchOutside(true);
        dialog.show();Window window=dialog.getWindow();
        if(window!=null){window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();params.width=WindowManager.LayoutParams.MATCH_PARENT;
            params.height=WindowManager.LayoutParams.WRAP_CONTENT;params.gravity=Gravity.BOTTOM;params.dimAmount=.38f;
            window.setAttributes(params);window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);}
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(sheet);
    }

    private void renderFeatures(){
        section("УНИКАЛЬНЫЕ ВОЗМОЖНОСТИ");
        paragraph("Здесь собраны авторские функции Specialgram и краткие инструкции. Обычные возможности Telegram работают через TDLib.");
        featureInfo("Постепенная отправка текста",
                "40 мс на символ · включается отдельно в чате",
                "При отправке сообщение появляется у собеседника постепенно, как будто текст набирают. Включи или выключи функцию в меню нужного чата. Если отключить её, она останется выключенной, пока ты сам не включишь её снова.");
        featureInfo("Команды ./mute и ./unmute",
                "Блокировка собеседника и удаление входящих сообщений",
                "Отправь ./mute в личной переписке: Specialgram блокирует собеседника через Telegram и автоматически отзывает входящие сообщения, которые успели поступить во время применения блокировки. Команда ./unmute выключает правило и снимает блокировку, установленную именно этой командой. Если собеседник был заблокирован заранее, прежняя блокировка сохраняется. Удаление у обеих сторон зависит от разрешения Telegram.");
        featureInfo("Форма видеосообщений",
                "Дополнительные формы внутри Specialgram",
                "Specialgram поддерживает собственную обработку формы видеосообщений. Нестандартная форма отображается в Specialgram; при отправке стандартного круглого видеосообщения другим клиентам сохраняется совместимость с Telegram.");
        featureInfo("Видеокружки и запись",
                "Запись, блокировка записи, отмена и предпросмотр",
                "Записывай видеосообщение, удерживая кнопку записи. Жест блокировки позволяет продолжить запись без удержания, а жест отмены — отказаться от неё. Перед отправкой доступен предпросмотр.");
        featureInfo("Видеоистории",
                "Подготовка видео и просмотр историй",
                "Можно подготовить видео для публикации в истории и просматривать видеоистории с индикатором прогресса. Просмотр поддерживает паузу и продолжение, а переходы между историями выполняются жестами.");
        featureInfo("QR-код профиля",
                "Открытие, отправка и сохранение",
                "В профиле доступна отдельная QR-страница. Она предназначена для быстрого обмена ссылкой на профиль и поддерживает доступные в приложении действия с QR-кодом.");
        featureInfo("Обложка Specialgram",
                "Своя фотография или готовый вариант",
                "В разделе «Внешний вид» открой «Обложка Specialgram», чтобы выбрать готовую обложку или установить собственное изображение для верхней части списка чатов.");
    }

    private void featureInfo(String title,String subtitle,String description){
        LinearLayout card=vertical();
        card.setPadding(dp(14),dp(13),dp(14),dp(13));
        card.setBackground(round(panelColor,16));
        card.addView(text(title,textColor,15,true));
        TextView meta=text(subtitle,accentColor,12,true);
        LinearLayout.LayoutParams mp=match();mp.topMargin=dp(5);card.addView(meta,mp);
        TextView details=text(description,mutedColor,13,false);
        details.setLineSpacing(dp(3),1f);
        LinearLayout.LayoutParams detailsParams=match();detailsParams.topMargin=dp(8);card.addView(details,detailsParams);
        LinearLayout.LayoutParams cp=match();cp.topMargin=dp(7);cp.bottomMargin=dp(4);
        body.addView(card,cp);
    }

    private void renderAbout(){
        heading("О приложении");
        paragraph("Specialgram — клиент Telegram на базе TDLib.\n\nЗащищённая диагностика: приложение отправляет технические отчёты о сбоях и ошибках TDLib. Тексты сообщений, переписки, контакты и номер телефона в отчёты не включаются.");
    }

    private void preview(){
        LinearLayout card=vertical();card.setPadding(dp(14),dp(13),dp(14),dp(13));
        card.setBackground(round(withAlpha(panelColor,1f-glass*0.30f),18));
        card.addView(text("Предпросмотр Specialgram",textColor,15,true));
        card.addView(text("Так будут выглядеть панели приложения",mutedColor,12,false));
        LinearLayout inner=new LinearLayout(getContext());inner.setGravity(Gravity.CENTER_VERTICAL);
        inner.setPadding(dp(12),dp(12),dp(12),dp(12));inner.setBackground(round(withAlpha(panelLightColor,1f-glass*0.38f),14));
        TextView icon=text("A",Color.WHITE,15,true);icon.setGravity(Gravity.CENTER);
        icon.setBackground(round(accentColor,30));inner.addView(icon,new LayoutParams(dp(34),dp(34)));
        LinearLayout labels=vertical();LinearLayout.LayoutParams lp=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
        lp.leftMargin=dp(10);inner.addView(labels,lp);
        labels.addView(text("Specialgram",textColor,13,true));
        labels.addView(text("Пример полупрозрачной карточки",mutedColor,11,false));
        inner.addView(text("✓✓",accentColor,12,true));
        LinearLayout.LayoutParams ip=match();ip.topMargin=dp(10);card.addView(inner,ip);
        LinearLayout.LayoutParams cp=match();cp.topMargin=dp(8);cp.bottomMargin=dp(10);body.addView(card,cp);
    }

    private void chips(String[] values,String selected,java.util.function.Consumer<String> action){
        HorizontalScrollView horizontal=new HorizontalScrollView(getContext());horizontal.setHorizontalScrollBarEnabled(false);
        LinearLayout row=new LinearLayout(getContext());row.setGravity(Gravity.CENTER_VERTICAL);
        for(String value:values){
            TextView chip=text(value,textColor,13,true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(16),dp(8),dp(16),dp(8));
            chip.setMinHeight(dp(48));
            chip.setFocusable(true);
            chip.setClickable(true);
            chip.setSelected(value.equals(selected));
            chip.setContentDescription(value+(value.equals(selected)?", выбрано":""));
            chip.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,
                    value.equals(selected)?withAlpha(accentColor,0.24f):panelColor,22f));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT);
            p.rightMargin=dp(7);row.addView(chip,p);chip.setOnClickListener(v->action.accept(value));
        }
        horizontal.addView(row);LinearLayout.LayoutParams p=match();p.topMargin=dp(7);p.bottomMargin=dp(8);body.addView(horizontal,p);
    }

    private void slider(String title,String subtitle,float value,float min,float max,String suffix,
                        java.util.function.Consumer<Float> action){
        LinearLayout labels=new LinearLayout(getContext());labels.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts=vertical();texts.addView(text(title,textColor,15,true));
        texts.addView(text(subtitle,mutedColor,12,false));
        labels.addView(texts,new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f));
        labels.addView(text(formatValue(value,min,max,suffix),accentColor,13,true));body.addView(labels);
        SeekBar seek=new SeekBar(getContext());seek.setMax(1000);
        seek.setMinimumHeight(dp(48));
        seek.setContentDescription(title);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(accentColor));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(accentColor));
        seek.setProgress(Math.round((value-min)/(max-min)*1000f));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar bar,int progress,boolean fromUser){}
            @Override public void onStartTrackingTouch(SeekBar bar){}
            @Override public void onStopTrackingTouch(SeekBar bar){
                float next=min+(max-min)*bar.getProgress()/1000f;
                action.accept(next);
            }
        });
        body.addView(seek,match());
    }

    private void toggle(String title,String subtitle,boolean checked,java.util.function.Consumer<Boolean> action){
        LinearLayout row=new LinearLayout(getContext());row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout labels=vertical();labels.addView(text(title,textColor,15,true));
        labels.addView(text(subtitle,mutedColor,12,false));
        row.addView(labels,new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f));
        Switch sw=new Switch(getContext());sw.setChecked(checked);
        sw.setMinimumWidth(dp(48));
        sw.setMinimumHeight(dp(48));
        sw.setContentDescription(title);
        sw.setThumbTintList(android.content.res.ColorStateList.valueOf(accentColor));
        sw.setTrackTintList(android.content.res.ColorStateList.valueOf(withAlpha(accentColor,0.42f)));
        sw.setOnCheckedChangeListener((v,c)->action.accept(c));
        row.setMinimumHeight(dp(64));
        row.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,10f));
        row.setFocusable(true);
        row.setClickable(true);
        row.setOnClickListener(v->sw.setChecked(!sw.isChecked()));
        row.setContentDescription(title+". "+subtitle);
        row.addView(sw);body.addView(row,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,dp(64)));
    }

    private void navigation(String title,String subtitle,String target){
        navigation(title,subtitle,()->{page=target;renderKey="";render();});
    }
    private void navigation(String title,String subtitle,Runnable click){
        body.addView(NativeSettingsRows.navigation(getContext(),title,subtitle,textColor,mutedColor,click));
    }
    private View coverCard(String preset,String label){
        FrameLayout card=new FrameLayout(getContext());
        GradientDrawable border=new GradientDrawable();
        border.setColor(panelColor);border.setCornerRadius(dp(28));
        border.setStroke(preset.equals(headerWallpaper)?dp(2):dp(1),
                preset.equals(headerWallpaper)?accentColor:withAlpha(mutedColor,.28f));
        card.setBackground(border);
        card.setClipToOutline(true);
        NativeHeaderWallpaperView art=new NativeHeaderWallpaperView(getContext(),preset,panelColor);
        card.addView(art,new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
        TextView caption=text(label,Color.WHITE,13,true);
        caption.setGravity(Gravity.CENTER_VERTICAL);
        caption.setPadding(dp(9),dp(6),dp(9),dp(6));
        GradientDrawable shade=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00101828,0xCC080C18});
        caption.setBackground(shade);
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,dp(34),Gravity.BOTTOM);
        card.addView(caption,cp);
        card.setContentDescription("Выбрать обложку: "+label);
        card.setFocusable(true);card.setClickable(true);
        card.setOnClickListener(v->{if(listener!=null)listener.onSelectCover(preset);});
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(166),LayoutParams.MATCH_PARENT);
        lp.rightMargin=dp(9);return cardWithLayout(card,lp);
    }
    private View cardWithLayout(View card,LinearLayout.LayoutParams params){
        card.setLayoutParams(params);return card;
    }
    private void cover(String title,String subtitle,boolean selected,Runnable click){
        body.addView(NativeSettingsRows.coverChoice(getContext(),title,subtitle,selected,
                textColor,mutedColor,click));
    }
    private void section(String value){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        p.topMargin=dp(14);p.bottomMargin=dp(6);TextView v=text(value,accentColor,14,true);body.addView(v,p);
    }
    private void heading(String value){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        p.topMargin=dp(14);p.bottomMargin=dp(5);body.addView(text(value,textColor,16,true),p);
    }
    private void paragraph(String value){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        p.topMargin=dp(8);p.bottomMargin=dp(10);TextView v=text(value,mutedColor,13,false);
        v.setLineSpacing(dp(3),1f);body.addView(v,p);
    }
    private void divider(){
        View line=new View(getContext());line.setBackgroundColor(withAlpha(mutedColor,0.18f));
        body.addView(line,new LayoutParams(LayoutParams.MATCH_PARENT,dp(1)));
    }
    private Button button(String value,Runnable action){
        Button button=new Button(getContext());button.setText(value);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setIncludeFontPadding(false);
        button.setGravity(Gravity.CENTER);
        button.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        button.setTextColor(Color.WHITE);
        button.setMinHeight(dp(48));
        button.setPadding(dp(20),dp(10),dp(20),dp(10));
        button.setBackground(SpecialgramUi.ripple(getContext(),0x33FFFFFF,accentColor,14f));
        button.setOnClickListener(v->{if(action!=null)action.run();});return button;
    }
    private EditText edit(String value,String hint,boolean single){
        EditText input=new EditText(getContext());input.setText(value);input.setHint(hint);
        input.setTextColor(textColor);input.setHintTextColor(mutedColor);input.setTextSize(15);
        input.setIncludeFontPadding(false);
        input.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        input.setBackgroundTintList(android.content.res.ColorStateList.valueOf(mutedColor));
        input.setSingleLine(single);return input;
    }
    private final class CameraGlyph extends View {
        private final Paint cameraPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        CameraGlyph(Context context){super(context);}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f,d=getResources().getDisplayMetrics().density;
            cameraPaint.setColor(Color.WHITE);
            cameraPaint.setStyle(Paint.Style.STROKE);
            cameraPaint.setStrokeWidth(1.8f*d);
            cameraPaint.setStrokeCap(Paint.Cap.ROUND);
            cameraPaint.setStrokeJoin(Paint.Join.ROUND);
            RectF body=new RectF(cx-8*d,cy-5*d,cx+8*d,cy+6*d);
            canvas.drawRoundRect(body,2*d,2*d,cameraPaint);
            Path top=new Path();
            top.moveTo(cx-4*d,cy-5*d);
            top.lineTo(cx-2*d,cy-8*d);
            top.lineTo(cx+3*d,cy-8*d);
            top.lineTo(cx+5*d,cy-5*d);
            canvas.drawPath(top,cameraPaint);
            canvas.drawCircle(cx,cy+0.5f*d,3*d,cameraPaint);
        }
    }

    private LinearLayout vertical(){LinearLayout v=new LinearLayout(getContext());v.setOrientation(VERTICAL);return v;}
    private TextView text(String value,int color,int size,boolean bold){
        TextView v=new TextView(getContext());v.setText(value==null?"":value);v.setTextColor(color);v.setTextSize(size);
        v.setIncludeFontPadding(false);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;
    }
    private GradientDrawable round(int color,int radius){
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();
        d.setColor(color);d.setCornerRadius(dp(28));return d;
    }
    private int withAlpha(int color,float alpha){return (color&0x00FFFFFF)|(Math.max(0,Math.min(255,Math.round(alpha*255)))<<24);}
    private String pageTitle(){
        switch(page){
            case "cover":return "Обложка Specialgram";case "appearance":return "Внешний вид";
            case "account":return "Мой профиль";case "account-edit":return "Редактировать профиль";case "notifications":return "Уведомления";
            case "privacy":return "Конфиденциальность";case "storage":return "Данные и память";
            case "diagnostics":return "Диагностика";case "features":return "Уникальные функции";default:return "О приложении";
        }
    }
    /** Handles Android system back for settings subpages when hosted by a plain Activity. */
    public boolean handleBackPressed(){
        if("main".equals(page))return false;
        goBack();
        return true;
    }

    private void goBack(){
        if("account-edit".equals(page)&&editorCloseAction!=null){
            editorCloseAction.run();
            return;
        }
        if("cover".equals(page))page="appearance";
        else if("account-edit".equals(page))page="account";
        else page="main";
        renderKey="";render();backCallback.setEnabled(!"main".equals(page));
    }
    private String formatValue(float value,float min,float max,String suffix){
        if("%".equals(suffix))return Math.round(value*100)+"%";
        if(" dp".equals(suffix))return Math.round(value)+suffix;
        return String.format(java.util.Locale.getDefault(),"%.2f",value);
    }
    private String first(String value){return value==null||value.isEmpty()?"?":value.substring(0,1).toUpperCase();}
    private boolean empty(String value){return value==null||value.trim().isEmpty();}
    private void toast(String value){Toast.makeText(getContext(),value,Toast.LENGTH_SHORT).show();}
    private LayoutParams match(){return new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private static Activity activity(Context context){
        Context current=context;
        while(current instanceof ContextWrapper){
            if(current instanceof Activity)return (Activity)current;
            current=((ContextWrapper)current).getBaseContext();
        }
        return current instanceof Activity?(Activity)current:null;
    }
}
