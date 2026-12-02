package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.dikster.specialgram.anim.SpecialgramAnimations;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

/** Native Java coordinator for chats, folders, stories, contacts and settings. */
public final class NativeChatsScreenView extends FrameLayout {
    private static final ExecutorService PROFILE_PHOTO_LOADER=Executors.newFixedThreadPool(2);
    private static final String[] PROFILE_SECTION_NAMES={
            "Публикации","Архив публикаций","Подарки","Фото","Медиа","Файлы",
            "Ссылки","Музыка","Голосовые","Видеокружки","GIF","Сохранённое","Закреплённые"
    };
    public static final class State {
        public final List<TgChat> chats;
        public final List<TgContact> contacts;
        public final List<TgStory> stories,archivedStories;
        public final List<TgChatFolder> folders;
        public final String query,contactsQuery,privacyLastSeen,privacyPhone,privacyPhoto,profileMusic;
        public final Map<Integer,String> privacyExtra;
        public final boolean sortNewest,compactChats;
        public final TgAccount account;
        public final String operationError,themeName,accentName,wallpaperName,headerWallpaper;
        public final float glass,fontScale,bubbleRadius;
        public final int background,panel,text,muted,accent,panelLight;
        public final long myUserId,myChatId;

        public State(List<TgChat> chats,List<TgContact> contacts,List<TgStory> stories,List<TgStory> archivedStories,String profileMusic,
                String query,String contactsQuery,boolean sortNewest,boolean compactChats,TgAccount account,
                String operationError,String privacyLastSeen,String privacyPhone,String privacyPhoto,
                String themeName,float glass,float fontScale,String accentName,float bubbleRadius,
                String wallpaperName,String headerWallpaper,int background,int panel,int text,
                int muted,int accent,int panelLight,List<TgChatFolder> folders){
            this(chats,contacts,stories,archivedStories,profileMusic,query,contactsQuery,sortNewest,
                    compactChats,account,operationError,privacyLastSeen,privacyPhone,privacyPhoto,
                    themeName,glass,fontScale,accentName,bubbleRadius,wallpaperName,headerWallpaper,
                    background,panel,text,muted,accent,panelLight,folders,0L);
        }

        public State(List<TgChat> chats,List<TgContact> contacts,List<TgStory> stories,List<TgStory> archivedStories,String profileMusic,
                String query,String contactsQuery,boolean sortNewest,boolean compactChats,TgAccount account,
                String operationError,String privacyLastSeen,String privacyPhone,String privacyPhoto,
                String themeName,float glass,float fontScale,String accentName,float bubbleRadius,
                String wallpaperName,String headerWallpaper,int background,int panel,int text,
                int muted,int accent,int panelLight,List<TgChatFolder> folders,long myUserId){
            this(chats,contacts,stories,archivedStories,profileMusic,query,contactsQuery,sortNewest,compactChats,
                    account,operationError,privacyLastSeen,privacyPhone,privacyPhoto,themeName,glass,fontScale,
                    accentName,bubbleRadius,wallpaperName,headerWallpaper,background,panel,text,muted,accent,
                    panelLight,folders,myUserId,0L,Collections.emptyMap());
        }

        public State(List<TgChat> chats,List<TgContact> contacts,List<TgStory> stories,List<TgStory> archivedStories,String profileMusic,
                String query,String contactsQuery,boolean sortNewest,boolean compactChats,TgAccount account,
                String operationError,String privacyLastSeen,String privacyPhone,String privacyPhoto,
                String themeName,float glass,float fontScale,String accentName,float bubbleRadius,
                String wallpaperName,String headerWallpaper,int background,int panel,int text,
                int muted,int accent,int panelLight,List<TgChatFolder> folders,long myUserId,
                Map<Integer,String> privacyExtra){
            this(chats,contacts,stories,archivedStories,profileMusic,query,contactsQuery,sortNewest,compactChats,
                    account,operationError,privacyLastSeen,privacyPhone,privacyPhoto,themeName,glass,fontScale,
                    accentName,bubbleRadius,wallpaperName,headerWallpaper,background,panel,text,muted,accent,
                    panelLight,folders,myUserId,0L,privacyExtra);
        }

        public State(List<TgChat> chats,List<TgContact> contacts,List<TgStory> stories,List<TgStory> archivedStories,String profileMusic,
                String query,String contactsQuery,boolean sortNewest,boolean compactChats,TgAccount account,
                String operationError,String privacyLastSeen,String privacyPhone,String privacyPhoto,
                String themeName,float glass,float fontScale,String accentName,float bubbleRadius,
                String wallpaperName,String headerWallpaper,int background,int panel,int text,
                int muted,int accent,int panelLight,List<TgChatFolder> folders,long myUserId,long myChatId,
                Map<Integer,String> privacyExtra){
            this.chats=copy(chats);this.contacts=copy(contacts);this.stories=copy(stories);this.archivedStories=copy(archivedStories);this.profileMusic=safe(profileMusic);
            this.folders=copy(folders);
            this.query=safe(query);this.contactsQuery=safe(contactsQuery);this.sortNewest=sortNewest;
            this.compactChats=compactChats;this.account=account;this.operationError=operationError;
            this.privacyLastSeen=safe(privacyLastSeen);this.privacyPhone=safe(privacyPhone);
            this.privacyPhoto=safe(privacyPhoto);this.themeName=safe(themeName);this.glass=glass;
            this.fontScale=fontScale;this.accentName=safe(accentName);this.bubbleRadius=bubbleRadius;
            this.wallpaperName=safe(wallpaperName);this.headerWallpaper=headerWallpaper;
            this.background=background;this.panel=panel;this.text=text;this.muted=muted;
            this.accent=accent;this.panelLight=panelLight;this.myUserId=Math.max(0L,myUserId);
            this.myChatId=Math.max(0L,myChatId);
            this.privacyExtra=Collections.unmodifiableMap(privacyExtra==null
                    ?new HashMap<>():new HashMap<>(privacyExtra));
        }
    }

    public interface Listener {
        void onOpenStory(TgStory story);
        void onCloseStory(TgStory story);
        void onReactToStory(TgStory story,String emoji);
        void onOpenStoryViewers(TgStory story);
        void onDeleteStory(TgStory story);
        void onSetStoryPrivacy(TgStory story,int privacyMode);
        void onToggleStoryPostedToProfile(TgStory story,boolean posted);
        void onEditStoryCaption(TgStory story);
        void onManageStoryAlbums(TgStory story);
        void onPostStory();
        void onPostVideoStory();
        void onReplyToStory(TgStory story,String text);
        void onQuery(String query);
        void onContactsQuery(String query);
        void onSort(boolean newestFirst);
        void onCompactChats(boolean compact);
        void onSaveMyProfile(String firstName,String lastName,String username,String bio);
        void onPickProfilePhoto();
        void onLoadMyProfilePhotos();
        default void onSetMainProfilePhoto(String path) { }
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
        void onPickHeaderWallpaper();
        void onClearHeaderWallpaper();
        void onSelectCover(String preset);
        void onOpen(TgChat chat);
        void onOpenContact(TgContact contact);
        void onArchive(TgChat chat);
        default void onDeleteChat(TgChat chat) { }
        default void onMoveChatToFolder(TgChat chat) { }
        void onTogglePinned(TgChat chat);
        default void onTogglePinned(TgChat chat,int folderId,boolean currentlyPinned){onTogglePinned(chat);}
        void onToggleUnread(TgChat chat);
        void onToggleMute(TgChat chat);
        void onPreviewChat(TgChat chat);
        void onSavedMessages();
        void onCreateGroup(String title,long[] userIds);
        default void onLoadMyProfileSection(String tab,long fromMessageId,
                NativeProfileDialogHost.SectionCallback callback){
            if(callback!=null)callback.onResult(Collections.emptyList(),0L);
        }
        default void onOpenMyProfileMedia(TgMessage message) { }
        default void onDownloadMyProfileMedia(TgMessage message) { }
        default void onOpenMyProfileLink(String url) { }
        default void onInviteFriends() { }
    }

    private final LinearLayout root;
    private final FrameLayout headerHost,contentHost;
    private NativeHeaderWallpaperView headerWallpaperView;
    private final LinearLayout headerColumn,bottomNavigation;
    private State state;
    private Listener listener;
    private int selectedTab,renderedTab=-1,lastAnimatedTab=-1;
    private String folder="Все чаты",renderedFolder="",lastShownOperationError="";
    private boolean unreadOnly;
    private boolean callsScreen;
    private boolean searchExpanded;
    private NativeChatsHeaderView toolbar;
    private LinearLayout chatHeaderRow;
    private NativeChatSearchBarView chatSearch;
    private LinearLayout listColumn,heading;
    private TextView headingTitle,headingSubtitle;
    private NativeStoryStripView storyStrip;
    private NativeChatFoldersView folders;
    private NativeChatListView chatList;
    private NativeChatEmptyStateView chatEmpty;
    private NativeContactsPanel contactsPanel;
    private NativeSettingsPanelView settingsPanel,profileEditorPanel;
    private LinearLayout profilePanel,callsPanel;
    private String profileRenderKey="";
    private int profileSection;
    private int profileTabsScrollX;
    private NativeStoryViewerDialogHost storyViewer;
    private NativeActionGlyphView composeButton;
    private TgStory viewingStory;
    private List<TgStory> orderedStories=Collections.emptyList();
    private List<TgStory> viewerStories=Collections.emptyList();
    private LinearLayout archiveToolbar,archivePreview,archivePullHint;
    private TextView archivePullHintLabel;
    private ArchivePullHintGlyph archivePullHintIcon;
    private boolean archivePeekVisible,archivePullReady;
    private String previousFolder="Все чаты";
    private boolean archiveScreen,navSwipeActive,folderSwipeCandidate,folderSwipeActive;
    private float navSwipeStartX;
    private boolean archivePullCandidate,archivePullActive;
    private boolean folderSwipeChildCancelled;
    private float archivePullStartY,archivePullStartX;
    private int pendingFolderTransitionDirection;
    private float folderSwipeStartX,folderSwipeStartY;
    private android.view.VelocityTracker folderSwipeVelocity;
    private FrameLayout folderPagerOverlay;
    private View folderPagerNeighbor;
    private int folderPagerDirection;
    private float folderPagerWidth;
    private String folderPagerTarget;
    private final int folderSwipeTouchSlop;
    private int bottomSystemInset;
    private long myProfilePhotosRequestedForUserId;
    private int profileScrollY;
    private boolean preserveProfileScrollOnRender=true;
    // Keep the decoded owner avatar attached across profile refreshes to prevent flicker.
    private NativeAvatarView ownerProfileAvatar;
    private NativeAvatarView bottomProfileAvatar;
    private final Map<String,List<TgMessage>> ownProfileMaterialCache=new HashMap<>();
    private final Map<String,Long> ownProfileMaterialCursors=new HashMap<>();
    private final Map<String,Long> ownProfileMaterialTokens=new HashMap<>();
    private final Set<String> ownProfileMaterialLoading=new HashSet<>();
    private final Set<String> ownProfileMaterialFailed=new HashSet<>();
    private long ownProfileMaterialRequestId;

