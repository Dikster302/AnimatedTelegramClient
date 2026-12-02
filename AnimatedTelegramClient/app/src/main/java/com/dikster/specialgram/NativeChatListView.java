package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.HapticFeedbackConstants;
import android.view.Gravity;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.ListView;
import java.util.ArrayList;
import java.util.List;

/** Virtualized native chat list backed by Java chat rows and TDLib action callbacks. */
public final class NativeChatListView extends LinearLayout {
    public interface Listener {
        void onOpen(TgChat chat);
        void onArchive(TgChat chat);
        default void onDeleteChat(TgChat chat) { }
        default void onMoveChatToFolder(TgChat chat) { }
        void onTogglePinned(TgChat chat);
        default void onTogglePinned(TgChat chat,int folderId,boolean currentlyPinned){onTogglePinned(chat);}
        void onToggleUnread(TgChat chat);
        void onToggleMute(TgChat chat);
        void onPreview(TgChat chat);
        void onRevealArchive();
    }

    private final ListView list;
    private final ChatAdapter adapter;
    private List<TgChat> chats=new ArrayList<>();
    private Listener listener;
    private boolean compact;
    private TgChatFolder selectedFolder;
    private int textColor,mutedColor,accentColor,panelColor;

    public NativeChatListView(Context context,List<TgChat> chats,boolean compact,
            int text,int muted,int accent,int panel,TgChatFolder selectedFolder,Listener listener){
        super(context);setOrientation(VERTICAL);
        list=new ListView(context);list.setDivider(null);list.setDividerHeight(0);
        list.setSelector(android.R.color.transparent);list.setCacheColorHint(Color.TRANSPARENT);
        list.setPadding(0,0,0,dp(8));list.setClipToPadding(false);
        adapter=new ChatAdapter();list.setAdapter(adapter);
        addView(list,new LayoutParams(LayoutParams.MATCH_PARENT,0,1f));
        update(chats,compact,text,muted,accent,panel,selectedFolder,listener);
    }

    /** True when the chat list is scrolled away from its top edge. */
    @Override public boolean canScrollVertically(int direction){
        return list.canScrollVertically(direction);
    }

    /** Adds scrollable space below the final row so it rests above the overlaid navigation. */
    public void setBottomSafeInset(int insetPx){
        int bottom=dp(8)+Math.max(0,insetPx);
        if(list.getPaddingBottom()!=bottom)
            list.setPadding(list.getPaddingLeft(),list.getPaddingTop(),list.getPaddingRight(),bottom);
    }

    public void update(List<TgChat> values,boolean compact,int text,int muted,int accent,
                       int panel,TgChatFolder selectedFolder,Listener callback){
        listener=callback;
        boolean folderStateChanged=this.selectedFolder!=selectedFolder;
        this.selectedFolder=selectedFolder;
        boolean styleChanged=this.compact!=compact||textColor!=text||mutedColor!=muted
                ||accentColor!=accent||panelColor!=panel;
        List<TgChat> next=values==null?new ArrayList<>():new ArrayList<>(values);
        boolean dataChanged=!chats.equals(next);
        int oldFirst=list.getFirstVisiblePosition();
        long oldTopChatId=chats.isEmpty()?0L:chats.get(0).getId();
        long anchorId=oldFirst>=0&&oldFirst<chats.size()?chats.get(oldFirst).getId():0L;
        View firstChild=list.getChildAt(0);
        int oldTop=firstChild==null?0:firstChild.getTop();
        boolean wasEmpty=chats.isEmpty();
        boolean wasAtBottom=wasEmpty||list.getLastVisiblePosition()>=chats.size()-2;
        this.compact=compact;textColor=text;mutedColor=muted;accentColor=accent;panelColor=panel;
        boolean newTopArrived=oldFirst==0&&!next.isEmpty()&&next.get(0).getId()!=oldTopChatId;
        if(dataChanged)chats=next;
        if(dataChanged||styleChanged||folderStateChanged){
            adapter.notifyDataSetChanged();
            list.post(()->{
                if(chats.isEmpty())return;
                if(wasEmpty||newTopArrived){list.setSelection(0);return;}
                if(wasAtBottom){list.setSelection(chats.size()-1);return;}
                int anchor=-1;
                if(anchorId!=0L)for(int i=0;i<chats.size();i++)if(chats.get(i).getId()==anchorId){anchor=i;break;}
                if(anchor<0)anchor=Math.min(oldFirst,chats.size()-1);
                list.setSelectionFromTop(anchor,oldTop);
            });
        }
    }

