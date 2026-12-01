package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Coordinates generation-safe profile loading and profile model updates. */
public final class TdProfileController {
    public interface Listener {
        TgChat findChat(long chatId);
        TgProfile profile();
        void setProfile(TgProfile profile);
        void onPrivateChatUser(long userId, long chatId);
        void onProfileUser(TdApi.User user, long chatId);
        void onProfilePhotos(long userId,TdApi.ChatPhotos photos);
        void onProfileExtraPhotos(long userId,TdApi.ChatPhoto personal,TdApi.ChatPhoto main,TdApi.ChatPhoto publicPhoto);
        default void onProfileLoadError(TdApi.Error error) { }
    }

    private final TdUserActionsController userActions;
    private final TdProfileSessionController session;
    private final Listener listener;
    // Exclude the current avatar from the additional-photo gallery.
    private long activeMainPhotoId;
    private boolean activeUserResolved;
    private TdApi.UserFullInfo pendingFullInfo;
    private long pendingFullInfoUserId;
    // GetChatPhotos can arrive before GetUser. Hold the pages until the main
    // profile-photo ID is known, otherwise the current avatar leaks into extras.
    private final List<TdApi.ChatPhotos> pendingPhotoPages = new ArrayList<>();

    public TdProfileController(TdUserActionsController userActions,
                               TdProfileSessionController session,
                               Listener listener) {
        this.userActions = userActions;
        this.session = session;
        this.listener = listener;
    }

    public void openProfile(long chatId) {
        final int generation = session.open();
        activeMainPhotoId = 0L;
        activeUserResolved = false;
        pendingFullInfo = null;
        pendingFullInfoUserId = 0L;
        pendingPhotoPages.clear();
        userActions.loadProfile(chatId, new TdUserActionsController.ProfileListener() {
            @Override public void onChat(TdApi.Chat chat) {
                if (!session.isCurrent(generation)) return;
                TgChat currentChat = listener.findChat(chatId);
                String avatar = currentChat == null ? "" : currentChat.getAvatarPath();
                long userId = chat.type instanceof TdApi.ChatTypePrivate
                        ? ((TdApi.ChatTypePrivate) chat.type).userId : 0L;
                listener.setProfile(new TgProfile(chatId, chat.title, TdChatMapper.profileKind(chat.type),
                        "", "", avatar, "", "Статус неизвестен", false, false, false, 0,
                        "",0,false,false,java.util.Collections.emptyList(),userId));
                if (userId != 0L) {
                    session.setActiveUser(userId);
                    listener.onPrivateChatUser(userId, chatId);
                }
            }

            @Override public void onUser(TdApi.User user) {
                if (!session.isCurrent(generation) || !session.isActiveUser(user.id)) return;
                activeMainPhotoId = user.profilePhoto == null ? 0L : user.profilePhoto.id;
                activeUserResolved = true;
                listener.setProfile(TdUserMapper.updateProfile(user, listener.profile()));
                listener.onProfileUser(user, chatId);
                if(!pendingPhotoPages.isEmpty()){
                    List<TdApi.ChatPhotos> waiting=new ArrayList<>(pendingPhotoPages);
                    pendingPhotoPages.clear();
                    for(TdApi.ChatPhotos page:waiting)
                        processProfilePhotosPage(user.id,page,generation);
                }
                if(pendingFullInfo!=null&&pendingFullInfoUserId==user.id){
                    TdApi.UserFullInfo ready=pendingFullInfo;
                    pendingFullInfo=null;pendingFullInfoUserId=0L;
                    applyFullInfo(user.id,chatId,ready,generation);
                }
            }

            @Override public void onPhotos(long userId,TdApi.ChatPhotos photos){
                if(!session.isCurrent(generation)||!session.isActiveUser(userId))return;
                if(!activeUserResolved){
                    if(photos!=null)pendingPhotoPages.add(photos);
                    return;
                }
                processProfilePhotosPage(userId,photos,generation);
            }

            @Override public void onError(TdApi.Error error) {
                if (session.isCurrent(generation)) listener.onProfileLoadError(error);
            }

            @Override public void onOptionalError(TdApi.Error error) {
                // Keep the basic profile visible when optional metadata or photos are unavailable.
                // The optional request must never replace a usable profile with a connection dialog.
            }

            @Override public void onFullInfo(long userId, TdApi.UserFullInfo info) {
                if (!session.isCurrent(generation) || !session.isActiveUser(userId)) return;
                // GetUser and GetUserFullInfo are independent TDLib requests. Full info can
                // arrive first; defer photo processing until GetUser supplies the main photo ID.
                if(!activeUserResolved){
                    pendingFullInfo=info;
                    pendingFullInfoUserId=userId;
                    return;
                }
                applyFullInfo(userId,chatId,info,generation);
            }
        });
    }