    public NativeChatsScreenView(Context context,State state,Listener listener){
        super(context);
        folderSwipeTouchSlop=android.view.ViewConfiguration.get(context).getScaledTouchSlop();
        root=new LinearLayout(context);root.setOrientation(LinearLayout.VERTICAL);
        addView(root,new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
        headerHost=new FrameLayout(context);
        headerColumn=new LinearLayout(context);headerColumn.setOrientation(LinearLayout.VERTICAL);
        headerHost.addView(headerColumn,new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        root.addView(headerHost,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        contentHost=new FrameLayout(context);
        root.addView(contentHost,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,0,1f));
        bottomNavigation=new LinearLayout(context);
        bottomNavigation.setOrientation(LinearLayout.HORIZONTAL);
        bottomNavigation.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams navParams=new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,dp(66),Gravity.BOTTOM);
        navParams.setMargins(dp(14),dp(2),dp(14),dp(9));
        addView(bottomNavigation,navParams);
        update(state,listener);
    }

    public void setBottomInset(int inset){
        bottomSystemInset=Math.max(0,inset);
        FrameLayout.LayoutParams params=(FrameLayout.LayoutParams)bottomNavigation.getLayoutParams();
        if(params!=null){
            int bottom=dp(9)+bottomSystemInset;
            if(params.bottomMargin!=bottom){
                params.bottomMargin=bottom;
                bottomNavigation.setLayoutParams(params);
            }
        }
        // Keep the compose action fully above the navigation capsule, not behind it.
        if(composeButton!=null&&composeButton.getParent()==contentHost){
            FrameLayout.LayoutParams fab=(FrameLayout.LayoutParams)composeButton.getLayoutParams();
            int safeBottom=dp(66+9+34)+bottomSystemInset;
            if(fab.bottomMargin!=safeBottom){
                fab.bottomMargin=safeBottom;
                composeButton.setLayoutParams(fab);
            }
        }
        if(chatList!=null)
            chatList.setBottomSafeInset(dp(66+9+12)+bottomSystemInset);
    }

    public void update(State state,Listener listener){
        // Keep folder identity by TDLib's stable numeric ID. Folder titles are editable,
        // so retaining only the old title would incorrectly eject the user to All Chats
        // after renaming a folder in Telegram or Specialgram.
        List<TgChatFolder> previousFolders=this.state==null?null:this.state.folders;
        int selectedFolderId=folderIdForTitle(previousFolders,folder);
        int archivedReturnFolderId=folderIdForTitle(previousFolders,previousFolder);
        this.state=state;this.listener=listener;
        if(selectedFolderId>0&&!archiveScreen){
            String renamed=folderTitleForId(state.folders,selectedFolderId);
            if(renamed!=null)folder=renamed;
            else{
                folder="Все чаты";
                pendingFolderTransitionDirection=0;
            }
        }
        if(archivedReturnFolderId>0){
            String renamed=folderTitleForId(state.folders,archivedReturnFolderId);
            if(renamed!=null)previousFolder=renamed;
            else if(archiveScreen)previousFolder="Все чаты";
        }
        // A selected Telegram folder can disappear after its settings are edited or
        // synchronized from another client. Return to All Chats instead of leaving
        // the UI on a tab that no longer exists.
        if(selectedTab==0&&!archiveScreen&&folderIndex(folder)<0){
            folder="Все чаты";
            pendingFolderTransitionDirection=0;
        }
        orderedStories=TdStoryListFilter.ordered(state.stories);
        if(archiveScreen){
            java.util.HashSet<Long> archivedStoryChats=new java.util.HashSet<>();
            for(TgChat chat:state.chats)if(chat!=null&&chat.getArchived())archivedStoryChats.add(chat.getId());
            List<TgStory> archiveOrdered=new ArrayList<>();
            for(TgStory story:orderedStories)if(archivedStoryChats.contains(story.getChatId()))archiveOrdered.add(story);
            orderedStories=archiveOrdered;
        }
        if(viewingStory!=null){
            TgStory refreshed=findStory(viewingStory.getChatId(),viewingStory.getStoryId());
            if(refreshed==null)closeStoryViewer();
            else{
                viewingStory=refreshed;
                viewerStories=buildStoryViewerSource(refreshed);
            }
        }
        renderHeader();
        boolean screenChanged=selectedTab!=renderedTab;
        boolean folderChanged=selectedTab==0&&!folder.equals(renderedFolder);
        if(screenChanged){
            contentHost.removeAllViews();listColumn=null;
            if(folders!=null&&folders.getParent()==headerColumn)headerColumn.removeView(folders);
            folders=null;heading=null;
            chatList=null;chatEmpty=null;archivePreview=null;archivePeekVisible=false;contactsPanel=null;settingsPanel=null;profileEditorPanel=null;profilePanel=null;
            profileRenderKey="";callsPanel=null;
            renderedTab=selectedTab;renderedFolder=folder;
        }else if(folderChanged){
            // Keep the existing chat-list surface attached while its adapter is rebound.
            // Removing the whole content host here exposed an empty frame on every folder swipe.
            renderedFolder=folder;
        }
        if(callsScreen)renderCalls();
        else if(selectedTab==1)renderContacts();
        else if(selectedTab==2)renderSettings();
        else if(selectedTab==3)renderProfile();
        else renderChats();
        if(!callsScreen&&selectedTab==3&&profileEditorPanel!=null){
            updateProfileEditorPanel();
            if(profileEditorPanel.getParent()!=contentHost)addContentWithTransition(profileEditorPanel);
            profileEditorPanel.bringToFront();
        }
        renderComposeButton();
        renderBottomNavigation();
        renderStoryViewer();
        if (state.operationError == null || state.operationError.trim().isEmpty()) {
            lastShownOperationError = "";
        } else if (selectedTab == 2) {
            // The settings panel owns its own error sheet.
            lastShownOperationError = state.operationError;
        } else if (!state.operationError.equals(lastShownOperationError)) {
            lastShownOperationError = state.operationError;
            NativeOperationErrorDialog.show(getContext(), state.operationError,
                    () -> { if (listener != null) listener.onDismissOperationError(); },
                    state.text, state.muted, state.accent);
        }
    }

    /** Handles transient overlays and nested settings pages before leaving the main screen. */
    public boolean handleBackPressed(){
        if(callsScreen){
            closeCallsScreen();
            update(state,listener);
            return true;
        }
        if(viewingStory!=null){closeStoryViewer();return true;}
        if(archiveScreen){closeArchiveScreen();return true;}
        if(selectedTab==3&&profileEditorPanel!=null&&profileEditorPanel.handleBackPressed())return true;
        if(selectedTab==2&&settingsPanel!=null&&settingsPanel.handleBackPressed())return true;
        if(selectedTab!=0){
            selectedTab=0;
            update(state,listener);
            return true;
        }
        return false;
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event){
        int action=event.getActionMasked();
        if(action!=android.view.MotionEvent.ACTION_DOWN&&folderSwipeVelocity!=null)
            folderSwipeVelocity.addMovement(event);
        if(action==android.view.MotionEvent.ACTION_DOWN){
            boolean hasArchived=false;
            if(state!=null&&state.chats!=null)for(TgChat chat:state.chats)
                if(chat!=null&&chat.getArchived()){hasArchived=true;break;}
            boolean allChatsFolder="Все".equals(folder)||"Все чаты".equals(folder);
            archivePullCandidate=!callsScreen&&selectedTab==0&&!archiveScreen&&allChatsFolder
                    &&hasArchived&&chatList!=null&&!chatList.canScrollVertically(-1)
                    &&isWithinChatList(event);
            archivePullActive=false;archivePullReady=false;
            hideArchivePullHint(false);
            archivePullStartY=event.getY();
            archivePullStartX=event.getX();
        }else if(action==android.view.MotionEvent.ACTION_MOVE&&archivePullCandidate){
            float dy=event.getY()-archivePullStartY;
            float dx=event.getX()-archivePullStartX;
            boolean verticalPull=dy>0f&&dy>Math.abs(dx)*1.25f;
            if(verticalPull){
                if(dy>dp(10))showArchivePullHint(dy>=dp(88));
                if(chatList!=null)chatList.setTranslationY(Math.min(dp(30),dy*.22f));
            }else if(Math.abs(dx)>folderSwipeTouchSlop){
                hideArchivePullHint(true);
                if(chatList!=null)chatList.animate().translationY(0f).setDuration(140L).start();
            }
            // Telegram waits for a deliberate pull. Small downward scrolls must never
            // open the archive; the blue release state appears only after 88dp.
            if(verticalPull&&dy>=dp(88)){
                archivePullActive=true;archivePullCandidate=false;archivePullReady=true;
                cancelChildTouchForFolderSwipe(event);
                showArchivePullHint(true);
                performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                return true;
            }
        }else if(action==android.view.MotionEvent.ACTION_UP&&archivePullActive){
            archivePullActive=false;archivePullCandidate=false;archivePullReady=false;
            if(chatList!=null)chatList.setTranslationY(0f);
            hideArchivePullHint(false);
            folderSwipeCandidate=false;folderSwipeActive=false;
            recycleFolderSwipeVelocity();
            // Telegram's pull gesture reveals the Archive row; opening the archive
            // itself remains a separate tap on that row.
            revealArchivePreview();
            return true;
        }else if(action==android.view.MotionEvent.ACTION_UP&&archivePullCandidate){
            archivePullCandidate=false;archivePullReady=false;
            hideArchivePullHint(true);
            if(chatList!=null)chatList.animate().translationY(0f).setDuration(190L)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(.55f)).withLayer().start();
        }else if(action==android.view.MotionEvent.ACTION_CANCEL){
            archivePullCandidate=false;archivePullActive=false;archivePullReady=false;
            hideArchivePullHint(true);
            if(chatList!=null)chatList.animate().translationY(0f).setDuration(160L).withLayer().start();
        }
        if(archivePullActive)return true;
        if(action==android.view.MotionEvent.ACTION_DOWN
                &&event.getY()>=bottomNavigation.getTop()
                &&event.getY()<=bottomNavigation.getBottom()){
            navSwipeActive=true;
            navSwipeStartX=event.getX();
            folderSwipeCandidate=false;folderSwipeActive=false;
            return true;
        }
        if(navSwipeActive){
            if(action==android.view.MotionEvent.ACTION_UP){
                float dx=event.getX()-navSwipeStartX;
                if(Math.abs(dx)>=dp(36)){
                    // A horizontal flick moves exactly one destination, rather than
                    // selecting every tab the finger happens to pass over.
                    selectTab(Math.max(0,Math.min(3,selectedTab+(dx<0f?1:-1))));
                }else{
                    selectTab(tabFromNavX(navSwipeStartX-bottomNavigation.getLeft()));
                }
                navSwipeActive=false;return true;
            }
            if(action==android.view.MotionEvent.ACTION_CANCEL){
                navSwipeActive=false;return true;
            }
            return true;
        }
        if(action==android.view.MotionEvent.ACTION_DOWN){
            // Keep horizontal gestures that begin on chat rows for the row itself
            // (archive / mark unread). Folder paging is available from the folder strip.
            // Start tracking gestures anywhere on the folder strip. Whether the
            // strip itself should consume the swipe is decided from the actual swipe
            // direction below; checking both directions on DOWN disabled folder paging
            // whenever a long folder row was scrolled away from its left edge.
            folderSwipeCandidate=selectedTab==0&&!archiveScreen&&folders!=null
                    &&(isWithinFolderTabs(event)||isWithinChatList(event));
            if(folderSwipeVelocity!=null){folderSwipeVelocity.recycle();folderSwipeVelocity=null;}
            if(folderSwipeCandidate){
                folderSwipeVelocity=android.view.VelocityTracker.obtain();
                folderSwipeVelocity.addMovement(event);
            }
            folderSwipeActive=false;
            folderSwipeChildCancelled=false;
            folderSwipeStartX=event.getX();folderSwipeStartY=event.getY();
        }else if(action==android.view.MotionEvent.ACTION_MOVE&&folderSwipeCandidate){
            float dx=event.getX()-folderSwipeStartX;
            float dy=event.getY()-folderSwipeStartY;
            boolean horizontal= Math.abs(dx)>Math.max(dp(3),folderSwipeTouchSlop*.45f)
                    &&Math.abs(dx)>Math.abs(dy)*1.15f;
            // Let the HorizontalScrollView move its own tab strip while it can still
            // scroll in the finger's direction. At the corresponding edge, hand the
            // gesture to the parent so the neighboring chat folder can be opened.
            boolean fromChatList=isWithinChatList(event);
            boolean tabsCanScroll=!fromChatList&&folders!=null
                    &&folders.canScrollHorizontally(dx<0f?1:-1);
            if(horizontal&&(fromChatList||!tabsCanScroll)){
                folderSwipeActive=true;folderSwipeCandidate=false;
                cancelChildTouchForFolderSwipe(event);
                performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                updateFolderPager(dx);
                return true;
            }
        }else if(action==android.view.MotionEvent.ACTION_MOVE&&folderSwipeActive){
            updateFolderPager(event.getX()-folderSwipeStartX);
            return true;
        }else if(action==android.view.MotionEvent.ACTION_UP&&folderSwipeActive){
            float velocityX=0f;
            if(folderSwipeVelocity!=null){
                folderSwipeVelocity.computeCurrentVelocity(1000);
                velocityX=folderSwipeVelocity.getXVelocity();
            }
            finishFolderPager(false,velocityX);
            recycleFolderSwipeVelocity();
            folderSwipeActive=false;
            return true;
        }else if(action==android.view.MotionEvent.ACTION_CANCEL&&folderSwipeActive){
            finishFolderPager(true,0f);
            recycleFolderSwipeVelocity();
            folderSwipeActive=false;
            return true;
        }
        if(folderSwipeActive)return true;
        if(action==android.view.MotionEvent.ACTION_UP||action==android.view.MotionEvent.ACTION_CANCEL){
            folderSwipeCandidate=false;
            recycleFolderSwipeVelocity();
        }
        return super.dispatchTouchEvent(event);
    }

    /** Cancel the chat row press/long-press before the parent takes over a horizontal page swipe. */
    private void cancelChildTouchForFolderSwipe(android.view.MotionEvent source){
        if(folderSwipeChildCancelled||source==null)return;
        android.view.MotionEvent cancel=android.view.MotionEvent.obtain(source);
        cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
        folderSwipeChildCancelled=true;
    }

    private static int folderIdForTitle(List<TgChatFolder> folders,String title){
        if(folders==null||title==null)return 0;
        for(TgChatFolder item:folders)
            if(item!=null&&title.equals(item.getTitle()))return item.getId();
        return 0;
    }

    private static String folderTitleForId(List<TgChatFolder> folders,int folderId){
        if(folders==null||folderId<=0)return null;
        for(TgChatFolder item:folders)
            if(item!=null&&item.getId()==folderId)return item.getTitle();
        return null;
    }

    private int folderIndex(String value){
        if(value==null)return -1;
        if("Все чаты".equals(value)||"Все".equals(value))return 0;
        int index=1;
        if(state!=null&&state.folders!=null)for(TgChatFolder item:state.folders){
            if(item==null||item.getTitle()==null||item.getTitle().trim().isEmpty())continue;
            String name=item.getTitle().trim();
            if(name.equals(value))return index;
            index++;
        }
        return -1;
    }

    private List<String> availableFolderNames(){
        List<String> names=new ArrayList<>();
        names.add("Все чаты");
        if(state!=null&&state.folders!=null)for(TgChatFolder item:state.folders){
            if(item==null||item.getTitle()==null||item.getTitle().trim().isEmpty())continue;
            String name=item.getTitle().trim();
            if(!names.contains(name))names.add(name);
        }
        return names;
    }

    /** The visible page may be either a populated chat list or an empty-folder state. */
    private View currentFolderPage(){
        return chatList!=null?chatList:chatEmpty;
    }

    /** Track the neighboring folder continuously under the user's finger. */
    private void updateFolderPager(float rawDx){
        View currentPage=currentFolderPage();
        if(state==null||archiveScreen||selectedTab!=0||currentPage==null||currentPage.getWidth()<=0)return;
        int wantedDirection=rawDx<0f?1:-1;
        if(rawDx==0f)wantedDirection=folderPagerDirection==0?1:folderPagerDirection;
        if(folderPagerDirection!=wantedDirection||folderPagerOverlay==null){
            createFolderPager(wantedDirection);
        }
        if(folderPagerOverlay==null||folderPagerNeighbor==null)return;
        float width=Math.max(1f,folderPagerWidth);
        float dx=Math.max(-width,Math.min(width,rawDx));
        List<String> names=availableFolderNames();
        int current=names.indexOf(folder);
        if(current<0)current=0;
        int target=current+folderPagerDirection;
        if(target<0||target>=names.size()){
            dx*=.22f;
            currentPage.setTranslationX(dx);
            folderPagerNeighbor.setTranslationX(folderPagerDirection>0?width+dx:-width+dx);
            return;
        }
        currentPage.setTranslationX(dx);
        folderPagerNeighbor.setTranslationX((folderPagerDirection>0?width:-width)+dx);
    }

