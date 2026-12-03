package com.dikster.specialgram;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.database.Cursor;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.provider.ContactsContract;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;
import org.drinkless.tdlib.TdApi;
import com.dikster.specialgram.theme.SpecialgramTheme;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsAnimationCompat;
import androidx.core.view.ViewCompat;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;
import java.io.File;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Map;

/**
 * Native Android application shell. Chat list, folders, stories, settings and
 * conversation controls are rendered by the Java Android Views coordinators.
 */
public final class MainActivity extends Activity implements LifecycleOwner {
    private static volatile boolean appVisible;
    public static boolean isAppVisible(){return appVisible;}
    private final LifecycleRegistry lifecycleRegistry = new LifecycleRegistry(this);
    @Override public Lifecycle getLifecycle(){return lifecycleRegistry;}
    private static final int PICK_PROFILE=11, PICK_HEADER=12, PICK_CHAT_PHOTO=13,
            PICK_DOCUMENT=14, PICK_STORY_PHOTO=15, PICK_STORY_VIDEO=16, PICK_CHAT_GIF=18, PICK_CHAT_STICKER=19,
            CAPTURE_STORY_PHOTO=20, CAPTURE_STORY_VIDEO=21, REQUEST_ATTACHMENT_ACCESS=2003,
            REQUEST_PROFILE_PHOTO_ACCESS=2004;
    // Default dark palette is shared with native views through SpecialgramTheme.
    private static final int BG=SpecialgramTheme.BACKGROUND, PANEL=SpecialgramTheme.SURFACE,
            PANEL_LIGHT=SpecialgramTheme.SURFACE_ELEVATED, TEXT=SpecialgramTheme.TEXT_PRIMARY,
            MUTED=SpecialgramTheme.TEXT_SECONDARY, ACCENT=SpecialgramTheme.ACCENT,
            INCOMING=SpecialgramTheme.INCOMING_BUBBLE, OUTGOING=SpecialgramTheme.OUTGOING_BUBBLE;

    private final Handler handler=new Handler(Looper.getMainLooper());
    private final java.util.concurrent.atomic.AtomicBoolean stateRefreshScheduled =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private final java.util.concurrent.ExecutorService attachmentPreparationExecutor=java.util.concurrent.Executors.newSingleThreadExecutor();
    private SpecialgramApp app;
    private TdLibClient td;
    private FrameLayout root;
    private NativeChatsScreenView chatsView;
    private NativeConversationScreenView conversationView;
    private TgChat selectedChat;
    private NativeCallDialog callDialog;
    private TgCallState callDialogState;
    private String phone="",code="",password="",email="",emailCode="",registrationName="",deviceLink="",query="",contactsQuery="";
    private String themeName="Telegram",accentName="По теме",wallpaperName="По теме",
            headerWallpaper=null,videoNoteShape="circle";
    private float glass=.35f,fontScale=1f,bubbleRadius=18f;
    private final java.util.WeakHashMap<android.widget.TextView,float[]> fontScaleBaselines=new java.util.WeakHashMap<>();
    private float lastAppliedFontScale=Float.NaN;
    private boolean compactChats=false,sortNewest=true;
    private long pendingNotificationChatId,pendingContactChatId,pendingMediaChatId;
    private Object[] lastSnapshot;
    private int statusBarInset,bottomSystemInset;
    private boolean keyboardVisible;
    private boolean edgeBackCandidate,edgeBackActive;
    private float edgeBackStartX,edgeBackStartY;
    private int edgeBackTouchSlop;
    private android.view.VelocityTracker edgeBackVelocity;
    private File pendingStoryCaptureFile;

