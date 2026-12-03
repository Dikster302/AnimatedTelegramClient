package com.dikster.specialgram;

import android.content.Context;
import android.net.Uri;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Native Java conversation screen coordinator; all visible conversation controls are Android Views. */
public final class NativeConversationScreenView extends FrameLayout {
    public interface Listener {
        void onSearchMessages(String query);
        void onOpenProfile();
        void onCloseProfile();
        void onToggleMute(TgChat chat, boolean muted);
        void onSetUserBlocked(TgProfile profile, boolean blocked);
        void onOpenGiftCatalog(TgProfile profile);
        void onLoadProfileSection(TgChat chat,String tab,long fromMessageId,NativeProfileDialogHost.SectionCallback callback);
        default void onOpenProfileMedia(TgMessage message) { }
        default void onOpenProfileLink(String url) { }
        default void onStartCall(long userId) { }
        default void onStartVideoCall(long userId) { }
        void onBack();
        default void onDeleteChat(TgChat chat) { }
        void onSend(String text,boolean animated,Long replyToMessageId);
        void onDraftChanged(String text);
        void onDeleteMessage(TgMessage message,boolean forEveryone);
        void onClearHistory(boolean forEveryone);
        void onEditMessage(TgMessage message,String text);
        void onReactToMessage(TgMessage message,String emoji);
        default void onDownloadMessageMedia(TgMessage message) { }
        void onForwardMessage(TgMessage message,TgChat destination);
        void onPinMessage(TgMessage message);
        void onVideoNoteShape(String shape);
        void onRecordVideo();
        void onRecordVoice();
        void onDismissOperationError();
        void onLoadOlderMessages();
        void onSendPhoto();
        default void onSendMedia(Uri uri,boolean video){if(video)onSendVideo();else onSendPhoto();}
        default void onCapturePhoto(){ }
        void onSendVideo();
        void onSendMusic();
        void onSendGif();
        void onSendSticker();
        void onSendDocument();
        void onSendContact();
        void onSendLocation();
    }

    private final LinearLayout column;
    private final FrameLayout messageHost;
    private final LinearLayout topOverlay;
    private final NativeChatWallpaperView wallpaper;
    private int bottomInset;
    private TgChat chat;
    private List<TgChat> chats=Collections.emptyList();
    private List<TgMessage> messages=Collections.emptyList(),searchResults=Collections.emptyList(),visibleMessages=Collections.emptyList();
    private TgProfile profile;
    private String videoNoteShape="circle",operationError,draft="",searchQuery="",lastShownError;
    private TgMessage replyingTo,selectedMessage;
    private boolean animatedMode=true,profileVisible,searchOpen;
    private long animatedPreferenceChatId,draftPreferenceChatId,persistedReplyMessageId,pendingSendChatId,pendingSendStartedAtSeconds,pendingSendBaselineMessageId;
    private String pendingSendText;
    private Long pendingSendReplyId;
    private int searchIndex;
    private int chatBackgroundColor,panelColor,panelLightColor,textColor,mutedColor,accentColor,incomingColor,outgoingColor;
    private float bubbleRadius;
    private Listener listener;
    private NativeConversationHeaderView header;
    private NativeMessageSearchBarView searchBar;
    private NativeMessageListView messageList;
    private NativeEmptyMessagesView emptyMessages;
    private NativeMessageComposerView composer;
    private NativeProfileDialogHost profileHost;

    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable pendingSearch=()->{
        if(listener!=null&&searchOpen&&chat!=null&&!"Секретный чат".equals(chat.getKind())
                &&!searchQuery.trim().isEmpty())listener.onSearchMessages(searchQuery.trim());
    };

