package com.dikster.specialgram;

import java.util.Objects;

/** Immutable story metadata used by story strip and viewer. */
public final class TgStory {
    private final long chatId;private final int storyId,date,viewCount;
    private final String ownerName,caption,path;private final boolean video,viewed;private final int privacyMode;private final boolean postedToProfile,canTogglePostedToProfile,canEdit;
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
        this(chatId,storyId,ownerName,date,caption,video,path,viewed,viewCount,privacyMode,postedToProfile,canTogglePostedToProfile,false);
    }
    public TgStory(long chatId,int storyId,String ownerName,int date,String caption,
                   boolean video,String path,boolean viewed,int viewCount,int privacyMode,
                   boolean postedToProfile,boolean canTogglePostedToProfile,boolean canEdit){
        this.chatId=chatId;this.storyId=storyId;this.ownerName=safe(ownerName);this.date=date;
        this.caption=safe(caption);this.video=video;this.path=safe(path);this.viewed=viewed;
        this.viewCount=Math.max(0,viewCount);this.privacyMode=privacyMode;
        this.postedToProfile=postedToProfile;this.canTogglePostedToProfile=canTogglePostedToProfile;this.canEdit=canEdit;
    }
    public long getChatId(){return chatId;} public int getStoryId(){return storyId;}
    public String getOwnerName(){return ownerName;} public int getDate(){return date;}
    public String getCaption(){return caption;} public boolean isVideo(){return video;}
    public String getPath(){return path;} public boolean isViewed(){return viewed;}
    public int getViewCount(){return viewCount;} public int getPrivacyMode(){return privacyMode;} public boolean isPostedToProfile(){return postedToProfile;} public boolean canTogglePostedToProfile(){return canTogglePostedToProfile;} public boolean canEdit(){return canEdit;}
    @Override public boolean equals(Object o){if(this==o)return true;if(!(o instanceof TgStory))return false;
        TgStory v=(TgStory)o;return chatId==v.chatId&&storyId==v.storyId&&date==v.date&&video==v.video
                &&viewed==v.viewed&&viewCount==v.viewCount&&privacyMode==v.privacyMode&&postedToProfile==v.postedToProfile&&canTogglePostedToProfile==v.canTogglePostedToProfile&&canEdit==v.canEdit&&ownerName.equals(v.ownerName)
                &&caption.equals(v.caption)&&path.equals(v.path);}
    @Override public int hashCode(){return Objects.hash(chatId,storyId,ownerName,date,caption,video,path,viewed,viewCount,privacyMode,postedToProfile,canTogglePostedToProfile,canEdit);}
    private static String safe(String v){return v==null?"":v;}
}