    private void applyFullInfo(long userId,long chatId,TdApi.UserFullInfo info,int generation){
        if(!session.isCurrent(generation)||!session.isActiveUser(userId)||info==null)return;
        TgProfile current=listener.profile();
        if(current==null||current.getChatId()!=chatId)return;
        String birthday="";
        if(info.birthdate!=null&&info.birthdate.month>0&&info.birthdate.day>0){
            birthday=info.birthdate.year>0
                    ?String.format(Locale.ROOT,"%02d.%02d.%04d",info.birthdate.day,info.birthdate.month,info.birthdate.year)
                    :String.format(Locale.ROOT,"%02d.%02d",info.birthdate.day,info.birthdate.month);
        }
        listener.setProfile(new TgProfile(current.getChatId(),current.getName(),current.getKind(),
                current.getPhone(),info.bio==null?"":info.bio.text,current.getAvatarPath(),
                current.getUsername(),current.getStatus(),current.isOnline(),current.isPremium(),
                current.isVerified(),info.groupInCommonCount,birthday,info.giftCount,
                info.canBeCalled,info.supportsVideoCalls,current.getGifts(),current.getUserId(),
                current.getPhotoPaths()).withBlocked(info.blockList instanceof TdApi.BlockListMain));
        listener.onProfileExtraPhotos(userId,withoutCurrentMainPhoto(info.personalPhoto),
                withoutCurrentMainPhoto(info.photo),withoutCurrentMainPhoto(info.publicPhoto));
        loadProfileGiftsPage(userId,"",generation,chatId,new ArrayList<>());
    }

    private void processProfilePhotosPage(long userId,TdApi.ChatPhotos photos,int generation){
        if(!session.isCurrent(generation)||!session.isActiveUser(userId)||photos==null)return;
        // Pagination offsets are based on the unfiltered server page size.
        int count=photos.photos==null?0:photos.photos.length;
        removeCurrentMainPhoto(photos);
        listener.onProfilePhotos(userId,photos);
        if(count>0&&count<photos.totalCount)
            loadProfilePhotosPage(userId,count,generation);
    }

    private void loadProfilePhotosPage(long userId,int offset,int generation){
        if(!session.isCurrent(generation)||!session.isActiveUser(userId))return;
        userActions.loadProfilePhotos(userId,offset,new TdUserActionsController.Callback(){
            @Override public void onResult(TdApi.Object result){
                if(!session.isCurrent(generation)||!session.isActiveUser(userId))return;
                if(!(result instanceof TdApi.ChatPhotos)){
                    // Additional profile photos are optional; retain the profile already shown.
                    return;
                }
                TdApi.ChatPhotos photos=(TdApi.ChatPhotos)result;
                // Do not derive the next server offset from the filtered gallery page.
                int count=photos.photos==null?0:photos.photos.length;
                int nextOffset=offset+count;
                removeCurrentMainPhoto(photos);
                listener.onProfilePhotos(userId,photos);
                if(count>0&&nextOffset<photos.totalCount)
                    loadProfilePhotosPage(userId,nextOffset,generation);
            }
            @Override public void onError(TdApi.Error error){
                // A failed extra photo page must not replace the usable profile with a global error.
            }
        });
    }