    private final NativeConversationHeaderView.Listener headerListener=new NativeConversationHeaderView.Listener(){
        @Override public void onBack(){if(listener!=null)listener.onBack();}
        @Override public void onDeleteChat(TgChat value){if(listener!=null)listener.onDeleteChat(value);}
        @Override public void onOpenProfile(){openProfile();}
        @Override public void onSearch(){searchOpen=true;searchQuery="";searchIndex=0;requestSearch();render();}
        @Override public void onClearHistory(){
            NativeClearHistoryDialog.show(getContext(),chat==null?"":chat.getTitle(),panelColor,panelLightColor,
                    textColor,mutedColor,accentColor,
                    forEveryone->{if(listener!=null)listener.onClearHistory(forEveryone);});
        }
        @Override public void onToggleAnimated(){setAnimatedMode(!animatedMode);}
    };
    private final NativeMessageSearchBarView.Listener searchListener=new NativeMessageSearchBarView.Listener(){
        @Override public void onQuery(String value){searchQuery=value==null?"":value;searchIndex=0;requestSearch();render();}
        @Override public void onPrevious(){if(!visibleMessages.isEmpty()){searchIndex=searchIndex<=0?visibleMessages.size()-1:searchIndex-1;render();}}
        @Override public void onNext(){if(!visibleMessages.isEmpty()){searchIndex=(searchIndex+1)%visibleMessages.size();render();}}
        @Override public void onClose(){searchOpen=false;searchQuery="";searchIndex=0;requestSearch();render();}
    };
    private final NativeMessageListView.Listener listListener=new NativeMessageListView.Listener(){
        @Override public void onLongPress(TgMessage message,View anchor){showMessageActions(message,anchor);}
        @Override public void onReaction(TgMessage message,String emoji){if(listener!=null)listener.onReactToMessage(message,emoji);}
        @Override public void onDownloadMedia(TgMessage message){
            if(listener!=null)listener.onDownloadMessageMedia(message);
        }
        @Override public void onSwipeReply(TgMessage message){
            replyingTo=message;
            persistedReplyMessageId=message==null?0L:message.getId();
            persistDraftState();
            render();
        }
        @Override public void onLoadOlder(){if(listener!=null)listener.onLoadOlderMessages();}
        @Override public void onDeleteSelected(List<TgMessage> selected){
            boolean canRevoke=chat!=null&&chat.isPrivateChat();
            if(!canRevoke&&selected!=null&&!selected.isEmpty()){
                canRevoke=true;
                for(TgMessage item:selected)if(item==null||!item.getOutgoing()){canRevoke=false;break;}
            }
            final boolean canRevokeSelected=canRevoke;
            android.widget.CheckBox revoke=new android.widget.CheckBox(getContext());
            revoke.setText("Удалить также для собеседника");
            revoke.setTextColor(textColor);
            revoke.setButtonTintList(android.content.res.ColorStateList.valueOf(accentColor));
            revoke.setChecked(canRevokeSelected);revoke.setEnabled(canRevokeSelected);
            LinearLayout content=new LinearLayout(getContext());
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(dp(22),dp(10),dp(22),dp(4));
            android.widget.TextView prompt=new android.widget.TextView(getContext());
            prompt.setText("Удалить выбранные сообщения ("+selected.size()+")?");
            prompt.setTextColor(textColor);prompt.setTextSize(16);content.addView(prompt);
            if(canRevokeSelected)content.addView(revoke);
            new android.app.AlertDialog.Builder(getContext()).setView(content)
                    .setNegativeButton("Отмена",(d,w)->{})
                    .setPositiveButton("Удалить",(d,w)->{
                        if(messageList!=null)messageList.cancelSelection();
                        if(listener!=null)for(TgMessage item:selected)
                            listener.onDeleteMessage(item,canRevokeSelected&&revoke.isChecked());
                    }).show();
        }
    };
    private final NativeMessageComposerView.Listener composerListener=new NativeMessageComposerView.Listener(){
        @Override public void onDraftChanged(String value){
            draft=value==null?"":value;
            persistDraftState();
            if(listener!=null)listener.onDraftChanged(draft);
        }
        @Override public void onSend(String value){
            String text=value==null?"":value.trim();if(text.isEmpty())return;
            Long replyId=replyingTo==null?null:replyingTo.getId();
            if(!text.startsWith("./")){
                pendingSendText=text;pendingSendReplyId=replyId;pendingSendChatId=chat==null?0L:chat.getId();
                pendingSendStartedAtSeconds=System.currentTimeMillis()/1000L;
                pendingSendBaselineMessageId=0L;
                for(TgMessage existing:messages)if(existing!=null)
                    pendingSendBaselineMessageId=Math.max(pendingSendBaselineMessageId,existing.getId());
                persistDraftSnapshot(text,replyId==null?0L:replyId);
            }
            draft="";replyingTo=null;persistedReplyMessageId=0L;persistDraftState();
            if(pendingSendText!=null)persistDraftSnapshot(pendingSendText,pendingSendReplyId==null?0L:pendingSendReplyId);
            render();
            if(listener!=null)listener.onSend(text,animatedMode,replyId);
        }
        @Override public void onSendPhoto(){if(listener!=null)listener.onSendPhoto();}
        @Override public void onSendMedia(Uri uri,boolean video){if(listener!=null)listener.onSendMedia(uri,video);}
        @Override public void onCapturePhoto(){if(listener!=null)listener.onCapturePhoto();}
        @Override public void onSendVideo(){if(listener!=null)listener.onSendVideo();}
        @Override public void onSendMusic(){if(listener!=null)listener.onSendMusic();}
        @Override public void onSendGif(){if(listener!=null)listener.onSendGif();}
        @Override public void onSendSticker(){if(listener!=null)listener.onSendSticker();}
        @Override public void onSendDocument(){if(listener!=null)listener.onSendDocument();}
        @Override public void onSendContact(){if(listener!=null)listener.onSendContact();}
        @Override public void onSendLocation(){if(listener!=null)listener.onSendLocation();}
        @Override public void onRecordVoice(){if(listener!=null)listener.onRecordVoice();}
        @Override public void onRecordVideo(){if(listener!=null)listener.onRecordVideo();}
        @Override public void onChooseVideoShape(){
            NativeVideoShapePickerDialog.show(getContext(),videoNoteShape,panelColor,panelLightColor,
                    textColor,mutedColor,accentColor,
                    shape->{if(listener!=null)listener.onVideoNoteShape(shape);});
        }
        @Override public void onClearReply(){replyingTo=null;persistedReplyMessageId=0L;persistDraftState();render();}
    };

