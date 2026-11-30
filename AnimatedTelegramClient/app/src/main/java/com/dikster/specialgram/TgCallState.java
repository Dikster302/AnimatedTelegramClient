package com.dikster.specialgram;

import android.graphics.Bitmap;

/** Immutable snapshot of the active one-to-one Telegram voice or video call. */
public final class TgCallState {
    public final int callId;
    public final long userId;
    public final boolean outgoing;
    public final boolean video;
    public final boolean connected;
    public final boolean muted;
    public final boolean speaker;
    public final String status;
    public final String error;
    public final Bitmap remoteVideoFrame;
    public final int remoteVideoRotation;
    public final Bitmap localVideoFrame;
    public final int localVideoRotation;
    public final long connectedAtElapsedRealtime;

    public TgCallState(int callId,long userId,boolean outgoing,boolean video,
                       boolean connected,boolean muted,boolean speaker,String status,String error){
        this(callId,userId,outgoing,video,connected,muted,speaker,status,error,null,0,0L);
    }

    public TgCallState(int callId,long userId,boolean outgoing,boolean video,
                       boolean connected,boolean muted,boolean speaker,String status,String error,
                       Bitmap remoteVideoFrame,int remoteVideoRotation){
        this(callId,userId,outgoing,video,connected,muted,speaker,status,error,
                remoteVideoFrame,remoteVideoRotation,null,0,0L);
    }

    public TgCallState(int callId,long userId,boolean outgoing,boolean video,
                       boolean connected,boolean muted,boolean speaker,String status,String error,
                       Bitmap remoteVideoFrame,int remoteVideoRotation,long connectedAtElapsedRealtime){
        this(callId,userId,outgoing,video,connected,muted,speaker,status,error,
                remoteVideoFrame,remoteVideoRotation,null,0,connectedAtElapsedRealtime);
    }

    public TgCallState(int callId,long userId,boolean outgoing,boolean video,
                       boolean connected,boolean muted,boolean speaker,String status,String error,
                       Bitmap remoteVideoFrame,int remoteVideoRotation,
                       Bitmap localVideoFrame,int localVideoRotation,long connectedAtElapsedRealtime){
        this.callId=callId;
        this.userId=userId;
        this.outgoing=outgoing;
        this.video=video;
        this.connected=connected;
        this.muted=muted;
        this.speaker=speaker;
        this.status=status==null?"":status;
        this.error=error==null?"":error;
        this.remoteVideoFrame=remoteVideoFrame;
        this.remoteVideoRotation=remoteVideoRotation;
        this.localVideoFrame=localVideoFrame;
        this.localVideoRotation=localVideoRotation;
        this.connectedAtElapsedRealtime=connectedAtElapsedRealtime;
    }

    public TgCallState withStatus(String value,boolean isConnected){
        return copy(isConnected,muted,speaker,value,error,remoteVideoFrame,remoteVideoRotation);
    }
    public TgCallState withMuted(boolean value){
        return copy(connected,value,speaker,status,error,remoteVideoFrame,remoteVideoRotation);
    }
    public TgCallState withSpeaker(boolean value){
        return copy(connected,muted,value,status,error,remoteVideoFrame,remoteVideoRotation);
    }
    public TgCallState withError(String value){
        return copy(connected,muted,speaker,status,value,remoteVideoFrame,remoteVideoRotation);
    }
    public TgCallState withVideoFrame(Bitmap frame,int rotation){
        return copy(connected,muted,speaker,status,error,frame,rotation,
                localVideoFrame,localVideoRotation,connectedAtElapsedRealtime);
    }
    public TgCallState withLocalVideoFrame(Bitmap frame,int rotation){
        return copy(connected,muted,speaker,status,error,remoteVideoFrame,remoteVideoRotation,
                frame,rotation,connectedAtElapsedRealtime);
    }
    public TgCallState withConnectedAt(long value){
        return copy(connected,muted,speaker,status,error,remoteVideoFrame,remoteVideoRotation,
                localVideoFrame,localVideoRotation,value);
    }

    private TgCallState copy(boolean isConnected,boolean isMuted,boolean isSpeaker,
                             String nextStatus,String nextError,Bitmap frame,int rotation){
        return copy(isConnected,isMuted,isSpeaker,nextStatus,nextError,frame,rotation,
                localVideoFrame,localVideoRotation,connectedAtElapsedRealtime);
    }

    private TgCallState copy(boolean isConnected,boolean isMuted,boolean isSpeaker,
                             String nextStatus,String nextError,Bitmap frame,int rotation,
                             Bitmap localFrame,int localRotation,long connectedAt){
        return new TgCallState(callId,userId,outgoing,video,isConnected,isMuted,isSpeaker,
                nextStatus,nextError,frame,rotation,localFrame,localRotation,connectedAt);
    }
}