    private void loadProfileGiftsPage(long userId,String offset,int generation,long chatId,
                                      List<String> items){
        if(!session.isCurrent(generation)||!session.isActiveUser(userId))return;
        userActions.loadProfileGifts(userId,offset,new TdUserActionsController.GiftsListener(){
            @Override public void onGifts(TdApi.ReceivedGifts received){
                if(!session.isCurrent(generation)||!session.isActiveUser(userId))return;
                if(received.gifts!=null)for(TdApi.ReceivedGift gift:received.gifts){
                    if(gift==null)continue;
                    String date=new SimpleDateFormat("dd.MM.yyyy",Locale.getDefault())
                            .format(new Date(gift.date*1000L));
                    String emoji="🎁";
                    if(gift.gift instanceof TdApi.SentGiftRegular){
                        TdApi.Gift original=((TdApi.SentGiftRegular)gift.gift).gift;
                        if(original!=null&&original.sticker!=null&&original.sticker.emoji!=null
                                &&!original.sticker.emoji.trim().isEmpty())emoji=original.sticker.emoji;
                    }
                    String line=emoji+"  "+(gift.isPrivate?"Личный подарок · "+date:"Подарок · "+date);
                    if(!gift.isPrivate&&gift.text!=null&&gift.text.text!=null&&!gift.text.text.trim().isEmpty())
                        line+="\n"+gift.text.text.trim();
                    items.add(line);
                }
                String next=received.nextOffset==null?"":received.nextOffset;
                if(!next.isEmpty()&&!next.equals(offset)&&received.gifts!=null&&received.gifts.length>0){
                    loadProfileGiftsPage(userId,next,generation,chatId,items);
                    return;
                }
                TgProfile latest=listener.profile();
                if(latest!=null&&latest.getChatId()==chatId)listener.setProfile(latest.withGifts(items));
            }
            @Override public void onError(TdApi.Error error){
                if(!session.isCurrent(generation)||!session.isActiveUser(userId))return;
                TgProfile latest=listener.profile();
                if(latest!=null&&latest.getChatId()==chatId)listener.setProfile(latest.withGifts(items));
                // Gift history is an optional profile section. Keep already loaded gifts
                // and do not show the global connection-error dialog for this failure.
            }
        });
    }


    private void removeCurrentMainPhoto(TdApi.ChatPhotos photos){
        if(photos==null||photos.photos==null||activeMainPhotoId<=0L)return;
        int kept=0;
        for(TdApi.ChatPhoto photo:photos.photos)
            if(photo!=null&&photo.id!=activeMainPhotoId)kept++;
        if(kept==photos.photos.length)return;
        TdApi.ChatPhoto[] filtered=new TdApi.ChatPhoto[kept];
        int index=0;
        for(TdApi.ChatPhoto photo:photos.photos)
            if(photo!=null&&photo.id!=activeMainPhotoId)filtered[index++]=photo;
        photos.photos=filtered;
    }

    private TdApi.ChatPhoto withoutCurrentMainPhoto(TdApi.ChatPhoto photo){
        return photo!=null&&activeMainPhotoId>0L&&photo.id==activeMainPhotoId?null:photo;
    }

    public void updateUser(TdApi.User user) {
        if (session.isActiveUser(user.id))
            listener.setProfile(TdUserMapper.updateProfile(user, listener.profile()));
    }

    public void closeProfile() {
        session.close();
        activeMainPhotoId=0L;activeUserResolved=false;
        pendingFullInfo=null;pendingFullInfoUserId=0L;
        pendingPhotoPages.clear();
        listener.setProfile(null);
    }
}
