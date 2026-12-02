package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import com.dikster.specialgram.anim.SpecialgramAnimations;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;

/** Virtualized native message history list with grouping, date dividers and pagination. */
public final class NativeMessageListView extends LinearLayout {
    public interface Listener {
        void onLongPress(TgMessage message,View anchor);
        void onReaction(TgMessage message,String emoji);
        default void onDownloadMedia(TgMessage message) { }
        default void onSwipeReply(TgMessage message) { }
        void onLoadOlder();
        default void onDeleteSelected(List<TgMessage> selected) { }
    }

    private final ListView list;
    private final FrameLayout listHost;
    private final FrameLayout jumpButton;
    private final android.widget.TextView jumpArrow;
    private final android.widget.TextView jumpBadge;
    private final MessageAdapter adapter;
    private List<TgMessage> messages=new ArrayList<>();
    private List<String> photoGalleryPaths=java.util.Collections.emptyList();
    private Listener listener;
    private long chatId;
    private boolean searchMode,topTriggered;
    private int searchIndex;
    private int textColor,mutedColor,accentColor,incomingColor,outgoingColor,panelColor;
    private float bubbleRadius;
    private int previousFirstVisible=0;
    private long lastDisplayedMessageId;
    private long pendingAnimatedMessageId;
    private int pendingNewMessages;
    private boolean jumpButtonShown,selectionMode;
    private final Set<Long> selectedMessageIds=new LinkedHashSet<>();
    private final LinearLayout selectionBar;
    private final android.widget.TextView selectionCount;