    private String configuredLeftSwipeAction(){
        return getContext().getSharedPreferences("appearance",Context.MODE_PRIVATE)
                .getString("chatSwipeLeftAction","archive");
    }

    private String leftSwipeActionLabel(TgChat chat,boolean pinnedInCurrentList){
        String action=configuredLeftSwipeAction();
        if("delete".equals(action))return "Удалить";
        if("folder".equals(action))return "Сменить папку";
        if("pin".equals(action))return pinnedInCurrentList?"Открепить":"Закрепить";
        return chat!=null&&chat.getArchived()?"Из архива":"В архив";
    }

    private int leftSwipeActionColor(){
        String action=configuredLeftSwipeAction();
        if("delete".equals(action))return 0xFFE05A5A;
        if("pin".equals(action))return 0xFF2E9D72;
        return 0xFF3390EC;
    }

    private void performLeftSwipeAction(TgChat chat,int folderId,boolean pinnedInCurrentList){
        if(chat==null||listener==null)return;
        String action=configuredLeftSwipeAction();
        if("delete".equals(action))listener.onDeleteChat(chat);
        else if("folder".equals(action))listener.onMoveChatToFolder(chat);
        else if("pin".equals(action))listener.onTogglePinned(chat,folderId,pinnedInCurrentList);
        else listener.onArchive(chat);
    }

    private final class ChatAdapter extends BaseAdapter {
        @Override public int getCount(){return chats.size();}
        @Override public Object getItem(int position){return chats.get(position);}
        @Override public long getItemId(int position){return chats.get(position).getId();}
        @Override public boolean hasStableIds(){return true;}
        @Override public View getView(int position,View convertView,android.view.ViewGroup parent){
            ChatItemView item=convertView instanceof ChatItemView?(ChatItemView)convertView:new ChatItemView(getContext(),chats.get(position));
            item.update(chats.get(position));
            return item;
        }
    }

