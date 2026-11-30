package com.dikster.specialgram;

import java.util.Objects;

/** Immutable story metadata used by story strip and viewer. */
public final class TgStory {
    private final long chatId;private final int storyId,date,viewCount;
    private final String ownerName,caption,path;private final boolean video,viewed;private final int privacyMode;private final boolean postedToProfile,canTogglePostedToProfile,canEdit,canBeAddedToAlbum;private final int[] albumIds;
    public TgStory(long chatId,int storyId,String ownerName,int date,String caption,
                   boolean video,String path,boolean viewed){
        this(chatId,storyId,ownerName,date,caption,video,path,viewed,0,-1,false,false);
    }
    public TgStory(long chatId,int storyId,String ownerName,int date,String caption,
                   boolean video,String path,boolean viewed,int viewCount){
        this(chatId,storyId,ownerName,date,caption,video,path,viewed,viewCount,-1,false,false);
    }
    public TgStory(long chatId,int storyId,String ownerName,int date,String caption,
                   boolean video,String path,boolean viewed,int viewCount,int privacyMode){
        this(chatId,storyId,ownerName,date,caption,video,path,viewed,viewCount,privacyMode,false,false,false);
    }
    public TgStory(long chatId,int storyId,String ownerName,int date,String caption,
                   boolean video,String path,boolean viewed,int viewCount,int privacyMode,
                   boolean postedToProfile,boolean canTogglePostedToProfile){
        this(chatId,storyId,ownerName,date,caption,video,path,viewed,viewCount,privacyMode,postedToProfile,canTogglePostedToProfile,false,false,new int[0]);
    }
    public TgStory(long chatId,int storyId,String ownerName,int date,String caption,
                   boolean video,String path,boolean viewed,int viewCount,int privacyMode,
                   boolean postedToProfile,boolean canTogglePostedToProfile,boolean canEdit){
        this(chatId,storyId,ownerName,date,caption,video,path,viewed,viewCount,privacyMode,
                postedToProfile,canTogglePostedToProfile,canEdit,false,new int[0]);
    }
    public TgStory(long chatId,int storyId,String ownerName,int date,String caption,
                   boolean video,String path,boolean viewed,int viewCount,int privacyMode,
                   boolean postedToProfile,boolean canTogglePostedToProfile,boolean canEdit,
                   boolean canBeAddedToAlbum,int[] albumIds){
        this.chatId=chatId;this.storyId=storyId;this.ownerName=safe(ownerName);this.date=date;
        this.caption=safe(caption);this.video=video;this.path=safe(path);this.viewed=viewed;
        this.viewCount=Math.max(0,viewCount);this.privacyMode=privacyMode;
        this.postedToProfile=postedToProfile;this.canTogglePostedToProfile=canTogglePostedToProfile;
        this.canEdit=canEdit;this.canBeAddedToAlbum=canBeAddedToAlbum;
        this.albumIds=albumIds==null?new int[0]:albumIds.clone();
    }
    public TgStory withAlbumMetadata(boolean canAdd,int[] ids){
        return new TgStory(chatId,storyId,ownerName,date,caption,video,path,viewed,viewCount,
                privacyMode,postedToProfile,canTogglePostedToProfile,canEdit,canAdd,ids);
    }
    public TgStory withPath(String value){
        return new TgStory(chatId,storyId,ownerName,date,caption,video,value,viewed,viewCount,
                privacyMode,postedToProfile,canTogglePostedToProfile,canEdit,canBeAddedToAlbum,albumIds);
    }
    public TgStory withViewed(boolean value){
        return new TgStory(chatId,storyId,ownerName,date,caption,video,path,value,viewCount,
                privacyMode,postedToProfile,canTogglePostedToProfile,canEdit,canBeAddedToAlbum,albumIds);
    }
    public long getChatId(){return chatId;} public int getStoryId(){return storyId;}
    public String getOwnerName(){return ownerName;} public int getDate(){return date;}
    public String getCaption(){return caption;} public boolean isVideo(){return video;}
    public String getPath(){return path;} public boolean isViewed(){return viewed;}
    public int getViewCount(){return viewCount;} public int getPrivacyMode(){return privacyMode;} public boolean isPostedToProfile(){return postedToProfile;} public boolean canTogglePostedToProfile(){return canTogglePostedToProfile;} public boolean canEdit(){return canEdit;} public boolean canBeAddedToAlbum(){return canBeAddedToAlbum;} public int[] getAlbumIds(){return albumIds.clone();} public boolean isInAlbum(int id){for(int value:albumIds)if(value==id)return true;return false;}
    @Override public boolean equals(Object o){if(this==o)return true;if(!(o instanceof TgStory))return false;
        TgStory v=(TgStory)o;return chatId==v.chatId&&storyId==v.storyId&&date==v.date&&video==v.video
                &&viewed==v.viewed&&viewCount==v.viewCount&&privacyMode==v.privacyMode&&postedToProfile==v.postedToProfile&&canTogglePostedToProfile==v.canTogglePostedToProfile&&canEdit==v.canEdit&&canBeAddedToAlbum==v.canBeAddedToAlbum&&java.util.Arrays.equals(albumIds,v.albumIds)&&ownerName.equals(v.ownerName)
                &&caption.equals(v.caption)&&path.equals(v.path);}
    @Override public int hashCode(){return Objects.hash(chatId,storyId,ownerName,date,caption,video,path,viewed,viewCount,privacyMode,postedToProfile,canTogglePostedToProfile,canEdit,canBeAddedToAlbum,java.util.Arrays.hashCode(albumIds));}
    private static String safe(String v){return v==null?"":v;}
}
