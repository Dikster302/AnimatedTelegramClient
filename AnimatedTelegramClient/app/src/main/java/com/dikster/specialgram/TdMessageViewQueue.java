package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Batches read acknowledgements to avoid one ViewMessages request per incoming update. */
public final class TdMessageViewQueue implements AutoCloseable {
    public interface Callback { void onResult(TdApi.Object result); void onError(TdApi.Error error); }
    public interface Requester { void send(TdApi.Function<?> function,Callback callback); }

    private static final int BATCH_SIZE=100,MAX_SEEN_PER_CHAT=2048,MAX_RETRIES=5;
    private static final long COALESCE_MS=180L,REQUEST_GAP_MS=300L,MAX_BACKOFF_MS=900_000L;
    private static final Pattern RETRY_AFTER=Pattern.compile("(?:retry after\\s+|FLOOD_WAIT_)(\\d+)",Pattern.CASE_INSENSITIVE);
    private final Requester requester;
    private final ScheduledExecutorService scheduler=Executors.newSingleThreadScheduledExecutor(r->{
        Thread thread=new Thread(r,"specialgram-message-views");thread.setDaemon(true);return thread;
    });
    private final LinkedHashMap<Long,ArrayDeque<Long>> pending=new LinkedHashMap<>();
    private final Map<Long,LinkedHashSet<Long>> seen=new HashMap<>();
    private final Map<Long,ArrayDeque<Long>> seenOrder=new HashMap<>();
    private boolean scheduled,inFlight,closed;
    private final Map<String,Integer> retryCounts=new HashMap<>();
    private String activeKey;
    private long activeChat;
    private long[] activeIds;
    private int activeRetries;

    public TdMessageViewQueue(Requester requester){
        if(requester==null)throw new IllegalArgumentException("requester == null");
        this.requester=requester;
    }

    public void enqueue(long chatId,long[] messageIds){
        if(messageIds==null||messageIds.length==0)return;
        boolean shouldSchedule;
        synchronized(this){
            if(closed||chatId<=0)return;
            LinkedHashSet<Long> chatSeen=seen.computeIfAbsent(chatId,k->new LinkedHashSet<>());
            ArrayDeque<Long> order=seenOrder.computeIfAbsent(chatId,k->new ArrayDeque<>());
            ArrayDeque<Long> queue=pending.computeIfAbsent(chatId,k->new ArrayDeque<>());
            for(long id:messageIds){
                if(id<=0||!chatSeen.add(id))continue;
                order.addLast(id);queue.addLast(id);
                while(order.size()>MAX_SEEN_PER_CHAT){Long expired=order.removeFirst();chatSeen.remove(expired);}
            }
            if(queue.isEmpty())pending.remove(chatId);
            shouldSchedule=!pending.isEmpty()&&!scheduled&&!inFlight;
        }
        if(shouldSchedule)scheduleSend(COALESCE_MS);
    }

    private void scheduleSend(long delay){
        synchronized(this){
            if(closed||scheduled||inFlight||pending.isEmpty())return;
            scheduled=true;
        }
        try{
            scheduler.schedule(this::sendNext,delay,TimeUnit.MILLISECONDS);
        }catch(RuntimeException rejected){
            synchronized(this){scheduled=false;}
        }
    }

    private void sendNext(){
        final long chatId;final long[] ids;
        synchronized(this){
            scheduled=false;
            if(closed||inFlight||pending.isEmpty())return;
            Map.Entry<Long,ArrayDeque<Long>> entry=pending.entrySet().iterator().next();
            chatId=entry.getKey();ArrayDeque<Long> queue=entry.getValue();
            int count=Math.min(BATCH_SIZE,queue.size());ids=new long[count];
            for(int i=0;i<count;i++)ids[i]=queue.removeFirst();
            if(queue.isEmpty())pending.remove(chatId);
            inFlight=true;activeChat=chatId;activeIds=ids;activeKey=chatId+":"+ids[0]+":"+ids[ids.length-1];activeRetries=retryCounts.getOrDefault(activeKey,0);
        }
        sendActive();
    }

    private void sendActive(){
        final long chatId;final long[] ids;
        synchronized(this){if(closed||!inFlight)return;chatId=activeChat;ids=activeIds;}
        try {
            requester.send(new TdApi.ViewMessages(chatId,ids,null,true),new Callback(){
                @Override public void onResult(TdApi.Object result){
                    complete(REQUEST_GAP_MS,false,!(result instanceof TdApi.Ok));
                }
                @Override public void onError(TdApi.Error error){
                    boolean retry=error!=null&&(error.code==429||error.code==420||error.code==408||error.code>=500);
                    long delay=retry?retryDelay(error.message,activeRetries+1):REQUEST_GAP_MS;
                    complete(delay,retry,true);
                }
            });
        } catch (RuntimeException failure) {
            complete(REQUEST_GAP_MS,false,true);
        }
    }

    private void complete(long delay,boolean retry,boolean failed){
        synchronized(this){
            if(closed){inFlight=false;return;}
            if(retry&&activeRetries<MAX_RETRIES){
                activeRetries++;retryCounts.put(activeKey,activeRetries);
                ArrayDeque<Long> queue=pending.computeIfAbsent(activeChat,k->new ArrayDeque<>());
                for(int i=activeIds.length-1;i>=0;i--)queue.addFirst(activeIds[i]);
            }else{
                if(retry||failed){
                    LinkedHashSet<Long> chatSeen=seen.get(activeChat);
                    if(chatSeen!=null)for(long id:activeIds)chatSeen.remove(id);
                    ArrayDeque<Long> order=seenOrder.get(activeChat);
                    if(order!=null)order.removeIf(id->{for(long active:activeIds)if(active==id)return true;return false;});
                }
                activeRetries=0;retryCounts.remove(activeKey);
            }
            inFlight=false;activeIds=null;activeKey=null;
        }
        scheduleSend(delay);
    }

    private long retryDelay(String message,int attempt){
        if(message!=null){
            Matcher matcher=RETRY_AFTER.matcher(message);
            if(matcher.find())try{
                long seconds=Long.parseLong(matcher.group(1));
                long serverDelay=seconds>Long.MAX_VALUE/1_000L
                        ?Long.MAX_VALUE:seconds*1_000L;
                return Math.max(1_000L,serverDelay);
            }catch(NumberFormatException ignored){}
        }
        return Math.min(MAX_BACKOFF_MS,1_000L<<Math.min(attempt,10));
    }

    @Override public synchronized void close(){
        closed=true;pending.clear();seen.clear();seenOrder.clear();retryCounts.clear();activeIds=null;activeKey=null;
        scheduler.shutdownNow();
    }
}