    private final class ChatItemView extends LinearLayout {
        private final NativeChatRowView row;
        private final FrameLayout swipeFrame;
        private final TextView swipeHint;
        private final View divider;
        private float swipeStartX,swipeStartY;
        private boolean swipeActive,archivePullCandidate,archivePullActive,archiveRevealed;
        private int currentFolderId;
        private boolean pinnedInCurrentList;
        private android.view.VelocityTracker swipeVelocity;
        private final int touchSlop;
        ChatItemView(Context context,TgChat initial){
            super(context);setOrientation(VERTICAL);
            touchSlop=ViewConfiguration.get(context).getScaledTouchSlop();
            swipeFrame=new FrameLayout(context);
            swipeHint=new TextView(context);
            swipeHint.setTextColor(Color.WHITE);
            swipeHint.setTextSize(13);
            swipeHint.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                    android.graphics.Typeface.NORMAL));
            swipeHint.setGravity(Gravity.CENTER_VERTICAL);
            swipeHint.setVisibility(GONE);
            swipeHint.setClickable(false);
            swipeHint.setOnClickListener(v->{
                TgChat current=(TgChat)getTag();
                if(archiveRevealed&&current!=null&&listener!=null){
                    archiveRevealed=false;
                    performLeftSwipeAction(current,currentFolderId,pinnedInCurrentList);
                    closeSwipeAction();
                }
            });
            swipeFrame.addView(swipeHint,new FrameLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
            row=new NativeChatRowView(context,initial,compact,textColor,mutedColor,accentColor,panelColor,
                    null,null,null,null,null,null);
            swipeFrame.addView(row,new FrameLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
            addView(swipeFrame,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
            divider=new View(context);
            LayoutParams dividerParams=new LayoutParams(LayoutParams.MATCH_PARENT,dp(1));
            dividerParams.leftMargin=dp(94);
            addView(divider,dividerParams);
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent event){
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                if(swipeVelocity!=null)swipeVelocity.recycle();
                swipeVelocity=android.view.VelocityTracker.obtain();
                swipeVelocity.addMovement(event);
                swipeStartX=event.getX();swipeStartY=event.getY();swipeActive=false;
                // The screen-level gesture owns archive reveal so it can apply the
                // same long-pull threshold and release hint as Telegram.
                archivePullCandidate=false;archivePullActive=false;
                return false;
            }
            if(event.getActionMasked()==MotionEvent.ACTION_MOVE){
                if(swipeVelocity!=null)swipeVelocity.addMovement(event);
                float dx=event.getX()-swipeStartX,dy=event.getY()-swipeStartY;
                if(archivePullCandidate&&dy>touchSlop*1.5f&&dy>Math.abs(dx)*1.2f){
                    archivePullActive=true;archivePullCandidate=false;
                    if(listener!=null)listener.onRevealArchive();
                    return true;
                }
                if(Math.abs(dx)>touchSlop*2&&Math.abs(dx)>Math.abs(dy)*1.25f){
                    swipeActive=true;return true;
                }
            }
            int action=event.getActionMasked();
            if((action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)
                    &&!swipeActive&&!archivePullActive){
                archivePullCandidate=false;
                recycleSwipeVelocity();
            }
            return false;
        }
        @Override public boolean onTouchEvent(MotionEvent event){
            if(swipeVelocity!=null)swipeVelocity.addMovement(event);
            if(archivePullActive){
                if(event.getActionMasked()==MotionEvent.ACTION_UP
                        ||event.getActionMasked()==MotionEvent.ACTION_CANCEL){
                    archivePullActive=false;archivePullCandidate=false;
                    recycleSwipeVelocity();
                }
                return true;
            }
            if(event.getActionMasked()==MotionEvent.ACTION_MOVE&&swipeActive){
                float dx=event.getX()-swipeStartX;
                float limit=dp(92);
                float resisted=Math.signum(dx)*Math.min(limit,Math.abs(dx)*0.82f);
                row.setTranslationX(resisted);
                if(Math.abs(resisted)>dp(8)){
                    swipeHint.setVisibility(VISIBLE);
                    TgChat hintChat=(TgChat)getTag();
                    swipeHint.setText(dx<0
                            ?(hintChat!=null&&hintChat.getArchived()?"Из архива":"В архив")
                            :(hintChat!=null&&hintChat.isMarkedAsUnread()?"Прочитано":"Непрочитано"));
                    swipeHint.setGravity((dx<0?Gravity.RIGHT:Gravity.LEFT)|Gravity.CENTER_VERTICAL);
                    swipeHint.setPadding(dx<0?0:dp(24),0,dx<0?dp(24):0,0);
                    swipeHint.setBackgroundColor(dx<0?leftSwipeActionColor():0xFF2E9D72);
                    swipeHint.setAlpha(Math.min(1f,Math.abs(resisted)/dp(48)));
                }
                row.setAlpha(1f-Math.min(0.08f,Math.abs(resisted)/limit*0.08f));
                return true;
            }
            if(event.getActionMasked()==MotionEvent.ACTION_UP&&swipeActive){
                float dx=event.getX()-swipeStartX,velocityX=0f;
                if(swipeVelocity!=null){swipeVelocity.computeCurrentVelocity(1000);velocityX=swipeVelocity.getXVelocity();}
                TgChat current=(TgChat)getTag();
                // A left swipe must be deliberate before the configured archive action
                // fires. A short drag only reveals the tappable action, as in Telegram.
                if((dx<=-dp(104)||(dx<=-dp(46)&&velocityX<=-1200f))&&current!=null&&listener!=null){
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    archiveRevealed=false;
                    performLeftSwipeAction(current,currentFolderId,pinnedInCurrentList);
                    closeSwipeAction();
                }else if(dx<=-dp(30)&&current!=null){
                    // Leave a clear, tappable configured swipe action exposed, like Telegram's
                    // swipe-action affordance; a short swipe no longer silently snaps away.
                    archiveRevealed=true;
                    // Cancel a previous hide animation before exposing the action again.
                    swipeHint.animate().cancel();
                    row.animate().cancel();
                    // closeSwipeAction() disables the exposed action. Re-enable it every
                    // time a later swipe reveals the control, including recycled rows.
                    swipeHint.setEnabled(true);
                    swipeHint.setClickable(true);
                    swipeHint.setText(leftSwipeActionLabel(current,pinnedInCurrentList));
                    swipeHint.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
                    swipeHint.setPadding(0,0,dp(16),0);
                    swipeHint.setClickable(true);
                    row.animate().translationX(-dp(104)).alpha(1f).setDuration(180L)
                            .setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f)).withLayer().start();
                    swipeHint.setVisibility(VISIBLE);
                    swipeHint.setAlpha(1f);
                }else if((dx>=dp(72)||(dx>=dp(30)&&velocityX>=900f))&&current!=null&&listener!=null){
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    listener.onToggleUnread(current);
                    closeSwipeAction();
                }else closeSwipeAction();
                swipeActive=false;archivePullCandidate=false;recycleSwipeVelocity();return true;
            }
            if(event.getActionMasked()==MotionEvent.ACTION_CANCEL){
                if(!archiveRevealed)closeSwipeAction();
                swipeActive=false;archivePullCandidate=false;recycleSwipeVelocity();return true;
            }
            return swipeActive||super.onTouchEvent(event);
        }
        private void recycleSwipeVelocity(){
            if(swipeVelocity!=null){swipeVelocity.recycle();swipeVelocity=null;}
        }
        @Override protected void onDetachedFromWindow(){
            recycleSwipeVelocity();
            swipeActive=false;archivePullCandidate=false;archivePullActive=false;archiveRevealed=false;
            row.animate().cancel();row.setTranslationX(0f);row.setAlpha(1f);
            swipeHint.animate().cancel();swipeHint.setTranslationX(0f);swipeHint.setAlpha(1f);
            swipeHint.setVisibility(GONE);swipeHint.setClickable(false);
            super.onDetachedFromWindow();
        }
        private void closeSwipeAction(){
            archiveRevealed=false;
            swipeHint.setClickable(false);
            row.animate().translationX(0f).alpha(1f).setDuration(180L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).withLayer().start();
            swipeHint.animate().alpha(0f).setDuration(140L).withEndAction(()->{
                swipeHint.setVisibility(GONE);swipeHint.setAlpha(1f);
            }).start();
        }
        void update(TgChat chat){
            Object previous=getTag();
            boolean recycledForAnotherChat=previous instanceof TgChat
                    &&((TgChat)previous).getId()!=chat.getId();
            // A ListView may rebind a row while its close animation is still running.
            // Reset the complete swipe presentation when the row changes identity so
            // an archived/revealed offset can never leak onto a different conversation.
            if(recycledForAnotherChat||archiveRevealed||swipeActive||archivePullActive
                    ||row.getTranslationX()!=0f||swipeHint.getVisibility()!=GONE){
                archiveRevealed=false;swipeActive=false;archivePullCandidate=false;archivePullActive=false;
                row.animate().cancel();row.setTranslationX(0f);row.setAlpha(1f);
                swipeHint.animate().cancel();swipeHint.setTranslationX(0f);
                swipeHint.setAlpha(1f);swipeHint.setVisibility(GONE);
                swipeHint.setClickable(false);swipeHint.setEnabled(false);recycleSwipeVelocity();
            }
            setTag(chat);
            boolean pinnedInCurrentList=selectedFolder==null?chat.isPinned():selectedFolder.isChatPinned(chat.getId());
            int currentFolderId=selectedFolder==null?0:selectedFolder.getId();
            this.currentFolderId=currentFolderId;
            this.pinnedInCurrentList=pinnedInCurrentList;
            row.update(chat,compact,textColor,mutedColor,accentColor,panelColor,
                    ()->{if(listener!=null)listener.onOpen(chat);},
                    ()->{if(listener!=null)listener.onArchive(chat);},
                    ()->{if(listener!=null)listener.onTogglePinned(chat,currentFolderId,pinnedInCurrentList);},
                    ()->{if(listener!=null)listener.onToggleUnread(chat);},
                    ()->{if(listener!=null)listener.onToggleMute(chat);},
                    ()->{if(listener!=null)listener.onPreview(chat);},pinnedInCurrentList);
            divider.setBackgroundColor(Color.TRANSPARENT);
        }
    }

    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
