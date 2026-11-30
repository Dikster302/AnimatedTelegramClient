package com.dikster.specialgram;

/** Immutable snapshot of the active one-to-one Telegram voice call. */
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

    public TgCallState(int callId,long userId,boolean outgoing,boolean video,
                       boolean connected,boolean muted,boolean speaker,String status,String error){
        this.callId=callId;
        this.userId=userId;
        this.outgoing=outgoing;
        this.video=video;
        this.connected=connected;
        this.muted=muted;
        this.speaker=speaker;
        this.status=status==null?"":status;
        this.error=error==null?"":error;
    }

    public TgCallState withStatus(String value,boolean isConnected){
        return new TgCallState(callId,userId,outgoing,video,isConnected,muted,speaker,value,error);
    }
    public TgCallState withMuted(boolean value){
        return new TgCallState(callId,userId,outgoing,video,connected,value,speaker,status,error);
    }
    public TgCallState withSpeaker(boolean value){
        return new TgCallState(callId,userId,outgoing,video,connected,muted,value,status,error);
    }
    public TgCallState withError(String value){
        return new TgCallState(callId,userId,outgoing,video,connected,muted,speaker,status,value);
    }
}