    private final Runnable refreshTask=new Runnable(){
        @Override public void run(){
            if(isFinishing()||td==null)return;
            Object[] snapshot=snapshot();
            if(!sameSnapshot(snapshot,lastSnapshot)){
                lastSnapshot=snapshot;
                render(snapshot);
            }
            handler.postDelayed(this,250L);
        }
    };

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE);
        app=(SpecialgramApp)getApplication();
        td=app.getTd();
        observeTdLibStateChanges();
        cleanupExpiredTemporaryMedia();
        Window window=getWindow();
        WindowCompat.setDecorFitsSystemWindows(window,false);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(BG);
        WindowCompat.getInsetsController(window,window.getDecorView()).setAppearanceLightStatusBars(false);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        loadPreferences();
        edgeBackTouchSlop=android.view.ViewConfiguration.get(this).getScaledTouchSlop();
        syncSystemBars();
        pendingNotificationChatId=getIntent().getLongExtra("specialgram_notification_chat_id",0L);
        root=new FrameLayout(this);
        root.setBackgroundColor(BG);
        ViewCompat.setOnApplyWindowInsetsListener(root,(view,insets)->{
            statusBarInset=insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            int navigationBottom=insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            int imeBottom=insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            boolean imeVisible=imeBottom>0;
            bottomSystemInset=Math.max(navigationBottom,imeBottom);
            applyRootInsets();
            if(imeVisible&&!keyboardVisible&&conversationView!=null)
                conversationView.post(conversationView::scrollToLatestMessage);
            keyboardVisible=imeVisible;
            return insets;
        });
        // Keep the composer attached to the keyboard throughout the IME animation,
        // not only after Android dispatches the final inset.
        ViewCompat.setWindowInsetsAnimationCallback(root,
                new WindowInsetsAnimationCompat.Callback(
                        WindowInsetsAnimationCompat.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                    @Override public WindowInsetsCompat onProgress(WindowInsetsCompat insets,
                            List<WindowInsetsAnimationCompat> runningAnimations) {
                        int navigationBottom=insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
                        int imeBottom=insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
                        bottomSystemInset=Math.max(navigationBottom,imeBottom);
                        applyRootInsets();
                        return insets;
                    }
                });
        setContentView(root);
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                !=android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1001);
        handler.post(refreshTask);
    }

    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        setIntent(intent);
        if(intent==null)return;
        long chatId=intent.getLongExtra("specialgram_notification_chat_id",0L);
        if(chatId<=0L)return;
        pendingNotificationChatId=chatId;
        if(td!=null&&td.getAuth().getValue()==Auth.Ready){
            TgChat target=findChat(td.getChats().getValue(),chatId);
            if(target!=null){
                selectedChat=target;
                pendingNotificationChatId=0L;
                td.openChat(chatId);
                refreshNow();
            }
        }
    }

    private void loadPreferences(){
        android.content.SharedPreferences p=getSharedPreferences("appearance",MODE_PRIVATE);
        themeName=p.getString("theme","Telegram");glass=p.getFloat("glass",.35f);
        fontScale=p.getFloat("fontScale",1f);accentName=p.getString("accent","По теме");
        bubbleRadius=p.getFloat("bubbleRadius",18f);wallpaperName=p.getString("wallpaper","По теме");
        compactChats=p.getBoolean("compactChats",false);headerWallpaper=p.getString("headerWallpaper",null);
        videoNoteShape=p.getString("videoNoteShape","circle");
    }
    private void savePreferences(){
        getSharedPreferences("appearance",MODE_PRIVATE).edit().putString("theme",themeName)
                .putFloat("glass",glass).putFloat("fontScale",fontScale).putString("accent",accentName)
                .putFloat("bubbleRadius",bubbleRadius).putString("wallpaper",wallpaperName)
                .putBoolean("compactChats",compactChats).putString("headerWallpaper",headerWallpaper)
                .putString("videoNoteShape",videoNoteShape).apply();
    }

    private Object[] snapshot(){
        return new Object[]{td.getAuth().getValue(),td.getChats().getValue(),td.getContacts().getValue(),
                td.getStories().getValue(),td.getMessages().getValue(),td.getSearchResults().getValue(),
                td.getProfile().getValue(),td.getAccount().getValue(),td.getPrivacyLastSeen().getValue(),
                td.getPrivacyPhone().getValue(),td.getPrivacyPhoto().getValue(),td.getOperationError().getValue(),
                td.getChatFolders().getValue(),td.getArchivedStories().getValue(),td.getProfileMusic().getValue(),
                td.getPrivacyExtra().getValue(),td.getCallState().getValue()};
    }
    private boolean sameSnapshot(Object[] a,Object[] b){
        if(a==null||b==null)return false;
        for(int i=0;i<a.length;i++)if(a[i]!=b[i])return false;
        return true;
    }

    @SuppressWarnings("unchecked")
    private void render(Object[] s){
        syncSystemBars();
        Auth auth=(Auth)s[0];
        if(auth==Auth.Loading){showLoading("Подключаемся к Telegram…","Пожалуйста, подождите");return;}
        if(auth==Auth.Phone){showAuth("Ваш номер телефона","Введите номер в международном формате",phone,"Продолжить",false,()->{td.clearOperationError();td.phone(phone);},v->phone=v,authErrorMessage((String)s[11]));return;}
        if(auth==Auth.Code){showAuth("Код подтверждения","Мы отправили код в Telegram или SMS",code,"Подтвердить",false,()->{td.clearOperationError();td.code(code);},v->code=v,authErrorMessage((String)s[11]));return;}
        if(auth==Auth.Password){showAuth("Облачный пароль","Введите пароль двухэтапной проверки",password,"Войти",true,()->{td.clearOperationError();td.password(password);},v->password=v,authErrorMessage((String)s[11]));return;}
        if(auth==Auth.Email){showAuth("Электронная почта","Введите адрес почты для получения кода входа",email,"Продолжить",false,()->{td.clearOperationError();td.email(email);},v->email=v,authErrorMessage((String)s[11]));return;}
        if(auth==Auth.EmailCode){showAuth("Код из почты","Введите код, отправленный на вашу электронную почту",emailCode,"Подтвердить",false,()->{td.clearOperationError();td.emailCode(emailCode);},v->emailCode=v,authErrorMessage((String)s[11]));return;}
        if(auth instanceof Auth.Registration){Auth.Registration registration=(Auth.Registration)auth;String details="Введите имя и фамилию (фамилию можно не указывать). Нажимая кнопку ниже, вы принимаете условия Telegram.";if(registration.getMinimumAge()>0)details+="\n\nМинимальный возраст: "+registration.getMinimumAge()+".";if(!registration.getTermsText().trim().isEmpty())details+="\n\nУсловия Telegram:\n"+registration.getTermsText();showAuth("Создание аккаунта",details,registrationName,"Принимаю и создать аккаунт",false,()->{String value=registrationName==null?"":registrationName.trim();int split=value.indexOf(' ');String first=split<0?value:value.substring(0,split).trim();String last=split<0?"":value.substring(split+1).trim();td.clearOperationError();td.register(first,last);},v->registrationName=v,authErrorMessage((String)s[11]));return;}
        if(auth instanceof Auth.DeviceConfirmation){deviceLink=((Auth.DeviceConfirmation)auth).getLink();showAuth("Подтверждение на другом устройстве","Отсканируйте этот QR-код камерой Telegram на устройстве, где вы уже вошли в аккаунт",deviceLink,"",false,()->{},v->deviceLink=v,authErrorMessage((String)s[11]));return;}
        if(auth instanceof Auth.Error){showLoading("Не удалось подключиться",((Auth.Error)auth).getText());return;}
        if(auth!=Auth.Ready)return;

        List<TgChat> chats=(List<TgChat>)s[1];
        List<TgContact> contacts=(List<TgContact>)s[2];
        List<TgStory> stories=(List<TgStory>)s[3];
        List<TgMessage> messages=(List<TgMessage>)s[4];
        List<TgMessage> search=(List<TgMessage>)s[5];
        TgProfile profile=(TgProfile)s[6];
        TgAccount account=(TgAccount)s[7];
        String privacyLast=(String)s[8],privacyPhone=(String)s[9],privacyPhoto=(String)s[10];
        String error=(String)s[11];
        List<TgChatFolder> folders=(List<TgChatFolder>)s[12];
        List<TgStory> archivedStories=(List<TgStory>)s[13];
        String profileMusic=(String)s[14];
        Map<Integer,String> privacyExtra=(Map<Integer,String>)s[15];
        TgCallState activeCall=(TgCallState)s[16];
        td.loadMyArchivedStories();
        if(selectedChat==null&&pendingNotificationChatId>0L){
            TgChat notificationChat=findChat(chats,pendingNotificationChatId);
            if(notificationChat!=null){
                selectedChat=notificationChat;
                pendingNotificationChatId=0L;
                td.openChat(notificationChat.getId());
            }
        }
        if(selectedChat==null){
            conversationView=null;
            int screenBg=screenBackground();
            int baseSurface=screenPanel(),baseSurfaceLight=screenPanelLight();
            int screenPanel=(baseSurface&0x00FFFFFF)|((int)(255f*(1f-glass*.45f))<<24);
            int screenPanelLight=(baseSurfaceLight&0x00FFFFFF)|((int)(255f*(1f-glass*.52f))<<24);
            root.setBackgroundColor(screenBg);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            if(Build.VERSION.SDK_INT>=29)getWindow().setNavigationBarContrastEnforced(false);
            androidx.core.view.WindowInsetsControllerCompat bars=
                    WindowCompat.getInsetsController(getWindow(),getWindow().getDecorView());
            bars.setAppearanceLightStatusBars(isLightTheme());
            bars.setAppearanceLightNavigationBars(isLightTheme());
            NativeChatsScreenView.State state=new NativeChatsScreenView.State(chats,contacts,stories,archivedStories,profileMusic,
                    query,contactsQuery,sortNewest,compactChats,account,error,privacyLast,privacyPhone,
                    privacyPhoto,themeName,glass,fontScale,accentName,bubbleRadius,wallpaperName,
                    headerWallpaper,screenBg,screenPanel,screenText(),screenMuted(),accentColor(),screenPanelLight,
                    folders,td.getMyUserId()==null?0L:td.getMyUserId(),
                    td.getMyChatId()==null?0L:td.getMyChatId(),privacyExtra);
            if(chatsView==null){
                chatsView=new NativeChatsScreenView(this,state,chatListener());
                setScreenWithTransition(chatsView, false);
                chatsView.post(this::applyConfiguredFontScale);
            }else{
                chatsView.update(state,chatListener());
                if(chatsView.getParent()!=root)setScreenWithTransition(chatsView,false);
            }
            chatsView.setBottomInset(bottomSystemInset);
        }else{
            applyRootInsets();
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            if(Build.VERSION.SDK_INT>=29)getWindow().setNavigationBarContrastEnforced(false);
            TgChat current=findChat(chats,selectedChat.getId());
            if(current!=null)selectedChat=current;
            int basePanel=screenPanel(),basePanelLight=screenPanelLight();
            int panel=(basePanel&0x00FFFFFF)|(((int)(255*(1f-glass*.30f)))<<24);
            int panelLight=(basePanelLight&0x00FFFFFF)|(((int)(255*(1f-glass*.38f)))<<24);
            if(conversationView==null){
                conversationView=new NativeConversationScreenView(this,selectedChat,chats,messages,search,
                        profile,videoNoteShape,error,screenBackground(),chatBackground(),panel,panelLight,screenText(),screenMuted(),
                        accentColor(),INCOMING,outgoingBubbleColor(),bubbleRadius,conversationListener());
                setScreenWithTransition(conversationView, true);
                bindConversationInsets(conversationView);
                conversationView.post(this::applyConfiguredFontScale);
            }else conversationView.update(selectedChat,chats,messages,search,profile,videoNoteShape,error,
                    screenBackground(),chatBackground(),panel,panelLight,screenText(),screenMuted(),accentColor(),INCOMING,outgoingBubbleColor(),
                    bubbleRadius,conversationListener());
            conversationView.setBottomInset(bottomSystemInset);
        }
        if(appVisible)updateCallDialog(activeCall);
    }

    /** Applies the Specialgram text-size preference to the currently attached screen. */
    private void applyConfiguredFontScale(){
        if(root==null)return;
        float scale=Math.max(.85f,Math.min(1.25f,fontScale));
        if(!Float.isNaN(lastAppliedFontScale)
                &&Math.abs(lastAppliedFontScale-scale)<.001f)return;
        // The default 1.0 scale needs no traversal at all. This is important on
        // startup, when the chat list may contain a large number of attached views.
        if(Float.isNaN(lastAppliedFontScale)&&Math.abs(scale-1f)<.001f){
            lastAppliedFontScale=scale;
            return;
        }
        applyConfiguredFontScale(root,scale);
        lastAppliedFontScale=scale;
    }

    private void applyConfiguredFontScale(View view,float scale){
        if(view instanceof android.widget.TextView){
            android.widget.TextView text=(android.widget.TextView)view;
            float current=text.getTextSize();
            float[] baseline=fontScaleBaselines.get(text);
            if(baseline==null){
                baseline=new float[]{current,current};
                fontScaleBaselines.put(text,baseline);
            }else if(Math.abs(current-baseline[1])>.5f){
                // The view changed its own type size since the last pass; adopt
                // that new design size before applying the user's scale factor.
                baseline[0]=current;
            }
            float scaled=baseline[0]*scale;
            if(Math.abs(current-scaled)>.5f)
                text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,scaled);
            baseline[1]=scaled;
        }
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)
                applyConfiguredFontScale(group.getChildAt(i),scale);
        }
    }

    /**
     * Consistent lightweight screen transition. The incoming screen is faded and
     * translated a few dp; animations are hardware-friendly and short enough not
     * to delay navigation or interfere with chat scrolling.
     */

    private void bindConversationInsets(NativeConversationScreenView target){
        if(target==null)return;
        ViewCompat.setOnApplyWindowInsetsListener(target,(view,insets)->{
            int navigationBottom=insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            int imeBottom=insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            target.setBottomInset(Math.max(navigationBottom,imeBottom));
            return insets;
        });
        ViewCompat.setWindowInsetsAnimationCallback(target,
                new WindowInsetsAnimationCompat.Callback(
                        WindowInsetsAnimationCompat.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                    @Override public WindowInsetsCompat onProgress(WindowInsetsCompat insets,
                            List<WindowInsetsAnimationCompat> runningAnimations) {
                        int navigationBottom=insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
                        int imeBottom=insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
                        target.setBottomInset(Math.max(navigationBottom,imeBottom));
                        return insets;
                    }
                });
        ViewCompat.requestApplyInsets(target);
    }


    private void applyRootInsets(){
        // Draw the chat list all the way behind the transparent system navigation area.
        if(root!=null)root.setPadding(0,statusBarInset,0,0);
        if(chatsView!=null)chatsView.setBottomInset(selectedChat==null?bottomSystemInset:0);
        if(conversationView!=null)conversationView.setBottomInset(selectedChat==null?0:bottomSystemInset);
    }

    private void setScreenWithTransition(View screen, boolean fromRight){
        if(screen==null||root==null)return;
        lastAppliedFontScale=Float.NaN;
        float density=getResources().getDisplayMetrics().density;
        View current=root.getChildCount()>0?root.getChildAt(root.getChildCount()-1):null;
        final View previous=current==screen?null:current;
        final boolean previousWasClickable=previous!=null&&previous.isClickable();
        // The first screen is the app's initial frame, not a navigation transition.
        // Drawing it fully opaque avoids the launch-time black/transparent flash.
        if(previous==null){
            if(screen.getParent() instanceof android.view.ViewGroup)
                ((android.view.ViewGroup)screen.getParent()).removeView(screen);
            screen.animate().cancel();
            screen.setAlpha(1f);screen.setScaleX(1f);screen.setScaleY(1f);
            screen.setTranslationX(0f);screen.setTranslationY(0f);
            root.addView(screen,new FrameLayout.LayoutParams(-1,-1));
            return;
        }
        // A screen switch is a two-sided transition: keep the current screen visible
        // underneath while the destination enters, then detach it after the fade-out.
        if(screen.getParent() instanceof android.view.ViewGroup){
            ((android.view.ViewGroup)screen.getParent()).removeView(screen);
        }
        screen.animate().cancel();
        screen.setAlpha(0f);
        screen.setScaleX(.985f);
        screen.setScaleY(.985f);
        screen.setTranslationX((fromRight?16f:-10f)*density);
        root.addView(screen,new FrameLayout.LayoutParams(-1,-1));
        screen.bringToFront();
        screen.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f)
                .setDuration(280L)
                .setInterpolator(new android.view.animation.PathInterpolator(.22f,.78f,.18f,1f))
                .withLayer()
                .start();
        if(previous!=null){
            previous.animate().cancel();
            previous.setClickable(false);
            previous.animate().alpha(0f)
                    .translationX((fromRight?-10f:10f)*density)
                    .setDuration(190L)
                    .setInterpolator(new android.view.animation.PathInterpolator(.22f,.78f,.18f,1f))
                    .withLayer()
                    .withEndAction(()->{
                        if(previous.getParent()==root)root.removeView(previous);
                        previous.setAlpha(1f);
                        previous.setTranslationX(0f);
                        previous.setClickable(previousWasClickable);
                    }).start();
        }
    }

    private void syncSystemBars(){
        Window window=getWindow();
        if(window==null)return;
        int surface=screenBackground();
        window.setNavigationBarColor(surface);
        androidx.core.view.WindowInsetsControllerCompat bars=
                WindowCompat.getInsetsController(window,window.getDecorView());
        bars.setAppearanceLightStatusBars(isLightTheme());
        bars.setAppearanceLightNavigationBars(isLightTheme());
    }
    private boolean followsSystemTheme(){return "Telegram".equalsIgnoreCase(themeName)||"По теме".equalsIgnoreCase(themeName);}
    private boolean systemIsLight(){
        return (getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)
                ==Configuration.UI_MODE_NIGHT_NO;
    }
    private boolean isLightTheme(){
        if("Светлая".equalsIgnoreCase(themeName))return true;
        if(followsSystemTheme())return systemIsLight();
        return false;
    }
    private int screenBackground(){
        if("Midnight".equalsIgnoreCase(themeName))return 0xFF000000;
        if("Aurora".equalsIgnoreCase(themeName))return 0xFF101D25;
        if("Rose".equalsIgnoreCase(themeName))return 0xFF21151F;
        if("Космос".equalsIgnoreCase(themeName))return 0xFF111022;
        if("Графит".equalsIgnoreCase(themeName))return 0xFF17191D;
        if("Изумруд".equalsIgnoreCase(themeName))return 0xFF101D19;
        if("Розовый шёлк".equalsIgnoreCase(themeName))return 0xFF241820;
        if("Лаванда".equalsIgnoreCase(themeName))return 0xFF1D1926;
        if("Градиент · Закат".equalsIgnoreCase(themeName))return 0xFF241A20;
        if("Градиент · Океан".equalsIgnoreCase(themeName))return 0xFF102027;
        if("Градиент · Север".equalsIgnoreCase(themeName))return 0xFF14201F;
        if("Радуга".equalsIgnoreCase(themeName))return 0xFF171923;
        return isLightTheme()?0xFFF2F2EE:BG;
    }
    private int screenPanel(){
        if("Midnight".equalsIgnoreCase(themeName))return 0xFF090909;
        if("Aurora".equalsIgnoreCase(themeName))return 0xFF182C35;
        if("Rose".equalsIgnoreCase(themeName))return 0xFF2D1D2B;
        if("Космос".equalsIgnoreCase(themeName))return 0xFF1B1A32;
        if("Графит".equalsIgnoreCase(themeName))return 0xFF202329;
        if("Изумруд".equalsIgnoreCase(themeName))return 0xFF172720;
        if("Розовый шёлк".equalsIgnoreCase(themeName))return 0xFF30202A;
        if("Лаванда".equalsIgnoreCase(themeName))return 0xFF262132;
        if("Градиент · Закат".equalsIgnoreCase(themeName))return 0xFF302029;
        if("Градиент · Океан".equalsIgnoreCase(themeName))return 0xFF172C35;
        if("Градиент · Север".equalsIgnoreCase(themeName))return 0xFF1A302B;
        if("Радуга".equalsIgnoreCase(themeName))return 0xFF242534;
        return isLightTheme()?0xFFFFFFFF:PANEL;
    }
    private int screenPanelLight(){
        if("Midnight".equalsIgnoreCase(themeName))return 0xFF151515;
        if("Aurora".equalsIgnoreCase(themeName))return 0xFF24404A;
        if("Rose".equalsIgnoreCase(themeName))return 0xFF3B2938;
        if("Космос".equalsIgnoreCase(themeName))return 0xFF2A2848;
        if("Графит".equalsIgnoreCase(themeName))return 0xFF292C32;
        if("Изумруд".equalsIgnoreCase(themeName))return 0xFF1C332B;
        if("Розовый шёлк".equalsIgnoreCase(themeName))return 0xFF392530;
        if("Лаванда".equalsIgnoreCase(themeName))return 0xFF30283D;
        if("Градиент · Закат".equalsIgnoreCase(themeName))return 0xFF3B2630;
        if("Градиент · Океан".equalsIgnoreCase(themeName))return 0xFF1C3541;
        if("Градиент · Север".equalsIgnoreCase(themeName))return 0xFF203A35;
        if("Радуга".equalsIgnoreCase(themeName))return 0xFF292A3B;
        return isLightTheme()?0xFFE9E9E3:PANEL_LIGHT;
    }
    private int screenText(){return isLightTheme()?0xFF24251F:TEXT;}
    private int screenMuted(){
        if(isLightTheme())return 0xFF73746B;
        if("Aurora".equalsIgnoreCase(themeName))return 0xFF91B7B8;
        if("Rose".equalsIgnoreCase(themeName))return 0xFFB99AAE;
        if("Космос".equalsIgnoreCase(themeName))return 0xFFA7A3CB;
        if("Графит".equalsIgnoreCase(themeName))return 0xFFA2A7B1;
        if("Изумруд".equalsIgnoreCase(themeName))return 0xFF93B5A4;
        if("Розовый шёлк".equalsIgnoreCase(themeName))return 0xFFC5A1B3;
        if("Лаванда".equalsIgnoreCase(themeName))return 0xFFB2A5D1;
        if("Градиент · Закат".equalsIgnoreCase(themeName))return 0xFFC4A0A3;
        if("Градиент · Океан".equalsIgnoreCase(themeName))return 0xFF94B6C2;
        if("Градиент · Север".equalsIgnoreCase(themeName))return 0xFF9BBEB0;
        if("Радуга".equalsIgnoreCase(themeName))return 0xFFAAAAC7;
        return MUTED;
    }

    private int accentColor(){
        switch(accentName){
            case "Фиолетовый":return 0xFF9B82FF;
            case "Мятный":return 0xFF42D6B5;
            case "Розовый":return 0xFFFF78B7;
            default:
                if("Aurora".equalsIgnoreCase(themeName))return 0xFF53D6B2;
                if("Rose".equalsIgnoreCase(themeName))return 0xFFFF82B2;
                if("Космос".equalsIgnoreCase(themeName)||"Лаванда".equalsIgnoreCase(themeName))return 0xFF9D91FF;
                if("Графит".equalsIgnoreCase(themeName))return 0xFFB8C0CC;
                if("Изумруд".equalsIgnoreCase(themeName))return 0xFF76C9A0;
                if("Розовый шёлк".equalsIgnoreCase(themeName))return 0xFFE58BAA;
                if("Градиент · Закат".equalsIgnoreCase(themeName))return 0xFFE98B75;
                if("Градиент · Океан".equalsIgnoreCase(themeName))return 0xFF62BFD0;
                if("Градиент · Север".equalsIgnoreCase(themeName))return 0xFF78C9B0;
                if("Радуга".equalsIgnoreCase(themeName))return 0xFFB28AFF;
                return ACCENT;
        }
    }
    private int chatBackground(){
        switch(wallpaperName){
            case "Глубокая ночь":return 0xFF11120F;
            case "Океан":return 0xFF0A2028;
            case "Сумерки":return 0xFF211629;
            default:
                if("Градиент · Закат".equalsIgnoreCase(themeName))return 0xFF21171D;
                if("Градиент · Океан".equalsIgnoreCase(themeName))return 0xFF0C1C24;
                if("Градиент · Север".equalsIgnoreCase(themeName))return 0xFF101D1B;
                if("Радуга".equalsIgnoreCase(themeName))return 0xFF171823;
                return screenBackground();
        }
    }

    private int outgoingBubbleColor(){
        switch(accentName){
            case "Фиолетовый":return 0xFF573D8C;
            case "Мятный":return 0xFF245F58;
            case "Розовый":return 0xFF743E5A;
            default:
                if("Космос".equalsIgnoreCase(themeName))return 0xFF51457F;
                if("Rose".equalsIgnoreCase(themeName))return 0xFF704054;
                if("Aurora".equalsIgnoreCase(themeName))return 0xFF245D55;
                if("Графит".equalsIgnoreCase(themeName))return 0xFF657D98;
                if("Изумруд".equalsIgnoreCase(themeName))return 0xFF568B68;
                if("Розовый шёлк".equalsIgnoreCase(themeName))return 0xFFB85F86;
                if("Лаванда".equalsIgnoreCase(themeName))return 0xFF9A75B8;
                if("Градиент · Закат".equalsIgnoreCase(themeName))return 0xFFB36B42;
                if("Градиент · Океан".equalsIgnoreCase(themeName))return 0xFF347F9C;
                if("Градиент · Север".equalsIgnoreCase(themeName))return 0xFF397F72;
                if("Радуга".equalsIgnoreCase(themeName))return 0xFF7C4F9F;
                return 0xFF3390EC;
        }
    }
    private TgChat findChat(List<TgChat> chats,long id){
        for(TgChat c:chats)if(c.getId()==id)return c;return null;
    }

    private void showLoading(String title,String subtitle){
        chatsView=null;conversationView=null;
        setScreenWithTransition(NativeEntryPanel.loading(this,title,subtitle,BG,TEXT,MUTED,ACCENT), false);
    }
    private String authErrorMessage(String raw){
        if(raw==null||raw.trim().isEmpty())return null;
        String value=raw.trim();
        String normalized=value.toUpperCase(java.util.Locale.ROOT);
        if(normalized.contains("PHONE_NUMBER_INVALID"))return "Проверьте номер телефона. Нужен международный формат с кодом страны.";
        if(normalized.contains("PHONE_CODE_INVALID")||normalized.contains("CODE_INVALID"))return "Неверный код подтверждения. Проверьте код и попробуйте ещё раз.";
        if(normalized.contains("PHONE_CODE_EXPIRED")||normalized.contains("CODE_EXPIRED"))return "Срок действия кода истёк. Запросите новый код.";
        if(normalized.contains("PASSWORD_HASH_INVALID"))return "Неверный пароль двухэтапной проверки.";
        if(normalized.contains("EMAIL_INVALID"))return "Проверьте правильность адреса электронной почты.";
        if(normalized.contains("FLOOD_WAIT")||normalized.contains("TOO MANY"))
            return "Слишком много попыток. Telegram временно ограничил вход — попробуйте позже.";
        if(normalized.contains("NETWORK")||normalized.contains("CONNECTION"))
            return "Не удалось связаться с Telegram. Проверьте подключение к интернету.";
        return value;
    }

    private void showAuth(String title,String subtitle,String value,String button,boolean secret,
                          Runnable submit,java.util.function.Consumer<String> changed,String error){
        chatsView=null;conversationView=null;
        View old=root.getChildCount()>0?root.getChildAt(0):null;
        String authTitle = title == null ? "" : title.toLowerCase(java.util.Locale.ROOT);
        Runnable footerAction = authTitle.contains("код")
                ? () -> { td.clearOperationError(); td.resendAuthCode(); }
                : authTitle.contains("номер")
                ? () -> { td.clearOperationError(); td.requestQrAuth(); } : null;
        if(old instanceof NativeEntryPanel){
            NativeEntryPanel panel=(NativeEntryPanel)old;
            panel.update(title,subtitle,value,button,secret,BG,TEXT,MUTED,ACCENT,
                    changed,submit,error);
            panel.setFooterAction(footerAction);
            return;
        }
        NativeEntryPanel panel=new NativeEntryPanel(this,title,subtitle,value,button,secret,BG,TEXT,MUTED,
                ACCENT,changed,submit,error);
        panel.setFooterAction(footerAction);
        setScreenWithTransition(panel, false);
    }

    private NativeChatsScreenView.Listener chatListener(){
        return new NativeChatsScreenView.Listener(){
            @Override public void onOpenStory(TgStory story){td.openStory(story.getChatId(),story.getStoryId());}
            @Override public void onCloseStory(TgStory story){td.closeStory(story.getChatId(),story.getStoryId());}
            @Override public void onReactToStory(TgStory story,String emoji){td.reactToStory(story.getChatId(),story.getStoryId(),emoji);}
            @Override public void onOpenStoryViewers(TgStory story){
                if(story==null)return;
                td.loadStoryViewers(story.getStoryId(),new TdLibClient.StoryViewersCallback(){
                    @Override public void onResult(java.util.List<String> viewers){
                        runOnUiThread(()->{
                            if(isFinishing()||isDestroyed())return;
                            NativeStoryViewersDialog.show(MainActivity.this,screenPanel(),
                                    screenText(),screenMuted(),accentColor(),story.getViewCount(),viewers,null);
                        });
                    }
                    @Override public void onError(String message){
                        runOnUiThread(()->{
                            if(isFinishing()||isDestroyed())return;
                            NativeStoryViewersDialog.show(MainActivity.this,screenPanel(),
                                    screenText(),screenMuted(),accentColor(),story.getViewCount(),
                                    java.util.Collections.emptyList(),message);
                        });
                    }
                });
            }
            @Override public void onDeleteStory(TgStory story){
                if(story==null)return;
                new android.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("Удалить историю?")
                        .setMessage("Эта история будет удалена для всех.")
                        .setNegativeButton("Отмена",null)
                        .setPositiveButton("Удалить",(dialog,which)->td.deleteStory(
                                story.getChatId(),story.getStoryId()))
                        .show();
            }
            @Override public void onSetStoryPrivacy(TgStory story,int privacyMode){
                if(story!=null)td.setStoryPrivacy(story.getStoryId(),privacyMode);
            }
            @Override public void onToggleStoryPostedToProfile(TgStory story,boolean posted){
                if(story!=null)td.toggleStoryPostedToProfile(story.getChatId(),story.getStoryId(),posted);
            }
            @Override public void onEditStoryCaption(TgStory story){
                if(story==null)return;
                android.widget.EditText input=new android.widget.EditText(MainActivity.this);
                input.setText(story.getCaption());
                input.setHint("Подпись к истории");
                input.setTextColor(screenText());
                input.setHintTextColor(screenMuted());
                new android.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("Изменить подпись")
                        .setView(input)
                        .setNegativeButton("Отмена",null)
                        .setPositiveButton("Сохранить",(dialog,which)->td.editStoryCaption(
                                story.getChatId(),story.getStoryId(),input.getText().toString()))
                        .show();
            }
            @Override public void onManageStoryAlbums(TgStory story){
                if(td==null)return;
                NativeStoryAlbumsDialog.show(MainActivity.this,td,story,screenPanel(),
                        screenText(),screenMuted(),accentColor(),()->{
                            lastSnapshot=null;
                            refreshNow();
                        });
            }
            @Override public void onPostStory(){NativeStoryComposerDialog.show(MainActivity.this,screenPanel(),screenPanelLight(),screenText(),screenMuted(),accentColor(),()->pick(PICK_STORY_PHOTO,"image/*"),()->pick(PICK_STORY_VIDEO,"video/*"),MainActivity.this::captureStoryPhoto,MainActivity.this::captureStoryVideo,MainActivity.this::createTextStory);}
            @Override public void onPostVideoStory(){pick(PICK_STORY_VIDEO,"video/*");}
            @Override public void onReplyToStory(TgStory story,String text){td.replyToStory(story.getChatId(),story.getStoryId(),text);}
            @Override public void onQuery(String value){query=value;refreshNow();}
            @Override public void onContactsQuery(String value){contactsQuery=value;refreshNow();}
            @Override public void onSort(boolean value){sortNewest=value;refreshNow();}
            @Override public void onCompactChats(boolean value){compactChats=value;savePreferences();refreshNow();}
            @Override public void onSaveMyProfile(String first,String last,String username,String bio){td.updateMyProfile(first,last,username,bio);}
            @Override public void onPickProfilePhoto(){openProfilePhotoPicker();}
            @Override public void onLoadMyProfilePhotos(){td.loadMyProfilePhotos();}
            @Override public void onLoadMyProfileSection(String tab,long fromMessageId,
                    NativeProfileDialogHost.SectionCallback callback){
                td.searchMyProfileSection(tab,fromMessageId,(messages,nextFromMessageId)->
                        runOnUiThread(()->{
                            if(callback!=null)callback.onResult(messages,nextFromMessageId);
                        }));
            }
            @Override public void onOpenMyProfileMedia(TgMessage message){openProfileMedia(message);}
            @Override public void onDownloadMyProfileMedia(TgMessage message){
                long ownChatId=td.getMyChatId()==null?0L:td.getMyChatId();
                if(message==null||ownChatId<=0L)return;
                if(!td.downloadMessageMedia(ownChatId,message.getId()))
                    Toast.makeText(MainActivity.this,"Файл уже загружается или недоступен",Toast.LENGTH_SHORT).show();
            }
            @Override public void onOpenMyProfileLink(String url){openProfileLink(url);}
            @Override public void onSetMainProfilePhoto(String path){td.setMyProfilePhoto(path);}
            @Override public void onDismissOperationError(){td.clearOperationError();}
            @Override public void onPrivacyLastSeen(String value){td.setLastSeenPrivacy(value);}
            @Override public void onPrivacyPhone(String value){td.setPhonePrivacy(value);}
            @Override public void onPrivacyPhoto(String value){td.setPhotoPrivacy(value);}
            @Override public void onPrivacyExtra(int type,String value){td.setPrivacyExtra(type,value);}
            @Override public void onTheme(String value){themeName=value;savePreferences();refreshNow();}
            @Override public void onGlass(float value){glass=value;savePreferences();refreshNow();}
            @Override public void onFontScale(float value){fontScale=value;lastAppliedFontScale=Float.NaN;savePreferences();refreshNow();if(root!=null)root.post(MainActivity.this::applyConfiguredFontScale);}
            @Override public void onAccent(String value){accentName=value;savePreferences();refreshNow();}
            @Override public void onBubbleRadius(float value){bubbleRadius=value;savePreferences();refreshNow();}
            @Override public void onWallpaper(String value){wallpaperName=value;savePreferences();refreshNow();}
            @Override public void onPickHeaderWallpaper(){pick(PICK_HEADER,"image/*");}
            @Override public void onClearHeaderWallpaper(){headerWallpaper=null;savePreferences();refreshNow();}
            @Override public void onSelectCover(String preset){headerWallpaper=preset;savePreferences();refreshNow();}
            @Override public void onOpen(TgChat chat){selectedChat=chat;td.openChat(chat.getId());refreshNow();}
            @Override public void onInviteFriends(){
                Intent invite=new Intent(Intent.ACTION_SEND);
                invite.setType("text/plain");
                invite.putExtra(Intent.EXTRA_TEXT,"Давай общаться в Specialgram!");
                startActivity(Intent.createChooser(invite,"Пригласить друзей"));
            }
            @Override public void onOpenContact(TgContact contact){
                td.openContact(contact.getId(),new TdContactReadyListener(){
                    @Override public void onReady(TgChat chat){selectedChat=chat;td.openChat(chat.getId());refreshNow();}
                });
            }
            @Override public void onSavedMessages(){
                td.openSavedMessages(chat->{selectedChat=chat;td.openChat(chat.getId());refreshNow();});
            }
            @Override public void onCreateGroup(String title,long[] userIds){
                td.createBasicGroup(title,userIds,chat->{selectedChat=chat;td.openChat(chat.getId());refreshNow();});
            }
            @Override public void onArchive(TgChat chat){td.archiveChat(chat.getId(),!chat.getArchived());}
            @Override public void onDeleteChat(TgChat chat){
                if(chat==null)return;
                new android.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("Удалить переписку?")
                        .setMessage("Удалить историю чата «"+chat.getTitle()+"» и убрать чат из списка? Действие нельзя отменить.")
                        .setNegativeButton("Отмена",null)
                        .setPositiveButton("Удалить",(dialog,which)->td.deleteChatHistory(chat.getId()))
                        .show();
            }
            @Override public void onMoveChatToFolder(TgChat chat){
                if(chat==null)return;
                List<TgChatFolder> available=td.getChatFolders().getValue();
                if(available==null||available.isEmpty()){
                    Toast.makeText(MainActivity.this,"Сначала создайте папку Telegram",Toast.LENGTH_SHORT).show();
                    return;
                }
                List<TgChatFolder> folderChoices=new ArrayList<>(available);
                String[] titles=new String[folderChoices.size()];
                for(int i=0;i<folderChoices.size();i++)titles[i]=folderChoices.get(i).getTitle();
                new android.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("Выберите папку")
                        .setItems(titles,(dialog,which)->{
                            if(which>=0&&which<folderChoices.size())
                                td.addChatToFolder(chat.getId(),folderChoices.get(which).getId());
                        })
                        .setNegativeButton("Отмена",null)
                        .show();
            }
            @Override public void onTogglePinned(TgChat chat){td.toggleChatPinned(chat.getId(),!chat.isPinned(),chat.getArchived());}
            @Override public void onTogglePinned(TgChat chat,int folderId,boolean currentlyPinned){
                if(folderId>0)td.toggleChatPinnedInFolder(chat.getId(),!currentlyPinned,folderId);
                else td.toggleChatPinned(chat.getId(),!chat.isPinned(),chat.getArchived());
            }
            @Override public void onToggleUnread(TgChat chat){td.toggleChatUnread(chat.getId(),!chat.isMarkedAsUnread());}
            @Override public void onToggleMute(TgChat chat){td.toggleChatMuted(chat.getId(),!chat.isMuted());}
            @Override public void onPreviewChat(TgChat chat){
                td.loadChatPreview(chat.getId(),messages->runOnUiThread(()->{
                    NativeChatPreviewDialog.show(MainActivity.this,chat,messages,
                            screenText(),screenMuted(),accentColor(),screenPanel(),accentColor());
                }));
            }
        };
    }

    private NativeConversationScreenView.Listener conversationListener(){
        return new NativeConversationScreenView.Listener(){
            private long chatId(){return selectedChat==null?0L:selectedChat.getId();}
            @Override public void onSearchMessages(String value){td.searchChatMessages(chatId(),value);}
            @Override public void onOpenProfile(){td.openProfile(chatId());}
            @Override public void onCloseProfile(){td.closeProfile();}
            @Override public void onToggleMute(TgChat chat,boolean muted){td.toggleChatMuted(chat.getId(),muted);refreshNow();}
            @Override public void onSetUserBlocked(TgProfile value,boolean blocked){
                if(value==null||value.getUserId()<=0L)return;
                td.setUserBlocked(value.getUserId(),blocked,new TdUserActionsController.Callback(){
                    @Override public void onResult(TdApi.Object result){
                        runOnUiThread(()->{
                            Toast.makeText(MainActivity.this,blocked?"Пользователь заблокирован":"Пользователь разблокирован",Toast.LENGTH_SHORT).show();
                            refreshNow();
                        });
                    }
                    @Override public void onError(TdApi.Error error){
                        runOnUiThread(()->Toast.makeText(MainActivity.this,
                                error==null||error.message==null?"Не удалось изменить блокировку":error.message,
                                Toast.LENGTH_LONG).show());
                    }
                });
            }
            @Override public void onOpenGiftCatalog(TgProfile profile){
                if(profile==null||profile.getUserId()==0L){
                    Toast.makeText(MainActivity.this,"Подарки доступны в личных профилях",Toast.LENGTH_SHORT).show();return;
                }
                td.loadAvailableGifts(new TdUserActionsController.AvailableGiftsListener(){
                    @Override public void onGifts(List<TgGiftOption> gifts){
                        NativeGiftCatalogDialog.show(MainActivity.this,gifts,screenText(),screenMuted(),accentColor(),gift->
                                td.sendGift(profile.getUserId(),gift.getId(),new TdUserActionsController.Callback(){
                                    @Override public void onResult(TdApi.Object result){
                                        Toast.makeText(MainActivity.this,"Подарок отправлен",Toast.LENGTH_SHORT).show();
                                    }
                                    @Override public void onError(TdApi.Error error){
                                        Toast.makeText(MainActivity.this,error==null?"Не удалось отправить подарок":error.message,Toast.LENGTH_LONG).show();
                                    }
                                }));
                    }
                    @Override public void onError(TdApi.Error error){
                        td.reportOperationError(error==null?"Не удалось загрузить каталог подарков":error.message);
                    }
                });
            }
            @Override public void onLoadProfileSection(TgChat chat,String tab,long fromMessageId,
                    NativeProfileDialogHost.SectionCallback callback){
                if(chat==null){if(callback!=null)callback.onResult(java.util.Collections.emptyList(),0L);return;}
                td.searchProfileSection(chat.getId(),tab,fromMessageId,callback::onResult);
            }
            @Override public void onOpenProfileMedia(TgMessage message){
                openProfileMedia(message);
            }
            @Override public void onOpenProfileLink(String url){
                openProfileLink(url);
            }
            @Override public void onStartCall(long userId){
                runWithPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},
                        ()->td.startCall(userId,false),"Для звонка разрешите доступ к микрофону");
            }
            @Override public void onStartVideoCall(long userId){
                runWithPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO,
                                android.Manifest.permission.CAMERA},
                        ()->td.startCall(userId,true),"Для видеозвонка разрешите доступ к микрофону и камере");
            }
            @Override public void onBack(){closeConversation();}
            @Override public void onDeleteChat(TgChat chat){
                if(chat==null)return;
                new android.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("Удалить переписку?")
                        .setMessage("Удалить историю чата «"+chat.getTitle()+"» и убрать чат из списка? Действие нельзя отменить.")
                        .setNegativeButton("Отмена",null)
                        .setPositiveButton("Удалить",(dialog,which)->{
                            td.deleteChatHistory(chat.getId());
                            if(selectedChat!=null&&selectedChat.getId()==chat.getId())closeConversation();
                        }).show();
            }
            @Override public void onDraftChanged(String value){td.sendTypingAction(chatId(),value!=null&&!value.trim().isEmpty());}
            @Override public void onSend(String value,boolean animated,Long replyId){
                td.sendTypingAction(chatId(),false);
                String command=value==null?"":value.trim();
                if("./mute".equalsIgnoreCase(command)||"./unmute".equalsIgnoreCase(command)){
                    long targetChatId=chatId();
                    TgChat targetChat=selectedChat;
                    if(targetChatId<=0L||targetChat==null
                            ||!targetChat.isPrivateChat()){
                        Toast.makeText(MainActivity.this,
                                "Команда ./mute доступна только в личной переписке",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    boolean enabled="./mute".equalsIgnoreCase(command);
                    td.setPrivateChatMuted(targetChatId,enabled,new TdUserActionsController.Callback(){
                        @Override public void onResult(TdApi.Object result){
                            runOnUiThread(()->Toast.makeText(MainActivity.this,enabled
                                    ?"Собеседник заблокирован; новые входящие сообщения будут удаляться"
                                    :"Правило ./mute выключено",Toast.LENGTH_LONG).show());
                        }
                        @Override public void onError(TdApi.Error error){
                            runOnUiThread(()->Toast.makeText(MainActivity.this,
                                    error==null||error.message==null
                                            ?"Не удалось включить автоудаление входящих сообщений":error.message,
                                    Toast.LENGTH_LONG).show());
                        }
                    });
                    return;
                }
                if(animated)td.sendAnimated(chatId(),value,replyId);else td.sendPlain(chatId(),value,replyId);
            }
            @Override public void onDeleteMessage(TgMessage message,boolean everyone){td.deleteMessage(chatId(),message.getId(),everyone);}
            @Override public void onClearHistory(boolean everyone){td.clearHistory(chatId(),everyone);}
            @Override public void onEditMessage(TgMessage message,String value){td.editMessage(chatId(),message,value);}
            @Override public void onReactToMessage(TgMessage message,String emoji){td.reactToMessage(chatId(),message.getId(),emoji);}
            @Override public void onForwardMessage(TgMessage message,TgChat destination){td.forwardMessage(chatId(),destination.getId(),message.getId());}
            @Override public void onPinMessage(TgMessage message){td.pinMessage(chatId(),message.getId(),!message.isPinned());}
            @Override public void onVideoNoteShape(String shape){videoNoteShape=shape;savePreferences();}
            @Override public void onRecordVideo(){
                final long targetChatId=selectedChat==null?0L:selectedChat.getId();
                final String targetVideoShape=videoNoteShape;
                if(targetChatId==0L){
                    Toast.makeText(MainActivity.this,"Сначала откройте чат",Toast.LENGTH_SHORT).show();
                    return;
                }
                runWithPermissions(new String[]{android.Manifest.permission.CAMERA,android.Manifest.permission.RECORD_AUDIO},()->{
                    NativeVideoNoteRecorderDialog.show(MainActivity.this,accentColor(),
                            new NativeVideoNoteRecorderDialog.Listener(){
                        @Override public void onRecorded(File file){
                            if(file==null||!file.isFile()){
                                td.reportOperationError("Не удалось сохранить видеокружок");
                                return;
                            }
                            VideoNoteProcessor.process(MainActivity.this,file,targetVideoShape,new VideoNoteProcessor.Callback(){
                                @Override public void onReady(File squareFile,int durationSeconds){
                                    // The normalized square file is now independent; release the
                                    // original camera recording instead of keeping both in cache.
                                    deleteTemporaryMedia(file);
                                    td.sendVideoNote(targetChatId,squareFile.getAbsolutePath(),durationSeconds,512,targetVideoShape);
                                }
                                @Override public void onError(String message){
                                    deleteTemporaryMedia(file);
                                    td.reportOperationError(message);
                                }
                            });
                        }
                        @Override public void onError(String message){
                            Toast.makeText(MainActivity.this,message,Toast.LENGTH_LONG).show();
                        }
                    },true);
                });
            }
            @Override public void onDismissOperationError(){td.clearOperationError();}
            @Override public void onLoadOlderMessages(){td.loadOlderMessages(chatId());}
            @Override public void onDownloadMessageMedia(TgMessage message){
                long targetChatId=selectedChat==null?0L:selectedChat.getId();
                if(message==null||targetChatId<=0L)return;
                if(!td.downloadMessageMedia(targetChatId,message.getId()))
                    Toast.makeText(MainActivity.this,"Файл уже загружается или недоступен",Toast.LENGTH_SHORT).show();
            }
            @Override public void onSendPhoto(){openChatAttachmentPicker("photo");}
            @Override public void onSendMedia(Uri uri,boolean video){
                long targetChatId=chatId();
                if(targetChatId>0L&&uri!=null)
                    sendPickedChatAttachment(targetChatId,uri,video?"video":"image",
                            video?"video/mp4":"image/jpeg","");
            }
            @Override public void onCapturePhoto(){
                final long targetChatId=chatId();
                if(targetChatId<=0L){
                    Toast.makeText(MainActivity.this,"Сначала откройте чат",Toast.LENGTH_SHORT).show();
                    return;
                }
                runWithPermissions(new String[]{android.Manifest.permission.CAMERA},()->{
                    NativeStoryCameraDialog.show(MainActivity.this,false,accentColor(),
                            new NativeStoryCameraDialog.Callback(){
                        @Override public void onCaptured(File file,boolean isVideo){
                            sendCapturedChatPhoto(targetChatId,file);
                        }
                        @Override public void onError(String message){
                            Toast.makeText(MainActivity.this,message,Toast.LENGTH_LONG).show();
                        }
                    });
                },"Для снимка разрешите доступ к камере");
            }
            @Override public void onSendVideo(){openChatAttachmentPicker("video");}
            @Override public void onSendMusic(){openChatAttachmentPicker("audio");}
            @Override public void onSendGif(){
                long targetChatId=selectedChat==null?0L:selectedChat.getId();
                if(targetChatId<=0L){
                    Toast.makeText(MainActivity.this,"Сначала откройте чат",Toast.LENGTH_SHORT).show();
                    return;
                }
                NativeGifPickerDialog.show(MainActivity.this,td,targetChatId,accentColor(),
                        ()->openChatAttachmentPicker("gif"),
                        ()->{if(conversationView!=null)conversationView.openEmojiPicker();},
                        ()->{if(conversationView!=null)conversationView.openStickerPicker();});
            }
            @Override public void onSendSticker(){
                long targetChatId=selectedChat==null?0L:selectedChat.getId();
                if(targetChatId<=0L){
                    Toast.makeText(MainActivity.this,"Сначала откройте чат",Toast.LENGTH_SHORT).show();
                    return;
                }
                NativeStickerPickerDialog.show(MainActivity.this,td,targetChatId,accentColor(),
                        ()->openChatAttachmentPicker("sticker"),
                        ()->{if(conversationView!=null)conversationView.openEmojiPicker();},
                        ()->{if(conversationView!=null)conversationView.openGifPicker();});
            }
            @Override public void onSendDocument(){openChatAttachmentPicker("document");}
            @Override public void onSendLocation(){
                long targetChatId=selectedChat==null?0L:selectedChat.getId();
                if(targetChatId<=0L){Toast.makeText(MainActivity.this,"Сначала откройте чат",Toast.LENGTH_SHORT).show();return;}
                runWithPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION},()->shareCurrentLocation(targetChatId));
            }
            @Override public void onSendContact(){
                long targetChatId=selectedChat==null?0L:selectedChat.getId();
                if(targetChatId<=0L){
                    Toast.makeText(MainActivity.this,"Сначала откройте чат",Toast.LENGTH_SHORT).show();
                    return;
                }
                runWithPermissions(new String[]{android.Manifest.permission.READ_CONTACTS},()->{
                    NativeContactPickerDialog.show(MainActivity.this,screenPanel(),screenText(),
                            screenMuted(),accentColor(),contactUri->sendPickedContact(targetChatId,contactUri));
                });
            }
            @Override public void onRecordVoice(){
                final long targetChatId=selectedChat==null?0L:selectedChat.getId();
                if(targetChatId<=0L){
                    Toast.makeText(MainActivity.this,"Сначала откройте чат",Toast.LENGTH_SHORT).show();
                    return;
                }
                runWithPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},()->{
                    NativeVoiceNoteRecorderDialog.show(MainActivity.this,accentColor(),
                            new NativeVoiceNoteRecorderDialog.Listener(){
                        @Override public void onRecorded(File file,int durationSeconds,byte[] waveform){
                            if(file==null||!file.isFile()){
                                td.reportOperationError("Не удалось сохранить голосовое сообщение");
                                return;
                            }
                            td.sendVoiceNote(targetChatId,file.getAbsolutePath(),durationSeconds,waveform);
                        }
                        @Override public void onRecordedAudioFile(File file,int durationSeconds){
                            if(file==null||!file.isFile()){
                                td.reportOperationError("Не удалось сохранить аудиосообщение");
                                return;
                            }
                            td.sendAudioFile(targetChatId,file.getAbsolutePath(),durationSeconds);
                        }
                        @Override public void onError(String message){
                            Toast.makeText(MainActivity.this,message,Toast.LENGTH_LONG).show();
                        }
                    },true);
                });
            }
        };
    }


    private void openProfileMedia(TgMessage message){
        if(message==null)return;
        String path=message.getMediaPath();
        if(path==null||path.trim().isEmpty())path=message.getPhotoPath();
        if(path==null||path.trim().isEmpty())path=message.getVideoPath();
        File file=path==null?null:new File(path);
        if(file==null||!file.isFile()||file.length()<=0L){
            Toast.makeText(this,"Файл ещё не загружен",Toast.LENGTH_SHORT).show();
            return;
        }
        try{
            Uri uri=androidx.core.content.FileProvider.getUriForFile(
                    this,getPackageName()+".fileprovider",file);
            String mime=message.getMediaMimeType();
            if(mime==null||mime.trim().isEmpty()||"*/*".equals(mime))
                mime=getContentResolver().getType(uri);
            if(mime==null||mime.trim().isEmpty())mime="*/*";
            Intent view=new Intent(Intent.ACTION_VIEW);
            view.setDataAndType(uri,mime);
            view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(view,"Открыть файл"));
        }catch(android.content.ActivityNotFoundException|IllegalArgumentException error){
            Toast.makeText(this,"Не удалось открыть файл",Toast.LENGTH_LONG).show();
        }
    }



    private void openProfileLink(String value){
        if(value==null||value.trim().isEmpty())return;
        try{
            Uri uri=Uri.parse(value.trim());
            String scheme=uri.getScheme();
            if(!("http".equalsIgnoreCase(scheme)||"https".equalsIgnoreCase(scheme))
                    ||uri.getHost()==null||uri.getHost().trim().isEmpty()){
                Toast.makeText(this,"Некорректная ссылка",Toast.LENGTH_SHORT).show();
                return;
            }
            Intent view=new Intent(Intent.ACTION_VIEW,uri);
            startActivity(Intent.createChooser(view,"Открыть ссылку"));
        }catch(android.content.ActivityNotFoundException|IllegalArgumentException error){
            Toast.makeText(this,"Не удалось открыть ссылку",Toast.LENGTH_SHORT).show();
        }
    }



    private void updateCallDialog(TgCallState value){
        callDialogState=value;
        boolean incoming=value!=null&&!value.outgoing&&!value.connected
                &&"Входящий звонок".equals(value.status)&&value.error.isEmpty();
        if(android.os.Build.VERSION.SDK_INT>=27){
            setShowWhenLocked(value!=null);
            setTurnScreenOn(incoming);
        }
        if(value==null){
            if(callDialog!=null){
                try{if(callDialog.isShowing())callDialog.dismiss();}catch(RuntimeException ignored){ }
                callDialog=null;
            }
            return;
        }
        if(callDialog==null||!callDialog.isShowing()){
            callDialog=new NativeCallDialog(this,screenBackground(),screenPanel(),screenText(),
                    screenMuted(),accentColor(),new NativeCallDialog.Listener(){
                @Override public void onAccept(){
                    TgCallState current=callDialogState;
                    if(current!=null&&current.callId>0){
                        String[] permissions=current.video
                                ?new String[]{android.Manifest.permission.RECORD_AUDIO,android.Manifest.permission.CAMERA}
                                :new String[]{android.Manifest.permission.RECORD_AUDIO};
                        runWithPermissions(permissions,()->td.acceptCall(current.callId),
                                current.video?"Для видеозвонка разрешите доступ к микрофону и камере":
                                        "Для ответа на звонок разрешите доступ к микрофону");
                    }
                }
                @Override public void onDecline(){td.declineCall();}
                @Override public void onHangUp(){td.hangUpCall();}
                @Override public void onToggleMute(){td.toggleCallMute();}
                @Override public void onToggleSpeaker(){
                    TgCallState current=callDialogState;
                    if(current!=null)td.setCallSpeaker(!current.speaker);
                }
                @Override public void onSwitchCamera(){td.switchCallCamera();}
            });
            callDialog.show();
        }
        callDialog.update(value,resolveCallDisplayName(value.userId),resolveCallAvatarPath(value.userId));
    }

    private String resolveCallAvatarPath(long userId){
        TgProfile profile=td.getProfile().getValue();
        if(profile!=null&&profile.getUserId()==userId&&!profile.getAvatarPath().trim().isEmpty())
            return profile.getAvatarPath();
        List<TgContact> contacts=td.getContacts().getValue();
        if(contacts!=null)for(TgContact contact:contacts)
            if(contact!=null&&contact.getId()==userId&&!contact.getAvatarPath().trim().isEmpty())
                return contact.getAvatarPath();
        List<TgChat> chats=td.getChats().getValue();
        if(chats!=null)for(TgChat chat:chats)
            if(chat!=null&&chat.getId()==userId&&!chat.getAvatarPath().trim().isEmpty())
                return chat.getAvatarPath();
        return "";
    }

    private String resolveCallDisplayName(long userId){
        TgProfile profile=td.getProfile().getValue();
        String profileName=profile==null?null:profile.getName();
        if(profile!=null&&profile.getUserId()==userId&&profileName!=null&&!profileName.trim().isEmpty())
            return profileName;
        List<TgContact> contacts=td.getContacts().getValue();
        if(contacts!=null)for(TgContact contact:contacts){
            String contactName=contact==null?null:contact.getName();
            if(contact!=null&&contact.getId()==userId&&contactName!=null&&!contactName.trim().isEmpty())
                return contactName;
        }
        List<TgChat> chats=td.getChats().getValue();
        if(chats!=null)for(TgChat chat:chats)
            if(chat!=null&&chat.getId()==userId&&!chat.getTitle().trim().isEmpty())return chat.getTitle();
        return "Звонок";
    }


    private void closeConversation(){
        if(selectedChat!=null)td.sendTypingAction(selectedChat.getId(),false);
        td.closeProfile();td.closeChat();selectedChat=null;conversationView=null;lastSnapshot=null;refreshNow();
    }
    private void shareCurrentLocation(long chatId){
        LocationManager manager=(LocationManager)getSystemService(LOCATION_SERVICE);
        if(manager==null){td.reportOperationError("Служба геопозиции недоступна");return;}
        try{
            Criteria criteria=new Criteria();
            criteria.setAccuracy(Criteria.ACCURACY_COARSE);
            String provider=manager.getBestProvider(criteria,true);
            if(provider==null)provider=manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                    ?LocationManager.NETWORK_PROVIDER:LocationManager.PASSIVE_PROVIDER;
            Location cached=manager.getLastKnownLocation(provider);
            if(cached!=null&&System.currentTimeMillis()-cached.getTime()<=120000L
                    &&cached.hasAccuracy()&&cached.getAccuracy()<=100f){
                td.sendLocation(chatId,cached.getLatitude(),cached.getLongitude(),cached.getAccuracy());
                return;
            }
            if(pendingLocationListener!=null)manager.removeUpdates(pendingLocationListener);
            if(pendingLocationTimeout!=null)handler.removeCallbacks(pendingLocationTimeout);
            final String selectedProvider=provider;
            pendingLocationListener=new LocationListener(){
                @Override public void onLocationChanged(Location location){
                    finishLocationRequest(manager);
                    if(location==null){td.reportOperationError("Не удалось определить геопозицию");return;}
                    td.sendLocation(chatId,location.getLatitude(),location.getLongitude(),
                            location.hasAccuracy()?location.getAccuracy():0f);
                }
                @Override public void onProviderDisabled(String name){}
                @Override public void onProviderEnabled(String name){}
                @Override public void onStatusChanged(String name,int status,android.os.Bundle extras){}
            };
            LocationListener listener=pendingLocationListener;
            pendingLocationTimeout=()->{
                finishLocationRequest(manager);
                td.reportOperationError("Не удалось получить геопозицию. Проверьте GPS и попробуйте ещё раз.");
            };
            manager.requestSingleUpdate(selectedProvider,listener,Looper.getMainLooper());
            handler.postDelayed(pendingLocationTimeout,20000L);
        }catch(SecurityException denied){
            td.reportOperationError("Нет разрешения на доступ к геопозиции");
        }catch(Exception failure){
            td.reportOperationError("Не удалось получить геопозицию: "+safeMessage(failure));
        }
    }

    private void finishLocationRequest(LocationManager manager){
        if(pendingLocationListener!=null){
            try{manager.removeUpdates(pendingLocationListener);}catch(Exception ignored){}
            pendingLocationListener=null;
        }
        if(pendingLocationTimeout!=null){
            handler.removeCallbacks(pendingLocationTimeout);
            pendingLocationTimeout=null;
        }
    }

    private static final int REQUEST_MEDIA_CAPTURE_PERMISSIONS=1107;
    private Runnable pendingPermissionAction;
    private String pendingPermissionReason;
    private LocationListener pendingLocationListener;
    private Runnable pendingLocationTimeout;
    private void runWithPermissions(String[] permissions,Runnable action){
        runWithPermissions(permissions,action,null);
    }
    private void runWithPermissions(String[] permissions,Runnable action,String reason){
        java.util.ArrayList<String> missing=new java.util.ArrayList<>();
        for(String permission:permissions){
            if(androidx.core.content.ContextCompat.checkSelfPermission(this,permission)
                    !=android.content.pm.PackageManager.PERMISSION_GRANTED)missing.add(permission);
        }
        if(missing.isEmpty()){pendingPermissionReason=null;action.run();return;}
        pendingPermissionAction=action;
        pendingPermissionReason=reason;
        androidx.core.app.ActivityCompat.requestPermissions(this,
                missing.toArray(new String[0]),REQUEST_MEDIA_CAPTURE_PERMISSIONS);
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){
        super.onRequestPermissionsResult(requestCode,permissions,grantResults);
        if(requestCode==REQUEST_PROFILE_PHOTO_ACCESS){
            if(hasProfilePhotoAccess())showProfilePhotoPicker();
            else Toast.makeText(this,"Разрешите доступ к фотографиям, чтобы открыть медиатеку Specialgram",Toast.LENGTH_LONG).show();
            return;
        }
        if(requestCode==REQUEST_ATTACHMENT_ACCESS){
            boolean granted=false;
            if(grantResults!=null)for(int result:grantResults)
                granted|=result==android.content.pm.PackageManager.PERMISSION_GRANTED;
            granted=granted
                    ||androidx.core.content.ContextCompat.checkSelfPermission(this,android.Manifest.permission.READ_MEDIA_IMAGES)==android.content.pm.PackageManager.PERMISSION_GRANTED
                    ||androidx.core.content.ContextCompat.checkSelfPermission(this,android.Manifest.permission.READ_MEDIA_VIDEO)==android.content.pm.PackageManager.PERMISSION_GRANTED
                    ||androidx.core.content.ContextCompat.checkSelfPermission(this,android.Manifest.permission.READ_MEDIA_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED
                    ||(Build.VERSION.SDK_INT>=34&&androidx.core.content.ContextCompat.checkSelfPermission(this,android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)==android.content.pm.PackageManager.PERMISSION_GRANTED);
            long chatId=pendingAttachmentChatId;
            String kind=pendingAttachmentKind;
            pendingAttachmentChatId=0L;
            if(granted&&chatId>0L){
                NativeAttachmentPickerDialog.show(this,screenPanel(),screenPanelLight(),screenText(),screenMuted(),accentColor(),kind,
                        (uri,type,mime,name)->sendPickedChatAttachment(chatId,uri,type,mime,name));
            }else Toast.makeText(this,"Разрешите доступ к фото, видео и музыке, чтобы показать медиатеку Specialgram",Toast.LENGTH_LONG).show();
            return;
        }
        if(requestCode==1001){
            boolean granted=grantResults.length>0
                    &&grantResults[0]==android.content.pm.PackageManager.PERMISSION_GRANTED;
            if(!granted)Toast.makeText(this,
                    "Уведомления отключены. Их можно включить в настройках Specialgram.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if(requestCode==REQUEST_MEDIA_CAPTURE_PERMISSIONS){
            boolean granted=grantResults.length>0;
            for(int result:grantResults)granted&=result==android.content.pm.PackageManager.PERMISSION_GRANTED;
            Runnable action=pendingPermissionAction;pendingPermissionAction=null;
            String permissionReason=pendingPermissionReason;pendingPermissionReason=null;
            if(granted&&action!=null)action.run();
            else{
                boolean needsCamera=false,needsAudio=false;
                if(permissions!=null)for(String permission:permissions){
                    if(android.Manifest.permission.CAMERA.equals(permission))needsCamera=true;
                    if(android.Manifest.permission.RECORD_AUDIO.equals(permission))needsAudio=true;
                }
                boolean needsContacts=permissions!=null&&java.util.Arrays.asList(permissions).contains(android.Manifest.permission.READ_CONTACTS);
                String message=permissionReason!=null&&!permissionReason.trim().isEmpty()?permissionReason
                        :needsCamera&&needsAudio?"Для записи видеокружка нужны доступ к камере и микрофону"
                        :needsAudio?"Для голосового сообщения нужен доступ к микрофону"
                        :needsContacts?"Для отправки контакта разрешите доступ к контактам"
                        :permissions!=null&&(java.util.Arrays.asList(permissions).contains(android.Manifest.permission.ACCESS_FINE_LOCATION)
                        ||java.util.Arrays.asList(permissions).contains(android.Manifest.permission.ACCESS_COARSE_LOCATION))
                        ?"Для отправки геопозиции разрешите доступ к местоположению"
                        :"Необходимо разрешить доступ для выбранного действия";
                Toast.makeText(this,message,Toast.LENGTH_LONG).show();
            }
        }
    }

    private static void deleteTemporaryMedia(File file){
        if(file==null)return;
        try{if(file.isFile())file.delete();}catch(RuntimeException ignored){}
    }

    private void sendCapturedChatPhoto(long targetChatId,File captured){
        if(captured==null||!captured.isFile()||captured.length()<=0L){
            deleteTemporaryMedia(captured);
            if(td!=null)td.reportOperationError("Камера не сохранила снимок");
            return;
        }
        attachmentPreparationExecutor.execute(()->{
            File prepared=null;
            try{
                Uri source=androidx.core.content.FileProvider.getUriForFile(
                        this,getPackageName()+".fileprovider",captured);
                prepared=MediaPreparation.prepareOutgoingMedia(this,source,
                        "specialgram_photo",20L*1024L*1024L);
                File ready=prepared;
                deleteTemporaryMedia(captured);
                handler.post(()->{
                    if(td==null||isFinishing()||isDestroyed()){
                        deleteTemporaryMedia(ready);
                        return;
                    }
                    td.sendPhoto(targetChatId,ready.getAbsolutePath(),"");
                    refreshNow();
                });
            }catch(Exception error){
                if(prepared!=null)deleteTemporaryMedia(prepared);
                deleteTemporaryMedia(captured);
                String message=safeMessage(error);
                handler.post(()->{if(td!=null)td.reportOperationError(
                        "Не удалось подготовить снимок: "+message);});
            }
        });
    }

    private void openChatAttachmentPicker(String initialKind){
        final long targetChatId=selectedChat==null?0L:selectedChat.getId();
        if(targetChatId<=0L){
            Toast.makeText(this,"Сначала откройте чат",Toast.LENGTH_SHORT).show();
            return;
        }
        Runnable show=()->NativeAttachmentPickerDialog.show(this,screenPanel(),screenPanelLight(),screenText(),screenMuted(),accentColor(),initialKind,
                (uri,kind,mime,name)->sendPickedChatAttachment(targetChatId,uri,kind,mime,name));
        if(Build.VERSION.SDK_INT>=33){
            boolean images=androidx.core.content.ContextCompat.checkSelfPermission(this,
                    android.Manifest.permission.READ_MEDIA_IMAGES)==android.content.pm.PackageManager.PERMISSION_GRANTED;
            boolean videos=androidx.core.content.ContextCompat.checkSelfPermission(this,
                    android.Manifest.permission.READ_MEDIA_VIDEO)==android.content.pm.PackageManager.PERMISSION_GRANTED;
            boolean selected=Build.VERSION.SDK_INT>=34
                    &&androidx.core.content.ContextCompat.checkSelfPermission(this,
                    android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)==android.content.pm.PackageManager.PERMISSION_GRANTED;
            boolean audio=androidx.core.content.ContextCompat.checkSelfPermission(this,
                    android.Manifest.permission.READ_MEDIA_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED;
            if((images&&videos||selected)&&audio){show.run();return;}
            ArrayList<String> permissions=new ArrayList<>();
            if(!(images&&videos||selected)){
                permissions.add(android.Manifest.permission.READ_MEDIA_IMAGES);
                permissions.add(android.Manifest.permission.READ_MEDIA_VIDEO);
                if(Build.VERSION.SDK_INT>=34)permissions.add(android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
            }
            if(!audio)permissions.add(android.Manifest.permission.READ_MEDIA_AUDIO);
            pendingAttachmentKind=initialKind;
            pendingAttachmentChatId=targetChatId;
            androidx.core.app.ActivityCompat.requestPermissions(this,
                    permissions.toArray(new String[0]),REQUEST_ATTACHMENT_ACCESS);
        }else if(Build.VERSION.SDK_INT>=23
                &&androidx.core.content.ContextCompat.checkSelfPermission(this,
                android.Manifest.permission.READ_EXTERNAL_STORAGE)
                !=android.content.pm.PackageManager.PERMISSION_GRANTED){
            pendingAttachmentKind=initialKind;
            pendingAttachmentChatId=targetChatId;
            androidx.core.app.ActivityCompat.requestPermissions(this,
                    new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE},REQUEST_ATTACHMENT_ACCESS);
        }else show.run();
    }

    private long pendingAttachmentChatId;
    private String pendingAttachmentKind="photo";

    private void sendPickedChatAttachment(long targetChatId,Uri uri,String kind,String mime,String displayName){
        if(uri==null||td==null||targetChatId<=0L)return;
        attachmentPreparationExecutor.execute(()->{
            File prepared=null;
            String outputKind="document";
            int audioDuration=0;
            try{
                String lower=(mime==null?"":mime).toLowerCase(java.util.Locale.US);
                if("sticker".equals(kind)){
                    prepared=MediaPreparation.prepareOutgoingSticker(this,uri);
                    outputKind="sticker";
                }else if("gif".equals(kind)||"image/gif".equals(lower)){
                    prepared=MediaPreparation.prepareOutgoingGif(this,uri);
                    outputKind="gif";
                }else if("image".equals(kind)||lower.startsWith("image/")){
                    prepared=MediaPreparation.prepareOutgoingMedia(this,uri,"specialgram_photo",20L*1024L*1024L);
                    outputKind="photo";
                }else if("video".equals(kind)||lower.startsWith("video/")){
                    prepared=MediaPreparation.prepareOutgoingMedia(this,uri,"specialgram_video",50L*1024L*1024L);
                    outputKind=isInlineVideoSupported(prepared)?"video":"document";
                }else if("audio".equals(kind)||lower.startsWith("audio/")){
                    prepared=MediaPreparation.prepareOutgoingMedia(this,uri,"specialgram_audio",50L*1024L*1024L);
                    String audioName=prepared.getName().toLowerCase(java.util.Locale.US);
                    android.media.MediaMetadataRetriever retriever=new android.media.MediaMetadataRetriever();
                    try{
                        retriever.setDataSource(prepared.getAbsolutePath());
                        String value=retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
                        if(value!=null)audioDuration=Math.max(0,Math.round(Long.parseLong(value)/1000f));
                    }catch(Exception ignored){
                        audioDuration=0;
                    }finally{try{retriever.release();}catch(Exception ignored){}}
                    outputKind=(audioName.endsWith(".mp3")||audioName.endsWith(".m4a"))
                            &&audioDuration>0&&audioDuration<=86400?"audio":"document";
                }else{
                    prepared=MediaPreparation.prepareOutgoingMedia(this,uri,"specialgram_document",50L*1024L*1024L);
                    outputKind="document";
                }
                final File ready=prepared;
                final String readyKind=outputKind;
                final int readyDuration=audioDuration;
                handler.post(()->{
                    if(td==null||isFinishing()||isDestroyed()){
                        if(ready.exists())ready.delete();
                        return;
                    }
                    switch(readyKind){
                        case "sticker":td.sendSticker(targetChatId,ready.getAbsolutePath());break;
                        case "gif":td.sendAnimation(targetChatId,ready.getAbsolutePath(),"");break;
                        case "photo":td.sendPhoto(targetChatId,ready.getAbsolutePath(),"");break;
                        case "video":td.sendVideo(targetChatId,ready.getAbsolutePath(),"rect");break;
                        case "audio":td.sendAudioFile(targetChatId,ready.getAbsolutePath(),readyDuration);break;
                        default:td.sendDocument(targetChatId,ready.getAbsolutePath(),"");break;
                    }
                    refreshNow();
                });
            }catch(Exception error){
                if(prepared!=null&&prepared.exists())prepared.delete();
                String message=safeMessage(error);
                handler.post(()->{if(td!=null)td.reportOperationError("Не удалось подготовить вложение: "+message);});
            }
        });
    }

    private boolean isInlineVideoSupported(File file){
        if(file==null||!file.isFile())return false;
        android.media.MediaExtractor extractor=new android.media.MediaExtractor();
        try{
            extractor.setDataSource(file.getAbsolutePath());
            for(int i=0;i<extractor.getTrackCount();i++){
                android.media.MediaFormat format=extractor.getTrackFormat(i);
                String mime=format.getString(android.media.MediaFormat.KEY_MIME);
                if(mime!=null&&mime.startsWith("video/")){
                    if(!"video/avc".equals(mime)||!format.containsKey(android.media.MediaFormat.KEY_DURATION))return false;
                    long duration=format.getLong(android.media.MediaFormat.KEY_DURATION);
                    return duration>=1_000_000L&&duration<=60_000_000L
                            &&format.getInteger(android.media.MediaFormat.KEY_WIDTH)>0
                            &&format.getInteger(android.media.MediaFormat.KEY_HEIGHT)>0;
                }
            }
        }catch(Exception ignored){
            return false;
        }finally{try{extractor.release();}catch(Exception ignored){}}
        return false;
    }

    private boolean hasProfilePhotoAccess(){
        if(Build.VERSION.SDK_INT>=34){
            return checkSelfPermission(android.Manifest.permission.READ_MEDIA_IMAGES)==android.content.pm.PackageManager.PERMISSION_GRANTED
                    ||checkSelfPermission(android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)==android.content.pm.PackageManager.PERMISSION_GRANTED;
        }
        if(Build.VERSION.SDK_INT>=33)
            return checkSelfPermission(android.Manifest.permission.READ_MEDIA_IMAGES)==android.content.pm.PackageManager.PERMISSION_GRANTED;
        return checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)==android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void openProfilePhotoPicker(){
        if(hasProfilePhotoAccess()){
            showProfilePhotoPicker();
            return;
        }
        String[] permissions=Build.VERSION.SDK_INT>=34
                ?new String[]{android.Manifest.permission.READ_MEDIA_IMAGES,android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED}
                :Build.VERSION.SDK_INT>=33
                ?new String[]{android.Manifest.permission.READ_MEDIA_IMAGES}
                :new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE};
        requestPermissions(permissions,REQUEST_PROFILE_PHOTO_ACCESS);
    }

    private void showProfilePhotoPicker(){
        if(td==null||isFinishing()||isDestroyed())return;
        NativeAttachmentPickerDialog.showSinglePhoto(this,screenPanel(),screenPanelLight(),screenText(),screenMuted(),accentColor(),
                (uri,kind,mime,name)->{
                    try{
                        File prepared=MediaPreparation.prepareProfilePhoto(this,uri);
                        if(td!=null&&!isFinishing())td.setMyProfilePhoto(prepared.getAbsolutePath());
                    }catch(Exception error){
                        if(td!=null)td.reportOperationError("Не удалось подготовить фотографию профиля: "+safeMessage(error));
                    }
                });
    }

    private void pick(int request,String mime){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mime);intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(intent,request);}catch(Exception e){td.reportOperationError("Не удалось открыть выбор файла: "+safeMessage(e));}
    }

    private void createTextStory(){
        NativeStoryTextDialog.show(this,screenPanel(),screenText(),screenMuted(),accentColor(),
                td.getAccount().getValue() != null && td.getAccount().getValue().isPremium(),
                td.getContacts().getValue(),result->{
            File imageFile=null;
            try{
                imageFile=StoryTextImageFactory.create(this,result.text,result.background,result.font);
                if(td!=null&&!isFinishing()){
                    td.postPhotoStory(imageFile.getAbsolutePath(),"",result.privacyMode,result.activePeriod,
                            result.selectedUserIds,result.excludedUserIds);
                    lastSnapshot=null;refreshNow();
                }else if(imageFile!=null){ //noinspection ResultOfMethodCallIgnored
                    imageFile.delete();
                }
            }catch(Exception error){
                if(imageFile!=null){ //noinspection ResultOfMethodCallIgnored
                    imageFile.delete();
                }
                if(td!=null)td.reportOperationError("Не удалось создать текстовую историю: "+safeMessage(error));
                refreshNow();
            }
        });
    }

    private void captureStoryPhoto(){
        runWithPermissions(new String[]{android.Manifest.permission.CAMERA},
                ()->openBuiltInStoryCamera(false));
    }

    private void captureStoryVideo(){
        runWithPermissions(new String[]{android.Manifest.permission.CAMERA,android.Manifest.permission.RECORD_AUDIO},
                ()->openBuiltInStoryCamera(true));
    }

    private void openBuiltInStoryCamera(boolean video){
        if(isFinishing()||isDestroyed())return;
        NativeStoryCameraDialog.show(this,video,accentColor(),new NativeStoryCameraDialog.Callback(){
            @Override public void onCaptured(File file,boolean isVideo){
                if(file==null||!file.isFile()||file.length()<=0L){
                    if(file!=null)file.delete();
                    td.reportOperationError("Камера не сохранила файл истории");
                    return;
                }
                pendingStoryCaptureFile=file;
                onActivityResult(isVideo?CAPTURE_STORY_VIDEO:CAPTURE_STORY_PHOTO,RESULT_OK,null);
            }
            @Override public void onError(String message){
                if(td!=null)td.reportOperationError(message);
            }
        });
    }

    @Override protected void onActivityResult(int request,int resultCode,Intent data){
        super.onActivityResult(request,resultCode,data);
        long mediaChatId=0L;
        if(request==PICK_CHAT_PHOTO||request==PICK_CHAT_GIF
                ||request==PICK_CHAT_STICKER||request==PICK_DOCUMENT){
            mediaChatId=pendingMediaChatId;
            pendingMediaChatId=0L;
        }
        boolean storyCapture=request==CAPTURE_STORY_PHOTO||request==CAPTURE_STORY_VIDEO;
        File storyCaptureSource=null;
        if(resultCode!=RESULT_OK){
            if(storyCapture&&pendingStoryCaptureFile!=null){ //noinspection ResultOfMethodCallIgnored
                pendingStoryCaptureFile.delete();pendingStoryCaptureFile=null;
            }
            return;
        }
        Uri uri=data==null?null:data.getData();
        if(storyCapture){
            File captured=pendingStoryCaptureFile;
            pendingStoryCaptureFile=null;
            if(captured!=null&&captured.isFile()&&captured.length()>0L){
                storyCaptureSource=captured;
                uri=androidx.core.content.FileProvider.getUriForFile(
                        this,getPackageName()+".fileprovider",captured);
            }else if(uri==null){
                if(captured!=null){ //noinspection ResultOfMethodCallIgnored
                    captured.delete();
                }
                td.reportOperationError("Камера не сохранила файл истории");
                return;
            }else if(captured!=null){ //noinspection ResultOfMethodCallIgnored
                captured.delete();
            }
        }
        if(uri==null)return;
        if(!storyCapture&&data!=null){
            try{getContentResolver().takePersistableUriPermission(uri,data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
        }
        try{
            switch(request){
                case PICK_PROFILE:td.setMyProfilePhoto(MediaPreparation.prepareProfilePhoto(this,uri).getAbsolutePath());break;
                case PICK_HEADER:headerWallpaper=uri.toString();savePreferences();lastSnapshot=null;refreshNow();break;
                case PICK_CHAT_PHOTO:
                    if(mediaChatId>0L)td.sendPhoto(mediaChatId,MediaPreparation.prepareOutgoingMedia(this,uri,"specialgram_photo",20L*1024L*1024L).getAbsolutePath(),"");break;
                case PICK_CHAT_GIF:
                    if(mediaChatId>0L)td.sendAnimation(mediaChatId,MediaPreparation.prepareOutgoingGif(this,uri).getAbsolutePath(),"");break;
                case PICK_CHAT_STICKER:
                    if(mediaChatId>0L)td.sendSticker(mediaChatId,
                            MediaPreparation.prepareOutgoingSticker(this,uri).getAbsolutePath());break;
                case PICK_DOCUMENT:
                    if(mediaChatId>0L)td.sendDocument(mediaChatId,MediaPreparation.prepareOutgoingMedia(this,uri,"specialgram_document",50L*1024L*1024L).getAbsolutePath(),"");break;
                case PICK_STORY_PHOTO:
                case CAPTURE_STORY_PHOTO: {
                    File storyPhoto = MediaPreparation.prepareStoryPhoto(this, uri);
                    if(storyCaptureSource!=null){ //noinspection ResultOfMethodCallIgnored
                        storyCaptureSource.delete();
                    }
                    NativeStoryPhotoEditorDialog.show(this, storyPhoto, screenPanel(),
                            screenText(), screenMuted(), accentColor(),
                            new NativeStoryPhotoEditorDialog.Callback() {
                        @Override public void onSaved(File editedPhoto) {
                            //noinspection ResultOfMethodCallIgnored
                            storyPhoto.delete();
                            if (td == null || isFinishing()) {
                                //noinspection ResultOfMethodCallIgnored
                                editedPhoto.delete();
                                return;
                            }
                            NativeStoryCaptionDialog.show(MainActivity.this, "Подпись к истории",
                                    screenPanel(), screenText(), screenMuted(), accentColor(),
                                    td.getAccount().getValue() != null && td.getAccount().getValue().isPremium(),
                                    editedPhoto.getAbsolutePath(), false,
                                    td.getContacts().getValue(),
                                    () -> { //noinspection ResultOfMethodCallIgnored
                                        editedPhoto.delete();
                                    },
                                    caption -> {
                                        if (td != null && !isFinishing()) {
                                            td.postPhotoStory(editedPhoto.getAbsolutePath(),
                                                    caption.caption, caption.privacyMode, caption.activePeriod,
                                                    caption.selectedUserIds, caption.excludedUserIds);
                                            lastSnapshot = null;
                                            refreshNow();
                                        } else { //noinspection ResultOfMethodCallIgnored
                                            editedPhoto.delete();
                                        }
                                    });
                        }
                        @Override public void onCancel() {
                            //noinspection ResultOfMethodCallIgnored
                            storyPhoto.delete();
                        }
                        @Override public void onError(String message) {
                            Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                        }
                    });
                    return;
                }
                case PICK_STORY_VIDEO:
                case CAPTURE_STORY_VIDEO: {
                    final File originalCapture=storyCaptureSource;
                    final android.app.Dialog processingDialog = NativeStoryProcessingDialog.show(
                            this, screenPanel(), screenText(), screenMuted());
                    StoryVideoPreparation.prepare(this, uri, new StoryVideoPreparation.Callback() {
                        @Override public void onPrepared(File file, double durationSeconds) {
                            if (processingDialog.isShowing()) processingDialog.dismiss();
                            if(originalCapture!=null){ //noinspection ResultOfMethodCallIgnored
                                originalCapture.delete();
                            }
                            if (td != null && !isFinishing()) {
                                NativeStoryCaptionDialog.show(MainActivity.this, "Подпись к истории",
                                        screenPanel(), screenText(), screenMuted(), accentColor(),
                                        td.getAccount().getValue() != null && td.getAccount().getValue().isPremium(),
                                        file.getAbsolutePath(), true,
                                        td.getContacts().getValue(),
                                        () -> { //noinspection ResultOfMethodCallIgnored
                                            file.delete();
                                        },
                                        caption -> {
                                            if (td != null && !isFinishing()) {
                                                td.postVideoStory(file.getAbsolutePath(), durationSeconds,
                                                        caption.caption, caption.privacyMode, caption.activePeriod,
                                                        caption.selectedUserIds, caption.excludedUserIds);
                                                lastSnapshot = null;
                                                refreshNow();
                                            } else { //noinspection ResultOfMethodCallIgnored
                                                file.delete();
                                            }
                                        });
                            } else if (file != null) { //noinspection ResultOfMethodCallIgnored
                                file.delete();
                            }
                        }
                        @Override public void onError(String message) {
                            if (processingDialog.isShowing()) processingDialog.dismiss();
                            if(originalCapture!=null){ //noinspection ResultOfMethodCallIgnored
                                originalCapture.delete();
                            }
                            if (td != null && !isFinishing()) {
                                td.reportOperationError("Не удалось подготовить видеоисторию: " + message);
                                refreshNow();
                            }
                        }
                    });
                    return;
                }
            }
        }catch(Exception e){
            if(storyCaptureSource!=null){ //noinspection ResultOfMethodCallIgnored
                storyCaptureSource.delete();
            }
            td.reportOperationError("Не удалось обработать файл: "+safeMessage(e));
        }
        lastSnapshot=null;refreshNow();
    }
    private void sendPickedContact(long chatId,Uri contactUri){
        String displayName="";
        ArrayList<String> phones=new ArrayList<>();
        try(Cursor cursor=getContentResolver().query(contactUri,
                new String[]{ContactsContract.Contacts._ID,ContactsContract.Contacts.DISPLAY_NAME,
                        ContactsContract.Contacts.HAS_PHONE_NUMBER},null,null,null)){
            if(cursor==null||!cursor.moveToFirst()){
                td.reportOperationError("Не удалось прочитать выбранный контакт");return;
            }
            String contactId=cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.Contacts._ID));
            displayName=cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME));
            int hasPhone=cursor.getColumnIndexOrThrow(ContactsContract.Contacts.HAS_PHONE_NUMBER);
            if(cursor.getInt(hasPhone)==0){
                td.reportOperationError("У выбранного контакта нет номера телефона");return;
            }
            LinkedHashSet<String> uniquePhones=new LinkedHashSet<>();
            try(Cursor rows=getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID+"=?",
                    new String[]{contactId},ContactsContract.CommonDataKinds.Phone.IS_PRIMARY+" DESC")){
                if(rows!=null)while(rows.moveToNext()){
                    String candidate=rows.getString(0);
                    if(candidate!=null&&!candidate.trim().isEmpty())uniquePhones.add(candidate.trim());
                }
            }
            phones.addAll(uniquePhones);
        }catch(Exception e){
            td.reportOperationError("Не удалось прочитать номера контакта: "+safeMessage(e));return;
        }
        if(phones.isEmpty()){
            td.reportOperationError("У выбранного контакта нет доступного номера телефона");return;
        }
        String name=displayName==null?"":displayName.trim();
        if(name.isEmpty())name="Контакт";
        final String contactName=name;
        if(phones.size()==1){
            sendContactNumber(chatId,contactName,phones.get(0));
            return;
        }
        String[] choices=phones.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Выберите номер · "+contactName)
                .setItems(choices,(dialog,which)->{
                    if(which>=0&&which<phones.size())
                        sendContactNumber(chatId,contactName,phones.get(which));
                })
                .setNegativeButton("Отмена",null)
                .show();
    }

    private void sendContactNumber(long chatId,String displayName,String phone){
        int split=displayName.indexOf(' ');
        String first=split<0?displayName:displayName.substring(0,split).trim();
        String last=split<0?"":displayName.substring(split+1).trim();
        if(first.isEmpty()&&last.isEmpty())first="Контакт";
        td.sendContact(chatId,phone,first,last);
    }

    /** Removes only this app's abandoned media staging files, never active recent uploads. */
    private void cleanupExpiredTemporaryMedia(){
        File cache=getCacheDir();
        File[] files=cache.listFiles();
        if(files==null)return;
        long cutoff=System.currentTimeMillis()-48L*60L*60L*1000L;
        String[] prefixes={"specialgram_profile_","specialgram_story_","specialgram_photo_",
                "specialgram_document_","specialgram_video_","specialgram_capture_",
                "specialgram_note_","specialgram_note_square_"};
        File voiceDir=new File(cache,"voice-notes");
        File[] voiceFiles=voiceDir.listFiles();
        if(voiceFiles!=null)for(File voice:voiceFiles){
            if(voice!=null&&voice.isFile()&&voice.lastModified()<cutoff)voice.delete();
        }
        for(File file:files){
            if(file==null||!file.isFile()||file.lastModified()>=cutoff)continue;
            String name=file.getName();
            for(String prefix:prefixes){
                if(name.startsWith(prefix)){
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                    break;
                }
            }
        }
    }

    private String safeMessage(Exception error){return error.getMessage()==null?"ошибка файла":error.getMessage();}

    private void observeTdLibStateChanges(){
        // TDLib can publish many related state changes in one burst. Keep at most
        // one pending UI refresh; refreshNow() reads the latest immutable snapshots.
        Runnable changed=()->{
            if(!stateRefreshScheduled.compareAndSet(false,true))return;
            handler.post(()->{
                stateRefreshScheduled.set(false);
                if(!isFinishing()&&!isDestroyed()&&td!=null)refreshNow();
            });
        };
        td.getAuth().setChangeListener(changed);
        td.getChats().setChangeListener(changed);
        td.getChatFolders().setChangeListener(changed);
        td.getMessages().setChangeListener(changed);
        td.getSearchResults().setChangeListener(changed);
        td.getStories().setChangeListener(changed);
        td.getContacts().setChangeListener(changed);
        td.getProfile().setChangeListener(changed);
        td.getAccount().setChangeListener(changed);
        td.getPrivacyLastSeen().setChangeListener(changed);
        td.getPrivacyPhone().setChangeListener(changed);
        td.getPrivacyPhoto().setChangeListener(changed);
        td.getOperationError().setChangeListener(changed);
        td.getCallState().setChangeListener(()->handler.post(()->{
            if(appVisible&&!isFinishing()&&!isDestroyed()&&td!=null&&root!=null)
                updateCallDialog(td.getCallState().getValue());
        }));
    }

    /**
     * Telegram-style interactive edge-back: the open chat follows the finger while
     * the chat list is revealed underneath. Vertical scrolling and IME gestures pass through.
     */
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event){
        int action=event.getActionMasked();
        if(action==android.view.MotionEvent.ACTION_DOWN){
            if(edgeBackVelocity!=null)edgeBackVelocity.recycle();
            edgeBackVelocity=android.view.VelocityTracker.obtain();
            edgeBackVelocity.addMovement(event);
            edgeBackCandidate=selectedChat!=null&&conversationView!=null&&chatsView!=null
                    &&!keyboardVisible&&conversationView.canSwipeBackToChatList()
                    &&event.getX()<=dp(26);
            edgeBackActive=false;
            edgeBackStartX=event.getX();edgeBackStartY=event.getY();
        }else if((edgeBackCandidate||edgeBackActive)&&edgeBackVelocity!=null){
            edgeBackVelocity.addMovement(event);
        }
        if(action==android.view.MotionEvent.ACTION_MOVE&&edgeBackCandidate&&!edgeBackActive){
            float dx=event.getX()-edgeBackStartX,dy=event.getY()-edgeBackStartY;
            if(dx>edgeBackTouchSlop&&dx>Math.abs(dy)*1.25f){
                edgeBackActive=true;edgeBackCandidate=false;
                if(chatsView.getParent()!=null)((android.view.ViewGroup)chatsView.getParent()).removeView(chatsView);
                root.addView(chatsView,0,new FrameLayout.LayoutParams(-1,-1));
                chatsView.setTranslationX(-root.getWidth()*.22f);
                chatsView.setAlpha(1f);
                conversationView.bringToFront();
                updateEdgeBackProgress(dx);
                return true;
            }
            if(Math.abs(dy)>edgeBackTouchSlop*1.5f){edgeBackCandidate=false;}
        }else if(action==android.view.MotionEvent.ACTION_MOVE&&edgeBackActive){
            updateEdgeBackProgress(event.getX()-edgeBackStartX);
            return true;
        }else if(action==android.view.MotionEvent.ACTION_UP&&edgeBackActive){
            float velocityX=0f;
            if(edgeBackVelocity!=null){
                edgeBackVelocity.computeCurrentVelocity(1000);
                velocityX=edgeBackVelocity.getXVelocity();
            }
            finishEdgeBack(false,velocityX);
            recycleEdgeBackVelocity();
            return true;
        }else if(action==android.view.MotionEvent.ACTION_CANCEL&&edgeBackActive){
            finishEdgeBack(true,0f);
            recycleEdgeBackVelocity();
            return true;
        }
        if(action==android.view.MotionEvent.ACTION_UP||action==android.view.MotionEvent.ACTION_CANCEL){
            edgeBackCandidate=false;
            recycleEdgeBackVelocity();
        }
        return super.dispatchTouchEvent(event);
    }

    private int dp(float value){
        return (int)(value*getResources().getDisplayMetrics().density+.5f);
    }

    private void updateEdgeBackProgress(float rawDx){
        if(root==null||conversationView==null||chatsView==null)return;
        float width=Math.max(1f,root.getWidth());
        float dx=Math.max(0f,Math.min(width,rawDx));
        conversationView.setTranslationX(dx);
        chatsView.setTranslationX(-width*.22f+dx*.22f);
    }

    private void recycleEdgeBackVelocity(){
        if(edgeBackVelocity!=null){edgeBackVelocity.recycle();edgeBackVelocity=null;}
    }

    private void finishEdgeBack(boolean cancelled,float velocityX){
        if(root==null||conversationView==null||chatsView==null)return;
        float width=Math.max(1f,root.getWidth());
        float current=conversationView.getTranslationX();
        // A decisive quick flick can complete the gesture before the full distance threshold.
        boolean commit=!cancelled&&(current>=width*.30f||(current>=width*.14f&&velocityX>=850f));
        long duration=Math.max(120L,Math.min(300L,(long)(270L*
                (Math.abs((commit?width:0f)-current)/width))));
        android.view.animation.Interpolator curve=
                new android.view.animation.PathInterpolator(.22f,.78f,.18f,1f);
        conversationView.animate().cancel();chatsView.animate().cancel();
        if(commit){
            conversationView.animate().translationX(width).setDuration(duration)
                    .setInterpolator(curve).withLayer().withEndAction(()->{
                        if(conversationView!=null&&conversationView.getParent()==root)
                            root.removeView(conversationView);
                        chatsView.setTranslationX(0f);
                        closeConversation();
                    }).start();
            chatsView.animate().translationX(0f).setDuration(duration).setInterpolator(curve).withLayer().start();
        }else{
            conversationView.animate().translationX(0f).setDuration(duration)
                    .setInterpolator(curve).withLayer().start();
            chatsView.animate().translationX(-width*.22f).setDuration(duration)
                    .setInterpolator(curve).withLayer().withEndAction(()->{
                        if(chatsView!=null&&chatsView.getParent()==root)root.removeView(chatsView);
                        if(chatsView!=null)chatsView.setTranslationX(0f);
                    }).start();
        }
        edgeBackActive=false;
    }

    private void refreshNow(){lastSnapshot=null;handler.removeCallbacks(refreshTask);handler.post(refreshTask);}

    @Override public void onBackPressed(){
        if(selectedChat!=null){
            if(conversationView!=null&&conversationView.handleBackPressed())return;
            closeConversation();
            return;
        }
        if(chatsView!=null&&chatsView.handleBackPressed())return;
        super.onBackPressed();
    }
    @Override protected void onStart(){
        super.onStart();
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START);
    }

    @Override protected void onResume(){
        super.onResume();
        appVisible=true;
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME);
        if(td!=null)td.onAppVisibilityChanged();
    }

    @Override protected void onPause(){
        super.onPause();
        appVisible=false;
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE);
        if(td!=null)td.onAppVisibilityChanged();
    }

    @Override protected void onStop(){
        LocationManager locationManager=(LocationManager)getSystemService(LOCATION_SERVICE);
        if(locationManager!=null)finishLocationRequest(locationManager);
        super.onStop();
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP);
    }

    @Override protected void onDestroy(){
        appVisible=false;
        LocationManager locationManager=(LocationManager)getSystemService(LOCATION_SERVICE);
        if(locationManager!=null)finishLocationRequest(locationManager);
        handler.removeCallbacks(refreshTask);
        if(td!=null)td.getCallState().setChangeListener(null);
        recycleEdgeBackVelocity();
        edgeBackCandidate=false;edgeBackActive=false;
        if(conversationView!=null)conversationView.animate().cancel();
        if(chatsView!=null)chatsView.animate().cancel();
        if(callDialog!=null){try{if(callDialog.isShowing())callDialog.dismiss();}catch(RuntimeException ignored){}callDialog=null;}
        super.onDestroy();
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY);
    }
}