    private void createFolderPager(int direction){
        clearFolderPager();
        View currentPage=currentFolderPage();
        if(currentPage==null||currentPage.getWidth()<=0)return;
        List<String> names=availableFolderNames();
        int current=names.indexOf(folder);
        if(current<0)current=0;
        int target=current+direction;
        if(target<0||target>=names.size())return;
        folderPagerDirection=direction;
        folderPagerTarget=names.get(target);
        int[] listLocation=new int[2],hostLocation=new int[2];
        currentPage.getLocationOnScreen(listLocation);
        contentHost.getLocationOnScreen(hostLocation);
        int left=listLocation[0]-hostLocation[0];
        int top=listLocation[1]-hostLocation[1];
        int width=currentPage.getWidth(),height=currentPage.getHeight();
        folderPagerWidth=width;
        folderPagerOverlay=new FrameLayout(getContext());
        folderPagerOverlay.setClipChildren(false);
        folderPagerOverlay.setClipToPadding(false);
        folderPagerOverlay.setClickable(false);
        folderPagerOverlay.setBackgroundColor(Color.TRANSPARENT);
        folderPagerNeighbor=null;
        List<TgChat> adjacent=TdChatListFilter.filter(state.chats,state.query,state.sortNewest,
                unreadOnly,folderPagerTarget,state.folders);
        if(adjacent.isEmpty()){
            folderPagerNeighbor=new NativeChatEmptyStateView(getContext(),
                    new NativeChatEmptyStateView.ListState(false,!state.query.trim().isEmpty()
                    ||unreadOnly||!"Все чаты".equals(folderPagerTarget)),state.text,state.muted);
        }else{
            NativeChatListView next=new NativeChatListView(getContext(),adjacent,state.compactChats,
                    state.text,state.muted,state.accent,state.panel,folderModel(folderPagerTarget),chatListListener());
            next.setBottomSafeInset(dp(66+9+12)+bottomSystemInset);
            folderPagerNeighbor=next;
        }
        FrameLayout.LayoutParams overlayParams=new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT);
        contentHost.addView(folderPagerOverlay,overlayParams);
        FrameLayout.LayoutParams pageParams=new FrameLayout.LayoutParams(width,height);
        // Keep the neighbor at the current page origin; translation supplies the one-page offset.
        // Applying the offset in both places pushed the preview two screens away.
        pageParams.leftMargin=left;
        pageParams.topMargin=top;
        folderPagerOverlay.addView(folderPagerNeighbor,pageParams);
        folderPagerNeighbor.setVisibility(View.VISIBLE);
        folderPagerNeighbor.setAlpha(1f);
        folderPagerNeighbor.setTranslationX(direction>0?width:-width);
        folderPagerOverlay.bringToFront();
        if(composeButton!=null&&composeButton.getParent()==contentHost)composeButton.bringToFront();
    }

    private void recycleFolderSwipeVelocity(){
        if(folderSwipeVelocity!=null){folderSwipeVelocity.recycle();folderSwipeVelocity=null;}
    }

    @Override protected void onDetachedFromWindow(){
        recycleFolderSwipeVelocity();
        folderSwipeCandidate=false;folderSwipeActive=false;
        archivePullCandidate=false;archivePullActive=false;archivePullReady=false;navSwipeActive=false;
        hideArchivePullHint(false);
        if(chatList!=null){
            chatList.animate().cancel();
            chatList.setTranslationY(0f);
        }
        clearFolderPager();
        super.onDetachedFromWindow();
    }

    private void finishFolderPager(boolean cancelled,float velocityX){
        View currentPage=currentFolderPage();
        if(folderPagerOverlay==null||currentPage==null){
            clearFolderPager();
            return;
        }
        float width=Math.max(1f,folderPagerWidth);
        float current=currentPage.getTranslationX();
        boolean fling=folderPagerDirection>0?velocityX<=-850f:velocityX>=850f;
        boolean commit=!cancelled&&folderPagerTarget!=null
                &&(Math.abs(current)>=width*.32f||(Math.abs(current)>=width*.14f&&fling));
        float destination=commit?(folderPagerDirection>0?-width:width):0f;
        long duration=Math.max(90L,Math.min(230L,
                (long)(190L*(Math.abs(destination-current)/width))));
        currentPage.animate().cancel();
        folderPagerNeighbor.animate().cancel();
        currentPage.animate().translationX(destination).setDuration(duration)
                .setInterpolator(new android.view.animation.PathInterpolator(.22f,.72f,.18f,1f)).withLayer().start();
        folderPagerNeighbor.animate().translationX(
                (folderPagerDirection>0?width:-width)+destination)
                .setDuration(duration)
                .setInterpolator(new android.view.animation.PathInterpolator(.22f,.72f,.18f,1f))
                .withLayer().withEndAction(()->{
                    String next=commit?folderPagerTarget:null;
                    clearFolderPager();
                    if(next!=null&&!next.equals(folder)){
                        folder=next;
                        pendingFolderTransitionDirection=0;
                        update(state,listener);
                    }
                }).start();
    }

    private void clearFolderPager(){
        View currentPage=currentFolderPage();
        if(currentPage!=null){
            currentPage.animate().cancel();
            currentPage.setTranslationX(0f);
        }
        if(folderPagerOverlay!=null){
            folderPagerOverlay.animate().cancel();
            if(folderPagerOverlay.getParent()==contentHost)contentHost.removeView(folderPagerOverlay);
        }
        folderPagerOverlay=null;
        folderPagerNeighbor=null;
        folderPagerTarget=null;
        folderPagerDirection=0;
    }

    private boolean isWithinChatList(android.view.MotionEvent event){
        if(chatList==null||chatList.getVisibility()!=View.VISIBLE||chatList.getWidth()<=0)return false;
        int[] location=new int[2];
        chatList.getLocationOnScreen(location);
        float x=event.getRawX(),y=event.getRawY();
        return x>=location[0]&&x<=location[0]+chatList.getWidth()
                &&y>=location[1]&&y<=location[1]+chatList.getHeight();
    }

    private boolean isWithinFolderTabs(android.view.MotionEvent event){
        if(folders==null||folders.getVisibility()!=View.VISIBLE||folders.getWidth()<=0)return false;
        int[] location=new int[2];
        folders.getLocationOnScreen(location);
        float x=event.getRawX(),y=event.getRawY();
        return x>=location[0]&&x<=location[0]+folders.getWidth()
                &&y>=location[1]&&y<=location[1]+folders.getHeight();
    }

    private void openArchiveScreen(){
        if(archiveScreen)return;
        previousFolder=folder;
        pendingFolderTransitionDirection=1;
        archiveScreen=true;
        folder="Архив";
        selectedTab=0;
        update(state,listener);
    }

    private void closeArchiveScreen(){
        if(!archiveScreen)return;
        archiveScreen=false;
        pendingFolderTransitionDirection=-1;
        folder=previousFolder==null||previousFolder.trim().isEmpty()?"Все чаты":previousFolder;
        update(state,listener);
    }

    private void renderHeader(){
        headerHost.setBackgroundColor(state.background);
        if(selectedTab==0 && !callsScreen && !archiveScreen && state.headerWallpaper!=null && !state.headerWallpaper.trim().isEmpty()){
            if(headerWallpaperView==null){
                headerWallpaperView=new NativeHeaderWallpaperView(getContext(),state.headerWallpaper,state.background);
                // The cover continues behind the full story strip, but stops before chat search.
                headerHost.addView(headerWallpaperView,0,new FrameLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,dp(148),Gravity.TOP));
            }else{
                headerWallpaperView.update(state.headerWallpaper,state.background);
                if(headerWallpaperView.getParent()!=headerHost)
                    // Keep the cover extended through stories when the view is reattached.
                    headerHost.addView(headerWallpaperView,0,new FrameLayout.LayoutParams(
                            LayoutParams.MATCH_PARENT,dp(148),Gravity.TOP));
            }
            headerWallpaperView.setVisibility(View.VISIBLE);
        }else if(headerWallpaperView!=null){
            headerWallpaperView.setVisibility(View.GONE);
        }
        headerColumn.setElevation(dp(1));
        if(selectedTab==0&&archiveScreen){renderArchiveHeader();return;}
        if(toolbar==null){
            toolbar=new NativeChatsHeaderView(getContext(),selectedTab,mainChatCount(),unreadOnly,
                    state.sortNewest,state.text,state.account,state.themeName,toolbarListener());
        }
        toolbar.update(selectedTab,mainChatCount(),unreadOnly,state.sortNewest,state.text,
                state.account,state.themeName,toolbarListener());
        android.view.ViewGroup.LayoutParams toolbarParams=toolbar.getLayoutParams();
        if(toolbarParams!=null){
            int desiredHeight=dp(56);
            if(toolbarParams.height!=desiredHeight){
                toolbarParams.height=desiredHeight;
                toolbar.setLayoutParams(toolbarParams);
            }
        }

        if(selectedTab==0&&!callsScreen){
            if(toolbar.getParent()!=headerColumn){
                if(toolbar.getParent() instanceof android.view.ViewGroup)
                    ((android.view.ViewGroup)toolbar.getParent()).removeView(toolbar);
                headerColumn.removeAllViews();
                headerColumn.addView(toolbar,new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,dp(56)));
            }
            if(!archiveScreen){
                if(storyStrip==null){
                    storyStrip=new NativeStoryStripView(getContext(),state.stories,state.chats,state.text,state.accent,
                            state.panelLight,state.account,true,state.myChatId,storyStripListener());
                }else storyStrip.update(state.stories,state.chats,state.text,state.accent,
                        state.panelLight,state.account,true,state.myChatId,storyStripListener());
                if(storyStrip.getParent()!=headerColumn){
                    if(storyStrip.getParent() instanceof android.view.ViewGroup)
                        ((android.view.ViewGroup)storyStrip.getParent()).removeView(storyStrip);
                    headerColumn.addView(storyStrip,1,new LinearLayout.LayoutParams(
                            LayoutParams.MATCH_PARENT,dp(92)));
                }else if(headerColumn.indexOfChild(storyStrip)!=1){
                    headerColumn.removeView(storyStrip);
                    headerColumn.addView(storyStrip,1,new LinearLayout.LayoutParams(
                            LayoutParams.MATCH_PARENT,dp(92)));
                }
            }else if(storyStrip!=null){
                if(storyStrip.getParent() instanceof android.view.ViewGroup)
                    ((android.view.ViewGroup)storyStrip.getParent()).removeView(storyStrip);
                storyStrip=null;
            }
            if(chatSearch==null){
                chatSearch=new NativeChatSearchBarView(getContext(),state.query,state.text,state.muted,
                        state.panelLight,value->{if(listener!=null)listener.onQuery(value);});
            }else chatSearch.update(state.query,state.text,state.muted,state.panelLight,
                    value->{if(listener!=null)listener.onQuery(value);});
            if(chatSearch.getParent()!=headerColumn){
                LinearLayout.LayoutParams searchParams=new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,dp(36));
                searchParams.setMargins(dp(8),dp(2),dp(8),dp(6));
                headerColumn.addView(chatSearch,searchParams);
                chatSearch.setAlpha(0f);
                chatSearch.animate().alpha(1f).setDuration(150L).withLayer().start();
            }
            // Keep the search row directly under the Specialgram title; stories follow it.
            if(chatSearch.getParent()==headerColumn&&headerColumn.indexOfChild(chatSearch)!=1){
                headerColumn.removeView(chatSearch);
                LinearLayout.LayoutParams searchOrderParams=new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,dp(36));
                searchOrderParams.setMargins(dp(8),dp(2),dp(8),dp(6));
                headerColumn.addView(chatSearch,1,searchOrderParams);
            }
            // Match Telegram's vertical order: title, stories, search, then folder tabs.
            if(storyStrip!=null&&storyStrip.getParent()==headerColumn
                    &&headerColumn.indexOfChild(storyStrip)!=1){
                headerColumn.removeView(storyStrip);
                headerColumn.addView(storyStrip,Math.min(1,headerColumn.getChildCount()),
                        new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,dp(92)));
            }
            int searchIndex=storyStrip!=null&&storyStrip.getParent()==headerColumn?2:1;
            if(chatSearch.getParent()==headerColumn&&headerColumn.indexOfChild(chatSearch)!=searchIndex){
                headerColumn.removeView(chatSearch);
                LinearLayout.LayoutParams searchOrderParams=new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,dp(36));
                searchOrderParams.setMargins(dp(8),dp(2),dp(8),dp(6));
                headerColumn.addView(chatSearch,Math.min(searchIndex,headerColumn.getChildCount()),searchOrderParams);
            }
            if(folders!=null){
                int folderIndex=headerColumn.indexOfChild(chatSearch);
                folderIndex=folderIndex>=0?folderIndex+1:headerColumn.getChildCount();
                if(folders.getParent()!=headerColumn||headerColumn.indexOfChild(folders)!=folderIndex){
                    if(folders.getParent() instanceof ViewGroup)((ViewGroup)folders.getParent()).removeView(folders);
                    folderIndex=headerColumn.indexOfChild(chatSearch);
                    folderIndex=folderIndex>=0?folderIndex+1:headerColumn.getChildCount();
                    headerColumn.addView(folders,Math.min(folderIndex,headerColumn.getChildCount()),
                            new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,dp(40)));
                }
            }
        }else{
            searchExpanded=false;
            if(chatSearch!=null&&chatSearch.getParent()==headerColumn)headerColumn.removeView(chatSearch);
            if(storyStrip!=null){
                if(storyStrip.getParent() instanceof android.view.ViewGroup)
                    ((android.view.ViewGroup)storyStrip.getParent()).removeView(storyStrip);
                storyStrip=null;
            }
            if(toolbar.getParent()!=headerColumn){
                if(toolbar.getParent() instanceof android.view.ViewGroup)
                    ((android.view.ViewGroup)toolbar.getParent()).removeView(toolbar);
                headerColumn.removeAllViews();
                headerColumn.addView(toolbar,new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,dp(56)));
            }
        }
    }

    private void renderArchiveHeader(){
        headerColumn.removeAllViews();
        {
            archiveToolbar=new LinearLayout(getContext());
            archiveToolbar.setOrientation(LinearLayout.HORIZONTAL);
            archiveToolbar.setGravity(Gravity.CENTER_VERTICAL);
            archiveToolbar.setPadding(dp(10),dp(4),dp(16),dp(4));
            TextView back=new TextView(getContext());
            back.setText("‹");back.setTextSize(34);back.setTextColor(state.text);
            back.setGravity(Gravity.CENTER);
            back.setContentDescription("Назад к чатам");
            back.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,28f));
            SpecialgramUi.ensureTouchTarget(back,48);
            archiveToolbar.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
            back.setOnClickListener(v->closeArchiveScreen());
            TextView title=new TextView(getContext());title.setText("Архив");
            title.setTextColor(state.text);title.setTextSize(20);
            title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));
            LinearLayout.LayoutParams titleParams=new LinearLayout.LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
            titleParams.leftMargin=dp(8);archiveToolbar.addView(title,titleParams);
        }
        headerColumn.addView(archiveToolbar,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,dp(56)));
        List<TgChat> archivedChats=new ArrayList<>();
        java.util.HashSet<Long> archivedIds=new java.util.HashSet<>();
        for(TgChat chat:state.chats)if(chat!=null&&chat.getArchived()){
            archivedChats.add(chat);archivedIds.add(chat.getId());
        }
        List<TgStory> archivedStories=new ArrayList<>();
        for(TgStory story:state.stories)if(story!=null&&archivedIds.contains(story.getChatId()))
            archivedStories.add(story);
        if(!archivedStories.isEmpty()){
            if(storyStrip==null){
                storyStrip=new NativeStoryStripView(getContext(),archivedStories,archivedChats,
                        state.text,state.accent,state.panelLight,state.account,false,state.myChatId,storyStripListener());
            }else{
                storyStrip.update(archivedStories,archivedChats,state.text,state.accent,
                        state.panelLight,state.account,false,state.myChatId,storyStripListener());
            }
            headerColumn.addView(storyStrip,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,dp(92)));
        }else if(storyStrip!=null){
            storyStrip=null;
        }
    }

    private void addContentWithTransition(View child){
        child.setAlpha(0f);
        child.setTranslationX(0f);
        child.setTranslationY(dp(5));
        contentHost.addView(child,new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
        child.animate().cancel();
        child.animate().alpha(1f).translationX(0f).translationY(0f).setDuration(230L)
                .setInterpolator(new android.view.animation.PathInterpolator(.22f,.72f,.18f,1f)).withLayer().start();
    }

    private NativeChatsHeaderView.Listener toolbarListener(){
        return new NativeChatsHeaderView.Listener(){
            @Override public void onSelectTab(int tab){closeCallsScreen();if(tab!=0&&archiveScreen){archiveScreen=false;folder=previousFolder;}selectedTab=tab;update(state,listener);}
            @Override public void onSort(boolean newestFirst){closeCallsScreen();if(listener!=null)listener.onSort(newestFirst);selectedTab=0;update(state,listener);}
            @Override public void onToggleUnread(){unreadOnly=!unreadOnly;update(state,listener);}
            @Override public void onSearch(){
                closeCallsScreen();
                if(selectedTab!=0){selectedTab=0;searchExpanded=true;update(state,listener);}
                else {searchExpanded=!searchExpanded;update(state,listener);if(searchExpanded&&chatSearch!=null)chatSearch.focusSearch();}
            }
            @Override public void onToggleTheme(){
                if(callsScreen&&callsPanel!=null){
                    if(callsPanel.getParent()==contentHost)contentHost.removeView(callsPanel);
                    callsPanel=null;
                }
                if(listener!=null)listener.onTheme("Midnight".equalsIgnoreCase(state.themeName)?"Светлая":"Midnight");
            }
            @Override public void onOpenCalls(){
                if(callsScreen)return;
                callsScreen=true;
                callsPanel=null;
                update(state,listener);
            }
            @Override public void onCreateGroup(){showCreateGroupDialog();}
            @Override public void onSavedMessages(){if(listener!=null)listener.onSavedMessages();}
            @Override public void onOpenArchive(){closeCallsScreen();openArchiveScreen();}
        };
    }

    private void ensureArchivePreview(int archivedCount){
        if(archivePreview==null){
            archivePreview=new LinearLayout(getContext());
            archivePreview.setOrientation(LinearLayout.HORIZONTAL);
            archivePreview.setGravity(Gravity.CENTER_VERTICAL);
            archivePreview.setPadding(dp(18),dp(8),dp(18),dp(8));
            archivePreview.setBackground(SpecialgramUi.ripple(getContext(),0x1EFFFFFF,state.panel,0f));
            TextView glyph=new TextView(getContext());
            glyph.setText("▣");glyph.setTextSize(25);glyph.setTextColor(state.accent);
            glyph.setGravity(Gravity.CENTER);
            archivePreview.addView(glyph,new LinearLayout.LayoutParams(dp(48),dp(48)));
            LinearLayout labels=new LinearLayout(getContext());
            labels.setOrientation(LinearLayout.VERTICAL);
            labels.setPadding(dp(12),0,0,0);
            TextView title=new TextView(getContext());
            title.setText("Архив");title.setTextSize(16);title.setTextColor(state.text);
            title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
            TextView subtitle=new TextView(getContext());
            subtitle.setTextColor(state.muted);subtitle.setTextSize(13);
            labels.addView(title);labels.addView(subtitle);
            archivePreview.addView(labels,new LinearLayout.LayoutParams(0,LayoutParams.WRAP_CONTENT,1f));
            archivePreview.setOnClickListener(v->openArchiveScreen());
            archivePreview.setContentDescription("Открыть архив чатов");
        }
        LinearLayout labels=(LinearLayout)archivePreview.getChildAt(1);
        TextView subtitle=(TextView)labels.getChildAt(1);
        subtitle.setText(archivedCount+" "+(archivedCount==1?"чат":archivedCount<5?"чата":"чатов"));
    }

    private void ensureArchivePullHint(){
        if(listColumn==null)return;
        if(archivePullHint==null){
            archivePullHint=new LinearLayout(getContext());
            archivePullHint.setOrientation(LinearLayout.HORIZONTAL);
            archivePullHint.setGravity(Gravity.CENTER_VERTICAL);
            archivePullHint.setPadding(dp(8),0,dp(18),0);
            archivePullHint.setVisibility(View.GONE);
            archivePullHintIcon=new ArchivePullHintGlyph(getContext());
            archivePullHint.addView(archivePullHintIcon,new LinearLayout.LayoutParams(dp(40),dp(44)));
            archivePullHintLabel=new TextView(getContext());
            archivePullHintLabel.setTextSize(14);
            archivePullHintLabel.setTypeface(android.graphics.Typeface.create(
                    "sans-serif-medium",android.graphics.Typeface.NORMAL));
            archivePullHintLabel.setIncludeFontPadding(false);
            LinearLayout.LayoutParams labelParams=new LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT);
            labelParams.leftMargin=dp(14);
            archivePullHint.addView(archivePullHintLabel,labelParams);
        }
        if(archivePullHint.getParent()!=listColumn){
            if(archivePullHint.getParent() instanceof ViewGroup)
                ((ViewGroup)archivePullHint.getParent()).removeView(archivePullHint);
            listColumn.addView(archivePullHint,0,new LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,dp(54)));
        }else if(listColumn.indexOfChild(archivePullHint)!=0){
            listColumn.removeView(archivePullHint);
            listColumn.addView(archivePullHint,0,new LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,dp(54)));
        }
        archivePullHint.setVisibility(View.GONE);
    }

    private void showArchivePullHint(boolean ready){
        if(archivePullHint==null||state==null)return;
        archivePullReady=ready;
        archivePullHint.setBackgroundColor(ready?state.accent:state.panel);
        archivePullHintIcon.setReady(ready);
        archivePullHintLabel.setText(ready?"Отпустите для архива":"Тяните для вывода архива");
        archivePullHintLabel.setTextColor(ready?Color.WHITE:state.text);
        if(archivePullHint.getVisibility()!=View.VISIBLE){
            archivePullHint.setAlpha(0f);
            archivePullHint.setVisibility(View.VISIBLE);
            archivePullHint.animate().alpha(1f).setDuration(120L).withLayer().start();
        }
    }

    private void hideArchivePullHint(boolean animate){
        if(archivePullHint==null)return;
        archivePullReady=false;
        archivePullHint.animate().cancel();
        if(animate&&archivePullHint.getVisibility()==View.VISIBLE){
            archivePullHint.animate().alpha(0f).setDuration(110L).withEndAction(
                    ()->archivePullHint.setVisibility(View.GONE)).start();
        }else{
            archivePullHint.setAlpha(1f);
            archivePullHint.setVisibility(View.GONE);
        }
    }

    /** Telegram's archive-pull indicator: a vertical track and direction-changing button. */
    private final class ArchivePullHintGlyph extends View {
        private final android.graphics.Paint paint=new android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG);
        private boolean ready;
        ArchivePullHintGlyph(Context context){super(context);}
        void setReady(boolean value){ready=value;invalidate();}
        @Override protected void onDraw(android.graphics.Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f;
            float trackTop=dp(2),trackBottom=getHeight()-dp(2);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(0x66FFFFFF);
            canvas.drawRoundRect(cx-dp(8),trackTop,cx+dp(8),trackBottom,
                    dp(8),dp(8),paint);
            float cy=trackBottom-dp(9);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(cx,cy,dp(7),paint);
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            paint.setColor(ready?0xFF3977D5:0xFF3B3B3B);
            float direction=ready?-1f:1f;
            canvas.drawLine(cx,cy-dp(3)*direction,cx,cy+dp(2)*direction,paint);
            canvas.drawLine(cx-dp(3),cy+dp(0)*direction,cx,cy+dp(3)*direction,paint);
            canvas.drawLine(cx,cy+dp(3)*direction,cx+dp(3),cy+dp(0)*direction,paint);
            paint.setStyle(android.graphics.Paint.Style.FILL);
        }
    }

    private void revealArchivePreview(){
        if(archiveScreen||selectedTab!=0
                ||(!"Все".equals(folder)&&!"Все чаты".equals(folder)))return;
        archivePeekVisible=true;
        if(archivePreview!=null){
            archivePreview.setVisibility(View.VISIBLE);
            archivePreview.setAlpha(0f);
            archivePreview.animate().alpha(1f).setDuration(180L).withLayer().start();
        }
    }

    private void renderChats(){
        if(listColumn==null){
            listColumn=new LinearLayout(getContext());listColumn.setOrientation(LinearLayout.VERTICAL);
            addContentWithTransition(listColumn);
        }
        if(!archiveScreen){
            if(folders==null){
                folders=new NativeChatFoldersView(getContext(),folder,state.folders,state.text,state.muted,state.accent,state.panel,
                        value->{
                            if(!folder.equals(value)){
                                int oldIndex=folderIndex(folder),newIndex=folderIndex(value);
                                pendingFolderTransitionDirection=newIndex>=0&&oldIndex>=0&&newIndex>oldIndex?1:-1;
                                folder=value;
                                update(state,listener);
                            }
                        });
            }else{
                if(folders.getParent()!=headerColumn){
                    if(folders.getParent() instanceof ViewGroup)((ViewGroup)folders.getParent()).removeView(folders);
                }
                folders.update(folder,state.folders,state.text,state.muted,state.accent,state.panel,
                        value->{
                            if(!folder.equals(value)){
                                int oldIndex=folderIndex(folder),newIndex=folderIndex(value);
                                pendingFolderTransitionDirection=newIndex>=0&&oldIndex>=0&&newIndex>oldIndex?1:-1;
                                folder=value;
                                update(state,listener);
                            }
                        });
            }
            int folderHeaderIndex=headerColumn.indexOfChild(chatSearch);
            folderHeaderIndex=folderHeaderIndex>=0?folderHeaderIndex+1:headerColumn.getChildCount();
            if(folders.getParent()!=headerColumn||headerColumn.indexOfChild(folders)!=folderHeaderIndex){
                if(folders.getParent() instanceof ViewGroup)((ViewGroup)folders.getParent()).removeView(folders);
                folderHeaderIndex=headerColumn.indexOfChild(chatSearch);
                folderHeaderIndex=folderHeaderIndex>=0?folderHeaderIndex+1:headerColumn.getChildCount();
                headerColumn.addView(folders,Math.min(folderHeaderIndex,headerColumn.getChildCount()),
                        new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,dp(40)));
            }
        }else if(folders!=null){
            if(folders.getParent() instanceof ViewGroup)((ViewGroup)folders.getParent()).removeView(folders);
        }
        int archivedCount=0;
        for(TgChat chat:state.chats)if(chat!=null&&chat.getArchived())archivedCount++;
        boolean allChatsFolder="Все".equals(folder)||"Все чаты".equals(folder);
        if(!archiveScreen&&allChatsFolder&&archivedCount>0){
            ensureArchivePreview(archivedCount);
            if(archivePreview.getParent()!=listColumn)
                listColumn.addView(archivePreview,0,new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,dp(64)));
            archivePreview.setVisibility(archivePeekVisible?View.VISIBLE:View.GONE);
            ensureArchivePullHint();
        }else if(archivePreview!=null){
            if(archivePreview.getParent()==listColumn)listColumn.removeView(archivePreview);
            archivePreview=null;archivePeekVisible=false;
            if(archivePullHint!=null&&archivePullHint.getParent()==listColumn)
                listColumn.removeView(archivePullHint);
            hideArchivePullHint(false);
        }
        List<TgChat> filtered=TdChatListFilter.filter(state.chats,archiveScreen?"":state.query,state.sortNewest,archiveScreen?false:unreadOnly,archiveScreen?TdChatListFilter.ARCHIVE_LIST_TOKEN:folder,state.folders);
        if(filtered.isEmpty()){
            if(chatList!=null){listColumn.removeView(chatList);chatList=null;}
            NativeChatEmptyStateView.ListState emptyState=new NativeChatEmptyStateView.ListState(
                    state.chats.isEmpty()&&state.query.trim().isEmpty()&&unreadOnly==false&&"Все чаты".equals(folder),
                    !state.query.trim().isEmpty()||unreadOnly
                            ||(!"Все".equals(folder)&&!"Все чаты".equals(folder)));
            if(chatEmpty==null){
                chatEmpty=new NativeChatEmptyStateView(getContext(),emptyState,state.text,state.muted);
                listColumn.addView(chatEmpty,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,0,1f));
            }else chatEmpty.update(emptyState,state.text,state.muted);
            animateFolderContentIfNeeded(chatEmpty);
        }else{
            if(chatEmpty!=null){listColumn.removeView(chatEmpty);chatEmpty=null;}
            if(chatList==null){
                chatList=new NativeChatListView(getContext(),filtered,state.compactChats,state.text,state.muted,
                        state.accent,state.panel,archiveScreen?null:folderModel(folder),chatListListener());
                listColumn.addView(chatList,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,0,1f));
            }else chatList.update(filtered,state.compactChats,state.text,state.muted,state.accent,state.panel,
                    archiveScreen?null:folderModel(folder),chatListListener());
            // The navigation capsule overlays the bottom of contentHost. Reserve space
            // inside the scrollable list without changing the capsule's size or appearance.
            chatList.setBottomSafeInset(dp(66+9+12)+bottomSystemInset);
            animateFolderContentIfNeeded(chatList);
        }
    }

    private void animateFolderContentIfNeeded(View content){
        int direction=pendingFolderTransitionDirection;
        if(direction==0||content==null)return;
        pendingFolderTransitionDirection=0;
        content.animate().cancel();
        content.setTranslationX(direction*dp(24));
        content.setAlpha(.78f);
        content.animate().translationX(0f).alpha(1f).setDuration(210L)
                .setInterpolator(new android.view.animation.PathInterpolator(.22f,.72f,.18f,1f)).withLayer().start();
    }
    /** Floating compose action opens the contact picker, like Telegram's new-message flow. */
    private void renderComposeButton(){
        if(callsScreen||selectedTab!=0||archiveScreen){
            if(composeButton!=null&&composeButton.getParent()==contentHost)contentHost.removeView(composeButton);
            return;
        }
        if(composeButton==null){
            composeButton=new NativeActionGlyphView(getContext(),NativeActionGlyphView.COMPOSE,Color.WHITE);
            composeButton.setContentDescription("Новое сообщение");
            composeButton.setFocusable(true);
            composeButton.setClickable(true);
            composeButton.setOnClickListener(v->{selectedTab=1;update(state,listener);});
        }
        composeButton.setBackground(SpecialgramUi.ripple(getContext(),0x33FFFFFF,state.accent,28f));
        SpecialgramUi.ensureTouchTarget(composeButton,56);
        composeButton.setElevation(dp(8));
        if(composeButton.getParent()!=contentHost){
            FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(dp(56),dp(56),
                    Gravity.RIGHT|Gravity.BOTTOM);
            params.setMargins(0,0,dp(18),dp(66+9+34)+bottomSystemInset);
            contentHost.addView(composeButton,params);
            composeButton.setAlpha(0f);
            composeButton.setScaleX(.88f);
            composeButton.setScaleY(.88f);
            composeButton.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).withLayer().start();
        }
    }

    private void renderContacts(){
        List<TgContact> filtered=new ArrayList<>();
        String q=state.contactsQuery.toLowerCase(java.util.Locale.ROOT);
        for(TgContact contact:state.contacts){
            if(contact.getName().toLowerCase(java.util.Locale.ROOT).contains(q)
                    ||contact.getUsername().toLowerCase(java.util.Locale.ROOT).contains(q)
                    ||contact.getPhone().contains(state.contactsQuery))filtered.add(contact);
        }
        filtered.sort((first,second)->{
            if(first.isOnline()!=second.isOnline())return first.isOnline()?-1:1;
            return Long.compare(second.getLastSeen(),first.getLastSeen());
        });
        if(contactsPanel==null){
            contactsPanel=new NativeContactsPanel(getContext(),filtered,state.contactsQuery,state.background,
                    state.text,state.muted,state.accent,state.panelLight,contactsListener());
            addContentWithTransition(contactsPanel);
        }else contactsPanel.update(filtered,state.contactsQuery,state.background,state.text,state.muted,
                state.accent,state.panelLight,contactsListener());
    }

    private void openProfileEditor(){
        if(state==null)return;
        if(profileEditorPanel==null){
            profileEditorPanel=new NativeSettingsPanelView(getContext(),state.account,state.operationError,
                    state.privacyLastSeen,state.privacyPhone,state.privacyPhoto,state.privacyExtra,state.themeName,state.glass,
                    state.fontScale,state.accentName,state.bubbleRadius,state.wallpaperName,state.compactChats,
                    state.headerWallpaper,state.background,state.panel,state.text,state.muted,state.accent,
                    state.panelLight,settingsListener());
            profileEditorPanel.setEditorCloseAction(()->{
                NativeSettingsPanelView closing=profileEditorPanel;
                profileEditorPanel=null;
                if(closing==null)return;
                closing.animate().cancel();
                closing.animate().alpha(0f).translationX(dp(18)).setDuration(155L)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator())
                        .withLayer().withEndAction(()->{
                            if(closing.getParent()==contentHost)contentHost.removeView(closing);
                        }).start();
            });
        }
        profileEditorPanel.openAccountEditPage();
        if(profileEditorPanel.getParent()!=contentHost)addContentWithTransition(profileEditorPanel);
        profileEditorPanel.bringToFront();
    }

    private void updateProfileEditorPanel(){
        if(profileEditorPanel==null||state==null)return;
        profileEditorPanel.update(state.account,state.operationError,state.privacyLastSeen,state.privacyPhone,
                state.privacyPhoto,state.privacyExtra,state.themeName,state.glass,state.fontScale,state.accentName,state.bubbleRadius,
                state.wallpaperName,state.compactChats,state.headerWallpaper,state.background,state.panel,
                state.text,state.muted,state.accent,state.panelLight,settingsListener());
    }

    private void renderSettings(){
        if(settingsPanel==null){
            settingsPanel=new NativeSettingsPanelView(getContext(),state.account,state.operationError,
                    state.privacyLastSeen,state.privacyPhone,state.privacyPhoto,state.privacyExtra,state.themeName,state.glass,
                    state.fontScale,state.accentName,state.bubbleRadius,state.wallpaperName,state.compactChats,
                    state.headerWallpaper,state.background,state.panel,state.text,state.muted,state.accent,
                    state.panelLight,settingsListener());
            addContentWithTransition(settingsPanel);
        }else settingsPanel.update(state.account,state.operationError,state.privacyLastSeen,state.privacyPhone,
                state.privacyPhoto,state.privacyExtra,state.themeName,state.glass,state.fontScale,state.accentName,state.bubbleRadius,
                state.wallpaperName,state.compactChats,state.headerWallpaper,state.background,state.panel,
                state.text,state.muted,state.accent,state.panelLight,settingsListener());
    }

    private NativeStoryStripView.Listener storyStripListener(){
        return new NativeStoryStripView.Listener(){
            @Override public void onPostStory(){if(listener!=null)listener.onPostStory();}
            @Override public void onOpenStory(TgStory story){openStory(story);}
        };
    }
    private TgChatFolder folderModel(String title){
        if(title==null||state==null||state.folders==null)return null;
        for(TgChatFolder item:state.folders)
            if(item!=null&&title.equals(item.getTitle()))return item;
        return null;
    }

    private NativeChatListView.Listener chatListListener(){
        return new NativeChatListView.Listener(){
            @Override public void onOpen(TgChat chat){if(listener!=null)listener.onOpen(chat);}
            @Override public void onArchive(TgChat chat){if(listener!=null)listener.onArchive(chat);}
            @Override public void onDeleteChat(TgChat chat){if(listener!=null)listener.onDeleteChat(chat);}
            @Override public void onMoveChatToFolder(TgChat chat){if(listener!=null)listener.onMoveChatToFolder(chat);}
            @Override public void onTogglePinned(TgChat chat){if(listener!=null)listener.onTogglePinned(chat);}
            @Override public void onTogglePinned(TgChat chat,int folderId,boolean currentlyPinned){
                if(listener!=null)listener.onTogglePinned(chat,folderId,currentlyPinned);
            }
            @Override public void onToggleUnread(TgChat chat){if(listener!=null)listener.onToggleUnread(chat);}
            @Override public void onToggleMute(TgChat chat){if(listener!=null)listener.onToggleMute(chat);}
            @Override public void onPreview(TgChat chat){if(listener!=null)listener.onPreviewChat(chat);}
            @Override public void onRevealArchive(){revealArchivePreview();}
        };
    }
    private NativeContactsPanel.Listener contactsListener(){
        return new NativeContactsPanel.Listener(){
            @Override public void onQuery(String query){if(listener!=null)listener.onContactsQuery(query);}
            @Override public void onOpen(TgContact contact){if(listener!=null)listener.onOpenContact(contact);}
            @Override public void onInviteFriends(){if(listener!=null)listener.onInviteFriends();}
            @Override public void onOpenRecentCalls(){toolbarListener().onOpenCalls();}
        };
    }
    private NativeSettingsPanelView.Listener settingsListener(){
        return new NativeSettingsPanelView.Listener(){
            @Override public void onSaveMyProfile(String first,String last,String username,String bio){if(listener!=null)listener.onSaveMyProfile(first,last,username,bio);}
            @Override public void onPickProfilePhoto(){if(listener!=null)listener.onPickProfilePhoto();}
            @Override public void onDismissOperationError(){if(listener!=null)listener.onDismissOperationError();}
            @Override public void onPrivacyLastSeen(String value){if(listener!=null)listener.onPrivacyLastSeen(value);}
            @Override public void onPrivacyPhone(String value){if(listener!=null)listener.onPrivacyPhone(value);}
            @Override public void onPrivacyPhoto(String value){if(listener!=null)listener.onPrivacyPhoto(value);}
            @Override public void onPrivacyExtra(int type,String value){
                if(listener!=null)listener.onPrivacyExtra(type,value);
            }
            @Override public void onTheme(String value){if(listener!=null)listener.onTheme(value);}
            @Override public void onGlass(float value){if(listener!=null)listener.onGlass(value);}
            @Override public void onFontScale(float value){if(listener!=null)listener.onFontScale(value);}
            @Override public void onAccent(String value){if(listener!=null)listener.onAccent(value);}
            @Override public void onBubbleRadius(float value){if(listener!=null)listener.onBubbleRadius(value);}
            @Override public void onWallpaper(String value){if(listener!=null)listener.onWallpaper(value);}
            @Override public void onCompactChats(boolean value){if(listener!=null)listener.onCompactChats(value);}
            @Override public void onPickHeaderWallpaper(){if(listener!=null)listener.onPickHeaderWallpaper();}
            @Override public void onClearHeaderWallpaper(){if(listener!=null)listener.onClearHeaderWallpaper();}
            @Override public void onSelectCover(String preset){if(listener!=null)listener.onSelectCover(preset);}
        };
    }


    private void renderProfile(){
        // Request the collection once per signed-in account. The user ID can arrive
        // slightly after the account snapshot; do not consume the request before it exists.
        if(state.account!=null&&state.myUserId>0L
                &&myProfilePhotosRequestedForUserId!=state.myUserId){
            myProfilePhotosRequestedForUserId=state.myUserId;
            if(listener!=null)listener.onLoadMyProfilePhotos();
        }
        TgAccount account=state.account;
        String profileKey=state.background+"|"+state.panel+"|"+state.panelLight+"|"+state.text+"|"+state.muted
                +"|"+state.accent+"|"+(profileSection==0?state.stories.hashCode():0)
                +"|"+(profileSection==1?state.archivedStories.hashCode():0)+"|"+(account==null?"":account.getName())
                +"|"+(account==null?"":account.getUsername())
                +"|"+(account==null?"":account.getPhone())
                +"|"+(account==null?"":account.getBio())
                +"|"+(account==null?"":account.getAvatarPath())
                +"|"+(account==null?"":account.getPhotoPaths().toString())+"|"+(account==null?"":account.getBirthdate())
                +"|"+(account!=null&&account.isPremium())+"|"+(account!=null&&account.isVerified())+"|"+state.profileMusic+"|"+(account==null?"":account.getGifts().toString())+"|"+state.myUserId+"|"+state.myChatId+"|"+
                (profileSection>=4&&profileSection<PROFILE_SECTION_NAMES.length
                        ?String.valueOf(ownProfileMaterialCache.get(PROFILE_SECTION_NAMES[profileSection]))+
                        ownProfileMaterialLoading.contains(PROFILE_SECTION_NAMES[profileSection])+
                        ownProfileMaterialFailed.contains(PROFILE_SECTION_NAMES[profileSection])+
                        ownProfileMaterialCursors.get(PROFILE_SECTION_NAMES[profileSection]):"")+
                "|"+profileSection;
        if(profilePanel!=null&&profileKey.equals(profileRenderKey))return;
        if(profilePanel!=null&&contentHost.getChildCount()>0){
            View previousContent=contentHost.getChildAt(0);
            if(previousContent instanceof android.widget.ScrollView){
                android.widget.ScrollView previousScroll=(android.widget.ScrollView)previousContent;
                profileScrollY=previousScroll.getScrollY();
                View previousTabs=previousScroll.findViewWithTag("profile_section_tabs");
                if(previousTabs instanceof android.widget.HorizontalScrollView)
                    profileTabsScrollX=previousTabs.getScrollX();
            }
        }
        preserveProfileScrollOnRender=true;
        profileRenderKey=profileKey;
        contentHost.removeAllViews();

        profilePanel=new LinearLayout(getContext());
        profilePanel.setOrientation(LinearLayout.VERTICAL);
        profilePanel.setBackgroundColor(state.background);
        profilePanel.setClipToPadding(false);

        // Telegram-like profile cover: a full-width header, not a floating card.
        FrameLayout hero=new FrameLayout(getContext());
        GradientDrawable cover=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{state.panelLight,state.panel,state.background});
        hero.setBackground(cover);
        hero.addView(new ProfilePatternView(getContext(),state.panelLight,state.accent),
                new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,dp(250),Gravity.TOP));
        // Telegram-style round controls sit over the patterned cover.
        FrameLayout profileArchiveButton=new FrameLayout(getContext());
        NativeActionGlyphView archiveGlyph=new NativeActionGlyphView(getContext(),NativeActionGlyphView.ARCHIVE,state.text);
        profileArchiveButton.addView(archiveGlyph,new FrameLayout.LayoutParams(dp(24),dp(24),Gravity.CENTER));
        profileArchiveButton.setBackground(SpecialgramUi.ripple(getContext(),0x22FFFFFF,0x33404A55,40f));
        FrameLayout.LayoutParams archiveButtonParams=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.LEFT);
        archiveButtonParams.setMargins(dp(12),dp(46),0,0);
        hero.addView(profileArchiveButton,archiveButtonParams);
        profileArchiveButton.setContentDescription("Архив публикаций");
        // Switch to the archive without jumping the profile back to its section header.
        profileArchiveButton.setOnClickListener(v->selectProfileSection(1,false));
        FrameLayout profileMoreButton=new FrameLayout(getContext());
        NativeActionGlyphView qrGlyph=new NativeActionGlyphView(getContext(),NativeActionGlyphView.QR,state.text);
        profileMoreButton.addView(qrGlyph,new FrameLayout.LayoutParams(dp(25),dp(25),Gravity.CENTER));
        profileMoreButton.setBackground(SpecialgramUi.ripple(getContext(),0x22FFFFFF,0x33404A55,40f));
        FrameLayout.LayoutParams moreButtonParams=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.RIGHT);
        moreButtonParams.setMargins(0,dp(46),dp(12),0);
        hero.addView(profileMoreButton,moreButtonParams);
        profileMoreButton.setContentDescription("QR-код профиля");
        profileMoreButton.setOnClickListener(v->{
            String username=account==null?"":account.getUsername();
            long userId=state.myUserId;
            String address=!username.trim().isEmpty()?"https://t.me/"+username.trim().replaceFirst("^@",""):
                    userId>0L?"tg://user?id="+userId:"";
            NativeQrCodeDialog.show(getContext(),address,
                    username.trim().isEmpty()?"ID · "+userId:"@"+username.trim().replaceFirst("^@",""),
                    state.text,state.muted,state.accent,state.panel);
        });
        LinearLayout heroContent=new LinearLayout(getContext());
        heroContent.setOrientation(LinearLayout.VERTICAL);
        heroContent.setGravity(Gravity.CENTER_HORIZONTAL);
        heroContent.setPadding(dp(20),dp(78),dp(20),dp(14));
        FrameLayout.LayoutParams heroContentParams=new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT,Gravity.TOP);
        hero.addView(heroContent,heroContentParams);

        String name=account==null?"Мой аккаунт":account.getName();
        String ownerAvatarPath=account==null?"":account.getAvatarPath();
        boolean ownStory=false,ownStoryViewed=true;
        if(state.myChatId>0L)for(TgStory story:state.stories){
            if(story!=null&&story.getChatId()==state.myChatId){
                ownStory=true;
                if(!story.isViewed())ownStoryViewed=false;
            }
        }
        if(ownerProfileAvatar==null){
            ownerProfileAvatar=new NativeAvatarView(getContext(),ownerAvatarPath,first(name),
                    state.myChatId,100,false,ownStory,ownStory&&ownStoryViewed,state.panelLight);
        }else{
            ownerProfileAvatar.update(ownerAvatarPath,first(name),state.myChatId,100,
                    false,ownStory,ownStory&&ownStoryViewed,state.panelLight);
        }
        NativeAvatarView avatar=ownerProfileAvatar;
        if(avatar.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup)avatar.getParent()).removeView(avatar);
        Runnable openMyPhotos=()->{
            TgAccount current=NativeChatsScreenView.this.state.account;
            if(current==null)return;
            List<String> photos=new ArrayList<>();
            appendUniquePhotoPath(photos,current.getAvatarPath());
            for(String photo:current.getPhotoPaths())appendUniquePhotoPath(photos,photo);
            NativePhotoGalleryDialog.show(getContext(),photos,0,path->{
                if(listener!=null)listener.onSetMainProfilePhoto(path);
            });
        };
        bindPullDownPhotoGesture(avatar,openMyPhotos);
        LinearLayout.LayoutParams avatarParams=new LinearLayout.LayoutParams(dp(100),dp(100));
        heroContent.addView(avatar,avatarParams);

        TextView accountName=new TextView(getContext());
        accountName.setText(name+(account!=null&&account.isPremium()?" ✦":""));
        accountName.setTextColor(state.text);
        accountName.setTextSize(18);
        accountName.setGravity(Gravity.CENTER);
        accountName.setMaxLines(2);
        accountName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        accountName.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
        LinearLayout.LayoutParams nameParams=new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        nameParams.topMargin=dp(10);
        heroContent.addView(accountName,nameParams);

        TextView status=new TextView(getContext());
        status.setText("В сети");
        status.setTextColor(state.muted);
        status.setTextSize(14);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusParams=new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        statusParams.topMargin=dp(4);
        heroContent.addView(status,statusParams);

        LinearLayout actions=new LinearLayout(getContext());
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams actionsParams=new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,dp(60));
        actionsParams.topMargin=dp(20);
        heroContent.addView(actions,actionsParams);
        addProfileAction(actions,"▧","Выбрать фото",()->{if(listener!=null)listener.onPickProfilePhoto();});
        addProfileAction(actions,"✎","Изменить",this::openProfileEditor);
        addProfileAction(actions,"⚙","Настройки",()->{selectedTab=2;update(state,listener);});

        // One-line music capsule follows the three profile actions, as in Telegram.
        LinearLayout musicStatus=new LinearLayout(getContext());
        musicStatus.setOrientation(LinearLayout.HORIZONTAL);
        musicStatus.setGravity(Gravity.CENTER_VERTICAL);
        musicStatus.setPadding(dp(10),dp(2),dp(10),dp(2));
        GradientDrawable musicSurface=new GradientDrawable();
        musicSurface.setColor((state.panelLight&0x00FFFFFF)|0x55000000);
        musicSurface.setCornerRadius(dp(22));
        musicStatus.setBackground(musicSurface);
        TextView musicGlyph=new TextView(getContext());
        musicGlyph.setText("♫");musicGlyph.setTextColor(state.text);musicGlyph.setTextSize(17);
        musicStatus.addView(musicGlyph,new LinearLayout.LayoutParams(dp(20),dp(22)));
        TextView musicLine=new TextView(getContext());
        musicLine.setText(state.profileMusic.isEmpty()?"Музыка не добавлена":state.profileMusic);
        musicLine.setTextColor(state.text);musicLine.setTextSize(12);
        musicLine.setSingleLine(true);musicLine.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams musicLineParams=new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT);
        musicLineParams.leftMargin=dp(4);musicStatus.addView(musicLine,musicLineParams);
        LinearLayout.LayoutParams musicParams=new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,dp(22));
        musicParams.topMargin=dp(10);
        heroContent.addView(musicStatus,musicParams);

        profilePanel.addView(hero,new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));

        // Account details use Telegram-style labeled rows and a single neutral surface.
        LinearLayout info=new LinearLayout(getContext());
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(20),dp(8),dp(20),dp(8));
        GradientDrawable infoBg=new GradientDrawable();
        infoBg.setColor(state.panel);
        infoBg.setCornerRadius(dp(28));
        info.setBackground(infoBg);
        LinearLayout.LayoutParams infoParams=new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        infoParams.setMargins(dp(16),dp(16),dp(16),dp(12));
        profilePanel.addView(info,infoParams);

        String phone=account==null?"":formatProfilePhone(account.getPhone());
        String bio=account==null?"":account.getBio();
        String username=account==null?"":account.getUsername();
        List<String[]> infoRows=new ArrayList<>();
        if(!phone.isEmpty())infoRows.add(new String[]{phone,"Телефон"});
        if(!bio.trim().isEmpty())infoRows.add(new String[]{bio,"О себе"});
        if(!username.isEmpty())infoRows.add(new String[]{"@"+username,"Имя пользователя"});
        String birthday=account==null?"":formatProfileBirthday(account.getBirthdate());
        if(!birthday.isEmpty())infoRows.add(new String[]{birthday,"День рождения"});
        if(account!=null&&account.isVerified())infoRows.add(new String[]{"Подтверждённый аккаунт","Статус"});
        for(int i=0;i<infoRows.size();i++){
            String[] row=infoRows.get(i);
            addProfileInfoRow(info,row[0],row[1],i<infoRows.size()-1);
        }
        if(info.getChildCount()==0){
            TextView empty=new TextView(getContext());
            empty.setText("Добавьте информацию о себе");
            empty.setTextColor(state.muted);
            empty.setTextSize(14);
            empty.setPadding(0,dp(14),0,dp(14));
            info.addView(empty);
        }

        List<String> photos=new ArrayList<>();
        if(account!=null){
            appendUniquePhotoPath(photos,account.getAvatarPath());
            for(String photo:account.getPhotoPaths())appendUniquePhotoPath(photos,photo);
        }
        // Only real stories belonging to this account are displayed as publications
        // or in the profile archive. The global archive state also contains other chats.
        List<TgStory> ownStories=new ArrayList<>();
        List<TgStory> ownArchivedStories=new ArrayList<>();
        if(account!=null){
            for(TgStory story:state.stories){
                if(story==null)continue;
                boolean sameUser=state.myChatId>0L&&story.getChatId()==state.myChatId;
                // Display names are not unique; use them only before TDLib supplies
                // the current account chat ID, never as a second ownership condition.
                boolean sameName=state.myChatId<=0L&&account.getName()!=null
                        &&account.getName().trim().equalsIgnoreCase(
                        story.getOwnerName()==null?"":story.getOwnerName().trim());
                if((sameUser||sameName)&&story.isPostedToProfile())ownStories.add(story);
            }
            for(TgStory story:state.archivedStories){
                if(story==null)continue;
                boolean sameUser=state.myChatId>0L&&story.getChatId()==state.myChatId;
                boolean sameName=state.myChatId<=0L&&account.getName()!=null
                        &&account.getName().trim().equalsIgnoreCase(
                        story.getOwnerName()==null?"":story.getOwnerName().trim());
                if(sameUser||sameName)ownArchivedStories.add(story);
            }
        }

        android.widget.HorizontalScrollView tabsScroll=new android.widget.HorizontalScrollView(getContext());
        tabsScroll.setHorizontalScrollBarEnabled(false);
        tabsScroll.setFillViewport(false);
        tabsScroll.setTag("profile_section_tabs");
        LinearLayout tabs=new LinearLayout(getContext());
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        tabs.setPadding(dp(5),dp(4),dp(5),dp(4));
        GradientDrawable tabsBg=new GradientDrawable();tabsBg.setColor(state.panel);
        tabsBg.setCornerRadius(dp(32));tabsBg.setStroke(dp(1),0x1FFFFFFF);
        tabs.setBackground(tabsBg);
        String[] sectionNames=PROFILE_SECTION_NAMES;
        for(int i=0;i<sectionNames.length;i++){
            final int section=i;
            TextView tab=new TextView(getContext());
            tab.setText(sectionNames[i]);tab.setTextSize(14);
            tab.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
            tab.setGravity(Gravity.CENTER);
            tab.setSingleLine(true);
            tab.setPadding(dp(14),dp(8),dp(14),dp(8));
            tab.setTextColor(profileSection==i?state.accent:state.muted);
            if(profileSection==i){
                GradientDrawable selected=new GradientDrawable();
                selected.setColor((state.accent&0x00FFFFFF)|0x25200000);
                selected.setCornerRadius(dp(26));tab.setBackground(selected);
            }
            // The tab is already visible; preserve the user's exact scroll position
            // instead of forcing the profile back to the section-tab header.
            tab.setOnClickListener(v->{
                if(section>=4)requestOwnProfileMaterial(sectionNames[section],0L);
                selectProfileSection(section,false);
            });
            LinearLayout.LayoutParams tabParams=new LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT);
            tabParams.setMargins(dp(2),0,dp(2),0);tabs.addView(tab,tabParams);
        }
        tabsScroll.addView(tabs,new android.widget.HorizontalScrollView.LayoutParams(
                LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams tabsParams=new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        tabsParams.setMargins(dp(12),dp(16),dp(12),dp(12));
        profilePanel.addView(tabsScroll,tabsParams);

        if(profileSection==0||profileSection==1){
        LinearLayout albumTools=new LinearLayout(getContext());
        albumTools.setOrientation(LinearLayout.HORIZONTAL);
        albumTools.setGravity(Gravity.CENTER_VERTICAL);
        albumTools.setPadding(dp(16),dp(13),dp(16),dp(13));
        albumTools.setBackground(SpecialgramUi.ripple(getContext(),0x22FFFFFF,state.panel,18f));
        albumTools.setContentDescription("Управление альбомами историй");
        LinearLayout albumLabels=new LinearLayout(getContext());
        albumLabels.setOrientation(LinearLayout.VERTICAL);
        TextView albumTitle=new TextView(getContext());
        albumTitle.setText("Альбомы историй");
        albumTitle.setTextColor(state.text);albumTitle.setTextSize(15);
        albumTitle.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
        TextView albumSubtitle=new TextView(getContext());
        albumSubtitle.setText("Сохранённые истории в профиле");
        albumSubtitle.setTextColor(state.muted);albumSubtitle.setTextSize(12);
        albumLabels.addView(albumTitle);albumLabels.addView(albumSubtitle);
        albumTools.addView(albumLabels,new LinearLayout.LayoutParams(0,LayoutParams.WRAP_CONTENT,1f));
        TextView albumManage=new TextView(getContext());
        albumManage.setText("Управлять  ›");albumManage.setTextColor(state.accent);
        albumManage.setTextSize(14);
        albumTools.addView(albumManage);
        LinearLayout.LayoutParams albumToolsParams=new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        albumToolsParams.setMargins(dp(16),dp(2),dp(16),dp(10));
        profilePanel.addView(albumTools,albumToolsParams);
        albumTools.setOnClickListener(v->{
            if(listener!=null)listener.onManageStoryAlbums(null);
        });
        }

        if(profileSection==0){
            if(ownStories.isEmpty()){
                TextView emptyStories=new TextView(getContext());
                emptyStories.setText("Пока нет публикаций");
                emptyStories.setTextColor(state.muted);emptyStories.setTextSize(14);
                emptyStories.setPadding(dp(20),dp(18),dp(20),dp(24));
                profilePanel.addView(emptyStories);
            }else addProfileStoryGrid(ownStories);
        }else if(profileSection==1){
            if(ownArchivedStories.isEmpty()){
                TextView archiveHint=new TextView(getContext());
                archiveHint.setText("Архив публикаций пуст");
                archiveHint.setTextColor(state.muted);archiveHint.setTextSize(14);
                archiveHint.setPadding(dp(20),dp(18),dp(20),dp(24));
                profilePanel.addView(archiveHint);
            }else addProfileStoryGrid(ownArchivedStories);
        }else if(profileSection==2){
            List<String> gifts=account==null?Collections.emptyList():account.getGifts();
            if(gifts.isEmpty()){
                TextView emptyGifts=new TextView(getContext());
                emptyGifts.setText("Подарков пока нет");
                emptyGifts.setTextColor(state.muted);emptyGifts.setTextSize(14);
                emptyGifts.setPadding(dp(20),dp(18),dp(20),dp(24));
                profilePanel.addView(emptyGifts);
            }else{
                android.widget.GridLayout giftGrid=new android.widget.GridLayout(getContext());
                giftGrid.setColumnCount(3);
                giftGrid.setPadding(dp(10),dp(4),dp(10),dp(12));
                int giftWidth=(getResources().getDisplayMetrics().widthPixels-dp(20))/3;
                for(String gift:gifts){
                    String value=gift==null?"🎁":gift;
                    int lineBreak=value.indexOf("\n");
                    String heading=lineBreak>=0?value.substring(0,lineBreak):value;
                    String note=lineBreak>=0?value.substring(lineBreak+1).trim():"";
                    int split=heading.indexOf("  ");
                    String emoji=split>0?heading.substring(0,split).trim():"🎁";
                    String date=split>0?heading.substring(split).trim():"";
                    LinearLayout giftTile=new LinearLayout(getContext());
                    giftTile.setOrientation(LinearLayout.VERTICAL);
                    giftTile.setGravity(Gravity.CENTER);
                    giftTile.setPadding(dp(6),dp(12),dp(6),dp(10));
                    GradientDrawable giftBg=new GradientDrawable();
                    giftBg.setColor(state.panel);giftBg.setCornerRadius(dp(14));
                    giftTile.setBackground(giftBg);
                    TextView giftIcon=new TextView(getContext());
                    giftIcon.setText(emoji);giftIcon.setTextSize(30);
                    giftIcon.setGravity(Gravity.CENTER);
                    giftTile.addView(giftIcon,new LinearLayout.LayoutParams(
                            LayoutParams.MATCH_PARENT,dp(48)));
                    TextView giftDate=new TextView(getContext());
                    giftDate.setText(date);giftDate.setTextColor(state.muted);
                    giftDate.setTextSize(10);giftDate.setGravity(Gravity.CENTER);
                    giftDate.setSingleLine(true);
                    giftTile.addView(giftDate,new LinearLayout.LayoutParams(
                            LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
                    if(!note.isEmpty()){
                        TextView giftNote=new TextView(getContext());
                        giftNote.setText(note);giftNote.setTextColor(state.text);
                        giftNote.setTextSize(11);giftNote.setGravity(Gravity.CENTER);
                        giftNote.setMaxLines(2);
                        giftNote.setEllipsize(android.text.TextUtils.TruncateAt.END);
                        LinearLayout.LayoutParams noteParams=new LinearLayout.LayoutParams(
                                LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
                        noteParams.topMargin=dp(4);giftTile.addView(giftNote,noteParams);
                    }
                    android.widget.GridLayout.LayoutParams giftParams=
                            new android.widget.GridLayout.LayoutParams();
                    giftParams.width=giftWidth-dp(8);giftParams.height=dp(116);
                    giftParams.setMargins(dp(4),dp(4),dp(4),dp(4));
                    giftGrid.addView(giftTile,giftParams);
                }
                profilePanel.addView(giftGrid,new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
            }
        }else if(profileSection==3){
            // Keep the owner photo collection reachable from the profile's own tab strip.
            if(photos.isEmpty()){
                TextView emptyPhotos=new TextView(getContext());
                emptyPhotos.setText("Фотографии профиля пока не добавлены");
                emptyPhotos.setTextColor(state.muted);emptyPhotos.setTextSize(14);
                emptyPhotos.setPadding(dp(20),dp(18),dp(20),dp(24));
                profilePanel.addView(emptyPhotos);
            }else addProfilePhotoGrid(photos);
        }else if(profileSection>=4&&profileSection<PROFILE_SECTION_NAMES.length){
            renderProfileMaterialSection(PROFILE_SECTION_NAMES[profileSection]);
        }

        android.widget.ScrollView profileScroll=new android.widget.ScrollView(getContext());
        profileScroll.setFillViewport(false);
        profileScroll.setClipToPadding(false);
        profileScroll.setPadding(0,0,0,dp(90)+bottomSystemInset);
        profileScroll.addView(profilePanel,new android.widget.ScrollView.LayoutParams(
                LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        // Profile content is ready synchronously; do not fade the whole page from
        // transparent, which looks like the avatar/header blinking on every entry.
        profileScroll.setAlpha(1f);
        profileScroll.setTranslationY(0f);
        contentHost.addView(profileScroll,new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
        final int restoreScrollY=profileScrollY;
        final int restoreTabsScrollX=profileTabsScrollX;
        profileScroll.post(()->{
            profileScroll.scrollTo(0,restoreScrollY);
            View restoredTabs=profileScroll.findViewWithTag("profile_section_tabs");
            if(restoredTabs instanceof android.widget.HorizontalScrollView)
                restoredTabs.scrollTo(restoreTabsScrollX,0);
        });
    }

    private void selectProfileSection(int section){selectProfileSection(section,false);}

    private void selectProfileSection(int section,boolean revealSection){
        if(profilePanel!=null&&contentHost.getChildCount()>0){
            View current=contentHost.getChildAt(0);
            if(current instanceof android.widget.ScrollView)
                profileScrollY=((android.widget.ScrollView)current).getScrollY();
        }
        profileSection=Math.max(0,Math.min(PROFILE_SECTION_NAMES.length-1,section));
        preserveProfileScrollOnRender=true;
        profileRenderKey="";
        renderProfile();
        if(revealSection){
            View current=contentHost.getChildAt(0);
            if(current instanceof android.widget.ScrollView){
                android.widget.ScrollView scroll=(android.widget.ScrollView)current;
                scroll.post(()->{
                    View tabs=scroll.findViewWithTag("profile_section_tabs");
                    if(tabs!=null)scroll.smoothScrollTo(0,tabs.getTop());
                });
            }
        }
    }

    private void requestOwnProfileMaterial(String tab,long fromMessageId){
        if(tab==null||tab.trim().isEmpty()||listener==null)return;
        if(fromMessageId<=0L&&ownProfileMaterialCache.containsKey(tab)
                &&!ownProfileMaterialFailed.contains(tab))return;
        if(ownProfileMaterialLoading.contains(tab))return;
        long token=++ownProfileMaterialRequestId;
        ownProfileMaterialTokens.put(tab,token);
        ownProfileMaterialLoading.add(tab);
        ownProfileMaterialFailed.remove(tab);
        profileRenderKey="";
        if(selectedTab==3&&profileSection>=4
                &&profileSection<PROFILE_SECTION_NAMES.length
                &&PROFILE_SECTION_NAMES[profileSection].equals(tab))renderProfile();
        listener.onLoadMyProfileSection(tab,fromMessageId,(values,nextFromMessageId)->{
            Long activeToken=ownProfileMaterialTokens.get(tab);
            if(activeToken==null||activeToken!=token)return;
            ownProfileMaterialLoading.remove(tab);
            if(values==null){
                ownProfileMaterialFailed.add(tab);
            }else{
                ownProfileMaterialFailed.remove(tab);
                List<TgMessage> merged=new ArrayList<>();
                if(fromMessageId>0L)merged.addAll(ownProfileMaterialCache.getOrDefault(tab,Collections.emptyList()));
                merged.addAll(values);
                Map<Long,TgMessage> unique=new java.util.LinkedHashMap<>();
                for(TgMessage message:merged)if(message!=null)unique.putIfAbsent(message.getId(),message);
                ownProfileMaterialCache.put(tab,new ArrayList<>(unique.values()));
                ownProfileMaterialCursors.put(tab,nextFromMessageId);
            }
            if(selectedTab==3&&profileSection>=4
                    &&profileSection<PROFILE_SECTION_NAMES.length
                    &&PROFILE_SECTION_NAMES[profileSection].equals(tab)){
                profileRenderKey="";
                renderProfile();
            }
        });
    }

    private void renderProfileMaterialSection(String tab){
        List<TgMessage> messages=ownProfileMaterialCache.getOrDefault(tab,Collections.emptyList());
        if(ownProfileMaterialLoading.contains(tab)&&messages.isEmpty()){
            addProfileMaterialHint("Загружаем материалы…");
            return;
        }
        if(ownProfileMaterialFailed.contains(tab)){
            addProfileMaterialHint(messages.isEmpty()
                    ?"Не удалось загрузить раздел":"Не удалось загрузить остальные материалы");
            TextView retry=new TextView(getContext());
            retry.setText("Повторить");retry.setTextColor(state.accent);retry.setTextSize(14);
            retry.setGravity(Gravity.CENTER);retry.setPadding(dp(18),dp(12),dp(18),dp(12));
            retry.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,state.panel,14f));
            profilePanel.addView(retry,new LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
            retry.setOnClickListener(v->requestOwnProfileMaterial(tab,0L));
            if(messages.isEmpty())return;
        }else if(ownProfileMaterialLoading.contains(tab)){
            addProfileMaterialHint("Загружаем ещё…");
        }
        if(messages.isEmpty()){
            addProfileMaterialHint(emptyProfileMaterialLabel(tab));
        }else{
            LinearLayout rows=new LinearLayout(getContext());
            rows.setOrientation(LinearLayout.VERTICAL);
            rows.setPadding(dp(10),dp(2),dp(10),dp(8));
            for(TgMessage message:messages){
                if(message==null)continue;
                String kind=message.getMediaKind()==null?"":message.getMediaKind();
                String path=!emptyProfileString(message.getPhotoPath())?message.getPhotoPath():
                        !emptyProfileString(message.getMediaPath())?message.getMediaPath():message.getVideoPath();
                boolean local=path!=null&&!path.trim().isEmpty()&&new File(path).isFile();
                String preview=!emptyProfileString(message.getMediaName())?message.getMediaName():
                        !emptyProfileString(message.getText())?message.getText():profileMaterialKindLabel(kind);
                LinearLayout item=new LinearLayout(getContext());
                item.setGravity(Gravity.CENTER_VERTICAL);
                item.setPadding(dp(8),dp(8),dp(8),dp(8));
                item.setMinimumHeight(dp(68));
                item.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,12f));
                String photoPath=kind.toLowerCase(java.util.Locale.ROOT).contains("photo")?path:"";
                if(local&&!emptyProfileString(photoPath)){
                    ImageView thumb=new ImageView(getContext());
                    thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    thumb.setTag(photoPath);
                    GradientDrawable placeholder=new GradientDrawable();
                    placeholder.setColor(state.panelLight);placeholder.setCornerRadius(dp(10));
                    thumb.setBackground(placeholder);
                    item.addView(thumb,new LinearLayout.LayoutParams(dp(54),dp(54)));
                    loadProfileMaterialThumbnail(thumb,photoPath);
                }else{
                    TextView glyph=new TextView(getContext());
                    glyph.setText(profileMaterialGlyph(kind));glyph.setTextColor(state.accent);
                    glyph.setTextSize(18);glyph.setGravity(Gravity.CENTER);
                    glyph.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,state.panel,10f));
                    item.addView(glyph,new LinearLayout.LayoutParams(dp(54),dp(54)));
                }
                TextView title=new TextView(getContext());
                title.setText(preview);title.setTextColor(state.text);title.setTextSize(14);
                title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams titleParams=new LinearLayout.LayoutParams(0,
                        LayoutParams.WRAP_CONTENT,1f);
                titleParams.leftMargin=dp(12);item.addView(title,titleParams);
                if("Сохранённое".equals(tab)){
                    item.setOnClickListener(v->{if(listener!=null)listener.onSavedMessages();});
                }else if("Ссылки".equals(tab)){
                    String url=extractProfileMaterialUrl(message.getText());
                    if(!url.isEmpty())item.setOnClickListener(v->{
                        if(listener!=null)listener.onOpenMyProfileLink(url);
                    });
                }else if(!emptyProfileString(kind)&&!"text".equalsIgnoreCase(kind)
                        &&!"none".equalsIgnoreCase(kind)){
                    if(!local){
                        TextView download=new TextView(getContext());
                        download.setText("↓");download.setTextColor(state.accent);download.setTextSize(20);
                        download.setGravity(Gravity.CENTER);
                        item.addView(download,new LinearLayout.LayoutParams(dp(36),dp(44)));
                    }
                    item.setOnClickListener(v->{
                        // The file may finish downloading after this row was rendered.
                        // Re-check the actual path at tap time instead of using stale UI state.
                        if(path!=null&&new File(path).isFile()){
                            if(listener!=null)listener.onOpenMyProfileMedia(message);
                        }else if(listener!=null){
                            listener.onDownloadMyProfileMedia(message);
                        }
                    });
                }
                rows.addView(item,new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
            }
            profilePanel.addView(rows,new LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        }
        long next=ownProfileMaterialCursors.getOrDefault(tab,0L);
        if(next>0L){
            TextView more=new TextView(getContext());
            more.setText("Загрузить ещё");more.setTextColor(state.accent);more.setTextSize(14);
            more.setGravity(Gravity.CENTER);more.setPadding(dp(18),dp(14),dp(18),dp(14));
            more.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,state.panel,14f));
            profilePanel.addView(more,new LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
            more.setOnClickListener(v->requestOwnProfileMaterial(tab,next));
        }
    }

    private void addProfileMaterialHint(String value){
        TextView hint=new TextView(getContext());
        hint.setText(value);hint.setTextColor(state.muted);hint.setTextSize(14);
        hint.setPadding(dp(20),dp(18),dp(20),dp(24));
        profilePanel.addView(hint);
    }

    private String emptyProfileMaterialLabel(String tab){
        switch(tab){
            case "Медиа":return "Фото и видео пока не добавлены";
            case "Файлы":return "Файлов пока нет";
            case "Ссылки":return "Ссылок пока нет";
            case "Сохранённое":return "Сохранённых сообщений пока нет";
            case "Музыка":return "Музыки пока нет";
            case "Голосовые":return "Голосовых сообщений пока нет";
            case "Видеокружки":return "Видеосообщений пока нет";
            case "GIF":return "GIF пока нет";
            default:return "Закреплённых сообщений пока нет";
        }
    }

    private String profileMaterialKindLabel(String kind){
        String value=kind==null?"":kind.toLowerCase(java.util.Locale.ROOT);
        if(value.contains("photo"))return "Фото";
        if(value.contains("video"))return "Видео";
        if(value.contains("voice"))return "Голосовое сообщение";
        if(value.contains("document")||value.contains("file"))return "Файл";
        if(value.contains("animation")||value.contains("gif"))return "GIF";
        if(value.contains("audio"))return "Аудио";
        return "Материал";
    }

    private String profileMaterialGlyph(String kind){
        String value=kind==null?"":kind.toLowerCase(java.util.Locale.ROOT);
        if(value.contains("photo"))return "▧";
        if(value.contains("video"))return "▶";
        if(value.contains("voice"))return "◖";
        if(value.contains("animation")||value.contains("gif"))return "GIF";
        if(value.contains("audio"))return "♫";
        if(value.contains("document")||value.contains("file"))return "▤";
        return "•";
    }

    private void loadProfileMaterialThumbnail(ImageView target,String path){
        int size=Math.max(1,dp(120));
        PROFILE_PHOTO_LOADER.execute(()->{
            android.graphics.Bitmap decoded=null;
            try{
                android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();
                bounds.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeFile(path,bounds);
                if(bounds.outWidth>0&&bounds.outHeight>0){
                    android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();
                    int source=Math.max(1,Math.min(bounds.outWidth,bounds.outHeight));
                    options.inSampleSize=Math.max(1,source/size);
                    decoded=android.graphics.BitmapFactory.decodeFile(path,options);
                }
            }catch(RuntimeException ignored){}
            final android.graphics.Bitmap result=decoded;
            target.post(()->{
                if(result!=null&&!result.isRecycled()&&path.equals(target.getTag())
                        &&target.getParent()!=null)target.setImageBitmap(result);
                else if(result!=null&&!result.isRecycled())result.recycle();
            });
        });
    }

    private String extractProfileMaterialUrl(String value){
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
            return uri.getHost()==null?"":uri.toString();
        }catch(RuntimeException ignored){return "";}
    }

    private boolean emptyProfileString(String value){
        return value==null||value.trim().isEmpty();
    }

    private void appendUniquePhotoPath(List<String> destination,String path){
        if(destination==null||path==null||path.trim().isEmpty())return;
        try{
            String canonical=new File(path).getCanonicalPath();
            for(String existing:destination){
                if(existing==null)continue;
                if(canonical.equals(new File(existing).getCanonicalPath()))return;
            }
        }catch(Exception ignored){
            if(destination.contains(path))return;
        }
        destination.add(path);
    }

    private void addProfileStoryGrid(List<TgStory> stories){
        android.widget.GridLayout grid=new android.widget.GridLayout(getContext());
        grid.setColumnCount(3);
        grid.setPadding(dp(2),0,dp(2),dp(12));
        int size=getResources().getDisplayMetrics().widthPixels/3-dp(2);
        for(int i=0;i<stories.size();i++){
            TgStory story=stories.get(i);
            ImageView tile=new ImageView(getContext());
            tile.setScaleType(ImageView.ScaleType.CENTER_CROP);
            String storyPath=story.getPath()==null?"":story.getPath();
            tile.setTag(storyPath);
            GradientDrawable bg=new GradientDrawable();bg.setColor(state.panelLight);
            bg.setCornerRadius(dp(2));tile.setBackground(bg);tile.setClipToOutline(true);
            android.widget.GridLayout.LayoutParams params=new android.widget.GridLayout.LayoutParams();
            params.width=size;params.height=size;params.setMargins(dp(1),dp(1),dp(1),dp(1));
            grid.addView(tile,params);
            if(!storyPath.trim().isEmpty()){
                int targetSize=Math.max(1,dp(180));
                PROFILE_PHOTO_LOADER.execute(()->{
                    android.graphics.Bitmap decoded=null;
                    try{
                        android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();
                        bounds.inJustDecodeBounds=true;
                        android.graphics.BitmapFactory.decodeFile(storyPath,bounds);
                        if(bounds.outWidth>0&&bounds.outHeight>0){
                            int source=Math.max(1,Math.min(bounds.outWidth,bounds.outHeight));
                            android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();
                            options.inSampleSize=Math.max(1,source/targetSize);
                            decoded=android.graphics.BitmapFactory.decodeFile(storyPath,options);
                        }
                    }catch(RuntimeException ignored){}
                    final android.graphics.Bitmap result=decoded;
                    tile.post(()->{
                        if(result!=null&&!result.isRecycled()&&storyPath.equals(tile.getTag())
                                &&tile.getParent()!=null)tile.setImageBitmap(result);
                        else if(result!=null&&!result.isRecycled())result.recycle();
                    });
                });
            }
            tile.setOnClickListener(v->openStory(story));
        }
        profilePanel.addView(grid,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
    }

    // compile-only validation trigger: only completed local photo files enter the owner gallery.
    // compile-only validation trigger: profile thumbnails decode outside the main thread.
    private void addProfilePhotoGrid(List<String> photos){
        List<String> available=new ArrayList<>();
        if(photos!=null)for(String path:photos){
            if(path==null||path.trim().isEmpty()||!new File(path).isFile())continue;
            appendUniquePhotoPath(available,path);
        }
        if(available.isEmpty()){
            TextView empty=new TextView(getContext());
            empty.setText("Фотографии профиля пока не добавлены");
            empty.setTextColor(state.muted);empty.setTextSize(13);
            empty.setPadding(dp(18),dp(16),dp(18),dp(22));
            profilePanel.addView(empty);
            return;
        }
        android.widget.GridLayout grid=new android.widget.GridLayout(getContext());
        grid.setColumnCount(3);grid.setPadding(dp(2),0,dp(2),dp(12));
        int size=getResources().getDisplayMetrics().widthPixels/3-dp(2);
        for(int i=0;i<available.size();i++){
            final int index=i;
            String path=available.get(i);
            ImageView tile=new ImageView(getContext());tile.setScaleType(ImageView.ScaleType.CENTER_CROP);
            tile.setTag(path);
            GradientDrawable bg=new GradientDrawable();bg.setColor(state.panelLight);
            bg.setCornerRadius(dp(2));tile.setBackground(bg);tile.setClipToOutline(true);
            android.widget.GridLayout.LayoutParams params=new android.widget.GridLayout.LayoutParams();
            params.width=size;params.height=size;params.setMargins(dp(1),dp(1),dp(1),dp(1));
            grid.addView(tile,params);
            int targetSize=Math.max(1,dp(180));
            PROFILE_PHOTO_LOADER.execute(()->{
                android.graphics.Bitmap bitmap=null;
                try{
                    android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();
                    bounds.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeFile(path,bounds);
                    android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();
                    int source=Math.max(1,Math.min(bounds.outWidth,bounds.outHeight));
                    options.inSampleSize=Math.max(1,source/targetSize);
                    bitmap=android.graphics.BitmapFactory.decodeFile(path,options);
                }catch(RuntimeException ignored){}
                final android.graphics.Bitmap decoded=bitmap;
                tile.post(()->{
                    if(decoded!=null&&!decoded.isRecycled()&&path.equals(tile.getTag())
                            &&tile.getParent()!=null)tile.setImageBitmap(decoded);
                    else if(decoded!=null&&!decoded.isRecycled())decoded.recycle();
                });
            });
            tile.setOnClickListener(v->NativePhotoGalleryDialog.show(getContext(),available,index,pathToMakeMain->{
                if(listener!=null)listener.onSetMainProfilePhoto(pathToMakeMain);
            }));
        }
        profilePanel.addView(grid,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
    }

    private final class ProfilePatternView extends View {
        private final int light,accent;
        private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        ProfilePatternView(Context context,int light,int accent){super(context);this.light=light;this.accent=accent;}
        @Override protected void onDraw(android.graphics.Canvas canvas){
            super.onDraw(canvas);
            float w=getWidth(),h=getHeight();
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor((accent&0x00FFFFFF)|0x18000000);
            canvas.drawCircle(w*.82f,h*.12f,dp(54),paint);
            canvas.drawCircle(w*.18f,h*.78f,dp(38),paint);
            int[][] positions={{18,30},{82,52},{48,96},{16,150},{72,178},{30,222},{88,236},{56,18},{8,92},{94,128}};
            for(int i=0;i<positions.length;i++){
                float x=w*positions[i][0]/100f;
                float y=dp(positions[i][1]);
                if(y>h-dp(8))continue;
                drawSpider(canvas,x,y,dp(i%3==0?13:10),i%2==0?0x2A:0x1D);
            }
        }
        private void drawSpider(android.graphics.Canvas canvas,float cx,float cy,float s,int alpha){
            int color=(light&0x00FFFFFF)|(alpha<<24);
            paint.setColor(color);paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            for(int side=-1;side<=1;side+=2){
                for(int leg=0;leg<4;leg++){
                    float y=cy+(leg-1.5f)*s*.30f;
                    float startX=cx+side*s*.18f;
                    float bendX=cx+side*s*(.62f+(leg%2)*.12f);
                    float endX=cx+side*s*(.88f+(leg%2)*.12f);
                    float bendY=y+(leg<2?-1:1)*s*.34f;
                    float endY=y+(leg<2?-1:1)*s*(.76f+(leg%2)*.08f);
                    android.graphics.Path legPath=new android.graphics.Path();
                    legPath.moveTo(startX,y);legPath.lineTo(bendX,bendY);legPath.lineTo(endX,endY);
                    canvas.drawPath(legPath,paint);
                }
            }
            paint.setStyle(android.graphics.Paint.Style.FILL);
            canvas.drawOval(cx-s*.22f,cy-s*.40f,cx+s*.22f,cy+s*.12f,paint);
            canvas.drawCircle(cx,cy+s*.28f,s*.24f,paint);
        }
    }

    private void bindPullDownPhotoGesture(View target,Runnable openPhotos){
        target.setContentDescription("Открыть фотографии профиля. Нажмите или потяните вниз, чтобы открыть первое фото");
        target.setFocusable(true);
        target.setClickable(true);
        target.setOnClickListener(v->{if(openPhotos!=null)openPhotos.run();});
        target.setOnTouchListener(new View.OnTouchListener(){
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
                        if(pulling)view.setTranslationY(Math.min(dp(30),Math.max(0f,dy*.28f)));
                        return true;
                    }
                    case android.view.MotionEvent.ACTION_UP:{
                        float dx=event.getX()-downX,dy=event.getY()-downY;
                        boolean open=pulling&&dy>=dp(28)&&dy>Math.abs(dx);
                        view.animate().translationY(0f).setDuration(150L).start();
                        pulling=false;
                        if(open){if(openPhotos!=null)openPhotos.run();}
                        else if(Math.abs(dx)<dp(12)&&Math.abs(dy)<dp(12))view.performClick();
                        return true;
                    }
                    case android.view.MotionEvent.ACTION_CANCEL:
                        pulling=false;view.animate().translationY(0f).setDuration(150L).start();
                        return true;
                    default:return true;
                }
            }
        });
    }

    private void addProfileAction(LinearLayout parent,String glyph,String title,Runnable action){
        LinearLayout item=new LinearLayout(getContext());
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setBackground(SpecialgramUi.ripple(getContext(),0x22FFFFFF,state.panelLight,20f));
        TextView icon=new TextView(getContext());
        icon.setText(glyph);icon.setTextColor(state.text);icon.setTextSize(27);
        icon.setGravity(Gravity.CENTER);
        item.addView(icon,new LinearLayout.LayoutParams(-1,dp(36)));
        TextView label=new TextView(getContext());
        label.setText(title);label.setTextColor(state.text);label.setTextSize(12);
        label.setGravity(Gravity.CENTER);
        item.addView(label,new LinearLayout.LayoutParams(-1,dp(22)));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-1,1f);
        params.setMargins(dp(4),0,dp(4),0);
        parent.addView(item,params);
        item.setFocusable(true);item.setClickable(true);
        item.setOnClickListener(v->{SpecialgramAnimations.animateTabSelection(item);action.run();});
    }

    private String formatProfilePhone(String value){
        if(value==null||value.trim().isEmpty())return "";
        String raw=value.trim();
        String digits=raw.replaceAll("[^0-9]","");
        if(digits.length()==11&&(digits.startsWith("7")||digits.startsWith("8"))){
            if(digits.startsWith("8"))digits="7"+digits.substring(1);
            return "+7 ("+digits.substring(1,4)+") "+digits.substring(4,7)+"-"
                    +digits.substring(7,9)+"-"+digits.substring(9,11);
        }
        if(digits.length()==10){
            return "+7 ("+digits.substring(0,3)+") "+digits.substring(3,6)+"-"
                    +digits.substring(6,8)+"-"+digits.substring(8,10);
        }
        return raw.startsWith("+")?raw:(digits.isEmpty()?raw:"+"+digits);
    }

    private String formatProfileBirthday(String value){
        if(value==null||value.trim().isEmpty())return "";
        try{
            String[] parts=value.split("-");
            if(parts.length!=3)return "";
            int year=parts[0].equals("--")?0:Integer.parseInt(parts[0]);
            int month=Integer.parseInt(parts[1]);
            int day=Integer.parseInt(parts[2]);
            java.util.Calendar date=java.util.Calendar.getInstance();
            date.clear();date.set(year>0?year:2000,month-1,day);
            java.text.SimpleDateFormat format=new java.text.SimpleDateFormat(
                    year>0?"dd MMM yyyy":"dd MMM",new java.util.Locale("ru"));
            String result=format.format(date.getTime());
            if(year<=0)return result;
            java.util.Calendar today=java.util.Calendar.getInstance();
            int age=today.get(java.util.Calendar.YEAR)-year;
            if(today.get(java.util.Calendar.MONTH)<month-1
                    ||(today.get(java.util.Calendar.MONTH)==month-1
                    &&today.get(java.util.Calendar.DAY_OF_MONTH)<day))age--;
            if(age<0)return result;
            int mod100=age%100,mod10=age%10;
            String years=(mod100>=11&&mod100<=14)?"лет":mod10==1?"год":
                    (mod10>=2&&mod10<=4)?"года":"лет";
            return result+" ("+age+" "+years+")";
        }catch(Exception ignored){return "";}
    }

    private void addProfileInfoRow(LinearLayout parent,String value,String caption,boolean divider){
        LinearLayout row=new LinearLayout(getContext());
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0,dp(13),0,dp(13));
        TextView primary=new TextView(getContext());
        primary.setText(value);primary.setTextColor(state.text);primary.setTextSize(17);
        primary.setMaxLines(3);primary.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(primary,new LinearLayout.LayoutParams(-1,-2));
        TextView secondary=new TextView(getContext());
        secondary.setText(caption);secondary.setTextColor(state.muted);secondary.setTextSize(13);
        LinearLayout.LayoutParams secondaryParams=new LinearLayout.LayoutParams(-1,-2);
        secondaryParams.topMargin=dp(5);row.addView(secondary,secondaryParams);
        parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
        if(divider){
            View line=new View(getContext());line.setBackgroundColor((state.muted&0x00FFFFFF)|0x26000000);
            parent.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
        }
    }


    private void showCreateGroupDialog(){
        NativeCreateGroupDialog.show(getContext(),state.contacts,state.panel,state.panelLight,
                state.text,state.muted,state.accent,
                (title,userIds)->{
                    if(listener!=null)listener.onCreateGroup(title,userIds);
                });
    }

    private void renderCalls(){
        if(callsPanel!=null)return;
        callsPanel=new LinearLayout(getContext());callsPanel.setOrientation(LinearLayout.VERTICAL);
        callsPanel.setGravity(Gravity.CENTER);callsPanel.setPadding(dp(28),dp(24),dp(28),dp(24));
        TextView back=new TextView(getContext());
        back.setText("‹  Назад");back.setTextColor(state.text);back.setTextSize(15);
        back.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding(dp(4),0,0,0);
        back.setContentDescription("Вернуться к предыдущему экрану");
        back.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,12f));
        LinearLayout.LayoutParams backParams=new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,dp(48));
        callsPanel.addView(back,backParams);
        back.setOnClickListener(v->{closeCallsScreen();update(state,listener);});
        FrameLayout iconFrame=new FrameLayout(getContext());
        GradientDrawable iconBackground=new GradientDrawable();iconBackground.setShape(GradientDrawable.OVAL);
        iconBackground.setColor(state.panelLight);iconFrame.setBackground(iconBackground);
        NativeActionGlyphView icon=new NativeActionGlyphView(getContext(),
                NativeActionGlyphView.PHONE,state.accent);
        iconFrame.addView(icon,new FrameLayout.LayoutParams(dp(88),dp(88),Gravity.CENTER));
        callsPanel.addView(iconFrame,new LinearLayout.LayoutParams(dp(88),dp(88)));
        TextView title=new TextView(getContext());title.setText("Звонки");
        title.setTextColor(state.text);title.setTextSize(20);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));
        LinearLayout.LayoutParams titleParams=new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT);
        titleParams.topMargin=dp(18);callsPanel.addView(title,titleParams);
        TextView message=new TextView(getContext());
        message.setText("Здесь появятся входящие, исходящие и пропущенные звонки.");
        message.setTextColor(state.muted);message.setTextSize(14);message.setGravity(Gravity.CENTER);
        message.setMaxWidth(dp(280));
        LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        mp.topMargin=dp(8);callsPanel.addView(message,mp);
        TextView findContact=new TextView(getContext());
        findContact.setText("Найти собеседника");
        findContact.setTextColor(Color.WHITE);findContact.setTextSize(14);
        findContact.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
        findContact.setGravity(Gravity.CENTER);
        findContact.setPadding(dp(20),dp(12),dp(20),dp(12));
        GradientDrawable actionBg=new GradientDrawable();actionBg.setColor(state.accent);
        actionBg.setCornerRadius(dp(24));findContact.setBackground(actionBg);
        findContact.setFocusable(true);findContact.setClickable(true);
        findContact.setContentDescription("Открыть контакты, чтобы начать звонок");
        LinearLayout.LayoutParams actionParams=new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT);
        actionParams.topMargin=dp(20);callsPanel.addView(findContact,actionParams);
        findContact.setOnClickListener(v->selectTab(1));
        addContentWithTransition(callsPanel);
    }

    private int tabFromNavX(float x){
        int width=Math.max(1,bottomNavigation.getWidth()-bottomNavigation.getPaddingLeft()-bottomNavigation.getPaddingRight());
        float contentX=x-bottomNavigation.getPaddingLeft();
        return Math.max(0,Math.min(3,(int)(contentX/width*4f)));
    }

    private void selectTab(int tab){
        if(tab<0||tab>3)return;
        boolean wasInCalls=callsScreen;
        closeCallsScreen();
        if(selectedTab==tab){
            if(wasInCalls)update(state,listener);
            return;
        }
        if(tab!=0&&archiveScreen){archiveScreen=false;folder=previousFolder;}
        selectedTab=tab;
        update(state,listener);
    }

    private void closeCallsScreen(){
        if(!callsScreen)return;
        callsScreen=false;
        if(callsPanel!=null&&callsPanel.getParent()==contentHost)
            contentHost.removeView(callsPanel);
        callsPanel=null;
    }

    private RippleDrawable navItemBackground(int color){
        GradientDrawable content=new GradientDrawable();
        content.setColor(color);
        content.setCornerRadius(dp(33));
        GradientDrawable mask=new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(33));
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),content,mask);
    }

    private void renderBottomNavigation(){
        bottomNavigation.removeAllViews();
        String[] labels={"Чаты","Контакты","Настройки","Профиль"};
        int[] tabs={0,1,2,3};
        int[] iconKinds={0,1,2,3};

        // Telegram-style shared floating capsule with one inset active-tab capsule.
        GradientDrawable tray=new GradientDrawable();
        tray.setColor(state.panel==Color.TRANSPARENT?0xFF202124:state.panel);
        tray.setCornerRadius(dp(36));
        tray.setStroke(dp(1),0x1FFFFFFF);
        bottomNavigation.setBackground(tray);
        bottomNavigation.setPadding(dp(3),dp(3),dp(3),dp(3));
        bottomNavigation.setClipToOutline(true);
        bottomNavigation.setElevation(dp(8));

        for(int i=0;i<labels.length;i++){
            final int tab=tabs[i];boolean active=selectedTab==tab;
            LinearLayout item=new LinearLayout(getContext());item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);item.setPadding(0,dp(3),0,dp(3));
            if(active){
                GradientDrawable selected=new GradientDrawable();
                selected.setColor((state.accent&0x00FFFFFF)|0x25200000);
                selected.setCornerRadius(dp(30));
                item.setBackground(selected);
            }else{
                item.setBackground(navItemBackground(Color.TRANSPARENT));
            }

            View icon;
            if(tab==3&&state.account!=null){
                String avatarPath=state.account.getAvatarPath();
                boolean ownStory=false,ownUnviewedStory=false;
                if(state.myChatId>0L&&state.stories!=null){
                    for(TgStory story:state.stories){
                        if(story!=null&&story.getChatId()==state.myChatId){
                            ownStory=true;
                            if(!story.isViewed())ownUnviewedStory=true;
                        }
                    }
                }
                if(bottomProfileAvatar==null){
                    bottomProfileAvatar=new NativeAvatarView(getContext(),avatarPath,
                            first(state.account.getName()),state.myChatId,24,false,
                            ownStory,ownStory&&!ownUnviewedStory,state.panelLight);
                }else{
                    bottomProfileAvatar.update(avatarPath,first(state.account.getName()),
                            state.myChatId,24,false,ownStory,
                            ownStory&&!ownUnviewedStory,state.panelLight);
                }
                bottomProfileAvatar.setContentDescription("Фотография профиля");
                icon=bottomProfileAvatar;
            }else{
                icon=new NavIconView(getContext(),iconKinds[i],active?state.accent:state.muted);
            }
            // The profile avatar is reused between renders. Detach it from its previous
            // (now detached) tab item before attaching it to the newly-created item.
            if(icon.getParent() instanceof ViewGroup){
                ((ViewGroup)icon.getParent()).removeView(icon);
            }
            item.addView(icon,new LinearLayout.LayoutParams(dp(24),dp(24)));
            TextView label=new TextView(getContext());label.setText(labels[i]);label.setTextSize(11);
            label.setTextColor(active?state.accent:state.muted);label.setGravity(Gravity.CENTER);
            label.setIncludeFontPadding(false);
            item.addView(label);
            item.setMinimumHeight(dp(54));
            item.setFocusable(true);item.setClickable(true);
            item.setSelected(active);
            item.setContentDescription(labels[i]+(active?", выбрана":""));
            if(active&&lastAnimatedTab!=tab){
                SpecialgramAnimations.animateTabSelection(icon);lastAnimatedTab=tab;
            }
            item.setOnClickListener(v->selectTab(tab));
            LinearLayout.LayoutParams itemParams=new LinearLayout.LayoutParams(0,LayoutParams.MATCH_PARENT,1f);
            itemParams.setMargins(dp(1),0,dp(1),0);
            bottomNavigation.addView(item,itemParams);
        }
    }


    private final class NavIconView extends View {
        private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int kind,color;
        NavIconView(Context context,int kind,int color){super(context);this.kind=kind;this.color=color;}
        @Override protected void onDraw(android.graphics.Canvas canvas){
            super.onDraw(canvas);
            paint.setColor(color);paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            float cx=getWidth()/2f,cy=getHeight()/2f,d=dp(20);
            android.graphics.RectF rect=new android.graphics.RectF(cx-d*.42f,cy-d*.34f,cx+d*.42f,cy+d*.30f);
            if(kind==0){
                canvas.drawRoundRect(rect,dp(4),dp(4),paint);
                android.graphics.Path tail=new android.graphics.Path();
                tail.moveTo(cx-d*.20f,cy+d*.30f);tail.lineTo(cx-d*.32f,cy+d*.47f);
                tail.lineTo(cx+d*.02f,cy+d*.30f);canvas.drawPath(tail,paint);
            }else if(kind==1||kind==3){
                canvas.drawCircle(cx,cy-d*.18f,d*.19f,paint);
                android.graphics.RectF shoulders=new android.graphics.RectF(cx-d*.42f,cy+d*.03f,cx+d*.42f,cy+d*.65f);
                canvas.drawArc(shoulders,195,150,false,paint);
                if(kind==1){
                    canvas.drawCircle(cx-d*.37f,cy-d*.15f,d*.12f,paint);
                    android.graphics.RectF side=new android.graphics.RectF(cx-d*.64f,cy+d*.10f,cx-d*.18f,cy+d*.58f);
                    canvas.drawArc(side,205,135,false,paint);
                }
            }else if(kind==4){
                android.graphics.Path receiver=new android.graphics.Path();
                receiver.moveTo(cx-d*.30f,cy-d*.38f);
                receiver.cubicTo(cx-d*.42f,cy-d*.30f,cx-d*.25f,cy+d*.18f,cx+d*.24f,cy+d*.34f);
                receiver.cubicTo(cx+d*.38f,cy+d*.39f,cx+d*.45f,cy+d*.22f,cx+d*.33f,cy+d*.12f);
                canvas.drawPath(receiver,paint);
                canvas.drawLine(cx-d*.28f,cy-d*.35f,cx-d*.12f,cy-d*.18f,paint);
                canvas.drawLine(cx+d*.12f,cy+d*.18f,cx+d*.30f,cy+d*.30f,paint);
            }else{
                canvas.drawCircle(cx,cy,d*.38f,paint);
                canvas.drawCircle(cx,cy,d*.15f,paint);
                for(int i=0;i<8;i++){
                    double a=Math.PI*i/4.0;
                    float x1=cx+(float)Math.cos(a)*d*.43f,y1=cy+(float)Math.sin(a)*d*.43f;
                    float x2=cx+(float)Math.cos(a)*d*.53f,y2=cy+(float)Math.sin(a)*d*.53f;
                    canvas.drawLine(x1,y1,x2,y2,paint);
                }
            }
            paint.setStyle(android.graphics.Paint.Style.FILL);
        }
    }

    private String first(String value){
        return value==null||value.trim().isEmpty()?"S":value.trim().substring(0,1).toUpperCase(java.util.Locale.ROOT);
    }

    private void openStory(TgStory story){
        if(story==null)return;
        viewerStories=buildStoryViewerSource(story);
        viewingStory=story;
        if(listener!=null)listener.onOpenStory(story);
        renderStoryViewer();
    }
    private List<TgStory> buildStoryViewerSource(TgStory story){
        boolean archived=false;
        for(TgStory item:state.archivedStories){
            if(item!=null&&item.getChatId()==story.getChatId()
                    &&item.getStoryId()==story.getStoryId()){archived=true;break;}
        }
        if(!archived)return new ArrayList<>(orderedStories);

        // The archive cache is global, but the profile archive viewer belongs only
        // to the current account and must not navigate into another user's archive.
        List<TgStory> combined=new ArrayList<>();
        String ownName=state.account==null?"":safe(state.account.getName()).trim();
        for(TgStory item:state.archivedStories){
            if(item==null)continue;
            boolean ownArchiveStory=state.myChatId>0L
                    ?item.getChatId()==state.myChatId
                    :!ownName.isEmpty()&&ownName.equalsIgnoreCase(safe(item.getOwnerName()).trim());
            if(ownArchiveStory)combined.add(item);
        }
        boolean found=false;
        for(TgStory item:combined)if(item.getChatId()==story.getChatId()
                &&item.getStoryId()==story.getStoryId()){found=true;break;}
        if(!found)combined.add(story);
        return TdStoryListFilter.ordered(combined);
    }
    private TgStory findStory(long chatId,int storyId){
        for(TgStory story:orderedStories)if(story.getChatId()==chatId&&story.getStoryId()==storyId)return story;
        for(TgStory story:state.archivedStories)if(story.getChatId()==chatId&&story.getStoryId()==storyId)return story;
        return null;
    }
    private void renderStoryViewer(){
        if(viewingStory==null)return;
        int index=-1;for(int i=0;i<viewerStories.size();i++)if(viewerStories.get(i).getChatId()==viewingStory.getChatId()
                &&viewerStories.get(i).getStoryId()==viewingStory.getStoryId()){index=i;break;}
        if(index<0){closeStoryViewer();return;}
        viewingStory=viewerStories.get(index);
        int[] bounds=storyGroupBounds(viewingStory.getChatId());
        int groupPosition=index-bounds[0]+1;
        int groupCount=bounds[1]-bounds[0]+1;
        if(storyViewer==null){
            storyViewer=new NativeStoryViewerDialogHost(getContext(),viewingStory,storyAvatarPath(viewingStory.getChatId()),
                    groupPosition,groupCount,isOwnStory(viewingStory),storyViewerListener());
            addView(storyViewer,new FrameLayout.LayoutParams(dp(1),dp(1)));
        }else storyViewer.update(viewingStory,storyAvatarPath(viewingStory.getChatId()),
                groupPosition,groupCount,isOwnStory(viewingStory),storyViewerListener());
    }
    private NativeStoryViewerDialogHost.Listener storyViewerListener(){
        return new NativeStoryViewerDialogHost.Listener(){
            @Override public void onDismiss(){closeStoryViewer();}
            @Override public void onPrevious(){moveStory(-1);}
            @Override public void onNext(){moveStory(1);}
            @Override public void onReact(String emoji){if(listener!=null&&viewingStory!=null)listener.onReactToStory(viewingStory,emoji);}
            @Override public void onViewers(){if(listener!=null&&viewingStory!=null&&isOwnStory(viewingStory))listener.onOpenStoryViewers(viewingStory);}
            @Override public void onDelete(){if(listener!=null&&viewingStory!=null&&isOwnStory(viewingStory))
                listener.onDeleteStory(viewingStory);}
            @Override public void onSetPrivacy(int privacyMode){
                if(listener!=null&&viewingStory!=null&&isOwnStory(viewingStory))
                    listener.onSetStoryPrivacy(viewingStory,privacyMode);
            }
            @Override public void onTogglePostedToProfile(boolean posted){
                if(listener!=null&&viewingStory!=null&&isOwnStory(viewingStory))
                    listener.onToggleStoryPostedToProfile(viewingStory,posted);
            }
            @Override public void onEditCaption(){
                if(listener!=null&&viewingStory!=null&&isOwnStory(viewingStory))
                    listener.onEditStoryCaption(viewingStory);
            }
            @Override public void onManageAlbums(){
                if(listener!=null&&viewingStory!=null&&isOwnStory(viewingStory))
                    listener.onManageStoryAlbums(viewingStory);
            }
            @Override public void onReply(String text){if(listener!=null&&viewingStory!=null)listener.onReplyToStory(viewingStory,text);}
        };
    }
    private int[] storyGroupBounds(long chatId){
        int first=-1,last=-1;
        for(int i=0;i<viewerStories.size();i++){
            if(viewerStories.get(i).getChatId()==chatId){
                if(first<0)first=i;
                last=i;
            }else if(first>=0)break;
        }
        return new int[]{first,last};
    }
    private void moveStory(int delta){
        if(viewingStory==null)return;
        int index=-1;
        for(int i=0;i<viewerStories.size();i++){
            TgStory item=viewerStories.get(i);
            if(item.getChatId()==viewingStory.getChatId()&&item.getStoryId()==viewingStory.getStoryId()){
                index=i;break;
            }
        }
        if(index<0){closeStoryViewer();return;}
        int[] bounds=storyGroupBounds(viewingStory.getChatId());
        int next=index+delta;
        if(next<bounds[0]||next>bounds[1]){
            int nextGroupIndex=delta>0?bounds[1]+1:bounds[0]-1;
            if(nextGroupIndex<0||nextGroupIndex>=viewerStories.size()){
                closeStoryViewer();return;
            }
            long nextChatId=viewerStories.get(nextGroupIndex).getChatId();
            int[] nextBounds=storyGroupBounds(nextChatId);
            next=delta>0?nextBounds[0]:nextBounds[1];
        }
        TgStory previous=viewingStory;
        viewingStory=viewerStories.get(next);
        if(listener!=null){listener.onCloseStory(previous);listener.onOpenStory(viewingStory);}
        renderStoryViewer();
    }
    private void closeStoryViewer(){
        TgStory previous=viewingStory;viewingStory=null;
        NativeStoryViewerDialogHost old=storyViewer;storyViewer=null;
        viewerStories=Collections.emptyList();
        if(old!=null&&old.getParent()==this)removeView(old);
        if(previous!=null&&listener!=null)listener.onCloseStory(previous);
    }
    private boolean isOwnStory(TgStory story){
        if(story==null)return false;
        // Once TDLib supplies the self chat ID, never infer ownership from a display
        // name: two unrelated users can have identical names.
        if(state.myChatId>0L)return story.getChatId()==state.myChatId;
        if(state.account==null)return false;
        String own=safe(state.account.getName()).trim();
        return !own.isEmpty()&&own.equalsIgnoreCase(safe(story.getOwnerName()).trim());
    }
    private String storyAvatarPath(long chatId){
        for(TgChat chat:state.chats)if(chat!=null&&chat.getId()==chatId)return safe(chat.getAvatarPath());
        if(state.myChatId>0L&&chatId==state.myChatId&&state.account!=null)
            return safe(state.account.getAvatarPath());
        return "";
    }
    private int mainChatCount(){int count=0;for(TgChat chat:state.chats)if(!chat.getArchived())count++;return count;}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private static String safe(String value){return value==null?"":value;}
    private static <T> List<T> copy(List<T> values){return values==null?Collections.emptyList():new ArrayList<>(values);}
}