    public NativeConversationScreenView(Context context,TgChat chat,List<TgChat> chats,
            List<TgMessage> messages,List<TgMessage> searchResults,TgProfile profile,
            String videoNoteShape,String operationError,int background,int chatBackground,
            int panel,int panelLight,int text,int muted,int accent,int incoming,int outgoing,
            float bubbleRadius,Listener listener){
        super(context);
        column=new LinearLayout(context);column.setOrientation(LinearLayout.VERTICAL);
        topOverlay=new LinearLayout(context);topOverlay.setOrientation(LinearLayout.VERTICAL);
        topOverlay.setClipChildren(false);topOverlay.setClipToPadding(false);
        messageHost=new FrameLayout(context);
        wallpaper=new NativeChatWallpaperView(context,chatBackground,accent);
        addView(wallpaper,new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
        addView(column,new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
        addView(topOverlay,new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT,Gravity.TOP));
        update(chat,chats,messages,searchResults,profile,videoNoteShape,operationError,
                background,chatBackground,panel,panelLight,text,muted,accent,incoming,outgoing,
                bubbleRadius,listener);
    }

    public void setBottomInset(int inset){
        int nextInset=Math.max(0,inset);
        if(bottomInset==nextInset)return;
        bottomInset=nextInset;
        column.setPadding(0,0,0,bottomInset);
        requestLayout();
    }

    public void openEmojiPicker(){
        if(composer!=null)composer.openEmojiPicker();
    }

    public void openStickerPicker(){
        if(composer!=null)composerListener.onSendSticker();
    }

    public void openGifPicker(){
        if(composer!=null)composerListener.onSendGif();
    }

    public void update(TgChat chat,List<TgChat> chats,List<TgMessage> messages,
            List<TgMessage> searchResults,TgProfile profile,String videoNoteShape,String operationError,
            int background,int chatBackground,int panel,int panelLight,int text,int muted,int accent,
            int incoming,int outgoing,float bubbleRadius,Listener callback){
        this.listener=callback;
        long nextChatId=chat==null?0L:chat.getId();
        if(nextChatId!=draftPreferenceChatId){
            if(draftPreferenceChatId>0L)persistDraftState();
            draftPreferenceChatId=nextChatId;
            loadDraftState(nextChatId);
        }
        this.chat=chat;
        if(chat!=null&&animatedPreferenceChatId!=chat.getId()){
            animatedPreferenceChatId=chat.getId();
            animatedMode=getContext().getSharedPreferences("chat_features",Context.MODE_PRIVATE)
                    .getBoolean(animatedPreferenceKey(chat.getId()),true);
        }
        this.chats=copy(chats);this.messages=copy(messages);this.searchResults=copy(searchResults);
        this.profile=profile;this.videoNoteShape=videoNoteShape==null?"circle":videoNoteShape;
        if(pendingSendText!=null&&nextChatId==pendingSendChatId){
            boolean confirmed=false;
            for(TgMessage message:this.messages){
                if(message.getOutgoing()&&message.getId()>pendingSendBaselineMessageId
                        &&message.getDate()>=pendingSendStartedAtSeconds-2L
                        &&pendingSendText.equals(message.getText())){confirmed=true;break;}
            }
            if(confirmed){
                clearPersistedPendingDraft(pendingSendChatId,pendingSendText);
                pendingSendText=null;pendingSendReplyId=null;pendingSendChatId=0L;pendingSendStartedAtSeconds=0L;pendingSendBaselineMessageId=0L;
            }
            else if(operationError!=null&&!operationError.trim().isEmpty()){
                draft=pendingSendText;persistedReplyMessageId=pendingSendReplyId==null?0L:pendingSendReplyId;
                replyingTo=null;persistDraftState();
                pendingSendText=null;pendingSendReplyId=null;pendingSendChatId=0L;pendingSendStartedAtSeconds=0L;pendingSendBaselineMessageId=0L;
            }
        }else if(pendingSendText!=null&&nextChatId!=pendingSendChatId){
            pendingSendText=null;pendingSendReplyId=null;pendingSendChatId=0L;pendingSendStartedAtSeconds=0L;pendingSendBaselineMessageId=0L;
        }
        if(replyingTo==null&&persistedReplyMessageId!=0L){
            for(TgMessage message:this.messages)if(message.getId()==persistedReplyMessageId){replyingTo=message;break;}
        }
        this.operationError=operationError;this.chatBackgroundColor=chatBackground;
        this.panelColor=panel;this.panelLightColor=panelLight;this.textColor=text;this.mutedColor=muted;
        this.accentColor=accent;this.incomingColor=incoming;this.outgoingColor=outgoing;
        this.bubbleRadius=bubbleRadius;
        render();
    }

    private void render(){
        setBackgroundColor(chatBackgroundColor);
        wallpaper.update(chatBackgroundColor,accentColor);
        visibleMessages=computeVisibleMessages();
        if(!searchOpen||searchQuery.trim().isEmpty())searchIndex=0;
        else if(!visibleMessages.isEmpty())searchIndex=Math.max(0,Math.min(searchIndex,visibleMessages.size()-1));
        if(header==null){
            header=new NativeConversationHeaderView(getContext(),chat,profile,animatedMode,textColor,
                    mutedColor,accentColor,panelColor,headerListener);
            topOverlay.addView(header,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        }else header.update(chat,profile,animatedMode,textColor,mutedColor,accentColor,panelColor,headerListener);

        if(searchOpen){
            if(searchBar==null){
                searchBar=new NativeMessageSearchBarView(getContext(),searchQuery,searchIndex,
                        visibleMessages.size(),textColor,mutedColor,accentColor,panelColor,searchListener);
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
                p.setMargins(dp(10),dp(6),dp(10),dp(6));topOverlay.addView(searchBar,p);
            }else{
                searchBar.update(searchQuery,searchIndex,visibleMessages.size(),textColor,mutedColor,
                        accentColor,panelColor,searchListener);
                if(searchBar.getParent()!=topOverlay){
                    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
                    p.setMargins(dp(10),dp(6),dp(10),dp(6));topOverlay.addView(searchBar,p);
                }
            }
        }else if(searchBar!=null&&searchBar.getParent()==topOverlay){topOverlay.removeView(searchBar);searchBar=null;}

        if(messageHost.getParent()!=column){
            LinearLayout.LayoutParams bodyParams=new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,0,1f);
            column.addView(messageHost,0,bodyParams);
        }
        if(visibleMessages.isEmpty()){
            messageList=null;
            if(emptyMessages==null)emptyMessages=new NativeEmptyMessagesView(getContext(),searchOpen,searchQuery,
                    chat.getKind(),textColor,mutedColor);
            emptyMessages.update(searchOpen,searchQuery,chat.getKind(),textColor,mutedColor);
            if(emptyMessages.getParent()!=messageHost){messageHost.removeAllViews();messageHost.addView(emptyMessages,
                    new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));}
        }else{
            emptyMessages=null;
            if(messageList==null){
                messageList=new NativeMessageListView(getContext(),chat.getId(),visibleMessages,searchOpen,
                        searchIndex,textColor,mutedColor,accentColor,incomingColor,outgoingColor,panelColor,
                        bubbleRadius,listListener);
                messageHost.removeAllViews();messageHost.addView(messageList,
                        new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
            }else{
                messageList.update(chat.getId(),visibleMessages,searchOpen,searchIndex,textColor,mutedColor,
                        accentColor,incomingColor,outgoingColor,panelColor,bubbleRadius,listListener);
            }
        }
        if(composer==null){
            composer=new NativeMessageComposerView(getContext(),draft,replyingTo,chat.getTitle(),textColor,
                    mutedColor,accentColor,panelColor,panelLightColor,composerListener);
            column.addView(composer,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        }else composer.update(draft,replyingTo,chat.getTitle(),textColor,mutedColor,accentColor,
                panelColor,panelLightColor,composerListener);

        if(profileVisible)ensureProfileDialog();
        if(operationError==null||operationError.trim().isEmpty())lastShownError=null;
        else if(!operationError.equals(lastShownError)){
            lastShownError=operationError;
            NativeOperationErrorDialog.show(getContext(),operationError,
                    ()->{if(listener!=null)listener.onDismissOperationError();},textColor,mutedColor,accentColor);
        }
    }

    /** Called after the keyboard changes the available conversation viewport. */
    public void scrollToLatestMessage(){
        if(messageList!=null)messageList.scrollToLatest();
    }

    /** Lets the activity unwind conversation-local navigation before leaving the chat. */
    /** Edge-swipe navigation is available only when no conversation-local page is open. */
    public boolean canSwipeBackToChatList(){
        // Let profile dialogs and message search consume their own back gestures first.
        return !searchOpen&&!profileVisible&&(messageList==null||!messageList.isSelectionMode());
    }

    public boolean handleBackPressed(){
        if(messageList!=null&&messageList.isSelectionMode()){
            messageList.cancelSelection();
            return true;
        }
        if(searchOpen){
            searchOpen=false;
            searchQuery="";
            searchIndex=0;
            requestSearch();
            render();
            return true;
        }
        return false;
    }

    private void setAnimatedMode(boolean enabled){
        animatedMode=enabled;
        if(chat!=null)getContext().getSharedPreferences("chat_features",Context.MODE_PRIVATE)
                .edit().putBoolean(animatedPreferenceKey(chat.getId()),animatedMode).apply();
        render();
    }

    private String animatedPreferenceKey(long chatId){return "animated_send_"+chatId;}

    /** Drafts are isolated by chat and survive screen recreation and process restarts. */
    private void loadDraftState(long chatId){
        draft="";replyingTo=null;persistedReplyMessageId=0L;
        if(chatId<=0L)return;
        android.content.SharedPreferences prefs=getContext().getSharedPreferences("chat_drafts",Context.MODE_PRIVATE);
        draft=prefs.getString("draft_"+chatId,"");
        persistedReplyMessageId=prefs.getLong("reply_"+chatId,0L);
    }

    private void persistDraftSnapshot(String value,long replyId){
        if(draftPreferenceChatId<=0L)return;
        android.content.SharedPreferences.Editor editor=getContext()
                .getSharedPreferences("chat_drafts",Context.MODE_PRIVATE).edit();
        editor.putString("draft_"+draftPreferenceChatId,value==null?"":value);
        if(replyId>0L)editor.putLong("reply_"+draftPreferenceChatId,replyId);
        else editor.remove("reply_"+draftPreferenceChatId);
        editor.apply();
    }

    private void clearPersistedPendingDraft(long chatId,String sentText){
        if(chatId<=0L)return;
        android.content.SharedPreferences prefs=getContext().getSharedPreferences("chat_drafts",Context.MODE_PRIVATE);
        if(sentText!=null&&sentText.equals(prefs.getString("draft_"+chatId,null))){
            prefs.edit().remove("draft_"+chatId).remove("reply_"+chatId).apply();
        }
    }

    private void persistDraftState(){
        if(draftPreferenceChatId<=0L)return;
        android.content.SharedPreferences.Editor editor=getContext()
                .getSharedPreferences("chat_drafts",Context.MODE_PRIVATE).edit();
        editor.putString("draft_"+draftPreferenceChatId,draft==null?"":draft);
        long replyId=replyingTo==null?persistedReplyMessageId:replyingTo.getId();
        if(replyId>0L)editor.putLong("reply_"+draftPreferenceChatId,replyId);
        else editor.remove("reply_"+draftPreferenceChatId);
        editor.apply();
    }

    private List<TgMessage> computeVisibleMessages(){
        List<TgMessage> ordered=new ArrayList<>(messages);
        ordered.sort(TgMessageOrder.CHRONOLOGICAL);
        if(!searchOpen||searchQuery.trim().isEmpty())return ordered;
        if(chat!=null&&"Секретный чат".equals(chat.getKind())){
            List<TgMessage> matches=new ArrayList<>();String query=searchQuery.trim().toLowerCase(java.util.Locale.ROOT);
            for(TgMessage message:ordered)if(message.getText().toLowerCase(java.util.Locale.ROOT).contains(query))matches.add(message);
            return matches;
        }
        List<TgMessage> result=new ArrayList<>(searchResults);
        result.sort(TgMessageOrder.CHRONOLOGICAL);
        return result;
    }

    private void requestSearch(){
        handler.removeCallbacks(pendingSearch);
        if(listener==null)return;
        if(!searchOpen||searchQuery.trim().isEmpty()||chat==null||"Секретный чат".equals(chat.getKind())){
            listener.onSearchMessages("");return;
        }
        handler.postDelayed(pendingSearch,350L);
    }

    private void openProfile(){
        // Header taps can arrive repeatedly while TDLib is still returning the
        // profile snapshot. Reuse the already-open dialog instead of issuing
        // duplicate profile requests and rebuilding its avatar several times.
        if(profileHost!=null)return;
        if(chat==null)return;
        profileVisible=true;
        ensureProfileDialog();
        if(listener!=null)listener.onOpenProfile();
    }

    private void ensureProfileDialog(){
        if(profileHost==null){
            profileHost=new NativeProfileDialogHost(getContext(),chat,profile,messages,textColor,mutedColor,
                    accentColor,panelLightColor,new NativeProfileDialogHost.Listener(){
                @Override public void onClose(){
                profileVisible=false;
                NativeProfileDialogHost old=profileHost;profileHost=null;
                if(old!=null&&old.getParent()==this)removeView(old);
                if(listener!=null)listener.onCloseProfile();
                }
                @Override public void onToggleMute(TgChat value,boolean muted){
                    if(listener!=null)listener.onToggleMute(value,muted);
                }
                @Override public void onSetUserBlocked(TgProfile value,boolean blocked){
                    if(listener!=null)listener.onSetUserBlocked(value,blocked);
                }
                @Override public void onOpenGiftCatalog(TgProfile value){
                    if(listener!=null)listener.onOpenGiftCatalog(value);
                }
                @Override public void onLoadProfileSection(TgChat value,String tab,long fromMessageId,
                        NativeProfileDialogHost.SectionCallback callback){
                    if(listener!=null)listener.onLoadProfileSection(value,tab,fromMessageId,callback);
                    else if(callback!=null)callback.onResult(Collections.emptyList(),0L);
                }
                @Override public void onOpenMedia(TgMessage message){
                    if(listener!=null)listener.onOpenProfileMedia(message);
                }
                @Override public void onDownloadMedia(TgMessage message){
                    if(listener!=null)listener.onDownloadMessageMedia(message);
                }
                @Override public void onOpenLink(String url){
                    if(listener!=null)listener.onOpenProfileLink(url);
                }
                @Override public void onCall(long userId){
                    if(listener!=null)listener.onStartCall(userId);
                }
                @Override public void onVideoCall(long userId){
                    if(listener!=null)listener.onStartVideoCall(userId);
                }
            });
            // NativeProfileDialogHost attaches itself to its Dialog; do not add it to this ViewGroup.
        }else profileHost.update(chat,profile,messages,textColor,mutedColor,accentColor,panelLightColor);
    }

    private void showMessageActions(TgMessage message,View anchor){
        selectedMessage=message;
        List<TgChat> actionChats=copy(chats);
        boolean containsCurrentChat=false;
        for(TgChat item:actionChats){
            if(item!=null&&item.getId()==chat.getId()){containsCurrentChat=true;break;}
        }
        if(!containsCurrentChat)actionChats.add(chat);
        NativeMessageActionsDialog.show(getContext(),message,actionChats,chat.getId(),anchor,textColor,mutedColor,
                accentColor,new NativeMessageActionsDialog.Listener(){
            @Override public void onDismiss(){selectedMessage=null;}
            @Override public void onReply(TgMessage value){
                replyingTo=value;persistedReplyMessageId=value==null?0L:value.getId();persistDraftState();render();
            }
            @Override public void onReaction(TgMessage value,String emoji){if(listener!=null)listener.onReactToMessage(value,emoji);}
            @Override public void onForward(TgMessage value,TgChat destination){if(listener!=null)listener.onForwardMessage(value,destination);}
            @Override public void onPin(TgMessage value){if(listener!=null)listener.onPinMessage(value);}
            @Override public void onEdit(TgMessage value,String text){if(listener!=null)listener.onEditMessage(value,text);}
            @Override public void onDelete(TgMessage value,boolean forEveryone){
                if(messageList!=null)messageList.beginSelection(value);
            }
        });
    }

    private static <T> List<T> copy(List<T> values){return values==null?Collections.emptyList():new ArrayList<>(values);}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    @Override protected void onDetachedFromWindow(){
        handler.removeCallbacks(pendingSearch);
        if(profileHost!=null){NativeProfileDialogHost old=profileHost;profileHost=null;old.dismiss();}
        super.onDetachedFromWindow();
    }
}
