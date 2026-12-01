package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Native horizontal story strip with per-chat grouping and unread rings. */
public final class NativeStoryStripView extends HorizontalScrollView {
    public interface Listener {
        void onPostStory();
        void onOpenStory(TgStory story);
    }
    private final LinearLayout content;
    private List<TgStory> stories;
    private List<TgChat> chats;
    private Listener listener;
    private TgAccount account;
    private int textColor, accentColor, panelColor;
    private boolean showOwnStory=true;
    private long myChatId;

    public NativeStoryStripView(Context context, List<TgStory> stories, List<TgChat> chats,
                                int text, int accent, int panel, TgAccount account, Listener listener) {
        this(context,stories,chats,text,accent,panel,account,true,listener);
    }

    public NativeStoryStripView(Context context, List<TgStory> stories, List<TgChat> chats,
                                int text, int accent, int panel, TgAccount account,
                                boolean showOwnStory, Listener listener) {
        this(context,stories,chats,text,accent,panel,account,showOwnStory,0L,listener);
    }

    public NativeStoryStripView(Context context, List<TgStory> stories, List<TgChat> chats,
                                int text, int accent, int panel, TgAccount account,
                                boolean showOwnStory,long myChatId,Listener listener) {
        super(context);
        this.showOwnStory=showOwnStory;
        this.myChatId=Math.max(0L,myChatId);
        setHorizontalScrollBarEnabled(false);
        this.textColor=text; this.accentColor=accent; this.panelColor=panel;this.account=account;
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setPadding(dp(12), dp(6), dp(12), dp(6));
        addView(content, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        update(stories,chats,text,accent,panel,account,showOwnStory,this.myChatId,listener);
    }

    public void update(List<TgStory> nextStories, List<TgChat> nextChats,
                       int text, int accent, int panel, TgAccount account, Listener callback) {
        update(nextStories,nextChats,text,accent,panel,account,showOwnStory,myChatId,callback);
    }

    public void update(List<TgStory> nextStories, List<TgChat> nextChats,
                       int text, int accent, int panel, TgAccount account,
                       boolean showOwnStory, Listener callback) {
        update(nextStories,nextChats,text,accent,panel,account,showOwnStory,myChatId,callback);
    }

    public void update(List<TgStory> nextStories, List<TgChat> nextChats,
                       int text, int accent, int panel, TgAccount account,
                       boolean showOwnStory,long myChatId,Listener callback) {
        listener=callback;
        List<TgStory> safeStories=TdStoryListFilter.ordered(nextStories);
        List<TgChat> safeChats=nextChats==null?new ArrayList<>():new ArrayList<>(nextChats);
        // Do not tear down and recreate avatar views for unrelated chat/account updates.
        // Rebuilding here used to briefly expose the initials while profile photos decoded.
        boolean changed=stories==null||!stories.equals(safeStories)
                ||!sameStoryOwners(chats,safeChats,safeStories)
                ||textColor!=text||accentColor!=accent||panelColor!=panel
                ||this.showOwnStory!=showOwnStory
                ||this.myChatId!=myChatId
                ||!sameOwnAccount(this.account,account);
        textColor=text; accentColor=accent; panelColor=panel;this.account=account;
        this.showOwnStory=showOwnStory;
        this.myChatId=Math.max(0L,myChatId);
        if (!changed) return;
        stories=safeStories;
        chats=safeChats;
        content.removeAllViews();
        if(showOwnStory)addMyStory();
        Set<Long> seen=new HashSet<>();
        for(TgStory story:stories) {
            if(isMyStory(story) || !seen.add(story.getChatId())) continue;
            List<TgStory> group=new ArrayList<>();
            for(TgStory item:stories) if(item.getChatId()==story.getChatId()) group.add(item);
            TgChat owner=findChat(story.getChatId());
            String name=owner==null?story.getOwnerName():owner.getTitle();
            String path=owner==null?"":owner.getAvatarPath();
            boolean viewed=true;
            for(TgStory item:group) if(!item.isViewed()) {viewed=false;break;}
            LinearLayout itemView=new LinearLayout(getContext());
            itemView.setOrientation(LinearLayout.VERTICAL);
            itemView.setGravity(Gravity.CENTER_HORIZONTAL);
            itemView.setPadding(dp(2),0,dp(2),0);
            NativeAvatarView avatar=new NativeAvatarView(getContext(),path,first(name),
                    story.getChatId(),62,false,true,viewed,panelColor);
            itemView.addView(avatar,new LinearLayout.LayoutParams(dp(62),dp(62)));
            TextView label=text(shortName(name),textColor,11,false);
            label.setGravity(Gravity.CENTER);
            label.setIncludeFontPadding(false);
            label.setPadding(0, dp(4), 0, 0);
            label.setSingleLine(true);
            label.setMaxWidth(dp(70));
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            itemView.addView(label,new LinearLayout.LayoutParams(dp(70),LayoutParams.WRAP_CONTENT));
            itemView.setFocusable(true);
            itemView.setClickable(true);
            itemView.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,12f));
            itemView.setContentDescription("История: "+name);
            itemView.setOnClickListener(v->{
                com.dikster.specialgram.anim.SpecialgramAnimations.animateTabSelection(itemView);
                TgStory first=null;
                for(TgStory candidate:group) if(!candidate.isViewed()){first=candidate;break;}
                if(first==null&&!group.isEmpty())first=group.get(0);
                if(first!=null&&listener!=null)listener.onOpenStory(first);
            });
            content.addView(itemView,new LinearLayout.LayoutParams(dp(70),LayoutParams.WRAP_CONTENT));
        }
    }

    private boolean sameOwnAccount(TgAccount a,TgAccount b) {
        if(a==b)return true;
        if(a==null||b==null)return false;
        return safe(a.getName()).equals(safe(b.getName()))
                &&safe(a.getAvatarPath()).equals(safe(b.getAvatarPath()));
    }

    private boolean sameStoryOwners(List<TgChat> a,List<TgChat> b,List<TgStory> currentStories) {
        if(currentStories==null||currentStories.isEmpty())return true;
        for(TgStory story:currentStories) {
            if(story==null)continue;
            TgChat left=findChatIn(a,story.getChatId());
            TgChat right=findChatIn(b,story.getChatId());
            if(left==right)continue;
            if(left==null||right==null)return false;
            if(!safe(left.getTitle()).equals(safe(right.getTitle()))
                    ||!safe(left.getAvatarPath()).equals(safe(right.getAvatarPath())))return false;
        }
        return true;
    }

    private TgChat findChatIn(List<TgChat> source,long id) {
        if(source==null)return null;
        for(TgChat chat:source)if(chat!=null&&chat.getId()==id)return chat;
        return null;
    }

    private String safe(String value){return value==null?"":value;}

    private boolean isMyStory(TgStory story) {
        if (story == null) return false;
        if (myChatId > 0L) return story.getChatId() == myChatId;
        if (account == null) return false;
        String own = account.getName() == null ? "" : account.getName().trim();
        String owner = story.getOwnerName() == null ? "" : story.getOwnerName().trim();
        return !own.isEmpty() && own.equalsIgnoreCase(owner);
    }

    private void addMyStory() {
        TgStory ownStory = null;
        for (TgStory story : stories) {
            if (!isMyStory(story)) continue;
            if (ownStory == null || (!story.isViewed() && ownStory.isViewed())) ownStory = story;
        }
        final TgStory existingStory = ownStory;
        LinearLayout item=new LinearLayout(getContext());
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout circle=new FrameLayout(getContext());
        GradientDrawable ring=new GradientDrawable();
        ring.setColor(panelColor); ring.setShape(GradientDrawable.OVAL);
        boolean hasOwnStory=existingStory!=null;
        ring.setStroke(hasOwnStory?0:dp(2),hasOwnStory?Color.TRANSPARENT:accentColor);
        circle.setBackground(ring);
        String ownName=account==null?"Мой аккаунт":account.getName();
        int ownAvatarSize=hasOwnStory?62:54;
        NativeAvatarView ownAvatar=new NativeAvatarView(getContext(),
                account==null?"":account.getAvatarPath(),first(ownName),0L,ownAvatarSize,
                false,hasOwnStory,hasOwnStory&&existingStory.isViewed(),panelColor);
        circle.addView(ownAvatar,new FrameLayout.LayoutParams(dp(ownAvatarSize),dp(ownAvatarSize),Gravity.CENTER));
        TextView plus=text("+",Color.WHITE,14,true);
        plus.setGravity(Gravity.CENTER);
        GradientDrawable plusBadge=new GradientDrawable();
        plusBadge.setColor(accentColor);
        plusBadge.setShape(GradientDrawable.OVAL);
        plus.setBackground(plusBadge);
        FrameLayout.LayoutParams plusParams=new FrameLayout.LayoutParams(dp(23),dp(23),
                Gravity.RIGHT|Gravity.BOTTOM);
        plusParams.rightMargin=dp(1);
        plusParams.bottomMargin=dp(1);
        circle.addView(plus,plusParams);
        circle.setContentDescription("Добавить историю");
        item.setContentDescription(existingStory == null
                ? "Моя история — добавить фото или видео" : "Открыть мою историю");
        item.addView(circle,new LinearLayout.LayoutParams(dp(62),dp(62)));
        TextView label=text("Моя история",textColor,11,false);
        label.setIncludeFontPadding(false);
        label.setPadding(0, dp(4), 0, 0);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true); label.setMaxWidth(dp(70));
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        item.addView(label);
        item.setFocusable(true);
        item.setClickable(true);
        item.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,12f));
        item.setOnClickListener(v->{
            com.dikster.specialgram.anim.SpecialgramAnimations.animateTabSelection(item);
            if (listener == null) return;
            if (existingStory != null) listener.onOpenStory(existingStory);
            else listener.onPostStory();
        });
        content.addView(item,new LinearLayout.LayoutParams(dp(70),LayoutParams.WRAP_CONTENT));
    }

    private TgChat findChat(long id) {
        for(TgChat chat:chats) if(chat.getId()==id) return chat;
        return null;
    }
    private TextView text(String value,int color,int size,boolean bold) {
        TextView v=new TextView(getContext());v.setText(value==null?"":value);
        v.setTextColor(color);v.setTextSize(size);v.setIncludeFontPadding(false);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return v;
    }
    private String first(String name){return name==null||name.isEmpty()?"?":name.substring(0,1).toUpperCase();}
    private String shortName(String name){return name==null?"":name;}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
