package com.dikster.specialgram;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.media.AudioManager;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.drinkless.tdlib.TdApi;

import io.github.pytgcalls.NetworkInfo;
import io.github.pytgcalls.NTgCalls;
import io.github.pytgcalls.media.AudioDescription;
import io.github.pytgcalls.media.DeviceInfo;
import io.github.pytgcalls.media.Frame;
import io.github.pytgcalls.media.MediaDescription;
import io.github.pytgcalls.media.MediaDevices;
import io.github.pytgcalls.media.MediaSource;
import io.github.pytgcalls.media.StreamMode;
import io.github.pytgcalls.media.StreamDevice;
import io.github.pytgcalls.media.StreamStatus;
import io.github.pytgcalls.media.VideoDescription;
import io.github.pytgcalls.p2p.Protocol;
import io.github.pytgcalls.p2p.RTCServer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/** Bridges TDLib call signaling to the native NTgCalls media transport. */
public final class TdCallController {
    public interface Requester {
        void send(TdApi.Function<?> function,Consumer<TdApi.Object> result,Consumer<TdApi.Error> error);
    }
    public interface Listener {
        void onState(TgCallState state);
        void onError(String message);
    }

    private final Context app;
    private final AudioManager audioManager;
    private final AudioManager.OnAudioFocusChangeListener audioFocusListener=this::onAudioFocusChanged;
    private final Requester requester;
    private final Listener listener;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService mediaExecutor=Executors.newSingleThreadExecutor(r->{
        Thread thread=new Thread(r,"specialgram-voip");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<Long,Integer> callIdByUser=new ConcurrentHashMap<>();
    private final Map<Integer,Long> userByCallId=new ConcurrentHashMap<>();
    private final Set<Long> preparedUsers=ConcurrentHashMap.newKeySet();
    private final Set<Long> connectionStartedUsers=ConcurrentHashMap.newKeySet();
    private final Set<Long> failingUsers=ConcurrentHashMap.newKeySet();
    private final Set<Long> creatingUsers=ConcurrentHashMap.newKeySet();
    private final Map<Long,List<DeviceInfo>> camerasByUser=new ConcurrentHashMap<>();
    private final Map<Long,String> microphonesByUser=new ConcurrentHashMap<>();
    private final Map<Long,Integer> cameraIndexByUser=new ConcurrentHashMap<>();
    private final AtomicBoolean closed=new AtomicBoolean(false);
    private final AtomicLong lastRemoteFrameAt=new AtomicLong();
    private final AtomicLong lastLocalFrameAt=new AtomicLong();
    private final AtomicLong callSessionToken=new AtomicLong();
    private volatile NTgCalls engine;
    private volatile TdApi.Call activeCall;
    private volatile TgCallState state;
    private volatile long connectedAt;
    private volatile boolean hangupRequested;
    private volatile Ringtone ringtone;

    public TdCallController(Context context,Requester requester,Listener listener){
        app=context.getApplicationContext();
        audioManager=(AudioManager)app.getSystemService(Context.AUDIO_SERVICE);
        this.requester=requester;
        this.listener=listener;
    }

    private void executeMedia(Runnable task){
        try{mediaExecutor.execute(task);}
        catch(java.util.concurrent.RejectedExecutionException ignored){ }
    }

    public TgCallState getState(){return state;}

    private void startRinging(){
        main.post(()->{
            TgCallState current=state;
            if(closed.get()||current==null||current.outgoing||current.connected)return;
            if(audioManager!=null&&audioManager.getRingerMode()!=AudioManager.RINGER_MODE_NORMAL)return;
            Ringtone existing=ringtone;
            if(existing!=null&&existing.isPlaying())return;
            try{
                Uri uri=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
                if(uri==null)uri=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                if(uri==null)return;
                Ringtone next=RingtoneManager.getRingtone(app,uri);
                if(next==null)return;
                next.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                if(Build.VERSION.SDK_INT>=28)next.setLooping(true);
                ringtone=next;
                next.play();
            }catch(RuntimeException ignored){ringtone=null;}
        });
    }

    private void stopRinging(){
        main.post(()->{
            Ringtone current=ringtone;
            ringtone=null;
            if(current!=null)try{if(current.isPlaying())current.stop();}catch(RuntimeException ignored){ }
        });
    }

    private void onAudioFocusChanged(int focusChange){
        if(focusChange!=AudioManager.AUDIOFOCUS_LOSS
                &&focusChange!=AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                &&focusChange!=AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)return;
        TgCallState current=state;
        if(closed.get()||current==null||!current.connected||current.muted)return;
        try{
            executeMedia(()->{
                try{
                    NTgCalls media=engine;
                    if(media==null)return;
                    media.mute(current.userId);
                    main.post(()->{
                        TgCallState latest=state;
                        if(latest!=null&&latest.userId==current.userId&&!latest.muted)
                            publish(latest.withMuted(true));
                    });
                }catch(Exception error){notifyError(message(error));}
            });
        }catch(java.util.concurrent.RejectedExecutionException ignored){ }
    }

    public void start(long userId,boolean video){
        if(userId<=0L||closed.get())return;
        if(state!=null){
            notifyError("Завершите текущий звонок перед началом нового");
            return;
        }
        hangupRequested=false;
        connectedAt=0L;
        final long session=callSessionToken.incrementAndGet();
        publish(new TgCallState(-1,userId,true,video,false,false,false,
                "Подготовка звонка…",""));
        executeMedia(()->{
            try{
                prepareMedia(userId,video);
                if(closed.get()||hangupRequested){
                    stopMedia(userId);
                    main.post(()->{
                        TgCallState latest=state;
                        if(latest!=null&&latest.userId==userId&&latest.callId<=0)finish(userId);
                    });
                    return;
                }
                TdApi.CallProtocol tdProtocol=localProtocol();
                creatingUsers.add(userId);
                if(closed.get()||hangupRequested||session!=callSessionToken.get()){
                    creatingUsers.remove(userId);
                    stopMedia(userId);
                    main.post(()->finish(userId));
                    return;
                }
                requester.send(new TdApi.CreateCall(userId,tdProtocol,video),result->{
                    creatingUsers.remove(userId);
                    if(closed.get()||session!=callSessionToken.get()){
                        if(result instanceof TdApi.CallId)
                            requester.send(new TdApi.DiscardCall(((TdApi.CallId)result).id,
                                    false,"",0,video,0L),null,null);
                        return;
                    }
                    if(result instanceof TdApi.CallId){
                        int callId=((TdApi.CallId)result).id;
                        callIdByUser.put(userId,callId);
                        userByCallId.put(callId,userId);
                        TdApi.Call latest=activeCall;
                        TgCallState current=state;
                        if(latest==null||latest.id!=callId){
                            if(current!=null&&current.userId==userId)
                                publish(new TgCallState(callId,userId,true,video,current.connected,
                                        current.muted,current.speaker,current.status,current.error,
                                        current.remoteVideoFrame,current.remoteVideoRotation,
                                        current.localVideoFrame,current.localVideoRotation,
                                        current.connectedAtElapsedRealtime));
                            else if(!hangupRequested)
                                publish(new TgCallState(callId,userId,true,video,false,false,false,
                                        "Вызов…",""));
                        }
                        if(hangupRequested)discard(callId,userId);
                    }else if(hangupRequested){
                        main.post(()->{
                            TgCallState latest=state;
                            if(latest!=null&&latest.userId==userId)finish(userId);
                        });
                    }else fail(userId,"Telegram не вернул идентификатор звонка");
                },error->{
                    creatingUsers.remove(userId);
                    if(closed.get()||session!=callSessionToken.get())return;
                    if(hangupRequested){
                        main.post(()->{
                            TgCallState latest=state;
                            if(latest!=null&&latest.userId==userId)finish(userId);
                        });
                    }else fail(userId,errorText(error));
                });
            }catch(Exception error){
                creatingUsers.remove(userId);
                if(hangupRequested){
                    main.post(()->{
                        TgCallState latest=state;
                        if(latest!=null&&latest.userId==userId)finish(userId);
                    });
                }else fail(userId,message(error));
            }
        });
    }

    public void accept(int callId){
        if(closed.get())return;
        stopRinging();
        TdApi.Call call=activeCall;
        if(call==null||call.id!=callId||call.isOutgoing||!(call.state instanceof TdApi.CallStatePending))return;
        long userId=call.userId;
        publish(copyState("Подготовка звонка…",false,""));
        executeMedia(()->{
            try{
                if(closed.get()||hangupRequested){stopMedia(userId);return;}
                prepareMedia(userId,call.isVideo);
                if(closed.get()||hangupRequested){stopMedia(userId);return;}
                TdApi.CallProtocol protocol=localProtocol();
                requester.send(new TdApi.AcceptCall(callId,protocol),result->{
                    if(result instanceof TdApi.Error)fail(userId,errorText((TdApi.Error)result));
                },error->fail(userId,errorText(error)));
            }catch(Exception error){
                fail(userId,message(error));
            }
        });
    }

    public void decline(){
        if(closed.get())return;
        stopRinging();
        TgCallState current=state;
        if(current==null)return;
        if(current.callId>0)discard(current.callId,current.userId);
        else cancelPendingCall(current);
    }

    public void hangUp(){
        if(closed.get())return;
        stopRinging();
        TgCallState current=state;
        if(current==null)return;
        if(current.callId<=0)cancelPendingCall(current);
        else discard(current.callId,current.userId);
    }

    private void cancelPendingCall(TgCallState current){
        if(closed.get())return;
        hangupRequested=true;
        publish(copyState("Отмена звонка…",false,current.error));
        executeMedia(()->{
            stopMedia(current.userId);
            main.post(()->{
                TgCallState latest=state;
                if(latest!=null&&latest.userId==current.userId&&latest.callId<=0
                        &&!creatingUsers.contains(current.userId))
                    finish(current.userId);
            });
        });
    }

    public void toggleMute(){
        if(closed.get())return;
        TgCallState current=state;
        if(current==null||!current.connected)return;
        boolean next=!current.muted;
        executeMedia(()->{
            try{
                NTgCalls media=engine;
                if(media==null)return;
                if(next)media.mute(current.userId);else media.unmute(current.userId);
                main.post(()->{
                    TgCallState latest=state;
                    if(latest!=null&&latest.userId==current.userId)publish(latest.withMuted(next));
                });
            }catch(Exception error){notifyError(message(error));}
        });
    }

    public void switchCamera(){
        if(closed.get())return;
        TgCallState current=state;
        if(current==null||!current.video||!current.connected)return;
        executeMedia(()->{
            try{
                NTgCalls media=engine;
                List<DeviceInfo> cameras=camerasByUser.get(current.userId);
                String microphone=microphonesByUser.get(current.userId);
                if(media==null||cameras==null||cameras.size()<2||microphone==null){
                    notifyError("На устройстве нет второй камеры");
                    return;
                }
                int previous=cameraIndexByUser.getOrDefault(current.userId,0);
                int next=(previous+1)%cameras.size();
                DeviceInfo camera=cameras.get(next);
                if(camera==null||camera.metadata==null||camera.metadata.isEmpty()){
                    notifyError("Выбранная камера недоступна");
                    return;
                }
                media.setStreamSources(current.userId,StreamMode.CAPTURE,
                        new MediaDescription(new AudioDescription(MediaSource.DEVICE,
                                microphone,false,48000,2),null,
                                new VideoDescription(MediaSource.DEVICE,camera.metadata,false,640,480,15),null));
                cameraIndexByUser.put(current.userId,next);
            }catch(Exception error){notifyError(message(error));}
        });
    }

    public void setSpeaker(boolean enabled){
        if(closed.get())return;
        TgCallState current=state;
        if(current==null)return;
        try{
            if(audioManager!=null)audioManager.setSpeakerphoneOn(enabled);
            publish(current.withSpeaker(enabled));
        }catch(RuntimeException error){notifyError(message(error));}
    }

    public boolean handle(TdApi.Object update){
        if(closed.get())return true;
        if(update instanceof TdApi.UpdateCall){
            onCall(((TdApi.UpdateCall)update).call);
            return true;
        }
        if(update instanceof TdApi.UpdateNewCallSignalingData){
            TdApi.UpdateNewCallSignalingData signaling=(TdApi.UpdateNewCallSignalingData)update;
            Long userId=userByCallId.get(signaling.callId);
            if(userId!=null){
                byte[] data=signaling.data==null?new byte[0]:signaling.data.clone();
                executeMedia(()->{
                    try{
                        NTgCalls media=engine;
                        if(media!=null)media.sendSignalingData(userId,data);
                    }catch(Exception error){notifyError(message(error));}
                });
            }
            return true;
        }
        return false;
    }

    private void onCall(TdApi.Call call){
        if(call==null)return;
        TdApi.Call previous=activeCall;
        if(previous==null){
            TgCallState pending=state;
            if(pending!=null&&pending.userId!=call.userId){
                if(call.state instanceof TdApi.CallStatePending)
                    requester.send(new TdApi.DiscardCall(call.id,false,"",0,call.isVideo,0L),null,null);
                return;
            }
            if(pending==null&&!(call.state instanceof TdApi.CallStatePending))return;
            if(pending==null)callSessionToken.incrementAndGet();
            activeCall=call;
            callIdByUser.put(call.userId,call.id);
            userByCallId.put(call.id,call.userId);
            if(pending==null)publish(new TgCallState(call.id,call.userId,call.isOutgoing,call.isVideo,false,
                    false,false,call.isOutgoing?"Вызов…":"Входящий звонок",""));
            else publish(new TgCallState(call.id,call.userId,call.isOutgoing,call.isVideo,
                    pending.connected,pending.muted,pending.speaker,pending.status,pending.error,
                    pending.remoteVideoFrame,pending.remoteVideoRotation,
                    pending.localVideoFrame,pending.localVideoRotation,pending.connectedAtElapsedRealtime));
        }else if(previous.id!=call.id){
            if(call.state instanceof TdApi.CallStatePending)
                requester.send(new TdApi.DiscardCall(call.id,false,"",0,call.isVideo,0L),null,null);
            return;
        }
        activeCall=call;
        callIdByUser.put(call.userId,call.id);
        userByCallId.put(call.id,call.userId);
        if(hangupRequested){
            if(call.state instanceof TdApi.CallStateDiscarded
                    ||call.state instanceof TdApi.CallStateError){
                finish(call.userId);
                return;
            }
            if(call.state instanceof TdApi.CallStateHangingUp){
                publish(copyState("Завершение звонка…",false,""));
                return;
            }
            TgCallState latest=state;
            if(latest==null||!latest.status.startsWith("Завершение"))
                discard(call.id,call.userId);
            return;
        }
        if(call.state instanceof TdApi.CallStatePending){
            publish(copyState(call.isOutgoing?"Вызов…":"Входящий звонок",false,""));
            if(!call.isOutgoing)startRinging();
        }else if(call.state instanceof TdApi.CallStateReady){
            stopRinging();
            TdApi.CallStateReady ready=(TdApi.CallStateReady)call.state;
            publish(copyState("Соединение…",false,""));
            if(connectionStartedUsers.add(call.userId))
                executeMedia(()->connectReady(call,ready));
        }else if(call.state instanceof TdApi.CallStateHangingUp){
            stopRinging();
            publish(copyState("Завершение звонка…",false,""));
        }else if(call.state instanceof TdApi.CallStateDiscarded){
            stopRinging();
            finish(call.userId);
        }else if(call.state instanceof TdApi.CallStateError){
            stopRinging();
            TdApi.Error error=((TdApi.CallStateError)call.state).error;
            fail(call.userId,errorText(error));
        }
    }

    private void prepareMedia(long userId) throws Exception{
        prepareMedia(userId,false);
    }

    @SuppressLint("MissingPermission")
    private void prepareMedia(long userId,boolean video) throws Exception{
        NTgCalls media=engine;
        if(media==null){
            media=new NTgCalls();
            engine=media;
            media.setRemoteSourceChangeCallback((chatId,source)->{
                if(closed.get()||source==null||source.device!=StreamDevice.CAMERA
                        ||source.state==StreamStatus.ACTIVE)return;
                long session=callSessionToken.get();
                main.post(()->{
                    TgCallState latest=state;
                    if(session==callSessionToken.get()&&latest!=null
                            &&latest.userId==chatId&&latest.video&&latest.remoteVideoFrame!=null)
                        publish(latest.withVideoFrame(null,0));
                });
            });
            media.setFrameCallback((chatId,mode,device,frames)->{
                if(closed.get()||hangupRequested||device!=StreamDevice.CAMERA
                        ||frames==null||frames.isEmpty())return;
                final long frameSession=callSessionToken.get();
                TgCallState current=state;
                if(current==null||!current.video||current.userId!=chatId)return;
                long now=SystemClock.elapsedRealtime();
                AtomicLong frameClock;
                long minimumInterval;
                if(mode==StreamMode.CAPTURE){
                    frameClock=lastLocalFrameAt;
                    minimumInterval=250L;
                }else if(mode==StreamMode.PLAYBACK){
                    frameClock=lastRemoteFrameAt;
                    minimumInterval=125L;
                }else return;
                long previous=frameClock.get();
                if(now-previous<minimumInterval||!frameClock.compareAndSet(previous,now))return;
                Frame frame=frames.get(frames.size()-1);
                Bitmap decoded=decodeI420(frame);
                if(decoded==null)return;
                int rotation=frame.frameData==null?0:frame.frameData.rotation;
                Bitmap output=decoded;
                if(rotation!=0){
                    Bitmap rotated=rotateBitmap(decoded,rotation);
                    if(rotated!=decoded)rotation=0;
                    output=rotated;
                }
                final Bitmap frameBitmap=output;
                final int frameRotation=rotation;
                final boolean localFrame=mode==StreamMode.CAPTURE;
                main.post(()->{
                    TgCallState latest=state;
                    if(closed.get()||hangupRequested||frameSession!=callSessionToken.get()
                            ||latest==null||latest.userId!=chatId||!latest.video){
                        if(!frameBitmap.isRecycled())frameBitmap.recycle();
                        return;
                    }
                    if(localFrame)publish(latest.withLocalVideoFrame(frameBitmap,frameRotation));
                    else publish(latest.withVideoFrame(frameBitmap,frameRotation));
                });
            });
            media.setSignalingDataCallback((chatId,data)->{
                if(closed.get())return;
                Integer callId=callIdByUser.get(chatId);
                if(callId!=null){
                    byte[] copy=data==null?new byte[0]:data.clone();
                    requester.send(new TdApi.SendCallSignalingData(callId,copy),null,error->notifyError(errorText(error)));
                }
            });
            media.setConnectionChangeCallback((chatId,info)->{
                if(closed.get()||info==null||info.kind!=NetworkInfo.Kind.NORMAL)return;
                if(info.state==NetworkInfo.State.CONNECTED){
                    main.post(()->markConnected(chatId));
                }else if(info.state==NetworkInfo.State.FAILED
                        ||info.state==NetworkInfo.State.TIMEOUT){
                    fail(chatId,"Не удалось установить соединение");
                }else if(info.state==NetworkInfo.State.CLOSED&&!hangupRequested){
                    fail(chatId,"Соединение было закрыто");
                }
            });
        }
        if(preparedUsers.contains(userId))return;
        try{
            media.createP2PCall(userId);
            MediaDevices devices=NTgCalls.getMediaDevices();
            if(devices==null||devices.microphone==null||devices.microphone.isEmpty())
                throw new IllegalStateException("Не найден микрофон");
            DeviceInfo microphone=devices.microphone.get(0);
            if(microphone==null||microphone.metadata==null||microphone.metadata.isEmpty())
                throw new IllegalStateException("Микрофон недоступен");
            VideoDescription cameraSource=null;
            if(video){
                if(devices.camera==null||devices.camera.isEmpty())
                    throw new IllegalStateException("Камера недоступна");
                DeviceInfo camera=null;
                for(DeviceInfo candidate:devices.camera){
                    if(candidate==null)continue;
                    if(camera==null)camera=candidate;
                    String cameraName=candidate.name==null?"":
                            candidate.name.toLowerCase(java.util.Locale.ROOT);
                    if(cameraName.contains("front")||cameraName.contains("user")){
                        camera=candidate;
                        break;
                    }
                }
                if(camera==null||camera.metadata==null||camera.metadata.isEmpty())
                    throw new IllegalStateException("Камера недоступна");
                cameraSource=new VideoDescription(MediaSource.DEVICE,camera.metadata,false,640,480,15);
                camerasByUser.put(userId,new ArrayList<>(devices.camera));
                cameraIndexByUser.put(userId,devices.camera.indexOf(camera));
            }
            microphonesByUser.put(userId,microphone.metadata);
            media.setStreamSources(userId,StreamMode.CAPTURE,
                    new MediaDescription(new AudioDescription(MediaSource.DEVICE,
                            microphone.metadata,false,48000,2),null,cameraSource,null));
            if(video){
                VideoDescription remoteCamera=new VideoDescription(MediaSource.EXTERNAL,"",false,640,480,15);
                media.setStreamSources(userId,StreamMode.PLAYBACK,
                        new MediaDescription(null,null,remoteCamera,null));
            }
            if(audioManager!=null){
                audioManager.setMode(AudioManager.MODE_IN_COMMUNICATION);
                audioManager.setSpeakerphoneOn(false);
                audioManager.requestAudioFocus(audioFocusListener,AudioManager.STREAM_VOICE_CALL,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
            }
            preparedUsers.add(userId);
        }catch(Exception error){
            preparedUsers.remove(userId);
            microphonesByUser.remove(userId);
            camerasByUser.remove(userId);
            cameraIndexByUser.remove(userId);
            try{media.stop(userId);}catch(Exception ignored){ }
            throw error;
        }
    }

    private Protocol nativeProtocol(){
        Protocol protocol=NTgCalls.getProtocol();
        if(protocol==null)throw new IllegalStateException("VoIP-модуль не предоставил протокол");
        return protocol;
    }

    private TdApi.CallProtocol localProtocol(){
        Protocol protocol=nativeProtocol();
        List<String> versions=protocol.libraryVersions==null
                ?Collections.emptyList():protocol.libraryVersions;
        return new TdApi.CallProtocol(protocol.udpP2P,protocol.udpReflector,
                protocol.minLayer,protocol.maxLayer,versions.toArray(new String[0]));
    }

    private void connectReady(TdApi.Call call,TdApi.CallStateReady ready){
        try{
            if(closed.get()||hangupRequested){stopMedia(call.userId);return;}
            prepareMedia(call.userId,call.isVideo);
            if(closed.get()||hangupRequested){stopMedia(call.userId);return;}
            NTgCalls media=engine;
            if(media==null)throw new IllegalStateException("VoIP-модуль не запущен");
            media.skipExchange(call.userId,ready.encryptionKey,call.isOutgoing);
            List<RTCServer> servers=new ArrayList<>();
            if(ready.servers!=null)for(TdApi.CallServer server:ready.servers){
                if(server==null)continue;
                String username=null,password=null;
                boolean turn=false,stun=false,tcp=false;
                byte[] peerTag=null;
                if(server.type instanceof TdApi.CallServerTypeWebrtc){
                    TdApi.CallServerTypeWebrtc webrtc=(TdApi.CallServerTypeWebrtc)server.type;
                    username=webrtc.username;password=webrtc.password;
                    turn=webrtc.supportsTurn;stun=webrtc.supportsStun;
                }else if(server.type instanceof TdApi.CallServerTypeTelegramReflector){
                    TdApi.CallServerTypeTelegramReflector reflector=
                            (TdApi.CallServerTypeTelegramReflector)server.type;
                    tcp=reflector.isTcp;peerTag=reflector.peerTag;
                }else continue;
                servers.add(new RTCServer(server.id,
                        server.ipAddress==null?"":server.ipAddress,
                        server.ipv6Address==null?"":server.ipv6Address,
                        server.port,username,password,turn,stun,tcp,peerTag));
            }
            if(servers.isEmpty())throw new IllegalStateException("Telegram не предоставил серверы звонка");
            List<String> versions=ready.protocol==null||ready.protocol.libraryVersions==null
                    ?Collections.emptyList():Arrays.asList(ready.protocol.libraryVersions);
            if(versions.isEmpty()){
                List<String> localVersions=nativeProtocol().libraryVersions;
                if(localVersions!=null)versions=new ArrayList<>(localVersions);
            }
            if(versions.isEmpty())throw new IllegalStateException("Нет совместимых версий VoIP-протокола");
            media.connectP2P(call.userId,servers,versions,ready.allowP2p);
        }catch(Exception error){
            fail(call.userId,message(error));
        }
    }

    private void markConnected(long userId){
        TgCallState current=state;
        if(hangupRequested||current==null||current.userId!=userId||connectedAt>0L)return;
        connectedAt=SystemClock.elapsedRealtime();
        publish(current.withStatus("В разговоре",true).withConnectedAt(connectedAt));
    }

    private void discard(int callId,long userId){
        TgCallState current=state;
        hangupRequested=true;
        if(closed.get()){
            requester.send(new TdApi.DiscardCall(callId,false,"",0,
                    current!=null&&current.video,0L),null,null);
            return;
        }
        if(current!=null)publish(copyState("Завершение звонка…",false,current.error));
        int duration=connectedAt<=0L?0:(int)Math.min(Integer.MAX_VALUE,
                Math.max(0L,(SystemClock.elapsedRealtime()-connectedAt)/1000L));
        boolean video=current!=null&&current.video;
        requester.send(new TdApi.DiscardCall(callId,false,"",duration,video,0L),result->{},error->main.post(()->{
            TgCallState latest=state;
            if(latest==null||latest.callId!=callId||!latest.status.startsWith("Завершение"))return;
            publish(new TgCallState(latest.callId,latest.userId,latest.outgoing,latest.video,
                    false,latest.muted,latest.speaker,"Не удалось завершить звонок",
                    errorText(error),latest.remoteVideoFrame,latest.remoteVideoRotation,
                    latest.localVideoFrame,latest.localVideoRotation,latest.connectedAtElapsedRealtime));
        }));
        executeMedia(()->stopMedia(userId));
        main.postDelayed(()->{
            TgCallState latest=state;
            if(latest!=null&&latest.callId==callId&&latest.userId==userId
                    &&latest.status.startsWith("Завершение"))finish(userId);
        },5000L);
    }

    private void fail(long userId,String reason){
        if(closed.get()||!failingUsers.add(userId))return;
        creatingUsers.remove(userId);
        stopRinging();
        executeMedia(()->stopMedia(userId));
        main.post(()->{
            TgCallState current=state;
            if(current==null||current.userId!=userId){
                failingUsers.remove(userId);
                return;
            }
            TdApi.Call call=activeCall;
            if(!hangupRequested&&current.callId>0&&call!=null&&call.id==current.callId
                    &&!(call.state instanceof TdApi.CallStateError)
                    &&!(call.state instanceof TdApi.CallStateDiscarded)
                    &&!(call.state instanceof TdApi.CallStateHangingUp)){
                int duration=connectedAt<=0L?0:(int)Math.min(Integer.MAX_VALUE,
                        Math.max(0L,(SystemClock.elapsedRealtime()-connectedAt)/1000L));
                requester.send(new TdApi.DiscardCall(current.callId,false,"",duration,current.video,0L),
                        null,error->{});
            }
            hangupRequested=true;
            String detail=reason==null||reason.trim().isEmpty()?"Ошибка звонка":reason;
            publish(new TgCallState(current.callId,current.userId,current.outgoing,current.video,
                    false,current.muted,current.speaker,"Не удалось установить звонок",detail,
                    current.remoteVideoFrame,current.remoteVideoRotation,
                    current.localVideoFrame,current.localVideoRotation,current.connectedAtElapsedRealtime));
            main.postDelayed(()->{
                TgCallState latest=state;
                if(latest!=null&&latest.userId==userId&&!latest.connected)finish(userId);
                failingUsers.remove(userId);
            },3500L);
        });
    }

    private void finish(long userId){
        if(closed.get())return;
        stopRinging();
        executeMedia(()->stopMedia(userId));
        Integer callId=callIdByUser.remove(userId);
        if(callId!=null)userByCallId.remove(callId);
        creatingUsers.remove(userId);
        camerasByUser.remove(userId);
        microphonesByUser.remove(userId);
        cameraIndexByUser.remove(userId);
        failingUsers.remove(userId);
        activeCall=null;
        callSessionToken.incrementAndGet();
        connectedAt=0L;
        lastRemoteFrameAt.set(0L);
        lastLocalFrameAt.set(0L);
        hangupRequested=false;
        if(audioManager!=null){
            try{
                audioManager.setSpeakerphoneOn(false);
                audioManager.setMode(AudioManager.MODE_NORMAL);
                audioManager.abandonAudioFocus(audioFocusListener);
            }catch(RuntimeException ignored){ }
        }
        publish(null);
    }

    private Bitmap decodeI420(Frame frame){
        try{
            if(frame==null||frame.data==null||frame.frameData==null)return null;
            int width=frame.frameData.width;
            int height=frame.frameData.height;
            if(width<=0||height<=0||(width&1)!=0||(height&1)!=0
                    ||(long)width*height>1_500_000L)return null;
            int ySize=width*height;
            int chromaWidth=width/2;
            int chromaHeight=height/2;
            int chromaSize=chromaWidth*chromaHeight;
            byte[] data=frame.data;
            if(data.length<ySize+chromaSize*2)return null;
            int uOffset=ySize;
            int vOffset=ySize+chromaSize;
            int[] pixels=new int[ySize];
            for(int y=0;y<height;y++){
                int yRow=y*width;
                int uvRow=(y>>1)*chromaWidth;
                for(int x=0;x<width;x++){
                    int yy=(data[yRow+x]&0xff)-16;
                    int uv=uvRow+(x>>1);
                    int u=(data[uOffset+uv]&0xff)-128;
                    int v=(data[vOffset+uv]&0xff)-128;
                    int luma=Math.max(0,yy);
                    int red=clampColor((298*luma+409*v+128)>>8);
                    int green=clampColor((298*luma-100*u-208*v+128)>>8);
                    int blue=clampColor((298*luma+516*u+128)>>8);
                    pixels[yRow+x]=0xff000000|(red<<16)|(green<<8)|blue;
                }
            }
            return Bitmap.createBitmap(pixels,width,height,Bitmap.Config.ARGB_8888);
        }catch(OutOfMemoryError ignored){return null;}
    }

    private Bitmap rotateBitmap(Bitmap source,int degrees){
        try{
            Matrix matrix=new Matrix();
            matrix.postRotate(degrees);
            Bitmap rotated=Bitmap.createBitmap(source,0,0,source.getWidth(),source.getHeight(),
                    matrix,true);
            if(rotated!=source&&!source.isRecycled())source.recycle();
            return rotated;
        }catch(OutOfMemoryError ignored){return source;}
    }

    private static int clampColor(int value){return Math.max(0,Math.min(255,value));}

    private void stopMedia(long userId){
        connectionStartedUsers.remove(userId);
        NTgCalls media=engine;
        if(media==null||!preparedUsers.remove(userId))return;
        try{media.stop(userId);}catch(Exception ignored){ }
    }

    private TgCallState copyState(String status,boolean connected,String error){
        TgCallState current=state;
        if(current==null)return null;
        long durationStart=connected&&connectedAt>0L?connectedAt:current.connectedAtElapsedRealtime;
        return new TgCallState(current.callId,current.userId,current.outgoing,current.video,
                connected,current.muted,current.speaker,status,error,
                current.remoteVideoFrame,current.remoteVideoRotation,
                current.localVideoFrame,current.localVideoRotation,durationStart);
    }

    private void publish(TgCallState value){
        TgCallState previous=state;
        state=value;
        main.post(()->{
            listener.onState(value);
            releaseReplacedFrames(previous,value);
        });
    }

    private static void releaseReplacedFrames(TgCallState previous,TgCallState next){
        if(previous==null)return;
        Bitmap oldRemote=previous.remoteVideoFrame;
        Bitmap oldLocal=previous.localVideoFrame;
        if(oldRemote!=null&&(next==null||oldRemote!=next.remoteVideoFrame
                &&oldRemote!=next.localVideoFrame)&&!oldRemote.isRecycled())oldRemote.recycle();
        if(oldLocal!=null&&oldLocal!=oldRemote
                &&(next==null||oldLocal!=next.remoteVideoFrame&&oldLocal!=next.localVideoFrame)
                &&!oldLocal.isRecycled())oldLocal.recycle();
    }

    private void notifyError(String message){
        main.post(()->listener.onError(message==null?"Ошибка звонка":message));
    }

    private static String errorText(TdApi.Error error){
        return error==null?"Ошибка Telegram":(error.message==null?"Ошибка Telegram":error.message);
    }

    private static String message(Throwable error){
        if(error==null)return "Ошибка звонка";
        String value=error.getMessage();
        return value==null||value.trim().isEmpty()?error.getClass().getSimpleName():value;
    }

    public void close(){
        if(!closed.compareAndSet(false,true))return;
        callSessionToken.incrementAndGet();
        stopRinging();
        TgCallState current=state;
        if(current!=null&&current.callId>0){
            requester.send(new TdApi.DiscardCall(current.callId,false,"",0,current.video,0L),null,null);
        }else if(current!=null){
            hangupRequested=true;
        }
        executeMedia(()->{
            if(engine!=null){
                for(Long userId:new ArrayList<>(preparedUsers))stopMedia(userId);
                engine=null;
            }
            connectionStartedUsers.clear();
            camerasByUser.clear();
            microphonesByUser.clear();
            cameraIndexByUser.clear();
            failingUsers.clear();
            callIdByUser.clear();
            userByCallId.clear();
            creatingUsers.clear();
            activeCall=null;
            if(audioManager!=null){
                try{audioManager.setSpeakerphoneOn(false);audioManager.setMode(AudioManager.MODE_NORMAL);
                    audioManager.abandonAudioFocus(audioFocusListener);}catch(RuntimeException ignored){ }
            }
        });
        mediaExecutor.shutdown();
        publish(null);
    }
}