    public NativeMessageListView(Context context,long chatId,List<TgMessage> messages,
            boolean searchMode,int searchIndex,int text,int muted,int accent,int incoming,
            int outgoing,int panel,float radius,Listener listener){
        super(context);setOrientation(VERTICAL);
        // AbsListView normally steals a horizontal drag once touch slop is crossed,
        // cancelling the row before its swipe-to-reply gesture can finish. Keep
        // horizontal-dominant drags with the message row; vertical drags still scroll.
        list=new ListView(context){
            private float downX,downY;
            private boolean horizontalGesture;
            private final int gestureSlop=ViewConfiguration.get(context).getScaledTouchSlop();
            @Override public boolean onInterceptTouchEvent(MotionEvent event){
                int action=event.getActionMasked();
                if(action==MotionEvent.ACTION_DOWN){
                    downX=event.getX();downY=event.getY();horizontalGesture=false;
                    return super.onInterceptTouchEvent(event);
                }
                if(action==MotionEvent.ACTION_MOVE){
                    float dx=event.getX()-downX,dy=event.getY()-downY;
                    if(Math.abs(dx)>gestureSlop&&Math.abs(dx)>Math.abs(dy)*1.15f)
                        horizontalGesture=true;
                }
                if(horizontalGesture){
                    if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                        horizontalGesture=false;downX=downY=0f;
                    }
                    return false;
                }
                boolean intercepted=super.onInterceptTouchEvent(event);
                if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                    downX=downY=0f;
                }
                return intercepted;
            }
        };
        list.setDivider(null);list.setDividerHeight(0);
        list.setSelector(android.R.color.transparent);
        list.setCacheColorHint(Color.TRANSPARENT);
        list.setBackgroundColor(Color.TRANSPARENT);
        list.setPadding(0,dp(6),0,dp(6));list.setClipToPadding(false);
        adapter=new MessageAdapter();
        list.setAdapter(adapter);

        // Keep the jump-to-latest control above the message list, not over the composer.
        listHost=new FrameLayout(context);
        listHost.setClipChildren(false);
        listHost.setClipToPadding(false);
        listHost.addView(list,new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));

        jumpButton=new FrameLayout(context);
        jumpButton.setFocusable(true);
        jumpButton.setClickable(true);
        jumpButton.setClipChildren(false);
        jumpButton.setClipToPadding(false);
        jumpButton.setContentDescription("Спуститься к последним сообщениям");
        jumpButton.setElevation(dp(6));
        jumpArrow=new android.widget.TextView(context);
        jumpArrow.setText("↓");
        jumpArrow.setTextSize(25);
        jumpArrow.setTypeface(android.graphics.Typeface.create(
                "sans-serif-medium",android.graphics.Typeface.NORMAL));
        jumpArrow.setTextColor(Color.WHITE);
        jumpArrow.setGravity(Gravity.CENTER);
        jumpButton.addView(jumpArrow,new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
        jumpBadge=new android.widget.TextView(context);
        jumpBadge.setTextColor(Color.WHITE);
        jumpBadge.setTextSize(10);
        jumpBadge.setTypeface(android.graphics.Typeface.create(
                "sans-serif-medium",android.graphics.Typeface.NORMAL));
        jumpBadge.setGravity(Gravity.CENTER);
        jumpBadge.setPadding(dp(4),0,dp(4),0);
        android.graphics.drawable.GradientDrawable badgeBackground=
                new android.graphics.drawable.GradientDrawable();
        badgeBackground.setColor(0xFFE04455);
        badgeBackground.setCornerRadius(dp(12));
        jumpBadge.setBackground(badgeBackground);
        FrameLayout.LayoutParams badgeParams=new FrameLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,dp(19),Gravity.TOP|Gravity.RIGHT);
        badgeParams.topMargin=dp(-2);
        badgeParams.rightMargin=dp(-2);
        jumpButton.addView(jumpBadge,badgeParams);
        jumpBadge.setVisibility(GONE);
        jumpButton.setVisibility(GONE);
        jumpButton.setAlpha(0f);
        jumpButton.setScaleX(.88f);
        jumpButton.setScaleY(.88f);
        FrameLayout.LayoutParams jumpParams=new FrameLayout.LayoutParams(
                dp(48),dp(48),Gravity.RIGHT|Gravity.BOTTOM);
        jumpParams.rightMargin=dp(12);
        jumpParams.bottomMargin=dp(12);
        listHost.addView(jumpButton,jumpParams);
        selectionBar=new LinearLayout(context);
        selectionBar.setGravity(Gravity.CENTER_VERTICAL);
        selectionBar.setPadding(dp(16),dp(4),dp(12),dp(4));
        selectionBar.setBackgroundColor(0xFF20242B);
        android.widget.TextView cancelSelection=new android.widget.TextView(context);
        cancelSelection.setText("✕");cancelSelection.setTextSize(20);cancelSelection.setTextColor(Color.WHITE);
        cancelSelection.setGravity(Gravity.CENTER);selectionBar.addView(cancelSelection,new LayoutParams(dp(42),dp(48)));
        selectionCount=new android.widget.TextView(context);
        selectionCount.setTextColor(Color.WHITE);selectionCount.setTextSize(16);
        selectionBar.addView(selectionCount,new LayoutParams(0,dp(48),1f));
        android.widget.TextView deleteSelection=new android.widget.TextView(context);
        deleteSelection.setText("Удалить");deleteSelection.setTextColor(Color.WHITE);
        deleteSelection.setTextSize(14);deleteSelection.setGravity(Gravity.CENTER);
        selectionBar.addView(deleteSelection,new LayoutParams(dp(76),dp(48)));
        selectionBar.setVisibility(GONE);
        addView(selectionBar,new LayoutParams(LayoutParams.MATCH_PARENT,dp(52)));
        cancelSelection.setOnClickListener(v->cancelSelection());
        deleteSelection.setOnClickListener(v->{
            List<TgMessage> selected=new ArrayList<>();
            for(TgMessage item:messages)if(selectedMessageIds.contains(item.getId()))selected.add(item);
            if(!selected.isEmpty()&&listener!=null)listener.onDeleteSelected(selected);
        });
        addView(listHost,new LayoutParams(LayoutParams.MATCH_PARENT,0,1f));
        jumpButton.setOnClickListener(v->{
            pendingNewMessages=0;
            updateJumpButton(isAtBottom());
            scrollToLatest();
        });

        list.setOnScrollListener(new android.widget.AbsListView.OnScrollListener(){
            @Override public void onScrollStateChanged(android.widget.AbsListView view,int state){}
            @Override public void onScroll(android.widget.AbsListView view,int first,int visible,int total){
                if(first>2)topTriggered=false;
                // Trigger pagination as soon as the user reaches the first rows while moving
                // toward older messages. Do not depend on a particular fling/scroll callback.
                if(first<=2 && first<previousFirstVisible && !topTriggered
                        && !NativeMessageListView.this.searchMode && total>0){
                    topTriggered=true;
                    if(NativeMessageListView.this.listener!=null)
                        NativeMessageListView.this.listener.onLoadOlder();
                }
                previousFirstVisible=first;
                updateJumpButton(total<=0||isAtBottom());
            }
        });
        update(chatId,messages,searchMode,searchIndex,text,muted,accent,incoming,outgoing,panel,radius,listener);
    }

    public void update(long newChatId,List<TgMessage> values,boolean searching,int index,
            int text,int muted,int accent,int incoming,int outgoing,int panel,float radius,
            Listener callback){
        listener=callback;
        boolean chatChanged=chatId!=newChatId;
        boolean styleChanged=textColor!=text||mutedColor!=muted||accentColor!=accent
                ||incomingColor!=incoming||outgoingColor!=outgoing||panelColor!=panel
                ||bubbleRadius!=radius;
        boolean listChanged=values==null?!messages.isEmpty():!messages.equals(values);
        // Message text/status edits (including each 40 ms animated-send step) must not
        // force ListView back to the last row. That repeated setSelection causes the
        // just-sent bubble to visibly jump as its height changes.
        boolean structureChanged=values==null ? !messages.isEmpty()
                : values.size()!=messages.size();
        if (!structureChanged && values!=null) {
            for (int i=0;i<values.size();i++) {
                if (values.get(i).getId()!=messages.get(i).getId()) {
                    structureChanged=true;
                    break;
                }
            }
        }
        // During gradual sending, only the newest message text changes every 40 ms.
        // Track a single changed row so the ListView does not rebind every visible bubble.
        int changedContentIndex=-1;
        if(!structureChanged&&values!=null){
            for(int i=0;i<values.size();i++){
                if(!values.get(i).equals(messages.get(i))){
                    if(changedContentIndex>=0){changedContentIndex=-2;break;}
                    changedContentIndex=i;
                }
            }
        }
        boolean modeChanged=searchMode!=searching;
        int oldFirst=list.getFirstVisiblePosition();
        long anchorId=oldFirst>=0&&oldFirst<messages.size()?messages.get(oldFirst).getId():0L;
        View firstChild=list.getChildAt(0);
        int oldTop=firstChild==null?0:firstChild.getTop();
        // Check the actual last row's pixel position, not only its adapter index.
        // ListView can report the last position visible while that row is still clipped.
        boolean wasAtBottom=isAtBottom();
        boolean olderHistoryPrepended=isOlderHistoryPrepend(values);
        long previousLastMessageId=lastDisplayedMessageId;
        int appendedWhileAway=0;
        if(!chatChanged&&!wasAtBottom&&previousLastMessageId!=0L&&values!=null){
            int previousLastIndex=-1;
            for(int i=0;i<values.size();i++){
                if(values.get(i).getId()==previousLastMessageId){previousLastIndex=i;break;}
            }
            if(previousLastIndex>=0&&previousLastIndex<values.size()-1)
                appendedWhileAway=values.size()-previousLastIndex-1;
        }
        long nextLastMessageId=values==null||values.isEmpty()?0L:values.get(values.size()-1).getId();
        chatId=newChatId;searchMode=searching;searchIndex=index;
        textColor=text;mutedColor=muted;accentColor=accent;incomingColor=incoming;
        outgoingColor=outgoing;panelColor=panel;bubbleRadius=radius;
        if(styleChanged)jumpButton.setBackground(SpecialgramUi.ripple(getContext(),0x33FFFFFF,
                panelColor,24f));
        if(values!=null)messages=new ArrayList<>(values);else messages.clear();
        refreshPhotoGallery();
        if(chatChanged){
            topTriggered=false;previousFirstVisible=0;
            pendingAnimatedMessageId=0L;
            pendingNewMessages=0;
        }else{
            if(appendedWhileAway>0)pendingNewMessages=Math.min(999,pendingNewMessages+appendedWhileAway);
            if(nextLastMessageId!=lastDisplayedMessageId){
                pendingAnimatedMessageId=wasAtBottom&&lastDisplayedMessageId!=0L&&nextLastMessageId!=0L
                        ?nextLastMessageId:0L;
            }
        }
        lastDisplayedMessageId=nextLastMessageId;
        if(structureChanged||styleChanged||modeChanged||chatChanged){
            adapter.notifyDataSetChanged();
            // Restore scroll only when rows were inserted/removed/reordered or the
            // conversation/style changed. Content-only edits keep the current viewport.
            list.post(()->{
                if(messages.isEmpty())return;
                if(searchMode&&searchIndex>=0&&searchIndex<messages.size()){
                    list.setSelection(searchIndex);
                }else if(chatChanged){
                    // A newly opened conversation always starts at its newest message.
                    scrollToBottomImmediately();
                }else if(wasAtBottom){
                    // Keep the newest edge pinned when a new message arrives or history
                    // is extended while the user was already at the bottom.
                    scrollToBottomImmediately();
                }else{
                    // Older pages are prepended. Restore the exact first visible message
                    // and its pixel offset so loading history cannot teleport the viewport.
                    int anchorIndex=-1;
                    if(anchorId!=0L) for(int i=0;i<messages.size();i++) {
                        if(messages.get(i).getId()==anchorId){anchorIndex=i;break;}
                    }
                    if(anchorIndex<0)anchorIndex=Math.min(oldFirst,messages.size()-1);
                    list.setSelectionFromTop(anchorIndex,oldTop);
                }
                updateJumpButton(isAtBottom());
            });
        }else if(listChanged){
            if(changedContentIndex>=0){
                int firstVisible=list.getFirstVisiblePosition();
                View visibleRow=list.getChildAt(changedContentIndex-firstVisible);
                if(visibleRow instanceof MessageRow){
                    MessageRow row=(MessageRow)visibleRow;
                    row.update(changedContentIndex);
                    row.requestLayout();
                    row.invalidate();
                }
            }else{
                adapter.notifyDataSetChanged();
            }
        }else if(searching&&index>=0&&index<messages.size()&&index!=list.getSelectedItemPosition()){
            list.setSelection(index);
        }
    }

    public void beginSelection(TgMessage initial){
        selectionMode=true;selectedMessageIds.clear();
        if(initial!=null)selectedMessageIds.add(initial.getId());
        refreshSelectionUi();adapter.notifyDataSetChanged();
    }
    public void cancelSelection(){
        selectionMode=false;selectedMessageIds.clear();
        refreshSelectionUi();adapter.notifyDataSetChanged();
    }
    public boolean isSelectionMode(){return selectionMode;}
    private void toggleSelected(TgMessage message){
        if(message==null)return;
        if(!selectedMessageIds.add(message.getId()))selectedMessageIds.remove(message.getId());
        refreshSelectionUi();adapter.notifyDataSetChanged();
    }
    private void refreshSelectionUi(){
        selectionBar.setVisibility(selectionMode?VISIBLE:GONE);
        selectionCount.setText(selectedMessageIds.size()+" выбрано");
    }

    /** Align the final message to the bottom without an animated jump from the middle. */
    private void scrollToBottomImmediately(){
        list.post(()->{
            if(messages.isEmpty())return;
            int last=messages.size()-1;
            list.setSelection(last);
            // Wait for ListView to measure the selected row, then align its lower edge
            // with the viewport. This also handles variable-height text and media rows.
            list.post(()->{
                if(messages.isEmpty())return;
                int finalPosition=messages.size()-1;
                int childIndex=finalPosition-list.getFirstVisiblePosition();
                View finalRow=childIndex>=0?list.getChildAt(childIndex):null;
                if(finalRow!=null){
                    int top=list.getHeight()-list.getPaddingBottom()-finalRow.getHeight();
                    list.setSelectionFromTop(finalPosition,Math.max(list.getPaddingTop(),top));
                }else{
                    list.setSelection(finalPosition);
                }
                updateJumpButton(isAtBottom());
            });
        });
    }

    /** Smoothly return to the newest messages when the user explicitly taps the down button. */
    public void scrollToLatest(){
        list.post(()->{
            if(messages.isEmpty())return;
            list.smoothScrollToPosition(messages.size()-1);
            list.postDelayed(()->updateJumpButton(isAtBottom()),180L);
        });
    }

    private boolean isOlderHistoryPrepend(List<TgMessage> next){
        if(next==null||messages.isEmpty()||next.size()<=messages.size())return false;
        int offset=next.size()-messages.size();
        for(int i=0;i<messages.size();i++){
            TgMessage oldMessage=messages.get(i);
            TgMessage newMessage=next.get(i+offset);
            if(oldMessage==null||newMessage==null||oldMessage.getId()!=newMessage.getId())
                return false;
        }
        return true;
    }

    private boolean isAtBottom(){
        if(messages.isEmpty())return true;
        int lastVisible=list.getLastVisiblePosition();
        if(lastVisible<messages.size()-1)return false;
        int childIndex=lastVisible-list.getFirstVisiblePosition();
        View lastChild=list.getChildAt(childIndex);
        return lastChild==null||lastChild.getBottom()<=list.getHeight()-list.getPaddingBottom();
    }

    private void updateJumpButton(boolean atBottom){
        if(jumpButton==null)return;
        if(atBottom)pendingNewMessages=0;
        if(pendingNewMessages>0){
            jumpBadge.setText(pendingNewMessages>99?"99+":String.valueOf(pendingNewMessages));
            jumpBadge.setVisibility(VISIBLE);
            jumpButton.setContentDescription("Спуститься к последним сообщениям. Новых сообщений: "+pendingNewMessages);
        }else{
            jumpBadge.setVisibility(GONE);
            jumpButton.setContentDescription("Спуститься к последним сообщениям");
        }
        if(atBottom&&jumpButtonShown){
            jumpButtonShown=false;
            jumpButton.animate().cancel();
            jumpButton.animate().alpha(0f).scaleX(.88f).scaleY(.88f)
                    .setDuration(150L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f))
                    .withEndAction(()->{
                        if(!jumpButtonShown&&isAtBottom())jumpButton.setVisibility(GONE);
                    }).start();
        }else if(!atBottom&&!jumpButtonShown){
            jumpButtonShown=true;
            jumpButton.animate().cancel();
            jumpButton.setVisibility(VISIBLE);
            jumpButton.setAlpha(0f);
            jumpButton.setScaleX(.88f);
            jumpButton.setScaleY(.88f);
            jumpButton.animate().alpha(1f).scaleX(1f).scaleY(1f)
                    .setDuration(190L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f))
                    .withLayer().start();
        }
    }

    private final class MessageAdapter extends BaseAdapter {
        @Override public int getCount(){return messages.size();}
        @Override public TgMessage getItem(int position){return messages.get(position);}
        @Override public long getItemId(int position){return getItem(position).getId();}
        @Override public boolean hasStableIds(){return true;}
        @Override public View getView(int position,View convertView,android.view.ViewGroup parent){
            boolean created = !(convertView instanceof MessageRow);
            MessageRow row=created?new MessageRow(getContext()):(MessageRow)convertView;
            row.update(position);
            if(pendingAnimatedMessageId!=0L
                    &&messages.get(position).getId()==pendingAnimatedMessageId){
                SpecialgramAnimations.animateMessageIn(row);
                pendingAnimatedMessageId=0L;
            }
            return row;
        }
    }

    private final class MessageRow extends LinearLayout {
        private final FrameLayout dateHolder;
        private final View gap;
        private final NativeMessageBubbleView bubble;
        private final FrameLayout bubbleHolder;
        private final android.widget.TextView replyHint;
        private final android.widget.TextView selectionCheck;
        private final View selectionTouchOverlay;
        private final int swipeTouchSlop;
        private float swipeStartX,swipeStartY;
        private boolean swipeActive;
        private android.view.VelocityTracker swipeVelocity;
        private TgMessage boundMessage;
        MessageRow(Context context){
            super(context);setOrientation(VERTICAL);
            swipeTouchSlop=ViewConfiguration.get(context).getScaledTouchSlop();
            setPadding(dp(6),0,dp(6),0);
            dateHolder=new FrameLayout(context);
            addView(dateHolder,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
            gap=new View(context);addView(gap,new LayoutParams(1,dp(6)));
            bubbleHolder=new FrameLayout(context);
            replyHint=new android.widget.TextView(context);
            replyHint.setText("↩");
            replyHint.setTextSize(21);
            replyHint.setTextColor(accentColor);
            replyHint.setGravity(Gravity.CENTER);
            replyHint.setAlpha(0f);
            FrameLayout.LayoutParams replyHintParams=new FrameLayout.LayoutParams(
                    dp(42),dp(42),Gravity.LEFT|Gravity.CENTER_VERTICAL);
            bubbleHolder.addView(replyHint,replyHintParams);
            bubble=new NativeMessageBubbleView(context,messages.get(0),
                    Color.WHITE,0xFFD0D5DB,accentColor,incomingColor,outgoingColor,panelColor,
                    bubbleRadius,false,false,null);
            bubbleHolder.addView(bubble,new FrameLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
            selectionTouchOverlay=new View(context);
            selectionTouchOverlay.setBackgroundColor(Color.TRANSPARENT);
            selectionTouchOverlay.setVisibility(GONE);
            bubbleHolder.addView(selectionTouchOverlay,new FrameLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
            selectionTouchOverlay.setOnClickListener(v->{if(boundMessage!=null)toggleSelected(boundMessage);});
            selectionCheck=new android.widget.TextView(context);
            selectionCheck.setTextSize(17);selectionCheck.setTextColor(Color.WHITE);
            selectionCheck.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams checkParams=new FrameLayout.LayoutParams(dp(28),dp(28),
                    Gravity.LEFT|Gravity.CENTER_VERTICAL);
            checkParams.leftMargin=dp(2);
            bubbleHolder.addView(selectionCheck,checkParams);
            selectionCheck.setOnClickListener(v->{if(boundMessage!=null)toggleSelected(boundMessage);});
            addView(bubbleHolder,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent event){
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                if(swipeVelocity!=null)swipeVelocity.recycle();
                swipeVelocity=android.view.VelocityTracker.obtain();
                swipeVelocity.addMovement(event);
                swipeStartX=event.getX();swipeStartY=event.getY();swipeActive=false;
                return false;
            }
            if(action==MotionEvent.ACTION_MOVE&&!swipeActive){
                if(swipeVelocity!=null)swipeVelocity.addMovement(event);
                float dx=event.getX()-swipeStartX,dy=event.getY()-swipeStartY;
                if(dx>swipeTouchSlop*1.5f&&dx>Math.abs(dy)*1.2f){
                    swipeActive=true;
                    // Keep the gesture after the row has claimed it, even if an
                    // ancestor is a scrolling container.
                    requestDisallowInterceptTouchEvent(true);
                    return true;
                }
            }
            if((action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)&&!swipeActive)
                recycleSwipeVelocity();
            return swipeActive;
        }
        @Override public boolean onTouchEvent(MotionEvent event){
            int action=event.getActionMasked();
            if(swipeVelocity!=null)swipeVelocity.addMovement(event);
            if(action==MotionEvent.ACTION_MOVE&&swipeActive){
                float dx=Math.max(0f,event.getX()-swipeStartX);
                float resisted=Math.min(dp(76),dx*.82f);
                bubble.setTranslationX(resisted);
                replyHint.setAlpha(Math.min(1f,resisted/dp(64)));
                return true;
            }
            if(action==MotionEvent.ACTION_UP&&swipeActive){
                float dx=event.getX()-swipeStartX,velocityX=0f;
                if(swipeVelocity!=null){swipeVelocity.computeCurrentVelocity(1000);velocityX=swipeVelocity.getXVelocity();}
                bubble.animate().translationX(0f).alpha(1f).setDuration(190L)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(.55f)).withLayer().start();
                replyHint.animate().alpha(0f).setDuration(150L).withLayer().start();
                if((dx>=dp(64)||(dx>=dp(30)&&velocityX>=850f))&&boundMessage!=null&&listener!=null){
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    listener.onSwipeReply(boundMessage);
                }
                swipeActive=false;recycleSwipeVelocity();return true;
            }
            if(action==MotionEvent.ACTION_CANCEL&&swipeActive){
                bubble.animate().translationX(0f).alpha(1f).setDuration(160L).withLayer().start();
                replyHint.animate().alpha(0f).setDuration(140L).withLayer().start();
                swipeActive=false;recycleSwipeVelocity();return true;
            }
            if(action==MotionEvent.ACTION_CANCEL){recycleSwipeVelocity();}
            return swipeActive||super.onTouchEvent(event);
        }
        private void recycleSwipeVelocity(){
            if(swipeVelocity!=null){swipeVelocity.recycle();swipeVelocity=null;}
        }
        @Override protected void onDetachedFromWindow(){
            recycleSwipeVelocity();
            swipeActive=false;
            bubble.animate().cancel();
            bubble.setTranslationX(0f);bubble.setAlpha(1f);
            replyHint.animate().cancel();replyHint.setAlpha(0f);
            super.onDetachedFromWindow();
        }
        void update(int position){
            TgMessage message=messages.get(position);
            boolean rebound=boundMessage!=null&&boundMessage.getId()!=message.getId();
            if(rebound||swipeActive||bubble.getTranslationX()!=0f){
                // Recycled message rows must not carry a reply drag, velocity history,
                // or an unfinished spring animation into a different message.
                recycleSwipeVelocity();
                swipeActive=false;
                bubble.animate().cancel();
                replyHint.animate().cancel();
                bubble.setTranslationX(0f);bubble.setAlpha(1f);
                replyHint.setTranslationX(0f);replyHint.setAlpha(0f);
            }
            boundMessage=message;
            boolean selected=selectedMessageIds.contains(message.getId());
            selectionCheck.setVisibility(selectionMode?VISIBLE:GONE);
            selectionTouchOverlay.setVisibility(selectionMode?VISIBLE:GONE);
            selectionCheck.setText(selected?"✓":"");
            android.graphics.drawable.GradientDrawable checkBg=new android.graphics.drawable.GradientDrawable();
            checkBg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            checkBg.setColor(selected?accentColor:0x66000000);
            checkBg.setStroke(dp(1),selected?accentColor:0xFFB8C0CC);
            selectionCheck.setBackground(checkBg);
            FrameLayout.LayoutParams bubbleParams=(FrameLayout.LayoutParams)bubble.getLayoutParams();
            bubbleParams.leftMargin=selectionMode?dp(34):0;
            bubble.setLayoutParams(bubbleParams);
            FrameLayout.LayoutParams overlayParams=(FrameLayout.LayoutParams)selectionTouchOverlay.getLayoutParams();
            overlayParams.leftMargin=selectionMode?dp(34):0;
            selectionTouchOverlay.setLayoutParams(overlayParams);
            replyHint.setTextColor(accentColor);
            TgMessage previous=position>0?messages.get(position-1):null;
            TgMessage next=position+1<messages.size()?messages.get(position+1):null;
            boolean startsDay=!searchMode&&(previous==null||!NativeTextRows.isSameMessageDay(previous.getDate(),message.getDate()));
            boolean groupedPrevious=previous!=null&&sameSender(previous,message)
                    &&NativeTextRows.isSameMessageDay(previous.getDate(),message.getDate())
                    &&message.getDate()-previous.getDate()<300;
            boolean groupedNext=next!=null&&sameSender(message,next)
                    &&NativeTextRows.isSameMessageDay(next.getDate(),message.getDate())
                    &&next.getDate()-message.getDate()<300;
            if(startsDay){
                dateHolder.setVisibility(VISIBLE);
                dateHolder.removeAllViews();
                dateHolder.addView(NativeTextRows.messageDateDivider(getContext(),message.getDate(),panelColor));
            }else{dateHolder.setVisibility(GONE);dateHolder.removeAllViews();}
            long elapsed = previous == null ? Long.MAX_VALUE
                    : Math.max(0L, (long) message.getDate() - (long) previous.getDate());
            gap.setLayoutParams(new LayoutParams(1, dp(elapsed <= 300L ? 3 : 10)));
            NativeMessageBubbleView.Listener rowListener = new NativeMessageBubbleView.Listener() {
                @Override public void onLongPress(View anchor) {
                    if(!selectionMode)beginSelection(message);
                }
                @Override public void onReaction(String emoji) {
                    if (listener != null) listener.onReaction(message, emoji);
                }
                @Override public void onDownloadMedia(){
                    if(listener!=null)listener.onDownloadMedia(message);
                }
            };
            String currentPhotoPath=photoPathOf(message);
            bubble.setPhotoGallery(photoGalleryPaths,photoGalleryPaths.indexOf(currentPhotoPath));
            // Incoming bubbles stay dark in every app theme, so their text must remain light
            // even when the surrounding interface follows Android's light appearance.
            bubble.update(message,Color.WHITE,0xFFD0D5DB,accentColor,incomingColor,outgoingColor,
                    panelColor,bubbleRadius,groupedPrevious,groupedNext,rowListener);
        }
    }

    private boolean sameSender(TgMessage first,TgMessage second){
        if(first==null||second==null||first.getOutgoing()!=second.getOutgoing())return false;
        long firstSender=first.getSenderId(),secondSender=second.getSenderId();
        // Never merge unknown authors: this matters for older cached group history.
        return firstSender!=0L&&firstSender==secondSender;
    }

    private void refreshPhotoGallery(){
        java.util.LinkedHashSet<String> paths=new java.util.LinkedHashSet<>();
        for(TgMessage item:messages){
            String path=photoPathOf(item);
            if(!path.isEmpty()&&new java.io.File(path).isFile())paths.add(path);
        }
        List<String> next=new ArrayList<>(paths);
        if(!next.equals(photoGalleryPaths))
            photoGalleryPaths=java.util.Collections.unmodifiableList(next);
    }

    private static String photoPathOf(TgMessage item){
        if(item==null)return "";
        String path=item.getPhotoPath();
        if(path==null||path.trim().isEmpty()){
            if("photo".equals(item.getMediaKind()))path=item.getMediaPath();
        }
        return path==null?"":path.trim();
    }

    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
