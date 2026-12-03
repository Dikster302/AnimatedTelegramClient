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

/** Virtualized native message history list with grouping, date dividers and pagination. */
public final class NativeMessageListView extends LinearLayout {
    public interface Listener {
        void onLongPress(TgMessage message);
        void onReaction(TgMessage message,String emoji);
        default void onDownloadMedia(TgMessage message) { }
        default void onSwipeReply(TgMessage message) { }
        void onLoadOlder();
    }

    private final ListView list;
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
        list.setPadding(0,dp(8),0,dp(8));list.setClipToPadding(false);
        adapter=new MessageAdapter();
        list.setAdapter(adapter);
        addView(list,new LayoutParams(LayoutParams.MATCH_PARENT,0,1f));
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
        View lastChild=list.getChildAt(list.getChildCount()-1);
        // Being able to see the last row is not the same as being at the bottom:
        // the row may be only partly visible while the user is reading older content.
        // Treat the list as bottom-pinned only when the last row is fully in the viewport.
        int bottomTolerance=Math.max(1,Math.round(2f*getResources().getDisplayMetrics().density));
        boolean wasAtBottom=messages.isEmpty()||(list.getLastVisiblePosition()>=messages.size()-1
                &&lastChild!=null&&lastChild.getBottom()<=list.getHeight()-list.getPaddingBottom()+bottomTolerance);
        long nextLastMessageId=values==null||values.isEmpty()?0L:values.get(values.size()-1).getId();
        chatId=newChatId;searchMode=searching;searchIndex=index;
        textColor=text;mutedColor=muted;accentColor=accent;incomingColor=incoming;
        outgoingColor=outgoing;panelColor=panel;bubbleRadius=radius;
        if(values!=null)messages=new ArrayList<>(values);else messages.clear();
        refreshPhotoGallery();
        if(chatChanged){
            topTriggered=false;previousFirstVisible=0;
            pendingAnimatedMessageId=0L;
        }else if(nextLastMessageId!=lastDisplayedMessageId){
            pendingAnimatedMessageId=wasAtBottom&&lastDisplayedMessageId!=0L&&nextLastMessageId!=0L
                    ?nextLastMessageId:0L;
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
                }else if(chatChanged||wasAtBottom){
                    list.setSelection(messages.size()-1);
                }else{
                    int anchorIndex=-1;
                    if(anchorId!=0L) for(int i=0;i<messages.size();i++) {
                        if(messages.get(i).getId()==anchorId){anchorIndex=i;break;}
                    }
                    if(anchorIndex<0)anchorIndex=Math.min(oldFirst,messages.size()-1);
                    list.setSelectionFromTop(anchorIndex,oldTop);
                }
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

    /** Keep the newest message visible when the composer receives focus or the IME opens. */
    public void scrollToLatest(){
        list.post(()->{
            if(messages.isEmpty())return;
            list.setSelection(messages.size()-1);
            list.post(()->{
                if(!messages.isEmpty())list.setSelection(messages.size()-1);
            });
        });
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
        private final int swipeTouchSlop;
        private float swipeStartX,swipeStartY;
        private boolean swipeActive;
        private android.view.VelocityTracker swipeVelocity;
        private TgMessage boundMessage;
        MessageRow(Context context){
            super(context);setOrientation(VERTICAL);
            swipeTouchSlop=ViewConfiguration.get(context).getScaledTouchSlop();
            setPadding(dp(10),0,dp(10),0);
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
                @Override public void onLongPress() {
                    if (listener != null) listener.onLongPress(message);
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
